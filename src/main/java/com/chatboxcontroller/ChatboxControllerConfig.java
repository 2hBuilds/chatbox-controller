package com.chatboxcontroller;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Range;

/**
 * The plugin's settings. Flat on purpose: every item is declared here and this interface extends {@link Config}
 * alone, because RuneLite stores defaults only for the methods declared on the interface it is given. The group and
 * the keys are frozen at first release; renaming one silently discards every player's setting.
 */
@ConfigGroup(ChatboxControllerConfig.GROUP)
public interface ChatboxControllerConfig extends Config
{
	String GROUP = "chatbox-controller";

	@ConfigItem(
		keyName = "topLines",
		name = "Blank lines at top",
		description = "How many chat lines to keep empty at the top of the chatbox (up to 6, so two lines of chat always show)",
		position = 1
	)
	@Range(min = 0, max = 6)
	default int topLines()
	{
		return 2;
	}

	@ConfigItem(
		keyName = "fixedMode",
		name = "In fixed mode",
		description = "Keep the blank lines in the fixed layout",
		position = 2
	)
	default boolean fixedMode()
	{
		return true;
	}

	@ConfigItem(
		keyName = "resizableClassic",
		name = "In resizable classic",
		description = "Keep the blank lines in the resizable classic layout",
		position = 3
	)
	default boolean resizableClassic()
	{
		return true;
	}

	@ConfigItem(
		keyName = "resizableModern",
		name = "In resizable modern",
		description = "Keep the blank lines in the resizable modern layout",
		position = 4
	)
	default boolean resizableModern()
	{
		return true;
	}
}
