#include "renderer.hpp"

namespace apex {

bool Renderer::initialize() {
    // TODO: Initialize the PS4 graphics backend and load UI assets.
    return true;
}

void Renderer::showHome(const Store& store) {
    (void)store;
}

bool Renderer::handle(InputAction action, Store& store) {
    (void)store;
    return action != InputAction::Exit;
}

void Renderer::present() {
    // TODO: Draw the APEX STORE interface.
}

void Renderer::shutdown() {
}

} // namespace apex
