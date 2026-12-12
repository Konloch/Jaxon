package rte;

import kernel.windows.Win64;

/**
 * Windows AMD64 runtime with S. Frenz's SJC type and array checks.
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
			rtError();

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
		SClassDesc check;

		if (o == null)
		{
			return asCast; //null matches all
			//null is not an instance
		}

		check = o._r_type;
		while (check != null)
		{
			if (check == dest)
				return true;
			check = check.parent;
		}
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
		//in fact newEntry is of type "Object", SArray elements are not valid always - but this is faster for _r_dim>1 which needs SArray parm
		if (dest._r_dim > 1)
			isArray(newEntry, dest._r_stdType, dest._r_unitType, dest._r_dim - 1, true); //check array
		else if (dest._r_unitType == null)
			rtError();
		else
		{
			if (dest._r_unitType._r_type == MAGIC.clssDesc("SClassDesc"))
				isInstance(newEntry, (SClassDesc) dest._r_unitType, true);      //check instance
			else
				isImplementation(newEntry, (SIntfDesc) dest._r_unitType, true); //check implementation
		}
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

		MAGIC.inline(0xFF, 0x60, 0x08);       //jump to handler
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
