/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.frontend.sjava;

import java.util.ArrayList;
import sjc.compbase.*;
import sjc.frontend.ExVal;
import sjc.frontend.binimp.BImExpr;

/**
 * Evaluate the parsed initializer before ordinary method resolution rewrites the tree.
 *
 * @author Konloch
 * @date 12/17/2026
 */
class CompileTime extends StdTypes
{
	private final Clss owner;
	private final Context ctx;
	private final ArrayList<Vrbl> fields = new ArrayList<>();
	private Local locals;
	private int steps, elements, depth, characters;
	private Token position;

	private static class Local
	{
		Local next;
		String name;
		TypeRef type;
		Expr value;
	}

	private static class Resource extends BImExpr
	{
		final byte[] bytes;

		Resource(byte[] data, Vrbl field)
		{
			super(data, field.fileID);
			bytes = data;
			line = field.line;
			col = field.col;
		}
	}

	private static class Table extends ExArrayInit
	{
		final Expr[] values;
		boolean finished;

		Table(Token at, TypeRef type, int length)
		{
			super(at.fileID, at.line, at.col);
			forcedType = type;
			values = new Expr[length];
		}

		void finish()
		{
			if (finished)
				throw new IllegalArgumentException("return a new array for each field");

			finished = true;

			for (int i = values.length - 1; i >= 0; i--)
			{
				FilledParam item = new FilledParam(values[i], fileID, line, col);
				item.nextParam = par;
				par = item;
			}
		}
	}

	CompileTime(Clss owner, Context ctx)
	{
		this.owner = owner;
		this.ctx = ctx;
	}

	boolean add(Vrbl field, String path)
	{
		if (field.nextVrbl != null)
			return error(field, "declare one compile-time field at a time");

		if (path == null)
		{
			if (field.init == null)
				return error(field, "@CompileTime requires an initializer");

			fields.add(field);
			return true;
		}

		if (field.init != null || field.type.arrDim != 1 || field.type.baseType != T_BYTE)
			return error(field, "@Embed requires a static byte[] without an initializer");

		byte[] data = ctx.osio.readFile(path);
		if (data == null)
			return error(field, "cannot read @Embed resource " + path);

		field.init = new Resource(data, field);
		return true;
	}

	private boolean error(Token at, String message)
	{
		at.printPos(ctx, message);
		ctx.out.println();
		return false;
	}

	boolean evaluate()
	{
		for (int i = 0; i < fields.size(); i++)
		{
			Vrbl field = fields.get(i);
			steps = 1000000;
			elements = 65536;
			characters = 1048576;
			position = field;

			try
			{
				Expr value = expression(field.init);

				if (value instanceof Resource)
					throw new IllegalArgumentException("use @Embed to declare a resource");

				if (value instanceof Table)
					((Table) value).finish();

				field.init = fieldValue(field, value);
			}
			catch (IllegalArgumentException e)
			{
				return error(position, "@CompileTime " + field.name + ": " + e.getMessage());
			}
		}

		return true;
	}

	private Expr fieldValue(Vrbl field, Expr value)
	{
		if (value instanceof ExVal && field.type.arrDim == 0 && field.type.baseType > 0 &&
				value.baseType != field.type.baseType && ExEnc.canAssignPrimitive(value, field.type, ctx))
			return convert(value, field.type);

		return value;
	}

	private void step(Token at)
	{
		position = at;

		if (--steps < 0)
			throw new IllegalArgumentException("evaluation step limit exceeded");
	}

	private Local local(String name)
	{
		for (Local current = locals; current != null; current = current.next)
			if (current.name.equals(name))
				return current;

		return null;
	}

	private void declare(AccVar var, Expr value)
	{
		if (var instanceof Param && value instanceof ExVal && value.baseType != var.type.baseType &&
				value.getBaseTypeConvertionType(var.type, false) == null)
			throw new IllegalArgumentException("incompatible helper argument " + var.name);

		Local entry = new Local();
		entry.name = var.name;
		entry.type = var.type;
		entry.value = value == null ? null : convert(value, var.type);
		entry.next = locals;
		locals = entry;
	}

	private JMthd helper(ExCall call, boolean required)
	{
		JMthd method = null;
		for (Mthd candidate = owner.mthds; candidate != null; candidate = candidate.nextMthd)
		{
			if (!candidate.name.equals(call.id) || !(candidate instanceof JMthd) || (candidate.modifier & Modifier.M_STAT) == 0)
				continue;

			Param parameter = candidate.param;
			FilledParam argument = call.par;
			while (parameter != null && argument != null)
			{
				parameter = parameter.nextParam;
				argument = argument.nextParam;
			}

			if (parameter != null || argument != null)
				continue;

			if (method != null)
			{
				if (!required)
					return null;

				throw new IllegalArgumentException("ambiguous helper " + call.id);
			}

			method = (JMthd) candidate;
		}

		return method;
	}

