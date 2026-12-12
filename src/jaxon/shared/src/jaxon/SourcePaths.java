package jaxon;

/**
 * @author Konloch
 * @since 12/10/2026
 */
class SourcePaths
{
	private String[] paths = new String[16];
	private int size;

	boolean add(String path)
	{
		for(int i = 0; i < size; i++)
			if(paths[i].equals(path))
				return false;

		append(path);
		return true;
	}

	void append(String path)
	{
		if(size == paths.length)
		{
			String[] grown = new String[size * 2];
			for(int i = 0; i < size; i++)
				grown[i] = paths[i];

			paths = grown;
		}

		paths[size++] = path;
	}

	void addDirectory(String path)
	{
		if(path == null)
			throw new NullPointerException("Missing source directory");

		String prefix = path + Host.separator();
		for(int i = 0; i < size; i++)
			if(paths[i].equals(path) || path.startsWith(paths[i] + Host.separator()))
				return;

		int kept = 0;
		for(int i = 0; i < size; i++)
			if(!paths[i].startsWith(prefix))
				paths[kept++] = paths[i];

		size = kept;
		append(path);
	}

	int size()
	{
		return size;
	}

	String[] array()
	{
		String[] result = new String[size];
		for(int i = 0; i < size; i++)
			result[i] = paths[i];

		return result;
	}
}
