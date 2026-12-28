cmake_minimum_required(VERSION 3.22.1)
project(ice_core LANGUAGES CXX ASM)

# GxCore has optional social API imports even when Ice has no Discord presence feature.
# Resolve those symbols from Ice's actual ARM64 core library, not a separate SDK or stub DSO.
if(ANDROID_ABI STREQUAL "arm64-v8a")
    set(ICE_SOCIAL_ABI_SOURCE "${CMAKE_CURRENT_SOURCE_DIR}/ice_social_abi.S")
    if(NOT EXISTS "${ICE_SOCIAL_ABI_SOURCE}")
        message(FATAL_ERROR "Missing generated Ice ABI exports. Run tools/prepare_gxcore_no_discord.py prepare before building.")
    endif()
    add_library(ice_core SHARED ice_core.cpp "${ICE_SOCIAL_ABI_SOURCE}")
else()
    add_library(ice_core SHARED ice_core.cpp)
endif()
target_compile_features(ice_core PRIVATE cxx_std_17)
target_compile_options(ice_core PRIVATE -Wall -Wextra -Wconversion -Wshadow)

find_library(android-log log)
target_link_libraries(ice_core PRIVATE ${android-log})

# Build the pinned Levi Android PreLoader for the GameActivity JNI lifecycle.
set(LEVI_PRELOADER_SOURCE_DIR
    "${CMAKE_CURRENT_SOURCE_DIR}/../../../../vendor/LeviLauncher-Android/app/src/main/cpp/preloader")
if(NOT EXISTS "${LEVI_PRELOADER_SOURCE_DIR}/CMakeLists.txt")
    message(FATAL_ERROR "Pinned Levi preloader submodule is missing: ${LEVI_PRELOADER_SOURCE_DIR}")
endif()
add_subdirectory(
    "${LEVI_PRELOADER_SOURCE_DIR}"
    "${CMAKE_CURRENT_BINARY_DIR}/levi_preloader")
