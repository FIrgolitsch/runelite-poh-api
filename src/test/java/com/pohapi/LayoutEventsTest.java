package com.pohapi;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.runelite.api.CollisionDataFlag;
import net.runelite.api.GameObject;
import net.runelite.api.GroundObject;
import net.runelite.api.NPC;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.events.PluginMessage;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * When the plugin reads, saves and announces the layout of the player's own house, seen through the real plugin.
 * <p>
 * The house is two by two rooms on floor 0, x 40 to 55 and y 40 to 55, and one room on floor 1, x 40 to 47 and
 * y 48 to 55. The exit portal takes x 44 to 45 and y 45 to 46, so layouts count their tiles from 44,45. A wall with a
 * closed door in its doorway at y 44 runs between x 47 and 48, and a mounted amulet of glory is at 52,44. A straight
 * staircase at x 43 to 44 and y 51 to 52 leads up to a portal to Weiss at 41,54.
 */
public class LayoutEventsTest
{
	/** No target and nothing that connects floors. */
	private static final int UNKNOWN_OBJECT = 900100;
	/** No combat dummy. */
	private static final int UNKNOWN_NPC = 900200;

	private final HouseVisit visit = new HouseVisit();

	/** The house with an open doorway and no amulet. The player arrives at 44,47. */
	private static FakeHouse bare()
	{
		return bare(0);
	}

	/** The same with both ends of the staircase turned that many quarter turns clockwise. */
	private static FakeHouse bare(int stairsTurned)
	{
		FakeHouse house = new FakeHouse();
		house.rooms(0, 5, 5, 2, 2);
		house.rooms(1, 5, 6, 1, 1);
		house.object(ObjectID.POH_EXIT_PORTAL, 0, 44, 45, 2, 2, 0);
		for (int y = 40; y <= 55; y++)
		{
			if (y != 44)
			{
				house.wall(0, 47, y, FakeHouse.EAST);
			}
		}
		house.object(ObjectID.POH_STAIRS_4, 0, 43, 51, 2, 2, stairsTurned);
		house.object(ObjectID.POH_STAIRSTOP_4, 1, 43, 51, 2, 2, stairsTurned);
		house.object(ObjectID.POH_PORTAL_TEAK_WEISS, 1, 41, 54, 1, 1, 0);
		house.standAt(0, 44, 47);
		return house;
	}

	/** The house with the amulet at that x, and no door in its doorway. */
	private static FakeHouse doorless(int gloryX)
	{
		FakeHouse house = bare();
		house.decoration(ObjectID.POH_TROPHY_AMULETOFGLORY_4, 0, gloryX, 44);
		return house;
	}

	/** The house with its door closed and the amulet at that x. */
	private static FakeHouse house(int gloryX)
	{
		FakeHouse house = doorless(gloryX);
		house.closedDoor(0, 47, 44, FakeHouse.EAST);
		return house;
	}

	private static FakeHouse house()
	{
		return house(52);
	}

	/** The house with one more object of one tile, at 50,50. */
	private static FakeHouse houseWith(int id)
	{
		FakeHouse house = house();
		house.object(id, 0, 50, 50, 1, 1, 0);
		return house;
	}

	/** The house with a combat dummy at 50,50 that has something attached, which makes it an NPC. */
	private static FakeHouse attachedDummy()
	{
		FakeHouse house = house();
		// Its tile is in the way, as under the object
		house.flag(0, 50, 50, CollisionDataFlag.BLOCK_MOVEMENT_OBJECT);
		house.npc(NpcID.POH_COMBAT_DUMMY_NPC, 0, 50, 50);
		return house;
	}

	/** What a layout has for that dummy, which is what it has for the object. */
	private static Map<String, Object> dummyPiece()
	{
		return Map.of("name", "COMBAT_DUMMY", "id", ObjectID.POH_COMBAT_DUMMY, "floor", 0, "x", 6, "y", 5, "width", 1,
			"height", 1, "tiles", List.of(List.of(6, 4), List.of(5, 5), List.of(7, 5), List.of(6, 6)));
	}

