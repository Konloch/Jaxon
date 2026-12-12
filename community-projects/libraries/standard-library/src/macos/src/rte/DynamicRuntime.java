package rte;

import kernel.macos.Darwin;

/**
 * Runtime type and array checks adapted from S. Frenz's SJC runtime.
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

		long base = Darwin.call(Darwin.CALLOC, 1, size, 0);
		if(base == 0)
			exit(-1);

		Object instance = MAGIC.cast2Obj(base + refs);
		instance._r_type = type;
		objCnt++;
		return instance;
	}

	public static rte.SArray newArray(int length, int arrDim, int entrySize, int stdType, Object unitType)
	{
		int scS, rlE;
		rte.SArray me;
		
		if(length < 0)
			rtError();

		scS = MAGIC.getInstScalarSize("SArray");
		rlE = MAGIC.getInstRelocEntries("SArray");
		if (arrDim > 1 || entrySize < 0)
		{
			if(length > 0x7FFFFFFF - rlE)
				rtError();

			rlE += length;
		}
		else
		{
			long bytes = (long) length * entrySize + scS;
			if(bytes > 0x7FFFFFFF)
				rtError();

			scS = (int) bytes;
		}

		me = (rte.SArray) newInstance(scS, rlE, MAGIC.clssDesc("SArray"));
		me.length = length;
		me._r_dim = arrDim;
		me._r_stdType = stdType;
		me._r_unitType = unitType;
		return me;
	}
	
	public static void newMultArray(rte.SArray[] parent, int curLevel, int destLevel, int length, int arrDim, int entrySize, int stdType, Object unitType)
	{
		int i;
		
		if (curLevel + 1 < destLevel)
		{ //step down one level
			curLevel++;
			for (i = 0; i < parent.length; i++)
			{
				newMultArray((rte.SArray[]) ((Object) parent[i]), curLevel, destLevel, length, arrDim, entrySize, stdType, unitType);
			}
		}
		else
		{ //create the new entries
			destLevel = arrDim - curLevel;
			for (i = 0; i < parent.length; i++)
			{
				parent[i] = newArray(length, destLevel, entrySize, stdType, unitType);
			}
		}
	}
	
	public static boolean isInstance(Object o, rte.SClassDesc dest, boolean asCast)
	{
		rte.SClassDesc check;
		
		if (o == null)
		{
			if (asCast)
				return true; //null matches all
			return false; //null is not an instance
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
	
	public static rte.SIntfMap isImplementation(Object o, rte.SIntfDesc dest, boolean asCast)
	{
		return SIntfMap.find(o, dest, asCast);
	}
	
	public static boolean isArray(rte.SArray o, int stdType, Object unitType, int arrDim, boolean asCast)
	{
		return SArray.check(o, stdType, unitType, arrDim, asCast);
	}
	
	public static void checkArrayStore(rte.SArray dest, rte.SArray newEntry)
	{
		//in fact newEntry is of type "Object", SArray elements are not valid always - but this is faster for _r_dim>1 which needs SArray parm
		if (dest._r_dim > 1)
			isArray(newEntry, dest._r_stdType, dest._r_unitType, dest._r_dim - 1, true); //check array
		else if (dest._r_unitType == null)
			rtError();
		else
		{
			if (dest._r_unitType._r_type == MAGIC.clssDesc("SClassDesc"))
			{
				isInstance(newEntry, (rte.SClassDesc) dest._r_unitType, true); //check instance
			}
			else
			{
				isImplementation(newEntry, (rte.SIntfDesc) dest._r_unitType, true); //check implementation
			}
		}
	}
	
	public static void doThrow(Throwable t)
	{
		if (currentThrowFrame != 0)
			Darwin.unwind(currentThrowFrame, t);

		if(t != null && t.detailMessage != null && System._system != null)
			System.out.println(t.detailMessage);
		rtError();
	}

	public static void rtError()
	{
		if(System._system != null)
			System.out.println("Runtime error");
		exit(-1);
	}

	public static void exit(int status)
	{
		Darwin.call(Darwin.EXIT, status, 0, 0);
	}
}
