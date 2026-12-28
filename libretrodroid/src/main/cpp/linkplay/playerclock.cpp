#include "playerclock.h"

#include <libretro.h>

#include <algorithm>
#include <array>

namespace libretrodroid {

namespace {

constexpr unsigned kConsoles = 2;

std::array<PlayerClock, kConsoles> clocks;

template <unsigned N>
bool startTime(retro_calendar_time* time) {
    *time = {};
    time->sec = clocks[N].seconds;
    time->utc_offset = clocks[N].utcOffset;
    return true;
}

bool noCurrentTime(retro_calendar_time*) { return false; }

bool noZone(retro_calendar_zone*) { return false; }

}

bool isPlayerClockRequest(unsigned command) {
    return command == RETRO_ENVIRONMENT_GET_CALENDAR_TIME_INTERFACE;
}

bool answerPlayerClockRequest(unsigned console, const std::optional<PlayerClock>& clock, void* data) {
    auto* wanted = static_cast<retro_calendar_time_interface*>(data);
    if (!clock || console >= kConsoles || !wanted || wanted->interface_version < 1) return false;
    clocks[console] = *clock;
    wanted->interface_version = 1;
    wanted->get_start_time = console == 0 ? &startTime<0> : &startTime<1>;
    wanted->get_current_time = &noCurrentTime;
    wanted->get_zone = &noZone;
    return true;
}

}
