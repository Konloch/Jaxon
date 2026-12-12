# Jaxon - Java Without The JVM

Build native applications & operating systems with Java source code. Browse the [community projects](community-projects/) or jump to the [screenshots](#screenshots).

## Installing / Upgrading Jaxon

Download the latest Jaxon version from [Jaxon releases](https://github.com/Konloch/Jaxon/releases) run `./jaxon install` from the download folder. To update, run `./jaxon upgrade`.

## Create and build a project

`jaxon new` accepts a project name in printable ASCII. It fetches the latest versions of the named SDKs and libraries and pins them in the new project's `jaxon.yaml`.

```sh
jaxon new New-Project windows-amd64 linux-amd64 mac-amd64 mac-arm64 json
cd New-Project
jaxon build
```

`jaxon new` keeps the project name as typed and uses it in lowercase for each target's `output` filename. The command above produces the following `jaxon.yaml`.

```yaml
name: New-Project
main: app.Main
version: 1.0.0
symbols: false

sources:
  - src

targets:
  windows-amd64:
    version: 1.1.0
    output: build/windows-amd64/new-project.exe
  linux-amd64:
    version: 1.1.0
    output: build/linux-amd64/new-project
  macos-amd64:
    version: 1.1.0
    output: build/macos-amd64/new-project
  macos-arm64:
    version: 1.1.0
    output: build/macos-arm64/new-project

dependencies:
  json: 1.0.0
```

### Target settings

In classic `<platform>-<architecture>` fashion - each entry pins its own platform SDK version.

`jaxon build` uses the `output` path in each target. If you omit `output`, it uses the default path below.

| Target keys | Format | Default output |
| --- | --- | --- |
| `windows-x86`, `windows-amd64`, `windows-x86-gui`, `windows-amd64-gui` | PE | `build/<target>/build.exe` |
| `linux-x86` | ELF32 | `build/linux-x86/build` |
| `linux-amd64` | ELF64 | `build/linux-amd64/build` |
| `macos-amd64`, `macos-arm64` | Mach-O | `build/<target>/build` |
| `baremetal-x86`, `baremetal-amd64` | Boot image | `build/<target>/build.img` |
| `baremetal-x86` with `format: iso` | El Torito boot CD | `build/baremetal-x86/build.iso` |
| `atmega` | Intel HEX | `build/atmega/build.hex` |

For an SJC x86 boot CD, set `format: iso`, point `backend` at the kernel sources, and set `bootloader` to a project-relative 2,048-byte BIOS boot image. Jaxon packages the raw kernel at `/CDBOOT/BOOT_ISO.IMG`, where the HelixOS bootloader reads it. [HelixOS manifest](community-projects/operating-system/helix-os/jaxon.yaml)

### Add a source library

At any point you can easily add new dependencies to your `jaxon.yaml` by simply typing `jaxon add [name]`.

The reverse also works with `jaxon remove [name]`.

---

### All Commands

```
Jaxon 1.1.0
Usage: jaxon <command> [arguments]

Project Management
  new <name> [targets and libraries]  Create a project from its parent folder
  add <lib>                           Add or refresh a library in jaxon.yaml
  remove <lib>                        Remove a direct dependency from jaxon.yaml
  build [target]                      Build all configured targets or one named target
  build <profile> <sources...>        Build explicit source paths
  sjc <options and sources>           Run the compiler directly
  Targets: windows-x86, windows-amd64, linux-x86, linux-amd64, macos-arm64, macos-amd64, baremetal-x86, baremetal-amd64, atmega
  Example: jaxon new MyApp windows-amd64 mac-arm64 mac-amd64 json

Jaxon Management
  install                             Install Jaxon, its PATH entry and IntelliJ SDK
    system-path                       Add Jaxon to PATH
    jdk                               Install the IntelliJ SDK
    api <token>                       Save a GitHub API token

  uninstall                           Remove Jaxon, PATH entry, SDK and saved token
    system-path                       Remove Jaxon's PATH entry
    jdk                               Remove the IntelliJ SDK
    api                               Remove the saved token

  upgrade                             Replace the Jaxon executable on PATH with this copy
  version | -version | --version      Print the Jaxon version
  help | --help                       Print this help
```

---

## Java Differences

+ SJC compiles a subset of Java directly to native machine code
    + Windows Executables (PE32 & PE32+)
        + Win32 Console Application (IA32)
        + Win32 GUI Application (IA32)
        + Win64 Console Application (AMD64)
        + Win64 GUI Application (AMD64)
    + Linux Executables (ELF)
        + Native 32-bit binaries (IA32)
        + Native 64-bit binaries (AMD64)
        + Dynamic linking with native shared libraries
    + macOS Executables (Mach-O)
        + Native 64-bit Intel binaries (AMD64)
        + Native Apple Silicon binaries (ARM64)
    + Bootloaders & Custom Operating Systems
        + Native 32-bit bootable images (IA32)
        + Native 64-bit bootable images (AMD64)
        + Bootable ISO images (IA32)
        + Custom bootloader support (IA32)
    + Embedded Systems
        + ARM7 native code generation
        + Atmel ATmega AVR microcontrollers (Intel HEX output)

---

## Special Classes
+ Kernel: The main class for each platform.
+ MAGIC: Code-generating access to the hardware.
    + For example access to the RAM using MAGIC.rMem8(addr) or MAGIC.wMem32(addr, value).
+ STRUCT: Parent class for custom classes that allow access to structured RAM areas without objects.
+ FLASH: Keep instances in flash (ie: do not copy to RAM).
+ @SJC: Instructions for the compiler to perform special treatment of the current method or the subsequent code.
    + For example marking the current method as an interrupt handler using @SJC.Interrupt or marking static final arrays as immutable and thus to be kept in flash using @SJC.Flash.

---

## Jaxon Community Projects
+ Jaxon packages are hosted in the [Community Projects](https://github.com/Konloch/Jaxon/tree/master/community-projects) area of the repo.

---

## Links
+ [Jaxon Community Projects](https://github.com/Konloch/Jaxon/tree/master/community-projects)
+ [SJC Home Page](https://www.fam-frenz.de/stefan/compiler.html)
+ [SJC Manual English](https://www.fam-frenz.de/stefan/man042_0182eng.pdf)
+ [SJC Manual German](https://www.fam-frenz.de/stefan/man046_0190.pdf)

---

# Credits

+ Originally based on [work](https://fam-frenz.de/stefan/native.html) [by](https://www.fam-frenz.de/stefan/picos.html) [Stefan](https://www.fam-frenz.de/stefan/atproj.html) [Frenz](https://www.fam-frenz.de/stefan/compiler.html).

---

# Screenshots
These screenshots are not my work, but rather projects made with SJC to highlight what can be made with the compiler.

### HelixOS

[![HelixOS](.github/screenshots/helix-os.png)](https://github.com/Konloch/Jaxon/blob/master/community-projects/operating-system/helix-os/)

### Winux

[![Winux](.github/screenshots/winux.png)](https://github.com/Konloch/Jaxon/blob/master/community-projects/operating-system/winux/)

### PicOS

[![PicOS Ray Tracer](.github/screenshots/picos-raytracer.png)](https://github.com/Konloch/Jaxon/blob/master/community-projects/operating-system/picos/)

[![PicOS Mandelbrot](.github/screenshots/picos-mandelbrot.png)](https://github.com/Konloch/Jaxon/blob/master/community-projects/operating-system/picos/)

### Bearded Robot

[![Bearded Robot](.github/screenshots/bearded-robot.png)](https://github.com/Konloch/Jaxon/blob/master/community-projects/operating-system/bearded-robot/)

### Self-Made-OS

[![Self-Made-OS](.github/screenshots/self-made-os.png)](https://github.com/Konloch/Jaxon/blob/master/community-projects/operating-system/self-made-os/)

[![Self-Made-OS Rogue](.github/screenshots/self-made-os-rogue.png)](https://github.com/Konloch/Jaxon/blob/master/community-projects/operating-system/self-made-os/)

### Hello World

[![Hello World](.github/screenshots/hello-world.png)](https://github.com/Konloch/Jaxon/blob/master/community-projects/operating-system/hello-world/)
