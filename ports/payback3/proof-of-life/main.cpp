#include <SDL.h>
#include <cstdio>

int main(int, char**) {
    if (SDL_Init(SDL_INIT_VIDEO | SDL_INIT_GAMECONTROLLER) != 0) {
        std::fprintf(stderr, "SDL_Init failed: %s\n", SDL_GetError());
        return 1;
    }

    SDL_Window* window = SDL_CreateWindow(
        "APEX / Payback 3 — PS4 native proof of life",
        SDL_WINDOWPOS_CENTERED, SDL_WINDOWPOS_CENTERED,
        1280, 720, SDL_WINDOW_FULLSCREEN
    );
    if (!window) {
        std::fprintf(stderr, "SDL_CreateWindow failed: %s\n", SDL_GetError());
        SDL_Quit();
        return 2;
    }

    SDL_Renderer* renderer = SDL_CreateRenderer(
        window, -1, SDL_RENDERER_ACCELERATED
    );
    if (!renderer) {
        std::fprintf(stderr, "SDL_CreateRenderer failed: %s\n", SDL_GetError());
        SDL_DestroyWindow(window);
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

        // Diagnostic screen only: proves the native PS4 process, SDL video
        // backend, frame loop, and controller event path are alive.
        SDL_SetRenderDrawColor(renderer, 7, 9, 14, 255);
        SDL_RenderClear(renderer);

        SDL_Rect panel{120, 110, 1040, 500};
        SDL_SetRenderDrawColor(renderer, 18, 24, 35, 255);
        SDL_RenderFillRect(renderer, &panel);

        SDL_Rect accent{120, 110, 1040, 8};
        SDL_SetRenderDrawColor(renderer, 0, 180, 255, 255);
        SDL_RenderFillRect(renderer, &accent);

        // A simple pixel glyph marker; no external game art or font assets.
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
    SDL_Quit();
    return 0;
}
