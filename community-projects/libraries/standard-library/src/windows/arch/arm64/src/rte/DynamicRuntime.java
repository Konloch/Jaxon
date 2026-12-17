package rte;

import kernel.windows.Win64;

/**
 * Windows ARM64 runtime with S. Frenz's SJC type and array checks.
 *
 * @author Konloch
 * @author S. Frenz
 * @since 12/10/2026
 */
public class DynamicRuntime
{
	public static int objCnt;
	public static long currentThrowFrame;

	public static Object newInstance(int scalarSize, int relocEntries, SClassDesc type)
	{
		long refs = (long) relocEntries * MAGIC.ptrSize;
		long size = refs + ((scalarSize + 7L) & ~7L);
		if (size <= 0 || size > 0x7FFFFFFF)
			rtError();

		long base = Win64.allocate((int) size);
		Object instance = MAGIC.cast2Obj(base + refs);
		instance._r_type = type;
		objCnt++;
		return instance;
	}

	public static SArray newArray(int length, int arrDim, int entrySize, int stdType, Object unitType)
	{
		int scS, rlE;
		SArray me;

		if (length < 0)
			throw new NegativeArraySizeException();

		scS = MAGIC.getInstScalarSize("SArray");
		rlE = MAGIC.getInstRelocEntries("SArray");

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

		me = (SArray) newInstance(scS, rlE, MAGIC.clssDesc("SArray"));
		me.length = length;
		me._r_dim = arrDim;
		me._r_stdType = stdType;
		me._r_unitType = unitType;
		return me;
	}

	public static void newMultArray(SArray[] parent, int curLevel, int destLevel, int length, int arrDim, int entrySize, int stdType, Object unitType)
	{
		int i;

		if (length < 0)
			throw new NegativeArraySizeException();

		if (curLevel + 1 < destLevel) //step down one level
		{
			curLevel++;
			for (i = 0; i < parent.length; i++)
			{
				newMultArray((SArray[]) ((Object) parent[i]), curLevel, destLevel, length, arrDim, entrySize, stdType, unitType);
			}
		}
		else //create the new entries
		{
			destLevel = arrDim - curLevel;
			for (i = 0; i < parent.length; i++)
			{
				parent[i] = newArray(length, destLevel, entrySize, stdType, unitType);
			}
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
			unwind(currentThrowFrame, t);

		if (t != null && t.detailMessage != null && System._system != null)
			System.out.println(t.detailMessage);

		rtError();
	}

	private static void unwind(long frame, Throwable exception)
	{
		MAGIC.inline32(0xF94013A9, 0xF9400BAA); //frame, exception
		MAGIC.inline32(0xF900192A, 0xF940052B); //store exception, load handler

		MAGIC.inline32(0xA9415133, 0xA942293D); //restore class, instance, frame and stack
		MAGIC.inline32(0x9100015F, 0xD61F0160); //mov sp,x10; br x11
	}

	public static void rtError()
	{
		exit(-1);
	}

	public static void exit(int status)
	{
		Win64.exit(status);
	}
}
