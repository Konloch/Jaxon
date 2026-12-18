/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.backend.wasm;

import sjc.backend.Instruction;
import sjc.backend.ssa.SSA;
import sjc.backend.ssa.SSADef;
import sjc.compbase.Marks;
import sjc.compbase.Mthd;
import sjc.compbase.Modifier;
import sjc.compbase.Ops;
import sjc.compbase.StdTypes;
import sjc.compbase.StringList;

/**
 * @author Konloch
 * @date 12/17/2026
 */
public class WASM extends SSA
{
	private static final int INVERT_FLOAT = 0x100;
	private static final int I_FILL = -1000;
	public final WasmModule module;
	private final boolean wide;
	private WasmWriter body;
	private WasmLocals locals;
	private WasmFlow flow;
	private Instruction immediate;
	private Mthd method;
	private int depth, label;
	private int[] maps;
	private int fillScratch;

	public WASM(boolean wide)
	{
		super(wide ? 8 : 4);
		this.wide = wide;
		module = new WasmModule(wide);
	}

	@Override
	public void putRef(Object loc, int offset, Object ptr, int ptrOff)
	{
		if (wide)
			mem.putLong(loc, offset, mem.getAddrAsLong(ptr, ptrOff));
		else
			super.putRef(loc, offset, ptr, ptrOff);
	}

	@Override
	public void putCodeRef(Object loc, int offset, Object ptr, int ptrOff)
	{
		putRef(loc, offset, ptr, ptrOff);
	}

	@Override
	public void genCallConst(Mthd target, int parSize)
	{
		// SJC shares the parent's method descriptor for a forwarding constructor.
		while (target.redirect != null)
			target = target.redirect;

		super.genCallConst(target, parSize);
	}

	@Override
	public int comparisonCondition(int type, int condition, boolean jumpOnTrue)
	{
		if (type == StdTypes.T_FLT || type == StdTypes.T_DBL)
			return jumpOnTrue ? condition : condition | INVERT_FLOAT;

		return super.comparisonCondition(type, condition, jumpOnTrue);
	}

	@Override
	public int genComp(int left, int right, int type, int condition)
	{
		if (type == StdTypes.T_FLT || type == StdTypes.T_DBL)
		{
			super.genComp(left, right, type, condition);
			return Ops.C_NE;
		}

		return super.genComp(left, right, type, condition);
	}

	@Override
	public void finalizeInstructions(Instruction first)
	{
		// Each method descriptor carries its slot in the Wasm function table.
		first.putInt(0);
	}

