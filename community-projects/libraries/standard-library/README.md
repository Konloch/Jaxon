# Standard library

Jaxon desktop applications compile against the shared Java runtime in `src/shared/src` and the platform code in `src/windows`, `src/linux`, or `src/macos`.

`jaxon new MyApp windows-amd64` copies `src/shared/starter/app/Main.java` into the new project. To build an application that uses the library, run `jaxon build` in the application directory.

The Linux SDK supports `linux-x86` and `linux-amd64`. Both use `src/linux/src`. For AMD64, files under `src/linux/arch/amd64/src` replace matching files in the common directory. The ELF64 executable calls Linux directly and runs without a 32-bit compatibility layer.

For [AWT and GameCanvas](../../../docs/windowing.md) on Linux, use `linux-x86` and list `libX11.so.6` under `native`. Jaxon bundles the shared window classes from `src/window/src` and the X11 backend from `src/window/linux`. To check rendering and input on Linux with Xvfb and xdotool installed, run `jaxon build linux-x86` followed by `sh linux.sh` in [tests/window](../../../tests/window).

String expressions support `+` and `+=` with floating-point values. For example, `String text = "Speed: ";` followed by `text += 2.5f + " m/s";` produces `"Speed: 2.5 m/s"`.

# Notes
+ Originally based off [work by @Stefan Frenz](https://fam-frenz.de/stefan/native.html)
