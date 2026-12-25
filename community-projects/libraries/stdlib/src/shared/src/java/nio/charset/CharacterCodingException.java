package java.nio.charset;

import java.io.IOException;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class CharacterCodingException extends IOException
{
	public CharacterCodingException()
	{
		super("Invalid UTF-8");
	}
}
