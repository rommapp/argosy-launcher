#ifndef LIBRETRODROID_PLAYERCLOCK_H
#define LIBRETRODROID_PLAYERCLOCK_H

#include <cstdint>
#include <optional>

namespace libretrodroid {

/**
 * The time of one console's player as a match begins: seconds since 1970 in UTC, and how many
 * seconds the player's local time is ahead of UTC.
 */
struct PlayerClock {
    int64_t seconds = 0;
    int32_t utcOffset = 0;
};

bool isPlayerClockRequest(unsigned command);

/**
 * Answers the core of [console], 0 or 1, with [clock] for as long as it is loaded. False without one.
 */
bool answerPlayerClockRequest(unsigned console, const std::optional<PlayerClock>& clock, void* data);

}

#endif
