#include "store.hpp"

namespace apex {
bool Store::loadCatalog(const std::string& path) {
    // Do not display fabricated commercial game listings. The storefront UI
    // provides category artwork until a real, user-configured catalog exists.
    (void)path;
    games_.clear();
    return true;
}

const std::vector<Game>& Store::games() const {
    return games_;
}
} // namespace apex
