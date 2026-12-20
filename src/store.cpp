#include "store.hpp"

#include <cstdio>
#include <string>
#include <vector>

namespace apex {
namespace {
std::string trim(const std::string& value) {
    const size_t first = value.find_first_not_of(" \t\r\n");
    if (first == std::string::npos) return std::string();
    const size_t last = value.find_last_not_of(" \t\r\n");
    return value.substr(first, last - first + 1);
}

std::vector<std::string> splitTabs(const std::string& line) {
    std::vector<std::string> fields;
    size_t start = 0;
    for (;;) {
        const size_t tab = line.find('\t', start);
        if (tab == std::string::npos) {
            fields.push_back(line.substr(start));
            break;
        }
        fields.push_back(line.substr(start, tab - start));
        start = tab + 1;
    }
    return fields;
}
}

bool Store::loadCatalog(const std::string& gamesPath, const std::string& downloadsPath) {
    games_.clear();
    downloadUrls_.clear();

    FILE* gamesFile = std::fopen(gamesPath.c_str(), "rb");
    if (gamesFile) {
        char buffer[4096];
        while (std::fgets(buffer, sizeof(buffer), gamesFile)) {
            const std::string line = trim(buffer);
            if (line.empty() || line[0] == '#') continue;
            const std::vector<std::string> fields = splitTabs(line);
            if (fields.size() < 4) continue;

            Game game;
            game.id = trim(fields[0]);
            game.title = trim(fields[1]);
            game.category = trim(fields[2]);
            game.description = trim(fields[3]);
            game.cover = "/app0/sce_sys/covers/" + game.id + ".bmp";

            if (game.id.empty() || game.title.empty()) continue;
            bool duplicate = false;
            for (const Game& existing : games_) {
                if (existing.id == game.id) { duplicate = true; break; }
            }
            if (!duplicate) games_.push_back(game);
        }
        std::fclose(gamesFile);
    }

    FILE* downloadsFile = std::fopen(downloadsPath.c_str(), "rb");
    if (downloadsFile) {
        char buffer[8192];
        while (std::fgets(buffer, sizeof(buffer), downloadsFile)) {
            const std::string line = trim(buffer);
            if (line.empty() || line[0] == '#') continue;
            const size_t separator = line.find('|');
            if (separator == std::string::npos) continue;
            const std::string id = trim(line.substr(0, separator));
            const std::string url = trim(line.substr(separator + 1));
            if (!id.empty() && url.compare(0, 8, "https://") == 0)
                downloadUrls_[id] = url;
        }
        std::fclose(downloadsFile);
    }

    return !games_.empty();
}

const std::vector<Game>& Store::games() const { return games_; }

std::string Store::downloadUrl(const std::string& gameId) const {
    const auto it = downloadUrls_.find(gameId);
    return it == downloadUrls_.end() ? std::string() : it->second;
}
} // namespace apex
