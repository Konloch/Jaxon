/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of Jaxon's fork of SJC
 * (Small Java Compiler).
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.backend.x86;

/**
 * Assign frame slots with disjoint live ranges to the same register.
 *
 * @author Konloch
 */
final class X86Liveness
{
	static int[] allocate(int[] reads, int[] writes, int[] branch, boolean[] fallsThrough, int[] weight, int[] registers, int[] liveAtEntry, int[] liveAtCall)
	{
		int[] result = new int[weight.length];
		liveAtEntry[0] = 0;

		if (reads.length == 0 || reads.length > 4096 || weight.length > 32 || registers.length == 0 ||
				liveAtCall != null && liveAtCall.length != reads.length)
			return unallocated(result, liveAtCall);

		int candidates = 0;
		for (int slot = 0; slot < weight.length; slot++)
			if (weight[slot] > 0)
				candidates |= 1 << slot;

		if (candidates == 0)
			return unallocated(result, liveAtCall);

		// The extra empty set represents fallthrough past the last instruction.
		int[] live = new int[reads.length + 1];
		boolean changed = true;
		for (int pass = 0; changed && pass < 32; pass++)
		{
			changed = false;
			for (int i = reads.length - 1; i >= 0; i--)
			{
				int next = fallsThrough[i] ? live[i + 1] : 0;

				if (branch[i] != -1)
					next |= live[branch[i]];

				int before = (reads[i] | next & ~writes[i]) & candidates;

				if (live[i] != before)
				{
					live[i] = before;
					changed = true;
				}
			}
		}

		// An incomplete fixed point cannot prove it is safe to share registers.
		if (changed)
			return unallocated(result, liveAtCall);

		int[] conflicts = new int[weight.length];
		for (int i = 0; i < reads.length; i++)
		{
			int next = fallsThrough[i] ? live[i + 1] : 0;

			if (branch[i] != -1)
				next |= live[branch[i]];

			// Charge a store and a reload only for values carried through the call.
			if (liveAtCall != null && liveAtCall[i] != 0)
			{
				int cost = liveAtCall[i] * 2;
				liveAtCall[i] = live[i] & next & ~writes[i];

				int crossing = liveAtCall[i];
				for (int slot = 0; crossing != 0; slot++, crossing >>>= 1)
				{
					if ((crossing & 1) == 0)
						continue;

					weight[slot] -= cost;
					if (weight[slot] < 3)
						candidates &= ~(1 << slot);
				}
			}

			// Even a dead write would clobber a value needed by a successor.
			int after = next | writes[i] & candidates;
			int active = live[i] | after;
			for (int slot = 0; active != 0; slot++, active >>>= 1)
			{
				if ((active & 1) == 0)
					continue;

				int bit = 1 << slot;

				if ((live[i] & bit) != 0)
					conflicts[slot] |= live[i];

				if ((after & bit) != 0)
					conflicts[slot] |= after;
			}
		}

		// Prefer the hottest remaining slot. Leave it in the frame if all registers conflict.
		int[] occupied = new int[registers.length];
		int allocated = 0;
		while (candidates != 0)
		{
			int best = -1;
			for (int slot = 0; slot < weight.length; slot++)
				if ((candidates & (1 << slot)) != 0 && (best < 0 || weight[slot] > weight[best]))
					best = slot;

			int bit = 1 << best;
			candidates &= ~bit;

			for (int reg = 0; reg < registers.length; reg++)
			{
				if (registers[reg] == 0 || (occupied[reg] & conflicts[best]) != 0)
					continue;

				result[best] = registers[reg];
				occupied[reg] |= bit;
				allocated |= bit;
				break;
			}
		}

		liveAtEntry[0] = live[0] & allocated;

		if (liveAtCall != null)
			for (int i = 0; i < liveAtCall.length; i++)
				liveAtCall[i] &= allocated;

		return result;
	}

	private static int[] unallocated(int[] result, int[] liveAtCall)
	{
		if (liveAtCall != null)
			for (int i = 0; i < liveAtCall.length; i++)
				liveAtCall[i] = 0;

		return result;
	}
}
