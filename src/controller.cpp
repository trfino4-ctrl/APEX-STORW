#include "controller.hpp"
namespace apex {
bool Controller::initialize() {
    if (SDL_Init(SDL_INIT_VIDEO | SDL_INIT_GAMECONTROLLER | SDL_INIT_EVENTS) != 0) return false;
    for (int i = 0; i < SDL_NumJoysticks(); ++i) {
        if (SDL_IsGameController(i)) { pad_ = SDL_GameControllerOpen(i); if (pad_) break; }
    }
    return true;
}
InputAction Controller::poll() {
    SDL_Event event{};
    while (SDL_PollEvent(&event)) {
        if (event.type == SDL_QUIT) return InputAction::Exit;
        if (event.type == SDL_KEYDOWN) {
            switch (event.key.keysym.sym) {
                case SDLK_ESCAPE: return InputAction::Exit;
                case SDLK_UP: return InputAction::Up;
                case SDLK_DOWN: return InputAction::Down;
                case SDLK_LEFT: return InputAction::Left;
                case SDLK_RIGHT: return InputAction::Right;
                case SDLK_RETURN: return InputAction::Confirm;
                case SDLK_BACKSPACE: return InputAction::Back;
                case SDLK_TAB: return InputAction::Options;
                default: break;
            }
        }
        if (event.type == SDL_CONTROLLERBUTTONDOWN) {
            switch (event.cbutton.button) {
                case SDL_CONTROLLER_BUTTON_DPAD_UP: return InputAction::Up;
                case SDL_CONTROLLER_BUTTON_DPAD_DOWN: return InputAction::Down;
                case SDL_CONTROLLER_BUTTON_DPAD_LEFT: return InputAction::Left;
                case SDL_CONTROLLER_BUTTON_DPAD_RIGHT: return InputAction::Right;
                case SDL_CONTROLLER_BUTTON_A: return InputAction::Confirm;
                case SDL_CONTROLLER_BUTTON_B: return InputAction::Back;
                case SDL_CONTROLLER_BUTTON_START: return InputAction::Options;
                case SDL_CONTROLLER_BUTTON_BACK: return InputAction::Exit;
                default: break;
            }
        }
    }
    return InputAction::None;
}
void Controller::shutdown() {
    if (pad_) { SDL_GameControllerClose(pad_); pad_ = nullptr; }
    SDL_Quit();
}
} // namespace apex
