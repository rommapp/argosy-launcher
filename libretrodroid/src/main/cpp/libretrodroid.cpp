/*
 *     Copyright (C) 2019  Filippo Scognamiglio
 *
 *     This program is free software: you can redistribute it and/or modify
 *     it under the terms of the GNU General Public License as published by
 *     the Free Software Foundation, either version 3 of the License, or
 *     (at your option) any later version.
 *
 *     This program is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *     GNU General Public License for more details.
 *
 *     You should have received a copy of the GNU General Public License
 *     along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

#include <jni.h>

#include <EGL/egl.h>
#include <signal.h>
#include <cerrno>

#include <algorithm>
#include <string>
#include <utility>
#include <vector>
#include <unordered_set>
#include <new>

#include "libretrodroid.h"
#include "utils/libretrodroidexception.h"
#include "log.h"
#include "core.h"
#include "linkplay/linkedcore.h"
#include "audio.h"
#include "video.h"
#include "renderers/renderer.h"
#include "fpssync.h"
#include "input.h"
#include "rumble.h"
#include "shadermanager.h"
#include "utils/javautils.h"
#include "environment.h"
#include "renderers/es3/framebufferrenderer.h"
#include "renderers/es2/imagerendereres2.h"
#include "renderers/es3/imagerendereres3.h"
#include "utils/utils.h"
#include "utils/rect.h"
#include "errorcodes.h"
#include "vfs/vfs.h"
#include "vulkan/vulkanbackend.h"
#include "sensors/coresensors.h"

namespace libretrodroid {

uintptr_t LibretroDroid::callback_get_current_framebuffer() {
    return LibretroDroid::getInstance().handleGetCurrentFrameBuffer();
}

void LibretroDroid::callback_hw_video_refresh(
    const void *data,
    unsigned width,
    unsigned height,
    size_t pitch
) {
    LibretroDroid::getInstance().handleVideoRefresh(data, width, height, pitch);
}

void LibretroDroid::callback_audio_sample(int16_t left, int16_t right) {
    LOGE("callback audio sample (left, right) has been called");
}

size_t LibretroDroid::callback_set_audio_sample_batch(const int16_t *data, size_t frames) {
    return LibretroDroid::getInstance().handleAudioCallback(data, frames);
}

void LibretroDroid::callback_retro_set_input_poll() {
    // Pending release flush happens after retro_run() in step(), not here.
}

int16_t LibretroDroid::callback_set_input_state(
    unsigned int port,
    unsigned int device,
    unsigned int index,
    unsigned int id
) {
    return LibretroDroid::getInstance().handleSetInputState(port, device, index, id);
}

void LibretroDroid::updateAudioSampleRateMultiplier() {
    if (audio) {
        audio->setPlaybackSpeed(frameSpeed);
    }
}

void LibretroDroid::refreshAudioTiming() {
    if (!audio || !fpsSync) return;
    double fps = Environment::getInstance().getGameTimingFps();
    double sampleRate = Environment::getInstance().getGameTimingSampleRate() * fpsSync->getTimeStretchFactor();
    audio->updateTiming((int32_t) std::lround(sampleRate), fps);
    updateAudioSampleRateMultiplier();
}

// TODO... Do we really need this?
void LibretroDroid::resetGlobalVariables() {
    core = nullptr;
    audio = nullptr;
    video = nullptr;
    fpsSync = nullptr;
    input = nullptr;
    rumble = nullptr;
}

int LibretroDroid::availableDisks() {
    return Environment::getInstance().getRetroDiskControlCallback() != nullptr
           ? Environment::getInstance().getRetroDiskControlCallback()->get_num_images()
           : 0;
}

int LibretroDroid::currentDisk() {
    return Environment::getInstance().getRetroDiskControlCallback() != nullptr
           ? Environment::getInstance().getRetroDiskControlCallback()->get_image_index()
           : 0;
}

void LibretroDroid::changeDisk(unsigned int index) {
    if (Environment::getInstance().getRetroDiskControlCallback() == nullptr) {
        LOGE("Cannot swap disk. This platform does not support it.");
        return;
    }

    if (index < 0 || index >= Environment::getInstance().getRetroDiskControlCallback()->get_num_images()) {
        LOGE("Requested image index is not valid.");
        return;
    }

    if (Environment::getInstance().getRetroDiskControlCallback()->get_image_index() != index) {
        Environment::getInstance().getRetroDiskControlCallback()->set_eject_state(true);
        Environment::getInstance().getRetroDiskControlCallback()->set_image_index((unsigned) index);
        Environment::getInstance().getRetroDiskControlCallback()->set_eject_state(false);
    }
}

void LibretroDroid::changeDisk(unsigned int index, const std::string& path) {
    auto* diskControl = Environment::getInstance().getRetroDiskControlCallback();
    if (diskControl == nullptr) {
        LOGE("Cannot change disk. This platform does not support it.");
        return;
    }

    struct retro_system_info system_info {};
    core->retro_get_system_info(&system_info);

    struct retro_game_info game_info {};
    game_info.path = Utils::cloneToCString(path);
    game_info.meta = nullptr;
    if (system_info.need_fullpath) {
        game_info.data = nullptr;
        game_info.size = 0;
    } else {
        struct Utils::ReadResult file = Utils::readFileAsBytes(path);
        game_info.data = file.data;
        game_info.size = file.size;
    }

    diskControl->set_eject_state(true);
    while (diskControl->get_num_images() <= index) {
        diskControl->add_image_index();
    }
    diskControl->replace_image_index(index, &game_info);
    diskControl->set_image_index(index);
    diskControl->set_eject_state(false);
}

void LibretroDroid::updateVariable(const Variable& variable) {
    Environment::getInstance().updateVariable(variable.key, variable.value);
}

std::vector<Variable> LibretroDroid::getVariables() {
    return Environment::getInstance().getVariables();
}

std::vector<std::vector<struct Controller>> LibretroDroid::getControllers() {
    return Environment::getInstance().getControllers();
}

void LibretroDroid::setControllerType(unsigned int port, unsigned int type) {
    core->retro_set_controller_port_device(port, type);
}

bool LibretroDroid::unserializeState(int8_t *data, size_t size) {
    return unserializeStateWithPolicy(data, size, StateLoadPolicy::StrictSize);
}

bool LibretroDroid::unserializePersistedState(int8_t *data, size_t size) {
    return unserializeStateWithPolicy(data, size, StateLoadPolicy::CoreValidated);
}

bool LibretroDroid::unserializeStateWithPolicy(
    int8_t *data,
    size_t size,
    StateLoadPolicy policy
) {
    const size_t currentSize = core->retro_serialize_size();
    if (currentSize == 0) {
        LOGE("unserializeState: core reports no serialization support");
        return false;
    }
    if (size == 0) {
        LOGE("unserializeState: refusing empty state");
        return false;
    }
    if (size != currentSize) {
        if (policy == StateLoadPolicy::StrictSize) {
            LOGE(
                "unserializeState: size mismatch (got %zu, current %zu); strict load rejected",
                size,
                currentSize
            );
            return false;
        }
        LOGW(
            "unserializeState: persisted state size differs from current core size "
            "(got %zu, current %zu); attempting core load",
            size,
            currentSize
        );
    }

    const bool result = attemptStateLoad(
        data,
        size,
        currentSize,
        policy,
        [this](const void* stateData, size_t stateSize) {
            return core->retro_unserialize(stateData, stateSize);
        }
    );
    if (!result) {
        LOGE(
            "unserializeState: core rejected state (got %zu, current %zu)",
            size,
            currentSize
        );
        return false;
    }

    if (video && video->isHWAccelerated() && !video->presentsExternalFrames()) {
        auto contextReset = Environment::getInstance().getHwContextReset();
        if (contextReset) {
            video->bindHWContext();
            contextReset();
            video->bindMainContext();
        }
    }
    return true;
}

JNIEXPORT jboolean JNICALL LibretroDroid::unserializeSRAM(int8_t* data, size_t size) {
    size_t sramSize = core->retro_get_memory_size(RETRO_MEMORY_SAVE_RAM);
    void *sramState = core->retro_get_memory_data(RETRO_MEMORY_SAVE_RAM);

    if (sramState == nullptr) {
        LOGE("Cannot load SRAM: nullptr in retro_get_memory_data");
        return false;
    }

    if (size > sramSize) {
        LOGE("Cannot load SRAM: size mismatch");
        return false;
    }

    memcpy(sramState, data, size);

    return true;
}

std::pair<int8_t*, size_t> LibretroDroid::serializeSRAM() {
    if (core == nullptr) {
        return std::pair(nullptr, 0);
    }

    size_t size = core->retro_get_memory_size(RETRO_MEMORY_SAVE_RAM);
    void* memoryData = core->retro_get_memory_data(RETRO_MEMORY_SAVE_RAM);
    if (size == 0 || memoryData == nullptr) {
        return std::pair(nullptr, 0);
    }

    auto* data = new int8_t[size];
    memcpy(data, memoryData, size);

    return std::pair(data, size);
}

std::vector<uint8_t> LibretroDroid::captureRawFrame(int& outWidth, int& outHeight) {
    if (video == nullptr) {
        outWidth = 0;
        outHeight = 0;
        return {};
    }
    return video->captureRawFrame(outWidth, outHeight);
}

std::pair<int8_t*, size_t> LibretroDroid::getMemoryData(unsigned int memoryType) {
    size_t size = core->retro_get_memory_size(memoryType);
    if (size == 0) {
        return std::pair(nullptr, 0);
    }

    void* memPtr = core->retro_get_memory_data(memoryType);
    if (memPtr == nullptr) {
        return std::pair(nullptr, 0);
    }

    auto* data = new int8_t[size];
    memcpy(data, (int8_t*) memPtr, size);
    return std::pair(data, size);
}

size_t LibretroDroid::getMemorySize(unsigned int memoryType) {
    return core->retro_get_memory_size(memoryType);
}

bool LibretroDroid::setMemoryData(unsigned int memoryType, const int8_t *data, size_t size) {
    if (core == nullptr || data == nullptr) {
        return false;
    }
    size_t regionSize = core->retro_get_memory_size(memoryType);
    void *region = core->retro_get_memory_data(memoryType);
    if (region == nullptr || regionSize == 0) {
        LOGE("Cannot set memory %u: core exposes no such region", memoryType);
        return false;
    }
    if (size != regionSize) {
        LOGE("Cannot set memory %u: size %zu does not match region %zu", memoryType, size, regionSize);
        return false;
    }
    memcpy(region, data, size);
    return true;
}

void LibretroDroid::onSurfaceChanged(unsigned int width, unsigned int height) {
    LOGD("Performing libretrodroid onSurfaceChanged");
    if (video) video->updateScreenSize(width, height);
}

void LibretroDroid::onSurfaceCreated() {
    LOGD("Performing libretrodroid onSurfaceCreated");

    struct retro_system_av_info system_av_info {};
    core->retro_get_system_av_info(&system_av_info);

    video = nullptr;

    // A hardware core renders into a target it sizes itself, up to the maximum it declares, and
    // base_* is only the display size: Flycast pins base at 640x480 while rendering the internal
    // resolution into max_*. Sizing the render target from base crops everything above 1x.
    bool hwAccelerated = Environment::getInstance().isUseHwAcceleration();
    bool vulkan = hwAccelerated && Environment::getInstance().isUseVulkan();
    if (vulkan && !VulkanBackend::getInstance().start()) {
        throw LibretroDroidError("The core asked for Vulkan but no Vulkan context could be created",
                                 ERROR_GL_NOT_COMPATIBLE);
    }
    unsigned renderWidth = system_av_info.geometry.base_width;
    unsigned renderHeight = system_av_info.geometry.base_height;
    if (hwAccelerated) {
        renderWidth = std::max(renderWidth, system_av_info.geometry.max_width);
        renderHeight = std::max(renderHeight, system_av_info.geometry.max_height);
    }

    Video::RenderingOptions renderingOptions {
        hwAccelerated,
        renderWidth,
        renderHeight,
        Environment::getInstance().isUseDepth(),
        Environment::getInstance().isUseStencil(),
        openglESVersion,
        Environment::getInstance().getPixelFormat(),
        vulkan
    };

    auto newVideo = new Video(
        renderingOptions,
        fragmentShaderConfig,
        Environment::getInstance().isBottomLeftOrigin(),
        Environment::getInstance().getScreenRotation(),
        skipDuplicateFrames,
        immersiveModeEnabled,
        viewportRect,
        immersiveModeConfig
    );

    video = std::unique_ptr<Video>(newVideo);
    video->updateRotation(
        Environment::getInstance().getScreenRotation(),
        Environment::getInstance().rotationSwapsAspect()
    );

    // Apply stored settings
    if (filterMode != -1) {
        video->setFilterMode(filterMode);
    }
    if (integerScaling) {
        video->setIntegerScaling(integerScaling);
    }
    if (bfiEnabled) {
        video->setBlackFrameInsertion(bfiEnabled);
    }
    if (backgroundFrameBehind) {
        video->setBackgroundFrameBehind(backgroundFrameBehind);
    }

    if (vulkan) {
        attachVulkanFrame(system_av_info.geometry.base_width, system_av_info.geometry.base_height);
        if (!vulkanContextReset && VulkanBackend::getInstance().isStarted() &&
            Environment::getInstance().getHwContextReset() != nullptr) {
            Environment::getInstance().getHwContextReset()();
            vulkanContextReset = true;
        }
        return;
    }

    if (Environment::getInstance().getHwContextReset() != nullptr) {
        if (video && video->isHWAccelerated()) {
            video->bindHWContext();
        }
        Environment::getInstance().getHwContextReset()();
        if (video && video->isHWAccelerated()) {
            video->bindMainContext();
        }
    }
}

void LibretroDroid::attachVulkanFrame(unsigned int width, unsigned int height) {
    auto& backend = VulkanBackend::getInstance();
    if (!video || !backend.ensureFrameBuffer(width, height)) return;
    video->attachExternalFrame(backend.getFrameBuffer(), backend.getFrameBufferWidth(), backend.getFrameBufferHeight());
}

void LibretroDroid::onMotionEvent(
    unsigned int port,
    unsigned int source,
    float xAxis,
    float yAxis
) {
    LOGD("Received motion event: %d %.2f, %.2f", source, xAxis, yAxis);
    if (input) {
        input->onMotionEvent(port, source, xAxis, yAxis);
    }
}

void LibretroDroid::onTouchEvent(float xAxis, float yAxis) {
    LOGD("Received touch event: %.2f, %.2f", xAxis, yAxis);
    if (input && video) {
        auto [x, y] = video->getLayout().getRelativePosition(xAxis, yAxis);
        input->onMotionEvent(0, Input::MOTION_SOURCE_POINTER, x, y);
    }
}

void LibretroDroid::onKeyEvent(unsigned int port, int action, int keyCode) {
    if (input) {
        input->onKeyEvent(port, action, keyCode);
    }
}

void LibretroDroid::onButtonPosition(unsigned int port, int keyCode, float position) {
    if (input) {
        input->onButtonPosition(port, keyCode, position);
    }
}

void LibretroDroid::setInputPortState(unsigned int port, uint32_t bitmask) {
    if (input) {
        input->setInputPortState(port, bitmask);
    }
}

uint32_t LibretroDroid::getInputPortBitmask(unsigned int port) {
    if (input) {
        return input->getInputPortBitmask(port);
    }
    return 0;
}

void LibretroDroid::setNetplayActive(bool active) {
    if (input) {
        input->setNetplayActive(active);
    }
}

void LibretroDroid::create(
    unsigned int GLESVersion,
    const std::string& soFilePath,
    const std::string& systemDir,
    const std::string& savesDir,
    std::vector<Variable> variables,
    const ShaderManager::Config& shaderConfig,
    float refreshRate,
    bool lowLatencyAudio,
    int32_t audioLatencyMs,
    bool forceSoftwareTiming,
    bool enableMicrophone,
    bool duplicateFrames,
    bool timingFollowsGeometry,
    std::optional<ImmersiveMode::Config> immersiveModeConfig,
    const std::string& language
) {
    LOGD("Performing libretrodroid create");

    resetGlobalVariables();

    Environment::getInstance().initialize(systemDir, savesDir, &callback_get_current_framebuffer);
    Environment::getInstance().setLanguage(language);
    Environment::getInstance().setEnableMicrophone(enableMicrophone);

    openglESVersion = GLESVersion;
    screenRefreshRate = refreshRate;
    skipDuplicateFrames = duplicateFrames;
    this->timingFollowsGeometry = timingFollowsGeometry;
    immersiveModeEnabled = GLESVersion >= 3 && immersiveModeConfig.has_value() && immersiveModeConfig->enabled;
    this->immersiveModeConfig = immersiveModeConfig.value_or(ImmersiveMode::Config{});
    audioEnabled = true;
    frameSpeed = 1;

    core = LinkedCore::takePrepared();
    if (!core) core = std::make_unique<Core>(soFilePath);

    std::for_each(variables.begin(), variables.end(), [&](const Variable& v) {
        updateVariable(v);
    });
    Environment::getInstance().markVariablesApplied();

    core->retro_set_video_refresh(&callback_hw_video_refresh);
    core->retro_set_environment(&Environment::callback_environment);
    core->retro_set_audio_sample(&callback_audio_sample);
    core->retro_set_audio_sample_batch(&callback_set_audio_sample_batch);
    core->retro_set_input_poll(&callback_retro_set_input_poll);
    core->retro_set_input_state(&callback_set_input_state);

    core->retro_init();

    preferLowLatencyAudio = lowLatencyAudio;
    this->audioLatencyMs = audioLatencyMs;
    this->forceSoftwareTiming = forceSoftwareTiming;

    // HW accelerated cores are only supported on opengles 3.
    if (Environment::getInstance().isUseHwAcceleration() && openglESVersion < 3) {
        throw LibretroDroidError("OpenGL ES 3 is required for this Core", ERROR_GL_NOT_COMPATIBLE);
    }

    fragmentShaderConfig = shaderConfig;

    rumble = std::make_unique<Rumble>();
}

void LibretroDroid::loadGameFromPath(const std::string& gamePath) {
    LOGD("Performing libretrodroid loadGameFromPath");
    struct retro_system_info system_info {};
    core->retro_get_system_info(&system_info);

    struct retro_game_info game_info {};
    game_info.path = Utils::cloneToCString(gamePath);
    game_info.meta = nullptr;

    if (system_info.need_fullpath) {
        game_info.data = nullptr;
        game_info.size = 0;
    } else {
        struct Utils::ReadResult file = Utils::readFileAsBytes(gamePath);
        game_info.data = file.data;
        game_info.size = file.size;
    }

    bool result = core->retro_load_game(&game_info);
    if (!result) {
        LOGE("Cannot load game. Leaving.");
        throw std::runtime_error("Cannot load game");
    }

    afterGameLoad();
}

void LibretroDroid::loadGameFromBytes(const int8_t *data, size_t size) {
    LOGD("Performing libretrodroid loadGameFromBytes");

    struct retro_system_info system_info {};
    core->retro_get_system_info(&system_info);

    struct retro_game_info game_info {};
    game_info.path = nullptr;
    game_info.meta = nullptr;

    if (system_info.need_fullpath) {
        game_info.data = nullptr;
        game_info.size = 0;
    } else {
        game_info.data = data;
        game_info.size = size;
    }

    bool result = core->retro_load_game(&game_info);
    if (!result) {
        LOGE("Cannot load game. Leaving.");
        throw std::runtime_error("Cannot load game");
    }

    afterGameLoad();
}

void LibretroDroid::loadGameFromVirtualFiles(std::vector<VFSFile> virtualFiles) {
    LOGD("Performing libretrodroid loadGameFromVirtualFiles");
    struct retro_system_info system_info {};
    core->retro_get_system_info(&system_info);

    if (virtualFiles.empty()) {
        LOGE("Calling loadGameFromVirtualFiles without any file.");
        throw std::runtime_error("Calling loadGameFromVirtualFiles without any file.");
    }

    std::string firstFilePath = virtualFiles[0].getFileName();
    int firstFileFD = virtualFiles[0].getFD();

    bool loadUsingVFS = system_info.need_fullpath || virtualFiles.size() > 1;

    struct retro_game_info game_info {};
    game_info.path = Utils::cloneToCString(firstFilePath);
    game_info.meta = nullptr;

    if (loadUsingVFS) {
        VFS::getInstance().initialize(std::move(virtualFiles));
    }

    if (loadUsingVFS) {
        game_info.data = nullptr;
        game_info.size = 0;
    } else {
        struct Utils::ReadResult file = Utils::readFileAsBytes(firstFileFD);
        game_info.data = file.data;
        game_info.size = file.size;
    }

    bool result = core->retro_load_game(&game_info);
    if (!result) {
        LOGE("Cannot load game. Leaving.");
        throw std::runtime_error("Cannot load game");
    }

    afterGameLoad();
}

namespace {

/**
 * Restores this thread's alternate signal stack if a core entry point replaced it.
 *
 * PPSSPP installs its fault handler on a short-lived boot thread and records that thread's
 * altstack, then on shutdown re-registers the recorded pointer onto whichever thread called it -
 * ours. The pointer belongs to a thread that has already exited, so the runtime's next routine
 * SIGSEGV (ART takes them for implicit null checks) cannot be delivered and the kernel kills the
 * process outright, with no handler run and no tombstone written. Snapshotting around the call
 * costs two syscalls and keeps a core's teardown from disarming signal delivery for the frontend.
 */
