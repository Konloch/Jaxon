package rte;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class DynamicRuntime
{
	@Link
	private static native long calloc(long count, long size);

	@Link("abort")
	public static native void rtError();

	public static Object newInstance(int scalarSize, int relocEntries, SClassDesc type)
	{
		if (scalarSize < 0 || relocEntries < 1)
			rtError();

		long refs = (long) relocEntries * MAGIC.ptrSize;
		long address = calloc(1, refs + scalarSize);
		if (address == 0)
			rtError();

		Object instance = MAGIC.cast2Obj(address + refs);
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
			long size = scalarSize + (long) length * entrySize;
			if (size > 0x7FFFFFFF)
				rtError();

			scalarSize = (int) size;
		}

		SArray array = (SArray) newInstance(scalarSize, relocEntries, MAGIC.clssDesc("SArray"));
		array.length = length;
		array._r_dim = arrDim;
		array._r_stdType = stdType;
		array._r_unitType = unitType;
		return array;
	}

	public static boolean isInstance(Object obj, SClassDesc type, boolean cast)
	{
		if (obj == null)
			return cast;

		for (SClassDesc current = obj._r_type; current != null; current = current.parent)
			if (current == type)
				return true;

		if (cast)
			rtError();

		return false;
	}

	public static void newMultArray(SArray[] parent, int level, int target, int length, int dim, int size, int kind, Object type)
	{
		rtError();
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
		rtError();
		return false;
	}
}
