package com.pohapi;

import java.util.Arrays;
import java.util.Collections;
import net.runelite.api.GameState;
import net.runelite.api.events.CommandExecuted;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.gameval.ObjectID;
import net.runelite.api.gameval.VarbitID;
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

	private void pohwalk(String name)
	{
		visit.eventBus.post(new CommandExecuted("pohwalk", new String[]{name}));
	}

	private void assertChat(String... lines)
	{
		assertEquals(Arrays.asList(lines), visit.chat);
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

		String saved = "POH layout 1: floors 0 (247 tiles), 1 (60 tiles); 1 connections; 2 pieces (saved at an earlier visit)";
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
}
