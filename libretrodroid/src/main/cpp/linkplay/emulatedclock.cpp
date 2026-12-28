#include "emulatedclock.h"

#include <time.h>
#include <unistd.h>

#include <cmath>

namespace libretrodroid {

namespace {

constexpr int64_t kSecond = 1000000000;

int64_t secondWithRoomFor(int64_t frameNanos) {
    timespec value {};
    clock_gettime(CLOCK_REALTIME, &value);
    const int64_t left = kSecond - value.tv_nsec;
    if (left > frameNanos) return value.tv_sec;
    usleep(static_cast<useconds_t>(left / 1000 + 1));
    return time(nullptr);
}

}

void EmulatedClock::attach(uint64_t* moment, double framesPerSecond) {
    startedAt = moment;
    frameNanos = framesPerSecond > 0 ? std::llround(kSecond / framesPerSecond) : 0;
    if (startedAt) restart(*startedAt);
}

void EmulatedClock::restart(uint64_t start) {
    elapsed = time(nullptr) - static_cast<int64_t>(start);
    nanos = 0;
    changed = 0;
}

void EmulatedClock::set(int64_t seconds, int64_t fraction) {
    elapsed = seconds;
    nanos = fraction;
}

void EmulatedClock::beforeFrame(int64_t expectedNanos) {
    if (!startedAt) return;
    now = secondWithRoomFor(expectedNanos);
    *startedAt = static_cast<uint64_t>(now - elapsed);
}

void EmulatedClock::afterFrame() {
    if (!startedAt) return;
    const int64_t read = now - static_cast<int64_t>(*startedAt);
    changed += read - elapsed;
    elapsed = read;
    nanos += frameNanos;
    while (nanos >= kSecond) {
        nanos -= kSecond;
        elapsed++;
    }
}

}
