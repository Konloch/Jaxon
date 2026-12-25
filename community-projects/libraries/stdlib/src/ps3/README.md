# PlayStation 3

Run `jaxon toolchain set devkitpro E:\emu-devkit\devkitPro` if devkitPro is not already configured. The devkitPPC linker must support the `elf64ppc` emulation. Add this entry under `targets` in a project manifest.

```yaml
  ps3:
    version: 1.1.4
    output: build/ps3/App.elf
```

Run `jaxon build ps3`. RPCS3 can open the resulting ELF with PS3 firmware installed. The build does not create a signed package.

PS3 and Xbox 360 use Jaxon's PowerPC backend with 64-bit registers and 32-bit references. The linker resolves the EABI objects first and writes the PS3 ELF64 executable with its PPU entry descriptor and system imports.

The core runtime owns the clock, pad, 64 MiB allocation arena and two 1280×720 display buffers. It scales a software window to the display on presentation. The D-pad sends arrow keys, Cross sends Space, Circle sends Escape and Select closes the window. Jaxon3D supplies the RSX mesh renderer.

Run `jaxon build ps3` in `tests/console-stdlib` to build the green-screen checks. After changing the runtime, regenerate the embedded sources with `node tests/web-platform/bundle.mjs` from the Jaxon root.
