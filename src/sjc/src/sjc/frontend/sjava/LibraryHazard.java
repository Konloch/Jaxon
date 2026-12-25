package sjc.frontend.sjava;

import sjc.compbase.*;
import sjc.output.SharedLibrary;

/**
 * @author Konloch
 * @date 12/20/2026
 */
class LibraryHazard
{
	static void capture(Vrbl var, int offset, Context ctx)
	{
		Mthd method = ((SharedLibrary) ctx.imgOut).arrayHelper("hazard");
		int restore = ctx.arch.ensureFreeRegs(0, 0, 0, 0);
		int saved = ctx.arch.prepareFreeReg(0, 0, 0, StdTypes.T_PTR);
		int reg = ctx.arch.allocReg();

		// The runtime publishes the protected pointer before returning the local value.
		var.init.genOutputAddr(reg, ctx);
		ctx.arch.genPush(reg, StdTypes.T_PTR);
		ctx.arch.genLoadVarAddr(reg, ctx.arch.regBase, null, offset);
		ctx.arch.genPush(reg, StdTypes.T_PTR);
		ctx.arch.genCallConst(method, method.parSize);
		ctx.arch.genMoveFromPrimary(reg, StdTypes.T_PTR);
		ctx.arch.genStoreVarVal(ctx.arch.regBase, null, var.relOff, reg, StdTypes.T_PTR);
		ctx.arch.deallocRestoreReg(reg, 0, saved);
		ctx.arch.deallocRestoreReg(0, 0, restore);
	}

	static void release(int offset, Context ctx)
	{
		Mthd method = ((SharedLibrary) ctx.imgOut).arrayHelper("endHazard");
		int restore = ctx.arch.ensureFreeRegs(0, 0, 0, 0);
		int saved = ctx.arch.prepareFreeReg(0, 0, 0, StdTypes.T_PTR);
		int reg = ctx.arch.allocReg();
		ctx.arch.genLoadVarAddr(reg, ctx.arch.regBase, null, offset);
		ctx.arch.genPush(reg, StdTypes.T_PTR);
		ctx.arch.genCallConst(method, method.parSize);
		ctx.arch.deallocRestoreReg(reg, 0, saved);
		ctx.arch.deallocRestoreReg(0, 0, restore);
	}
}
