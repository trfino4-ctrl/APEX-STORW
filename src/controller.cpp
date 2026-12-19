#include "controller.hpp"

namespace apex {

bool Controller::initialize() {
    // TODO: Connect this interface to the PS4 controller API.
    return true;
}

InputAction Controller::poll() {
    // TODO: Read DualShock 4 input through the PS4 runtime.
    return InputAction::None;
}

void Controller::shutdown() {
}

} // namespace apex
