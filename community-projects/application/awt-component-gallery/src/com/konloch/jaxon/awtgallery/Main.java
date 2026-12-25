package com.konloch.jaxon.awtgallery;

import java.awt.*;
import java.awt.event.*;
import java.platform.Platform;

/**
 * @author Konloch
 * @date 12/18/2026
 */
public class Main extends Panel implements ActionListener, ItemListener, AdjustmentListener
{
	@CompileTime
	private static final boolean LARGE = MAGIC.getPlatform().equals("windows") || MAGIC.getPlatform().equals("linux") ||
			MAGIC.getPlatform().equals("freebsd") || MAGIC.getPlatform().equals("macos") || MAGIC.getPlatform().equals("wasm32");
	@CompileTime
	private static final boolean DS = MAGIC.getPlatform().equals("nds");

	private static final String[] TITLES = {"Controls", "Lists", "Progress", "Dialogs", "Notes"};
	private static final String[] HEADINGS = {"Name", "SAMPLE MESSAGES", "RUN A SAMPLE JOB", "DIALOG EXAMPLES", "EDIT NOTES"};
	private static final String SAMPLE = "Jaxon field notes\n\n- Edit this line\n- Select a word\n- Add a line to scroll\n- Restore this sample";
	private static final String[] MESSAGES = {"Hello, world!", "Yo, world!", "Jaxon says hi.", "Native looks good.",
			"Click a row.", "Drag the thumb.", "Greetings!", "Java on a handheld.", "Mint or gold?", "One window.",
			"Try the D-pad.", "Welcome back."};
	private static final String[] NUMBERS = {"0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12",
			"13", "14", "15", "16", "17", "18", "19", "20", "21", "22", "23", "24", "25"};
	private static final String[] PERCENT = {"0%", "4%", "8%", "12%", "16%", "20%", "24%", "28%", "32%", "36%",
			"40%", "44%", "48%", "52%", "56%", "60%", "64%", "68%", "72%", "76%", "80%", "84%", "88%", "92%", "96%", "100%"};

	private final Button[] tabs = new Button[TITLES.length];
	private final Widget[] controls = new Widget[22];
	private final int[] pages = new int[controls.length];
	private final TextField name = new TextField("world", 14);
	private final char[] greeting = new char[22];
	private final CheckboxGroup group = new CheckboxGroup();
	private final Checkbox hello = new Checkbox("Hello", true, group), yo = new Checkbox("Yo", false, group);
	private final Checkbox upper = new Checkbox("", true);
	private final Scrollbar copies = new Scrollbar(Scrollbar.HORIZONTAL, 2, 1, 1, 4);
	private final Button say = new Button("SAY IT"), start = new Button("START"), reset = new Button("RESET");
	private final Button details = new Button("DETAILS"), info = new Button("SHOW MESSAGE");
	private final Button confirm = new Button("CONFIRM RESET"), summary = new Button("SHOW SELECTION");
	private final Button cancel = new Button("CANCEL"), accept = new Button("RESET");
	private final Dialog question = new Dialog("CONFIRM RESET", "Reset all demo widgets?", "This clears the sample output.", cancel, accept);
	private final Dialog help = new Dialog("ABOUT THIS GALLERY", "Five tabs, one Java window.", "Use arrows and Space or tap.", cancel, accept);
	private final Dialog job = new Dialog("JOB DETAILS", "25 samples, one every 200 ms.", "Dismiss to return to the job.", cancel, accept);
	private final List messages = new List(4);
	private final Choice order = new Choice();
	private final int[] indices = new int[12];
	private final Dialog selection = new Dialog("SELECTED MESSAGE", "", "Change this on the Lists tab.", cancel, accept);
	private final TextArea notes = new TextArea(SAMPLE, 5, 32, TextArea.SCROLLBARS_VERTICAL_ONLY);
	private final Button addLine = new Button("ADD LINE"), clear = new Button("CLEAR"), restore = new Button("RESTORE");
	private Dialog current;
	private int count, page, progress, lines = 2;
	private boolean running;
	private long stamp;
	private String output = "HELLO, WORLD!";

