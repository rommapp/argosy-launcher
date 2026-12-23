#include "fpssync.h"

#include <cmath>
#include <cstdio>
#include <cstdlib>

using libretrodroid::FPSSync;

static int failures = 0;

static void expectRate(const char* name, FPSSync& sync, double coreRate, long expected) {
    long actual = std::lround(coreRate * sync.getTimeStretchFactor());
    bool passed = actual == expected;
    if (!passed) failures++;
    printf("%s %s: %ld, expected %ld\n", passed ? "PASS" : "FAIL", name, actual, expected);
}

int main() {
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
