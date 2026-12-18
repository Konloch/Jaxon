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
 * Constraints belong to one candidate. Never use an erased match to resolve a conflict.
 *
 * @author Konloch
 * @date 12/17/2026
 */
class TypeInference
{
	private static final int EXACT = 0, LOWER = 1, UPPER = 2;

	TypeRef[] actuals;
	private TypeParameter[] params;
	private TypeRef[] exact, lower, upper;
	private LowerBound[] siblings;

	TypeInference(TypeParameter[] params)
	{
		this.params = params;
		exact = new TypeRef[params.length];
		lower = new TypeRef[params.length];
		upper = new TypeRef[params.length];
	}

	TypeRef[] infer(ExAbsCall call, Mthd method, TypeRef receiver, boolean diamond, boolean report, Context ctx)
	{
		TypeInference constructor = null;

		if (diamond && method.typeParams != null && call.typeArgs == null)
			constructor = new TypeInference(method.typeParams);

		actuals = new TypeRef[method.parCnt];
		FilledParam filled = call.par;
		Param param = method.param;
		for (int i = 0; i < actuals.length; i++)
		{
			TypeRef type = param.type;

			if (receiver != null && (!diamond || receiver.enclosing != null))
				type = Generics.member(receiver, method.sourceOwner(), type, ctx);

			actuals[i] = Generics.capture(filled.expr, ctx);
			TypeRef actual = actuals[i];

			if (actual.baseType > 0 && actual.arrDim == 0 && type.baseType == TypeRef.T_QID &&
					(depends(type) || constructor != null && constructor.depends(type)))
			{
				actual = Boxing.boxed(actual, ctx);

				if (actual == null)
					return failed(call, method, report, ctx);
			}

			if (!collect(type, actual, LOWER, ctx) || constructor != null && !constructor.collect(type, actual, LOWER, ctx))
				return failed(call, method, report, ctx);

			filled = filled.nextParam;
			param = param.nextParam;
		}

		// For <T extends U> Box(T value), T puts a lower bound on the class argument U.
		if (constructor != null)
		{
			for (int i = 0; i < method.typeParams.length; i++)
			{
				TypeRef actual = constructor.exact[i] == null ? constructor.lower[i] : constructor.exact[i];
				if (actual == null)
					continue;

				TypeParameter paramType = method.typeParams[i];
				for (int j = 0; j < paramType.boundCount(); j++)
				{
					if (!collect(paramType.getBound(j), actual, LOWER, ctx))
						return failed(call, method, report, ctx);
				}
			}
		}

		TypeRef target = call.expectedType;

		if (target != null && (target.baseType == TypeRef.T_QID || target.arrDim > 0))
		{
			TypeRef result = diamond ? Generics.self(receiver.qid.unitDest, ctx) : method.retType;

			if (result != null && !collect(result, target, UPPER, ctx))
				return failed(call, method, report, ctx);
		}

		// A parameterized bound can determine another argument, e.g. T extends Base & Source<U>.
		for (int i = 0; i < params.length; i++)
		{
			TypeRef actual = exact[i] == null ? lower[i] : exact[i];
			if (actual == null)
				continue;

			for (int j = 0; j < params[i].boundCount(); j++)
			{
				TypeRef bound = params[i].getBound(j);
				if (bound.args != null && !collect(bound, actual, LOWER, ctx))
					return failed(call, method, report, ctx);
			}
		}

		TypeRef[] args = new TypeRef[params.length];
		for (int i = 0; i < params.length; i++)
		{
			TypeRef type = exact[i] == null ? lower[i] : exact[i];

			if (type == null)
			{
				type = Generics.substitute(params[i].bound, params, args, ctx);

				if (receiver != null && (!diamond || receiver.enclosing != null))
					type = Generics.member(receiver, method.sourceOwner(), type, ctx);

				if (params[i].additional != null)
				{
					TypeParameter inferred = new TypeParameter(params[i].name, type, call.fileID, call.line, call.col);
					inferred.additional = new TypeRef[params[i].additional.length];
					for (int j = 0; j < inferred.additional.length; j++)
					{
						TypeRef bound = Generics.substitute(params[i].additional[j], params, args, ctx);

						if (receiver != null && (!diamond || receiver.enclosing != null))
							bound = Generics.member(receiver, method.sourceOwner(), bound, ctx);

						inferred.additional[j] = bound;
					}

					type = Generics.variable(inferred);
				}

				if (upper[i] != null && !Generics.assignable(upper[i], type, ctx))
					type = upper[i];

				if (depends(type))
					return failed(call, method, report, ctx);
			}

			// Siblings can implement an interface that their common superclass does not.
			if (siblings != null && siblings[i] != null && exact[i] == null)
			{
				TypeRef bound = Generics.substitute(params[i].bound, params, args, ctx);

				if (receiver != null && (!diamond || receiver.enclosing != null))
					bound = Generics.member(receiver, method.sourceOwner(), bound, ctx);

				if (upper[i] != null && !Generics.assignable(upper[i], type, ctx) && acceptsLower(i, upper[i], ctx))
					type = upper[i];
				else if (!depends(bound) && !Generics.assignable(bound, type, ctx) && acceptsLower(i, bound, ctx))
					type = bound;
			}

			if (lower[i] != null && !acceptsLower(i, type, ctx) ||
					upper[i] != null && !Generics.assignable(upper[i], type, ctx))
			{
				if (report)
				{
					call.printPos(ctx, diamond ? receiver.qid.unitDest.name : method.name);
					ctx.out.print(" requires ");
					TypeRef expected = exact[i] != null ? exact[i] : upper[i];
					expected.printType(ctx.out);
					ctx.out.print(", found ");
					TypeRef actual = lower[i] != null ? lower[i] : type;
					actual.printType(ctx.out);
				}

				return null;
			}

			args[i] = type;
		}

		if (!Generics.checkBounds(params, args, receiver, report, ctx))
			return null;

		return args;
	}

