package com.chatboxcontroller;

import com.google.inject.Provides;
import javax.inject.Inject;
import javax.inject.Named;
import net.runelite.api.Client;
import net.runelite.api.events.BeforeRender;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.RuneLiteProperties;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 2h Chatbox Controller: keeps blank lines at the top of the chatbox (ChatSpace, before every frame is drawn).
 * It has no sidebar panel: its settings are RuneLite's. Shutting it down puts the chatbox back.
 */
@PluginDescriptor(
	name = "2h Chatbox Controller",
	internalName = "chatbox-controller",
	description = "Keeps blank lines at the top of the chatbox so infoboxes have room, in fixed and resizable layouts (v" + Version.CURRENT + ")",
	tags = {"chat", "chatbox", "infobox", "padding", "space", "fixed", "layout", "2h"}
)
public class ChatboxControllerPlugin extends Plugin
{
	private static final Logger log = LoggerFactory.getLogger(ChatboxControllerPlugin.class);

	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private ChatboxControllerConfig config;

	@Inject
	@Named("developerMode")
	private boolean developerMode;

	private ChatSpace space;
	/** How many changes the developer-mode trace has seen: the first 60 are logged, then every 500th. */
	private int traced;

	@Provides
	ChatboxControllerConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(ChatboxControllerConfig.class);
	}

	@Override
	protected void startUp()
	{
		traced = 0;
		space = new ChatSpace(client, developerMode ? this::trace : line ->
		{
		});
		log.info("2h Chatbox Controller {} started on RuneLite {}", Version.CURRENT, RuneLiteProperties.getVersion());
	}

	@Subscribe
	public void onBeforeRender(BeforeRender event)
	{
		if (space == null)
		{
			return;
		}
		final boolean on = enabledFor(ChatSpace.layout(client));
		space.update(on ? ChatSpace.padPixels(config.topLines()) : 0);
	}

	private void trace(String line)
	{
		traced++;
		if (traced <= 60 || traced % 500 == 0)
		{
			log.info("chatbox change {} (layout {}): {}", traced, ChatSpace.layout(client), line);
		}
	}

	private boolean enabledFor(ChatSpace.Layout layout)
	{
		switch (layout)
		{
			case FIXED:
				return config.fixedMode();
			case RESIZABLE_MODERN:
				return config.resizableModern();
			default:
				return config.resizableClassic();
		}
	}

	@Override
	protected void shutDown()
	{
		if (space != null)
		{
			final ChatSpace leaving = space;
			space = null;
			clientThread.invoke(leaving::restore);
		}
	}
}
