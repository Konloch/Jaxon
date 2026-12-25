package jaxon;

import java.util.HashMap;
import java.util.HashSet;
import sjc.compbase.Context;
import sjc.frontend.SScanner;
import sjc.osio.TextReader;

/**
 * @author Konloch
 * @date 12/20/2026
 */
class WindowScanner extends SScanner
{
	final String[] sources;
	boolean required;
	boolean vulkan, metal;
	private final HashMap<String, HashSet<String>> packages = new HashMap<>();
	private final HashSet<String> visible = new HashSet<>();
	private final HashSet<String> vulkanTypes = new HashSet<>();
	private String prefix;
	private boolean declaration, magic;

	WindowScanner(String[] sources)
	{
		this.sources = sources;

		for (String path : sources)
		{
			int split = path.lastIndexOf('/');
			String pack = path.substring(path.indexOf("/java/") + 1, split).replace('/', '.');
			HashSet<String> names = packages.get(pack);

			if (names == null)
			{
				names = new HashSet<>();
				packages.put(pack, names);
			}

			String name = path.substring(split + 1, path.length() - 5);
			names.add(name);

			if (path.startsWith(WebRuntime.PREFIX + "vulkan/"))
				vulkanTypes.add(name);
		}
	}

	@Override
	public void init(TextReader reader, int file, Context ctx)
	{
		visible.clear();
		prefix = null;
		declaration = magic = false;

		super.init(reader, file, ctx);
	}

	@Override
	public boolean next()
	{
		boolean success = super.next();

		if (!success)
			return false;

		// AWT uses the software framebuffer. Only explicit GPU clients need the native bindings.
		if (nxtSym.type == S_ID || nxtSym.type == S_SCT)
		{
			String name = nxtSym.strBuf;

			if (!vulkan && (name.equals("vulkan") || vulkanTypes.contains(name)))
				vulkan = true;

			if (!metal && (name.equals("MetalRenderer") || name.equals("MetalWindow")))
				metal = true;
		}

		if (required)
			return success;

		if (nxtSym.type == S_DEL && nxtSym.par == D_DOT)
			return true;

		if (nxtSym.type == S_OKE && nxtSym.par == O_PACK)
		{
			declaration = true;
			visible.clear();
		}
		else if (nxtSym.type == S_DEL && nxtSym.par == D_SEM)
			declaration = false;

		if (magic && nxtSym.type == S_ENC && nxtSym.par == E_RO)
			return true;

		if (magic && nxtSym.type == S_SCT)
			required = visible.contains(nxtSym.strBuf);

		magic = false;

		if (nxtSym.type == S_ID)
			identifier(nxtSym.strBuf);
		else
		{
			if (prefix != null && nxtSym.type == S_ARI && nxtSym.par == A_MUL)
				include(prefix);

			prefix = null;
		}

		return true;
	}

	private void identifier(String name)
	{
		if (prefix == null)
		{
			if (!visible.isEmpty() && visible.contains(name))
				required = true;

			if (name.equals("java") || name.equals("MAGIC"))
				prefix = name;
		}
		else if (prefix.equals("MAGIC"))
		{
			magic = true;
			prefix = null;
		}
		else
		{
			HashSet<String> names = packages.get(prefix);

			if (names != null && names.contains(name))
				required = true;

			prefix += "." + name;

			if (declaration && lahSym.type == S_DEL && lahSym.par == D_SEM)
				include(prefix);
		}

		if (lahSym.type != S_DEL || lahSym.par != D_DOT)
			prefix = null;
	}

	private void include(String pack)
	{
		HashSet<String> names = packages.get(pack);

		if (names == null)
			return;

		// The shared SDK already supplies java.awt and java.platform.
		if (!pack.equals("java.awt") && !pack.equals("java.platform"))
			required = true;
		else
			visible.addAll(names);
	}
}
