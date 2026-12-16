#include <jni.h>
#include "video.h"
#include "slang/slangartifact.h"
#include "libretro/libretro-common/include/libretro.h"

#include <EGL/egl.h>
#include <EGL/eglext.h>

#include <cstdlib>
#include <string>

namespace {

struct OffscreenContext {
    EGLDisplay display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    EGLContext context = EGL_NO_CONTEXT;
    EGLSurface surface = EGL_NO_SURFACE;

    bool initialize() {
        if (!eglInitialize(display, nullptr, nullptr)) return false;
        const EGLint attributes[] = {
            EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT,
            EGL_SURFACE_TYPE, EGL_PBUFFER_BIT,
            EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8,
            EGL_NONE
        };
        EGLConfig config;
        EGLint count = 0;
        if (!eglChooseConfig(display, attributes, &config, 1, &count) || count != 1) return false;
        const EGLint contextAttributes[] = {EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE};
        context = eglCreateContext(display, config, EGL_NO_CONTEXT, contextAttributes);
        const EGLint surfaceAttributes[] = {EGL_WIDTH, 8, EGL_HEIGHT, 12, EGL_NONE};
        surface = eglCreatePbufferSurface(display, config, surfaceAttributes);
        return context != EGL_NO_CONTEXT && surface != EGL_NO_SURFACE &&
            eglMakeCurrent(display, surface, surface, context);
    }

    ~OffscreenContext() {
        eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
        if (surface != EGL_NO_SURFACE) eglDestroySurface(display, surface);
        if (context != EGL_NO_CONTEXT) eglDestroyContext(display, context);
        eglTerminate(display);
    }
};

const char* const VERTEX = R"(
    attribute vec4 VertexCoord;
    attribute vec2 TexCoord;
    varying vec2 uv;
    void main() {
        gl_Position = VertexCoord;
        uv = TexCoord;
    }
)";

void fillFrame(uint32_t (&pixels)[6], uint32_t xrgb) {
    for (auto& pixel : pixels) pixel = xrgb;
}

