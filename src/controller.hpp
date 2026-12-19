#pragma once
#include <SDL.h>
#include <orbis/Pad.h>
#include <cstdint>

namespace apex {
enum class InputAction { None, Up, Down, Left, Right, Confirm, Back, Options, Exit };

class Controller {
public:
    bool initialize();
    InputAction poll();
    void shutdown();

private:
    bool openPad();
    int padHandle_ = -1;
    int retryCounter_ = 0;
    uint32_t previousButtons_ = 0;
};
} // namespace apex
