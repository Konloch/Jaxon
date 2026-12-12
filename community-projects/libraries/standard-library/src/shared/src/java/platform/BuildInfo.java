package java.platform;

/**
 * @author Konloch
 * @since 12/12/2026
 */
public final class BuildInfo
{
	// Jaxon sets this literal before resolving constants.
	private static final String VERSION = "";

	BuildInfo()
	{
	}

	public String getVersion()
	{
		return VERSION;
	}
}