	private Expr call(ExCall call)
	{
		JMthd method = helper(call, true);

		if (method == null || method.block == null || method.retType == null || method.retType.baseType == T_VOID)
			throw new IllegalArgumentException("expected a static helper returning a value in this class: " + call.id);

		if (++depth > 32)
			throw new IllegalArgumentException("helper call depth exceeded");

		ArrayList<Expr> arguments = new ArrayList<>();
		for (FilledParam argument = call.par; argument != null; argument = argument.nextParam)
			arguments.add(expression(argument.expr));

		Local saved = locals;
		locals = null;

		int index = 0;
		for (Param parameter = method.param; parameter != null; parameter = parameter.nextParam)
			declare(parameter, arguments.get(index++));

		Expr result = statement(method.block);
		locals = saved;
		depth--;

		if (result == null)
			throw new IllegalArgumentException("missing return in " + call.id);

		return convert(result, method.retType);
	}

	private Expr statements(Stmt first)
	{
		for (Stmt current = first; current != null; current = current.nextStmt)
		{
			Expr result = statement(current);
			if (result != null)
				return result;
		}

		return null;
	}

	private Expr statement(Stmt stmt)
	{
		if (stmt == null)
			return null;

		step(stmt);

		if (stmt instanceof StReturn && ((StReturn) stmt).retVal != null)
			return expression(((StReturn) stmt).retVal);

		if (stmt instanceof StBlock)
		{
			Local saved = locals;
			Expr result = statements(((StBlock) stmt).stmts);
			locals = saved;
			return result;
		}

		if (stmt instanceof StVrbl)
		{
			for (Vrbl var = ((StVrbl) stmt).varList; var != null; var = var.nextVrbl)
				declare(var, var.init == null ? null : expression(var.init));
		}
		else if (stmt instanceof StExpr)
			expression(((StExpr) stmt).ex);
		else if (stmt instanceof StIf)
		{
			StIf branch = (StIf) stmt;
			return statement(condition(branch.cond) ? branch.trStmt : branch.faStmt);
		}
		else if (stmt instanceof StFor)
		{
			StFor loop = (StFor) stmt;
			Local saved = locals;
			statements(loop.init);

			while (loop.cond == null || condition(loop.cond))
			{
				step(loop);
				Expr result = statement(loop.loStmt);
				if (result != null)
					return result;

				statements(loop.lupd);
			}

			locals = saved;
		}
		else if (stmt instanceof StWhile)
		{
			StWhile loop = (StWhile) stmt;
			boolean first = loop.inclusiveWhile;
			while (first || condition(loop.cond))
			{
				first = false;
				Expr result = statement(loop.loStmt);
				if (result != null)
					return result;
			}
		}
		else if (!(stmt instanceof StEmpty))
			throw new IllegalArgumentException("unsupported statement in helper");

		return null;
	}

