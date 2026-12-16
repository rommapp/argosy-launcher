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

#include "slangartifact.h"

#include <cstring>
#include <string>

namespace libretrodroid {

namespace {

constexpr uint32_t ARTIFACT_MAGIC = 0x474C5341U;
constexpr uint32_t ARTIFACT_LAYOUT = 1;
constexpr uint32_t MAX_COUNT = 1U << 24U;

class Writer {
public:
    std::vector<uint8_t> bytes;

    template <typename T>
    void value(T item) {
        size_t offset = bytes.size();
        bytes.resize(offset + sizeof(T));
        std::memcpy(bytes.data() + offset, &item, sizeof(T));
    }

    void text(const std::string& item) {
        value(static_cast<uint32_t>(item.size()));
        bytes.insert(bytes.end(), item.begin(), item.end());
    }

    void flag(bool item) { value(static_cast<uint8_t>(item ? 1 : 0)); }
};

class Reader {
public:
    explicit Reader(const std::vector<uint8_t>& source) : bytes(source) {}

    bool ok = true;

    template <typename T>
    T value() {
        T item {};
        if (!ok || position + sizeof(T) > bytes.size()) {
            ok = false;
            return item;
        }
        std::memcpy(&item, bytes.data() + position, sizeof(T));
        position += sizeof(T);
        return item;
    }

    std::string text() {
        auto length = value<uint32_t>();
        if (!ok || position + length > bytes.size()) {
            ok = false;
            return {};
        }
        std::string item(reinterpret_cast<const char*>(bytes.data() + position), length);
        position += length;
        return item;
    }

    bool flag() { return value<uint8_t>() != 0; }

    uint32_t count() {
        auto item = value<uint32_t>();
        if (item > MAX_COUNT) ok = false;
        return ok ? item : 0;
    }

    bool finished() const { return ok && position == bytes.size(); }

private:
    const std::vector<uint8_t>& bytes;
    size_t position = 0;
};

void writeMeta(Writer& writer, const SlangSemanticMeta& meta) {
    writer.value(static_cast<uint64_t>(meta.uboOffset));
    writer.value(static_cast<uint64_t>(meta.pushConstantOffset));
    writer.value(static_cast<uint32_t>(meta.numComponents));
    writer.flag(meta.uniform);
    writer.flag(meta.pushConstant);
}

SlangSemanticMeta readMeta(Reader& reader) {
    SlangSemanticMeta meta;
    meta.uboOffset = static_cast<size_t>(reader.value<uint64_t>());
    meta.pushConstantOffset = static_cast<size_t>(reader.value<uint64_t>());
    meta.numComponents = reader.value<uint32_t>();
    meta.uniform = reader.flag();
    meta.pushConstant = reader.flag();
    return meta;
}

void writeTextureMeta(Writer& writer, const SlangTextureSemanticMeta& meta) {
    writer.value(static_cast<uint64_t>(meta.uboOffset));
    writer.value(static_cast<uint64_t>(meta.pushConstantOffset));
    writer.value(static_cast<uint32_t>(meta.binding));
    writer.value(static_cast<uint32_t>(meta.stageMask));
    writer.flag(meta.texture);
    writer.flag(meta.uniform);
    writer.flag(meta.pushConstant);
}

SlangTextureSemanticMeta readTextureMeta(Reader& reader) {
    SlangTextureSemanticMeta meta;
    meta.uboOffset = static_cast<size_t>(reader.value<uint64_t>());
    meta.pushConstantOffset = static_cast<size_t>(reader.value<uint64_t>());
    meta.binding = reader.value<uint32_t>();
    meta.stageMask = reader.value<uint32_t>();
    meta.texture = reader.flag();
    meta.uniform = reader.flag();
    meta.pushConstant = reader.flag();
    return meta;
}

void writeIndices(Writer& writer, const std::vector<unsigned>& indices) {
    writer.value(static_cast<uint32_t>(indices.size()));
    for (unsigned index : indices) writer.value(static_cast<uint32_t>(index));
}

std::vector<unsigned> readIndices(Reader& reader) {
    std::vector<unsigned> indices(reader.count());
    for (auto& index : indices) index = reader.value<uint32_t>();
    return indices;
}

}

std::vector<uint8_t> slangSerialize(const SlangProgram& program) {
    Writer writer;
    writer.value(ARTIFACT_MAGIC);
    writer.value(ARTIFACT_LAYOUT);
    writer.text(program.vertex);
    writer.text(program.fragment);
    writeIndices(writer, program.attributeLocations);
    writeIndices(writer, program.textureBindings);

    const auto& reflection = program.reflection;
    writer.value(static_cast<uint64_t>(reflection.uboSize));
    writer.value(static_cast<uint64_t>(reflection.pushConstantSize));
    writer.value(static_cast<uint32_t>(reflection.uboBinding));
    writer.value(static_cast<uint32_t>(reflection.uboStageMask));
    writer.value(static_cast<uint32_t>(reflection.pushConstantStageMask));
    for (const auto& metas : reflection.semanticTextures) {
        writer.value(static_cast<uint32_t>(metas.size()));
        for (const auto& meta : metas) writeTextureMeta(writer, meta);
    }
    for (const auto& meta : reflection.semantics) writeMeta(writer, meta);
    writer.value(static_cast<uint32_t>(reflection.semanticFloatParameters.size()));
    for (const auto& meta : reflection.semanticFloatParameters) writeMeta(writer, meta);
    return writer.bytes;
}

bool slangDeserialize(const std::vector<uint8_t>& bytes, SlangProgram& out) {
    Reader reader(bytes);
    if (reader.value<uint32_t>() != ARTIFACT_MAGIC || reader.value<uint32_t>() != ARTIFACT_LAYOUT) return false;

    SlangProgram program;
    program.vertex = reader.text();
    program.fragment = reader.text();
    program.attributeLocations = readIndices(reader);
    program.textureBindings = readIndices(reader);

    auto& reflection = program.reflection;
    reflection.uboSize = static_cast<size_t>(reader.value<uint64_t>());
    reflection.pushConstantSize = static_cast<size_t>(reader.value<uint64_t>());
    reflection.uboBinding = reader.value<uint32_t>();
    reflection.uboStageMask = reader.value<uint32_t>();
    reflection.pushConstantStageMask = reader.value<uint32_t>();
    for (auto& metas : reflection.semanticTextures) {
        metas.resize(reader.count());
        for (auto& meta : metas) meta = readTextureMeta(reader);
    }
    for (auto& meta : reflection.semantics) meta = readMeta(reader);
    reflection.semanticFloatParameters.resize(reader.count());
    for (auto& meta : reflection.semanticFloatParameters) meta = readMeta(reader);

    if (!reader.finished()) return false;
    out = std::move(program);
    return true;
}

}
