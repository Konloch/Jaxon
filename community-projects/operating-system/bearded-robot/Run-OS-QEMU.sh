#!/bin/bash
if [[ $# -gt 1 || ${1:-baremetal-x86} != baremetal-x86 ]]; then
	echo 'Usage: bash Run-OS-QEMU.sh [baremetal-x86]' >&2
	exit 1
fi

exec qemu-system-x86_64 -serial stdio -boot a -fda "build/baremetal-x86/BeardedRobot.img"
