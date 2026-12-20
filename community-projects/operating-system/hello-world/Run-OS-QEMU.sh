#!/bin/bash
target=${1:-baremetal-x86}
if [[ $# -gt 1 || ( $target != baremetal-x86 && $target != baremetal-amd64 ) ]]; then
	echo 'Usage: bash Run-OS-QEMU.sh [baremetal-x86|baremetal-amd64]' >&2
	exit 1
fi

exec qemu-system-x86_64 -serial stdio -boot a -fda "build/$target/HelloWorld.img"
