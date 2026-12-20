# HelixOS
This is an operating system demo

# How To Build

Run `jaxon build` - it writes a bootable CD image to `build/baremetal-x86/HelixOS.iso`.

HelixOS supports 32-bit x86.

# How To Run

With `qemu-system-x86_64` on your PATH, run `.\Run-OS-QEMU.bat` on Windows or `bash Run-OS-QEMU.sh` on Linux or macOS. QEMU writes the kernel's debug output to `build/serial.log`.

# Notes
+ Parent repository [@sprunq/HelixOS](https://github.com/sprunq/HelixOS)

# Screenshots

Open the Editor, System Info and Flow Field from the desktop to watch memory usage while the particles move.

![HelixOS desktop with the Editor, System Info and Flow Field windows open](../../../.github/screenshots/helix-os.png)
