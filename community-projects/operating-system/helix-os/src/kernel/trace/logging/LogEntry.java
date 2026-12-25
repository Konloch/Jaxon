package kernel.trace.logging;

public class LogEntry
{
	private String _message;
	private String _category;
	private String _timeHMS;
	private byte _priority;
	
	public LogEntry(String category, String message, byte priority, String time_HMS)
	{
		this._category = category;
		this._message = message;
		this._priority = priority;
		this._timeHMS = time_HMS;
	}
	
	@Inline
	public String category()
	{
		return _category;
	}
	
	@Inline
	public String message()
	{
		return _message;
	}
	
	@Inline
	public byte priority()
	{
		return _priority;
	}
	
	@Inline
	public String priorityString()
	{
		switch (_priority)
		{
			case Logger.NONE:
				return "NONE";
			case Logger.TRACE:
				return "TRACE";
			case Logger.INFO:
				return "INFO";
			case Logger.WARNING:
				return "WARNING";
			case Logger.ERROR:
				return "ERROR";
			case Logger.FATAL:
				return "FATAL";
			default:
				return "UNKNOWN";
		}
	}
	
	@Inline
	public String timeHMS()
	{
		return _timeHMS;
	}
	
	@Inline
	public void setCategory(String category)
	{
		this._category = category;
	}
	
	@Inline
	public void setMessage(String message)
	{
		this._message = message;
	}
	
	@Inline
	public void setPriority(byte priority)
	{
		this._priority = priority;
	}
	
	@Inline
	public void setTimeHMS(String time_HMS)
	{
		this._timeHMS = time_HMS;
	}
}