	public static void main(String[] args)
	{
		installTheme(Platform.getTheme());

		Frame window = new Frame("AWTGallery");
		Main gallery = new Main();
		gallery.setSurfaceSize(240, 160);
		gallery.setSize(LARGE ? 720 : 240, LARGE ? 480 : DS ? 320 : 160);
		window.add(gallery);
		window.pack();
		window.setVisible(true);
		window.run();
	}

	private static void installTheme(Theme theme)
	{
		Color ink = new Color(0x1B3444), paper = new Color(0xFAF0CD), white = new Color(0xFFF8E2);
		Color track = new Color(0x8DA69B);

		theme.setColor("foreground", ink);
		theme.setColor("background", white);
		theme.setColor("highlight", new Color(0x58CEAF));
		theme.setColor("pressedBackground", ink);
		theme.setColor("pressedForeground", white);
		theme.setColor("inactiveBackground", new Color(0xE7DFC5));
		theme.setColor("selectionBackground", new Color(0xC8E8E9));
		theme.setColor("selectionForeground", ink);
		theme.setColor("track", track);
		theme.setColor("thumb", new Color(0xFFE29B));
		theme.setColor("shadow", track);
		theme.setColor("titleBackground", ink);
		theme.setColor("titleForeground", white);
		theme.setColor("border", ink);
		theme.setColor("focus", ink);

		theme.setColor("java.awt.Panel.background", paper);
		theme.setColor("java.awt.Panel.titleForeground", paper);
		theme.setColor("java.awt.Label.background", paper);
		theme.setColor("java.awt.TextField.background", white);
		theme.setColor("java.awt.TextField.foreground", ink);
		theme.setColor("java.awt.TextField.caret", ink);
		theme.setInt("java.awt.TextField.padding", 4);
		theme.setColor("java.awt.TextArea.background", white);
		theme.setColor("java.awt.TextArea.foreground", ink);
		theme.setColor("java.awt.TextArea.caret", ink);
		theme.setInt("java.awt.TextArea.padding", 4);
		theme.setColor("java.awt.Dialog.background", paper);
		theme.setColor("java.awt.Panel.overlay", new Color(0xBABAA5));
		theme.setColor("java.awt.Panel.progressBackground", white);
	}

	public Main()
	{
		int left = 7;
		for (int i = 0; i < tabs.length; i++)
		{
			int width = TITLES[i].length() * 6 + 4;
			tabs[i] = new Button(TITLES[i]);
			tabs[i].setBounds(left, 21, width, 16);
			tabs[i].addActionListener(this);
			add(tabs[i]);
			left += width + 2;
		}

		put(0, name, 99, 42, 126, 13);
		name.addActionListener(this);
		put(0, new Label("Greeting"), 15, 58, 78, 12);
		put(0, hello, 99, 58, 51, 12);
		put(0, yo, 157, 58, 42, 12);
		put(0, new Label("Uppercase"), 15, 72, 78, 12);
		put(0, upper, 99, 72, 10, 12);
		put(0, new Label("Copies"), 15, 88, 78, 11);
		put(0, copies, 99, 88, 90, 11);
		put(0, say, 15, 113, 59, 15);
		say.setHighlighted(true);
		copies.addAdjustmentListener(this);

		order.add("Original");
		order.add("Name");
		order.add("Length");
		sort(1);
		put(1, messages, 15, 57, 210, 56);
		put(1, new Label("Sort by"), 15, 117, 60, 15);
		put(1, order, 79, 117, 146, 15);
		order.addItemListener(this);
		messages.addItemListener(this);

		put(2, start, 15, 117, 61, 15);
		put(2, reset, 85, 117, 61, 15);
		put(2, details, 155, 117, 70, 15);
		start.setHighlighted(true);

		put(3, info, 15, 60, 210, 15);
		put(3, confirm, 15, 82, 210, 15);
		put(3, summary, 15, 104, 210, 15);
		cancel.addActionListener(this);
		accept.addActionListener(this);
		accept.setHighlighted(true);

		put(4, notes, 15, 56, 210, 56);
		put(4, addLine, 15, 117, 61, 15);
		put(4, clear, 85, 117, 61, 15);
		put(4, restore, 155, 117, 70, 15);
		addLine.setHighlighted(true);
		notes.setCaretPosition(0);

		showPage(0);
		focus(say);
	}

