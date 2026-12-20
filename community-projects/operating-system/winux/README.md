# Winux
This is a slimmed down operating system demo

# How To Build

Run `jaxon build` - the `baremetal-x86` target builds the 32-bit boot image at `build/baremetal-x86/Winux.img`. Winux uses 32-bit pointers and interrupt gates.

# How To Run

With QEMU installed, run `.\Run-OS-QEMU.bat` on Windows or `bash Run-OS-QEMU.sh` on Linux or macOS.

# Notes
+ Parent repository [@jassler/Winux](https://github.com/jassler/Winux)

# Screenshots

Run `help` to list commands, then `mem` to see which regions of memory are free or reserved.

![Winux shell showing the help command and physical memory map](../../../.github/screenshots/winux.png)
