#include "store.hpp"

#include <fstream>
#include <iterator>

namespace apex {

bool Store::loadCatalog(const std::string& path) {
    std::ifstream file(path);
    if (!file) {
        games_.clear();
        return false;
    }

    // JSON parsing will be added with the selected lightweight parser.
    // Keep the catalog file accessible while the parser is integrated.
    const std::string raw((std::istreambuf_iterator<char>(file)),
                          std::istreambuf_iterator<char>());
    (void)raw;
    return true;
}

const std::vector<Game>& Store::games() const {
    return games_;
}

} // namespace apex
