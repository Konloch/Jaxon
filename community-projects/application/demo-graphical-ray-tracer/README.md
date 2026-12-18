# Graphical
Displays a window on Linux and Windows

# How To Build

Run `jaxon build` in this directory to build both targets.

| Target | Build command | Output |
| --- | --- | --- |
| Windows x86 GUI | `jaxon build windows-x86` | `build/windows/app.exe` |
| Linux x86 | `jaxon build linux-x86` | `build/linux/build` |

# How To Run

On Windows, run `.\build\windows\app.exe` to open the window. To see console output too, set `console: true` in `jaxon.yaml` and rebuild.

On Linux, run `./build/linux/build` from an X11 session with the 32-bit ELF loader, `libdl.so.2` and `libX11.so.6` installed.

# Notes
+ Originally based off [work by @Stefan Frenz](https://fam-frenz.de/stefan/native.html)
