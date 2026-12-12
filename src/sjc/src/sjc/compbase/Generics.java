package sjc.compbase;

import sjc.osio.TextPrinter;

public class Generics
{
	// Signature bounds can mention a class whose implements list is still unresolved.
	static class Bounds
	{
		TypeRef type;
		Bounds next;

		void add(TypeRef type)
		{
			Bounds entry = new Bounds();
			entry.type = type;
			entry.next = next;
			next = entry;
		}

		boolean check(Context ctx)
		{
			for (Bounds entry = next; entry != null; entry = entry.next)
			{
				TypeRef type = entry.type;
				if (!checkBounds(type.qid.unitDest.typeParams, type.args, null, true, ctx))
				{
					ctx.out.println();
					return false;
				}
			}

			return true;
		}
	}

	public static boolean resolveDeclaration(Unit unit, Context ctx)
	{
		if (unit.typeParams != null)
		{
			if (ctx.excThrowable != null && ctx.excThrowable.isParent(unit, ctx))
			{
				unit.typeParams[0].printPos(ctx, "a throwable class cannot declare type parameters");
				return false;
			}

			if ((unit.modifier & (Modifier.M_STRUCT | Modifier.MM_FLASH)) != 0)
			{
				unit.typeParams[0].printPos(ctx, "STRUCT and FLASH classes cannot declare type parameters");
				return false;
			}

			if (!resolveParams(unit.typeParams, unit, null, ctx))
				return false;
		}

		if (unit.extsID != null && unit.extsID.parentType != null && !unit.extsID.parentType.resolveType(unit, ctx))
			return false;

		for (QualIDList list = unit.extsImplIDList; list != null; list = list.nextQualID)
		{
			if (list.qid.parentType != null && !list.qid.parentType.resolveType(unit, ctx))
				return false;
		}

		return true;
	}

	public static boolean resolveParams(TypeParameter[] params, Unit unit, Mthd mthd, Context ctx)
	{
		for (int i = 0; i < params.length; i++)
		{
			TypeParameter param = params[i];
			param.unit = unit;
			param.mthd = mthd;
			param.index = i;

			for (int j = 0; j < i; j++)
			{
				if (param.name.equals(params[j].name))
				{
					param.printPos(ctx, "duplicate type parameter ");
					ctx.out.print(param.name);
					return false;
				}
			}

			if (param.bound == null)
				param.bound = ctx.objectType;
			else if (param.bound.arrDim != 0 || param.bound.baseType != TypeRef.T_QID)
			{
				param.bound.printPos(ctx, "type parameter bound must be a class, interface or type variable");
				return false;
			}
		}

		// Resolve erasures before nested arguments, e.g. T extends Ordered<T>.
		for (int i = 0; i < params.length; i++)
		{
			if (!resolveBound(params[i], ctx))
				return false;
		}

		for (int i = 0; i < params.length; i++)
		{
			TypeRef bound = params[i].bound;
			if (bound != ctx.objectType && (!bound.resolveType(unit, mthd, ctx) || !reference(bound, true, ctx)))
				return false;
		}

		return true;
	}

	private static boolean resolveBound(TypeParameter param, Context ctx)
	{
		if (param.resolving)
		{
			param.printPos(ctx, "cyclic type parameter bound for ");
			ctx.out.print(param.name);
			return false;
		}

		param.resolving = true;
		boolean valid = param.bound.resolveName(param.unit, param.mthd, ctx);
		param.resolving = false;
		return valid;
	}

	public static TypeParameter find(String name, Unit unit, Mthd mthd)
	{
		if (mthd != null && mthd.typeParams != null)
		{
			for (int i = 0; i < mthd.typeParams.length; i++)
			{
				if (name.equals(mthd.typeParams[i].name))
					return mthd.typeParams[i];
			}
		}

		for (; unit != null; unit = unit.outerUnit)
		{
			if (unit.typeParams == null)
				continue;

			for (int i = 0; i < unit.typeParams.length; i++)
			{
				if (name.equals(unit.typeParams[i].name))
					return unit.typeParams[i];
			}
		}

		return null;
	}

