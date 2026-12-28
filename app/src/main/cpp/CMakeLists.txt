cmake_minimum_required(VERSION 3.22.1)
project(ice_core LANGUAGES CXX ASM)

add_library(ice_core SHARED ice_core.cpp)
target_compile_features(ice_core PRIVATE cxx_std_17)
target_compile_options(ice_core PRIVATE -Wall -Wextra -Wconversion -Wshadow)

find_library(android-log log)
target_link_libraries(ice_core PRIVATE ${android-log})

# Satisfy gxcore's optional social API imports without shipping or initializing the SDK.
set(ICE_SOCIAL_STUB_SOURCE "${CMAKE_CURRENT_SOURCE_DIR}/ice_social_stub.S")
if(NOT EXISTS "${ICE_SOCIAL_STUB_SOURCE}")
    message(FATAL_ERROR "Missing generated Ice ABI shim. Run tools/prepare_gxcore_no_discord.py prepare before building.")
endif()
add_library(ice_social_stub SHARED "${ICE_SOCIAL_STUB_SOURCE}")
target_link_options(ice_social_stub PRIVATE "-Wl,--no-undefined")

# Build the pinned Levi Android PreLoader for the GameActivity JNI lifecycle.
set(LEVI_PRELOADER_SOURCE_DIR
    "${CMAKE_CURRENT_SOURCE_DIR}/../../../../vendor/LeviLauncher-Android/app/src/main/cpp/preloader")
if(NOT EXISTS "${LEVI_PRELOADER_SOURCE_DIR}/CMakeLists.txt")
    message(FATAL_ERROR "Pinned Levi preloader submodule is missing: ${LEVI_PRELOADER_SOURCE_DIR}")
endif()
add_subdirectory(
    "${LEVI_PRELOADER_SOURCE_DIR}"
    "${CMAKE_CURRENT_BINARY_DIR}/levi_preloader")