class ScopedSignalStackGuard {
public:
    ScopedSignalStackGuard() {
        valid = sigaltstack(nullptr, &saved) == 0;
    }

    ~ScopedSignalStackGuard() {
        if (!valid) return;
        stack_t current {};
        if (sigaltstack(nullptr, &current) != 0) return;
        bool changed = current.ss_sp != saved.ss_sp ||
            current.ss_size != saved.ss_size ||
            current.ss_flags != saved.ss_flags;
        if (!changed) return;
        if (sigaltstack(&saved, nullptr) == 0) {
            LOGE(
                "GUARD core rewrote this thread's sigaltstack (ss_sp=%p size=%zu -> ss_sp=%p size=%zu); restored original",
                saved.ss_sp, saved.ss_size, current.ss_sp, current.ss_size
            );
        } else {
            LOGE("GUARD core rewrote this thread's sigaltstack and restore failed (errno=%d)", errno);
        }
    }

private:
    stack_t saved {};
    bool valid = false;
};

}

void LibretroDroid::destroy() {
    LOGD("Performing libretrodroid destroy");
    ScopedSignalStackGuard signalStackGuard;

    secondaryOutput.destroy();
    clearScreenSplit();

    auto contextDestroy = Environment::getInstance().getHwContextDestroy();
    bool vulkan = Environment::getInstance().isUseVulkan();
    if (vulkan) {
        if (contextDestroy != nullptr && vulkanContextReset) contextDestroy();
    } else if (contextDestroy != nullptr && video && video->isHWAccelerated()) {
        video->bindHWContext();
        contextDestroy();
        video->bindMainContext();
    }

    if (core) {
        core->retro_unload_game();
        if (!vulkan) core->retro_deinit();
    }

    video = nullptr;

    if (vulkan) {
        VulkanBackend::getInstance().destroyCoreDevice();
        VulkanBackend::getInstance().shutdown();
        vulkanContextReset = false;
        if (core) core->retro_deinit();
    }

    core = nullptr;
    rumble = nullptr;
    fpsSync = nullptr;
    audio = nullptr;

    rewindEnabled = false;
    rewinding = false;
    rewindBuffer.reset();
    rewindTempBuffer.clear();
    rewindTempBuffer.shrink_to_fit();

    Environment::getInstance().deinitialize();
    VFS::getInstance().deinitialize();
}

