package java.platform;

/**
 * @author Konloch
 * @since 12/12/2026
 */
public final class BuildInfo
{
	// Jaxon reserves the hash before resolving constants and fills it after code generation.
	private static final String VERSION = "";
	private static final String VERSION_HASH = "";

	BuildInfo()
	{
	}

	public String getVersion()
	{
		return VERSION;
	}

	public String getVersionHash()
	{
		return VERSION_HASH;
	}
}
