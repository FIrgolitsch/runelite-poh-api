package com.pohapi;

import java.lang.reflect.Array;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.runelite.api.Client;
import net.runelite.api.CollisionData;
import net.runelite.api.CollisionDataFlag;
import net.runelite.api.DecorativeObject;
import net.runelite.api.GameObject;
import net.runelite.api.GameState;
import net.runelite.api.GroundObject;
import net.runelite.api.NPC;
import net.runelite.api.ObjectComposition;
import net.runelite.api.Perspective;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.TileObject;
import net.runelite.api.WallObject;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;

/**
 * The scene of one house as the game client has it: which squares are loaded, what is in the way on each floor, and
 * the walls, doors and objects. Coordinates are scene tiles. Everything it is not told answers null, 0 or false.
 */
final class FakeHouse
{
	/** Tiles along each side of a scene. */
	static final int SIZE = 104;
	/** The game loads a house in squares of this many tiles. */
	static final int ROOM = 8;
	/** Sides of a tile, as a wall object has them. */
	static final int WEST = 1;
	static final int NORTH = 2;
	static final int EAST = 4;
	static final int SOUTH = 8;
	/** Made-up object IDs. */
	static final int CLOSED_DOOR = 900001;
	static final int OPEN_DOOR = 900002;
	static final int WALL = 900003;

	private static final int FLOORS = 4;
	private static final int NOT_LOADED = -1;

	final Map<Integer, Integer> varbits = new HashMap<>();
	final Map<Integer, Integer> varps = new HashMap<>();
	GameState state = GameState.LOGGED_IN;
	int tick = 100;

	/** The south-west corner of the scene. */
	WorldPoint base = new WorldPoint(6400, 3200, 0);
	/** Houses are instances, towns are not. */
	boolean instance = true;
	/** Everything put in the scene, in order. */
	final List<TileObject> objects = new ArrayList<>();
	/** The NPCs of the scene, in order. */
	final List<NPC> npcs = new ArrayList<>();

	private final int[][][] flags = new int[FLOORS][SIZE][SIZE];
	private final int[][][] squares = new int[FLOORS][SIZE / ROOM][SIZE / ROOM];
	private int playerFloor;
	private int playerX;
	private int playerY;
	private int drawnX;
	private int drawnY;
	/** How many objects have been made for this scene. */
	private int made;

	private final CollisionData[] collisionMaps = Arrays.stream(flags)
		.map(floor -> fake(CollisionData.class, Map.of("getFlags", arguments -> floor)))
		.toArray(CollisionData[]::new);

	private final WorldView worldView = fake(WorldView.class, Map.of(
		"isTopLevel", arguments -> true,
		"isInstance", arguments -> instance,
		"getBaseX", arguments -> base.getX(),
		"getBaseY", arguments -> base.getY(),
		"getSizeX", arguments -> SIZE,
		"getSizeY", arguments -> SIZE,
		"getPlane", arguments -> playerFloor,
		"getCollisionMaps", arguments -> collisionMaps,
		"getInstanceTemplateChunks", arguments -> squares));

	private final Player localPlayer = fake(Player.class, Map.of(
		"getWorldLocation", arguments -> new WorldPoint(base.getX() + playerX, base.getY() + playerY, playerFloor),
		"getLocalLocation", arguments -> LocalPoint.fromScene(drawnX, drawnY, worldView)));

	final Client client = fake(Client.class, Map.of(
		"isClientThread", arguments -> true,
		"getGameState", arguments -> state,
		"getTickCount", arguments -> tick,
		"getTopLevelWorldView", arguments -> worldView,
		"getLocalPlayer", arguments -> localPlayer,
		"getVarbitValue", arguments -> varbits.getOrDefault((Integer) arguments[0], 0),
		"getVarpValue", arguments -> varps.getOrDefault((Integer) arguments[0], 0),
		"getObjectDefinition", arguments -> definition((Integer) arguments[0])));

	FakeHouse()
	{
		for (int[][] floor : squares)
		{
			for (int[] column : floor)
			{
				Arrays.fill(column, NOT_LOADED);
			}
		}
	}

	/** Loads squares with open ground, counted in squares from the south-west corner. All others are not loaded. */
	void rooms(int floor, int roomX, int roomY, int wide, int high)
	{
		for (int x = roomX; x < roomX + wide; x++)
		{
			Arrays.fill(squares[floor][x], roomY, roomY + high, 0);
		}
	}

	/** Puts the player there, and makes the client show that floor. */
	void standAt(int floor, int x, int y)
	{
		playerFloor = floor;
		playerX = x;
		playerY = y;
		drawnAt(x, y);
	}

	/** Where the client draws the player, which is behind where the server has them while they move. */
	void drawnAt(int x, int y)
	{
		drawnX = x;
		drawnY = y;
	}

	/** Adds {@link CollisionDataFlag} bits to a tile. */
	void flag(int floor, int x, int y, int collisionFlags)
	{
		flags[floor][x][y] |= collisionFlags;
	}

	/** Furniture or stairs, which block their tiles. */
	GameObject object(int id, int floor, int x, int y, int width, int height, int rotation)
	{
		for (int i = x; i < x + width; i++)
		{
			for (int j = y; j < y + height; j++)
			{
				flag(floor, i, j, CollisionDataFlag.BLOCK_MOVEMENT_OBJECT);
			}
		}
		Map<String, Function<Object[], Object>> answers = placed(id, floor, x, y);
		// The client gives the middle of the object
		answers.put("getLocalLocation", arguments -> LocalPoint.fromScene(x, y, worldView)
			.plus((width - 1) * Perspective.LOCAL_HALF_TILE_SIZE, (height - 1) * Perspective.LOCAL_HALF_TILE_SIZE));
		answers.put("getSceneMinLocation", arguments -> new Point(x, y));
		answers.put("getSceneMaxLocation", arguments -> new Point(x + width - 1, y + height - 1));
		answers.put("getConfig", arguments -> rotation << 6);
		return add(fake(GameObject.class, answers));
	}