	@Override
	public void finalizeInstructionAddresses(Mthd generating, Instruction first, Object loc, int offset)
	{
		method = generating;
		module.start = ctx.startMthd;
		body = new WasmWriter(wide);
		WasmModule.Function function = module.function(method);
		function.body = body;
		module.imports.enter(function);
		first.replaceInt(0, function.index + 1);

		int registers = SSADef.R_PRIR;
		boolean fills = false;
		for (Instruction i = first; i != null; i = i.next)
		{
			i.iPar3 = 0;

			if (i.type == I_FILL)
				fills = true;

			if (i.type == SSADef.I_ALLOCREG && i.reg0 > registers)
				registers = i.reg0;
		}

		if (wide)
		{
			maps = new int[registers + 1];
			for (Instruction i = first; i != null; i = i.next)
			{
				if ((i.type == SSADef.I_ALLOCREG && i.iPar1 == -2 || i.type == SSADef.I_MOVEMAP) &&
						i.reg0 >= SSADef.R_GPRS && maps[i.reg0] == 0)
					maps[i.reg0] = ++registers;
			}
		}

		fillScratch = fills ? ++registers : 0;

		boolean handlers = false;
		for (Instruction i = first; i != null; i = i.next)
		{
			if (i.type == SSADef.I_TFBUILD || i.type == SSADef.I_TFUPD2)
				handlers = true;
			else if (i.type != SSADef.I_JUMP)
				continue;

			i.jDest.iPar3 = -1;
		}

		int labels = 0;
		for (Instruction i = first; i != null; i = i.next)
			if (i.iPar3 < 0)
				i.iPar3 = ++labels;

		boolean optimize = (method.marker & Marks.K_NOPT) == 0;

		if (optimize)
			WasmValues.optimize(first, registers);

		flow = optimize && !handlers ? WasmFlow.create(first) : null;
		locals = new WasmLocals(first, registers, wide, optimize);
		WasmFrame frame = new WasmFrame(optimize ? first : null, wide);
		WasmInvariant invariant = new WasmInvariant(first, frame);
		locals.declare(body, frame.groups() + invariant.groups());
		frame.declare(body);
		invariant.declare(body);

		depth = labels;
		label = 0;
		immediate = null;

		if (flow == null && labels > 0)
		{
			body.instruction(0x03, 0x40);
			for (int i = 0; i <= labels; i++)
				body.instruction(0x02, 0x40);

			body.instruction(0x20, 0);
			body.instruction(0x0E, labels);
			for (int i = 0; i <= labels; i++)
				body.unsigned(i);

			body.write(0x0B);
		}

		for (Instruction i = first; i != null; i = i.next)
		{
			if (flow != null)
				flow.before(body, i, this, frame);
			else if (i.iPar3 > 0)
			{
				label = i.iPar3;
				body.write(0x0B);
				depth--;
			}

			if (invariant.lower(body, i, locals) || frame.lower(body, i, locals))
				continue;

			if (optimize && (i.type == SSADef.I_LOADim_i || i.type == SSADef.I_LOADim_l || i.type == SSADef.I_LOADnp) && immediateOperand(i))
			{
				immediate = i;
				continue;
			}

			if (i.type == SSADef.I_CALLim_p && i.refMthd == ctx.rteDoThrowMd)
				WasmThrow.raise(body);
			else
				lower(i);

			if (i.type == SSADef.I_ENTER)
			{
				frame.initialize(body, locals.count());
				invariant.initialize(body, locals.count() + frame.count());
			}
			else if (i.type == SSADef.I_CALLim_p || i.type == SSADef.I_CALL || i.type == SSADef.I_CALLind)
				WasmThrow.check(body, handlers, depth);
		}

		if (flow != null)
			flow.finish(body);
		else if (labels > 0)
			body.write(0x0B);

		body.instruction(0x20, SSADef.R_PRIR);
		body.write(0x0B);
	}

	void lowerTest(Instruction i, WasmFrame frame)
	{
		if (!frame.lower(body, i, locals))
			lower(i);
	}

	private void get(int register, int type)
	{
		locals.get(body, register, type);
	}

	private void set(int register, int type)
	{
		locals.set(body, register, type);
	}

	private void load(int type)
	{
		if (type == 1)
			body.memory(0x2C);
		else if (type == 2 || type == 3)
			body.memory(type == 2 ? 0x2E : 0x2F);
		else
			body.memory(type == 8 || type == 9 || type == -2 || type == -1 && wide ? 0x29 : 0x28);
	}

	private void store(int type)
	{
		if (type == 1)
			body.memory(0x3A);
		else if (type == 2 || type == 3)
			body.memory(0x3B);
		else
			body.memory(type == 8 || type == 9 || type == -2 || type == -1 && wide ? 0x37 : 0x36);
	}

	private void convert(Instruction i)
	{
		int from = i.iPar2, to = i.iPar1;
		if (from == -1 && wide)
			from = 8;

		if (to == -1 && wide)
			to = 8;

		get(i.reg1, from);

		if (from == 5 || from == 9)
		{
			if (to == 5 || to == 9)
			{
				if (from != to)
					body.write(to == 5 ? 0xB6 : 0xBB);
			}
			else
				body.instruction(0xFC, (to == 8 ? 4 : 0) + (from == 9 ? 2 : 0));
		}
		else if (to == 5 || to == 9)
			body.write((to == 5 ? 0xB2 : 0xB7) + (from == 8 ? 2 : 0));
		else if (to == 8 && from != 8)
			body.write(0xAC);
		else if (from == 8 && to != 8)
			body.write(0xA7);

		if (to == 1 || to == 2)
			body.write(to == 1 ? 0xC0 : 0xC1);
		else if (to == 3)
		{
			body.integer(65535);
			body.write(0x71);
		}

		set(i.reg0, to);
	}

