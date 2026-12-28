#ifndef LIBRETRODROID_LINKHOST_H
#define LIBRETRODROID_LINKHOST_H

#include <cstddef>
#include <cstdint>
#include <vector>

struct link_bus;
struct link_sched;

namespace libretrodroid {

/**
 * Runs several consoles in step on the calling thread and carries what they send over their link
 * cable or wireless adapter. Every call belongs on one thread.
 */
class LinkHost {
public:
    using Run = void (*)(void* user);

    explicit LinkHost(unsigned consoles);
    ~LinkHost();
    LinkHost(const LinkHost&) = delete;
    LinkHost& operator=(const LinkHost&) = delete;

    bool addConsole(Run run, void* user);

    /**
     * Held while a console's own functions are called outside [runFrame].
     */
    class Entry {
    public:
        Entry(LinkHost& host, unsigned console);
        ~Entry();
        Entry(const Entry&) = delete;
        Entry& operator=(const Entry&) = delete;

    private:
        LinkHost& host;
    };

    static bool isLinkRequest(unsigned command);
    bool answerLinkRequest(unsigned console, void* data);

    /**
     * Runs one frame of every console, or returns false once they can't continue together.
     */
    bool runFrame();
    bool isConnected() const { return connected; }

    std::vector<uint8_t> save() const;
    bool load(const uint8_t* data, size_t size);
    void consoleLoaded(unsigned console);

private:
    void connectCable();

    link_bus* bus;
    link_sched* scheduler;
    std::vector<std::vector<unsigned>> cablePorts;
    bool wireless = false;
    bool connected = false;
};

}

#endif
