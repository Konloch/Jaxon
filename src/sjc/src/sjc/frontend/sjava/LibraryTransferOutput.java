package sjc.frontend.sjava;

import sjc.backend.Instruction;
import sjc.compbase.*;

/**
 * @author Konloch
 * @date 12/20/2026
 */
class LibraryTransferOutput
{
	static void clear(int offset, Context ctx)
	{
		ctx.arch.genStoreVarConstVal(ctx.arch.regBase, null, offset, 0, StdTypes.T_PTR);
	}

	// The target can hold a borrowed pointer. Only the hidden slot owns a frame allocation.
	static void release(int reg, Vrbl target, int offset, Context ctx)
	{
		Instruction drop = ctx.arch.getUnlinkedInstruction();
		int saved = ctx.arch.prepareFreeReg(reg, 0, 0, StdTypes.T_PTR);
		int current = ctx.arch.allocReg();
		ctx.arch.genLoadVarVal(current, ctx.arch.regBase, null, target.relOff, StdTypes.T_PTR);
		ctx.arch.genCondJmp(drop, ctx.arch.genComp(reg, current, StdTypes.T_PTR, Ops.C_NE));

		// The assignment survived. Keep this allocation and release the previous one instead.
		ctx.arch.genLoadVarVal(current, ctx.arch.regBase, null, offset, StdTypes.T_PTR);
		ctx.arch.genStoreVarVal(ctx.arch.regBase, null, offset, reg, StdTypes.T_PTR);
		ctx.arch.genDup(reg, current, StdTypes.T_PTR);

		ctx.arch.appendInstruction(drop);
		ctx.arch.deallocRestoreReg(current, 0, saved);
		ctx.arch.genPush(reg, StdTypes.T_PTR);
		LibraryLifetime.drop(ctx);
	}
}