	private Expr expression(Expr expr)
	{
		step(expr);

		if (expr instanceof ExVal)
			return constant(expr);

		if (expr instanceof ExStr)
			return new ExStr(((ExStr) expr).value, expr.fileID, expr.line, expr.col);

		if (expr instanceof ExVar)
		{
			String name = ((ExVar) expr).id;
			Local var = local(name);

			if (var != null && var.value != null)
				return var.value;

			if (var == null)
				for (Vrbl field = owner.vars; field != null; field = field.nextVrbl)
				{
					if (!field.name.equals(name) || (field.modifier & Modifier.M_STAT) == 0)
						continue;

					if (field.init instanceof Resource || field.init instanceof Table)
						return field.init;

					if (((field.modifier & Modifier.M_FIN) != 0 || fields.contains(field)) && (field.init instanceof ExVal || field.init instanceof ExStr))
						return fieldValue(field, expression(field.init));
				}

			throw new IllegalArgumentException("expected a local or constant field: " + name);
		}

		if (expr instanceof ExCall)
			return call((ExCall) expr);

		if (expr instanceof ExDeRef)
			return member((ExDeRef) expr);

		if (expr instanceof ExNew)
			return table((ExNew) expr);

		if (expr instanceof ExDeArray)
		{
			ExDeArray access = (ExDeArray) expr;
			Expr array = expression(access.le);
			int index = index(array, access.ind);

			if (array instanceof Resource)
				return number(access, T_BYTE, ((Resource) array).bytes[index]);

			return ((Table) array).values[index];
		}

		if (expr instanceof ExEnc)
		{
			ExEnc cast = (ExEnc) expr;
			Expr value = expression(cast.ex);
			return cast.convertTo == null ? value : convert(value, cast.convertTo);
		}

		if (expr instanceof ExChoose)
		{
			ExChoose choice = (ExChoose) expr;
			Expr value = expression(condition(choice.le) ? choice.ce : choice.ri);

			if (value.getBaseTypeConvertible() != 0)
			{
				TypeRef type = numericType(choice);

				if (type != null)
					return convert(value, type);
			}

			return value;
		}

		if (expr instanceof ExUna)
		{
			ExUna unary = new ExUna(((ExUna) expr).op, expr.fileID, expr.line, expr.col);
			unary.ex = expression(((ExUna) expr).ex);

			if (!(unary.ex instanceof ExVal) || !unary.resolve(owner, owner.initStat, Expr.RF_CHECKREAD, null, ctx))
				throw new IllegalArgumentException("invalid unary expression");

			return constant(unary);
		}

		if (expr instanceof ExPrePst)
		{
			ExPrePst update = (ExPrePst) expr;
			int op = (update.op & 0xFFFF) == Ops.P_INC ? Ops.A_PLUS : Ops.A_MINUS;
			return assign(update.ex, Ops.S_ASNARI << 16 | op, number(expr, T_INT, 1), !update.pre);
		}

		if (expr instanceof ExBin)
		{
			ExBin bin = (ExBin) expr;
			int type = bin.op >>> 16;

			if (type == Ops.S_ASN || type == Ops.S_ASNARI || type == Ops.S_ASNBSH)
				return assign(bin.le, bin.op, bin.ri, false);

			if (type == Ops.S_LOG)
			{
				boolean left = condition(bin.le);
				boolean value = (bin.op & 0xFFFF) == Ops.L_AND ? left && condition(bin.ri) : left || condition(bin.ri);
				return number(expr, T_BOOL, value ? 1 : 0);
			}

			return binary(bin.op, expression(bin.le), expression(bin.ri));
		}

		throw new IllegalArgumentException("unsupported expression");
	}

	// Inspect both branches without executing calls, assignments or array accesses.
	private TypeRef numericType(Expr expr)
	{
		if (expr instanceof ExEnc)
		{
			ExEnc cast = (ExEnc) expr;
			return cast.convertTo == null ? numericType(cast.ex) : cast.convertTo;
		}

		if (expr instanceof ExVar)
		{
			String name = ((ExVar) expr).id;
			Local var = local(name);

			if (var != null)
				return var.type;

			for (Vrbl field = owner.vars; field != null; field = field.nextVrbl)
				if (field.name.equals(name))
					return field.type;
		}

		if (expr instanceof ExCall)
		{
			JMthd method = helper((ExCall) expr, false);
			return method == null ? null : method.retType;
		}

		if (expr instanceof ExDeRef)
		{
			ExDeRef ref = (ExDeRef) expr;

			if (ref.le instanceof ExVar && ((ExVar) ref.le).id.equals(owner.name))
				return numericType(ref.ri);

			if (ref.ri instanceof ExCall && ((ExCall) ref.ri).id.equals("charAt"))
				return number(expr, T_CHAR, 0);

			if (ref.ri instanceof ExCall && ((ExCall) ref.ri).id.equals("length") ||
					ref.ri instanceof ExVar && ((ExVar) ref.ri).id.equals("length"))
				return ctx.intType;

			return null;
		}

		if (expr instanceof ExNew)
			return ((ExNew) expr).obj;

		if (expr instanceof ExDeArray)
		{
			TypeRef array = numericType(((ExDeArray) expr).le);

			if (array == null || array.arrDim != 1)
				return null;

			TypeRef element = array.copy();
			element.arrDim = 0;
			return element;
		}

		if (expr instanceof ExPrePst)
			return numericType(((ExPrePst) expr).ex);

		if (expr instanceof ExChoose)
		{
			ExChoose choice = (ExChoose) expr;
			TypeRef middle = numericType(choice.ce);
			TypeRef right = numericType(choice.ri);

			if (middle == null || right == null || middle.getBaseTypeConvertible() == 0 || right.getBaseTypeConvertible() == 0)
				return null;

			if (choice.ce instanceof ExVal && middle.baseType == T_INT && right.baseType < T_INT && ExEnc.canAssignPrimitive(choice.ce, right, ctx))
				return right;

			if (choice.ri instanceof ExVal && right.baseType == T_INT && middle.baseType < T_INT && ExEnc.canAssignPrimitive(choice.ri, middle, ctx))
				return middle;

			TypeRef type = middle.getBaseTypeConvertionType(right, true);
			return type == null ? ctx.intType : type;
		}

		if (expr instanceof ExUna)
		{
			TypeRef type = numericType(((ExUna) expr).ex);
			return type != null && type.baseType < T_INT ? ctx.intType : type;
		}

		if (expr instanceof ExBin)
		{
			ExBin bin = (ExBin) expr;
			int group = bin.op >>> 16;
			TypeRef left = numericType(bin.le);

			if (group == Ops.S_ASN || group == Ops.S_ASNARI || group == Ops.S_ASNBSH)
				return left;

			if (group == Ops.S_BSH)
				return left != null && left.baseType == T_LONG ? left : ctx.intType;

			if (group != Ops.S_ARI || left == null)
				return null;

			TypeRef type = left.getBaseTypeConvertionType(numericType(bin.ri), true);
			return type == null || type.baseType < T_INT ? ctx.intType : type;
		}

		return expr;
	}

