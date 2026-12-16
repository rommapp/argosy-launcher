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

#include <jni.h>

#include <GLES3/gl3.h>

#include <array>
#include <exception>
#include <vector>

#include "log.h"
#include "shaderpipeline.h"
#include "utils/javautils.h"

namespace libretrodroid {

namespace {

const std::array<float, 12> PREVIEW_VERTICES { -1, -1, -1, 1, 1, -1, 1, -1, -1, 1, 1, 1 };
const std::array<float, 12> PREVIEW_COORDINATES { 0, 0, 0, 1, 1, 0, 1, 0, 0, 1, 1, 1 };

GLuint uploadFrame(const std::vector<uint8_t>& rgba, int width, int height) {
    GLuint texture = 0;
    glGenTextures(1, &texture);
    glBindTexture(GL_TEXTURE_2D, texture);
    glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
    glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, rgba.data());
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    glBindTexture(GL_TEXTURE_2D, 0);
    return texture;
}

std::vector<uint8_t> renderPreview(
    const ShaderManager::Config& config,
    const std::vector<uint8_t>& rgba,
    int width,
    int height,
    int outputWidth,
    int outputHeight
) {
    GLuint source = uploadFrame(rgba, width, height);
    std::array<float, 9> sensors {};

    ShaderPipeline::Frame frame;
    frame.sourceTexture = source;
    frame.sourceTextureWidth = static_cast<float>(width);
    frame.sourceTextureHeight = static_cast<float>(height);
    frame.sourceInputWidth = static_cast<float>(width);
    frame.sourceInputHeight = static_cast<float>(height);
    frame.screenWidth = static_cast<unsigned>(outputWidth);
    frame.screenHeight = static_cast<unsigned>(outputHeight);
    frame.viewportWidth = static_cast<float>(outputWidth);
    frame.viewportHeight = static_cast<float>(outputHeight);
    frame.sourceCoordinates = &PREVIEW_COORDINATES;
    frame.frameCoordinates = &PREVIEW_COORDINATES;
    frame.cropCoordinates = &PREVIEW_COORDINATES;
    frame.framebufferCoordinates = &PREVIEW_COORDINATES;
    frame.framebufferVertices = &PREVIEW_VERTICES;
    frame.foregroundVertices = &PREVIEW_VERTICES;
    frame.screenDensity = static_cast<float>(outputHeight) / static_cast<float>(height);
    frame.sensors = &sensors;
    frame.originalAspect = static_cast<float>(width) / static_cast<float>(height);
    frame.originalAspectRotated = frame.originalAspect;
    frame.advance = true;

    std::vector<uint8_t> pixels;
    ShaderPipeline pipeline;
    if (pipeline.load(ShaderManager::getShader(config), 3)) {
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glClearColor(0.0F, 0.0F, 0.0F, 1.0F);
        glClear(GL_COLOR_BUFFER_BIT);
        pipeline.render(frame);
        pixels.resize(static_cast<size_t>(outputWidth) * outputHeight * 4);
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glReadPixels(0, 0, outputWidth, outputHeight, GL_RGBA, GL_UNSIGNED_BYTE, pixels.data());
    } else {
        LOGE("Shader preview chain failed to load");
    }
    pipeline.release();
    glDeleteTextures(1, &source);
    return pixels;
}

}

}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_swordfish_libretrodroid_LibretroDroid_renderShaderPreview(
    JNIEnv* env,
    jclass,
    jobject shader,
    jbyteArray rgba,
    jint width,
    jint height,
    jint outputWidth,
    jint outputHeight
) {
    using namespace libretrodroid;
    if (shader == nullptr || rgba == nullptr || width <= 0 || height <= 0 || outputWidth <= 0 || outputHeight <= 0) {
        return nullptr;
    }
    jsize length = env->GetArrayLength(rgba);
    if (static_cast<long long>(length) < static_cast<long long>(width) * height * 4) return nullptr;

    std::vector<uint8_t> input(static_cast<size_t>(length));
    env->GetByteArrayRegion(rgba, 0, length, reinterpret_cast<jbyte*>(input.data()));

    try {
        auto pixels = renderPreview(JavaUtils::shaderFromJava(env, shader), input, width, height, outputWidth, outputHeight);
        if (pixels.empty()) return nullptr;
        jbyteArray result = env->NewByteArray(static_cast<jsize>(pixels.size()));
        env->SetByteArrayRegion(result, 0, static_cast<jsize>(pixels.size()), reinterpret_cast<const jbyte*>(pixels.data()));
        return result;
    } catch (const std::exception& exception) {
        LOGE("Shader preview failed: %s", exception.what());
        return nullptr;
    }
}