	/** A second exit portal, south of the first. */
	private static FakeHouse twoExits(int playerX, int playerY)
	{
		FakeHouse house = house();
		house.object(ObjectID.POH_EXIT_PORTAL, 0, 52, 41, 2, 2, 0);
		house.standAt(0, playerX, playerY);
		return house;
	}

	/** A house with two exit portals on one row, put in the scene in the order given. */
	private static FakeHouse twoExitsOnARow(int firstX, int secondX)
	{
		FakeHouse house = new FakeHouse();
		house.rooms(0, 5, 5, 2, 2);
		house.object(ObjectID.POH_EXIT_PORTAL, 0, firstX, 45, 2, 2, 0);
		house.object(ObjectID.POH_EXIT_PORTAL, 0, secondX, 45, 2, 2, 0);
		house.standAt(0, 44, 47);
		return house;
	}

	/** The house with a ladder in the south-east room, and above that room a floor for a trapdoor. */
	private static FakeHouse ladder()
	{
		FakeHouse house = house();
		house.rooms(1, 6, 5, 1, 1);
		house.object(ObjectID.POH_DUNGEON_LADDER_OAK, 0, 49, 41, 1, 1, 0);
		return house;
	}

	private static FakeHouse trapdoor(int id)
	{
		FakeHouse house = ladder();
		house.onGround(id, 1, 54, 46);
		return house;
	}

	/** Enters the player's own house and stays until it has been read. */
	private void visit(FakeHouse house)
	{
		visit.enterOwn(house);
		visit.settle();
	}

	/** Goes to a town first. */
	private void visitAgain(FakeHouse house)
	{
		visit.leave();
		visit(house);
	}

	/** Visits the player's own house with building mode on or off. */
	private void visitBuilding(FakeHouse house, boolean building)
	{
		visit.leave();
		visit.enterOwn(house);
		house.varbits.put(VarbitID.POH_BUILDING_MODE, building ? 1 : 0);
		visit.settle();
	}

	private List<PluginMessage> updates()
	{
		return visit.sent("poh-data-updated");
	}

	/** Returns what the update with that number says has changed. */
	private Object changes(int update)
	{
		return updates().get(update).getData().get("changedCategories");
	}

	private Object layout()
	{
		return visit.ask("get-house-layout", "house-layout").get("houseLayout");
	}

	private LayoutReader reader()
	{
		return new LayoutReader((Map<?, ?>) layout());
	}

	/** Returns the pieces of that name in the layout asked for now. */
	private List<Map<?, ?>> pieces(String name)
	{
		return reader().pieces().stream()
			.filter(piece -> name.equals(piece.get("name")))
			.collect(Collectors.toList());
	}

	/** Returns the value of the only piece of that name. */
	private Object piece(String name, String key)
	{
		List<Map<?, ?>> pieces = pieces(name);
		assertEquals(1, pieces.size());
		return pieces.get(0).get(key);
	}

	/** Returns the connection with that object at its upper end. */
	private Map<?, ?> connectionDownFrom(int upperId)
	{
		return reader().connections().stream()
			.filter(connection -> Integer.valueOf(upperId).equals(((Map<?, ?>) connection.get("upper")).get("id")))
			.findFirst()
			.orElseThrow(() -> new AssertionError("No connection from " + upperId));
	}

	private static List<Object> place(Object end)
	{
		Map<?, ?> values = (Map<?, ?>) end;
		return List.of(values.get("id"), values.get("floor"), values.get("x"), values.get("y"));
	}

	@Test
	public void announcesTheLayoutWithTheHouseData()
	{
		visit(house());

		assertEquals(1, updates().size());
		assertTrue(((List<?>) changes(0)).contains("house-layout"));
		assertTrue(updates().get(0).getData().containsKey("houseLayout"));
	}

