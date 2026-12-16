/*
 *     Copyright (C) 2019  Filippo Scognamiglio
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

#include "javautils.h"

#include <algorithm>
#include <vector>

#include "jnistring.h"
#include "../log.h"

namespace libretrodroid {

jint JavaUtils::throwRetroException(JNIEnv* env, int errorCode) {
    const char *className = "com/swordfish/libretrodroid/RetroException";
    jclass clazz = env->FindClass(className);
    jmethodID constructor = env->GetMethodID(clazz, "<init>", "(I)V");
    auto exception = (jthrowable) env->NewObject(clazz, constructor, errorCode);
    return env->Throw(exception);
}

Variable JavaUtils::variableFromJava(JNIEnv *env, jobject obj) {
    jclass variableClass = env->FindClass("com/swordfish/libretrodroid/Variable");

    jfieldID jKeyField = env->GetFieldID(variableClass, "key", "Ljava/lang/String;");
    jfieldID jValueField = env->GetFieldID(variableClass, "value", "Ljava/lang/String;");

    auto key = JniString(env, (jstring) env->GetObjectField(obj, jKeyField));
    auto value = JniString(env, (jstring) env->GetObjectField(obj, jValueField));

    return Variable { key.stdString(), value.stdString() };
}

void JavaUtils::forEachOnJavaIterable(
    JNIEnv *env,
    jobject jList,
    const std::function<void(jobject)> &lambda
) {
    auto jIterableClass = env->GetObjectClass(jList);

    jobject jIterator = env->CallObjectMethod(
        jList,
        env->GetMethodID(jIterableClass, "iterator", "()Ljava/util/Iterator;")
    );
    jclass jIteratorClass = env->GetObjectClass(jIterator);

    jmethodID nextMethodID = env->GetMethodID(jIteratorClass, "next", "()Ljava/lang/Object;");
    jmethodID hasNextMethodID = env->GetMethodID(jIteratorClass, "hasNext", "()Z");

    while (env->CallBooleanMethod(jIterator, hasNextMethodID)) {
        lambda(env->CallObjectMethod(jIterator, nextMethodID));
    }
}

std::unordered_map<std::string, std::string> JavaUtils::stringMapFromJava(JNIEnv *env, jobject jMap) {
    jclass jMapClass = env->GetObjectClass(jMap);

    jmethodID keySetMethodId = env->GetMethodID(jMapClass, "keySet", "()Ljava/util/Set;");
    jmethodID getMethodId = env->GetMethodID (
        jMapClass,
        "get",
        "(Ljava/lang/Object;)Ljava/lang/Object;"
    );

    jobject jKeySet = env->CallObjectMethod(jMap, keySetMethodId);

    std::unordered_map<std::string, std::string> result;

    forEachOnJavaIterable(
        env, jKeySet, [&](jobject jKey) {
            jobject objValue = env->CallObjectMethod(jMap, getMethodId, jKey);

            std::string key = JniString(env, (jstring) jKey).stdString();
            std::string value = JniString(env, (jstring) objValue).stdString();
            result[key] = value;
        }
    );

    return result;
}

namespace {

std::vector<int> intArrayFromJava(JNIEnv* env, jintArray array) {
    if (array == nullptr) return {};
    jsize length = env->GetArrayLength(array);
    std::vector<int> result(length);
    if (length > 0) env->GetIntArrayRegion(array, 0, length, reinterpret_cast<jint*>(result.data()));
    return result;
}

std::vector<float> floatArrayFromJava(JNIEnv* env, jfloatArray array) {
    if (array == nullptr) return {};
    jsize length = env->GetArrayLength(array);
    std::vector<float> result(length);
    if (length > 0) env->GetFloatArrayRegion(array, 0, length, result.data());
    return result;
}

std::vector<uint8_t> byteArrayFromJava(JNIEnv* env, jbyteArray array) {
    if (array == nullptr) return {};
    jsize length = env->GetArrayLength(array);
    std::vector<uint8_t> result(length);
    if (length > 0) env->GetByteArrayRegion(array, 0, length, reinterpret_cast<jbyte*>(result.data()));
    return result;
}

std::vector<std::string> stringArrayFromJava(JNIEnv* env, jobjectArray array) {
    if (array == nullptr) return {};
    jsize length = env->GetArrayLength(array);
    std::vector<std::string> result;
    result.reserve(length);
    for (jsize i = 0; i < length; ++i) {
        auto element = (jstring) env->GetObjectArrayElement(array, i);
        result.push_back(JniString(env, element).stdString());
        env->DeleteLocalRef(element);
    }
    return result;
}

std::string stringFieldFromJava(JNIEnv* env, jobject obj, jfieldID field) {
    auto value = (jstring) env->GetObjectField(obj, field);
    if (value == nullptr) return {};
    std::string result = JniString(env, value).stdString();
    env->DeleteLocalRef(value);
    return result;
}

std::vector<ShaderManager::Pass> passesFromJava(JNIEnv* env, jobject jPasses) {
    std::vector<ShaderManager::Pass> passes;
    jclass jPassClass = env->FindClass("com/swordfish/libretrodroid/GLRetroShaderPass");
    jfieldID vertexField = env->GetFieldID(jPassClass, "vertex", "Ljava/lang/String;");
    jfieldID fragmentField = env->GetFieldID(jPassClass, "fragment", "Ljava/lang/String;");
    jfieldID filterField = env->GetFieldID(jPassClass, "filter", "I");
    jfieldID scaleTypeXField = env->GetFieldID(jPassClass, "scaleTypeX", "I");
    jfieldID scaleTypeYField = env->GetFieldID(jPassClass, "scaleTypeY", "I");
    jfieldID scaleXField = env->GetFieldID(jPassClass, "scaleX", "F");
    jfieldID scaleYField = env->GetFieldID(jPassClass, "scaleY", "F");
    jfieldID wrapField = env->GetFieldID(jPassClass, "wrap", "I");
    jfieldID mipmapInputField = env->GetFieldID(jPassClass, "mipmapInput", "Z");
    jfieldID floatFramebufferField = env->GetFieldID(jPassClass, "floatFramebuffer", "Z");
    jfieldID srgbFramebufferField = env->GetFieldID(jPassClass, "srgbFramebuffer", "Z");
    jfieldID frameCountModField = env->GetFieldID(jPassClass, "frameCountMod", "I");
    jfieldID aliasField = env->GetFieldID(jPassClass, "alias", "Ljava/lang/String;");
    jfieldID texturesField = env->GetFieldID(jPassClass, "textures", "[I");
    jfieldID parameterNamesField = env->GetFieldID(jPassClass, "parameterNames", "[Ljava/lang/String;");
    jfieldID parameterValuesField = env->GetFieldID(jPassClass, "parameterValues", "[F");
    jfieldID slangField = env->GetFieldID(jPassClass, "slang", "Z");
    jfieldID formatField = env->GetFieldID(jPassClass, "format", "Ljava/lang/String;");
    jfieldID compiledField = env->GetFieldID(jPassClass, "compiled", "[B");

    JavaUtils::forEachOnJavaIterable(env, jPasses, [&](jobject jPass) {
        ShaderManager::Pass pass;
        pass.vertex = stringFieldFromJava(env, jPass, vertexField);
        pass.fragment = stringFieldFromJava(env, jPass, fragmentField);
        pass.filter = ShaderManager::Filter(env->GetIntField(jPass, filterField));
        pass.scaleTypeX = ShaderManager::ScaleType(env->GetIntField(jPass, scaleTypeXField));
        pass.scaleTypeY = ShaderManager::ScaleType(env->GetIntField(jPass, scaleTypeYField));
        pass.scaleX = env->GetFloatField(jPass, scaleXField);
        pass.scaleY = env->GetFloatField(jPass, scaleYField);
        pass.wrap = ShaderManager::Wrap(env->GetIntField(jPass, wrapField));
        pass.mipmapInput = env->GetBooleanField(jPass, mipmapInputField);
        pass.floatFramebuffer = env->GetBooleanField(jPass, floatFramebufferField);
        pass.srgbFramebuffer = env->GetBooleanField(jPass, srgbFramebufferField);
        pass.frameCountMod = static_cast<unsigned>(std::max(0, (int) env->GetIntField(jPass, frameCountModField)));
        pass.alias = stringFieldFromJava(env, jPass, aliasField);
        pass.slang = env->GetBooleanField(jPass, slangField);
        pass.format = stringFieldFromJava(env, jPass, formatField);
        auto jCompiled = (jbyteArray) env->GetObjectField(jPass, compiledField);
        pass.compiled = byteArrayFromJava(env, jCompiled);
        if (jCompiled != nullptr) env->DeleteLocalRef(jCompiled);

        auto jTextures = (jintArray) env->GetObjectField(jPass, texturesField);
        pass.textures = intArrayFromJava(env, jTextures);
        env->DeleteLocalRef(jTextures);

        auto jNames = (jobjectArray) env->GetObjectField(jPass, parameterNamesField);
        auto jValues = (jfloatArray) env->GetObjectField(jPass, parameterValuesField);
        auto names = stringArrayFromJava(env, jNames);
        auto values = floatArrayFromJava(env, jValues);
        env->DeleteLocalRef(jNames);
        env->DeleteLocalRef(jValues);
        for (size_t i = 0; i < names.size() && i < values.size(); ++i) {
            pass.parameters.emplace_back(names[i], values[i]);
        }

        passes.push_back(std::move(pass));
        env->DeleteLocalRef(jPass);
    });
    return passes;
}

std::vector<ShaderManager::Texture> texturesFromJava(JNIEnv* env, jobject jTextures) {
    std::vector<ShaderManager::Texture> textures;
    if (jTextures == nullptr) return textures;
    jclass jTextureClass = env->FindClass("com/swordfish/libretrodroid/GLRetroShaderTexture");
    jfieldID nameField = env->GetFieldID(jTextureClass, "name", "Ljava/lang/String;");
    jfieldID widthField = env->GetFieldID(jTextureClass, "width", "I");
    jfieldID heightField = env->GetFieldID(jTextureClass, "height", "I");
    jfieldID rgbaField = env->GetFieldID(jTextureClass, "rgba", "[B");
    jfieldID filterField = env->GetFieldID(jTextureClass, "filter", "I");
    jfieldID mipmapField = env->GetFieldID(jTextureClass, "mipmap", "Z");
    jfieldID wrapField = env->GetFieldID(jTextureClass, "wrap", "I");

    JavaUtils::forEachOnJavaIterable(env, jTextures, [&](jobject jTexture) {
        ShaderManager::Texture texture;
        texture.name = stringFieldFromJava(env, jTexture, nameField);
        texture.width = env->GetIntField(jTexture, widthField);
        texture.height = env->GetIntField(jTexture, heightField);
        auto jRgba = (jbyteArray) env->GetObjectField(jTexture, rgbaField);
        texture.rgba = byteArrayFromJava(env, jRgba);
        env->DeleteLocalRef(jRgba);
        texture.filter = ShaderManager::Filter(env->GetIntField(jTexture, filterField));
        texture.mipmap = env->GetBooleanField(jTexture, mipmapField);
        texture.wrap = ShaderManager::Wrap(env->GetIntField(jTexture, wrapField));
        textures.push_back(std::move(texture));
        env->DeleteLocalRef(jTexture);
    });
    return textures;
}

}

ShaderManager::Config JavaUtils::shaderFromJava(JNIEnv *env, jobject obj) {
    jclass jShaderClass = env->FindClass("com/swordfish/libretrodroid/GLRetroShader");

    jfieldID jTypeField = env->GetFieldID(jShaderClass, "type", "I");
    jfieldID jParamsField = env->GetFieldID(jShaderClass, "params", "Ljava/util/Map;");
    jfieldID jPassesField = env->GetFieldID(jShaderClass, "passes", "Ljava/util/List;");
    jfieldID jTexturesField = env->GetFieldID(jShaderClass, "textures", "Ljava/util/List;");
    jfieldID jFeedbackPassField = env->GetFieldID(jShaderClass, "feedbackPass", "I");

    jobject jParams = env->GetObjectField(obj, jParamsField);

    int type = env->GetIntField(obj, jTypeField);
    std::unordered_map<std::string, std::string> params = stringMapFromJava(env, jParams);

    ShaderManager::Config config { ShaderManager::Type(type), params };

    if (type == static_cast<int>(ShaderManager::Type::SHADER_CUSTOM)) {
        jobject jPasses = env->GetObjectField(obj, jPassesField);
        config.customPasses = passesFromJava(env, jPasses);
        jobject jTextures = env->GetObjectField(obj, jTexturesField);
        config.customTextures = texturesFromJava(env, jTextures);
        config.feedbackPass = env->GetIntField(obj, jFeedbackPassField);
    }

    return config;
}

} //namespace libretrodroid
