#include "controller.hpp"
#include "renderer.hpp"
#include "store.hpp"

int main() {
    apex::Store store;
    apex::Controller controller;
    apex::Renderer renderer;

    store.loadCatalog("catalog/games.json");
    renderer.initialize();
    renderer.showHome(store);

    bool running = true;
    while (running) {
        const apex::InputAction action = controller.poll();
        running = renderer.handle(action, store);
        renderer.present();
    }

    renderer.shutdown();
    return 0;
}
