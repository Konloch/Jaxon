package java.nio.file;

import java.io.*;
import java.platform.Platform;

/**
 * @author Konloch
 * @since 12/10/2026
 */
public final class Files
{
	public static byte[] readAllBytes(Path path) throws IOException
	{
		File file = path.toFile();
		long size = file.length();
		if (!file.isFile() || size < 0 || size > 0x7FFFFFFF)
			throw new IOException("Cannot read " + file.getPath());

		InputStream in = new FileInputStream(file);
		try
		{
			byte[] data = new byte[(int) size];
			int pos = 0;
			while (pos < data.length)
			{
				int n = in.read(data, pos, data.length - pos);
				if (n < 0)
					return java.util.Arrays.copyOf(data, pos);

				pos += n;
			}

			int next = in.read();
			if (next < 0)
				return data;

			ByteArrayOutputStream out = new ByteArrayOutputStream();
			out.write(data, 0, pos);
			out.write(next);

			byte[] buffer = new byte[8192];
			int n;
			while ((n = in.read(buffer)) > 0)
				out.write(buffer, 0, n);

			return out.toByteArray();
		}
		finally
		{
			in.close();
		}
	}

	public static Path copy(Path from, Path to) throws IOException
	{
		return copy(from, to, false);
	}

	public static Path copy(Path from, Path to, CopyOption option) throws IOException
	{
		if (option != StandardCopyOption.REPLACE_EXISTING)
			throw new IllegalArgumentException("Unsupported copy option");

		return copy(from, to, true);
	}

	private static Path copy(Path from, Path to, boolean replace) throws IOException
	{
		File source = from.toFile(), destination = to.toFile();

		if (!sameEntry(source, destination))
			Platform.files().copy(source, destination, replace);

		return to;
	}

	private static boolean sameEntry(File source, File destination)
	{
		if (!destination.exists())
			return false;

		if (source.equals(destination))
			return true;

		try
		{
			// Distinct links can refer to the same target and still name separate entries.
			if (Platform.files().isLink(source) || Platform.files().isLink(destination))
				return false;

			return Platform.files().realPath(source).equals(Platform.files().realPath(destination));
		}
		catch (IOException unavailable)
		{
			// The platform can sometimes replace a file without opening the old destination.
			return false;
		}
	}

	public static Path move(Path from, Path to) throws IOException
	{
		return move(from, to, false);
	}

	public static Path move(Path from, Path to, CopyOption option) throws IOException
	{
		if (option != StandardCopyOption.REPLACE_EXISTING && option != StandardCopyOption.ATOMIC_MOVE)
			throw new IllegalArgumentException("Unsupported move option");

		return move(from, to, option == StandardCopyOption.REPLACE_EXISTING);
	}

	public static Path move(Path from, Path to, CopyOption first, CopyOption second) throws IOException
	{
		if ((first != StandardCopyOption.ATOMIC_MOVE && first != StandardCopyOption.REPLACE_EXISTING) ||
				(second != StandardCopyOption.ATOMIC_MOVE && second != StandardCopyOption.REPLACE_EXISTING))
			throw new IllegalArgumentException("Unsupported move option");

		return move(from, to, first == StandardCopyOption.REPLACE_EXISTING || second == StandardCopyOption.REPLACE_EXISTING);
	}

	private static Path move(Path from, Path to, boolean replace) throws IOException
	{
		File source = from.toFile(), destination = to.toFile();

		if (!Platform.files().move(source, destination, replace) && !sameEntry(source, destination))
			throw new IOException("Cannot move " + from.toString() + " to " + to.toString());

		return to;
	}
}
