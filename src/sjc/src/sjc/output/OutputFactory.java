/* Copyright (C) 2005, 2006, 2007, 2008, 2009 Stefan Frenz
 *
 * This file is part of SJC, the Small Java Compiler written by Stefan Frenz.
 *
 * SJC is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SJC is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with SJC. If not, see <http://www.gnu.org/licenses/>.
 */

package sjc.output;

import sjc.osio.TextPrinter;

/**
 * OutputFactory: creation of output dependent outputformatter
 *
 * @author S. Frenz
 * @version 090207 added copyright notice
 * version 061219 removed HexOut (now integrated into BootOut)
 * version 061001 added HexOut
 * version 060620 removed syminfo functionality
 * version 060607 initial version
 */

public class OutputFactory
{
	public static void printKnownOutputFormats(TextPrinter v)
	{
		v.println(" raw  - just write the image (default)");
		RawOut.printValidParameters(v);
		v.println(" pe32 - Windows IA32 executable (console or gui)");
		v.println(" boot - write a bootable image, parameters are:");
		BootOut.printValidParameters(v);
		v.println(" pe64 - Windows AMD64 executable, subsystem console or gui");
		v.println(" elf32 - FreeBSD IA32 executable");
		v.println(" elf64 - Linux or FreeBSD AMD64 or ARM64 executable");
		v.println(" riscvelf - Linux RISC-V 64-bit executable");
		v.println(" riscvvirt - RISC-V 32-bit or 64-bit ELF for QEMU virt");
		v.println(" esp32-c3 - ESP32-C3 flash image");
		v.println(" rp2040 - Raspberry Pi Pico ARMv6-M UF2 image");
		v.println(" pico2 - Raspberry Pi Pico 2 RISC-V UF2 image");
	}
	
	public static OutputFormat getOutputFormat(String name)
	{
		if (name == null || name.equals("raw"))
			return new RawOut();
		if (name.equals("pe32"))
			return new PE32();
		if (name.equals("dll"))
			return new WinDLL();
		if (name.equals("boot"))
			return new BootOut();
		if (name.equals("pe64"))
			return new Win64();
		if (name.equals("elf32"))
			return new ELF32();
		if (name.equals("elf64"))
			return new ELF64();
		if (name.equals("riscvelf"))
			return new RISCVElf(true);
		if (name.equals("riscvvirt"))
			return new RISCVElf(false);
		if (name.equals("esp32-c3"))
			return new ESP32C3();
		if (name.equals("rp2040"))
			return new RP2040();
		if (name.equals("pico2"))
			return new Pico2();
		return null;
	}
}
