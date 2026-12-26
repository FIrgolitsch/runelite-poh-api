package com.pohapi;

import java.awt.Point;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.runelite.api.gameval.ObjectID;
import net.runelite.client.events.PluginMessage;
import static org.junit.Assert.assertEquals;
import org.junit.Test;

/**
 * Where a player can walk in their own house, seen in what the plugin saves and draws.
 * <p>
 * The house is two by two rooms, x 40 to 55 and y 40 to 55. The exit portal takes x 44 to 45 and y 45 to 46, and
 * the player arrives just north of it, at 44,47. A mounted amulet of glory is at 52,44.
 */
public class HouseWalkingTest
{
	private final FakeHouse house = house();
	private final HouseVisit visit = new HouseVisit();

	private static FakeHouse house()
	{
		FakeHouse house = new FakeHouse();
		house.rooms(0, 5, 5, 2, 2);
		house.object(ObjectID.POH_EXIT_PORTAL, 0, 44, 45, 2, 2, 0);
		house.decoration(ObjectID.POH_TROPHY_AMULETOFGLORY_4, 0, 52, 44);
		house.standAt(0, 44, 47);
		return house;
	}

	/** A wall from south to north over the whole plot, between x 47 and 48, with a doorway at y 44. */
	private void wallWithDoorway()
	{
		for (int y = 40; y <= 55; y++)
		{
			if (y != 44)
			{
				house.wall(0, 47, y, FakeHouse.EAST);
			}
		}
	}

	/** Enters the house, and returns the saved number of tiles from the exit portal to the amulet. */
	private int tilesToGlory()
	{
		visit.enterOwn(house);
		visit.settle();
		return visit.store.load().getPortalDistances().get(ObjectID.POH_TROPHY_AMULETOFGLORY_4);
	}

	@Test
	public void closedDoorIsNoObstacle()
	{
		wallWithDoorway();
		house.closedDoor(0, 47, 44, FakeHouse.EAST);
		// 45,47, 46,47, 47,46, 47,45, 47,44, then through the doorway east to 51,44, beside the amulet
		assertEquals(9, tilesToGlory());
	}

	@Test
	public void walksStraightWithoutAWall()
	{
		// Two tiles east to 46,47, then five diagonal and straight steps to 51,44
		assertEquals(7, tilesToGlory());
	}

	@Test
	public void emptyDoorwayIsNoObstacle()
	{
		wallWithDoorway();
		assertEquals(9, tilesToGlory());
	}

	@Test
	public void openDoorOutOfTheWayIsNoObstacle()
	{
		wallWithDoorway();
		house.openDoor(0, 47, 44, FakeHouse.NORTH, false);
		assertEquals(9, tilesToGlory());
	}

	@Test
	public void openDoorInTheWayBlocksNoMoreThanAClosedOne()
	{
		wallWithDoorway();
		// Stands between 47,44 and 47,45, where it would leave only the way in from the west: 10 tiles
		house.openDoor(0, 47, 44, FakeHouse.NORTH, true);
		assertEquals(9, tilesToGlory());
	}

	@Test
	public void wallOnTheEdgeOfADoorStillBlocks()
	{
		wallWithDoorway();
		house.closedDoor(0, 47, 44, FakeHouse.EAST);
		// The same edge, from the tile on the other side of it
		house.wall(0, 48, 44, FakeHouse.WEST);
		assertEquals(-1, tilesToGlory());
	}

	@Test
	public void secondSideOfACornerWallStillBlocksOnTheEdgeOfADoor()
	{
		wallWithDoorway();
		house.closedDoor(0, 47, 44, FakeHouse.EAST);
		// One object along the south and west sides of 48,44. Its second side is on the door's edge
		house.cornerWall(0, 48, 44, FakeHouse.SOUTH, FakeHouse.WEST);
		assertEquals(-1, tilesToGlory());
	}

	@Test
	public void cannotWalkAroundOverGroundThatIsNotLoaded()
	{
		wallWithDoorway();
		// The doorway is walled up, so the only way left would pass south of y 40, which is outside the plot
		house.wall(0, 47, 44, FakeHouse.EAST);
		assertEquals(-1, tilesToGlory());
	}

	@Test
	public void drawnPathGoesThroughADoorThatStandsInTheWay()
	{
		wallWithDoorway();
		house.openDoor(0, 47, 44, FakeHouse.NORTH, true);
		visit.enterOwn(house);
		visit.settle();

		visit.eventBus.post(new PluginMessage("poh-api", "path", Map.of("target", "AMULET_OF_GLORY")));

		List<Point> path = visit.injector.getInstance(HouseGuide.class).getPath().stream()
			.map(tile -> new Point(tile.getSceneX(), tile.getSceneY()))
			.collect(Collectors.toList());
		assertEquals(9, path.size());
		// Which way it takes to the doorway and past it may vary, but not where it passes the wall or where it ends
		assertEquals(new Point(47, 44), path.get(4));
		assertEquals(new Point(48, 44), path.get(5));
		assertEquals(new Point(51, 44), path.get(8));
	}
}
