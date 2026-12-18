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
+ [Frame Demo](application/demo-frame/) - Draw an animated sunset and handle keyboard and mouse input on Windows x86 and in a browser using the same [Java windowing API](../docs/windowing.md).
+ [Graphical Template](application/demo-graphical/) - Cross-platform template for windowed graphical applications. *(Compiles to Win32 Executable & Linux)*
    + This contains a proof of concept for shared windowing between Linux and Windows.
    + The runtime is outdated and is planned to be updated with a windowing API.
+ [Graphical Ray Tracer](application/demo-graphical-ray-tracer/) - Renders a ray-traced scene on Windows or Linux with X11.
+ [Barebones Demo](application/demo-barebones/) - A cross-platform barebones version of hello world. *(Compiles to Win32 Executable & Linux)*
    + This contains a very minified runtime which requires the developer to implement the expected features.
+ [Fake Javac](application/fake-javac/) - A tiny program that pretends to be javac 1.8.
    + Used in the Jaxon Blank SDK.

---

## Libraries

+ [Standard Library](libraries/standard-library/) - Shared Java runtime and platform sources compiled into desktop applications.
+ [JSON](libraries/json/) - JSON parser.
+ [YAML](libraries/yaml/) - YAML parser.

---

## Operating-Systems

Run `jaxon build` in an OS directory to build all supported targets. Hello World and PicOS build both 32-bit and 64-bit boot images by default. Each project includes QEMU launch scripts.

+ [Operating System Template](operating-system/picos/) - An operating system written in Java
+ [Operating System Hello World Template](operating-system/hello-world/) - A slimmed down operating system that says hello world
+ [PicOS](operating-system/picos/) - The original OS written with SJC
+ [Bearded Robot](operating-system/bearded-robot/) - An operating system written in Java
	+ *Currently has a bug on boot, this is planned to be fixed*
+ [Self-Made-OS](operating-system/self-made-os/) - An operating system written in Java
+ [Winux](operating-system/winux/) - An operating system written in Java
+ [Helix-OS](operating-system/helix-os/) - An operating system written in Java

---

## Embedded
+ [ATmega](embedded/atmega/) - A demo controlling an ATmega board
    + From the example directory, run `jaxon build` to generate `build/atmega/build.hex`.

---

## Links
+ [Jaxon](https://konloch.com/jaxon)
+ [SJC Home Page](https://www.fam-frenz.de/stefan/compiler.html)
+ [SJC Manual English](https://www.fam-frenz.de/stefan/man042_0182eng.pdf)
+ [SJC Manual German](https://www.fam-frenz.de/stefan/man046_0190.pdf)