	/** Hangs on a wall, such as a mounted amulet of glory. It is not in the way. */
	DecorativeObject decoration(int id, int floor, int x, int y)
	{
		return add(fake(DecorativeObject.class, placed(id, floor, x, y)));
	}

	/** An NPC on one tile, such as a combat dummy with something attached. It sets no collision flags. */
	NPC npc(int npcId, int floor, int x, int y)
	{
		NPC npc = fake(NPC.class, Map.of(
			"getId", arguments -> npcId,
			"getWorldLocation", arguments -> new WorldPoint(base.getX() + x, base.getY() + y, floor),
			"getLocalLocation", arguments -> LocalPoint.fromScene(x, y, worldView)));
		npcs.add(npc);
		return npc;
	}

	/** Lies on the ground, such as a trapdoor. It is not in the way. */
	GroundObject onGround(int id, int floor, int x, int y)
	{
		return add(fake(GroundObject.class, placed(id, floor, x, y)));
	}

	/** A wall that is not a door, in the way on both sides of it. */
	WallObject wall(int floor, int x, int y, int side)
	{
		return wall(WALL, floor, x, y, side, true);
	}

	/** In the way on both sides of it. */
	WallObject closedDoor(int floor, int x, int y, int side)
	{
		return wall(CLOSED_DOOR, floor, x, y, side, true);
	}

	/**
	 * @param side where the open door stands, which is not the doorway
	 * @param solid whether it is in the way there, as in most house styles
	 */
	WallObject openDoor(int floor, int x, int y, int side, boolean solid)
	{
		return wall(OPEN_DOOR, floor, x, y, side, solid);
	}

	/** @param solid whether it is in the way, on both sides of it */
	WallObject wall(int id, int floor, int x, int y, int side, boolean solid)
	{
		if (solid)
		{
			block(floor, x, y, side);
		}
		Map<String, Function<Object[], Object>> answers = placed(id, floor, x, y);
		answers.put("getOrientationA", arguments -> side);
		return add(fake(WallObject.class, answers));
	}

	/** A wall along two sides of a tile, which is one object with an orientation for each. */
	WallObject cornerWall(int floor, int x, int y, int side, int secondSide)
	{
		block(floor, x, y, side);
		block(floor, x, y, secondSide);
		Map<String, Function<Object[], Object>> answers = placed(WALL, floor, x, y);
		answers.put("getOrientationA", arguments -> side);
		answers.put("getOrientationB", arguments -> secondSide);
		return add(fake(WallObject.class, answers));
	}

	/** Blocks the way over one side of a tile, from both of its sides. */
	private void block(int floor, int x, int y, int side)
	{
		int dx = side == WEST ? -1 : side == EAST ? 1 : 0;
		int dy = side == SOUTH ? -1 : side == NORTH ? 1 : 0;
		int opposite = side == WEST ? EAST : side == EAST ? WEST : side == NORTH ? SOUTH : NORTH;
		flag(floor, x, y, movementFlag(side));
		flag(floor, x + dx, y + dy, movementFlag(opposite));
	}

	private <T extends TileObject> T add(T object)
	{
		objects.add(object);
		return object;
	}

	/** What every object answers, for one that is on a single tile. */
	private Map<String, Function<Object[], Object>> placed(int id, int floor, int x, int y)
	{
		// The hash code, so that a test decides in which order a set holds the first few objects of a scene
		int number = ++made;
		return new HashMap<>(Map.of(
			"hashCode", arguments -> number,
			"getId", arguments -> id,
			"getPlane", arguments -> floor,
			"getWorldView", arguments -> worldView,
			"getLocalLocation", arguments -> LocalPoint.fromScene(x, y, worldView)));
	}

	private static int movementFlag(int side)
	{
		return side == WEST ? CollisionDataFlag.BLOCK_MOVEMENT_WEST
			: side == NORTH ? CollisionDataFlag.BLOCK_MOVEMENT_NORTH
			: side == EAST ? CollisionDataFlag.BLOCK_MOVEMENT_EAST
			: CollisionDataFlag.BLOCK_MOVEMENT_SOUTH;
	}

	private static ObjectComposition definition(int id)
	{
		String[] actions = new String[5];
		actions[0] = id == CLOSED_DOOR ? "Open" : id == OPEN_DOOR ? "Close" : null;
		return fake(ObjectComposition.class, Map.of("getActions", arguments -> actions));
	}

	/**
	 * Objects compare by identity, as real ones do.
	 *
	 * @param answers by method name, from the arguments
	 */
	@SuppressWarnings("unchecked")
	static <T> T fake(Class<T> type, Map<String, Function<Object[], Object>> answers)
	{
		return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, arguments) ->
		{
			Function<Object[], Object> answer = answers.get(method.getName());
			if (answer != null)
			{
				return answer.apply(arguments);
			}
			switch (method.getName())
			{
				case "equals":
					return proxy == arguments[0];
				case "hashCode":
					return System.identityHashCode(proxy);
				case "toString":
					return "Fake " + type.getSimpleName();
				default:
					return emptyValue(method.getReturnType());
			}
		});
	}

	private static Object emptyValue(Class<?> type)
	{
		return type.isPrimitive() && type != void.class ? Array.get(Array.newInstance(type, 1), 0) : null;
	}
}
