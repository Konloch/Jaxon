package kernel.display.text;

public class TM3Brush
{
	private byte _color;
	
	public TM3Brush()
	{
		setFg(TM3Color.GREY);
		setBg(TM3Color.BLACK);
	}
	
	public TM3Brush(byte fg, byte bg)
	{
		setFg(fg);
		setBg(bg);
	}
	
	@Inline
	public void set(byte fg, byte bg)
	{
		setFg(fg);
		setBg(bg);
	}
	
	@Inline
	public void setFg(byte fg)
	{
		this._color = TM3Color.setFg(this._color, fg);
	}
	
	@Inline
	public void setBg(byte bg)
	{
		this._color = TM3Color.setBg(this._color, bg);
	}
	
	@Inline
	public void setFgBright(boolean isBright)
	{
		this._color = TM3Color.setFgBright(this._color, isBright);
	}
	
	@Inline
	public void setBgBright(boolean isBright)
	{
		this._color = TM3Color.setBgBright(this._color, isBright);
	}
	
	@Inline
	public byte color()
	{
		return _color;
	}
	
	@Inline
	public void setColor(byte color)
	{
		this._color = color;
	}
}