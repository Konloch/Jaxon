package jaxon;

import java.io.*;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import yaml.Yaml;

/**
 * @author Konloch
 * @date 12/17/2026
 */
class WebResources
{
	private final File directory;
	private final List<File> inputs = new ArrayList<>();
	private final List<File> sources = new ArrayList<>();
	private final List<File> targets = new ArrayList<>();
	private final Map<String, File> files = new HashMap<>();
	private final Set<String> directories = new HashSet<>();

	WebResources(File directory)
	{
		this.directory = directory;
	}

	void add(File root, Yaml manifest) throws IOException
	{
		Yaml resources = manifest.get("resources");
		if (resources == null)
			return;

		if (resources.type() != Yaml.SEQUENCE)
			throw new IOException("resources must be a list of files or directories");

		for (Yaml item : resources)
		{
			if (item.type() != Yaml.STRING)
				throw new IOException("Each resource must name a file or directory");

			String path = item.stringValue().replace('\\', '/');
			File source = ProjectBuild.projectPath(root, path, "Web resource");
			if (source.isDirectory() && directory != null && ProjectBuild.overlap(source, directory))
				throw new IOException("Web resource directory overlaps the output directory: " + path);

			input(source);
			collect(source, path);
		}
	}

	void input(File file) throws IOException
	{
		for (File target : targets)
			if (ProjectBuild.overlap(file, target))
				throw new IOException("Web resource would replace an input: " + file.getPath());

		inputs.add(file);
	}

	private void collect(File source, String path) throws IOException
	{
		File target = ProjectBuild.projectPath(directory, path, "Web resource");
		for (File part = target; part != null && !part.equals(directory); part = part.getParentFile())
		{
			String component = Jaxon.lower(part.getName());
			if (ProjectBuild.metadata(component) || component.startsWith(".jaxon-deploy-") || device(component))
				throw new IOException("Invalid web resource: " + path);
		}

		if (source.isDirectory())
		{
			File[] children = source.listFiles();
			if (children == null)
				throw new IOException("Cannot list web resource directory: " + path);

			for (File child : children)
			{
				if (ProjectBuild.badPathChar(child.getName()))
					throw new IOException("Invalid web resource name: " + child.getName());

				Host.checkPath(child);
				collect(child, path + '/' + child.getName());
			}

			return;
		}

		if (!source.isFile())
			throw new IOException("Missing web resource: " + path);

		String name = Jaxon.lower(target.getPath());
		if (directories.contains(name) || files.put(name, source) != null)
			throw new IOException("Duplicate web resource: " + path);

		for (File part = target.getParentFile(); part != null && !part.equals(directory); part = part.getParentFile())
		{
			String parent = Jaxon.lower(part.getPath());
			if (files.containsKey(parent) || part.exists() && !part.isDirectory())
				throw new IOException("Expected web resource directory: " + part.getPath());

			directories.add(parent);
		}

		if (source.equals(target))
			return;

		if (target.exists() && (!target.isFile() || directory == null && !NativeDependencies.same(source, target)))
			throw new IOException("Cannot replace existing web resource: " + target.getPath());

		checkInputs(target);
		sources.add(source);
		targets.add(target);
	}

	private static boolean device(String name)
	{
		int dot = name.indexOf('.');
		String base = dot < 0 ? name : name.substring(0, dot);
		return base.equals("con") || base.equals("prn") || base.equals("aux") || base.equals("nul") ||
				base.equals("conin$") || base.equals("conout$") ||
				(base.length() == 4 && (base.startsWith("com") || base.startsWith("lpt")) &&
				"123456789¹²³".indexOf(base.charAt(3)) >= 0);
	}

	private void checkInputs(File output) throws IOException
	{
		for (File input : inputs)
			if (ProjectBuild.overlap(output, input))
				throw new IOException("Target output would replace a web input: " + input.getPath());
	}

	void check(File output) throws IOException
	{
		if (output == null)
			return;

		checkInputs(output);

		for (File target : targets)
			if (ProjectBuild.overlap(output, target))
				throw new IOException("Conflicting web resource output: " + target.getPath());
	}

	void check(WebResources other) throws IOException
	{
		if (other == null || other == this)
			return;

		checkTargets(other);
		other.checkTargets(this);
	}

	private void checkTargets(WebResources other) throws IOException
	{
		for (int i = 0; i < targets.size(); i++)
		{
			File target = targets.get(i);
			other.checkInputs(target);

			File source = other.files.get(Jaxon.lower(target.getPath()));
			if (source != null && !source.equals(sources.get(i)))
				throw new IOException("Conflicting web resource output: " + target.getPath());

			for (File parent = target.getParentFile(); parent != null; parent = parent.getParentFile())
				if (other.files.containsKey(Jaxon.lower(parent.getPath())))
					throw new IOException("Overlapping web resources: " + target.getPath());
		}
	}

	void publish() throws IOException
	{
		if (targets.size() == 0)
			return;

		if (directory != null)
			ProjectBuild.projectPath(null, directory.getPath(), "Web output directory");

		File stage = new File(directory, ".jaxon-deploy-" + Host.processId());
		if (!stage.mkdir())
			throw new IOException("Cannot stage web resources at " + stage.getPath());

		File copy = new File(stage, "resource");

		try
		{
			for (int i = 0; i < targets.size(); i++)
			{
				File source = sources.get(i);
				File target = ProjectBuild.projectPath(null, targets.get(i).getPath(), "Web resource");
				File parent = target.getParentFile();
				if (parent != null && !parent.isDirectory() && !parent.mkdirs())
					throw new IOException("Cannot create " + parent.getPath());

				Host.checkPath(source);
				if (target.isFile() && NativeDependencies.same(source, target))
					continue;

				Files.copy(source.toPath(), copy.toPath());
				if (!Host.move(copy, target, directory != null))
					throw new IOException("Cannot publish web resource: " + target.getPath());
			}
		}
		finally
		{
			if (copy.isFile())
				copy.delete();

			stage.delete();
		}
	}
}
