package java.net;

/**
 * @author Konloch
 * @since 12/8/2026
 */
public class InetAddress
{
	private static InetAddress loopback;
	private final byte[] address;

	private InetAddress(byte[] address)
	{
		this.address = address;
	}

	public static InetAddress getByAddress(byte[] addr) throws UnknownHostException
	{
		if (addr == null || (addr.length != 4 && addr.length != 16))
			throw new UnknownHostException("Invalid IP address length");
		if (addr.length == 16 && addr[10] == -1 && addr[11] == -1)
		{
			int i = 0;
			while (i < 10 && addr[i] == 0)
				i++;
			if (i == 10)
				return new InetAddress(Arrays.clone(addr, 12, 0, 4));
		}
		return new InetAddress(Arrays.clone(addr));
	}

	public static InetAddress getLoopbackAddress()
	{
		if (loopback == null)
		{
			byte[] addr = new byte[4];
			addr[0] = 127;
			addr[3] = 1;
			loopback = new InetAddress(addr);
		}
		return loopback;
	}

	public byte[] getAddress()
	{
		return Arrays.clone(address);
	}

	public String getHostAddress()
	{
		if (address.length == 4)
			return (address[0] & 255) + "." + (address[1] & 255) + "." + (address[2] & 255) + "." + (address[3] & 255);

		StringBuilder result = new StringBuilder();
		String digits = "0123456789abcdef";
		for (int i = 0; i < 16; i += 2)
		{
			if (i != 0)
				result.append(':');

			int word = ((address[i] & 255) << 8) | (address[i + 1] & 255);
			int shift = 12;
			while (shift > 0 && (word >>> shift) == 0)
				shift -= 4;

			for (; shift >= 0; shift -= 4)
				result.append(digits.charAt((word >>> shift) & 15));
		}

		return result.toString();
	}
}
