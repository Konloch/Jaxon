# Jaxon Ray Tracer

Renders an 800 × 600 scene four rows per frame. Windows and Linux use the Jaxon 1.1.4 SDK and compile the same AWT [entry point](src/app/Main.java) and [renderer](src/app/Renderer.java). The standard library handles the native window on each platform.

# How To Build

Run `jaxon build` in this directory to build both targets.

| Target | Build command | Output |
| --- | --- | --- |
| Windows x86 GUI | `jaxon build windows-x86` | `build/windows/DemoRayTracer.exe` |
| Linux x86 | `jaxon build linux-x86` | `build/linux/DemoRayTracer` |

# How To Run

On Windows, run `.\build\windows\DemoRayTracer.exe` to open the window. To see console output too, set `console: true` in `jaxon.yaml` and rebuild.

On Linux, run `./build/linux/DemoRayTracer` from an X11 session with the 32-bit ELF loader, `libdl.so.2` and `libX11.so.6` installed.

Close the window to exit.

# Notes
+ Originally based off [work by @Stefan Frenz](https://fam-frenz.de/stefan/native.html)
