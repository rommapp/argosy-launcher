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

#ifndef LIBRETRODROID_SHADERPIPELINE_H
#define LIBRETRODROID_SHADERPIPELINE_H

#include <GLES3/gl3.h>

#include <array>
#include <cstdint>
#include <list>
#include <map>
#include <memory>
#include <string>
#include <tuple>
#include <unordered_map>
#include <utility>
#include <vector>

#include "shadermanager.h"
#include "slang/slangcompiler.h"

namespace libretrodroid {

struct ShaderUniform {
    GLint location = -1;
    GLenum type = 0;
    bool valid() const { return location >= 0; }
};

/**
 * Runs a shader chain the way RetroArch runs a legacy GLSL preset: per-pass framebuffers sized by
 * scale type, input sampling per pass, frame history, feedback, lookup textures and runtime
 * parameters. Slang passes share all of that and bind by reflected semantics the way RetroArch's GL
 * core driver binds them. Owns every GL object it creates and must be used on the GL thread.
 */
class ShaderPipeline {
public:
    enum SensorUsage { SENSOR_ACCELEROMETER = 1, SENSOR_GYROSCOPE = 2 };

    /**
     * Everything one draw needs from the video layout. [advance] is true only on the first draw of
     * a new emulated frame: history, feedback and the frame count step on it and nowhere else.
     * [frameCoordinates] select the core frame inside the source texture without the user crop;
     * [cropCoordinates] are the user crop inside that frame.
     */
    struct Frame {
        GLuint sourceTexture = 0;
        float sourceTextureWidth = 0;
        float sourceTextureHeight = 0;
        float sourceInputWidth = 0;
        float sourceInputHeight = 0;
        unsigned screenWidth = 0;
        unsigned screenHeight = 0;
        float viewportWidth = 0;
        float viewportHeight = 0;
        const std::array<float, 12>* sourceCoordinates = nullptr;
        const std::array<float, 12>* frameCoordinates = nullptr;
        const std::array<float, 12>* cropCoordinates = nullptr;
        const std::array<float, 12>* framebufferCoordinates = nullptr;
        const std::array<float, 12>* framebufferVertices = nullptr;
        const std::array<float, 12>* foregroundVertices = nullptr;
        float screenDensity = 1;
        const std::array<float, 9>* sensors = nullptr;
        unsigned frameCount = 0;
        int frameDirection = 1;
        int rotation = 0;
        float originalAspect = 1;
        float originalAspectRotated = 1;
        bool advance = false;
    };

    ShaderPipeline() = default;
    ~ShaderPipeline();
    ShaderPipeline(const ShaderPipeline&) = delete;
    ShaderPipeline& operator=(const ShaderPipeline&) = delete;

    /**
     * Compiles [chain] and replaces the running one. Returns false, leaving the pipeline empty,
     * when a program does not link or the chain needs features the context lacks.
     */
    bool load(const ShaderManager::Chain& chain, int glesVersion);

    /**
     * Replaces the parameter values of the loaded chain without recompiling. [chain] must hold the
     * same programs; passes whose parameter lists differ in length keep their values.
     */
    void updateParameters(const ShaderManager::Chain& chain);

    void render(const Frame& frame);

    int getSensorUsage() const { return sensorUsage; }

    void release();

private:
    using Uniform = ShaderUniform;
    using UniformMap = std::unordered_map<std::string, Uniform>;
    using AttributeMap = std::unordered_map<std::string, GLint>;

    enum class SetKind { ORIGINAL, PASS_OUTPUT, FEEDBACK, HISTORY, PREVIOUS_PASS };

    struct FrameSetBinding {
        SetKind kind = SetKind::ORIGINAL;
        int index = 0;
        GLint unit = -1;
        Uniform texture;
        Uniform inputSize;
        Uniform textureSize;
        GLint texCoordAttribute = -1;
    };

    struct LutBinding {
        size_t texture = 0;
        GLint unit = -1;
    };

    struct ParameterBinding {
        Uniform uniform;
        size_t index = 0;
    };

