package com.chatboxcontroller;

import java.util.function.Consumer;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetPositionMode;
import net.runelite.api.widgets.WidgetSizeMode;

/**
 * Keeps an empty band at the top of the chat messages area by moving the top of the message area and its scrollbar
 * down and shrinking them by the same amount. Before every frame is drawn it re-reads the widgets, so a reload by the
 * game or a change by another plugin is never stacked on top of its own change, and never shows for a frame.
 * <p>
 * Choice: restore() leaves a widget alone when it already holds its base values, so a pad of 0 costs nothing.
 */
final class ChatSpace
{
	static final int LINE_HEIGHT = 14;
	/** Two whole lines: the least the message area keeps. */
	static final int MIN_VISIBLE = 2 * LINE_HEIGHT + 2;

	enum Layout
	{
		FIXED, RESIZABLE_CLASSIC, RESIZABLE_MODERN
	}

	/** What the plugin knows about one widget. */
	private static final class Slot
	{
		private final int id;
		private Widget widget;
		private int baseY;
		private int baseHeight;
		private boolean applied;
		private int appliedY;
		private int appliedHeight;

		private Slot(int id)
		{
			this.id = id;
		}

		private void forget()
		{
			widget = null;
			applied = false;
		}
	}

	private final Client client;
	/** Where each change is told, for a developer-mode client; a no-op otherwise. */
	private final Consumer<String> trace;
	private final Slot[] slots =
	{
		new Slot(InterfaceID.Chatbox.SCROLLAREA),
		new Slot(InterfaceID.Chatbox.CHATSCROLLBAR)
	};

	ChatSpace(Client client, Consumer<String> trace)
	{
		this.client = client;
		this.trace = trace;
	}

	static int padPixels(int lines)
	{
		return Math.max(0, lines) * LINE_HEIGHT;
	}

	static Layout layout(Client client)
	{
		if (!client.isResized())
		{
			return Layout.FIXED;
		}
		return client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT) == 1
			? Layout.RESIZABLE_MODERN : Layout.RESIZABLE_CLASSIC;
	}

	/**
	 * How many pixels to add to a pad so the message area holds whole lines and nothing of the line above them: the
	 * game stacks 14 px lines up from 2 px above the area's bottom, so a height of 14k + 2 still shows a 2 px strip of
	 * the line above (its descenders and icons, specks in the blank band - the client test of 2026-11-25); a height of
	 * 14k hides it and trims only the top 2 px of the first line, where text has no ink. Nothing is added when it
	 * would leave less than one whole line.
	 */
	static int toWholeLines(int visible)
	{
		final int rest = Math.floorMod(visible, LINE_HEIGHT);
		return visible - rest >= LINE_HEIGHT ? rest : 0;
	}

	/**
	 * @param wantedPad the blank band's height in pixels; it is made up to 13 px taller when needed so the top message
	 * is never cut in half
	 */
	void update(int wantedPad)
	{
		boolean changed = false;
		for (Slot slot : slots)
		{
			final Widget w = client.getWidget(slot.id);
			if (w == null)
			{
				slot.forget();
				continue;
			}
			final int y = w.getOriginalY();
			final int height = w.getOriginalHeight();
			if (w != slot.widget || !slot.applied)
			{
				slot.widget = w;
				slot.baseY = y;
				slot.baseHeight = height;
			}
			else
			{
				// Each value on its own: the game's toplevel_chatbox_background puts the top back to 0 and leaves the
				// height, so taking both as a new base would shrink the area again on every redraw.
				if (y != slot.appliedY)
				{
					slot.baseY = y;
				}
				if (height != slot.appliedHeight)
				{
					slot.baseHeight = height;
				}
			}
			if (w.getYPositionMode() != WidgetPositionMode.ABSOLUTE_TOP || w.getHeightMode() != WidgetSizeMode.MINUS)
			{
				slot.applied = false;
				continue;
			}
			final Widget parent = w.getParent();
			final int room = parent == null ? 0 : Math.max(0, parent.getHeight() - slot.baseHeight - MIN_VISIBLE);
			int pad = Math.max(0, Math.min(wantedPad, room));
			if (pad > 0 && parent != null)
			{
				pad += toWholeLines(parent.getHeight() - slot.baseHeight - pad);
			}
			final int targetY = slot.baseY + pad;
			final int targetHeight = slot.baseHeight + pad;
			if (y != targetY || height != targetHeight)
			{
				trace.accept(String.format("widget %d: was (%d, %d), base (%d, %d), set (%d, %d), parent height %d",
					slot.id & 0xFFFF, y, height, slot.baseY, slot.baseHeight, targetY, targetHeight,
					parent == null ? -1 : parent.getHeight()));
				w.setOriginalY(targetY);
				w.setOriginalHeight(targetHeight);
				relayout(w, slot.id == InterfaceID.Chatbox.CHATSCROLLBAR);
				// Only a new height changes how the lines are laid out; a top put back needs no rebuild.
				changed |= height != targetHeight;
			}
			slot.applied = true;
			slot.appliedY = targetY;
			slot.appliedHeight = targetHeight;
		}
		if (changed)
		{
			trace.accept("refreshChat");
			client.refreshChat();
		}
	}

	void restore()
	{
		boolean changed = false;
		for (Slot slot : slots)
		{
			if (slot.applied)
			{
				final Widget w = client.getWidget(slot.id);
				if (w != null && w == slot.widget
					&& w.getOriginalY() == slot.appliedY && w.getOriginalHeight() == slot.appliedHeight
					&& (slot.appliedY != slot.baseY || slot.appliedHeight != slot.baseHeight))
				{
					w.setOriginalY(slot.baseY);
					w.setOriginalHeight(slot.baseHeight);
					relayout(w, slot.id == InterfaceID.Chatbox.CHATSCROLLBAR);
					changed = true;
				}
			}
			slot.forget();
		}
		if (changed)
		{
			client.refreshChat();
		}
	}

	/**
	 * Recomputes a widget's bounds and then its dynamic children's: the scrollbar's arrows, track and dragger are
	 * made by the game's scrollbar_vertical script with sizes and positions relative to the bar (minus, abs_bottom), and
	 * a revalidate of the bar alone left them laid out for the old height (the client test of 2026-11-25). Only the
	 * bar's children: the message area holds up to 2,000 line widgets that the chat rebuild places itself.
	 */
	private static void relayout(Widget w, boolean children)
	{
		w.revalidate();
		if (!children)
		{
			return;
		}
		final Widget[] parts = w.getDynamicChildren();
		if (parts != null)
		{
			for (Widget child : parts)
			{
				if (child != null)
				{
					child.revalidate();
				}
			}
		}
	}
}
