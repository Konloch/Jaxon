# RISC-V firmware

Run `jaxon build` in this directory to build all four images from [Kernel.java](starter/kernel/Kernel.java). Each prints `Hello from Jaxon!` followed by CRLF. The [stdlib-micro](../../libraries/stdlib-micro/README.md) package supplies the object model and allocator. Board definitions and the RISC-V fault handler live in this project.

Run `jaxon new MyBoard esp32-c3` from the Jaxon repository root to copy the board files into a new project. To create it elsewhere, set `JAXON_REGISTRY` to the absolute path of Jaxon's `community-projects/package.list` first. Enter `MyBoard` and run `jaxon add pico2` to share the same Java sources across both boards. Generated projects use the filename `build` in place of `Hello`.

## ESP32-C3

Run `jaxon build esp32-c3` to create `build/esp32-c3/Hello.bin`. This standalone image uses flash offset zero and replaces any existing bootloader there. Back up the board before flashing. The header selects DIO, 40 MHz and 4 MiB flash.

The ROM loads the image into SRAM. [Board.java](arch/esp32-c3/src/kernel/Board.java) writes to UART0 using the ROM's serial settings. Connect a UART0 serial monitor before reset. The program spins after returning from `main`.

## Raspberry Pi Pico 2

Run `jaxon build pico2` to create `build/pico2/Hello.uf2`. The image selects the RP2350 RISC-V core and copies the Java image from flash into SRAM. Hold BOOTSEL while connecting the board and copy the UF2 to the boot volume to replace the existing firmware. [Board.java](arch/pico2/src/kernel/Board.java) sends output on GP0 (UART0 TX) at 115200 baud, 8N1. Use a 3.3 V UART adapter with a common ground.

## QEMU virt

Run either command after building. The kernel runs in machine mode and requests shutdown when `main` returns.

```sh
qemu-system-riscv32 -machine virt -bios none -nographic -kernel build/baremetal-riscv32/Hello.elf
qemu-system-riscv64 -machine virt -bios none -nographic -kernel build/baremetal-riscv64/Hello.elf
```

## Memory

The allocator reserves 16 KiB on ESP32-C3, 96 KiB on Pico 2 and 1 MiB on QEMU virt. It never reclaims objects. Allocation failures and invalid casts print `!` and issue a breakpoint. Keep long-running loops free of allocations.

## Linux and compiler limits

Run `jaxon new MyApp linux-riscv64` to create a separate Linux project. It produces a static ELF executable using Linux system calls. Dynamic library loading remains unsupported. Integer division by zero triggers a breakpoint.

## Floating point

Jaxon supplies software `float` and `double` arithmetic on all five RISC-V targets. The runtime uses integer instructions for addition, subtraction, multiplication, division, remainder, comparisons and conversions. It handles subnormals, NaNs, infinities and signed zero. Integer-only firmware leaves the arithmetic helpers out of the image.

## Native callbacks

Mark a static Java method with `@NativeCallback` to give it a native entry point. Declare a single-method `@Callback` interface to call a native function pointer from Java. The signature must match the native function. Firmware uses the integer calling convention, including for floating-point values. Linux uses LP64D, so callbacks with floating-point arguments or results require the corresponding hardware extensions.

```java
@Callback
public interface Scale
{
	float apply(float value);
}

@NativeCallback
private static float scale(float value)
{
	return value * 2.0f;
}
```

Given a valid native code address, use `Scale function = (Scale) MAGIC.cast2Obj(address);` and call `function.apply(value)`. The [callback tests](../../../tests/riscv/callbacks/common/app/CallbackChecks.java) show how to obtain a Java entry address, including the ESP32-C3 instruction alias. Keep exceptions inside the callback. Linux also supports synchronous `NativeCallback.dispatch`, which records exceptions for the Java caller. Interrupt handlers use a different convention and remain unsupported.

## Execution tests

With Jaxon, Python and Unicorn 2 installed, run `python tests/riscv/run.py` at the repository root to compile and execute the floating-point and callback tests on all five targets. The tests simulate board peripherals and Linux system calls.

To compare the integer arithmetic helpers against JVM results for edge cases and 50,000 seeded random input pairs, run the following commands with a JDK.

```sh
javac -d build/riscv-test src/jaxon/runtime/riscv/rte/SoftFloat.java tests/riscv/soft/SoftFloatTest.java
java -cp build/riscv-test SoftFloatTest
```

To check the starter images individually, build this project and run `jaxon build` in `tests/riscv`, then run these commands at the repository root.

```sh
python tests/riscv/verify.py esp32-c3 community-projects/embedded/riscv/build/esp32-c3/Hello.bin
python tests/riscv/verify.py pico2 community-projects/embedded/riscv/build/pico2/Hello.uf2
python tests/riscv/verify.py baremetal-riscv32 community-projects/embedded/riscv/build/baremetal-riscv32/Hello.elf
python tests/riscv/verify.py baremetal-riscv64 community-projects/embedded/riscv/build/baremetal-riscv64/Hello.elf
python tests/riscv/verify.py linux-riscv64 tests/riscv/build/linux-riscv64/build
```