    struct SlangState {
        SlangReflection reflection;
        std::vector<uint8_t> ubo;
        std::vector<GLuint> uboRing;
        size_t uboIndex = 0;
        GLuint uboVertexBlock = GL_INVALID_INDEX;
        GLuint uboFragmentBlock = GL_INVALID_INDEX;
        std::vector<size_t> parameters;
    };

    struct Program {
        GLuint program = 0;
        GLint position = -1;
        GLint texCoord = -1;
        GLint color = -1;
        GLint lutTexCoord = -1;
        Uniform texture;
        Uniform textureSize;
        Uniform inputSize;
        Uniform outputSize;
        Uniform finalViewportSize;
        Uniform frameCount;
        Uniform frameDirection;
        Uniform mvpMatrix;
        Uniform rotation;
        Uniform originalAspect;
        Uniform originalAspectRotated;
        Uniform screenDensity;
        Uniform gyroscope;
        Uniform accelerometer;
        Uniform accelerometerRest;
        std::vector<FrameSetBinding> frameSets;
        std::vector<LutBinding> luts;
        std::vector<ParameterBinding> parameters;
        std::shared_ptr<SlangState> slang;
    };

    struct Target {
        GLuint framebuffer = 0;
        GLuint texture = 0;
        unsigned width = 0;
        unsigned height = 0;
    };

    struct TargetSet {
        float inputWidth = 0;
        float inputHeight = 0;
        float viewportWidth = 0;
        float viewportHeight = 0;
        std::vector<Target> targets;
        std::vector<Target> feedback;
    };

    struct History {
        std::vector<Target> ring;
        unsigned head = 0;
        unsigned width = 0;
        unsigned height = 0;
    };

    bool buildProgram(size_t passIndex, Program& out);
    bool buildSlangProgram(size_t passIndex, Program& out);
    bool slangContextFor(size_t passIndex, SlangPassContext& context) const;
    void reflectSlangLocations(GLuint program, SlangState& state) const;
    void bindFrameSets(size_t passIndex, Program& out, const UniformMap& uniforms,
                       const AttributeMap& attributes, GLint& nextUnit);
    Target createTarget(unsigned width, unsigned height, GLenum format, GLsizei levels);
    Target createPassTarget(unsigned width, unsigned height, size_t passIndex);
    void deleteTarget(Target& target);
    void releaseTargetSet(TargetSet& set);
    TargetSet& targetSetFor(const Frame& frame);
    void buildTargetSet(TargetSet& set, const Frame& frame);
    void advanceHistory(const Frame& frame);
    void ensureHistory(unsigned width, unsigned height);
    bool historyMatches(const Frame& frame) const;
    void createLutTextures();
    GLuint samplerFor(bool linear, ShaderManager::Wrap wrap, bool mipmap);
    GLuint inputSampler(size_t passIndex);
    GLuint historySampler();
    bool resolveLinear(ShaderManager::Filter filter) const;
    bool ensureCopyProgram();
    void drawPass(size_t passIndex, const Frame& frame, TargetSet* set);
    void drawSlangPass(size_t passIndex, const Frame& frame, TargetSet* set);

    ShaderManager::Chain chain;
    int glesVersion = 3;
    std::vector<Program> programs;
    std::list<TargetSet> targetSets;
    std::vector<GLuint> lutTextures;
    History history;
    unsigned historyDepth = 0;
    int feedbackPass = -1;
    std::vector<bool> feedbackTargets;
    bool copiesOriginal = false;
    int sensorUsage = 0;
    bool float32Framebuffers = false;
    GLint maxTextureUnits = 8;
    GLint maxTextureSize = 4096;
    GLuint copyProgram = 0;
    GLint copyPosition = -1;
    GLint copyCoordinate = -1;
    GLint copyTexture = -1;
    std::map<std::tuple<bool, int, bool>, GLuint> samplers;
};

}

#endif //LIBRETRODROID_SHADERPIPELINE_H
