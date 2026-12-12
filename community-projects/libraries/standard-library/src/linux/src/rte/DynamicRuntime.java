package rte;

/**
 * @author S. Frenz
 * @since 7/18/2024
 */
public class DynamicRuntime
{
	public static int objCnt;
	
	private final static int MEMBLOCK = 1024 * 1024; //1 MB per block
	private final static int BLOCKMAX = 64 * 1024;   //allocate objects up to 64 KB in memblock
	private static final int MMAP2 = 192, PROT_READ = 1, PROT_WRITE = 2, MAP_PRIVATE = 2, MAP_ANONYMOUS = 32;
	private static int nextFreeAddr, memFree;

	public static int currentThrowFrame;
	
	public static Object newInstance(int scalarSize, int relocEntries, rte.SClassDesc type)
	{
		int addr, rs, size;
		Object me;
		
		//get informations
		rs = relocEntries * MAGIC.ptrSize;
		scalarSize = (scalarSize + MAGIC.ptrSize - 1) & ~(MAGIC.ptrSize - 1);
		size = rs + scalarSize;
		if (size > BLOCKMAX)
			addr = allocMem(size); //allocate special block
		else
		{ //allocate inside the pool
			if (size > memFree)
			{
				nextFreeAddr = allocMem(MEMBLOCK);
				memFree = MEMBLOCK;
			}
			addr = nextFreeAddr;
			memFree -= size;
			nextFreeAddr += size;
		}
		//prepare object
		setMem32(addr, size >> 2, 0); //clear memory
		me = MAGIC.cast2Obj(addr + rs); //place object
		me._r_type = type; //set type
		objCnt++;
		return me;
	}
	
	private static int allocMem(int size)
	{
		int result = 0;

		//Use anonymous mappings so libc can manage the program break independently.
		MAGIC.inline(0x53, 0x56, 0x57, 0x55); // push ebx, esi, edi, ebp
		MAGIC.inline(0xB8); MAGIC.inline32(MMAP2);
		MAGIC.inline(0x31, 0xDB); // address = 0
		MAGIC.inline(0x8B, 0x4D); MAGIC.inlineOffset(1, size);
		MAGIC.inline(0xBA); MAGIC.inline32(PROT_READ | PROT_WRITE);
		MAGIC.inline(0xBE); MAGIC.inline32(MAP_PRIVATE | MAP_ANONYMOUS);
		MAGIC.inline(0xBF); MAGIC.inline32(-1);
		MAGIC.inline(0x31, 0xED); // page offset = 0
		MAGIC.inline(0xCD, 0x80);
		MAGIC.inline(0x5D, 0x5F, 0x5E, 0x5B); // pop ebp, edi, esi, ebx
		MAGIC.inline(0x89, 0x45); MAGIC.inlineOffset(1, result);

		//Valid i386 mappings can have the high bit set.
		if (result < 0 && result >= -4095)
			exit(-1);

		return result;
	}
	
	private static void setMem32(int addr, int cnt, int val)
	{
		MAGIC.inline(x86.PUSH_REGISTER);                 //push edi
		MAGIC.inline(x86.CLEAR_DIRECTION_FLAG);                      //cld
		MAGIC.inline(x86.MOVE_MEMORY_TO_REGISTER, 0x7D, 0x10);  //mov edi,[ebp+16]
		MAGIC.inline(x86.MOVE_MEMORY_TO_REGISTER, 0x45, 0x08);  //mov eax,[ebp+8]
		MAGIC.inline(x86.MOVE_MEMORY_TO_REGISTER, 0x4D, 0x0C);  //mov ecx,[ebp+12]
		MAGIC.inline(x86.REPETITIVE_STORE_STRING, 0xAB);          //rep stosd
		MAGIC.inline(x86.POP_REGISTER);                  //pop edi
	}
	
	public static rte.SArray newArray(int length, int arrDim, int entrySize, int stdType, Object unitType)
	{
		int scS, rlE;
		rte.SArray me;
		
		scS = MAGIC.getInstScalarSize("SArray");
		rlE = MAGIC.getInstRelocEntries("SArray");
		if (arrDim > 1 || entrySize < 0)
			rlE += length; //objects => rlE will become bigger
		else
			scS += length * entrySize; //entrySize>0 => scS will become bigger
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
			ThrowFrame.unwind(currentThrowFrame, t);
		if (t != null && t.detailMessage != null)
			System.out.println(t.detailMessage);
		rtError();
	}
	
	public static void rtError()
	{
		System.out.println("Runtime error");
		exit(-1);
	}
	
	public static void exit(int status)
	{
		MAGIC.inline(x86.IMMEDIATE_DWORD, 0x01, 0x00, 0x00, 0x00);  //mov eax,1 (terminate process)
		MAGIC.inline(x86.MOVE_MEMORY_TO_REGISTER, 0x5D, 0x08);                  //mov ebx,[ebp+8] (exit code)
		MAGIC.inline(x86.SYSCALL, 0x80);                            //call kernel
	}
}
