package rte;

import kernel.Board;

/**
 * @author Konloch
 * @date 12/21/2026
 */
public class DynamicRuntime
{
	private static int next;

	public static Object newInstance(int scalarSize, int relocEntries, SClassDesc type)
	{
		if (next == 0)
			next = Board.HEAP;

		int free = Board.LIMIT - next;
		if (scalarSize < MAGIC.getInstScalarSize("Object") || scalarSize > free ||
				relocEntries < MAGIC.getInstRelocEntries("Object") || relocEntries > (free - scalarSize) / MAGIC.ptrSize)
			rtError();

		int start = next;
		int address = start + relocEntries * MAGIC.ptrSize;
		next = (address + scalarSize + MAGIC.ptrSize - 1) & ~(MAGIC.ptrSize - 1);

		for (int i = start; i < next; i += 4)
			MAGIC.wMem32(i, 0);

		Object instance = MAGIC.cast2Obj(address);
		instance._r_type = type;
		return instance;
	}

	public static SArray newArray(int length, int arrDim, int entrySize, int stdType, Object unitType)
	{
		if (length < 0)
			rtError();

		int scalarSize = MAGIC.getInstScalarSize("SArray");
		int relocEntries = MAGIC.getInstRelocEntries("SArray");

		if (arrDim > 1 || entrySize < 0)
		{
			if (length > 0x7FFFFFFF - relocEntries)
				rtError();

			relocEntries += length;
		}
		else
		{
			if (entrySize <= 0 || length > (0x7FFFFFFF - scalarSize) / entrySize)
				rtError();

			scalarSize += length * entrySize;
		}

		SArray array = (SArray) newInstance(scalarSize, relocEntries, MAGIC.clssDesc("SArray"));
		array.length = length;
		array._r_dim = arrDim;
		array._r_stdType = stdType;
		array._r_unitType = unitType;
		return array;
	}

	public static void newMultArray(SArray[] parent, int level, int target, int length, int dim, int size, int kind, Object type)
	{
		if (length < 0)
			rtError();

		for (int i = 0; i < parent.length; i++)
		{
			if (level + 1 < target)
				newMultArray((SArray[]) (Object) parent[i], level + 1, target, length, dim, size, kind, type);
			else
				parent[i] = newArray(length, dim - level, size, kind, type);
		}
	}

	public static boolean isInstance(Object obj, SClassDesc type, boolean cast)
	{
		if (obj == null)
			return cast;

		for (SClassDesc check = obj._r_type; check != null; check = check.parent)
			if (check == type)
				return true;

		if (cast)
			rtError();

		return false;
	}

	public static SIntfMap isImplementation(Object obj, SIntfDesc type, boolean cast)
	{
		if (obj == null)
			return null;

		for (SIntfMap map = obj._r_type.implementations; map != null; map = map.next)
			if (map.owner == type)
				return map;

		if (cast)
			rtError();

		return null;
	}

	public static boolean isArray(SArray obj, int kind, Object type, int dim, boolean cast)
	{
		if (obj == null)
			return cast;

		if (obj._r_type == MAGIC.clssDesc("SArray") && matches(obj, kind, type, dim))
			return true;

		if (cast)
			rtError();

		return false;
	}

	private static boolean matches(SArray obj, int kind, Object type, int dim)
	{
		if (obj._r_dim < dim)
			return false;

		if (obj._r_dim > dim)
			return type == MAGIC.clssDesc("Object") || type == MAGIC.clssDesc("SArray");

		if (type == null)
			return obj._r_unitType == null && obj._r_stdType == kind;

		if (obj._r_unitType == null)
			return false;

		if (obj._r_unitType == type || type == MAGIC.clssDesc("Object"))
			return true;

		if (obj._r_unitType._r_type == MAGIC.clssDesc("SIntfDesc"))
		{
			SIntfDesc[] parents = ((SIntfDesc) obj._r_unitType).parents;

			if (parents == null)
				return false;

			for (int i = 0; i < parents.length; i++)
				if (parents[i] == type)
					return true;

			return false;
		}

		SClassDesc clss = (SClassDesc) obj._r_unitType;
		for (SIntfMap map = clss.implementations; map != null; map = map.next)
			if (map.owner == type)
				return true;

		for (clss = clss.parent; clss != null; clss = clss.parent)
			if (clss == type)
				return true;

		return false;
	}

	public static void checkArrayStore(SArray dest, SArray entry)
	{
		if (entry == null)
			return;

		if (dest._r_dim > 1)
			isArray(entry, dest._r_stdType, dest._r_unitType, dest._r_dim - 1, true);
		else if (dest._r_unitType == null)
			rtError();
		else if (dest._r_unitType._r_type == MAGIC.clssDesc("SClassDesc"))
			isInstance(entry, (SClassDesc) dest._r_unitType, true);
		else
			isImplementation(entry, (SIntfDesc) dest._r_unitType, true);
	}

	public static void rtError()
	{
		Fault.stop();
	}
}