	private Expr member(ExDeRef ref)
	{
		if (ref.le instanceof ExVar && ref.ri instanceof ExCall)
		{
			String name = ((ExVar) ref.le).id;
			ExCall call = (ExCall) ref.ri;

			if (name.equals(owner.name))
				return call(call);

			if (name.equals("MAGIC") && call.id.equals("getPlatform") && call.par == null)
			{
				if (ctx.targetPlatform == null)
					throw new IllegalArgumentException("no target platform configured");

				return new ExStr(ctx.targetPlatform, ref.fileID, ref.line, ref.col);
			}

			if (name.equals("MAGIC") && call.id.equals("getNamedString") && call.par != null &&
					call.par.nextParam == null && call.par.expr instanceof ExStr)
			{
				String path = ((ExStr) call.par.expr).value;
				byte[] data = ctx.osio.readFile(path);

				if (data == null)
					throw new IllegalArgumentException("cannot read " + path);

				return new ExStr(new String(data), ref.fileID, ref.line, ref.col);
			}
		}

		if (ref.ri instanceof ExVar && ((ExVar) ref.ri).id.equals("length"))
			return number(ref, T_INT, length(expression(ref.le)));

		if (ref.ri instanceof ExCall)
		{
			ExCall call = (ExCall) ref.ri;
			Expr left = expression(ref.le);

			if (left instanceof ExStr)
			{
				String value = ((ExStr) left).value;

				if (call.id.equals("equals") && call.par != null && call.par.nextParam == null)
				{
					Expr other = expression(call.par.expr);
					return number(ref, T_BOOL, other instanceof ExStr && value.equals(((ExStr) other).value) ? 1 : 0);
				}

				if (call.id.equals("length") && call.par == null)
					return number(ref, T_INT, value.length());

				if (call.id.equals("charAt") && call.par != null && call.par.nextParam == null)
				{
					int index = integer(call.par.expr);
					if (index < 0 || index >= value.length())
						throw new IllegalArgumentException("string index out of bounds");

					return number(ref, T_CHAR, value.charAt(index));
				}
			}
		}

		throw new IllegalArgumentException("unsupported member access");
	}

	private Expr assign(Expr target, int op, Expr right, boolean post)
	{
		Local var = null;
		Table table = null;
		int index = 0;
		TypeRef type;
		Expr old;

		if (target instanceof ExDeArray)
		{
			ExDeArray access = (ExDeArray) target;
			Expr array = expression(access.le);

			if (!(array instanceof Table) || ((Table) array).finished)
				throw new IllegalArgumentException("only locally generated arrays can be modified");

			table = (Table) array;
			index = index(table, access.ind);
			old = table.values[index];
			type = old;
		}
		else if (target instanceof ExVar && (var = local(((ExVar) target).id)) != null)
		{
			old = var.value;
			type = var.type;
		}
		else
			throw new IllegalArgumentException("only locals and generated arrays can be modified");

		Expr value = expression(right);
		int group = op >>> 16;

		if (group != Ops.S_ASN)
		{
			if (old == null)
				throw new IllegalArgumentException("uninitialized local");

			int operation = group == Ops.S_ASNARI ? Ops.S_ARI : Ops.S_BSH;
			value = binary(operation << 16 | (op & 0xFFFF), old, value);
		}

		value = convert(value, type);

		if (var != null)
			var.value = value;
		else
			table.values[index] = value;

		return post ? old : value;
	}