void LibretroDroid::resume() {
    LOGD("Performing libretrodroid resume");

    input = std::make_unique<Input>();

    fpsSync->reset();
    audio->start();
    refreshAspectRatio();
}

void LibretroDroid::pause() {
    LOGD("Performing libretrodroid pause");
    audio->stop();

    input = nullptr;
}

void LibretroDroid::step() {
    if (video) {
        video->setFrameDirection(rewinding && rewindBuffer ? -1 : 1);
    }

    if (rewinding && rewindBuffer) {
        bool hadAudio = audioEnabled;
        audioEnabled = false;

        unsigned speed = rewindSpeed.load();
        for (unsigned i = 1; i < speed; i++) {
            if (!rewindBuffer->discard()) break;
        }

        size_t lastSize = 0;
        bool hasState = rewindBuffer->pop(rewindTempBuffer.data(), &lastSize);

        if (hasState && lastSize > 0) {
            int8_t* lastData = reinterpret_cast<int8_t*>(rewindTempBuffer.data());
            core->retro_unserialize(lastData, lastSize);
            if (video && video->isHWAccelerated()) {
                video->bindHWContext();
            }
            core->retro_run();
            if (video && video->isHWAccelerated()) {
                video->bindMainContext();
            }
        }

        audioEnabled = hadAudio;
    } else {
        unsigned frames;
        if (frameSpeed > 1) {
            frames = frameSpeed;
        } else {
            frames = 1;
            if (fpsSync) {
                unsigned requestedFrames = fpsSync->advanceFrames();
                frames = std::min(requestedFrames, 2u);
            }
        }

        if (video && video->isHWAccelerated()) {
            video->bindHWContext();
        }

        for (size_t i = 0; i < frames; i++) {
            core->retro_run();

            if (input) {
                input->flushPendingReleases();
            }
        }

        if (rewindEnabled && rewindBuffer) {
            size_t sz = core->retro_serialize_size();
            if (sz > 0 && sz <= rewindBuffer->getMaxStateSize()) {
                if (core->retro_serialize(rewindTempBuffer.data(), sz)) {
                    rewindBuffer->push(rewindTempBuffer.data(), sz);
                }
            }
        }

        if (video && video->isHWAccelerated()) {
            video->bindMainContext();
        }
    }

    if (achievements.isActive()) {
        achievements.evaluateFrame();
    }

    // The second display is drawn before the game's own frame, never after: changing the draw
    // surface between the emulator's draw and the swap that presents it loses that frame on
    // Adreno, so the primary's draw and its swap stay adjacent with nothing in between.
    renderSecondaryFrame();

    if (video && !video->rendersInVideoCallback()) {
        video->renderFrame();
    }

    if (fpsSync && frameSpeed <= 1) {
        fpsSync->wait();
    }

    if (rumble && rumbleEnabled) {
        rumble->fetchFromEnvironment();
    }

    // Some games override the core geometry at runtime. These fields get updated in retro_run().
    if (video && Environment::getInstance().isGameMaxGeometryUpdated()) {
        Environment::getInstance().clearGameMaxGeometryUpdated();

        if (!video->presentsExternalFrames()) {
            video->resizeHWRenderTarget(
                Environment::getInstance().getGameMaxGeometryWidth(),
                Environment::getInstance().getGameMaxGeometryHeight()
            );
        }
    }

    if (video && Environment::getInstance().isGameGeometryUpdated()) {
        Environment::getInstance().clearGameGeometryUpdated();

        unsigned geoW = Environment::getInstance().getGameGeometryWidth();
        unsigned geoH = Environment::getInstance().getGameGeometryHeight();
        float geoAR = Environment::getInstance().getGameGeometryAspectRatio();
        LOGI("Runtime geometry update: %ux%u aspect=%.4f", geoW, geoH, geoAR);

        video->updateRendererSize(geoW, geoH);
        refreshAspectRatio();
        refreshTimingFromCoreIfFollowingGeometry();

        dirtyVideo = true;
    }

    if (video && Environment::getInstance().isScreenRotationUpdated()) {
        Environment::getInstance().clearScreenRotationUpdated();

        video->updateRotation(
            Environment::getInstance().getScreenRotation(),
            Environment::getInstance().rotationSwapsAspect()
        );
    }

    if (audio && fpsSync && Environment::getInstance().isGameTimingUpdated()) {
        Environment::getInstance().clearGameTimingUpdated();

        fpsSync->updateContentRefreshRate(Environment::getInstance().getGameTimingFps());
        refreshAudioTiming();
    }
}

