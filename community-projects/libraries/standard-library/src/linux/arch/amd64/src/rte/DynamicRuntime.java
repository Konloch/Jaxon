package rte;

import kernel.linux.Linux;

/**
 * Linux AMD64 runtime with S. Frenz's SJC type and array checks.
 *
 * @author Konloch
 * @author S. Frenz
 * @since 12/11/2026
 */
public class DynamicRuntime
{
	private static final int MMAP = 9, EXIT = 60, MEMBLOCK = 1024 * 1024;
	private static final int PROT_READ = 1, PROT_WRITE = 2, MAP_PRIVATE = 2, MAP_ANONYMOUS = 32;
	private static long nextFreeAddr, memFree;
	public static int objCnt;
	public static long currentThrowFrame;

	public static Object newInstance(int scalarSize, int relocEntries, SClassDesc type)
	{
		long refs = (long) relocEntries * MAGIC.ptrSize;
		long size = refs + ((scalarSize + 7L) & ~7L);
		if (size <= 0 || size > 0x7FFFFFFF)
			rtError();

		//Anonymous mappings are zero-filled. Allocate small objects from the current block.
		long base;

		if (size > MEMBLOCK)
			base = allocMem(size);
		else
		{
			if (size > memFree)
			{
				nextFreeAddr = allocMem(MEMBLOCK);
				memFree = MEMBLOCK;
			}

			base = nextFreeAddr;
			nextFreeAddr += size;
			memFree -= size;
		}

		Object instance = MAGIC.cast2Obj(base + refs);
		instance._r_type = type;
		objCnt++;
		return instance;
	}

	private static long allocMem(long size)
	{
		long address = Linux.syscall(MMAP, 0, size, PROT_READ | PROT_WRITE, MAP_PRIVATE | MAP_ANONYMOUS, -1, 0);
		if (address < 0)
			exit(-1);

		return address;
	}

	public static SArray newArray(int length, int arrDim, int entrySize, int stdType, Object unitType)
	{
		if (length < 0)
			rtError();

		int scS = MAGIC.getInstScalarSize("SArray");
		int rlE = MAGIC.getInstRelocEntries("SArray");

		if (arrDim > 1 || entrySize < 0)
		{
			if (length > 0x7FFFFFFF - rlE)
				rtError();

			rlE += length;
		}
		else
		{
			long size = (long) length * entrySize + scS;
			if (size > 0x7FFFFFFF)
				rtError();

			scS = (int) size;
		}

		SArray me = (SArray) newInstance(scS, rlE, MAGIC.clssDesc("SArray"));
		me.length = length;
		me._r_dim = arrDim;
		me._r_stdType = stdType;
		me._r_unitType = unitType;
		return me;
	}

	public static void newMultArray(SArray[] parent, int curLevel, int destLevel, int length, int arrDim, int entrySize, int stdType, Object unitType)
	{
		if (curLevel + 1 < destLevel)
		{
			curLevel++;
			for (int i = 0; i < parent.length; i++)
				newMultArray((SArray[]) ((Object) parent[i]), curLevel, destLevel, length, arrDim, entrySize, stdType, unitType);
		}
		else
		{
			destLevel = arrDim - curLevel;
			for (int i = 0; i < parent.length; i++)
				parent[i] = newArray(length, destLevel, entrySize, stdType, unitType);
		}
	}

	public static boolean isInstance(Object o, SClassDesc dest, boolean asCast)
	{
		if (o == null)
			return asCast;

		for (SClassDesc check = o._r_type; check != null; check = check.parent)
			if (check == dest)
				return true;

		if (asCast)
			rtError();

		return false;
	}

	public static SIntfMap isImplementation(Object o, SIntfDesc dest, boolean asCast)
	{
		return SIntfMap.find(o, dest, asCast);
	}

	public static boolean isArray(SArray o, int stdType, Object unitType, int arrDim, boolean asCast)
	{
		return SArray.check(o, stdType, unitType, arrDim, asCast);
	}

	public static void checkArrayStore(SArray dest, SArray newEntry)
	{
		if (dest._r_dim > 1)
			isArray(newEntry, dest._r_stdType, dest._r_unitType, dest._r_dim - 1, true);
		else if (dest._r_unitType == null)
			rtError();
		else if (dest._r_unitType._r_type == MAGIC.clssDesc("SClassDesc"))
			isInstance(newEntry, (SClassDesc) dest._r_unitType, true);
		else
			isImplementation(newEntry, (SIntfDesc) dest._r_unitType, true);
	}

	public static void doThrow(Throwable t)
	{
		if (currentThrowFrame != 0)
			unwind(currentThrowFrame, t);

		if (t != null && t.detailMessage != null && System._system != null)
			System.out.println(t.detailMessage);

		rtError();
	}

	private static void unwind(long frame, Throwable exception)
	{
		MAGIC.wMem64(frame + 48, MAGIC.cast2Ref(exception));

		MAGIC.inline(0x48, 0x8B, 0x45); MAGIC.inlineOffset(1, frame);
		MAGIC.inline(0x48, 0x8B, 0x78, 0x10); //restore rdi
		MAGIC.inline(0x48, 0x8B, 0x70, 0x18); //restore rsi
		MAGIC.inline(0x48, 0x8B, 0x68, 0x20); //restore rbp
		MAGIC.inline(0x48, 0x8B, 0x60, 0x28); //restore rsp
		MAGIC.inline(0xFF, 0x60, 0x08); //jump to handler
	}

	public static void rtError()
	{
		if (System._system != null)
			System.out.println("Runtime error");

		exit(-1);
	}

	public static void exit(int status)
	{
		Linux.call(EXIT, status, 0, 0);
	}
}
