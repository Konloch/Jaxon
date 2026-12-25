package java.platform;

/**
 * @author Konloch
 * @date 12/19/2026
 */
public interface Environment
{
	String platform();

	String architecture();

	String lineSeparator();

	String userHome();

	String userName();

	String getenv(String name);
}
