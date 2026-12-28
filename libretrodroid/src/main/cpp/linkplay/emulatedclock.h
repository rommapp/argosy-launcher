#ifndef LIBRETRODROID_EMULATEDCLOCK_H
#define LIBRETRODROID_EMULATEDCLOCK_H

#include <cstdint>

namespace libretrodroid {

/**
 * Makes a cartridge clock follow emulated frames for a core that keeps only the moment the clock
 * started, as seconds since 1970, and reads the device's time for the rest.
 */
class EmulatedClock {
public:
    void attach(uint64_t* startedAt, double framesPerSecond);
    bool isAttached() const { return startedAt != nullptr; }

    int64_t seconds() const { return elapsed; }
    int64_t fraction() const { return nanos; }
    void set(int64_t seconds, int64_t fraction);
    void restart(uint64_t start);

    /**
     * Waits for the device's next second when a frame of [expectedNanos] wouldn't fit in this one.
     */
    void beforeFrame(int64_t expectedNanos);
    void afterFrame();

    /**
     * The start moment to keep for a clock that began at [start], with what the game changed.
     */
    uint64_t adjusted(uint64_t start) const { return start - static_cast<uint64_t>(changed); }

private:
    uint64_t* startedAt = nullptr;
    int64_t frameNanos = 0;
    int64_t elapsed = 0;
    int64_t nanos = 0;
    int64_t changed = 0;
    int64_t now = 0;
};

}

#endif
