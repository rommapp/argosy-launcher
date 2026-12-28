#include "linkedcore.h"

#include <algorithm>
#include <cstdarg>
#include <cstdio>
#include <cstring>
#include <fstream>
#include <iterator>
#include <mutex>
#include <optional>
#include <utility>

#include "../environment.h"
#include "../log.h"
#include "corelibrary.h"

namespace libretrodroid {

namespace {

constexpr uint32_t kStateMagic = 0x31504C41;
constexpr size_t kLabelledSizeBytes = 3;
constexpr int64_t kLeastFrameNanos = 6000000;
constexpr int64_t kMostFrameNanos = 25000000;
constexpr int kLoadAttempts = 3;
constexpr const char* kInterpreterNotice = "falling back to the interpreter";

std::mutex preparedMutex;
std::optional<LinkedGames> prepared;
LinkedCore* loadedGame = nullptr;

class SeparateCore : public Core {
public:
    explicit SeparateCore(const std::string& path) { bind(loadSeparateCore(path)); }
};

class Writer {
public:
    template <typename T> void number(T value) { raw(&value, sizeof value); }
    void block(const std::vector<uint8_t>& data) {
        number(static_cast<uint32_t>(data.size()));
        raw(data.data(), data.size());
    }
    std::vector<uint8_t> take() { return std::move(bytes); }

private:
    void raw(const void* data, size_t size) {
        const auto* from = static_cast<const uint8_t*>(data);
        bytes.insert(bytes.end(), from, from + size);
    }
    std::vector<uint8_t> bytes;
};

class Reader {
public:
    Reader(const uint8_t* data, size_t size) : at(data), left(size) {}
    template <typename T> bool number(T& value) {
        if (left < sizeof value) return false;
        memcpy(&value, at, sizeof value);
        skip(sizeof value);
        return true;
    }
    bool block(const uint8_t*& data, size_t& size) {
        uint32_t length = 0;
        if (!number(length) || length > left) return false;
        data = at;
        size = length;
        skip(length);
        return true;
    }
    bool isDone() const { return left == 0; }

private:
    void skip(size_t size) {
        at += size;
        left -= size;
    }
    const uint8_t* at;
    size_t left;
};

class Hash {
public:
    void add(const std::vector<uint8_t>& data) { add(data.data(), data.size()); }
    void add(const void* data, size_t size) {
        const auto* from = static_cast<const uint8_t*>(data);
        for (size_t at = 0; at < size; at += sizeof(uint64_t)) {
            uint64_t word = 0;
            memcpy(&word, from + at, std::min(sizeof word, size - at));
            value = (value ^ word) * 0x9e3779b97f4a7c15ull;
            value ^= value >> 29;
        }
    }
    uint64_t result() const { return value; }

private:
    uint64_t value = 0xcbf29ce484222325ull;
};

void clearDeviceTime(std::vector<uint8_t>& state, const char* label) {
    const size_t length = strlen(label) + 1;
    const auto found = std::search(state.begin(), state.end(), label, label + length);
    if (static_cast<size_t>(state.end() - found) < length + kLabelledSizeBytes) return;
    const auto size = found + static_cast<std::ptrdiff_t>(length);
    const size_t bytes = static_cast<size_t>(size[0]) << 16 | static_cast<size_t>(size[1]) << 8 | size[2];
    const auto value = size + kLabelledSizeBytes;
    if (static_cast<size_t>(state.end() - value) < bytes) return;
    std::fill_n(value, bytes, 0);
}

std::vector<uint8_t> readFile(const std::string& path) {
    std::ifstream file(path, std::ios::binary);
    return {std::istreambuf_iterator<char>(file), {}};
}

}

template <unsigned N>
struct LinkedCore::Callbacks {
    static Console& console() { return loadedGame->consoles[N]; }

    static bool environment(unsigned command, void* data) { return loadedGame->environment(N, command, data); }

    static void log(retro_log_level level, const char* format, ...) {
        char text[512];
        va_list values;
        va_start(values, format);
        vsnprintf(text, sizeof text, format, values);
        va_end(values);
        if (strstr(text, kInterpreterNotice)) console().interprets = true;
        Environment::callback_retro_log(level, "%s", text);
    }

