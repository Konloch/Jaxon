package jaxon;

import java.io.*;
import java.net.*;
import json.Json;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class PackageDownload
{
	private static boolean component(String value)
	{
		if(value.length() == 0 || value.equals(".") || value.equals(".."))
			return false;

		for(int i = 0; i < value.length(); i++)
		{
			char c = value.charAt(i);
			if(!(c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || c == '-' || c == '_' || c == '.'))
				return false;
		}

		return true;
	}

	private static int split(String source, String[] parts) throws IOException
	{
		if(!source.startsWith("https://github.com/"))
			throw new IOException("Invalid GitHub package URL");

		String path = source.substring(19);
		int n = 0, start = 0;
		for(int i = 0; i <= path.length(); i++)
			if(i == path.length() || path.charAt(i) == '/')
			{
				String part = path.substring(start, i);
				if(!component(part))
					throw new IOException("Invalid GitHub package path");

				if(n < parts.length)
					parts[n] = part;

				n++;
				start = i + 1;
			}

		return n;
	}

	static void checkTree(String source) throws IOException
	{
		String[] parts = new String[4];

		if (split(source, parts) < 4 || !parts[2].equals("tree") || source.indexOf("..") >= 0)
			throw new IOException("Expected a GitHub tree pinned to a full commit ID");

		SourceCatalog.checkCommit(parts[3]);
	}

	static void fetch(String source, File target, boolean archive) throws IOException
	{
		String url = source, repo = null, ref = null, folder = null, subtree = null;
		String[] parts = new String[6];
		int n = split(source, parts);
		String path = source.substring(19);

		if(n >= 4 && parts[2].equals("tree"))
		{
			repo = parts[0] + '/' + parts[1];
			ref = parts[3];

			if (n > 4 && !archive)
				folder = path.substring(repo.length() + "/tree/".length() + ref.length() + 1);
			else
			{
				url = "https://codeload.github.com/" + repo + "/zip/" + ref;
				subtree = n > 4 ? path.substring(repo.length() + "/tree/".length() + ref.length() + 1) : "";
			}
		}
		else if(n != 6 || !parts[2].equals("releases") || !parts[3].equals("download") || !parts[5].endsWith(".zip"))
			throw new IOException("Expected a GitHub directory or release ZIP");

		File stage = new File(target.getParentFile(), ".download-" + Host.processId());
		Host.checkPath(stage);
		if(!stage.createNewFile())
			throw new IOException("Could not stage download");

		try
		{
			if(folder != null)
			{
				fetchTree(repo, ref, folder, stage, target);
				return;
			}

			download(url, stage, 128 << 20);
			PackageZip.extract(stage, target, subtree);
		}
		finally
		{
			stage.delete();
		}
	}

	private static void fetchTree(String repo, String ref, String folder, File listing, File target) throws IOException
	{
		// Read the listing and every file from the same revision if the branch advances mid-download.
		String api = "https://api.github.com/repos/" + repo;
		download(api + "/commits?per_page=1&sha=" + ref, listing, 4 << 20);
		Json commits = Json.parse(ProjectBuild.read(listing.getPath()));
		if(commits.size() == 0)
			throw new IOException("No commits for " + ref);

		String revision = commits.get(0).get("sha").stringValue();
		String raw = "https://raw.githubusercontent.com/" + repo + '/' + revision + '/' + folder + '/';
		download(api + "/git/trees/" + revision + ':' + folder + "?recursive=1", listing, 4 << 20);

		Json tree = Json.parse(ProjectBuild.read(listing.getPath()));
		if(tree.get("truncated").booleanValue())
			throw new IOException("GitHub returned an incomplete package directory");

		Json entries = tree.get("tree");
		if(entries == null || entries.type() != Json.ARRAY)
			throw new IOException("Expected a package directory listing");

		int files = 0, remaining = 256 << 20;
		for(Json entry : entries)
		{
			String type = entry.get("type").stringValue();
			if(type.equals("tree"))
				continue;

			String mode = entry.get("mode").stringValue();
			if(!type.equals("blob") || (!mode.equals("100644") && !mode.equals("100755")))
				throw new IOException("Expected a regular file in the package directory");

			String path = entry.get("path").stringValue();
			File file = PackageZip.entry(target, path);
			if(!file.createNewFile())
				throw new IOException("Duplicate package file");

			String url = SourceCatalog.encodePath(new StringBuilder(raw), path).toString();
			int size = download(url, file, remaining < (64 << 20) ? remaining : 64 << 20);
			if(!String.valueOf(size).equals(entry.get("size").numberText()))
				throw new IOException("Incomplete package file: " + path);

			remaining -= size;
			files++;
		}

		if(files == 0)
			throw new IOException("Empty package directory");
	}

	static String catalog(File file, String tag) throws IOException
	{
		HttpURLConnection connection = open(SourceCatalog.CATALOG);

		try
		{
			if(tag != null)
				connection.setRequestProperty("If-None-Match", tag);

			int status = connection.getResponseCode();
			if(status == HttpURLConnection.HTTP_NOT_MODIFIED && tag != null)
				return null;

			if(status != HttpURLConnection.HTTP_OK)
				throw new IOException("HTTP " + status + " downloading " + SourceCatalog.CATALOG);

			String etag = connection.getHeaderField("ETag");
			copy(connection, file, SourceCatalog.MAX_CATALOG_SIZE);
			return etag == null ? "" : etag;
		}
		finally
		{
			connection.disconnect();
		}
	}

	private static HttpURLConnection open(String url) throws IOException
	{
		HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
		connection.setConnectTimeout(10000);
		connection.setReadTimeout(30000);
		return connection;
	}

	static int download(String url, File file, int limit) throws IOException
	{
		HttpURLConnection connection = open(url);

		try
		{
			int status = connection.getResponseCode();
			if (status != HttpURLConnection.HTTP_OK)
				throw new IOException("HTTP " + status + " downloading " + url);

			return copy(connection, file, limit);
		}
		finally
		{
			connection.disconnect();
		}
	}

	private static int copy(HttpURLConnection connection, File file, int limit) throws IOException
	{
		InputStream input = connection.getInputStream();

		try
		{
			FileOutputStream out = new FileOutputStream(file);

			try
			{
				byte[] buffer = new byte[32768];
				int total = 0, count;
				while ((count = input.read(buffer)) > 0)
				{
					if (count > limit - total)
						throw new IOException("Download exceeds the package size limit");

					out.write(buffer, 0, count);
					total += count;
				}

				return total;
			}
			finally
			{
				out.close();
			}
		}
		finally
		{
			input.close();
		}
	}
}
