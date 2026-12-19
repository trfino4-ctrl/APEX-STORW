#pragma once
#include <SDL.h>
namespace apex {
enum class InputAction { None, Up, Down, Left, Right, Confirm, Back, Options, Exit };
class Controller {
public:
    bool initialize();
    InputAction poll();
    void shutdown();
private:
    SDL_GameController* pad_ = nullptr;
};
} // namespace apex
