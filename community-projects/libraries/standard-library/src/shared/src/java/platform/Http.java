package java.platform;

import java.net.*;
import java.io.IOException;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public interface Http
{
	HttpResponse open(URL url, int connectTimeout, int readTimeout) throws IOException;
	HttpResponse open(URL url, int connectTimeout, int readTimeout, String ifNoneMatch) throws IOException;
}
