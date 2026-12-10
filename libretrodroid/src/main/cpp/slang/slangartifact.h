/*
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

#ifndef LIBRETRODROID_SLANGARTIFACT_H
#define LIBRETRODROID_SLANGARTIFACT_H

#include <cstdint>
#include <vector>

#include "slangcompiler.h"

namespace libretrodroid {

/**
 * Identifies the compiler and artifact layout. Every compiled artifact cached on disk is keyed by
 * it, so changing either the vendored compilers or [slangSerialize] needs a new value.
 */
constexpr const char* SLANG_COMPILER_VERSION = "glslang-16.6.0;spirv-cross-vulkan-sdk-1.4.357.0;artifact-1";

/**
 * [program] as bytes: both GLSL ES sources, attribute locations, texture bindings and the
 * reflection without GL locations. Readable only by a build with the same [SLANG_COMPILER_VERSION].
 */
std::vector<uint8_t> slangSerialize(const SlangProgram& program);

/**
 * Reads [bytes] written by [slangSerialize] into [out]. Returns false for anything else.
 */
bool slangDeserialize(const std::vector<uint8_t>& bytes, SlangProgram& out);

}

#endif
