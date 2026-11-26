package com.chatboxcontroller;

import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;
import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class ChatSpaceTest
{
	private static final int AREA = InterfaceID.Chatbox.SCROLLAREA;
	private static final int BAR = InterfaceID.Chatbox.CHATSCROLLBAR;

	private Client client;
	private Widget parent;
	private Widget area;
	private Widget bar;
	private ChatSpace space;

	/** A widget whose original values the setters change. */
	private static Widget widget(Widget parent, int ymode, int heightMode)
	{
		final Widget w = Mockito.mock(Widget.class);
		final int[] v = {0, 16};
		when(w.getOriginalY()).thenAnswer(i -> v[0]);
		when(w.getOriginalHeight()).thenAnswer(i -> v[1]);
		Mockito.doAnswer(i ->
		{
			v[0] = i.getArgument(0);
			return w;
		}).when(w).setOriginalY(anyInt());
		Mockito.doAnswer(i ->
		{
			v[1] = i.getArgument(0);
			return w;
		}).when(w).setOriginalHeight(anyInt());
		when(w.getYPositionMode()).thenReturn(ymode);
		when(w.getHeightMode()).thenReturn(heightMode);
		when(w.getParent()).thenReturn(parent);
		return w;
	}

	@Before
	public void setUp()
	{
		client = Mockito.mock(Client.class);
		parent = Mockito.mock(Widget.class);
		when(parent.getHeight()).thenReturn(130);
		area = widget(parent, 0, 1);
		bar = widget(parent, 0, 1);
		when(client.getWidget(AREA)).thenReturn(area);
		when(client.getWidget(BAR)).thenReturn(bar);
		space = new ChatSpace(client, line ->
		{
		});
	}

	private static void assertValues(Widget w, int y, int height)
	{
		assertEquals(y, w.getOriginalY());
		assertEquals(height, w.getOriginalHeight());
	}

	@Test
	public void padPixels()
	{
		assertEquals(28, ChatSpace.padPixels(2));
		assertEquals(0, ChatSpace.padPixels(0));
		assertEquals(42, ChatSpace.padPixels(3));
		assertEquals(0, ChatSpace.padPixels(-1));
	}

	@Test
	public void appliesPadToBothWidgets()
	{
		space.update(28);
		assertValues(area, 30, 46);
		assertValues(bar, 30, 46);
		verify(area, times(1)).revalidate();
		verify(bar, times(1)).revalidate();
		verify(client, times(1)).refreshChat();
	}

	@Test
	public void steadyStateDoesNothing()
	{
		space.update(28);
		Mockito.clearInvocations(client, area, bar);
		space.update(28);
		verify(area, never()).setOriginalY(anyInt());
		verify(area, never()).setOriginalHeight(anyInt());
		verify(bar, never()).setOriginalY(anyInt());
		verify(bar, never()).setOriginalHeight(anyInt());
		verify(area, never()).revalidate();
		verify(bar, never()).revalidate();
		verify(client, never()).refreshChat();
	}

	@Test
	public void gameResetIsReappliedFromNewBase()
	{
		space.update(28);
		area.setOriginalY(0);
		area.setOriginalHeight(16);
		space.update(28);
		assertValues(area, 30, 46);
	}

	/** The client test of 2026-11-25: the game puts the top back to 0 and keeps the height; nothing may stack. */
	@Test
	public void topPutBackAloneDoesNotShrinkTheArea()
	{
		space.update(14);
		for (int i = 0; i < 5; i++)
		{
			area.setOriginalY(0);
			bar.setOriginalY(0);
			space.update(14);
		}
		assertValues(area, 16, 32);
		assertValues(bar, 16, 32);
		verify(client, times(1)).refreshChat();
	}

	@Test
	public void changingThePadUsesTheBase()
	{
		space.update(28);
		space.update(42);
		assertValues(area, 44, 60);
		assertValues(bar, 44, 60);
	}

	@Test
	public void zeroPadPutsBaseBack()
	{
		space.update(28);
		Mockito.clearInvocations(client);
		space.update(0);
		assertValues(area, 0, 16);
		assertValues(bar, 0, 16);
		verify(client, times(1)).refreshChat();
	}

	@Test
	public void padIsClamped()
	{
		when(parent.getHeight()).thenReturn(60);
		// 60 - 16 leaves 44: two lines (30) stay, so the pad is 14, then 2 more hide the strip above them
		space.update(100);
		assertValues(area, 16, 32);
		assertValues(bar, 16, 32);
	}

	@Test
	public void nullWidgetIsSkippedAndNewObjectTakesItsOwnBase()
	{
		when(client.getWidget(AREA)).thenReturn(null);
		when(client.getWidget(BAR)).thenReturn(null);
		space.update(28);
		verify(client, never()).refreshChat();
		final Widget fresh = widget(parent, 0, 1);
		when(client.getWidget(AREA)).thenReturn(fresh);
		space.update(28);
		assertValues(fresh, 30, 46);
	}

	@Test
	public void otherModesAreLeftAlone()
	{
		final Widget otherHeight = widget(parent, 0, 0);
		final Widget otherY = widget(parent, 2, 1);
		when(client.getWidget(AREA)).thenReturn(otherHeight);
		when(client.getWidget(BAR)).thenReturn(otherY);
		space.update(28);
		verify(otherHeight, never()).setOriginalY(anyInt());
		verify(otherHeight, never()).setOriginalHeight(anyInt());
		verify(otherY, never()).setOriginalY(anyInt());
		verify(otherY, never()).setOriginalHeight(anyInt());
	}

	@Test
	public void restorePutsBaseBack()
	{
		space.restore();
		verify(client, never()).refreshChat();
		space.update(28);
		Mockito.clearInvocations(client);
		space.restore();
		assertValues(area, 0, 16);
		assertValues(bar, 0, 16);
		verify(client, times(1)).refreshChat();
	}

	@Test
	public void restoreSkipsAWidgetChangedSinceByOthers()
	{
		space.update(28);
		area.setOriginalY(5);
		area.setOriginalHeight(20);
		space.restore();
		assertValues(area, 5, 20);
		assertValues(bar, 0, 16);
	}

	@Test
	public void layoutDetection()
	{
		when(client.isResized()).thenReturn(false);
		assertEquals(ChatSpace.Layout.FIXED, ChatSpace.layout(client));
		when(client.isResized()).thenReturn(true);
		when(client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT)).thenReturn(1);
		assertEquals(ChatSpace.Layout.RESIZABLE_MODERN, ChatSpace.layout(client));
		when(client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT)).thenReturn(0);
		assertEquals(ChatSpace.Layout.RESIZABLE_CLASSIC, ChatSpace.layout(client));
	}

	@Test
	public void configDefaultsAndKeys()
	{
		final ChatboxControllerConfig config = Mockito.mock(ChatboxControllerConfig.class, Mockito.CALLS_REAL_METHODS);
		assertEquals(2, config.topLines());
		assertEquals(true, config.fixedMode());
		assertEquals(true, config.resizableClassic());
		assertEquals(true, config.resizableModern());
	}

	/** The client test of 2026-11-25: a band of 1 line and 7 px cut the top message in half; a chat height that is
	 * not whole lines (resizable) does the same. */
	@Test
	public void wholeLinesHidesTheSliver()
	{
		// parent 130, base 16: 21 px leaves 93 = 6 lines and 9 px, so the band grows by 9 to 30.
		space.update(21);
		assertValues(area, 30, 46);
		assertValues(bar, 30, 46);
		// a pad of whole lines is left as it is
		space.update(28);
		assertValues(area, 30, 46);
	}

	@Test
	public void toWholeLines()
	{
		// 114 = 8 lines and the game's 2 px: the 2 px strip goes too
		assertEquals(2, ChatSpace.toWholeLines(114));
		assertEquals(9, ChatSpace.toWholeLines(93));
		assertEquals(1, ChatSpace.toWholeLines(127));
		assertEquals(0, ChatSpace.toWholeLines(28));
		assertEquals(1, ChatSpace.toWholeLines(29));
		// never below one whole line
		assertEquals(0, ChatSpace.toWholeLines(13));
	}

	@Test
	public void wholeLinesAddsNothingWithoutAPad()
	{
		when(parent.getHeight()).thenReturn(125);
		space.update(0);
		assertValues(area, 0, 16);
		verify(client, never()).refreshChat();
	}

	/** The client test of 2026-11-25: the scrollbar's arrows stayed where the old height put them. */
	@Test
	public void scrollbarPartsAreLaidOutAgain()
	{
		final Widget arrow = Mockito.mock(Widget.class);
		final Widget track = Mockito.mock(Widget.class);
		final Widget line = Mockito.mock(Widget.class);
		when(bar.getDynamicChildren()).thenReturn(new Widget[] {track, null, arrow});
		when(area.getDynamicChildren()).thenReturn(new Widget[] {line});
		space.update(28);
		// the message area's lines are placed by the chat rebuild, never one by one
		verify(line, never()).revalidate();
		verify(arrow, times(1)).revalidate();
		verify(track, times(1)).revalidate();
		Mockito.clearInvocations(arrow, track);
		space.restore();
		verify(arrow, times(1)).revalidate();
		verify(track, times(1)).revalidate();
	}
}
