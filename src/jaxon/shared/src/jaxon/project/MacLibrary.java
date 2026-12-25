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
	private static final String SYSTEM = "/usr/lib/libSystem.B.dylib";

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
		int data = MacMachO.align(TEXT + code.position(), page);

		int names = 1;
		for (Method export = exports; export != null; export = export.nextExport)
			names += export.method.name.length() + 2;

		ByteBuffer trie = exports(names);

		int imported = 0, bytes = 0;
		for (Import entry = imports; entry != null; entry = entry.next)
		{
			imported++;
			bytes += entry.symbol.length() + 2;
		}

		// Keep imported pointers before the state so the heap can end in zero-fill pages.
		int terminator = dispose >= 0 ? 8 : 0;
		int slots = terminator + imported * 8;
		int size = slots + state.length;
		int link = data + MacMachO.align(size, page);
		int linkAddress = data + MacMachO.align(size + zeroBytes, page);

		if (state.length > 0 || zeroBytes > 0)
			patchState(code, data + slots - TEXT);

		String[] libraries = new String[imported + 1];
		libraries[0] = SYSTEM;
		int paths = 1;
		int[] ordinals = new int[imported];
		ByteBuffer bind = ByteBuffer.allocate(bytes + imported * 6 + 16);

		if (imports != null)
		{
			bind.put((byte) 0x51).put((byte) 0x71); //Bind pointers in __DATA
			uleb(bind, terminator);

			int index = 0;
			for (Import entry = imports; entry != null; entry = entry.next)
			{
				String library = entry.library.equals("libSystem.B.dylib") ? SYSTEM : entry.library;

				int path = 0;
				while (path < paths && !library.equals(libraries[path]))
					path++;

				if (path == paths)
					libraries[paths++] = library;

				ordinals[index] = path + 1;
				bind.put((byte) 0x20);
				uleb(bind, path + 1);
				bind.put((byte) 0x40);
				string(bind, "_" + entry.symbol);
				bind.put((byte) 0x90); //DO_BIND advances one pointer
				thunk(code, entry.offset, data + terminator + index++ * 8);
			}

			bind.put((byte) 0);
			bind.position(MacMachO.align(bind.position(), 8));
		}

		// Rebase the single function pointer at the beginning of __DATA.
		int bindings = link + terminator;
		int table = bindings + bind.position();
		int symbols = MacMachO.align(table + trie.position(), 8);
		int strings = symbols + (count + imported) * 16;
		names += bytes;
		int signature = MacMachO.align(strings + names, 16);
		int total = signature + MacCodeSignature.length(signature);
		ByteBuffer file = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN);
		file.putInt(0xFEEDFACF).putInt(arm64 ? 0x0100000C : 0x01000007).putInt(arm64 ? 0 : 3).putInt(6);
		file.putInt(paths + (linkAddress > data ? 10 : 9)).putInt(0).putInt(0x100085).putInt(0);

		MacMachO.segment(file, "__TEXT", 0, data, 0, data, 5, 1);
		MacMachO.section(file, "__text", "__TEXT", TEXT, TEXT, code.position(), 4, 0x80000400);

		if (linkAddress > data)
		{
			int sections = (terminator > 0 ? 1 : 0) + (size > terminator ? 1 : 0) + (zeroBytes > 0 ? 1 : 0);
			MacMachO.segment(file, "__DATA", data, linkAddress - data, data, link - data, 3, sections);

			if (terminator > 0)
				MacMachO.section(file, "__mod_term_func", "__DATA", data, data, terminator, 3, 0xA);

			if (size > terminator)
				MacMachO.section(file, "__data", "__DATA", data + terminator, data + terminator, size - terminator, 3, 0);

			if (zeroBytes > 0)
				MacMachO.section(file, "__bss", "__DATA", data + size, 0, zeroBytes, 0, 1);
		}

		MacMachO.segment(file, "__LINKEDIT", linkAddress, MacMachO.align(total - link, page), link, total - link, 1, 0);

		file.putInt(0x80000022).putInt(48);
		file.putInt(terminator == 0 ? 0 : link).putInt(terminator);
		file.putInt(imported == 0 ? 0 : bindings).putInt(bind.position());
		file.position(file.position() + 16);
		file.putInt(table).putInt(symbols - table);
		file.putInt(2).putInt(24).putInt(symbols).putInt(count + imported).putInt(strings).putInt(signature - strings);
		file.putInt(0xB).putInt(80);
		file.putInt(0).putInt(0).putInt(0).putInt(count).putInt(count).putInt(imported);
		file.position(file.position() + 48);

		MacMachO.loadPath(file, 0xD, "@rpath/" + name, true);

		int start = file.position();
		for (int i = 0; i < paths; i++)
		{
			String library = libraries[i];

			if (file.position() + MacMachO.align(25 + library.length(), 8) + 64 > TEXT)
			{
				out.println("Mach-O load commands exceed the entry page");
				return null;
			}

			MacMachO.loadPath(file, 0xC, library, true);
		}

		Sha256 digest = new Sha256();
		digest.update(code.array(), 0, code.position());
		digest.update(state, 0, state.length);

		if (terminator > 0)
		{
			file.putInt(data, TEXT + dispose);
			digest.update(file.array(), data, terminator);
		}

		if (imports != null)
		{
			digest.update(file.array(), start, file.position() - start);
			digest.update(bind.array(), 0, bind.position());
		}

		digest.update(trie.array(), 0, trie.position());
		file.putInt(0x1B).putInt(24).put(digest.digest(), 0, 16);

		int minimum = arm64 ? 0x000B0000 : 0x000A0E00;
		file.putInt(0x32).putInt(24).putInt(1).putInt(minimum).putInt(minimum).putInt(0);
		file.putInt(0x1D).putInt(16).putInt(signature).putInt(total - signature);
		file.putInt(20, file.position() - 32);

		file.position(TEXT);
		file.put(code.array(), 0, code.position());
		file.position(data + slots);
		file.put(state);

		if (terminator > 0)
			file.putInt(link, 0x51002111); //pointer, segment 1 offset 0, rebase once, then zero padding

		file.position(bindings);
		file.put(bind.array(), 0, bind.position());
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

		index = 0;
		for (Import entry = imports; entry != null; entry = entry.next)
		{
			file.position(symbols + (count + index) * 16);
			file.putInt(offset).putInt(1 | ordinals[index++] << 24).putLong(0);
			file.position(strings + offset);
			string(file, "_" + entry.symbol);
			offset = file.position() - strings;
		}

		MacCodeSignature.sign(file.array(), signature, data, false);
		return file.array();
	}

	private void thunk(ByteBuffer code, int offset, int slot)
	{
		int end = code.position();
		code.position(offset);

		if (arm64)
		{
			int pages = (slot >>> 12) - ((TEXT + offset) >>> 12);
			code.putInt(0x90000010 | (pages & 3) << 29 | (pages >> 2 & 0x7FFFF) << 5); //adrp x16
			code.putInt(0xF9400210 | (slot & 4095) << 7); //ldr x16,[x16,#offset]
			code.putInt(0xD61F0200); //br x16
		}
		else
			code.put((byte) 0xFF).put((byte) 0x25).putInt(slot - (TEXT + offset + 6)); //jmp [rip+offset]

		code.position(end);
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
