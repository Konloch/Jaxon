/*
 * Copyright (C) 2026 Konloch
 *
 * This file is part of the Jaxon project.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package sjc.backend;

/**
 * @author Konloch
 * @date 12/10/2026
 */
public interface ImageReferences
{
	//SJC addresses of pointer-sized image references requiring relocation by the loader.
	int[] getImageReferenceAddresses();

	//Addresses of data words interleaved with the method instructions.
	int[] getMethodDataAddresses();

	//Distance from a method object's original code bytes to its executable mapping.
	int getMethodExecutionBias();
}
