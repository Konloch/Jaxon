package java.lang;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public final class Math
{
	private Math()
	{
	}

	public static int min(int a, int b)
	{
		return a < b ? a : b;
	}

	public static int max(int a, int b)
	{
		return a > b ? a : b;
	}
}
