#include "corelibrary.h"

#include <android/dlext.h>
#include <dlfcn.h>
#include <link.h>
#include <sys/mman.h>
#include <unistd.h>

#include <algorithm>
#include <cstdint>
#include <cstdlib>
#include <stdexcept>

namespace libretrodroid {

namespace {

constexpr size_t kRoomBytes = 96 * 1024 * 1024;

struct Room {
    uintptr_t start;
    uintptr_t end;
    uintptr_t libraryEnd;
};

int findLibraryEnd(dl_phdr_info* info, size_t, void* data) {
    auto* room = static_cast<Room*>(data);
    if (info->dlpi_addr < room->start || info->dlpi_addr >= room->end) return 0;
    for (size_t i = 0; i < info->dlpi_phnum; i++) {
        const auto& part = info->dlpi_phdr[i];
        if (part.p_type == PT_LOAD) room->libraryEnd = std::max<uintptr_t>(room->libraryEnd, info->dlpi_addr + part.p_vaddr + part.p_memsz);
    }
    return 1;
}

void freeBehindLibrary(uintptr_t start) {
    Room room {start, start + kRoomBytes, start};
    dl_iterate_phdr(findLibraryEnd, &room);
    const uintptr_t page = static_cast<uintptr_t>(sysconf(_SC_PAGESIZE)) - 1;
    const uintptr_t from = (room.libraryEnd + page) & ~page;
    if (from < room.end) munmap(reinterpret_cast<void*>(from), room.end - from);
}

void* reserve(size_t bytes) {
    return mmap(nullptr, bytes, PROT_NONE, MAP_PRIVATE | MAP_ANONYMOUS | MAP_NORESERVE, -1, 0);
}

#ifndef NDEBUG
constexpr size_t kCrowdedBytes = 320 * 1024 * 1024;

/**
 * How many more loads a test wants without free memory near the library, from LINK_PLAY_CROWDED.
 */
bool takeCrowdedLoad() {
    static int left = getenv("LINK_PLAY_CROWDED") ? atoi(getenv("LINK_PLAY_CROWDED")) : 0;
    return left > 0 && left-- > 0;
}
#else
constexpr size_t kCrowdedBytes = kRoomBytes;

bool takeCrowdedLoad() { return false; }
#endif

}

void* loadSeparateCore(const std::string& path) {
    const bool isCrowded = takeCrowdedLoad();
    const size_t bytes = isCrowded ? kCrowdedBytes : kRoomBytes;
    android_dlextinfo info {};
    info.flags = ANDROID_DLEXT_FORCE_LOAD;
    void* room = reserve(bytes);
    if (room != MAP_FAILED) {
        info.flags |= ANDROID_DLEXT_RESERVED_ADDRESS_HINT;
        info.reserved_addr = static_cast<uint8_t*>(room) + (isCrowded ? bytes / 2 : 0);
        info.reserved_size = isCrowded ? bytes / 2 : bytes;
    }
    void* library = android_dlopen_ext(path.c_str(), RTLD_LOCAL | RTLD_LAZY, &info);
    const char* error = library ? nullptr : dlerror();
    if (room != MAP_FAILED && !isCrowded) freeBehindLibrary(reinterpret_cast<uintptr_t>(room));
    if (!library) throw std::runtime_error(error ? error : "Cannot load the core");
    return library;
}

}
