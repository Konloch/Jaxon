package jaxon;

import jaxon.SourceCatalog.Pin;
import jaxon.SourceCatalog.Release;
import yaml.Yaml;

import java.io.*;
import java.util.List;

/**
 * @author Konloch
 * @date 12/16/2026
 */
class Packages
{
	static int run(String[] args)
	{
		if(args[0].equals("publish"))
		{
			if(args.length != 1)
				return Jaxon.error("Usage: jaxon publish");

			System.out.println("Commit community-projects/libraries/<name>/src/ first.");
			System.out.println("Then add this to community-projects/package.list and open a pull request:");
			System.out.println("[<name>]");
			System.out.println("path = libraries/<name>");
			System.out.println("1.0.0 | " + Host.version() + " | - | <full commit>");
			return 0;
		}

		boolean search = args[0].equals("search");
		String query = args.length == 2 ? Jaxon.lower(SourceCatalog.trim(args[1])) : "";

		if(query.length() == 0)
			return Jaxon.error(search ? "Usage: jaxon search <query>" : "Usage: jaxon info <package>");

		try
		{
			if(!search)
				SourceCatalog.checkName(query);

			SourceCatalog catalog = new SourceCatalog(true);

			if(search)
			{
				List<String> matches = catalog.search(query);
				for(String name : matches)
					System.out.println(name + " " + catalog.latest(name).version);

				if(matches.size() == 0)
					System.out.println("No packages found for " + query);

				return 0;
			}

			Release release = catalog.latest(query);
			if(release == null)
				throw new IOException("Unknown package " + query);

			System.out.println(release.name + " " + release.version);
			System.out.println("Minimum Jaxon: " + release.minimum);
			System.out.println("Source: " + release.source);
			System.out.println(release.dependencies.size() == 0 ? "Dependencies: none" : "Dependencies:");

			for(Pin pin : release.dependencies)
				System.out.println("  " + pin.name + " " + pin.version);

			return 0;
		}
		catch (IOException e)
		{
			return Jaxon.error(e.getMessage());
		}
	}

	static Pin dependency(Yaml dependency) throws IOException
	{
		String name = dependency.key();
		SourceCatalog.checkName(name);

		if (ProjectBuild.targetName(name) != null || SourceCatalog.shared(name))
			throw new IOException("Reserved SDK name in dependencies: " + name);

		if (dependency.type() != Yaml.MAPPING)
			return new Pin(name, dependency.stringValue());

		if (name.equals("jdk"))
			throw new IOException("Reserved SDK name in dependencies: " + name);

		String version = ProjectBuild.option(dependency, "version");
		String source = ProjectBuild.option(dependency, "source");

		if (dependency.size() != 2 || version == null || source == null)
			throw new IOException("Expected version and source for " + name);

		SourceCatalog.checkVersion(version);
		PackageDownload.checkTree(source);

		Pin pin = new Pin(name, version);
		pin.source = source;
		return pin;
	}

	static String[] outdated(Deploy resolver, String source, boolean yes) throws IOException
	{
		Yaml project = ProjectBuild.manifest(source);
		String bundled = Host.version();

		SourcePaths updates = new SourcePaths();
		for (ProjectBuild target : ProjectBuild.targets(project))
		{
			if (target.version == null)
				continue;

			if (ProjectBuild.bundled(target.name))
			{
				SourceCatalog.checkVersion(target.version);

				if (SourceCatalog.newer(bundled, target.version))
				{
					System.out.println(target.id + " " + target.version + " -> " + bundled);
					updates.add(target.id);
				}
				else if (!target.version.equals(bundled))
					throw new IOException(target.id + " requires a newer bundled SDK " + target.version);
			}
			else
				check(resolver.latestCatalog(), updates, target.id, target.sdkName(), target.version);
		}

		Yaml dependencies = project.get("dependencies");
		if(dependencies != null && dependencies.type() == Yaml.MAPPING)
			for(Yaml dependency : dependencies)
			{
				Pin pin = dependency(dependency);

				if (pin.source == null)
					check(resolver.latestCatalog(), updates, pin.name, pin.name, pin.version);
				else
					System.out.println(pin.name + " " + pin.version + " pinned to " + pin.source);
			}

		if(updates.size() == 0)
		{
			System.out.println("All pinned packages are up to date for Jaxon " + Host.version() + ".");
			return null;
		}

		if(!yes)
		{
			System.out.print("Update all listed packages? [y/N] ");
			String answer = Jaxon.lower(SourceCatalog.trim(Host.readLine()));

			if(!answer.equals("y") && !answer.equals("yes"))
			{
				System.out.println("No changes made.");
				return null;
			}
		}

		return updates.array();
	}

	private static void check(SourceCatalog catalog, SourcePaths updates, String key, String name, String version) throws IOException
	{
		SourceCatalog.checkVersion(version);
		Release newest = catalog.latest(name);

		if(newest != null && SourceCatalog.newer(newest.version, version) && SourceCatalog.newer(newest.minimum, Host.version()))
			System.out.println(SourceCatalog.requires(name, newest.version, newest.minimum));

		Release latest = catalog.find(name, null);

		if(SourceCatalog.newer(latest.version, version))
		{
			System.out.println(key + " " + version + " -> " + latest.version);
			updates.add(key);
		}
	}
}
