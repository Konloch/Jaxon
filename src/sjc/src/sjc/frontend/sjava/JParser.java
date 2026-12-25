/* Copyright (C) 2005, 2006, 2007, 2008, 2009, 2010, 2011, 2012, 2014 Stefan Frenz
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

package sjc.frontend.sjava;

import sjc.backend.riscv.RISCV;
import sjc.compbase.*;
import sjc.frontend.ExVal;
import sjc.frontend.SScanner;
import sjc.output.SharedLibrary;

import sjc.frontend.ScannerTokens;

/**
 * JParser: parser for the SJava-language
 *
 * @author S. Frenz
 * @version 140507 added support for RefToFlash annotation
 * version 140124 added support for Flash annotation at local variables
 * version 121031 fixed inner unit order
 * version 121020 fixed enhanced for loop for full qualified types
 * version 120413 added support for annotations at variable declarations inside method blocks
 * version 120227 cleaned up "package sjc." typo
 * version 110705 added support for additional semicolon after class declaration and alternative array dimension declaration for methods, inserted valid error message for local classes inside methods, made all top-level units static
 * version 110626 added support for multiple static init blocks per class
 * version 110624 doing package check even ignored units, too
 * version 101222 added SJC.GenDesc
 * version 101125 added NativeCallback
 * version 101027 adopted changed assign+op encoding
 * version 101021 added support for assert statement and SJC.CheckAssert annotation
 * version 100924 allowed dispensable semicolons between unit-fields
 * version 100923 allowed package private for inner units
 * version 100902 fixed modifier checks for inner interfaces
 * version 100512 adopted changed Modifier/Marks
 * version 100510 adopted changed ExClssMthdName
 * version 100504 adopted changed StBreakable structure, adopted changed ExClssMthdName
 * version 100419 added support for annotated parameters in method declarations
 * version 100411 added support for enhanced for loop syntax of jdk1.5
 * version 100402 replaced IGNORECLASS semantic by SJC.IgnoreUnit annotation
 * version 100401 added support for annotations
 * version 091209 adopted movement of SScanner to frontend package
 * version 091208 added support for array initialization in dynamic context and new with array initialization
 * version 091123 added support for trailing comma in array initialization, optimized arrayInit
 * version 091116 added support for empty array initialization
 * version 091109 removed optimization of outer-block list to support abbreviated block detection, added empty statement for potential switch-destinations
 * version 091103 fixed source hinting for expressions and expression lists
 * version 091102 added support for srcStart and srcLength filling in token
 * version 091021 adopted changed modifier declarations
 * version 091018 optimized implementation of stmt(.)
 * version 091013 giving each variable its own TypeRef
 * version 090918 added support for default modifier "package private"
 * version 090916 fixed valid modifiers for interface fields and methods
 * version 090718 added support for MF_WRITTEN flag for global variables and filled parameters, added support for final modifier for locals and params
 * version 090616 adopted changed ExVar and ExCall
 * version 090506 always inserting return-missing object, check for coding is done in StRetMissing
 * version 090430 added support for inserted "return missing" exceptions
 * version 090306 added naming for static init methods
 * version 090221 fixed default access level modifier for classes and interfaces
 * version 090219 optimized modifier checks
 * version 090218 added support for "synchronized" method and block modifier, changed modifier checks from opt-out to opt-in
 * version 090207 added copyright notice
 * version 080622 added support for static class initialization
 * version 080619 added throwUsed-setting for throw-statement
 * version 080614 allowed constant objects for interfaces
 * version 080603 added support for try-catch-finally statement and throws-declaration
 * version 080506 fixed setting of curMthd for var-init
 * version 080118 better comments, ignoring annotations
 * version 080106 added support for anonymous inner classes
 * version 071222 added support for inner units
 * version 071004 fixed interface field modifier check
 * version 071001 added support for "native" method modifier
 * version 070918 added support for multidimensional initialized arrays
 * version 070917 added support for optimized zero-initialization of local variables
 * version 070913 changed handling of declaration of local variables
 * version 070910 fixed ?:-assoviativeness
 * version 070909 added support for labels
 * version 070829 detection of unsupported array declaration in interfaces
 * version 070808 added support for float and double
 * version 070731 changed QualID[] to QualIDList, adopted renaming of id to name
 * version 070727 adopted change of Mthd.id from PureID to String
 * version 070628 adopted changes for "Expr extends TypeRef", inserted abort if invalid ExEnc-expression
 * version 070519 moved setting of variable owner hereto
 * version 070114 reduced access level where possible, default modifier protected for clss-/intfFields
 * version 070113 fixed instanceof for arrays
 * version 070106 replaced array detection
 * version 061228 added method statement statistic
 * version 061202 minimal changes
 * version 061129 optimized assign/check-sequences
 * version 061128 added support for expression list in for loop
 * version 061126 added support for ?:-operator
 * version 061027 moved addUnit to Context
 * version 060623 added progress bar
 * version 060607 initial version
 */

public class JParser extends ScannerTokens
{
	private final static String UNREACHABLE_LABEL = "unreachable label";
	private final static String MISSING_BC_AFTER_ARRAY_INIT = "missing \"}\" after array initialization";
	private final static String MISSING_SEM_AFTER_VRBL = "missing \";\" after variable-declaration";
	
	private SScanner s;
	private final SScanner probe = new SScanner();
	private int curFID, mthdStmtCnt, loopLevel;
	private Context ctx;
	private int progressCounter;
	private boolean insertUnit;
	private Clss curClass; //required for anonymous inner classes
	private Mthd curMthd; //required for anonymous inner classes
	private Clss constructorCallClass;
	
	private int mod_modifier; //Java modifiers delivered by getModifier
	private int mod_marker; //SJC special modifiers delivered by getModifier
	private FilledAnno mod_anno; //SJC special annotation modifier delivered by getModifier
	private String mod_import, mod_symbol;
	private String mod_embed;
	private boolean mod_compileTime;
	
	protected boolean tokenize(SScanner is, int fileID, Context ic)
	{
		boolean success;
		
		s = is;
		curFID = fileID;
		ctx = ic;
		curClass = null;
		curMthd = null;
		progressCounter = 0;

		success = doTokenize();
		if (progressCounter > 7)
			ctx.out.println();
		return success;
	}
	
	private boolean doTokenize()
	{
		int mod, mark, syl, syc, syp;
		Unit c = null;
		QualID pack = null;
		QualIDList impt = null, lastImpt = null;
		Pack destPack;
		
		while (s.nxtSym.type > 0)
		{ //>0: no error, valid input -> compile a complete CompileUnit
			syl = s.nxtSym.syline;
			syc = s.nxtSym.sycol;
			syp = s.nxtSym.sypos;

			// Top-level types in the same source share the package and imports.
			if (accept(S_OKE, O_PACK))
			{
				impt = null;

				if ((pack = qualIdent(QualID.Q_PACKAGE)) == null)
					return false;
				if (!accept(S_DEL, D_SEM))
				{
					parserError("missing \";\" after package");
					return false;
				}
			}
			else if (pack == null)
			{
				pack = new QualID(null, QualID.Q_PACKAGE, curFID, syl, syc); //no explicit package, create dummy-root-package
				pack.srcStart = syp;
				pack.srcLength = s.endOfLastSymbol - syp;
				syl = s.nxtSym.syline;
				syc = s.nxtSym.sycol;
				syp = s.nxtSym.sypos;
			}

			while (accept(S_OKE, O_IMPT))
			{
				if (impt == null)
					lastImpt = impt = new QualIDList();
				else
				{
					lastImpt.nextQualID = new QualIDList();
					lastImpt = lastImpt.nextQualID;
				}
				if ((lastImpt.qid = qualIdent(QualID.Q_IMPORTPACK)) == null)
					return false;
				if (!accept(S_DEL, D_SEM))
				{
					parserError("missing \";\" after import");
					return false;
				}
			}
			//modifiers
			if (!getModifier(true, true))
				return false;
			mod = mod_modifier;
			insertUnit = true; //default: insert unit
			if ((mod_marker & Marks.K_IGNU) != 0)
			{
				insertUnit = false;
				mark = 0;
			}
			else
				mark = mod_marker;
			if (mod_anno != null)
			{
				parserError("invalid SJC-annotation for unit");
				return false;
			}

			Mthd initializers = ctx.staticInitMthds;

			//class, enum, interface or annotation
			if (accept(S_OKE, O_CLSS))
			{
				if ((mod & ~(M_PUB | M_ABSTR | M_FIN)) != 0)
				{
					parserError("invalid modifier for class");
					return false;
				}

				mod |= Modifier.M_STAT; //all top-level classes are static
				if ((mod & M_PUB) == 0)
					mod |= Modifier.M_PACP; //default: package private

				if ((c = clssDecl(pack, impt, mod, mark, syl, syc)) == null)
					return false;
			}
			else if (accept(S_OKE, O_ENUM))
			{
				if ((mod & ~M_PUB) != 0)
				{
					parserError("invalid modifier for enum");
					return false;
				}

				if ((mod & M_PUB) == 0)
					mod |= Modifier.M_PACP;

				if ((c = enumDecl(pack, impt, mod, mark, syl, syc)) == null)
					return false;
			}
			else if (accept(S_OKE, O_INTF))
			{
				if ((mod & ~(M_PUB | M_ABSTR)) != 0)
				{
					parserError("invalid modifier for interface");
					return false;
				}

				if ((mod & M_PUB) == 0)
					mod |= Modifier.M_PACP; //default: package private

				if ((c = intfDecl(pack, impt, mod, mark, syl, syc)) == null)
					return false;
			}
			else if (accept(S_OKE, O_ANDC))
			{
				if ((mod & ~(M_PUB | M_ABSTR)) != 0)
				{
					parserError("invalid modifier for annotation");
					return false;
				}

				if ((mod & M_PUB) == 0)
					mod |= Modifier.M_PACP;

				if ((c = annoDecl(pack, impt, mod, syl, syc)) == null)
					return false;
			}
			else
			{
				parserError("class, enum, interface or annotation expected");
				return false;
			}
			//remove remaining semicolons
			while (accept(S_DEL, D_SEM)) /*remove it*/
				;
			//handle srcStart and srcLength
			c.srcStart = syp;
			c.srcLength = s.endOfLastSymbol - syp;
			//enter unit in package, this reduces needed passes
			if (pack.name == null)
				destPack = ctx.root;
			else
				destPack = ctx.root.searchSubPackage(pack.name, true);
			if (destPack == null)
			{
				ctx.printPos(curFID, syl, syc);
				ctx.out.print(": name-conflict for package ");
				pack.printFullQID(ctx.out);
				ctx.out.print(" in unit ");
				ctx.out.println(c.name);
				return false;
			}
			pack.packDest = destPack;
			if (insertUnit)
			{ //unit has not to be ignored, enter in list
				if (!destPack.addUnit(c))
				{
					ctx.printPos(curFID, syl, syc);
					ctx.out.print(": name-conflict for unit ");
					ctx.out.print(c.name);
					ctx.out.print(" in package ");
					pack.printFullQID(ctx.out);
					ctx.out.println();
					return false;
				}
				ctx.addUnit(c);
			}
			else
				ctx.staticInitMthds = initializers;

			//compile-Unit done
			if ((++progressCounter & 7) == 0)
			{
				if (progressCounter == 8)
					ctx.out.print("   progress: .");
				else
					ctx.out.print('.');
			}
		}

		return s.nxtSym.type == S_EOF;
	}
	
	//---###--- eaters ---###---
	
	private String compilerAnnotation(StringList name)
	{
		if (name.str.equals("SJC"))
		{
			if (name.next == null)
				return "";

			return name.next.str;
		}

		if (name.next != null)
			return null;

		String value = name.str;
		if (value.equals("Import") || value.equals("Export") || value.equals("Interrupt") || value.equals("NativeCallback") ||
				value.equals("Inline") || value.equals("NoInline") || value.equals("NoOptimization") || value.equals("Flash") ||
				value.equals("RefToFlash") || value.equals("Head") || value.equals("Ref") || value.equals("InlineArrayVar") || value.equals("InlineArrayCount"))
			return value;

		return null;
	}

