package jaxon;

import java.nio.charset.StandardCharsets;
import java.io.*;
import java.nio.file.Files;
import jaxon.project.Sha256;
import json.Json;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class SourceRepository
{
	private final File repository;
	private final boolean pinned;
	private final byte[] buffer = new byte[8192];
	private static final String HEX = "0123456789abcdef";

	SourceRepository() throws IOException
	{
		pinned = false;

		String path = Host.environment("JAXON_REPOSITORY");
		if(path == null)
		{
			String home = Host.home();
			if(home == null)
				throw new IOException("Set JAXON_REPOSITORY to the local source repository");

			repository = new File(home, ".jaxon/repository");
		}
		else
			repository = new File(path);
	}

	SourceRepository(SourceRepository parent, String source) throws IOException
	{
		pinned = true;
		repository = directory(directory(directory(parent.repository), ".github"), sourceKey(source));
	}

	private static String sourceKey(String source)
	{
		Sha256 key = new Sha256();
		update(key, source);
		return hex(key.digest());
	}

	static boolean validDigest(String value)
	{
		if(value == null || value.length() != 64)
			return false;

		for(int i = 0; i < value.length(); i++)
			if(HEX.indexOf(value.charAt(i)) < 0)
				return false;

		return true;
	}

	private File coordinate(String name, String version) throws IOException
	{
		SourceCatalog.checkName(name);
		SourceCatalog.checkVersion(version);

		return directory(directory(directory(repository), name), version);
	}

	Json receipt(String name, String version) throws IOException
	{
		File file = new File(coordinate(name, version), "release.json");
		Host.checkPath(file);

		if(file.isFile())
			try
			{
				return Json.parse(ProjectBuild.read(file.getPath()));
			}
			catch (IOException invalid) {}
			catch (IllegalArgumentException invalid) {}

		return null;
	}

	String latest(String name) throws IOException
	{
		SourceCatalog.checkName(name);
		File dir = new File(repository, name);
		Host.checkPath(dir);
		if(!dir.isDirectory())
			return null;

		File[] versions = dir.listFiles();
		String best = null;
		if(versions != null)
			for(File version : versions)
				if(version.isDirectory() && new File(version, "release.json").isFile())
				{
					Host.checkPath(version);
					String value = version.getName();
					SourceCatalog.checkVersion(value);

					Json pin = receipt(name, value);
					if(pin == null || pin.get("minimum") == null || pin.get("minimum").type() != Json.STRING)
						continue;

					String minimum = pin.get("minimum").stringValue();
					SourceCatalog.checkVersion(minimum);

					if(SourceCatalog.newer(minimum, Host.version()))
						continue;

					if(best == null || SourceCatalog.newer(value, best))
						best = value;
				}

		return best;
	}

	void remember(SourceCatalog.Release release, String value) throws IOException
	{
		File parent = coordinate(release.name, release.version);
		File file = new File(parent, "release.json");
		Host.checkPath(file);

		if(file.isFile())
			try
			{
				if(value.equals(ProjectBuild.read(file.getPath())))
					return;
			}
			catch (IllegalArgumentException invalid) {}

		File stage = temporary(parent, ".receipt-");
		try
		{
			DeployFiles.write(stage, value);
			if(!Host.replace(stage, file))
				throw new IOException("Cannot record cached release " + release.name);
		}
		finally
		{
			if(stage.isFile())
				stage.delete();
		}
	}

	private static File temporary(File parent, String prefix)
	{
		return new File(parent, prefix + Host.processId() + '-' + System.currentTimeMillis());
	}

	File cached(String name, String version, String expected) throws IOException
	{
		File[] snapshots = coordinate(name, version).listFiles();
		if (snapshots != null)
			for (File snapshot : snapshots)
				if (validDigest(snapshot.getName()) && snapshot.isDirectory())
				{
					Host.checkPath(snapshot);

					if (digest(snapshot).equals(expected))
						return snapshot;
				}

		return null;
	}

	File snapshot(String name, String version, String source, String expected) throws IOException
	{
		return snapshot(name, version, source, expected, false);
	}

	File snapshot(String name, String version, String source, String expected, boolean archive) throws IOException
	{
		if(expected != null && !validDigest(expected))
			throw new IOException("Invalid SHA-256 for " + name);

		boolean local = source.startsWith("file:");
		if(!local && !SourceCatalog.remote(name, version, source))
			throw new IOException("Invalid package source for " + name);

		if (expected != null && !pinned)
		{
			File cached = cached(name, version, expected);
			if (cached != null)
				return cached;
		}

		File parent = coordinate(name, version);
		File dest = new File(parent, pinned ? "tree" : sourceKey(source));
		Host.checkPath(dest);

		if (pinned && expected != null && dest.isDirectory() && expected.equals(digest(dest)))
			return dest;

		File from = null;
		boolean project = false;

		if (local)
		{
			String path = decodeUri(source);
			try
			{
				from = Host.absoluteFile(path);
			}
			catch (IOException foreignPath)
			{
				if (expected == null)
					throw foreignPath;
			}

			if (from == null || !from.isDirectory())
				return null;

			Host.checkPath(from);
			project = new File(from, "jaxon.yaml").isFile();

			if (expected == null)
			{
				expected = digest(from, project);
				if (dest.isDirectory() && expected.equals(digest(dest)))
					return dest;
			}
		}

		File stage = temporary(parent, ".fetch-"), backup = temporary(parent, ".previous-");
		if(!stage.mkdir())
			throw new IOException("Could not stage " + name);

		try
		{
			if (local)
			{
				SourcePaths entries = new SourcePaths();
				walk(from, "", entries, true, project);

				for(String path : entries.array())
				{
					File output = new File(stage, path);
					if(path.endsWith("/"))
						directory(output);
					else
						Files.copy(new File(from, path).toPath(), output.toPath());
				}
			}
			else
			{
				System.out.println("Downloading " + source);
				PackageDownload.fetch(source, stage, archive);
			}

			if(expected == null)
				expected = digest(stage);
			else
				verify(stage, expected, name);

			if(dest.isDirectory())
			{
				if(expected.equals(digest(dest)))
					return dest;

				if(!Host.move(dest, backup, false))
					throw new IOException("Cannot repair cached source for " + name);
			}

			if(!Host.move(stage, dest, false))
			{
				if(backup.exists() && !dest.exists() && !Host.move(backup, dest, false))
					throw new IOException("Previous source retained at " + backup.getPath());

				if(!dest.isDirectory())
					throw new IOException("Could not cache " + name);

				verify(dest, expected, name);
			}

			if(backup.exists())
				discard(backup);
		}
		finally
		{
			if(stage.isDirectory())
				discard(stage);
		}

		return dest;
	}

	private static File directory(File dir) throws IOException
	{
		Host.checkPath(dir);
		if(!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory())
			throw new IOException("Could not create repository directory " + dir.getPath());

		return dir;
	}

	private static File directory(File parent, String name) throws IOException
	{
		return directory(new File(parent, name));
	}

	static void discard(File file) throws IOException
	{
		Host.checkPath(file);
		if(file.isDirectory())
		{
			File[] children = file.listFiles();
			if(children == null)
				throw new IOException("Could not list package staging directory");

			for(File child : children)
				discard(child);
		}

		if(!file.delete())
			throw new IOException("Could not clear package staging path " + file.getPath());
	}

	private void walk(File root, String relative, SourcePaths files, boolean includeDirectories, boolean project) throws IOException
	{
		File[] entries = root.listFiles();
		if(entries == null)
			throw new IOException("Could not list " + root.getPath());

		for(File file : entries)
		{
			String name = file.getName();
			if (project && name.equals("build.lock"))
				continue;

			Host.checkPath(file);
			String path = relative + name;

			if(file.isDirectory())
			{
				if (project && (name.equals("build") || name.startsWith(".jaxon-deploy-") || name.startsWith(".jaxon-new-")))
					continue;

				String child = path + "/";
				if(includeDirectories)
					files.append(child);

				walk(file, child, files, includeDirectories, false);
			}
			else if(!file.isFile())
				throw new IOException("Unexpected package entry " + path);
			else
				files.append(path);
		}
	}

	private static int compare(String a, String b)
	{
		for(int i = 0; i < a.length() && i < b.length(); i++)
			if(a.charAt(i) != b.charAt(i))
				return a.charAt(i) - b.charAt(i);

		return a.length() - b.length();
	}

	private void verify(File dir, String expected, String name) throws IOException
	{
		if(!digest(dir).equals(expected))
			throw new IOException("Source content differs from the cached release for " + name);
	}

	String digest(File dir) throws IOException
	{
		return digest(dir, false);
	}

	private String digest(File dir, boolean project) throws IOException
	{
		SourcePaths files = new SourcePaths();
		walk(dir, "", files, false, project);

		String[] paths = files.array();
		for(int i = 1; i < paths.length; i++)
		{
			String path = paths[i];
			int j = i;
			while(j > 0 && compare(paths[j - 1], path) > 0)
			{
				paths[j] = paths[j - 1];
				j--;
			}

			paths[j] = path;
		}

		Sha256 sha = new Sha256();
		byte[] separator = new byte[1];
		for(String path : paths)
		{
			File file = new File(dir, path);
			update(sha, path);
			sha.update(separator, 0, 1);
			update(sha, String.valueOf(file.length()));
			sha.update(separator, 0, 1);

			FileInputStream in = new FileInputStream(file);
			try
			{
				int count;
				while((count = in.read(buffer, 0, buffer.length)) > 0)
					sha.update(buffer, 0, count);
			}
			finally
			{
				in.close();
			}
		}

		return hex(sha.digest());
	}

	private static void update(Sha256 hash, String text)
	{
		byte[] data = text.getBytes(StandardCharsets.UTF_8);
		hash.update(data, 0, data.length);
	}

	static String hex(byte[] bytes)
	{
		char[] result = new char[bytes.length * 2];
		for(int i = 0; i < bytes.length; i++)
		{
			result[i * 2] = HEX.charAt((bytes[i] & 255) >>> 4);
			result[i * 2 + 1] = HEX.charAt(bytes[i] & 15);
		}

		return new String(result);
	}

	private static int digit(byte c)
	{
		if(c >= 'A' && c <= 'F')
			return c - 'A' + 10;

		return HEX.indexOf((char) c);
	}

	static File fileUri(String uri) throws IOException
	{
		return Host.absoluteFile(decodeUri(uri));
	}

	static String decodeUri(String uri) throws IOException
	{
		byte[] data = uri.substring(5).getBytes(StandardCharsets.UTF_8);
		int out = 0;
		for(int i = 0; i < data.length; i++)
		{
			if(data[i] == '%')
			{
				if(i + 2 >= data.length || digit(data[i + 1]) < 0 || digit(data[i + 2]) < 0)
					throw new IOException("Invalid escape in locked file URI");

				data[out++] = (byte) (digit(data[i + 1]) * 16 + digit(data[i + 2]));
				i += 2;
			}
			else
				data[out++] = data[i];

			if(data[out - 1] == 0)
				throw new IOException("Invalid locked file URI");
		}

		byte[] decoded = java.util.Arrays.copyOf(data, out);
		String path = HostIO.decodeUTF8(decoded);
		if (!path.startsWith("/") && !path.startsWith("\\\\") &&
				!(path.length() >= 3 && path.charAt(1) == ':' && (path.charAt(2) == '/' || path.charAt(2) == '\\')))
			throw new IOException("Expected an absolute locked file URI");

		return path;
	}
}
