package com.pohapi;

import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.Value;

/**
 * What another plugin needs to find its own way through a house: the steps that can be taken on each floor, the
 * furniture, and the ways between the floors. Saved as JSON with the house, so do not rename fields without a
 * migration.
 *
 * <p>Tiles are counted from the south-west tile of the footprint of one exit portal: x grows to the east and y to the
 * north, and both can be negative. Floors are counted from that portal's floor, with -1 below it and 1 above it.
 */
@Data
@NoArgsConstructor
class HouseLayout
{
	/** Tiles along each side of a room. */
	private static final int ROOM = 8;

	/** By floor, then from south to north, then from west to east. */
	private static final Comparator<Piece> PLACE = Comparator.comparingInt(Piece::getFloor)
		.thenComparingInt(Piece::getY)
		.thenComparingInt(Piece::getX);

	/** The tile just north of the exit portal that tiles are counted from. */
	private Spot start;
	// The lists have no initial value: Gson would keep it for a key that is missing, which isComplete has to see
	/** From the lowest up. A floor nobody can walk on is left out. */
	private List<Floor> floors;
	private List<Piece> pieces;
	private List<Connection> connections;

	@Data
	@NoArgsConstructor
	@AllArgsConstructor
	static class Spot
	{
		private int floor;
		private int x;
		private int y;
	}

	/** The smallest rectangle around the tiles of a floor that have a step. */
	@Data
	@NoArgsConstructor
	@AllArgsConstructor
	static class Floor
	{
		private int floor;
		private int x;
		private int y;
		private int width;
		private int height;
		/**
		 * One string for each row, the southernmost first, with two hexadecimal digits for each tile from west to
		 * east: the bits of {@link HousePath#steps}.
		 */
		private List<String> steps;

		private boolean isComplete()
		{
			return steps != null && steps.size() == height
				&& steps.stream().allMatch(row -> row != null && row.length() == 2 * width);
		}
	}

	/** A piece of furniture, or one end of a connection, which has no name. */
	@Data
	@NoArgsConstructor
	@AllArgsConstructor
	static class Piece
	{
		private String name;
		/** Not part of equality: a lit burner or an opened trapdoor is another object while nothing has moved. */
		@EqualsAndHashCode.Exclude
		private int id;
		private int floor;
		/** The south-west tile of the footprint. */
		private int x;
		private int y;
		private int width;
		private int height;
		/** The tiles on the same floor it can be used from, each as x and y. */
		private List<List<Integer>> tiles;

		private boolean hasTiles()
		{
			return tiles != null && !tiles.contains(null);
		}
	}

	/** A way between a floor and the next one up. */
	@Data
	@NoArgsConstructor
	@AllArgsConstructor
	static class Connection
	{
		private Piece lower;
		private Piece upper;
	}

	/** An object as it stands in the scene, which is what {@link #build} is given. */
	@Value
	static class Placed
	{
		/** The name of a piece, or null for a connector. */
		String name;
		int id;
		/** The scene floor. */
		int plane;
		/** The footprint in scene tiles. */
		Rectangle area;
		/** Quarter turns clockwise. Only that of a connector matters. */
		int rotation;
	}

	/**
	 * The object IDs of the pieces, then of the lower and upper end of every connection, in their order. Two equal
	 * layouts can differ in these.
	 */
	List<Integer> ids()
	{
		return Stream.concat(pieces.stream(),
				connections.stream().flatMap(connection -> Stream.of(connection.getLower(), connection.getUpper())))
			.map(Piece::getId)
			.collect(Collectors.toList());
	}

	/**
	 * Whether every part is there, which saved data that was changed or cut short may not be. Only the name of the two
	 * ends of a connection is never there.
	 */
	boolean isComplete()
	{
		return start != null && floors != null && pieces != null && connections != null
			&& floors.stream().allMatch(floor -> floor != null && floor.isComplete())
			&& pieces.stream().allMatch(piece -> piece != null && piece.name != null && piece.hasTiles())
			&& connections.stream().allMatch(connection -> connection != null
				&& connection.lower != null && connection.lower.hasTiles()
				&& connection.upper != null && connection.upper.hasTiles());
	}