	private boolean depends(TypeRef type)
	{
		if (type.enclosing != null && depends(type.enclosing))
			return true;

		if (type.param != null && type.param.index < params.length && params[type.param.index] == type.param)
			return true;

		if (type.args != null)
		{
			for (int i = 0; i < type.args.length; i++)
			{
				if (depends(type.args[i]))
					return true;
			}
		}

		return false;
	}

	private boolean collect(TypeRef formal, TypeRef actual, int direction, Context ctx)
	{
		if (actual == null || actual.isNullType() || !depends(formal))
			return true;

		if (actual.arrDim < formal.arrDim)
			return direction == UPPER;

		if (formal.param != null)
		{
			TypeRef type = actual.copy();
			type.arrDim -= formal.arrDim;
			type.wildcard = 0;
			return constrain(formal.param.index, type, direction, ctx);
		}

		if (actual.baseType != TypeRef.T_QID || actual.arrDim != formal.arrDim)
			return false;

		if (actual.arrDim != 0)
		{
			formal = formal.copy();
			formal.arrDim = 0;
			actual = actual.copy();
			actual.arrDim = 0;
		}

		if (direction == UPPER)
			formal = Generics.view(formal, actual.qid.unitDest, ctx);
		else
			actual = Generics.view(actual, formal.qid.unitDest, ctx);

		if (formal == null || actual == null)
			return direction == UPPER;

		if (formal.enclosing != null && !collect(formal.enclosing, actual.enclosing, direction, ctx))
			return false;

		if (formal.args == null || actual.args == null)
			return formal.args == null || direction == UPPER;

		for (int i = 0; i < formal.args.length; i++)
		{
			TypeRef param = formal.args[i], arg = actual.args[i];
			int constraint = EXACT;

			if (direction == UPPER)
			{
				if (arg.wildcard == TypeRef.WILDCARD)
					continue;

				if (arg.wildcard == TypeRef.EXTENDS)
					constraint = UPPER;
				else if (arg.wildcard == TypeRef.SUPER)
					constraint = LOWER;
			}
			else if (param.wildcard == TypeRef.EXTENDS)
			{
				arg = Generics.upper(arg, ctx);
				constraint = LOWER;
			}
			else if (param.wildcard == TypeRef.SUPER)
			{
				arg = Generics.lower(arg);
				constraint = UPPER;
			}

			if (!collect(param, arg, constraint, ctx))
				return false;
		}

		return true;
	}