	private boolean immediateOperand(Instruction load)
	{
		Instruction use = load.next;

		if (load.reg0 < SSADef.R_GPRS || use == null || use.isDest || use.iPar3 != 0 || use.reg0 == load.reg0 ||
				use.next == null || use.next.type != SSADef.I_KILLREG || use.next.reg0 != load.reg0)
			return false;

		if (load.type == SSADef.I_LOADnp)
			return load.iPar1 == -1 && use.type == SSADef.I_CMP && use.iPar1 == -1 && use.reg1 == load.reg0 &&
					(use.iPar2 == Ops.C_EQ || use.iPar2 == Ops.C_NE);

		if (load.iPar1 != use.iPar1)
			return false;

		if (load.type == SSADef.I_LOADim_l ? load.iPar1 != 8 && load.iPar1 != 9 : load.iPar1 != 4 && load.iPar1 != 5)
			return false;

		if (use.type == SSADef.I_CMP)
			return use.reg1 == load.reg0;

		return use.reg2 == load.reg0 && use.reg1 != load.reg0 && WasmValues.binary(use.type);
	}

	private void compare(Instruction i)
	{
		int type = i.iPar1;
		boolean floating = type == 5 || type == 9;
		if (wide && (type == -1 || type == -2))
			type = 8;

		int base = floating ? (type == 5 ? 0x5B : 0x61) : (type == 8 ? 0x51 : 0x46);
		get(i.reg0, type);

		if (immediate != null && immediate == i.prev)
		{
			long value = immediate.type == SSADef.I_LOADnp ? 0 : immediate.type == SSADef.I_LOADim_l ? immediate.lPar : immediate.iPar2;

			if (!floating && value == 0 && (i.iPar2 == Ops.C_EQ || i.iPar2 == Ops.C_NE))
			{
				body.write(type == 8 ? 0x50 : 0x45);

				if (i.iPar2 == Ops.C_NE)
					body.write(0x45);

				return;
			}

			locals.literal(body, type, value);
		}
		else
			get(i.reg1, type);

		switch (i.iPar2 & ~INVERT_FLOAT)
		{
			case Ops.C_EQ:
				body.write(base);
				break;
			case Ops.C_NE:
				body.write(base + 1);
				break;
			case Ops.C_LW:
				body.write(base + 2);
				break;
			case Ops.C_GT:
				body.write(base + (floating ? 3 : 4));
				break;
			case Ops.C_LE:
				body.write(base + (floating ? 4 : 6));
				break;
			case Ops.C_GE:
				body.write(base + (floating ? 5 : 8));
				break;
			case Ops.C_BO:
				body.write(base + 3);
				break;
			default:
				fatalError("Unsupported WebAssembly comparison");
		}

		if ((i.iPar2 & INVERT_FLOAT) != 0)
			body.write(0x45);
	}

	private void binary(Instruction i)
	{
		int type = i.iPar1;
		boolean floating = type == 5 || type == 9;
		int base = floating ? (type == 5 ? 0x92 : 0xA0) : (type == 8 ? 0x7C : 0x6A);

		// Java wraps MIN_VALUE / -1. Wasm signed division traps on this pair.
		boolean division = !floating && i.type == SSADef.I_DIV;
		if (division)
		{
			get(i.reg2, type);
			if (type == 8)
				body.constant(-1);
			else
				body.integer(-1);

			body.write(type == 8 ? 0x51 : 0x46);
			body.instruction(0x04, type == 8 ? 0x7E : 0x7F);
			if (type == 8)
				body.constant(0);
			else
				body.integer(0);

			get(i.reg1, type);
			body.write(base + 1);
			body.write(0x05);
		}

		get(i.reg1, type);

		if (immediate != null && immediate == i.prev)
			locals.literal(body, type, immediate.type == SSADef.I_LOADim_l ? immediate.lPar : immediate.iPar2);
		else
			get(i.reg2, type);

		switch (i.type)
		{
			case SSADef.I_ADD:
				body.write(base);
				break;
			case SSADef.I_SUB:
				body.write(base + 1);
				break;
			case SSADef.I_MUL:
				body.write(base + 2);
				break;
			case SSADef.I_DIV:
				body.write(base + 3);
				if (division)
					body.write(0x0B);
				break;
			case SSADef.I_MOD:
				if (floating)
					fatalError("Expected rte.FloatingPoint.remainder for floating-point modulo");

				body.write(base + 5);
				break;
			case SSADef.I_AND:
				body.write(base + 7);
				break;
			case SSADef.I_OR:
				body.write(base + 8);
				break;
			case SSADef.I_XOR:
				body.write(base + 9);
				break;
			case SSADef.I_SHL:
				body.write(base + 10);
				break;
			case SSADef.I_SHRA:
				body.write(base + 11);
				break;
			case SSADef.I_SHRL:
				body.write(base + 12);
				break;
		}

		set(i.reg0, type);
	}

