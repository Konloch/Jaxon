// Move devkitPPC's two stack arguments to the low halves of XAM's 64-bit slots.
	.text
	.globl __wrap_VdSwap
__wrap_VdSwap:
	lwz 11,8(1)
	lwz 12,12(1)
	stwu 1,-112(1)
	mflr 0
	stw 0,100(1)
	stw 11,84(1)
	stw 12,92(1)
	bl __real_VdSwap
	lwz 0,100(1)
	mtlr 0
	addi 1,1,112
	blr