	private boolean getModifier(boolean allowAllModifiers, boolean allowFinalModifier)
	{
		int i;
		
		mod_marker = mod_modifier = 0;
		mod_anno = null;
		mod_import = null;
		mod_symbol = null;
		mod_embed = null;
		mod_compileTime = false;

		//get modifier
		while (has(S_MOD))
		{
			if (accept(S_MOD, M_ANNO))
			{ //annotation modifier
				QualID type = qualIdent(QualID.Q_UNIT);

				if (type == null)
					return false;

				if (!allowAllModifiers && type.name.str.equals("java") && type.name.next != null && type.name.next.str.equals("lang")
						&& type.name.next.next != null && type.name.next.next.str.equals("Override") && type.name.next.next.next == null)
				{
					parserError("@Override requires a method");
					return false;
				}

				String aName = compilerAnnotation(type.name);

				if (aName != null && type.name.next != null && type.name.next.next != null)
				{
					parserError("invalid SJC-annotation");
					return false;
				}

				if (type.name.next == null && (type.name.str.equals("CompileTime") || type.name.str.equals("Embed")))
				{
					if (curClass == null || !allowAllModifiers || mod_compileTime || mod_embed != null)
					{
						parserError("expected one @CompileTime or @Embed on a static field");
						return false;
					}

					if (type.name.str.equals("Embed"))
					{
						if (!accept(S_ENC, E_RO) || !has(S_SCT))
						{
							parserError("expected @Embed(\"path\")");
							return false;
						}

						mod_embed = s.nxtSym.strBuf;
						accept();

						if (mod_embed.length() == 0 || !accept(S_ENC, E_RC))
						{
							parserError("expected a single nonempty path in @Embed");
							return false;
						}
					}
					else
					{
						if (has(S_ENC, E_RO))
						{
							parserError("@CompileTime takes no arguments");
							return false;
						}

						mod_compileTime = true;
					}
				}
				else if (type.name.str.equals("Callback") && type.name.next == null &&
						(ctx.imgOut instanceof SharedLibrary || ctx.arch instanceof RISCV))
				{
					if ((mod_marker & Marks.K_CALLBACK) != 0 || has(S_ENC, E_RO))
					{
						parserError("expected a single @Callback without arguments");
						return false;
					}

					mod_marker |= Marks.K_CALLBACK;
				}
				else if (aName != null && aName.equals("Export") &&
						(ctx.imgOut instanceof SharedLibrary || ctx.imgOut instanceof sjc.backend.wasm.WasmModule))
				{
					if (curClass == null || !allowAllModifiers)
					{
						parserError("@Export requires a class method");
						return false;
					}

					if ((mod_marker & Marks.K_EXPORT) != 0 || has(S_ENC, E_RO))
					{
						parserError("expected a single @Export without arguments");
						return false;
					}

					mod_marker |= Marks.K_EXPORT;
				}
				else if (type.name.str.equals("Link") && type.name.next == null)
				{
					if (curClass == null || !allowAllModifiers || mod_import != null ||
							!(ctx.imgOut instanceof sjc.output.ARMObject) && !(ctx.imgOut instanceof sjc.output.ARM64Object) &&
							!(ctx.imgOut instanceof sjc.output.MIPSObject) && !(ctx.imgOut instanceof sjc.output.PPCObject) &&
							!(ctx.imgOut instanceof sjc.output.XboxImage) && !(ctx.imgOut instanceof sjc.output.AMD64Object))
					{
						parserError("@Link requires a console object target and a static native method");
						return false;
					}

					mod_import = "";
					if (accept(S_ENC, E_RO))
					{
						if (has(S_SCT))
						{
							mod_symbol = s.nxtSym.strBuf;
							accept();
						}

						if (mod_symbol == null || mod_symbol.length() == 0 || mod_symbol.indexOf((char) 0) >= 0 || !accept(S_ENC, E_RC))
						{
							parserError("Expected a symbol name in @Link");
							return false;
						}
					}
				}
				else if (aName != null && aName.equals("Import"))
				{
					if (curClass == null || !allowAllModifiers || mod_import != null || !accept(S_ENC, E_RO) || !has(S_SCT))
					{
						parserError("expected @Import(\"module\") or @Import(\"module\", \"symbol\") on a static native method");
						return false;
					}

					mod_import = s.nxtSym.strBuf;
					accept();

					if (accept(S_DEL, D_COM))
					{
						if (!has(S_SCT) || s.nxtSym.strBuf.length() == 0 || s.nxtSym.strBuf.indexOf((char) 0) >= 0)
						{
							parserError("expected a nonempty symbol name in @Import");
							return false;
						}

						mod_symbol = s.nxtSym.strBuf;
						accept();
					}

					if (mod_import.length() == 0 || mod_import.indexOf((char) 0) >= 0)
					{
						parserError("expected a nonempty module name in @Import");
						return false;
					}

					if (!accept(S_ENC, E_RC))
					{
						parserError("expected closing parenthesis after @Import arguments");
						return false;
					}
				}
				else if (aName != null && !aName.equals("Export"))
				{
					boolean annoDone = false;
					if (!has(S_ENC, E_RO))
					{ //trivial annotation to switch a flag
						annoDone = true; //all if-statements result in annoDone=true (except else-case, where it is reset)
						if (aName.equals("Interrupt"))
							mod_marker |= Marks.K_INTR;
						else if (aName.equals("Debug"))
							mod_marker |= Marks.K_DEBG;
						else if (aName.equals("Inline"))
							mod_marker |= Marks.K_FINL;
						else if (aName.equals("NoInline"))
							mod_marker |= Marks.K_NINL;
						else if (aName.equals("Startup"))
							mod_marker |= Marks.K_STARTUP | Marks.K_FOCD | Marks.K_NINL;
						else if (aName.equals("Profile"))
							mod_marker |= Marks.K_PROF;
						else if (aName.equals("NoProfile"))
							mod_marker |= Marks.K_NPRF;
						else if (aName.equals("StackExtreme"))
							mod_marker |= Marks.K_SEPC;
						else if (aName.equals("NoStackExtreme"))
							mod_marker |= Marks.K_NSPC;
						else if (aName.equals("PrintCode"))
							mod_marker |= Marks.K_PRCD;
						else if (aName.equals("NoOptimization"))
							mod_marker |= Marks.K_NOPT;
						else if (aName.equals("GenCode"))
							mod_marker |= Marks.K_FCDG;
						else if (aName.equals("SourceLines"))
							mod_marker |= Marks.K_SLHI;
						else if (aName.equals("ExplicitConversion"))
							mod_marker |= Marks.K_EXPC;
						else if (aName.equals("IgnoreUnit"))
							mod_marker |= Marks.K_IGNU;
						else if (aName.equals("GenDesc"))
							mod_marker |= Marks.K_FOCD;
						else if (aName.equals("CheckAssert"))
							mod_marker |= Marks.K_ASRT;
						else if (aName.equals("NativeCallback"))
							mod_marker |= Marks.K_NTCB;
						else if (aName.equals("Flash"))
							mod_modifier |= Modifier.MM_FLASH; //this one is not transitive
						else if (aName.equals("RefToFlash"))
							mod_modifier |= Modifier.MM_REFTOFLASH; //this one is not transitive
						else
							annoDone = false; //unknown flag, create full-blown annotation
					}
					if (!annoDone)
					{ //unknown or non-trivial SJC-annotation
						mod_anno = new FilledAnno(mod_anno, aName, curFID, s.nxtSym.syline, s.nxtSym.sycol);
						StringList lastID = null;
						FilledParam lastPar = null;
						if (accept(S_ENC, E_RO))
						{
							do
							{ //collect multiple parameters
								String key;
								if ((key = ident()) == null)
								{
									parserError("expected identifier for annotation parameter");
									return false;
								}
								StringList nextID = new StringList(key);
								if (!accept(S_ASN, RES))
								{
									parserError("expected \"=\" in annotation parameter");
									return false;
								}
								int syl = s.nxtSym.syline;
								int syc = s.nxtSym.sycol;
								Expr e;
								if ((e = expr()) == null)
									return false;
								FilledParam nextPar = new FilledParam(e, curFID, syl, syc);
								if (lastID == null)
								{
									mod_anno.keys = nextID;
									mod_anno.values = nextPar;
								}
								else
								{
									lastID.next = nextID;
									lastPar.nextParam = nextPar;
								}
								lastID = nextID;
								lastPar = nextPar;
							} while (accept(S_DEL, D_COM));
							if (!accept(S_ENC, E_RC))
							{
								parserError("expected \")\" after annotation parameters");
								return false;
							}
						}
					}
				}
				else if (accept(S_ENC, E_RO) && !skipAnnotation(allowAllModifiers ? type.name : null))
					return false;
			}
			else
			{ //normal modifier
				if (allowAllModifiers || (allowFinalModifier && s.nxtSym.par == M_FIN))
				{
					if ((mod_modifier & s.nxtSym.par) != 0)
					{
						parserError("modifier already given");
						return false;
					}
					mod_modifier |= s.nxtSym.par;
					accept();
				}
				else
				{
					parserError("invalid modifier in this context");
					return false;
				}
			}
		}
		if ((mod_marker & Marks.K_CALLBACK) != 0 && !has(S_OKE, O_INTF))
		{
			parserError("@Callback requires an interface");
			return false;
		}

		//check modifier: only one of public/protected/private
		i = 0;
		if ((mod_modifier & M_PUB) != 0)
			i++;
		if ((mod_modifier & M_PROT) != 0)
			i++;
		if ((mod_modifier & M_PRIV) != 0)
			i++;
		if (i > 1)
		{
			parserError("more than one modifier public/protected/private");
			return false;
		}
		return true;
	}
	
	private boolean skipAnnotation(StringList name)
	{
		if (name != null && name.str.equals("java") && name.next != null && name.next.str.equals("lang"))
			name = name.next.next;

		boolean suppress = name != null && name.next == null && name.str.equals("SuppressWarnings");

		int depth = 1;
		while (depth > 0)
		{
			if (s.nxtSym.type <= 0)
			{
				parserError("missing \")\" after annotation parameters");
				return false;
			}

			if (suppress && depth == 1 && has(S_SCT) && s.nxtSym.strBuf.equals("unchecked"))
				mod_marker |= Marks.K_NUCH;

			if (accept(S_ENC, E_RO))
				depth++;
			else if (accept(S_ENC, E_RC))
				depth--;
			else
				accept();
		}

		return true;
	}

	private String ident()
	{ //doesn't print errors
		String id;
		
		if (!has(S_ID))
			return null;
		id = s.nxtSym.strBuf;
		accept();
		return id;
	}
	
	private QualID qualIdent(int type)
	{
		StringList list, last;
		boolean wildcard = false;
		int syl, syc;
		
		if (!has(S_ID))
		{
			parserError("package-identifier expected");
			return null;
		}
		syl = s.nxtSym.syline;
		syc = s.nxtSym.sycol;
		last = list = new StringList(null, s.nxtSym.strBuf);
		accept();
		while (accept(S_DEL, D_DOT))
		{
			if (has(S_ID))
			{
				last = new StringList(last, s.nxtSym.strBuf);
				accept();
			}
			else if (has(S_ARI, A_MUL))
			{
				if (type != QualID.Q_IMPORTPACK)
				{
					parserError("no wildcard allowed here");
					return null;
				}
				accept();
				wildcard = true;
				break;
			}
			else
			{
				parserError("subpackage-identifier expected");
				return null;
			}
		}
		if (type == QualID.Q_IMPORTPACK && !wildcard)
			type = QualID.Q_IMPORTUNIT;
		return new QualID(list, type, curFID, syl, syc);
	}
	
	private QualID parentType()
	{
		if (!has(S_ID))
		{
			parserError("expected parent type");
			return null;
		}

		TypeRef parent = typeRef(false, false);

		if (parent == null)
			return null;

		if (parent.args != null || parent.enclosing != null)
		{
			if (parent.args != null && !checkConcreteArguments(parent.args))
				return null;

			parent.qid.parentType = parent;
		}

		return parent.qid;
	}

	private QualIDList qualIDList(boolean parents)
	{
		QualIDList list = null, last = null;
		
		do
		{
			if (list == null)
				last = list = new QualIDList();
			else
			{
				last.nextQualID = new QualIDList();
				last = last.nextQualID;
			}

			last.qid = parents ? parentType() : qualIdent(QualID.Q_UNIT);

			if (last.qid == null)
				return null;
		} while (accept(S_DEL, D_COM));

		return list;
	}
	
	private int getArrDim()
	{
		int d = 0;
		
		while (accept(S_ENC, E_SOC))
			d++;
		return d;
	}
	
	private TypeRef typeRef(boolean voidOK, boolean checkArray)
	{
		return typeRef(voidOK, checkArray, false, 0);
	}

	private TypeRef typeRef(boolean voidOK, boolean checkArray, boolean creation, int depth)
	{
		TypeRef t = null;
		
		if (accept(S_OKE, O_VOID))
		{
			if (voidOK)
				(t = new TypeRef(curFID, s.nxtSym.syline, s.nxtSym.sycol)).baseType = TypeRef.T_VOID;
			else
			{
				parserError("void not allowed here");
				return null;
			}
		}
		else if (has(S_TYP))
		{
			(t = new TypeRef(curFID, s.nxtSym.syline, s.nxtSym.sycol)).baseType = s.nxtSym.par;
			accept();
		}
		else
		{
			(t = new TypeRef(curFID, s.nxtSym.syline, s.nxtSym.sycol)).baseType = TypeRef.T_QID;
			if ((t.qid = qualIdent(QualID.Q_UNIT)) == null)
			{
				parserError("missing type");
				return null;
			}

			while (true)
			{
				if (accept(S_CMP, C_LW))
				{
					if (creation && accept(S_CMP, C_GT))
						t.args = new TypeRef[0];
					else if ((t.args = typeArguments(depth, 0)) == null)
						return null;
				}

				if (!accept(S_DEL, D_DOT))
					break;

				if (!has(S_ID) || t.args != null && t.args.length == 0 || ++depth >= 255)
				{
					parserError("invalid member type");
					return null;
				}

				StringList name = new StringList(t.qid.name.str), last = name;
				for (StringList part = t.qid.name.next; part != null; part = part.next)
					last = new StringList(last, part.str);

				TypeRef member = new TypeRef(curFID, s.nxtSym.syline, s.nxtSym.sycol);
				new StringList(last, ident());
				member.baseType = TypeRef.T_QID;
				member.qid = new QualID(name, QualID.Q_UNIT, curFID, member.line, member.col);
				member.enclosing = t;
				t = member;
			}
		}

		if (checkArray)
			t.arrDim = getArrDim();

		return t;
	}

