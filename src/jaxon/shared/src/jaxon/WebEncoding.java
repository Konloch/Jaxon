package jaxon;

/**
 * @author Konloch
 * @date 12/17/2026
 */
class WebEncoding
{
	private static final String BASE64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
	private static final String HEX = "0123456789abcdef";

	static String base64(byte[] bytes)
	{
		char[] out = new char[(bytes.length + 2) / 3 * 4];

		int index = 0;
		for (int i = 0; i < bytes.length; i += 3)
		{
			int bits = (bytes[i] & 255) << 16;
			if (i + 1 < bytes.length)
				bits |= (bytes[i + 1] & 255) << 8;
			if (i + 2 < bytes.length)
				bits |= bytes[i + 2] & 255;

			out[index++] = BASE64.charAt(bits >> 18);
			out[index++] = BASE64.charAt(bits >> 12 & 63);
			out[index++] = i + 1 < bytes.length ? BASE64.charAt(bits >> 6 & 63) : '=';
			out[index++] = i + 2 < bytes.length ? BASE64.charAt(bits & 63) : '=';
		}

		return new String(out);
	}

	static String quote(String value)
	{
		StringBuilder out = new StringBuilder(value.length() + 2);
		out.append('"');

		for (int i = 0; i < value.length(); i++)
		{
			char c = value.charAt(i);

			if (c == '"' || c == '\\')
				out.append('\\').append(c);
			else if (c < 32 || c > 126 || c == '<' || c == '>' || c == '&')
			{
				out.append('\\').append('u');
				out.append(HEX.charAt(c >> 12));
				out.append(HEX.charAt(c >> 8 & 15));
				out.append(HEX.charAt(c >> 4 & 15));
				out.append(HEX.charAt(c & 15));
			}
			else
				out.append(c);
		}

		out.append('"');
		return out.toString();
	}

	static String attribute(String value)
	{
		StringBuilder out = new StringBuilder(value.length());

		for (int i = 0; i < value.length(); i++)
		{
			char c = value.charAt(i);

			if (c == '&')
				out.append("&amp;");
			else if (c == '<')
				out.append("&lt;");
			else if (c == '>')
				out.append("&gt;");
			else if (c == '"')
				out.append("&quot;");
			else if (c == '\'')
				out.append("&#39;");
			else if (c == '\n')
				out.append("&#10;");
			else if (c == '\r')
				out.append("&#13;");
			else if (c == '\t')
				out.append("&#9;");
			else
				out.append(c);
		}

		return out.toString();
	}
}
