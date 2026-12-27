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

#include <algorithm>
#include <cmath>
#include "fpssync.h"
#ifdef HOST_BUILD
#include "tests/log_host.h"
#else
#include "log.h"
#endif

namespace libretrodroid {

unsigned FPSSync::advanceFrames() {
    return advanceFrames(std::chrono::steady_clock::now());
}

unsigned FPSSync::advanceFrames(TimePoint now) {
    if (lastFrame == MIN_TIME) {
        start(now);
    }

    if (screenSetsPace()) {
        lastFrame = std::max(lastFrame + screenPacedInterval(), now);
        return 1;
    }

    if (useVSync) {
        lastFrame = lastFrame + sampleInterval;
        return 1;
    }

    auto frames = std::max((now - lastFrame) / sampleInterval, (long long) 1);
    lastFrame = lastFrame + sampleInterval * frames;

    return frames;
}

FPSSync::FPSSync(double contentRefreshRate, double screenRefreshRate, bool forceSoftwareTiming) {
    this->contentRefreshRate = contentRefreshRate;
    this->screenRefreshRate = screenRefreshRate;
    this->forceSoftwareTiming = forceSoftwareTiming;
    this->useVSync = shouldUseVSync();
    this->sampleInterval = std::chrono::microseconds((long) ((1000000L / contentRefreshRate)));
    reset();
}

double FPSSync::gameRefreshRate() const {
    return blackFrameInsertion ? screenRefreshRate / 2.0 : screenRefreshRate;
}

bool FPSSync::matchesScreen() const {
    return std::abs(contentRefreshRate - gameRefreshRate()) < FPS_TOLERANCE;
}

bool FPSSync::shouldUseVSync() const {
    return !forceSoftwareTiming && (blackFrameInsertion || matchesScreen());
}

bool FPSSync::screenSetsPace() const {
    double speedChange = std::abs(gameRefreshRate() / contentRefreshRate - 1.0);
    return useVSync && speedChange < SCREEN_PACED_MAX_SPEED_CHANGE;
}

Duration FPSSync::screenPacedInterval() const {
    return Duration((long) (1000000.0 / gameRefreshRate() * SCREEN_PACED_MARGIN));
}

void FPSSync::start(TimePoint now) {
    LOGI("Starting game with fps %f on a screen with refresh rate %f. Using vsync: %d", contentRefreshRate, screenRefreshRate, useVSync);
    lastFrame = now;
}

void FPSSync::reset() {
    lastFrame = MIN_TIME;
}

double FPSSync::getTimeStretchFactor() {
    return useVSync && matchesScreen() ? contentRefreshRate / gameRefreshRate() : 1.0;
}

void FPSSync::wait() {
    auto now = std::chrono::steady_clock::now();
    auto delta = std::chrono::duration_cast<std::chrono::milliseconds>(lastFrame - now).count();
    if (delta > 1000) {
        LOGI("FPSSync::wait: lastFrame is %lldms in the future, resetting", (long long)delta);
        lastFrame = now;
    }
    std::this_thread::sleep_until(lastFrame);
}

void FPSSync::setBlackFrameInsertion(bool enabled) {
    blackFrameInsertion = enabled;
    useVSync = shouldUseVSync();
    reset();
}

void FPSSync::updateContentRefreshRate(double newContentRefreshRate) {
    LOGI("Updating content refresh rate from %f to %f", contentRefreshRate, newContentRefreshRate);
    contentRefreshRate = newContentRefreshRate;
    sampleInterval = std::chrono::microseconds((long) ((1000000L / contentRefreshRate)));
    useVSync = shouldUseVSync();
    reset();
}

} //namespace libretrodroid
