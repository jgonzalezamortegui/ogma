cmake_minimum_required(VERSION 3.22)
project(ogma_whisper C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
if (ANDROID_ABI STREQUAL "arm64-v8a")
    # About three times faster than plain ARMv8. WhisperNative checks that the phone has it.
    set(GGML_CPU_ARM_ARCH "armv8.2-a+dotprod+fp16" CACHE STRING "" FORCE)
else ()
    # Only the emulator runs this, on a desktop processor from the last decade.
    foreach (feature SSE42 AVX AVX2 BMI2 FMA F16C)
        set(GGML_${feature} ON CACHE BOOL "" FORCE)
    endforeach ()
endif ()

add_subdirectory(${CMAKE_CURRENT_SOURCE_DIR}/../../../../../third_party/whisper.cpp whisper EXCLUDE_FROM_ALL)

add_library(ogma_whisper SHARED ogma_whisper.cpp)
target_link_libraries(ogma_whisper PRIVATE whisper log)
target_link_options(ogma_whisper PRIVATE -Wl,--gc-sections -Wl,--exclude-libs,ALL)