	private TypeParameter[] typeParameters(int index)
	{
		if (index >= 255)
		{
			parserError("too many type parameters");
			return null;
		}

		if (!has(S_ID) || SJava.isSpecialName(s.nxtSym.strBuf))
		{
			parserError("expected a type parameter name");
			return null;
		}

		int syl = s.nxtSym.syline, syc = s.nxtSym.sycol;
		String name = ident();
		TypeRef bound = null;
		TypeRef[] additional = null;

		if (accept(S_OKE, O_EXTS))
		{
			if (!has(S_ID))
			{
				parserError("expected a class, interface or type variable after \"extends\"");
				return null;
			}

			if ((bound = typeRef(false, true)) == null)
				return null;

			if (bound.arrDim != 0)
			{
				parserError("expected a non-array upper bound");
				return null;
			}

			if (accept(S_ARI, A_AND) && (additional = additionalBounds(0)) == null)
				return null;
		}

		TypeParameter[] params;

		if (accept(S_DEL, D_COM))
		{
			if ((params = typeParameters(index + 1)) == null)
				return null;
		}
		else
		{
			if (!closeTypeList())
				return null;

			params = new TypeParameter[index + 1];
		}

		params[index] = new TypeParameter(name, bound, curFID, syl, syc);
		params[index].additional = additional;
		return params;
	}

	private TypeRef[] additionalBounds(int index)
	{
		if (index >= 254)
		{
			parserError("too many type parameter bounds");
			return null;
		}

		if (!has(S_ID))
		{
			parserError("expected an interface bound after &");
			return null;
		}

		TypeRef bound = typeRef(false, true);
		if (bound == null)
			return null;

		TypeRef[] bounds;

		if (accept(S_ARI, A_AND))
		{
			if ((bounds = additionalBounds(index + 1)) == null)
				return null;
		}
		else
			bounds = new TypeRef[index + 1];

		bounds[index] = bound;
		return bounds;
	}

	private TypeRef[] typeArguments(int depth, int index)
	{
		if (depth >= 255)
		{
			parserError("type argument list too long or deeply nested");
			return null;
		}

		int syl = s.nxtSym.syline, syc = s.nxtSym.sycol, wildcard = 0;

		if (has(S_ASK))
		{
			accept();

			if (accept(S_OKE, O_EXTS))
				wildcard = TypeRef.EXTENDS;
			else if (has(S_ID) && s.nxtSym.strBuf.equals(SJava.KEY_SUPER))
			{
				accept();
				wildcard = TypeRef.SUPER;
			}
			else
				wildcard = TypeRef.WILDCARD;
		}

		TypeRef arg;

		if (wildcard == TypeRef.WILDCARD)
		{
			arg = new TypeRef(curFID, syl, syc);
			arg.baseType = TypeRef.T_QID;
		}
		else
		{
			if (has(S_OKE, O_VOID))
			{
				parserError("void cannot be a type argument");
				return null;
			}

			if (!has(S_ID) && !has(S_TYP))
			{
				parserError("expected a reference type argument");
				return null;
			}

			if ((arg = typeRef(false, true, false, depth + 1)) == null)
				return null;
		}

		arg.wildcard = wildcard;
		TypeRef[] args;

		if (accept(S_DEL, D_COM))
		{
			if ((args = typeArguments(depth + 1, index + 1)) == null)
				return null;
		}
		else
		{
			if (!closeTypeList())
				return null;

			args = new TypeRef[index + 1];
		}

		args[index] = arg;
		return args;
	}

	private boolean checkConcreteArguments(TypeRef[] args)
	{
		for (int i = 0; i < args.length; i++)
		{
			TypeRef arg = args[i];

			if (arg.wildcard != 0 || arg.baseType != TypeRef.T_QID && arg.arrDim == 0)
			{
				arg.printPos(ctx, "expected a non-wildcard reference type argument, found ");
				arg.printType(ctx.out);
				ctx.out.println();
				return false;
			}
		}

		return true;
	}

	// Consume one '>' in type context only. Keep the suffix for the next production.
	private boolean closeTypeList()
	{
		if (accept(S_CMP, C_GT))
			return true;

		if (has(S_CMP, C_GE))
		{
			s.nxtSym.type = S_ASN;
			s.nxtSym.par = RES;
		}
		else if (has(S_BSH, B_SHRL) || has(S_ASNBSH, B_SHRL))
			s.nxtSym.par = B_SHRA;
		else if (has(S_BSH, B_SHRA) || has(S_ASNBSH, B_SHRA))
		{
			s.nxtSym.par = has(S_ASNBSH) ? C_GE : C_GT;
			s.nxtSym.type = S_CMP;
		}
		else
		{
			parserError("expected \">\" after type list");
			return false;
		}

		s.nxtSym.sycol++;
		s.endOfLastSymbol = ++s.nxtSym.sypos;
		return true;
	}
	
	private Clss clssDecl(QualID ip, QualIDList ii, int imod, int imark, int il, int ic)
	{
		Clss r;
		
		if (!has(S_ID))
		{
			parserError("missing identifier after \"class\"");
			return null;
		}
		(r = new Clss(ip, ii, imod, imark, curFID, il, ic)).name = s.nxtSym.strBuf;
		accept();

		if (accept(S_CMP, C_LW) && (r.typeParams = typeParameters(0)) == null)
			return null;

		if (accept(S_OKE, O_EXTS) && (r.extsID = parentType()) == null)
			return null;

		if (accept(S_OKE, O_IMPL) && (r.extsImplIDList = qualIDList(true)) == null)
			return null;

		if (!accept(S_ENC, E_BO))
		{
			parserError("missing \"{\" after class-identifier");
			return null;
		}
		if (!clssFields(r))
			return null;
		if (!accept(S_ENC, E_BC))
		{
			parserError("missing \"}\" after class-fields");
			return null;
		}
		return r;
	}
	
	private EnumClass enumDecl(QualID pack, QualIDList impt, int mod, int mark, int syl, int syc)
	{
		if (!has(S_ID))
		{
			parserError("missing identifier after enum");
			return null;
		}

		Unit base = ctx.defUnits.searchUnit("Enum");

		if (base == null)
		{
			base = new EnumClass.Base(ctx);

			if (!ctx.defUnits.addUnit(base))
			{
				parserError("name conflict for java.lang.Enum");
				return null;
			}

			ctx.addUnit(base);
		}
		else if (!(base instanceof EnumClass.Base))
		{
			parserError("java.lang.Enum is reserved for enum declarations");
			return null;
		}

		EnumClass unit = new EnumClass(pack, impt, mod, mark, curFID, syl, syc);
		unit.name = s.nxtSym.strBuf;
		accept();

		if (has(S_CMP, C_LW))
		{
			parserError("enums cannot declare type parameters");
			return null;
		}

		if (accept(S_OKE, O_IMPL) && (unit.extsImplIDList = qualIDList(true)) == null)
			return null;

		if (!accept(S_ENC, E_BO))
		{
			parserError("missing \"{\" after enum identifier");
			return null;
		}

		Clss oldCurClass = curClass;
		Mthd oldCurMthd = curMthd;
		curClass = unit;
		curMthd = unit.initStat;

		Vrbl first = null, last = null;
		while (has(S_ID))
		{
			EnumClass.Constant constant = unit.constant(s.nxtSym.strBuf, s.nxtSym.syline, s.nxtSym.sycol);
			constant.srcStart = s.nxtSym.sypos;
			accept();

			if (accept(S_ENC, E_RO))
			{
				if (!has(S_ENC, E_RC) && (constant.args = getCallParam()) == null)
					return null;

				if (!accept(S_ENC, E_RC))
				{
					parserError("missing \")\" after enum constructor arguments");
					return null;
				}
			}

			if (has(S_ENC, E_BO))
			{
				parserError("enum constant bodies are not supported");
				return null;
			}

			constant.srcLength = s.endOfLastSymbol - constant.srcStart;

			if (last == null)
				first = constant;
			else
				last.nextVrbl = constant;

			last = constant;

			if (!accept(S_DEL, D_COM))
				break;
		}

		curClass = oldCurClass;
		curMthd = oldCurMthd;

		if (accept(S_DEL, D_SEM) && !clssFields(unit))
			return null;

		if (!accept(S_ENC, E_BC))
		{
			parserError("expected comma, semicolon or closing brace after enum constant");
			return null;
		}

		if (last != null)
		{
			last.nextVrbl = unit.vars;
			unit.vars = first;
		}

		return unit;
	}

	private boolean clssFields(Clss c)
	{
		int mod, mark, syl, syc, type;
		FilledAnno anno;
		TypeRef trf;
		JMthd nm, lm = null;
		Vrbl nv, lv = null;
		Clss oldCurClass;
		Mthd oldCurMthd;
		StBlock sb;
		
		oldCurClass = curClass;
		curClass = c;
		CompileTime constants = null;

		while (!has(S_ENC, E_BC))
		{
			while (accept(S_DEL, D_SEM)) /* discard empty fields */
				;
			syl = s.nxtSym.syline;
			syc = s.nxtSym.sycol;
			if (!getModifier(true, true))
				return false;
			mod = mod_modifier;
			mark = mod_marker;
			anno = mod_anno;
			String importModule = mod_import, importSymbol = mod_symbol;
			String embed = mod_embed;
			boolean evaluate = mod_compileTime;

			if ((evaluate || embed != null) && ((mod & M_STAT) == 0 || has(S_ENC, E_BO) || has(S_OKE, O_CLSS) ||
					has(S_OKE, O_ENUM) || has(S_OKE, O_INTF) || has(S_OKE, O_ANDC) || lookAhead(S_ENC, E_RO)))
			{
				parserError("@CompileTime and @Embed require a static field");
				return false;
			}

			if (importModule != null && ((mod & (M_STAT | M_NAT)) != (M_STAT | M_NAT) || has(S_OKE, O_CLSS) ||
					has(S_OKE, O_ENUM) || has(S_OKE, O_INTF) || has(S_OKE, O_ANDC) || lookAhead(S_ENC, E_RO)))
			{
				parserError("@Import requires a static native method");
				return false;
			}

			if ((mark & Marks.K_EXPORT) != 0 && (has(S_ENC, E_BO) || has(S_OKE, O_CLSS) || has(S_OKE, O_ENUM) || has(S_OKE, O_INTF) || has(S_OKE, O_ANDC)))
			{
				parserError("@Export requires a method");
				return false;
			}

			if ((mod == M_STAT || mod == 0 && mark == 0 && anno == null) && accept(S_ENC, E_BO))
			{
				loopLevel = mthdStmtCnt = 0;
				oldCurMthd = curMthd;
				curMthd = mod == M_STAT ? c.initStat : c.initDyna;

				if ((sb = stmtBlock(null, null, false)) == null)
					return false;

				if (mod == M_STAT)
					c.addStaticInitializer(sb, mthdStmtCnt, ctx);
				else
					c.addInstanceInitializer(lv, sb);

				if (!accept(S_ENC, E_BC))
				{
					parserError("missing \"}\" after initializer block");
					return false;
				}

				curMthd = oldCurMthd;
			}
			else
			{
				if ((mod & (M_PUB | M_PROT | M_PRIV)) == 0)
					mod |= Modifier.M_PACP; //default: package private

				TypeParameter[] params = null;

				if (accept(S_CMP, C_LW) && (params = typeParameters(0)) == null)
					return false;

				if (params == null && (has(S_OKE, O_CLSS) || has(S_OKE, O_ENUM) || has(S_OKE, O_INTF) || has(S_OKE, O_ANDC)))
				{
					type = s.nxtSym.par;
					accept();
					if (!innerUnit(c, mod, mark, type, syl, syc))
						return false; //inner class or interface
				}
				else if (lookAhead(S_ENC, E_RO))
				{ //constructor
					if (c instanceof EnumClass && (mod & (M_PUB | M_PROT)) != 0)
					{
						parserError("enum constructors must be private");
						return false;
					}

					if ((mod & (M_PUB | M_PROT | Modifier.M_PACP | M_PRIV)) != mod)
					{
						parserError("missing return-type of method or invalid constructor");
						return false;
					}

					if (c instanceof EnumClass)
						mod = M_PRIV;

					if ((nm = methodDecl(mod, anno, null, params, false, syl, syc)) == null)
						return false;

					if (c instanceof EnumClass && nm.block.stmts instanceof StExpr)
					{
						Expr first = ((StExpr) nm.block.stmts).ex;

						if (first instanceof ExCall && ((ExCall) first).id.equals(SJava.KEY_SUPER))
						{
							first.printPos(ctx, "enum constructors cannot call super explicitly");
							ctx.out.println();
							return false;
						}
					}

					nm.marker = mark;
					if (lm != null)
						lm.nextMthd = nm; //not first methoddecl
					else
						c.mthds = nm; //store first methoddecl
					lm = nm;
				}
				else
				{ //vardecl or methoddecl
					if ((trf = typeRef(true, true)) == null)
						return false;

					if (lookAhead(S_ENC, E_RO))
					{ //methoddecl
						if (evaluate || embed != null)
						{
							parserError("@CompileTime and @Embed require a static field");
							return false;
						}

						if ((mod & (M_PUB | M_PROT | Modifier.M_PACP | M_PRIV | M_FIN | M_STAT | M_ABSTR | M_NAT | M_SYNC | Modifier.M_NDCODE)) != mod)
						{
							parserError("invalid modifier for method");
							return false;
						}
						if ((mod & (M_ABSTR | M_NAT)) == (M_ABSTR | M_NAT))
						{
							parserError("method can not be both abstract and native");
							return false;
						}

						if ((nm = methodDecl(mod, anno, trf, params, false, syl, syc)) == null)
							return false;

						nm.marker = mark;

						if (importModule != null)
						{
							if (importSymbol == null)
								importSymbol = nm.name;

							if (importModule.length() == 0)
								nm.linkSymbol = importSymbol;
							else if (ctx.imgOut instanceof sjc.backend.wasm.WasmModule)
								((sjc.backend.wasm.WasmModule) ctx.imgOut).imports.declare(nm, importModule, importSymbol);
							else
							{
								NativeImport binding = new NativeImport(nm, ctx);
								String error = binding.bind(importModule, importSymbol);

								if (error != null)
								{
									parserError(error);
									return false;
								}

								if (binding.address != null)
								{
									binding.address.owner = c;
									binding.address.nextVrbl = c.vars;
									c.vars = binding.address;

									if (lv == null)
										lv = binding.address;
								}
							}
						}

						if (lm != null)
							lm.nextMthd = nm; //not first methoddecl
						else
							c.mthds = nm; //store first methoddecl

						lm = nm.nextMthd == null ? nm : (JMthd) nm.nextMthd;
					}
					else
					{ //vardecl
						if (importModule != null)
						{
							parserError("@Import requires a static native method");
							return false;
						}

						if ((mark & Marks.K_EXPORT) != 0)
						{
							parserError("@Export requires a method");
							return false;
						}

						if (params != null)
						{
							parserError("fields cannot declare type parameters");
							return false;
						}

						if ((mod & (Modifier.M_PUB | Modifier.M_PROT | Modifier.M_PACP | Modifier.M_PRIV | Modifier.M_FIN | Modifier.M_STAT | Modifier.M_TRANS | Modifier.M_VOLAT | Modifier.MM_FLASH | Modifier.MM_REFTOFLASH)) != mod)
						{
							parserError("invalid modifier for variable");
							return false;
						}

						if ((mod & M_FIN) != 0 && (mod & M_VOLAT) != 0)
						{
							parserError("field cannot be both final and volatile");
							return false;
						}

						mod |= Modifier.MF_ISWRITTEN; //all global variables are treated as already written (special handling of final variables is done later)
						if ((nv = varDecl(c, mod, mod_anno, trf)) == null)
							return false;

						if (evaluate || embed != null)
						{
							if (constants == null)
								constants = new CompileTime(c, ctx);

							if (!constants.add(nv, embed))
								return false;
						}
						else if ((mod & M_STAT) != 0)
							Clss.initStaticObjects(c, nv, ctx);

						if (!accept(S_DEL, D_SEM))
						{
							parserError(MISSING_SEM_AFTER_VRBL);
							return false;
						}
						if (lv != null)
							lv.nextVrbl = nv; //not first vardecl
						else
							c.vars = nv; //store first vardecl
						lv = nv;
						while (lv.nextVrbl != null)
							lv = lv.nextVrbl; //search last vardecl
					}
				}
			}
		}
		curClass = oldCurClass;
		return constants == null || constants.evaluate();
	}
	
