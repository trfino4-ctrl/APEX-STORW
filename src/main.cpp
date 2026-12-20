#include "controller.hpp"
#include "download_manager.hpp"
#include "renderer.hpp"
#include "store.hpp"

int main() {
    apex::Controller controller;
    apex::Renderer renderer;
    apex::Store store;
    apex::PackageInstaller installer;

    store.loadCatalog("/app0/sce_sys/games.tsv", "/app0/sce_sys/downloads.txt");

    if (!controller.initialize()) return 1;
    if (!renderer.initialize()) {
        controller.shutdown();
        return 2;
    }

    installer.initialize();
    apex::DownloadManager downloads(installer);

    renderer.showHome(store);
    bool running = true;
    while (running) {
        running = renderer.handle(controller.poll(), store, downloads);
        renderer.present(downloads.snapshot());
        SDL_Delay(1);
    }

    downloads.shutdown();
    installer.shutdown();
    renderer.shutdown();
    controller.shutdown();
    return 0;
}