	static boolean bind(TypeRef type, Unit unit, Mthd mthd, Context ctx)
	{
		TypeParameter param = type.param;
		if (type.args != null)
		{
			type.printPos(ctx, "type parameter cannot take type arguments");
			return false;
		}

		if (param.mthd == null)
		{
			boolean stat = mthd != null && (mthd.modifier & Modifier.M_STAT) != 0;
			for (; unit != null && unit != param.unit; unit = unit.outerUnit)
				stat |= (unit.modifier & (Modifier.M_STAT | Modifier.M_INDIR)) != 0;

			if (stat)
			{
				type.printPos(ctx, "cannot use type parameter ");
				ctx.out.print(param.name);
				ctx.out.print(" in a static context");
				return false;
			}
		}

		if (!resolveBound(param, ctx))
			return false;

		type.qid = param.bound.qid;
		return true;
	}

	static boolean resolveArguments(TypeRef type, Unit unit, Mthd mthd, Context ctx)
	{
		Unit dest = type.qid.unitDest;
		int count = dest.typeParams == null ? 0 : dest.typeParams.length;

		if (count == 0 || type.args.length != 0 && type.args.length != count)
		{
			type.printPos(ctx, dest.name);
			ctx.out.print(" requires ");
			ctx.out.print(count);
			ctx.out.print(" type arguments, found ");
			ctx.out.print(type.args.length);
			return false;
		}

		if (type.args.length == 0)
			return true;

		for (int i = 0; i < type.args.length; i++)
		{
			TypeRef arg = type.args[i];
			if (!arg.resolveType(unit, mthd, ctx) || !reference(arg, true, ctx))
				return false;
		}

		if (ctx.bounds == null)
			return checkBounds(dest.typeParams, type.args, null, true, ctx);

		ctx.bounds.add(type);
		return true;
	}

	public static boolean reference(TypeRef type, boolean report, Context ctx)
	{
		if ((type.baseType == TypeRef.T_QID || type.arrDim > 0 && type.baseType != TypeRef.T_VOID) &&
				type.typeSpecial == TypeRef.S_NOSPECIAL && !type.isStructType() && !type.isFlashType())
			return true;

		if (report)
		{
			type.printPos(ctx, "type argument ");
			type.printType(ctx.out);
			ctx.out.print(" must be an ordinary reference type");
		}

		return false;
	}

	public static boolean checkBounds(TypeParameter[] params, TypeRef[] args, TypeRef receiver, boolean report, Context ctx)
	{
		if (params == null || args == null || args.length != params.length)
			return params == null && args == null;

		for (int i = 0; i < params.length; i++)
		{
			TypeRef arg = args[i];
			if (arg == null || !reference(arg, report, ctx))
				return false;

			TypeParameter param = params[i];
			if (param.bound == ctx.objectType || arg.wildcard == TypeRef.WILDCARD)
				continue;

			TypeRef bound = param.bound;

			if (receiver != null && param.unit.typeParams != null)
				bound = member(receiver, param.unit, bound, ctx);

			bound = substitute(bound, params, args, ctx);
			TypeRef actual = plain(arg);

			if (!assignable(bound, actual, ctx) && (arg.wildcard != TypeRef.EXTENDS || !assignable(actual, bound, ctx)))
			{
				if (report)
				{
					arg.printPos(ctx, "type argument ");
					arg.printType(ctx.out);
					ctx.out.print(" does not satisfy ");
					ctx.out.print(param.name);
					ctx.out.print(" extends ");
					bound.printType(ctx.out);
				}

				return false;
			}
		}

		return true;
	}

