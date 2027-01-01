cmake_minimum_required(VERSION 3.22.1)
project(voxpass LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_C_STANDARD 11)

include(FetchContent)

# 1. Google Oboe (delivered via AGP Prefab)
find_package(oboe REQUIRED CONFIG)

# 2. Signalsmith Linear + Signalsmith Stretch (MIT, header-only)
set(VOXPASS_DEPS_INC "${CMAKE_BINARY_DIR}/_deps_inc")
file(MAKE_DIRECTORY "${VOXPASS_DEPS_INC}")

FetchContent_Declare(
    signalsmith_linear
    GIT_REPOSITORY https://github.com/Signalsmith-Audio/linear.git
    GIT_TAG        0.6.6
    GIT_SHALLOW    TRUE
    SOURCE_DIR     "${VOXPASS_DEPS_INC}/signalsmith-linear"
)
FetchContent_GetProperties(signalsmith_linear)
if(NOT signalsmith_linear_POPULATED)
    FetchContent_Populate(signalsmith_linear)
endif()

FetchContent_Declare(
    signalsmith_stretch
    GIT_REPOSITORY https://github.com/Signalsmith-Audio/signalsmith-stretch.git
    GIT_TAG        1.4.0
    GIT_SHALLOW    TRUE
)
FetchContent_GetProperties(signalsmith_stretch)
if(NOT signalsmith_stretch_POPULATED)
    FetchContent_Populate(signalsmith_stretch)
endif()

# 3. RNNoise v0.2 (static, embedded weights)
include("${CMAKE_CURRENT_SOURCE_DIR}/cmake/rnnoise.cmake")

# 4. VoxPass native shared library
add_library(voxpass SHARED
    jni/voxpass_jni.cpp
    audio/AudioEngine.cpp
    audio/HardwareLoopbackSink.cpp
    audio/SidetoneMonitorSink.cpp
    audio/RootIpcRingSink.cpp
    dsp/DspPipeline.cpp
    dsp/RnnoiseStage.cpp
    dsp/PitchFormantStage.cpp
)

target_include_directories(voxpass PRIVATE
    "${CMAKE_CURRENT_SOURCE_DIR}"
    "${CMAKE_CURRENT_SOURCE_DIR}/../../../../root-hal-bridge/include"
    "${VOXPASS_DEPS_INC}"
    "${signalsmith_stretch_SOURCE_DIR}"
)

target_compile_options(voxpass PRIVATE
    $<$<COMPILE_LANGUAGE:CXX>:-O3 -Wall -Wextra -Wno-unused-parameter -fno-exceptions -fno-rtti -fno-math-errno -fno-trapping-math>
)

# Android 15/16 16 KB memory page-size compatibility
target_link_options(voxpass PRIVATE "-Wl,-z,max-page-size=16384")

find_library(log-lib log)
find_library(android-lib android)

target_link_libraries(voxpass PRIVATE
    oboe::oboe
    rnnoise
    ${log-lib}
    ${android-lib}
)