	private boolean innerUnit(JUnit outer, int mod, int mark, int declSym, int syl, int syc)
	{
		JUnit inner;
		
		switch (declSym)
		{
			case O_CLSS: //inner class
				if ((mod & (M_PUB | M_PROT | Modifier.M_PACP | M_PRIV | M_STAT | M_ABSTR | M_STAT | M_FIN)) != mod)
				{
					parserError("invalid modifier for inner class");
					return false;
				}
				if ((inner = clssDecl(outer.pack, outer.impt, mod, mark, syl, syc)) == null)
					return false;
				break;
			case O_ENUM:
				if ((mod & ~(M_PUB | M_PROT | Modifier.M_PACP | M_PRIV | M_STAT)) != 0)
				{
					parserError("invalid modifier for inner enum");
					return false;
				}

				if ((inner = enumDecl(outer.pack, outer.impt, mod, mark, syl, syc)) == null)
					return false;
				break;
			case O_INTF: //inner interface
				if ((mod & (M_PUB | M_PROT | Modifier.M_PACP | M_PRIV | M_ABSTR | M_STAT)) != mod)
				{
					parserError("invalid modifier for interface");
					return false;
				}
				mod |= M_STAT; //inner interfaces are implicitly static
				if ((inner = intfDecl(outer.pack, outer.impt, mod, mark, syl, syc)) == null)
					return false;
				break;
			case O_ANDC: //inner annotation
				if ((mod & (M_PUB | M_PROT | Modifier.M_PACP | M_PRIV | M_ABSTR | M_STAT)) != mod)
				{
					parserError("invalid modifier for annotation");
					return false;
				}

				if ((inner = annoDecl(outer.pack, outer.impt, mod | M_STAT, syl, syc)) == null)
					return false;
				break;
			default:
				parserError("invalid declaration for inner unit");
				return false;
		}
		insertInnerUnit(outer, inner);
		return true;
	}
	
	private void insertInnerUnit(JUnit outer, JUnit inner)
	{
		//insert unit in list of inner units of outer
		if (outer.innerUnits == null)
			outer.innerUnits = inner;
		else
		{
			Unit last = outer.innerUnits;
			while (last.nextUnit != null)
				last = last.nextUnit;
			last.nextUnit = inner;
		}

		inner.outerUnit = outer;

		if (insertUnit)
			ctx.addUnit(inner);
	}
	
	private Param getParam()
	{
		TypeRef t;
		String id;
		Param p;
		
		p = new Param(curFID, s.nxtSym.syline, s.nxtSym.sycol);
		if (!getModifier(false, true))
			return null;
		p.modifier = mod_modifier;
		if ((p.modifier & ~(Modifier.M_FIN | Modifier.MM_FLASH | Modifier.MM_REFTOFLASH)) != 0 || mod_anno != null || mod_marker != 0)
		{
			parserError("invalid SJC-annotation for parameter");
			return null;
		}
		if ((t = typeRef(false, true)) == null)
			return null;

		p.varargs = accept(S_DEL, D_ELLIPSIS);

		if (!has(S_ID))
		{
			parserError("missing identifier");
			return null;
		}
		id = s.nxtSym.strBuf;
		accept();
		p.name = id;
		p.type = t;

		if (p.varargs)
		{
			if (!has(S_ENC, E_RC))
			{
				parserError("variable arity parameter must be last");
				return null;
			}

			p.type.arrDim++;
		}
		else
			p.type.arrDim += getArrDim();

		return p;
	}
	
	private JMthd methodDecl(int mod, FilledAnno anno, TypeRef retType, TypeParameter[] params, boolean inIntf, int syl, int syr)
	{
		String id;
		JMthd m;
		Param p;
		
		if (!has(S_ID))
		{
			parserError("missing identifier of constructor or type of method");
			return null;
		}
		id = s.nxtSym.strBuf;
		accept();
		if (!accept(S_ENC, E_RO))
		{
			parserError("internal: methodDecl called without \"(\"");
			return null;
		}

		m = new JMthd(id, mod, curFID, s.nxtSym.syline, s.nxtSym.sycol);
		m.anno = anno;
		m.typeParams = params;

		if (retType == null)
			m.isConstructor = true;
		else
			m.retType = retType;
		if (!has(S_ENC, E_RC))
		{ //there is at least one parameter
			if ((p = getParam()) == null)
				return null;
			p.modifier |= Modifier.MF_ISWRITTEN; //all parameters are already written when the method is called
			m.param = p;
			while (accept(S_DEL, D_COM))
			{ //comma-separated list
				p.nextParam = getParam();
				if ((p = p.nextParam) == null)
					return null;
				p.modifier |= Modifier.MF_ISWRITTEN; //all parameters are already written when the method is called
			}
		}
		if (!accept(S_ENC, E_RC))
		{
			parserError("missing \")\"");
			return null;
		}
		if (retType != null)
			retType.arrDim += getArrDim(); //alternative array dimension declaration
		if (accept(S_FLC, F_THRWS))
		{
			ctx.throwUsed = true;

			if ((m.throwsList = qualIDList(false)) == null)
				return null;
		}

		if (inIntf || (mod & (M_ABSTR | M_NAT)) != 0)
		{
			if (!accept(S_DEL, D_SEM))
			{
				parserError("missing \";\" after abstract or native method declaration");
				return null;
			}
		}
		else if (!fillMethodBlock(m))
			return null;
		return m;
	}
	
	private boolean fillMethodBlock(JMthd m)
	{
		Mthd oldCurMthd;
		
		if (!accept(S_ENC, E_BO))
		{
			parserError("missing \"{\" after non-abstract and non-native method declaration");
			return false;
		}
		loopLevel = mthdStmtCnt = 0;
		oldCurMthd = curMthd;
		curMthd = m;
		if ((m.block = stmtBlock(null, null, m.retType != null && m.retType.baseType != StdTypes.T_VOID)) == null)
			return false;
		m.stmtCnt = mthdStmtCnt;
		if (!accept(S_ENC, E_BC))
		{
			parserError("missing \"}\" after method-block");
			return false;
		}
		curMthd = oldCurMthd;
		return true;
	}
	
	private ExArrayInit arrayInit()
	{
		ExArrayInit init;
		Expr ex;
		FilledParam last = null;
		int syl, syc;
		
		init = new ExArrayInit(curFID, s.nxtSym.syline, s.nxtSym.sycol);

		if (has(S_DEL, D_COM) && lookAhead(S_ENC, E_BC))
			accept(S_DEL, D_COM);

		do
		{
			if (has(S_ENC, E_BC))
				break; //ignore comma if followed by a closing bracket, support empty array initialization
			syl = s.nxtSym.syline;
			syc = s.nxtSym.sycol;
			if (accept(S_ENC, E_BO))
			{
				if ((ex = arrayInit()) == null)
					return null;
				if (!accept(S_ENC, E_BC))
				{
					parserError(MISSING_BC_AFTER_ARRAY_INIT);
					return null;
				}
			}
			else if ((ex = expr()) == null)
				return null;
			if (last == null)
				last = init.par = new FilledParam(ex, curFID, syl, syc);
			else
				last = last.nextParam = new FilledParam(ex, curFID, syl, syc);
		} while (accept(S_DEL, D_COM));
		return init;
	}
	
	private Vrbl varDecl(Unit owner, int mod, FilledAnno anno, TypeRef varType)
	{
		String id;
		Vrbl first = null, lf = null, now;
		Mthd oldCurMthd = curMthd;
		int origArrDim = varType.arrDim;
		ExArrayInit ai;
		
		if (varType.baseType == TypeRef.T_VOID)
		{
			parserError("void not allowed for variables");
			return null;
		}
		if ((mod & M_ABSTR) != 0)
		{
			parserError("variables must not be abstract");
			return null;
		}
		do
		{
			if (!has(S_ID))
			{
				parserError("missing identifier");
				return null;
			}
			if (first != null)
			{
				varType = varType.copy();
				varType.arrDim = origArrDim;
			}

			int start = s.nxtSym.sypos;
			id = s.nxtSym.strBuf;
			accept();

			if (anno != null)
				now = new VrblAnno(id, mod, anno, curFID, s.nxtSym.syline, s.nxtSym.sycol);
			else
				now = new Vrbl(id, mod, curFID, s.nxtSym.syline, s.nxtSym.sycol);
			now.owner = owner;
			now.type = varType;
			now.type.arrDim += getArrDim();
			if (accept(S_ASN, RES))
			{
				if (owner != null)
					curMthd = (now.modifier & Modifier.M_STAT) != 0 ? owner.initStat : owner.initDyna;

				if (accept(S_ENC, E_BO))
				{ //array init
					if ((ai = arrayInit()) == null)
						return null;

					boolean shared = (now.modifier & Modifier.M_STAT) != 0 &&
							(!(ctx.imgOut instanceof SharedLibrary) || varType.arrDim == 1 && varType.baseType > 0);
					now.init = ExArrayValues.create(ai, varType, true, shared);

					if (!accept(S_ENC, E_BC))
					{
						parserError(MISSING_BC_AFTER_ARRAY_INIT);
						return null;
					}
				}
				else if ((now.init = expr()) == null)
					return null;

				curMthd = oldCurMthd;
			}

			now.srcStart = start;
			now.srcLength = s.endOfLastSymbol - start;

			if (first == null)
				first = now;
			if (lf != null)
				lf.nextVrbl = now;
			lf = now;
		} while (accept(S_DEL, D_COM));
		return first;
	}
	
