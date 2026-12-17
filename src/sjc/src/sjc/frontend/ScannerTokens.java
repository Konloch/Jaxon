/*
 * Copyright (C) 2005, 2006, 2007, 2008, 2009, 2010, 2011, 2012 Stefan Frenz
 * Copyright (C) 2026 Konloch
 *
 * This file is part of Jaxon's fork of SJC
 * (Small Java Compiler).
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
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

package sjc.frontend;

import sjc.compbase.Modifier;
import sjc.compbase.Ops;
import sjc.compbase.StdTypes;

public abstract class ScannerTokens
{
	public final static int MAX_SYMBOL_LENGTH = 255;
	public final static int RES = 0;
	
	//symbols and symbol-sets
	public final static int S_ERR = -2; //error in symbol
	public final static int S_EOF = -1; //end of input-file reached
	public final static int S_ID = 1; //identifier
	public final static int S_NUM = 2; //numeric value (subtypes from S_TYP)
	public final static int S_SCT = 3; //string-constants
	public final static int S_MOD = 4; //modifiers
	public final static int S_FLC = 5; //flow-control in statement
	public final static int S_OKE = 6; //other keywords
	public final static int S_TYP = 7; //standard-types (subtypes also for S_NUM)
	public final static int S_DEL = 8; //delimiter
	public final static int S_ENC = 9; //enclosure-characters
	public final static int S_ASK = 10; //choose-operator "?"
	public final static int S_ASN = Ops.S_ASN; //assignment (pure, see S_ASNARI and S_ASNBSH)
	public final static int S_PFX = Ops.S_PFX; //prefix and postfix
	public final static int S_CMP = Ops.S_CMP; //compares
	public final static int S_ARI = Ops.S_ARI; //arithmetic operators
	public final static int S_BSH = Ops.S_BSH; //bitshift operators
	public final static int S_LOG = Ops.S_LOG; //logical operators
	public final static int S_ASNARI = Ops.S_ASNARI; //assignment with implicit arithmentic operation
	public final static int S_ASNBSH = Ops.S_ASNBSH; //assignment with implicit bitshift operation
	
	//types for set MOD, bitfields (used in Parser)
	public final static int M_PUB = Modifier.M_PUB;   //"public"
	public final static int M_PROT = Modifier.M_PROT;  //"public"
	public final static int M_PRIV = Modifier.M_PRIV;  //"private"
	public final static int M_FIN = Modifier.M_FIN;   //"final"
	public final static int M_STAT = Modifier.M_STAT;  //"static"
	public final static int M_ABSTR = Modifier.M_ABSTR; //"abstract"
	public final static int M_NAT = Modifier.M_NAT;   //"native"
	public final static int M_TRANS = Modifier.M_TRANS; //"transient"
	public final static int M_ANNO = Modifier.M_ANNO;  //annotation "@"
	public final static int M_SYNC = Modifier.M_SYNC;  //"synchronized"
	public final static int M_VOLAT = Modifier.M_VOLAT; //"volatile"
	//types for set TYP
	public final static int T_BYTE = StdTypes.T_BYTE; //"byte"
	public final static int T_SHRT = StdTypes.T_SHRT; //"short"
	public final static int T_INT = StdTypes.T_INT;  //"int"
	public final static int T_LONG = StdTypes.T_LONG; //"long"
	public final static int T_FLT = StdTypes.T_FLT;  //"float"
	public final static int T_DBL = StdTypes.T_DBL;  //"double"
	public final static int T_CHAR = StdTypes.T_CHAR; //"char"
	public final static int T_BOOL = StdTypes.T_BOOL; //"boolean"
	public final static int T_NULL = StdTypes.T_NULL; //null-type
	//types for set FLC
	public final static int F_IF = 1; //"if"
	public final static int F_ELSE = 2; //"else"
	public final static int F_FOR = 3; //"for"
	public final static int F_WHILE = 4; //"while"
	public final static int F_DO = 5; //"do"
	public final static int F_SWTCH = 6; //"switch"
	public final static int F_CASE = 7; //"case"
	public final static int F_DFLT = 8; //"default"
	public final static int F_RET = 9; //"return"
	public final static int F_BRK = 10; //"break"
	public final static int F_CNT = 11; //"continue"
	public final static int F_TRY = 12; //"try"
	public final static int F_CATCH = 13; //"catch"
	public final static int F_FIN = 14; //"finally"
	public final static int F_THROW = 15; //"throw"
	public final static int F_THRWS = 16; //"throws"
	public final static int F_ASSRT = 17; //"assert"
	//type for set OKE
	public final static int O_NEW = 1; //"new"
	public final static int O_VOID = 2; //"void"
	public final static int O_PACK = 3; //"package"
	public final static int O_IMPT = 4; //"import"
	public final static int O_CLSS = 5; //"class"
	public final static int O_INTF = 6; //"interface"
	public final static int O_EXTS = 7; //"extends"
	public final static int O_IMPL = 8; //"implements"
	public final static int O_ANDC = 9; //annotation "@interface"
	public final static int O_ENUM = 10; //"enum"
	//types for set DEL
	public final static int D_SEM = 1; //";"
	public final static int D_COL = 2; //":"
	public final static int D_COM = 3; //","
	public final static int D_DOT = 4; //"."
	public final static int D_ELLIPSIS = 5; //"..."
	//types for set CMP
	public final static int C_LW = Ops.C_LW; //"<"
	public final static int C_LE = Ops.C_LE; //"<="
	public final static int C_EQ = Ops.C_EQ; //"=="
	public final static int C_GE = Ops.C_GE; //">="
	public final static int C_GT = Ops.C_GT; //">"
	public final static int C_NE = Ops.C_NE; //"!="
	public final static int C_INOF = Ops.C_INOF; //"instanceof"
	//types for set ARI
	public final static int A_AND = Ops.A_AND;   //"&"
	public final static int A_OR = Ops.A_OR;    //"|"
	public final static int A_XOR = Ops.A_XOR;   //"^"
	public final static int A_CPL = Ops.A_CPL;   //"~"
	public final static int A_PLUS = Ops.A_PLUS;  //"+"
	public final static int A_MINUS = Ops.A_MINUS; //"-"
	public final static int A_MUL = Ops.A_MUL;   //"*" (also used in import-statement as wildcard)
	public final static int A_DIV = Ops.A_DIV;   //"/"
	public final static int A_MOD = Ops.A_MOD;   //"%"
	//types for PFX                   
	public final static int P_INC = Ops.P_INC; //"++"
	public final static int P_DEC = Ops.P_DEC; //"--"
	//types for set BSH
	public final static int B_SHL = Ops.B_SHL;  //"<<"
	public final static int B_SHRL = Ops.B_SHRL; //">>>"
	public final static int B_SHRA = Ops.B_SHRA; //">>"
	//types for set LOG
	public final static int L_NOT = Ops.L_NOT; //"!"
	public final static int L_AND = Ops.L_AND; //"&&"
	public final static int L_OR = Ops.L_OR;  //"||"
	//types for set ENC
	public final static int E_RO = 1; //"(" round open
	public final static int E_RC = 2; //")" round close
	public final static int E_BO = 3; //"{" bracket open
	public final static int E_BC = 4; //"}" bracket close
	public final static int E_SO = 5; //"[" squared bracket open
	public final static int E_SC = 6; //"]" squared bracket close
	public final static int E_SOC = 7; //"[]" squared brackets open and close
}
