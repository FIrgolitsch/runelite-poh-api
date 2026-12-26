package com.pohapi;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javax.inject.Inject;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameObject;
import net.runelite.api.GameState;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.events.CommandExecuted;
import net.runelite.api.events.GameObjectSpawned;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.gameval.ObjectID;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.PluginMessage;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Only loaded by the development client, never released. Reads the layout of the player's house as another plugin
 * would, from the messages alone, and writes in the chat and the log what it holds, so that it can be checked in the
 * game. It only knows the player's own house, so what it says in someone else's means nothing.
 * <p>
 * ::pohwalk NAME writes the tiles to walk to a piece as the layout has them, beside what POH API answers: from the
 * player's tile in their house, and otherwise from where they arrive in it.
 */
@PluginDescriptor(name = "POH API layout test")
public class LayoutTestPlugin extends Plugin
{
	private static final Logger log = LoggerFactory.getLogger(LayoutTestPlugin.class);
	private static final String REQUEST_ID = "layout-test";
	/** After logging in, and after an exit portal appears: long enough for POH API to have read the house. */
	private static final int WAIT_TICKS = 10;
	private static final int NEVER = -1;

	@Inject
	private Client client;

	@Inject
	private EventBus eventBus;

	/** The exit portals that have appeared since the scene loaded. */
	private final List<GameObject> exitPortals = new ArrayList<>();
	/** True until the first time the player is in the game after logging in or hopping. */
	private boolean loggingIn = true;
	/** When to say what is known, or -1. */
	private int reportTick = NEVER;
	/** How many layouts there have been since the player logged in. */
	private int number;
	/** Of the last layout, or null if there is none. */
	private LayoutReader reader;
	/** The piece of the last ::pohwalk and what the layout says of it, until POH API has answered. */
	private String walkTo;
	private String walkByLayout;

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		GameState state = event.getGameState();
		if (state == GameState.LOADING || state == GameState.LOGIN_SCREEN || state == GameState.HOPPING)
		{
			exitPortals.clear();
		}
		if (state == GameState.LOGIN_SCREEN || state == GameState.HOPPING)
		{
			loggingIn = true;
			reportTick = NEVER;
			number = 0;
			reader = null;
			walkTo = null;
		}
		else if (state == GameState.LOGGED_IN && loggingIn)
		{
			loggingIn = false;
			reportTick = client.getTickCount() + WAIT_TICKS;
		}
	}

	@Subscribe
	public void onGameObjectSpawned(GameObjectSpawned event)
	{
		int id = event.getGameObject().getId();
		if (id == ObjectID.POH_EXIT_PORTAL || id == ObjectID.POH_EXIT_PORTAL_WILDERNESS)
		{
			exitPortals.add(event.getGameObject());
			reportTick = client.getTickCount() + WAIT_TICKS;
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (reportTick == NEVER || client.getTickCount() < reportTick)
		{
			return;
		}
		reportTick = NEVER;
		if (number == 0)
		{
			eventBus.post(new PluginMessage("poh-api", "get-house-layout", Map.of("requestId", REQUEST_ID)));
		}
		else
		{
			say("POH layout: unchanged, still number " + number);
		}
	}

	@Subscribe
	public void onCommandExecuted(CommandExecuted event)
	{
		if (!"pohwalk".equalsIgnoreCase(event.getCommand()) || event.getArguments().length == 0)
		{
			return;
		}
		String name = event.getArguments()[0].toUpperCase();
		if (reader == null)
		{
			say(name + ": no layout yet");
			return;
		}
		List<Integer> tile = playerTile();
		walkTo = name;
		walkByLayout = walkToPiece(tile == null ? reader.start() : tile, name);
		eventBus.post(new PluginMessage("poh-api", "get-distance", Map.of("target", name, "requestId", REQUEST_ID)));
	}

	@Subscribe
	public void onPluginMessage(PluginMessage message)
	{
		if (!"poh-api".equals(message.getNamespace()))
		{
			return;
		}
		Map<String, Object> data = message.getData();
		boolean own = REQUEST_ID.equals(data.get("requestId"));
		if ("poh-data-updated".equals(message.getName())
			&& ((List<?>) data.get("changedCategories")).contains("house-layout"))
		{
			newLayout(data.get("houseLayout"), "");
		}
		else if (own && "house-layout".equals(message.getName()))
		{
			newLayout(data.get("houseLayout"), " (saved at an earlier visit)");
		}
		else if (own && "distance".equals(message.getName()) && walkTo != null)
		{
			Object status = data.get("status");
			say(walkTo + ": " + walkByLayout + " by the layout, POH API says "
				+ ("found".equals(status) ? data.get("tiles") + " tiles" : status));
			walkTo = null;
		}
	}

	/** @param houseLayout of a message, or null if POH API has none */
	private void newLayout(Object houseLayout, String note)
	{
		if (houseLayout == null)
		{
			say("POH layout: none yet");
			return;
		}
		reader = new LayoutReader((Map<?, ?>) houseLayout);
		number++;
		// There is something to say now, so not that nothing has changed
		reportTick = NEVER;
		String floors = reader.floors().stream()
			.map(floor -> floor + " (" + reader.tiles(floor) + " tiles)")
			.collect(Collectors.joining(", "));
		say("POH layout " + number + ": floors " + floors + "; " + reader.connections().size() + " connections; "
			+ reader.pieces().size() + " pieces" + note);
	}

	/** Returns the walk to the nearest piece of that name, in words. */
	private String walkToPiece(List<Integer> from, String name)
	{
		Map<List<Integer>, Integer> walk = reader.walk(from);
		List<Integer> distances = reader.pieces().stream()
			.filter(piece -> name.equals(piece.get("name")))
			.map(piece -> LayoutReader.distance(walk, piece))
			.collect(Collectors.toList());
		if (distances.isEmpty())
		{
			return "not there";
		}
		return distances.stream()
			.filter(tiles -> tiles >= 0)
			.min(Comparator.naturalOrder())
			.map(tiles -> tiles + " tiles")
			.orElse("no way");
	}

	/**
	 * Returns where the player is in the layout, as floor, x and y, or null if they are not in a house. The tile is the
	 * one the server has them on, which the client draws them behind while they move.
	 */
	private List<Integer> playerTile()
	{
		// Tiles are counted from the exit portal furthest south, and of those the one furthest west
		GameObject origin = exitPortals.stream()
			.min(Comparator.<GameObject>comparingInt(portal -> portal.getSceneMinLocation().getY())
				.thenComparingInt(portal -> portal.getSceneMinLocation().getX()))
			.orElse(null);
		if (origin == null || client.getLocalPlayer() == null)
		{
			return null;
		}
		WorldView worldView = client.getTopLevelWorldView();
		LocalPoint player = LocalPoint.fromWorld(worldView, client.getLocalPlayer().getWorldLocation());
		if (player == null)
		{
			return null;
		}
		return Arrays.asList(worldView.getPlane() - origin.getPlane(),
			player.getSceneX() - origin.getSceneMinLocation().getX(),
			player.getSceneY() - origin.getSceneMinLocation().getY());
	}

	private void say(String line)
	{
		log.debug("[layout] {}", line);
		client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", line, null);
	}
}
