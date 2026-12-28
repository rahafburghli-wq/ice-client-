cmake_minimum_required(VERSION 3.22.1)
project(ice_core LANGUAGES CXX)

add_library(ice_core SHARED ice_core.cpp)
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
