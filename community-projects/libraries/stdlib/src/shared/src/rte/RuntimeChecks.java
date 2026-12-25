package rte;

/**
 * @author Konloch
 * @since 12/12/2026
 */
public class RuntimeChecks
{
	static void diagnostic(String message)
	{
		// A failure during startup can precede stream initialization or console registration.
		if (message != null && java.platform.Platform.hasConsole() && System.err != null)
			System.err.println(message);
	}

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
