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

#include "slangreflection.h"

#include <algorithm>
#include <cstdlib>
#include <cstring>

#include <spirv_cross.hpp>

#include "../log.h"

namespace libretrodroid {

namespace {

const char* const TEXTURE_SEMANTIC_NAMES[] = {
    "Original",
    "Source",
    "OriginalHistory",
    "PassOutput",
    "PassFeedback",
    "User",
};

const char* const TEXTURE_SEMANTIC_UNIFORM_NAMES[] = {
    "OriginalSize",
    "SourceSize",
    "OriginalHistorySize",
    "PassOutputSize",
    "PassFeedbackSize",
    "UserSize",
};

const char* const SEMANTIC_UNIFORM_NAMES[] = {
    "MVP",
    "OutputSize",
    "FinalViewportSize",
    "FrameCount",
    "FrameDirection",
    "FrameTimeDelta",
    "OriginalFPS",
    "Rotation",
    "OriginalAspect",
    "OriginalAspectRotated",
    "TotalSubFrames",
    "CurrentSubFrame",
};

constexpr int TEXTURE_SEMANTIC_COUNT = static_cast<int>(SlangTextureSemantic::COUNT);
constexpr int BASE_SEMANTIC_COUNT = static_cast<int>(SlangSemantic::BASE_COUNT);

SlangTextureSemantic nameToTextureSemanticArray(const std::string& name, const char* const* names, unsigned* index) {
    for (int i = 0; i < TEXTURE_SEMANTIC_COUNT; ++i) {
        auto semantic = static_cast<SlangTextureSemantic>(i);
        const char* candidate = names[i];
        if (slangTextureSemanticIsArray(semantic)) {
            size_t length = std::strlen(candidate);
            if (std::strncmp(candidate, name.c_str(), length) == 0) {
                *index = static_cast<unsigned>(std::strtoul(name.c_str() + length, nullptr, 0));
                return semantic;
            }
        } else if (name == candidate) {
            *index = 0;
            return semantic;
        }
    }
    return SlangTextureSemantic::INVALID;
}

SlangTextureSemantic nameToTextureSemantic(const SlangTextureNameMap& map, const std::string& name, unsigned* index) {
    auto found = map.find(name);
    if (found != map.end()) {
        *index = found->second.index;
        return found->second.semantic;
    }
    return nameToTextureSemanticArray(name, TEXTURE_SEMANTIC_NAMES, index);
}

SlangTextureSemantic uniformNameToTextureSemantic(const SlangTextureNameMap& map, const std::string& name, unsigned* index) {
    auto found = map.find(name);
    if (found != map.end()) {
        *index = found->second.index;
        return found->second.semantic;
    }
    return nameToTextureSemanticArray(name, TEXTURE_SEMANTIC_UNIFORM_NAMES, index);
}

SlangSemantic uniformNameToSemantic(const SlangUniformNameMap& map, const std::string& name, unsigned* index) {
    auto found = map.find(name);
    if (found != map.end()) {
        *index = found->second.index;
        return found->second.semantic;
    }
    *index = 0;
    for (int i = 0; i < BASE_SEMANTIC_COUNT; ++i) {
        if (name == SEMANTIC_UNIFORM_NAMES[i]) return static_cast<SlangSemantic>(i);
    }
    return SlangSemantic::INVALID;
}

template <typename T>
void resizeMinimum(T& vector, unsigned minimum) {
    if (vector.size() < minimum) vector.resize(minimum);
}

bool setUboTextureOffset(SlangReflection* reflection, SlangTextureSemantic semantic, unsigned index, size_t offset, bool pushConstant) {
    auto& metas = reflection->semanticTextures[static_cast<int>(semantic)];
    resizeMinimum(metas, index + 1);
    auto& meta = metas[index];
    bool& active = pushConstant ? meta.pushConstant : meta.uniform;
    size_t& activeOffset = pushConstant ? meta.pushConstantOffset : meta.uboOffset;
    if (active && activeOffset != offset) {
        LOGE("[Slang] Vertex and fragment have different offsets for same semantic %s #%u (%u vs. %u)",
             slangTextureSemanticUniformName(semantic), index, unsigned(activeOffset), unsigned(offset));
        return false;
    }
    active = true;
    activeOffset = offset;
    return true;
}

bool setUboFloatParameterOffset(SlangReflection* reflection, unsigned index, size_t offset, unsigned components, bool pushConstant) {
    resizeMinimum(reflection->semanticFloatParameters, index + 1);
    auto& meta = reflection->semanticFloatParameters[index];
    bool& active = pushConstant ? meta.pushConstant : meta.uniform;
    size_t& activeOffset = pushConstant ? meta.pushConstantOffset : meta.uboOffset;
    if (active && activeOffset != offset) {
        LOGE("[Slang] Vertex and fragment have different offsets for same parameter #%u (%u vs. %u)",
             index, unsigned(activeOffset), unsigned(offset));
        return false;
    }
    if (meta.numComponents != components && (meta.uniform || meta.pushConstant)) {
        LOGE("[Slang] Vertex and fragment have different components for same parameter #%u (%u vs. %u)",
             index, meta.numComponents, components);
        return false;
    }
    active = true;
    activeOffset = offset;
    meta.numComponents = components;
    return true;
}

bool setUboOffset(SlangReflection* reflection, SlangSemantic semantic, size_t offset, unsigned components, bool pushConstant) {
    auto& meta = reflection->semantics[static_cast<int>(semantic)];
    bool& active = pushConstant ? meta.pushConstant : meta.uniform;
    size_t& activeOffset = pushConstant ? meta.pushConstantOffset : meta.uboOffset;
    if (active && activeOffset != offset) {
        LOGE("[Slang] Vertex and fragment have different offsets for same semantic %s (%u vs. %u)",
             slangSemanticName(semantic), unsigned(activeOffset), unsigned(offset));
        return false;
    }
    if (meta.numComponents != components && (meta.uniform || meta.pushConstant)) {
        LOGE("[Slang] Vertex and fragment have different components for same semantic %s (%u vs. %u)",
             slangSemanticName(semantic), meta.numComponents, components);
        return false;
    }
    active = true;
    activeOffset = offset;
    meta.numComponents = components;
    return true;
}

bool isScalar(const spirv_cross::SPIRType& type, spirv_cross::SPIRType::BaseType base) {
    return type.basetype == base && type.vecsize == 1 && type.columns == 1;
}

bool validateTypeForSemantic(const spirv_cross::SPIRType& type, SlangSemantic semantic) {
    using Base = spirv_cross::SPIRType;
    if (!type.array.empty()) return false;
    if (type.basetype != Base::Float && type.basetype != Base::Int && type.basetype != Base::UInt) return false;

    switch (semantic) {
        case SlangSemantic::MVP:
            return type.basetype == Base::Float && type.vecsize == 4 && type.columns == 4;
        case SlangSemantic::FRAME_COUNT:
        case SlangSemantic::TOTAL_SUBFRAMES:
        case SlangSemantic::CURRENT_SUBFRAME:
        case SlangSemantic::FRAME_TIME_DELTA:
        case SlangSemantic::ROTATION:
            return isScalar(type, Base::UInt);
        case SlangSemantic::FRAME_DIRECTION:
            return isScalar(type, Base::Int);
        case SlangSemantic::ORIGINAL_FPS:
        case SlangSemantic::CORE_ASPECT:
        case SlangSemantic::CORE_ASPECT_ROT:
        case SlangSemantic::FLOAT_PARAMETER:
            return isScalar(type, Base::Float);
        default:
            break;
    }
    return type.basetype == Base::Float && type.vecsize == 4 && type.columns == 1;
}

bool validateTypeForTextureSemantic(const spirv_cross::SPIRType& type) {
    return type.array.empty() && type.basetype == spirv_cross::SPIRType::Float
        && type.vecsize == 4 && type.columns == 1;
}

bool addActiveBufferRanges(
    const spirv_cross::Compiler& compiler,
    const spirv_cross::Resource& resource,
    SlangReflection* reflection,
    bool pushConstant
) {
    auto ranges = compiler.get_active_buffer_ranges(resource.id);
    const auto& blockType = compiler.get_type(resource.base_type_id);

    for (const auto& range : ranges) {
        unsigned semanticIndex = 0;
        unsigned textureIndex = 0;
        const std::string& name = compiler.get_member_name(resource.base_type_id, range.index);
        const auto& type = compiler.get_type(blockType.member_types[range.index]);
        SlangSemantic semantic = uniformNameToSemantic(*reflection->semanticMap, name, &semanticIndex);
        SlangTextureSemantic textureSemantic =
            uniformNameToTextureSemantic(*reflection->textureSemanticUniformMap, name, &textureIndex);

        if (textureSemantic == SlangTextureSemantic::PASS_OUTPUT && textureIndex >= reflection->passNumber) {
            LOGE("[Slang] Non causal filter chain detected. Shader is trying to use output from pass #%u, but this shader is pass #%u",
                 textureIndex, reflection->passNumber);
            return false;
        }

        if (semantic != SlangSemantic::INVALID) {
            if (!validateTypeForSemantic(type, semantic)) {
                LOGE("[Slang] Underlying type of semantic %s is invalid", name.c_str());
                return false;
            }
            bool recorded = semantic == SlangSemantic::FLOAT_PARAMETER
                ? setUboFloatParameterOffset(reflection, semanticIndex, range.offset, type.vecsize, pushConstant)
                : setUboOffset(reflection, semantic, range.offset, type.vecsize * type.columns, pushConstant);
            if (!recorded) return false;
        } else if (textureSemantic != SlangTextureSemantic::INVALID) {
            if (!validateTypeForTextureSemantic(type)) {
                LOGE("[Slang] Underlying type of texture semantic %s is invalid", name.c_str());
                return false;
            }
            if (!setUboTextureOffset(reflection, textureSemantic, textureIndex, range.offset, pushConstant)) return false;
        } else {
            LOGE("[Slang] Unknown semantic found: %s", name.c_str());
            return false;
        }
    }
    return true;
}

size_t declaredSize(const spirv_cross::Compiler& compiler, const spirv_cross::Resource& resource) {
    return compiler.get_declared_struct_size(compiler.get_type(resource.base_type_id));
}

}

SlangReflection::SlangReflection() {
    for (int i = 0; i < TEXTURE_SEMANTIC_COUNT; ++i) {
        semanticTextures[i].resize(slangTextureSemanticIsArray(static_cast<SlangTextureSemantic>(i)) ? 0 : 1);
    }
}

bool slangTextureSemanticIsArray(SlangTextureSemantic semantic) {
    switch (semantic) {
        case SlangTextureSemantic::ORIGINAL_HISTORY:
        case SlangTextureSemantic::PASS_OUTPUT:
        case SlangTextureSemantic::PASS_FEEDBACK:
        case SlangTextureSemantic::USER:
            return true;
        default:
            return false;
    }
}

const char* slangSemanticName(SlangSemantic semantic) {
    int index = static_cast<int>(semantic);
    return index >= 0 && index < BASE_SEMANTIC_COUNT ? SEMANTIC_UNIFORM_NAMES[index] : "";
}

const char* slangTextureSemanticName(SlangTextureSemantic semantic) {
    int index = static_cast<int>(semantic);
    return index >= 0 && index < TEXTURE_SEMANTIC_COUNT ? TEXTURE_SEMANTIC_NAMES[index] : "";
}

const char* slangTextureSemanticUniformName(SlangTextureSemantic semantic) {
    int index = static_cast<int>(semantic);
    return index >= 0 && index < TEXTURE_SEMANTIC_COUNT ? TEXTURE_SEMANTIC_UNIFORM_NAMES[index] : "";
}

bool slangReflect(
    const spirv_cross::Compiler& vertexCompiler,
    const spirv_cross::Compiler& fragmentCompiler,
    const spirv_cross::ShaderResources& vertex,
    const spirv_cross::ShaderResources& fragment,
    SlangReflection* reflection
) {
    if (!vertex.sampled_images.empty() || !vertex.storage_buffers.empty() || !vertex.subpass_inputs.empty()
        || !vertex.storage_images.empty() || !vertex.atomic_counters.empty() || !fragment.storage_buffers.empty()
        || !fragment.subpass_inputs.empty() || !fragment.storage_images.empty() || !fragment.atomic_counters.empty()) {
        LOGE("[Slang] Invalid resource type detected");
        return false;
    }

    if (vertex.stage_inputs.size() != 2) {
        LOGE("[Slang] Vertex must have two attributes");
        return false;
    }
    if (fragment.stage_outputs.size() != 1) {
        LOGE("[Slang] Multiple render targets not supported");
        return false;
    }
    if (fragmentCompiler.get_decoration(fragment.stage_outputs[0].id, spv::DecorationLocation) != 0) {
        LOGE("[Slang] Render target must use location = 0");
        return false;
    }

    uint32_t locationMask = 0;
    for (const auto& input : vertex.stage_inputs) {
        locationMask |= 1U << vertexCompiler.get_decoration(input.id, spv::DecorationLocation);
    }
    if (locationMask != 0x3) {
        LOGE("[Slang] The two vertex attributes do not use location = 0 and location = 1");
        return false;
    }

    if (vertex.uniform_buffers.size() > 1 || fragment.uniform_buffers.size() > 1) {
        LOGE("[Slang] Each stage must use zero or one uniform buffer");
        return false;
    }
    if (vertex.push_constant_buffers.size() > 1 || fragment.push_constant_buffers.size() > 1) {
        LOGE("[Slang] Each stage must use zero or one push constant buffer");
        return false;
    }

    uint32_t vertexUbo = vertex.uniform_buffers.empty() ? 0 : uint32_t(vertex.uniform_buffers[0].id);
    uint32_t fragmentUbo = fragment.uniform_buffers.empty() ? 0 : uint32_t(fragment.uniform_buffers[0].id);
    uint32_t vertexPush = vertex.push_constant_buffers.empty() ? 0 : uint32_t(vertex.push_constant_buffers[0].id);
    uint32_t fragmentPush = fragment.push_constant_buffers.empty() ? 0 : uint32_t(fragment.push_constant_buffers[0].id);

    if ((vertexUbo && vertexCompiler.get_decoration(vertexUbo, spv::DecorationDescriptorSet) != 0)
        || (fragmentUbo && fragmentCompiler.get_decoration(fragmentUbo, spv::DecorationDescriptorSet) != 0)) {
        LOGE("[Slang] Resources must use descriptor set #0");
        return false;
    }

    unsigned vertexUboBinding = vertexUbo ? vertexCompiler.get_decoration(vertexUbo, spv::DecorationBinding) : -1U;
    unsigned fragmentUboBinding = fragmentUbo ? fragmentCompiler.get_decoration(fragmentUbo, spv::DecorationBinding) : -1U;
    bool hasUbo = vertexUbo || fragmentUbo;

    if (vertexUboBinding != -1U && fragmentUboBinding != -1U && vertexUboBinding != fragmentUboBinding) {
        LOGE("[Slang] Vertex and fragment uniform buffer must have same binding");
        return false;
    }

    unsigned uboBinding = vertexUboBinding != -1U ? vertexUboBinding : fragmentUboBinding;
    if (hasUbo && uboBinding >= SLANG_NUM_BINDINGS) {
        LOGE("[Slang] Binding %u is out of range", uboBinding);
        return false;
    }

    reflection->uboBinding = hasUbo ? uboBinding : 0;
    reflection->uboStageMask = 0;
    reflection->uboSize = 0;
    reflection->pushConstantSize = 0;
    reflection->pushConstantStageMask = 0;

    if (vertexUbo) {
        reflection->uboStageMask |= SLANG_STAGE_VERTEX_MASK;
        reflection->uboSize = std::max(reflection->uboSize, declaredSize(vertexCompiler, vertex.uniform_buffers[0]));
    }
    if (fragmentUbo) {
        reflection->uboStageMask |= SLANG_STAGE_FRAGMENT_MASK;
        reflection->uboSize = std::max(reflection->uboSize, declaredSize(fragmentCompiler, fragment.uniform_buffers[0]));
    }
    if (vertexPush) {
        reflection->pushConstantStageMask |= SLANG_STAGE_VERTEX_MASK;
        reflection->pushConstantSize = std::max(
            reflection->pushConstantSize, declaredSize(vertexCompiler, vertex.push_constant_buffers[0]));
    }
    if (fragmentPush) {
        reflection->pushConstantStageMask |= SLANG_STAGE_FRAGMENT_MASK;
        reflection->pushConstantSize = std::max(
            reflection->pushConstantSize, declaredSize(fragmentCompiler, fragment.push_constant_buffers[0]));
    }

    if (reflection->pushConstantSize > SLANG_MAX_PUSH_CONSTANT_SIZE) {
        LOGE("[Slang] Exceeded maximum size of 128 bytes for push constant buffer");
        return false;
    }

    if (vertexUbo && !addActiveBufferRanges(vertexCompiler, vertex.uniform_buffers[0], reflection, false)) return false;
    if (fragmentUbo && !addActiveBufferRanges(fragmentCompiler, fragment.uniform_buffers[0], reflection, false)) return false;
    if (vertexPush && !addActiveBufferRanges(vertexCompiler, vertex.push_constant_buffers[0], reflection, true)) return false;
    if (fragmentPush && !addActiveBufferRanges(fragmentCompiler, fragment.push_constant_buffers[0], reflection, true)) return false;

    uint32_t bindingMask = hasUbo ? 1U << uboBinding : 0;

    for (const auto& image : fragment.sampled_images) {
        unsigned arrayIndex = 0;
        unsigned set = fragmentCompiler.get_decoration(image.id, spv::DecorationDescriptorSet);
        unsigned binding = fragmentCompiler.get_decoration(image.id, spv::DecorationBinding);

        if (set != 0) {
            LOGE("[Slang] Resources must use descriptor set #0");
            return false;
        }
        if (binding >= SLANG_NUM_BINDINGS) {
            LOGE("[Slang] Binding %u is out of range", binding);
            return false;
        }
        if (bindingMask & (1U << binding)) {
            LOGE("[Slang] Binding %u is already in use", binding);
            return false;
        }
        bindingMask |= 1U << binding;

        SlangTextureSemantic semantic = nameToTextureSemantic(*reflection->textureSemanticMap, image.name, &arrayIndex);
        if (semantic == SlangTextureSemantic::PASS_OUTPUT && arrayIndex >= reflection->passNumber) {
            LOGE("[Slang] Non causal filter chain detected. Shader is trying to use output from pass #%u, but this shader is pass #%u",
                 arrayIndex, reflection->passNumber);
            return false;
        }
        if (semantic == SlangTextureSemantic::INVALID) {
            LOGE("[Slang] Texture name '%s' not found in semantic map", image.name.c_str());
            return false;
        }

        auto& metas = reflection->semanticTextures[static_cast<int>(semantic)];
        resizeMinimum(metas, arrayIndex + 1);
        auto& meta = metas[arrayIndex];
        meta.binding = binding;
        meta.stageMask = SLANG_STAGE_FRAGMENT_MASK;
        meta.texture = true;
    }

    return true;
}

}
