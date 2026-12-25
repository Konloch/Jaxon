package java.lang;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public interface CharSequence
{
	int length();
	char charAt(int index);
	CharSequence subSequence(int start, int end);
	String toString();
}
