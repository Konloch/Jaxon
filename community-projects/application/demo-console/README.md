# Console
Prints Hello World to the console

# How To Build

Run `jaxon build` in this directory to build all three targets.

| Target | Build command | Output |
| --- | --- | --- |
| Windows console | `jaxon build windows-x86` | `build/windows/build.exe` |
| Windows GUI | `jaxon build windows-x86-gui` | `build/windows/app.exe` |
| Linux | `jaxon build linux-x86` | `build/linux/build` |

# How To Run

Run `.\build\windows\build.exe` on Windows or `./build/linux/build` on Linux to see the console output.

# Notes
+ Originally based off [work by @Stefan Frenz](https://fam-frenz.de/stefan/native.html)
