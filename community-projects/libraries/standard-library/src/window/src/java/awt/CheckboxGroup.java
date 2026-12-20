package java.awt;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class CheckboxGroup
{
	private Checkbox selected;

	public Checkbox getSelectedCheckbox()
	{
		return selected;
	}

	public void setSelectedCheckbox(Checkbox checkbox)
	{
		if (checkbox != null && checkbox.getCheckboxGroup() != this)
			return;

		selected = checkbox;
	}
}
