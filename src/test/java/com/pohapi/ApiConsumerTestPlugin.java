package com.pohapi;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.inject.Inject;
import net.runelite.api.GameState;
import net.runelite.api.events.CommandExecuted;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.PluginMessage;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Only loaded by the development client, never released. Uses the API as another plugin would, and logs the result.
 */
@PluginDescriptor(name = "POH API test consumer")
public class ApiConsumerTestPlugin extends Plugin
{
	private static final Logger log = LoggerFactory.getLogger(ApiConsumerTestPlugin.class);
	private static final String[] REQUESTS = {
		"get-house-location", "get-teleports", "get-utilities", "get-skilling", "get-storage", "get-all"
	};

	private static final Map<String, String> GUIDES = Map.of(
		"pohmark", "mark", "pohoutline", "outline", "pohpath", "path", "pohpathonly", "path-only");

	@Inject
	private EventBus eventBus;

	@Inject
	private ConfigManager configManager;

	private int ticks;

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOGIN_SCREEN || event.getGameState() == GameState.HOPPING)
		{
			ticks = 0;
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (++ticks == 5)
		{
			request();
		}
	}

	/**
	 * In-game commands: ::pohreset forgets the saved house, to test the first visit again.
	 * ::pohmark, ::pohoutline, ::pohpath and ::pohpathonly take NAME [DESTINATION] [seconds]. ::pohclear ends them.
	 */
	@Subscribe
	public void onCommandExecuted(CommandExecuted event)
	{
		if ("pohreset".equalsIgnoreCase(event.getCommand()))
		{
			configManager.unsetRSProfileConfiguration(PohApiConfig.GROUP, "house");
			log.debug("[consumer] saved house cleared");
		}
		else if ("pohclear".equalsIgnoreCase(event.getCommand()))
		{
			eventBus.post(new PluginMessage("poh-api", "clear"));
		}
		else if (GUIDES.containsKey(event.getCommand().toLowerCase()))
		{
			String[] arguments = event.getArguments();
			Map<String, Object> data = new HashMap<>();
			data.put("requestId", "consumer-guide");
			data.put("target", arguments.length > 0 ? arguments[0].toUpperCase() : "");
			for (int i = 1; i < arguments.length; i++)
			{
				if (arguments[i].matches("\\d+"))
				{
					data.put("timeoutSeconds", Integer.parseInt(arguments[i]));
				}
				else
				{
					data.put("destination", arguments[i].toUpperCase());
				}
			}
			eventBus.post(new PluginMessage("poh-api", GUIDES.get(event.getCommand().toLowerCase()), data));
		}
	}

	@Subscribe
	public void onPluginMessage(PluginMessage message)
	{
		if (!"poh-api".equals(message.getNamespace()) || message.getName().startsWith("get-")
			|| "clear".equals(message.getName())
			|| GUIDES.containsValue(message.getName()))
		{
			return;
		}
		boolean update = "poh-data-updated".equals(message.getName());
		log.debug("[consumer] {} {} plainTypes={} data={}", update ? "UPDATE" : "REPLY", message.getName(),
			isPlain(message.getData()), message.getData());
		if (update)
		{
			request();
		}
	}

	private void request()
	{
		for (String name : REQUESTS)
		{
			eventBus.post(new PluginMessage("poh-api", name, Map.of("requestId", "consumer-" + name)));
		}
	}

	private static boolean isPlain(Object value)
	{
		if (value instanceof Map)
		{
			return ((Map<?, ?>) value).entrySet().stream().allMatch(e -> e.getKey() instanceof String && isPlain(e.getValue()));
		}
		if (value instanceof List)
		{
			return ((List<?>) value).stream().allMatch(ApiConsumerTestPlugin::isPlain);
		}
		return value instanceof String || value instanceof Boolean || value instanceof Integer;
	}
}
