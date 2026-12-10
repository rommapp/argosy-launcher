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

#include "shaderpipeline.h"

#include <algorithm>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <cstring>

#include "log.h"
#include "slang/slangartifact.h"

namespace libretrodroid {

namespace {

const char* const NAME_PREFIXES[] = { "", "ruby" };

constexpr unsigned MAX_HISTORY = 63;
constexpr size_t MAX_TARGET_SETS = 2;

const GLfloat IDENTITY_MATRIX[16] = {
    1, 0, 0, 0,
    0, 1, 0, 0,
    0, 0, 1, 0,
    0, 0, 0, 1
};

const char* const COPY_VERTEX =
    "attribute vec4 vPosition;\n"
    "attribute vec2 vCoordinate;\n"
    "varying vec2 coords;\n"
    "void main() {\n"
    "  coords = vCoordinate;\n"
    "  gl_Position = vPosition;\n"
    "}\n";

const char* const COPY_FRAGMENT =
    "precision mediump float;\n"
    "uniform sampler2D texture;\n"
    "varying vec2 coords;\n"
    "void main() {\n"
    "  gl_FragColor = vec4(texture2D(texture, coords).rgb, 1.0);\n"
    "}\n";

GLuint compileShader(GLenum type, const char* source) {
    GLuint shader = glCreateShader(type);
    if (!shader) return 0;
    glShaderSource(shader, 1, &source, nullptr);
    glCompileShader(shader);
    GLint compiled = 0;
    glGetShaderiv(shader, GL_COMPILE_STATUS, &compiled);
    if (compiled) return shader;
    GLint length = 0;
    glGetShaderiv(shader, GL_INFO_LOG_LENGTH, &length);
    if (length > 0) {
        std::vector<char> log(length);
        glGetShaderInfoLog(shader, length, nullptr, log.data());
        LOGE("Could not compile shader %d:\n%s\n", type, log.data());
    }
    glDeleteShader(shader);
    return 0;
}

GLuint linkProgram(
    const char* vertexSource,
    const char* fragmentSource,
    const std::vector<std::pair<GLuint, std::string>>& attributeLocations = {}
) {
    GLuint vertex = compileShader(GL_VERTEX_SHADER, vertexSource);
    if (!vertex) return 0;
    GLuint fragment = compileShader(GL_FRAGMENT_SHADER, fragmentSource);
    if (!fragment) {
        glDeleteShader(vertex);
        return 0;
    }
    GLuint program = glCreateProgram();
    if (program) {
        glAttachShader(program, vertex);
        glAttachShader(program, fragment);
        for (const auto& attribute : attributeLocations) {
            glBindAttribLocation(program, attribute.first, attribute.second.c_str());
        }
        glLinkProgram(program);
        GLint linked = GL_FALSE;
        glGetProgramiv(program, GL_LINK_STATUS, &linked);
        if (linked != GL_TRUE) {
            GLint length = 0;
            glGetProgramiv(program, GL_INFO_LOG_LENGTH, &length);
            if (length > 0) {
                std::vector<char> log(length);
                glGetProgramInfoLog(program, length, nullptr, log.data());
                LOGE("Could not link program:\n%s\n", log.data());
            }
            glDeleteProgram(program);
            program = 0;
        }
    }
    glDeleteShader(vertex);
    glDeleteShader(fragment);
    return program;
}

std::string stripArraySuffix(const std::string& name) {
    auto bracket = name.find('[');
    return bracket == std::string::npos ? name : name.substr(0, bracket);
}

std::unordered_map<std::string, ShaderUniform> collectUniforms(GLuint program) {
    std::unordered_map<std::string, ShaderUniform> result;
    GLint count = 0;
    GLint maxLength = 0;
    glGetProgramiv(program, GL_ACTIVE_UNIFORMS, &count);
    glGetProgramiv(program, GL_ACTIVE_UNIFORM_MAX_LENGTH, &maxLength);
    std::vector<char> buffer(std::max(maxLength, 1));
    for (GLint i = 0; i < count; ++i) {
        GLsizei length = 0;
        GLint size = 0;
        GLenum type = 0;
        glGetActiveUniform(program, i, (GLsizei) buffer.size(), &length, &size, &type, buffer.data());
        std::string name = stripArraySuffix(std::string(buffer.data(), length));
        GLint location = glGetUniformLocation(program, name.c_str());
        if (location >= 0) result[name] = ShaderUniform { location, type };
    }
    return result;
}

std::unordered_map<std::string, GLint> collectAttributes(GLuint program) {
    std::unordered_map<std::string, GLint> result;
    GLint count = 0;
    GLint maxLength = 0;
    glGetProgramiv(program, GL_ACTIVE_ATTRIBUTES, &count);
    glGetProgramiv(program, GL_ACTIVE_ATTRIBUTE_MAX_LENGTH, &maxLength);
    std::vector<char> buffer(std::max(maxLength, 1));
    for (GLint i = 0; i < count; ++i) {
        GLsizei length = 0;
        GLint size = 0;
        GLenum type = 0;
        glGetActiveAttrib(program, i, (GLsizei) buffer.size(), &length, &size, &type, buffer.data());
        std::string name(buffer.data(), length);
        GLint location = glGetAttribLocation(program, name.c_str());
        if (location >= 0) result[name] = location;
    }
    return result;
}

ShaderUniform findUniform(const std::unordered_map<std::string, ShaderUniform>& uniforms, const std::string& name) {
    for (const char* prefix : NAME_PREFIXES) {
        auto found = uniforms.find(prefix + name);
        if (found != uniforms.end()) return found->second;
    }
    return {};
}

GLint findAttribute(const std::unordered_map<std::string, GLint>& attributes, const std::string& name) {
    for (const char* prefix : NAME_PREFIXES) {
        auto found = attributes.find(prefix + name);
        if (found != attributes.end()) return found->second;
    }
    return -1;
}

ShaderUniform firstUniform(
    const std::unordered_map<std::string, ShaderUniform>& uniforms,
    std::initializer_list<const char*> names
) {
    for (const char* name : names) {
        auto uniform = findUniform(uniforms, name);
        if (uniform.valid()) return uniform;
    }
    return {};
}

GLint firstAttribute(
    const std::unordered_map<std::string, GLint>& attributes,
    std::initializer_list<const char*> names
) {
    for (const char* name : names) {
        GLint attribute = findAttribute(attributes, name);
        if (attribute >= 0) return attribute;
    }
    return -1;
}

void setFloat(const ShaderUniform& uniform, float value) {
    if (!uniform.valid()) return;
    switch (uniform.type) {
        case GL_INT:
        case GL_BOOL:
            glUniform1i(uniform.location, static_cast<GLint>(value));
            break;
        case GL_UNSIGNED_INT:
            glUniform1ui(uniform.location, static_cast<GLuint>(std::max(value, 0.0F)));
            break;
        default:
            glUniform1f(uniform.location, value);
            break;
    }
}

void setInt(const ShaderUniform& uniform, long value) {
    if (!uniform.valid()) return;
    switch (uniform.type) {
        case GL_FLOAT:
            glUniform1f(uniform.location, static_cast<GLfloat>(value));
            break;
        case GL_UNSIGNED_INT:
            glUniform1ui(uniform.location, static_cast<GLuint>(std::max(value, 0L)));
            break;
        default:
            glUniform1i(uniform.location, static_cast<GLint>(value));
            break;
    }
}

void setVec2(const ShaderUniform& uniform, float x, float y) {
    if (!uniform.valid()) return;
    switch (uniform.type) {
        case GL_INT_VEC2:
            glUniform2i(uniform.location, static_cast<GLint>(x), static_cast<GLint>(y));
            break;
        case GL_UNSIGNED_INT_VEC2:
            glUniform2ui(uniform.location, static_cast<GLuint>(x), static_cast<GLuint>(y));
            break;
        case GL_FLOAT_VEC4:
            glUniform4f(uniform.location, x, y, x > 0 ? 1.0F / x : 0.0F, y > 0 ? 1.0F / y : 0.0F);
            break;
        default:
            glUniform2f(uniform.location, x, y);
            break;
    }
}

void setVec3(const ShaderUniform& uniform, const float* values) {
    if (uniform.valid()) glUniform3fv(uniform.location, 1, values);
}

GLenum toGlWrap(ShaderManager::Wrap wrap) {
    switch (wrap) {
        case ShaderManager::Wrap::REPEAT: return GL_REPEAT;
        case ShaderManager::Wrap::MIRRORED_REPEAT: return GL_MIRRORED_REPEAT;
        default: return GL_CLAMP_TO_EDGE;
    }
}

bool hasExtension(const char* name) {
    GLint count = 0;
    glGetIntegerv(GL_NUM_EXTENSIONS, &count);
    for (GLint i = 0; i < count; ++i) {
        auto extension = reinterpret_cast<const char*>(glGetStringi(GL_EXTENSIONS, static_cast<GLuint>(i)));
        if (extension != nullptr && std::strcmp(extension, name) == 0) return true;
    }
    return false;
}

GLenum minFilter(bool linear, bool mipmap) {
    if (!mipmap) return linear ? GL_LINEAR : GL_NEAREST;
    return linear ? GL_LINEAR_MIPMAP_LINEAR : GL_NEAREST_MIPMAP_NEAREST;
}

GLsizei mipLevels(unsigned width, unsigned height) {
    unsigned largest = std::max(width, height);
    GLsizei levels = 1;
    while (largest > 1) {
        largest >>= 1U;
        ++levels;
    }
    return levels;
}

float scaledSize(ShaderManager::ScaleType type, float scale, float input, float viewport, float original) {
    switch (type) {
        case ShaderManager::ScaleType::SOURCE: return input * scale;
        case ShaderManager::ScaleType::VIEWPORT: return viewport * scale;
        case ShaderManager::ScaleType::ABSOLUTE: return scale;
        case ShaderManager::ScaleType::ORIGINAL: return original * scale;
        default: return input;
    }
}

unsigned clampSize(float size, GLint maxSize) {
    long rounded = std::lround(size);
    return static_cast<unsigned>(std::clamp(rounded, 1L, static_cast<long>(std::max(maxSize, 1))));
}

GLenum slangFormat(const std::string& name) {
    static const std::unordered_map<std::string, GLenum> FORMATS = {
        { "R8_UNORM", GL_R8 },
        { "R8_SINT", GL_R8I },
        { "R8_UINT", GL_R8UI },
        { "R8G8_UNORM", GL_RG8 },
        { "R8G8_SINT", GL_RG8I },
        { "R8G8_UINT", GL_RG8UI },
        { "R8G8B8A8_UNORM", GL_RGBA8 },
        { "R8G8B8A8_SINT", GL_RGBA8I },
        { "R8G8B8A8_UINT", GL_RGBA8UI },
        { "R8G8B8A8_SRGB", GL_SRGB8_ALPHA8 },
        { "A2B10G10R10_UNORM_PACK32", GL_RGB10_A2 },
        { "A2B10G10R10_UINT_PACK32", GL_RGB10_A2UI },
        { "R16_UINT", GL_R16UI },
        { "R16_SINT", GL_R16I },
        { "R16_SFLOAT", GL_R16F },
        { "R16G16_UINT", GL_RG16UI },
        { "R16G16_SINT", GL_RG16I },
        { "R16G16_SFLOAT", GL_RG16F },
        { "R16G16B16A16_UINT", GL_RGBA16UI },
        { "R16G16B16A16_SINT", GL_RGBA16I },
        { "R16G16B16A16_SFLOAT", GL_RGBA16F },
        { "R32_UINT", GL_R32UI },
        { "R32_SINT", GL_R32I },
        { "R32_SFLOAT", GL_R32F },
        { "R32G32_UINT", GL_RG32UI },
        { "R32G32_SINT", GL_RG32I },
        { "R32G32_SFLOAT", GL_RG32F },
        { "R32G32B32A32_UINT", GL_RGBA32UI },
        { "R32G32B32A32_SINT", GL_RGBA32I },
        { "R32G32B32A32_SFLOAT", GL_RGBA32F },
    };
    auto found = FORMATS.find(name);
    return found == FORMATS.end() ? 0 : found->second;
}

constexpr size_t SLANG_UBO_RING_SIZE = 16;
constexpr GLuint SLANG_UBO_BINDING = 0;

std::array<float, 16> affineMatrix(const std::array<float, 12>& from, const std::array<float, 12>& to) {
    std::array<float, 16> matrix {};
    std::copy(std::begin(IDENTITY_MATRIX), std::end(IDENTITY_MATRIX), matrix.begin());
    float u0 = from[0], v0 = from[1], u1 = from[2], v1 = from[3], u2 = from[4], v2 = from[5];
    float det = (u1 - u0) * (v2 - v0) - (u2 - u0) * (v1 - v0);
    if (std::fabs(det) < 1e-6F) return matrix;
    auto solve = [&](float p0, float p1, float p2, float& a, float& b, float& t) {
        a = ((p1 - p0) * (v2 - v0) - (p2 - p0) * (v1 - v0)) / det;
        b = ((u1 - u0) * (p2 - p0) - (u2 - u0) * (p1 - p0)) / det;
        t = p0 - a * u0 - b * v0;
    };
    solve(to[0], to[2], to[4], matrix[0], matrix[4], matrix[12]);
    solve(to[1], to[3], to[5], matrix[1], matrix[5], matrix[13]);
    return matrix;
}

template <typename Meta>
void slangLocationName(GLuint program, const std::string& name, Meta& meta) {
    if (meta.uniform) {
        GLint vertex = glGetUniformLocation(program, ("RARCH_UBO_VERTEX_INSTANCE." + name).c_str());
        GLint fragment = glGetUniformLocation(program, ("RARCH_UBO_FRAGMENT_INSTANCE." + name).c_str());
        if (vertex >= 0) meta.location.uboVertex = vertex;
        if (fragment >= 0) meta.location.uboFragment = fragment;
    }
    if (meta.pushConstant) {
        GLint vertex = glGetUniformLocation(program, ("RARCH_PUSH_VERTEX_INSTANCE." + name).c_str());
        GLint fragment = glGetUniformLocation(program, ("RARCH_PUSH_FRAGMENT_INSTANCE." + name).c_str());
        if (vertex >= 0) meta.location.pushVertex = vertex;
        if (fragment >= 0) meta.location.pushFragment = fragment;
    }
}

template <typename Meta>
void slangLocationArray(GLuint program, const char* name, std::vector<Meta>& metas) {
    for (size_t i = 0; i < metas.size(); ++i) {
        slangLocationName(program, name + std::to_string(i), metas[i]);
    }
}

template <typename Meta, typename Value, typename Upload>
void slangWrite(std::vector<uint8_t>& ubo, const Meta& meta, const Value& value, Upload upload) {
    if (meta.uniform) {
        if (meta.location.uboVertex >= 0 || meta.location.uboFragment >= 0) {
            if (meta.location.uboVertex >= 0) upload(meta.location.uboVertex);
            if (meta.location.uboFragment >= 0) upload(meta.location.uboFragment);
        } else if (meta.uboOffset + sizeof(Value) <= ubo.size()) {
            std::memcpy(ubo.data() + meta.uboOffset, &value, sizeof(Value));
        }
    }
    if (meta.pushConstant) {
        if (meta.location.pushVertex >= 0) upload(meta.location.pushVertex);
        if (meta.location.pushFragment >= 0) upload(meta.location.pushFragment);
    }
}

template <typename Meta>
void slangVec4(std::vector<uint8_t>& ubo, const Meta& meta, float width, float height) {
    std::array<float, 4> value { width, height, 1.0F / width, 1.0F / height };
    slangWrite(ubo, meta, value, [&](GLint location) { glUniform4fv(location, 1, value.data()); });
}

void slangUint(std::vector<uint8_t>& ubo, const SlangSemanticMeta& meta, uint32_t value) {
    slangWrite(ubo, meta, value, [&](GLint location) { glUniform1ui(location, value); });
}

void slangInt(std::vector<uint8_t>& ubo, const SlangSemanticMeta& meta, int32_t value) {
    slangWrite(ubo, meta, value, [&](GLint location) { glUniform1i(location, value); });
}

void slangFloat(std::vector<uint8_t>& ubo, const SlangSemanticMeta& meta, float value) {
    slangWrite(ubo, meta, value, [&](GLint location) { glUniform1f(location, value); });
}

void slangMatrix(std::vector<uint8_t>& ubo, const SlangSemanticMeta& meta, const std::array<float, 16>& value) {
    slangWrite(ubo, meta, value, [&](GLint location) { glUniformMatrix4fv(location, 1, GL_FALSE, value.data()); });
}

}

ShaderPipeline::~ShaderPipeline() {
    release();
}

bool ShaderPipeline::load(const ShaderManager::Chain& newChain, int version) {
    release();
    glesVersion = version;
    chain = newChain;

    if (chain.passes.empty()) {
        LOGE("Shader chain has no passes");
        release();
        return false;
    }

    const auto& lastPass = chain.passes.back();
    if (lastPass.scaleTypeX != ShaderManager::ScaleType::NONE || lastPass.scaleTypeY != ShaderManager::ScaleType::NONE) {
        chain.passes.push_back(ShaderManager::passthroughPass());
    }

    feedbackPass = chain.feedbackPass;
    if (feedbackPass >= static_cast<int>(chain.passes.size()) - 1) {
        LOGW("Feedback pass %d has no framebuffer; Feedback samples the original frame", feedbackPass);
        feedbackPass = -1;
    }

    glGetIntegerv(GL_MAX_TEXTURE_IMAGE_UNITS, &maxTextureUnits);
    glGetIntegerv(GL_MAX_TEXTURE_SIZE, &maxTextureSize);

    copiesOriginal = std::any_of(chain.passes.begin(), chain.passes.end(), [](const auto& pass) { return pass.slang; });
    if (copiesOriginal && glesVersion < 3) {
        LOGE("Slang shaders need OpenGL ES 3");
        release();
        return false;
    }

    float32Framebuffers = glesVersion >= 3
        && hasExtension("GL_EXT_color_buffer_float")
        && hasExtension("GL_OES_texture_float_linear");

    programs.resize(chain.passes.size());
    for (size_t i = 0; i < chain.passes.size(); ++i) {
        if (!buildProgram(i, programs[i])) {
            LOGE("Shader pass %zu failed to compile", i);
            release();
            return false;
        }
    }

    if (glesVersion < 3 && (programs.size() > 1 || historyDepth > 0 || feedbackPass >= 0)) {
        LOGE("Multi-pass, history and feedback shaders need OpenGL ES 3");
        release();
        return false;
    }

    feedbackTargets.assign(chain.passes.size(), false);
    if (feedbackPass >= 0) feedbackTargets[feedbackPass] = true;
    for (const auto& program : programs) {
        if (!program.slang) continue;
        const auto& feedbacks = program.slang->reflection.semanticTextures[static_cast<int>(SlangTextureSemantic::PASS_FEEDBACK)];
        for (size_t i = 0; i < feedbacks.size() && i + 1 < chain.passes.size(); ++i) {
            if (feedbacks[i].texture) feedbackTargets[i] = true;
        }
    }

    createLutTextures();

    sensorUsage = 0;
    for (const auto& program : programs) {
        if (program.accelerometer.valid() || program.accelerometerRest.valid()) {
            sensorUsage |= SENSOR_ACCELEROMETER;
        }
        if (program.gyroscope.valid()) {
            sensorUsage |= SENSOR_ACCELEROMETER | SENSOR_GYROSCOPE;
        }
    }
    return true;
}

void ShaderPipeline::updateParameters(const ShaderManager::Chain& newChain) {
    size_t count = std::min(chain.passes.size(), newChain.passes.size());
    for (size_t i = 0; i < count; ++i) {
        if (chain.passes[i].parameters.size() == newChain.passes[i].parameters.size()) {
            chain.passes[i].parameters = newChain.passes[i].parameters;
        }
    }
}

bool ShaderPipeline::buildProgram(size_t passIndex, Program& out) {
    const auto& pass = chain.passes[passIndex];
    if (pass.slang) return buildSlangProgram(passIndex, out);
    out.program = linkProgram(pass.vertex.c_str(), pass.fragment.c_str());
    if (!out.program) return false;

    auto uniforms = collectUniforms(out.program);
    auto attributes = collectAttributes(out.program);

    out.position = firstAttribute(attributes, { "vPosition", "VertexCoord" });
    out.texCoord = firstAttribute(attributes, { "vCoordinate", "TexCoord" });
    out.color = findAttribute(attributes, "Color");
    out.lutTexCoord = findAttribute(attributes, "LUTTexCoord");

    out.texture = firstUniform(uniforms, { "texture", "Texture" });
    out.textureSize = firstUniform(uniforms, { "textureSize", "TextureSize" });
    out.inputSize = findUniform(uniforms, "InputSize");
    out.outputSize = findUniform(uniforms, "OutputSize");
    out.finalViewportSize = findUniform(uniforms, "FinalViewportSize");
    out.frameCount = findUniform(uniforms, "FrameCount");
    out.frameDirection = findUniform(uniforms, "FrameDirection");
    out.mvpMatrix = findUniform(uniforms, "MVPMatrix");
    out.rotation = findUniform(uniforms, "Rotation");
    out.originalAspect = findUniform(uniforms, "OriginalAspect");
    out.originalAspectRotated = findUniform(uniforms, "OriginalAspectRotated");
    out.screenDensity = findUniform(uniforms, "screenDensity");
    out.gyroscope = findUniform(uniforms, "Gyroscope");
    out.accelerometer = findUniform(uniforms, "Accelerometer");
    out.accelerometerRest = findUniform(uniforms, "AccelerometerRest");

    glUseProgram(out.program);
    if (out.texture.valid()) glUniform1i(out.texture.location, 0);

    GLint nextUnit = 1;
    bindFrameSets(passIndex, out, uniforms, attributes, nextUnit);

    for (int textureIndex : pass.textures) {
        if (textureIndex < 0 || textureIndex >= static_cast<int>(chain.textures.size())) continue;
        auto uniform = findUniform(uniforms, chain.textures[textureIndex].name);
        if (!uniform.valid()) continue;
        if (nextUnit >= maxTextureUnits) {
            LOGW("Pass %zu has no texture unit left for %s", passIndex, chain.textures[textureIndex].name.c_str());
            continue;
        }
        glUniform1i(uniform.location, nextUnit);
        out.luts.push_back(LutBinding { static_cast<size_t>(textureIndex), nextUnit++ });
    }

    for (size_t i = 0; i < pass.parameters.size(); ++i) {
        auto uniform = findUniform(uniforms, pass.parameters[i].first);
        if (uniform.valid()) out.parameters.push_back(ParameterBinding { uniform, i });
    }

    glUseProgram(0);
    return true;
}

bool ShaderPipeline::slangContextFor(size_t passIndex, SlangPassContext& context) const {
    std::vector<std::string> aliases;
    for (const auto& each : chain.passes) aliases.push_back(each.alias);

    const auto& pass = chain.passes[passIndex];
    std::vector<std::string> textureNames;
    for (int textureIndex : pass.textures) {
        if (textureIndex < 0 || textureIndex >= static_cast<int>(chain.textures.size())) continue;
        textureNames.push_back(chain.textures[textureIndex].name);
    }

    std::vector<std::string> parameterNames;
    for (const auto& parameter : pass.parameters) parameterNames.push_back(parameter.first);

    return slangBuildContext(static_cast<unsigned>(passIndex), aliases, textureNames, parameterNames, context);
}

bool ShaderPipeline::buildSlangProgram(size_t passIndex, Program& out) {
    const auto& pass = chain.passes[passIndex];

    SlangProgram compiled;
    if (pass.compiled.empty()) {
        LOGE("[Slang] Pass %zu reached the renderer without a compiled program", passIndex);
        return false;
    }
    if (!slangDeserialize(pass.compiled, compiled)) {
        LOGE("[Slang] Pass %zu carries a compiled program this build cannot read", passIndex);
        return false;
    }
    compiled.reflection.passNumber = static_cast<unsigned>(passIndex);

    std::vector<std::pair<GLuint, std::string>> attributes;
    for (unsigned location : compiled.attributeLocations) {
        attributes.emplace_back(location, "RARCH_ATTRIBUTE_" + std::to_string(location));
    }
    out.program = linkProgram(compiled.vertex.c_str(), compiled.fragment.c_str(), attributes);
    if (!out.program) return false;

    auto state = std::make_shared<SlangState>();
    state->reflection = std::move(compiled.reflection);

    glUseProgram(out.program);
    for (unsigned binding : compiled.textureBindings) {
        GLint location = glGetUniformLocation(out.program, ("RARCH_TEXTURE_" + std::to_string(binding)).c_str());
        if (location >= 0) glUniform1i(location, static_cast<GLint>(binding));
    }

    state->uboVertexBlock = glGetUniformBlockIndex(out.program, "RARCH_UBO_VERTEX");
    state->uboFragmentBlock = glGetUniformBlockIndex(out.program, "RARCH_UBO_FRAGMENT");
    if (state->uboVertexBlock != GL_INVALID_INDEX) glUniformBlockBinding(out.program, state->uboVertexBlock, SLANG_UBO_BINDING);
    if (state->uboFragmentBlock != GL_INVALID_INDEX) glUniformBlockBinding(out.program, state->uboFragmentBlock, SLANG_UBO_BINDING);

    size_t uboSize = (state->reflection.uboSize + 0xFU) & ~static_cast<size_t>(0xFU);
    state->ubo.assign(uboSize, 0);
    if (uboSize > 0) {
        state->uboRing.resize(SLANG_UBO_RING_SIZE);
        glGenBuffers(static_cast<GLsizei>(state->uboRing.size()), state->uboRing.data());
        for (GLuint buffer : state->uboRing) {
            glBindBuffer(GL_UNIFORM_BUFFER, buffer);
            glBufferData(GL_UNIFORM_BUFFER, static_cast<GLsizeiptr>(uboSize), nullptr, GL_STREAM_DRAW);
        }
        glBindBuffer(GL_UNIFORM_BUFFER, 0);
    }

    const auto& parameters = state->reflection.semanticFloatParameters;
    for (size_t i = 0; i < parameters.size() && i < pass.parameters.size(); ++i) {
        if (parameters[i].uniform || parameters[i].pushConstant) state->parameters.push_back(i);
    }

    reflectSlangLocations(out.program, *state);
    glUseProgram(0);

    const auto& history = state->reflection.semanticTextures[static_cast<int>(SlangTextureSemantic::ORIGINAL_HISTORY)];
    if (history.size() > 1) historyDepth = std::max(historyDepth, static_cast<unsigned>(history.size() - 1));

    out.slang = std::move(state);
    return true;
}

void ShaderPipeline::reflectSlangLocations(GLuint program, SlangState& state) const {
    auto& reflection = state.reflection;
    auto semantic = [&](SlangSemantic value) -> SlangSemanticMeta& {
        return reflection.semantics[static_cast<int>(value)];
    };
    auto textures = [&](SlangTextureSemantic value) -> std::vector<SlangTextureSemanticMeta>& {
        return reflection.semanticTextures[static_cast<int>(value)];
    };

    for (int i = 0; i < static_cast<int>(SlangSemantic::BASE_COUNT); ++i) {
        auto value = static_cast<SlangSemantic>(i);
        slangLocationName(program, slangSemanticName(value), semantic(value));
    }

    slangLocationName(program, "OriginalSize", textures(SlangTextureSemantic::ORIGINAL)[0]);
    slangLocationName(program, "SourceSize", textures(SlangTextureSemantic::SOURCE)[0]);
    slangLocationArray(program, "OriginalHistorySize", textures(SlangTextureSemantic::ORIGINAL_HISTORY));
    slangLocationArray(program, "PassOutputSize", textures(SlangTextureSemantic::PASS_OUTPUT));
    slangLocationArray(program, "PassFeedbackSize", textures(SlangTextureSemantic::PASS_FEEDBACK));
    slangLocationArray(program, "UserSize", textures(SlangTextureSemantic::USER));

    SlangPassContext context;
    if (slangContextFor(reflection.passNumber, context)) {
        for (const auto& entry : context.textureSemanticUniformMap) {
            auto& metas = textures(entry.second.semantic);
            if (entry.second.index < metas.size()) slangLocationName(program, entry.first, metas[entry.second.index]);
        }
        for (const auto& entry : context.semanticMap) {
            if (entry.second.index < reflection.semanticFloatParameters.size()) {
                slangLocationName(program, entry.first, reflection.semanticFloatParameters[entry.second.index]);
            }
        }
    }
}

void ShaderPipeline::bindFrameSets(
    size_t passIndex,
    Program& out,
    const UniformMap& uniforms,
    const AttributeMap& attributes,
    GLint& nextUnit
) {
    auto addSet = [&](SetKind kind, int index, const std::string& base, std::initializer_list<std::string> extraTextureNames) {
        FrameSetBinding binding;
        binding.kind = kind;
        binding.index = index;
        binding.texture = findUniform(uniforms, base + "Texture");
        for (const auto& name : extraTextureNames) {
            if (!binding.texture.valid()) binding.texture = findUniform(uniforms, name);
        }
        binding.inputSize = findUniform(uniforms, base + "InputSize");
        binding.textureSize = findUniform(uniforms, base + "TextureSize");
        binding.texCoordAttribute = findAttribute(attributes, base + "TexCoord");
        bool used = binding.texture.valid() || binding.inputSize.valid()
            || binding.textureSize.valid() || binding.texCoordAttribute >= 0;
        if (!used) return false;
        if (binding.texture.valid()) {
            if (nextUnit < maxTextureUnits) {
                binding.unit = nextUnit++;
                glUniform1i(binding.texture.location, binding.unit);
            } else {
                LOGW("Pass %zu has no texture unit left for %sTexture", passIndex, base.c_str());
                binding.texture = {};
            }
        }
        out.frameSets.push_back(binding);
        return true;
    };

    addSet(SetKind::ORIGINAL, 0, "Orig", {});

    auto previousPass = findUniform(uniforms, "previousPass");
    if (previousPass.valid() && nextUnit < maxTextureUnits) {
        bool readsPassOutput = chain.builtinInputs && passIndex > 0;
        FrameSetBinding binding;
        binding.kind = readsPassOutput ? SetKind::PREVIOUS_PASS : SetKind::ORIGINAL;
        binding.index = readsPassOutput ? static_cast<int>(passIndex) - 1 : 0;
        binding.texture = previousPass;
        binding.unit = nextUnit++;
        glUniform1i(binding.texture.location, binding.unit);
        out.frameSets.push_back(binding);
    }

    if (feedbackPass >= 0) {
        addSet(SetKind::FEEDBACK, feedbackPass, "Feedback", {});
    } else if (chain.feedbackPass >= 0) {
        addSet(SetKind::ORIGINAL, 0, "Feedback", {});
    }

    if (passIndex > 0) {
        addSet(SetKind::ORIGINAL, 0, "PassPrev" + std::to_string(passIndex + 1), {});
    }

    for (size_t n = 1; n <= passIndex; ++n) {
        addSet(SetKind::PASS_OUTPUT, static_cast<int>(n - 1), "Pass" + std::to_string(n), {});
        addSet(SetKind::PASS_OUTPUT, static_cast<int>(passIndex - n), "PassPrev" + std::to_string(n), {});
    }

    for (size_t j = 0; j < passIndex; ++j) {
        const auto& alias = chain.passes[j].alias;
        if (!alias.empty()) addSet(SetKind::PASS_OUTPUT, static_cast<int>(j), alias, {});
    }

    for (unsigned k = 0; k < MAX_HISTORY; ++k) {
        std::string base = k == 0 ? "Prev" : "Prev" + std::to_string(k);
        if (addSet(SetKind::HISTORY, static_cast<int>(k), base, {})) {
            historyDepth = std::max(historyDepth, k + 1);
        }
    }
}

void ShaderPipeline::createLutTextures() {
    for (const auto& lut : chain.textures) {
        GLuint texture = 0;
        glGenTextures(1, &texture);
        glBindTexture(GL_TEXTURE_2D, texture);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 4);

        bool complete = lut.width > 0 && lut.height > 0
            && lut.rgba.size() == static_cast<size_t>(lut.width) * lut.height * 4;
        int width = complete ? lut.width : 1;
        int height = complete ? lut.height : 1;
        const uint8_t blank[4] = { 0, 0, 0, 0 };
        const void* pixels = complete ? static_cast<const void*>(lut.rgba.data()) : blank;
        if (!complete) LOGE("Lookup texture %s has no usable pixels", lut.name.c_str());

        bool mipmap = complete && lut.mipmap && glesVersion >= 3;
        if (glesVersion >= 3) {
            GLsizei levels = mipmap ? mipLevels(width, height) : 1;
            glTexStorage2D(GL_TEXTURE_2D, levels, GL_RGBA8, width, height);
            glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, width, height, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
            if (mipmap) glGenerateMipmap(GL_TEXTURE_2D);
        } else {
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
        }

        bool linear = resolveLinear(lut.filter);
        bool powerOfTwo = (width & (width - 1)) == 0 && (height & (height - 1)) == 0;
        GLenum wrap = glesVersion >= 3 || powerOfTwo ? toGlWrap(lut.wrap) : GL_CLAMP_TO_EDGE;
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, minFilter(linear, mipmap));
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, linear ? GL_LINEAR : GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, wrap);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, wrap);
        glBindTexture(GL_TEXTURE_2D, 0);
        lutTextures.push_back(texture);
    }
    for (auto& lut : chain.textures) {
        std::vector<uint8_t>().swap(lut.rgba);
    }
}

