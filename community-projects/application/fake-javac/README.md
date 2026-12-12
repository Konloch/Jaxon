# Fake-Javac

Prints `javac 1.8.0_331` so IntelliJ IDEA can recognize the Jaxon-Blank-JDK.

## Build and run

Run `jaxon build` in this directory to build all three targets.

| Build one target | Output |
| --- | --- |
| `jaxon build windows-x86` | `build/windows/build.exe` |
| `jaxon build windows-x86-gui` | `build/windows/app.exe` |
| `jaxon build linux-x86` | `build/linux/build` |

Run `.\build\windows\build.exe` on Windows or `./build/linux/build` on Linux to see the console output. The Windows GUI target runs without opening a console.
