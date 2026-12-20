package jaxon;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.platform.Platform;

/**
 * @author Konloch
 * @since 12/11/2026
 */
class UnixPath
{
	private static String quoted(File home, String directory, boolean fish)
	{
		String base = home.getPath();
		StringBuilder path = new StringBuilder();
		int start = 0;
		if(directory.equals(base) || directory.startsWith(base + "/"))
		{
			path.append("$HOME");
			start = base.length();
		}

		for(int i = start; i < directory.length(); i++)
		{
			char c = directory.charAt(i);
			if(c == '!')
				path.append("\"'!'\"");
			else
			{
				if(c == '"' || c == '\\' || c == '$' || !fish && c == '`')
					path.append('\\');

				path.append(c);
			}
		}

		return path.toString();
	}

	private static int find(byte[] data, byte[] line)
	{
		for(int i = 0; i <= data.length - line.length; i++)
		{
			if(line[0] != '\n' && i > 0 && data[i - 1] != '\n')
				continue;

			int j = 0;
			while(j < line.length && data[i + j] == line[j])
				j++;

			if(j == line.length)
				return i;
		}

		return -1;
	}

	private static File target(File home, File file, boolean install) throws IOException
	{
		File path = file;
		while(path != null && !Platform.fileSystem().operations().isLink(path))
			path = path.getParentFile();

		if(path == null)
			return file;

		File existing = file;
		while(existing != null && !existing.exists() && !Platform.fileSystem().operations().isLink(existing))
		{
			String name = existing.getName();
			if(name.equals(".") || name.equals(".."))
				break;

			existing = existing.getParentFile();
		}

		if(existing != null && (existing == file ? file.isFile() : existing.isDirectory()))
		{
			File resolved = existing.toPath().toRealPath().toFile();
			if(existing != file)
				resolved = new File(resolved, file.getPath().substring(existing.getPath().length() + 1));

			for(File parent = resolved.getParentFile(); parent != null; parent = parent.getParentFile())
				if(parent.getPath().equals(home.getPath()))
					return resolved;
		}

		if(install)
			throw new IOException("Expected a linked shell profile inside HOME at " + file.getPath());

		return null;
	}

	private static void profile(InstallationFiles changes, File home, File profile, boolean install, String command) throws IOException
	{
		File file = target(home, profile, install);
		if(file == null || !install && !file.isFile())
			return;

		boolean exists = file.exists();
		if(exists && !file.isFile())
			throw new IOException("Expected a shell profile at " + file.getPath());

		byte[] data = exists ? Files.readAllBytes(file.toPath()) : new byte[0];
		byte[] added = ("\n" + command + " # Jaxon PATH\n").getBytes(StandardCharsets.UTF_8);
		byte[] created = (command + " # Jaxon PATH (created file)\n").getBytes(StandardCharsets.UTF_8);
		byte[] line = added;
		int start = find(data, line);

		if(start < 0)
		{
			line = created;
			start = find(data, line);
		}

		if(install == (start >= 0))
			return;

		int mode = exists ? Platform.permissions().mode(file) : 0600;
		ByteArrayOutputStream out = new ByteArrayOutputStream();

		if(install)
		{
			out.write(data);
			out.write(exists ? added : created);
		}
		else
		{
			int end = start + line.length;
			if(line == created && start == 0 && end == data.length && !Platform.fileSystem().operations().isLink(profile))
			{
				changes.change(file, null, mode);
				return;
			}

			out.write(data, 0, start);
			if(start > 0 && data[start - 1] != '\n' && end < data.length && data[end] != '\n')
				out.write('\n');

			out.write(data, end, data.length - end);
		}

		changes.change(file, out.toByteArray(), mode);
	}

	private static File configured(String variable, File fallback)
	{
		String value = Host.environment(variable);
		return value != null && value.startsWith("/") ? new File(value) : fallback;
	}

	static void update(InstallationFiles changes, File home, String directory, boolean install) throws IOException
	{
		if(directory == null || !directory.startsWith("/") || directory.indexOf(':') >= 0 || directory.indexOf((char) 0) >= 0)
			throw new IOException("Expected an absolute PATH entry without a colon or NUL");

		directory = new File(directory).getPath();
		String shell = Host.environment("SHELL");
		String name = shell == null || shell.length() == 0 ? (Host.macOS() ? "zsh" : "sh") : new File(shell).getName();
		String path = quoted(home, directory, false);
		String export = "case \":${PATH-}:\" in *\":" + path + ":\"*) ;; *) export PATH=\"${PATH:+$PATH:}" + path + "\" ;; esac";
		File login = new File(home, ".profile");
		File bashProfile = new File(home, ".bash_profile"), bashLogin = new File(home, ".bash_login");

		if(!install)
		{
			profile(changes, home, bashProfile, false, export);
			profile(changes, home, bashLogin, false, export);
		}
		else if(name.equals("bash"))
		{
			if(bashProfile.isFile())
				login = bashProfile;
			else if(bashLogin.isFile())
				login = bashLogin;
		}

		if(!install || !name.equals("zsh") && !name.equals("fish"))
			profile(changes, home, login, install, export);

		if(!install || name.equals("bash"))
			profile(changes, home, new File(home, ".bashrc"), install, export);

		if(!install || name.equals("zsh"))
		{
			File dir = configured("ZDOTDIR", home);
			profile(changes, home, new File(dir, ".zprofile"), install, export);
			profile(changes, home, new File(dir, ".zshrc"), install, export);
		}

		if(!install || name.equals("fish"))
		{
			File dir = configured("XDG_CONFIG_HOME", new File(home, ".config"));
			path = quoted(home, directory, true);
			String command = "contains -- \"" + path + "\" $PATH; or set -gx PATH $PATH \"" + path + '"';
			profile(changes, home, new File(dir, "fish/config.fish"), install, command);
		}

		if(install && !(name.equals("sh") || name.equals("dash") || name.equals("ksh") || name.equals("ash") ||
				name.equals("bash") || name.equals("zsh") || name.equals("fish")))
			System.out.println("Updated .profile. For " + name + ", add " + directory + " to PATH in your shell configuration.");
	}
}
