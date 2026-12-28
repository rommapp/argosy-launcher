#ifndef LIBRETRODROID_LINKEDCORE_H
#define LIBRETRODROID_LINKEDCORE_H

#include <array>
#include <chrono>
#include <cstdint>
#include <map>
#include <memory>
#include <optional>
#include <string>
#include <vector>

#include "../core.h"
#include "emulatedclock.h"
#include "linkhost.h"
#include "playerclock.h"

namespace libretrodroid {

constexpr unsigned LINKED_CONSOLES = 2;

struct LinkedGames {
    std::string corePath;
    std::array<std::string, LINKED_CONSOLES> gamePaths;
    unsigned localConsole = 0;
    std::array<std::optional<PlayerClock>, LINKED_CONSOLES> clocks;
};

/**
 * Two consoles joined by a link cable, each on its own copy of a core, offered to the player as one
 * core. Controller port n plays console n. The player's picture and sound come from the shown
 * console. Its states, save memory, options and resets are only reachable through this class, so
 * nothing that handles a normal game can store or change them.
 */
class LinkedCore : public Core {
public:
    static void prepare(LinkedGames games);
    static std::unique_ptr<Core> takePrepared();

    static LinkedCore* current();

    explicit LinkedCore(LinkedGames games);
    ~LinkedCore() override;

    bool isConnected() const { return host && host->isConnected(); }
    bool hasStopped() const { return stopped; }
    void show(unsigned console);

    /**
     * Whether a copy of the core found no memory for generated code and interprets its game. Both
     * devices of a match must run the same way.
     */
    bool interpretsSome() const;

    /**
     * Gives both consoles another value for a core option, from the end of the next frame on.
     */
    void changeOption(const std::string& key, const std::string& value);

    std::vector<uint8_t> exportState();
    bool importState(const uint8_t* data, size_t size);
    uint64_t checksum();

    int64_t frameCount() const { return frames; }
    int64_t lastSaveChange() const { return saveChangedAt; }

    std::vector<uint8_t> saveMemory(unsigned console);
    bool setSaveMemory(unsigned console, const uint8_t* data, size_t size);
    bool hasClock(unsigned console) const;
    uint64_t clockStart(unsigned console) const;
    bool setClockStart(unsigned console, uint64_t start);

private:
    struct Console {
        std::unique_ptr<Core> core;
        std::vector<uint8_t> rom;
        std::vector<uint8_t> picture;
        unsigned width = 0;
        unsigned height = 0;
        size_t pitch = 0;
        bool freshPicture = false;
        std::vector<int16_t> sound;
        retro_game_geometry geometry {};
        EmulatedClock clock;
        uint64_t clockStart = 0;
        std::vector<uint8_t> knownSave;
        bool loaded = false;
        bool interprets = false;
        bool hasNewOptions = false;
    };

    struct Frontend {
        retro_video_refresh_t video = nullptr;
        retro_audio_sample_batch_t audio = nullptr;
        retro_input_poll_t poll = nullptr;
        retro_input_state_t input = nullptr;
    };

    template <unsigned N> struct Callbacks;

    void bindFrontend();
    bool loadGames();
    template <unsigned N> bool loadConsole();
    void unloadGames();
    void run();
    void expectFrameLike(std::chrono::nanoseconds last);
    bool environment(unsigned console, unsigned command, void* data);
    std::vector<uint8_t> stateOf(unsigned console);
    void rememberSaves();
    bool haveSavesChanged();

    LinkedGames games;
    Frontend frontend;
    std::unique_ptr<LinkHost> host;
    std::array<Console, LINKED_CONSOLES> consoles;
    std::map<std::string, std::string> changedOptions;
    unsigned shown;
    int64_t frames = 0;
    int64_t saveChangedAt = -1;
    int64_t expectedFrameNanos = 0;
    bool stopped = false;
};

}

#endif