bool ShaderPipeline::resolveLinear(ShaderManager::Filter filter) const {
    if (filter == ShaderManager::Filter::UNSET) return chain.linearTexture;
    return filter == ShaderManager::Filter::LINEAR;
}

GLuint ShaderPipeline::samplerFor(bool linear, ShaderManager::Wrap wrap, bool mipmap) {
    if (glesVersion < 3) return 0;
    auto key = std::make_tuple(linear, static_cast<int>(wrap), mipmap);
    auto found = samplers.find(key);
    if (found != samplers.end()) return found->second;

    GLuint sampler = 0;
    glGenSamplers(1, &sampler);
    glSamplerParameteri(sampler, GL_TEXTURE_MIN_FILTER, minFilter(linear, mipmap));
    glSamplerParameteri(sampler, GL_TEXTURE_MAG_FILTER, linear ? GL_LINEAR : GL_NEAREST);
    glSamplerParameteri(sampler, GL_TEXTURE_WRAP_S, toGlWrap(wrap));
    glSamplerParameteri(sampler, GL_TEXTURE_WRAP_T, toGlWrap(wrap));
    samplers[key] = sampler;
    return sampler;
}

GLuint ShaderPipeline::inputSampler(size_t passIndex) {
    if (glesVersion < 3 || passIndex >= chain.passes.size()) return 0;
    const auto& pass = chain.passes[passIndex];
    if (passIndex == 0 && pass.filter == ShaderManager::Filter::UNSET && pass.wrap == ShaderManager::Wrap::BORDER) {
        return 0;
    }
    bool mipmap = passIndex > 0 && pass.mipmapInput;
    return samplerFor(resolveLinear(pass.filter), pass.wrap, mipmap);
}

