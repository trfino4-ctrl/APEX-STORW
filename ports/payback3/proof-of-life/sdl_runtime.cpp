#include "platform.hpp"

#include <SDL.h>

#include <cmath>
#include <cstdio>
#include <new>

namespace apex::platform {
namespace {

float normalize_stick_axis(Sint16 raw) noexcept {
    const float value = raw < 0
        ? static_cast<float>(raw) / 32768.0f
        : static_cast<float>(raw) / 32767.0f;
    const float magnitude = value < 0.0f ? -value : value;
    constexpr float deadzone = 0.16f;

    if (magnitude <= deadzone) return 0.0f;

    const float scaled = (magnitude - deadzone) / (1.0f - deadzone);
    return value < 0.0f ? -scaled : scaled;
}

float normalize_trigger_axis(Sint16 raw) noexcept {
    if (raw <= 0) return 0.0f;
    float value = static_cast<float>(raw) / 32767.0f;
    if (value > 1.0f) value = 1.0f;
    return value;
}

} // namespace

struct Runtime::Impl {
    SDL_Window* window = nullptr;
    SDL_Renderer* renderer = nullptr;
    SDL_GameController* controller = nullptr;
    SDL_JoystickID controller_instance = -1;
    std::uint64_t performance_frequency = 0;
    std::uint64_t previous_counter = 0;
    float frame_delta = 0.0f;
    bool accelerated = false;
    char error[256] = {};

    void set_error(const char* message) noexcept {
        std::snprintf(error, sizeof(error), "%s", message ? message : "unknown error");
    }

    void open_controller(int device_index) noexcept {
        if (controller || !SDL_IsGameController(device_index)) return;

        controller = SDL_GameControllerOpen(device_index);
        if (!controller) return;

        SDL_Joystick* joystick = SDL_GameControllerGetJoystick(controller);
        controller_instance = joystick ? SDL_JoystickInstanceID(joystick) : -1;
    }

