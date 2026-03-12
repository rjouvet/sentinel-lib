cmake_minimum_required(VERSION 3.22.1)
project(sentinel)

add_library(sentinel SHARED native_checker.cpp)
set_target_properties(sentinel PROPERTIES CXX_VISIBILITY_PRESET hidden)
target_link_libraries(sentinel android log)