void LibretroDroid::stepForNetplay() {
    if (video && video->isHWAccelerated()) {
        video->bindHWContext();
    }

    core->retro_run();

    if (input) {
        input->flushPendingReleases();
    }

    if (video && video->isHWAccelerated()) {
        video->bindMainContext();
    }

    if (achievements.isActive()) {
        achievements.evaluateFrame();
    }

    // The second display is drawn before the game's own frame, never after: changing the draw
    // surface between the emulator's draw and the swap that presents it loses that frame on
    // Adreno, so the primary's draw and its swap stay adjacent with nothing in between.
    renderSecondaryFrame();

    if (video && !video->rendersInVideoCallback()) {
        video->renderFrame();
    }

    if (rumble && rumbleEnabled) {
        rumble->fetchFromEnvironment();
    }

    if (video && Environment::getInstance().isGameMaxGeometryUpdated()) {
        Environment::getInstance().clearGameMaxGeometryUpdated();

        if (!video->presentsExternalFrames()) {
            video->resizeHWRenderTarget(
                Environment::getInstance().getGameMaxGeometryWidth(),
                Environment::getInstance().getGameMaxGeometryHeight()
            );
        }
    }

    if (video && Environment::getInstance().isGameGeometryUpdated()) {
        Environment::getInstance().clearGameGeometryUpdated();

        unsigned geoW = Environment::getInstance().getGameGeometryWidth();
        unsigned geoH = Environment::getInstance().getGameGeometryHeight();
        float geoAR = Environment::getInstance().getGameGeometryAspectRatio();
        LOGI("Runtime geometry update: %ux%u aspect=%.4f", geoW, geoH, geoAR);

        video->updateRendererSize(geoW, geoH);
        refreshAspectRatio();
        refreshTimingFromCoreIfFollowingGeometry();

        dirtyVideo = true;
    }

    if (video && Environment::getInstance().isScreenRotationUpdated()) {
        Environment::getInstance().clearScreenRotationUpdated();

        video->updateRotation(
            Environment::getInstance().getScreenRotation(),
            Environment::getInstance().rotationSwapsAspect()
        );
    }

    if (audio && fpsSync && Environment::getInstance().isGameTimingUpdated()) {
        Environment::getInstance().clearGameTimingUpdated();

        fpsSync->updateContentRefreshRate(Environment::getInstance().getGameTimingFps());
        refreshAudioTiming();
    }
}