	private JUnit intfDecl(QualID ip, QualIDList ii, int ia, int mark, int il, int ic)
	{
		JUnit r;
		
		if (!has(S_ID))
		{
			parserError("identifier expected after \"interface\"");
			return null;
		}

		// A native callback has one pointer, without the Java interface map.
		boolean callback = (mark & Marks.K_CALLBACK) != 0;

		if (callback)
			r = new Clss(ip, ii, ia | M_ABSTR | M_STAT, mark, curFID, il, ic);
		else
			r = new Intf(ip, ii, ia, curFID, il, ic);

		r.name = s.nxtSym.strBuf;
		accept();

		if (accept(S_CMP, C_LW) && (r.typeParams = typeParameters(0)) == null)
			return null;

		if (accept(S_OKE, O_EXTS) && (r.extsImplIDList = qualIDList(true)) == null)
			return null;

		if (!accept(S_ENC, E_BO))
		{
			parserError("missing \"{\" after interface-identifier");
			return null;
		}

		if (!intfFields(r))
			return null;

		if (callback)
		{
			if (r.typeParams != null || r.extsImplIDList != null || r.vars != null || r.mthds == null ||
					r.mthds.nextMthd != null || (r.mthds.modifier & M_STAT) != 0)
			{
				parserError("@Callback requires a single instance method");
				return null;
			}

			r.mthds.modifier |= M_ABSTR;
		}

		if (!accept(S_ENC, E_BC))
		{
			parserError("missing \"}\" after interface-fields");
			return null;
		}
		return r;
	}
	
	private Anno annoDecl(QualID ip, QualIDList ii, int ia, int il, int ic)
	{
		Anno a;
		int i;
		
		if (!has(S_ID))
		{
			parserError("identifier expected after \"interface\"");
			return null;
		}
		(a = new Anno(ip, ii, ia, curFID, il, ic)).name = s.nxtSym.strBuf;
		accept();

		if (has(S_CMP, C_LW))
		{
			parserError("annotations cannot declare type parameters");
			return null;
		}

		if (!accept(S_ENC, E_BO))
		{
			parserError("missing \"{\" after annotation-identifier");
			return null;
		}
		//TODO replace code for annotation-handling
		i = 1;
		while (i > 0)
		{
			if (s.nxtSym.type <= 0)
			{
				parserError("missing \"}\" after annotation declaration");
				return null;
			}

			if (accept(S_ENC, E_BO))
				i++;
			else if (accept(S_ENC, E_BC))
				i--;
			else
				accept();
		}
		return a;
	}
	
	private boolean intfFields(JUnit c)
	{
		int mod, mark, syl, syc;
		TypeRef trf;
		JMthd nm, lm = null;
		Vrbl nv, lv = null;
		
		while (!has(S_ENC, E_BC))
		{
			while (accept(S_DEL, D_SEM)) /* discard empty fields */
				;
			syl = s.nxtSym.syline;
			syc = s.nxtSym.sycol;
			if (!getModifier(true, true))
				return false; //modifiers

			if (mod_compileTime || mod_embed != null)
			{
				parserError("@CompileTime and @Embed require a static class field");
				return false;
			}

			if ((mod_marker & Marks.K_EXPORT) != 0)
			{
				parserError("@Export requires a class method");
				return false;
			}

			if (mod_import != null)
			{
				parserError("@Import requires a class method");
				return false;
			}

			mod = mod_modifier | M_PUB; //all fields and methods are public
			mark = mod_marker;
			if (mod_anno != null)
				parserWarning("ignoring SJC-annotation for interface-field");
			if ((mod & M_STAT) != 0 && has(S_ENC, E_BO))
			{
				parserError("static initialisation not allowed in interface");
				return false;
			}
			if ((mod & (M_PUB | M_STAT | M_FIN)) != mod)
			{
				parserError("invalid modifier for interface field");
				return false;
			}

			if (has(S_OKE, O_ENUM) || has(S_OKE, O_CLSS) || has(S_OKE, O_INTF))
			{
				int type = s.nxtSym.par;
				accept();

				if (!innerUnit(c, mod | M_STAT, mark, type, syl, syc))
					return false;

				continue;
			}

			if (lookAhead(S_ENC, E_RO))
			{ //constructor, not allowed
				parserError("missing return-type of method (constructor not not allowed in interface)");
				return false;
			}
			else
			{ //vardecl or methoddecl
				TypeParameter[] params = null;

				if (accept(S_CMP, C_LW) && (params = typeParameters(0)) == null)
					return false;

				if ((trf = typeRef(true, true)) == null)
					return false;

				if (lookAhead(S_ENC, E_RO))
				{ //methoddecl
					if ((mod & M_ABSTR) != 0)
					{
						parserError("methods can not be abstract in interface");
						return false;
					}

					if ((nm = methodDecl(mod, null, trf, params, true, syl, syc)) == null)
						return false;

					nm.marker = mark;
					if (lm != null)
						lm.nextMthd = nm; //not first methoddecl
					else
						c.mthds = nm; //store first methoddecl
					lm = nm;
				}
				else
				{ //vardecl
					if (params != null)
					{
						parserError("fields cannot declare type parameters");
						return false;
					}

					mod |= M_PUB | M_STAT | M_FIN | Modifier.MF_ISWRITTEN; //variables are implicitly public final static and are initialized
					if ((nv = varDecl(c, mod, mod_anno, trf)) == null)
						return false;
					if (!accept(S_DEL, D_SEM))
					{
						parserError(MISSING_SEM_AFTER_VRBL);
						return false;
					}
					if (lv != null)
						lv.nextVrbl = nv; //not first vardecl
					else
						c.vars = nv; //store first vardecl
					lv = nv;
					while (lv.nextVrbl != null)
						lv = lv.nextVrbl; //search last vardecl
				}
			}
		}
		return true;
	}
	
	private StBlock stmtBlock(StBreakable outer, StringList labels, boolean addReturnMissingStatement)
	{
		StBlock b;
		Stmt ns, ls = null;
		
		b = new StBlock(outer, labels, curFID, s.nxtSym.syline, s.nxtSym.sycol);
		while (!has(S_ENC, E_BC))
		{
			if ((ns = stmt(b, false)) == null)
				return null;
			if (ls != null)
				ls.nextStmt = ns;
			else
				b.stmts = ns;
			ls = ns;
		}
		if (addReturnMissingStatement)
		{
			ns = new StRetMissing(curFID, s.nxtSym.syline, s.nxtSym.sycol);
			if (ls != null)
				ls.nextStmt = ns;
			else
				b.stmts = ns;
		}
		return b;
	}
	
	// Establish the iteration scope before parsing its exits. A block added
	// after resolution would be missing from the cleanup chain.
	private Stmt loopBody(StLoop loop)
	{
		if (!(ctx.imgOut instanceof SharedLibrary) || has(S_ENC, E_BO))
			return stmt(loop, true);

		StBlock block = new StBlock(loop, null, curFID, s.nxtSym.syline, s.nxtSym.sycol);

		if ((block.stmts = stmt(block, true)) == null)
			return null;

		return block;
	}

