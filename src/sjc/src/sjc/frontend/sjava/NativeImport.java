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
import sjc.output.SharedLibrary;
import sjc.output.Win64;
import sjc.output.WinDLL;

/**
 * @author Konloch
 * @date 12/17/2026
 */
class NativeImport
{
	private final JMthd method;
	private final Context ctx;
	private final int file, line, col;
	private final boolean windows;
	Vrbl address;

	NativeImport(JMthd method, Context ctx)
	{
		this.method = method;
		this.ctx = ctx;
		file = method.fileID;
		line = method.line;
		col = method.col;
		windows = ctx.imgOut instanceof Win64 || ctx.imgOut instanceof WinDLL;
	}

	String bind(String module, String symbol)
	{
		if ((method.modifier & Modifier.M_SYNC) != 0 || (method.marker & (Marks.K_EXPORT | Marks.K_INTR | Marks.K_NTCB | Marks.K_FINL)) != 0)
			return "Invalid modifiers for @Import";

		if (!(ctx.arch instanceof sjc.backend.x86.IA32 || ctx.arch instanceof sjc.backend.x86.AMD64 || ctx.arch instanceof sjc.backend.arm.ARM64))
			return "Native imports require an x86, AMD64 or ARM64 target";

		if (method.retType.baseType != StdTypes.T_VOID && !supported(method.retType))
			return "Unsupported native @Import result";

		for (Param p = method.param; p != null; p = p.nextParam)
			if (!supported(p.type) || p.varargs)
				return "Unsupported native @Import parameter";

		if (ctx.imgOut instanceof SharedLibrary)
		{
			method.importModule = module;
			method.importSymbol = symbol;
			return null;
		}

		// The private native method and its address share a name, as required by SJC.
		String name = "<import" + line + "_" + col + ">";
		int flags = Modifier.M_PRIV | Modifier.M_STAT;
		address = new Vrbl(name, flags | Modifier.MF_ISWRITTEN, file, line, col);
		address.type = new TypeRef(file, line, col);
		address.type.baseType = ctx.arch.relocBytes == 8 ? StdTypes.T_LONG : StdTypes.T_INT;

		JMthd target = new JMthd(name, flags | Modifier.M_NAT, file, line, col);
		target.retType = method.retType.copy();
		method.nextMthd = target;
		method.modifier &= ~Modifier.M_NAT;

		method.block = new StBlock(null, null, file, line, col);
		method.stmtCnt = 3;
		method.block.stmts = lookup(ctx.importLibrary(file, module), symbol);
		method.block.stmts.nextStmt = invoke(target);
		return null;
	}

	private boolean supported(TypeRef type)
	{
		if (type.arrDim != 0 || type.baseType < StdTypes.T_BYTE || type.baseType > StdTypes.T_BOOL)
			return false;

		if (type.baseType == StdTypes.T_FLT || type.baseType == StdTypes.T_DBL)
			return (windows || ctx.imgOut instanceof SharedLibrary) && ctx.arch instanceof sjc.backend.x86.AMD64;

		return true;
	}

	private StIf lookup(String module, String symbol)
	{
		ExVal zero = new ExVal(file, line, col);
		zero.baseType = address.type.baseType;

		ExBin compare = new ExBin(Ops.S_CMP << 16 | Ops.C_EQ, 8, file, line, col);
		compare.le = new ExVar(address.name, file, line, col);
		compare.ri = zero;

		ExCall resolve = new ExCall(file, line, col);
		resolve.id = "resolve";
		resolve.par = new FilledParam(new ExStr(module, file, line, col), file, line, col);
		resolve.par.nextParam = new FilledParam(new ExStr(symbol, file, line, col), file, line, col);

		ExDeRef pack = new ExDeRef(file, line, col);
		pack.le = new ExVar("java", file, line, col);
		pack.ri = new ExVar("lang", file, line, col);

		ExDeRef library = new ExDeRef(file, line, col);
		library.le = pack;
		library.ri = new ExVar("NativeLibrary", file, line, col);

		ExDeRef call = new ExDeRef(file, line, col);
		call.le = library;
		call.ri = resolve;

		ExBin assign = new ExBin(Ops.S_ASN << 16, 1, file, line, col);
		assign.le = new ExVar(address.name, file, line, col);
		assign.ri = call;

		if (ctx.arch.relocBytes == 4)
		{
			ExEnc cast = new ExEnc(file, line, col);
			cast.convertTo = address.type.copy();
			cast.ex = call;
			assign.ri = cast;
		}

		StExpr store = new StExpr(file, line, col);
		store.ex = assign;

		StIf check = new StIf(file, line, col);
		check.cond = compare;
		check.trStmt = store;
		return check;
	}

	private Stmt invoke(JMthd target)
	{
		ExCall call = new ExCall(file, line, col);
		call.id = target.name;

		Param last = null;
		FilledParam tail = null;
		for (Param p = method.param; p != null; p = p.nextParam)
		{
			Param copy = new Param(file, line, col);
			copy.name = p.name;
			copy.type = p.type.copy();
			copy.modifier = Modifier.MF_ISWRITTEN;
			FilledParam arg = new FilledParam(new ExVar(p.name, file, line, col), file, line, col);

			if (last == null)
			{
				target.param = copy;
				call.par = arg;
			}
			else
			{
				last.nextParam = copy;
				tail.nextParam = arg;
			}

			last = copy;
			tail = arg;
		}

		if (method.retType.baseType == StdTypes.T_VOID)
		{
			StExpr statement = new StExpr(file, line, col);
			statement.ex = call;
			return statement;
		}

		StReturn ret = new StReturn(method.block, file, line, col);
		ret.retVal = call;
		return ret;
	}
}