void LibretroDroid::setRewindEnabled(bool enabled) {
    rewindEnabled = enabled;
}

void LibretroDroid::setRewinding(bool active) {
    rewinding = active;
}

void LibretroDroid::setRewindSpeed(unsigned int speed) {
    rewindSpeed = speed;
}

void LibretroDroid::initRewindBuffer(int maxSlots, jlong budgetBytes) {
    constexpr size_t MIN_SLOTS = 4;

    size_t stateSize = core->retro_serialize_size();
    if (stateSize == 0 || maxSlots <= 0 || budgetBytes <= 0) {
        LOGE("Rewind unavailable: stateSize=%zu maxSlots=%d budget=%lld",
             stateSize, maxSlots, (long long) budgetBytes);
        return;
    }

    size_t slots = std::min((size_t) maxSlots, (size_t) budgetBytes / stateSize);
    if (slots < MIN_SLOTS) {
        LOGE("Rewind unavailable: state size %zu does not fit budget %lld",
             stateSize, (long long) budgetBytes);
        return;
    }

    try {
        rewindBuffer = std::make_unique<RewindBuffer>(slots, stateSize);
        rewindTempBuffer.resize(stateSize);
    } catch (const std::bad_alloc&) {
        LOGE("Rewind unavailable: failed to allocate %zu slots of %zu bytes", slots, stateSize);
        rewindBuffer.reset();
        rewindTempBuffer.clear();
        rewindTempBuffer.shrink_to_fit();
        return;
    }

    LOGD("Rewind buffer: %zu slots x %zu bytes (%zu MiB), requested %d slots",
         slots, stateSize, (slots * stateSize) / (1024 * 1024), maxSlots);
}