	private Stmt stmt(StBreakable outer, boolean noVarDecl)
	{
		int syl, syc, syp;
		StBlock sb;
		StReturn sr;
		StEndLoop sel;
		StIf si;
		StFor sf;
		StForEnh sfe;
		StLoop sl;
		StWhile sw;
		StSwitch ss;
		StTryCaFi st;
		StThrow sh;
		StSync sy;
		StAssert sa;
		Stmt init = null;
		CatchBlock lastCatch = null, thisCatch;
		TypeRef type;
		String singleLabel = null;
		StringList labels = null;

		if (has(S_ID) && lookAhead(S_DEL, D_COL))
		{
			for (StBreakable block = outer; block != null; block = block.outer)
			{
				for (StringList label = block.labels; label != null; label = label.next)
				{
					if (s.nxtSym.strBuf.equals(label.str))
					{
						parserError("duplicate label");
						return null;
					}
				}
			}

			labels = new StringList(s.nxtSym.strBuf);
			accept(); //consume label
			accept(); //consume colon

			// Only the label directly on a loop can be a continue target.
			if (has(S_FLC, F_IF) || has(S_FLC, F_BRK) || has(S_ID) && lookAhead(S_DEL, D_COL))
			{
				sb = new StBlock(outer, labels, curFID, s.nxtSym.syline, s.nxtSym.sycol);

				if ((sb.stmts = stmt(sb, true)) == null)
					return null;

				return sb;
			}
		}

		syl = s.nxtSym.syline;
		syc = s.nxtSym.sycol;
		syp = s.nxtSym.sypos;
		//empty statement
		if (accept(S_DEL, D_SEM))
		{
			if (labels != null)
				parserWarning(UNREACHABLE_LABEL);
			return new StEmpty(curFID, syl, syc);
		}
		//update method statement statistic
		mthdStmtCnt++; //do not count empty statement
		//block
		if (accept(S_ENC, E_BO))
		{
			sb = stmtBlock(outer, labels, false);
			if (!accept(S_ENC, E_BC))
			{
				parserError("missing \"}\" after block");
				return null;
			}
			return sb;
		}
		//check for flow control
		if (has(S_FLC))
			switch (s.nxtSym.par)
			{
				case F_IF: //if-else
					accept();
					si = new StIf(curFID, syl, syc);
					si.srcStart = syp;
					if (!accept(S_ENC, E_RO))
					{
						parserError("missing \"(\" in if-statement");
						return null;
					}
					if ((si.cond = expr()) == null)
						return null;
					if (!accept(S_ENC, E_RC))
					{
						parserError("missing \")\" in if-statement");
						return null;
					}
					if ((si.trStmt = stmt(outer, true)) == null)
						return null;
					if (accept(S_FLC, F_ELSE))
					{
						if ((si.faStmt = stmt(outer, true)) == null)
							return null;
					}
					si.srcLength = s.endOfLastSymbol - syp;
					return si;
				case F_FOR: //for
					accept();
					if (!accept(S_ENC, E_RO))
					{
						parserError("missing \"(\" in for-statement");
						return null;
					}

					if (!has(S_DEL, D_SEM) && (init = exprVarDecl(true)) == null)
						return null;

					if (init instanceof StVrbl && accept(S_DEL, D_COL))
					{ //enhanced for
						Vrbl var = ((StVrbl) init).varList;

						if (var.nextVrbl != null || var.init != null)
						{
							parserError("invalid declaration in enhanced for loop");
							return null;
						}

						sl = sfe = new StForEnh(outer, labels, curFID, syl, syc);
						sfe.srcStart = syp;
						sfe.var = (StVrbl) init;
						if ((sfe.iter = expr()) == null)
							return null;
					}
					else
					{ //classic for
						if (!accept(S_DEL, D_SEM))
						{
							parserError("missing \";\" after initializer in for-statement");
							return null;
						}

						sl = sf = new StFor(outer, labels, curFID, syl, syc);
						sf.srcStart = syp;
						sf.init = init;
						if (!has(S_DEL, D_SEM) && (sf.cond = expr()) == null)
							return null;
						if (!accept(S_DEL, D_SEM))
						{
							parserError("missing \";\" after condition in for-statement");
							return null;
						}
						if (!has(S_ENC, E_RC) && (sf.lupd = exprList()) == null)
							return null;
					}
					if (!accept(S_ENC, E_RC))
					{
						parserError("missing \")\" in for-statement");
						return null;
					}
					loopLevel++;
					if ((sl.loStmt = loopBody(sl)) == null)
						return null;
					loopLevel--;
					sl.srcLength = s.endOfLastSymbol - syp;
					return sl;
				case F_WHILE: //while
					accept();
					sw = new StWhile(outer, labels, curFID, syl, syc); //default is exclusive while
					sw.srcStart = syp;
					if (!accept(S_ENC, E_RO))
					{
						parserError("missing \"(\" in while-statement");
						return null;
					}
					if ((sw.cond = expr()) == null)
						return null;
					if (!accept(S_ENC, E_RC))
					{
						parserError("missing \")\" in while-statement");
						return null;
					}
					loopLevel++;
					if ((sw.loStmt = loopBody(sw)) == null)
						return null;
					loopLevel--;
					sw.srcLength = s.endOfLastSymbol - syp;
					return sw;
				case F_RET: //return
					if (curMthd == curClass.initDyna || curMthd == curClass.initStat)
					{
						parserError("return not allowed in initializer block");
						return null;
					}

					accept();
					if (labels != null)
						parserWarning(UNREACHABLE_LABEL);
					sr = new StReturn(outer, curFID, syl, syc);
					sr.srcStart = syp;
					if (!has(S_DEL, D_SEM))
					{
						if ((sr.retVal = expr()) == null)
							return null;
					}
					if (!accept(S_DEL, D_SEM))
					{
						parserError("missing \";\" after return");
						return null;
					}
					sr.srcLength = s.endOfLastSymbol - syp;
					return sr;
				case F_BRK: //break
					accept();
					if (has(S_ID))
					{
						singleLabel = s.nxtSym.strBuf;
						accept();
					}
					if (!accept(S_DEL, D_SEM))
					{
						parserError("missing \";\" after break");
						return null;
					}
					sel = new StEndLoop(outer, singleLabel, curFID, syl, syc); //already initialized: .contNotBreak=false;
					sel.srcStart = syp;
					sel.srcLength = s.endOfLastSymbol - syp;
					return sel;
				case F_CNT: //continue
					accept();
					if (labels != null)
						parserWarning(UNREACHABLE_LABEL);
					if (has(S_ID))
					{
						singleLabel = s.nxtSym.strBuf;
						accept();
					}
					if (!accept(S_DEL, D_SEM))
					{
						parserError("missing \";\" after continue");
						return null;
					}
					(sel = new StEndLoop(outer, singleLabel, curFID, syl, syc)).contNotBreak = true;
					sel.srcStart = syp;
					sel.srcLength = s.endOfLastSymbol - syp;
					return sel;
				case F_DO: //do-while
					accept();
					(sw = new StWhile(outer, labels, curFID, syl, syc)).inclusiveWhile = true;
					sw.srcStart = syp;
					loopLevel++;
					if ((sw.loStmt = loopBody(sw)) == null)
						return null;
					loopLevel--;
					if (!accept(S_FLC, F_WHILE))
					{
						parserError("missing \"while\" after do-statement");
					}
					if (!accept(S_ENC, E_RO))
					{
						parserError("missing \"(\" in do-while-statement");
						return null;
					}
					if ((sw.cond = expr()) == null)
						return null;
					if (!accept(S_ENC, E_RC))
					{
						parserError("missing \")\" in do-while-statement");
						return null;
					}
					if (!accept(S_DEL, D_SEM))
					{
						parserError("missing \";\" after do-while-statement");
						return null;
					}
					sw.srcLength = s.nxtSym.sypos - sw.srcStart;
					return sw;
				case F_SWTCH: //switch
					accept();
					ss = new StSwitch(outer, labels, curFID, syl, syc);
					ss.srcStart = syp;
					if (!accept(S_ENC, E_RO))
					{
						parserError("missing \"(\" in switch-statement");
						return null;
					}
					if ((ss.cond = expr()) == null)
						return null;
					if (!accept(S_ENC, E_RC))
					{
						parserError("missing \")\" in switch-statement");
						return null;
					}
					if (!accept(S_ENC, E_BO))
					{
						parserError("missing \"{\" in switch-statement");
						return null;
					}
					if (!switchList(ss))
						return null;
					if (!accept(S_ENC, E_BC))
					{
						parserError("missing \"}\" in switch-statement");
						return null;
					}
					ss.srcLength = s.endOfLastSymbol - syp;
					return ss;
				case F_TRY: //try-catch-finally
					accept();

					ctx.throwUsed = true;
					if (!accept(S_ENC, E_BO))
					{
						parserError("missing \"{\" in try-statement");
						return null;
					}
					st = new StTryCaFi(outer, labels, curFID, syl, syc);
					st.srcStart = syp;
					if ((st.tryBlock = stmtBlock(st, null, false)) == null)
						return null;
					if (!accept(S_ENC, E_BC))
					{
						parserError("missing \"}\" in try-statement");
						return null;
					}
					syl = s.nxtSym.syline;
					syc = s.nxtSym.sycol;
					while (accept(S_FLC, F_CATCH))
					{
						if (!accept(S_ENC, E_RO))
						{
							parserError("missing \"(\" in catch-statement");
							return null;
						}
						thisCatch = new CatchBlock(curFID, syl, syc);
						int catchModifier = accept(S_MOD, M_FIN) ? M_FIN : 0;

						if ((type = typeRef(false, false)) == null)
							return null;

						if (!has(S_ID))
						{
							parserError("missing identifier for exception in catch-block");
							return null;
						}

						thisCatch.catchVar = new CatchBlock.Parameter(s.nxtSym.strBuf, catchModifier, curFID, s.nxtSym.syline, s.nxtSym.sycol);
						accept();
						thisCatch.catchVar.type = type;
						if (!accept(S_ENC, E_RC))
						{
							parserError("missing \")\" in catch-statement");
							return null;
						}
						if (!accept(S_ENC, E_BO))
						{
							parserError("missing \"{\" in catch-block");
							return null;
						}
						if ((thisCatch.stmts = stmtBlock(st, null, false)) == null)
							return null;
						if (!accept(S_ENC, E_BC))
						{
							parserError("missing \"}\" in catch-block");
							return null;
						}
						if (lastCatch == null)
							st.catchBlocks = thisCatch;
						else
							lastCatch.nextCatchDecl = thisCatch;
						lastCatch = thisCatch;
						syl = s.nxtSym.syline;
						syc = s.nxtSym.sycol;
					}
					if (accept(S_FLC, F_FIN))
					{
						if (!accept(S_ENC, E_BO))
						{
							parserError("missing \"{\" in finally-block");
							return null;
						}
						if ((st.finallyBlock = stmtBlock(st, null, false)) == null)
							return null;
						if (!accept(S_ENC, E_BC))
						{
							parserError("missing \"}\" in finally-block");
							return null;
						}
					}
					st.srcLength = s.endOfLastSymbol - syp;
					return st;
				case F_THROW: //throw
					accept();
					ctx.throwUsed = true;
					if (labels != null)
						parserWarning(UNREACHABLE_LABEL);
					sh = new StThrow(curFID, syl, syc);
					sh.srcStart = syp;
					if ((sh.throwVal = expr()) == null)
						return null;
					if (!accept(S_DEL, D_SEM))
					{
						parserError("missing \";\" after throw");
						return null;
					}
					sh.srcLength = s.endOfLastSymbol - syp;
					return sh;
				case F_ASSRT:
					accept();
					if (labels != null)
						parserWarning(UNREACHABLE_LABEL);
					sa = new StAssert(curFID, syl, syc);
					sa.srcStart = syp;
					if ((sa.cond = expr()) == null)
						return null;
					if (accept(S_DEL, D_COL) && (sa.msg = expr()) == null)
						return null;
					if (!accept(S_DEL, D_SEM))
					{
						parserError("missing \";\" after assert");
						return null;
					}
					sa.srcLength = s.endOfLastSymbol - syp;
					return sa;
			}
		//synchronized
		if (accept(S_MOD, M_SYNC))
		{
			ctx.syncUsed = true;
			sy = new StSync(outer, StSync.SYNC_NORM, curFID, syl, syc);
			sy.srcStart = syp;
			if (!accept(S_ENC, E_RO))
			{
				parserError("missing \"(\" in synchronized-block");
				return null;
			}
			if ((sy.syncObj = expr()) == null)
				return null;
			if (!accept(S_ENC, E_RC))
			{
				parserError("missing \")\" in synchronized-block");
				return null;
			}
			if (!accept(S_ENC, E_BO))
			{
				parserError("missing \"{\" in synchronized-block");
				return null;
			}
			if ((sy.syncBlock = stmtBlock(sy, labels, false)) == null)
				return null;
			if (!accept(S_ENC, E_BC))
			{
				parserError("missing \"}\" after synchronized-block");
				return null;
			}
			sy.srcLength = s.endOfLastSymbol - syp;
			return sy;
		}
		//expression
		if (labels != null)
			parserWarning(UNREACHABLE_LABEL);

		Stmt statement = exprVarDecl(false);

		if (statement instanceof StVrbl && (noVarDecl || labels != null))
		{
			parserError("local variable declaration not allowed here");
			return null;
		}

		return statement;
	}
	
	private boolean genericTypeAhead(boolean cast, boolean enhancedFor)
	{
		if (!has(S_ID) || !lookAhead(S_CMP, C_LW) && !lookAhead(S_DEL, D_DOT))
			return false;

		SScanner current = s;
		probe.preview(current);
		s = probe;
		boolean match = probeGenericType(cast, enhancedFor);
		s = current;
		return match;
	}

	private boolean probeGenericType(boolean cast, boolean enhancedFor)
	{
		accept();
		while (has(S_DEL, D_DOT) && lookAhead(S_ID))
		{
			accept();
			accept();
		}

		if (!accept(S_CMP, C_LW))
			return false;

		// Report malformed declarations at the argument list on the real pass.
		if (typeArguments(0, 0) == null)
			return !cast && (has(S_ID) || has(S_DEL, D_COM) || has(S_CMP, C_GT) || has(S_OKE, O_VOID) || has(S_EOF));

		while (has(S_DEL, D_DOT) && lookAhead(S_ID))
		{
			accept();
			accept();

			if (accept(S_CMP, C_LW) && typeArguments(0, 0) == null)
				return !cast;
		}

		getArrDim();

		if (cast)
		{
			if (!accept(S_ENC, E_RC))
				return false;

			return has(S_ID) || has(S_NUM) || has(S_SCT) || has(S_OKE, O_NEW) || has(S_ENC, E_RO) ||
					has(S_LOG, L_NOT) || has(S_ARI, A_CPL);
		}

		if (!has(S_ID))
			return has(S_DEL, D_DOT) || has(S_CMP, C_GT) && lookAhead(S_ID);

		accept();
		getArrDim();
		return has(S_ASN) || has(S_DEL, D_COM) || has(S_DEL, D_SEM) || enhancedFor && has(S_DEL, D_COL);
	}

	private Stmt exprVarDecl(boolean allowSpecialsOfForLoop)
	{
		Expr ex;
		StExpr sse;
		TypeRef vt;
		Vrbl nv;
		StVrbl sv;
		int syl, syc, syp, mod;
		
		syl = s.nxtSym.syline;
		syc = s.nxtSym.sycol;
		syp = s.nxtSym.sypos;

		if (has(S_MOD, M_ANNO) || has(S_MOD, M_FIN) || (has(S_ID) || has(S_TYP)) && (lookAhead(S_ENC, E_SOC) || lookAhead(S_ID)) ||
				genericTypeAhead(false, allowSpecialsOfForLoop))
		{
			//declaration of variable
			mod = 0;
			while (accept(S_MOD, M_ANNO))
			{ //read in annotation of local variables
				QualID type = qualIdent(QualID.Q_UNIT);

				if (type == null)
					return null;

				String aName = compilerAnnotation(type.name);

				if (aName != null)
				{
					if (aName.equals("Flash"))
						mod |= Modifier.MM_FLASH;
					else if (aName.equals("RefToFlash"))
						mod |= Modifier.MM_REFTOFLASH;
					else
					{
						parserError("only @Flash and @RefToFlash compiler annotations allowed here");
						return null;
					}
				}
				else if (accept(S_ENC, E_RO) && !skipAnnotation(null))
					return null;
			}

			if (accept(S_MOD, M_FIN))
				mod |= M_FIN;

			if ((vt = typeRef(false, true)) == null)
				return null;
			if ((nv = varDecl(null, mod, null, vt)) == null)
				return null;
			sv = new StVrbl(nv, loopLevel != 0);
			sv.srcStart = syp;
			sv.srcLength = s.endOfLastSymbol - syp;

			if (!allowSpecialsOfForLoop && !accept(S_DEL, D_SEM))
			{ //normal variable declaration
				parserError(MISSING_SEM_AFTER_VRBL);
				return null;
			}
			return sv;
		}
		//no variable, normal expression
		if ((ex = expr()) == null)
			return null;
		if (!has(S_DEL, D_SEM) && (!allowSpecialsOfForLoop || !has(S_DEL, D_COM)))
		{ //varDecl not detected by variable-check above
			if ((vt = getTypeRefOfStEx(ex)) == null)
				return null;
			if ((nv = varDecl(null, 0, null, vt)) == null)
				return null;
			sv = new StVrbl(nv, loopLevel != 0);
			sv.srcStart = syp;

			if (!allowSpecialsOfForLoop && !accept(S_DEL, D_SEM))
			{
				parserError(MISSING_SEM_AFTER_VRBL);
				return null;
			}
			sv.srcLength = s.endOfLastSymbol - syp;
			return sv;
		}
		sse = new StExpr(curFID, syl, syc);
		sse.ex = ex;
		sse.srcStart = syp;
		if (allowSpecialsOfForLoop && accept(S_DEL, D_COM) && (sse.nextStmt = exprList()) == null)
			return null;

		if (!allowSpecialsOfForLoop && !accept(S_DEL, D_SEM))
		{
			parserError("missing \";\" after expression-statement");
			return null;
		}
		sse.srcLength = s.endOfLastSymbol - syp;
		return sse;
	}
	
