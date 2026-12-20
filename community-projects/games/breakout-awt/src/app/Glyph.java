package app;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public enum Glyph
{
	A(0x25755),
	B(0x65656),
	C(0x74447),
	D(0x65556),
	E(0x74647),
	F(0x74644),
	G(0x74557),
	H(0x55755),
	I(0x72227),
	J(0x11152),
	K(0x55655),
	L(0x44447),
	M(0x57755),
	N(0x57775),
	O(0x75557),
	P(0x75744),
	Q(0x75573),
	R(0x75655),
	S(0x74717),
	T(0x72222),
	U(0x55557),
	V(0x55552),
	W(0x55775),
	X(0x55255),
	Y(0x55222),
	Z(0x71247),

	ZERO(0x75557),
	ONE(0x22222),
	TWO(0x71747),
	THREE(0x71717),
	FOUR(0x55711),
	FIVE(0x74717),
	SIX(0x74757),
	SEVEN(0x71111),
	EIGHT(0x75757),
	NINE(0x75717),

	SPACE(0);

	private static final Glyph[] glyphs = values();

	// Each hex digit holds one three-pixel row, starting at the top.
	public final int bits;

	Glyph(int bits)
	{
		this.bits = bits;
	}

	public static Glyph get(char character)
	{
		if (character >= 'A' && character <= 'Z')
			return glyphs[A.ordinal() + (character - 'A')];

		if (character >= '0' && character <= '9')
			return glyphs[ZERO.ordinal() + (character - '0')];

		return SPACE;
	}
}
