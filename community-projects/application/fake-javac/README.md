# Fake-Javac

Prints `javac 1.8.0_331` so IntelliJ IDEA can recognize the Jaxon-Blank-JDK.

## Build and run

Run `jaxon build` in this directory to build both targets.

| Build one target | Output |
| --- | --- |
| `jaxon build windows-x86` | `build/windows/FakeJavac.exe` |
| `jaxon build linux-x86` | `build/linux/FakeJavac` |

Run `.\build\windows\FakeJavac.exe` on Windows or `./build/linux/FakeJavac` on Linux to see the console output.