	@Test
	public void anotherPluginCanAskForTheLayout()
	{
		visit(house());

		visit.eventBus.post(new PluginMessage("poh-api", "get-house-layout", Map.of("requestId", "abc")));

		assertEquals(1, visit.sent("house-layout").size());
		Map<String, Object> reply = visit.sent("house-layout").get(0).getData();
		assertEquals(true, reply.get("available"));
		assertEquals("abc", reply.get("requestId"));
		assertEquals(1, reply.get("version"));
		Object layout = updates().get(0).getData().get("houseLayout");
		assertEquals(layout, reply.get("houseLayout"));
		assertEquals(layout, visit.ask("get-all", "all-data").get("houseLayout"));
	}

	@Test
	public void walkFromTheLayoutAgreesWithTheSavedDistances()
	{
		visit(house());
		LayoutReader reader = reader();

		assertEquals(List.of(0, 0, 2), reader.start());
		Map<List<Integer>, Integer> walk = reader.walk(reader.start());
		Map<Integer, Integer> saved = visit.store.load().getPortalDistances();
		List<Map<?, ?>> pieces = reader.pieces().stream()
			.filter(piece -> Integer.valueOf(0).equals(piece.get("floor")))
			.collect(Collectors.toList());
		// From south to north, so the amulet comes first
		assertEquals(List.of("AMULET_OF_GLORY", "EXIT_PORTAL"),
			pieces.stream().map(piece -> piece.get("name")).collect(Collectors.toList()));
		for (Map<?, ?> piece : pieces)
		{
			assertEquals(saved.get((Integer) piece.get("id")), Integer.valueOf(LayoutReader.distance(walk, piece)));
		}
		// Through the doorway to the tile west of the amulet
		assertEquals(9, LayoutReader.distance(walk, pieces.get(0)));
	}

	@Test
	public void stairsLeadUpInTheLayoutButNotInDistances()
	{
		visit(house());
		LayoutReader reader = reader();

		assertEquals(1, reader.connections().size());
		Map<?, ?> lower = (Map<?, ?>) reader.connections().get(0).get("lower");
		Map<?, ?> upper = (Map<?, ?>) reader.connections().get(0).get("upper");
		assertEquals(List.of(List.of(-1, 5), List.of(0, 5)), lower.get("tiles"));
		assertEquals(List.of(List.of(-1, 8), List.of(0, 8)), upper.get("tiles"));
		Map<?, ?> weiss = pieces("WEISS").get(0);
		// Three tiles to the staircase, one up it and one on to the portal
		assertEquals(5, LayoutReader.distance(reader.walk(reader.start()), weiss));

		visit.eventBus.post(new PluginMessage("poh-api", "get-distance", Map.of("target", "WEISS")));
		assertEquals("no-path", visit.sent("distance").get(0).getData().get("status"));
	}

	@Test
	public void turnedStaircaseIsUsedFromTheSidesItWasTurnedTo()
	{
		visit(bare(1));

		Map<?, ?> connection = reader().connections().get(0);
		// A quarter turn clockwise: the lower end from the west instead of the south, the upper end from the east
		assertEquals(List.of(List.of(-2, 6), List.of(-2, 7)), ((Map<?, ?>) connection.get("lower")).get("tiles"));
		assertEquals(List.of(List.of(1, 6), List.of(1, 7)), ((Map<?, ?>) connection.get("upper")).get("tiles"));
	}

	@Test
	public void sameHouseAtTheNextVisitSendsAndSavesNothing()
	{
		visit(house());
		int saves = visit.store.saves;

		visitAgain(house());

		assertEquals(1, updates().size());
		assertEquals(saves, visit.store.saves);
	}

