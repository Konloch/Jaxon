# Barebones

Prints `Hello world` using the Jaxon 1.1.4 SDK. Both targets compile the same `src/app/Main.java`.

## Build and run

Run `jaxon build` in this directory to build both targets.

| Build one target | Output |
| --- | --- |
| `jaxon build windows-x86` | `build/windows/build.exe` |
| `jaxon build linux-x86` | `build/linux/build` |

Run `.\build\windows\build.exe` on Windows or `./build/linux/build` on Linux to see the console output.

## Credits

Originally based on [work by Stefan Frenz](https://fam-frenz.de/stefan/native.html).
