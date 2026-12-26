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
import net.runelite.api.gameval.VarPlayerID;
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
 * game. Each time the player stops after walking there, it says how many tiles they walked and how many the layout has
 * between the two tiles, and after stairs whether they arrived where the layout says. In someone else's house it says
 * what that house's layout holds, and measures all of this against that one instead of the player's own.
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
	/** Without moving, before a walk counts as finished. */
	private static final int STILL_TICKS = 2;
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
	/** Whether POH API last said that the player is in someone else's house. */
	private boolean visiting;
	/** Of that house and the line said about it, or null if not in one that has a layout. */
	private LayoutReader visited;
	private String visitedLine;
	/** The piece of the last ::pohwalk and what the layout says of it, until POH API has answered. */
	private String walkTo;
	private String walkByLayout;

	/** Where the player was at the last tick, as floor, x and y in the layout, or null if no walk is being counted. */
	private List<Integer> lastTile;
	/** Where the walk being counted began, how many tiles it has so far and for how many ticks it has not moved. */
	private List<Integer> walkStart;
	private int walked;
	private int stillTicks;

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		GameState state = event.getGameState();
		if (state == GameState.LOADING || state == GameState.LOGIN_SCREEN || state == GameState.HOPPING)
		{
			exitPortals.clear();
			lastTile = null;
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
		if (reportTick != NEVER && client.getTickCount() >= reportTick)
		{
			report();
		}
		countWalk();
	}

	/** Says that there is nothing new, or asks for the layout if there has been none. */
	private void report()
	{
		reportTick = NEVER;
		// The exit portal that appeared is someone else's, so the player's own layout has nothing to say
		if (visiting)
		{
			return;
		}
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
		LayoutReader layout = layoutHere();
		if (layout == null)
		{
			say(name + ": no layout yet");
			return;
		}
		List<Integer> tile = playerTile();
		walkTo = name;
		walkByLayout = walkToPiece(layout, tile == null ? layout.start() : tile, name);
		eventBus.post(new PluginMessage("poh-api", "get-distance",
			Map.of("target", name, "requestId", REQUEST_ID, "visited", visiting)));
	}

	/** Returns the layout of the house the player visits, and anywhere else their own. Null if it is not known. */
	private LayoutReader layoutHere()
	{
		return visiting ? visited : reader;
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
		else if ("current-house-updated".equals(message.getName()))
		{
			currentHouse(data);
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
		say("POH layout " + number + ": " + holds(reader) + note);
	}

	/** @param data of a message that says where the player is now */
	private void currentHouse(Map<String, Object> data)
	{
		visiting = "OTHER".equals(data.get("state"));
		Object houseLayout = visiting ? ((Map<?, ?>) data.get("visitedHouse")).get("houseLayout") : null;
		if (houseLayout == null)
		{
			visited = null;
			visitedLine = null;
			return;
		}
		visited = new LayoutReader((Map<?, ?>) houseLayout);
		String line = "POH layout of this house: " + holds(visited);
		if (!line.equals(visitedLine))
		{
			visitedLine = line;
			say(line);
		}
	}

	/** Returns what a layout holds, in words. */
	private static String holds(LayoutReader layout)
	{
		String floors = layout.floors().stream()
			.map(floor -> floor + " (" + layout.tiles(floor) + " tiles)")
			.collect(Collectors.joining(", "));
		return "floors " + floors + "; " + layout.connections().size() + " connections; " + layout.pieces().size()
			+ " pieces";
	}

	/** Returns the walk to the nearest piece of that name, in words. */
	private static String walkToPiece(LayoutReader layout, List<Integer> from, String name)
	{
		Map<List<Integer>, Integer> walk = layout.walk(from);
		List<Integer> distances = layout.pieces().stream()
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
	 * Counts the tiles the player moves from tick to tick. A change of floor says where they arrived and starts again
	 * there: the last step to a staircase and the climb come in one tick, so that walk cannot be counted.
	 */
	private void countWalk()
	{
		List<Integer> tile = layoutHere() == null ? null : playerTile();
		if (tile == null)
		{
			lastTile = null;
			return;
		}
		if (lastTile == null)
		{
			startWalk(tile);
		}
		else if (!tile.get(0).equals(lastTile.get(0)))
		{
			say(floorLine(lastTile.get(0), tile));
			startWalk(tile);
		}
		else if (!tile.equals(lastTile))
		{
			// Running moves two tiles in a tick
			walked += Math.max(Math.abs(tile.get(1) - lastTile.get(1)), Math.abs(tile.get(2) - lastTile.get(2)));
			stillTicks = 0;
		}
		else if (walked > 0 && ++stillTicks == STILL_TICKS)
		{
			say(walkLine(tile));
			startWalk(tile);
		}
		lastTile = tile;
	}

	private void startWalk(List<Integer> tile)
	{
		walkStart = tile;
		walked = 0;
	}

	/** Returns the tiles of the walk that ends here beside what the layout says for its two ends. */
	private String walkLine(List<Integer> tile)
	{
		Integer byLayout = layoutHere().walk(walkStart).get(tile);
		String run = client.getVarpValue(VarPlayerID.OPTION_RUN) == 1
			? " (Run is on, so the count can be short)" : "";
		return "Walked " + walked + " tiles on floor " + tile.get(0) + ", the layout says "
			+ (byLayout == null ? "there is no way" : byLayout) + run;
	}

	/** Returns whether the tile where the player arrived on another floor is one the layout gives for the way there. */
	private String floorLine(int from, List<Integer> tile)
	{
		boolean up = tile.get(0) > from;
		boolean known = layoutHere().connections().stream()
			.map(connection -> (Map<?, ?>) connection.get(up ? "upper" : "lower"))
			.anyMatch(end -> end.get("floor").equals(tile.get(0))
				&& ((List<?>) end.get("tiles")).contains(tile.subList(1, 3)));
		return "Went " + (up ? "up" : "down") + " to floor " + tile.get(0) + ": landed on a tile the layout gives for it: "
			+ (known ? "yes" : "NO, at " + tile.get(1) + "," + tile.get(2));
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
