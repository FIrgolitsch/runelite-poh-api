package com.pohapi;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.runelite.api.gameval.ObjectID;
import net.runelite.client.events.PluginMessage;
import static org.junit.Assert.assertEquals;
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
	private final HouseVisit visit = new HouseVisit();

	/** The house with an open doorway and no amulet. The player arrives at 44,47. */
	private static FakeHouse bare()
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
		house.object(ObjectID.POH_STAIRS_4, 0, 43, 51, 2, 2, 0);
		house.object(ObjectID.POH_STAIRSTOP_4, 1, 43, 51, 2, 2, 0);
		house.object(ObjectID.POH_PORTAL_TEAK_WEISS, 1, 41, 54, 1, 1, 0);
		house.standAt(0, 44, 47);
		return house;
	}

	private static FakeHouse house()
	{
		FakeHouse house = bare();
		house.closedDoor(0, 47, 44, FakeHouse.EAST);
		house.decoration(ObjectID.POH_TROPHY_AMULETOFGLORY_4, 0, 52, 44);
		return house;
	}

	/** Enters the player's own house and stays until it has been read. */
	private void visit(FakeHouse house)
	{
		visit.enterOwn(house);
		visit.settle();
	}

	private List<PluginMessage> updates()
	{
		return visit.sent("poh-data-updated");
	}

	private Object layout()
	{
		return visit.ask("get-house-layout", "house-layout").get("houseLayout");
	}

	private LayoutReader reader()
	{
		return new LayoutReader((Map<?, ?>) layout());
	}

	@Test
	public void announcesTheLayoutWithTheHouseData()
	{
		visit(house());

		assertEquals(1, updates().size());
		Map<String, Object> update = updates().get(0).getData();
		assertTrue(((List<?>) update.get("changedCategories")).contains("house-layout"));
		assertTrue(update.containsKey("houseLayout"));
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
		Map<?, ?> weiss = reader.pieces().stream()
			.filter(piece -> "WEISS".equals(piece.get("name")))
			.findFirst()
			.orElseThrow(AssertionError::new);
		// Three tiles to the staircase, one up it and one on to the portal
		assertEquals(5, LayoutReader.distance(reader.walk(reader.start()), weiss));

		visit.eventBus.post(new PluginMessage("poh-api", "get-distance", Map.of("target", "WEISS")));
		assertEquals("no-path", visit.sent("distance").get(0).getData().get("status"));
	}
}
