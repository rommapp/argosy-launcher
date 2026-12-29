/*
 *     Copyright (C) 2021  Filippo Scognamiglio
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
#include <android/native_window_jni.h>

#include <memory>
#include <string>
#include <vector>
#include <unordered_set>
#include <mutex>
#include <optional>

#include "libretrodroid.h"
#include "log.h"
#include "core.h"
#include "audio.h"
#include "video.h"
#include "renderers/renderer.h"
#include "fpssync.h"
#include "input.h"
#include "rumble.h"
#include "shadermanager.h"
#include "utils/javautils.h"
#include "errorcodes.h"
#include "environment.h"
#include "renderers/es3/framebufferrenderer.h"
#include "renderers/es2/imagerendereres2.h"
#include "renderers/es3/imagerendereres3.h"
#include "utils/jnistring.h"
#include "vulkan/vulkanbackend.h"
#include "achievements_test.h"
#include "stateloadpolicy_test.h"
#include "sensors/coresensors.h"
#include <rc_hash.h>
#include <rc_libretro.h>

namespace libretrodroid {

extern "C" {
#include "utils/utils.h"
#include "../../libretro-common/include/libretro.h"
#include "utils/libretrodroidexception.h"
}

extern "C" {

JNIEXPORT jint JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_availableDisks(
    JNIEnv* env,
    jclass obj
) {
    return LibretroDroid::getInstance().availableDisks();
}

JNIEXPORT jint JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_currentDisk(
    JNIEnv* env,
    jclass obj
) {
    return LibretroDroid::getInstance().currentDisk();
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_changeDisk(
    JNIEnv* env,
    jclass obj,
    jint index
) {
    return LibretroDroid::getInstance().changeDisk(index);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_changeDiskWithPath(
    JNIEnv* env,
    jclass obj,
    jint index,
    jstring path
) {
    auto discPath = JniString(env, path);
    return LibretroDroid::getInstance().changeDisk(index, discPath.stdString());
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_updateVariable(
    JNIEnv* env,
    jclass obj,
    jobject variable
) {
    Variable v = JavaUtils::variableFromJava(env, variable);
    Environment::getInstance().updateVariable(v.key, v.value);
}

JNIEXPORT jobjectArray JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_getVariables(
    JNIEnv* env,
    jclass obj
) {
    jclass variableClass = env->FindClass("com/swordfish/libretrodroid/Variable");
    jmethodID variableMethodID = env->GetMethodID(variableClass, "<init>", "()V");

    auto variables = Environment::getInstance().getVariables();
    jobjectArray result = env->NewObjectArray(variables.size(), variableClass, nullptr);

    for (int i = 0; i < variables.size(); i++) {
        jobject jVariable = env->NewObject(variableClass, variableMethodID);

        jfieldID jKeyField = env->GetFieldID(variableClass, "key", "Ljava/lang/String;");
        jfieldID jValueField = env->GetFieldID(variableClass, "value", "Ljava/lang/String;");
        jfieldID jDescriptionField = env->GetFieldID(
            variableClass,
            "description",
            "Ljava/lang/String;"
        );

        env->SetObjectField(jVariable, jKeyField, env->NewStringUTF(variables[i].key.data()));
        env->SetObjectField(jVariable, jValueField, env->NewStringUTF(variables[i].value.data()));
        env->SetObjectField(
            jVariable,
            jDescriptionField,
            env->NewStringUTF(variables[i].description.data()));

        env->SetObjectArrayElement(result, i, jVariable);
    }
    return result;
}

JNIEXPORT jobjectArray JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_getControllers(
    JNIEnv* env,
    jclass obj
) {
    jclass variableClass = env->FindClass("[Lcom/swordfish/libretrodroid/Controller;");

    auto controllers = Environment::getInstance().getControllers();
    jobjectArray result = env->NewObjectArray(controllers.size(), variableClass, nullptr);

    for (int i = 0; i < controllers.size(); i++) {
        jclass variableClass2 = env->FindClass("com/swordfish/libretrodroid/Controller");
        jobjectArray controllerArray = env->NewObjectArray(
            controllers[i].size(),
            variableClass2,
            nullptr
        );
        jmethodID variableMethodID = env->GetMethodID(variableClass2, "<init>", "()V");

        for (int j = 0; j < controllers[i].size(); j++) {
            jobject jController = env->NewObject(variableClass2, variableMethodID);

            jfieldID jIdField = env->GetFieldID(variableClass2, "id", "I");
            jfieldID jDescriptionField = env->GetFieldID(
                variableClass2,
                "description",
                "Ljava/lang/String;"
            );

            env->SetIntField(jController, jIdField, (int) controllers[i][j].id);
            env->SetObjectField(
                jController,
                jDescriptionField,
                env->NewStringUTF(controllers[i][j].description.data()));

            env->SetObjectArrayElement(controllerArray, j, jController);
        }

        env->SetObjectArrayElement(result, i, controllerArray);
    }
    return result;
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setControllerType(
    JNIEnv* env,
    jclass obj,
    jint port,
    jint type
) {
    LibretroDroid::getInstance().setControllerType(port, type);
}

static jboolean unserializeStateFromJava(
    JNIEnv* env,
    jbyteArray state,
    bool persisted
) {
    try {
        jboolean isCopy = JNI_FALSE;
        jbyte* data = env->GetByteArrayElements(state, &isCopy);
        jsize size = env->GetArrayLength(state);

        const bool result = persisted
            ? LibretroDroid::getInstance().unserializePersistedState(data, size)
            : LibretroDroid::getInstance().unserializeState(data, size);
        env->ReleaseByteArrayElements(state, data, JNI_ABORT);

        return result ? JNI_TRUE : JNI_FALSE;

    } catch (std::exception &exception) {
        LOGE("Error in unserializeState: %s", exception.what());
        JavaUtils::throwRetroException(env, ERROR_SERIALIZATION);
        return JNI_FALSE;
    }
}

JNIEXPORT jboolean JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_unserializeState(
    JNIEnv* env,
    jclass obj,
    jbyteArray state
) {
    return unserializeStateFromJava(env, state, false);
}

JNIEXPORT jboolean JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_unserializePersistedState(
    JNIEnv* env,
    jclass obj,
    jbyteArray state
) {
    return unserializeStateFromJava(env, state, true);
}

JNIEXPORT jbyteArray JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_serializeState(
    JNIEnv* env,
    jclass obj
) {
    try {
        auto [data, size] = LibretroDroid::getInstance().serializeState();

        if (data == nullptr || size == 0) {
            return env->NewByteArray(0);
        }

        jbyteArray result = env->NewByteArray(size);
        env->SetByteArrayRegion(result, 0, size, data);

        delete[] data;

        return result;

    } catch (std::exception &exception) {
        LOGE("Error in serializeState: %s", exception.what());
        JavaUtils::throwRetroException(env, ERROR_SERIALIZATION);
    }

    return nullptr;
}

JNIEXPORT jlong JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_getSerializeSize(
    JNIEnv* env,
    jclass obj
) {
    try {
        return (jlong)LibretroDroid::getInstance().getSerializeSize();
    } catch (std::exception &exception) {
        return 0;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_captureRawFrame(
    JNIEnv* env,
    jclass obj
) {
    int w, h;
    auto pixels = LibretroDroid::getInstance().captureRawFrame(w, h);
    if (pixels.empty()) return nullptr;

    jsize totalSize = 8 + (jsize)pixels.size();
    jbyteArray result = env->NewByteArray(totalSize);
    int32_t dims[2] = { w, h };
    env->SetByteArrayRegion(result, 0, 8, reinterpret_cast<jbyte*>(dims));
    env->SetByteArrayRegion(result, 8, (jsize)pixels.size(),
        reinterpret_cast<const jbyte*>(pixels.data()));
    return result;
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setCheat(
    JNIEnv* env,
    jclass obj,
    jint index,
    jboolean enabled,
    jstring code
) {
    try {
        auto codeString = JniString(env, code);
        LibretroDroid::getInstance().setCheat(index, enabled, codeString.stdString());
    } catch (std::exception &exception) {
        LOGE("Error in setCheat: %s", exception.what());
        JavaUtils::throwRetroException(env, ERROR_CHEAT);
    }
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_resetCheat(
    JNIEnv* env,
    jclass obj
) {
    try {
        LibretroDroid::getInstance().resetCheat();
    } catch (std::exception &exception) {
        LOGE("Error in resetCheat: %s", exception.what());
        JavaUtils::throwRetroException(env, ERROR_CHEAT);
    }
}

JNIEXPORT jboolean JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_unserializeSRAM(
    JNIEnv* env,
    jclass obj,
    jbyteArray sram
) {
    try {
        jboolean isCopy = JNI_FALSE;
        jbyte* data = env->GetByteArrayElements(sram, &isCopy);
        jsize size = env->GetArrayLength(sram);

        jboolean loaded = LibretroDroid::getInstance().unserializeSRAM(data, size);

        env->ReleaseByteArrayElements(sram, data, JNI_ABORT);
        return loaded;

    } catch (std::exception &exception) {
        LOGE("Error in unserializeSRAM: %s", exception.what());
        JavaUtils::throwRetroException(env, ERROR_SERIALIZATION);
        return JNI_FALSE;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_serializeSRAM(
    JNIEnv* env,
    jclass obj
) {
    try {
        auto [data, size] = LibretroDroid::getInstance().serializeSRAM();

        jbyteArray result = env->NewByteArray(size);
        if (size > 0 && data != nullptr) {
            env->SetByteArrayRegion(result, 0, size, (jbyte *) data);
        }

        delete[] data;

        return result;

    } catch (std::exception &exception) {
        LOGE("Error in serializeSRAM: %s", exception.what());
        JavaUtils::throwRetroException(env, ERROR_SERIALIZATION);
    }

    return nullptr;
}

JNIEXPORT jboolean JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setMemoryData(
    JNIEnv* env,
    jclass obj,
    jint memoryType,
    jbyteArray bytes
) {
    if (bytes == nullptr) {
        return JNI_FALSE;
    }
    try {
        jboolean isCopy = JNI_FALSE;
        jbyte* data = env->GetByteArrayElements(bytes, &isCopy);
        jsize size = env->GetArrayLength(bytes);

        bool applied = LibretroDroid::getInstance().setMemoryData(memoryType, data, size);

        env->ReleaseByteArrayElements(bytes, data, JNI_ABORT);
        return applied ? JNI_TRUE : JNI_FALSE;

    } catch (std::exception &exception) {
        LOGE("Error in setMemoryData: %s", exception.what());
    }

    return JNI_FALSE;
}

JNIEXPORT jbyteArray JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_getMemoryData(
    JNIEnv* env,
    jclass obj,
    jint memoryType
) {
    try {
        auto [data, size] = LibretroDroid::getInstance().getMemoryData(memoryType);
        if (data == nullptr) {
            return nullptr;
        }

        jbyteArray result = env->NewByteArray(size);
        env->SetByteArrayRegion(result, 0, size, (jbyte*) data);
        delete[] data;
        return result;

    } catch (std::exception &exception) {
        LOGE("Error in getMemoryData: %s", exception.what());
    }

    return nullptr;
}

JNIEXPORT jint JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_getMemorySize(
    JNIEnv* env,
    jclass obj,
    jint memoryType
) {
    try {
        return LibretroDroid::getInstance().getMemorySize(memoryType);
    } catch (std::exception &exception) {
        LOGE("Error in getMemorySize: %s", exception.what());
    }
    return 0;
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_reset(
    JNIEnv* env,
    jclass obj
) {
    try {
        LibretroDroid::getInstance().reset();
    } catch (std::exception &exception) {
        LOGE("Error in clear: %s", exception.what());
        JavaUtils::throwRetroException(env, ERROR_GENERIC);
    }
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_onSurfaceChanged(
    JNIEnv* env,
    jclass obj,
    jint width,
    jint height
) {
    LibretroDroid::getInstance().onSurfaceChanged(width, height);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_onSurfaceCreated(
    JNIEnv* env,
    jclass obj
) {
    try {
        LibretroDroid::getInstance().onSurfaceCreated();
    } catch (libretrodroid::LibretroDroidError& exception) {
        LOGE("Error in onSurfaceCreated: %s", exception.what());
        JavaUtils::throwRetroException(env, exception.getErrorCode());
    }
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_onMotionEvent(
    JNIEnv* env,
    jclass obj,
    jint port,
    jint source,
    jfloat xAxis,
    jfloat yAxis
) {
    LibretroDroid::getInstance().onMotionEvent(port, source, xAxis, yAxis);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_onTouchEvent(
    JNIEnv* env,
    jclass obj,
    jfloat xAxis,
    jfloat yAxis
) {
    LibretroDroid::getInstance().onTouchEvent(xAxis, yAxis);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_onKeyEvent(
    JNIEnv* env,
    jclass obj,
    jint port,
    jint action,
    jint keyCode
) {
    LibretroDroid::getInstance().onKeyEvent(port, action, keyCode);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_onButtonPosition(
    JNIEnv* env,
    jclass obj,
    jint port,
    jint keyCode,
    jfloat position
) {
    LibretroDroid::getInstance().onButtonPosition(port, keyCode, position);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_create(
    JNIEnv* env,
    jclass obj,
    jint GLESVersion,
    jstring soFilePath,
    jstring systemDir,
    jstring savesDir,
    jobjectArray jVariables,
    jobject shaderConfig,
    jfloat refreshRate,
    jboolean preferLowLatencyAudio,
    jint audioLatencyMs,
    jboolean forceSoftwareTiming,
    jboolean enableMicrophone,
    jboolean skipDuplicateFrames,
    jboolean timingFollowsGeometry,
    jobject immersiveMode,
    jstring language
) {
    try {
        auto corePath = JniString(env, soFilePath);
        auto deviceLanguage = JniString(env, language);
        auto systemDirectory = JniString(env, systemDir);
        auto savesDirectory = JniString(env, savesDir);

        std::vector<Variable> variables;
        int size = env->GetArrayLength(jVariables);
        for (int i = 0; i < size; i++) {
            auto jVariable = (jobject) env->GetObjectArrayElement(jVariables, i);
            auto variable = JavaUtils::variableFromJava(env, jVariable);
            variables.push_back(variable);
        }

        std::optional<ImmersiveMode::Config> parsedConfig = std::nullopt;
        if (immersiveMode != nullptr) {
            jclass configClass = env->GetObjectClass(immersiveMode);
            jfieldID downscaledWidthField = env->GetFieldID(configClass, "downscaledWidth", "I");
            jfieldID downscaledHeightField = env->GetFieldID(configClass, "downscaledHeight", "I");
            jfieldID blurMaskSizeField = env->GetFieldID(configClass, "blurMaskSize", "I");
            jfieldID blurBrightnessField = env->GetFieldID(configClass, "blurBrightness", "F");
            jfieldID blurSkipUpdateField = env->GetFieldID(configClass, "blurSkipUpdate", "I");
            jfieldID blendFactorField = env->GetFieldID(configClass, "blendFactor", "F");
            jfieldID enabledField = env->GetFieldID(configClass, "enabled", "Z");

            ImmersiveMode::Config config {};
            config.downscaledWidth = env->GetIntField(immersiveMode, downscaledWidthField);
            config.downscaledHeight = env->GetIntField(immersiveMode, downscaledHeightField);
            config.blurMaskSize = env->GetIntField(immersiveMode, blurMaskSizeField);
            config.blurBrightness = env->GetFloatField(immersiveMode, blurBrightnessField);
            config.blurSkipUpdate = env->GetIntField(immersiveMode, blurSkipUpdateField);
            config.blendFactor = env->GetFloatField(immersiveMode, blendFactorField);
            config.enabled = env->GetBooleanField(immersiveMode, enabledField);
            parsedConfig = config;
        }

        LibretroDroid::getInstance().create(
            GLESVersion,
            corePath.stdString(),
            systemDirectory.stdString(),
            savesDirectory.stdString(),
            variables,
            JavaUtils::shaderFromJava(env, shaderConfig),
            refreshRate,
            preferLowLatencyAudio,
            audioLatencyMs,
            forceSoftwareTiming,
            enableMicrophone,
            skipDuplicateFrames,
            timingFollowsGeometry,
            parsedConfig,
            deviceLanguage.stdString()
        );

    } catch (libretrodroid::LibretroDroidError& exception) {
        LOGE("Error in create: %s", exception.what());
        JavaUtils::throwRetroException(env, exception.getErrorCode());
    } catch (std::exception &exception) {
        LOGE("Error in create: %s", exception.what());
        JavaUtils::throwRetroException(env, ERROR_LOAD_LIBRARY);
    }
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_loadGameFromPath(
    JNIEnv* env,
    jclass obj,
    jstring gameFilePath
) {
    auto gamePath = JniString(env, gameFilePath);

    try {
        LibretroDroid::getInstance().loadGameFromPath(gamePath.stdString());
    } catch (std::exception &exception) {
        LOGE("Error in loadGameFromPath: %s", exception.what());
        JavaUtils::throwRetroException(env, ERROR_LOAD_GAME);
    }
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_loadGameFromBytes(
    JNIEnv* env,
    jclass obj,
    jbyteArray gameFileBytes
) {
    try {
        size_t size = env->GetArrayLength(gameFileBytes);
        auto* data = new int8_t[size];
        env->GetByteArrayRegion(
            gameFileBytes,
            0,
            size,
            reinterpret_cast<int8_t*>(data)
        );
        LibretroDroid::getInstance().loadGameFromBytes(data, size);
    } catch (std::exception &exception) {
        LOGE("Error in loadGameFromBytes: %s", exception.what());
        JavaUtils::throwRetroException(env, ERROR_LOAD_GAME);
    }
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_loadGameFromVirtualFiles(
        JNIEnv* env,
        jclass obj,
        jobject virtualFileList
) {

    try {
        jmethodID getVirtualFileMethodID = env->GetMethodID(
                env->FindClass("com/swordfish/libretrodroid/DetachedVirtualFile"),
                "getVirtualPath",
                "()Ljava/lang/String;"
        );
        jmethodID getFileDescriptorMethodID = env->GetMethodID(
                env->FindClass("com/swordfish/libretrodroid/DetachedVirtualFile"),
                "getFileDescriptor",
                "()I"
        );

        std::vector<VFSFile> virtualFiles;

        JavaUtils::forEachOnJavaIterable(env, virtualFileList, [&](jobject item) {
            JniString virtualFileName(env,(jstring) env->CallObjectMethod(
                item,
                getVirtualFileMethodID
            ));

            int fileDescriptor = env->CallIntMethod(item, getFileDescriptorMethodID);
            virtualFiles.emplace_back(VFSFile(virtualFileName.stdString(), fileDescriptor));
        });

        LibretroDroid::getInstance().loadGameFromVirtualFiles(std::move(virtualFiles));
    } catch (std::exception &exception) {
        LOGE("Error in loadGameFromDescriptors: %s", exception.what());
        JavaUtils::throwRetroException(env, ERROR_LOAD_GAME);
    }
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_destroy(
    JNIEnv* env,
    jclass obj
) {
    try {
        LibretroDroid::getInstance().destroy();
    } catch (std::exception &exception) {
        LOGE("Error in destroy: %s", exception.what());
        JavaUtils::throwRetroException(env, ERROR_GENERIC);
    }
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_resume(
    JNIEnv* env,
    jclass obj
) {
    try {
        LibretroDroid::getInstance().resume();
    } catch (std::exception &exception) {
        LOGE("Error in resume: %s", exception.what());
        JavaUtils::throwRetroException(env, ERROR_GENERIC);
    }
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_pause(
    JNIEnv* env,
    jclass obj
) {
    try {
        LibretroDroid::getInstance().pause();
    } catch (std::exception &exception) {
        LOGE("Error in pause: %s", exception.what());
        JavaUtils::throwRetroException(env, ERROR_GENERIC);
    }
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_step(
    JNIEnv* env,
    jclass obj,
    jobject glRetroView
) {
    LibretroDroid::getInstance().step();

    if (LibretroDroid::getInstance().requiresVideoRefresh()) {
        LibretroDroid::getInstance().clearRequiresVideoRefresh();
        jclass cls = env->GetObjectClass(glRetroView);
        jmethodID requestAspectRatioUpdate = env->GetMethodID(cls, "refreshAspectRatio", "()V");
        env->CallVoidMethod(glRetroView, requestAspectRatioUpdate);
    }

    LibretroDroid::getInstance().handleCoreSensorRequests([&](int requested) {
        jclass cls = env->GetObjectClass(glRetroView);
        jmethodID onCoreSensorsRequested = env->GetMethodID(cls, "onCoreSensorsRequested", "(I)V");
        env->CallVoidMethod(glRetroView, onCoreSensorsRequested, requested);
    });

    if (LibretroDroid::getInstance().isRumbleEnabled()) {
        LibretroDroid::getInstance().handleRumbleUpdates([&](int port, float weak, float strong) {
            jclass cls = env->GetObjectClass(glRetroView);
            jmethodID sendRumbleStrengthMethodID = env->GetMethodID(cls, "sendRumbleEvent", "(IFF)V");
            env->CallVoidMethod(glRetroView, sendRumbleStrengthMethodID, port, weak, strong);
        });
    }

    LibretroDroid::getInstance().handleAchievementUnlocks([&](uint32_t achievementId) {
        jclass cls = env->GetObjectClass(glRetroView);
        jmethodID onAchievementUnlockedMethodID = env->GetMethodID(cls, "onAchievementUnlocked", "(J)V");
        env->CallVoidMethod(glRetroView, onAchievementUnlockedMethodID, static_cast<jlong>(achievementId));
    });
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_renderFrameOnly(
    JNIEnv* env,
    jclass obj
) {
    LibretroDroid::getInstance().renderFrameOnly();
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_stepForNetplay(
    JNIEnv* env,
    jclass obj,
    jobject glRetroView
) {
    LibretroDroid::getInstance().stepForNetplay();

    if (LibretroDroid::getInstance().requiresVideoRefresh()) {
        LibretroDroid::getInstance().clearRequiresVideoRefresh();
        jclass cls = env->GetObjectClass(glRetroView);
        jmethodID requestAspectRatioUpdate = env->GetMethodID(cls, "refreshAspectRatio", "()V");
        env->CallVoidMethod(glRetroView, requestAspectRatioUpdate);
    }

    LibretroDroid::getInstance().handleCoreSensorRequests([&](int requested) {
        jclass cls = env->GetObjectClass(glRetroView);
        jmethodID onCoreSensorsRequested = env->GetMethodID(cls, "onCoreSensorsRequested", "(I)V");
        env->CallVoidMethod(glRetroView, onCoreSensorsRequested, requested);
    });

    if (LibretroDroid::getInstance().isRumbleEnabled()) {
        LibretroDroid::getInstance().handleRumbleUpdates([&](int port, float weak, float strong) {
            jclass cls = env->GetObjectClass(glRetroView);
            jmethodID sendRumbleStrengthMethodID = env->GetMethodID(cls, "sendRumbleEvent", "(IFF)V");
            env->CallVoidMethod(glRetroView, sendRumbleStrengthMethodID, port, weak, strong);
        });
    }

    LibretroDroid::getInstance().handleAchievementUnlocks([&](uint32_t achievementId) {
        jclass cls = env->GetObjectClass(glRetroView);
        jmethodID onAchievementUnlockedMethodID = env->GetMethodID(cls, "onAchievementUnlocked", "(J)V");
        env->CallVoidMethod(glRetroView, onAchievementUnlockedMethodID, static_cast<jlong>(achievementId));
    });
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setInputPortState(
    JNIEnv* env,
    jclass obj,
    jint port,
    jint bitmask
) {
    LibretroDroid::getInstance().setInputPortState(
        static_cast<unsigned int>(port),
        static_cast<uint32_t>(bitmask)
    );
}

JNIEXPORT jint JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_getInputPortBitmask(
    JNIEnv* env,
    jclass obj,
    jint port
) {
    return static_cast<jint>(LibretroDroid::getInstance().getInputPortBitmask(
        static_cast<unsigned int>(port)
    ));
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setNetplayActive(
    JNIEnv* env,
    jclass obj,
    jboolean active
) {
    LibretroDroid::getInstance().setNetplayActive(active);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setVulkanConfig(
    JNIEnv* env,
    jclass obj,
    jboolean preferVulkan,
    jstring driverDirectory,
    jstring driverLibrary,
    jstring hookDirectory,
    jstring scratchDirectory
) {
    auto toString = [env](jstring value) {
        return value == nullptr ? std::string() : JniString(env, value).stdString();
    };
    VulkanBackend::getInstance().configure(preferVulkan, VulkanBackend::DriverConfig {
        toString(driverDirectory),
        toString(driverLibrary),
        toString(hookDirectory),
        toString(scratchDirectory)
    });
}

JNIEXPORT jboolean JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_isCustomVulkanDriverRejected(
    JNIEnv* env,
    jclass obj
) {
    return VulkanBackend::getInstance().isCustomDriverRejected();
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setAudioHeld(
    JNIEnv* env,
    jclass obj,
    jboolean held
) {
    LibretroDroid::getInstance().setAudioHeld(held);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setRumbleEnabled(
    JNIEnv* env,
    jclass obj,
    jboolean enabled
) {
    LibretroDroid::getInstance().setRumbleEnabled(enabled);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setFrameSpeed(
    JNIEnv* env,
    jclass obj,
    jint speed
) {
    LibretroDroid::getInstance().setFrameSpeed(speed);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setAudioEnabled(
    JNIEnv* env,
    jclass obj,
    jboolean enabled
) {
    LibretroDroid::getInstance().setAudioEnabled(enabled);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setPitchPreservationEnabled(
    JNIEnv* env,
    jclass obj,
    jboolean enabled
) {
    LibretroDroid::getInstance().setPitchPreservationEnabled(enabled);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setAudioVolume(
    JNIEnv* env,
    jclass obj,
    jfloat volume
) {
    LibretroDroid::getInstance().setAudioVolume(volume);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setAudioLatency(
    JNIEnv* env,
    jclass obj,
    jint latencyMs
) {
    LibretroDroid::getInstance().setAudioLatency(latencyMs);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setShaderConfig(
    JNIEnv* env,
    jclass obj,
    jobject shaderConfig
) {
    LibretroDroid::getInstance().setShaderConfig(JavaUtils::shaderFromJava(env, shaderConfig));
}

JNIEXPORT jint JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_prepareShaderAndGetSensorUsage(
    JNIEnv* env, jclass
) {
    try {
        return LibretroDroid::getInstance().prepareShaderAndGetSensorUsage();
    } catch (std::exception& exception) {
        LOGE("Error preparing shader: %s", exception.what());
        JavaUtils::throwRetroException(env, ERROR_GENERIC);
        return 0;
    }
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setSensorReadings(
    JNIEnv*, jclass,
    jfloat gyroX, jfloat gyroY, jfloat gyroZ,
    jfloat accelX, jfloat accelY, jfloat accelZ,
    jfloat restX, jfloat restY, jfloat restZ,
    jfloat illuminance
) {
    LibretroDroid::getInstance().setSensorReadings(
        {gyroX, gyroY, gyroZ},
        {accelX, accelY, accelZ},
        {restX, restY, restZ},
        illuminance
    );
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setCoreSensorAccess(
    JNIEnv*, jclass,
    jint mask
) {
    CoreSensors::getInstance().setAccess(mask);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setCoreAccelerometerScale(
    JNIEnv*, jclass,
    jfloat scale
) {
    CoreSensors::getInstance().setAccelerometerScale(scale);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setFilterMode(
    JNIEnv* env,
    jclass obj,
    jint mode
) {
    LibretroDroid::getInstance().setFilterMode(mode);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setIntegerScaling(
    JNIEnv* env,
    jclass obj,
    jboolean enabled
) {
    LibretroDroid::getInstance().setIntegerScaling(enabled);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setImmersiveModeEnabled(
    JNIEnv* env,
    jclass obj,
    jboolean enabled
) {
    LibretroDroid::getInstance().setImmersiveModeEnabled(enabled);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setBlackFrameInsertion(
    JNIEnv* env,
    jclass obj,
    jboolean enabled
) {
    LibretroDroid::getInstance().setBlackFrameInsertion(enabled);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_renderBlackFrame(
    JNIEnv* env,
    jclass obj
) {
    LibretroDroid::getInstance().renderBlackFrame();
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setBackgroundFrame(
    JNIEnv* env,
    jclass obj,
    jbyteArray rgbaData,
    jint width,
    jint height
) {
    jbyte* data = env->GetByteArrayElements(rgbaData, nullptr);
    LibretroDroid::getInstance().setBackgroundFrame(
        reinterpret_cast<const uint8_t*>(data), width, height
    );
    env->ReleaseByteArrayElements(rgbaData, data, JNI_ABORT);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_clearBackgroundFrame(
    JNIEnv* env,
    jclass obj
) {
    LibretroDroid::getInstance().clearBackgroundFrame();
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setBackgroundFrameBehind(
    JNIEnv* env,
    jclass obj,
    jboolean behind
) {
    LibretroDroid::getInstance().setBackgroundFrameBehind(behind);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setViewport(
    JNIEnv* env,
    jclass obj,
    jfloat x,
    jfloat y,
    jfloat width,
    jfloat height
) {
    LibretroDroid::getInstance().setViewport(Rect(x, y, width, height));
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setTextureCrop(
    JNIEnv* env,
    jclass obj,
    jfloat left,
    jfloat top,
    jfloat right,
    jfloat bottom
) {
    LibretroDroid::getInstance().setTextureCrop(left, top, right, bottom);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setSecondaryOutput(
    JNIEnv* env,
    jclass obj,
    jobject surface
) {
    ANativeWindow* window = surface != nullptr
        ? ANativeWindow_fromSurface(env, surface)
        : nullptr;
    LibretroDroid::getInstance().setSecondaryWindow(window);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setSecondaryCrop(
    JNIEnv* env,
    jclass obj,
    jfloat left,
    jfloat top,
    jfloat right,
    jfloat bottom
) {
    LibretroDroid::getInstance().setSecondaryCrop(left, top, right, bottom);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setSecondaryAspectRatio(
    JNIEnv* env,
    jclass obj,
    jfloat aspectRatio
) {
    LibretroDroid::getInstance().setSecondaryAspectRatio(aspectRatio);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setScreenSplit(
    JNIEnv* env,
    jclass obj,
    jboolean enabled,
    jfloat primaryLeft,
    jfloat primaryTop,
    jfloat primaryRight,
    jfloat primaryBottom,
    jfloat primaryAspectRatio
) {
    LibretroDroid::getInstance().setScreenSplit(
        enabled,
        primaryLeft, primaryTop, primaryRight, primaryBottom,
        primaryAspectRatio
    );
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_refreshAspectRatio(
    JNIEnv* env,
    jclass obj
) {
    LibretroDroid::getInstance().refreshAspectRatio();
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setAspectRatioOverride(
    JNIEnv* env,
    jclass obj,
    jfloat ratio
) {
    LibretroDroid::getInstance().setAspectRatioOverride(ratio);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setRotation(
    JNIEnv* env,
    jclass obj,
    jint degrees
) {
    Environment::getInstance().setManualRotation(degrees);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_initRewindBuffer(
    JNIEnv* env,
    jclass obj,
    jint maxSlots,
    jlong budgetBytes
) {
    LibretroDroid::getInstance().initRewindBuffer(maxSlots, budgetBytes);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_clearRewindBuffer(
    JNIEnv* env,
    jclass obj
) {
    LibretroDroid::getInstance().clearRewindBuffer();
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_destroyRewindBuffer(
    JNIEnv* env,
    jclass obj
) {
    LibretroDroid::getInstance().destroyRewindBuffer();
}

JNIEXPORT jfloat JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_getRewindBufferUsage(
    JNIEnv* env,
    jclass obj
) {
    return LibretroDroid::getInstance().getRewindBufferUsage();
}

JNIEXPORT jint JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_getRewindBufferValidCount(
    JNIEnv* env,
    jclass obj
) {
    return static_cast<jint>(LibretroDroid::getInstance().getRewindBufferValidCount());
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setRewindEnabled(
    JNIEnv* env,
    jclass obj,
    jboolean enabled
) {
    LibretroDroid::getInstance().setRewindEnabled(enabled);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setRewinding(
    JNIEnv* env,
    jclass obj,
    jboolean active
) {
    LibretroDroid::getInstance().setRewinding(active);
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_setRewindSpeed(
    JNIEnv* env,
    jclass obj,
    jint speed
) {
    LibretroDroid::getInstance().setRewindSpeed(speed);
}

JNIEXPORT jdouble JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_getContentFps(
    JNIEnv* env,
    jclass obj
) {
    return LibretroDroid::getInstance().getContentFps();
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_initAchievements(
    JNIEnv* env,
    jclass obj,
    jobjectArray achievementArray,
    jint consoleId
) {
    std::vector<AchievementDef> achievements;

    jsize count = env->GetArrayLength(achievementArray);
    LOGI("initAchievements JNI called: count=%d, consoleId=%d", count, consoleId);
    if (count == 0) {
        LOGI("No achievements to initialize - empty array");
        return;
    }

    jclass achClass = env->FindClass("com/swordfish/libretrodroid/AchievementDef");
    jfieldID idField = env->GetFieldID(achClass, "id", "J");
    jfieldID memAddrField = env->GetFieldID(achClass, "memAddr", "Ljava/lang/String;");

    for (jsize i = 0; i < count; i++) {
        jobject achObj = env->GetObjectArrayElement(achievementArray, i);

        AchievementDef def;
        def.id = static_cast<uint32_t>(env->GetLongField(achObj, idField));

        jstring memAddr = static_cast<jstring>(env->GetObjectField(achObj, memAddrField));
        const char* memAddrStr = env->GetStringUTFChars(memAddr, nullptr);
        def.memAddr = memAddrStr;
        env->ReleaseStringUTFChars(memAddr, memAddrStr);

        achievements.push_back(def);
        env->DeleteLocalRef(achObj);
        env->DeleteLocalRef(memAddr);
    }

    LOGI("Initializing %zu achievements in native for console %d", achievements.size(), consoleId);
    LibretroDroid::getInstance().initAchievements(achievements, static_cast<uint32_t>(consoleId));
}

JNIEXPORT void JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_clearAchievements(
    JNIEnv* env,
    jclass obj
) {
    LibretroDroid::getInstance().clearAchievements();
}

JNIEXPORT jint JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_runAchievementTests(
    JNIEnv* env,
    jclass obj
) {
    test::AchievementTester tester;
    auto results = tester.runAllTests();

    int passed = 0;
    for (const auto& result : results) {
        if (result.passed) passed++;
    }

    return static_cast<jint>(passed);
}

JNIEXPORT jint JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_runStateLoadPolicyTests(
    JNIEnv* env,
    jclass obj
) {
    return static_cast<jint>(test::runStateLoadPolicyTests());
}

JNIEXPORT jstring JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_computeRomHash(
    JNIEnv* env,
    jclass obj,
    jstring romPath,
    jint consoleId
) {
    if (romPath == nullptr) {
        LOGE("computeRomHash: null romPath");
        return nullptr;
    }

    JniString pathStr(env, romPath);
    const std::string pathString = pathStr.stdString();
    const char* path = pathString.c_str();

    char hash[33] = {0};
    int result = rc_hash_generate_from_file(hash, static_cast<uint32_t>(consoleId), path);

    if (result == 0) {
        LOGW("Failed to compute hash for %s (console %d)", path, consoleId);
        return nullptr;
    }

    LOGI("Computed hash for %s: %s", path, hash);
    return env->NewStringUTF(hash);
}

JNIEXPORT jboolean JNICALL Java_com_swordfish_libretrodroid_LibretroDroid_isCoreSettingAllowed(
    JNIEnv* env,
    jclass obj,
    jstring key,
    jstring value
) {
    if (key == nullptr || value == nullptr) return JNI_TRUE;
    const std::string libraryName = LibretroDroid::getInstance().coreLibraryName();
    if (libraryName.empty()) return JNI_TRUE;
    const rc_disallowed_setting_t* disallowed = rc_libretro_get_disallowed_settings(libraryName.c_str());
    if (disallowed == nullptr) return JNI_TRUE;
    JniString keyStr(env, key);
    JniString valueStr(env, value);
    return rc_libretro_is_setting_allowed(disallowed, keyStr.stdString().c_str(), valueStr.stdString().c_str())
        ? JNI_TRUE : JNI_FALSE;
}

}

}
