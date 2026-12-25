package java.nio.charset;

/**
 * @author Konloch
 * @since 12/8/2026
 */
public enum Charset
{
	UTF_8;

	public CharsetDecoder newDecoder()
	{
		return new CharsetDecoder();
	}
}
