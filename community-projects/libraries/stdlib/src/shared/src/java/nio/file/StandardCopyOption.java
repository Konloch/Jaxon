package java.nio.file;

// SJC needs the runtime descriptor to pass enum constants through the marker interface.
/**
 * @author Konloch
 * @since 12/10/2026
 */
@SJC.GenDesc
public enum StandardCopyOption implements CopyOption
{
	REPLACE_EXISTING,
	ATOMIC_MOVE
}