	public static boolean genericSignature(Mthd mthd)
	{
		if (mthd.typeParams != null || mthd.retType != null && (mthd.retType.param != null || mthd.retType.args != null))
			return true;

		for (Param par = mthd.param; par != null; par = par.nextParam)
		{
			if (par.type.param != null || par.type.args != null)
				return true;
		}

		return false;
	}

	public static void printErased(Mthd mthd, TextPrinter out)
	{
		out.print(mthd.name);
		out.print('(');
		for (Param par = mthd.param; par != null; par = par.nextParam)
		{
			if (par != mthd.param)
				out.print(',');

			erase(par.type).printType(out);
		}
		out.print(')');
	}

	public static boolean reifiable(TypeRef type)
	{
		if (type.param != null)
			return false;

		if (type.args == null)
			return true;

		for (int i = 0; i < type.args.length; i++)
		{
			if (type.args[i].wildcard != TypeRef.WILDCARD)
				return false;
		}

		return type.args.length != 0;
	}

	public static boolean erasedSame(TypeRef a, TypeRef b)
	{
		if (a == b)
			return true;

		if (a == null || b == null || a.baseType != b.baseType || a.arrDim != b.arrDim)
			return false;

		return a.baseType != TypeRef.T_QID || a.qid.unitDest == b.qid.unitDest;
	}

	public static boolean same(TypeRef a, TypeRef b)
	{
		if (a == b)
			return true;

		if (!erasedSame(a, b) || a.param != b.param || a.wildcard != b.wildcard || a.typeSpecial != b.typeSpecial)
			return false;

		if (a.args == b.args)
			return true;

		if (a.args == null || b.args == null || a.args.length != b.args.length)
			return false;

		for (int i = 0; i < a.args.length; i++)
		{
			if (!same(a.args[i], b.args[i]))
				return false;
		}

		return true;
	}

	// Resolution already placed the erased class in qid. Never strip a shared type in place.
	public static TypeRef erase(TypeRef type)
	{
		if (type == null || type.args == null && type.param == null && type.wildcard == 0)
			return type;

		TypeRef erased = type.copy();
		erased.args = null;
		erased.param = null;
		erased.wildcard = 0;
		return erased;
	}

	public static TypeRef variable(TypeParameter param)
	{
		TypeRef type = new TypeRef(param.fileID, param.line, param.col);
		type.baseType = param.bound.baseType;
		type.qid = param.bound.qid;
		type.arrDim = param.bound.arrDim;
		type.param = param;
		return type;
	}

	public static TypeRef[] variables(TypeParameter[] params)
	{
		if (params == null)
			return null;

		TypeRef[] args = new TypeRef[params.length];
		for (int i = 0; i < args.length; i++)
			args[i] = variable(params[i]);

		return args;
	}

	public static TypeRef self(Unit unit, Context ctx)
	{
		TypeRef type = new TypeRef(unit.fileID, unit.line, unit.col);
		type.baseType = TypeRef.T_QID;
		type.qid = unit.getQIDTo();
		type.args = variables(unit.typeParams);
		return type;
	}

	// Unchanged structure is shared. Only allocate along a substituted path.
	public static TypeRef substitute(TypeRef type, TypeParameter[] params, TypeRef[] args, Context ctx)
	{
		if (type == null || params == null || args == null)
			return type;

		if (type.param != null)
		{
			int index = type.param.index;
			if (index >= params.length || index >= args.length || params[index] != type.param || args[index] == null)
				return type;

			TypeRef actual = args[index];
			if (type.arrDim == 0 && type.wildcard == 0)
				return actual;

			TypeRef result = actual.copy();
			result.arrDim += type.arrDim;

			if (type.wildcard != 0)
				result.wildcard = type.wildcard;

			return result;
		}

		if (type.args == null)
			return type;

		TypeRef result = type;
		for (int i = 0; i < type.args.length; i++)
		{
			TypeRef actual = substitute(type.args[i], params, args, ctx);
			if (actual == type.args[i])
				continue;

			if (result == type)
			{
				result = type.copy();
				result.args = new TypeRef[type.args.length];
				for (int j = 0; j < type.args.length; j++)
					result.args[j] = type.args[j];
			}

			result.args[i] = actual;
		}

		return result;
	}