	private static class LowerBound
	{
		TypeRef type;
		LowerBound next;
	}

	private void rememberLower(int index, TypeRef type)
	{
		if (siblings == null)
			siblings = new LowerBound[params.length];

		LowerBound entry = new LowerBound();
		entry.type = type;
		entry.next = siblings[index];
		siblings[index] = entry;
	}

	private boolean acceptsLower(int index, TypeRef type, Context ctx)
	{
		if (siblings == null || siblings[index] == null)
			return Generics.assignable(type, lower[index], ctx);

		for (LowerBound entry = siblings[index]; entry != null; entry = entry.next)
		{
			if (!Generics.assignable(type, entry.type, ctx))
				return false;
		}

		return true;
	}

	private TypeRef commonType(TypeRef left, TypeRef right, Context ctx)
	{
		if (left.baseType != TypeRef.T_QID || right.baseType != TypeRef.T_QID || left.arrDim != right.arrDim)
		{
			int first = left.baseType == TypeRef.T_QID ? left.arrDim : left.arrDim - 1;
			int second = right.baseType == TypeRef.T_QID ? right.arrDim : right.arrDim - 1;

			if (first < 0 || second < 0)
				return null;

			TypeRef common = ctx.objectType.copy();
			common.arrDim = first < second ? first : second;
			return common;
		}

		TypeRef element = left.copy();
		element.arrDim = 0;

		Unit unit = element.qid.unitDest;
		while (true)
		{
			TypeRef parent = Generics.view(element, unit, ctx);

			if (parent != null)
			{
				parent = parent.copy();
				parent.arrDim = left.arrDim;

				if (Generics.assignable(parent, left, ctx) && Generics.assignable(parent, right, ctx))
					return parent;
			}

			if (unit == ctx.langRoot)
				return null;

			unit = unit.extsID == null ? ctx.langRoot : unit.extsID.unitDest;
		}
	}

	private boolean constrain(int index, TypeRef type, int direction, Context ctx)
	{
		if (direction == EXACT)
		{
			if (exact[index] != null && !Generics.same(exact[index], type))
				return false;

			exact[index] = type;
		}
		else if (direction == LOWER)
		{
			if (siblings != null && siblings[index] != null)
				rememberLower(index, type);

			if (lower[index] == null || Generics.assignable(type, lower[index], ctx))
				lower[index] = type;
			else if (!Generics.assignable(lower[index], type, ctx))
			{
				TypeRef common = commonType(lower[index], type, ctx);

				if (common == null)
					return false;

				if (siblings == null || siblings[index] == null)
				{
					rememberLower(index, lower[index]);
					rememberLower(index, type);
				}

				lower[index] = common;
			}
		}
		else
		{
			if (upper[index] == null || Generics.assignable(upper[index], type, ctx))
				upper[index] = type;
			else if (!Generics.assignable(type, upper[index], ctx))
				return false;

			return true;
		}

		// For T extends U, the inferred T is a lower bound on U.
		TypeRef bound = params[index].bound;

		if (bound.param != null && depends(bound))
			return constrain(bound.param.index, exact[index] == null ? type : exact[index], LOWER, ctx);

		return true;
	}

	private TypeRef[] failed(ExAbsCall call, Mthd method, boolean report, Context ctx)
	{
		if (report)
		{
			call.printPos(ctx, "cannot infer type arguments for ");
			ctx.out.print(method.name);
			ctx.out.print(", use explicit type arguments or a typed local");
		}

		return null;
	}
}
