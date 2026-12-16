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

#ifndef LIBRETRODROID_SLANGCOMPILER_H
#define LIBRETRODROID_SLANGCOMPILER_H

#include <string>
#include <vector>

#include "slangreflection.h"

namespace libretrodroid {

/**
 * The names one pass resolves semantics through: pass aliases and lookup textures for textures and
 * their sizes, parameter ids for floats. [passNumber] is the pass's index in the chain.
 */
struct SlangPassContext {
    unsigned passNumber = 0;
    SlangTextureNameMap textureSemanticMap;
    SlangTextureNameMap textureSemanticUniformMap;
    SlangUniformNameMap semanticMap;
};

/**
 * Builds [context] for pass [passNumber] the way RetroArch's GL core driver maps names: every
 * non-empty entry of [aliases] (one per chain pass) names its pass output, size, feedback and
 * feedback size; [textureNames] (the pass's lookup textures in order) name user textures and their
 * sizes; [parameterNames] name float parameters. Returns false, logged, when a name repeats.
 */
bool slangBuildContext(
    unsigned passNumber,
    const std::vector<std::string>& aliases,
    const std::vector<std::string>& textureNames,
    const std::vector<std::string>& parameterNames,
    SlangPassContext& context
);

/**
 * One slang pass cross-compiled for GLES the way RetroArch's GL core driver does it. Vertex inputs
 * are named RARCH_ATTRIBUTE_<location>, samplers RARCH_TEXTURE_<binding>, the uniform buffer blocks
 * RARCH_UBO_VERTEX and RARCH_UBO_FRAGMENT, and push constants become the plain uniform structs
 * RARCH_PUSH_VERTEX_INSTANCE and RARCH_PUSH_FRAGMENT_INSTANCE whose members keep their names.
 */
struct SlangProgram {
    std::string vertex;
    std::string fragment;
    SlangReflection reflection;
    std::vector<unsigned> attributeLocations;
    std::vector<unsigned> textureBindings;
};

/**
 * Compiles the preprocessed [vertexSource] and [fragmentSource] of one pass to SPIR-V, reflects them
 * against [context] and emits GLSL ES at [glslVersion]. Returns false, with the reason logged, when
 * any step fails. Needs no GL context.
 */
bool slangCompilePass(
    const std::string& vertexSource,
    const std::string& fragmentSource,
    const SlangPassContext& context,
    unsigned glslVersion,
    SlangProgram& out
);

}

#endif
