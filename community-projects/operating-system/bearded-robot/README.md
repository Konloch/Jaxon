# Bearded Robot
A proof of concept Operating-System written in Java.

# How To Build

Run `jaxon build` - the `baremetal-x86` target writes the boot image to `build/baremetal-x86/build.img`.

The garbage collector and interrupt code store addresses in 32-bit integers, so this kernel builds for x86 only.

# How To Run

With QEMU installed, run `.\Run-OS-QEMU.bat` on Windows or `bash Run-OS-QEMU.sh` on Linux or macOS to launch the image.

If the screen stays blank, build with the runtime symbols the task menu needs and boot the resulting image directly.

```sh
jaxon build os-32 -g -u rte src/shared/src src/operating-system/src
qemu-system-x86_64 -boot a -drive file=build/operating-system/build.img,if=floppy,format=raw
```

# Notes
+ Parent repository [@lenidh/bearded-robot](https://github.com/lenidh/bearded-robot)

# Screenshots

Press `F4` at the task menu to play Tetris. Use the arrow keys to move and rotate the pieces.

![Tetris running on Bearded Robot](../../../.github/screenshots/bearded-robot.png)
