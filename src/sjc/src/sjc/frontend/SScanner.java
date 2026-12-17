/* Copyright (C) 2005, 2006, 2007, 2008, 2009, 2010, 2011, 2012 Stefan Frenz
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

package sjc.frontend;

import sjc.compbase.*;
import sjc.osio.TextPrinter;
import sjc.osio.TextReader;
import sjc.real.Decimal;

/**
 * SScanner: scanner for the SJava-language
 *
 * @author S. Frenz
 * @version 121017 allowed '$' for names
 * version 120227 cleaned up "package sjc." typo
 * version 110328 added check for int overflow
 * version 101203 added workaround for zero floating points with multiple zeros (avoid octal numbers here)
 * version 101110 added support for octal numbers
 * version 101027 added support for assign+shift, therefore introduced special assign+ari symbol-set
 * version 101021 added support for "assert"
 * version 100924 removed unneccessary check for triple-"-" and -"+"
 * version 100505 restructured getSym, adopted changed StringPool interface, optimized id/keyword scanning
 * version 091209 moved to frontend package and renamed to SScanner
 * version 091102 added support for sypos and lastSyposEnd
 * version 091018 optimized getSym(.)
 * version 090218 added support for "synchronized" and "volatile"
 * version 090207 added copyright notice
 * version 080925 better detection of invalid numbers
 * version 080603 added support for "throws"
 * version 080121 added support for "transient" modifier
 * version 080118 added support for "@interface" annotation declaration keyword and M_ANNO
 * version 071001 added support for "native" modifier
 * version 070823 changed detection of long-buffer-overflow for float/double
 * version 070808 added support for float and double
 * version 070114 reduced access level where possible
 * version 061126 added support for ?:-operator
 * version 060711 added support for '\0' character
 * version 060620 fixed getNumericExt
 * version 060607 initial version
 */

public class SScanner extends ScannerTokens
{
	
	//internally used categories of characters
	private final static int CCT_OTHER = 0;
	private final static int CCT_CTRL = 1; //' ' and below
	private final static int CCT_ALPHAEXT = 2; //'A'..'Z', 'a'..'z', '_', '$'
	private final static int CCT_BASEOP1 = 3; //'!', '"', '#', '%', '&', '''
	private final static int CCT_BASEOP2 = 4; //'(', ')', '*', '+', ',', '-', '.', '/'
	private final static int CCT_BASEOP3 = 5; //':', ';', '<', '=', '>', '?'
	
	public SScanSym nxtSym, lahSym; //next and lookahead symbol
	public int endOfLastSymbol; //position of end of last symbol in file
	private Context ctx; //calling java-compiler
	private TextReader r; //Input-Reader
	private int curFID; //current file-id
	private TextPrinter v; //for outputs
	private final StringPool sp; //Pool for strings
	private SScanSym l2aSym; //look-2-ahead symbol for internal recognition of identifier
	private final char[] chrBuf;
	private int bufLen;
	private int previewTokens;
	
	public SScanner()
	{
		sp = new StringPool();
		chrBuf = new char[MAX_SYMBOL_LENGTH + 1];
		nxtSym = new SScanSym();
		lahSym = new SScanSym();
		l2aSym = new SScanSym();
	}
	
	public void init(TextReader ir, int fid, Context ic)
	{
		r = ir;
		curFID = fid;
		ctx = ic;
		v = ctx.out;
		previewTokens = 0;
		nxtSym.type = RES;
		nxtSym.par = RES;
		lahSym.type = RES;
		lahSym.par = RES;
		l2aSym.type = RES;
		l2aSym.par = RES;
		next(); //initialize internal look-2-ahead
		next(); //initialize lookahead
		next(); //initialize next
	}

	// Speculative parsing uses a separate cursor. The original token stream stays intact.
	public void preview(SScanner source)
	{
		if (r == null)
			r = new TextReader();

		r.copyFrom(source.r);

		nxtSym.copyFrom(source.nxtSym);
		lahSym.copyFrom(source.lahSym);
		l2aSym.copyFrom(source.l2aSym);
		endOfLastSymbol = source.endOfLastSymbol;
		curFID = source.curFID;
		ctx = source.ctx;
		v = null;
		previewTokens = 4096;
	}
	
