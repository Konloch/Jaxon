package jaxon;

import java.nio.charset.StandardCharsets;
import java.io.*;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class DeployFiles
{
	static final String IGNORE = "/build/\n/build.lock\n/.jaxon-deploy-*/\n";
	final File root;
	private final File yaml, stage;
	final String originalYaml;
	private final SourcePaths starters = new SourcePaths();
	private final List<File> created = new ArrayList<>();
	private boolean keepBackup;

	DeployFiles(File root) throws IOException
	{
		this.root = root;
		yaml = new File(root, "jaxon.yaml");

		originalYaml = read(yaml);
		removeLegacyBuildLock(root);

		stage = new File(root, ".jaxon-deploy-" + Host.processId() + '-' + System.currentTimeMillis());
		if(!stage.mkdir())
			throw new IOException("Cannot create deploy staging directory " + stage.getPath());
	}

	private static void removeLegacyBuildLock(File root) throws IOException
	{
		File state = new File(root, ".jaxon");
		if (!state.isDirectory())
			return;

		Host.checkPath(state);
		File file = new File(state, "project.lock");
		if (file.isFile() && file.length() == 0)
		{
			Host.checkPath(file);
			Host.removeLegacyLock(file);
		}

		state.delete();
	}

	private static String read(File file) throws IOException
	{
		Host.checkPath(file);
		if(!file.exists())
			return null;

		return ProjectBuild.read(file.getPath());
	}

	private static boolean same(String a, String b)
	{
		return a == null ? b == null : a.equals(b);
	}

	void starters(File source, File dest) throws IOException
	{
		starters(source, dest, null, null);
	}

	void starters(File source, File dest, String app, String main) throws IOException
	{
		Host.checkPath(dest);
		if(!source.isDirectory())
			throw new IOException("Missing SDK starter directory " + source.getPath());
		if(dest.exists() && !dest.isDirectory())
			throw new IOException("Expected a starter directory at " + dest.getPath());

		File[] children = source.listFiles();
		if(children == null)
			throw new IOException("Cannot list " + source.getPath());

		boolean desktop = source.getPath().equals(app);
		for(File file : children)
		{
			String name = file.getName();
			boolean entry = desktop && (name.equals("Main.java") || name.equals("AppEntry.java"));

			if (entry)
			{
				if (main != null && !main.equals(ProjectBuild.DEFAULT_MAIN) && !main.equals("app.AppEntry"))
					continue;

				name = main != null && main.equals(ProjectBuild.DEFAULT_MAIN) ? "Main.java" : "AppEntry.java";
				if (!file.getName().equals(name) && new File(source, name).isFile())
					continue;
			}

			File target = new File(dest, name);
			Host.checkPath(target);

			if(file.isDirectory())
				starters(file, target, app, main);
			else if(!target.isFile())
			{
				if(target.exists() || !starters.add(target.getPath()))
					throw new IOException("Conflicting starter file at " + target.getPath());

				File staged = new File(stage, starterName(starters.size() - 1));

				if (entry)
					appStarter(file, staged, name, main == null);
				else
					Files.copy(file.toPath(), staged.toPath());
			}
		}
	}

	private static void appStarter(File file, File staged, String name, boolean legacy) throws IOException
	{
		String main = "public static void main(String[] args)";
		String start = "public static void start(String[] args)";
		String source = ProjectBuild.read(file.getPath());

		if (!file.getName().equals(name))
		{
			String old = "public class AppEntry", current = "public class Main";
			source = name.equals("Main.java") ? declaration(source, old, current) : declaration(source, current, old);
		}

		write(staged, legacy ? declaration(source, main, start) : declaration(source, start, main));
	}

	private static String declaration(String source, String old, String value)
	{
		int at = source.indexOf(old);
		if (at < 0 || source.indexOf(value) >= 0)
			return source;

		return source.substring(0, at) + value + source.substring(at + old.length());
	}

	private static String starterName(int index)
	{
		return "starter-" + index;
	}

	private void directory(File dir) throws IOException
	{
		if(dir == null)
			return;

		directory(dir.getParentFile());
		Host.checkPath(dir);
		if(dir.isDirectory())
			return;

		if(!dir.mkdir())
			throw new IOException("Cannot create starter directory " + dir.getPath());

		created.add(dir);
	}

	static void write(File file, String value) throws IOException
	{
		FileOutputStream out = new FileOutputStream(file);

		try
		{
			byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
			out.write(bytes, 0, bytes.length);
		}
		finally
		{
			out.close();
		}
	}

	private static void publish(File from, File to, boolean replace) throws IOException
	{
		Host.checkPath(to);
		if(!Host.move(from, to, replace))
			throw new IOException("Cannot publish " + to.getPath() + ". Check write access or an open file.");
	}

	void save(String manifest) throws IOException
	{
		boolean changeYaml = !same(manifest, originalYaml);
		File nextYaml = new File(stage, "jaxon.yaml");
		if(changeYaml)
			write(nextYaml, manifest);

		if(!same(originalYaml, read(yaml)))
			throw new IOException("The project manifest changed during deploy. Retry with the current manifest.");

		try
		{
			String[] paths = starters.array();
			for(int i = 0; i < paths.length; i++)
			{
				File file = new File(paths[i]);
				directory(file.getParentFile());
				publish(new File(stage, starterName(i)), file, false);
				created.add(file);
			}

			if(changeYaml)
				publish(nextYaml, yaml, originalYaml != null);
		}
		catch (IOException e)
		{
			boolean restored = true;

			for(int i = created.size() - 1; i >= 0; i--)
				if(!created.get(i).delete())
					restored = false;

			if(!restored)
			{
				keepBackup = true;

				String message = e.getMessage();
				if(message == null)
					throw new NullPointerException("Rollback message is null");

				throw new IOException(message + " Rollback incomplete. Staging directory: " + stage.getPath());
			}

			throw e;
		}
	}

	void close() throws IOException
	{
		if(!keepBackup)
			SourceRepository.discard(stage);
	}
}
