/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.frontend.sjava;

import sjc.compbase.*;

/**
 * @author Konloch
 * @since 12/12/2026
 */
class ExFieldWrite extends Expr
{
	private final Expr target;
	private final AccVar field;
	private final Reified.Check check;

	private ExFieldWrite(Expr target, AccVar field, Reified.Check check)
	{
		super(target.fileID, target.line, target.col);

		this.target = target;
		this.field = field;
		this.check = check;
		getTypeOf(field.type);
	}

	static Expr checked(Expr left, Expr value, Expr assignment, Context ctx)
	{
		if (assignment == null && value.isNullType())
			return null;

		while (left instanceof ExEnc && ((ExEnc) left).convertTo == null)
			left = ((ExEnc) left).ex;

		AccVar field = left.getDestVar();

		if (field == null || field.location != AccVar.L_INSTREL || field.type.param == null && field.type.args == null)
			return assignment;

		// Even a typed reference can have come through an unchecked raw assignment.
		Reified.Check check = ctx.reified.check(field.type, field.owner);

		if (check == null)
			return assignment;

		return new ExFieldWrite(assignment == null ? left : assignment, field, check);
	}

	@Override
	public boolean resolve(Unit unitContext, Mthd mthdContext, int resolveFlags, TypeRef preferredType, Context ctx)
	{
		return true;
	}

	@Override
	public AccVar getDestVar()
	{
		return field;
	}

	@Override
	public void genOutputVal(int reg, Context ctx)
	{
		target.genOutputVal(reg, ctx);
	}

	@Override
	public void genOutputPrepareAssignTo(int destReg, int newValueReg, Expr newValue, Context ctx)
	{
		target.genOutputPrepareAssignTo(destReg, newValueReg, newValue, ctx);

		// The field address identifies the receiver even if the right side changed the original reference.
		int restore = ctx.arch.prepareFreeReg(destReg, newValueReg, 0, StdTypes.T_PTR);
		int receiver = ctx.arch.allocReg();
		ctx.arch.genLoadVarAddr(receiver, destReg, null, -field.relOff);
		check.genGuard(newValueReg, receiver, ctx);
		ctx.arch.deallocRestoreReg(receiver, 0, restore);
	}
}
