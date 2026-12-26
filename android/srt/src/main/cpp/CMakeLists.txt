cmake_minimum_required(VERSION 3.22.1)
project(srt_app CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# SRT (MPL-2.0) viaja en el repositorio y se compila con el NDK, sin OpenSSL:
# sin cifrado no hacen falta dependencias externas. Sólo se necesita la librería
# estática; las apps de ejemplo y las pruebas quedan fuera del APK.
set(ENABLE_APPS OFF CACHE BOOL "" FORCE)
set(ENABLE_SHARED OFF CACHE BOOL "" FORCE)
set(ENABLE_STATIC ON CACHE BOOL "" FORCE)
set(ENABLE_ENCRYPTION OFF CACHE BOOL "" FORCE)
set(ENABLE_UNITTESTS OFF CACHE BOOL "" FORCE)
set(ENABLE_TESTING OFF CACHE BOOL "" FORCE)
set(ENABLE_BONDING OFF CACHE BOOL "" FORCE)
set(ENABLE_CXX11 OFF CACHE BOOL "" FORCE)
set(USE_OPENSSL_PC OFF CACHE BOOL "" FORCE)
set(ENABLE_LOGGING ON CACHE BOOL "" FORCE)

add_subdirectory(srt EXCLUDE_FROM_ALL)

add_library(srt_app SHARED srt_bridge.cpp)

target_compile_options(srt_app PRIVATE -O2 -fPIC -Wno-deprecated-declarations)
target_include_directories(srt_app PRIVATE
        ${CMAKE_CURRENT_SOURCE_DIR}/srt/srtcore
        ${CMAKE_CURRENT_BINARY_DIR}/srt
        ${CMAKE_CURRENT_SOURCE_DIR}/srt)

find_library(log_lib log)

target_link_libraries(srt_app srt_static ${log_lib})
