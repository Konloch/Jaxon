package jaxon;

import java.util.ArrayList;
import java.util.List;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class SourcePaths
{
	private final List<String> paths = new ArrayList<>();
	RuntimeSources runtime;

	boolean add(String path)
	{
		if(paths.indexOf(path) >= 0)
			return false;

		return paths.add(path);
	}

	void append(String path)
	{
		paths.add(path);
	}

	void addDirectory(String path)
	{
		if(path == null)
			throw new NullPointerException("Missing source directory");

		String prefix = path + Host.separator();
		for(String root : paths)
			if(root.equals(path) || path.startsWith(root + Host.separator()))
				return;

		int kept = 0;
		for(int i = 0; i < paths.size(); i++)
		{
			String root = paths.get(i);
			if(!root.startsWith(prefix))
				paths.set(kept++, root);
		}

		while(paths.size() > kept)
			paths.remove(paths.size() - 1);

		paths.add(path);
	}

	int size()
	{
		return paths.size();
	}

	String[] array()
	{
		String[] result = new String[paths.size()];
		for(int i = 0; i < result.length; i++)
			result[i] = paths.get(i);

		return result;
	}
}
