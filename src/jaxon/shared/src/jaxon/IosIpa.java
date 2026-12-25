package jaxon;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * @author Konloch
 * @date 12/21/2026
 */
public class IosIpa
{
	private static final String PLIST = "Payload/Jaxon.app/Info.plist", EXECUTABLE = "Payload/Jaxon.app/Jaxon";

	static String identifier(String name, String value) throws IOException
	{
		if (value == null)
		{
			StringBuilder id = new StringBuilder("com.konloch.jaxon.");
			name = Jaxon.lower(name);

			for (int i = 0; i < name.length(); i++)
			{
				char c = name.charAt(i);
				id.append(c >= 'a' && c <= 'z' || c >= '0' && c <= '9' ? c : '-');
			}

			value = id.toString();
		}

		boolean start = true;
		for (int i = 0; i < value.length(); i++)
		{
			char c = value.charAt(i);
			if (c != '-' && (c != '.' || start) && (c < '0' || c > '9') && (c < 'A' || c > 'Z') && (c < 'a' || c > 'z'))
				throw new IOException("Invalid iOS bundle identifier " + value);

			start = c == '.';
		}

		if (start || value.indexOf('.') < 0 || value.length() > 255)
			throw new IOException("Invalid iOS bundle identifier " + value);

		return value;
	}

	private static String escape(String value) throws IOException
	{
		StringBuilder text = new StringBuilder();
		for (int i = 0; i < value.length(); i++)
		{
			char c = value.charAt(i);
			if (c == '&')
				text.append("&amp;");
			else if (c == '<')
				text.append("&lt;");
			else if (c == '>')
				text.append("&gt;");
			else if (c < 32)
				throw new IOException("Invalid character in iOS bundle metadata");
			else
				text.append(c);
		}

		return text.toString();
	}

	private static byte[] plist(HostIO host) throws IOException
	{
		String version = host.projectVersion == null ? "1.0.0" : escape(host.projectVersion);
		String text = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
				+ "<plist version=\"1.0\"><dict>\n"
				+ "<key>CFBundleInfoDictionaryVersion</key><string>6.0</string>\n"
				+ "<key>CFBundlePackageType</key><string>APPL</string>\n"
				+ "<key>CFBundleExecutable</key><string>Jaxon</string>\n"
				+ "<key>CFBundleName</key><string>Jaxon</string>\n"
				+ "<key>CFBundleDisplayName</key><string>" + escape(host.applicationName) + "</string>\n"
				+ "<key>CFBundleIdentifier</key><string>" + host.packageName + "</string>\n"
				+ "<key>CFBundleShortVersionString</key><string>" + version + "</string>\n"
				+ "<key>CFBundleVersion</key><string>1</string>\n"
				+ "<key>CFBundleSupportedPlatforms</key><array><string>iPhoneOS</string></array>\n"
				+ "<key>MinimumOSVersion</key><string>15.0</string>\n"
				+ "<key>LSRequiresIPhoneOS</key><true/>\n"
				+ "<key>UIDeviceFamily</key><array><integer>1</integer><integer>2</integer></array>\n"
				+ "<key>UISupportedInterfaceOrientations</key><array>\n"
				+ "<string>UIInterfaceOrientationPortrait</string>\n"
				+ "<string>UIInterfaceOrientationPortraitUpsideDown</string>\n"
				+ "<string>UIInterfaceOrientationLandscapeLeft</string>\n"
				+ "<string>UIInterfaceOrientationLandscapeRight</string></array>\n"
				+ "<key>UIRequiredDeviceCapabilities</key><array><string>arm64</string></array>\n"
				+ "<key>UILaunchScreen</key><dict/>\n"
				+ "<key>UIApplicationSceneManifest</key><dict>\n"
				+ "<key>UIApplicationSupportsMultipleScenes</key><false/>\n"
				+ "<key>UISceneConfigurations</key><dict>\n"
				+ "<key>UIWindowSceneSessionRoleApplication</key><array><dict>\n"
				+ "<key>UISceneConfigurationName</key><string>Default</string>\n"
				+ "<key>UISceneDelegateClassName</key><string>JaxonSceneDelegate</string>\n"
				+ "</dict></array></dict></dict></dict></plist>\n";
		return text.getBytes(StandardCharsets.UTF_8);
	}

	public static void write(HostIO host, byte[] image) throws IOException
	{
		byte[] plist = plist(host);
		int names = PLIST.length() + EXECUTABLE.length();
		ByteBuffer files = ByteBuffer.allocate(60 + names + image.length + plist.length).order(ByteOrder.LITTLE_ENDIAN);
		ByteBuffer directory = ByteBuffer.allocate(92 + names + 22).order(ByteOrder.LITTLE_ENDIAN);
		ZipEntry.write(files, directory, PLIST, plist, 1, 0100644);
		ZipEntry.write(files, directory, EXECUTABLE, image, 1, 0100755);

		int length = directory.position();
		directory.putInt(0x06054B50).putInt(0).putInt(0x00020002);
		directory.putInt(length).putInt(files.position()).putShort((short) 0);

		FileOutputStream out = new FileOutputStream(new File(host.output, "build.ipa"));

		try
		{
			out.write(files.array(), 0, files.position());
			out.write(directory.array(), 0, directory.position());
		}
		finally
		{
			out.close();
		}
	}
}