	private Expr binary(int op, Expr left, Expr right)
	{
		if (op == (Ops.S_ARI << 16 | Ops.A_PLUS) && (left instanceof ExStr || right instanceof ExStr))
		{
			String a = text(left), b = text(right);
			characters -= a.length() + b.length();

			if (characters < 0)
				throw new IllegalArgumentException("string limit exceeded");

			return new ExStr(a + b, left.fileID, left.line, left.col);
		}

		if (!(left instanceof ExVal) || !(right instanceof ExVal))
			throw new IllegalArgumentException("expected primitive operands");

		ExBin bin = new ExBin(op, 0, left.fileID, left.line, left.col);
		bin.le = left;
		bin.ri = right;

		if (!bin.resolveOperands(owner, owner.initStat, Expr.RF_CHECKREAD, ctx))
			throw new IllegalArgumentException("invalid binary expression");

		return constant(bin);
	}

	private String text(Expr value)
	{
		if (value instanceof ExStr)
			return ((ExStr) value).value;

		if (value instanceof ExVal)
		{
			String text = ExStr.getConstantString(value, ctx);
			if (text != null)
				return text;
		}

		throw new IllegalArgumentException("expected a string or primitive");
	}

	private Table table(ExNew allocation)
	{
		TypeRef type = allocation.obj;

		if (!allocation.asArray || type.arrDim != 1 || type.baseType <= 0)
			throw new IllegalArgumentException("expected a one-dimensional primitive array");

		int length = integer(allocation.par.expr);
		if (length < 0 || length > elements)
			throw new IllegalArgumentException("invalid array length or generated element limit exceeded");

		elements -= length;
		Table table = new Table(allocation, type, length);

		if (allocation instanceof ExArrayValues.Primitive)
		{
			int i = 0;
			for (FilledParam item = ((ExArrayValues.Primitive) allocation).init.par; item != null; item = item.nextParam)
				table.values[i++] = convert(expression(item.expr), number(item, type.baseType, 0));
		}
		else
			for (int i = 0; i < length; i++)
				table.values[i] = number(allocation, type.baseType, 0);

		return table;
	}

	private int length(Expr array)
	{
		if (array instanceof Resource)
			return ((Resource) array).bytes.length;

		if (array instanceof Table)
			return ((Table) array).values.length;

		throw new IllegalArgumentException("expected a generated or embedded array");
	}

	private int index(Expr array, Expr expr)
	{
		int index = integer(expr);
		if (index < 0 || index >= length(array))
			throw new IllegalArgumentException("array index out of bounds");

		return index;
	}

	private boolean condition(Expr expr)
	{
		Expr value = expression(expr);
		if (!(value instanceof ExVal) || value.baseType != T_BOOL)
			throw new IllegalArgumentException("expected a boolean condition");

		return ((ExVal) value).intValue != 0;
	}

	private int integer(Expr expr)
	{
		Expr value = expression(expr);
		if (!(value instanceof ExVal) || value.baseType < T_BYTE || value.baseType > T_INT)
			throw new IllegalArgumentException("expected an integer");

		return ((ExVal) value).intValue;
	}

	private Expr convert(Expr value, TypeRef type)
	{
		if (value instanceof Resource && type.arrDim == 1 && type.baseType == T_BYTE)
			return value;

		if (value instanceof Table && type.arrDim == 1 && type.baseType == ((Table) value).forcedType.baseType)
			return value;

		if (type.arrDim == 0)
		{
			if (value instanceof ExStr && type.baseType == T_QID && type.qid.name != null && type.qid.getLastPID().equals("String"))
				return value;

			if (value instanceof ExVal && type.baseType > 0)
			{
				if (value.baseType == type.baseType)
					return value;

				Expr converted = ExEnc.getConvertedResolvedExpr(value, type, owner, ctx);
				if (converted != null)
					return constant(converted);
			}
		}

		throw new IllegalArgumentException("incompatible value type");
	}

	private ExVal number(Token at, int type, int value)
	{
		ExVal result = new ExVal(at.fileID, at.line, at.col);
		result.baseType = type;
		result.intValue = value;
		return result;
	}

	private ExVal constant(Expr expr)
	{
		int type = expr.calcConstantType(ctx);
		ExVal result = number(expr, expr.baseType, 0);

		if (type == T_INT)
			result.intValue = expr.getConstIntValue(ctx);
		else if (type == T_LONG)
			result.longValue = expr.getConstLongValue(ctx);
		else
			throw new IllegalArgumentException("expression has no constant value");

		return result;
	}
}
