#include "linkhost.h"

#include <libretro.h>
#include <link/link_bus.h>
#include <link/link_sched.h>

#include <new>

namespace libretrodroid {

LinkHost::LinkHost(unsigned consoles) : bus(link_bus_new(consoles)), scheduler(nullptr), cablePorts(consoles) {
    if (bus) scheduler = link_sched_new(bus);
    if (!scheduler) {
        if (bus) link_bus_free(bus);
        throw std::bad_alloc();
    }
}

LinkHost::~LinkHost() {
    link_sched_free(scheduler);
    link_bus_free(bus);
}

bool LinkHost::addConsole(Run run, void* user) {
    return link_sched_add(scheduler, run, user, 0) >= 0;
}

LinkHost::Entry::Entry(LinkHost& host, unsigned console) : host(host) {
    link_sched_enter(host.scheduler, console);
}

LinkHost::Entry::~Entry() {
    link_sched_leave(host.scheduler);
}

bool LinkHost::isLinkRequest(unsigned command) {
    return command == RETRO_ENVIRONMENT_GET_LINK_INTERFACE;
}

bool LinkHost::answerLinkRequest(unsigned console, void* data) {
    const auto* request = static_cast<const retro_link_interface*>(data);
    if (!request || console >= cablePorts.size()) return false;
    auto& ports = cablePorts[console];
    ports.clear();
    for (auto port = request->ports; port && *port; ++port) {
        if ((*port)->flags & RETRO_LINK_PORT_SHARED_MEDIUM) wireless = true;
        else ports.push_back((*port)->port);
    }
    return link_sched_environment(scheduler, data);
}

void LinkHost::connectCable() {
    if (connected) return;
    bool joined = cablePorts.size() > 1;
    for (unsigned i = 0; joined && i + 1 < cablePorts.size(); i++) {
        joined = !cablePorts[i].empty() && !cablePorts[i + 1].empty()
            && link_bus_cable(bus, i, cablePorts[i].front(), i + 1, cablePorts[i + 1].front());
    }
    connected = joined || wireless;
}

bool LinkHost::runFrame() {
    if (link_sched_run_frame(scheduler) != LINK_SCHED_FRAME_DONE) return false;
    connectCable();
    return true;
}

std::vector<uint8_t> LinkHost::save() const {
    std::vector<uint8_t> state(link_bus_save_size(bus));
    if (!link_bus_save(bus, state.data(), state.size())) state.clear();
    return state;
}

bool LinkHost::load(const uint8_t* data, size_t size) {
    return link_bus_load(bus, data, size);
}

void LinkHost::consoleLoaded(unsigned console) {
    link_bus_renumbered(bus, console);
}

}
