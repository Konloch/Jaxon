# Hello World - Operating System Demo
This is a slimmed down operating system demo

# How To Build

Run `jaxon build` to build both boot images.

| Build one target | Boot image |
| --- | --- |
| `jaxon build baremetal-x86` | `build/baremetal-x86/HelloWorld.img` |
| `jaxon build baremetal-amd64` | `build/baremetal-amd64/HelloWorld.img` |

# How To Run

With QEMU installed, run `.\Run-OS-QEMU.bat` on Windows or `bash Run-OS-QEMU.sh` on Linux or macOS to boot the 32-bit image. Pass `baremetal-amd64` to the launcher to boot the 64-bit image.

# Notes
+ Originally based off [work by @lenidh](https://github.com/lenidh/bearded-robot/commit/6ed24139cb43b89373ac98dd4f4b46ba6972cd5f)

# Screenshots

Both images print `Hello World!!!` in color as soon as the kernel starts.

![The Hello World kernel printing its greeting in color at boot](../../../.github/screenshots/hello-world.png)
