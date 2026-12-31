#pragma once
#include "LimbusRichText.h"

namespace limbus_rich_text {
template <class Table>
inline bool translate_presentation_text(std::string_view source, const Table &index, std::string *output) {
    std::string prefix, suffix;
    auto body = source;
    for (size_t layer = 0; layer < 16; ++layer) {
        const auto opening = tag_at(body, 0);
        if (!opening.end || opening.closing) break;
        std::string_view cosmetic_name;
        for (auto name : {"color", "b", "i", "u", "s", "size", "alpha", "font-weight"})
            if (equal_ascii(opening.name, name)) { cosmetic_name = name; break; }
        if (cosmetic_name.empty()) break;
        size_t closing_start = body.npos;
        size_t depth = 1;
        for (size_t offset = opening.end; offset < body.size();) {
            const auto tag = tag_at(body, offset);
            if (!tag.end) { ++offset; continue; }
            if (equal_ascii(tag.name, cosmetic_name)) {
                if (tag.closing) --depth; else ++depth;
                if (depth == 0) {
                    if (tag.end == body.size()) closing_start = offset;
                    break;
                }
            }
            offset = tag.end;
        }
        if (closing_start == body.npos) break;
        prefix.append(body.substr(0, opening.end));
        suffix.insert(0, body.substr(closing_start));
        body = body.substr(opening.end, closing_start - opening.end);
        if (body.empty()) break;
        const auto match = index.find(body);
        if (match != index.end()) {
            *output = prefix + std::string(match->second) + suffix;
            return true;
        }
    }
    return false;
}
}
