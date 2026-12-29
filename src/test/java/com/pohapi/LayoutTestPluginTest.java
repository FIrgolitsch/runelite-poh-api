package com.pohapi;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.runelite.api.GameState;
import net.runelite.api.events.CommandExecuted;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.gameval.ObjectID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.events.PluginMessage;
import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class LayoutTestPluginTest
{
	/** Of {@link #house()}: 16 by 16 tiles less the portal and the staircase, and 8 by 8 less the staircase. */
	private static final String FIRST_LAYOUT =
		"POH layout 1: floors 0 (248 tiles), 1 (60 tiles); 1 connections; 2 pieces";
	/** Two steps east past the portal, then five more to the tile west of the glory. */
	private static final String GLORY_7 = "AMULET_OF_GLORY: 7 tiles by the layout, POH API says 7 tiles";
	/** Made up: a chair or another thing POH API does not know. */
	private static final int CHAIR = 900004;
	/** Of {@link #otherHouse()}: 16 by 16 tiles less the portal and the chair. */
	private static final String OTHER_LAYOUT =
		"POH layout of this house: floors 0 (248 tiles); 0 connections; 2 pieces";

	private final HouseVisit visit = new HouseVisit();

	public LayoutTestPluginTest()
	{
		visit.eventBus.register(visit.injector.getInstance(LayoutTestPlugin.class));
	}

	/**
	 * Two by two squares downstairs, x and y 40 to 55, and one upstairs above the north-west one. The exit portal is at
	 * 44,45, the player just north of it at 44,47, a mounted glory at 52,44 and a staircase at 43,51 on both floors.
	 */
	private static FakeHouse house()
	{
		FakeHouse house = new FakeHouse();
		house.rooms(0, 5, 5, 2, 2);
		house.rooms(1, 5, 6, 1, 1);
		house.object(ObjectID.POH_EXIT_PORTAL, 0, 44, 45, 2, 2, 0);
		house.standAt(0, 44, 47);
		house.decoration(ObjectID.POH_TROPHY_AMULETOFGLORY_4, 0, 52, 44);
		house.object(ObjectID.POH_STAIRS_4, 0, 43, 51, 2, 2, 0);
		house.object(ObjectID.POH_STAIRSTOP_4, 1, 43, 51, 2, 2, 0);
		return house;
	}

	/** Walls on all sides of the glory. */
	private static void boxInTheGlory(FakeHouse house)
	{
		for (int side : new int[]{FakeHouse.WEST, FakeHouse.NORTH, FakeHouse.EAST, FakeHouse.SOUTH})
		{
			house.wall(0, 52, 44, side);
		}
	}

	/** Loads the own house, and stays long enough for POH API to read it and for the plugin to say what it has to. */
	private void visit(FakeHouse house)
	{
		visit.enterOwn(house);
		visit.tick(12);
	}

	private void goToTown()
	{
		visit.leave();
		visit.tick(11);
	}

	/**
	 * Someone else's house: two by two squares, the exit portal at 44,45, a mounted glory at 50,44 and a chair of two by
	 * two tiles at 44,49. The player is at 44,47.
	 */
	private static FakeHouse otherHouse()
	{
		FakeHouse house = new FakeHouse();
		house.rooms(0, 5, 5, 2, 2);
		house.object(ObjectID.POH_EXIT_PORTAL, 0, 44, 45, 2, 2, 0);
		house.standAt(0, 44, 47);
		house.object(CHAIR, 0, 44, 49, 2, 2, 0);
		house.decoration(ObjectID.POH_TROPHY_AMULETOFGLORY_4, 0, 50, 44);
		return house;
	}

	/** Goes from a town into someone else's house, and stays as long as in {@link #visit}. */
	private void visitOther(FakeHouse house)
	{
		goToTown();
		visit.enter(house);
		visit.tick(12);
	}

	private void pohwalk(String name)
	{
		visit.eventBus.post(new CommandExecuted("pohwalk", new String[]{name}));
	}

	private void assertChat(String... lines)
	{
		assertEquals(Arrays.asList(lines), visit.chat);
	}

	/** The player is on each of the tiles for one tick. */
	private void walk(FakeHouse house, int floor, int[]... tiles)
	{
		for (int[] tile : tiles)
		{
			house.standAt(floor, tile[0], tile[1]);
			visit.tick(1);
		}
	}

	@Test
	public void countsTheWalksAndSaysWhereTheStairsLead()
	{
		FakeHouse house = house();
		visit(house);
		// To the south of the staircase
		walk(house, 0, new int[]{44, 48}, new int[]{44, 49}, new int[]{44, 50});
		// Longer than it takes to count the walk as finished, which says it only once
		visit.tick(5);
		// Up: the player arrives north of the upper end
		walk(house, 1, new int[]{44, 53});
		walk(house, 1, new int[]{45, 54}, new int[]{46, 54});
		visit.tick(2);
		// Down, but north of the lower end, where the layout has nobody arrive
		walk(house, 0, new int[]{43, 53});
		// Five tiles to a tile three away
		walk(house, 0, new int[]{43, 54}, new int[]{43, 55}, new int[]{44, 55}, new int[]{45, 54}, new int[]{46, 53});
		visit.tick(2);

		assertChat(
			FIRST_LAYOUT,
			"Walked 3 tiles on floor 0, the layout says 3",
			"Went up to floor 1: landed on a tile the layout gives for it: yes",
			"Walked 2 tiles on floor 1, the layout says 2",
			"Went down to floor 0: landed on a tile the layout gives for it: NO, at -1,8",
			"Walked 5 tiles on floor 0, the layout says 3");
	}

	@Test
	public void takesTwoTicksWithoutMovingAsTheEndOfAWalk()
	{
		FakeHouse house = house();
		visit(house);
		walk(house, 0, new int[]{44, 48}, new int[]{44, 48}, new int[]{44, 49});
		visit.tick(1);
		assertChat(FIRST_LAYOUT);
		visit.tick(1);

		assertChat(FIRST_LAYOUT, "Walked 2 tiles on floor 0, the layout says 2");
	}

	@Test
	public void saysThatTheCountCanBeShortWithRunOn()
	{
		FakeHouse house = house();
		house.varps.put(VarPlayerID.OPTION_RUN, 1);
		visit(house);
		// Two tiles in one tick
		walk(house, 0, new int[]{44, 49});
		visit.tick(2);

		assertChat(FIRST_LAYOUT,
			"Walked 2 tiles on floor 0, the layout says 2 (Run is on, so the count can be short)");
	}

	@Test
	public void saysThereIsNoWayWhenTheLayoutHasNone()
	{
		FakeHouse house = house();
		boxInTheGlory(house);
		visit(house);
		// Into the box, where no walk of the layout leads
		walk(house, 0, new int[]{52, 44});
		visit.tick(2);

		assertChat(
			"POH layout 1: floors 0 (247 tiles), 1 (60 tiles); 1 connections; 2 pieces",
			"Walked 8 tiles on floor 0, the layout says there is no way");
	}

	@Test
	public void saysNothingWhileThePlayerStands()
	{
		visit(house());
		visit.tick(20);

		assertChat(FIRST_LAYOUT);
	}

	@Test
	public void forgetsAWalkWhenTheSceneLoads()
	{
		FakeHouse house = house();
		visit(house);
		walk(house, 0, new int[]{44, 48}, new int[]{44, 49});
		// The house loads again where it is, as when a RuneLite setting changes
		visit.enter(house);
		visit.tick(12);
		walk(house, 0, new int[]{44, 50});
		visit.tick(2);
		// Out in the middle of a walk, and home again
		walk(house, 0, new int[]{44, 49});
		visit.leave();
		visit.tick(5);
		visit(house);

		assertChat(
			FIRST_LAYOUT,
			"POH layout: unchanged, still number 1",
			"Walked 1 tiles on floor 0, the layout says 1",
			"POH layout: unchanged, still number 1");
	}

	@Test
	public void saysNothingAboutWalkingOutsideAHouse()
	{
		visit(house());
		FakeHouse town = new FakeHouse();
		town.instance = false;
		visit.enter(town);
		walk(town, 0, new int[]{44, 48}, new int[]{44, 49});
		visit.tick(2);

		assertChat(FIRST_LAYOUT);
	}

	@Test
	public void saysNothingAboutWalkingBeforeThereIsALayout()
	{
		FakeHouse house = house();
		house.varbits.put(VarbitID.POH_BUILDING_MODE, 1);
		visit.enterOwn(house);
		walk(house, 0, new int[]{44, 48}, new int[]{44, 49});
		visit.tick(12);

		assertChat("POH layout: none yet");
	}

	@Test
	public void takesTheTileTheServerHasThePlayerOn()
	{
		FakeHouse house = house();
		visit(house);
		house.standAt(1, 44, 53);
		// The client still draws the player where they climbed from
		house.drawnAt(44, 50);
		visit.tick(1);

		assertChat(FIRST_LAYOUT, "Went up to floor 1: landed on a tile the layout gives for it: yes");
	}

	@Test
	public void saysWhatTheLayoutHoldsAndHowFarPiecesAre()
	{
		goToTown();
		FakeHouse house = house();
		visit(house);
		pohwalk("amulet_of_glory");
		// A destination this house has no portal to
		pohwalk("WEISS");
		goToTown();
		visit(house);
		goToTown();
		pohwalk("AMULET_OF_GLORY");

		assertChat(
			"POH layout: none yet",
			FIRST_LAYOUT,
			GLORY_7,
			"WEISS: not there by the layout, POH API says not-built",
			"POH layout: unchanged, still number 1",
			GLORY_7);
	}

	@Test
	public void saysTheSavedLayoutTenTicksAfterLoggingIn()
	{
		HouseVisit before = new HouseVisit();
		before.enterOwn(house());
		before.settle();
		visit.store.json = before.store.json;

		visit.leave();
		visit.tick(9);
		assertEquals(Collections.emptyList(), visit.chat);
		visit.tick(6);

		assertChat(FIRST_LAYOUT + " (saved at an earlier visit)");
	}

	@Test
	public void saysThereIsNoLayoutWhenAskedForAWalkBeforeOne()
	{
		visit.leave();
		pohwalk("AMULET_OF_GLORY");

		assertChat("AMULET_OF_GLORY: no layout yet");
	}

	@Test
	public void countsEachNewLayoutAndStartsAgainAtTheNextLogin()
	{
		goToTown();
		FakeHouse house = house();
		visit(house);
		// Building mode on, a chair built there, building mode off
		house.varbits.put(VarbitID.POH_BUILDING_MODE, 1);
		visit(house);
		house.object(CHAIR, 0, 50, 50, 1, 1, 0);
		house.varbits.put(VarbitID.POH_BUILDING_MODE, 0);
		visit(house);
		for (GameState away : new GameState[]{GameState.LOGIN_SCREEN, GameState.HOPPING})
		{
			GameStateChanged event = new GameStateChanged();
			event.setGameState(away);
			visit.eventBus.post(event);
			goToTown();
		}

		String saved = "POH layout 1: floors 0 (247 tiles), 1 (60 tiles); 1 connections; 2 pieces"
			+ " (saved at an earlier visit)";
		assertChat(
			"POH layout: none yet",
			FIRST_LAYOUT,
			"POH layout: unchanged, still number 1",
			"POH layout 2: floors 0 (247 tiles), 1 (60 tiles); 1 connections; 2 pieces",
			saved,
			saved);
	}

	@Test
	public void asksAgainInAHouseWhenNoLayoutIsKnown()
	{
		goToTown();
		FakeHouse house = house();
		house.varbits.put(VarbitID.POH_BUILDING_MODE, 1);
		visit(house);

		assertChat("POH layout: none yet", "POH layout: none yet");
	}

	@Test
	public void takesTheNearestPieceThatCanBeReached()
	{
		FakeHouse house = house();
		boxInTheGlory(house);
		// Two tiles north of where the player stands, and later in the layout than the boxed in one
		house.decoration(ObjectID.POH_TROPHY_AMULETOFGLORY_4, 0, 44, 50);
		visit(house);
		pohwalk("AMULET_OF_GLORY");

		assertChat(
			"POH layout 1: floors 0 (247 tiles), 1 (60 tiles); 1 connections; 3 pieces",
			"AMULET_OF_GLORY: 2 tiles by the layout, POH API says 2 tiles");
	}

	@Test
	public void saysSoWhenNeitherFindsAWay()
	{
		FakeHouse house = house();
		boxInTheGlory(house);
		visit(house);
		pohwalk("AMULET_OF_GLORY");

		assertChat(
			"POH layout 1: floors 0 (247 tiles), 1 (60 tiles); 1 connections; 2 pieces",
			"AMULET_OF_GLORY: no way by the layout, POH API says no-path");
	}

	@Test
	public void saysWhatAVisitedHouseHoldsOnce()
	{
		visit(house());
		visitOther(otherHouse());
		// As when the nexus menu is read: another update with the same layout
		List<PluginMessage> updates = visit.sent("current-house-updated");
		visit.eventBus.post(updates.get(updates.size() - 1));
		visit.tick(20);

		assertChat(FIRST_LAYOUT, OTHER_LAYOUT);
	}

	@Test
	public void saysAVisitedHouseAgainWhenItsLayoutChanges()
	{
		FakeHouse other = otherHouse();
		visitOther(other);
		visit.spawn(other.object(CHAIR, 0, 50, 50, 1, 1, 0));
		visit.settle();

		// The first line is from logging in in a town, where no layout of the own house is saved
		assertChat("POH layout: none yet", OTHER_LAYOUT,
			"POH layout of this house: floors 0 (247 tiles); 0 connections; 2 pieces");
	}

	@Test
	public void measuresWalksThereAgainstTheVisitedLayout()
	{
		FakeHouse own = house();
		own.object(ObjectID.POH_PORTAL_TEAK_WEISS, 0, 41, 54, 1, 1, 0);
		visit(own);
		visitOther(otherHouse());
		pohwalk("amulet_of_glory");
		pohwalk("WEISS");

		assertChat(
			"POH layout 1: floors 0 (247 tiles), 1 (60 tiles); 1 connections; 3 pieces",
			OTHER_LAYOUT,
			// Two steps east past the portal and three more to the tile west of the glory
			"AMULET_OF_GLORY: 5 tiles by the layout, POH API says 5 tiles",
			"WEISS: not there by the layout, POH API says not-built");
	}

	@Test
	public void countsWalksThereAgainstTheVisitedLayout()
	{
		visit(house());
		FakeHouse other = otherHouse();
		other.standAt(0, 44, 48);
		visitOther(other);
		// Around the chair, which the own house does not have
		walk(other, 0, new int[]{43, 48}, new int[]{43, 49}, new int[]{43, 50}, new int[]{43, 51}, new int[]{44, 51});
		visit.tick(2);

		assertChat(FIRST_LAYOUT, OTHER_LAYOUT, "Walked 5 tiles on floor 0, the layout says 5");
	}

	@Test
	public void takesTheStairsOfTheVisitedHouse()
	{
		visit(otherHouse());
		FakeHouse other = house();
		visitOther(other);
		walk(other, 1, new int[]{44, 53});

		assertChat(
			"POH layout 1: floors 0 (248 tiles); 0 connections; 2 pieces",
			"POH layout of this house: floors 0 (248 tiles), 1 (60 tiles); 1 connections; 2 pieces",
			"Went up to floor 1: landed on a tile the layout gives for it: yes");
	}

	@Test
	public void keepsItsOwnLayoutAndNumberAfterAVisit()
	{
		visit(house());
		visitOther(otherHouse());
		goToTown();
		pohwalk("AMULET_OF_GLORY");
		FakeHouse own = house();
		visit(own);
		pohwalk("AMULET_OF_GLORY");
		// Through where the chair stood in the other house
		walk(own, 0, new int[]{44, 48}, new int[]{44, 49});
		visit.tick(2);

		assertChat(
			FIRST_LAYOUT,
			OTHER_LAYOUT,
			GLORY_7,
			"POH layout: unchanged, still number 1",
			GLORY_7,
			"Walked 2 tiles on floor 0, the layout says 2");
	}
}
