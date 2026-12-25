	.data
	.globl _start
_start:
	.long entry, 0

	.text
entry:
	bl main

	.globl exit
exit:
	li 11, 3
	sc
	b exit

	.globl write
write:
	stwu 1, -32(1)
	addi 6, 1, 16
	li 3, 0
	li 11, 403
	sc
	lwz 3, 16(1)
	addi 1, 1, 32
	blr

	.globl ps3Time
ps3Time:
	stwu 1, -32(1)
	mr 7, 3
	addi 3, 1, 8
	addi 4, 1, 16
	li 11, 145
	sc
	lwz 8, 8(1)
	lwz 9, 12(1)
	lwz 10, 20(1)
	li 11, 1000
	divwu 10, 10, 11
	stw 8, 0(7)
	stw 9, 4(7)
	stw 10, 8(7)
	addi 1, 1, 32
	blr

	.globl ps3Nanos
ps3Nanos:
	// Cell's time base runs at 79.8 MHz.
	mftb 3
	li 4, 399
	divdu 3, 3, 4
	li 4, 5000
	mulld 4, 3, 4
	srdi 3, 4, 32
	blr

	// PSL1GHT process parameters for a private PPU image with a 1 MiB stack.
	.section .sys_proc_param,"a"
	.balign 8
	.long 32, 0x13bcc5f6, 0x9000, 0x192001
	.long 1001, 0x100000, 0x100000, 0

	.section .sys_proc_prx_param,"a"
	.long 40, 0x1b434cec, 2, 0
	.long imports, imports, imports, endImports, 0x01010000, 0

	.macro library name, count
	.byte 44, 0
	.short 1, 9, \count, 0, 0
	.long 0, \name, \name\()Ids, \name\()Slots, 0, 0, 0, 0
	.endm

	.section .rodata
	.balign 4
imports:
	library cellGcmSys, 7
	library cellSysutil, 2
	library sys_io, 2
endImports:
cellGcmSys:
	.asciz "cellGcmSys"
cellSysutil:
	.asciz "cellSysutil"
sys_io:
	.asciz "sys_io"

	// Each import slot receives a PPU function descriptor from the loader.
	.macro function name, nid
	.section .rodata
	.long \nid
	.data
\name\()Slot:
	.long 0
	.text
	.globl \name
\name:
	mflr 0
	stwu 1, -128(1)
	stw 0, 124(1)
	stw 2, 120(1)
	lis 12, \name\()Slot@ha
	lwz 12, \name\()Slot@l(12)
	lwz 0, 0(12)
	lwz 2, 4(12)
	mtctr 0
	bctrl
	lwz 2, 120(1)
	lwz 0, 124(1)
	mtlr 0
	addi 1, 1, 128
	blr
	.endm

	.section .rodata
	.balign 4
cellGcmSysIds:
	.data
cellGcmSysSlots:
	function gcmInitBody, 0x15bae46b
	function gcmSetDisplayBuffer, 0xa53d12ae
	function gcmGetControlRegister, 0xa547adde
	function gcmGetFlipStatus, 0x72a577ce
	function gcmResetFlipStatus, 0xb2e761d4
	function gcmSetFlip, 0xdc09357e
	function gcmGetConfiguration, 0xe315a0b2

	.section .rodata
cellSysutilIds:
	.data
cellSysutilSlots:
	function videoConfigure, 0x0bae8772
	function videoGetConfiguration, 0x15b0b0cd

	.section .rodata
sys_ioIds:
	.data
sys_ioSlots:
	function ioPadInit, 0x1cf98800
	function ioPadGetData, 0x8b72cda1
