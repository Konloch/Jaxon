package jaxon.project;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import sjc.output.SharedLibrary;

/**
 * @author Konloch
 * @date 12/16/2026
 */
public class MacLibrary extends SharedLibrary
{
	private static final int TEXT = 4096;

	private static class Node
	{
		char label;
		int entry, offset, children;
		Node first, last, sibling, next;
	}

	@Override
	protected byte[] encode(ByteBuffer code)
	{
		int page = MacMachO.PAGE;
		int link = MacMachO.align(TEXT + code.position(), page);
		int names = 1;
		for (Method export = exports; export != null; export = export.nextExport)
			names += export.method.name.length() + 2;

		ByteBuffer trie = exports(names);
		int symbols = MacMachO.align(link + trie.position(), 8);
		int strings = symbols + count * 16;
		int signature = MacMachO.align(strings + names, 16);
		int total = signature + MacCodeSignature.length(signature);
		ByteBuffer file = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN);
		file.putInt(0xFEEDFACF).putInt(arm64 ? 0x0100000C : 0x01000007).putInt(arm64 ? 0 : 3).putInt(6);
		file.putInt(10).putInt(0).putInt(0x100085).putInt(0);

		MacMachO.segment(file, "__TEXT", 0, link, 0, link, 5, 1);
		MacMachO.section(file, "__text", "__TEXT", TEXT, TEXT, code.position(), 4, 0x80000400);
		MacMachO.segment(file, "__LINKEDIT", link, MacMachO.align(total - link, page), link, total - link, 1, 0);

		file.putInt(0x80000022).putInt(48);
		file.position(file.position() + 32);
		file.putInt(link).putInt(symbols - link);
		file.putInt(2).putInt(24).putInt(symbols).putInt(count).putInt(strings).putInt(signature - strings);
		file.putInt(0xB).putInt(80);
		file.putInt(0).putInt(0).putInt(0).putInt(count).putInt(count).putInt(0);
		file.position(file.position() + 48);

		MacMachO.loadPath(file, 0xD, "@rpath/" + name, true);
		MacMachO.loadPath(file, 0xC, "/usr/lib/libSystem.B.dylib", true);

		Sha256 digest = new Sha256();
		digest.update(code.array(), 0, code.position());
		digest.update(trie.array(), 0, trie.position());
		file.putInt(0x1B).putInt(24).put(digest.digest(), 0, 16);

		int minimum = arm64 ? 0x000B0000 : 0x000A0E00;
		file.putInt(0x32).putInt(24).putInt(1).putInt(minimum).putInt(minimum).putInt(0);
		file.putInt(0x1D).putInt(16).putInt(signature).putInt(total - signature);
		file.putInt(20, file.position() - 32);

		file.position(TEXT);
		file.put(code.array(), 0, code.position());
		file.position(link);
		file.put(trie.array(), 0, trie.position());

		int index = 0, offset = 1;
		for (Method export = exports; export != null; export = export.nextExport)
		{
			file.position(symbols + index++ * 16);
			file.putInt(offset).putInt(0x10F).putLong(TEXT + export.entry);
			file.position(strings + offset);
			string(file, "_" + export.method.name);
			offset = file.position() - strings;
		}

		MacCodeSignature.sign(file.array(), signature, link, false);
		return file.array();
	}

	private ByteBuffer exports(int names)
	{
		// Sorted names share the last child of each common prefix.
		Node root = new Node(), tail = root;
		for (Method export = exports; export != null; export = export.nextExport)
		{
			Node node = root;
			String symbol = "_" + export.method.name;

			for (int i = 0; i < symbol.length(); i++)
			{
				char label = symbol.charAt(i);

				if (node.last == null || node.last.label != label)
				{
					Node child = new Node();
					child.label = label;

					if (node.last == null)
						node.first = child;
					else
						node.last.sibling = child;

					node.last = child;
					node.children++;
					tail.next = child;
					tail = child;
				}

				node = node.last;
			}

			node.entry = TEXT + export.entry;
		}

		// Child offsets are variable length. Repeat until every encoded offset fits.
		ByteBuffer trie = ByteBuffer.allocate(names * 16);
		boolean changed;

		do
		{
			changed = false;
			trie.position(0);

			for (Node node = root; node != null; node = node.next)
			{
				if (node.offset != trie.position())
				{
					node.offset = trie.position();
					changed = true;
				}

				trie.put((byte) 0);

				if (node.entry != 0)
				{
					trie.put((byte) 0);
					uleb(trie, node.entry);
					trie.array()[node.offset] = (byte) (trie.position() - node.offset - 1);
				}

				trie.put((byte) node.children);

				for (Node child = node.first; child != null; child = child.sibling)
				{
					trie.put((byte) child.label).put((byte) 0);
					uleb(trie, child.offset);
				}
			}
		} while (changed);

		return trie;
	}

	private void uleb(ByteBuffer file, int value)
	{
		while (value >= 128)
		{
			file.put((byte) (value | 128));
			value >>>= 7;
		}

		file.put((byte) value);
	}
}
