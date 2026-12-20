# ATmega
SJC example for the ATmega32. The firmware and AVR compiler regression test inherit classes from `java.lang` and `rte` and use the local AVR runtime.

# How To Build

Run `jaxon build` in this directory to write `build/atmega/ATmega.hex`. The [manifest](jaxon.yaml) selects classes from `stdlib` 0.1.0 and uses local boot files. The first build downloads the library from GitHub. Later builds can use the cached copy offline.

# Notes
+ Originally based off [work by @lenidh](https://github.com/lenidh/bearded-robot/commit/6ed24139cb43b89373ac98dd4f4b46ba6972cd5f)
+ https://fam-frenz.de/stefan/atproj.html
+ https://fam-frenz.de/stefan/atdemo.html
+ https://www.mikrocontroller.net/articles/SJC
