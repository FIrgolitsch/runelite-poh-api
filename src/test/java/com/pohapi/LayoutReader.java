package com.pohapi;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Walks a house from the houseLayout of a message alone, reading it as another plugin would. It knows nothing of the
 * game's walls. A tile is a list of floor, x and y. A connection is one tile, from any tile of one end to every tile
 * of the other.
 */
final class LayoutReader
{
	/** The steps of the bits of a tile, from the lowest: west, east, south, north, then the four diagonals. */
	private static final int[][] STEPS = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}, {-1, -1}, {1, -1}, {-1, 1}, {1, 1}};

	private final Map<?, ?> layout;

	LayoutReader(Map<?, ?> houseLayout)
	{
		layout = houseLayout;
	}

	List<Integer> start()
	{
		Map<?, ?> start = (Map<?, ?>) layout.get("start");
		return List.of(number(start, "floor"), number(start, "x"), number(start, "y"));
	}

	List<Integer> floors()
	{
		List<Integer> floors = new ArrayList<>();
		for (Map<?, ?> grid : maps("floors"))
		{
			floors.add(number(grid, "floor"));
		}
		return floors;
	}

	/** Returns how many tiles of the floor have a step. */
	int tiles(int floor)
	{
		int tiles = 0;
		for (Map<?, ?> grid : maps("floors"))
		{
			if (number(grid, "floor") != floor)
			{
				continue;
			}
			for (int x = number(grid, "x"); x < number(grid, "x") + number(grid, "width"); x++)
			{
				for (int y = number(grid, "y"); y < number(grid, "y") + number(grid, "height"); y++)
				{
					if (steps(floor, x, y) != 0)
					{
						tiles++;
					}
				}
			}
		}
		return tiles;
	}

	/** Returns the bits of the tile, or 0 if the layout does not describe it. */
	int steps(int floor, int x, int y)
	{
		for (Map<?, ?> grid : maps("floors"))
		{
			int column = x - number(grid, "x");
			int row = y - number(grid, "y");
			if (number(grid, "floor") == floor && column >= 0 && row >= 0 && column < number(grid, "width")
				&& row < number(grid, "height"))
			{
				String digits = (String) ((List<?>) grid.get("steps")).get(row);
				return Integer.parseInt(digits.substring(2 * column, 2 * column + 2), 16);
			}
		}
		return 0;
	}

	List<Map<?, ?>> pieces()
	{
		return maps("pieces");
	}

	List<Map<?, ?>> connections()
	{
		return maps("connections");
	}

	/** Returns the fewest tiles from the given one to every tile that can be reached. */
	Map<List<Integer>, Integer> walk(List<Integer> from)
	{
		Map<List<Integer>, Integer> walk = new HashMap<>();
		ArrayDeque<List<Integer>> queue = new ArrayDeque<>();
		walk.put(from, 0);
		queue.add(from);
		while (!queue.isEmpty())
		{
			List<Integer> tile = queue.remove();
			for (List<Integer> next : neighbours(tile))
			{
				if (walk.putIfAbsent(next, walk.get(tile) + 1) == null)
				{
					queue.add(next);
				}
			}
		}
		return walk;
	}

	/** Returns the distance to the nearest tile of a piece or of one end of a connection, or -1 if there is no way. */
	static int distance(Map<List<Integer>, Integer> walk, Map<?, ?> place)
	{
		int nearest = -1;
		for (List<Integer> tile : usedFrom(place))
		{
			Integer tiles = walk.get(tile);
			if (tiles != null && (nearest < 0 || tiles < nearest))
			{
				nearest = tiles;
			}
		}
		return nearest;
	}

	/** Returns the tiles a piece or one end of a connection can be used from. */
	private static List<List<Integer>> usedFrom(Map<?, ?> place)
	{
		List<List<Integer>> tiles = new ArrayList<>();
		for (Object entry : (List<?>) place.get("tiles"))
		{
			List<?> tile = (List<?>) entry;
			tiles.add(List.of(number(place, "floor"), (Integer) tile.get(0), (Integer) tile.get(1)));
		}
		return tiles;
	}

	/** Returns the tiles one tile away. */
	private List<List<Integer>> neighbours(List<Integer> tile)
	{
		List<List<Integer>> neighbours = new ArrayList<>();
		int bits = steps(tile.get(0), tile.get(1), tile.get(2));
		for (int i = 0; i < STEPS.length; i++)
		{
			if ((bits & 1 << i) != 0)
			{
				neighbours.add(List.of(tile.get(0), tile.get(1) + STEPS[i][0], tile.get(2) + STEPS[i][1]));
			}
		}
		for (Map<?, ?> connection : connections())
		{
			List<List<Integer>> lower = usedFrom((Map<?, ?>) connection.get("lower"));
			List<List<Integer>> upper = usedFrom((Map<?, ?>) connection.get("upper"));
			if (lower.contains(tile))
			{
				neighbours.addAll(upper);
			}
			if (upper.contains(tile))
			{
				neighbours.addAll(lower);
			}
		}
		return neighbours;
	}

	private List<Map<?, ?>> maps(String key)
	{
		List<Map<?, ?>> maps = new ArrayList<>();
		for (Object value : (List<?>) layout.get(key))
		{
			maps.add((Map<?, ?>) value);
		}
		return maps;
	}

	private static int number(Map<?, ?> map, String key)
	{
		return (Integer) map.get(key);
	}
}
