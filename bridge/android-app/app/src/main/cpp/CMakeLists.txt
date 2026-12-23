cmake_minimum_required(VERSION 3.22.1)
project(apex_files_tunnel C)
add_library(qttunnel SHARED IMPORTED)
set_target_properties(qttunnel PROPERTIES
    IMPORTED_LOCATION ${CMAKE_CURRENT_SOURCE_DIR}/../jniLibs/arm64-v8a/libqttunnel.so)
add_library(qttunnel_jni SHARED qttunnel_jni.c)
find_library(log-lib log)
target_link_libraries(qttunnel_jni qttunnel ${log-lib})
