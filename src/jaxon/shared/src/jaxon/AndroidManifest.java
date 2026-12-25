package jaxon;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

/**
 * @author Konloch
 * @date 12/21/2026
 */
class AndroidManifest
{
	private static final String URI = "http://schemas.android.com/apk/res/android";
	private static final int STRING = 3, INTEGER = 16, FLAGS = 17, BOOLEAN = 18;
	private static final int[] RESOURCES = {
			0x01010001, 0x01010003, 0x0101000C, 0x01010010, 0x0101001D, 0x0101001F, 0x01010024,
			0x0101020C, 0x0101021B, 0x0101021C, 0x01010270, 0x010104EA
	};
	private static final String[] STRINGS = {
			"label", "name", "hasCode", "exported", "launchMode", "configChanges", "value",
			"minSdkVersion", "versionCode", "versionName", "targetSdkVersion", "extractNativeLibs",
			"android", URI, "manifest", "package", "uses-sdk", "application", "activity",
			"android.app.NativeActivity", "meta-data", "android.app.lib_name", "jaxon",
			"intent-filter", "action", "android.intent.action.MAIN", "category", "android.intent.category.LAUNCHER"
	};
	private final String[] strings;
	private ByteBuffer out;

	private AndroidManifest(boolean internet)
	{
		strings = Arrays.copyOf(STRINGS, STRINGS.length + (internet ? 5 : 3));

		if (internet)
		{
			strings[STRINGS.length] = "uses-permission";
			strings[STRINGS.length + 1] = "android.permission.INTERNET";
		}
	}

	static int versionCode(String value) throws IOException
	{
		if (value == null)
			return 1;

		long code = 0;
		for (int i = 0; i < value.length(); i++)
		{
			char c = value.charAt(i);
			code = code * 10 + c - '0';
			if (c < '0' || c > '9' || code > 2100000000)
				throw new IOException("Android versionCode must be an integer between 1 and 2100000000");
		}

		if (code == 0)
			throw new IOException("Android versionCode must be positive");

		return (int) code;
	}

	static byte[] create(String name, String packageName, String version, int code, boolean internet) throws IOException
	{
		return new AndroidManifest(internet).manifest(name, packageName, version, code, internet);
	}

	private byte[] manifest(String name, String packageName, String version, int code, boolean internet) throws IOException
	{
		if (name.length() > 32767 || packageName.length() > 255 || version != null && version.length() > 32767)
			throw new IOException("Android label, package or version name too long");

		strings[strings.length - 3] = version == null ? "" : version;
		strings[strings.length - 2] = name;
		strings[strings.length - 1] = packageName;
		int length = name.length() + packageName.length() + strings[strings.length - 3].length();
		out = ByteBuffer.allocate(4096 + 2 * length).order(ByteOrder.LITTLE_ENDIAN);
		out.putInt(0x00080003).putInt(0);
		pool();

		node(0x100, 24);
		out.putInt(index("android")).putInt(index(URI));

		start("manifest", version == null ? 2 : 3);
		attribute("versionCode", INTEGER, code);

		if (version != null)
			attribute("versionName", STRING, strings.length - 3);

		attribute("package", STRING, strings.length - 1);

		start("uses-sdk", 2);
		attribute("minSdkVersion", INTEGER, 26);
		attribute("targetSdkVersion", INTEGER, 36);
		end("uses-sdk");

		if (internet)
		{
			start("uses-permission", 1);
			attribute("name", STRING, index("android.permission.INTERNET"));
			end("uses-permission");
		}

		start("application", 3);
		attribute("label", STRING, strings.length - 2);
		attribute("hasCode", BOOLEAN, 0);
		attribute("extractNativeLibs", BOOLEAN, 0);

		start("activity", 4);
		attribute("name", STRING, index("android.app.NativeActivity"));
		attribute("exported", BOOLEAN, -1);
		attribute("launchMode", INTEGER, 2); //singleTask
		attribute("configChanges", FLAGS, 0xDA0);

		start("meta-data", 2);
		attribute("name", STRING, index("android.app.lib_name"));
		attribute("value", STRING, index("jaxon"));
		end("meta-data");

		start("intent-filter", 0);
		start("action", 1);
		attribute("name", STRING, index("android.intent.action.MAIN"));
		end("action");
		start("category", 1);
		attribute("name", STRING, index("android.intent.category.LAUNCHER"));
		end("category");
		end("intent-filter");

		end("activity");
		end("application");
		end("manifest");

		node(0x101, 24);
		out.putInt(index("android")).putInt(index(URI));
		out.putInt(4, out.position());
		return Arrays.copyOf(out.array(), out.position());
	}

	private void pool()
	{
		int start = out.position(), data = 28 + 4 * strings.length;
		out.putInt(0x001C0001).putInt(0).putInt(strings.length).putInt(0).putInt(0).putInt(data).putInt(0);
		out.position(start + data);

		for (int i = 0; i < strings.length; i++)
		{
			String value = strings[i];
			out.putInt(start + 28 + i * 4, out.position() - start - data);
			out.putShort((short) value.length());
			for (int j = 0; j < value.length(); j++)
				out.putShort((short) value.charAt(j));

			out.putShort((short) 0);
		}

		out.position((out.position() + 3) & -4);
		out.putInt(start + 4, out.position() - start);

		out.putInt(0x00080180).putInt(8 + 4 * RESOURCES.length);
		for (int i = 0; i < RESOURCES.length; i++)
			out.putInt(RESOURCES[i]);
	}

	private int index(String name) throws IOException
	{
		for (int i = 0; i < strings.length; i++)
			if (name.equals(strings[i]))
				return i;

		throw new IOException("Missing Android manifest string " + name);
	}

	private void node(int type, int length)
	{
		out.putInt(0x00100000 | type).putInt(length).putInt(1).putInt(-1);
	}

	private void start(String name, int count) throws IOException
	{
		node(0x102, 36 + 20 * count);
		out.putInt(-1).putInt(index(name)).putInt(0x00140014).putInt(count).putInt(0);
	}

	private void attribute(String name, int type, int value) throws IOException
	{
		int id = index(name);
		out.putInt(id < RESOURCES.length ? index(URI) : -1).putInt(id);
		out.putInt(type == STRING ? value : -1).putInt(8 | type << 24).putInt(value);
	}

	private void end(String name) throws IOException
	{
		node(0x103, 24);
		out.putInt(-1).putInt(index(name));
	}
}