	// wasm32 packs both pointers into one local. Memory64 needs a second i64.
	private void pair(int object, int descriptor)
	{
		get(object, 4);
		body.write(0xAD);
		get(descriptor, 8);
		body.constant(32);
		body.write(0x86);
		body.write(0x84);
	}

	private void sendContext()
	{
		if (wide)
		{
			get(SSADef.R_INST, 8);
			body.instruction(0x24, WasmModule.CONTEXT);
			get(SSADef.R_CLSS, 8);
			body.instruction(0x24, WasmModule.CLASS);
			return;
		}

		pair(SSADef.R_INST, SSADef.R_CLSS);
		body.instruction(0x24, WasmModule.CONTEXT);
	}

	private void receiveContext()
	{
		if (wide)
		{
			body.instruction(0x23, WasmModule.CONTEXT);
			set(SSADef.R_INST, 8);
			body.instruction(0x23, WasmModule.CLASS);
			set(SSADef.R_CLSS, 8);
			return;
		}

		body.instruction(0x23, WasmModule.CONTEXT);
		body.write(0xA7);
		set(SSADef.R_INST, 4);
		body.instruction(0x23, WasmModule.CONTEXT);
		body.constant(32);
		body.write(0x88);
		set(SSADef.R_CLSS, 8);
	}

	private void mapRegister(int register, boolean read)
	{
		if (register == SSADef.R_PRIR)
			body.instruction(read ? 0x23 : 0x24, WasmModule.MAP);
		else if (maps[register] == 0)
			fatalError("wasm64 interface map requires a register pair");
		else
			body.instruction(read ? 0x20 : 0x21, locals.index(maps[register]));
	}

	private boolean lowerInterface(Instruction i)
	{
		switch (i.type)
		{
			case SSADef.I_LOADnp:
				body.constant(0);
				set(i.reg0, 8);
				body.constant(0);
				mapRegister(i.reg0, false);
				break;

			case SSADef.I_COPY:
				get(i.reg1, 8);
				set(i.reg0, 8);
				mapRegister(i.reg1, true);
				mapRegister(i.reg0, false);
				break;

			case SSADef.I_LOADval:
				get(i.reg1, 8);
				body.instruction(0x29, 0);
				body.unsigned(8);
				mapRegister(i.reg0, false);
				get(i.reg1, 8);
				load(8);
				set(i.reg0, 8);
				break;

			case SSADef.I_ASSIGN:
				get(i.reg0, 8);
				get(i.reg1, 8);
				store(8);
				get(i.reg0, 8);
				mapRegister(i.reg1, true);
				body.instruction(0x37, 0);
				body.unsigned(8);
				break;

			case SSADef.I_PUSH:
				body.reserve(16);
				get(i.reg0, 8);
				store(8);
				body.instruction(0x23, 0);
				mapRegister(i.reg0, true);
				body.instruction(0x37, 0);
				body.unsigned(8);
				break;

			case SSADef.I_POP:
				body.instruction(0x23, 0);
				load(8);
				set(i.reg0, 8);
				body.instruction(0x23, 0);
				body.instruction(0x29, 0);
				body.unsigned(8);
				mapRegister(i.reg0, false);
				body.stack(16);
				break;

			default:
				return false;
		}

		return true;
	}

