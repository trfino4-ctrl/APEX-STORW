#include "platform.hpp"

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

        runtime.fill_rect(Rect{170, 320, 70, 70}, connected);

        const Color up = input.up_down ? active : inactive;
        const Color down = input.down_down ? active : inactive;
        const Color left = input.left_down ? active : inactive;
        const Color right = input.right_down ? active : inactive;
        runtime.fill_rect(Rect{300, 330, 42, 42}, up);
        runtime.fill_rect(Rect{300, 420, 42, 42}, down);
        runtime.fill_rect(Rect{255, 375, 42, 42}, left);
        runtime.fill_rect(Rect{345, 375, 42, 42}, right);

        const int left_x = 540 + static_cast<int>(input.left_stick_x * 125.0f);
        const int left_y = 375 + static_cast<int>(input.left_stick_y * 90.0f);
        runtime.fill_rect(Rect{535, 370, 190, 10}, inactive);
        runtime.fill_rect(Rect{630, 280, 10, 190}, inactive);
        runtime.fill_rect(Rect{left_x, left_y, 20, 20}, active);

        const int right_x = 950 + static_cast<int>(input.right_stick_x * 75.0f);
        const int right_y = 375 + static_cast<int>(input.right_stick_y * 75.0f);
        runtime.fill_rect(Rect{875, 370, 150, 10}, inactive);
        runtime.fill_rect(Rect{945, 300, 10, 150}, inactive);
        runtime.fill_rect(Rect{right_x, right_y, 20, 20}, active);

        runtime.fill_rect(
            Rect{800, 475, input.left_trigger > 0.0f
                ? static_cast<int>(input.left_trigger * 220.0f) : 2, 12},
            input.left_trigger > 0.02f ? active : inactive
        );
        runtime.fill_rect(
            Rect{800, 500, input.right_trigger > 0.0f
                ? static_cast<int>(input.right_trigger * 220.0f) : 2, 12},
            input.right_trigger > 0.02f ? active : inactive
        );

        runtime.fill_rect(
            Rect{800, 540, 70, 42},
            input.confirm_down ? Color{40, 210, 125, 255} : inactive
        );
        runtime.fill_rect(
            Rect{885, 540, 70, 42},
            input.cancel_down ? Color{235, 70, 80, 255} : inactive
        );
        runtime.fill_rect(
            Rect{970, 540, 70, 42},
            input.face_west_down ? active : inactive
        );
        runtime.fill_rect(
            Rect{1055, 540, 70, 42},
            input.face_north_down ? active : inactive
        );

        runtime.fill_rect(
            Rect{800, 600, 70, 24},
            input.left_shoulder_down ? active : inactive
        );
        runtime.fill_rect(
            Rect{885, 600, 70, 24},
            input.right_shoulder_down ? active : inactive
        );
        runtime.fill_rect(
            Rect{970, 600, 70, 24},
            input.back_down ? active : inactive
        );
        runtime.fill_rect(
            Rect{1055, 600, 70, 24},
            input.start_down ? active : inactive
        );

        const float frame_ms = runtime.delta_seconds() * 1000.0f;
        int frame_bar = static_cast<int>(frame_ms * 8.0f);
        if (frame_bar < 2) frame_bar = 2;
        if (frame_bar > 300) frame_bar = 300;
        runtime.fill_rect(Rect{170, 520, frame_bar, 12}, active);
        runtime.fill_rect(Rect{170, 560, 500, 2}, inactive);

        runtime.present();
    }

    runtime.shutdown();
    return 0;
}
