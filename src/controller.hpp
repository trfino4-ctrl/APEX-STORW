#pragma once

namespace apex {

enum class InputAction {
    None,
    Up,
    Down,
    Left,
    Right,
    Confirm,
    Back,
    Options,
    Exit
};

class Controller {
public:
    bool initialize();
    InputAction poll();
    void shutdown();
};

} // namespace apex
