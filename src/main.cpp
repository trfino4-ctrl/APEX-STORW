#include "controller.hpp"
#include "renderer.hpp"
#include "store.hpp"
int main() {
    apex::Controller controller; apex::Renderer renderer; apex::Store store;
    if(!controller.initialize()) return 1;
    if(!renderer.initialize()) { controller.shutdown(); return 2; }
    store.loadCatalog("/app0/catalog/games.json");
    renderer.showHome(store);
    bool running=true;
    while(running) { running=renderer.handle(controller.poll(),store); renderer.present(); SDL_Delay(1); }
    renderer.shutdown(); controller.shutdown(); return 0;
}
