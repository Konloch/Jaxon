#!/bin/bash
qemu-system-x86_64 -serial stdio -boot a -fda build/baremetal-x86/Winux.img
