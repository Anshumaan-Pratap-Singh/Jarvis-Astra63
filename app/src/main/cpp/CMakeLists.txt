cmake_minimum_required(VERSION 3.22.1)
project(face CXX)
add_library(face SHARED face.cpp)
set_target_properties(face PROPERTIES CXX_STANDARD 20 CXX_STANDARD_REQUIRED ON)
# The drawing is always optimised, also in a build for debugging, because it has to be done sixty times a second.
target_compile_options(face PRIVATE -O3 -ffast-math -Wall -Wno-parentheses -Wno-bitwise-op-parentheses -Wno-unused-function -Wno-psabi)
target_link_options(face PRIVATE -Wl,-z,max-page-size=16384)
target_link_libraries(face android)