	/**
	 * Builds the layout of a house.
	 *
	 * @param flags the collision flags of every scene floor, as walked on, or null for a floor that is not loaded
	 * @param portalPlane the scene floor of the exit portal that tiles are counted from
	 * @param portal the footprint of that portal in scene tiles
	 * @param pieces the furniture and the exit portals, one for each name of each object
	 * @param connectors the objects that lead to another floor
	 */
	static HouseLayout build(int[][][] flags, int portalPlane, Rectangle portal, List<Placed> pieces,
		List<Placed> connectors)
	{
		HouseLayout layout = new HouseLayout();
		layout.start = new Spot(0, 0, portal.height);
		layout.floors = new ArrayList<>();
		layout.pieces = new ArrayList<>();
		layout.connections = new ArrayList<>();
		for (int plane = 0; plane < flags.length; plane++)
		{
			Floor floor = flags[plane] == null ? null : floor(flags[plane], plane - portalPlane, portal);
			if (floor != null)
			{
				layout.floors.add(floor);
			}
		}
		for (Placed piece : pieces)
		{
			layout.pieces.add(piece(flags[piece.getPlane()], piece, null, portalPlane, portal));
		}
		// The objects arrive in another order at every visit. The ID only settles what is otherwise a tie
		layout.pieces.sort(PLACE.thenComparing(Piece::getName).thenComparingInt(Piece::getId));
		for (Placed lower : connectors)
		{
			for (Placed upper : connectors)
			{
				if (leadsTo(flags, lower, upper))
				{
					layout.connections.add(new Connection(
						piece(flags[lower.getPlane()], lower, HouseConnector.fromObjectId(lower.getId()), portalPlane,
							portal),
						piece(flags[upper.getPlane()], upper, HouseConnector.fromObjectId(upper.getId()), portalPlane,
							portal)));
				}
			}
		}
		layout.connections.sort(
			Comparator.comparing(Connection::getLower, PLACE).thenComparing(Connection::getUpper, PLACE));
		return layout;
	}

	/**
	 * Whether the first connector leads up to the second: one floor higher in the same room, both floors loaded. Not
	 * by the tiles they stand on, because a trapdoor and its ladder stand on different ones.
	 */
	private static boolean leadsTo(int[][][] flags, Placed lower, Placed upper)
	{
		return upper.getPlane() == lower.getPlane() + 1
			&& upper.getArea().x / ROOM == lower.getArea().x / ROOM
			&& upper.getArea().y / ROOM == lower.getArea().y / ROOM
			&& HouseConnector.fromObjectId(lower.getId()).isUp()
			&& HouseConnector.fromObjectId(upper.getId()).isDown()
			&& flags[lower.getPlane()] != null && flags[upper.getPlane()] != null;
	}

	/**
	 * Describes a piece, or with a connector one end of a connection, which keeps only the tiles that kind is used
	 * from.
	 */
	private static Piece piece(int[][] flags, Placed placed, HouseConnector connector, int portalPlane,
		Rectangle portal)
	{
		Rectangle area = placed.getArea();
		List<List<Integer>> tiles = new ArrayList<>();
		// A floor that is not loaded has no tile to use it from
		if (flags != null)
		{
			for (int y = area.y - 1; y <= area.y + area.height; y++)
			{
				for (int x = area.x - 1; x <= area.x + area.width; x++)
				{
					if (HousePath.isOpen(flags, x, y) && HousePath.reaches(flags, new Point(x, y), area)
						&& (connector == null || connector.isUsedFrom(side(x, area.x, area.width),
							side(y, area.y, area.height), placed.getRotation())))
					{
						tiles.add(List.of(x - portal.x, y - portal.y));
					}
				}
			}
		}
		return new Piece(placed.getName(), placed.getId(), placed.getPlane() - portalPlane, area.x - portal.x,
			area.y - portal.y, area.width, area.height, tiles);
	}

	/** Returns -1 if the position lies before the span, 1 if it lies after it and 0 if it lies in it. */
	private static int side(int position, int from, int length)
	{
		return position < from ? -1 : position < from + length ? 0 : 1;
	}

	/** Returns the steps of a floor, or null if no tile has one. */
	private static Floor floor(int[][] flags, int number, Rectangle portal)
	{
		Rectangle walkable = null;
		for (int x = 0; x < flags.length; x++)
		{
			for (int y = 0; y < flags[x].length; y++)
			{
				if (HousePath.steps(flags, x, y) != 0)
				{
					Rectangle tile = new Rectangle(x, y, 1, 1);
					walkable = walkable == null ? tile : walkable.union(tile);
				}
			}
		}
		if (walkable == null)
		{
			return null;
		}
		List<String> rows = new ArrayList<>();
		for (int y = walkable.y; y < walkable.y + walkable.height; y++)
		{
			StringBuilder row = new StringBuilder();
			for (int x = walkable.x; x < walkable.x + walkable.width; x++)
			{
				int steps = HousePath.steps(flags, x, y);
				row.append(Character.forDigit(steps >> 4, 16)).append(Character.forDigit(steps & 0xf, 16));
			}
			rows.add(row.toString());
		}
		return new Floor(number, walkable.x - portal.x, walkable.y - portal.y, walkable.width, walkable.height, rows);
	}
}
