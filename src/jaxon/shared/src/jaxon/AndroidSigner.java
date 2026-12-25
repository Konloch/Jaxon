package jaxon;

import java.io.*;
import java.nio.charset.StandardCharsets;

/**
 * Signing identity for APK Signature Scheme v2.
 *
 * @author Konloch
 * @date 12/21/2026
 */
class AndroidSigner implements Closeable
{
	private static final byte[] SHA256_RSA = {48, 13, 6, 9, 42, -122, 72, -122, -9, 13, 1, 1, 11, 5, 0};
	private static final byte[] COMMON_NAME = {6, 3, 85, 4, 3};
	private static final byte[] SERIAL = {2, 1, 1};
	private final AndroidKey key;
	final byte[] publicKey, certificate;

	AndroidSigner(AndroidSigning signing) throws IOException
	{
		key = new AndroidKey();

		try
		{
			if (signing != null)
			{
				publicKey = key.open(signing);
				certificate = key.certificate;
				return;
			}

			publicKey = key.open();
			certificate = certificate(key, publicKey, false);
		}
		catch (IOException e)
		{
			close();
			throw e;
		}
	}

	static byte[] certificate(AndroidKey key, byte[] publicKey, boolean release) throws IOException
	{
		ByteArrayOutputStream name = new ByteArrayOutputStream();
		name.write(COMMON_NAME);
		name.write(field(12, (release ? "Jaxon Android Release" : "Jaxon Android Debug").getBytes(StandardCharsets.UTF_8)));
		byte[] owner = field(48, field(49, field(48, name.toByteArray())));

		ByteArrayOutputStream validity = new ByteArrayOutputStream();
		if (release)
		{
			int days = (int) (System.currentTimeMillis() / 86400000L);
			validity.write(date(days));
			validity.write(date(days + 10950));
		}
		else
		{
			validity.write(field(23, "240101000000Z".getBytes(StandardCharsets.UTF_8)));
			validity.write(field(24, "20740101000000Z".getBytes(StandardCharsets.UTF_8)));
		}

		ByteArrayOutputStream body = new ByteArrayOutputStream();
		body.write(SERIAL);
		body.write(SHA256_RSA);
		body.write(owner);
		body.write(field(48, validity.toByteArray()));
		body.write(owner);
		body.write(publicKey);
		byte[] encoded = field(48, body.toByteArray());

		ByteArrayOutputStream result = new ByteArrayOutputStream();
		result.write(encoded);
		result.write(SHA256_RSA);
		result.write(field(3, key.sign(encoded)));
		return field(48, result.toByteArray());
	}

	private static byte[] date(int days)
	{
		int year = 1970;
		int[] months = {31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31};
		while (true)
		{
			boolean leap = year % 4 == 0 && (year % 100 != 0 || year % 400 == 0);
			int length = leap ? 366 : 365;
			if (days < length)
			{
				if (leap)
					months[1] = 29;

				break;
			}

			days -= length;
			year++;
		}

		int month = 0;
		while (days >= months[month])
			days -= months[month++];

		String value = (year * 10000 + (month + 1) * 100 + days + 1) + "000000Z";
		if (year < 2050)
			return field(23, value.substring(2).getBytes(StandardCharsets.UTF_8));

		return field(24, value.getBytes(StandardCharsets.UTF_8));
	}

	static byte[] field(int tag, byte[] data)
	{
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		int length = data.length + (tag == 3 ? 1 : 0);
		out.write(tag);

		if (length >= 256)
		{
			out.write(0x82);
			out.write(length >> 8);
		}
		else if (length >= 128)
			out.write(0x81);

		out.write(length);

		if (tag == 3)
			out.write(0);

		out.write(data, 0, data.length);
		return out.toByteArray();
	}

	byte[] sign(byte[] data) throws IOException
	{
		return key.sign(data);
	}

	@Override
	public void close() throws IOException
	{
		key.close();
	}
}
