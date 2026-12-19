#pragma once

#include "controller.hpp"
#include "store.hpp"

namespace apex {

class Renderer {
public:
    bool initialize();
    void showHome(const Store& store);
    bool handle(InputAction action, Store& store);
    void present();
    void shutdown();
};

} // namespace apex
