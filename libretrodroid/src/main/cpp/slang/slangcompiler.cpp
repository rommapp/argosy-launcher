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

#include "slangcompiler.h"

#include <exception>

#include <spirv_glsl.hpp>

#include "slangglslang.h"
#include "../log.h"

namespace libretrodroid {

namespace {

std::string indexedName(const char* prefix, uint32_t index) {
    return std::string(prefix) + std::to_string(index);
}

void renameStageVariables(
    spirv_cross::CompilerGLSL& compiler,
    const spirv_cross::SmallVector<spirv_cross::Resource>& resources,
    const char* prefix
) {
    for (const auto& resource : resources) {
        uint32_t location = compiler.get_decoration(resource.id, spv::DecorationLocation);
        compiler.set_name(resource.id, indexedName(prefix, location));
        compiler.unset_decoration(resource.id, spv::DecorationLocation);
    }
}

void renamePushConstants(
    spirv_cross::CompilerGLSL& compiler,
    const spirv_cross::ShaderResources& resources,
    const char* instance,
    const char* type
) {
    for (const auto& resource : resources.push_constant_buffers) {
        compiler.set_name(resource.id, instance);
        compiler.set_name(resource.base_type_id, type);
    }
}

void renameUniformBuffers(
    spirv_cross::CompilerGLSL& compiler,
    const spirv_cross::ShaderResources& resources,
    const char* instance,
    const char* type
) {
    for (const auto& resource : resources.uniform_buffers) {
        compiler.set_name(resource.id, instance);
        compiler.set_name(resource.base_type_id, type);
        compiler.unset_decoration(resource.id, spv::DecorationDescriptorSet);
        compiler.unset_decoration(resource.id, spv::DecorationBinding);
    }
}

bool crossCompile(
    const std::vector<uint32_t>& vertexSpirv,
    const std::vector<uint32_t>& fragmentSpirv,
    const SlangPassContext& context,
    unsigned glslVersion,
    SlangProgram& out
) {
    spirv_cross::CompilerGLSL vertexCompiler(vertexSpirv);
    spirv_cross::CompilerGLSL fragmentCompiler(fragmentSpirv);

    spirv_cross::CompilerGLSL::Options options;
    options.es = true;
    options.version = glslVersion;
    options.fragment.default_float_precision = spirv_cross::CompilerGLSL::Options::Precision::Highp;
    options.fragment.default_int_precision = spirv_cross::CompilerGLSL::Options::Precision::Highp;
    options.enable_420pack_extension = false;
    vertexCompiler.set_common_options(options);
    fragmentCompiler.set_common_options(options);

    auto vertexResources = vertexCompiler.get_shader_resources();
    auto fragmentResources = fragmentCompiler.get_shader_resources();

    out.reflection = SlangReflection {};
    out.reflection.passNumber = context.passNumber;
    out.reflection.textureSemanticMap = &context.textureSemanticMap;
    out.reflection.textureSemanticUniformMap = &context.textureSemanticUniformMap;
    out.reflection.semanticMap = &context.semanticMap;
    bool reflected = slangReflect(vertexCompiler, fragmentCompiler, vertexResources, fragmentResources, &out.reflection);
    out.reflection.textureSemanticMap = nullptr;
    out.reflection.textureSemanticUniformMap = nullptr;
    out.reflection.semanticMap = nullptr;
    if (!reflected) {
        LOGE("[Slang] Failed to reflect SPIR-V. Resource usage is inconsistent with expectations");
        return false;
    }

    out.attributeLocations.clear();
    for (const auto& input : vertexResources.stage_inputs) {
        out.attributeLocations.push_back(vertexCompiler.get_decoration(input.id, spv::DecorationLocation));
    }

    renameStageVariables(vertexCompiler, vertexResources.stage_inputs, "RARCH_ATTRIBUTE_");
    renameStageVariables(vertexCompiler, vertexResources.stage_outputs, "RARCH_VARYING_");
    renameStageVariables(fragmentCompiler, fragmentResources.stage_inputs, "RARCH_VARYING_");

    renamePushConstants(vertexCompiler, vertexResources, "RARCH_PUSH_VERTEX_INSTANCE", "RARCH_PUSH_VERTEX");
    renameUniformBuffers(vertexCompiler, vertexResources, "RARCH_UBO_VERTEX_INSTANCE", "RARCH_UBO_VERTEX");
    renamePushConstants(fragmentCompiler, fragmentResources, "RARCH_PUSH_FRAGMENT_INSTANCE", "RARCH_PUSH_FRAGMENT");
    renameUniformBuffers(fragmentCompiler, fragmentResources, "RARCH_UBO_FRAGMENT_INSTANCE", "RARCH_UBO_FRAGMENT");

    out.textureBindings.clear();
    for (const auto& image : fragmentResources.sampled_images) {
        uint32_t binding = fragmentCompiler.get_decoration(image.id, spv::DecorationBinding);
        fragmentCompiler.set_name(image.id, indexedName("RARCH_TEXTURE_", binding));
        fragmentCompiler.unset_decoration(image.id, spv::DecorationDescriptorSet);
        fragmentCompiler.unset_decoration(image.id, spv::DecorationBinding);
        out.textureBindings.push_back(binding);
    }

    out.vertex = vertexCompiler.compile();
    out.fragment = fragmentCompiler.compile();
    return true;
}

}

bool slangBuildContext(
    unsigned passNumber,
    const std::vector<std::string>& aliases,
    const std::vector<std::string>& textureNames,
    const std::vector<std::string>& parameterNames,
    SlangPassContext& context
) {
    context.passNumber = passNumber;

    for (size_t j = 0; j < aliases.size(); ++j) {
        const auto& alias = aliases[j];
        if (alias.empty()) continue;
        auto index = static_cast<unsigned>(j);
        SlangTextureSemanticMap output { SlangTextureSemantic::PASS_OUTPUT, index };
        SlangTextureSemanticMap feedback { SlangTextureSemantic::PASS_FEEDBACK, index };
        bool unique = slangSetUniqueMap(context.textureSemanticMap, alias, output)
            && slangSetUniqueMap(context.textureSemanticUniformMap, alias + "Size", output)
            && slangSetUniqueMap(context.textureSemanticMap, alias + "Feedback", feedback)
            && slangSetUniqueMap(context.textureSemanticUniformMap, alias + "FeedbackSize", feedback);
        if (!unique) {
            LOGE("[Slang] Pass alias %s names more than one texture", alias.c_str());
            return false;
        }
    }

    for (size_t k = 0; k < textureNames.size(); ++k) {
        const auto& name = textureNames[k];
        SlangTextureSemanticMap user { SlangTextureSemantic::USER, static_cast<unsigned>(k) };
        bool unique = slangSetUniqueMap(context.textureSemanticMap, name, user)
            && slangSetUniqueMap(context.textureSemanticUniformMap, name + "Size", user);
        if (!unique) {
            LOGE("[Slang] Lookup texture %s names more than one texture", name.c_str());
            return false;
        }
    }

    for (size_t i = 0; i < parameterNames.size(); ++i) {
        SlangSemanticMap parameter { SlangSemantic::FLOAT_PARAMETER, static_cast<unsigned>(i) };
        if (!slangSetUniqueMap(context.semanticMap, parameterNames[i], parameter)) {
            LOGE("[Slang] Parameter %s is declared twice", parameterNames[i].c_str());
            return false;
        }
    }
    return true;
}

bool slangCompilePass(
    const std::string& vertexSource,
    const std::string& fragmentSource,
    const SlangPassContext& context,
    unsigned glslVersion,
    SlangProgram& out
) {
    std::vector<uint32_t> vertexSpirv;
    std::vector<uint32_t> fragmentSpirv;
    if (!slangCompileSpirv(vertexSource, SlangStage::VERTEX, vertexSpirv)) {
        LOGE("[Slang] Failed to compile vertex shader stage of pass %u", context.passNumber);
        return false;
    }
    if (!slangCompileSpirv(fragmentSource, SlangStage::FRAGMENT, fragmentSpirv)) {
        LOGE("[Slang] Failed to compile fragment shader stage of pass %u", context.passNumber);
        return false;
    }

    try {
        return crossCompile(vertexSpirv, fragmentSpirv, context, glslVersion, out);
    } catch (const std::exception& e) {
        LOGE("[Slang] SPIRV-Cross threw exception: %s", e.what());
        return false;
    }
}

}