void LibretroDroid::destroyRewindBuffer() {
    rewindEnabled = false;
    rewinding = false;
    rewindBuffer.reset();
    rewindTempBuffer.clear();
    rewindTempBuffer.shrink_to_fit();
}

void LibretroDroid::clearRewindBuffer() {
    if (rewindBuffer) {
        rewindBuffer->clear();
    }
}

float LibretroDroid::getRewindBufferUsage() const {
    return rewindBuffer ? rewindBuffer->getUsage() : 0.0f;
}

int LibretroDroid::getRewindBufferValidCount() const {
    return rewindBuffer ? static_cast<int>(rewindBuffer->getValidCount()) : 0;
}

double LibretroDroid::getContentFps() const {
    return contentFps;
}

void LibretroDroid::renderFrameOnly() {
    if (video) {
        video->renderFrame(true);
    }
}

float LibretroDroid::getAspectRatio() {
    float gameAspectRatio = Environment::getInstance().retrieveGameSpecificAspectRatio();
    return gameAspectRatio > 0 ? gameAspectRatio : defaultAspectRatio;
}

void LibretroDroid::refreshAspectRatio() {
    if (!video) return;
    if (screenSplitEnabled && splitPrimaryAspect > 0.0F) {
        video->updateAspectRatio(splitPrimaryAspect);
        return;
    }
    video->updateAspectRatio(getAspectRatio());
}

void LibretroDroid::setAspectRatioOverride(float ratio) {
    Environment::getInstance().setAspectRatioOverride(ratio);
    refreshAspectRatio();
}

void LibretroDroid::setRumbleEnabled(bool enabled) {
    rumbleEnabled = enabled;
}

bool LibretroDroid::isRumbleEnabled() const {
    return rumbleEnabled;
}

void LibretroDroid::setFrameSpeed(unsigned int speed) {
    unsigned int oldSpeed = frameSpeed;
    frameSpeed = speed;
    if (fpsSync && speed <= 1) {
        fpsSync->reset();
    }
    if (audio && oldSpeed != speed) {
        audio->resetBufferState();
    }
    updateAudioSampleRateMultiplier();
}

void LibretroDroid::setAudioEnabled(bool enabled) {
    audioEnabled = enabled;
}

void LibretroDroid::setPitchPreservationEnabled(bool enabled) {
    pitchPreservationEnabled = enabled;
    if (audio) {
        audio->setPitchPreservation(enabled);
    }
}

void LibretroDroid::setAudioVolume(float volume) {
    audioVolume = volume;
    if (audio) {
        audio->setOutputVolume(volume);
    }
}

void LibretroDroid::setAudioLatency(int32_t latencyMs) {
    audioLatencyMs = latencyMs;
    if (audio) {
        audio->setRequestedLatency(latencyMs);
    }
}

void LibretroDroid::setSensorReadings(
    const std::array<float, 3>& gyroscope,
    const std::array<float, 3>& accelerometer,
    const std::array<float, 3>& accelerometerRest,
    float illuminance
) {
    if (video) {
        video->setShaderSensorState({
            gyroscope[0], gyroscope[1], gyroscope[2],
            accelerometer[0], accelerometer[1], accelerometer[2],
            accelerometerRest[0], accelerometerRest[1], accelerometerRest[2]
        });
    }
    CoreSensors::getInstance().setReadings({
        accelerometer[0], accelerometer[1], accelerometer[2],
        gyroscope[0], gyroscope[1], gyroscope[2],
        illuminance
    });
}

void LibretroDroid::handleCoreSensorRequests(const std::function<void(int)>& handler) {
    int requested = 0;
    if (CoreSensors::getInstance().takeRequestChange(requested)) {
        handler(requested);
    }
}

int LibretroDroid::prepareShaderAndGetSensorUsage() {
    return video ? video->prepareShaderAndGetSensorUsage() : 0;
}

void LibretroDroid::setShaderConfig(ShaderManager::Config shaderConfig) {
    fragmentShaderConfig = std::move(shaderConfig);
    if (video) {
        video->updateShaderType(fragmentShaderConfig);
    }
}

void LibretroDroid::setFilterMode(int mode) {
    filterMode = mode;
    if (video) {
        video->setFilterMode(mode);
    }
}

void LibretroDroid::setIntegerScaling(bool enabled) {
    integerScaling = enabled;
    if (video) {
        video->setIntegerScaling(enabled);
    }
}

void LibretroDroid::setImmersiveModeEnabled(bool enabled) {
    immersiveModeEnabled = enabled && openglESVersion >= 3;
    if (video) {
        video->setImmersiveModeEnabled(immersiveModeEnabled);
    }
}

