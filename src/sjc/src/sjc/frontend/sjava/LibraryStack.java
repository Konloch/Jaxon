/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.frontend.sjava;

import sjc.compbase.*;
import sjc.frontend.ExVal;

/**
 * @author Konloch
 * @date 12/20/2026
 */
class LibraryStack
{
	// Both x86 backends clear each stack word with a push. Limit code growth and frame size.
	static final int LIMIT = 512;

	private static void reserveObject(JMthd method, StVrbl declaration, Context ctx)
	{
		Vrbl var = declaration.varList;

		if (!LibraryLifetime.local(declaration) || !LibraryLifetime.localObject(var, var.init, ctx))
			return;

		ExNew allocation = (ExNew) var.init;
		Unit owner = allocation.dest.owner;

		if (owner.instRelocTableEntries != ctx.langRoot.instRelocTableEntries || owner.instScalarTableSize > LIMIT || !allocation.canStackObject(ctx))
			return;

		// Keep the type tag below the object address and reserve a distinct address even for an empty class.
		int scalars = owner.instScalarTableSize < 8 ? 8 : owner.instScalarTableSize;
		int slots = owner.instRelocTableEntries == 0 ? 1 : owner.instRelocTableEntries;
		int offset = (method.varSize + scalars + 7) & -8;
		int size = (offset + slots * ctx.arch.relocBytes + 7) & -8;

		if (size > LIMIT || !LibraryLifetime.safe(declaration.nextStmt, var, ctx))
			return;

		method.varSize = size;
		allocation.stackOffset = -offset;
	}

	static void reserve(JMthd method, Context ctx)
	{
		int refs = 0;

		if (ctx.desktopStack)
		{
			if (ctx.dynaMem || ctx.embedded || ctx.leanRTE || ctx.rteSArray.outputLocation == null ||
					ctx.rteSArray.instRelocTableEntries != 2 || ctx.rteSArrayExt != -2 * ctx.arch.relocBytes)
				return;

			refs = ctx.rteSArray.instRelocTableEntries * ctx.arch.relocBytes;
		}

		// Only an outer declaration executes once per invocation. Loop allocations need fresh storage.
		for (Stmt stmt = method.block.stmts; stmt != null && method.varSize < LIMIT; stmt = stmt.nextStmt)
		{
			if (!(stmt instanceof StVrbl))
				continue;

			StVrbl declaration = (StVrbl) stmt;

			if (!LibraryLifetime.candidate(declaration))
			{
				if (!ctx.desktopStack)
					reserveObject(method, declaration, ctx);

				continue;
			}

			Vrbl var = declaration.varList;
			ExNew array = (ExNew) var.init;

			if (array.par == null || !(array.par.expr instanceof ExVal) || array.par.expr.calcConstantType(ctx) != StdTypes.T_INT)
				continue;

			int length = array.par.expr.getConstIntValue(ctx);
			int width = TypeRef.getMinSize(array.obj.baseType);

			if (width == 0 || length < 0 || length > LIMIT / width)
				continue;

			int offset = (method.varSize + ctx.rteSArray.instScalarTableSize + length * width + 7) & -8;
			int size = offset + refs;

			if (size > LIMIT || !LibraryLifetime.safe(stmt.nextStmt, var, ctx))
				continue;

			method.varSize = size;
			array.stackOffset = -offset;
		}
	}
}
