package com.pohapi;

import com.google.gson.Gson;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.runelite.api.CollisionDataFlag;
import net.runelite.api.GameState;
import net.runelite.api.TileObject;
import net.runelite.api.events.GameStateChanged;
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
 * The layout of a house the player visits, seen through the real plugin.
 * <p>
 * The house is two by two rooms on floor 0, x 40 to 55 and y 40 to 55, and one room on floor 1, x 40 to 47 and
 * y 48 to 55. The exit portal takes x 44 to 45 and y 45 to 46, so layouts count their tiles from 44,45. A wall with a
 * closed door in its doorway at y 44 runs between x 47 and 48, and a mounted amulet of glory hangs on row 44 east of it.
 * A straight staircase at x 43 to 44 and y 51 to 52 leads up to a portal to Weiss at 41,54. The player stands at 44,42.
 */
public class VisitedLayoutTest
{
	private final HouseVisit visit = new HouseVisit();

	/** The house with an open doorway and the amulet at that x. */
	private static FakeHouse doorless(int gloryX)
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
		house.decoration(ObjectID.POH_TROPHY_AMULETOFGLORY_4, 0, gloryX, 44);
		house.object(ObjectID.POH_STAIRS_4, 0, 43, 51, 2, 2, 0);
		house.object(ObjectID.POH_STAIRSTOP_4, 1, 43, 51, 2, 2, 0);
		house.object(ObjectID.POH_PORTAL_TEAK_WEISS, 1, 41, 54, 1, 1, 0);
		house.standAt(0, 44, 42);
		return house;
	}

	/** The house with its door closed and the amulet at that x. */
	private static FakeHouse house(int gloryX)
	{
		FakeHouse house = doorless(gloryX);
		house.closedDoor(0, 47, 44, FakeHouse.EAST);
		return house;
	}

	/** Goes to a town, then into the player's own house, and stays until it has been read. */
	private void visitOwn(FakeHouse house)
	{
		visit.leave();
		visit.enterOwn(house);
		visit.settle();
	}

	/** Goes to a town, then into someone else's house, and stays until it has been read. */
	private void visitOther(FakeHouse house)
	{
		visit.leave();
		visit.enter(house);
		visit.settle();
	}

	private Map<String, Object> currentHouse()
	{
		return visit.ask("get-current-house", "current-house");
	}

	/** Returns the layout of the visited house as asked for now, or null. */
	private Map<?, ?> visitedLayout()
	{
		Map<?, ?> house = (Map<?, ?>) currentHouse().get("visitedHouse");
		return house == null ? null : (Map<?, ?>) house.get("houseLayout");
	}

	/** Returns the player's own layout as asked for now, or null. */
	private Object ownLayout()
	{
		return visit.ask("get-house-layout", "house-layout").get("houseLayout");
	}

	private LayoutReader reader()
	{
		return new LayoutReader(visitedLayout());
	}

	/** Returns the only piece of that name. */
	private static Map<?, ?> piece(LayoutReader reader, String name)
	{
		List<Map<?, ?>> pieces = reader.pieces().stream()
			.filter(piece -> name.equals(piece.get("name")))
			.collect(Collectors.toList());
		assertEquals(1, pieces.size());
		return pieces.get(0);
	}

	private int updates()
	{
		return visit.sent("current-house-updated").size();
	}

	private void state(GameState state)
	{
		GameStateChanged event = new GameStateChanged();
		event.setGameState(state);
		visit.eventBus.post(event);
	}

	/** The owner builds the Varrock portal again in another wood, where it stood. */
	private void rebuild(FakeHouse house, TileObject portal)
	{
		visit.despawn(portal);
		visit.spawn(house.object(ObjectID.POH_PORTAL_MAG_VARROCK, 0, 50, 50, 1, 1, 0));
	}

	@Test
	public void sharesTheLayoutOnceTheHouseStandsStill()
	{
		visit.leave();
		visit.enter(house(52));
		visit.tick(1);
		assertNull(visitedLayout());
		visit.tick(1);

		List<PluginMessage> updates = visit.sent("current-house-updated");
		PluginMessage last = updates.get(updates.size() - 1);
		assertEquals("OTHER", last.getData().get("state"));
		assertTrue(((Map<?, ?>) last.getData().get("visitedHouse")).containsKey("houseLayout"));
		assertEquals(last.getData(), currentHouse());
	}

	@Test
	public void walkInTheLayoutIsTheDistanceAskedWithVisited()
	{
		visitOther(house(52));
		LayoutReader reader = reader();

		// Three steps from the player to the doorway, one through it and three to the tile west of the amulet
		assertEquals(7, LayoutReader.distance(reader.walk(List.of(0, 0, -3)), piece(reader, "AMULET_OF_GLORY")));
		visit.eventBus.post(new PluginMessage("poh-api", "get-distance",
			Map.of("target", "AMULET_OF_GLORY", "visited", true)));
		Map<String, Object> distance = visit.sent("distance").get(0).getData();
		assertEquals("found", distance.get("status"));
		assertEquals(7, distance.get("tiles"));
		assertEquals("player", distance.get("from"));
	}

	@Test
	public void sameHouseHasTheSameLayoutVisitedAsAtHome()
	{
		visitOwn(house(52));
		Object own = ownLayout();

		visitOther(house(52));

		assertEquals(own, visitedLayout());
		// The staircase is part of what was compared
		assertEquals(1, reader().connections().size());
	}

	@Test
	public void ownRequestKeepsGivingThePlayersOwnLayout()
	{
		visitOwn(house(53));
		Object own = ownLayout();
		visit.leave();
		assertEquals(own, ownLayout());

		visit.enter(house(52));
		assertEquals(own, ownLayout());
		visit.settle();
		assertEquals(own, ownLayout());
		assertEquals(own, visit.ask("get-all", "all-data").get("houseLayout"));
		assertNotNull(visitedLayout());
		assertNotEquals(own, visitedLayout());

		visit.leave();
		assertEquals(own, ownLayout());
	}

	@Test
	public void visitGivesTheOwnRequestNoLayout()
	{
		visitOther(house(52));
		assertNotNull(visitedLayout());

		Map<String, Object> reply = visit.ask("get-house-layout", "house-layout");
		assertEquals(false, reply.get("available"));
		assertFalse(reply.containsKey("houseLayout"));
		visit.leave();
		assertNull(ownLayout());
	}

	@Test
	public void visitSavesAndAnnouncesNothing()
	{
		visitOwn(house(53));
		visit.leave();
		String json = visit.store.json;
		int saves = visit.store.saves;
		int announced = visit.sent("poh-data-updated").size();

		visitOther(house(52));
		assertNotNull(visitedLayout());
		visit.leave();

		assertEquals(saves, visit.store.saves);
		assertEquals(json, visit.store.json);
		assertEquals(announced, visit.sent("poh-data-updated").size());
	}

	/** Expects the layout of a visited house to be gone once that has happened. */
	private void goneAfter(Runnable end)
	{
		visitOther(house(52));
		assertNotNull(visitedLayout());

		end.run();

		assertEquals("NONE", currentHouse().get("state"));
		assertFalse(currentHouse().containsKey("visitedHouse"));
	}

	@Test
	public void layoutIsGoneAfterLeaving()
	{
		goneAfter(visit::leave);
	}

	@Test
	public void layoutIsGoneAfterAHop()
	{
		goneAfter(() -> state(GameState.HOPPING));
	}

	@Test
	public void layoutIsGoneAfterLoggingOut()
	{
		goneAfter(() -> state(GameState.LOGIN_SCREEN));
	}

	@Test
	public void anotherHouseStraightAfterThePlayersOwnHasItsOwnLayout()
	{
		visitOwn(house(53));
		Object own = ownLayout();

		visit.enter(house(52));
		visit.settle();

		assertEquals("OTHER", currentHouse().get("state"));
		// The amulet is eight tiles east of the portal's corner there, and nine at home
		assertEquals(8, piece(reader(), "AMULET_OF_GLORY").get("x"));
		assertEquals(own, ownLayout());
	}

	@Test
	public void reloadedVisitedHouseHasItsLayoutAgain()
	{
		FakeHouse house = house(52);
		visitOther(house);
		Map<?, ?> layout = visitedLayout();
		assertNotNull(layout);
		int before = updates();

		visit.enter(house);
		visit.settle();

		assertEquals(List.of("NONE", "OTHER"), visit.sent("current-house-updated").subList(before, updates()).stream()
			.map(message -> message.getData().get("state"))
			.collect(Collectors.toList()));
		assertEquals(layout, visitedLayout());
	}

	@Test
	public void playersOwnBuildingModeDoesNotHideTheLayout()
	{
		FakeHouse house = house(52);
		house.varbits.put(VarbitID.POH_BUILDING_MODE, 1);

		visitOther(house);

		assertNotNull(visitedLayout());
	}

	@Test
	public void doorOpenedByTheHostSendsNothingNew()
	{
		FakeHouse house = doorless(52);
		TileObject door = house.closedDoor(0, 47, 44, FakeHouse.EAST);
		TileObject portal = house.object(ObjectID.POH_PORTAL_TEAK_VARROCK, 0, 50, 50, 1, 1, 0);
		visitOther(house);
		Object floors = visitedLayout().get("floors");
		int before = updates();

		// The open door no longer blocks the doorway, and stands on the north side of its tile instead
		int[][] flags = house.worldView.getCollisionMaps()[0].getFlags();
		flags[47][44] &= ~CollisionDataFlag.BLOCK_MOVEMENT_EAST;
		flags[48][44] &= ~CollisionDataFlag.BLOCK_MOVEMENT_WEST;
		visit.despawn(door);
		visit.spawn(house.openDoor(0, 47, 44, FakeHouse.NORTH, true));
		// A door alone starts no new read, but this does
		rebuild(house, portal);
		visit.settle();

		assertEquals(before, updates());
		assertEquals(floors, visitedLayout().get("floors"));
		// It was read again
		assertEquals(ObjectID.POH_PORTAL_MAG_VARROCK, piece(reader(), "VARROCK").get("id"));
	}

	@Test
	public void rebuiltPieceHasItsNewIdWithoutAnUpdate()
	{
		FakeHouse house = house(52);
		TileObject portal = house.object(ObjectID.POH_PORTAL_TEAK_VARROCK, 0, 50, 50, 1, 1, 0);
		visitOther(house);
		assertEquals(ObjectID.POH_PORTAL_TEAK_VARROCK, piece(reader(), "VARROCK").get("id"));
		int before = updates();

		rebuild(house, portal);
		visit.settle();

		assertEquals(before, updates());
		assertEquals(ObjectID.POH_PORTAL_MAG_VARROCK, piece(reader(), "VARROCK").get("id"));
	}

	@Test
	public void thereIsNoVisitedHouseAtHomeOrWhenItCannotTell()
	{
		FakeHouse house = house(52);
		visitOwn(house);
		assertEquals("OWN", currentHouse().get("state"));
		assertFalse(currentHouse().containsKey("visitedHouse"));

		// Loaded again without a new house key, which proves nothing about it
		visit.enter(house);
		visit.settle();

		assertEquals("UNKNOWN", currentHouse().get("state"));
		assertFalse(currentHouse().containsKey("visitedHouse"));
	}

	@Test(expected = UnsupportedOperationException.class)
	public void visitedLayoutCannotBeChanged()
	{
		visitOther(house(52));
		((List<?>) reader().pieces().get(0).get("tiles")).clear();
	}

	@Test
	public void replyTakenDuringTheVisitDoesNotChange()
	{
		visitOther(house(52));
		Map<String, Object> reply = currentHouse();
		assertTrue(((Map<?, ?>) reply.get("visitedHouse")).containsKey("houseLayout"));
		String taken = new Gson().toJson(reply);

		visit.leave();

		assertEquals(taken, new Gson().toJson(reply));
	}
}
