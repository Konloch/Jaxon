package java.awt;

import java.awt.event.ItemListener;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public interface ItemSelectable
{
	Object[] getSelectedObjects();
	void addItemListener(ItemListener listener);
	void removeItemListener(ItemListener listener);
}
