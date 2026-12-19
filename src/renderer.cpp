#include "renderer.hpp"
#include <cstdint>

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
    renderer_ = SDL_CreateRenderer(window_, -1, SDL_RENDERER_ACCELERATED | SDL_RENDERER_PRESENTVSYNC);
    if (!renderer_) renderer_ = SDL_CreateRenderer(window_, -1, SDL_RENDERER_SOFTWARE);
    if (!renderer_) return false;

    SDL_RenderSetLogicalSize(renderer_, 1280, 720);
    SDL_SetRenderDrawBlendMode(renderer_, SDL_BLENDMODE_BLEND);
    heroTexture_ = loadTexture("/app0/sce_sys/apex_hero.bmp");
    coverTextures_[0] = loadTexture("/app0/sce_sys/apex_action.bmp");
    coverTextures_[1] = loadTexture("/app0/sce_sys/apex_adventure.bmp");
    coverTextures_[2] = loadTexture("/app0/sce_sys/apex_sandbox.bmp");
    coverTextures_[3] = loadTexture("/app0/sce_sys/apex_racing.bmp");
    fontAtlas_ = loadTexture("/app0/sce_sys/apex_font.bmp", true);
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

void Renderer::drawText(const std::string& value, int x, int y, int size, SDL_Color color) {
    if (fontAtlas_) {
        SDL_SetTextureColorMod(fontAtlas_, color.r, color.g, color.b);
        int cursor = x;
        for (char c : value) {
            if (c == ' ') { cursor += size * 5 / 9; continue; }
            int index = -1;
            if (c >= 'A' && c <= 'Z') index = c - 'A';
            else if (c >= 'a' && c <= 'z') index = c - 'a';
            else if (c >= '0' && c <= '9') index = 26 + c - '0';
            if (index >= 0) {
                SDL_Rect src{(index % 6) * 36, (index / 6) * 42, 36, 42};
                SDL_Rect dst{cursor, y, size * 4 / 5, size};
                SDL_RenderCopy(renderer_, fontAtlas_, &src, &dst);
            }
            cursor += size * 7 / 9;
        }
        SDL_SetTextureColorMod(fontAtlas_, 255, 255, 255);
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
    (void)store;
    message_ = "WELCOME TO APEX";
}

bool Renderer::handle(InputAction action, Store& store) {
    (void)store;
    switch (action) {
        case InputAction::Exit:
            return false;
        case InputAction::Left:
            selectedNav_ = (selectedNav_ + 4) % 5;
            break;
        case InputAction::Right:
            selectedNav_ = (selectedNav_ + 1) % 5;
            break;
        case InputAction::Up:
            selectedGame_ = (selectedGame_ + 3) % 4;
            break;
        case InputAction::Down:
            selectedGame_ = (selectedGame_ + 1) % 4;
            break;
        case InputAction::Confirm: {
            static const char* categories[4] = {"ACTION", "ADVENTURE", "SANDBOX", "RACING"};
            if (selectedNav_ <= 1) message_ = categories[selectedGame_];
            else if (selectedNav_ == 2) message_ = "YOUR LIBRARY";
            else if (selectedNav_ == 3) message_ = "APPLICATIONS";
            else message_ = "SETTINGS";
            break;
        }
        case InputAction::Back:
            selectedNav_ = 0;
            message_ = "WELCOME TO APEX";
            break;
        case InputAction::Options:
            message_ = "APEX STORE OPTIONS";
            break;
        default:
            break;
    }
    return true;
}

void Renderer::present() {
    if (!renderer_) return;
    SDL_SetRenderDrawColor(renderer_, BG.r, BG.g, BG.b, BG.a);
    SDL_RenderClear(renderer_);

    // Persistent left navigation rail.
    fill(0, 0, 220, 720, SIDEBAR);
    fill(219, 0, 1, 720, SDL_Color{42, 55, 78, 255});
    drawText("APEX", 38, 30, 34, WHITE);
    drawText("STORE", 42, 69, 17, ACCENT);
    fill(35, 108, 150, 2, SDL_Color{44, 58, 82, 255});

    const char* nav[5] = {"HOME", "STORE", "LIBRARY", "APPS", "SETTINGS"};
    for (int i = 0; i < 5; ++i) {
        const int y = 150 + i * 58;
        if (selectedNav_ == i) {
            fill(20, y - 10, 178, 43, PANEL_HI);
            fill(20, y - 10, 4, 43, ACCENT);
        }
        drawText(nav[i], 43, y, 17, selectedNav_ == i ? WHITE : MUTED);
    }

    fill(32, 650, 155, 1, SDL_Color{44, 58, 82, 255});
    drawText("DUALSHOCK 4", 40, 671, 12, MUTED);

    const char* pageTitle = selectedNav_ == 0 ? "DISCOVER" :
                            selectedNav_ == 1 ? "STORE" :
                            selectedNav_ == 2 ? "MY LIBRARY" :
                            selectedNav_ == 3 ? "APPLICATIONS" : "SETTINGS";
    drawText(pageTitle, 252, 30, 25, WHITE);
    drawText("YOUR PLAYSPACE", 254, 66, 12, MUTED);
    fill(1115, 33, 100, 34, PANEL);
    fill(1128, 44, 10, 10, ACCENT);
    drawText("ONLINE", 1146, 43, 12, WHITE);

    if (selectedNav_ <= 1) {
        // Full-width editorial hero with original artwork.
        drawTexture(heroTexture_, 250, 112, 980, 300);
        fill(250, 112, 550, 300, SDL_Color{7, 12, 27, 170});
        fill(278, 158, 4, 28, ACCENT);
        drawText("WELCOME TO APEX", 300, 160, 17, ACCENT);
        drawText("PLAY YOUR WAY", 300, 205, 38, WHITE);
        drawText("GAMES APPS AND YOUR COLLECTION", 302, 266, 14, WHITE);
        drawButton("EXPLORE STORE", 300, 322, 190);

        drawText(selectedNav_ == 0 ? "EXPLORE CATEGORIES" : "BROWSE CATEGORIES", 252, 447, 18, WHITE);
        const char* labels[4] = {"ACTION", "ADVENTURE", "SANDBOX", "RACING"};
        for (int i = 0; i < 4; ++i) {
            const int x = 250 + i * 245;
            if (selectedGame_ == i) {
                fill(x - 3, 482, 226, 174, ACCENT);
                fill(x, 485, 220, 168, PANEL);
            } else {
                fill(x, 485, 220, 168, PANEL);
            }
            drawTexture(coverTextures_[i], x + 4, 489, 212, 122);
            drawText(labels[i], x + 15, 622, 17, selectedGame_ == i ? ACCENT : WHITE);
        }
    } else if (selectedNav_ == 2) {
        drawTexture(heroTexture_, 250, 112, 980, 300);
        fill(250, 112, 980, 300, SDL_Color{8, 13, 27, 165});
        drawText("YOUR LIBRARY", 300, 205, 34, WHITE);
        drawText("YOUR COLLECTION WILL APPEAR HERE", 302, 262, 15, ACCENT);
        drawText("NO GAMES HAVE BEEN ADDED YET", 252, 465, 18, MUTED);
    } else if (selectedNav_ == 3) {
        drawText("YOUR APPS IN ONE PLACE", 252, 125, 22, WHITE);
        drawTexture(coverTextures_[2], 252, 190, 300, 190);
        drawTexture(coverTextures_[3], 575, 190, 300, 190);
        drawTexture(coverTextures_[0], 898, 190, 300, 190);
        drawText("APPLICATION CATALOG", 252, 420, 18, ACCENT);
        drawText("NO EXTRA APPS ARE INSTALLED", 252, 462, 15, MUTED);
    } else {
        drawText("PREFERENCES", 252, 125, 22, WHITE);
        const char* settings[4] = {"DISPLAY", "CONTROLLER", "INTERFACE", "ABOUT APEX"};
        for (int i = 0; i < 4; ++i) {
            const int y = 190 + i * 72;
            fill(252, y, 720, 54, i == selectedGame_ ? PANEL_HI : PANEL);
            if (i == selectedGame_) fill(252, y, 4, 54, ACCENT);
            drawText(settings[i], 278, y + 17, 17, i == selectedGame_ ? WHITE : MUTED);
        }
    }

    fill(250, 680, 980, 1, SDL_Color{39, 51, 73, 255});
    drawText("D PAD NAVIGATE", 252, 692, 11, MUTED);
    drawText("X SELECT", 460, 692, 11, MUTED);
    drawText("O BACK", 590, 692, 11, MUTED);
    drawText(message_, 900, 692, 11, ACCENT);
    SDL_RenderPresent(renderer_);
}

void Renderer::shutdown() {
    if (fontAtlas_) { SDL_DestroyTexture(fontAtlas_); fontAtlas_ = nullptr; }
    for (auto& texture : coverTextures_) {
        if (texture) { SDL_DestroyTexture(texture); texture = nullptr; }
    }
    if (heroTexture_) { SDL_DestroyTexture(heroTexture_); heroTexture_ = nullptr; }
    if (renderer_) { SDL_DestroyRenderer(renderer_); renderer_ = nullptr; }
    if (window_) { SDL_DestroyWindow(window_); window_ = nullptr; }
}
} // namespace apex