	private void indirectCall(Instruction i)
	{
		sendContext();

		if (i.type == SSADef.I_CALLind)
		{
			get(SSADef.R_CLSS, -1);

			if (wide)
				mapRegister(i.reg0, true);
			else
			{
				get(i.reg0, 8);
				body.constant(32);
				body.write(0x88);
				body.write(0xA7);
			}

			// Interface method offsets are signed 32-bit displacements in both layouts.
			body.pointer(i.iPar1);
			body.addPointer();
			body.memory(wide ? 0x34 : 0x28);
		}
		else
		{
			get(i.reg0, -1);
			body.pointer(i.iPar1);
		}

		// The descriptor pointer follows the memory width. Its table slot stays i32.
		body.addPointer();
		load(-1);
		body.pointer(ctx.codeStart);
		body.addPointer();
		load(4);
		body.instruction(0x11, 0);
		body.write(0);
	}

	public void genFill(int address, int count, int color)
	{
		Instruction i = getUnlinkedInstruction();
		i.type = I_FILL;
		i.reg0 = address;
		i.reg1 = count;
		i.reg2 = color;
		appendInstruction(i);
	}

	private void fillLoop(Instruction i, int step)
	{
		get(i.reg1, 4);
		body.integer(step);
		body.write(0x4F);
		body.instruction(0x04, 0x40);

		if (step > 1)
		{
			// Repeat the unsigned int in both halves of a single store.
			get(i.reg2, 4);
			body.write(0xAD);
			body.constant(0x100000001L);
			body.write(0x7E);
			set(fillScratch, 8);
		}

		body.instruction(0x03, 0x40);

		int stride = step > 1 ? 2 : 1;
		for (int n = 0; n < step; n += stride)
		{
			get(i.reg0, -1);

			if (stride == 2)
			{
				get(fillScratch, 8);
				body.instruction(0x37, 2);
			}
			else
			{
				get(i.reg2, 4);
				body.instruction(0x36, 0);
			}

			body.unsigned(n * 4);
		}

		get(i.reg0, -1);
		body.pointer(step * 4);
		body.addPointer();
		set(i.reg0, -1);
		get(i.reg1, 4);
		body.integer(step);
		body.write(0x6B);
		set(i.reg1, 4);

		get(i.reg1, 4);
		body.integer(step);
		body.write(0x4F);
		body.instruction(0x0D, 0);
		body.write(0x0B);
		body.write(0x0B);
	}

	private void fill(Instruction i)
	{
		// memory.fill repeats a byte, so all four bytes of the value must match.
		get(i.reg2, 4);
		body.integer(255);
		body.write(0x71);
		body.integer(0x01010101);
		body.write(0x6C);
		get(i.reg2, 4);
		body.write(0x46);
		body.instruction(0x04, 0x40);
		get(i.reg0, -1);
		get(i.reg2, 4);
		get(i.reg1, 4);

		if (wide)
			body.write(0xAD);

		body.pointer(2);
		body.write(wide ? 0x86 : 0x74);
		body.instruction(0xFC, 11);
		body.write(0);

		body.write(0x05);
		fillLoop(i, 4);
		fillLoop(i, 1);
		body.write(0x0B);
	}

