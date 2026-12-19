#pragma once
#include "controller.hpp"
#include "store.hpp"
#include <SDL.h>
#include <string>
namespace apex {
class Renderer {
public:
    bool initialize();
    void showHome(const Store& store);
    bool handle(InputAction action, Store& store);
    void present();
    void shutdown();
private:
    void drawText(const std::string& value, int x, int y, int scale, SDL_Color color);
    void fill(int x, int y, int w, int h, SDL_Color color);
    SDL_Window* window_ = nullptr;
    SDL_Renderer* renderer_ = nullptr;
    int selectedNav_ = 0;
    int selectedGame_ = 0;
    std::string message_ = "READY TO EXPLORE";
};
} // namespace apex