GLuint ShaderPipeline::historySampler() {
    const auto& first = chain.passes.front();
    return samplerFor(resolveLinear(first.filter), first.wrap, false);
}

ShaderPipeline::Target ShaderPipeline::createTarget(unsigned width, unsigned height, GLenum format, GLsizei levels) {
    Target target;
    target.width = width;
    target.height = height;

    glGenTextures(1, &target.texture);
    glBindTexture(GL_TEXTURE_2D, target.texture);
    glTexStorage2D(GL_TEXTURE_2D, levels, format, width, height);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);

    glGenFramebuffers(1, &target.framebuffer);
    glBindFramebuffer(GL_FRAMEBUFFER, target.framebuffer);
    glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, target.texture, 0);
    GLenum status = glCheckFramebufferStatus(GL_FRAMEBUFFER);
    glBindTexture(GL_TEXTURE_2D, 0);

    if (status != GL_FRAMEBUFFER_COMPLETE) {
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        deleteTarget(target);
        if (format == GL_RGBA32F) {
            LOGW("RGBA32F framebuffers are not renderable here, using RGBA16F");
            return createTarget(width, height, GL_RGBA16F, levels);
        }
        if (format != GL_RGBA8) {
            LOGW("Framebuffer format 0x%x is not renderable here, using RGBA8", format);
            return createTarget(width, height, GL_RGBA8, levels);
        }
        LOGE("Shader pass framebuffer incomplete: 0x%x", status);
        return target;
    }

    glClearColor(0.0F, 0.0F, 0.0F, 0.0F);
    glClear(GL_COLOR_BUFFER_BIT);
    glBindFramebuffer(GL_FRAMEBUFFER, 0);
    return target;
}

