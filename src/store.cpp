#include "store.hpp"

#include <cstdio>
#include <string>

namespace apex {
namespace {
std::string trim(const std::string& value) {
    const size_t first = value.find_first_not_of(" \t\r\n");
    if (first == std::string::npos) return std::string();
    const size_t last = value.find_last_not_of(" \t\r\n");
    return value.substr(first, last - first + 1);
}
}

bool Store::loadCatalog(const std::string& path) {
    games_.clear();
    downloadUrls_.clear();
    FILE* file = std::fopen(path.c_str(), "rb");
    if (!file) return false;

    char buffer[8192];
    while (std::fgets(buffer, sizeof(buffer), file)) {
        const std::string line = trim(buffer);
        if (line.empty() || line[0] == '#') continue;
        const size_t separator = line.find('|');
        if (separator == std::string::npos) continue;
        const std::string id = trim(line.substr(0, separator));
        const std::string url = trim(line.substr(separator + 1));
        if (id.empty() || url.compare(0, 8, "https://") != 0) continue;
        downloadUrls_[id] = url;
    }
    std::fclose(file);
    return true;
}

const std::vector<Game>& Store::games() const { return games_; }

std::string Store::downloadUrl(const std::string& gameId) const {
    const auto it = downloadUrls_.find(gameId);
    return it == downloadUrls_.end() ? std::string() : it->second;
}
} // namespace apex