jstring verifyBuiltinInputs(JNIEnv* env) {
    using namespace libretrodroid;

    GLuint source = 0;
    glGenTextures(1, &source);
    glBindTexture(GL_TEXTURE_2D, source);
    uint8_t texels[4 * 6 * 4] {};
    for (int y = 0; y < 6; ++y) {
        for (int x = 0; x < 4; ++x) {
            uint8_t* texel = texels + (y * 4 + x) * 4;
            bool content = x < 2 && y < 3;
            texel[0] = content ? 255 : 0;
            texel[2] = content ? 0 : 255;
            texel[3] = 255;
        }
    }
    glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, 4, 6, 0, GL_RGBA, GL_UNSIGNED_BYTE, texels);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
    glBindTexture(GL_TEXTURE_2D, 0);

    const std::string legacyVertex = R"(
        attribute vec4 vPosition;
        attribute vec2 vCoordinate;
        varying vec2 uv;
        void main() {
            gl_Position = vPosition;
            uv = vCoordinate;
        }
    )";
    ShaderManager::Pass flags { legacyVertex, R"(
        precision highp float;
        uniform sampler2D texture;
        varying vec2 uv;
        void main() { gl_FragColor = vec4(0.0, texture2D(texture, uv).r, 0.0, 1.0); }
    )" };
    ShaderManager::Pass combine { legacyVertex, R"(
        precision highp float;
        uniform sampler2D texture;
        uniform sampler2D previousPass;
        uniform vec2 textureSize;
        varying vec2 uv;
        void main() {
            vec3 original = texture2D(texture, uv).rgb;
            bool sized = all(equal(textureSize, vec2(2.0, 3.0)));
            gl_FragColor = vec4(sized ? original.r : 1.0, texture2D(previousPass, uv).g, original.b, 1.0);
        }
    )", ShaderManager::Filter::NEAREST };
    ShaderManager::Chain chain { { flags, combine }, false, {}, -1, true };

    std::array<float, 12> quad { -1, -1, -1, 1, 1, -1, 1, -1, -1, 1, 1, 1 };
    std::array<float, 12> full { 0, 0, 0, 1, 1, 0, 1, 0, 0, 1, 1, 1 };
    std::array<float, 12> content { 0, 0, 0, 0.5F, 0.5F, 0, 0.5F, 0, 0, 0.5F, 0.5F, 0.5F };
    std::array<float, 9> sensors {};

    ShaderPipeline::Frame frame;
    frame.sourceTexture = source;
    frame.sourceTextureWidth = 4;
    frame.sourceTextureHeight = 6;
    frame.sourceInputWidth = 2;
    frame.sourceInputHeight = 3;
    frame.screenWidth = 8;
    frame.screenHeight = 12;
    frame.viewportWidth = 8;
    frame.viewportHeight = 12;
    frame.sourceCoordinates = &content;
    frame.frameCoordinates = &content;
    frame.cropCoordinates = &full;
    frame.framebufferCoordinates = &full;
    frame.framebufferVertices = &quad;
    frame.foregroundVertices = &quad;
    frame.sensors = &sensors;
    frame.advance = true;

    ShaderPipeline pipeline;
    if (!pipeline.load(chain, 3)) {
        glDeleteTextures(1, &source);
        return env->NewStringUTF("built-in style chain failed to load");
    }
    pipeline.render(frame);

    unsigned char pixel[4] {};
    glReadPixels(4, 6, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, pixel);
    GLenum error = glGetError();
    pipeline.release();
    glDeleteTextures(1, &source);

    if (pixel[0] == 0 && pixel[1] == 255 && pixel[2] == 255 && error == GL_NO_ERROR) return nullptr;
    std::string message = "built-in inputs: RGB=" + std::to_string(pixel[0]) + "," +
        std::to_string(pixel[1]) + "," + std::to_string(pixel[2]) + ", GL error=" + std::to_string(error);
    return env->NewStringUTF(message.c_str());
}

const char* const SLANG_FIRST_VERTEX = R"(#version 450
layout(std140, set = 0, binding = 0) uniform UBO { mat4 MVP; } global;
layout(location = 0) in vec4 Position;
layout(location = 1) in vec2 TexCoord;
layout(location = 0) out vec2 vTexCoord;
void main() {
    gl_Position = global.MVP * Position;
    vTexCoord = TexCoord;
}
)";

const char* const SLANG_FIRST_FRAGMENT = R"(#version 450
layout(location = 0) in vec2 vTexCoord;
layout(location = 0) out vec4 FragColor;
layout(set = 0, binding = 2) uniform sampler2D Source;
void main() {
    FragColor = vec4(0.0, texture(Source, vTexCoord).r, 0.0, 1.0);
}
)";

const char* const SLANG_SECOND_VERTEX = R"(#version 450
layout(std140, set = 0, binding = 0) uniform UBO { mat4 MVP; uint FrameCount; } global;
layout(push_constant) uniform Push { vec4 SourceSize; float LEVEL; } params;
layout(location = 0) in vec4 Position;
layout(location = 1) in vec2 TexCoord;
layout(location = 0) out vec2 vTexCoord;
void main() {
    gl_Position = global.MVP * Position;
    vTexCoord = TexCoord;
}
)";

const char* const SLANG_SECOND_FRAGMENT = R"(#version 450
layout(std140, set = 0, binding = 0) uniform UBO { mat4 MVP; uint FrameCount; } global;
layout(push_constant) uniform Push { vec4 SourceSize; float LEVEL; } params;
layout(location = 0) in vec2 vTexCoord;
layout(location = 0) out vec4 FragColor;
layout(set = 0, binding = 1) uniform sampler2D Original;
layout(set = 0, binding = 2) uniform sampler2D PassOutput0;
void main() {
    float sized = params.SourceSize.x == 4.0 && params.SourceSize.y == 6.0 ? 1.0 : 0.0;
    FragColor = vec4(
        texture(Original, vTexCoord).r * params.LEVEL,
        texture(PassOutput0, vTexCoord).g * sized,
        float(global.FrameCount) / 255.0,
        1.0
    );
}
)";