ShaderPipeline::Target ShaderPipeline::createPassTarget(unsigned width, unsigned height, size_t passIndex) {
    const auto& pass = chain.passes[passIndex];
    GLenum format = GL_RGBA8;
    if (!pass.format.empty()) {
        GLenum named = slangFormat(pass.format);
        if (named != 0) format = named;
        else LOGW("Unknown framebuffer format %s, using RGBA8", pass.format.c_str());
    } else if (pass.floatFramebuffer) {
        format = float32Framebuffers ? GL_RGBA32F : GL_RGBA16F;
    } else if (pass.srgbFramebuffer) {
        format = GL_SRGB8_ALPHA8;
    }
    bool nextNeedsMips = passIndex + 1 < chain.passes.size() && chain.passes[passIndex + 1].mipmapInput;
    return createTarget(width, height, format, nextNeedsMips ? mipLevels(width, height) : 1);
}

void ShaderPipeline::deleteTarget(Target& target) {
    if (target.framebuffer) glDeleteFramebuffers(1, &target.framebuffer);
    if (target.texture) glDeleteTextures(1, &target.texture);
    target = Target {};
}

void ShaderPipeline::releaseTargetSet(TargetSet& set) {
    for (auto& target : set.targets) deleteTarget(target);
    set.targets.clear();
    for (auto& target : set.feedback) deleteTarget(target);
    set.feedback.clear();
}

