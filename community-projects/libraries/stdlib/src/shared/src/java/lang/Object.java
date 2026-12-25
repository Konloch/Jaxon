package java.lang;

import rte.SClassDesc;

/**
 * @author Konloch
 * @since 7/17/2024
 */
public class Object
{
	public SClassDesc _r_type; //fixed by compiler: reloc-position 0
	
	public int hashCode()
	{
		return identityHash(this);
	}

	static int identityHash(Object value)
	{
		// The desktop runtimes keep objects at a fixed address. Mix aligned addresses before bucketing.
		long address = MAGIC.cast2Ref(value);
		int hash = (int) (address ^ address >>> 32);
		return (hash ^ hash >>> 16) * 0x9E3779B9;
	}
	
	/**
	 * Equals comparision which should be implemented by the developers when you have variables that can be compared.
	 *
	 * @param o Any object to compare against
	 * @return True or false if the object equals this class, either by direct comparison or variable contents
	 */
	public boolean equals(Object o)
	{
		return this == o;
	}
	
	/**
	 * Return the contents of the object as a String
	 *
	 * @return The class-name along with any variables the developers decided to include
	 */
	public String toString()
	{
		return "Object";
	}
}
