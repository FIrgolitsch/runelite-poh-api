package com.pohapi;

import java.awt.Point;
import java.awt.Rectangle;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntPredicate;
import java.util.stream.Collectors;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.CollisionData;
import net.runelite.api.Constants;
import net.runelite.api.GameObject;
import net.runelite.api.TileObject;
import net.runelite.api.WallObject;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.PluginMessage;

/**
 * Points at something in the player's own house when another plugin asks. Only one thing at a time.
 * Must only be used on the client thread.
 */
@Slf4j
@Singleton
@RequiredArgsConstructor(onConstructor_ = @Inject)
class HouseGuide
{
	private static final int WAIT_TICKS = seconds(300);
	private static final int DEFAULT_SHOW_TICKS = seconds(120);
	private static final int MAX_SECONDS = 3600;
	private static final int NEVER = -1;

	private final Client client;
	private final EventBus eventBus;
	private final HouseStore store;
	private final HouseScanner scanner;
	private final PohApiConfig config;

	private final Set<TileObject> targets = new HashSet<>();
	private final Set<WallObject> walls = new HashSet<>();

	private Request request;
	private int requestedTick;
	private int shownTick;
	private String lastStatus;

	/** Object for the overlay to put the arrow on, or null. */
	@Getter
	private TileObject arrowObject;

	/** Object for the overlay to outline, or null. */
	@Getter
	private TileObject outlineObject;

	/** Tiles for the overlay to draw. */
	@Getter
	private List<LocalPoint> path = Collections.emptyList();

	@RequiredArgsConstructor
	private static class Request
	{
		private final String target;
		private final IntPredicate objects;
		private final GuideType type;
		private final int showTicks;
		private final Object id;
	}

	/** Handles a {@link GuideType} or clear message, and ignores others. */
	void handle(PluginMessage message)
	{
		Object id = message.getData().get("requestId");
		if ("clear".equals(message.getName()))
		{
			if (request != null && (id == null || id.equals(request.id)))
			{
				stop("cleared");
			}
			return;
		}
		GuideType type = GuideType.fromMessageName(message.getName());
		if (type == null)
		{
			return;
		}

		Object target = message.getData().get("target");
		IntPredicate objects = target instanceof String ? HouseTargets.objects((String) target) : null;
		if (objects == null || !config.showGuides())
		{
			eventBus.post(HouseMessages.guideStatus(target instanceof String ? (String) target : null,
				objects == null ? "unknown-target" : "disabled", id));
			return;
		}
		stop("cleared");
		request = new Request((String) target, objects, type, showTicks(message.getData().get("timeoutSeconds")), id);
		requestedTick = client.getTickCount();
		shownTick = NEVER;
		lastStatus = null;
		update();
	}

	void tick()
	{
		if (request != null)
		{
			update();
		}
	}

	void sceneLoading()
	{
		hide();
		targets.clear();
		walls.clear();
	}

	void objectAdded(TileObject object)
	{
		if (!scanner.isOwnHouse())
		{
			return;
		}
		if (object instanceof WallObject)
		{
			walls.add((WallObject) object);
		}
		else if (HouseTargets.isTarget(object.getId()))
		{
			targets.add(object);
		}
	}

	void objectRemoved(TileObject object)
	{
		targets.remove(object);
		if (object instanceof WallObject)
		{
			walls.remove(object);
		}
	}

	/** Removes everything shown. The status is sent to the plugin that asked for them. */
	void stop(String status)
	{
		if (request == null)
		{
			return;
		}
		hide();
		Request ended = request;
		// First, because the other plugin may react with a new request
		request = null;
		log.debug("Guide to {}: {}", ended.target, status);
		eventBus.post(HouseMessages.guideStatus(ended.target, status, ended.id));
	}

	private void update()
	{
		int now = client.getTickCount();
		boolean shown = shownTick != NEVER;
		if (!config.showGuides()
			|| shown && (!scanner.isOwnHouse() || now - shownTick >= request.showTicks)
			|| !shown && now - requestedTick >= WAIT_TICKS)
		{
			stop("cleared");
			return;
		}
		if (!shown && !scanner.isSettled())
		{
			HouseData house = store.load();
			if (!scanner.isOwnHouse() && house.isFullyScanned() && !HouseTargets.mayBeBuilt(request.target, house))
			{
				stop("not-built");
				return;
			}
			report("waiting");
			return;
		}

		List<TileObject> found = findTargets();
		if (found.isEmpty())
		{
			// While the house reloads, the objects are gone for a moment
			if (scanner.isSettled())
			{
				stop("not-built");
			}
			return;
		}
		if (!shown)
		{
			shownTick = now;
		}
		show(found);
	}

