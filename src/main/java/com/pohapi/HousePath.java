package com.pohapi;

import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;
import static net.runelite.api.CollisionDataFlag.BLOCK_MOVEMENT_EAST;
import static net.runelite.api.CollisionDataFlag.BLOCK_MOVEMENT_FULL;
import static net.runelite.api.CollisionDataFlag.BLOCK_MOVEMENT_NORTH;
import static net.runelite.api.CollisionDataFlag.BLOCK_MOVEMENT_NORTH_EAST;
import static net.runelite.api.CollisionDataFlag.BLOCK_MOVEMENT_NORTH_WEST;
import static net.runelite.api.CollisionDataFlag.BLOCK_MOVEMENT_OBJECT;
import static net.runelite.api.CollisionDataFlag.BLOCK_MOVEMENT_SOUTH;
import static net.runelite.api.CollisionDataFlag.BLOCK_MOVEMENT_SOUTH_EAST;
import static net.runelite.api.CollisionDataFlag.BLOCK_MOVEMENT_SOUTH_WEST;
import static net.runelite.api.CollisionDataFlag.BLOCK_MOVEMENT_WEST;

/**
 * Finds the shortest walk through a scene. Coordinates are scene tiles, where north is a higher y.
 */
final class HousePath
{
	private static final int BLOCKED = BLOCK_MOVEMENT_FULL | BLOCK_MOVEMENT_OBJECT;
	private static final int[][] STEPS = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}, {-1, -1}, {1, -1}, {-1, 1}, {1, 1}};

	private HousePath()
	{
	}

	/**
	 * Removes a wall from the collision flags, on both sides of it.
	 *
	 * @param orientation as in WallObject: 1 west, 2 north, 4 east, 8 south
	 */
	static void removeWall(int[][] flags, int x, int y, int orientation)
	{
		if ((orientation & 1) != 0)
		{
			clear(flags, x, y, BLOCK_MOVEMENT_WEST);
			clear(flags, x - 1, y, BLOCK_MOVEMENT_EAST);
		}
		if ((orientation & 2) != 0)
		{
			clear(flags, x, y, BLOCK_MOVEMENT_NORTH);
			clear(flags, x, y + 1, BLOCK_MOVEMENT_SOUTH);
		}
		if ((orientation & 4) != 0)
		{
			clear(flags, x, y, BLOCK_MOVEMENT_EAST);
			clear(flags, x + 1, y, BLOCK_MOVEMENT_WEST);
		}
		if ((orientation & 8) != 0)
		{
			clear(flags, x, y, BLOCK_MOVEMENT_SOUTH);
			clear(flags, x, y - 1, BLOCK_MOVEMENT_NORTH);
		}
	}

	/**
	 * Puts a wall back that removing something else on the same edge took away, on both sides of it.
	 *
	 * @param original the flags before anything was removed. Nothing is added that was not in them
	 * @param orientation as in WallObject: 1 west, 2 north, 4 east, 8 south
	 */
	static void keepWall(int[][] flags, int[][] original, int x, int y, int orientation)
	{
		if ((orientation & 1) != 0)
		{
			keep(flags, original, x, y, BLOCK_MOVEMENT_WEST);
			keep(flags, original, x - 1, y, BLOCK_MOVEMENT_EAST);
		}
		if ((orientation & 2) != 0)
		{
			keep(flags, original, x, y, BLOCK_MOVEMENT_NORTH);
			keep(flags, original, x, y + 1, BLOCK_MOVEMENT_SOUTH);
		}
		if ((orientation & 4) != 0)
		{
			keep(flags, original, x, y, BLOCK_MOVEMENT_EAST);
			keep(flags, original, x + 1, y, BLOCK_MOVEMENT_WEST);
		}
		if ((orientation & 8) != 0)
		{
			keep(flags, original, x, y, BLOCK_MOVEMENT_SOUTH);
			keep(flags, original, x, y - 1, BLOCK_MOVEMENT_NORTH);
		}
	}

	/**
	 * Returns the tiles to walk to stand on or next to the target, without the start tile, or null if there is no way.
	 */
	static List<Point> find(int[][] flags, Point start, Rectangle target)
	{
		if (!inside(flags, start.x, start.y))
		{
			return null;
		}
		Point[][] from = new Point[flags.length][flags[0].length];
		ArrayDeque<Point> queue = new ArrayDeque<>();
		from[start.x][start.y] = start;
		queue.add(start);
		while (!queue.isEmpty())
		{
			Point tile = queue.remove();
			if (reaches(flags, tile, target))
			{
				LinkedList<Point> path = new LinkedList<>();
				for (Point step = tile; !step.equals(start); step = from[step.x][step.y])
				{
					path.addFirst(step);
				}
				return path;
			}
			for (int[] step : STEPS)
			{
				int x = tile.x + step[0];
				int y = tile.y + step[1];
				if (inside(flags, x, y) && from[x][y] == null && canStep(flags, tile.x, tile.y, step[0], step[1]))
				{
					from[x][y] = tile;
					queue.add(new Point(x, y));
				}
			}
		}
		return null;
	}

	/** Returns how many tiles it is to walk to every tile, or -1 if there is no way. */
	static int[][] distances(int[][] flags, Point start)
	{
		int[][] distances = new int[flags.length][flags[0].length];
		for (int[] column : distances)
		{
			Arrays.fill(column, -1);
		}
		if (!inside(flags, start.x, start.y))
		{
			return distances;
		}
		ArrayDeque<Point> queue = new ArrayDeque<>();
		distances[start.x][start.y] = 0;
		queue.add(start);
		while (!queue.isEmpty())
		{
			Point tile = queue.remove();
			for (int[] step : STEPS)
			{
				int x = tile.x + step[0];
				int y = tile.y + step[1];
				if (inside(flags, x, y) && distances[x][y] < 0 && canStep(flags, tile.x, tile.y, step[0], step[1]))
				{
					distances[x][y] = distances[tile.x][tile.y] + 1;
					queue.add(new Point(x, y));
				}
			}
		}
		return distances;
	}

	/** Returns whether a player can stand on the tile. */
	static boolean isOpen(int[][] flags, int x, int y)
	{
		return inside(flags, x, y) && (flags[x][y] & BLOCKED) == 0;
	}

	/**
	 * Returns the steps that can be taken from the tile, or 0 if nobody can stand on it. The bits, from the lowest, are
	 * west, east, south, north, south-west, south-east, north-west and north-east.
	 */
	static int steps(int[][] flags, int x, int y)
	{
		if (!isOpen(flags, x, y))
		{
			return 0;
		}
		int steps = 0;
		for (int i = 0; i < STEPS.length; i++)
		{
			if (inside(flags, x + STEPS[i][0], y + STEPS[i][1]) && canStep(flags, x, y, STEPS[i][0], STEPS[i][1]))
			{
				steps |= 1 << i;
			}
		}
		return steps;
	}

	/** Returns the distance to stand on or next to the target, or -1 if there is no way. */
	static int distance(int[][] flags, int[][] distances, Rectangle target)
	{
		int nearest = -1;
		for (int x = target.x - 1; x <= target.x + target.width; x++)
		{
			for (int y = target.y - 1; y <= target.y + target.height; y++)
			{
				if (inside(flags, x, y) && distances[x][y] >= 0 && (nearest < 0 || distances[x][y] < nearest)
					&& reaches(flags, new Point(x, y), target))
				{
					nearest = distances[x][y];
				}
			}
		}
		return nearest;
	}

	/** Returns whether the target can be used from the tile: it covers the tile, or lies beside it with no wall between. */
	static boolean reaches(int[][] flags, Point tile, Rectangle target)
	{
		if (target.contains(tile))
		{
			return true;
		}
		int walls = flags[tile.x][tile.y];
		return target.contains(tile.x - 1, tile.y) && (walls & BLOCK_MOVEMENT_WEST) == 0
			|| target.contains(tile.x + 1, tile.y) && (walls & BLOCK_MOVEMENT_EAST) == 0
			|| target.contains(tile.x, tile.y - 1) && (walls & BLOCK_MOVEMENT_SOUTH) == 0
			|| target.contains(tile.x, tile.y + 1) && (walls & BLOCK_MOVEMENT_NORTH) == 0;
	}

	private static boolean canStep(int[][] flags, int x, int y, int dx, int dy)
	{
		int horizontal = dx < 0 ? BLOCK_MOVEMENT_EAST : dx > 0 ? BLOCK_MOVEMENT_WEST : 0;
		int vertical = dy < 0 ? BLOCK_MOVEMENT_NORTH : dy > 0 ? BLOCK_MOVEMENT_SOUTH : 0;
		int walls = BLOCKED | horizontal | vertical;
		if (dx == 0 || dy == 0)
		{
			return (flags[x + dx][y + dy] & walls) == 0;
		}
		int corner = dx < 0
			? dy < 0 ? BLOCK_MOVEMENT_NORTH_EAST : BLOCK_MOVEMENT_SOUTH_EAST
			: dy < 0 ? BLOCK_MOVEMENT_NORTH_WEST : BLOCK_MOVEMENT_SOUTH_WEST;
		return (flags[x + dx][y + dy] & (walls | corner)) == 0
			&& canStep(flags, x, y, dx, 0)
			&& canStep(flags, x, y, 0, dy);
	}

	private static void clear(int[][] flags, int x, int y, int flag)
	{
		if (inside(flags, x, y))
		{
			flags[x][y] &= ~flag;
		}
	}

	private static void keep(int[][] flags, int[][] original, int x, int y, int flag)
	{
		if (inside(flags, x, y))
		{
			flags[x][y] |= original[x][y] & flag;
		}
	}

	private static boolean inside(int[][] flags, int x, int y)
	{
		return x >= 0 && y >= 0 && x < flags.length && y < flags[x].length;
	}
}