    void close_controller() noexcept {
        if (controller) SDL_GameControllerClose(controller);
        controller = nullptr;
        controller_instance = -1;
    }
};

Runtime::Runtime() noexcept : impl_(new (std::nothrow) Impl{}) {}

Runtime::~Runtime() {
    shutdown();
    delete impl_;
    impl_ = nullptr;
}

bool Runtime::initialize(const RuntimeConfig& config) noexcept {
    if (!impl_) return false;
    if (impl_->window || impl_->renderer) shutdown();

    if (SDL_Init(SDL_INIT_VIDEO | SDL_INIT_GAMECONTROLLER | SDL_INIT_TIMER) != 0) {
        impl_->set_error(SDL_GetError());
        return false;
    }

    SDL_GameControllerEventState(SDL_ENABLE);

    const Uint32 window_flags = config.fullscreen ? SDL_WINDOW_FULLSCREEN : 0;
    impl_->window = SDL_CreateWindow(
        config.window_title ? config.window_title : "APEX PS4 Runtime Foundation",
        SDL_WINDOWPOS_CENTERED,
        SDL_WINDOWPOS_CENTERED,
        config.width > 0 ? config.width : 1280,
        config.height > 0 ? config.height : 720,
        window_flags
    );

    if (!impl_->window) {
        impl_->set_error(SDL_GetError());
        SDL_Quit();
        return false;
    }

    impl_->renderer = SDL_CreateRenderer(
        impl_->window, -1, SDL_RENDERER_ACCELERATED
    );
    impl_->accelerated = impl_->renderer != nullptr;

    if (!impl_->renderer) {
        impl_->renderer = SDL_CreateRenderer(
            impl_->window, -1, SDL_RENDERER_SOFTWARE
        );
    }

    if (!impl_->renderer) {
        impl_->set_error(SDL_GetError());
        SDL_DestroyWindow(impl_->window);
        impl_->window = nullptr;
        SDL_Quit();
        return false;
    }

    SDL_SetRenderDrawBlendMode(impl_->renderer, SDL_BLENDMODE_BLEND);

    for (int i = 0; i < SDL_NumJoysticks(); ++i) {
        impl_->open_controller(i);
        if (impl_->controller) break;
    }

    impl_->performance_frequency = SDL_GetPerformanceFrequency();
    impl_->previous_counter = SDL_GetPerformanceCounter();
    impl_->frame_delta = 0.0f;
    impl_->error[0] = '\0';
    return true;
}

void Runtime::shutdown() noexcept {
    if (!impl_) return;

    impl_->close_controller();

    if (impl_->renderer) {
        SDL_DestroyRenderer(impl_->renderer);
        impl_->renderer = nullptr;
    }

    if (impl_->window) {
        SDL_DestroyWindow(impl_->window);
        impl_->window = nullptr;
    }

    SDL_Quit();
    impl_->accelerated = false;
    impl_->frame_delta = 0.0f;
}

bool Runtime::poll(InputState& input) noexcept {
    input = InputState{};
    if (!impl_ || !impl_->renderer) return false;

    const std::uint64_t now = SDL_GetPerformanceCounter();
    if (impl_->performance_frequency > 0 && impl_->previous_counter > 0) {
        const std::uint64_t elapsed = now - impl_->previous_counter;
        impl_->frame_delta = static_cast<float>(
            static_cast<double>(elapsed) /
            static_cast<double>(impl_->performance_frequency)
        );
    }
    impl_->previous_counter = now;

    SDL_Event event;
    while (SDL_PollEvent(&event)) {
        switch (event.type) {
            case SDL_QUIT:
                input.quit_requested = true;
                break;

            case SDL_KEYDOWN:
                if (!event.key.repeat) {
                    switch (event.key.keysym.sym) {
                        case SDLK_ESCAPE: input.quit_requested = true; break;
                        case SDLK_RETURN:
                        case SDLK_SPACE: input.confirm_pressed = true; break;
                        case SDLK_BACKSPACE: input.cancel_pressed = true; break;
                        case SDLK_UP:
                        case SDLK_w: input.up_pressed = true; break;
                        case SDLK_DOWN:
                        case SDLK_s: input.down_pressed = true; break;
                        case SDLK_LEFT:
                        case SDLK_a: input.left_pressed = true; break;
                        case SDLK_RIGHT:
                        case SDLK_d: input.right_pressed = true; break;
                        default: break;
                    }
                }
                break;

            case SDL_CONTROLLERDEVICEADDED:
                impl_->open_controller(event.cdevice.which);
                break;

            case SDL_CONTROLLERDEVICEREMOVED:
                if (event.cdevice.which == impl_->controller_instance) {
                    impl_->close_controller();
                }
                break;

            case SDL_CONTROLLERBUTTONDOWN:
                if (event.cbutton.which == impl_->controller_instance) {
                    switch (event.cbutton.button) {
                        case SDL_CONTROLLER_BUTTON_A: input.confirm_pressed = true; break;
                        case SDL_CONTROLLER_BUTTON_B: input.cancel_pressed = true; break;
                        case SDL_CONTROLLER_BUTTON_X: input.face_west_pressed = true; break;
                        case SDL_CONTROLLER_BUTTON_Y: input.face_north_pressed = true; break;
                        case SDL_CONTROLLER_BUTTON_START: input.start_pressed = true; break;
                        case SDL_CONTROLLER_BUTTON_BACK: input.back_pressed = true; break;
                        case SDL_CONTROLLER_BUTTON_LEFTSHOULDER: input.left_shoulder_pressed = true; break;
                        case SDL_CONTROLLER_BUTTON_RIGHTSHOULDER: input.right_shoulder_pressed = true; break;
                        case SDL_CONTROLLER_BUTTON_LEFTSTICK: input.left_stick_click_pressed = true; break;
                        case SDL_CONTROLLER_BUTTON_RIGHTSTICK: input.right_stick_click_pressed = true; break;
                        case SDL_CONTROLLER_BUTTON_DPAD_UP: input.up_pressed = true; break;
                        case SDL_CONTROLLER_BUTTON_DPAD_DOWN: input.down_pressed = true; break;
                        case SDL_CONTROLLER_BUTTON_DPAD_LEFT: input.left_pressed = true; break;
                        case SDL_CONTROLLER_BUTTON_DPAD_RIGHT: input.right_pressed = true; break;
                        default: break;
                    }
                }
                break;

            default:
                break;
        }
    }

    input.controller_connected = impl_->controller != nullptr;
    if (impl_->controller) {
        const auto held = [this](SDL_GameControllerButton button) {
            return SDL_GameControllerGetButton(impl_->controller, button) != 0;
        };

        input.confirm_down = held(SDL_CONTROLLER_BUTTON_A);
        input.cancel_down = held(SDL_CONTROLLER_BUTTON_B);
        input.face_west_down = held(SDL_CONTROLLER_BUTTON_X);
        input.face_north_down = held(SDL_CONTROLLER_BUTTON_Y);
        input.start_down = held(SDL_CONTROLLER_BUTTON_START);
        input.back_down = held(SDL_CONTROLLER_BUTTON_BACK);
        input.left_shoulder_down = held(SDL_CONTROLLER_BUTTON_LEFTSHOULDER);
        input.right_shoulder_down = held(SDL_CONTROLLER_BUTTON_RIGHTSHOULDER);
        input.left_stick_click_down = held(SDL_CONTROLLER_BUTTON_LEFTSTICK);
        input.right_stick_click_down = held(SDL_CONTROLLER_BUTTON_RIGHTSTICK);
        input.up_down = held(SDL_CONTROLLER_BUTTON_DPAD_UP);
        input.down_down = held(SDL_CONTROLLER_BUTTON_DPAD_DOWN);
        input.left_down = held(SDL_CONTROLLER_BUTTON_DPAD_LEFT);
        input.right_down = held(SDL_CONTROLLER_BUTTON_DPAD_RIGHT);

        input.left_stick_x = normalize_stick_axis(SDL_GameControllerGetAxis(
            impl_->controller, SDL_CONTROLLER_AXIS_LEFTX
        ));
        input.left_stick_y = normalize_stick_axis(SDL_GameControllerGetAxis(
            impl_->controller, SDL_CONTROLLER_AXIS_LEFTY
        ));
        input.right_stick_x = normalize_stick_axis(SDL_GameControllerGetAxis(
            impl_->controller, SDL_CONTROLLER_AXIS_RIGHTX
        ));
        input.right_stick_y = normalize_stick_axis(SDL_GameControllerGetAxis(
            impl_->controller, SDL_CONTROLLER_AXIS_RIGHTY
        ));
        input.left_trigger = normalize_trigger_axis(SDL_GameControllerGetAxis(
            impl_->controller, SDL_CONTROLLER_AXIS_TRIGGERLEFT
        ));
        input.right_trigger = normalize_trigger_axis(SDL_GameControllerGetAxis(
            impl_->controller, SDL_CONTROLLER_AXIS_TRIGGERRIGHT
        ));
    }

    return true;
}

void Runtime::clear(Color color) noexcept {
    if (!impl_ || !impl_->renderer) return;
    SDL_SetRenderDrawColor(
        impl_->renderer, color.r, color.g, color.b, color.a
    );
    SDL_RenderClear(impl_->renderer);
}

void Runtime::fill_rect(const Rect& rect, Color color) noexcept {
    if (!impl_ || !impl_->renderer || rect.width <= 0 || rect.height <= 0) return;

    SDL_Rect native_rect{rect.x, rect.y, rect.width, rect.height};
    SDL_SetRenderDrawColor(
        impl_->renderer, color.r, color.g, color.b, color.a
    );
    SDL_RenderFillRect(impl_->renderer, &native_rect);
}

void Runtime::present() noexcept {
    if (impl_ && impl_->renderer) SDL_RenderPresent(impl_->renderer);
}

std::uint64_t Runtime::ticks_ms() const noexcept {
    if (!impl_ || impl_->performance_frequency == 0) {
        return static_cast<std::uint64_t>(SDL_GetTicks());
    }
    const std::uint64_t counter = SDL_GetPerformanceCounter();
    return (counter / impl_->performance_frequency) * 1000ULL
        + ((counter % impl_->performance_frequency) * 1000ULL)
            / impl_->performance_frequency;
}

float Runtime::delta_seconds() const noexcept {
    return impl_ ? impl_->frame_delta : 0.0f;
}

bool Runtime::using_accelerated_renderer() const noexcept {
    return impl_ && impl_->accelerated;
}

const char* Runtime::last_error() const noexcept {
    return impl_ ? impl_->error : "runtime allocation failed";
}

} // namespace apex::platform
