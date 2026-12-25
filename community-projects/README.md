# Jaxon Community Projects

\---

This is a mono repo containing Jaxon / SJC projects that have been contributed by several members of the Jaxon community.

To get started with Jaxon - run `jaxon new MyApp windows-amd64` to create an application or `jaxon new MyOS baremetal-x86` to create an OS project.

The directories below contain community examples. [Package catalog](package.list)

\---

## Applications

Run `jaxon build` in any application directory with Jaxon built from this checkout.

* [AWTGallery](application/awt-component-gallery/) - Exercise AWT controls, lists, progress and dialogs in a single window.

\---

## Libraries

* [Standard Library](libraries/stdlib/) - Full Java runtime and platform sources for desktop and console projects.
* [Micro Standard Library](libraries/stdlib-micro/) - Lightweight runtime for embedded firmware.
* [JSON](libraries/json/) - JSON parser.
* [YAML](libraries/yaml/) - YAML parser.

\---

## Operating-Systems


* [Hello World](operating-system/hello-world/) - Write directly to VGA memory.
* [PicOS](operating-system/picos/) - Explore interrupts, paging and a task scheduler.
* [Bearded Robot](operating-system/bearded-robot/) - Open the text editor with F1.
* [HelixOS](operating-system/helix-os/) - Boot a graphical desktop from an ISO.
* [Self-Made-OS](operating-system/self-made-os/) - Run `lsexec` to list programs.
* [Winux](operating-system/winux/) - Type `help` to list commands.
* [Kon-OS](operating-system/kon-os/) - Build and run Java programs inside the OS.

\---

## Consoles

These projects use the full `stdlib`.

* [Game Boy Advance](consoles/gba/)
* [Nintendo DS](consoles/nds/)
* [Nintendo 3DS](consoles/3ds/)
* [Switch](consoles/switch/)
* [Nintendo 64](consoles/n64/)
* [GameCube and Wii](consoles/gamecube/)
* [Wii U](consoles/wiiu/)
* [PlayStation](consoles/ps1/)
* [PlayStation 2](consoles/ps2/)
* [PlayStation 3](consoles/ps3/)
* [PSP](consoles/psp/)
* [Vita](consoles/vita/)
* [Xbox](consoles/xbox/)
* [Xbox 360](consoles/xbox360/)

\---

## Embedded

These firmware projects use `stdlib-micro` with local board support.

* [ATmega](embedded/atmega/) - Run `jaxon build` to generate Intel HEX firmware for the ATmega32.
* [Raspberry Pi Pico](embedded/rp2040/) - Build an RP2040 UF2 that blinks the onboard LED on GP25.
* [RISC-V](embedded/riscv/) - Build for Pico 2, ESP32-C3 and bare-metal RV32 or RV64.

\---

## Links

* [Jaxon](https://konloch.com/jaxon)
* [SJC Home Page](https://www.fam-frenz.de/stefan/compiler.html)
* [SJC Manual English](https://www.fam-frenz.de/stefan/man042_0182eng.pdf)
* [SJC Manual German](https://www.fam-frenz.de/stefan/man046_0190.pdf)

