package java.nio.file;

/**
 * @author Konloch
 * @date 12/19/2026
 */
public class AtomicMoveNotSupportedException extends FileSystemException
{
	public AtomicMoveNotSupportedException(String source, String target, String reason)
	{
		super(source, target, reason);
	}

	@Override
	protected String exceptionName()
	{
		return "java.nio.file.AtomicMoveNotSupportedException";
	}
}