	private void lower(Instruction i)
	{
		int type = i.iPar1;
		int raw = type == 8 || type == 9 || type == -2 || type == -1 && wide ? 8 : 4;

		if (wide && type == -2 && lowerInterface(i))
			return;

		switch (i.type)
		{
			case I_FILL:
				fill(i);
				break;

			case I_NONE:
			case SSADef.I_MARKER:
			case SSADef.I_NFREG:
			case SSADef.I_REGRANGE:
			case SSADef.I_KILLREG:
			case SSADef.I_KILLOJMP:
			case SSADef.I_FLOWHINT:
			case SSADef.I_ALLOCREG:
			case SSADef.I_SAVE:
			case SSADef.I_REST:
				break;

			case SSADef.I_ENTER:
				if ((method.modifier & Modifier.M_STAT) == 0)
					receiveContext();

				body.instruction(0x23, 0);
				set(SSADef.R_BASE, -1);
				body.stack(-type);
				break;

			case SSADef.I_LEAVE:
				get(SSADef.R_BASE, -1);

				if (i.iPar2 != 0)
				{
					body.pointer(i.iPar2);
					body.addPointer();
				}

				body.instruction(0x24, 0);
				break;

			case SSADef.I_LOADim_i:
			case SSADef.I_LOADim_l:
			case SSADef.I_LOADnp:
			case SSADef.I_LOADim_p:
				if (i.type == SSADef.I_LOADnp)
					locals.constant(body, i.reg0, 0);
				else if (i.type == SSADef.I_LOADim_l)
					locals.constant(body, i.reg0, i.lPar);
				else
					locals.constant(body, i.reg0, i.type == SSADef.I_LOADim_p && i.iPar1 != 0 ? i.iPar1 : i.iPar2);
				break;

			case SSADef.I_LOADaddr:
				get(i.reg1, -1);

				if (type != 0)
				{
					body.pointer(type);
					body.addPointer();
				}

				set(i.reg0, -1);
				break;

			case SSADef.I_LOADval:
				get(i.reg1, -1);

				if (type == 5 || type == 9)
				{
					body.memory(type == 5 ? 0x2A : 0x2B);
					set(i.reg0, type);
				}
				else
				{
					load(type);
					set(i.reg0, raw);
				}
				break;

			case SSADef.I_ASSIGN:
				get(i.reg0, -1);

				if (type == 5 || type == 9)
				{
					get(i.reg1, type);
					body.memory(type == 5 ? 0x38 : 0x39);
				}
				else
				{
					get(i.reg1, raw);
					store(type);
				}
				break;

			case SSADef.I_COPY:
				get(i.reg1, type == -2 ? 8 : type);
				set(i.reg0, type == -2 ? 8 : type);
				break;

			case SSADef.I_CONV:
				convert(i);
				break;

			case SSADef.I_ADD:
			case SSADef.I_SUB:
			case SSADef.I_MUL:
			case SSADef.I_DIV:
			case SSADef.I_MOD:
			case SSADef.I_AND:
			case SSADef.I_OR:
			case SSADef.I_XOR:
			case SSADef.I_SHL:
			case SSADef.I_SHRA:
			case SSADef.I_SHRL:
				binary(i);
				break;

			case SSADef.I_NEG:
			case SSADef.I_NOT:
			case SSADef.I_BINV:
				if (type == 5 || type == 9)
				{
					get(i.reg1, type);
					body.write(type == 5 ? 0x8C : 0x9A);
					set(i.reg0, type);
					break;
				}

				int mask = i.type == SSADef.I_NOT ? -1 : i.type == SSADef.I_BINV ? 1 : 0;

				if (type == 8)
					body.constant(mask);
				else
					body.integer(mask);

				get(i.reg1, raw);
				body.write((type == 8 ? 0x7D : 0x6B) + (i.type == SSADef.I_NEG ? 0 : 8));
				set(i.reg0, raw);
				break;

			case SSADef.I_INCmem:
			case SSADef.I_DECmem:
				get(i.reg0, -1);
				get(i.reg0, -1);
				load(type);

				if (type == 8)
					body.constant(1);
				else
					body.integer(1);

				body.write((type == 8 ? 0x7C : 0x6A) + (i.type == SSADef.I_INCmem ? 0 : 1));
				store(type);
				break;

			case SSADef.I_CMP:
				compare(i);
				break;

			case SSADef.I_JUMP:
				if (flow != null)
				{
					flow.jump(body, i);
					break;
				}

				// Each remaining forward label already has an enclosing block.
				if (i.jDest.iPar3 > label)
				{
					body.instruction(type == SSADef.CC_AL ? 0x0C : 0x0D, i.jDest.iPar3 - label - 1);
					break;
				}

				body.integer(i.jDest.iPar3);
				body.instruction(0x21, 0);
				body.instruction(type == SSADef.CC_AL ? 0x0C : 0x0D, depth);
				break;

			case SSADef.I_PUSH:
			case SSADef.I_PUSHim_i:
			case SSADef.I_PUSHim_l:
			case SSADef.I_PUSHnp:
				if (i.type == SSADef.I_PUSHim_l || wide && i.type == SSADef.I_PUSHnp)
					raw = 8;

				body.reserve(wide ? 8 : raw);

				if (i.type == SSADef.I_PUSH)
					get(i.reg0, raw);
				else if (raw == 8)
					body.constant(i.type == SSADef.I_PUSHnp ? 0 : i.lPar);
				else
					body.integer(i.type == SSADef.I_PUSHnp ? 0 : i.iPar2);

				store(raw);
				break;

			case SSADef.I_POP:
				body.instruction(0x23, 0);
				load(raw);

				// An interface cast installs the map before popping the object.
				if (!wide && type == -1 && i.reg0 >= SSADef.R_GPRS)
				{
					body.write(0xAD);
					get(i.reg0, 8);
					body.constant(-4294967296L);
					body.write(0x83);
					body.write(0x84);
					set(i.reg0, 8);
				}
				else
					set(i.reg0, raw);

				body.stack(wide ? 8 : raw);
				break;

			case SSADef.I_MOVEMAP:
				if (wide)
				{
					get(SSADef.R_PRIR, 8);
					mapRegister(i.reg0, false);
				}
				else
				{
					pair(i.reg0, SSADef.R_PRIR);
					set(i.reg0, 8);
				}

				break;

			case SSADef.I_CALL:
			case SSADef.I_CALLind:
				indirectCall(i);
				set(SSADef.R_PRIR, 8);
				break;

			case SSADef.I_CALLim_p:
				if (module.imports.call(body, i.refMthd))
					break;

				if ((i.refMthd.name.equals("sqrt") || i.refMthd.name.equals("abs")) &&
						i.refMthd.owner == ctx.root.searchUnit(StringList.buildStringList("java.lang.NativeMath")))
				{
					body.instruction(0x23, 0);
					body.memory(0x2B);
					body.write(i.refMthd.name.equals("sqrt") ? 0x9F : 0x99);
					set(SSADef.R_PRIR, 9);
					body.stack(8);
					break;
				}

				if (i.refMthd.owner == ctx.rteDynamicRuntime && i.refMthd.name.equals("grow"))
				{
					body.instruction(0x23, 0);
					load(-1);
					body.instruction(0x40, 0);
					set(SSADef.R_PRIR, -1);
					body.stack(relocBytes);
					break;
				}

				if (i.refMthd.owner == ctx.rteDynamicRuntime && i.refMthd.name.equals("trap"))
				{
					body.write(0);
					break;
				}

				if ((i.refMthd.modifier & Modifier.M_STAT) == 0)
					sendContext();

				module.imports.direct(body, module.function(i.refMthd));

				// Synchronized methods release their monitor after loading the result.
				if (i.refMthd == ctx.rteDoSyncMd)
					body.write(0x1A);
				else
					set(SSADef.R_PRIR, 8);

				break;

			case SSADef.I_DEREF:
				get(i.reg1, -1);
				get(i.reg2, 4);

				if (wide)
					body.write(0xAC);

				if (i.iPar2 == 2 || i.iPar2 == 4 || i.iPar2 == 8)
				{
					body.pointer(i.iPar2 == 2 ? 1 : i.iPar2 == 4 ? 2 : 3);
					body.write(wide ? 0x86 : 0x74);
				}
				else if (i.iPar2 != 1)
				{
					body.pointer(i.iPar2);
					body.write(wide ? 0x7E : 0x6C);
				}

				body.addPointer();

				if (type != 0)
				{
					body.pointer(type);
					body.addPointer();
				}

				set(i.reg0, -1);
				break;

			case SSADef.I_BOUND:
				get(i.reg1, 4);
				get(i.reg0, -1);

				if (type >= 0)
				{
					body.instruction(0x28, 0);
					body.unsigned(type);
				}
				else
				{
					body.pointer(type);
					body.addPointer();
					load(4);
				}

				body.write(0x49);
				break;

			case SSADef.I_TFBUILD:
				WasmThrow.build(body, i);
				break;

			case SSADef.I_TFUPD1:
				break;

			case SSADef.I_TFUPD2:
				WasmThrow.update(body, i);
				break;

			case SSADef.I_TFRESET:
				WasmThrow.reset(body);
				break;

			case SSADef.I_EXCEPT:
				body.write(0);
				break;

			default:
				fatalError(method.owner.name + "." + method.name + ": unsupported WebAssembly instruction " + i.type);
		}
	}
}
