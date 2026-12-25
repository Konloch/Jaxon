package jaxon;

import java.io.*;
import java.util.*;
import yaml.Yaml;

/**
 * @author Konloch
 * @date 12/19/2026
 */
class RuntimeSources
{
	private static final String[] FIELDS = {"package", "version", "root", "mount", "sources", "exclude"};
	private final String name, version, root, mount;
	private final String[] roots;
	private final Set<String> excluded = new HashSet<>();
	private final Set<String> suffixes = new HashSet<>();
	private File snapshot;

	static RuntimeSources read(Yaml manifest) throws IOException
	{
		Yaml runtime = manifest.get("runtime");
		return runtime == null ? null : new RuntimeSources(runtime);
	}

	private RuntimeSources(Yaml runtime) throws IOException
	{
		ProjectBuild.fields(runtime, FIELDS);
		name = ProjectBuild.option(runtime, "package");
		version = ProjectBuild.option(runtime, "version");
		String directory = ProjectBuild.option(runtime, "root");
		String target = ProjectBuild.option(runtime, "mount");
		roots = ProjectBuild.sourceRoots(runtime.get("sources"), null);

		if (name == null || version == null)
			throw new IOException("Specify runtime package and version in jaxon.yaml");

		if (directory == null && target != null)
			throw new IOException("Specify runtime root when using mount");

		SourceCatalog.checkName(name);
		SourceCatalog.checkVersion(version);

		if (name.equals("stdlib-micro"))
		{
			if (directory != null && !directory.equals("src"))
				throw new IOException("The stdlib-micro runtime root is src");

			directory = "src";
		}

		root = directory == null ? null : ProjectBuild.projectPath(null, directory, "Runtime root").getPath();
		mount = target == null ? root : ProjectBuild.projectPath(null, target, "Runtime mount").getPath();

		Yaml paths = runtime.get("exclude");
		if (paths == null)
			return;

		if (paths.type() != Yaml.SEQUENCE)
			throw new IOException("runtime.exclude must be a list of paths or package patterns");

		for (Yaml item : paths)
		{
			if (item.type() != Yaml.STRING)
				throw new IOException("Expected a runtime path or package pattern");

			String path = item.stringValue();
			int wildcard = path.indexOf(".*");

			if (wildcard >= 0)
			{
				String pack = path.substring(0, wildcard);
				if (!ProjectBuild.validMain(pack))
					throw new IOException("Invalid runtime package pattern: " + path);

				path = pack.replace('.', '/');
				String suffix = item.stringValue().substring(wildcard + 2);

				if (suffix.length() != 0)
				{
					if (suffix.indexOf('.') >= 0 || !ProjectBuild.validMain(suffix))
						throw new IOException("Invalid runtime class pattern: " + item.stringValue());

					suffixes.add(path + "/*" + suffix + ".java");
					continue;
				}
			}
			else if (path.indexOf('.') >= 0 && ProjectBuild.validMain(path))
			{
				path = path.replace('.', '/') + ".java";
			}

			excluded.add(ProjectBuild.projectPath(null, path, "Runtime exclusion").getPath());
		}
	}

	void addSources(File project, String[] sources, SourcePaths inputs) throws IOException
	{
		if (snapshot == null)
			snapshot = Deploy.runtime(name, version);

		if (sources == null)
			sources = new String[]{"src"};

		boolean included = false;
		for (String path : sources)
		{
			// SDK consumers supply their own starter.
			if (project != null && !path.equals("src") && !path.startsWith("src" + Host.separator()))
				continue;

			Map<String, String> files = new HashMap<>();
			String destination = mount == null ? path : mount;

			if (destination.equals(path) || destination.startsWith(path + Host.separator()))
			{
				if (snapshot == null)
				{
					inheritMicro(destination, files);
					included = true;
				}
				else
				{
					File inherited = ProjectBuild.projectPath(snapshot, root == null ? path : root, "Runtime root");

					if (inherited.isDirectory())
					{
						inherit(inherited, destination, files);
						included = true;
					}
				}
			}

			File local = ProjectBuild.projectPath(project, path, "Source directory");

			if (local.isDirectory())
				collect(local, path, 0, files);
			else if (files.isEmpty())
				throw new IOException("Missing source directory: " + path);

			// Match the reverse directory traversal used by HostIO for a single source tree.
			List<String> paths = new ArrayList<>();
			for (String file : files.keySet())
				paths.add(file);

			Collections.sort(paths, new Comparator<String>()
			{
				@Override
				public int compare(String a, String b)
				{
					int order = Jaxon.lower(a).compareTo(Jaxon.lower(b));
					return order == 0 ? a.compareTo(b) : order;
				}
			});

			for (int i = paths.size() - 1; i >= 0; i--)
				inputs.append(files.get(paths.get(i)));
		}

		if (!included)
			throw new IOException("No matching runtime source directory in " + name + ' ' + version);

		inputs.runtime = this;
	}

