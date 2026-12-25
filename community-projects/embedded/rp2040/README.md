# Raspberry Pi Pico

This example blinks the onboard LED on GP25 of the original RP2040 Pico. The Pico W uses a different LED connection. The Pico 2 uses the separate [pico2 target](../riscv/README.md).

## Build and flash

Run `jaxon build rp2040` in this directory to produce `build/rp2040/Blink.uf2`. To create your own project, run these commands from the Jaxon repository root.

```sh
jaxon new Blink rp2040
cd Blink
jaxon build
```

The generated project writes `build/rp2040/build.uf2`. To create it elsewhere, set `JAXON_REGISTRY` to the absolute path of Jaxon's `community-projects/package.list` before running `jaxon new`. Jaxon copies the board code, arithmetic routines and fault handlers into the project. The project loads [stdlib-micro](../../libraries/stdlib-micro/README.md) through `package.list`.

1. Back up anything you need from the board. Flashing replaces the installed firmware.
2. Hold BOOTSEL while connecting the Pico with a USB data cable. Release it when the `RPI-RP2` volume appears.
3. Copy the UF2 to that volume. It disconnects automatically and the LED should turn on and off once per second.

Change `Board.delay(500)` in [Kernel.java](starter/kernel/Kernel.java) to adjust the time in milliseconds between transitions. [Board.java](arch/rp2040/src/kernel/Board.java) selects the 12 MHz crystal, sets the timer tick to one microsecond and drives GP25 through SIO.

## Runtime and limits

The experimental `thumb` backend emits ARMv6-M instructions. Jaxon writes the boot stage, checksum and UF2 directly. The boot stage uses the RP2040 ROM to enable flash reads and copies up to 192 KiB of code and data into SRAM. The next 64 KiB holds the heap and a 256-byte interrupt vector area. The stack grows down from the boot stage at `0x20041F00`.

Java `long` and `double` occupy two words. [Numbers.java](src/rte/Numbers.java) implements software floating point, numeric conversions and the more expensive long operations. Avoid these operations in time-critical handlers. The runtime has no garbage collector, interface dispatch or Java exception handling.

## Interrupts

Core 0 starts with interrupts masked. Core 1 stays in ROM. To use alarm 0, add a static handler to `Kernel` and register it after `Board.setup()`. The [timer test](../../../tests/rp2040/Kernel.java) shows the full example.

```java
@Interrupt
public static void alarm()
{
	MAGIC.wMem32(0x40054034, 1);
	Board.toggle();
	MAGIC.wMem32(0x40054010, MAGIC.rMem32(0x40054028) + 10000);
}
```

```java
int descriptor = MAGIC.cast2Ref(MAGIC.clssDesc("Kernel"));
Board.interrupt(0, MAGIC.rMem32(descriptor + MAGIC.mthdOff("Kernel", "alarm")));
MAGIC.wMem32(0x40054038, 1);
MAGIC.wMem32(0x40054010, MAGIC.rMem32(0x40054028) + 10000);
```

`Board.interrupt` installs an external IRQ from 0 through 25, clears its pending bit and enables interrupts. Pass the method descriptor of a unique `@Interrupt` static void method with no arguments. Acknowledge the peripheral in the handler and avoid allocation because the heap is shared with foreground code. `Board.disableInterrupt(irq)` masks the IRQ at the NVIC.

## Test

With Python and Unicorn 2 installed, run `python -B tests/rp2040/check.py` from the repository root. It creates and builds a fresh project, checks the UF2 records and boot checksum, and executes the Thumb code with simulated ROM calls, registers and timer rollover. Additional builds exercise arrays, signed arithmetic, floating point, IRQ registration and handler register preservation.
