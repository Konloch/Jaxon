# Self-Made-OS
This is a slimmed down operating system demo

# How To Build

Run `jaxon build` - the `baremetal-x86` target writes the boot image to `build/baremetal-x86/SelfMadeOS.img`.

The allocator and page table code store addresses in 32-bit integers, so this kernel builds for x86 only.

# How To Run

With QEMU installed, run `.\Run-OS-QEMU.bat` on Windows or `bash Run-OS-QEMU.sh` on Linux or macOS to launch the image.

# Notes
+ Parent repository [@niklasstich/selfmade-os](https://github.com/niklasstich/selfmade-os)

# Screenshots

Run `lsexec` to list programs, `memmap` to see the BIOS memory map and `lspci` to list PCI devices.

![Self-Made-OS shell listing commands, the BIOS memory map and PCI devices](../../../.github/screenshots/self-made-os.png)

Run `rogue` to explore the dungeon. The green `@` marks your position.

![The ASCII dungeon in Rogue on Self-Made-OS](../../../.github/screenshots/self-made-os-rogue.png)
