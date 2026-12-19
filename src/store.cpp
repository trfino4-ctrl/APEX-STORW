#include "store.hpp"
namespace apex {
bool Store::loadCatalog(const std::string& path) {
    (void)path;
    games_ = {
        {"CUSA00419","Grand Theft Auto V","Action","Open-world action game",""},
        {"CUSA08519","Red Dead Redemption 2","Adventure","Open-world western adventure",""},
        {"CUSA00744","Minecraft","Sandbox","Build and explore",""},
        {"CUSA16579","Astro's Playroom","Platform","A playful platform adventure",""}
    };
    return true;
}
const std::vector<Game>& Store::games() const { return games_; }
} // namespace apex