	private void inheritMicro(String destination, Map<String, String> files) throws IOException
	{
		if (roots == null)
		{
			for (String source : MicroRuntime.sources.keySet())
				addMicro(destination, files, source);

			return;
		}

		for (String entry : roots)
		{
			if (excluded(entry))
				continue;

			String path = entry.replace('\\', '/');
			boolean found = false;
			for (String source : MicroRuntime.sources.keySet())
			{
				if (!source.equals(path) && !source.startsWith(path + "/"))
					continue;

				addMicro(destination, files, source);
				found = true;
			}

			if (!found)
				throw new IOException("Missing runtime source: " + entry);
		}
	}

	private void addMicro(String destination, Map<String, String> files, String source)
	{
		String path = new File(source).getPath();

		if (!excluded(path))
			files.put(new File(destination, path).getPath(), MicroRuntime.PREFIX + source);
	}

	private void inherit(File directory, String destination, Map<String, String> files) throws IOException
	{
		int prefix = destination.length() + 1;
		if (roots == null)
		{
			collect(directory, destination, prefix, files);
			return;
		}

		for (String source : roots)
		{
			if (excluded(source))
				continue;

			String relative = new File(destination, source).getPath();
			File file = ProjectBuild.projectPath(directory, source, "Runtime source");

			if (file.isDirectory())
				collect(file, relative, prefix, files);
			else if (file.isFile() && source.endsWith(".java"))
				files.put(relative, file.getPath());
			else
				throw new IOException("Missing runtime source: " + source);
		}
	}

	boolean excludedDependency(File file)
	{
		return snapshot != null && file.getPath().startsWith(snapshot.getPath() + Host.separator()) &&
				excluded("java" + Host.separator() + "lang" + Host.separator() + file.getName());
	}

	private boolean excluded(String path)
	{
		for (String entry : excluded)
			if (path.equals(entry) || path.startsWith(entry + Host.separator()))
				return true;

		if (!suffixes.isEmpty())
		{
			String relative = path.replace('\\', '/');
			for (String pattern : suffixes)
			{
				int wildcard = pattern.indexOf('*');
				if (relative.lastIndexOf('/') == wildcard - 1 && relative.startsWith(pattern.substring(0, wildcard)) &&
						relative.endsWith(pattern.substring(wildcard + 1)))
					return true;
			}
		}

		return false;
	}

	private void collect(File root, String path, int prefix, Map<String, String> files) throws IOException
	{
		File[] entries = root.listFiles();
		if (entries == null)
			throw new IOException("Cannot list runtime sources in " + root.getPath());

		for (File file : entries)
		{
			String child = file.getName();
			if (child.startsWith("."))
				continue;

			String relative = path + Host.separator() + child;
			if (prefix != 0 && excluded(relative.substring(prefix)))
				continue;

			Host.checkPath(file);

			if (file.isDirectory())
				collect(file, relative, prefix, files);
			else if (child.endsWith(".java") || child.endsWith(".pob") || child.endsWith(".clt") ||
					child.endsWith(".bib") || child.endsWith(".bim"))
				files.put(relative, file.getPath());
		}
	}
}
