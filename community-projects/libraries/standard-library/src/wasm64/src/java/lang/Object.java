package java.lang;

import rte.SClassDesc;

public class Object
{
	public SClassDesc _r_type;
	public Object _r_next;
	public int _r_relocEntries, _r_scalarSize;

	public int hashCode()
	{
		long address = MAGIC.cast2Ref(this);
		int hash = (int) (address ^ address >>> 32);
		return (hash ^ hash >>> 16) * 0x9E3779B9;
	}

	public boolean equals(Object o)
	{
		return this == o;
	}

	public String toString()
	{
		return "Object";
	}
}
