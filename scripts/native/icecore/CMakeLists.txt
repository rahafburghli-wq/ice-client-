cmake_minimum_required(VERSION 3.22)

add_library(ice_client_core SHARED IceCoreMod.cpp)
set_target_properties(ice_client_core PROPERTIES
    OUTPUT_NAME "ice_client_core"
    CXX_STANDARD 20
    CXX_STANDARD_REQUIRED ON
    CXX_EXTENSIONS OFF
)
target_include_directories(ice_client_core PRIVATE
    "${CMAKE_CURRENT_SOURCE_DIR}"
    "${CMAKE_CURRENT_SOURCE_DIR}/../preloader/include")
target_link_libraries(ice_client_core PRIVATE
    preloader
    fmt::fmt
    nlohmann_json::nlohmann_json
    Boost::pfr
    magic_enum::magic_enum
    log)
target_compile_options(ice_client_core PRIVATE
    $<$<COMPILE_LANG_AND_ID:CXX,Clang,GNU>:-Wall -Wextra -Wpedantic -fvisibility=hidden -fvisibility-inlines-hidden>)
