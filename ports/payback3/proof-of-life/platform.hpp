#pragma once

#include <cstdint>

namespace apex::platform {

struct RuntimeConfig {
    const char* window_title;
    int width;
    int height;
    bool fullscreen;
};

struct InputState {
    bool quit_requested = false;

    // One-frame press events. These are useful for menu navigation.
    bool confirm_pressed = false;
    bool cancel_pressed = false;
    bool face_west_pressed = false;
    bool face_north_pressed = false;
    bool start_pressed = false;
    bool back_pressed = false;
    bool left_shoulder_pressed = false;
    bool right_shoulder_pressed = false;
    bool left_stick_click_pressed = false;
    bool right_stick_click_pressed = false;
    bool up_pressed = false;
    bool down_pressed = false;
    bool left_pressed = false;
    bool right_pressed = false;

    // Current held state. These are needed for continuous gameplay actions.
    bool confirm_down = false;
    bool cancel_down = false;
    bool face_west_down = false;
    bool face_north_down = false;
    bool start_down = false;
    bool back_down = false;
    bool left_shoulder_down = false;
    bool right_shoulder_down = false;
    bool left_stick_click_down = false;
    bool right_stick_click_down = false;
    bool up_down = false;
    bool down_down = false;
    bool left_down = false;
    bool right_down = false;

    bool controller_connected = false;

    float left_stick_x = 0.0f;
    float left_stick_y = 0.0f;
    float right_stick_x = 0.0f;
    float right_stick_y = 0.0f;
    float left_trigger = 0.0f;
    float right_trigger = 0.0f;
};

struct Color {
    std::uint8_t r;
    std::uint8_t g;
    std::uint8_t b;
    std::uint8_t a;
};

struct Rect {
    int x;
    int y;
    int width;
    int height;
};

// Small engine-neutral seam for platform services. The SDL2 implementation is
// used by the diagnostic shell; the real game must only be connected after
// source, asset, middleware, and platform rights have been confirmed.
class Runtime {
public:
    Runtime() noexcept;
    ~Runtime();

    Runtime(const Runtime&) = delete;
    Runtime& operator=(const Runtime&) = delete;
    Runtime(Runtime&&) = delete;
    Runtime& operator=(Runtime&&) = delete;

    bool initialize(const RuntimeConfig& config) noexcept;
    void shutdown() noexcept;
    bool poll(InputState& input) noexcept;

    void clear(Color color) noexcept;
    void fill_rect(const Rect& rect, Color color) noexcept;
    void present() noexcept;

    std::uint64_t ticks_ms() const noexcept;
    float delta_seconds() const noexcept;
    bool using_accelerated_renderer() const noexcept;
    const char* last_error() const noexcept;

private:
    struct Impl;
    Impl* impl_;
};

} // namespace apex::platform
