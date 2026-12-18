package jaxon;

import java.io.*;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Set;
import yaml.Yaml;

/**
 * @author Konloch
 * @since 12/11/2026
 */
class NativeDependencies
{
	private final File directory;
	private final File[] sources, targets;
	private int count;

	NativeDependencies(Yaml list, String platform, File output) throws IOException
	{
		directory = new File(output.getParentFile(), "native");
		sources = new File[list.size()];
		targets = new File[list.size()];

		Set<String> names = new HashSet<>();
		for (Yaml item : list)
		{
			if (item.type() != Yaml.STRING)
				throw new IOException("Each native entry must name a library");

			String path = item.stringValue().replace('\\', '/');
			checkName(path, platform.equals("windows"));

			//System libraries belong to the target. Only ./ paths refer to build inputs.
			boolean local = path.startsWith("./");
			String name = local ? path.substring(path.lastIndexOf('/') + 1) : path;
			if (!names.add(Jaxon.lower(name)))
				throw new IOException("Duplicate native library: " + name);

			if (!local)
				continue;

			if (ProjectBuild.metadata(Jaxon.lower(path.substring(2))))
				throw new IOException("Native library refers to project metadata: " + path);

			sources[count] = ProjectBuild.projectPath(null, path, "Native library");
			targets[count++] = new File(directory, name);
		}
	}

	String importLibrary(String name)
	{
		for (int i = 0; i < count; i++)
		{
			String file = targets[i].getName();

			if (file.equals(name))
				return "./native/" + file;
		}

		return name;
	}

	private static void checkName(String path, boolean windows) throws IOException
	{
		if (path.length() == 0 || path.indexOf((char) 127) >= 0)
			throw new IOException("Invalid native library name");

		int start = 0;
		char first = path.charAt(0);
		boolean drive = first >= 'A' && first <= 'Z' || first >= 'a' && first <= 'z';

		if (path.startsWith("./"))
			start = 2;
		else if (!windows && path.startsWith("/"))
			start = 1;
		else if (windows && drive && path.length() >= 3 && path.charAt(1) == ':' && path.charAt(2) == '/')
			start = 3;
		else if (windows && path.startsWith("//") && path.substring(2).indexOf('/') < path.substring(2).lastIndexOf('/'))
			start = 2;
		else if (path.indexOf('/') >= 0)
			throw new IOException("Use ./ for project native libraries or an absolute target path: " + path);

		boolean devices = windows || path.startsWith("./");
		for (int i = start; i <= path.length(); i++)
			if (i == path.length() || path.charAt(i) == '/')
			{
				String part = path.substring(start, i);
				if (part.length() == 0 || part.startsWith(" ") || part.endsWith(" ") || part.endsWith(".") ||
						ProjectBuild.badPathChar(part) || devices && device(part))
					throw new IOException("Invalid native library path: " + path);

				start = i + 1;
			}
	}

	private static boolean device(String part)
	{
		int dot = part.indexOf('.');
		String base = Jaxon.lower(dot < 0 ? part : part.substring(0, dot));
		return base.equals("con") || base.equals("prn") || base.equals("aux") || base.equals("nul") ||
				base.equals("conin$") || base.equals("conout$") ||
				(base.length() == 4 && (base.startsWith("com") || base.startsWith("lpt")) &&
				"123456789¹²³".indexOf(base.charAt(3)) >= 0);
	}

	void checkOutputs(File output, File map, File bootloader, File header, NativeDependencies other) throws IOException
	{
		for (int i = 0; i < count; i++)
		{
			File source = sources[i], target = targets[i];
			if (ProjectBuild.overlap(output, source) || ProjectBuild.overlap(map, source) || header != null && ProjectBuild.overlap(header, source))
				throw new IOException("Target output would replace native library: " + source.getPath());

			if (ProjectBuild.overlap(output, target) || ProjectBuild.overlap(map, target) ||
					bootloader != null && ProjectBuild.overlap(bootloader, target) || header != null && ProjectBuild.overlap(header, target))
				throw new IOException("Conflicting native library output: " + target.getPath());

			if (other != null)
				for (int j = 0; j < other.count; j++)
					if (ProjectBuild.overlap(target, other.sources[j]) || other != this && ProjectBuild.overlap(target, other.targets[j]))
						throw new IOException("Overlapping native libraries: " + target.getPath());
		}
	}

	void checkFiles() throws IOException
	{
		if (count == 0)
			return;

		Host.checkPath(directory);
		if (directory.exists() && !directory.isDirectory())
			throw new IOException("Expected native library directory at " + directory.getPath());

		for (int i = 0; i < count; i++)
		{
			File source = sources[i], target = targets[i];
			if (!source.isFile())
				throw new IOException("Missing native library: " + source.getPath());

			Host.checkPath(target);
			if (target.exists())
			{
				if (!target.isFile() || !same(source, target))
					throw new IOException("Cannot replace existing native library: " + target.getPath());

				sources[i] = null;
			}
		}
	}

	static boolean same(File source, File target) throws IOException
	{
		if (source.length() != target.length())
			return false;

		InputStream in = new FileInputStream(source);

		try
		{
			DataInputStream other = new DataInputStream(new FileInputStream(target));

			try
			{
				byte[] a = new byte[8192], b = new byte[8192];

				int n;
				while ((n = in.read(a)) > 0)
				{
					other.readFully(b, 0, n);

					for (int i = 0; i < n; i++)
						if (a[i] != b[i])
							return false;
				}

				return other.read() < 0;
			}
			finally
			{
				other.close();
			}
		}
		finally
		{
			in.close();
		}
	}

	void publish() throws IOException
	{
		if (count == 0)
			return;

		ProjectBuild.projectPath(null, directory.getPath(), "Native library directory");
		if (!directory.isDirectory() && !directory.mkdir())
			throw new IOException("Cannot create " + directory.getPath());

		for (int i = 0; i < count; i++)
		{
			if (sources[i] == null)
				continue;

			File source = ProjectBuild.projectPath(null, sources[i].getPath(), "Native library");
			File target = targets[i];
			Host.checkPath(target);

			File stage = new File(directory, ".native-" + Host.processId() + '-' + i);
			if (!stage.mkdir())
				throw new IOException("Cannot stage native library at " + stage.getPath());

			File copy = new File(stage, "library");
			try
			{
				Files.copy(source.toPath(), copy.toPath());
				if (!Host.move(copy, target, false))
					throw new IOException("Cannot publish native library: " + target.getPath());
			}
			finally
			{
				if (copy.isFile())
					copy.delete();

				stage.delete();
			}
		}
	}
}