	@Test
	public void doorsMakeNoDifference()
	{
		FakeHouse inTheWay = doorless(52);
		inTheWay.openDoor(0, 47, 44, FakeHouse.NORTH, true);
		FakeHouse outOfTheWay = doorless(52);
		outOfTheWay.openDoor(0, 47, 44, FakeHouse.NORTH, false);

		visit(house());
		visitAgain(inTheWay);
		visitAgain(outOfTheWay);
		visitAgain(doorless(52));

		assertEquals(1, updates().size());
	}

	@Test
	public void litBurnerIsSavedButNotAnnounced()
	{
		visit(houseWith(ObjectID.POH_TORCH_6));

		visitAgain(houseWith(ObjectID.POH_TORCH_6_LIT));

		assertEquals(1, updates().size());
		assertEquals(ObjectID.POH_TORCH_6_LIT, piece("MAHOGANY_INCENSE_BURNERS", "id"));
	}

	@Test
	public void portalRebuiltInAnotherWoodIsSavedButNotAnnounced()
	{
		visit(houseWith(ObjectID.POH_PORTAL_TEAK_VARROCK));

		visitAgain(houseWith(ObjectID.POH_PORTAL_MAG_VARROCK));

		assertEquals(1, updates().size());
		assertEquals(ObjectID.POH_PORTAL_MAG_VARROCK, piece("VARROCK", "id"));
		visit.leave();
		assertEquals(ObjectID.POH_PORTAL_MAG_VARROCK, piece("VARROCK", "id"));
	}

	@Test
	public void twoExitPortalsGiveOneLayoutWhereverThePlayerArrives()
	{
		visit(twoExits(44, 47));
		Object first = layout();

		visitAgain(twoExits(52, 43));

		assertEquals(1, updates().size());
		assertEquals(first, layout());
		// Counted from the southern portal, with the other one eight tiles west of it and four north
		assertEquals(List.of(0, 0, 2), reader().start());
		assertEquals(List.of(List.of(0, 0), List.of(-8, 4)), pieces("EXIT_PORTAL").stream()
			.map(piece -> List.of(piece.get("x"), piece.get("y")))
			.collect(Collectors.toList()));
	}

	@Test
	public void ofTwoExitPortalsOnOneRowTilesAreCountedFromTheWesternOne()
	{
		visit(twoExitsOnARow(44, 52));
		List<List<Object>> fromTheWest = List.of(List.of(0, 0), List.of(8, 0));
		assertEquals(fromTheWest, places("EXIT_PORTAL"));

		// The other one is now the first that the plugin comes to
		visitAgain(twoExitsOnARow(52, 44));

		assertEquals(fromTheWest, places("EXIT_PORTAL"));
		assertEquals(1, updates().size());
	}

	/** Returns x and y of every piece of that name. */
	private List<List<Object>> places(String name)
	{
		return pieces(name).stream()
			.map(piece -> List.<Object>of(piece.get("x"), piece.get("y")))
			.collect(Collectors.toList());
	}

	@Test
	public void movedFurnitureIsAnnounced()
	{
		visit(house(52));

		visitAgain(house(53));

		assertEquals(2, updates().size());
		assertEquals(List.of("house-layout"), changes(1));
		// One tile further east than the 8 it was counted at
		assertEquals(9, piece("AMULET_OF_GLORY", "x"));
	}

	@Test
	public void furtherPieceIsAnnounced()
	{
		FakeHouse more = house();
		more.decoration(ObjectID.POH_TROPHY_AMULETOFGLORY_4, 0, 50, 40);
		visit(house());

		visitAgain(more);

		assertEquals(2, updates().size());
		assertEquals(List.of("house-layout"), changes(1));
		assertEquals(2, pieces("AMULET_OF_GLORY").size());
	}

	@Test
	public void dummyWithSomethingAttachedIsAPiece()
	{
		visit(attachedDummy());

		assertEquals(List.of(dummyPiece()), pieces("COMBAT_DUMMY"));
	}

