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

#ifndef LIBRETRODROID_SLANGGLSLANG_H
#define LIBRETRODROID_SLANGGLSLANG_H

#include <cstdint>
#include <string>
#include <vector>

namespace libretrodroid {

enum class SlangStage { VERTEX, FRAGMENT };

/**
 * Compiles one stage of a preprocessed slang file to SPIR-V with glslang under Vulkan rules, with the
 * resource limits and message flags of RetroArch's glslang::compile_spirv. Returns false and logs
 * glslang's messages when the source does not compile.
 */
bool slangCompileSpirv(const std::string& source, SlangStage stage, std::vector<uint32_t>& spirv);

}

#endif
