package rte;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class WasmHost
{
	public static Object __jaxon_newArray(int type, int length)
	{
		switch (type)
		{
			case 'B':
				return new byte[length];
			case 'Z':
				return new boolean[length];
			case 'S':
				return new short[length];
			case 'C':
				return new char[length];
			case 'I':
				return new int[length];
			case 'J':
				return new long[length];
			case 'F':
				return new float[length];
			case 'D':
				return new double[length];
		}

		throw new IllegalArgumentException();
	}

	private static SArray array(Object value)
	{
		if (value == null || value._r_type != MAGIC.clssDesc("SArray"))
			throw new IllegalArgumentException();

		SArray array = (SArray) value;
		if (array._r_dim != 1 || array._r_unitType != null)
			throw new IllegalArgumentException();

		return array;
	}

	public static long __jaxon_data(Object value)
	{
		return MAGIC.cast2Ref(array(value)) + MAGIC.getInstScalarSize("SArray");
	}

	public static int __jaxon_length(Object value)
	{
		return array(value).length;
	}

	public static String __jaxon_string(char[] value)
	{
		return new String(value);
	}

	public static char[] __jaxon_chars(String value)
	{
		char[] chars = new char[value.count];
		for (int i = 0; i < chars.length; i++)
			chars[i] = value.value[i];

		return chars;
	}

	public static void __jaxon_release(long address)
	{
		DynamicRuntime.release(address);
	}
}