	public boolean next()
	{
		SScanSym dumSym;
		
		endOfLastSymbol = nxtSym.syposE;
		if (nxtSym.type == S_ERR || nxtSym.type == S_EOF)
			return false;

		if (previewTokens > 0 && --previewTokens == 0)
		{
			nxtSym.type = S_ERR;
			return false;
		}

		if (l2aSym.type == S_EOF)
		{
			if (lahSym.type == S_EOF)
			{
				nxtSym.type = S_EOF;
				return false;
			}
			dumSym = nxtSym;
			nxtSym = lahSym;
			lahSym = dumSym;
			lahSym.type = S_EOF;
			return true;
		}
		//exchange actual / next symbol if no error
		dumSym = nxtSym;
		nxtSym = lahSym;
		lahSym = l2aSym;
		l2aSym = dumSym;

		if (!getSym())
			return false;

		//check if square brackets open+close
		if (lahSym.type == S_ENC && lahSym.par == E_SO && l2aSym.type == S_ENC && l2aSym.par == E_SC)
		{
			lahSym.par = E_SOC;
			getSym();
			l2aSym.syposE = r.pos;
			return true;
		}
		//check if "@interface"
		if (lahSym.type == S_MOD && lahSym.par == M_ANNO && l2aSym.type == S_OKE && l2aSym.par == O_INTF)
		{
			lahSym.type = S_OKE;
			lahSym.par = O_ANDC;
			getSym();
			l2aSym.syposE = r.pos;
			return true;
		}
		//normal symbol
		l2aSym.syposE = r.pos;
		return true;
	}
	
	private boolean getSym()
	{
		boolean scanned = scanSymbol();

		if (r.invalidUTF8)
		{
			scannerError("invalid UTF-8 sequence in input");
			return false;
		}

		if (r.invalidEscape)
		{
			scannerError("invalid Unicode escape");
			return false;
		}

		return scanned;
	}

