package java.lang;

import rte.SClassDesc;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class Object
{
	public SClassDesc _r_type;
	public Object _r_next;
	public int _r_relocEntries, _r_scalarSize;

	public int hashCode()
	{
		return identityHash(this);
	}

	static int identityHash(Object value)
	{
		long address = MAGIC.cast2Ref(value);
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