bool compileSlangForTest(libretrodroid::ShaderManager::Pass& pass, unsigned passNumber) {
    using namespace libretrodroid;
    std::vector<std::string> parameterNames;
    for (const auto& parameter : pass.parameters) parameterNames.push_back(parameter.first);
    SlangPassContext context;
    if (!slangBuildContext(passNumber, { "", "" }, {}, parameterNames, context)) return false;
    SlangProgram program;
    if (!slangCompilePass(pass.vertex, pass.fragment, context, 300, program)) return false;
    pass.compiled = slangSerialize(program);
    return true;
}

jstring verifySlangChain(JNIEnv* env) {
    using namespace libretrodroid;

    GLuint source = 0;
    glGenTextures(1, &source);
    glBindTexture(GL_TEXTURE_2D, source);
    uint8_t texels[2 * 3 * 4] {};
    for (int i = 0; i < 6; ++i) {
        texels[i * 4] = 255;
        texels[i * 4 + 3] = 255;
    }
    glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, 2, 3, 0, GL_RGBA, GL_UNSIGNED_BYTE, texels);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
    glBindTexture(GL_TEXTURE_2D, 0);

    ShaderManager::Pass first { SLANG_FIRST_VERTEX, SLANG_FIRST_FRAGMENT, ShaderManager::Filter::NEAREST };
    first.scaleTypeX = ShaderManager::ScaleType::SOURCE;
    first.scaleTypeY = ShaderManager::ScaleType::SOURCE;
    first.scaleX = 2.0F;
    first.scaleY = 2.0F;
    first.parameters = { { "LEVEL", 0.25F } };
    first.slang = true;
    ShaderManager::Pass second { SLANG_SECOND_VERTEX, SLANG_SECOND_FRAGMENT, ShaderManager::Filter::NEAREST };
    second.parameters = { { "LEVEL", 0.25F } };
    second.slang = true;

    ShaderManager::Chain uncompiled { { first, second }, false, {}, -1, false };
    ShaderPipeline refusing;
    if (refusing.load(uncompiled, 3)) {
        glDeleteTextures(1, &source);
        return env->NewStringUTF("an uncompiled slang chain loaded; the GL thread must never compile slang");
    }

    if (!compileSlangForTest(first, 0) || !compileSlangForTest(second, 1)) {
        glDeleteTextures(1, &source);
        return env->NewStringUTF("slang chain failed to compile off the GL path");
    }
    SlangProgram roundTrip;
    if (!slangDeserialize(second.compiled, roundTrip) || roundTrip.fragment.empty()) {
        glDeleteTextures(1, &source);
        return env->NewStringUTF("compiled slang artifact does not read back");
    }
    ShaderManager::Chain chain { { first, second }, false, {}, -1, false };

    std::array<float, 12> quad { -1, -1, -1, 1, 1, -1, 1, -1, -1, 1, 1, 1 };
    std::array<float, 12> full { 0, 0, 0, 1, 1, 0, 1, 0, 0, 1, 1, 1 };
    std::array<float, 9> sensors {};

    ShaderPipeline::Frame frame;
    frame.sourceTexture = source;
    frame.sourceTextureWidth = 2;
    frame.sourceTextureHeight = 3;
    frame.sourceInputWidth = 2;
    frame.sourceInputHeight = 3;
    frame.screenWidth = 8;
    frame.screenHeight = 12;
    frame.viewportWidth = 8;
    frame.viewportHeight = 12;
    frame.sourceCoordinates = &full;
    frame.frameCoordinates = &full;
    frame.cropCoordinates = &full;
    frame.framebufferCoordinates = &full;
    frame.framebufferVertices = &quad;
    frame.foregroundVertices = &quad;
    frame.sensors = &sensors;
    frame.frameCount = 3;
    frame.advance = true;

    ShaderPipeline pipeline;
    if (!pipeline.load(chain, 3)) {
        glDeleteTextures(1, &source);
        return env->NewStringUTF("compiled slang chain failed to load");
    }
    glBindFramebuffer(GL_FRAMEBUFFER, 0);
    glClearColor(0.0F, 0.0F, 0.0F, 1.0F);
    glClear(GL_COLOR_BUFFER_BIT);
    pipeline.render(frame);

    unsigned char pixel[4] {};
    glReadPixels(4, 6, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, pixel);
    GLenum error = glGetError();
    pipeline.release();
    glDeleteTextures(1, &source);

    bool matches = std::abs(pixel[0] - 64) <= 1 && pixel[1] == 255 && std::abs(pixel[2] - 3) <= 1;
    if (matches && error == GL_NO_ERROR) return nullptr;
    std::string message = "slang chain: RGB=" + std::to_string(pixel[0]) + "," +
        std::to_string(pixel[1]) + "," + std::to_string(pixel[2]) + ", GL error=" + std::to_string(error);
    return env->NewStringUTF(message.c_str());
}

}

