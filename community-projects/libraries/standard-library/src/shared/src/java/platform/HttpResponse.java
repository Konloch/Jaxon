package java.platform;

import java.io.InputStream;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public abstract class HttpResponse extends InputStream
{
	public abstract int getResponseCode();
	public abstract String getETag();

	public static boolean matches(String name, String lower)
	{
		if (name.length() != lower.length())
			return false;

		for (int i = 0; i < name.length(); i++)
		{
			char c = name.charAt(i);
			if (c >= 'A' && c <= 'Z')
				c = (char) (c + 32);

			if (c != lower.charAt(i))
				return false;
		}

		return true;
	}
}
