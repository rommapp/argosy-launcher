/*
 *     Copyright (C) 2022  Filippo Scognamiglio
 *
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

#ifndef LIBRETRODROID_SHADERMANAGER_H
#define LIBRETRODROID_SHADERMANAGER_H

#include <cstdint>
#include <string>
#include <unordered_map>
#include <utility>
#include <vector>

namespace libretrodroid {

class ShaderManager {
public:
    enum class Filter { UNSET = -1, NEAREST = 0, LINEAR = 1 };
    enum class ScaleType { NONE = 0, SOURCE = 1, VIEWPORT = 2, ABSOLUTE = 3, ORIGINAL = 4 };
    enum class Wrap { BORDER = 0, EDGE = 1, REPEAT = 2, MIRRORED_REPEAT = 3 };

    /**
     * One program of a chain. [filter] and [wrap] describe how this pass samples its own input,
     * as RetroArch's filter_linearN and wrap_modeN do. A pass whose scale types are both NONE renders
     * at its input size, or straight to the screen when it is the last pass. A [slang] pass holds
     * the preprocessed Vulkan GLSL of each stage and binds by reflected semantics; [compiled] is its
     * artifact from slangSerialize, produced off the GL thread, and [format] is the slang format name
     * of its framebuffer, empty for RGBA8. [compiled] is derived from the sources, so equality
     * ignores it.
     */
    struct Pass {
        std::string vertex;
        std::string fragment;
        Filter filter = Filter::UNSET;
        ScaleType scaleTypeX = ScaleType::NONE;
        ScaleType scaleTypeY = ScaleType::NONE;
        float scaleX = 1.0F;
        float scaleY = 1.0F;
        Wrap wrap = Wrap::BORDER;
        bool mipmapInput = false;
        bool floatFramebuffer = false;
        bool srgbFramebuffer = false;
        unsigned frameCountMod = 0;
        std::string alias;
        std::vector<int> textures;
        std::vector<std::pair<std::string, float>> parameters;
        bool slang = false;
        std::string format;
        std::vector<uint8_t> compiled;

        bool operator==(const ShaderManager::Pass &other) const;
        bool sameProgram(const ShaderManager::Pass &other) const;
    };

    struct Texture {
        std::string name;
        int width = 0;
        int height = 0;
        std::vector<uint8_t> rgba;
        Filter filter = Filter::UNSET;
        bool mipmap = false;
        Wrap wrap = Wrap::BORDER;

        bool operator==(const ShaderManager::Texture &other) const;
    };

    /**
     * [builtinInputs] marks LibretroDroid's own chains: every pass samples the original frame
     * through `texture` and the previous pass output through `previousPass`. Custom chains follow
     * RetroArch: `Texture` is the previous pass output.
     */
    struct Chain {
        std::vector<Pass> passes;
        bool linearTexture;
        std::vector<Texture> textures;
        int feedbackPass = -1;
        bool builtinInputs = false;

        bool operator==(const ShaderManager::Chain &other) const;
        bool operator!=(const ShaderManager::Chain &other) const;
    };

    enum class Type {
        SHADER_DEFAULT = 0,
        SHADER_CRT = 1,
        SHADER_LCD = 2,
        SHADER_SHARP = 3,
        SHADER_UPSCALE_CUT = 4,
        SHADER_UPSCALE_CUT2 = 5,
        SHADER_UPSCALE_CUT3 = 6,
        SHADER_CUSTOM = 100,
    };

    struct Config {
        Type type;
        std::unordered_map<std::string, std::string> params;
        std::vector<Pass> customPasses;
        std::vector<Texture> customTextures;
        int feedbackPass = -1;

        inline bool operator==(const Config& other) const {
            return type == other.type && params == other.params
                && customPasses == other.customPasses
                && customTextures == other.customTextures
                && feedbackPass == other.feedbackPass;
        }

        /**
         * True when [other] compiles to the same programs and resources as this config and differs
         * at most in runtime parameter values, which can be updated without a rebuild.
         */
        bool sameProgram(const Config& other) const;
    };

private:
    static const std::string defaultShaderVertex;

    static const std::string defaultShaderFragment;
    static const std::string defaultSharpFragment;
    static const std::string crtShaderFragment;
    static const std::string lcdShaderFragment;

    static const std::unordered_map<std::string, std::string> cutUpscaleParams;
    static const std::string cutUpscaleVertex;
    static const std::string cutUpscaleFragment;

    static const std::unordered_map<std::string, std::string> cut2UpscaleParams;
    static const std::string cut2UpscalePass0Vertex;
    static const std::string cut2UpscalePass0Fragment;
    static const std::string cut2UpscalePass1Vertex;
    static const std::string cut2UpscalePass1Fragment;

    static const std::unordered_map<std::string, std::string> cut3UpscaleParams;
    static const std::string cut3UpscalePass0Vertex;
    static const std::string cut3UpscalePass0Fragment;
    static const std::string cut3UpscalePass1Vertex;
    static const std::string cut3UpscalePass1Fragment;
    static const std::string cut3UpscalePass2Vertex;
    static const std::string cut3UpscalePass2Fragment;

private:
    static std::string buildDefines(
        std::unordered_map<std::string, std::string> baseParams,
        std::unordered_map<std::string, std::string> customParams
    );

public:
    static Chain getShader(const Config& config);
    static Pass passthroughPass();
};

}

#endif //LIBRETRODROID_SHADERMANAGER_H
