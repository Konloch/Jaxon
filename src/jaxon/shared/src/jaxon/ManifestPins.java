package jaxon;

import java.io.IOException;
import yaml.Yaml;

//edit selected pins in place to preserve comments and target settings
/**
 * @author Konloch
 * @since 12/10/2026
 */
class ManifestPins
{
	String source;
	private final String newline;
	private final boolean starter;

	ManifestPins(String source, boolean starter)
	{
		this.source = source;
		this.starter = starter;
		newline = source.indexOf("\r\n") >= 0 ? "\r\n" : "\n";
	}

	void select(String name, String version, boolean target) throws IOException
	{
		Yaml root = ProjectBuild.manifest(source);
		if(root.type() != Yaml.MAPPING)
			throw new IOException("jaxon.yaml must contain a project mapping");

		String section = target ? "targets" : "dependencies";
		Yaml group = root.get(section);
		String key = yamlKey(name);
		String pin = target ? "{version: " + version + '}' : version;
		String entry = entry(key, pin);
		String output = null;

		if (starter && target)
		{
			String projectName = root.get("name").stringValue();
			output = ProjectBuild.defaultOutput(name, Jaxon.lower(projectName));

			if (output.indexOf(" #") >= 0)
				output = '"' + output + '"';
		}

		boolean emptyStarter = starter && group != null && group.type() == Yaml.MAPPING && group.size() == 0;
		if(group == null || group.type() == Yaml.NULL || emptyStarter)
		{
			String inline = "{" + entry + '}';

			if(group != null && !emptyStarter)
				replace(group, inline);
			else
			{
				String nested = target ? key + ':' + newline
						+ "    version: " + version : entry;
				if (output != null)
					nested += newline + "    output: " + output;

				String block = newline + "  " + nested;

				if(emptyStarter)
					replace(group.startOffset() - 1, group.endOffset(), block);
				else
					insert(root, entry(section, inline), section + ':' + block);
			}

			return;
		}

		if(target && group.type() == Yaml.SEQUENCE)
		{
			for(Yaml item : group)
			{
				String old = item.stringValue();
				int dash = ProjectBuild.versionSuffix(old);
				String id = dash < 0 ? old : old.substring(0, dash);

				if(name.equals(ProjectBuild.targetName(id)))
				{
					if(dash < 0 || !version.equals(old.substring(dash + 1)))
						replace(item, id + '-' + version);

					return;
				}
			}

			String value = name + '-' + version;
			insert(group, value, "- " + value);
			return;
		}

		if(group.type() != Yaml.MAPPING)
			throw new IOException("Invalid " + section + " in jaxon.yaml");

		Yaml old = group.get(name);

		if(target && old == null)
			for(Yaml item : group)
				if(name.equals(ProjectBuild.targetName(item.key())))
					old = item;

		if(old == null)
		{
			String block = target ? key + ':' + newline
					+ indent(group) + "  version: " + version : entry;
			if (output != null)
				block += newline + indent(group) + "  output: " + output;

			insert(group, entry, block);
			return;
		}

		if(target && old.type() == Yaml.MAPPING)
		{
			Yaml field = old.get("version");
			if(field == null)
			{
				String fieldEntry = entry("version", version);
				insert(old, fieldEntry, fieldEntry);
				return;
			}

			old = field;
		}

		if(old.type() == Yaml.NULL)
			replace(old, pin);
		else if(!old.stringValue().equals(version))
			replace(old, version);
	}

	void selectFirmware(String name) throws IOException
	{
		Yaml targets = ProjectBuild.manifest(source).get("targets");

		if (targets == null || targets.type() != Yaml.MAPPING)
			throw new IOException("Expected a target mapping for firmware");

		if (targets.get(name) != null)
			return;

		if (starter && targets.size() == 0)
			replace(targets.startOffset() - 1, targets.endOffset(), newline + "  " + name + ':' + newline + "    sdk: .");
		else
			insert(targets, name + ": {sdk: .}", name + ':' + newline + indent(targets) + "  sdk: .");
	}

	private static String entry(String key, String value)
	{
		return key + ": " + value;
	}

	void remove(String name) throws IOException
	{
		Yaml group = ProjectBuild.manifest(source).get("dependencies");
		Yaml previous = null, dependency = null;

		if(group != null && group.type() == Yaml.MAPPING)
			for(Yaml item : group)
			{
				if(item.key().equals(name))
				{
					dependency = item;
					break;
				}

				previous = item;
			}

		if(dependency == null)
			throw new IOException("Not a direct dependency: " + name);

		if(group.size() == 1)
		{
			replace(group, "{}");
			return;
		}

		int start = group.startOffset(), end = dependency.endOffset();

		if(source.charAt(start) == '{')
		{
			if(previous == null)
			{
				start++;
				while(source.charAt(end) != ',')
					end++;
				end++;

				while(source.charAt(end) == ' ')
					end++;
			}
			else
				start = previous.endOffset();
		}
		else
		{
			if(previous == null)
				while(start > 0 && source.charAt(start - 1) == ' ')
					start--;
			else
			{
				start = nextLine(previous.endOffset());
				int text = start;
				while(text < end)
				{
					char c = source.charAt(text);
					if(c == ' ' || c == '\t')
						text++;
					else if(c == '#' || c == '\n' || c == '\r')
					{
						start = nextLine(text);
						text = start;
					}
					else
						break;
				}
			}

			end = nextLine(end);
		}

		replace(start, end, "");
	}

	private int nextLine(int at)
	{
		while(at < source.length() && source.charAt(at) != '\n' && source.charAt(at) != '\r')
			at++;

		if(at < source.length() && source.charAt(at) == '\r')
			at++;
		if(at < source.length() && source.charAt(at) == '\n')
			at++;

		return at;
	}

	private static String yamlKey(String key)
	{
		char first = key.charAt(0);
		if((first >= '0' && first <= '9') || key.equals("null") || key.equals("true") || key.equals("false") ||
				key.equals("yes") || key.equals("no") || key.equals("on") || key.equals("off"))
			return "'" + key + "'";

		return key;
	}

	private String indent(Yaml node)
	{
		int i = node.startOffset();
		while(i > 0 && source.charAt(i - 1) == ' ')
			i--;

		return source.substring(i, node.startOffset());
	}

	private void replace(Yaml node, String value)
	{
		if(node.startOffset() == node.endOffset())
			value = " " + value;
		else if(node.type() == Yaml.STRING)
		{
			char quote = source.charAt(node.startOffset());
			if(quote == '\'' || quote == '"')
				value = quote + value + quote;
		}

		replace(node.startOffset(), node.endOffset(), value);
	}

	private void replace(int start, int end, String value)
	{
		source = source.substring(0, start) + value + source.substring(end);
	}

	private void insert(Yaml group, String inline, String block)
	{
		int at = group.endOffset();
		char open = source.charAt(group.startOffset());
		String value;

		if(open == '{' || open == '[')
		{
			at--;
			int last = at - 1;
			while(last > group.startOffset() && source.charAt(last) <= ' ')
				last--;

			value = group.size() == 0 || source.charAt(last) == ',' ? inline : ", " + inline;
		}
		else
		{
			while(at < source.length() && source.charAt(at) != '\n' && source.charAt(at) != '\r')
				at++;

			value = newline + indent(group) + block;
		}

		replace(at, at, value);
	}
}