ShaderPipeline::TargetSet& ShaderPipeline::targetSetFor(const Frame& frame) {
    for (auto it = targetSets.begin(); it != targetSets.end(); ++it) {
        bool matches = it->inputWidth == frame.sourceInputWidth && it->inputHeight == frame.sourceInputHeight
            && it->viewportWidth == frame.viewportWidth && it->viewportHeight == frame.viewportHeight;
        if (matches) {
            targetSets.splice(targetSets.begin(), targetSets, it);
            return targetSets.front();
        }
    }
    if (targetSets.size() >= MAX_TARGET_SETS) {
        releaseTargetSet(targetSets.back());
        targetSets.pop_back();
    }
    targetSets.emplace_front();
    buildTargetSet(targetSets.front(), frame);
    return targetSets.front();
}

void ShaderPipeline::buildTargetSet(TargetSet& set, const Frame& frame) {
    set.inputWidth = frame.sourceInputWidth;
    set.inputHeight = frame.sourceInputHeight;
    set.viewportWidth = frame.viewportWidth;
    set.viewportHeight = frame.viewportHeight;

    GLint maxSize = 4096;
    glGetIntegerv(GL_MAX_TEXTURE_SIZE, &maxSize);

    float inputWidth = frame.sourceInputWidth;
    float inputHeight = frame.sourceInputHeight;
    for (size_t i = 0; i + 1 < chain.passes.size(); ++i) {
        const auto& pass = chain.passes[i];
        unsigned width = clampSize(
            scaledSize(pass.scaleTypeX, pass.scaleX, inputWidth, frame.viewportWidth, frame.sourceInputWidth),
            maxSize
        );
        unsigned height = clampSize(
            scaledSize(pass.scaleTypeY, pass.scaleY, inputHeight, frame.viewportHeight, frame.sourceInputHeight),
            maxSize
        );
        set.targets.push_back(createPassTarget(width, height, i));
        inputWidth = static_cast<float>(width);
        inputHeight = static_cast<float>(height);
    }

    set.feedback.resize(set.targets.size());
    for (size_t i = 0; i < set.targets.size() && i < feedbackTargets.size(); ++i) {
        if (!feedbackTargets[i]) continue;
        const auto& current = set.targets[i];
        set.feedback[i] = createPassTarget(current.width, current.height, i);
    }
}

