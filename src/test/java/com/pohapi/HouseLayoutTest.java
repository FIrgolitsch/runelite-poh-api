package com.pohapi;

import java.awt.Point;
import java.awt.Rectangle;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.runelite.api.CollisionDataFlag;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * The layout of drawn floors. Arrays are indexed by x and then y, and north is a higher y.
 */
public class HouseLayoutTest
{
	/** The exit portal of the drawn floors. */
	private static final Rectangle PORTAL = new Rectangle(1, 1, 2, 2);
	/** Just north of that portal. */
	private static final Point START = new Point(1, 3);

	@Test
	public void emptyRoomIsThreeRowsOfSteps()
	{
		int[][] flags = blocked(10, 8);
		open(flags, new Rectangle(4, 3, 3, 3));
		// The portal is two tiles west of the room's south-west tile
		Map<?, ?> layout = message(build(new int[][][]{flags}, 0, new Rectangle(2, 3, 2, 2)));

		assertEquals(Map.of("floor", 0, "x", 0, "y", 2), layout.get("start"));
		assertEquals(List.of(Map.of("floor", 0, "x", 2, "y", 0, "width", 3, "height", 3,
			"steps", List.of("8acb49", "aeff5d", "263715"))), layout.get("floors"));
		assertEquals(List.of(), layout.get("pieces"));
		assertEquals(List.of(), layout.get("connections"));
		assertEquals(9, new LayoutReader(layout).tiles(0));
	}

	@Test
	public void floorsAreCountedFromThePortalsFloorAndEmptyOnesAreLeftOut()
	{
		int[][] room = blocked(10, 8);
		open(room, new Rectangle(4, 3, 3, 3));
		// Below the portal's floor, the portal's floor, one that is not loaded and one nobody can stand on
		int[][][] flags = {room, room, null, blocked(10, 8)};

		LayoutReader reader = new LayoutReader(message(build(flags, 1, new Rectangle(2, 3, 2, 2))));

		assertEquals(List.of(-1, 0), reader.floors());
	}

	@Test
	public void readerWalksADrawnFloorAsTheHouseDoes()
	{
		int[][] flags = new int[12][10];
		block(flags, PORTAL);
		// A wall between x 5 and 6 with a doorway at y 7, and a blocked tile east of the doorway
		for (int y = 0; y < 10; y++)
		{
			if (y != 7)
			{
				wallEast(flags, 5, y);
			}
		}
		block(flags, new Rectangle(7, 7, 1, 1));

		Map<List<Integer>, Integer> walk = assertWalksAsTheHouse("drawn floor", flags);

		// 10,3: 4 diagonal steps to 5,7, 1 through the doorway and 5 on, because the first of those cannot be diagonal
		assertEquals(Integer.valueOf(10), walk.get(List.of(0, 9, 2)));
	}

	@Test
	public void readerWalksRandomFloorsAsTheHouseDoes()
	{
		int reached = 0;
		for (int seed = 0; seed < 20; seed++)
		{
			reached += assertWalksAsTheHouse("seed " + seed, randomFloor(new Random(seed))).size();
		}
		// Guards against floors that are all closed off, which would compare next to nothing
		assertTrue(String.valueOf(reached), reached > 2000);
	}

	/** Walks the floor from its message alone and expects what {@link HousePath} measures, for every tile. */
	private static Map<List<Integer>, Integer> assertWalksAsTheHouse(String floor, int[][] flags)
	{
		LayoutReader reader = new LayoutReader(message(build(new int[][][]{flags}, 0, PORTAL)));
		int[][] distances = HousePath.distances(flags, START);
		Map<List<Integer>, Integer> expected = new HashMap<>();
		for (int x = 0; x < flags.length; x++)
		{
			for (int y = 0; y < flags[x].length; y++)
			{
				if (distances[x][y] >= 0)
				{
					expected.put(List.of(0, x - PORTAL.x, y - PORTAL.y), distances[x][y]);
				}
			}
		}
		Map<List<Integer>, Integer> walk = reader.walk(reader.start());
		assertEquals(floor, expected, walk);
		return walk;
	}

	/** A floor of 24 by 24 tiles with walls, corner pillars and blocked tiles, and the portal on it. */
	private static int[][] randomFloor(Random random)
	{
		int[][] flags = new int[24][24];
		for (int x = 0; x < 24; x++)
		{
			for (int y = 0; y < 24; y++)
			{
				if (random.nextInt(8) == 0)
				{
					flags[x][y] |= random.nextBoolean()
						? CollisionDataFlag.BLOCK_MOVEMENT_FULL : CollisionDataFlag.BLOCK_MOVEMENT_OBJECT;
				}
				if (x < 23 && random.nextInt(8) == 0)
				{
					wallEast(flags, x, y);
				}
				if (y < 23 && random.nextInt(8) == 0)
				{
					flags[x][y] |= CollisionDataFlag.BLOCK_MOVEMENT_NORTH;
					flags[x][y + 1] |= CollisionDataFlag.BLOCK_MOVEMENT_SOUTH;
				}
				if (x < 23 && y < 23 && random.nextInt(16) == 0)
				{
					// A pillar on the north-east corner of this tile
					flags[x][y] |= CollisionDataFlag.BLOCK_MOVEMENT_NORTH_EAST;
					flags[x + 1][y] |= CollisionDataFlag.BLOCK_MOVEMENT_NORTH_WEST;
					flags[x][y + 1] |= CollisionDataFlag.BLOCK_MOVEMENT_SOUTH_EAST;
					flags[x + 1][y + 1] |= CollisionDataFlag.BLOCK_MOVEMENT_SOUTH_WEST;
				}
			}
		}
		block(flags, PORTAL);
		flags[START.x][START.y] &= ~(CollisionDataFlag.BLOCK_MOVEMENT_FULL | CollisionDataFlag.BLOCK_MOVEMENT_OBJECT);
		return flags;
	}

	/** The layout of a house without pieces and connectors. */
	private static HouseLayout build(int[][][] flags, int portalPlane, Rectangle portal)
	{
		return HouseLayout.build(flags, portalPlane, portal, Collections.emptyList(), Collections.emptyList());
	}

	/** The houseLayout of a message. */
	private static Map<?, ?> message(HouseLayout layout)
	{
		Map<String, Object> data = new HashMap<>();
		HouseMessages.putLayout(data, layout);
		return (Map<?, ?>) data.get("houseLayout");
	}

	/** A floor nobody can stand on. */
	private static int[][] blocked(int width, int height)
	{
		int[][] flags = new int[width][height];
		for (int[] column : flags)
		{
			Arrays.fill(column, CollisionDataFlag.BLOCK_MOVEMENT_FULL);
		}
		return flags;
	}

	private static void open(int[][] flags, Rectangle area)
	{
		for (int x = area.x; x < area.x + area.width; x++)
		{
			Arrays.fill(flags[x], area.y, area.y + area.height, 0);
		}
	}

	private static void block(int[][] flags, Rectangle area)
	{
		for (int x = area.x; x < area.x + area.width; x++)
		{
			for (int y = area.y; y < area.y + area.height; y++)
			{
				flags[x][y] |= CollisionDataFlag.BLOCK_MOVEMENT_OBJECT;
			}
		}
	}

	/** A wall between the tile and the one east of it. */
	private static void wallEast(int[][] flags, int x, int y)
	{
		flags[x][y] |= CollisionDataFlag.BLOCK_MOVEMENT_EAST;
		flags[x + 1][y] |= CollisionDataFlag.BLOCK_MOVEMENT_WEST;
	}
}