	private TypeRef getTypeRefOfStEx(Expr ex)
	{
		StringList qid = null, lqid = null;
		ExDeRef ed;
		ExVar ev;
		TypeRef tr;
		
		while (ex instanceof ExDeRef)
		{
			ed = (ExDeRef) ex;
			if (ed.ri instanceof ExVar)
			{
				ev = (ExVar) ed.ri;
				if (ev.id == null)
				{
					parserError("invalid typedecl or missing \";\" after expression-statement");
					return null;
				}
				if (qid == null)
				{
					qid = new StringList(ev.id);
					lqid = qid;
				}
				else
				{
					lqid = new StringList(ev.id);
					lqid.next = qid;
					qid = lqid;
				}
			}
			else
			{
				parserError("invalid typedecl or missing \";\" after expression-statement");
				return null;
			}
			ex = ed.le;
		}
		if (ex instanceof ExVar)
		{
			ev = (ExVar) ex;
			if (ev.id == null)
			{
				parserError("invalid typedecl or missing \";\" after expression-statement");
				return null;
			}
			if (qid == null)
			{
				qid = new StringList(ev.id);
				lqid = qid;
			}
			else
			{
				lqid = new StringList(ev.id);
				lqid.next = qid;
				qid = lqid;
			}
		}
		else
		{
			parserError("invalid typedecl or missing \";\" after expression-statement");
			return null;
		}
		(tr = new TypeRef(ex.fileID, ex.line, ex.col)).baseType = TypeRef.T_QID;
		tr.qid = new QualID(qid, QualID.Q_UNIT, ex.fileID, ex.line, ex.col);
		tr.arrDim = getArrDim();
		return tr;
	}
	
	private boolean switchList(StSwitch ss)
	{
		CondStmt ncs, lcs = null, lhcs = null;
		Stmt ns, ls = null;
		boolean defDone = false;
		int syl, syc;
		
		while (!has(S_ENC, E_BC))
		{
			syl = s.nxtSym.syline;
			syc = s.nxtSym.sycol;
			if (accept(S_FLC, F_CASE))
			{
				ncs = new CondStmt(curFID, syl, syc);
				if ((ncs.cond = expr()) == null)
					return false;
				if (!accept(S_DEL, D_COL))
				{
					parserError("missing \":\" after case");
					return false;
				}
				if (lcs != null)
					lcs.nextCondStmt = ncs; //enter in list, if not first condition
				else
					ss.caseConds = ncs; //store first condition
				lcs = ncs;
				if (lhcs == null)
					lhcs = lcs;
				lcs.stmt = new StEmpty(curFID, syl, syc);
				if (ls != null)
					ls.nextStmt = lcs.stmt; //enter in list if not first statement
				else
					ss.stmts = lcs.stmt; //store first statement
				ls = lcs.stmt;
			}
			else if (accept(S_FLC, F_DFLT))
			{
				if (defDone)
				{
					parserError("more than one default-block");
					return false;
				}
				if (!accept(S_DEL, D_COL))
				{
					parserError("missing \":\" after default");
					return false;
				}
				defDone = true;
				ss.def = new StEmpty(curFID, syl, syc);
				if (ls != null)
					ls.nextStmt = ss.def; //enter in list if not first statement
				else
					ss.stmts = ss.def; //store first statement
				ls = ss.def;
			}
			else
			{
				if (lcs == null && !defDone)
				{
					parserError("case expected before statements in switch-list");
					return false;
				}

				if ((ns = stmt(ss, false)) == null)
				{
					parserError("statement expected in switch-list");
					return false;
				}

				if (ls != null)
					ls.nextStmt = ns; //enter in list if not first statement
				else
					ss.stmts = ns; //store first statement
				ls = ns;
			}
		}
		return true;
	}
	
	private StExpr exprList()
	{
		StExpr ret = null, se;
		
		ret = se = new StExpr(curFID, s.nxtSym.syline, s.nxtSym.sycol);
		if ((ret.ex = expr()) == null)
			return null;
		se.srcStart = se.ex.srcStart;
		se.srcLength = se.ex.srcLength;
		while (accept(S_DEL, D_COM))
		{
			se.nextStmt = se = new StExpr(curFID, s.nxtSym.syline, s.nxtSym.sycol);
			if ((se.ex = expr()) == null)
				return null;
			se.srcStart = se.ex.srcStart;
			se.srcLength = se.ex.srcLength;
		}
		return ret;
	}
	
	//---###--- helper ---###---
	
	private boolean has(int t)
	{
		return s.nxtSym.type == t;
	}
	
	private boolean has(int t, int p)
	{
		return s.nxtSym.type == t && s.nxtSym.par == p;
	}
	
	private boolean lookAhead(int t)
	{
		return s.lahSym.type == t;
	}
	
	private boolean lookAhead(int t, int p)
	{
		return s.lahSym.type == t && s.lahSym.par == p;
	}
	
	private void accept()
	{
		s.next();
	}
	
	private boolean accept(int t, int p)
	{
		if (has(t, p))
		{
			s.next();
			return true;
		}
		return false;
	}
	
	private void parserError(String msg)
	{
		if (s == probe)
			return;

		ctx.printPos(curFID, s.nxtSym.syline, s.nxtSym.sycol);
		ctx.out.print(": parser-error: ");
		ctx.out.println(msg);
	}
	
	private void parserWarning(String msg)
	{
		ctx.printPos(curFID, s.nxtSym.syline, s.nxtSym.sycol);
		ctx.out.print(": parser-warning: ");
		ctx.out.println(msg);
	}
	
	//---###--- expressions ---###---
	
	private FilledParam getCallParam()
	{
		int syl, syc;
		Expr tmpEx;
		FilledParam ret, last;
		
		syl = s.nxtSym.syline;
		syc = s.nxtSym.sycol;
		if ((tmpEx = expr()) == null)
		{
			parserError("invalid expression in call");
			return null;
		}
		last = ret = new FilledParam(tmpEx, curFID, syl, syc);
		while (has(S_DEL, D_COM))
		{
			accept();
			syl = s.nxtSym.syline;
			syc = s.nxtSym.sycol;
			if ((tmpEx = expr()) == null)
			{
				parserError("parameter expected in call after \",\"");
				return null;
			}
			last.nextParam = new FilledParam(tmpEx, curFID, syl, syc);
			last = last.nextParam;
		}
		return ret;
	}
	
	private boolean getNewArrayParam(ExNew nob)
	{
		int syl, syc, syp, cnt;
		boolean needExpr = true, noExprAllowed = false;
		Expr tmpEx;
		FilledParam fields, last;
		
		if (!accept(S_ENC, E_SO))
		{
			parserError("expected \"[\" in array-expression");
			return false;
		}
		cnt = 1;
		syl = s.nxtSym.syline;
		syc = s.nxtSym.sycol;
		syp = s.nxtSym.sypos;
		if ((tmpEx = expr()) == null)
		{
			parserError("invalid expression in array-expression");
			return false;
		}
		if (!accept(S_ENC, E_SC))
		{
			parserError("expected \"]\" in array-expression");
			return false;
		}
		last = fields = new FilledParam(tmpEx, curFID, syl, syc);
		last.srcStart = syp;
		last.srcLength = s.endOfLastSymbol - syp;
		while (has(S_ENC, E_SO))
		{
			accept();
			cnt++;
			syl = s.nxtSym.syline;
			syc = s.nxtSym.sycol;
			syp = s.nxtSym.sypos;
			tmpEx = expr();
			if (needExpr)
			{
				if (tmpEx == null)
				{
					parserError("parameter expected in array-expression after \"[\"");
					return false;
				}
				needExpr = false;
			}
			else if (noExprAllowed)
			{
				if (tmpEx != null)
				{
					parserError("parameter not allowed in array-expression after null-expr");
					return false;
				}
			}
			if (tmpEx == null)
				noExprAllowed = true;
			if (!accept(S_ENC, E_SC))
			{
				parserError("expected \"]\" in array-expression");
				return false;
			}
			//expression ok, enter
			last.nextParam = new FilledParam(tmpEx, curFID, syl, syc);
			last = last.nextParam;
			last.srcStart = syp;
			last.srcLength = s.endOfLastSymbol - syp;
		}
		nob.par = fields; //enter parameters
		nob.obj.arrDim = cnt + getArrDim(); //perhaps the user wants to create arrays of empty arrays
		return true;
	}
	
	private String intToHex(int id)
	{
		int digits = 1, i, v;
		char[] buf;
		for (i = 1; i < 8; i++)
			if ((id & (0xF << (i << 2))) != 0)
				digits = i + 1;
		buf = new char[digits];
		for (i = 1; i <= digits; i++)
		{
			buf[digits - i] = ((v = id & 0xF) < 10) ? (char) (v + 48) : (char) (v + 55);
			id = id >>> 4;
		}
		return new String(buf);
	}
	
	private Expr getIDFragment(boolean qualified)
	{
		int syl, syc, mod;
		ExCall call;
		ExVar var;
		ExNew nob;
		TypeRef nobType;
		TypeRef[] typeArgs = null;
		ExArrayInit ai;
		String id;
		Clss anonymousInner;
		Unit tmpUnit;
		int counter = 0;
		
		syl = s.nxtSym.syline;
		syc = s.nxtSym.sycol;
		if (accept(S_OKE, O_NEW))
		{
			if (accept(S_CMP, C_LW) && ((typeArgs = typeArguments(0, 0)) == null || !checkConcreteArguments(typeArgs)))
				return null;

			if ((nobType = typeRef(false, true, true, 0)) == null)
				return null;

			if (typeArgs != null && (nobType.arrDim > 0 || !has(S_ENC, E_RO)))
			{
				parserError("constructor type arguments require a constructor call");
				return null;
			}

			if (typeArgs != null && nobType.args != null && nobType.args.length == 0)
			{
				parserError("cannot use diamond with explicit constructor type arguments");
				return null;
			}

			if (nobType.args != null && nobType.args.length == 0 && !has(S_ENC, E_RO))
			{
				parserError("diamond requires a constructor call");
				return null;
			}

			if (nobType.arrDim > 0)
			{ //explicitly initialized array => no "classic" new, instead use array-copy
				if (!accept(S_ENC, E_BO))
				{
					parserError("expected \"{\" before array init in new-expression");
					return null;
				}
				if ((ai = arrayInit()) == null)
					return null;
				if (!accept(S_ENC, E_BC))
				{
					parserError("expected \"}\" after array init in new-expression");
					return null;
				}

				return ExArrayValues.create(ai, nobType, false, false);
			}
			else
			{ //not explicitly initialized array
				nob = new ExNew(curFID, syl, syc);
				nob.obj = nobType;
				if (has(S_ENC, E_SO))
				{ //opening array-declaration
					nob.asArray = true;
					if (!getNewArrayParam(nob))
						return null;
				}
				else
				{ //no array, must be constructor
					nob.asArray = false;
					nob.typeArgs = typeArgs;

					if (nob.obj.baseType != TypeRef.T_QID)
					{
						parserError("object of basis-type not allowed");
						return null;
					}

					if (nobType.args != null && !checkConcreteArguments(nobType.args))
						return null;

					if (!accept(S_ENC, E_RO))
					{
						parserError("expected \"(\" in new-expression");
						return null;
					}
					if (!has(S_ENC, E_RC) && (nob.par = getCallParam()) == null)
						return null; //get parameter
					if (!accept(S_ENC, E_RC))
					{
						parserError("missing closing \")\" in new-expresseion");
						return null;
					}
					if (accept(S_ENC, E_BO))
					{ //anonymous inner class
						if (nobType.args != null && nobType.args.length == 0)
						{
							parserError("anonymous classes require explicit type arguments");
							return null;
						}

						mod = M_FIN | M_PRIV;

						boolean constructorArgument = constructorCallClass != null && curClass == constructorCallClass;

						if ((curMthd.modifier & Modifier.M_STAT) != 0 || constructorArgument)
							mod |= M_STAT;

						anonymousInner = new Clss(curClass.pack, curClass.impt, mod, curClass.marker, curFID, syl, syc);
						anonymousInner.anonymous = true;
						anonymousInner.explicitOuter = qualified;

						if (!clssFields(anonymousInner))
							return null;
						if (!accept(S_ENC, E_BC))
						{
							parserError("missing \"}\" after anonymous inner class");
							return null;
						}
						//parsing of inner anonymous class ok, reorganize new-statement and insert inner class
						tmpUnit = curClass.innerUnits;
						while (tmpUnit != null)
						{
							counter++;
							tmpUnit = tmpUnit.nextUnit;
						}

						if (qualified)
							nob.qualifiedParent = nobType;
						else
							anonymousInner.extsID = nobType.qid;

						if (qualified || nobType.args != null || nobType.enclosing != null)
							nobType.qid.parentType = nobType;

						nob.obj = new TypeRef(curFID, syl, syc);
						nob.obj.baseType = TypeRef.T_QID;
						nob.obj.qid = new QualID(new StringList(anonymousInner.name = "$anon" + intToHex(counter)), QualID.Q_UNIT, curFID, syl, syc);
						// Nested anonymous classes can share the same generated name.
						nob.obj.qid.unitDest = anonymousInner;
						insertInnerUnit(curClass, anonymousInner);
					}
				}
				return nob;
			}
		}

		if (accept(S_CMP, C_LW))
		{
			if ((typeArgs = typeArguments(0, 0)) == null || !checkConcreteArguments(typeArgs))
				return null;

			if (!has(S_ID) || !lookAhead(S_ENC, E_RO))
			{
				parserError("expected a method call after explicit type arguments");
				return null;
			}
		}

		int start = s.nxtSym.sypos;

		if ((id = ident()) == null)
		{
			parserError("identifier expected in expression (getIDFragement)");
			return null;
		}
		if (has(S_ENC, E_RO))
		{ //method-call
			accept();
			call = new ExCall(curFID, syl, syc);
			call.id = id;
			call.typeArgs = typeArgs;

			if (typeArgs != null && !qualified && !call.isSuperThisCall(ctx))
			{
				parserError("expected this or super after explicit constructor type arguments");
				return null;
			}

			if (!has(S_ENC, E_RC))
			{
				Clss previous = constructorCallClass;

				if (call.isSuperThisCall(ctx))
					constructorCallClass = curClass;

				call.par = getCallParam();
				constructorCallClass = previous;

				if (call.par == null)
					return null;
			}
			if (!accept(S_ENC, E_RC))
			{
				parserError("expected \")\" after method-call");
				return null;
			}
			return call;
		}

		//variable
		var = new ExVar(id, curFID, syl, syc);
		var.srcStart = start;
		var.srcLength = s.endOfLastSymbol - start;
		return var;
	}
	
