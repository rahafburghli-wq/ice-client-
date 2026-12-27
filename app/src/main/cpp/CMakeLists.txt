cmake_minimum_required(VERSION 3.22.1)
project(ice_core LANGUAGES CXX)

add_library(ice_core SHARED ice_core.cpp)
target_compile_features(ice_core PRIVATE cxx_std_17)
target_compile_options(ice_core PRIVATE -Wall -Wextra -Wconversion -Wshadow)

find_library(android-log log)
target_link_libraries(ice_core PRIVATE ${android-log})

# Ice-owned NativeActivity entry forwarder. The real game library remains in
# the user's installed Minecraft package and is never bundled in this APK.
add_library(minecraftpe SHARED minecraftpe_forwarder.cpp)
target_compile_features(minecraftpe PRIVATE cxx_std_17)
target_compile_options(minecraftpe PRIVATE -Wall -Wextra -Wconversion -Wshadow)
find_library(android-lib android)
find_library(dl-lib dl)
target_link_libraries(minecraftpe PRIVATE ${android-lib} ${android-log} ${dl-lib})
