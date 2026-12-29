package com.pohapi;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

/**
 * The scene of one house as the game client has it: which squares are loaded, what is in the way on each floor, and
 * the walls, doors and objects. Coordinates are scene tiles. Everything it is not told answers null, 0, false or an
 * empty collection.
 */
final class FakeHouse
{
	/** A set holds the first few of these in the order of their numbers, so that a test can decide on that order. */
	abstract static class NumberedObject implements GameObject
	{
		private int number;

		/** Final, because a mock would otherwise answer with a hash code of its own. */
		@Override
		public final int hashCode()
		{
			return number;
		}
	}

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

	/** Kept here. Mockito does not, so one made for a single answer could be gone while it gives it. */
	private static final ObjectComposition CLOSED_DOOR_DEFINITION = withAction("Open");
	private static final ObjectComposition OPEN_DOOR_DEFINITION = withAction("Close");
	private static final ObjectComposition OTHER_DEFINITION = withAction(null);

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
	/** How many game objects have been made for this scene. */
	private int made;

	final WorldView worldView = fake(WorldView.class);
	final Player localPlayer = fake(Player.class);

	FakeHouse()
	{
		for (int[][] floor : squares)
		{
			for (int[] column : floor)
			{
				Arrays.fill(column, NOT_LOADED);
			}
		}
		CollisionData[] collisionMaps = Arrays.stream(flags).map(FakeHouse::collisionMap).toArray(CollisionData[]::new);
		when(worldView.isTopLevel()).thenReturn(true);
		when(worldView.isInstance()).thenAnswer(call -> instance);
		when(worldView.getBaseX()).thenAnswer(call -> base.getX());
		when(worldView.getBaseY()).thenAnswer(call -> base.getY());
		when(worldView.getSizeX()).thenReturn(SIZE);
		when(worldView.getSizeY()).thenReturn(SIZE);
		when(worldView.getPlane()).thenAnswer(call -> playerFloor);
		when(worldView.getCollisionMaps()).thenReturn(collisionMaps);
		when(worldView.getInstanceTemplateChunks()).thenReturn(squares);

		when(localPlayer.getWorldLocation())
			.thenAnswer(call -> new WorldPoint(base.getX() + playerX, base.getY() + playerY, playerFloor));
		when(localPlayer.getLocalLocation()).thenAnswer(call -> LocalPoint.fromScene(drawnX, drawnY, worldView));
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
		NumberedObject object = fake(NumberedObject.class);
		object.number = ++made;
		place(object, id, floor, x, y);
		// The client gives the middle of the object
		LocalPoint middle = LocalPoint.fromScene(x, y, worldView)
			.plus((width - 1) * Perspective.LOCAL_HALF_TILE_SIZE, (height - 1) * Perspective.LOCAL_HALF_TILE_SIZE);
		when(object.getLocalLocation()).thenReturn(middle);
		when(object.getSceneMinLocation()).thenReturn(new Point(x, y));
		when(object.getSceneMaxLocation()).thenReturn(new Point(x + width - 1, y + height - 1));
		when(object.getConfig()).thenReturn(rotation << 6);
		return object;
	}

	/** Hangs on a wall, such as a mounted amulet of glory. It is not in the way. */
	DecorativeObject decoration(int id, int floor, int x, int y)
	{
		return place(fake(DecorativeObject.class), id, floor, x, y);
	}

	/** An NPC on one tile, such as a combat dummy with something attached. It sets no collision flags. */
	NPC npc(int npcId, int floor, int x, int y)
	{
		LocalPoint middle = LocalPoint.fromScene(x, y, worldView);
		NPC npc = fake(NPC.class);
		when(npc.getId()).thenReturn(npcId);
		when(npc.getWorldLocation()).thenAnswer(call -> new WorldPoint(base.getX() + x, base.getY() + y, floor));
		when(npc.getLocalLocation()).thenReturn(middle);
		npcs.add(npc);
		return npc;
	}

	/** Lies on the ground, such as a trapdoor. It is not in the way. */
	GroundObject onGround(int id, int floor, int x, int y)
	{
		return place(fake(GroundObject.class), id, floor, x, y);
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
		WallObject wall = place(fake(WallObject.class), id, floor, x, y);
		when(wall.getOrientationA()).thenReturn(side);
		return wall;
	}

	/** A wall along two sides of a tile, which is one object with an orientation for each. */
	WallObject cornerWall(int floor, int x, int y, int side, int secondSide)
	{
		block(floor, x, y, side);
		block(floor, x, y, secondSide);
		WallObject wall = place(fake(WallObject.class), WALL, floor, x, y);
		when(wall.getOrientationA()).thenReturn(side);
		when(wall.getOrientationB()).thenReturn(secondSide);
		return wall;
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

	/** Puts an object on a single tile of the scene. */
	private <T extends TileObject> T place(T object, int id, int floor, int x, int y)
	{
		LocalPoint middle = LocalPoint.fromScene(x, y, worldView);
		when(object.getId()).thenReturn(id);
		when(object.getPlane()).thenReturn(floor);
		when(object.getWorldView()).thenReturn(worldView);
		when(object.getLocalLocation()).thenReturn(middle);
		objects.add(object);
		return object;
	}

	private static int movementFlag(int side)
	{
		return side == WEST ? CollisionDataFlag.BLOCK_MOVEMENT_WEST
			: side == NORTH ? CollisionDataFlag.BLOCK_MOVEMENT_NORTH
			: side == EAST ? CollisionDataFlag.BLOCK_MOVEMENT_EAST
			: CollisionDataFlag.BLOCK_MOVEMENT_SOUTH;
	}

	private static CollisionData collisionMap(int[][] floor)
	{
		CollisionData map = fake(CollisionData.class);
		when(map.getFlags()).thenReturn(floor);
		return map;
	}

	/** Doors are the only objects with something to do. */
	static ObjectComposition definition(int id)
	{
		return id == CLOSED_DOOR ? CLOSED_DOOR_DEFINITION : id == OPEN_DOOR ? OPEN_DOOR_DEFINITION : OTHER_DEFINITION;
	}

	private static ObjectComposition withAction(String action)
	{
		String[] actions = {action, null, null, null, null};
		ObjectComposition definition = fake(ObjectComposition.class);
		when(definition.getActions()).thenReturn(actions);
		return definition;
	}

	/** Compares by identity, as the client's own objects do. Does not keep its calls, which can be very many. */
	static <T> T fake(Class<T> type)
	{
		return mock(type, withSettings().stubOnly());
	}
}