	@Test
	public void layoutIsTheSameWithAndWithoutSomethingAttachedToTheDummy()
	{
		visit(houseWith(ObjectID.POH_COMBAT_DUMMY));
		Object plain = layout();

		visitAgain(attachedDummy());

		assertEquals(plain, layout());
		visitAgain(houseWith(ObjectID.POH_COMBAT_DUMMY));
		assertEquals(1, updates().size());
	}

	@Test
	public void attachingAndDetachingDuringAVisitSendsNothing()
	{
		FakeHouse house = house();
		GameObject dummy = house.object(ObjectID.POH_COMBAT_DUMMY, 0, 50, 50, 1, 1, 0);
		visit(house);

		// The NPC appears just before the object goes
		NPC attached = house.npc(NpcID.POH_COMBAT_DUMMY_NPC, 0, 50, 50);
		visit.spawn(attached);
		visit.despawn(dummy);
		visit.settle();

		assertEquals(List.of(dummyPiece()), pieces("COMBAT_DUMMY"));
		assertEquals(1, updates().size());

		visit.despawn(attached);
		visit.spawn(dummy);
		visit.settle();

		assertEquals(List.of(dummyPiece()), pieces("COMBAT_DUMMY"));
		assertEquals(1, updates().size());
	}

	@Test
	public void dummyTakenAwayAfterDetachingIsNoPieceAnyMore()
	{
		FakeHouse house = attachedDummy();
		visit(house);

		GameObject dummy = house.object(ObjectID.POH_COMBAT_DUMMY, 0, 50, 50, 1, 1, 0);
		visit.despawn(house.npcs.get(0));
		visit.spawn(dummy);
		visit.despawn(dummy);
		// The empty space to build one
		visit.spawn(house.object(ObjectID.POH_COMBAT_ROOM_6, 0, 50, 50, 1, 1, 0));
		visit.settle();

		assertEquals(List.of(), pieces("COMBAT_DUMMY"));
	}

	@Test
	public void attachedDummyStaysAPieceWhenItsNpcIsOutOfView()
	{
		FakeHouse house = attachedDummy();
		visit(house);

		visit.despawn(house.npcs.get(0));
		// Something that makes the house be read again
		visit.spawn(house.decoration(UNKNOWN_OBJECT, 0, 50, 53));
		visit.settle();

		assertEquals(List.of(dummyPiece()), pieces("COMBAT_DUMMY"));
		assertEquals(1, updates().size());
	}

	@Test
	public void otherNpcIsNoPiece()
	{
		FakeHouse house = house();
		house.npc(UNKNOWN_NPC, 0, 50, 50);

		visit(house);

		// The amulet and the two portals
		assertEquals(3, reader().pieces().size());
	}

	@Test
	public void anotherReadThatFindsNothingMovedSendsNothing()
	{
		FakeHouse house = house();
		visit(house);

		visit.spawn(house.decoration(UNKNOWN_OBJECT, 0, 50, 50));
		visit.settle();

		assertEquals(1, updates().size());
	}

	@Test
	public void layoutIsNotReadInBuildingMode()
	{
		visit(house(52));
		Object before = layout();

		visitBuilding(doorless(53), true);

		assertEquals(1, updates().size());
		assertEquals(before, layout());

		visitBuilding(house(53), false);

		assertEquals(2, updates().size());
		assertEquals(List.of("house-layout"), changes(1));
	}

	@Test
	public void firstVisitInBuildingModeGivesNoLayout()
	{
		visitBuilding(doorless(52), true);

		Map<String, Object> reply = visit.ask("get-house-layout", "house-layout");
		assertEquals(false, reply.get("available"));
		assertFalse(reply.containsKey("houseLayout"));
	}

	@Test
	public void someoneElsesHouseIsNeverRead()
	{
		visit(house(52));
		Object own = layout();
		int saves = visit.store.saves;

		// Straight from the player's own house, without a new house key
		visit.enter(house(53));
		visit.settle();
		visit.leave();
		visit.enter(house(54));
		visit.settle();

		assertEquals(1, updates().size());
		assertEquals(saves, visit.store.saves);
		assertEquals(own, layout());
	}