	private static TypeRef parent(TypeRef receiver, QualID edge, Unit owner, Context ctx)
	{
		if (edge == null || edge.unitDest == null || !owner.isParent(edge.unitDest, ctx))
			return null;

		Unit unit = receiver.qid.unitDest;
		TypeRef type = edge.parentType;

		if (type == null)
		{
			type = new TypeRef(edge.fileID, edge.line, edge.col);
			type.baseType = TypeRef.T_QID;
			type.qid = edge;
		}
		else if (unit.typeParams != null && receiver.args == null)
			type = erase(type);
		else
			type = substitute(type, unit.typeParams, receiver.args, ctx);

		return view(type, owner, ctx);
	}

	public static TypeRef view(TypeRef receiver, Unit owner, Context ctx)
	{
		if (receiver == null || receiver.qid == null || receiver.arrDim != 0)
			return null;

		while (receiver.param != null)
			receiver = receiver.param.bound;

		Unit unit = receiver.qid.unitDest;
		if (unit == owner)
			return receiver;

		if (owner == ctx.langRoot)
			return ctx.objectType;

		// A wildcard may occur inside an invariant argument of the parent.
		receiver = capture(receiver, ctx);
		TypeRef type = parent(receiver, unit.extsID, owner, ctx);
		if (type != null)
			return type;

		for (QualIDList list = unit.extsImplIDList; list != null; list = list.nextQualID)
		{
			type = parent(receiver, list.qid, owner, ctx);
			if (type != null)
				return type;
		}

		return null;
	}

	public static TypeRef member(TypeRef receiver, Unit owner, TypeRef type, Context ctx)
	{
		if (type == null || owner.typeParams == null || type.param == null && type.args == null)
			return type;

		TypeRef projected = view(receiver, owner, ctx);
		if (projected == null)
			return type;

		if (projected.args == null)
			return erase(type);

		return substitute(type, owner.typeParams, capture(projected, ctx).args, ctx);
	}

	private static TypeRef plain(TypeRef type)
	{
		if (type.wildcard == 0)
			return type;

		TypeRef result = type.copy();
		result.wildcard = 0;
		return result;
	}

	private static TypeRef bound(TypeRef type, TypeRef bound)
	{
		int extra = type.arrDim - type.param.bound.arrDim;
		if (extra == 0 || bound == null)
			return bound;

		TypeRef result = bound.copy();
		result.arrDim += extra;
		return result;
	}

	public static TypeRef upper(TypeRef type, Context ctx)
	{
		if (type.wildcard == TypeRef.WILDCARD || type.wildcard == TypeRef.SUPER)
			return ctx.objectType;

		if (type.param != null && type.param.wildcard != 0)
			return bound(type, type.param.bound);

		return plain(type);
	}

	public static TypeRef lower(TypeRef type)
	{
		if (type.wildcard == TypeRef.WILDCARD || type.wildcard == TypeRef.EXTENDS)
			return null;

		if (type.param != null && type.param.wildcard != 0)
			return bound(type, type.param.lower);

		return plain(type);
	}

