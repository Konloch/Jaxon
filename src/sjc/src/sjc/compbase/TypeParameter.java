package sjc.compbase;

public class TypeParameter extends Token
{
	public String name;
	public TypeRef bound, lower;
	TypeRef source;
	public Unit unit;
	public Mthd mthd;
	public int index, wildcard;
	boolean resolving;

	public TypeParameter(String name, TypeRef bound, int fid, int line, int col)
	{
		super(fid, line, col);
		this.name = name;
		this.bound = bound;
	}
}