	private void put(int page, Widget widget, int x, int y, int width, int height)
	{
		widget.setBounds(x, y, width, height);
		if (widget instanceof Button)
			((Button) widget).addActionListener(this);

		controls[count] = widget;
		pages[count++] = page;
		add(widget);
	}

	private void showPage(int index)
	{
		page = index;
		for (int i = 0; i < tabs.length; i++)
			tabs[i].setHighlighted(i == page);

		for (int i = 0; i < count; i++)
			controls[i].setVisible(pages[i] == page);

		focus(tabs[page]);
	}

	@Override
	protected void horizontal(int delta)
	{
		for (int i = 0; i < tabs.length; i++)
		{
			if (getFocusOwner() == tabs[i])
			{
				showPage((i + delta + tabs.length) % tabs.length);
				return;
			}
		}

		super.horizontal(delta);
	}

	private void sort(int selected)
	{
		int mode = order.getSelectedIndex();
		for (int i = 0; i < indices.length; i++)
		{
			int j = i;
			while (j > 0 && mode != 0)
			{
				String previous = MESSAGES[indices[j - 1]];
				int diff = mode == 1 ? previous.compareTo(MESSAGES[i]) : previous.length() - MESSAGES[i].length();
				if (diff <= 0)
					break;

				indices[j] = indices[j - 1];
				j--;
			}
			indices[j] = i;
		}

		messages.removeAll();

		for (int i = 0; i < indices.length; i++)
			messages.add(MESSAGES[indices[i]]);

		for (int i = 0; i < indices.length; i++)
			if (indices[i] == selected)
				messages.select(i);
	}

	@Override
	public void itemStateChanged(ItemEvent event)
	{
		if (event.getSource() == order)
			sort(indices[messages.getSelectedIndex()]);

		invalidate();
	}

	@Override
	public void adjustmentValueChanged(AdjustmentEvent event)
	{
		invalidate();
	}

	private void open(Dialog dialog)
	{
		current = dialog;
		accept.setLabel(dialog == question ? "RESET" : "OK");
		dialog.setBounds(20, 50, 200, 76);
		showDialog(dialog);
	}

	private void runJob(boolean active)
	{
		running = active;
		stamp = System.nanoTime();
		start.setLabel(active ? "PAUSE" : progress == 0 ? "START" : progress == 25 ? "REPLAY" : "RESUME");
	}

	private void resetAll()
	{
		name.setText("world");
		notes.setText(SAMPLE);
		notes.setCaretPosition(0);
		hello.setState(true);
		upper.setState(true);
		copies.setValue(2);
		lines = 0;
		order.select(0);
		sort(1);
		progress = 0;
		runJob(false);
		showPage(0);
	}

	private void sayGreeting()
	{
		String value = name.getText();
		if (value.length() == 0)
			value = "world";

		String prefix = hello.getState() ? "Hello, " : "Yo, ";
		int length = 0;
		for (int i = 0; i < prefix.length(); i++)
			greeting[length++] = prefix.charAt(i);

		int available = greeting.length - length - 1;
		boolean clipped = value.length() > available;
		int limit = clipped ? available - 3 : value.length();
		for (int i = 0; i < limit; i++)
			greeting[length++] = value.charAt(i);

		if (clipped)
		{
			greeting[length++] = '.';
			greeting[length++] = '.';
			greeting[length++] = '.';
		}

		greeting[length++] = '!';

		if (upper.getState())
		{
			for (int i = 0; i < length; i++)
				if (greeting[i] >= 'a' && greeting[i] <= 'z')
					greeting[i] = (char) (greeting[i] - 'a' + 'A');
		}

		int same = 0;
		while (same < length && same < output.length() && greeting[same] == output.charAt(same))
			same++;

		if (same != length || same != output.length())
			output = new String(greeting, 0, length);

		lines = copies.getValue();
		invalidate();
	}