	@Test
	public void leavingBeforeTheHouseStandsStillChangesNothing()
	{
		visit(house(52));
		Object before = layout();
		int saves = visit.store.saves;
		visit.leave();

		visit.enterOwn(house(53));
		visit.tick(1);
		visit.leave();
		visit.settle();

		assertEquals(1, updates().size());
		assertEquals(saves, visit.store.saves);
		assertEquals(before, layout());
	}

	@Test
	public void layoutCanBeAskedForAfterLeaving()
	{
		visit(house());
		Object inside = layout();

		visit.leave();

		assertNotNull(inside);
		assertEquals(inside, layout());
	}

	@Test
	public void onlyARequestForSavedDataReadsIt()
	{
		visit(house());
		visit.leave();
		int loads = visit.store.loads;

		// What the plugin sends itself arrives at it too, and clearing needs nothing that is saved
		for (String name : List.of("poh-data-updated", "house-layout", "all-data", "distance", "guide-status", "clear"))
		{
			visit.eventBus.post(new PluginMessage("poh-api", name));
		}
		assertEquals(loads, visit.store.loads);

		// One read, and none for the reply
		visit.ask("get-house-layout", "house-layout");
		assertEquals(loads + 1, visit.store.loads);
	}

	@Test
	public void replyDoesNotChangeWhenTheHouseIsReadAgain()
	{
		visit(house(52));
		Map<String, Object> reply = visit.ask("get-house-layout", "house-layout");
		String taken = new Gson().toJson(reply);

		visitAgain(house(53));

		assertNotEquals(reply.get("houseLayout"), layout());
		assertEquals(taken, new Gson().toJson(reply));
	}

	@Test
	public void trapdoorConnectsWithTheLadderBelow()
	{
		visit(trapdoor(ObjectID.POH_TRAPDOOR_OAK_7));

		// The stairs and this one
		assertEquals(2, reader().connections().size());
		Map<?, ?> connection = connectionDownFrom(ObjectID.POH_TRAPDOOR_OAK_7);
		assertEquals(List.of(ObjectID.POH_DUNGEON_LADDER_OAK, 0, 5, -4), place(connection.get("lower")));
		assertEquals(List.of(ObjectID.POH_TRAPDOOR_OAK_7, 1, 10, 1), place(connection.get("upper")));
	}

	@Test
	public void openTrapdoorAtTheNextVisitIsSavedButNotAnnounced()
	{
		visit(trapdoor(ObjectID.POH_TRAPDOOR_OAK_7));

		visitAgain(trapdoor(ObjectID.POH_TRAPDOOR_OAK_OPEN_7));

		assertEquals(1, updates().size());
		assertNotNull(connectionDownFrom(ObjectID.POH_TRAPDOOR_OAK_OPEN_7));
	}

	@Test
	public void openingATrapdoorInTheHouseKeepsOneConnection()
	{
		FakeHouse house = ladder();
		GroundObject closed = house.onGround(ObjectID.POH_TRAPDOOR_OAK_7, 1, 54, 46);
		visit(house);

		visit.despawn(closed);
		visit.spawn(house.onGround(ObjectID.POH_TRAPDOOR_OAK_OPEN_7, 1, 54, 46));
		// A trapdoor alone starts no new read, but this does
		visit.spawn(house.decoration(UNKNOWN_OBJECT, 0, 50, 50));
		visit.settle();

		assertEquals(1, updates().size());
		assertEquals(2, reader().connections().size());
		assertNotNull(connectionDownFrom(ObjectID.POH_TRAPDOOR_OAK_OPEN_7));
	}

