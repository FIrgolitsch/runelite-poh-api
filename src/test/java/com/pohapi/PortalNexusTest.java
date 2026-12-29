package com.pohapi;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.gameval.ObjectID;
import net.runelite.api.gameval.VarbitID;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class PortalNexusTest
{
	@Test
	public void readsDestinations()
	{
		Map<Integer, Integer> varbits = new HashMap<>();
		varbits.put(VarbitID.POH_NEXUS_TELE_1, 25);
		varbits.put(VarbitID.POH_NEXUS_TELE_2, 6);
		varbits.put(VarbitID.POH_NEXUS_TELE_45, 41);
		varbits.put(VarbitID.POH_NEXUS_TELE_3, 999);
		assertEquals(Arrays.asList("YANILLE", "FENKENSTRAINS_CASTLE", "BOAT"),
			PortalNexus.destinations(id -> varbits.getOrDefault(id, 0)));
		assertEquals(Collections.emptyList(), PortalNexus.destinations(id -> 0));
	}

	@Test
	public void everyDestinationHasItsOwnValue()
	{
		for (int value = 1; value <= HousePortal.values().length; value++)
		{
			assertTrue("value " + value, HousePortal.fromNexusValue(value) != null);
		}
	}

	@Test
	public void recognisesSlots()
	{
		assertTrue(PortalNexus.isSlot(VarbitID.POH_NEXUS_TELE_1));
		assertTrue(PortalNexus.isSlot(VarbitID.POH_NEXUS_TELE_45));
		assertFalse(PortalNexus.isSlot(VarbitID.POH_NEXUS_TELE_1_TEMP));
	}

	@Test
	public void tellsHousesApart()
	{
		HouseScanner scanner = new HouseScanner();
		assertFalse(scanner.isInOtherHouse());

		scanner.houseKeyChanged(7, 1);
		scanner.sceneLoading(1);
		scanner.objectAdded(ObjectID.POH_EXIT_PORTAL, 1);
		assertFalse(scanner.isInOtherHouse());

		scanner.sceneLoading(9);
		scanner.objectAdded(ObjectID.POH_EXIT_PORTAL, 9);
		assertTrue(scanner.isInOtherHouse());

		scanner.sceneLoading(20);
		assertFalse(scanner.isInOtherHouse());
	}
}