void LibretroDroid::setBlackFrameInsertion(bool enabled) {
    bool changed = bfiEnabled != enabled;
    bfiEnabled = enabled;
    if (video) {
        video->setBlackFrameInsertion(enabled);
    }
    if (fpsSync && changed) {
        fpsSync->setBlackFrameInsertion(enabled);
        refreshAudioTiming();
    }
}

void LibretroDroid::renderBlackFrame() {
    if (video) {
        video->renderBlackFrame();
    }
}

void LibretroDroid::setBackgroundFrame(const uint8_t* data, int width, int height) {
    if (video) {
        video->setBackgroundFrame(data, width, height);
    }
}

void LibretroDroid::clearBackgroundFrame() {
    if (video) {
        video->clearBackgroundFrame();
    }
}

void LibretroDroid::setBackgroundFrameBehind(bool behind) {
    backgroundFrameBehind = behind;
    if (video) {
        video->setBackgroundFrameBehind(behind);
    }
}

void LibretroDroid::handleVideoRefresh(
    const void *data,
    unsigned int width,
    unsigned int height,
    size_t pitch
) {
    if (video) {
        if (data == RETRO_HW_FRAME_BUFFER_VALID && video->presentsExternalFrames()) {
            auto& backend = VulkanBackend::getInstance();
            if (width > backend.getFrameBufferWidth() || height > backend.getFrameBufferHeight()) {
                attachVulkanFrame(std::max(width, backend.getFrameBufferWidth()),
                                  std::max(height, backend.getFrameBufferHeight()));
            }
            glFinish();
            backend.presentFrame(width, height);
        }

        video->onNewFrame(data, width, height, pitch);

        if (video->rendersInVideoCallback()) {
            video->renderFrame();
        }
    }
}

size_t LibretroDroid::handleAudioCallback(const int16_t *data, size_t frames) {
    if (audio && audioEnabled) {
        audio->write(data, frames);
    }
    return frames;
}

int16_t LibretroDroid::handleSetInputState(
    unsigned int port,
    unsigned int device,
    unsigned int index,
    unsigned int id
) {
    if (input) {
        return input->getInputState(port, device, index, id);
    }
    return 0;
}

uintptr_t LibretroDroid::handleGetCurrentFrameBuffer() {
    if (video) {
        return video->getCurrentFramebuffer();
    }
    return 0;
}

void LibretroDroid::reset() {
    ScopedSignalStackGuard signalStackGuard;
    core->retro_reset();
}

size_t LibretroDroid::getSerializeSize() {
    return core->retro_serialize_size();
}

std::pair<int8_t*, size_t> LibretroDroid::serializeState() {
    size_t size = core->retro_serialize_size();
    if (size == 0) {
        return std::pair(nullptr, 0);
    }
    auto data = new int8_t[size];

    if (!core->retro_serialize(data, size)) {
        delete[] data;
        return std::pair(nullptr, 0);
    }

    return std::pair(data, size);
}

void LibretroDroid::resetCheat() {
    core->retro_cheat_reset();
}

std::string LibretroDroid::coreLibraryName() {
    if (!core || !core->retro_get_system_info) return "";
    struct retro_system_info info {};
    core->retro_get_system_info(&info);
    return info.library_name ? std::string(info.library_name) : "";
}

void LibretroDroid::setCheat(unsigned index, bool enabled, const std::string& code) {
    core->retro_cheat_set(index, enabled, Utils::cloneToCString(code));
}

bool LibretroDroid::requiresVideoRefresh() const {
    return dirtyVideo;
}

void LibretroDroid::clearRequiresVideoRefresh() {
    dirtyVideo = false;
}

void LibretroDroid::refreshTimingFromCoreIfFollowingGeometry() {
    if (!timingFollowsGeometry) return;
    struct retro_system_av_info system_av_info {};
    core->retro_get_system_av_info(&system_av_info);
    Environment::getInstance().updateGameTiming(system_av_info.timing.fps, system_av_info.timing.sample_rate);
}

void LibretroDroid::afterGameLoad() {
    struct retro_system_av_info system_av_info {};
    core->retro_get_system_av_info(&system_av_info);

    contentFps = system_av_info.timing.fps;
    fpsSync = std::make_unique<FPSSync>(system_av_info.timing.fps, screenRefreshRate, forceSoftwareTiming);
    Environment::getInstance().updateGameTiming(system_av_info.timing.fps, system_av_info.timing.sample_rate);
    Environment::getInstance().clearGameTimingUpdated();

    if (bfiEnabled) {
        fpsSync->setBlackFrameInsertion(true);
    }

    double inputSampleRate = system_av_info.timing.sample_rate * fpsSync->getTimeStretchFactor();

    audio = std::make_unique<Audio>(
        (int32_t) std::lround(inputSampleRate),
        system_av_info.timing.fps,
        preferLowLatencyAudio,
        audioLatencyMs,
        audioHeld
    );
    audio->setPitchPreservation(pitchPreservationEnabled);
    audio->setOutputVolume(audioVolume);

    updateAudioSampleRateMultiplier();

    defaultAspectRatio = findDefaultAspectRatio(system_av_info);

    auto& controllers = Environment::getInstance().getControllers();
    for (unsigned port = 0; port < controllers.size() && port < 4; port++) {
        unsigned deviceType = RETRO_DEVICE_JOYPAD;
        for (const auto& ctrl : controllers[port]) {
            if (ctrl.id != RETRO_DEVICE_NONE) {
                deviceType = ctrl.id;
                break;
            }
        }
        core->retro_set_controller_port_device(port, deviceType);
    }

    LOGI("afterGameLoad: base=%ux%u max=%ux%u aspect=%.4f default=%.4f",
        system_av_info.geometry.base_width, system_av_info.geometry.base_height,
        system_av_info.geometry.max_width, system_av_info.geometry.max_height,
        system_av_info.geometry.aspect_ratio, defaultAspectRatio);
}

float LibretroDroid::findDefaultAspectRatio(const retro_system_av_info& system_av_info) {
    float result = system_av_info.geometry.aspect_ratio;
    if (result < 0) {
        result =
            (float) system_av_info.geometry.base_width / (float) system_av_info.geometry.base_height;
    }
    return result;
}

