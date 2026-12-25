package jaxon.project;

import sjc.backend.x86.AMD64;
import sjc.compbase.StdTypes;

//Darwin reserves the low four gigabytes. Materialize high static addresses in a register.
/**
 * @author Konloch
 * @since 12/10/2026
 */
class MacAMD64 extends AMD64
{
	@Override
	public boolean supportsVectorLoops()
	{
		return true;
	}

	private boolean wideAddress(int base, Object location, int offset)
	{
		return base == 0 && (mem.getAddrAsLong(location, offset) >>> 32) != 0;
	}

	@Override
	public void genLoadVarVal(int dst, int base, Object location, int offset, int type)
	{
		if (!wideAddress(base, location, offset))
		{
			super.genLoadVarVal(dst, base, location, offset, type);
			return;
		}

		int restore = prepareFreeReg(type == StdTypes.T_FLT || type == StdTypes.T_DBL ? 0 : dst, 0, 0, StdTypes.T_PTR);
		int address = allocReg();
		genLoadVarAddr(address, 0, location, offset);
		super.genLoadVarVal(dst, address, null, 0, type);
		deallocRestoreReg(address, 0, restore);
	}

	@Override
	public void genStoreVarVal(int base, Object location, int offset, int src, int type)
	{
		if (!wideAddress(base, location, offset))
		{
			super.genStoreVarVal(base, location, offset, src, type);
			return;
		}

		int restore = prepareFreeReg(type == StdTypes.T_FLT || type == StdTypes.T_DBL ? 0 : src, 0, 0, StdTypes.T_PTR);
		int address = allocReg();
		genLoadVarAddr(address, 0, location, offset);
		super.genStoreVarVal(address, null, 0, src, type);
		deallocRestoreReg(address, 0, restore);
	}

	@Override
	public void genStoreVarConstVal(int base, Object location, int offset, int value, int type)
	{
		if (!wideAddress(base, location, offset))
		{
			super.genStoreVarConstVal(base, location, offset, value, type);
			return;
		}

		int restore = prepareFreeReg(0, 0, 0, StdTypes.T_PTR);
		int address = allocReg();
		genLoadVarAddr(address, 0, location, offset);
		super.genStoreVarConstVal(address, null, 0, value, type);
		deallocRestoreReg(address, 0, restore);
	}
}
