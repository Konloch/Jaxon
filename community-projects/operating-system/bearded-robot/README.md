# Bearded Robot
A proof of concept Operating-System written in Java.

# How To Build

Run `jaxon build` - the `baremetal-x86` target writes the boot image to `build/baremetal-x86/BeardedRobot.img`.

The garbage collector and interrupt code store addresses in 32-bit integers, so this kernel builds for x86 only.

# How To Run

With QEMU installed, run `.\Run-OS-QEMU.bat` on Windows or `bash Run-OS-QEMU.sh` on Linux or macOS to launch the image.

The task menu requires runtime symbols. The included `jaxon.yaml` enables them.

# Notes
+ Parent repository [@lenidh/bearded-robot](https://github.com/lenidh/bearded-robot)

# Screenshots

Press `F4` at the task menu to play Tetris. Use the arrow keys to move and rotate the pieces.

![Tetris running on Bearded Robot](../../../.github/screenshots/bearded-robot.png)
