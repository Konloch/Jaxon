# Jaxon - Java Without Bytecode

Build native applications & operating systems with Java source code. No JVM involved.

Browse the [community projects](community-projects/) or jump to the [screenshots](#screenshots).

## Installing / Upgrading Jaxon

Download the latest Jaxon version from [Jaxon releases](https://github.com/Konloch/Jaxon/releases) run `./jaxon install` from the download folder. To update, run `./jaxon upgrade`. Uninstall with `./jaxon uininstall`.

## Create and build a project

Type `jaxon new [project-name] [optional-dependency] [optional-dependency-2]` it will then fetch the latest versions of the named SDKs and libraries and pins them in the new project's `jaxon.yaml`.

To upgrade those versions, at any point run `jaxon outdated` and it show whats outdated & what the new versions you can pin. Type `jaxon outdated -y` to automatically pin the newest versions in `jaxon.yaml`.

### Example setup

Creating the initial project:

```sh
jaxon new New-Project windows-amd64 linux-amd64 mac-arm64 json
cd New-Project
jaxon build
```

Build configuration `jaxon.yaml`:
- This file is automatically created when you type `jaxon new` and populated with the information from that command.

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
  macos-arm64:
    version: 1.1.0
    output: build/macos-arm64/new-project

dependencies:
  json: 1.0.0
```

---

### Targets

#### Desktop

| Target package | Format | Default output |
| --- | --- | --- |
| `windows-x86` | PE | `build/windows-x86/build.exe` |
| `windows-amd64` | PE | `build/windows-amd64/build.exe` |
| `windows-arm64` | PE | `build/windows-arm64/build.exe` |
| `windows-x86` with `format: dll` | Windows DLL | `build/windows-x86/build.dll` |
| `windows-amd64` with `format: dll` | Windows DLL | `build/windows-amd64/build.dll` |
| `windows-arm64` with `format: dll` | Windows DLL | `build/windows-arm64/build.dll` |
| `linux-x86` | ELF32 | `build/linux-x86/build` |
| `linux-amd64` | ELF64, including [Steam Deck](docs/steamdeck.md) | `build/linux-amd64/build` |
| `linux-arm64` | ELF64 | `build/linux-arm64/build` |
| `linux-riscv64` | Static ELF64 | `build/linux-riscv64/build` |
| `linux-x86` with `format: so` | ELF shared object | `build/linux-x86/build.so` |
| `linux-amd64` with `format: so` | ELF shared object | `build/linux-amd64/build.so` |
| `linux-arm64` with `format: so` | ELF shared object | `build/linux-arm64/build.so` |
| `freebsd-amd64` | ELF64 | `build/freebsd-amd64/build` |
| `freebsd-arm64` | ELF64 | `build/freebsd-arm64/build` |
| `macos-amd64` | Mach-O | `build/macos-amd64/build` |
| `macos-arm64` | Mach-O | `build/macos-arm64/build` |
| `macos-amd64` with `format: dylib` | Mach-O dynamic library | `build/macos-amd64/build.dylib` |
| `macos-arm64` with `format: dylib` | Mach-O dynamic library | `build/macos-arm64/build.dylib` |

#### Mobile

| Target package | Format | Default output |
| --- | --- | --- |
| `android-arm64` | Signed NativeActivity APK | `build/android-arm64/build.apk` |
| `ios-arm64` | Unsigned iPhone IPA | `build/ios-arm64/build.ipa` |

#### Web

| Target package | Format | Default output |
| --- | --- | --- |
| `wasm32` | WebAssembly module with 32-bit addresses | `build/wasm32/build.wasm` |
| `wasm32` with `profile: wasi` | WASI Preview 1 module | `build/wasm32/build.wasm` |
| `wasm64` | WebAssembly module with 64-bit addresses (Memory64) | `build/wasm64/build.wasm` |

#### Consoles

| Target package | Format | Default output |
| --- | --- | --- |
| `gba` | Game Boy Advance ROM | `build/gba/build.gba` |
| `nds` | Nintendo DS ROM | `build/nds/build.nds` |
| `3ds` | Nintendo 3DS 3DSX | `build/3ds/build.3dsx` |
| `n64` | Nintendo 64 Z64 ROM | `build/n64/build.z64` |
| `gamecube` | Nintendo GameCube DOL | `build/gamecube/build.dol` |
| `wii` | Nintendo Wii DOL | `build/wii/build.dol` |
| `wiiu` | Nintendo Wii U RPX | `build/wiiu/build.rpx` |
| `switch` | Nintendo Switch NRO | `build/switch/build.nro` |
| `psp` | PlayStation Portable PBP | `build/psp/EBOOT.PBP` |
| `vita` | PlayStation Vita VPK | `build/vita/build.vpk` |
| `ps1` | PlayStation PS-X EXE | `build/ps1/build.exe` |
| `ps2` | PlayStation 2 ELF | `build/ps2/build.elf` |
| `ps3` | PlayStation 3 PPU ELF | `build/ps3/sample.elf` |
| `xbox` | Microsoft Xbox XBE | `build/xbox/default.xbe` |
| `xbox360` | Microsoft Xbox 360 XEX | `build/xbox360/sample.xex` |

#### Baremetal

| Target package | Format | Default output |
| --- | --- | --- |
| `baremetal-x86` | Boot image | `build/baremetal-x86/build.img` |
| `baremetal-x86` with `format: iso` | El Torito boot CD | `build/baremetal-x86/build.iso` |
| `baremetal-amd64` | Boot image | `build/baremetal-amd64/build.img` |
| `baremetal-riscv32` | QEMU virt ELF32 | `build/baremetal-riscv32/build.elf` |
| `baremetal-riscv64` | QEMU virt ELF64 | `build/baremetal-riscv64/build.elf` |

#### Embedded

| Target package | Format | Default output |
| --- | --- | --- |
| `esp32-c3` | ESP32-C3 ROM image | `build/esp32-c3/build.bin` |
| `rp2040` | Raspberry Pi Pico ARMv6-M UF2 | `build/rp2040/build.uf2` |
| `pico2` | RP2350 RISC-V UF2 | `build/pico2/build.uf2` |
| `atmega` | Intel HEX | `build/atmega/build.hex` |

#### Target notes

For an SJC x86 boot CD, set `format: iso`, point `backend` at the kernel sources, and set `bootloader` to a project-relative 2,048-byte BIOS boot image. Jaxon packages the raw kernel at `/CDBOOT/BOOT_ISO.IMG`, where the HelixOS bootloader reads it. [HelixOS manifest](community-projects/operating-system/helix-os/jaxon.yaml)

For an HTML project, set `platform: js` and `export: html` on the wasm32 target, and point `output` at the WebAssembly file. Jaxon writes index.html and the JavaScript loader beside the WebAssembly file, where the browser loads them.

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

## Licensing

Jaxon and its standard library are licensed under the MIT License.
The SJC compiler component is licensed under the GNU GPL v3.

**Compiling your software with Jaxon does not subject your software to the GPL.**

The compiler is a build-time tool. Applications compiled with Jaxon retain their own licensing terms.

---

## Links
+ [Jaxon Community Projects](https://github.com/Konloch/Jaxon/tree/master/community-projects)
+ Jaxon is a fork of SJC and is based on [work](https://fam-frenz.de/stefan/native.html) [by](https://www.fam-frenz.de/stefan/picos.html) [Stefan](https://www.fam-frenz.de/stefan/atproj.html) [Frenz](https://www.fam-frenz.de/stefan/compiler.html).
  + [SJC Home Page](https://www.fam-frenz.de/stefan/compiler.html)
  + [SJC Manual English](https://www.fam-frenz.de/stefan/man042_0182eng.pdf)
  + [SJC Manual German](https://www.fam-frenz.de/stefan/man046_0190.pdf)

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
