cmake_minimum_required(VERSION 3.22.1)
project(acoustitune_dsp LANGUAGES CXX)

find_package(oboe REQUIRED CONFIG)

add_library(acoustitune_dsp SHARED
    AudioEngine.cpp
    jni_bridge.cpp
)

target_compile_features(acoustitune_dsp PRIVATE cxx_std_17)

target_link_libraries(acoustitune_dsp
    oboe::oboe
    log
    android
)