void ShaderPipeline::ensureHistory(unsigned width, unsigned height) {
    size_t size = historyDepth + 1;
    if (history.ring.size() == size && history.width == width && history.height == height) return;
    for (auto& target : history.ring) deleteTarget(target);
    history.ring.clear();
    for (size_t i = 0; i < size; ++i) {
        history.ring.push_back(createTarget(width, height, GL_RGBA8, 1));
    }
    history.head = 0;
    history.width = width;
    history.height = height;
}

bool ShaderPipeline::historyMatches(const Frame& frame) const {
    return history.ring.size() == historyDepth + 1
        && history.width == clampSize(frame.sourceInputWidth, maxTextureSize)
        && history.height == clampSize(frame.sourceInputHeight, maxTextureSize);
}

bool ShaderPipeline::ensureCopyProgram() {
    if (copyProgram) return true;
    copyProgram = linkProgram(COPY_VERTEX, COPY_FRAGMENT);
    if (!copyProgram) return false;
    copyPosition = glGetAttribLocation(copyProgram, "vPosition");
    copyCoordinate = glGetAttribLocation(copyProgram, "vCoordinate");
    copyTexture = glGetUniformLocation(copyProgram, "texture");
    return true;
}

void ShaderPipeline::advanceHistory(const Frame& frame) {
    if (!ensureCopyProgram()) return;
    GLint maxSize = 4096;
    glGetIntegerv(GL_MAX_TEXTURE_SIZE, &maxSize);
    ensureHistory(clampSize(frame.sourceInputWidth, maxSize), clampSize(frame.sourceInputHeight, maxSize));

    history.head = (history.head + 1) % history.ring.size();
    auto& target = history.ring[history.head];

    glBindFramebuffer(GL_FRAMEBUFFER, target.framebuffer);
    glViewport(0, 0, static_cast<GLsizei>(target.width), static_cast<GLsizei>(target.height));
    glUseProgram(copyProgram);

    glVertexAttribPointer(copyPosition, 2, GL_FLOAT, GL_FALSE, 0, frame.framebufferVertices->data());
    glEnableVertexAttribArray(copyPosition);
    const auto* coordinates = copiesOriginal ? frame.sourceCoordinates : frame.frameCoordinates;
    glVertexAttribPointer(copyCoordinate, 2, GL_FLOAT, GL_FALSE, 0, coordinates->data());
    glEnableVertexAttribArray(copyCoordinate);

    glActiveTexture(GL_TEXTURE0);
    glBindTexture(GL_TEXTURE_2D, frame.sourceTexture);
    glBindSampler(0, samplerFor(false, ShaderManager::Wrap::EDGE, false));
    glUniform1i(copyTexture, 0);

    glDrawArrays(GL_TRIANGLES, 0, 6);

    glDisableVertexAttribArray(copyPosition);
    glDisableVertexAttribArray(copyCoordinate);
    glBindSampler(0, 0);
    glBindTexture(GL_TEXTURE_2D, 0);
    glUseProgram(0);
    glBindFramebuffer(GL_FRAMEBUFFER, 0);
}

void ShaderPipeline::render(const Frame& frame) {
    if (programs.empty()) return;

    bool keepsHistory = historyDepth > 0 || copiesOriginal;
    if ((frame.advance && keepsHistory) || (copiesOriginal && !historyMatches(frame))) advanceHistory(frame);

    TargetSet* set = programs.size() > 1 ? &targetSetFor(frame) : nullptr;

    if (frame.advance) {
        for (auto& each : targetSets) {
            for (size_t i = 0; i < each.feedback.size(); ++i) {
                if (each.feedback[i].texture) std::swap(each.targets[i], each.feedback[i]);
            }
        }
    }

    for (size_t i = 0; i < programs.size(); ++i) {
        if (programs[i].slang) {
            drawSlangPass(i, frame, set);
        } else {
            drawPass(i, frame, set);
        }
    }
}

