/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.frontend.sjava;

import sjc.compbase.*;

/**
 * @author Konloch
 * @date 12/20/2026
 */
class LibraryGrowth extends LibraryLastUse
{
	private static class Node
	{
		AccVar var;
		boolean live;
		Node next;
	}

	private static class Edge
	{
		Node from, to;
		AccVar field;
		Edge next;
	}

	private Node nodes;
	private Edge edges;
	private Node previous, result;
	private Expr store, allocation;

	// A growing graph needs no iteration frame if its next root keeps every
	// new allocation and the entire previous graph reachable.
	static boolean retains(StBlock body, Vrbl root, Context ctx)
	{
		LibraryGrowth graph = new LibraryGrowth();
		graph.previous = graph.add(root);
		graph.result = graph.previous;

		for (Stmt stmt = body.stmts; stmt != null; stmt = stmt.nextStmt)
		{
			graph.store = stmt instanceof StExpr ? ((StExpr) stmt).ex : null;
			graph.allocation = null;

			if (stmt instanceof StVrbl)
			{
				StVrbl declaration = (StVrbl) stmt;
				Vrbl var = declaration.varList;

				if (!LibraryConstructor.scalar(var.type))
				{
					if (!LibraryLifetime.local(declaration) || !LibraryLifetime.localObject(var, var.init, ctx))
						return false;

					graph.allocation = var.init;
					graph.add(var);
				}
			}
			else if (!(stmt instanceof StExpr) && !(stmt instanceof StIf))
				return false;

			graph.statement(stmt);

			if (graph.unknown)
				return false;
		}

		if (graph.nodes == graph.previous || graph.result == graph.previous)
			return false;

		graph.result.live = true;
		boolean changed;
		do
		{
			changed = false;
			for (Edge edge = graph.edges; edge != null; edge = edge.next)
			{
				if (edge.from.live && !edge.to.live)
				{
					edge.to.live = true;
					changed = true;
				}
			}
		}
		while (changed);

		for (Node node = graph.nodes; node != null; node = node.next)
			if (!node.live)
				return false;

		return true;
	}

	private Node add(AccVar var)
	{
		Node node = new Node();
		node.var = var;
		node.next = nodes;
		nodes = node;
		return node;
	}

	private Node find(Expr value)
	{
		if (!(value instanceof ExVar))
			return null;

		AccVar var = value.getDestVar();

		if (var == previous.var)
			return result;

		for (Node node = nodes; node != null; node = node.next)
			if (node.var == var)
				return node;

		return null;
	}

	private boolean link(ExBin assignment)
	{
		Expr target = assignment.referenceTarget();

		// An array may index the graph, but it never proves a live edge.
		if (target instanceof ExDeArray)
			return true;

		if (assignment != store)
			return false;

		Node source = find(assignment.ri);

		if (LibraryLifetime.reference(target, previous.var))
		{
			if (source == null)
				return false;

			result = source;
			return true;
		}

		if (!(target instanceof ExDeRef))
			return false;

		Node owner = find(((ExDeRef) target).le);
		AccVar field = target.getDestVar();

		if (owner == null || owner == previous || field == null || field.location != AccVar.L_INSTREL)
			return false;

		for (Edge edge = edges; edge != null; edge = edge.next)
			if (edge.from == owner && edge.field == field)
				return false;

		if (source != null)
		{
			Edge edge = new Edge();
			edge.from = owner;
			edge.to = source;
			edge.field = field;
			edge.next = edges;
			edges = edge;
		}

		return true;
	}

	@Override
	protected void statement(Stmt stmt)
	{
		if (stmt instanceof StLoop || stmt instanceof StEndLoop || stmt instanceof StReturn)
			unknown = true;
		else
			super.statement(stmt);
	}

	@Override
	protected void expression(Expr value)
	{
		if (value == null || unknown)
			return;

		if (value instanceof ExCall || value instanceof ExNew && value != allocation || value.borrowOffset != 0)
		{
			unknown = true;
			return;
		}

		// A reference read from another graph can pin a different value on
		// every iteration. Only follow the receiver and index of a store.
		if (!LibraryConstructor.scalar(value))
		{
			AccVar var = value.getDestVar();

			if (value instanceof ExDeArray || value instanceof ExDeRef || value instanceof ExVar && var != null &&
					(var.location == AccVar.L_CLSSREL || var.location == AccVar.L_INSTREL))
			{
				unknown = true;
				return;
			}
		}

		if (value instanceof ExBin && ((ExBin) value).op >>> 16 == Ops.S_ASN)
		{
			ExBin assignment = (ExBin) value;

			if (!LibraryConstructor.scalar(assignment.le))
			{
				if (!link(assignment))
				{
					unknown = true;
					return;
				}

				Expr target = assignment.referenceTarget();

				if (target instanceof ExDeArray)
				{
					ExDeArray access = (ExDeArray) target;
					expression(access.le);
					expression(access.ind);
				}

				expression(assignment.ri);
				return;
			}
		}

		super.expression(value);
	}
}
