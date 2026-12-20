# PicOS
PicOS [inherits classes from `java.lang` and `rte`](jaxon.yaml) with local overrides and its own boot files. The first build downloads the library from GitHub. Later builds can use the cached copy offline.

# How To Build

Run `jaxon build` to build both boot images.

| Build one target | Boot image |
| --- | --- |
| `jaxon build baremetal-x86` | `build/baremetal-x86/PicOS.img` |
| `jaxon build baremetal-amd64` | `build/baremetal-amd64/PicOS.img` |

# How To Run

With QEMU installed, run `.\Run-OS-QEMU.bat` on Windows or `bash Run-OS-QEMU.sh` on Linux or macOS to boot the 32-bit image. Pass `baremetal-amd64` to the launcher to boot the 64-bit image.

# Notes
+ Parent repository [Stefan Frenz's Repo](https://fam-frenz.de/stefan/picos.html)

# Screenshots

On the 32-bit image, press `F6` to start the ray tracer. The scene can take a few minutes to render in QEMU.

![PicOS ray tracer rendering reflective spheres](../../../.github/screenshots/picos-raytracer.png)

Press `F7` to draw the Mandelbrot set or `F9` to return to text mode.

![PicOS rendering the Mandelbrot set](../../../.github/screenshots/picos-mandelbrot.png)
