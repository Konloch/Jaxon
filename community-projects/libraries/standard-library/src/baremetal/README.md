# Bare-metal PC SDK

Run `jaxon new Hello baremetal-x86 baremetal-amd64` in a checkout using this SDK. Run `jaxon build` inside `Hello` to create two BIOS floppy images from the same Java sources. The [Hello World manifest](../../../../operating-system/hello-world/jaxon.yaml) shows how to name the images.

The SDK depends on the full shared Java library. Jaxon selects the bare-metal implementation when a source path exists in both trees. [Boot](src/kernel/Boot.java) runs static initialization, calls the manifest's `main` class with an empty argument array and halts on return. An application that needs interrupts must install its handlers before enabling them.

## Services and limits

- [SystemBackend](src/java/platform/SystemBackend.java) supplies the default console, clock and environment. A kernel can register its own providers through `java.platform.Platform`. [PicOS](../../../../operating-system/picos/) supplies its own console.
- The default console uses 80 by 25 VGA text memory and a US PS/2 keyboard. Unsupported display characters appear as question marks. Standard error uses red text.
- The clock expects the QEMU PC timer at port `0x608` and a UTC CMOS clock. The environment reports `baremetal` and either `x86` or `amd64`. User defaults are unavailable.
- [DynamicRuntime](src/rte/DynamicRuntime.java) uses identity-mapped memory from 8 MiB up to 20 MiB by default. It allocates sequentially and halts on exhaustion. Reuse buffers in long-running code. A resident kernel can reserve its own range before the first allocation.
- Storage, networking and process creation require additional providers. The BIOS boot device is not a mounted filesystem.

Run `python -B tests/baremetal/check.py` from the repository root with `qemu-system-x86_64` on PATH or pass its executable path as the first argument. The checks read VGA memory and send keyboard events directly through QEMU.
