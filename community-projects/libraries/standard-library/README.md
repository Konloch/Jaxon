# Standard library

Jaxon desktop applications compile against the shared Java runtime in `src/shared/src` and the platform code in `src/windows`, `src/linux`, or `src/macos`.

`jaxon new MyApp windows-amd64` copies `src/shared/starter/app/Main.java` into the new project. To build an application that uses the library, run `jaxon build` in the application directory.

The Linux SDK supports `linux-x86` and `linux-amd64`. Both use `src/linux/src`. For AMD64, files under `src/linux/arch/amd64/src` replace matching files in the common directory. The ELF64 executable calls Linux directly and runs without a 32-bit compatibility layer.

String expressions support `+` and `+=` with floating-point values. For example, `String text = "Speed: ";` followed by `text += 2.5f + " m/s";` produces `"Speed: 2.5 m/s"`.

# Notes
+ Originally based off [work by @Stefan Frenz](https://fam-frenz.de/stefan/native.html)
