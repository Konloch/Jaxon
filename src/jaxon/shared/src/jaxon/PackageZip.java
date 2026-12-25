package jaxon;

import java.io.*;
import java.util.Enumeration;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class PackageZip
{
	static File entry(File root, String path) throws IOException
	{
		File dir = root;
		int start = 0;
		for(int i = 0; i <= path.length(); i++)
			if(i == path.length() || path.charAt(i) == '/')
			{
				String part = path.substring(start, i);
				String lower = Jaxon.lower(part);
				int dot = lower.indexOf('.');
				String base = dot < 0 ? lower : lower.substring(0, dot);
				if(part.length() == 0 || part.endsWith(".") || part.endsWith(" ") || ProjectBuild.badPathChar(part) ||
						base.equals("con") || base.equals("prn") || base.equals("aux") || base.equals("nul") ||
						base.equals("conin$") || base.equals("conout$") ||
						(base.length() == 4 && (base.startsWith("com") || base.startsWith("lpt")) &&
						"123456789¹²³".indexOf(base.charAt(3)) >= 0))
					throw new IOException("Invalid package filename");

				dir = new File(dir, part);
				Host.checkPath(dir);
				if(i < path.length() && !dir.isDirectory() && !dir.mkdir())
					throw new IOException("Cannot create package directory");

				start = i + 1;
			}

		return dir;
	}

	static void extract(File archive, File target, String subtree) throws IOException
	{
		ZipFile zip = new ZipFile(archive);

		try
		{
			byte[] buffer = new byte[32768];
			int files = 0;
			long total = 0;
			Enumeration<? extends ZipEntry> entries = zip.entries();
			while (entries.hasMoreElements())
			{
				ZipEntry item = entries.nextElement();
				if (item.isDirectory())
					continue;

				String path = item.getName();
				if(subtree != null)
				{
					int slash = path.indexOf('/');
					if(slash < 0)
						continue;

					path = path.substring(slash + 1);
					if(subtree.length() > 0)
					{
						if(!path.startsWith(subtree + "/"))
							continue;

						path = path.substring(subtree.length() + 1);
					}
				}

				long size = item.getSize();
				if (size < 0 || size > 64 << 20 || size > (256 << 20) - total)
					throw new IOException("Package exceeds the extracted size limit");

				File output = entry(target, path);
				if (!output.createNewFile())
					throw new IOException("Duplicate package ZIP entry");

				InputStream in = zip.getInputStream(item);
				try
				{
					FileOutputStream out = new FileOutputStream(output);
					try
					{
						CRC32 crc = new CRC32();
						long written = 0;
						int n;
						while ((n = in.read(buffer)) > 0)
						{
							written += n;
							if (written > size)
								throw new IOException("Invalid package ZIP length");

							crc.update(buffer, 0, n);
							out.write(buffer, 0, n);
						}

						if (written != size || crc.getValue() != item.getCrc())
							throw new IOException("Invalid package ZIP checksum");
					}
					finally
					{
						out.close();
					}
				}
				finally
				{
					in.close();
				}

				total += size;
				files++;
			}

			if (files == 0)
				throw new IOException("Package ZIP contains no usable files");
		}
		finally
		{
			zip.close();
		}
	}
}