	private boolean scanSymbol()
	{
		l2aSym.type = RES;
		l2aSym.strBuf = null;
		l2aSym.requiresMinus = false;

		//evaluate next symbol
		while (!r.atEnd())
		{
			l2aSym.syline = r.line;
			l2aSym.sycol = r.col;
			l2aSym.sypos = r.pos;
			if (isNum(r.nextChar) || (r.nextChar == '.' && isNum(r.lookAhead)))
			{
				if (r.nextChar == '0' && (r.lookAhead == 'x' || r.lookAhead == 'X'))
				{
					r.readChar();
					r.readChar();
					if (!isAlphaNum(r.nextChar) && r.nextChar != '.')
					{
						scannerError("invalid number");
						return false;
					}
					return readNumValue(16);
				}

				if (r.nextChar == '0' && (r.lookAhead == 'b' || r.lookAhead == 'B'))
				{
					r.readChar();
					r.readChar();
					return readNumValue(2);
				}

				return readNumValue(r.nextChar == '0' && isNum(r.lookAhead) ? 8 : 10);
			}
			switch (getCharCat(r.nextChar))
			{
				case CCT_CTRL: //control
					switch (r.nextChar)
					{
						//separators
						case ' ':
						case '\t':
						case '\014':
						case '\r':
						case '\n':
							r.readChar();
							continue;
					}
					break;
				case CCT_ALPHAEXT: //identifier or keyword
					bufLen = 0;
					do
					{
						chrBuf[bufLen++] = r.nextChar;
						if (bufLen >= MAX_SYMBOL_LENGTH)
						{
							scannerError("too many characters for buffer");
							return false;
						}
						r.readChar();
					} while (isAlphaNum(r.nextChar) || r.nextChar == '_' || r.nextChar == '$');
					if (!checkKeyword(chrBuf, bufLen))
					{ //checkKeyword will set type and par
						l2aSym.strBuf = sp.getString(chrBuf, bufLen);
						l2aSym.type = S_ID;
					}
					return true;
				case CCT_BASEOP1: //'!', '"', '#', '%', '&', '''
					switch (r.nextChar)
					{
						case '"':
							r.readChar();
							bufLen = 0;
							while (!r.atEnd() && r.nextChar != '"')
							{
								chrBuf[bufLen] = readChValue();
								if (l2aSym.type == S_ERR)
									return false; //there were an error in readChValue
								bufLen++;
								if (bufLen > MAX_SYMBOL_LENGTH)
								{
									scannerError("too many characters for buffer");
									return false;
								}
							}
							if (r.nextChar != '"')
							{
								scannerError("not closed string-constant");
								return false;
							}
							r.readChar();
							l2aSym.strBuf = sp.getString(chrBuf, bufLen);
							l2aSym.type = S_SCT;
							l2aSym.par = RES;
							return true;
						case '\'':
							r.readChar();

							if (r.nextChar == '\'')
							{
								scannerError("empty character-constant");
								return false;
							}

							l2aSym.intBuf = readChValue();
							if (l2aSym.type == S_ERR)
								return false; //there were an error in readChValue
							if (r.nextChar != '\'')
							{
								scannerError("not closed character-constant");
								return false;
							}
							r.readChar();
							l2aSym.type = S_NUM;
							l2aSym.par = T_CHAR;
							return true;
						case '!':
							r.readChar();
							if (r.nextChar == '=')
							{ // "!=": unequal
								r.readChar();
								l2aSym.type = S_CMP;
								l2aSym.par = C_NE;
								return true;
							}
							// "!": logical not
							l2aSym.type = S_LOG;
							l2aSym.par = L_NOT;
							return true;
						case '&':
							r.readChar();
							if (r.nextChar == '&')
							{ // "&&": logical and
								r.readChar();
								l2aSym.type = S_LOG;
								l2aSym.par = L_AND;
								return true;
							}
							if (r.nextChar == '=')
							{ // "&=": arithmetic and + assign
								r.readChar();
								l2aSym.type = S_ASNARI;
								l2aSym.par = A_AND;
								return true;
							}
							// "&": arithmetic bitwise and
							l2aSym.type = S_ARI;
							l2aSym.par = A_AND;
							return true;
						case '%':
							r.readChar();
							if (r.nextChar == '=')
							{ // "%=": modulo + assign
								r.readChar();
								l2aSym.type = S_ASNARI;
								l2aSym.par = A_MOD;
								return true;
							}
							// "%": modulo
							l2aSym.type = S_ARI;
							l2aSym.par = A_MOD;
							return true;
					}
					break;
				case CCT_BASEOP2: //'(', ')', '*', '+', ',', '-', '.', '/'
					switch (r.nextChar)
					{
						case '(':
							r.readChar();
							l2aSym.type = S_ENC;
							l2aSym.par = E_RO;
							return true;
						case ')':
							r.readChar();
							l2aSym.type = S_ENC;
							l2aSym.par = E_RC;
							return true;
						case '.':
							r.readChar();
							l2aSym.type = S_DEL;

							if (r.nextChar == '.' && r.lookAhead == '.')
							{
								r.readChar();
								r.readChar();
								l2aSym.par = D_ELLIPSIS;
							}
							else
								l2aSym.par = D_DOT;

							return true;
						case ',':
							r.readChar();
							l2aSym.type = S_DEL;
							l2aSym.par = D_COM;
							return true;
						case '*':
							r.readChar();
							if (r.nextChar == '=')
							{ // "*=": multply + assign
								r.readChar();
								l2aSym.type = S_ASNARI;
								l2aSym.par = A_MUL;
								return true;
							}
							l2aSym.type = S_ARI;
							l2aSym.par = A_MUL;
							return true;
						case '+':
							r.readChar();
							if (r.nextChar == '+')
							{ // "++": prae- or postfix increase
								r.readChar();
								l2aSym.type = S_PFX;
								l2aSym.par = P_INC;
								return true;
							}
							if (r.nextChar == '=')
							{ // "+=": plus + assign
								r.readChar();
								l2aSym.type = S_ASNARI;
								l2aSym.par = A_PLUS;
								return true;
							}
							// "+": plus
							l2aSym.type = S_ARI;
							l2aSym.par = A_PLUS;
							return true;
						case '-':
							r.readChar();
							if (r.nextChar == '-')
							{ // "--": prae- or postfix decrease
								r.readChar();
								l2aSym.type = S_PFX;
								l2aSym.par = P_DEC;
								return true;
							}
							if (r.nextChar == '=')
							{ // "-=": minus + assign
								r.readChar();
								l2aSym.type = S_ASNARI;
								l2aSym.par = A_MINUS;
								return true;
							}
							// "-": minus
							l2aSym.type = S_ARI;
							l2aSym.par = A_MINUS;
							return true;
						case '/':
							r.readChar();
							if (r.nextChar == '/')
							{ // "//": comment rest of line
								while (!r.atEnd() && r.nextChar != '\r' && r.nextChar != '\n')
								{
									r.readChar();
								}
								continue;
							}
							else if (r.nextChar == '*')
							{ // "/*": start of comment
								r.readChar();
								while (!r.atEnd())
								{
									if (r.nextChar == '*' && r.lookAhead == '/')
										break; //leave while-loop
									r.readChar();
								}
								if (r.nextChar != '*' || r.lookAhead != '/')
								{
									scannerError("missing end of comment");
									return false;
								}
								r.readChar();
								r.readChar();
								continue;
							}
							if (r.nextChar == '=')
							{ // "/=": divide + assign
								r.readChar();
								l2aSym.type = S_ASNARI;
								l2aSym.par = A_DIV;
								return true;
							}
							// "/": divide
							l2aSym.type = S_ARI;
							l2aSym.par = A_DIV;
							return true;
					}
					break;
				case CCT_BASEOP3: //':', ';', '<', '=', '>', '?'
					switch (r.nextChar)
					{
						case ';':
							r.readChar();
							l2aSym.type = S_DEL;
							l2aSym.par = D_SEM;
							return true;
						case ':':
							r.readChar();
							l2aSym.type = S_DEL;
							l2aSym.par = D_COL;
							return true;
						case '?':
							r.readChar();
							l2aSym.type = S_ASK;
							l2aSym.par = RES;
							return true;
						case '=':
							r.readChar();
							if (r.nextChar == '=')
							{ // "==": equal to
								r.readChar();
								l2aSym.type = S_CMP;
								l2aSym.par = C_EQ;
								return true;
							}
							// "=": assignment
							l2aSym.type = S_ASN;
							l2aSym.par = RES;
							return true;
						case '>':
							r.readChar();
							if (r.nextChar == '=')
							{ // ">=": greater than or equal to
								r.readChar();
								l2aSym.type = S_CMP;
								l2aSym.par = C_GE;
								return true;
							}
							if (r.nextChar == '>')
							{ // ">>" so far
								r.readChar();
								if (r.nextChar == '>')
								{ // ">>>": shift right without sign
									r.readChar();
									if (r.nextChar == '=')
									{ // ">>>=: shift right without sign with assignment
										r.readChar();
										l2aSym.type = S_ASNBSH;
										l2aSym.par = B_SHRL;
										return true;
									}
									l2aSym.type = S_BSH;
									l2aSym.par = B_SHRL;
									return true;
								}
								if (r.nextChar == '=')
								{ // ">>=: shift right with assignment
									r.readChar();
									l2aSym.type = S_ASNBSH;
									l2aSym.par = B_SHRA;
									return true;
								}
								// ">>": shift right
								l2aSym.type = S_BSH;
								l2aSym.par = B_SHRA;
								return true;
							}
							// ">": greater than
							l2aSym.type = S_CMP;
							l2aSym.par = C_GT;
							return true;
						case '<':
							r.readChar();
							if (r.nextChar == '=')
							{ // "<=": lower than or equal to
								r.readChar();
								l2aSym.type = S_CMP;
								l2aSym.par = C_LE;
								return true;
							}
							if (r.nextChar == '<')
							{ // "<<" so far
								r.readChar();
								if (r.nextChar == '=')
								{ // "<<=": shift left with assignment
									r.readChar();
									l2aSym.type = S_ASNBSH;
									l2aSym.par = B_SHL;
									return true;
								}
								// "<<": shift left
								l2aSym.type = S_BSH;
								l2aSym.par = B_SHL;
								return true;
							}
							// "<": lower than
							l2aSym.type = S_CMP;
							l2aSym.par = C_LW;
							return true;
					}
					break;
			}
			//not done yet
			switch (r.nextChar)
			{
				case '{':
					r.readChar();
					l2aSym.type = S_ENC;
					l2aSym.par = E_BO;
					return true;
				case '}':
					r.readChar();
					l2aSym.type = S_ENC;
					l2aSym.par = E_BC;
					return true;
				case '[':
					r.readChar();
					l2aSym.type = S_ENC;
					l2aSym.par = E_SO;
					return true;
				case ']':
					r.readChar();
					l2aSym.type = S_ENC;
					l2aSym.par = E_SC;
					return true;
				case '^':
					r.readChar();
					if (r.nextChar == '=')
					{ // "^=": xor + assign
						r.readChar();
						l2aSym.type = S_ASNARI;
						l2aSym.par = A_XOR;
						return true;
					}
					l2aSym.type = S_ARI;
					l2aSym.par = A_XOR;
					return true;
				case '~':
					r.readChar();
					l2aSym.type = S_ARI;
					l2aSym.par = A_CPL;
					return true;
				case '|':
					r.readChar();
					if (r.nextChar == '|')
					{ // "||": logical or
						r.readChar();
						l2aSym.type = S_LOG;
						l2aSym.par = L_OR;
						return true;
					}
					if (r.nextChar == '=')
					{ // "|=": arithmetic or + assign
						r.readChar();
						l2aSym.type = S_ASNARI;
						l2aSym.par = A_OR;
						return true;
					}
					// "|": arithmetic bitwise or
					l2aSym.type = S_ARI;
					l2aSym.par = A_OR;
					return true;
				case '@':
					r.readChar();
					l2aSym.type = S_MOD;
					l2aSym.par = M_ANNO;
					return true;
			}
			//invalid character in input
			scannerError("invalid character in input");
			return false;
		}
		//no valid next symbol
		l2aSym.type = S_EOF;
		l2aSym.par = RES;
		return false;
	}
	
