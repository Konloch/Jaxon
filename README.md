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

| Target package | Format | Default output |
| --- | --- | --- |
| `windows-x86` | PE | `build/<target>/build.exe` |
| `windows-amd64` | PE | `build/<target>/build.exe` |
| `linux-x86` | ELF32 | `build/linux-x86/build` |
| `linux-amd64` | ELF64 | `build/linux-amd64/build` |
| `macos-amd64` | Mach-O | `build/<target>/build` |
| `macos-arm64` | Mach-O | `build/<target>/build` |
| `baremetal-x86` | Boot image | `build/<target>/build.img` |
| `baremetal-x86` with `format: iso` | El Torito boot CD | `build/baremetal-x86/build.iso` |
| `baremetal-amd64` | Boot image | `build/<target>/build.img` |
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
