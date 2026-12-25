/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.frontend.sjava;

import sjc.backend.Instruction;
import sjc.compbase.*;
import sjc.output.SharedLibrary;

/**
 * @author Konloch
 * @date 12/20/2026
 */
public class LibraryDispatch
{
	public static int tag(Unit unit, Context ctx)
	{
		int id = 1;
		for (UnitList entry = ((SharedLibrary) ctx.imgOut).units; entry != null; entry = entry.next)
		{
			if (entry.unit == unit)
				return id;

			id++;
		}

		return 0;
	}

	private static int slot(Unit unit, Mthd method)
	{
		if (!(method.owner instanceof Intf))
			return method.relOff;

		for (Unit owner = unit; owner instanceof Clss; owner = owner.extsID == null ? null : owner.extsID.unitDest)
			for (IndirUnitMapList entry = ((Clss) owner).implemented; entry != null; entry = entry.next)
				if (entry.intf == method.owner && entry.map[method.relOff] != null)
					return entry.map[method.relOff].relOff;

		return 0;
	}

	private static boolean occupies(Mthd method, int offset)
	{
		if (method.relOff == offset)
			return true;

		for (Mthd.Overload item = method.extraSlots; item != null; item = item.next)
			if (occupies(item.method, offset))
				return true;

		return false;
	}

	private static Mthd implementation(Unit unit, Mthd method)
	{
		int offset = slot(unit, method);

		if (offset == 0)
			return null;

		// Match the same overrides and generic bridges as Clss.enterInheritableReferences.
		for (Unit owner = unit; owner != null; owner = owner.extsID == null ? null : owner.extsID.unitDest)
			for (Mthd target = owner.mthds; target != null; target = target.nextMthd)
				if ((target.modifier & Modifier.M_STAT) == 0 && occupies(target, offset))
					return target;

		return null;
	}

	static Mthd override(Unit unit, Mthd method, Context ctx)
	{
		if (!(unit instanceof Clss) || (unit.modifier & (Modifier.M_ABSTR | Modifier.M_STRUCT)) != 0 ||
				!method.owner.isParent(unit, ctx))
			return null;

		Mthd target = implementation(unit, method);

		return target == method ? null : target;
	}

	static void call(Mthd method, boolean arena, Context ctx)
	{
		// The first relocation slot contains an image-local type number instead of a descriptor pointer.
		Instruction done = ctx.arch.getUnlinkedInstruction();
		int restore = ctx.arch.prepareFreeReg(0, 0, 0, StdTypes.T_INT);
		int type = ctx.arch.allocReg();
		ctx.arch.genLoadVarVal(type, ctx.arch.regInst, null, -ctx.arch.relocBytes, StdTypes.T_INT);

		int id = 0;
		for (UnitList entry = ((SharedLibrary) ctx.imgOut).units; entry != null; entry = entry.next)
		{
			id++;
			Mthd target = override(entry.unit, method, ctx);

			// Arena copies are emitted separately even if the heap body was inlined.
			if (target == null || !arena && (target.modifier & Modifier.M_NDCODE) == 0)
				continue;

			Instruction next = ctx.arch.getUnlinkedInstruction();
			ctx.arch.genCondJmp(next, ctx.arch.genCompValToConstVal(type, id, StdTypes.T_INT, Ops.C_NE));
			ctx.arch.genCallConst(arena ? ((JMthd) target).arenaCopy(ctx) : target, method.parSize);
			ctx.arch.genJmp(done);
			ctx.arch.appendInstruction(next);
		}

		ctx.arch.deallocRestoreReg(type, 0, restore);

		if (!(method.owner instanceof Intf) && (method.modifier & Modifier.M_ABSTR) == 0)
			ctx.arch.genCallConst(arena ? ((JMthd) method).arenaCopy(ctx) : method, method.parSize);
		else
			ctx.arch.genNativeBoundException();

		ctx.arch.appendInstruction(done);
	}
}
