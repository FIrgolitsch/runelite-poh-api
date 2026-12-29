package com.pohapi;

import java.awt.Point;
import java.awt.Rectangle;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.runelite.api.CollisionDataFlag;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import org.junit.Test;

public class HousePathTest
{
	private final int[][] flags = new int[10][10];

	/** A wall from south to north, between x 4 and 5. */
	private void wall(int fromY, int toY)
	{
		for (int y = fromY; y <= toY; y++)
		{
			flags[4][y] |= CollisionDataFlag.BLOCK_MOVEMENT_EAST;
			flags[5][y] |= CollisionDataFlag.BLOCK_MOVEMENT_WEST;
		}
	}

	private List<Point> find(int x, int y, Rectangle target)
	{
		return HousePath.find(flags, new Point(x, y), target);
	}

	@Test
	public void walksStraightAndStopsNextToTheTarget()
	{
		flags[5][1] = CollisionDataFlag.BLOCK_MOVEMENT_OBJECT;
		List<Point> path = find(1, 1, new Rectangle(5, 1, 1, 1));
		assertEquals(3, path.size());
		assertEquals(new Point(4, 1), path.get(2));
	}

	@Test
	public void needsNoStepsWhenAlreadyThere()
	{
		assertEquals(Collections.emptyList(), find(4, 1, new Rectangle(5, 1, 2, 2)));
	}

	@Test
	public void walksAroundWalls()
	{
		wall(0, 8);
		List<Point> path = find(4, 0, new Rectangle(5, 0, 1, 1));
		// 9 up, 1 across and 8 down, because a wall end cannot be cut diagonally
		assertEquals(18, path.size());
	}

	@Test
	public void cannotReachThroughWalls()
	{
		wall(0, 9);
		assertNull(find(4, 4, new Rectangle(5, 4, 1, 1)));
	}

	@Test
	public void removedWallCanBeWalkedThroughFromEitherSide()
	{
		wall(0, 9);
		HousePath.removeWall(flags, 5, 4, 1);
		assertNotNull(find(1, 1, new Rectangle(8, 8, 1, 1)));
		assertNotNull(find(8, 8, new Rectangle(1, 1, 1, 1)));

		wall(4, 4);
		HousePath.removeWall(flags, 4, 4, 4);
		assertNotNull(find(1, 1, new Rectangle(8, 8, 1, 1)));
		assertNotNull(find(8, 8, new Rectangle(1, 1, 1, 1)));
	}

	@Test
	public void keptWallBlocksAgainFromBothSides()
	{
		wall(0, 9);
		int[][] original = Arrays.stream(flags).map(int[]::clone).toArray(int[][]::new);
		HousePath.removeWall(flags, 5, 4, 1);
		// The same edge, from the tile on the other side of it
		HousePath.keepWall(flags, original, 4, 4, 4);
		assertNull(find(1, 1, new Rectangle(8, 8, 1, 1)));
		assertNull(find(8, 8, new Rectangle(1, 1, 1, 1)));
	}

	@Test
	public void keepingAWallAddsNothingThatWasNotThere()
	{
		HousePath.keepWall(flags, new int[10][10], 4, 4, 1 | 2 | 4 | 8);
		assertArrayEquals(new int[10][10], flags);
	}

	@Test
	public void doesNotCutCorners()
	{
		flags[2][1] = CollisionDataFlag.BLOCK_MOVEMENT_OBJECT;
		List<Point> path = find(1, 1, new Rectangle(2, 2, 1, 1));
		assertEquals(Collections.singletonList(new Point(1, 2)), path);
	}

	@Test
	public void distancesMatchTheRoutes()
	{
		wall(0, 8);
		flags[7][3] = CollisionDataFlag.BLOCK_MOVEMENT_OBJECT;
		int[][] distances = HousePath.distances(flags, new Point(1, 1));
		for (Rectangle target : new Rectangle[]{new Rectangle(5, 0, 1, 1), new Rectangle(7, 3, 1, 1),
			new Rectangle(1, 1, 2, 2), new Rectangle(2, 1, 1, 1), new Rectangle(8, 8, 2, 2)})
		{
			assertEquals(find(1, 1, target).size(), HousePath.distance(flags, distances, target));
		}
		wall(9, 9);
		assertEquals(-1, HousePath.distance(flags, HousePath.distances(flags, new Point(1, 1)), new Rectangle(7, 3, 1, 1)));
	}
}
