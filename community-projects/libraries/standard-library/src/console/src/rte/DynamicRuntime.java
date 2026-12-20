package rte;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class DynamicRuntime
{
	public static int currentThrowFrame;

	@CompileTime
	private static final int EWRAM = MAGIC.getPlatform().equals("gba") ? 256 * 1024 :
			MAGIC.getPlatform().equals("ps1") ? 2 * 1024 * 1024 :
			MAGIC.getPlatform().equals("nds") || MAGIC.getPlatform().equals("n64") ? 4 * 1024 * 1024 : 16 * 1024 * 1024;

	@Link
	private static native int calloc(int count, int size);

	public static Object newInstance(int scalarSize, int relocEntries, SClassDesc type)
	{
		if (relocEntries < 1 || relocEntries > EWRAM / MAGIC.ptrSize)
			rtError();

		int refs = relocEntries * MAGIC.ptrSize;
		if (scalarSize < 0 || scalarSize > EWRAM - refs)
			rtError();

		int address = calloc(1, refs + scalarSize);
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

		if (length > EWRAM)
			rtError();

		int scalarSize = MAGIC.getInstScalarSize("SArray");
		int relocEntries = MAGIC.getInstRelocEntries("SArray");

		// Reference elements precede the header. Primitive elements follow it.
		if (arrDim > 1 || entrySize < 0)
			relocEntries += length;
		else
			scalarSize += length * entrySize;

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

	public static void rtError()
	{
		while (true)
		{
		}
	}
}
