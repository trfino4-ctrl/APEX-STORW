#pragma once

#include <string>
#include <vector>
#include <unordered_map>

namespace apex {

struct Game {
    std::string id;
    std::string title;
    std::string category;
    std::string description;
    std::string cover;
};

class Store {
public:
    bool loadCatalog(const std::string& gamesPath, const std::string& downloadsPath);
    const std::vector<Game>& games() const;
    std::string downloadUrl(const std::string& gameId) const;

private:
    std::vector<Game> games_;
    std::unordered_map<std::string, std::string> downloadUrls_;
};

} // namespace apex
