package sjc.frontend.sjava;

import sjc.backend.Instruction;
import sjc.compbase.*;

/**
 * @author Konloch
 * @date 12/20/2026
 */
class LibraryMixed
{
	private AccVar var;
	private LibraryMixed next;
	boolean dynamic;

	static LibraryMixed source(Expr value, Context ctx)
	{
		LibraryFactory summary = LibraryFactory.summary(value, ctx);

		if (summary == null)
			return null;

		LibraryMixed source = new LibraryMixed();
		source.dynamic = summary.external;

		ExCall call = (ExCall) value;
		FilledParam arg = call.par;
		for (Param param = call.dest.param; param != null; param = param.nextParam)
		{
			if (arg == null)
				return null;

			if (summary.returns(param))
				source.add(stable(arg.expr, ctx));

			arg = arg.nextParam;
		}

		return arg == null && (source.dynamic || source.var != null) ? source : null;
	}

	private static AccVar stable(Expr value, Context ctx)
	{
		if (!(value instanceof ExVar) || ((ExVar) value).outerLevel != 0)
			return null;

		AccVar var = value.getDestVar();

		if (var == null || var.captured || var.captureInvalid || var.finalWrites != 0 || var.relOff == AccVar.INV_RELOFF ||
				var.type.getRegType(ctx) != StdTypes.T_PTR || (var.modifier & Modifier.M_VOLAT) != 0)
			return null;

		if (var.location == AccVar.L_LOCAL && var instanceof Vrbl && ((Vrbl) var).init != null && !((Vrbl) var).addressTaken)
			return var;

		if (var.location == AccVar.L_PARAM && var instanceof Param && !((Param) var).addressTaken && !((Param) var).varargs)
			return var;

		return null;
	}

	private void add(AccVar origin)
	{
		if (origin == null)
		{
			dynamic = true;
			return;
		}

		if (var == null)
		{
			var = origin;
			return;
		}

		for (LibraryMixed item = this; item != null; item = item.next)
			if (item.var == origin)
				return;

		LibraryMixed item = new LibraryMixed();
		item.var = origin;
		item.next = next;
		next = item;
	}

	// A factory can return any of the original pointers without transferring ownership.
	static void drop(int reg, LibraryMixed source, Context ctx)
	{
		drop(reg, source, null, 0, ctx);
	}

	static void drop(int reg, LibraryMixed source, Vrbl target, int offset, Context ctx)
	{
		Instruction done = ctx.arch.getUnlinkedInstruction();
		for (LibraryMixed item = source; item != null; item = item.next)
		{
			int saved = ctx.arch.prepareFreeReg(reg, 0, 0, StdTypes.T_PTR);
			int original = ctx.arch.allocReg();
			ctx.arch.genLoadVarVal(original, ctx.arch.regBase, null, item.var.relOff, StdTypes.T_PTR);
			int condition = ctx.arch.genComp(reg, original, StdTypes.T_PTR, Ops.C_EQ);
			ctx.arch.deallocRestoreReg(original, 0, saved);
			ctx.arch.genCondJmp(done, condition);
		}

		if (target != null)
			LibraryTransferOutput.release(reg, target, offset, ctx);
		else
		{
			ctx.arch.genPush(reg, StdTypes.T_PTR);
			LibraryLifetime.drop(ctx);
		}

		ctx.arch.appendInstruction(done);
	}
}