	// Capture only the arguments of this receiver. Each use gets distinct variables.
	public static TypeRef capture(TypeRef type, Context ctx)
	{
		if (type == null || type.args == null)
			return type;

		TypeRef result = type;
		for (int i = 0; i < type.args.length; i++)
		{
			TypeRef arg = type.args[i];
			if (arg.wildcard == 0)
				continue;

			if (result == type)
			{
				result = type.copy();
				result.args = new TypeRef[type.args.length];
				for (int j = 0; j < type.args.length; j++)
					result.args[j] = type.args[j];
			}

			TypeParameter param = new TypeParameter(null, ctx.objectType, arg.fileID, arg.line, arg.col);
			param.source = arg;
			param.wildcard = arg.wildcard;
			param.lower = lower(arg);
			result.args[i] = variable(param);
		}

		if (result == type)
			return type;

		TypeParameter[] params = type.qid.unitDest.typeParams;
		for (int i = 0; i < type.args.length; i++)
		{
			TypeRef arg = type.args[i];
			if (arg.wildcard == 0)
				continue;

			TypeRef captured = result.args[i];
			TypeRef limit = substitute(params[i].bound, params, result.args, ctx);

			if (arg.wildcard == TypeRef.EXTENDS && assignable(limit, plain(arg), ctx))
				limit = plain(arg);

			captured.param.bound = limit;
			captured.baseType = limit.baseType;
			captured.qid = limit.qid;
			captured.arrDim = limit.arrDim;
		}

		return result;
	}

	private static boolean contains(TypeRef expected, TypeRef actual, Context ctx)
	{
		if (expected.wildcard == TypeRef.WILDCARD)
			return true;

		if (expected.wildcard == TypeRef.EXTENDS)
			return assignable(plain(expected), upper(actual, ctx), ctx);

		if (expected.wildcard == TypeRef.SUPER)
		{
			TypeRef lower = lower(actual);
			return lower != null && assignable(lower, plain(expected), ctx);
		}

		return same(expected, actual);
	}

	public static boolean assignable(TypeRef expected, TypeRef actual, Context ctx)
	{
		if (same(expected, actual))
			return true;

		if (expected == null || actual == null)
			return false;

		if (actual.isNullType())
			return expected.baseType == TypeRef.T_QID || expected.arrDim > 0;

		if (actual.typeSpecial != TypeRef.S_NOSPECIAL || expected.typeSpecial != TypeRef.S_NOSPECIAL ||
				actual.isStructType() || actual.isFlashType() || expected.isStructType() || expected.isFlashType())
			return false;

		if (expected.wildcard != 0)
			return contains(expected, actual, ctx);

		if (actual.param != null && assignable(expected, bound(actual, actual.param.bound), ctx))
			return true;

		if (expected.param != null)
			return expected.param.lower != null && assignable(bound(expected, expected.param.lower), actual, ctx);

		if (expected.arrDim != actual.arrDim)
			return expected.arrDim < actual.arrDim && expected.baseType == TypeRef.T_QID &&
					(expected.qid.unitDest == ctx.langRoot || expected.qid.unitDest == ctx.rteSArray);

		if (expected.baseType != TypeRef.T_QID || actual.baseType != TypeRef.T_QID)
			return false;

		Unit owner = expected.qid.unitDest;
		if (owner == ctx.langRoot)
			return true;

		if (expected.args == null)
			return owner.isParent(actual.qid.unitDest, ctx);

		if (actual.arrDim != 0)
		{
			actual = actual.copy();
			actual.arrDim = 0;
		}

		TypeRef projected = view(actual, owner, ctx);
		if (projected == null)
			return false;

		if (projected.args == null)
			return true;

		if (expected.args.length != projected.args.length)
			return false;

		for (int i = 0; i < expected.args.length; i++)
		{
			if (!contains(expected.args[i], projected.args[i], ctx))
				return false;
		}

		return true;
	}

	static int compare(TypeRef a, TypeRef b, boolean searchParent, Context ctx)
	{
		if (same(a, b))
			return TypeRef.C_EQ;

		if (!searchParent)
			return TypeRef.C_NP;

		boolean takeA = assignable(a, b, ctx);
		boolean takeB = assignable(b, a, ctx);

		if (takeA)
			return takeB ? TypeRef.C_EQ : TypeRef.C_TT;

		return takeB ? TypeRef.C_OT : TypeRef.C_NP;
	}
}
