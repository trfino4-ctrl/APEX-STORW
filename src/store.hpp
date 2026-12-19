#pragma once

#include <string>
#include <vector>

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
    bool loadCatalog(const std::string& path);
    const std::vector<Game>& games() const;

private:
    std::vector<Game> games_;
};

} // namespace apex
