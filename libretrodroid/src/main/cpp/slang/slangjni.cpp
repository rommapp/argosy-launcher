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

#include <exception>
#include <string>
#include <vector>

#include "slangartifact.h"
#include "slangcompiler.h"
#include "../log.h"
#include "../utils/jnistring.h"

namespace {

std::string stringFrom(JNIEnv* env, jstring value) {
    if (value == nullptr) return {};
    return JniString(env, value).stdString();
}

std::vector<std::string> stringsFrom(JNIEnv* env, jobjectArray array) {
    std::vector<std::string> result;
    if (array == nullptr) return result;
    jsize length = env->GetArrayLength(array);
    for (jsize i = 0; i < length; ++i) {
        auto element = static_cast<jstring>(env->GetObjectArrayElement(array, i));
        result.push_back(stringFrom(env, element));
        if (element != nullptr) env->DeleteLocalRef(element);
    }
    return result;
}

}

extern "C" JNIEXPORT jstring JNICALL
Java_com_swordfish_libretrodroid_LibretroDroid_slangCompilerVersion(JNIEnv* env, jclass) {
    return env->NewStringUTF(libretrodroid::SLANG_COMPILER_VERSION);
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_swordfish_libretrodroid_LibretroDroid_compileSlangPass(
    JNIEnv* env,
    jclass,
    jstring vertex,
    jstring fragment,
    jint passNumber,
    jobjectArray aliases,
    jobjectArray textureNames,
    jobjectArray parameterNames,
    jint glslVersion
) {
    using namespace libretrodroid;
    try {
        SlangPassContext context;
        bool mapped = slangBuildContext(
            static_cast<unsigned>(passNumber),
            stringsFrom(env, aliases),
            stringsFrom(env, textureNames),
            stringsFrom(env, parameterNames),
            context
        );
        if (!mapped) return nullptr;

        SlangProgram program;
        if (!slangCompilePass(stringFrom(env, vertex), stringFrom(env, fragment), context,
                              static_cast<unsigned>(glslVersion), program)) {
            return nullptr;
        }

        auto bytes = slangSerialize(program);
        jbyteArray result = env->NewByteArray(static_cast<jsize>(bytes.size()));
        env->SetByteArrayRegion(result, 0, static_cast<jsize>(bytes.size()), reinterpret_cast<const jbyte*>(bytes.data()));
        return result;
    } catch (const std::exception& exception) {
        LOGE("[Slang] Compiling pass %d failed: %s", passNumber, exception.what());
        return nullptr;
    }
}
