package java.net;

import java.platform.Network;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public class NativeNetwork implements Network
{
	@Override
	public SocketHandle createSocket()
	{
		return new Net();
	}
}