	private void scannerError(String msg)
	{
		l2aSym.type = S_ERR;

		if (v == null)
			return;

		ctx.printPos(curFID, l2aSym.syline, l2aSym.sycol);
		v.print(": scanner-error: ");
		v.println(msg);
	}
	
	/*
  Char  Dec | Char  Dec | Char Dec
  --------------------------------
  (sp)   32 | @      64 | `     96
  !      33 | A      65 | a     97
  "      34 | B      66 | b     98
  #      35 | C      67 | c     99
  $      36 | D      68 | d    100
  %      37 | E      69 | e    101
  &      38 | F      70 | f    102
  '      39 | G      71 | g    103
  (      40 | H      72 | h    104
  )      41 | I      73 | i    105
  *      42 | J      74 | j    106
  +      43 | K      75 | k    107
  ,      44 | L      76 | l    108
  -      45 | M      77 | m    109
  .      46 | N      78 | n    110
  /      47 | O      79 | o    111
  0      48 | P      80 | p    112
  1      49 | Q      81 | q    113
  2      50 | R      82 | r    114
  3      51 | S      83 | s    115
  4      52 | T      84 | t    116
  5      53 | U      85 | u    117
  6      54 | V      86 | v    118
  7      55 | W      87 | w    119
  8      56 | X      88 | x    120
  9      57 | Y      89 | y    121
  :      58 | Z      90 | z    122
  ;      59 | [      91 | {    123
  <      60 | \      92 | |    124
  =      61 | ]      93 | }    125
  >      62 | ^      94 | ~    126
  ?      63 | _      95 | (dl) 127
	private final static int CCT_OTHER    = 0;
	private final static int CCT_CTRL     = 1; //' ' and below
	private final static int CCT_ALPHAEXT = 2; //'A'..'Z', 'a'..'z', '_', '$'
	private final static int CCT_BASEOP1  = 3; //'!', '"', '#', '%', '&', '''
	private final static int CCT_BASEOP2  = 4; //'(', ')', '*', '+', ',', '-', '.', '/'
	private final static int CCT_BASEOP3  = 5; //':', ';', '<', '=', '>', '?'
	 */
	private int getCharCat(char c)
	{
		if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || c == '_' || c == '$')
			return CCT_ALPHAEXT;
		if (c <= ' ')
			return CCT_CTRL;
		if (c <= '/')
		{
			if (c <= '\'')
				return CCT_BASEOP1;
			return CCT_BASEOP2;
		}
		if (c >= ':')
			return CCT_BASEOP3;
		return CCT_OTHER;
	}
	
	private boolean isAlphaExt(char c)
	{
		if (c >= 'a' && c <= 'z')
			return true;
		if (c >= 'A' && c <= 'Z')
			return true;
		return c == '_' || c == '$';
	}
	
	private boolean isNum(char c)
	{
		return c >= '0' && c <= '9';
	}
	
	private boolean isAlphaNum(char c)
	{
		if (c >= '0' && c <= '9')
			return true;
		if (c >= 'a' && c <= 'z')
			return true;
		return c >= 'A' && c <= 'Z';
	}
	
	private boolean checkKeyword(char[] buf, int len)
	{
		switch (len)
		{
			case 2:
				if (equalTo(buf, "if"))
				{
					l2aSym.type = S_FLC;
					l2aSym.par = F_IF;
					return true;
				}
				if (equalTo(buf, "do"))
				{
					l2aSym.type = S_FLC;
					l2aSym.par = F_DO;
					return true;
				}
				break;
			case 3:
				if (equalTo(buf, "int"))
				{
					l2aSym.type = S_TYP;
					l2aSym.par = T_INT;
					return true;
				}
				if (equalTo(buf, "new"))
				{
					l2aSym.type = S_OKE;
					l2aSym.par = O_NEW;
					return true;
				}
				if (equalTo(buf, "for"))
				{
					l2aSym.type = S_FLC;
					l2aSym.par = F_FOR;
					return true;
				}
				if (equalTo(buf, "try"))
				{
					l2aSym.type = S_FLC;
					l2aSym.par = F_TRY;
					return true;
				}
				break;
			case 4:
				if (equalTo(buf, "enum"))
				{
					l2aSym.type = S_OKE;
					l2aSym.par = O_ENUM;
					return true;
				}

				if (equalTo(buf, "else"))
				{
					l2aSym.type = S_FLC;
					l2aSym.par = F_ELSE;
					return true;
				}
				if (equalTo(buf, "null"))
				{
					l2aSym.type = S_NUM;
					l2aSym.par = T_NULL;
					return true;
				}
				if (equalTo(buf, "true"))
				{
					l2aSym.type = S_NUM;
					l2aSym.par = T_BOOL;
					l2aSym.intBuf = 1;
					return true;
				}
				if (equalTo(buf, "byte"))
				{
					l2aSym.type = S_TYP;
					l2aSym.par = T_BYTE;
					return true;
				}
				if (equalTo(buf, "long"))
				{
					l2aSym.type = S_TYP;
					l2aSym.par = T_LONG;
					return true;
				}
				if (equalTo(buf, "char"))
				{
					l2aSym.type = S_TYP;
					l2aSym.par = T_CHAR;
					return true;
				}
				if (equalTo(buf, "case"))
				{
					l2aSym.type = S_FLC;
					l2aSym.par = F_CASE;
					return true;
				}
				if (equalTo(buf, "void"))
				{
					l2aSym.type = S_OKE;
					l2aSym.par = O_VOID;
					return true;
				}
				break;
			case 5:
				if (equalTo(buf, "false"))
				{
					l2aSym.type = S_NUM;
					l2aSym.par = T_BOOL;
					l2aSym.intBuf = 0;
					return true;
				}
				if (equalTo(buf, "while"))
				{
					l2aSym.type = S_FLC;
					l2aSym.par = F_WHILE;
					return true;
				}
				if (equalTo(buf, "short"))
				{
					l2aSym.type = S_TYP;
					l2aSym.par = T_SHRT;
					return true;
				}
				if (equalTo(buf, "final"))
				{
					l2aSym.type = S_MOD;
					l2aSym.par = M_FIN;
					return true;
				}
				if (equalTo(buf, "break"))
				{
					l2aSym.type = S_FLC;
					l2aSym.par = F_BRK;
					return true;
				}
				if (equalTo(buf, "class"))
				{
					l2aSym.type = S_OKE;
					l2aSym.par = O_CLSS;
					return true;
				}
				if (equalTo(buf, "float"))
				{
					l2aSym.type = S_TYP;
					l2aSym.par = T_FLT;
					return true;
				}
				if (equalTo(buf, "catch"))
				{
					l2aSym.type = S_FLC;
					l2aSym.par = F_CATCH;
					return true;
				}
				if (equalTo(buf, "throw"))
				{
					l2aSym.type = S_FLC;
					l2aSym.par = F_THROW;
					return true;
				}
				break;
			case 6:
				if (equalTo(buf, "public"))
				{
					l2aSym.type = S_MOD;
					l2aSym.par = M_PUB;
					return true;
				}
				if (equalTo(buf, "static"))
				{
					l2aSym.type = S_MOD;
					l2aSym.par = M_STAT;
					return true;
				}
				if (equalTo(buf, "native"))
				{
					l2aSym.type = S_MOD;
					l2aSym.par = M_NAT;
					return true;
				}
				if (equalTo(buf, "switch"))
				{
					l2aSym.type = S_FLC;
					l2aSym.par = F_SWTCH;
					return true;
				}
				if (equalTo(buf, "return"))
				{
					l2aSym.type = S_FLC;
					l2aSym.par = F_RET;
					return true;
				}
				if (equalTo(buf, "import"))
				{
					l2aSym.type = S_OKE;
					l2aSym.par = O_IMPT;
					return true;
				}
				if (equalTo(buf, "double"))
				{
					l2aSym.type = S_TYP;
					l2aSym.par = T_DBL;
					return true;
				}
				if (equalTo(buf, "throws"))
				{
					l2aSym.type = S_FLC;
					l2aSym.par = F_THRWS;
					return true;
				}
				if (equalTo(buf, "assert"))
				{
					l2aSym.type = S_FLC;
					l2aSym.par = F_ASSRT;
					return true;
				}
				break;
			case 7:
				if (equalTo(buf, "private"))
				{
					l2aSym.type = S_MOD;
					l2aSym.par = M_PRIV;
					return true;
				}
				if (equalTo(buf, "boolean"))
				{
					l2aSym.type = S_TYP;
					l2aSym.par = T_BOOL;
					return true;
				}
				if (equalTo(buf, "default"))
				{
					l2aSym.type = S_FLC;
					l2aSym.par = F_DFLT;
					return true;
				}
				if (equalTo(buf, "package"))
				{
					l2aSym.type = S_OKE;
					l2aSym.par = O_PACK;
					return true;
				}
				if (equalTo(buf, "extends"))
				{
					l2aSym.type = S_OKE;
					l2aSym.par = O_EXTS;
					return true;
				}
				if (equalTo(buf, "finally"))
				{
					l2aSym.type = S_FLC;
					l2aSym.par = F_FIN;
					return true;
				}
				break;
			case 8:
				if (equalTo(buf, "abstract"))
				{
					l2aSym.type = S_MOD;
					l2aSym.par = M_ABSTR;
					return true;
				}
				if (equalTo(buf, "continue"))
				{
					l2aSym.type = S_FLC;
					l2aSym.par = F_CNT;
					return true;
				}
				if (equalTo(buf, "volatile"))
				{
					l2aSym.type = S_MOD;
					l2aSym.par = M_VOLAT;
					return true;
				}
				break;
			case 9:
				if (equalTo(buf, "protected"))
				{
					l2aSym.type = S_MOD;
					l2aSym.par = M_PROT;
					return true;
				}
				if (equalTo(buf, "interface"))
				{
					l2aSym.type = S_OKE;
					l2aSym.par = O_INTF;
					return true;
				}
				if (equalTo(buf, "transient"))
				{
					l2aSym.type = S_MOD;
					l2aSym.par = M_TRANS;
					return true;
				}
				break;
			case 10:
				if (equalTo(buf, "instanceof"))
				{
					l2aSym.type = S_CMP;
					l2aSym.par = C_INOF;
					return true;
				}
				if (equalTo(buf, "implements"))
				{
					l2aSym.type = S_OKE;
					l2aSym.par = O_IMPL;
					return true;
				}
				break;
			case 12:
				if (equalTo(buf, "synchronized"))
				{
					l2aSym.type = S_MOD;
					l2aSym.par = M_SYNC;
					return true;
				}
				break;
		}
		return false;
	}
	
	private int getNumericExt(char c, int base)
	{ //valid values for base: 10..26
		if (c >= '0' && c <= '9')
			return c - '0';
		if (c >= 'A' && c <= 'A' + (char) (base - 10))
			return (c - 'A') + 10;
		if (c >= 'a' && c <= 'a' + (char) (base - 10))
			return (c - 'a') + 10;
		return -1;
	}
	
	private boolean isFloatingDigit(char c, boolean hex)
	{
		return isNum(c) || hex && (c >= 'a' && c <= 'f' || c >= 'A' && c <= 'F');
	}

	private boolean readNumValue(int base)
	{
		l2aSym.type = S_NUM;

		if (base != 2)
		{
			// Leading zeroes do not make a decimal floating point literal octal.
			boolean hex = base == 16;

			int end = r.pos;
			while (end < r.data.length && isFloatingDigit((char) r.data[end], hex))
				end++;

			if (end < r.data.length)
			{
				char next = (char) r.data[end];

				if (next == '\\' && r.javaSource)
				{
					TextReader number = new TextReader();
					number.copyFrom(r);

					while (isFloatingDigit(number.nextChar, hex))
						number.readChar();

					next = number.nextChar;
				}

				if (next == '.' || (hex ? next == 'p' || next == 'P' : next == 'e' || next == 'E' || next == 'f' || next == 'F' || next == 'd' || next == 'D'))
					return readFloatingPoint(hex);
			}
		}

		boolean didRead = false;
		int nv;
		long buf = 0L, lb = base;
		while (r.nextChar != '\0' && (nv = getNumericExt(r.nextChar, base)) >= 0 && nv < base)
		{
			// Check before multiplying. An overflowing result can still exceed the previous value.
			if (base == 10 ? buf < 0 || buf > 1844674407370955161L || buf == 1844674407370955161L && nv > 5 :
					(buf >>> (base == 16 ? 60 : base == 8 ? 61 : 63)) != 0)
			{
				scannerError("constant value too big for long-buffer");
				return false;
			}

			buf = buf * lb + (long) nv;
			r.readChar();
			didRead = true;
		}

		if (!didRead)
		{
			scannerError("invalid character for value");
			return false;
		}

		if (r.nextChar == 'l' || r.nextChar == 'L')
		{
			if (r.javaSource && base == 10 && buf < 0)
			{
				if (buf != Long.MIN_VALUE)
				{
					scannerError("constant too big for long");
					return false;
				}

				l2aSym.requiresMinus = true;
			}

			r.readChar();
			l2aSym.par = T_LONG;
			l2aSym.longBuf = buf;
			return true;
		}

		if (isNum(r.nextChar) || !r.javaSource && isAlphaExt(r.nextChar))
		{
			scannerError("invalid constant value");
			return false;
		}

		if ((base == 10 && (buf & 0xFFFFFFFF80000000L) != 0L && buf != 0x0000000080000000L) || (buf & 0xFFFFFFFF00000000L) != 0L)
		{
			scannerError("constant too big for int");
			return false;
		}

		l2aSym.par = T_INT;
		l2aSym.intBuf = (int) buf;
		l2aSym.requiresMinus = r.javaSource && base == 10 && buf == 0x80000000L;
		return true;
	}

	private boolean readFloatingPoint(boolean hex)
	{
		Decimal number = new Decimal();

		boolean didRead = false;
		while (isFloatingDigit(r.nextChar, hex))
		{
			number.append(getNumericExt(r.nextChar, 16), hex);
			r.readChar();
			didRead = true;
		}

		int exp = 0;

		if (r.nextChar == '.')
		{
			r.readChar();

			while (isFloatingDigit(r.nextChar, hex))
			{
				number.append(getNumericExt(r.nextChar, 16), hex);
				exp -= hex ? 4 : 1;
				r.readChar();
				didRead = true;
			}
		}

		if (!didRead || hex && r.nextChar != 'p' && r.nextChar != 'P')
		{
			scannerError("invalid floating-point literal");
			return false;
		}

		if (hex || r.nextChar == 'e' || r.nextChar == 'E')
		{
			r.readChar();
			boolean negative = r.nextChar == '-';

			if (negative || r.nextChar == '+')
				r.readChar();

			if (!isNum(r.nextChar))
			{
				scannerError("missing exponent digits");
				return false;
			}

			int exponent = 0;
			while (isNum(r.nextChar))
			{
				if (exponent < 100000000)
					exponent = exponent * 10 + (r.nextChar - '0');

				r.readChar();
			}

			exp += negative ? -exponent : exponent;
		}

		boolean single = r.nextChar == 'f' || r.nextChar == 'F';

		if (single || r.nextChar == 'd' || r.nextChar == 'D')
			r.readChar();

		if (isAlphaExt(r.nextChar))
		{
			scannerError("invalid constant value");
			return false;
		}

		boolean zero = number.isZero();
		long bits = number.bits(exp, single, hex);

		if (bits == 0L && !zero || bits == Decimal.infinity(single))
		{
			scannerError("floating-point value out of range");
			return false;
		}

		if (single)
		{
			l2aSym.par = T_FLT;
			l2aSym.intBuf = (int) bits;
		}
		else
		{
			l2aSym.par = T_DBL;
			l2aSym.longBuf = bits;
		}

		return true;
	}

	private char readChValue()
	{
		int iv;
		char cv;
		
		cv = r.nextChar;

		if (r.atEnd() || cv == '\r' || cv == '\n' || !r.javaSource && cv < ' ')
		{
			scannerError("control-character inside symbol");
			return '#';
		}

		if (r.nextChar != '\\')
		{
			r.readChar();
			return cv;
		}

		r.readChar();

		if (r.nextChar >= '0' && r.nextChar <= '7')
		{
			// Only a leading 0 through 3 permits a third octal digit.
			iv = 0;
			int remaining = r.nextChar <= '3' ? 3 : 2;
			while (remaining > 0 && r.nextChar >= '0' && r.nextChar <= '7')
			{
				iv = (iv << 3) | (r.nextChar - '0');
				r.readChar();
				remaining--;
			}

			return (char) iv;
		}

		switch (r.nextChar)
		{
			case '"':
				r.readChar();
				return '"';
			case 'b':
				r.readChar();
				return '\b';
			case 'f':
				r.readChar();
				return '\014';
			case 'n':
				r.readChar();
				return '\n';
			case 'r':
				r.readChar();
				return '\r';
			case 's':
				r.readChar();
				return ' ';
			case 't':
				r.readChar();
				return '\t';
			case '\\':
				r.readChar();
				return '\\';
			case '\'':
				r.readChar();
				return '\'';
			case 'u':
				if (r.javaSource)
					break;

				r.readChar();
				iv = getNumericExt(r.nextChar, 16) << 12;
				r.readChar();
				iv = iv | getNumericExt(r.nextChar, 16) << 8;
				r.readChar();
				iv = iv | getNumericExt(r.nextChar, 16) << 4;
				r.readChar();
				iv = iv | getNumericExt(r.nextChar, 16);
				r.readChar();
				if (iv == -1)
				{
					scannerError("invalid unicode-escape-sequence");
					return '#';
				}
				return (char) iv;
		}
		scannerError("unknown escape-sequence in character");
		return '#';
	}
	
	private boolean equalTo(char[] buf, String to)
	{
		int i;
		
		//length checked already, else: if (to.length()!=len) return false; //not the same length
		for (i = to.length() - 1; i >= 0; i--)
			if (buf[i] != to.charAt(i))
				return false; //different character
		return true;
	}
}
