# Builds app/src/modern/jniLibs/arm64-v8a/libvulkan_renderer.so on its own. See README.md.
cmake_minimum_required(VERSION 3.22.1)
project(vulkan_renderer_standalone C CXX)

# A folder with copies of app/src/main/cpp/winlator and lsfg, and adrenotools in extras/adrenotools.
set(SRC_DIR "" CACHE PATH "Prepared source folder")
set(DXBC_DIR "" CACHE PATH "GameNative/dxbc checkout")

set(CMAKE_C_FLAGS "${CMAKE_C_FLAGS} -O2 -Wno-unused-function -Wimplicit-function-declaration")
set(CMAKE_SHARED_LINKER_FLAGS_RELEASE "${CMAKE_SHARED_LINKER_FLAGS_RELEASE} -s")

add_subdirectory(${DXBC_DIR} dxbc EXCLUDE_FROM_ALL)
add_subdirectory(${SRC_DIR}/extras/adrenotools adrenotools)

foreach(stage vert frag)
    add_custom_command(
        OUTPUT ${CMAKE_CURRENT_BINARY_DIR}/window_${stage}.h
        COMMAND glslangValidator -V --vn window_${stage}_code -x
            -o ${CMAKE_CURRENT_BINARY_DIR}/window_${stage}.h ${SRC_DIR}/winlator/window.${stage}
        DEPENDS ${SRC_DIR}/winlator/window.${stage})
endforeach()

set(LSFG_SOURCES vk_dispatch.c lsfg_dll.c lsfg_dxbc.cpp lsfg_probe.c lsfg_jni.c lsfg_common.cpp lsfg_shaders.cpp
    lsfg_mipmaps.cpp lsfg_generate.cpp lsfg_alpha.cpp lsfg_beta.cpp lsfg_gamma.cpp lsfg_delta.cpp lsfg_chain.cpp
    lsfg_pacer.cpp vkr_lsfg.cpp)
list(TRANSFORM LSFG_SOURCES PREPEND ${SRC_DIR}/lsfg/)

add_library(vulkan_renderer SHARED
    ${SRC_DIR}/winlator/vulkan_jni.cpp
    ${SRC_DIR}/winlator/VulkanRendererContext.cpp
    ${SRC_DIR}/winlator/VulkanRendererScanout.cpp
    ${SRC_DIR}/winlator/VulkanRendererLsfg.cpp
    ${LSFG_SOURCES}
    ${CMAKE_CURRENT_BINARY_DIR}/window_vert.h
    ${CMAKE_CURRENT_BINARY_DIR}/window_frag.h)
target_include_directories(vulkan_renderer PRIVATE ${CMAKE_CURRENT_BINARY_DIR} ${SRC_DIR}/winlator ${SRC_DIR}/lsfg)
set_target_properties(vulkan_renderer PROPERTIES CXX_STANDARD 17 CXX_STANDARD_REQUIRED ON)
target_compile_options(vulkan_renderer PRIVATE -Wall -Wextra -fvisibility=hidden)
target_link_libraries(vulkan_renderer log android vulkan adrenotools dxbc dl atomic)
target_link_options(vulkan_renderer PRIVATE -Wl,-z,max-page-size=16384)
