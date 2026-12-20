#include <SDL.h>
#include <cstdio>

int main(int, char**) {
    if (SDL_Init(SDL_INIT_VIDEO | SDL_INIT_GAMECONTROLLER) != 0) {
        std::fprintf(stderr, "SDL_Init failed: %s\\n", SDL_GetError());
        return 1;
    }

    SDL_GameController* controller = nullptr;
    for (int i = 0; i < SDL_NumJoysticks(); ++i) {
        if (SDL_IsGameController(i)) {
            controller = SDL_GameControllerOpen(i);
            if (controller) break;
        }
    }

    SDL_Window* window = SDL_CreateWindow(
        "APEX PS4 Native Runtime Test (not Payback 3)",
        SDL_WINDOWPOS_CENTERED, SDL_WINDOWPOS_CENTERED,
        1280, 720, SDL_WINDOW_FULLSCREEN
    );
    if (!window) {
        std::fprintf(stderr, "SDL_CreateWindow failed: %s\\n", SDL_GetError());
        if (controller) SDL_GameControllerClose(controller);
        SDL_Quit();
        return 2;
    }

    SDL_Renderer* renderer = SDL_CreateRenderer(
        window, -1, SDL_RENDERER_ACCELERATED
    );
    if (!renderer) {
        std::fprintf(stderr, "SDL_CreateRenderer failed: %s\\n", SDL_GetError());
        SDL_DestroyWindow(window);
        if (controller) SDL_GameControllerClose(controller);
        SDL_Quit();
        return 3;
    }

    bool running = true;
    while (running) {
        SDL_Event event;
        while (SDL_PollEvent(&event)) {
            if (event.type == SDL_QUIT) running = false;
            if (event.type == SDL_CONTROLLERBUTTONDOWN &&
                event.cbutton.button == SDL_CONTROLLER_BUTTON_B) {
                running = false;
            }
            if (event.type == SDL_KEYDOWN && event.key.keysym.sym == SDLK_ESCAPE) {
                running = false;
            }
        }

        // Diagnostic UI only: exercises the native process, SDL video backend,
        // frame loop, and a connected SDL game-controller event path.
        SDL_SetRenderDrawColor(renderer, 7, 9, 14, 255);
        SDL_RenderClear(renderer);

        SDL_Rect panel{120, 110, 1040, 500};
        SDL_SetRenderDrawColor(renderer, 18, 24, 35, 255);
        SDL_RenderFillRect(renderer, &panel);

        SDL_Rect accent{120, 110, 1040, 8};
        SDL_SetRenderDrawColor(renderer, 0, 180, 255, 255);
        SDL_RenderFillRect(renderer, &accent);

        SDL_Rect mark{170, 190, 64, 64};
        SDL_SetRenderDrawColor(renderer, 0, 180, 255, 255);
        SDL_RenderFillRect(renderer, &mark);

        SDL_Rect status{270, 202, 620, 12};
        SDL_SetRenderDrawColor(renderer, 220, 230, 242, 255);
        SDL_RenderFillRect(renderer, &status);
        SDL_Rect substatus{270, 232, 430, 8};
        SDL_SetRenderDrawColor(renderer, 100, 120, 145, 255);
        SDL_RenderFillRect(renderer, &substatus);

        SDL_Rect footer{170, 500, 940, 2};
        SDL_SetRenderDrawColor(renderer, 55, 70, 90, 255);
        SDL_RenderFillRect(renderer, &footer);

        SDL_RenderPresent(renderer);
        SDL_Delay(16);
    }

    SDL_DestroyRenderer(renderer);
    SDL_DestroyWindow(window);
    if (controller) SDL_GameControllerClose(controller);
    SDL_Quit();
    return 0;
}