    static void video(const void* data, unsigned width, unsigned height, size_t pitch) {
        if (!data) return;
        auto& self = console();
        const auto* from = static_cast<const uint8_t*>(data);
        self.picture.assign(from, from + pitch * height);
        self.width = width;
        self.height = height;
        self.pitch = pitch;
        self.freshPicture = true;
    }

    static void sample(int16_t left, int16_t right) {
        console().sound.push_back(left);
        console().sound.push_back(right);
    }

    static size_t samples(const int16_t* data, size_t frames) {
        auto& sound = console().sound;
        sound.insert(sound.end(), data, data + frames * 2);
        return frames;
    }

    static void poll() {}

    static int16_t input(unsigned port, unsigned device, unsigned index, unsigned id) {
        if (port != 0 || !loadedGame->frontend.input) return 0;
        return loadedGame->frontend.input(N, device, index, id);
    }

    static bool rumble(unsigned port, retro_rumble_effect effect, uint16_t strength) {
        if (port != 0 || N != loadedGame->games.localConsole) return false;
        return Environment::callback_set_rumble_state(0, effect, strength);
    }

    static void run(void*) { console().core->retro_run(); }
};

void LinkedCore::prepare(LinkedGames wanted) {
    std::lock_guard<std::mutex> lock(preparedMutex);
    prepared = std::move(wanted);
}

std::unique_ptr<Core> LinkedCore::takePrepared() {
    std::lock_guard<std::mutex> lock(preparedMutex);
    if (!prepared) return nullptr;
    auto core = std::make_unique<LinkedCore>(std::move(*prepared));
    prepared.reset();
    return core;
}

LinkedCore* LinkedCore::current() {
    return loadedGame;
}

LinkedCore::LinkedCore(LinkedGames wanted) : games(std::move(wanted)), shown(games.localConsole) {
    bindFrontend();
}

LinkedCore::~LinkedCore() {
    unloadGames();
}

void LinkedCore::bindFrontend() {
    static LinkedCore* self = nullptr;
    self = this;

    retro_set_environment = [](retro_environment_t) {};
    retro_set_video_refresh = [](retro_video_refresh_t callback) { self->frontend.video = callback; };
    retro_set_audio_sample = [](retro_audio_sample_t) {};
    retro_set_audio_sample_batch = [](retro_audio_sample_batch_t callback) { self->frontend.audio = callback; };
    retro_set_input_poll = [](retro_input_poll_t callback) { self->frontend.poll = callback; };
    retro_set_input_state = [](retro_input_state_t callback) { self->frontend.input = callback; };

    retro_init = [] {};
    retro_deinit = [] { self->unloadGames(); };
    retro_api_version = [] { return static_cast<unsigned>(RETRO_API_VERSION); };
    retro_get_system_info = [](retro_system_info* info) {
        *info = {};
        info->library_name = "";
        info->library_version = "";
        info->valid_extensions = "";
        info->need_fullpath = true;
    };
    retro_get_system_av_info = [](retro_system_av_info* info) {
        *info = {};
        auto& console = self->consoles[self->shown];
        if (console.loaded) console.core->retro_get_system_av_info(info);
    };
    retro_load_game = [](const retro_game_info*) { return self->loadGames(); };
    retro_unload_game = [] { self->unloadGames(); };
    retro_run = [] { self->run(); };

    retro_reset = [] {};
    retro_cheat_reset = [] {};
    retro_cheat_set = [](unsigned, bool, const char*) {};
    retro_set_controller_port_device = [](unsigned, unsigned) {};
    retro_serialize_size = []() -> size_t { return 0; };
    retro_serialize = [](void*, size_t) { return false; };
    retro_unserialize = [](const void*, size_t) { return false; };
    retro_get_memory_size = [](unsigned) -> size_t { return 0; };
    retro_get_memory_data = [](unsigned) -> void* { return nullptr; };
}

bool LinkedCore::loadGames() {
    unloadGames();
    loadedGame = this;
    stopped = false;
    frames = 0;
    saveChangedAt = -1;
    expectedFrameNanos = kMostFrameNanos;
    host = std::make_unique<LinkHost>(LINKED_CONSOLES);
    if (!loadConsole<0>() || !loadConsole<1>()) return false;
    rememberSaves();
    return true;
}

template <unsigned N>
bool LinkedCore::loadConsole() {
    using Calls = Callbacks<N>;
    auto& console = consoles[N];
    if (!host->addConsole(&Calls::run, nullptr)) return false;

    LinkHost::Entry entry(*host, N);
    for (int attempt = 1;; attempt++) {
        console.interprets = false;
        console.core = std::make_unique<SeparateCore>(games.corePath);
        console.core->retro_set_environment(&Calls::environment);
        console.core->retro_init();
        if (!console.interprets || attempt == kLoadAttempts) break;
        console.core->retro_deinit();
        console.core.reset();
    }
    auto& core = *console.core;
    core.retro_set_video_refresh(&Calls::video);
    core.retro_set_audio_sample(&Calls::sample);
    core.retro_set_audio_sample_batch(&Calls::samples);
    core.retro_set_input_poll(&Calls::poll);
    core.retro_set_input_state(&Calls::input);

    retro_system_info system {};
    core.retro_get_system_info(&system);
    retro_game_info game {};
    game.path = games.gamePaths[N].c_str();
    if (!system.need_fullpath) {
        console.rom = readFile(games.gamePaths[N]);
        game.data = console.rom.data();
        game.size = console.rom.size();
    }
    if (!core.retro_load_game(&game)) {
        LOGE("Console %u could not load its game", N);
        core.retro_deinit();
        console.core.reset();
        return false;
    }
    console.loaded = true;

    retro_system_av_info info {};
    core.retro_get_system_av_info(&info);
    console.geometry = info.geometry;
    if (core.retro_get_memory_size(RETRO_MEMORY_RTC) == sizeof(uint64_t)) {
        auto* start = static_cast<uint64_t*>(core.retro_get_memory_data(RETRO_MEMORY_RTC));
        console.clock.attach(start, info.timing.fps);
        if (start) console.clockStart = *start;
    }
    return true;
}

void LinkedCore::unloadGames() {
    for (unsigned i = 0; i < LINKED_CONSOLES; i++) {
        auto& console = consoles[i];
        if (console.loaded) {
            LinkHost::Entry entry(*host, i);
            console.core->retro_unload_game();
            console.core->retro_deinit();
        }
    }
    host.reset();
    consoles = {};
    changedOptions.clear();
    if (loadedGame == this) loadedGame = nullptr;
}

void LinkedCore::run() {
    if (stopped || !host) return;
    if (frontend.poll) frontend.poll();
    for (auto& console : consoles) console.clock.beforeFrame(expectedFrameNanos);
    const auto startedAt = std::chrono::steady_clock::now();
    stopped = !host->runFrame();
    expectFrameLike(std::chrono::steady_clock::now() - startedAt);
    for (auto& console : consoles) console.clock.afterFrame();
    if (stopped) LOGE("The linked consoles can't continue together");
    frames++;
    if (haveSavesChanged()) {
        saveChangedAt = frames;
        rememberSaves();
    }

    auto& console = consoles[shown];
    if (frontend.video && console.freshPicture) {
        frontend.video(console.picture.data(), console.width, console.height, console.pitch);
    } else if (frontend.video) {
        frontend.video(nullptr, console.width, console.height, console.pitch);
    }
    if (frontend.audio && !console.sound.empty()) frontend.audio(console.sound.data(), console.sound.size() / 2);
    console.freshPicture = false;
    for (auto& each : consoles) each.sound.clear();
}

void LinkedCore::expectFrameLike(std::chrono::nanoseconds last) {
    const int64_t withMargin = last.count() * 3 / 2;
    const int64_t fading = expectedFrameNanos * 99 / 100;
    expectedFrameNanos = std::clamp(std::max(withMargin, fading), kLeastFrameNanos, kMostFrameNanos);
}

bool LinkedCore::interpretsSome() const {
    return std::any_of(consoles.begin(), consoles.end(), [](const Console& console) { return console.interprets; });
}

void LinkedCore::changeOption(const std::string& key, const std::string& value) {
    changedOptions[key] = value;
    for (auto& console : consoles) console.hasNewOptions = true;
}

void LinkedCore::show(unsigned console) {
    if (console >= LINKED_CONSOLES || console == shown || !consoles[console].loaded) return;
    shown = console;
    consoles[shown].freshPicture = !consoles[shown].picture.empty();
    Environment::callback_environment(RETRO_ENVIRONMENT_SET_GEOMETRY, &consoles[shown].geometry);
}

bool LinkedCore::environment(unsigned index, unsigned command, void* data) {
    if (LinkHost::isLinkRequest(command)) return host->answerLinkRequest(index, data);
    if (isPlayerClockRequest(command)) return answerPlayerClockRequest(index, games.clocks[index], data);
    auto& console = consoles[index];
    switch (command) {
        case RETRO_ENVIRONMENT_GET_CAN_DUPE:
        case RETRO_ENVIRONMENT_GET_INPUT_BITMASKS:
        case RETRO_ENVIRONMENT_GET_LANGUAGE:
        case RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY:
        case RETRO_ENVIRONMENT_SET_PIXEL_FORMAT:
        case RETRO_ENVIRONMENT_SET_VARIABLES:
            return Environment::callback_environment(command, data);

        case RETRO_ENVIRONMENT_GET_VARIABLE: {
            auto* wanted = static_cast<retro_variable*>(data);
            const auto found = changedOptions.find(wanted->key);
            if (found == changedOptions.end()) return Environment::callback_environment(command, data);
            wanted->value = found->second.c_str();
            return true;
        }

        case RETRO_ENVIRONMENT_GET_VARIABLE_UPDATE:
            *static_cast<bool*>(data) = std::exchange(console.hasNewOptions, false);
            return true;

        case RETRO_ENVIRONMENT_GET_LOG_INTERFACE:
            static_cast<retro_log_callback*>(data)->log = index == 0 ? &Callbacks<0>::log : &Callbacks<1>::log;
            return true;

        case RETRO_ENVIRONMENT_GET_RUMBLE_INTERFACE:
            static_cast<retro_rumble_interface*>(data)->set_rumble_state =
                index == 0 ? &Callbacks<0>::rumble : &Callbacks<1>::rumble;
            return true;

        case RETRO_ENVIRONMENT_SET_GEOMETRY:
            console.geometry = *static_cast<const retro_game_geometry*>(data);
            return index != shown || Environment::callback_environment(command, data);

        case RETRO_ENVIRONMENT_SET_SYSTEM_AV_INFO:
            console.geometry = static_cast<const retro_system_av_info*>(data)->geometry;
            return index != shown || Environment::callback_environment(command, data);

        case RETRO_ENVIRONMENT_SET_CONTROLLER_INFO:
        case RETRO_ENVIRONMENT_SET_INPUT_DESCRIPTORS:
        case RETRO_ENVIRONMENT_SET_MEMORY_MAPS:
            return true;

        default:
            return false;
    }
}

std::vector<uint8_t> LinkedCore::stateOf(unsigned index) {
    auto& core = *consoles[index].core;
    LinkHost::Entry entry(*host, index);
    std::vector<uint8_t> state(core.retro_serialize_size());
    if (!core.retro_serialize(state.data(), state.size())) state.clear();
    return state;
}

std::vector<uint8_t> LinkedCore::exportState() {
    if (stopped || !host) return {};
    Writer writer;
    writer.number(kStateMagic);
    for (unsigned i = 0; i < LINKED_CONSOLES; i++) {
        const auto state = stateOf(i);
        if (state.empty()) return {};
        writer.block(state);
        writer.block(saveMemory(i));
        writer.number(consoles[i].clock.seconds());
        writer.number(consoles[i].clock.fraction());
    }
    const auto wire = host->save();
    if (wire.empty()) return {};
    writer.block(wire);
    return writer.take();
}

bool LinkedCore::importState(const uint8_t* data, size_t size) {
    struct Part {
        const uint8_t* state;
        size_t stateSize;
        const uint8_t* save;
        size_t saveSize;
        int64_t seconds;
        int64_t fraction;
    };
    if (stopped || !host) return false;
    Reader reader(data, size);
    uint32_t magic = 0;
    if (!reader.number(magic) || magic != kStateMagic) return false;
    std::array<Part, LINKED_CONSOLES> parts {};
    for (unsigned i = 0; i < LINKED_CONSOLES; i++) {
        auto& part = parts[i];
        if (!reader.block(part.state, part.stateSize) || !reader.block(part.save, part.saveSize)) return false;
        if (!reader.number(part.seconds) || !reader.number(part.fraction)) return false;
        if (part.saveSize != consoles[i].core->retro_get_memory_size(RETRO_MEMORY_SAVE_RAM)) return false;
    }
    const uint8_t* wire = nullptr;
    size_t wireSize = 0;
    if (!reader.block(wire, wireSize) || !reader.isDone()) return false;

    if (!host->load(wire, wireSize)) return false;
    for (unsigned i = 0; i < LINKED_CONSOLES; i++) {
        {
            LinkHost::Entry entry(*host, i);
            if (!consoles[i].core->retro_unserialize(parts[i].state, parts[i].stateSize)) {
                stopped = true;
                return false;
            }
        }
        host->consoleLoaded(i);
        setSaveMemory(i, parts[i].save, parts[i].saveSize);
        consoles[i].clock.set(parts[i].seconds, parts[i].fraction);
    }
    frames = 0;
    saveChangedAt = -1;
    rememberSaves();
    return true;
}

void LinkedCore::rememberSaves() {
    for (unsigned i = 0; i < LINKED_CONSOLES; i++) consoles[i].knownSave = saveMemory(i);
}

bool LinkedCore::haveSavesChanged() {
    for (auto& console : consoles) {
        const void* save = console.core->retro_get_memory_data(RETRO_MEMORY_SAVE_RAM);
        const size_t size = console.core->retro_get_memory_size(RETRO_MEMORY_SAVE_RAM);
        if (!save) continue;
        if (size != console.knownSave.size() || memcmp(save, console.knownSave.data(), size) != 0) return true;
    }
    return false;
}

uint64_t LinkedCore::checksum() {
    Hash hash;
    if (!host) return hash.result();
    for (unsigned i = 0; i < LINKED_CONSOLES; i++) {
        auto state = stateOf(i);
        clearDeviceTime(state, "rtcbase");
        clearDeviceTime(state, "rtchalt");
        hash.add(state);
        hash.add(saveMemory(i));
        const int64_t clock[] = {consoles[i].clock.seconds(), consoles[i].clock.fraction()};
        if (hasClock(i)) hash.add(clock, sizeof clock);
    }
    return hash.result();
}

std::vector<uint8_t> LinkedCore::saveMemory(unsigned index) {
    if (index >= LINKED_CONSOLES || !consoles[index].loaded) return {};
    auto& core = *consoles[index].core;
    const auto* from = static_cast<const uint8_t*>(core.retro_get_memory_data(RETRO_MEMORY_SAVE_RAM));
    const size_t size = core.retro_get_memory_size(RETRO_MEMORY_SAVE_RAM);
    if (!from) return {};
    return {from, from + size};
}

bool LinkedCore::setSaveMemory(unsigned index, const uint8_t* data, size_t size) {
    if (index >= LINKED_CONSOLES || !consoles[index].loaded) return false;
    auto& core = *consoles[index].core;
    auto* into = core.retro_get_memory_data(RETRO_MEMORY_SAVE_RAM);
    if (!into || size > core.retro_get_memory_size(RETRO_MEMORY_SAVE_RAM)) return false;
    memcpy(into, data, size);
    return true;
}

bool LinkedCore::hasClock(unsigned index) const {
    return index < LINKED_CONSOLES && consoles[index].clock.isAttached();
}

uint64_t LinkedCore::clockStart(unsigned index) const {
    return hasClock(index) ? consoles[index].clock.adjusted(consoles[index].clockStart) : 0;
}

bool LinkedCore::setClockStart(unsigned index, uint64_t start) {
    if (!hasClock(index)) return false;
    auto& console = consoles[index];
    console.clockStart = start;
    console.clock.restart(start);
    return true;
}

}
