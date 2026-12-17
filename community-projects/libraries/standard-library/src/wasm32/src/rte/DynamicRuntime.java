package rte;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class DynamicRuntime
{
	public static int currentThrowFrame;
	private static int heap, end, limit, free, allocated, threshold;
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
	private static int grow(int pages)
	{
		return -1;
	}

	@SJC.NoInline
	private static void trap()
	{
	}

	// Each block holds its size and either an object address or a negated free list link.
	private static int allocate(int size)
	{
		int previous = 0;
		for (int block = free; block != 0; block = -MAGIC.rMem32(block + 4))
		{
			int bytes = MAGIC.rMem32(block);
			if (bytes < size)
			{
				previous = block;
				continue;
			}

			int next = -MAGIC.rMem32(block + 4);
			if (bytes - size >= 8)
			{
				MAGIC.wMem32(block + size, bytes - size);
				MAGIC.wMem32(block + size + 4, -next);
				MAGIC.wMem32(block, size);
				next = block + size;
			}

			if (previous == 0)
				free = next;
			else
				MAGIC.wMem32(previous + 4, -next);

			for (int offset = 8; offset < size; offset += 4)
				MAGIC.wMem32(block + offset, 0);

			return block;
		}

		if (heap == 0)
			heap = end = limit = grow(0) << 16;

		if (end < 0 || size > 0x7FFF0000 - end)
			trap();

		if (end + size > limit)
		{
			int pages = (end + size - limit + 65535) >>> 16;
			if (grow(pages) < 0)
				trap();

			limit += pages << 16;
		}

		int address = end;
		end += size;
		MAGIC.wMem32(address, size);
		return address;
	}

	public static Object newInstance(int scalarSize, int relocEntries, SClassDesc type)
	{
		if (scalarSize < 0 || scalarSize > 0x7FFF0000 || relocEntries < 0 || relocEntries > (0x7FFFFFF4 - scalarSize) / 4)
			trap();

		int size = 8 + ((scalarSize + 3) & ~3) + relocEntries * 4;
		int block = allocate(size);
		int address = block + 8 + relocEntries * 4;
		MAGIC.wMem32(block + 4, address);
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
	public static int pin(Object value)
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
	public static Object handle(int address)
	{
		for (Pin p = pins; p != null; p = p.next)
			if (MAGIC.cast2Ref(p.value) == address)
				return p.value;

		return null;
	}

	@SJC.GenCode
	@SJC.NoInline
	public static void release(int address)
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
	private static int trace(int address, int pending)
	{
		int refs = MAGIC.rMem32(address);
		for (int i = 3; i <= refs; i++)
		{
			int target = MAGIC.rMem32(address - i * 4);

			if (target >= heap && target < end && MAGIC.rMem32(target - 8) == 0)
			{
				MAGIC.wMem32(target - 8, pending);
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

		int pending = -1;
		for (int address = MAGIC.rMem32(MAGIC.imageBase + 16); address != 0; address = MAGIC.rMem32(address - 8))
			pending = trace(address, pending);

		while (pending != -1)
			pending = trace(pending, MAGIC.rMem32(pending - 8));

		allocated = 0;
		free = 0;

		int previous = 0, live = 0;
		for (int block = heap; block < end; block += MAGIC.rMem32(block))
		{
			int size = MAGIC.rMem32(block);
			int obj = MAGIC.rMem32(block + 4);

			if (obj > 0 && MAGIC.rMem32(obj - 8) != 0)
			{
				MAGIC.wMem32(obj - 8, 0);
				live += size;
				continue;
			}

			if (previous != 0 && previous + MAGIC.rMem32(previous) == block)
			{
				MAGIC.wMem32(previous, MAGIC.rMem32(previous) + size);
				continue;
			}

			if (previous == 0)
				free = block;
			else
				MAGIC.wMem32(previous + 4, -block);

			MAGIC.wMem32(block + 4, 0);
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
			if (length > 0x1FFFFFFF - refs)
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
