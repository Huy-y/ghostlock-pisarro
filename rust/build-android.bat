@echo off
setlocal
set NDK=%ANDROID_NDK_HOME%
if "%NDK%"=="" set NDK=C:\Users\NoName\AppData\Local\Android\Sdk\ndk\27.1.12297006
set CC=%NDK%\toolchains\llvm\prebuilt\windows-x86_64\bin\aarch64-linux-android26-clang.cmd
set AR=%NDK%\toolchains\llvm\prebuilt\windows-x86_64\bin\llvm-ar.exe
cargo ndk -t arm64-v8a -o target\jniLibs build --release
if errorlevel 1 exit /b 1
cargo build --manifest-path ui\Cargo.toml --target wasm32-unknown-unknown --release
if errorlevel 1 exit /b 1
if exist ui\web rmdir /S /Q ui\web
wasm-bindgen --target web --out-name ghostlock_ui --out-dir ui\web target\wasm32-unknown-unknown\release\ghostlock-ui.wasm
if errorlevel 1 exit /b 1
copy /Y ui\index.html ui\web\index.html >nul
if exist ..\android\app\src\main\assets rmdir /S /Q ..\android\app\src\main\assets
xcopy /E /I /Y ui\web ..\android\app\src\main\assets\ >nul
exit /b 0
