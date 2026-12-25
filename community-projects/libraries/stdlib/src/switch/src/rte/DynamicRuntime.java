package rte;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class DynamicRuntime
{
	public static long currentThrowFrame;

	@Link
	private static native long calloc(long count, long size);

	@Link
	private static native void abort();

	public static void rtError()
	{
		abort();
	}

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
			throw new NegativeArraySizeException();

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
		return SClassDesc.check(obj, type, cast);
	}

	public static void newMultArray(SArray[] parent, int level, int target, int length, int dim, int size, int kind, Object type)
	{
		if (length < 0)
			throw new NegativeArraySizeException();

		for (int i = 0; i < parent.length; i++)
		{
			if (level + 1 < target)
				newMultArray((SArray[]) (Object) parent[i], level + 1, target, length, dim, size, kind, type);
			else
				parent[i] = newArray(length, dim - level, size, kind, type);
		}
	}

	public static SIntfMap isImplementation(Object obj, SIntfDesc type, boolean cast)
	{
		return SIntfMap.find(obj, type, cast);
	}

	public static boolean isArray(SArray obj, int kind, Object type, int dim, boolean cast)
	{
		return SArray.check(obj, kind, type, dim, cast);
	}

	public static void checkArrayStore(SArray dest, SArray entry)
	{
		SArray.checkStore(dest, entry);
	}

	public static void doThrow(Throwable throwable)
	{
		if (currentThrowFrame != 0)
			ThrowFrame.unwind(currentThrowFrame, throwable);

		rtError();
	}

	public static void assertFailed(String message)
	{
		throw new AssertionError(message);
	}

	public static void doSynchronize(Object obj, boolean leave)
	{
		if (obj == null)
			throw new NullPointerException();
	}
}
