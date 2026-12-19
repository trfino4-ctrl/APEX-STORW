cmake_minimum_required(VERSION 3.16)
project(APEX_STORE LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

add_executable(apex_store
    src/main.cpp
    src/renderer.cpp
    src/controller.cpp
    src/store.cpp
)

target_include_directories(apex_store PRIVATE src)
