# Graphical
Displays a window on Linux and Windows

# How To Build

Run `jaxon build` in this directory to build all three targets.

| Target | Build command | Output |
| --- | --- | --- |
| Windows x86 console | `jaxon build windows-x86` | `build/windows/build.exe` |
| Windows x86 GUI | `jaxon build windows-x86-gui` | `build/windows/app.exe` |
| Linux x86 | `jaxon build linux-x86` | `build/linux/build` |

# How To Run

On Windows, run `.\build\windows\app.exe` to open the window or `.\build\windows\build.exe` to see console output as well.

On Linux, run `./build/linux/build` from an X11 session with the 32-bit ELF loader, `libdl.so.2` and `libX11.so.6` installed.

# Notes
+ Originally based off [work by @Stefan Frenz](https://fam-frenz.de/stefan/native.html)
