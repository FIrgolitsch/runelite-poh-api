package com.pohapi;

import java.awt.Point;
import java.awt.Rectangle;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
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
import net.runelite.api.NPC;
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
	private final Set<NPC> dummies = new HashSet<>();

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

	/** Outlined instead of the object while it is attached and in view, or null. */
	@Getter
	private NPC outlineNpc;

	/** Object for the overlay to put the label on. */
	@Getter
	private TileObject labelObject;

	/** Tells which teleport to choose, or null. */
	@Getter
	private String label;

	/** Tiles for the overlay to draw. */
	@Getter
	private List<LocalPoint> path = Collections.emptyList();

	@RequiredArgsConstructor
	private static class Request
	{
		private final GuideTarget target;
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

		String name = text(message.getData().get("target"));
		Object rawDestination = message.getData().get("destination");
		String destination = text(rawDestination);
		GuideTarget target = null;
		String problem = null;
		if (name == null || !GuideTarget.isKnown(name))
		{
			problem = "unknown-target";
		}
		else if (rawDestination != null && destination == null || (target = GuideTarget.of(name, destination)) == null)
		{
			problem = "unknown-destination";
		}
		else if (!config.showGuides())
		{
			problem = "disabled";
		}
		if (problem != null)
		{
			eventBus.post(HouseMessages.guideStatus(name, destination, problem, id));
			return;
		}
		stop("cleared");
		request = new Request(target, type, showTicks(message.getData().get("timeoutSeconds")), id);
		requestedTick = client.getTickCount();
		shownTick = NEVER;
		lastStatus = null;
		update();
	}

	private static String text(Object value)
	{
		return value instanceof String ? (String) value : null;
	}

	/** Returns what is shown now, or null. */
	GuideTarget getShownTarget()
	{
		return labelObject == null ? null : request.target;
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
		dummies.clear();
	}

	void npcAdded(NPC npc)
	{
		if (scanner.isOwnHouse() && HouseFurniture.fromDummyNpcId(npc.getId()) != null)
		{
			dummies.add(npc);
		}
	}

	void npcRemoved(NPC npc)
	{
		dummies.remove(npc);
		if (npc == outlineNpc)
		{
			outlineNpc = null;
		}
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
		else
		{
			if (HouseFurniture.isDummyObject(object.getId()))
			{
				// Replaces the one kept while it was attached
				targets.removeIf(other -> HouseFurniture.isDummyObject(other.getId())
					&& other.getLocalLocation().equals(object.getLocalLocation()));
			}
			if (HouseTargets.isTarget(object.getId()))
			{
				targets.add(object);
			}
		}
	}

	void objectRemoved(TileObject object)
	{
		HouseFurniture attached = scanner.getAttachedDummy();
		if (attached == null || HouseFurniture.fromObjectId(object.getId()) != attached)
		{
			targets.remove(object);
		}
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
		log.debug("Guide to {} {}: {}", ended.target.getName(), ended.target.getDestination(), status);
		eventBus.post(HouseMessages.guideStatus(ended.target.getName(), ended.target.getDestination(), status, ended.id));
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
		// Shown as soon as it appears, but only missing once the whole house has loaded
		List<TileObject> found = scanner.isOwnHouse() ? findTargets() : Collections.emptyList();
		if (found.isEmpty())
		{
			if (scanner.isSettled() || !scanner.isOwnHouse() && isRuledOut())
			{
				stop("not-built");
			}
			else if (!shown)
			{
				report("waiting");
			}
			return;
		}
		if (!shown)
		{
			shownTick = now;
		}
		show(found);
	}

	private boolean isRuledOut()
	{
		HouseData house = store.load();
		return house.isFullyScanned() && !request.target.mayBeBuilt(house);
	}

	private List<TileObject> findTargets()
	{
		List<TileObject> found = targets.stream()
			.filter(object -> request.target.isObject(object.getId()))
			.collect(Collectors.toList());
		if (found.isEmpty() && PortalNexus.destinations(client::getVarbitValue).contains(request.target.getName()))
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
		labelObject = nearest;
		label = request.target.label(client, nearest.getId());
		outlineNpc = outlineObject == null ? null : dummyAt(area(nearest));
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

	private NPC dummyAt(Rectangle area)
	{
		return dummies.stream()
			.filter(npc -> area.contains(npc.getLocalLocation().getSceneX(), npc.getLocalLocation().getSceneY()))
			.findFirst()
			.orElse(null);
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
		labelObject = null;
		label = null;
		outlineNpc = null;
		path = Collections.emptyList();
	}

	private void report(String status)
	{
		if (!status.equals(lastStatus))
		{
			lastStatus = status;
			log.debug("Guide to {} {}: {}", request.target.getName(), request.target.getDestination(), status);
			eventBus.post(HouseMessages.guideStatus(request.target.getName(), request.target.getDestination(), status,
				request.id));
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