extern "C" JNIEXPORT jstring JNICALL
Java_com_swordfish_libretrodroid_ShaderPipelineNativeTest_verifyPipeline(JNIEnv* env, jobject) {
    OffscreenContext context;
    if (!context.initialize()) return env->NewStringUTF("Cannot create offscreen GLES context");

    using namespace libretrodroid;
    auto custom = [](std::vector<ShaderManager::Pass> passes, std::vector<ShaderManager::Texture> textures = {}) {
        ShaderManager::Config config { ShaderManager::Type::SHADER_CUSTOM };
        config.customPasses = std::move(passes);
        config.customTextures = std::move(textures);
        return config;
    };

    ShaderManager::Pass counter { VERTEX, R"(
        precision highp float;
        uniform float LEVEL;
        uniform int FrameCount;
        varying vec2 uv;
        void main() { gl_FragColor = vec4(LEVEL, float(FrameCount) / 255.0, 0.0, 1.0); }
    )" };
    counter.parameters = { { "LEVEL", 0.25F } };

    Video::RenderingOptions options {false, 2, 3, false, false, 3, RETRO_PIXEL_FORMAT_XRGB8888};
    Video video(options, custom({ counter }), true, 0.0f, false, false, Rect(0, 0, 1, 1), {});
    video.updateScreenSize(8, 12);
    video.updateAspectRatio(2.0f / 3.0f);

    uint32_t pixels[6] {};
    auto newFrame = [&](uint32_t xrgb) {
        fillFrame(pixels, xrgb);
        video.onNewFrame(pixels, 2, 3, 2 * sizeof(uint32_t));
    };
    auto expect = [&](const char* checkpoint, int red, int green, int blue) -> jstring {
        video.renderFrame(true);
        unsigned char pixel[4] {};
        glReadPixels(4, 6, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, pixel);
        GLenum error = glGetError();
        bool matches = std::abs(pixel[0] - red) <= 1 && std::abs(pixel[1] - green) <= 1
            && std::abs(pixel[2] - blue) <= 1 && error == GL_NO_ERROR;
        if (matches) return nullptr;
        std::string message = std::string(checkpoint) + ": RGB=" + std::to_string(pixel[0]) + "," +
            std::to_string(pixel[1]) + "," + std::to_string(pixel[2]) + ", GL error=" + std::to_string(error);
        return env->NewStringUTF(message.c_str());
    };

    newFrame(0);
    if (auto failure = expect("first emulated frame", 64, 1, 0)) return failure;
    if (auto failure = expect("redraw without a new frame keeps FrameCount", 64, 1, 0)) return failure;

    counter.parameters = { { "LEVEL", 0.75F } };
    video.updateShaderType(custom({ counter }));
    if (auto failure = expect("parameter change applies", 191, 1, 0)) return failure;
    newFrame(0);
    if (auto failure = expect("next emulated frame advances FrameCount", 191, 2, 0)) return failure;

    counter.frameCountMod = 2;
    video.updateShaderType(custom({ counter }));
    if (auto failure = expect("frame_count_mod wraps FrameCount", 191, 0, 0)) return failure;

    ShaderManager::Pass history { VERTEX, R"(
        precision highp float;
        uniform sampler2D PrevTexture;
        uniform sampler2D Prev1Texture;
        varying vec2 uv;
        void main() { gl_FragColor = vec4(texture2D(PrevTexture, uv).rg, texture2D(Prev1Texture, uv).r, 1.0); }
    )" };
    video.updateShaderType(custom({ history }));
    newFrame(0x00FF0000);
    if (auto failure = expect("history starts black", 0, 0, 0)) return failure;
    newFrame(0x0000FF00);
    if (auto failure = expect("Prev is the previous frame", 255, 0, 0)) return failure;
    newFrame(0x00000000);
    if (auto failure = expect("Prev1 is two frames back", 0, 255, 255)) return failure;

    ShaderManager::Pass lookup { VERTEX, R"(
        precision highp float;
        uniform sampler2D ColorLUT;
        varying vec2 uv;
        void main() { gl_FragColor = vec4(texture2D(ColorLUT, vec2(0.5)).rgb, 1.0); }
    )" };
    lookup.textures = { 0 };
    ShaderManager::Texture lut { "ColorLUT", 1, 1, { 0, 0, 255, 255 } };
    video.updateShaderType(custom({ lookup }, { lut }));
    if (auto failure = expect("lookup texture", 0, 0, 255)) return failure;

    ShaderManager::Pass half { VERTEX, R"(
        precision highp float;
        uniform sampler2D Texture;
        varying vec2 uv;
        void main() { gl_FragColor = vec4(0.0, 0.0, 1.0, 1.0); }
    )" };
    half.scaleTypeX = ShaderManager::ScaleType::VIEWPORT;
    half.scaleTypeY = ShaderManager::ScaleType::VIEWPORT;
    half.scaleX = 0.5F;
    half.scaleY = 0.5F;
    half.alias = "HalfPass";
    ShaderManager::Pass probe { VERTEX, R"(
        precision highp float;
        uniform sampler2D Texture;
        uniform sampler2D HalfPassTexture;
        uniform sampler2D Pass1Texture;
        uniform vec2 InputSize;
        uniform vec2 OutputSize;
        varying vec2 uv;
        void main() {
            bool sized = all(equal(InputSize, vec2(4.0, 6.0))) && all(equal(OutputSize, vec2(8.0, 12.0)));
            float samples = texture2D(HalfPassTexture, uv).b * texture2D(Pass1Texture, uv).b;
            gl_FragColor = vec4(0.0, sized ? 1.0 : 0.0, samples, 1.0);
        }
    )" };
    video.updateShaderType(custom({ half, probe }));
    if (auto failure = expect("viewport scale, alias and PassN", 0, 255, 255)) return failure;

    ShaderManager::Pass overwrite { VERTEX, R"(
        precision highp float;
        varying vec2 uv;
        void main() { gl_FragColor = vec4(0.0, 0.0, 1.0, 1.0); }
    )" };
    ShaderManager::Pass original { VERTEX, R"(
        precision highp float;
        uniform sampler2D PassPrev2Texture;
        uniform vec2 PassPrev2InputSize;
        varying vec2 uv;
        void main() {
            bool sized = all(equal(PassPrev2InputSize, vec2(2.0, 3.0)));
            gl_FragColor = vec4(texture2D(PassPrev2Texture, uv).r, sized ? 1.0 : 0.0, 0.0, 1.0);
        }
    )" };
    video.updateShaderType(custom({ overwrite, original }));
    newFrame(0x00FF0000);
    if (auto failure = expect("PassPrev of the pass count reads the original frame", 255, 255, 0)) return failure;

    if (auto failure = verifyBuiltinInputs(env)) return failure;
    return verifySlangChain(env);
}
