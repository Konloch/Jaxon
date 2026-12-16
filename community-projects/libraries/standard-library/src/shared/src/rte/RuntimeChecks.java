package rte;

/**
 * @author Konloch
 * @since 12/12/2026
 */
public class RuntimeChecks
{
	public static void nullException()
	{
		throw new NullPointerException();
	}

	public static void boundException(Object array, int index)
	{
		throw new ArrayIndexOutOfBoundsException(index);
	}

	public static void arithmeticException()
	{
		throw new ArithmeticException("/ by zero");
	}

	public static void negativeArraySize()
	{
		throw new NegativeArraySizeException();
	}
}
