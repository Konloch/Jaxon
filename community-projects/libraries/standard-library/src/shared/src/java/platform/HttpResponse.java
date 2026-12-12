package java.platform;

import java.io.InputStream;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public abstract class HttpResponse extends InputStream
{
	public abstract int getResponseCode();
}