	@Override
	public void actionPerformed(ActionEvent event)
	{
		Object source = event.getSource();
		for (int i = 0; i < tabs.length; i++)
		{
			if (source == tabs[i])
			{
				showPage(i);
				return;
			}
		}

		if (source == say || source == name)
			sayGreeting();
		else if (source == addLine)
			notes.append(notes.getTextLength() == 0 ? "- New note" : "\n- New note");
		else if (source == clear)
			notes.setText("");
		else if (source == restore)
		{
			notes.setText(SAMPLE);
			notes.setCaretPosition(0);
		}
		else if (source == start)
		{
			if (progress == 25)
				progress = 0;

			runJob(!running);
		}
		else if (source == reset)
		{
			progress = 0;
			runJob(false);
		}
		else if (source == details)
			open(job);
		else if (source == info)
			open(help);
		else if (source == confirm)
			open(question);
		else if (source == summary)
		{
			selection.setMessage(messages.getSelectedItem());
			open(selection);
		}
		else if (source == cancel || source == accept)
		{
			closeDialog();
			if (source == accept && current == question)
				resetAll();

			current = null;
		}
	}

	@Override
	protected void tick()
	{
		if (!running)
			return;

		long now = System.nanoTime();
		if (now - stamp < 200000000L)
			return;

		stamp = now;
		progress++;
		if (progress == 25)
			runJob(false);

		invalidate();
	}

	private void rect(Graphics g, Color color, int x, int y, int width, int height)
	{
		g.setColor(color);
		g.fillRect(x, y, width, height);
	}

	@Override
	protected void paintBackground(Graphics g)
	{
		Theme theme = getTheme();
		Color foreground = theme.getColor("foreground"), background = theme.getColor("background");
		Color title = theme.getColor("titleBackground"), highlight = theme.getColor("highlight");

		rect(g, title, 0, 0, 240, 160);
		rect(g, background, 3, 19, 234, 138);
		rect(g, highlight, 7, 5, 9, 9);
		rect(g, title, 8, 6, 7, 7);
		rect(g, highlight, 214, 8, 4, 4);
		rect(g, theme.getColor("thumb"), 221, 8, 4, 4);
		rect(g, background, 228, 8, 4, 4);
		g.setColor(theme.getColor("titleForeground"));
		g.drawString("AWTGallery", 21, 13);

		rect(g, theme.getColor("inactiveBackground"), 6, 140, 228, 12);

		if (isDialogOpen())
			rect(g, theme.getColor("overlay"), 6, 40, 228, 97);

		g.setColor(foreground);
		g.drawString(HEADINGS[page], 15, 51);

		if (isDialogOpen())
			g.drawString("Dialog open   Focus stays inside", 12, 149);
		else if (page == 0)
		{
			String hint = LARGE ? "Enter to say it   Tab to move" : "Action opens keys   Cancel closes";
			g.drawString(name.hasFocus() ? hint : "Edit your name and press SAY IT", 12, 149);
		}
		else if (page == 1)
		{
			g.drawString("Item", 12, 149);
			g.drawString(NUMBERS[messages.getSelectedIndex() + 1], 42, 149);
			g.drawString("of 12 selected", 60, 149);
		}
		else if (page == 2)
			g.drawString(running ? "Running sample job" : progress == 25 ? "Complete" : progress == 0 ? "Ready" : "Paused", 12, 149);
		else if (page == 3)
			g.drawString("Select a dialog to open", 12, 149);
		else if (notes.hasFocus())
			g.drawString(LARGE ? "Enter adds a line   Tab to leave" : "Action opens keys   Cancel exits", 12, 149);
		else
			g.drawString("Edit, select and scroll the text", 12, 149);

		if (page == 0)
		{
			g.drawString(NUMBERS[copies.getValue()], 207, 97);
			rect(g, theme.getColor("border"), 82, 105, 143, 31);
			rect(g, theme.getColor("selectionBackground"), 83, 106, 141, 29);
			g.setColor(theme.getColor("selectionForeground"));

			for (int i = 0; i < lines; i++)
				g.drawString(output, 88, 114 + i * 9);
		}
		else if (page == 2)
		{
			g.drawString("Rendering samples", 15, 70);
			g.drawString(PERCENT[progress], 201, 70);
			rect(g, theme.getColor("border"), 15, 77, 210, 12);
			rect(g, theme.getColor("progressBackground"), 16, 78, 208, 10);
			rect(g, highlight, 16, 78, progress * 208 / 25, 10);
			g.setColor(foreground);
			g.drawString(NUMBERS[progress], 15, 103);
			g.drawString("of 25 frames", 33, 103);
		}
	}
}
