cmake_minimum_required(VERSION 3.13.2)
project(argosypad C)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_FLAGS "${CMAKE_C_FLAGS} -Wall -Wextra -Werror")

add_library(argosypad SHARED padshim.c)
target_link_libraries(argosypad log)
target_link_options(argosypad PRIVATE "-Wl,-z,max-page-size=16384")
