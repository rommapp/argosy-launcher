add_library(linkhost STATIC
        libretro-link/link_bus.c
        libretro-link/link_sched.c
        libretro-link/libco.c
        libretro-link/memmap.c
        linkhost.cpp
        playerclock.cpp
)

target_include_directories(linkhost BEFORE PRIVATE libretro-link/include)

target_compile_definitions(linkhost PRIVATE _GNU_SOURCE HAVE_POSIX_MEMALIGN=1 HAVE_MMAP)

target_compile_options(linkhost PRIVATE -O2)

set_target_properties(linkhost PROPERTIES
        POSITION_INDEPENDENT_CODE ON
        C_VISIBILITY_PRESET hidden
        CXX_VISIBILITY_PRESET hidden
)
