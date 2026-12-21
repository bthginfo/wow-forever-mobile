# Rebuilding libvulkan_renderer.so

The app ships `app/src/modern/jniLibs/arm64-v8a/libvulkan_renderer.so` prebuilt, and Gradle does not compile it.
After a change in `app/src/main/cpp/winlator` or `app/src/main/cpp/lsfg`, rebuild the library and commit it together
with the source. With NDK 27.3.13750724 and the pinned commits below, the unchanged source gives the same machine code
as the library released with 2.4.4-mobile.42.

Needs CMake, Ninja, `glslangValidator` and the NDK.

```sh
work=$(mktemp -d)
git clone --recursive https://github.com/Pipetto-crypto/libadrenotools.git $work/src/extras/adrenotools
git -C $work/src/extras/adrenotools checkout 8483dfdaa2abf97ee89ad0e5f337e7b508550c6b
git clone --recursive https://github.com/GameNative/dxbc $work/dxbc
git -C $work/dxbc checkout 78ab59a8aaeb43cd1b0a5e91ba86722433a10b78
cp -r app/src/main/cpp/winlator app/src/main/cpp/lsfg $work/src/

ndk=$ANDROID_HOME/ndk/27.3.13750724
cmake -S tools/vulkan-renderer -B $work/build -G Ninja \
  -DSRC_DIR=$work/src -DDXBC_DIR=$work/dxbc \
  -DCMAKE_TOOLCHAIN_FILE=$ndk/build/cmake/android.toolchain.cmake \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-26 -DCMAKE_BUILD_TYPE=Release
ninja -C $work/build vulkan_renderer
$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip --strip-unneeded \
  -o app/src/modern/jniLibs/arm64-v8a/libvulkan_renderer.so $work/build/libvulkan_renderer.so
```