void ShaderPipeline::drawPass(size_t passIndex, const Frame& frame, TargetSet* set) {
    const auto& pass = chain.passes[passIndex];
    const auto& program = programs[passIndex];
    bool last = passIndex + 1 == programs.size();

    float outputWidth = frame.viewportWidth;
    float outputHeight = frame.viewportHeight;
    if (last) {
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glViewport(0, 0, static_cast<GLsizei>(frame.screenWidth), static_cast<GLsizei>(frame.screenHeight));
    } else {
        const auto& target = set->targets[passIndex];
        glBindFramebuffer(GL_FRAMEBUFFER, target.framebuffer);
        glViewport(0, 0, static_cast<GLsizei>(target.width), static_cast<GLsizei>(target.height));
        outputWidth = static_cast<float>(target.width);
        outputHeight = static_cast<float>(target.height);
    }

    GLuint input = frame.sourceTexture;
    float inputWidth = frame.sourceInputWidth;
    float inputHeight = frame.sourceInputHeight;
    float inputTextureWidth = frame.sourceTextureWidth;
    float inputTextureHeight = frame.sourceTextureHeight;
    if (passIndex > 0) {
        const auto& previous = set->targets[passIndex - 1];
        input = previous.texture;
        inputWidth = static_cast<float>(previous.width);
        inputHeight = static_cast<float>(previous.height);
        inputTextureWidth = inputWidth;
        inputTextureHeight = inputHeight;
        if (pass.mipmapInput) {
            glBindTexture(GL_TEXTURE_2D, input);
            glGenerateMipmap(GL_TEXTURE_2D);
            glBindTexture(GL_TEXTURE_2D, 0);
        }
    }

    glUseProgram(program.program);

    std::vector<GLint> enabledAttributes;
    auto enableAttribute = [&](GLint attribute, const std::array<float, 12>* data) {
        if (attribute < 0 || data == nullptr) return;
        glVertexAttribPointer(attribute, 2, GL_FLOAT, GL_FALSE, 0, data->data());
        glEnableVertexAttribArray(attribute);
        enabledAttributes.push_back(attribute);
    };
    enableAttribute(program.position, last ? frame.foregroundVertices : frame.framebufferVertices);
    enableAttribute(program.texCoord, passIndex == 0 ? frame.sourceCoordinates : frame.framebufferCoordinates);
    enableAttribute(program.lutTexCoord, frame.framebufferCoordinates);
    if (program.color >= 0) {
        glDisableVertexAttribArray(program.color);
        glVertexAttrib4f(program.color, 1.0F, 1.0F, 1.0F, 1.0F);
    }

    std::vector<GLint> usedUnits;
    auto bindTexture = [&](GLint unit, GLuint texture, GLuint sampler) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D, texture);
        if (glesVersion >= 3) glBindSampler(unit, sampler);
        usedUnits.push_back(unit);
    };
    if (chain.builtinInputs) {
        bindTexture(0, frame.sourceTexture, inputSampler(0));
    } else {
        bindTexture(0, input, inputSampler(passIndex));
    }

    setVec2(program.textureSize, inputTextureWidth, inputTextureHeight);
    setVec2(program.inputSize, inputWidth, inputHeight);
    setVec2(program.outputSize, outputWidth, outputHeight);
    setVec2(program.finalViewportSize, frame.viewportWidth, frame.viewportHeight);
    unsigned frameCount = pass.frameCountMod > 0 ? frame.frameCount % pass.frameCountMod : frame.frameCount;
    setInt(program.frameCount, static_cast<long>(frameCount));
    setInt(program.frameDirection, frame.frameDirection);
    setInt(program.rotation, frame.rotation);
    setFloat(program.originalAspect, frame.originalAspect);
    setFloat(program.originalAspectRotated, frame.originalAspectRotated);
    setFloat(program.screenDensity, frame.screenDensity);
    if (frame.sensors != nullptr) {
        setVec3(program.gyroscope, frame.sensors->data());
        setVec3(program.accelerometer, frame.sensors->data() + 3);
        setVec3(program.accelerometerRest, frame.sensors->data() + 6);
    }
    if (program.mvpMatrix.valid()) {
        glUniformMatrix4fv(program.mvpMatrix.location, 1, GL_FALSE, IDENTITY_MATRIX);
    }
    for (const auto& parameter : program.parameters) {
        setFloat(parameter.uniform, pass.parameters[parameter.index].second);
    }

    for (const auto& binding : program.frameSets) {
        GLuint texture = 0;
        GLuint sampler = 0;
        float setInputWidth = 0;
        float setInputHeight = 0;
        float setTextureWidth = 0;
        float setTextureHeight = 0;
        const std::array<float, 12>* coordinates = frame.framebufferCoordinates;

        switch (binding.kind) {
            case SetKind::ORIGINAL: {
                texture = frame.sourceTexture;
                sampler = inputSampler(0);
                setInputWidth = frame.sourceInputWidth;
                setInputHeight = frame.sourceInputHeight;
                setTextureWidth = frame.sourceTextureWidth;
                setTextureHeight = frame.sourceTextureHeight;
                coordinates = frame.sourceCoordinates;
                break;
            }
            case SetKind::PREVIOUS_PASS:
            case SetKind::PASS_OUTPUT:
            case SetKind::FEEDBACK: {
                const auto& target = binding.kind == SetKind::FEEDBACK
                    ? set->feedback[binding.index]
                    : set->targets[binding.index];
                texture = target.texture;
                sampler = inputSampler(binding.index + 1);
                setInputWidth = static_cast<float>(target.width);
                setInputHeight = static_cast<float>(target.height);
                setTextureWidth = setInputWidth;
                setTextureHeight = setInputHeight;
                break;
            }
            case SetKind::HISTORY: {
                if (history.ring.empty()) break;
                size_t size = history.ring.size();
                size_t slot = (history.head + size - 1 - (binding.index % size)) % size;
                texture = history.ring[slot].texture;
                sampler = historySampler();
                setInputWidth = static_cast<float>(history.width);
                setInputHeight = static_cast<float>(history.height);
                setTextureWidth = setInputWidth;
                setTextureHeight = setInputHeight;
                coordinates = copiesOriginal ? frame.framebufferCoordinates : frame.cropCoordinates;
                break;
            }
        }

        if (binding.unit >= 0) bindTexture(binding.unit, texture, sampler);
        setVec2(binding.inputSize, setInputWidth, setInputHeight);
        setVec2(binding.textureSize, setTextureWidth, setTextureHeight);
        enableAttribute(binding.texCoordAttribute, coordinates);
    }

    for (const auto& lut : program.luts) {
        bindTexture(lut.unit, lutTextures[lut.texture], 0);
    }

    glDrawArrays(GL_TRIANGLES, 0, 6);

    for (GLint attribute : enabledAttributes) glDisableVertexAttribArray(attribute);
    for (GLint unit : usedUnits) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D, 0);
        if (glesVersion >= 3) glBindSampler(unit, 0);
    }
    glActiveTexture(GL_TEXTURE0);
    glUseProgram(0);
}