	private List<TileObject> findTargets()
	{
		List<TileObject> found = targets.stream()
			.filter(object -> request.objects.test(object.getId()))
			.collect(Collectors.toList());
		if (found.isEmpty() && PortalNexus.destinations(client::getVarbitValue).contains(request.target))
		{
			found = targets.stream()
				.filter(object -> HouseTargets.isNexus(object.getId()))
				.collect(Collectors.toList());
		}
		return found;
	}

	private void show(List<TileObject> found)
	{
		WorldView worldView = client.getTopLevelWorldView();
		LocalPoint player = LocalPoint.fromWorld(worldView, client.getLocalPlayer().getWorldLocation());
		if (player == null)
		{
			return;
		}
		Point start = new Point(player.getSceneX(), player.getSceneY());

		TileObject nearest = null;
		int nearestDistance = Integer.MAX_VALUE;
		List<Point> tiles = null;
		int[][] flags = request.type.isPath() ? collisionWithoutDoors(worldView) : null;
		for (TileObject object : found)
		{
			boolean sameFloor = object.getPlane() == worldView.getPlane();
			Rectangle area = area(object);
			List<Point> candidate = flags != null && sameFloor ? HousePath.find(flags, start, area) : null;
			// Prefer what can be walked to, then the same floor
			int distance = candidate != null ? candidate.size()
				: (sameFloor ? 1000 : 2000) + (int) start.distance(area.getCenterX(), area.getCenterY());
			if (distance < nearestDistance)
			{
				nearest = object;
				nearestDistance = distance;
				tiles = candidate;
			}
		}

		arrowObject = request.type.isArrow() ? nearest : null;
		outlineObject = request.type.isOutline() ? nearest : null;
		path = tiles == null ? Collections.emptyList() : tiles.stream()
			.map(tile -> LocalPoint.fromScene(tile.x, tile.y, worldView))
			.collect(Collectors.toList());
		report(request.type.isPath() && tiles == null ? "no-path" : "shown");
	}

	/** Players can open the doors in their own house, so a closed one is no obstacle. */
	private int[][] collisionWithoutDoors(WorldView worldView)
	{
		CollisionData[] maps = worldView.getCollisionMaps();
		if (maps == null || maps[worldView.getPlane()] == null)
		{
			return null;
		}
		int[][] flags = Arrays.stream(maps[worldView.getPlane()].getFlags()).map(int[]::clone).toArray(int[][]::new);
		for (WallObject wall : walls)
		{
			if (wall.getPlane() == worldView.getPlane()
				&& Arrays.asList(client.getObjectDefinition(wall.getId()).getActions()).contains("Open"))
			{
				LocalPoint tile = wall.getLocalLocation();
				HousePath.removeWall(flags, tile.getSceneX(), tile.getSceneY(), wall.getOrientationA());
			}
		}
		return flags;
	}

	private static Rectangle area(TileObject object)
	{
		if (object instanceof GameObject)
		{
			net.runelite.api.Point min = ((GameObject) object).getSceneMinLocation();
			net.runelite.api.Point max = ((GameObject) object).getSceneMaxLocation();
			return new Rectangle(min.getX(), min.getY(), max.getX() - min.getX() + 1, max.getY() - min.getY() + 1);
		}
		LocalPoint tile = object.getLocalLocation();
		return new Rectangle(tile.getSceneX(), tile.getSceneY(), 1, 1);
	}

	private void hide()
	{
		arrowObject = null;
		outlineObject = null;
		path = Collections.emptyList();
	}

	private void report(String status)
	{
		if (!status.equals(lastStatus))
		{
			lastStatus = status;
			log.debug("Guide to {}: {}", request.target, status);
			eventBus.post(HouseMessages.guideStatus(request.target, status, request.id));
		}
	}

	private static int showTicks(Object timeoutSeconds)
	{
		if (!(timeoutSeconds instanceof Number) || ((Number) timeoutSeconds).intValue() <= 0)
		{
			return DEFAULT_SHOW_TICKS;
		}
		return seconds(Math.min(((Number) timeoutSeconds).intValue(), MAX_SECONDS));
	}

	private static int seconds(int seconds)
	{
		return (int) Math.ceil(seconds * 1000.0 / Constants.GAME_TICK_LENGTH);
	}
}
