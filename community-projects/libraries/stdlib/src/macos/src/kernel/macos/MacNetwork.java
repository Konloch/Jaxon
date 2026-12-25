package kernel.macos;

import java.net.SocketHandle;
import java.platform.Network;

/**
 * @author Konloch
 * @date 12/19/2026
 */
public final class MacNetwork implements Network
{
	@Override
	public SocketHandle createSocket()
	{
		return new MacSocket();
	}
}
