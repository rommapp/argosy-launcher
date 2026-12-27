#include "fpssync.h"

#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <cstdlib>

using libretrodroid::FPSSync;

static int failures = 0;
static const int64_t WAKE_DELAY_US = 100;

static void expectRate(const char* name, FPSSync& sync, double coreRate, long expected) {
    long actual = std::lround(coreRate * sync.getTimeStretchFactor());
    bool passed = actual == expected;
    if (!passed) failures++;
    printf("%s %s: %ld, expected %ld\n", passed ? "PASS" : "FAIL", name, actual, expected);
}

static int64_t micros(libretrodroid::TimePoint time) {
    return std::chrono::duration_cast<std::chrono::microseconds>(time.time_since_epoch()).count();
}

static void expectNoMissedRefresh(const char* name, FPSSync& sync, double screenRate, int refreshesPerFrame) {
    const double refresh = 1000000.0 / screenRate;
    int64_t next = 0;
    int64_t lastShown = -1;
    int missed = 0;
    for (int frame = 0; frame < 60 * 60; frame++) {
        auto now = libretrodroid::TimePoint(std::chrono::microseconds((int64_t) (next * refresh) + WAKE_DELAY_US));
        sync.advanceFrames(now);
        int64_t ready = std::max(micros(now), micros(sync.waitTarget()));
        int64_t shown = (int64_t) std::floor(ready / refresh) + 1;
        if (frame > 1 && shown - lastShown != refreshesPerFrame) missed++;
        lastShown = shown;
        next = shown + refreshesPerFrame - 1;
    }
    bool passed = missed == 0;
    if (!passed) failures++;
    printf("%s %s: %d missed refreshes in a minute\n", passed ? "PASS" : "FAIL", name, missed);
}

static void expectBackstop(const char* name, FPSSync& sync, double expectedRate) {
    int64_t now = 0;
    const int frames = 6000;
    for (int frame = 0; frame < frames; frame++) {
        sync.advanceFrames(libretrodroid::TimePoint(std::chrono::microseconds(now)));
        now = std::max(now, micros(sync.waitTarget()));
    }
    double rate = frames * 1000000.0 / now;
    bool passed = std::abs(rate - expectedRate) < 0.2;
    if (!passed) failures++;
    printf("%s %s: %.2f fps, expected %.2f\n", passed ? "PASS" : "FAIL", name, rate, expectedRate);
}

int main() {
    FPSSync slow120(59.817333, 120.000008);
    slow120.setBlackFrameInsertion(true);
    expectNoMissedRefresh("59.82 fps with black frames at 120 Hz", slow120, 120.000008, 2);

    FPSSync fastPanel(59.817333, 120.0);
    fastPanel.setBlackFrameInsertion(true);
    expectNoMissedRefresh("black frames on a panel a little faster than it says", fastPanel, 120.1, 2);

    FPSSync slow60(59.817333, 60.0);
    expectNoMissedRefresh("59.82 fps at 60 Hz", slow60, 60.0, 1);

    FPSSync fast60(60.0988, 60.0);
    expectNoMissedRefresh("60.10 fps at 60 Hz", fast60, 60.0, 1);

    FPSSync free60(59.817333, 60.0);
    expectBackstop("a screen that never holds a frame back", free60, 60.0);

    FPSSync free57(57.0, 60.0);
    expectBackstop("57 fps at 60 Hz keeps its own speed", free57, 57.0);

    FPSSync free50(50.0, 120.0);
    free50.setBlackFrameInsertion(true);
    expectBackstop("50 fps with black frames keeps its own speed", free50, 50.0);

    FPSSync plain60(59.82, 60.0);
    expectRate("60 Hz screen, no black frames", plain60, 44100, 43968);

    FPSSync plain120(59.82, 120.0);
    expectRate("120 Hz screen, no black frames", plain120, 44100, 44100);

    FPSSync black120(59.82, 120.0);
    black120.setBlackFrameInsertion(true);
    expectRate("120 Hz screen, black frames", black120, 44100, 43968);

    black120.setBlackFrameInsertion(false);
    expectRate("black frames switched off in game", black120, 44100, 44100);

    black120.setBlackFrameInsertion(true);
    black120.updateContentRefreshRate(60.0);
    expectRate("core changes its timing with black frames on", black120, 48000, 48000);

    black120.updateContentRefreshRate(50.0);
    expectRate("50 Hz game with black frames", black120, 44100, 44100);

    FPSSync black144(59.82, 144.0);
    black144.setBlackFrameInsertion(true);
    expectRate("144 Hz screen, black frames", black144, 44100, 44100);

    FPSSync software(59.82, 120.0, true);
    software.setBlackFrameInsertion(true);
    expectRate("software timing, black frames", software, 44100, 44100);

    return failures == 0 ? EXIT_SUCCESS : EXIT_FAILURE;
}
