package jaxon;

import java.io.*;
import java.nio.charset.StandardCharsets;

/**
 * @author Konloch
 * @since 12/11/2026
 */
class UnixSDK
{
	private static final String JAVA = "#!/bin/sh\nprintf '%s\\n' 'java version \"1.8.0_331\"' >&2\n";
	private static final String JAVAC = "#!/bin/sh\nprintf '%s\\n' 'javac 1.8.0_331'\n";
	private static final String RELEASE = "JAVA_VERSION=\"1.8.0_331\"\nIMPLEMENTOR=\"Jaxon\"\n";
	// The blank SDK's empty ZIP has a PACK200 archive comment.
	private static final byte[] RT_JAR = {80, 75, 5, 6, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 7, 0, 80, 65, 67, 75, 50, 48, 48};

	static void apply(InstallationFiles installer, File sdk, boolean install) throws IOException
	{
		installer.change(new File(sdk, "bin/java"), install ? JAVA.getBytes(StandardCharsets.UTF_8) : null, 0755);
		installer.change(new File(sdk, "bin/javac"), install ? JAVAC.getBytes(StandardCharsets.UTF_8) : null, 0755);
		installer.change(new File(sdk, "jre/lib/rt.jar"), install ? RT_JAR : null);
		installer.change(new File(sdk, "release"), install ? RELEASE.getBytes(StandardCharsets.UTF_8) : null);

		if (Host.macOS())
		{
			String info = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<plist version=\"1.0\"><dict>\n"
					+ "<key>CFBundleIdentifier</key><string>com.konloch.jaxon.jdk</string>\n"
					+ "<key>CFBundleName</key><string>Jaxon</string>\n"
					+ "<key>CFBundlePackageType</key><string>BNDL</string>\n"
					+ "<key>CFBundleVersion</key><string>1.8.0_331</string>\n"
					+ "<key>JavaVM</key><dict>\n<key>JVMVendor</key><string>Jaxon</string>\n"
					+ "<key>JVMVersion</key><string>1.8.0_331</string>\n</dict></dict></plist>\n";
			installer.change(new File(sdk.getParentFile(), "Info.plist"), install ? info.getBytes(StandardCharsets.UTF_8) : null);
		}
	}
}
