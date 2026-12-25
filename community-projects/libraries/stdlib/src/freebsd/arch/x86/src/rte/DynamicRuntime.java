package rte;

import kernel.linux.Linux;

/**
 * FreeBSD i386 runtime with S. Frenz's SJC type and array checks.
 *
 * @author Konloch
 * @author S. Frenz
 * @date 12/22/2026
 */
public class DynamicRuntime
{
	private static final int MMAP = 477, EXIT = 1, MEMBLOCK = 1024 * 1024;
	private static final int PROT_READ = 1, PROT_WRITE = 2, MAP_PRIVATE = 2, MAP_ANONYMOUS = 0x1000;
	private static int nextFreeAddr, memFree;
	public static int objCnt;
	public static int currentThrowFrame;

	public static Object newInstance(int scalarSize, int relocEntries, SClassDesc type)
	{
		long refs = (long) relocEntries * MAGIC.ptrSize;
		long bytes = refs + ((scalarSize + 3L) & ~3L);
		if (bytes <= 0 || bytes > 0x7FFFFFFF)
			rtError();

		//Anonymous mappings are zero-filled. Allocate small objects from the current block.
		int size = (int) bytes, base;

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

		Object instance = MAGIC.cast2Obj(base + (int) refs);
		instance._r_type = type;
		objCnt++;
		return instance;
	}

	private static int allocMem(int size)
	{
		int address = (int) Linux.syscall(MMAP, 0, size, PROT_READ | PROT_WRITE, MAP_PRIVATE | MAP_ANONYMOUS, -1, 0);
		if (address < 0 && address >= -4095)
			exit(-1);

		return address;
	}

	public static SArray newArray(int length, int arrDim, int entrySize, int stdType, Object unitType)
	{
		if (length < 0)
			throw new NegativeArraySizeException();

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
		if (length < 0)
			throw new NegativeArraySizeException();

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
		return SClassDesc.check(o, dest, asCast);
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
		SArray.checkStore(dest, newEntry);
	}

	public static void doThrow(Throwable t)
	{
		if (currentThrowFrame != 0)
			ThrowFrame.unwind(currentThrowFrame, t);

		if (t != null)
			RuntimeChecks.diagnostic(t.detailMessage);

		rtError();
	}

	public static void rtError()
	{
		RuntimeChecks.diagnostic("Runtime error");

		exit(-1);
	}

	public static void exit(int status)
	{
		Linux.call(EXIT, status, 0, 0);
	}
}