void LibretroDroid::handleRumbleUpdates(const std::function<void(int, float, float)> &handler) {
    if (rumble && rumbleEnabled) {
        rumble->handleRumbleUpdates(handler);
    }
}

void LibretroDroid::setViewport(Rect viewportRect) {
    this->viewportRect = viewportRect;

    if (video != nullptr) {
        video->updateViewportSize(viewportRect);
    }
}

void LibretroDroid::setTextureCrop(float left, float top, float right, float bottom) {
    requestedCrop[0] = left;
    requestedCrop[1] = top;
    requestedCrop[2] = right;
    requestedCrop[3] = bottom;
    applyPrimaryCrop();
}

/**
 * Combines what the video settings asked for with the screen split, so applying one never drops
 * the other. Both are fractions of the same frame, so they add.
 */
void LibretroDroid::applyPrimaryCrop() {
    float split[4] = { 0.0F, 0.0F, 0.0F, 0.0F };
    if (screenSplitEnabled) {
        orientSplitCrop(splitPrimaryCrop, split);
    }
    for (int i = 0; i < 4; i++) {
        primaryCrop[i] = requestedCrop[i] + split[i];
    }
    if (video != nullptr) {
        video->setTextureCrop(primaryCrop[0], primaryCrop[1], primaryCrop[2], primaryCrop[3]);
    }
}

/**
 * Restates a split crop in the frame's own coordinates.
 *
 * A split is written as the picture reads - the console's upper screen is the upper part - but a
 * hardware-rendered frame arrives bottom row first, which puts that screen in the lower half of
 * the texture. The vertical trims swap when the frame does, so the same table serves a core whose
 * renderer can be switched between software and OpenGL at runtime.
 */
void LibretroDroid::orientSplitCrop(const float* source, float* target) {
    target[0] = source[0];
    target[2] = source[2];
    bool flipped = video != nullptr && video->getLayout().isBottomLeftOrigin();
    target[1] = flipped ? source[3] : source[1];
    target[3] = flipped ? source[1] : source[3];
}

void LibretroDroid::setScreenSplit(
    bool enabled,
    float primaryLeft, float primaryTop, float primaryRight, float primaryBottom,
    float primaryAspectRatio
) {
    screenSplitEnabled = enabled;
    splitPrimaryCrop[0] = primaryLeft;
    splitPrimaryCrop[1] = primaryTop;
    splitPrimaryCrop[2] = primaryRight;
    splitPrimaryCrop[3] = primaryBottom;
    splitPrimaryAspect = primaryAspectRatio;
    applyPrimaryCrop();
    refreshAspectRatio();
}

void LibretroDroid::setSecondaryWindow(ANativeWindow* window) {
    secondaryOutput.setWindow(window);
}

void LibretroDroid::setSecondaryCrop(float left, float top, float right, float bottom) {
    secondaryCrop[0] = left;
    secondaryCrop[1] = top;
    secondaryCrop[2] = right;
    secondaryCrop[3] = bottom;
}

void LibretroDroid::setSecondaryAspectRatio(float aspectRatio) {
    secondaryAspect = aspectRatio;
}

/**
 * Forgets the split. This object outlives a game, so a console with two screens would otherwise
 * leave its crop and aspect behind for whatever is loaded next to be drawn with.
 */
void LibretroDroid::clearScreenSplit() {
    screenSplitEnabled = false;
    for (int i = 0; i < 4; i++) {
        splitPrimaryCrop[i] = 0.0F;
        secondaryCrop[i] = 0.0F;
    }
    splitPrimaryAspect = 0.0F;
    secondaryAspect = 0.0F;
    applyPrimaryCrop();
}

/**
 * Draws the frame already on screen a second time, into the other display's window.
 *
 * The layout is the emulator's own, so it is borrowed rather than duplicated: the secondary size
 * and crop are applied, the frame is drawn, and the primary values are put back before the caller
 * sees the layout again. A frame that cannot bind is skipped rather than retried, because the
 * window is rebuilt by the display's own lifecycle.
 */
void LibretroDroid::renderSecondaryFrame() {
    if (video == nullptr || !secondaryOutput.hasWindow()) {
        return;
    }
    if (!secondaryOutput.beginFrame()) {
        return;
    }

    static bool loggedFirstFrame = false;
    if (!loggedFirstFrame) {
        loggedFirstFrame = true;
        LOGI(
            "Secondary output: drawing %u x %u",
            secondaryOutput.getWidth(),
            secondaryOutput.getHeight()
        );
    }

    auto& layout = video->getLayout();
    unsigned primaryWidth = layout.getScreenWidth();
    unsigned primaryHeight = layout.getScreenHeight();
    float primaryAspect = layout.getAspectRatio();

    // Video::updateScreenSize re-caches the hardware core's window surface from whatever is
    // current, so going through it here would hand the core this window and strand the game's own.
    // The layout centres what it draws by aspect ratio, and that ratio belongs to the whole frame.
    // A cropped screen has its own, so it travels with the crop or the picture is drawn squashed.
    float secondary[4];
    orientSplitCrop(secondaryCrop, secondary);
    layout.setTextureCrop(secondary[0], secondary[1], secondary[2], secondary[3]);
    if (secondaryAspect > 0.0F) layout.updateAspectRatio(secondaryAspect);
    layout.updateScreenSize(secondaryOutput.getWidth(), secondaryOutput.getHeight());
    video->renderFrame(true);

    layout.setTextureCrop(primaryCrop[0], primaryCrop[1], primaryCrop[2], primaryCrop[3]);
    layout.updateAspectRatio(primaryAspect);
    layout.updateScreenSize(primaryWidth, primaryHeight);

    secondaryOutput.endFrame();
}

void LibretroDroid::initAchievements(const std::vector<AchievementDef>& achievementDefs, uint32_t consoleId) {
    Achievements::setCore(core.get());
    achievements.init(achievementDefs);

    const struct retro_memory_map* mmap = Environment::getInstance().getMemoryMap();
    achievements.initMemory(consoleId, mmap);
}

void LibretroDroid::clearAchievements() {
    achievements.clear();
}

void LibretroDroid::handleAchievementUnlocks(const std::function<void(uint32_t)>& handler) {
    achievements.handleUnlocks(handler);
}

} //namespace libretrodroid
