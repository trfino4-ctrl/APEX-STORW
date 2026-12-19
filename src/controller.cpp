#include "controller.hpp"
#include <orbis/UserService.h>

namespace apex {

bool Controller::openPad() {
    int32_t userId = -1;
    if (sceUserServiceGetForegroundUser(&userId) < 0 || userId < 0) {
        if (sceUserServiceGetInitialUser(&userId) < 0 || userId < 0) return false;
    }
    padHandle_ = scePadOpen(userId, ORBIS_PAD_PORT_TYPE_STANDARD, 0, nullptr);
    previousButtons_ = 0;
    return padHandle_ >= 0;
}

bool Controller::initialize() {
    if (SDL_Init(SDL_INIT_VIDEO | SDL_INIT_EVENTS) != 0) return false;

    // Use the PS4 Pad service directly. SDL's generic controller mapping is
    // not guaranteed to identify the DualShock 4 on the native PS4 runtime.
    scePadInit();
    OrbisUserServiceInitializeParams params{};
    params.priority = ORBIS_KERNEL_PRIO_FIFO_NORMAL;
    sceUserServiceInitialize(&params);
    openPad(); // Keyboard fallback remains available if no pad is connected yet.
    return true;
}

InputAction Controller::poll() {
    if (padHandle_ >= 0) {
        OrbisPadData data{};
        if (scePadReadState(padHandle_, &data) >= 0) {
            const uint32_t pressed = data.buttons & ~previousButtons_;
            previousButtons_ = data.buttons;

            if (pressed & ORBIS_PAD_BUTTON_UP) return InputAction::Up;
            if (pressed & ORBIS_PAD_BUTTON_DOWN) return InputAction::Down;
            if (pressed & ORBIS_PAD_BUTTON_LEFT) return InputAction::Left;
            if (pressed & ORBIS_PAD_BUTTON_RIGHT) return InputAction::Right;
            if (pressed & ORBIS_PAD_BUTTON_CROSS) return InputAction::Confirm;
            if (pressed & ORBIS_PAD_BUTTON_CIRCLE) return InputAction::Back;
            if (pressed & ORBIS_PAD_BUTTON_OPTIONS) return InputAction::Options;
        } else {
            scePadClose(padHandle_);
            padHandle_ = -1;
            previousButtons_ = 0;
        }
    } else if (++retryCounter_ >= 180) {
        retryCounter_ = 0;
        openPad();
    }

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
    }
    return InputAction::None;
}

void Controller::shutdown() {
    if (padHandle_ >= 0) {
        scePadClose(padHandle_);
        padHandle_ = -1;
    }
    SDL_Quit();
}
} // namespace apex
