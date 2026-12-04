cmake_minimum_required(VERSION 3.22.1)
project(nncore LANGUAGES CXX)

add_library(nncore SHARED nn_core.cpp)
target_compile_features(nncore PRIVATE cxx_std_17)
target_compile_options(nncore PRIVATE -Wall -Wextra -Wpedantic)