void ShaderPipeline::drawSlangPass(size_t passIndex, const Frame& frame, TargetSet* set) {
    if (history.ring.empty()) return;
    const auto& pass = chain.passes[passIndex];
    auto& state = *programs[passIndex].slang;
    auto& reflection = state.reflection;
    bool last = passIndex + 1 == programs.size();

    float outputWidth = frame.viewportWidth;
    float outputHeight = frame.viewportHeight;
    if (last) {
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glViewport(0, 0, static_cast<GLsizei>(frame.screenWidth), static_cast<GLsizei>(frame.screenHeight));
    } else {
        const auto& target = set->targets[passIndex];
        glBindFramebuffer(GL_FRAMEBUFFER, target.framebuffer);
        glViewport(0, 0, static_cast<GLsizei>(target.width), static_cast<GLsizei>(target.height));
        outputWidth = static_cast<float>(target.width);
        outputHeight = static_cast<float>(target.height);
    }

    const auto& original = history.ring[history.head];
    auto originalWidth = static_cast<float>(original.width);
    auto originalHeight = static_cast<float>(original.height);
    GLuint source = original.texture;
    float sourceWidth = originalWidth;
    float sourceHeight = originalHeight;
    if (passIndex > 0) {
        const auto& previous = set->targets[passIndex - 1];
        source = previous.texture;
        sourceWidth = static_cast<float>(previous.width);
        sourceHeight = static_cast<float>(previous.height);
        if (pass.mipmapInput) {
            glBindTexture(GL_TEXTURE_2D, source);
            glGenerateMipmap(GL_TEXTURE_2D);
            glBindTexture(GL_TEXTURE_2D, 0);
        }
    }

    glUseProgram(programs[passIndex].program);

    const auto* coordinates = frame.framebufferCoordinates;
    const auto* vertices = last ? frame.foregroundVertices : frame.framebufferVertices;
    for (GLuint attribute : { 0U, 1U }) {
        glVertexAttribPointer(attribute, 2, GL_FLOAT, GL_FALSE, 0, coordinates->data());
        glEnableVertexAttribArray(attribute);
    }

    std::vector<GLint> usedUnits;
    auto bindTexture = [&](unsigned unit, GLuint texture, GLuint sampler) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D, texture);
        glBindSampler(unit, sampler);
        usedUnits.push_back(static_cast<GLint>(unit));
    };
    auto semanticTexture = [&](SlangTextureSemantic semantic, size_t index, GLuint texture, GLuint sampler,
                               float width, float height) {
        auto& metas = reflection.semanticTextures[static_cast<int>(semantic)];
        if (index >= metas.size()) return;
        const auto& meta = metas[index];
        slangVec4(state.ubo, meta, width, height);
        if (meta.texture) bindTexture(meta.binding, texture, sampler);
    };
    auto semantic = [&](SlangSemantic value) -> const SlangSemanticMeta& {
        return reflection.semantics[static_cast<int>(value)];
    };

    unsigned frameCount = pass.frameCountMod > 0 ? frame.frameCount % pass.frameCountMod : frame.frameCount;
    slangMatrix(state.ubo, semantic(SlangSemantic::MVP), affineMatrix(*coordinates, *vertices));
    slangVec4(state.ubo, semantic(SlangSemantic::OUTPUT), outputWidth, outputHeight);
    slangVec4(state.ubo, semantic(SlangSemantic::FINAL_VIEWPORT), frame.viewportWidth, frame.viewportHeight);
    slangUint(state.ubo, semantic(SlangSemantic::FRAME_COUNT), frameCount);
    slangInt(state.ubo, semantic(SlangSemantic::FRAME_DIRECTION), frame.frameDirection);
    slangUint(state.ubo, semantic(SlangSemantic::FRAME_TIME_DELTA), 0);
    slangFloat(state.ubo, semantic(SlangSemantic::ORIGINAL_FPS), 0.0F);
    slangUint(state.ubo, semantic(SlangSemantic::ROTATION), static_cast<uint32_t>(frame.rotation));
    slangFloat(state.ubo, semantic(SlangSemantic::CORE_ASPECT), frame.originalAspect);
    slangFloat(state.ubo, semantic(SlangSemantic::CORE_ASPECT_ROT), frame.originalAspectRotated);
    slangUint(state.ubo, semantic(SlangSemantic::TOTAL_SUBFRAMES), 1);
    slangUint(state.ubo, semantic(SlangSemantic::CURRENT_SUBFRAME), 1);

    GLuint originalSampler = inputSampler(0);
    semanticTexture(SlangTextureSemantic::ORIGINAL, 0, original.texture, originalSampler, originalWidth, originalHeight);
    semanticTexture(SlangTextureSemantic::SOURCE, 0, source, inputSampler(passIndex), sourceWidth, sourceHeight);
    semanticTexture(SlangTextureSemantic::ORIGINAL_HISTORY, 0, original.texture, originalSampler, originalWidth, originalHeight);

    for (size_t index : state.parameters) {
        slangFloat(state.ubo, reflection.semanticFloatParameters[index], pass.parameters[index].second);
    }

    size_t ringSize = history.ring.size();
    for (unsigned k = 1; k <= historyDepth; ++k) {
        const auto& frameBack = history.ring[(history.head + ringSize - (k % ringSize)) % ringSize];
        semanticTexture(SlangTextureSemantic::ORIGINAL_HISTORY, k, frameBack.texture, historySampler(),
                        static_cast<float>(history.width), static_cast<float>(history.height));
    }

    if (set != nullptr) {
        for (size_t i = 0; i < set->targets.size(); ++i) {
            const auto& output = set->targets[i];
            semanticTexture(SlangTextureSemantic::PASS_OUTPUT, i, output.texture, inputSampler(i + 1),
                            static_cast<float>(output.width), static_cast<float>(output.height));
        }
        for (size_t i = 0; i < set->feedback.size(); ++i) {
            const auto& feedback = set->feedback[i];
            semanticTexture(SlangTextureSemantic::PASS_FEEDBACK, i, feedback.texture, inputSampler(i),
                            static_cast<float>(feedback.width), static_cast<float>(feedback.height));
        }
    }

    for (size_t k = 0; k < pass.textures.size(); ++k) {
        int textureIndex = pass.textures[k];
        if (textureIndex < 0 || textureIndex >= static_cast<int>(lutTextures.size())) continue;
        const auto& lut = chain.textures[textureIndex];
        semanticTexture(SlangTextureSemantic::USER, k, lutTextures[textureIndex], 0,
                        static_cast<float>(std::max(lut.width, 1)), static_cast<float>(std::max(lut.height, 1)));
    }

    if (!state.uboRing.empty()) {
        GLuint buffer = state.uboRing[state.uboIndex];
        state.uboIndex = (state.uboIndex + 1) % state.uboRing.size();
        glBindBuffer(GL_UNIFORM_BUFFER, buffer);
        glBufferSubData(GL_UNIFORM_BUFFER, 0, static_cast<GLsizeiptr>(state.ubo.size()), state.ubo.data());
        glBindBuffer(GL_UNIFORM_BUFFER, 0);
        glBindBufferBase(GL_UNIFORM_BUFFER, SLANG_UBO_BINDING, buffer);
    }

    glDrawArrays(GL_TRIANGLES, 0, 6);

    glDisableVertexAttribArray(0);
    glDisableVertexAttribArray(1);
    for (GLint unit : usedUnits) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D, 0);
        glBindSampler(static_cast<GLuint>(unit), 0);
    }
    if (!state.uboRing.empty()) glBindBufferBase(GL_UNIFORM_BUFFER, SLANG_UBO_BINDING, 0);
    glActiveTexture(GL_TEXTURE0);
    glUseProgram(0);
}

void ShaderPipeline::release() {
    for (auto& program : programs) {
        if (program.program) glDeleteProgram(program.program);
        if (program.slang && !program.slang->uboRing.empty()) {
            glDeleteBuffers(static_cast<GLsizei>(program.slang->uboRing.size()), program.slang->uboRing.data());
        }
    }
    programs.clear();

    for (auto& set : targetSets) releaseTargetSet(set);
    targetSets.clear();

    for (auto& target : history.ring) deleteTarget(target);
    history = History {};
    historyDepth = 0;

    for (GLuint texture : lutTextures) glDeleteTextures(1, &texture);
    lutTextures.clear();

    for (auto& entry : samplers) glDeleteSamplers(1, &entry.second);
    samplers.clear();

    if (copyProgram) glDeleteProgram(copyProgram);
    copyProgram = 0;

    feedbackPass = -1;
    feedbackTargets.clear();
    copiesOriginal = false;
    sensorUsage = 0;
}

}
