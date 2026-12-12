package java.platform;

import java.net.SocketHandle;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public interface Network
{
	//Each endpoint needs its own handle, including connections accepted by a server.
	SocketHandle createSocket();
}
