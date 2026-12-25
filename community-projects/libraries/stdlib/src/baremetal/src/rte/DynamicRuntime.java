package rte;

/**
 * @author Konloch
 * @date 12/19/2026
 */
public class DynamicRuntime
{
	private static int next, limit;
	public static long currentThrowFrame;

	// A resident kernel may reserve its own arena before static initialization.
	public static void heap(int start, int end)
	{
		if (next != 0 || start <= 0 || end <= start || ((start | end) & (MAGIC.ptrSize - 1)) != 0)
			exit(-1);

		next = start;
		limit = end;
	}

	public static Object newInstance(int scalarSize, int relocEntries, SClassDesc type)
	{
		// The floppy kernels use identity-mapped RAM above the boot image.
		if (next == 0)
			heap(0x00800000, 0x01400000);

		// Check the remaining space before multiplying or aligning either size.
		int free = limit - next;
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
			throw new NegativeArraySizeException();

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
		return SClassDesc.check(obj, type, cast);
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

	public static void doThrow(Throwable t)
	{
		if (currentThrowFrame != 0)
		{
			if (MAGIC.ptrSize == 8)
				unwind(currentThrowFrame, t);
			else
				ThrowFrame.unwind((int) currentThrowFrame, t);
		}

		if (t != null)
			RuntimeChecks.diagnostic(t.detailMessage);

		rtError();
	}

	private static void unwind(long frame, Throwable exception)
	{
		MAGIC.inline(0x48, 0x8B, 0x45);
		MAGIC.inlineOffset(1, frame);
		MAGIC.inline(0x48, 0x8B, 0x4D);
		MAGIC.inlineOffset(1, exception);
		MAGIC.inline(0x48, 0x89, 0x48, 0x30); //mov [rax+48],rcx

		MAGIC.inline(0x48, 0x8B, 0x78, 0x10); //restore rdi
		MAGIC.inline(0x48, 0x8B, 0x70, 0x18); //restore rsi
		MAGIC.inline(0x48, 0x8B, 0x68, 0x20); //restore rbp
		MAGIC.inline(0x48, 0x8B, 0x60, 0x28); //restore rsp
		MAGIC.inline(0xFF, 0x60, 0x08); //jump to handler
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
		RuntimeChecks.diagnostic("Runtime error");
		exit(-1);
	}

	public static void exit(int status)
	{
		MAGIC.inline(0xFA); //cli
		while (true)
			MAGIC.inline(0xF4); //hlt
	}
}
