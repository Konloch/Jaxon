package rte;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class DynamicRuntime
{
	public static long currentThrowFrame;
	private static long heap, end, limit, free, allocated, threshold;
	private static Pin pins;

	public static void doThrow(Throwable throwable)
	{
		trap();
	}

	public static void assertFailed(String message)
	{
		throw new AssertionError(message);
	}

	// Each instance has a single execution thread and private memory.
	public static void doSynchronize(Object obj, boolean leave)
	{
		if (obj == null)
			throw new NullPointerException();
	}

	public static void rtError()
	{
		trap();
	}

	@SJC.NoInline
	private static long grow(long pages)
	{
		return -1;
	}

	@SJC.NoInline
	private static void trap()
	{
	}

	// Each block holds its size and either an object address or a negated free list link.
	private static long allocate(long size)
	{
		long previous = 0;
		for (long block = free; block != 0; block = -MAGIC.rMem64(block + 8))
		{
			long bytes = MAGIC.rMem64(block);
			if (bytes < size)
			{
				previous = block;
				continue;
			}

			long next = -MAGIC.rMem64(block + 8);
			if (bytes - size >= 16)
			{
				MAGIC.wMem64(block + size, bytes - size);
				MAGIC.wMem64(block + size + 8, -next);
				MAGIC.wMem64(block, size);
				next = block + size;
			}

			if (previous == 0)
				free = next;
			else
				MAGIC.wMem64(previous + 8, -next);

			for (long offset = 16; offset < size; offset += 8)
				MAGIC.wMem64(block + offset, 0L);

			return block;
		}

		if (heap == 0)
			heap = end = limit = grow(0) << 16;

		if (end < 0 || size > 0x7FFFFFFFFFFF0000L - end)
			trap();

		if (end + size > limit)
		{
			long pages = (end + size - limit + 65535) >>> 16;
			if (grow(pages) < 0)
				trap();

			limit += pages << 16;
		}

		long address = end;
		end += size;
		MAGIC.wMem64(address, size);
		return address;
	}

	public static Object newInstance(int scalarSize, int relocEntries, SClassDesc type)
	{
		if (scalarSize < 0 || relocEntries < 0)
			trap();

		long refs = (long) relocEntries * MAGIC.ptrSize;
		long size = 16 + ((scalarSize + 7L) & ~7L) + refs;
		long block = allocate(size);
		long address = block + 16 + refs;
		MAGIC.wMem64(block + 8, address);
		allocated += size;

		Object obj = MAGIC.cast2Obj(address);
		obj._r_type = type;
		obj._r_relocEntries = relocEntries;
		obj._r_scalarSize = scalarSize;
		return obj;
	}

	private static class Pin
	{
		Object value;
		int count;
		Pin next;
	}

	@SJC.GenCode
	@SJC.NoInline
	public static long pin(Object value)
	{
		if (value == null)
			return 0;

		for (Pin p = pins; p != null; p = p.next)
		{
			if (p.value == value)
			{
				p.count++;
				return MAGIC.cast2Ref(value);
			}
		}

		Pin p = new Pin();
		p.value = value;
		p.count = 1;
		p.next = pins;
		pins = p;
		return MAGIC.cast2Ref(value);
	}

	@SJC.GenCode
	@SJC.NoInline
	public static Object handle(long address)
	{
		for (Pin p = pins; p != null; p = p.next)
			if (MAGIC.cast2Ref(p.value) == address)
				return p.value;

		return null;
	}

	@SJC.GenCode
	@SJC.NoInline
	public static void release(long address)
	{
		Pin previous = null;
		for (Pin p = pins; p != null; p = p.next)
		{
			if (MAGIC.cast2Ref(p.value) == address)
			{
				if (--p.count != 0)
					return;

				if (previous == null)
					pins = p.next;
				else
					previous.next = p.next;

				return;
			}

			previous = p;
		}
	}

	// The first two relocations hold _r_type and _r_next. Use _r_next as the heap mark stack.
	private static long trace(long address, long pending)
	{
		int refs = MAGIC.rMem32(address);
		for (long i = 3; i <= refs; i++)
		{
			long target = MAGIC.rMem64(address - i * MAGIC.ptrSize);

			if (target >= heap && target < end && MAGIC.rMem64(target - 16) == 0)
			{
				MAGIC.wMem64(target - 16, pending);
				pending = target;
			}
		}

		return pending;
	}

	// Called between top-level exports, when no Java stack frame can own a root.
	@SJC.GenCode
	@SJC.NoInline
	private static void collect()
	{
		if (allocated < 65536 || allocated < threshold)
			return;

		// The SJC image header stores the first object address as a 32-bit value.
		long pending = -1;
		for (long address = MAGIC.rMem32(MAGIC.imageBase + 16) & 0xFFFFFFFFL; address != 0; address = MAGIC.rMem64(address - 16))
			pending = trace(address, pending);

		while (pending != -1)
			pending = trace(pending, MAGIC.rMem64(pending - 16));

		allocated = 0;
		free = 0;

		long previous = 0, live = 0;
		for (long block = heap; block < end; block += MAGIC.rMem64(block))
		{
			long size = MAGIC.rMem64(block);
			long obj = MAGIC.rMem64(block + 8);

			if (obj > 0 && MAGIC.rMem64(obj - 16) != 0)
			{
				MAGIC.wMem64(obj - 16, 0L);
				live += size;
				continue;
			}

			if (previous != 0 && previous + MAGIC.rMem64(previous) == block)
			{
				MAGIC.wMem64(previous, MAGIC.rMem64(previous) + size);
				continue;
			}

			if (previous == 0)
				free = block;
			else
				MAGIC.wMem64(previous + 8, -block);

			MAGIC.wMem64(block + 8, 0L);
			previous = block;
		}

		threshold = live >>> 1;
	}

	public static SArray newArray(int length, int dim, int size, int type, Object unit)
	{
		if (length < 0)
			throw new NegativeArraySizeException();

		int scalar = MAGIC.getInstScalarSize("SArray");
		int refs = MAGIC.getInstRelocEntries("SArray");

		if (dim > 1 || size < 0)
		{
			if (length > 0x7FFFFFFF - refs)
				throw new OutOfMemoryError();

			refs += length;
		}
		else
		{
			if (size <= 0 || length > (0x7FFFFFFF - scalar) / size)
				throw new OutOfMemoryError();

			scalar += length * size;
		}

		SArray array = (SArray) newInstance(scalar, refs, MAGIC.clssDesc("SArray"));
		array.length = length;
		array._r_dim = dim;
		array._r_stdType = type;
		array._r_unitType = unit;
		return array;
	}

	public static void newMultArray(SArray[] parent, int level, int dest, int length, int dim, int size, int type, Object unit)
	{
		if (length < 0)
			throw new NegativeArraySizeException();

		for (int i = 0; i < parent.length; i++)
		{
			if (level + 1 < dest)
				newMultArray((SArray[]) (Object) parent[i], level + 1, dest, length, dim, size, type, unit);
			else
				parent[i] = newArray(length, dim - level, size, type, unit);
		}
	}

	public static boolean isInstance(Object value, SClassDesc type, boolean cast)
	{
		return SClassDesc.check(value, type, cast);
	}

	public static SIntfMap isImplementation(Object value, SIntfDesc type, boolean cast)
	{
		return SIntfMap.find(value, type, cast);
	}

	public static boolean isArray(SArray array, int type, Object unit, int dim, boolean cast)
	{
		return SArray.check(array, type, unit, dim, cast);
	}

	public static void checkArrayStore(SArray dest, SArray entry)
	{
		SArray.checkStore(dest, entry);
	}
}
