package rte;

/**
 * @author Konloch
 * @since 12/12/2026
 */
public class ClassInitialization
{
	public static void fail(Throwable cause)
	{
		if (cause == null)
			throw new NoClassDefFoundError("Could not initialize class");

		if (cause instanceof Error)
			throw (Error) cause;

		throw new ExceptionInInitializerError(cause);
	}
}