	/**
	 * Damages a saved layout, expects it to count as none while every request is still answered, and expects the next
	 * visit to save a whole one.
	 */
	private void countsAsNoLayout(Consumer<JsonObject> damage)
	{
		visit(house());
		Object whole = layout();
		JsonObject saved = new Gson().fromJson(visit.store.json, JsonObject.class);
		damage.accept(saved.getAsJsonObject("layout"));
		visit.store.json = saved.toString();
		visit.leave();

		for (String request : List.of("get-house-location", "get-teleports", "get-utilities", "get-skilling",
			"get-storage"))
		{
			visit.eventBus.post(new PluginMessage("poh-api", request));
		}
		assertFalse(visit.ask("get-all", "all-data").containsKey("houseLayout"));
		Map<String, Object> reply = visit.ask("get-house-layout", "house-layout");
		assertEquals(false, reply.get("available"));
		assertFalse(reply.containsKey("houseLayout"));
		assertNull(visit.store.load().getLayout());

		visit(house());

		assertEquals(whole, layout());
		assertEquals(2, updates().size());
		assertEquals(List.of("house-layout"), changes(1));
	}

	private static JsonObject first(JsonObject layout, String key)
	{
		return layout.getAsJsonArray(key).get(0).getAsJsonObject();
	}

	private static JsonArray rows(JsonObject layout)
	{
		return first(layout, "floors").getAsJsonArray("steps");
	}

	@Test
	public void savedLayoutWithoutAStartCountsAsNone()
	{
		countsAsNoLayout(layout -> layout.remove("start"));
	}

	@Test
	public void savedLayoutWithoutFloorsCountsAsNone()
	{
		countsAsNoLayout(layout -> layout.remove("floors"));
	}

	@Test
	public void savedLayoutWithAFloorWithoutStepsCountsAsNone()
	{
		countsAsNoLayout(layout -> first(layout, "floors").remove("steps"));
	}

	@Test
	public void savedLayoutWithARowTooFewCountsAsNone()
	{
		countsAsNoLayout(layout -> rows(layout).remove(0));
	}

	@Test
	public void savedLayoutWithARowTooShortCountsAsNone()
	{
		countsAsNoLayout(layout -> rows(layout).set(0, new JsonPrimitive(rows(layout).get(0).getAsString().substring(2))));
	}

	@Test
	public void savedLayoutWithoutPiecesCountsAsNone()
	{
		countsAsNoLayout(layout -> layout.remove("pieces"));
	}

	@Test
	public void savedLayoutWithAPieceWithoutTilesCountsAsNone()
	{
		countsAsNoLayout(layout -> first(layout, "pieces").remove("tiles"));
	}

	@Test
	public void savedLayoutWithAPieceWithoutANameCountsAsNone()
	{
		countsAsNoLayout(layout -> first(layout, "pieces").remove("name"));
	}

	@Test
	public void savedLayoutWithNothingForAPieceCountsAsNone()
	{
		countsAsNoLayout(layout -> layout.getAsJsonArray("pieces").set(0, JsonNull.INSTANCE));
	}

	@Test
	public void savedLayoutWithNothingForATileCountsAsNone()
	{
		countsAsNoLayout(layout -> first(layout, "pieces").getAsJsonArray("tiles").set(0, JsonNull.INSTANCE));
	}

	@Test
	public void savedLayoutWithoutConnectionsCountsAsNone()
	{
		countsAsNoLayout(layout -> layout.remove("connections"));
	}

	@Test
	public void savedLayoutWithAConnectionWithoutALowerEndCountsAsNone()
	{
		countsAsNoLayout(layout -> first(layout, "connections").remove("lower"));
	}

	@Test
	public void savedLayoutWithAConnectionWithoutAnUpperEndCountsAsNone()
	{
		countsAsNoLayout(layout -> first(layout, "connections").remove("upper"));
	}

	@Test
	public void savedLayoutWithAnEndWithoutTilesCountsAsNone()
	{
		countsAsNoLayout(layout -> first(layout, "connections").getAsJsonObject("upper").remove("tiles"));
	}
}