	private TypeRef getTypeRefOfExpr(Expr ex)
	{
		StringList list = null, last = null;
		Expr checkVar = null;
		ExDeRef deref;
		ExVar var;
		TypeRef ret;
		boolean goOn = true;
		
		while (goOn)
		{ //if goOn==false, we have a valid TypeRef-identifier in list
			if (ex instanceof ExDeRef)
			{
				deref = (ExDeRef) ex;
				ex = deref.le;
				checkVar = deref.ri;
			}
			else
			{
				checkVar = ex;
				goOn = false;
			}
			if (checkVar instanceof ExVar)
			{
				var = (ExVar) checkVar;
				if (list == null)
				{
					last = new StringList(var.id);
					list = last;
				}
				else
				{
					last = new StringList(var.id);
					last.next = list;
					list = last;
				}
			}
			else
			{
				parserError("invalid type");
				return null;
			}
		}
		//we have a valid StringList, convert it to a TypeRef with JQualID
		(ret = new TypeRef(curFID, checkVar.line, checkVar.col)).baseType = TypeRef.T_QID; //init with position of first token
		ret.qid = new QualID(list, QualID.Q_UNIT, curFID, checkVar.line, checkVar.col);
		return ret;
	}
	
	private Expr getOperandFragment()
	{
		int syl, syc;
		ExEnc enc;
		ExVal num;
		Expr tmpEx;
		
		if (has(S_OKE, O_CLSS) || has(S_OKE, O_ENUM) || has(S_OKE, O_INTF) || has(S_OKE, O_ANDC))
		{
			parserError("named local units inside methods not supported");
			return null;
		}
		
		syl = s.nxtSym.syline;
		syc = s.nxtSym.sycol;
		if (accept(S_ENC, E_RO))
		{
			enc = new ExEnc(curFID, syl, syc);

			if (has(S_TYP) || genericTypeAhead(true, false))
			{
				if ((enc.convertTo = typeRef(false, true)) == null)
					return null;

				if (!accept(S_ENC, E_RC))
				{
					parserError("missing \")\" in conversion");
					return null;
				}

				if ((enc.ex = getOperand()) == null)
				{
					parserError("expected operand after conversion");
					return null;
				}

				return enc;
			}

			if ((enc.ex = expr()) == null)
				return null;

			if (has(S_ENC, E_SOC))
			{
				//check if enclosed expression is realy just a type and an expr follows
				if ((enc.convertTo = getTypeRefOfExpr(enc.ex)) == null)
					return null;

				enc.convertTo.arrDim = getArrDim();

				if (!accept(S_ENC, E_RC))
				{
					parserError("missing \")\" after conversion to array");
					return null;
				}
			}
			else
			{
				if (!accept(S_ENC, E_RC))
				{
					parserError("missing \")\" in enclosed expression");
					return null;
				}

				if (has(S_DEL, D_DOT) || has(S_ENC, E_SO))
					return appendDeRefArray(enc);

				if (!has(S_ENC, E_RO) && !has(S_NUM) && !has(S_SCT) && !has(S_ID) && !has(S_OKE, O_NEW) && !has(S_LOG, L_NOT) && !has(S_ARI, A_CPL))
					return enc;

				if ((enc.convertTo = getTypeRefOfExpr(enc.ex)) == null)
					return null;
			}

			if ((enc.ex = getOperand()) == null)
				return null;

			return enc;
		}
		if (has(S_NUM))
		{
			num = new ExVal(curFID, syl, syc);
			switch (num.baseType = s.nxtSym.par)
			{
				case T_BYTE:
				case T_SHRT:
				case T_INT:
				case T_CHAR:
				case T_BOOL:
				case T_FLT:
					num.intValue = s.nxtSym.intBuf;
					break;
				case T_LONG:
				case T_DBL:
					num.longValue = s.nxtSym.longBuf;
					break;
				case T_NULL:
					break; //nothing to copy
				default:
					parserError("### internal error in Parser.getOperandFragment: unknown S_NUM-type ###");
					return null;
			}
			accept();
			return num;
		}
		
		//string
		if (has(S_SCT))
		{
			tmpEx = new ExStr(s.nxtSym.strBuf, curFID, syl, syc);
			accept();
			if (has(S_DEL, D_DOT)) //constant string may be dereferenced directly
				return appendDeRefArray(tmpEx);
			return tmpEx;
		}
		if (has(S_ID) || has(S_OKE, O_NEW) || has(S_CMP, C_LW))
		{
			if ((tmpEx = getIDFragment(false)) == null)
				return null;

			if (has(S_DEL, D_DOT) || has(S_ENC, E_SO))
				return appendDeRefArray(tmpEx);

			return tmpEx;
		}

		parserError("operand expected in expression");
		return null;
	}
	
	private Expr appendDeRefArray(Expr res)
	{
		ExDeRef deref;
		ExDeArray array;
		boolean ref;
		
		while ((ref = has(S_DEL, D_DOT)) || has(S_ENC, E_SO))
		{
			if (ref)
			{ //DeRef
				deref = new ExDeRef(curFID, s.nxtSym.syline, s.nxtSym.sycol);
				deref.srcStart = s.nxtSym.sypos;
				accept();
				deref.le = res;
				if ((deref.ri = getIDFragment(true)) == null)
					return null;
				res = deref;
				deref.srcLength = s.nxtSym.sypos - deref.srcStart;
			}
			else
			{ //DeArray
				array = new ExDeArray(curFID, s.nxtSym.syline, s.nxtSym.sycol);
				array.srcStart = s.nxtSym.sypos;
				accept();
				array.le = res;
				if ((array.ind = expr()) == null)
					return null;
				if (!accept(S_ENC, E_SC))
				{
					parserError("missing \"]\" in array expression");
					return null;
				}
				res = array;
				array.srcLength = s.nxtSym.sypos - array.srcStart;
			}
		}
		return res;
	}
	
	private Expr getOperand()
	{
		int op;
		Expr ret;
		ExUna nun;
		
		//unary operator
		if ((op = getUnaOperator()) != 0)
		{
			// The two decimal minimum values already have the signed result in the token.
			if (op == (S_ARI << 16 | A_MINUS) && has(S_NUM) && s.nxtSym.requiresMinus)
				return getOperandFragment();

			nun = new ExUna(op, curFID, s.nxtSym.syline, s.nxtSym.sycol);
			nun.srcStart = s.nxtSym.sypos;
			if ((nun.ex = getOperand()) == null)
				return null;
			nun.srcLength = s.nxtSym.sypos - nun.srcStart;
			return nun;
		}
		if (has(S_NUM) && s.nxtSym.requiresMinus)
		{
			parserError("integer literal too large");
			return null;
		}

		//get operand
		op = getPrePstOperator();
		ret = getOperandFragment();
		if (ret == null)
			return null;
		if (op != 0)
		{ //there is a pre-operator
			ret = new ExPrePst(ret, op, true, ret.fileID, ret.line, ret.col);
			if (getPrePstOperator() != 0)
			{
				parserError("prefix and postfix operator can not be combined");
				return null;
			}
		}
		else
		{ //no pre-operator, check if post-operator
			op = getPrePstOperator();
			if (op != 0)
				ret = new ExPrePst(ret, op, false, ret.fileID, ret.line, ret.col);
		}
		return ret;
	}
	
	private Expr getOperandClass()
	{
		ExClssMthdName ncl;
		
		ncl = new ExClssMthdName(curFID, s.nxtSym.syline, s.nxtSym.sycol);
		ncl.srcStart = s.nxtSym.sypos;
		if ((ncl.destType = typeRef(false, true)) == null)
		{
			parserError("error in type of class name for expression");
			return null;
		}
		ncl.srcLength = ncl.srcStart - s.nxtSym.sypos;
		return ncl;
	}
	
	private int getBinOperator()
	{
		int i;
		
		if (has(S_ASN) || has(S_ASK) || has(S_CMP) || has(S_BSH) || has(S_ASNARI) || has(S_ASNBSH) || (has(S_LOG) && !has(S_LOG, L_NOT)) || (has(S_ARI) && !has(S_ARI, A_CPL)))
		{
			i = (s.nxtSym.type << 16) | (s.nxtSym.par);
			accept();
			return i;
		}
		return 0;
	}
	
	private int getUnaOperator()
	{
		int i;
		
		if (has(S_LOG, L_NOT) || has(S_ARI, A_CPL) || has(S_ARI, A_PLUS) || has(S_ARI, A_MINUS))
		{
			i = (s.nxtSym.type << 16) | (s.nxtSym.par);
			accept();
			return i;
		}
		return 0;
	}
	
	private int getPrePstOperator()
	{
		int i;
		
		if (has(S_PFX))
		{
			i = (s.nxtSym.type << 16) | (s.nxtSym.par);
			accept();
			return i;
		}
		return 0;
	}
	
	private int getRank(int type, int par)
	{
		switch (type)
		{
			case S_ASN:
			case S_ASNARI:
			case S_ASNBSH:
				return 1;
			case S_ASK:
				return 2;
			case S_ARI:
				switch (par)
				{
					case A_OR:
						return 5;
					case A_XOR:
						return 6;
					case A_AND:
						return 7;
					case A_PLUS:
					case A_MINUS:
						return 11;
					case A_MUL:
					case A_DIV:
					case A_MOD:
						return 12;
				}
				return 0;
			case S_CMP:
				switch (par)
				{
					case C_EQ:
					case C_NE:
						return 8;
					case C_LW:
					case C_LE:
					case C_GE:
					case C_GT:
						return 9;
					case C_INOF:
						return 10;
				}
				return 0;
			case S_LOG:
				switch (par)
				{
					case L_OR:
						return 3;
					case L_AND:
						return 4;
				}
				return 0;
			case S_BSH:
				return 10;
		}
		//invalid operator
		return 0;
	}
	
	private boolean lowerPrio(int ra1, int ra2)
	{
		if (ra1 == 2)
			return true; //?: is right associative on right side
		if (ra1 != 1 || ra2 != 1)
			return ra1 < ra2;
		return true; //assign is right-associative
	}
	
	private Expr expr()
	{
		int op, opType, opPar, rank, syp;
		Expr ret;
		ExBin bin, tmpBn;
		ExChoose chs;
		
		syp = s.nxtSym.sypos;
		if ((ret = getOperand()) == null)
			return null;
		while ((op = getBinOperator()) != 0)
		{
			if (op != 0)
			{
				opType = op >>> 16;
				opPar = op & 0xFFFF;
				rank = getRank(opType, opPar);
				if (opType == S_ASK)
				{
					chs = new ExChoose(op, rank, curFID, s.nxtSym.syline, s.nxtSym.sycol);
					if ((chs.ce = expr()) == null)
						return null;
					if (!accept(S_DEL, D_COL))
					{
						parserError("missing colon in choose expression");
						return null;
					}
					bin = chs;
				}
				else
					bin = new ExBin(op, rank, curFID, s.nxtSym.syline, s.nxtSym.sycol);
				if (opType == S_CMP && opPar == C_INOF)
					bin.ri = getOperandClass();
				else
					bin.ri = getOperand();
				if (bin.ri == null)
				{
					parserError("missing operand after operator in expression");
					return null;
				}
				//pay attention to ranking
				if (ret instanceof ExBin)
				{
					tmpBn = (ExBin) ret;
					if (lowerPrio(tmpBn.rank, rank))
					{
						while ((tmpBn.ri instanceof ExBin) && lowerPrio(((ExBin) tmpBn.ri).rank, rank))
							tmpBn = (ExBin) tmpBn.ri;
						bin.le = tmpBn.ri;
						tmpBn.ri = bin;
					}
					else
					{ //lowest priority so far
						bin.le = ret;
						ret = bin;
					}
				}
				else
				{ //single operand so far
					bin.le = ret;
					ret = bin;
				}
			}
		}
		//expression complete
		ret.srcStart = syp;
		ret.srcLength = s.nxtSym.sypos - syp;
		return ret;
	}
}
