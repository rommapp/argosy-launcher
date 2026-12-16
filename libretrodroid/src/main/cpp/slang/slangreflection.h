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

#ifndef LIBRETRODROID_SLANGREFLECTION_H
#define LIBRETRODROID_SLANGREFLECTION_H

#include <cstddef>
#include <cstdint>
#include <string>
#include <unordered_map>
#include <vector>

namespace spirv_cross {
class Compiler;
struct ShaderResources;
}

namespace libretrodroid {

/**
 * The texture semantics of RetroArch's slang format, numbered as in
 * gfx/drivers_shader/slang_reflection.h.
 */
enum class SlangTextureSemantic : int {
    ORIGINAL = 0,
    SOURCE = 1,
    ORIGINAL_HISTORY = 2,
    PASS_OUTPUT = 3,
    PASS_FEEDBACK = 4,
    USER = 5,
    COUNT = 6,
    INVALID = -1
};

/**
 * The uniform semantics of RetroArch's slang format, numbered as in
 * gfx/drivers_shader/slang_reflection.h.
 */
enum class SlangSemantic : int {
    MVP = 0,
    OUTPUT = 1,
    FINAL_VIEWPORT = 2,
    FRAME_COUNT = 3,
    FRAME_DIRECTION = 4,
    FRAME_TIME_DELTA = 5,
    ORIGINAL_FPS = 6,
    ROTATION = 7,
    CORE_ASPECT = 8,
    CORE_ASPECT_ROT = 9,
    TOTAL_SUBFRAMES = 10,
    CURRENT_SUBFRAME = 11,
    BASE_COUNT = 12,
    FLOAT_PARAMETER = 12,
    COUNT = 13,
    INVALID = -1
};

constexpr unsigned SLANG_NUM_BINDINGS = 16;
constexpr unsigned SLANG_STAGE_VERTEX_MASK = 1U << 0U;
constexpr unsigned SLANG_STAGE_FRAGMENT_MASK = 1U << 1U;
constexpr size_t SLANG_MAX_PUSH_CONSTANT_SIZE = 128;

struct SlangTextureSemanticMap {
    SlangTextureSemantic semantic = SlangTextureSemantic::INVALID;
    unsigned index = 0;
};

struct SlangSemanticMap {
    SlangSemantic semantic = SlangSemantic::INVALID;
    unsigned index = 0;
};

/**
 * Uniform locations of one reflected member in a linked GL program; -1 where the stage does not
 * use it.
 */
struct SlangLocation {
    int uboVertex = -1;
    int pushVertex = -1;
    int uboFragment = -1;
    int pushFragment = -1;
};

struct SlangTextureSemanticMeta {
    size_t uboOffset = 0;
    size_t pushConstantOffset = 0;
    unsigned binding = 0;
    uint32_t stageMask = 0;
    bool texture = false;
    bool uniform = false;
    bool pushConstant = false;
    SlangLocation location;
};

struct SlangSemanticMeta {
    size_t uboOffset = 0;
    size_t pushConstantOffset = 0;
    unsigned numComponents = 0;
    bool uniform = false;
    bool pushConstant = false;
    SlangLocation location;
};

using SlangTextureNameMap = std::unordered_map<std::string, SlangTextureSemanticMap>;
using SlangUniformNameMap = std::unordered_map<std::string, SlangSemanticMap>;

/**
 * What one pass's SPIR-V reads, as RetroArch's slang_reflect reports it: the uniform buffer and push
 * constant layout of every semantic and parameter, and the binding of every sampled texture.
 */
struct SlangReflection {
    SlangReflection();

    size_t uboSize = 0;
    size_t pushConstantSize = 0;
    unsigned uboBinding = 0;
    uint32_t uboStageMask = 0;
    uint32_t pushConstantStageMask = 0;

    std::vector<SlangTextureSemanticMeta> semanticTextures[static_cast<int>(SlangTextureSemantic::COUNT)];
    SlangSemanticMeta semantics[static_cast<int>(SlangSemantic::COUNT)];
    std::vector<SlangSemanticMeta> semanticFloatParameters;

    const SlangTextureNameMap* textureSemanticMap = nullptr;
    const SlangTextureNameMap* textureSemanticUniformMap = nullptr;
    const SlangUniformNameMap* semanticMap = nullptr;
    unsigned passNumber = 0;
};

/**
 * Adds [name] to [map] unless it is already there, as RetroArch's slang_set_unique_map does.
 */
template <typename T>
bool slangSetUniqueMap(std::unordered_map<std::string, T>& map, const std::string& name, const T& value) {
    if (map.find(name) != map.end()) return false;
    map[name] = value;
    return true;
}

bool slangTextureSemanticIsArray(SlangTextureSemantic semantic);

const char* slangSemanticName(SlangSemantic semantic);

const char* slangTextureSemanticName(SlangTextureSemantic semantic);

const char* slangTextureSemanticUniformName(SlangTextureSemantic semantic);

/**
 * Validates and records what [vertex] and [fragment] read into [reflection], whose maps and pass
 * number must be set. Returns false, with the reason logged, where RetroArch rejects the pass.
 */
bool slangReflect(
    const spirv_cross::Compiler& vertexCompiler,
    const spirv_cross::Compiler& fragmentCompiler,
    const spirv_cross::ShaderResources& vertex,
    const spirv_cross::ShaderResources& fragment,
    SlangReflection* reflection
);

}

#endif
