# Jaxon Community Projects

---

This is a mono repo containing Jaxon / SJC projects that have been contributed by several members of the Jaxon community.

To get started with Jaxon - run `jaxon new MyApp windows-amd64` to create an application or `jaxon new MyOS baremetal-x86` to create an OS project.

The directories below contain community examples. [Package catalog](package.list)

---

## Applications

Run `jaxon build` in any application directory with Jaxon built from this checkout.

+ [Console Template](application/demo-console/) - Cross-platform template for printing to console. *(Compiles to Win32 Executable & Linux)*
    + Uses the platform and shared runtime versions pinned by its manifest.
+ [Widget Gallery](application/demo-gui/) - Exercise AWT controls, lists, progress and dialogs in a single window.
+ [Graphical Template](application/demo-graphical/) - Open a blue window with the same AWT code on Windows and Linux.
+ [Graphical Ray Tracer](application/demo-graphical-ray-tracer/) - Renders a ray-traced scene on Windows or Linux with X11.
+ [Barebones Demo](application/demo-barebones/) - A cross-platform barebones version of hello world. *(Compiles to Win32 Executable & Linux)*
    + This contains a very minified runtime which requires the developer to implement the expected features.
+ [Fake Javac](application/fake-javac/) - A tiny program that pretends to be javac 1.8.
    + Used in the Jaxon Blank SDK.

---

## Games

+ [Frame Game](games/frame-game/) - Change a mountain scene with custom controls drawn on a Canvas.
+ [Breakout](games/breakout/) - Play the GameCanvas version or use it as a cross-platform rendering benchmark.
+ [AWT Breakout](games/breakout-awt/) - Compare full-frame AWT drawing with the GameCanvas version.

## Libraries

+ [Standard Library](libraries/standard-library/) - Shared Java runtime and platform sources compiled into desktop applications.
+ [JSON](libraries/json/) - JSON parser.
+ [YAML](libraries/yaml/) - YAML parser.

---

## Operating-Systems

Run `jaxon build` in an OS directory to build all supported targets. The six custom OS runtimes and ATmega [share selected classes](../docs/java-operating-system.md#try-a-custom-runtime) from the original standard library. The first build needs GitHub access. Later builds can use the cached sources offline.

+ [Hello World](operating-system/hello-world/) - Write directly to VGA memory.
+ [PicOS](operating-system/picos/) - Explore interrupts, paging and a task scheduler.
+ [Bearded Robot](operating-system/bearded-robot/) - Open the text editor with F1.
+ [HelixOS](operating-system/helix-os/) - Boot a graphical desktop from an ISO.
+ [Self-Made-OS](operating-system/self-made-os/) - Run `lsexec` to list programs.
+ [Winux](operating-system/winux/) - Type `help` to list commands.
+ [Kon-OS](operating-system/kon-os/) - Build and run Java programs inside the OS.

---

## Embedded

+ [ATmega](embedded/atmega/) - Run `jaxon build` to generate Intel HEX firmware for the ATmega32.

---

## Links
+ [Jaxon](https://konloch.com/jaxon)
+ [SJC Home Page](https://www.fam-frenz.de/stefan/compiler.html)
+ [SJC Manual English](https://www.fam-frenz.de/stefan/man042_0182eng.pdf)
+ [SJC Manual German](https://www.fam-frenz.de/stefan/man046_0190.pdf)
