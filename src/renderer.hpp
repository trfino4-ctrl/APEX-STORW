#pragma once
#include "controller.hpp"
#include "download_manager.hpp"
#include "store.hpp"
#include <SDL.h>
#include <string>
#include <unordered_map>

namespace apex {
class Renderer {
public:
    bool initialize();
    void showHome(const Store& store);
    bool handle(InputAction action, Store& store, DownloadManager& downloads);
    void present(const DownloadSnapshot& download);
    void shutdown();

private:
    SDL_Texture* loadTexture(const char* path, bool colorKey = false);
    void drawTexture(SDL_Texture* texture, int x, int y, int w, int h);
    void drawTextureFit(SDL_Texture* texture, int x, int y, int w, int h);
    void drawText(const std::string& value, int x, int y, int size, SDL_Color color);
    void fill(int x, int y, int w, int h, SDL_Color color);
    void drawButton(const char* label, int x, int y, int w);

    SDL_Window* window_ = nullptr;
    SDL_Renderer* renderer_ = nullptr;
    SDL_Texture* heroTexture_ = nullptr;
    SDL_Texture* coverTextures_[4] = {nullptr, nullptr, nullptr, nullptr};
    SDL_Texture* fontAtlas_ = nullptr;
    SDL_Texture* gameTextures_[12] = {};
    int selectedNav_ = 0;
    int selectedGame_ = 0;
    bool gamesFocused_ = true;
    bool detailsOpen_ = false;
    int previousGame_ = 0;
    Uint32 bannerTransitionStart_ = 0;
    std::string message_ = "READY TO EXPLORE";
    Uint32 fpsWindowStart_ = 0;
    unsigned int fpsFrameCount_ = 0;
    unsigned int displayedFps_ = 0;
    bool acceleratedRenderer_ = false;
    const Store* activeStore_ = nullptr;
    std::unordered_map<std::string, SDL_Texture*> catalogTextures_;
    SDL_Surface* fontSurface_ = nullptr;
    struct CachedText { SDL_Texture* texture = nullptr; int width = 0; int height = 0; };
    std::unordered_map<std::string, CachedText> textCache_;
};
} // namespace apex
