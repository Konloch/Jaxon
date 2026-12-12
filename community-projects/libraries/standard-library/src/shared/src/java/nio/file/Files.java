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
		Platform.files().copy(from.toFile(), to.toFile(), false);
		return to;
	}

	public static Path copy(Path from, Path to, CopyOption option) throws IOException
	{
		if (option != StandardCopyOption.REPLACE_EXISTING)
			throw new IllegalArgumentException("Unsupported copy option");

		Platform.files().copy(from.toFile(), to.toFile(), true);
		return to;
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
		if (!Platform.files().move(from.toFile(), to.toFile(), replace))
			throw new IOException("Cannot move " + from.toString() + " to " + to.toString());

		return to;
	}
}
