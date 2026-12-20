#include "platform.hpp"

#include <algorithm>
#include <cstdio>

using apex::platform::Color;
using apex::platform::InputState;
using apex::platform::Rect;
using apex::platform::Runtime;
using apex::platform::RuntimeConfig;

int main(int, char**) {
    Runtime runtime;
    const RuntimeConfig config{
        "APEX PS4 Platform Foundation Test (not Payback 3)",
        1280,
        720,
        true
    };

    if (!runtime.initialize(config)) {
        std::fprintf(stderr, "Runtime initialization failed: %s\n", runtime.last_error());
        return 1;
    }

    bool running = true;
    while (running) {
        InputState input;
        if (!runtime.poll(input)) {
            std::fprintf(stderr, "Runtime event polling failed: %s\n", runtime.last_error());
            break;
        }

        if (input.quit_requested || input.cancel_pressed) {
            running = false;
        }

        runtime.clear(Color{7, 9, 14, 255});
        runtime.fill_rect(Rect{120, 110, 1040, 500}, Color{18, 24, 35, 255});

        const Color active{0, 180, 255, 255};
        const Color inactive{55, 70, 90, 255};
        const Color connected = input.controller_connected
            ? Color{40, 210, 125, 255}
            : Color{220, 145, 55, 255};

        runtime.fill_rect(Rect{120, 110, 1040, 8}, connected);
        runtime.fill_rect(Rect{170, 190, 64, 64}, active);
        runtime.fill_rect(Rect{270, 202, 620, 12}, Color{220, 230, 242, 255});
        runtime.fill_rect(Rect{270, 232, 430, 8}, inactive);

        // Controller presence and generic input events are represented visually
        // so the smoke test does not depend on bundled fonts or game assets.
        runtime.fill_rect(Rect{170, 320, 70, 70}, connected);

        const Color up = input.up_pressed ? active : inactive;
        const Color down = input.down_pressed ? active : inactive;
        const Color left = input.left_pressed ? active : inactive;
        const Color right = input.right_pressed ? active : inactive;
        runtime.fill_rect(Rect{300, 330, 42, 42}, up);
        runtime.fill_rect(Rect{300, 420, 42, 42}, down);
        runtime.fill_rect(Rect{255, 375, 42, 42}, left);
        runtime.fill_rect(Rect{345, 375, 42, 42}, right);

        const int stick_x = 540 + static_cast<int>(input.left_stick_x * 125.0f);
        const int stick_y = 375 + static_cast<int>(input.left_stick_y * 90.0f);
        runtime.fill_rect(Rect{535, 370, 190, 10}, inactive);
        runtime.fill_rect(Rect{630, 280, 10, 190}, inactive);
        runtime.fill_rect(Rect{stick_x, stick_y, 20, 20}, active);

        runtime.fill_rect(
            Rect{800, 340, 90, 56},
            input.confirm_pressed ? Color{40, 210, 125, 255} : inactive
        );
        runtime.fill_rect(
            Rect{920, 340, 90, 56},
            input.cancel_pressed ? Color{235, 70, 80, 255} : inactive
        );

        const float frame_ms = runtime.delta_seconds() * 1000.0f;
        const int frame_bar = std::max(2, std::min(300, static_cast<int>(frame_ms * 8.0f)));
        runtime.fill_rect(Rect{170, 520, frame_bar, 12}, active);
        runtime.fill_rect(Rect{170, 560, 940, 2}, inactive);

        runtime.present();
    }

    runtime.shutdown();
    return 0;
}
