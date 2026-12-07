cmake_minimum_required(VERSION 3.22.1)

project(tamper_bypass C CXX)

add_library(tamper_bypass SHARED
        tamper_bypass.c
        And64InlineHook/And64InlineHook.cpp
)

target_include_directories(tamper_bypass PRIVATE
        ${CMAKE_CURRENT_SOURCE_DIR}/And64InlineHook
)

target_link_libraries(tamper_bypass
        android
        log
        dl
)