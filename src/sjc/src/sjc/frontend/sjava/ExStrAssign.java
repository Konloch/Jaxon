package sjc.frontend.sjava;

import sjc.compbase.*;

class ExStrAssign extends Expr
{
	private final Expr target, concat;
	private int address;

	protected ExStrAssign(Expr left, Expr right, Token pos, Context ctx)
	{
		super(pos.fileID, pos.line, pos.col);

		getTypeOf(left);

		while (left instanceof ExEnc && ((ExEnc) left).convertTo == null)
			left = ((ExEnc) left).ex;

		target = left;
		concat = ExStrConcat.create(null, new SavedString(left), right, pos, ctx);
	}

	@Override
	public boolean resolve(Unit unitContext, Mthd mthdContext, int resolveFlags, TypeRef preferredType, Context ctx)
	{
		int match = target.compareType(ctx.stringType, true, ctx);
		if (target.arrDim != 0 || !target.isObjType() || (match != C_EQ && match != C_TT))
		{
			printPos(ctx, "cannot assign concatenated String to ");
			target.printType(ctx.out);
			return false;
		}

		if (!concat.resolve(unitContext, mthdContext, resolveFlags, null, ctx))
			return false;

		((JMthd) mthdContext).needsConcatSlot = true;
		return true;
	}

	@Override
	public void genOutputPrepareAssignTo(int destReg, int newValueReg, Expr newValue, Context ctx)
	{
		address = destReg;
		target.genOutputPrepareAssignTo(destReg, newValueReg, this, ctx);
	}

	@Override
	public void genOutputVal(int reg, Context ctx)
	{
		int restore = ctx.arch.prepareFreeReg(address, reg, 0, StdTypes.T_PTR);
		int old = ctx.arch.allocReg();

		if (target.isAddrOnStack())
			target.genOutputVal(old, ctx);
		else
			ctx.arch.genLoadVarVal(old, address, null, 0, StdTypes.T_PTR);

		ctx.arch.genStoreVarVal(ctx.arch.regBase, null, -ctx.arch.getLocalSize(), old, StdTypes.T_PTR);
		ctx.arch.deallocRestoreReg(old, 0, restore);

		concat.genOutputVal(reg, ctx);
	}

	// The first append consumes this snapshot before evaluating the right operand.
	private static class SavedString extends Expr
	{
		private SavedString(Expr target)
		{
			super(target.fileID, target.line, target.col);

			// The saved pointer came straight from the field. Select append using its erased type.
			AccVar field = target.getDestVar();
			getTypeOf(field != null && field.type.param != null ? Generics.erase(field.type) : target);
		}

		@Override
		public boolean resolve(Unit unitContext, Mthd mthdContext, int resolveFlags, TypeRef preferredType, Context ctx)
		{
			return true;
		}

		@Override
		public void genOutputVal(int reg, Context ctx)
		{
			ctx.arch.genLoadVarVal(reg, ctx.arch.regBase, null, -ctx.arch.getLocalSize(), StdTypes.T_PTR);
		}
	}
}
