package com.pohapi;

import com.google.gson.Gson;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.runelite.api.CollisionDataFlag;
import net.runelite.api.gameval.ObjectID;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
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

	@Test
	public void bigPieceInTheWayIsUsedFromTheTilesBesideItsSides()
	{
		int[][] flags = openFloor();
		block(flags, new Rectangle(5, 4, 2, 2));

		Map<?, ?> piece = onlyPiece(flags, piece(ObjectID.POH_JEWELLERY_BOX_3, 0, new Rectangle(5, 4, 2, 2)));

		assertEquals(Map.of("name", "ORNATE_JEWELLERY_BOX", "id", ObjectID.POH_JEWELLERY_BOX_3, "floor", 0,
			"x", 4, "y", 3, "width", 2, "height", 2,
			"tiles", List.of(tile(4, 2), tile(5, 2), tile(3, 3), tile(6, 3), tile(3, 4), tile(6, 4), tile(4, 5),
				tile(5, 5))), piece);
	}

	@Test
	public void wallsAndBlockedTilesBesideAPieceTakeTilesAway()
	{
		int[][] flags = openFloor();
		block(flags, new Rectangle(5, 4, 2, 2));
		// A wall along its west side and a blocked tile south of its south-west tile
		wallEast(flags, 4, 4);
		wallEast(flags, 4, 5);
		block(flags, new Rectangle(5, 3, 1, 1));

		Map<?, ?> piece = onlyPiece(flags, piece(ObjectID.POH_JEWELLERY_BOX_3, 0, new Rectangle(5, 4, 2, 2)));

		assertEquals(List.of(tile(5, 2), tile(6, 3), tile(6, 4), tile(4, 5), tile(5, 5)), piece.get("tiles"));
	}

	@Test
	public void pieceOnAWallIsNotUsedFromBehindIt()
	{
		int[][] flags = openFloor();
		wallNorth(flags, 5, 5);

		Map<?, ?> piece = onlyPiece(flags, piece(ObjectID.POH_TROPHY_AMULETOFGLORY_4, 0, new Rectangle(5, 5, 1, 1)));

		// South of it, west of it, its own tile and east of it
		assertEquals(List.of(tile(4, 3), tile(3, 4), tile(4, 4), tile(5, 4)), piece.get("tiles"));
	}

	@Test
	public void pieceWithWallsAllAroundCannotBeReached()
	{
		int[][] flags = openFloor();
		block(flags, new Rectangle(6, 6, 1, 1));
		wallAround(flags, 6, 6);
		LayoutReader reader = new LayoutReader(message(layout(flags,
			piece(ObjectID.POH_PORTAL_TEAK_WEISS, 0, new Rectangle(6, 6, 1, 1)))));

		Map<?, ?> piece = reader.pieces().get(0);

		assertEquals(List.of(), piece.get("tiles"));
		assertEquals(-1, LayoutReader.distance(reader.walk(reader.start()), piece));
	}

	@Test
	public void pieceOnAFloorThatIsNotLoadedHasNoTiles()
	{
		HouseLayout layout = HouseLayout.build(new int[][][]{openFloor(), null}, 0, PORTAL,
			List.of(piece(ObjectID.POH_PORTAL_TEAK_WEISS, 1, new Rectangle(6, 6, 1, 1))), Collections.emptyList());

		assertEquals(List.of(), new LayoutReader(message(layout)).pieces().get(0).get("tiles"));
	}

	@Test
	public void everyObjectAndEveryNameIsAPiece()
	{
		List<HouseLayout.Placed> pieces = new ArrayList<>();
		pieces.add(piece(ObjectID.POH_TORCH_6, 0, new Rectangle(5, 5, 1, 1)));
		pieces.add(piece(ObjectID.POH_TORCH_6, 0, new Rectangle(8, 5, 1, 1)));
		pieces.addAll(pieces(ObjectID.POH_SPIRIT_RING, 0, new Rectangle(4, 7, 2, 2)));

		HouseLayout layout = layout(openFloor(), pieces.toArray(new HouseLayout.Placed[0]));

		assertEquals(List.of(
			List.of("MAHOGANY_INCENSE_BURNERS", ObjectID.POH_TORCH_6, 4, 4),
			List.of("MAHOGANY_INCENSE_BURNERS", ObjectID.POH_TORCH_6, 7, 4),
			List.of("FAIRY_RING", ObjectID.POH_SPIRIT_RING, 3, 6),
			List.of("SPIRIT_TREE", ObjectID.POH_SPIRIT_RING, 3, 6)), summary(layout));
	}

	@Test
	public void readerFindsEveryPieceAsFarAsTheHouseDoes()
	{
		int[][] flags = new int[16][12];
		block(flags, PORTAL);
		// A wall between x 6 and 7 with a doorway at y 9
		for (int y = 0; y < 12; y++)
		{
			if (y != 9)
			{
				wallEast(flags, 6, y);
			}
		}
		List<HouseLayout.Placed> pieces = List.of(
			piece(ObjectID.POH_TROPHY_AMULETOFGLORY_4, 0, new Rectangle(7, 1, 1, 1)),
			piece(ObjectID.POH_JEWELLERY_BOX_3, 0, new Rectangle(10, 4, 2, 2)),
			piece(ObjectID.POH_PORTAL_TEAK_WEISS, 0, new Rectangle(3, 8, 1, 1)),
			piece(ObjectID.POH_TORCH_6, 0, new Rectangle(13, 2, 1, 1)));
		block(flags, new Rectangle(10, 4, 2, 2));
		block(flags, new Rectangle(3, 8, 1, 1));
		block(flags, new Rectangle(13, 2, 1, 1));
		wallAround(flags, 13, 2);

		LayoutReader reader = new LayoutReader(message(layout(flags, pieces.toArray(new HouseLayout.Placed[0]))));
		Map<List<Integer>, Integer> walk = reader.walk(reader.start());
		Map<String, Integer> read = new HashMap<>();
		reader.pieces().forEach(piece -> read.put((String) piece.get("name"), LayoutReader.distance(walk, piece)));

		int[][] distances = HousePath.distances(flags, START);
		Map<String, Integer> measured = new HashMap<>();
		pieces.forEach(piece -> measured.put(piece.getName(), HousePath.distance(flags, distances, piece.getArea())));
		assertEquals(measured, read);
		// Just south of the portal to Weiss is 2 tiles east and 4 north of the start. The burners are walled in
		assertEquals(Integer.valueOf(4), read.get("WEISS"));
		assertEquals(Integer.valueOf(-1), read.get("MAHOGANY_INCENSE_BURNERS"));
	}

	@Test
	public void piecesAreSortedWhateverOrderTheObjectsArriveIn()
	{
		List<HouseLayout.Placed> pieces = new ArrayList<>();
		pieces.add(piece(ObjectID.POH_TORCH_6, 1, new Rectangle(2, 1, 1, 1)));
		pieces.addAll(pieces(ObjectID.POH_SPIRIT_RING, 0, new Rectangle(4, 8, 2, 2)));
		pieces.add(piece(ObjectID.POH_TROPHY_AMULETOFGLORY_4, 0, new Rectangle(8, 6, 1, 1)));
		pieces.add(piece(ObjectID.POH_JEWELLERY_BOX_3, 0, new Rectangle(4, 6, 2, 2)));
		pieces.add(piece(ObjectID.POH_PORTAL_TEAK_WEISS, 0, new Rectangle(9, 2, 1, 1)));
		List<HouseLayout.Placed> reversed = new ArrayList<>(pieces);
		Collections.reverse(reversed);
		int[][][] flags = {openFloor(), openFloor()};

		HouseLayout layout = HouseLayout.build(flags, 0, PORTAL, pieces, Collections.emptyList());
		HouseLayout again = HouseLayout.build(flags, 0, PORTAL, reversed, Collections.emptyList());

		assertEquals(layout, again);
		assertEquals(layout.ids(), again.ids());
		// By floor, then from south to north, then from west to east, then by name
		assertEquals(List.of("WEISS", "ORNATE_JEWELLERY_BOX", "AMULET_OF_GLORY", "FAIRY_RING", "SPIRIT_TREE",
			"MAHOGANY_INCENSE_BURNERS"), layout.getPieces().stream().map(HouseLayout.Piece::getName)
			.collect(Collectors.toList()));
		assertEquals(List.of(ObjectID.POH_PORTAL_TEAK_WEISS, ObjectID.POH_JEWELLERY_BOX_3,
			ObjectID.POH_TROPHY_AMULETOFGLORY_4, ObjectID.POH_SPIRIT_RING, ObjectID.POH_SPIRIT_RING,
			ObjectID.POH_TORCH_6), layout.ids());
	}

	@Test
	public void otherObjectInTheSamePlaceLeavesTheLayoutEqual()
	{
		Rectangle place = new Rectangle(5, 5, 1, 1);
		HouseLayout unlit = layout(openFloor(), piece(ObjectID.POH_TORCH_6, 0, place));
		HouseLayout lit = layout(openFloor(), piece(ObjectID.POH_TORCH_6_LIT, 0, place));
		HouseLayout moved = layout(openFloor(), piece(ObjectID.POH_TORCH_6, 0, new Rectangle(6, 5, 1, 1)));

		assertEquals(unlit, lit);
		assertEquals(unlit.hashCode(), lit.hashCode());
		assertEquals(List.of(ObjectID.POH_TORCH_6), unlit.ids());
		assertEquals(List.of(ObjectID.POH_TORCH_6_LIT), lit.ids());
		assertNotEquals(unlit, moved);
	}

	@Test
	public void withTwoExitPortalsTheStartIsBesideTheOneTilesAreCountedFrom()
	{
		HouseLayout layout = layout(openFloor(),
			piece(ObjectID.POH_EXIT_PORTAL, 0, new Rectangle(7, 6, 2, 2)),
			piece(ObjectID.POH_EXIT_PORTAL, 0, PORTAL));

		assertEquals(new HouseLayout.Spot(0, 0, 2), layout.getStart());
		assertEquals(List.of(
			List.of("EXIT_PORTAL", ObjectID.POH_EXIT_PORTAL, 0, 0),
			List.of("EXIT_PORTAL", ObjectID.POH_EXIT_PORTAL, 6, 5)), summary(layout));
	}

	@Test
	public void sameHouseElsewhereInTheSceneHasTheSameLayout()
	{
		HouseLayout house = house(0, 0, 0);
		// Two squares of 8 tiles to the east and north, and one floor up
		HouseLayout elsewhere = house(16, 16, 1);

		assertEquals(2, house.getFloors().size());
		assertEquals(2, house.getPieces().size());
		assertEquals(1, house.getConnections().size());
		assertEquals(house, elsewhere);
		assertEquals(house.ids(), elsewhere.ids());
	}

	@Test
	public void savedLayoutReadsBackEqualAndSendsPlainValues()
	{
		Gson gson = new Gson();
		HouseLayout layout = house(0, 0, 0);

		HouseLayout read = gson.fromJson(gson.toJson(layout), HouseLayout.class);

		assertEquals(layout, read);
		assertEquals(layout.ids(), read.ids());
		assertEquals(message(layout), message(read));
		assertEquals(2, new LayoutReader(message(read)).pieces().size());
		assertPlain(message(read));
	}

	@Test
	public void messageCannotBeChangedAtAnyDepth()
	{
		Map<?, ?> layout = message(house(0, 0, 0));

		// There is a tile to reach from and a connection with one, so every depth is there
		assertNotEquals(List.of(), new LayoutReader(layout).pieces().get(0).get("tiles"));
		assertNotEquals(List.of(), end(new LayoutReader(layout).connections().get(0), "upper").get("tiles"));
		assertUnmodifiable("houseLayout", layout);
	}

	@Test
	public void noLayoutPutsNothing()
	{
		Map<String, Object> data = new HashMap<>();

		HouseMessages.putLayout(data, null);

		assertEquals(Map.of(), data);
	}

	@Test
	public void knowsTheObjectsThatLeadToAnotherFloor()
	{
		Map<HouseConnector, List<Integer>> objects = Map.of(
			HouseConnector.STAIRS, List.of(ObjectID.POH_STAIRS_3, ObjectID.POH_STAIRS_4, ObjectID.POH_STAIRS_5),
			HouseConnector.STAIRS_TOP,
			List.of(ObjectID.POH_STAIRSTOP_3, ObjectID.POH_STAIRSTOP_4, ObjectID.POH_STAIRSTOP_5),
			HouseConnector.SPIRAL_STAIRS, List.of(ObjectID.POH_SPIRALSTAIRS, ObjectID.POH_SPIRALSTAIRS_2),
			HouseConnector.DUNGEON_ENTRANCE, List.of(ObjectID.POH_CRUDE_GARDEN_CENTREPIECE5),
			HouseConnector.LADDER,
			List.of(ObjectID.POH_DUNGEON_LADDER_OAK, ObjectID.POH_DUNGEON_LADDER_TEAK, ObjectID.POH_DUNGEON_LADDER_MAG),
			HouseConnector.TRAPDOOR,
			List.of(ObjectID.POH_TRAPDOOR_OAK_7, ObjectID.POH_TRAPDOOR_TEAK_7, ObjectID.POH_TRAPDOOR_MAG_7,
				ObjectID.POH_TRAPDOOR_OAK_OPEN_7, ObjectID.POH_TRAPDOOR_TEAK_OPEN_7,
				ObjectID.POH_TRAPDOOR_MAG_OPEN_7));

		objects.forEach((kind, ids) -> ids.forEach(id -> assertEquals(kind, HouseConnector.fromObjectId(id))));
		assertEquals(18, IntStream.range(0, 100_000).filter(id -> HouseConnector.fromObjectId(id) != null).count());
		assertEquals(List.of(HouseConnector.STAIRS, HouseConnector.SPIRAL_STAIRS, HouseConnector.LADDER),
			Arrays.stream(HouseConnector.values()).filter(HouseConnector::isUp).collect(Collectors.toList()));
		assertEquals(List.of(HouseConnector.STAIRS_TOP, HouseConnector.SPIRAL_STAIRS, HouseConnector.DUNGEON_ENTRANCE,
			HouseConnector.TRAPDOOR),
			Arrays.stream(HouseConnector.values()).filter(HouseConnector::isDown).collect(Collectors.toList()));
	}

	@Test
	public void straightStaircaseIsUsedFromOneSideThatTurnsWithIt()
	{
		// The tiles beside each side of a staircase of 2 by 2 on the scene tiles 4,4 to 5,5
		List<List<Integer>> south = List.of(tile(3, 2), tile(4, 2));
		List<List<Integer>> west = List.of(tile(2, 3), tile(2, 4));
		List<List<Integer>> north = List.of(tile(3, 5), tile(4, 5));
		List<List<Integer>> east = List.of(tile(5, 3), tile(5, 4));
		// By quarter turns clockwise
		List<List<List<Integer>>> lower = List.of(south, west, north, east);
		List<List<List<Integer>>> upper = List.of(north, east, south, west);
		Rectangle stairs = new Rectangle(4, 4, 2, 2);
		int[][][] flags = {openFloor(), openFloor()};
		block(flags[0], stairs);
		block(flags[1], stairs);

		for (int turns = 0; turns < 4; turns++)
		{
			Map<?, ?> connection = onlyConnection(connected(flags,
				connector(ObjectID.POH_STAIRS_4, 0, stairs, turns),
				connector(ObjectID.POH_STAIRSTOP_4, 1, stairs, turns)));

			assertEquals("lower, turned " + turns, lower.get(turns), end(connection, "lower").get("tiles"));
			assertEquals("upper, turned " + turns, upper.get(turns), end(connection, "upper").get("tiles"));
		}
	}

	@Test
	public void spiralStaircaseAndDungeonEntranceAreUsedFromEverySide()
	{
		Rectangle place = new Rectangle(4, 4, 2, 2);
		int[][][] flags = {openFloor(), openFloor()};
		block(flags[0], place);
		block(flags[1], place);
		List<List<Integer>> around = List.of(tile(3, 2), tile(4, 2), tile(2, 3), tile(5, 3), tile(2, 4), tile(5, 4),
			tile(3, 5), tile(4, 5));

		// Turned, which does not matter for these
		Map<?, ?> connection = onlyConnection(connected(flags,
			connector(ObjectID.POH_SPIRALSTAIRS, 0, place, 1),
			connector(ObjectID.POH_CRUDE_GARDEN_CENTREPIECE5, 1, place, 1)));

		assertEquals(around, end(connection, "lower").get("tiles"));
		assertEquals(around, end(connection, "upper").get("tiles"));
	}

	@Test
	public void ladderAndTrapdoorAreUsedFromEverySideAndTheTrapdoorFromItsOwnTile()
	{
		Rectangle ladder = new Rectangle(5, 5, 1, 1);
		Rectangle trapdoor = new Rectangle(7, 5, 1, 1);
		int[][][] flags = {openFloor(), openFloor()};
		// A trapdoor lies flat, so it is not in the way
		block(flags[0], ladder);

		Map<?, ?> connection = onlyConnection(connected(flags,
			connector(ObjectID.POH_DUNGEON_LADDER_OAK, 0, ladder, 0),
			connector(ObjectID.POH_TRAPDOOR_OAK_7, 1, trapdoor, 0)));

		assertEquals(List.of(tile(4, 3), tile(3, 4), tile(5, 4), tile(4, 5)), end(connection, "lower").get("tiles"));
		assertEquals(List.of(tile(6, 3), tile(5, 4), tile(6, 4), tile(7, 4), tile(6, 5)),
			end(connection, "upper").get("tiles"));
	}

	@Test
	public void endsPairWhenTheyAreInTheSameRoomOnFloorsAboveEachOther()
	{
		int[][][] flags = {new int[24][24], new int[24][24], new int[24][24]};

		assertEquals(1, pairs(flags, 1, new Rectangle(3, 3, 2, 2)));
		assertEquals(1, pairs(flags, 1, new Rectangle(6, 6, 2, 2)));
		// The room east of it, the room north of it, two floors up and the same floor
		assertEquals(0, pairs(flags, 1, new Rectangle(11, 3, 2, 2)));
		assertEquals(0, pairs(flags, 1, new Rectangle(3, 11, 2, 2)));
		assertEquals(0, pairs(flags, 2, new Rectangle(3, 3, 2, 2)));
		assertEquals(0, pairs(flags, 0, new Rectangle(3, 3, 2, 2)));
	}

	/** A dungeon, a ground floor with the portal and an upstairs, as in a house looked at in the game. */
	@Test
	public void staircaseAndDungeonEntranceConnectThreeFloors()
	{
		Rectangle stairs = new Rectangle(4, 4, 2, 2);
		Rectangle entrance = new Rectangle(12, 4, 2, 2);
		int[][][] flags = {new int[24][12], new int[24][12], new int[24][12]};
		block(flags[0], entrance);
		block(flags[1], entrance);
		block(flags[1], stairs);
		block(flags[2], stairs);
		block(flags[1], PORTAL);

		HouseLayout layout = HouseLayout.build(flags, 1, PORTAL, Collections.emptyList(), List.of(
			connector(ObjectID.POH_STAIRS_4, 1, stairs, 0),
			connector(ObjectID.POH_STAIRSTOP_4, 2, stairs, 0),
			connector(ObjectID.POH_CRUDE_GARDEN_CENTREPIECE5, 1, entrance, 1),
			connector(ObjectID.POH_SPIRALSTAIRS, 0, entrance, 1)));

		List<Map<?, ?>> connections = new LayoutReader(message(layout)).connections();
		assertEquals(2, connections.size());
		// From the lowest floor up, and the ends have no name
		List<List<Integer>> around = List.of(tile(11, 2), tile(12, 2), tile(10, 3), tile(13, 3), tile(10, 4),
			tile(13, 4), tile(11, 5), tile(12, 5));
		assertEquals(Map.of("id", ObjectID.POH_SPIRALSTAIRS, "floor", -1, "x", 11, "y", 3, "width", 2, "height", 2,
			"tiles", around), end(connections.get(0), "lower"));
		assertEquals(Map.of("id", ObjectID.POH_CRUDE_GARDEN_CENTREPIECE5, "floor", 0, "x", 11, "y", 3, "width", 2,
			"height", 2, "tiles", around), end(connections.get(0), "upper"));
		assertEquals(Map.of("id", ObjectID.POH_STAIRS_4, "floor", 0, "x", 3, "y", 3, "width", 2, "height", 2,
			"tiles", List.of(tile(3, 2), tile(4, 2))), end(connections.get(1), "lower"));
		assertEquals(Map.of("id", ObjectID.POH_STAIRSTOP_4, "floor", 1, "x", 3, "y", 3, "width", 2, "height", 2,
			"tiles", List.of(tile(3, 5), tile(4, 5))), end(connections.get(1), "upper"));
		assertEquals(List.of(ObjectID.POH_SPIRALSTAIRS, ObjectID.POH_CRUDE_GARDEN_CENTREPIECE5, ObjectID.POH_STAIRS_4,
			ObjectID.POH_STAIRSTOP_4), layout.ids());
	}

	@Test
	public void spiralStaircaseOnThreeFloorsConnectsEachWithTheNext()
	{
		Rectangle place = new Rectangle(4, 4, 2, 2);
		int[][][] flags = {openFloor(), openFloor(), openFloor()};
		for (int[][] floor : flags)
		{
			block(floor, place);
		}

		HouseLayout layout = connected(flags,
			connector(ObjectID.POH_SPIRALSTAIRS_2, 2, place, 0),
			connector(ObjectID.POH_SPIRALSTAIRS_2, 0, place, 0),
			connector(ObjectID.POH_SPIRALSTAIRS_2, 1, place, 0));

		assertEquals(List.of(List.of(0, 1), List.of(1, 2)), layout.getConnections().stream()
			.map(connection -> List.of(connection.getLower().getFloor(), connection.getUpper().getFloor()))
			.collect(Collectors.toList()));
	}

	@Test
	public void trapdoorAndLadderConnectAndOpeningTheTrapdoorLeavesTheLayoutEqual()
	{
		// Other tiles of the same room
		Rectangle ladder = new Rectangle(2, 6, 1, 1);
		Rectangle trapdoor = new Rectangle(6, 2, 1, 1);
		int[][][] flags = {openFloor(), openFloor()};
		block(flags[0], ladder);
		List<HouseLayout.Placed> pieces = List.of(piece(ObjectID.POH_PORTAL_TEAK_WEISS, 0, new Rectangle(9, 9, 1, 1)));

		HouseLayout closed = HouseLayout.build(flags, 0, PORTAL, pieces, List.of(
			connector(ObjectID.POH_DUNGEON_LADDER_TEAK, 0, ladder, 0),
			connector(ObjectID.POH_TRAPDOOR_TEAK_7, 1, trapdoor, 0)));
		HouseLayout opened = HouseLayout.build(flags, 0, PORTAL, pieces, List.of(
			connector(ObjectID.POH_DUNGEON_LADDER_TEAK, 0, ladder, 0),
			connector(ObjectID.POH_TRAPDOOR_TEAK_OPEN_7, 1, trapdoor, 0)));

		assertEquals(1, closed.getConnections().size());
		assertEquals(closed, opened);
		assertEquals(List.of(ObjectID.POH_PORTAL_TEAK_WEISS, ObjectID.POH_DUNGEON_LADDER_TEAK,
			ObjectID.POH_TRAPDOOR_TEAK_7), closed.ids());
		assertEquals(List.of(ObjectID.POH_PORTAL_TEAK_WEISS, ObjectID.POH_DUNGEON_LADDER_TEAK,
			ObjectID.POH_TRAPDOOR_TEAK_OPEN_7), opened.ids());
	}

	@Test
	public void connectionsAreSortedByTheirLowerEnd()
	{
		List<HouseLayout.Placed> connectors = new ArrayList<>();
		// In three rooms, the northern one first
		for (Point room : List.of(new Point(4, 12), new Point(12, 4), new Point(4, 4)))
		{
			connectors.add(connector(ObjectID.POH_STAIRS_3, 0, new Rectangle(room.x, room.y, 2, 2), 0));
			connectors.add(connector(ObjectID.POH_STAIRSTOP_3, 1, new Rectangle(room.x, room.y, 2, 2), 0));
		}
		int[][][] flags = {new int[24][24], new int[24][24]};

		HouseLayout layout = HouseLayout.build(flags, 0, PORTAL, Collections.emptyList(), connectors);

		assertEquals(List.of(tile(3, 3), tile(11, 3), tile(3, 11)), layout.getConnections().stream()
			.map(connection -> tile(connection.getLower().getX(), connection.getLower().getY()))
			.collect(Collectors.toList()));
	}

	@Test
	public void readerWalksUpTheStairsAndBackDown()
	{
		Rectangle stairs = new Rectangle(4, 4, 2, 2);
		int[][][] flags = {openFloor(), openFloor()};
		block(flags[0], stairs);
		block(flags[1], stairs);
		// Upstairs, a portal in the open and one with walls all around
		block(flags[1], new Rectangle(10, 6, 1, 1));
		block(flags[1], new Rectangle(8, 9, 1, 1));
		wallAround(flags[1], 8, 9);
		LayoutReader reader = new LayoutReader(message(HouseLayout.build(flags, 0, PORTAL, List.of(
			piece(ObjectID.POH_PORTAL_TEAK_WEISS, 1, new Rectangle(10, 6, 1, 1)),
			piece(ObjectID.POH_PORTAL_TEAK_LUMBRIDGE, 1, new Rectangle(8, 9, 1, 1))), List.of(
			connector(ObjectID.POH_STAIRS_4, 0, stairs, 0),
			connector(ObjectID.POH_STAIRSTOP_4, 1, stairs, 0)))));

		Map<List<Integer>, Integer> walk = reader.walk(reader.start());

		// 3 tiles east to the foot of the stairs, 1 up, and 4 east from their head to the tile beside the portal
		assertEquals(8, LayoutReader.distance(walk, reader.pieces().get(0)));
		assertEquals("LUMBRIDGE", reader.pieces().get(1).get("name"));
		assertEquals(-1, LayoutReader.distance(walk, reader.pieces().get(1)));
		// The same way back, from the tile beside the portal upstairs to the start
		assertEquals(Integer.valueOf(8), reader.walk(List.of(1, 8, 5)).get(reader.start()));
	}

	@Test
	public void staircaseIntoAFloorThatIsNotLoadedConnectsNothing()
	{
		Rectangle stairs = new Rectangle(4, 4, 2, 2);

		HouseLayout layout = connected(new int[][][]{openFloor(), null},
			connector(ObjectID.POH_STAIRS_4, 0, stairs, 0),
			connector(ObjectID.POH_STAIRSTOP_4, 1, stairs, 0));

		assertEquals(List.of(), layout.getConnections());
	}

	/** The layout of these floors with these connectors, counted from the first floor. */
	private static HouseLayout connected(int[][][] flags, HouseLayout.Placed... connectors)
	{
		return HouseLayout.build(flags, 0, PORTAL, Collections.emptyList(), Arrays.asList(connectors));
	}

	private static HouseLayout.Placed connector(int id, int plane, Rectangle area, int rotation)
	{
		return new HouseLayout.Placed(null, id, plane, area, rotation);
	}

	/** The number of connections between a staircase on the first floor and a top placed as given. */
	private static int pairs(int[][][] flags, int plane, Rectangle top)
	{
		return connected(flags, connector(ObjectID.POH_STAIRS_4, 0, new Rectangle(3, 3, 2, 2), 0),
			connector(ObjectID.POH_STAIRSTOP_4, plane, top, 0)).getConnections().size();
	}

	private static Map<?, ?> onlyConnection(HouseLayout layout)
	{
		List<Map<?, ?>> connections = new LayoutReader(message(layout)).connections();
		assertEquals(1, connections.size());
		return connections.get(0);
	}

	private static Map<?, ?> end(Map<?, ?> connection, String name)
	{
		return (Map<?, ?>) connection.get(name);
	}

	/** A house of two floors, drawn that many tiles east and north and that many scene floors up. */
	private static HouseLayout house(int east, int north, int up)
	{
		int[][] ground = blocked(32, 32);
		int[][] upstairs = blocked(32, 32);
		open(ground, new Rectangle(east, north, 16, 8));
		open(upstairs, new Rectangle(east, north, 8, 8));
		Rectangle portal = new Rectangle(1 + east, 1 + north, 2, 2);
		block(ground, portal);
		wallEast(ground, 7 + east, 2 + north);
		Rectangle stairs = new Rectangle(4 + east, 4 + north, 2, 2);
		block(ground, stairs);
		block(upstairs, stairs);
		int[][][] flags = new int[4][][];
		flags[up] = ground;
		flags[up + 1] = upstairs;
		return HouseLayout.build(flags, up, portal, List.of(
			piece(ObjectID.POH_TROPHY_AMULETOFGLORY_4, up, new Rectangle(10 + east, 3 + north, 1, 1)),
			piece(ObjectID.POH_PORTAL_TEAK_WEISS, up + 1, new Rectangle(5 + east, 6 + north, 1, 1))), List.of(
			connector(ObjectID.POH_STAIRS_4, up, stairs, 0),
			connector(ObjectID.POH_STAIRSTOP_4, up + 1, stairs, 0)));
	}

	/** An open floor of 12 by 12 tiles with the portal on it. */
	private static int[][] openFloor()
	{
		int[][] flags = new int[12][12];
		block(flags, PORTAL);
		return flags;
	}

	/** The pieces the plugin makes of one object, one for each name. */
	private static List<HouseLayout.Placed> pieces(int id, int plane, Rectangle area)
	{
		return HouseTargets.names(id).stream()
			.map(name -> new HouseLayout.Placed(name, id, plane, area, 0))
			.collect(Collectors.toList());
	}

	/** The one piece of an object with one name. */
	private static HouseLayout.Placed piece(int id, int plane, Rectangle area)
	{
		List<HouseLayout.Placed> pieces = pieces(id, plane, area);
		assertEquals(1, pieces.size());
		return pieces.get(0);
	}

	/** The layout of one floor with these pieces. */
	private static HouseLayout layout(int[][] flags, HouseLayout.Placed... pieces)
	{
		return HouseLayout.build(new int[][][]{flags}, 0, PORTAL, Arrays.asList(pieces), Collections.emptyList());
	}

	private static Map<?, ?> onlyPiece(int[][] flags, HouseLayout.Placed piece)
	{
		List<Map<?, ?>> pieces = new LayoutReader(message(layout(flags, piece))).pieces();
		assertEquals(1, pieces.size());
		return pieces.get(0);
	}

	/** Name, object ID, x and y of every piece. */
	private static List<List<Object>> summary(HouseLayout layout)
	{
		return new LayoutReader(message(layout)).pieces().stream()
			.map(piece -> List.<Object>of(piece.get("name"), piece.get("id"), piece.get("x"), piece.get("y")))
			.collect(Collectors.toList());
	}

	private static List<Integer> tile(int x, int y)
	{
		return List.of(x, y);
	}

	private static void assertPlain(Object value)
	{
		if (value instanceof Map)
		{
			((Map<?, ?>) value).forEach((key, inner) ->
			{
				assertTrue(String.valueOf(key), key instanceof String);
				assertPlain(inner);
			});
		}
		else if (value instanceof List)
		{
			((List<?>) value).forEach(HouseLayoutTest::assertPlain);
		}
		else
		{
			assertTrue(String.valueOf(value), value instanceof String || value instanceof Integer);
		}
	}

	@SuppressWarnings("unchecked")
	private static void assertUnmodifiable(String path, Object value)
	{
		if (value instanceof Map)
		{
			Map<Object, Object> map = (Map<Object, Object>) value;
			assertRefused(path, () -> map.put("added", 1));
			map.forEach((key, inner) -> assertUnmodifiable(path + "." + key, inner));
		}
		else if (value instanceof List)
		{
			List<Object> list = (List<Object>) value;
			assertRefused(path, () -> list.add(1));
			for (int i = 0; i < list.size(); i++)
			{
				int index = i;
				assertRefused(path, () -> list.set(index, list.get(index)));
				assertUnmodifiable(path + "[" + i + "]", list.get(i));
			}
		}
	}

	private static void assertRefused(String path, Runnable change)
	{
		try
		{
			change.run();
		}
		catch (UnsupportedOperationException expected)
		{
			return;
		}
		fail(path + " could be changed");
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
					wallNorth(flags, x, y);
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

	/** A wall between the tile and the one north of it. */
	private static void wallNorth(int[][] flags, int x, int y)
	{
		flags[x][y] |= CollisionDataFlag.BLOCK_MOVEMENT_NORTH;
		flags[x][y + 1] |= CollisionDataFlag.BLOCK_MOVEMENT_SOUTH;
	}

	private static void wallAround(int[][] flags, int x, int y)
	{
		wallEast(flags, x - 1, y);
		wallEast(flags, x, y);
		wallNorth(flags, x, y - 1);
		wallNorth(flags, x, y);
	}
}
