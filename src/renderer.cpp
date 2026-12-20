#include "renderer.hpp"
#include <algorithm>
#include <cstdint>
#include <string>

namespace apex {
namespace {
constexpr SDL_Color BG{9, 13, 25, 255};
constexpr SDL_Color SIDEBAR{13, 19, 34, 255};
constexpr SDL_Color PANEL{22, 30, 49, 255};
constexpr SDL_Color PANEL_HI{31, 44, 69, 255};
constexpr SDL_Color WHITE{244, 247, 252, 255};
constexpr SDL_Color MUTED{145, 159, 181, 255};
constexpr SDL_Color ACCENT{76, 220, 207, 255};
constexpr SDL_Color ACCENT_DARK{21, 93, 102, 255};

const char* const GAME_IDS[12] = {
    "gta5", "rdr2", "gowr", "spiderman2", "cyberpunk2077", "gt7",
    "eldenring", "hogwartslegacy", "tlou1", "forzahorizon5", "resident4", "ghosttsushima"
};
const char* const GAME_NAMES[12] = {
    "Grand Theft Auto V", "Red Dead Redemption 2", "God of War Ragnarok",
    "Marvels Spider-Man 2", "Cyberpunk 2077", "Gran Turismo 7", "Elden Ring",
    "Hogwarts Legacy", "The Last of Us Part I", "Forza Horizon 5",
    "Resident Evil 4", "Ghost of Tsushima"
};

const uint8_t* fallbackGlyph(char c) {
    static const uint8_t blank[7] = {};
    static const uint8_t font[36][7] = {
        {14,17,17,31,17,17,17},{30,17,17,30,17,17,30},{14,17,16,16,16,17,14},
        {30,17,17,17,17,17,30},{31,16,16,30,16,16,31},{31,16,16,30,16,16,16},
        {14,17,16,23,17,17,15},{17,17,17,31,17,17,17},{14,4,4,4,4,4,14},
        {7,2,2,2,18,18,12},{17,18,20,24,20,18,17},{16,16,16,16,16,16,31},
        {17,27,21,21,17,17,17},{17,25,21,19,17,17,17},{14,17,17,17,17,17,14},
        {30,17,17,30,16,16,16},{14,17,17,17,21,18,13},{30,17,17,30,20,18,17},
        {15,16,16,14,1,1,30},{31,4,4,4,4,4,4},{17,17,17,17,17,17,14},
        {17,17,17,17,17,10,4},{17,17,17,21,21,21,10},{17,17,10,4,10,17,17},
        {17,17,10,4,4,4,4},{31,1,2,4,8,16,31},
        {14,17,19,21,25,17,14},{4,12,4,4,4,4,14},{14,17,1,2,4,8,31},
        {30,1,1,14,1,1,30},{2,6,10,18,31,2,2},{31,16,16,30,1,1,30},
        {14,16,16,30,17,17,14},{31,1,2,4,8,8,8},{14,17,17,14,17,17,14},
        {14,17,17,15,1,1,14}
    };
    if (c >= 'a' && c <= 'z') c = char(c - 'a' + 'A');
    if (c >= 'A' && c <= 'Z') return font[c - 'A'];
    if (c >= '0' && c <= '9') return font[26 + c - '0'];
    return blank;
}
}

SDL_Texture* Renderer::loadTexture(const char* path, bool colorKey) {
    SDL_Surface* surface = SDL_LoadBMP(path);
    if (!surface) return nullptr;
    if (colorKey) {
        const Uint32 key = SDL_MapRGB(surface->format, 0, 0, 0);
        SDL_SetColorKey(surface, SDL_TRUE, key);
    }
    SDL_Texture* texture = SDL_CreateTextureFromSurface(renderer_, surface);
    SDL_FreeSurface(surface);
    if (texture) SDL_SetTextureBlendMode(texture, SDL_BLENDMODE_BLEND);
    return texture;
}

bool Renderer::initialize() {
    window_ = SDL_CreateWindow("APEX STORE", SDL_WINDOWPOS_CENTERED, SDL_WINDOWPOS_CENTERED,
                               1280, 720, SDL_WINDOW_FULLSCREEN);
    if (!window_) return false;
    // Prefer the PS4 GPU. Some SDL2 builds reject the combined VSync +
    // accelerated flags and silently fall back to the much slower software renderer.
    SDL_SetHint(SDL_HINT_RENDER_SCALE_QUALITY, "1");
    renderer_ = SDL_CreateRenderer(window_, -1, SDL_RENDERER_ACCELERATED | SDL_RENDERER_PRESENTVSYNC);
    if (!renderer_) renderer_ = SDL_CreateRenderer(window_, -1, SDL_RENDERER_ACCELERATED);
    if (!renderer_) renderer_ = SDL_CreateRenderer(window_, -1, SDL_RENDERER_SOFTWARE);
    if (!renderer_) return false;
    SDL_RendererInfo rendererInfo{};
    if (SDL_GetRendererInfo(renderer_, &rendererInfo) == 0)
        acceleratedRenderer_ = (rendererInfo.flags & SDL_RENDERER_ACCELERATED) != 0;
    fpsWindowStart_ = SDL_GetTicks();

    SDL_RenderSetLogicalSize(renderer_, 1280, 720);
    SDL_SetRenderDrawBlendMode(renderer_, SDL_BLENDMODE_BLEND);
    heroTexture_ = loadTexture("/app0/sce_sys/apex_hero.bmp");
    coverTextures_[0] = loadTexture("/app0/sce_sys/apex_action.bmp");
    coverTextures_[1] = loadTexture("/app0/sce_sys/apex_adventure.bmp");
    coverTextures_[2] = loadTexture("/app0/sce_sys/apex_sandbox.bmp");
    coverTextures_[3] = loadTexture("/app0/sce_sys/apex_racing.bmp");
    fontSurface_ = SDL_LoadBMP("/app0/sce_sys/apex_font.bmp");
    if (fontSurface_) {
        const Uint32 key = SDL_MapRGB(fontSurface_->format, 0, 0, 0);
        SDL_SetColorKey(fontSurface_, SDL_TRUE, key);
        fontAtlas_ = SDL_CreateTextureFromSurface(renderer_, fontSurface_);
        if (fontAtlas_) SDL_SetTextureBlendMode(fontAtlas_, SDL_BLENDMODE_BLEND);
    }
    gameTextures_[0] = loadTexture("/app0/sce_sys/game_gta.bmp");
    gameTextures_[1] = loadTexture("/app0/sce_sys/game_rdr2.bmp");
    gameTextures_[2] = loadTexture("/app0/sce_sys/game_gow.bmp");
    gameTextures_[3] = loadTexture("/app0/sce_sys/game_spiderman.bmp");
    gameTextures_[4] = loadTexture("/app0/sce_sys/game_cyberpunk.bmp");
    gameTextures_[5] = loadTexture("/app0/sce_sys/game_gt7.bmp");
    gameTextures_[6] = loadTexture("/app0/sce_sys/game_eldenring.bmp");
    gameTextures_[7] = loadTexture("/app0/sce_sys/game_hogwarts.bmp");
    gameTextures_[8] = loadTexture("/app0/sce_sys/game_lastofus.bmp");
    gameTextures_[9] = loadTexture("/app0/sce_sys/game_forza.bmp");
    gameTextures_[10] = loadTexture("/app0/sce_sys/game_re4.bmp");
    gameTextures_[11] = loadTexture("/app0/sce_sys/game_ghost.bmp");
    return true;
}

void Renderer::fill(int x, int y, int w, int h, SDL_Color color) {
    SDL_SetRenderDrawColor(renderer_, color.r, color.g, color.b, color.a);
    SDL_Rect rect{x, y, w, h};
    SDL_RenderFillRect(renderer_, &rect);
}

void Renderer::drawTexture(SDL_Texture* texture, int x, int y, int w, int h) {
    if (!texture) {
        fill(x, y, w, h, PANEL_HI);
        return;
    }
    SDL_Rect target{x, y, w, h};
    SDL_RenderCopy(renderer_, texture, nullptr, &target);
}

void Renderer::drawTextureFit(SDL_Texture* texture, int x, int y, int w, int h) {
    if (!texture) { fill(x, y, w, h, PANEL_HI); return; }
    int sw = 0, sh = 0;
    if (SDL_QueryTexture(texture, nullptr, nullptr, &sw, &sh) != 0 || sw <= 0 || sh <= 0) { drawTexture(texture, x, y, w, h); return; }
    const float scale = std::min(static_cast<float>(w) / sw, static_cast<float>(h) / sh);
    const int tw = static_cast<int>(sw * scale), th = static_cast<int>(sh * scale);
    SDL_Rect dst{x + (w - tw) / 2, y + (h - th) / 2, tw, th};
    SDL_RenderCopy(renderer_, texture, nullptr, &dst);
}

void Renderer::drawText(const std::string& value, int x, int y, int size, SDL_Color color) {
    if (fontAtlas_ && fontSurface_) {
        // Build each label once. The PS4 only needs one texture copy per label
        // instead of one copy per character on every frame.
        const std::string key = value + "#" + std::to_string(size);
        auto it = textCache_.find(key);
        if (it == textCache_.end()) {
            int width = 0;
            for (char c : value) width += (c == ' ') ? size * 5 / 9 : size * 7 / 9;
            if (width < 1) return;
            SDL_Surface* textSurface = SDL_CreateRGBSurfaceWithFormat(
                0, width, size, 32, SDL_PIXELFORMAT_RGBA32);
            if (!textSurface) return;
            SDL_FillRect(textSurface, nullptr, SDL_MapRGBA(textSurface->format, 0, 0, 0, 0));
            int cursor = 0;
            for (char c : value) {
                if (c == ' ') { cursor += size * 5 / 9; continue; }
                int index = -1;
                if (c >= 'A' && c <= 'Z') index = c - 'A';
                else if (c >= 'a' && c <= 'z') index = c - 'a';
                else if (c >= '0' && c <= '9') index = 26 + c - '0';
                if (index >= 0) {
                    SDL_Rect src{(index % 6) * 36, (index / 6) * 42, 36, 42};
                    SDL_Rect dst{cursor, 0, size * 4 / 5, size};
                    SDL_BlitScaled(fontSurface_, &src, textSurface, &dst);
                }
                cursor += size * 7 / 9;
            }
            SDL_Texture* texture = SDL_CreateTextureFromSurface(renderer_, textSurface);
            SDL_FreeSurface(textSurface);
            if (!texture) return;
            SDL_SetTextureBlendMode(texture, SDL_BLENDMODE_BLEND);
            CachedText entry{texture, width, size};
            it = textCache_.emplace(key, entry).first;
        }
        SDL_SetTextureColorMod(it->second.texture, color.r, color.g, color.b);
        SDL_Rect dst{x, y, it->second.width, it->second.height};
        SDL_RenderCopy(renderer_, it->second.texture, nullptr, &dst);
        return;
    }

    SDL_SetRenderDrawColor(renderer_, color.r, color.g, color.b, color.a);
    int cursor = x;
    const int scale = size / 7 > 0 ? size / 7 : 1;
    for (char c : value) {
        if (c == ' ') { cursor += 6 * scale; continue; }
        const uint8_t* rows = fallbackGlyph(c);
        for (int row = 0; row < 7; ++row)
            for (int col = 0; col < 5; ++col)
                if (rows[row] & (1u << (4 - col))) {
                    SDL_Rect p{cursor + col * scale, y + row * scale, scale, scale};
                    SDL_RenderFillRect(renderer_, &p);
                }
        cursor += 6 * scale;
    }
}
void Renderer::drawButton(const char* label, int x, int y, int w) {
    fill(x, y, w, 42, ACCENT_DARK);
    fill(x, y, 4, 42, ACCENT);
    drawText(label, x + 17, y + 11, 18, WHITE);
}

void Renderer::showHome(const Store& store) {
    activeStore_ = &store;
    message_ = store.games().empty() ? "CATALOG NOT AVAILABLE" : "WELCOME TO APEX";
}

bool Renderer::handle(InputAction action, Store& store, DownloadManager& downloads) {
    const bool dynamicCatalog = !store.games().empty();
    const int gameCount = dynamicCatalog ? static_cast<int>(store.games().size()) : 12;
    if (selectedGame_ >= gameCount) selectedGame_ = gameCount > 0 ? gameCount - 1 : 0;
    switch (action) {
        case InputAction::Exit: return false;
        case InputAction::Up:
            gamesFocused_ = false;
            break;
        case InputAction::Down:
            gamesFocused_ = true;
            break;
        case InputAction::Left:
            if (detailsOpen_) break;
            if (gamesFocused_) {
                selectedGame_ = (selectedGame_ + gameCount - 1) % gameCount;
                bannerTransitionStart_ = SDL_GetTicks();
            } else {
                selectedNav_ = (selectedNav_ + 4) % 5;
            }
            break;
        case InputAction::Right:
            if (detailsOpen_) break;
            if (gamesFocused_) {
                selectedGame_ = (selectedGame_ + 1) % gameCount;
                bannerTransitionStart_ = SDL_GetTicks();
            } else {
                selectedNav_ = (selectedNav_ + 1) % 5;
            }
            break;
        case InputAction::Confirm:
            if (!gamesFocused_) {
                if (selectedNav_ == 0) message_ = "HOME";
                else if (selectedNav_ == 1) message_ = "GAME STORE";
                else if (selectedNav_ == 2) message_ = "YOUR LIBRARY";
                else if (selectedNav_ == 3) message_ = "APPLICATIONS";
                else message_ = "SETTINGS";
            } else if (detailsOpen_) {
                const std::string gameId = dynamicCatalog ? store.games()[selectedGame_].id : GAME_IDS[selectedGame_];
                const std::string gameName = dynamicCatalog ? store.games()[selectedGame_].title : GAME_NAMES[selectedGame_];
                const std::string url = store.downloadUrl(gameId);
                if (url.empty()) {
                    message_ = "NO DIRECT PKG URL CONFIGURED";
                } else if (downloads.start(gameId, gameName, url)) {
                    message_ = "DOWNLOAD STARTED";
                } else {
                    message_ = "ANOTHER DOWNLOAD IS RUNNING";
                }
            } else {
                detailsOpen_ = true;
                gamesFocused_ = true;
                message_ = "GAME DETAILS";
            }
            break;
        case InputAction::Back:
            if (detailsOpen_) {
                detailsOpen_ = false;
                gamesFocused_ = true;
                message_ = "WELCOME TO APEX";
            } else {
                selectedNav_ = 0;
                gamesFocused_ = false;
                message_ = "WELCOME TO APEX";
            }
            break;
        case InputAction::Options: message_ = "APEX STORE OPTIONS"; break;
        default: break;
    }
    return true;
}

void Renderer::present(const DownloadSnapshot& download) {
    if (!renderer_) return;
    ++fpsFrameCount_;
    const Uint32 fpsNow = SDL_GetTicks();
    const Uint32 fpsElapsed = fpsNow - fpsWindowStart_;
    if (fpsElapsed >= 500) {
        displayedFps_ = static_cast<unsigned int>((fpsFrameCount_ * 1000u) / fpsElapsed);
        fpsFrameCount_ = 0;
        fpsWindowStart_ = fpsNow;
    }
    SDL_SetRenderDrawColor(renderer_, 0, 0, 0, 255);
    SDL_RenderClear(renderer_);

    if (activeStore_ && !activeStore_->games().empty()) {
        const std::vector<Game>& games = activeStore_->games();
        const int count = static_cast<int>(games.size());
        selectedGame_ = std::max(0, std::min(count - 1, selectedGame_));
        const int first = std::max(0, std::min(std::max(0, count - 6), selectedGame_ - 2));
        const int visible = std::min(6, count - first);

        std::vector<std::string> keepIds;
        if (detailsOpen_) {
            keepIds.push_back(games[selectedGame_].id);
        } else {
            for (int i = 0; i < visible; ++i) keepIds.push_back(games[first + i].id);
        }
        for (auto it = catalogTextures_.begin(); it != catalogTextures_.end();) {
            bool keep = false;
            for (const std::string& id : keepIds) if (id == it->first) { keep = true; break; }
            if (!keep) {
                if (it->second) SDL_DestroyTexture(it->second);
                it = catalogTextures_.erase(it);
            } else ++it;
        }

        auto textureFor = [&](const Game& game) -> SDL_Texture* {
            const auto found = catalogTextures_.find(game.id);
            if (found != catalogTextures_.end()) return found->second;
            SDL_Texture* loaded = game.cover.empty() ? nullptr : loadTexture(game.cover.c_str());
            if (loaded) catalogTextures_[game.id] = loaded;
            return loaded;
        };

        drawText("APEX", 48, 25, 31, WHITE);
        drawText("STORE", 51, 61, 13, ACCENT);
        const char* nav[5] = {"HOME", "STORE", "LIBRARY", "APPS", "SETTINGS"};
        const int navX[5] = {330, 455, 575, 720, 835};
        for (int i = 0; i < 5; ++i) {
            if (!gamesFocused_ && selectedNav_ == i) fill(navX[i] - 13, 22, 95, 43, PANEL_HI);
            drawText(nav[i], navX[i], 36, 15, (!gamesFocused_ && selectedNav_ == i) ? ACCENT : MUTED);
            if (!gamesFocused_ && selectedNav_ == i) fill(navX[i] - 13, 63, 95, 3, ACCENT);
        }
        fill(40, 88, 1200, 1, SDL_Color{35, 39, 47, 255});

        if (detailsOpen_) {
            const Game& game = games[selectedGame_];
            fill(48, 145, 1184, 500, SDL_Color{3, 5, 9, 255});
            drawText("GAME DETAILS", 52, 112, 16, ACCENT);
            drawTextureFit(textureFor(game), 48, 155, 770, 430);
            fill(838, 155, 394, 430, PANEL);
            fill(838, 155, 4, 430, ACCENT);
            drawText(game.title.substr(0, 38), 860, 180, 17, WHITE);
            drawText("PLATFORM", 860, 225, 11, ACCENT);
            drawText("PLAYSTATION 4", 860, 244, 14, WHITE);
            drawText("CATEGORY", 860, 278, 11, ACCENT);
            drawText(game.category.substr(0, 36), 860, 297, 12, WHITE);
            drawText("ABOUT THIS GAME", 860, 335, 11, ACCENT);
            drawText(game.description.substr(0, 54), 860, 356, 10, WHITE);
            if (game.description.size() > 54)
                drawText(game.description.substr(54, 54), 860, 375, 10, WHITE);
            if (game.description.size() > 108)
                drawText(game.description.substr(108, 54), 860, 394, 10, WHITE);
            fill(856, 432, 178, 46, ACCENT);
            fill(860, 436, 170, 38, PANEL_HI);
            fill(860, 436, 4, 38, ACCENT);
            drawText("DOWNLOAD", 882, 447, 14, WHITE);

            const std::string statusText = download.state == DownloadState::Idle ? message_ : download.message;
            drawText(statusText.substr(0, 43), 860, 492, 10,
                     download.state == DownloadState::Failed ? SDL_Color{255, 170, 90, 255} : ACCENT);
            if (download.total > 0) {
                fill(860, 513, 340, 9, PANEL_HI);
                const int percent = static_cast<int>((static_cast<double>(download.done) * 100.0) /
                                                     static_cast<double>(download.total));
                const int barWidth = std::max(0, std::min(340, percent * 340 / 100));
                if (barWidth > 0) fill(860, 513, barWidth, 9, ACCENT);
                drawText(std::to_string(std::max(0, std::min(100, percent))) + "%", 860, 529, 10, WHITE);
            }
            drawText("O BACK TO GAMES", 860, 565, 10, MUTED);
        } else if (selectedNav_ <= 1) {
            const Game& selected = games[selectedGame_];
            fill(48, 145, 392, 325, SDL_Color{3, 5, 9, 255});
            fill(48, 145, 3, 325, ACCENT_DARK);
            drawText("FEATURED GAME", 76, 178, 13, ACCENT);
            drawText(selected.title.substr(0, 30), 76, 220, 22, WHITE);
            drawText(selected.category.substr(0, 34), 78, 267, 12, MUTED);
            drawText("PRESS X FOR DETAILS", 78, 414, 11, ACCENT);

            fill(440, 145, 792, 325, SDL_Color{0, 0, 0, 255});
            const Uint32 elapsed = SDL_GetTicks() - bannerTransitionStart_;
            float t = bannerTransitionStart_ ? std::min(1.0f, elapsed / 190.0f) : 1.0f;
            t = t * t * (3.0f - 2.0f * t);
            SDL_Texture* current = textureFor(selected);
            if (current) SDL_SetTextureAlphaMod(current, static_cast<Uint8>(t * 255.0f));
            drawTexture(current, 440, 145, 792, 325);
            if (current) SDL_SetTextureAlphaMod(current, 255);

            drawText("EXPLORE PS4 GAMES", 48, 493, 17, WHITE);
            for (int slot = 0; slot < visible; ++slot) {
                const int gameIndex = first + slot;
                const Game& game = games[gameIndex];
                const int x = 48 + slot * 198;
                if (gameIndex == selectedGame_) {
                    fill(x - 3, 522, 190, 145, ACCENT);
                    fill(x, 525, 184, 139, PANEL);
                } else fill(x, 525, 184, 139, PANEL);
                drawTexture(textureFor(game), x + 3, 528, 178, 91);
                drawText(game.title.substr(0, 23), x + 9, 632, 10,
                         gameIndex == selectedGame_ ? ACCENT : WHITE);
            }
            drawText(gamesFocused_ ? "D PAD LEFT / RIGHT: GAMES" : "D PAD LEFT / RIGHT: TABS",
                     50, 692, 10, gamesFocused_ ? ACCENT : MUTED);
            drawText("UP / DOWN: SWITCH ROW", 350, 692, 10, MUTED);
        } else {
            fill(48, 145, 1184, 490, PANEL);
            drawText(selectedNav_ == 2 ? "YOUR GAME COLLECTION" :
                     selectedNav_ == 3 ? "YOUR APPLICATIONS" : "PREFERENCES", 82, 200, 24, WHITE);
            drawText(selectedNav_ == 2 ? "NO GAMES HAVE BEEN ADDED YET" :
                     selectedNav_ == 3 ? "NO EXTRA APPS ARE INSTALLED" : "APEX STORE SETTINGS",
                     84, 255, 15, MUTED);
        }

        if (!detailsOpen_) {
            fill(48, 685, 1184, 1, SDL_Color{35, 39, 47, 255});
            drawText("X SELECT", 235, 692, 10, MUTED);
            drawText("O BACK", 350, 692, 10, MUTED);
            drawText(message_, 890, 692, 10, ACCENT);
        }
        drawText("FPS " + std::to_string(displayedFps_), 1090, 18, 14, ACCENT);
        drawText(acceleratedRenderer_ ? "GPU" : "SOFTWARE", 1160, 38, 9,
                 acceleratedRenderer_ ? ACCENT : SDL_Color{255, 170, 90, 255});
        SDL_RenderPresent(renderer_);
        return;
    }

    drawText("APEX", 48, 25, 31, WHITE);
    drawText("STORE", 51, 61, 13, ACCENT);
    const char* nav[5] = {"HOME", "STORE", "LIBRARY", "APPS", "SETTINGS"};
    const int navX[5] = {330, 455, 575, 720, 835};
    for (int i = 0; i < 5; ++i) {
        if (!gamesFocused_ && selectedNav_ == i) fill(navX[i] - 13, 22, 95, 43, PANEL_HI);
        drawText(nav[i], navX[i], 36, 15, (!gamesFocused_ && selectedNav_ == i) ? ACCENT : MUTED);
        if (!gamesFocused_ && selectedNav_ == i) fill(navX[i] - 13, 63, 95, 3, ACCENT);
    }
    fill(40, 88, 1200, 1, SDL_Color{35, 39, 47, 255});
    const char* pageTitle = selectedNav_ == 0 ? "DISCOVER" : selectedNav_ == 1 ? "GAME STORE" :
                            selectedNav_ == 2 ? "MY LIBRARY" : selectedNav_ == 3 ? "APPLICATIONS" : "SETTINGS";
    drawText(pageTitle, 48, 105, 18, WHITE);

    if (detailsOpen_) {
        const char* detailTitles[12] = {"GRAND THEFT AUTO V","RED DEAD REDEMPTION 2","GOD OF WAR RAGNAROK",
            "MARVELS SPIDER-MAN 2","CYBERPUNK 2077","GRAN TURISMO 7","ELDEN RING","HOGWARTS LEGACY",
            "THE LAST OF US PART I","FORZA HORIZON 5","RESIDENT EVIL 4","GHOST OF TSUSHIMA"};
        const char* releaseDates[12] = {"17 SEP 2013","26 OCT 2018","09 NOV 2022","20 OCT 2023",
            "10 DEC 2020","04 MAR 2022","25 FEB 2022","10 FEB 2023","02 SEP 2022",
            "09 NOV 2021","24 MAR 2023","17 JUL 2020"};
        const char* genres[12] = {"ACTION / OPEN WORLD","WESTERN / ADVENTURE","ACTION / MYTHOLOGY",
            "ACTION / SUPERHERO","SCI-FI / RPG","RACING / SIMULATION","FANTASY / ACTION RPG",
            "FANTASY / ADVENTURE","SURVIVAL / DRAMA","RACING / OPEN WORLD","SURVIVAL HORROR",
            "ACTION / OPEN WORLD"};
        const char* storiesA[12] = {"LOS SANTOS. THREE CRIMINALS GET CAUGHT IN A",
            "A FAILED ROBBERY FORCES ARTHUR MORGAN AND HIS",
            "KRATOS AND ATREUS TRAVEL THROUGH THE NINE",
            "PETER PARKER AND MILES MORALES FACE NEW",
            "IN NIGHT CITY, A MERCENARY FIGHTS TO SURVIVE",
            "RACE ACROSS MEXICO IN A FESTIVAL OF SPEED",
            "A TARNISHED WARRIOR SEEKS THE ELDEN RING",
            "A YOUNG WIZARD DISCOVERS A HIDDEN ANCIENT",
            "JOEL AND ELLIE CROSS A DANGEROUS, INFECTED",
            "EXPLORE MEXICO AND COMPETE IN A HUGE RACING",
            "LEON INVESTIGATES A VILLAGE TAKEN OVER BY",
            "A SAMURAI FIGHTS TO PROTECT TSUSHIMA FROM"};
        const char* storiesB[12] = {"DANGEROUS HEIST THAT CHANGES THEIR LIVES.",
            "GANG TO FLEE ACROSS THE AMERICAN FRONTIER.",
            "REALMS AS RAGNAROK THREATENS THE GODS.",
            "THREATS THAT PUT NEW YORK IN DANGER.",
            "WHILE CHASING A WAY TO CHANGE HIS FATE.",
            "DISCOVER ROADS, CITIES AND WILD LANDSCAPES.",
            "AND CHALLENGES A WORLD FULL OF MYSTERY.",
            "MAGIC THAT COULD CHANGE THE WIZARDING WORLD.",
            "WORLD, SEARCHING FOR HOPE AND A WAY FORWARD.",
            "WORLD WITH HUNDREDS OF CARS AND EVENTS.",
            "A DEADLY CULT AND SEARCHES FOR THE PRESIDENTS DAUGHTER.",
            "A MONGOL INVASION AND BECOMES THE GHOST."};
        fill(48, 145, 1184, 500, SDL_Color{3, 5, 9, 255});
        drawText("GAME DETAILS", 52, 112, 16, ACCENT);
        drawTextureFit(gameTextures_[selectedGame_], 48, 155, 770, 430);
        fill(838, 155, 394, 430, PANEL);
        fill(838, 155, 4, 430, ACCENT);
        drawText(detailTitles[selectedGame_], 860, 180, 17, WHITE);
        drawText("RELEASE DATE", 860, 225, 11, ACCENT);
        drawText(releaseDates[selectedGame_], 860, 244, 14, WHITE);
        drawText("GENRE", 860, 278, 11, ACCENT);
        drawText(genres[selectedGame_], 860, 297, 12, WHITE);
        drawText("STORY", 860, 335, 11, ACCENT);
        drawText(storiesA[selectedGame_], 860, 356, 10, WHITE);
        drawText(storiesB[selectedGame_], 860, 375, 10, WHITE);
        // The only actionable control on this screen is selected immediately.
        // Confirm (X) activates it without requiring extra navigation.
        fill(856, 416, 178, 46, ACCENT);
        fill(860, 420, 170, 38, PANEL_HI);
        fill(860, 420, 4, 38, ACCENT);
        drawText("X DOWNLOAD", 878, 431, 14, WHITE);

        const std::string statusText = download.state == DownloadState::Idle ? message_ : download.message;
        drawText(statusText.substr(0, 43), 860, 476, 10,
                 download.state == DownloadState::Failed ? SDL_Color{255, 170, 90, 255} : ACCENT);
        if (download.total > 0) {
            fill(860, 497, 340, 9, PANEL_HI);
            const int percent = static_cast<int>((static_cast<double>(download.done) * 100.0) /
                                                 static_cast<double>(download.total));
            const int barWidth = std::max(0, std::min(340, percent * 340 / 100));
            if (barWidth > 0) fill(860, 497, barWidth, 9, ACCENT);
            drawText(std::to_string(std::max(0, std::min(100, percent))) + "%", 860, 513, 10, WHITE);
        }
        drawText("O BACK TO GAMES", 860, 548, 10, MUTED);
    } else if (selectedNav_ <= 1) {
        const char* titles[12] = {"GRAND THEFT AUTO V", "RED DEAD REDEMPTION 2", "GOD OF WAR RAGNAROK",
            "MARVELS SPIDER MAN 2", "CYBERPUNK 2077", "GRAN TURISMO 7", "ELDEN RING",
            "HOGWARTS LEGACY", "THE LAST OF US PART I", "FORZA HORIZON 5", "RESIDENT EVIL 4", "GHOST OF TSUSHIMA"};
        const char* types[12] = {"ACTION / OPEN WORLD", "ADVENTURE / WESTERN", "ACTION / ADVENTURE",
            "ACTION / SUPERHERO", "RPG / OPEN WORLD", "RACING / SIMULATION", "ACTION RPG",
            "ACTION / FANTASY", "ACTION / SURVIVAL", "RACING / OPEN WORLD", "SURVIVAL HORROR", "ACTION / ADVENTURE"};

        // Left information panel stays black. Only the newly selected game's
        // already GPU-cached texture is drawn on the right; the previous banner
        // is never composited, so rapid navigation cannot stack transition work.
        fill(48,  145, 392, 325, SDL_Color{3, 5, 9, 255});
        fill(48,  145, 3, 325, ACCENT_DARK);
        drawText("FEATURED GAME", 76, 178, 13, ACCENT);
        drawText(titles[selectedGame_], 76, 220, 22, WHITE);
        drawText(types[selectedGame_], 78, 267, 12, MUTED);
        drawText("PRESS X FOR DETAILS", 78, 414, 11, ACCENT);

        // A single-image fade-in: selection changes immediately, the old image
        // disappears immediately, and only the new image fades from black.
        fill(440, 145, 792, 325, SDL_Color{0, 0, 0, 255});
        const Uint32 elapsed = SDL_GetTicks() - bannerTransitionStart_;
        float t = bannerTransitionStart_ ? std::min(1.0f, elapsed / 190.0f) : 1.0f;
        t = t * t * (3.0f - 2.0f * t);
        SDL_Texture* current = gameTextures_[selectedGame_];
        if (current) SDL_SetTextureAlphaMod(current, static_cast<Uint8>(t * 255.0f));
        drawTexture(current, 440, 145, 792, 325);
        if (current) SDL_SetTextureAlphaMod(current, 255);

        drawText("EXPLORE GAMES", 48, 493, 17, WHITE);
        const int first = std::max(0, std::min(6, selectedGame_ - 2));
        for (int slot = 0; slot < 6; ++slot) {
            const int game = first + slot;
            const int x = 48 + slot * 198;
            if (game == selectedGame_) {
                fill(x - 3, 522, 190, 145, ACCENT);
                fill(x, 525, 184, 139, PANEL);
            } else fill(x, 525, 184, 139, PANEL);
            drawTexture(gameTextures_[game], x + 3, 528, 178, 91);
            drawText(titles[game], x + 9, 632, 11, game == selectedGame_ ? ACCENT : WHITE);
        }
        drawText(gamesFocused_ ? "D PAD LEFT / RIGHT: GAMES" : "D PAD LEFT / RIGHT: TABS", 50, 692, 10, gamesFocused_ ? ACCENT : MUTED);
        drawText("UP / DOWN: SWITCH ROW", 350, 692, 10, MUTED);
    } else {
        fill(48, 145, 1184, 490, PANEL);
        drawText(selectedNav_ == 2 ? "YOUR GAME COLLECTION" : selectedNav_ == 3 ? "YOUR APPLICATIONS" : "PREFERENCES", 82, 200, 24, WHITE);
        drawText(selectedNav_ == 2 ? "NO GAMES HAVE BEEN ADDED YET" :
                 selectedNav_ == 3 ? "NO EXTRA APPS ARE INSTALLED" : "APEX STORE SETTINGS", 84, 255, 15, MUTED);
    }

    if (!detailsOpen_) {
        fill(48, 685, 1184, 1, SDL_Color{35, 39, 47, 255});
        drawText("X SELECT", 235, 692, 10, MUTED);
        drawText("O BACK", 350, 692, 10, MUTED);
        drawText(message_, 890, 692, 10, ACCENT);
    }
    drawText("FPS " + std::to_string(displayedFps_), 1090, 18, 14, ACCENT);
    drawText(acceleratedRenderer_ ? "GPU" : "SOFTWARE", 1160, 38, 9, acceleratedRenderer_ ? ACCENT : SDL_Color{255, 170, 90, 255});
    SDL_RenderPresent(renderer_);
}

void Renderer::shutdown() {
    for (auto& item : catalogTextures_) if (item.second) SDL_DestroyTexture(item.second);
    catalogTextures_.clear();
    for (auto& item : textCache_) if (item.second.texture) SDL_DestroyTexture(item.second.texture);
    textCache_.clear();
    if (fontSurface_) { SDL_FreeSurface(fontSurface_); fontSurface_ = nullptr; }
    if (fontAtlas_) { SDL_DestroyTexture(fontAtlas_); fontAtlas_ = nullptr; }
    for (auto& texture : gameTextures_) { if (texture) { SDL_DestroyTexture(texture); texture = nullptr; } }
    for (auto& texture : coverTextures_) {
        if (texture) { SDL_DestroyTexture(texture); texture = nullptr; }
    }
    if (heroTexture_) { SDL_DestroyTexture(heroTexture_); heroTexture_ = nullptr; }
    if (renderer_) { SDL_DestroyRenderer(renderer_); renderer_ = nullptr; }
    if (window_) { SDL_DestroyWindow(window_); window_ = nullptr; }
}
} // namespace apex
