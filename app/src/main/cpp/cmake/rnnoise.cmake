# Builds upstream Xiph RNNoise v0.2 statically with embedded public weights
# (100% offline on-device at runtime; weights downloaded once at CI configure time).

include(FetchContent)

set(RNNOISE_MODEL_HASH "0b50c45")
set(RNNOISE_MODEL_FILENAME "rnnoise_data-${RNNOISE_MODEL_HASH}.tar.gz")
set(RNNOISE_MODEL_URL "https://media.xiph.org/rnnoise/models/${RNNOISE_MODEL_FILENAME}")

if(DEFINED ENV{HOME} AND NOT "$ENV{HOME}" STREQUAL "")
    set(VOXPASS_NATIVE_CACHE_DIR "$ENV{HOME}/.cache/voxpass-native")
else()
    set(VOXPASS_NATIVE_CACHE_DIR "${CMAKE_BINARY_DIR}/_voxpass_cache")
endif()
file(MAKE_DIRECTORY "${VOXPASS_NATIVE_CACHE_DIR}")
set(RNNOISE_MODEL_ARCHIVE "${VOXPASS_NATIVE_CACHE_DIR}/${RNNOISE_MODEL_FILENAME}")

# RNNoise v0.2 plus the upstream post-release compile fix for ARM NEON,
# scalar, and x86 targets. This commit removes RNNoise's invalid Opus-only
# os_support.h dependency and uses RNNOISE's own RNN_CLEAR macro.
set(RNNOISE_UPSTREAM_COMMIT "372f7b4b76cde4ca1ec4605353dd17898a99de38")

FetchContent_Declare(
    rnnoise_upstream
    GIT_REPOSITORY https://github.com/xiph/rnnoise.git
    GIT_TAG        ${RNNOISE_UPSTREAM_COMMIT}
    # A raw commit SHA is not guaranteed to be fetchable with a shallow clone.
    GIT_SHALLOW    FALSE
)

FetchContent_GetProperties(rnnoise_upstream)
if(NOT rnnoise_upstream_POPULATED)
    FetchContent_Populate(rnnoise_upstream)
endif()

if(NOT EXISTS "${rnnoise_upstream_SOURCE_DIR}/src/rnnoise_data.c")
    if(NOT EXISTS "${RNNOISE_MODEL_ARCHIVE}")
        message(STATUS "Downloading RNNoise v0.2 model weights: ${RNNOISE_MODEL_URL}")
        file(DOWNLOAD
            "${RNNOISE_MODEL_URL}"
            "${RNNOISE_MODEL_ARCHIVE}"
            STATUS RNNOISE_DL_STATUS
            TIMEOUT 120
            SHOW_PROGRESS
        )
        list(GET RNNOISE_DL_STATUS 0 RNNOISE_DL_CODE)
        if(NOT RNNOISE_DL_CODE EQUAL 0)
            file(REMOVE "${RNNOISE_MODEL_ARCHIVE}")
            message(FATAL_ERROR "Failed to download RNNoise model weights: ${RNNOISE_DL_STATUS}")
        endif()
    endif()

    message(STATUS "Extracting RNNoise model weights into ${rnnoise_upstream_SOURCE_DIR}")
    execute_process(
        COMMAND ${CMAKE_COMMAND} -E tar xzf "${RNNOISE_MODEL_ARCHIVE}"
        WORKING_DIRECTORY "${rnnoise_upstream_SOURCE_DIR}"
        RESULT_VARIABLE RNNOISE_TAR_RESULT
    )
    if(NOT RNNOISE_TAR_RESULT EQUAL 0)
        message(FATAL_ERROR "Failed to extract ${RNNOISE_MODEL_ARCHIVE}")
    endif()
endif()

set(RNNOISE_SOURCES
    "${rnnoise_upstream_SOURCE_DIR}/src/denoise.c"
    "${rnnoise_upstream_SOURCE_DIR}/src/rnn.c"
    "${rnnoise_upstream_SOURCE_DIR}/src/pitch.c"
    "${rnnoise_upstream_SOURCE_DIR}/src/kiss_fft.c"
    "${rnnoise_upstream_SOURCE_DIR}/src/celt_lpc.c"
    "${rnnoise_upstream_SOURCE_DIR}/src/nnet.c"
    "${rnnoise_upstream_SOURCE_DIR}/src/nnet_default.c"
    "${rnnoise_upstream_SOURCE_DIR}/src/parse_lpcnet_weights.c"
    "${rnnoise_upstream_SOURCE_DIR}/src/rnnoise_data.c"
    "${rnnoise_upstream_SOURCE_DIR}/src/rnnoise_tables.c"
)

add_library(rnnoise STATIC ${RNNOISE_SOURCES})

target_include_directories(rnnoise
    PUBLIC  "${rnnoise_upstream_SOURCE_DIR}/include"
    PRIVATE "${rnnoise_upstream_SOURCE_DIR}/src"
)

# Deliberately do NOT define USE_WEIGHTS_FILE so rnn_data.c stays statically linked.
target_compile_definitions(rnnoise PRIVATE
    RNNOISE_BUILD
    _GNU_SOURCE
)

target_compile_options(rnnoise PRIVATE
    -O3
    -fvisibility=hidden
    -Wno-unused-parameter
    -Wno-sign-compare
    -Wno-unused-function
    -Wno-deprecated-declarations
)

target_link_libraries(rnnoise PUBLIC m)
