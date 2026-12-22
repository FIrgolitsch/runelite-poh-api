package com.pohapi;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Stream;
import net.runelite.api.gameval.ObjectID;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class HouseTargetsTest
{
	@Test
	public void namesAreUnique()
	{
		Set<String> names = new HashSet<>();
		Stream.of(HousePortal.values(), HouseFurniture.values(), HouseTransport.values())
			.flatMap(Arrays::stream)
			.forEach(name -> assertTrue(name.toString(), names.add(name.toString())));
	}

	@Test
	public void findsObjects()
	{
		assertTrue(HouseTargets.objects("BARROWS").test(ObjectID.POH_PORTAL_TEAK_BARROWS));
		assertFalse(HouseTargets.objects("BARROWS").test(ObjectID.POH_PORTAL_TEAK_WEISS));
		assertTrue(HouseTargets.objects("ORNATE_JEWELLERY_BOX").test(ObjectID.POH_JEWELLERY_BOX_3));
		assertTrue(HouseTargets.objects("FAIRY_RING").test(ObjectID.POH_SPIRIT_RING));
		assertTrue(HouseTargets.objects("SPIRIT_TREE").test(ObjectID.POH_SPIRIT_RING));
		assertNull(HouseTargets.objects("NONE"));
		assertTrue(HouseTargets.isNexus(ObjectID.POH_NEXUS_PORTAL_1));
		assertTrue(HouseTargets.isTarget(ObjectID.POH_FAIRY_RING));
		assertFalse(HouseTargets.isTarget(ObjectID.POH_EXIT_PORTAL));
	}

	@Test
	public void knowsWhatIsBuilt()
	{
		HouseScanner scanner = new HouseScanner();
		scanner.houseKeyChanged(1);
		scanner.sceneLoading(1);
		for (int id : new int[]{ObjectID.POH_EXIT_PORTAL, ObjectID.POH_PORTAL_TEAK_WEISS,
			ObjectID.POH_JEWELLERY_BOX_3, ObjectID.POH_FAIRY_RING})
		{
			scanner.objectAdded(id, 1);
		}
		assertFalse(scanner.isSettled());
		HouseData house = new HouseData("RELLEKKA", scanner.poll(5));
		assertTrue(scanner.isSettled());
		assertTrue(HouseTargets.mayBeBuilt("WEISS", house));
		assertTrue(HouseTargets.mayBeBuilt("ORNATE_JEWELLERY_BOX", house));
		assertTrue(HouseTargets.mayBeBuilt("FAIRY_RING", house));
		// Only the best jewellery box is saved
		assertTrue(HouseTargets.mayBeBuilt("BASIC_JEWELLERY_BOX", house));
		assertFalse(HouseTargets.mayBeBuilt("MARBLE_PORTAL_NEXUS", house));
		assertFalse(HouseTargets.mayBeBuilt("SPIRIT_TREE", house));
		assertFalse(HouseTargets.mayBeBuilt("BARROWS", house));
	}

	@Test
	public void findsMountedCapes()
	{
		HouseScanner scanner = new HouseScanner();
		scanner.houseKeyChanged(1);
		scanner.sceneLoading(1);
		for (int id : new int[]{ObjectID.POH_EXIT_PORTAL, ObjectID.POH_MOUNTED_CRAFTING_CAPE_TRIM,
			ObjectID.POH_MOUNTED_CRAFTING_CAPE, ObjectID.POH_MOUNTED_MAX_CAPE_ARDY})
		{
			scanner.objectAdded(id, 1);
		}
		assertEquals(Arrays.asList("CRAFTING_CAPE", "ARDOUGNE_MAX_CAPE"),
			scanner.poll(5).get("teleports").get("mountedCapes"));
		assertTrue(HouseTargets.objects("CRAFTING_CAPE").test(ObjectID.POH_MOUNTED_CRAFTING_CAPE_TRIM));
	}

	@Test
	public void recognisesGuideMessages()
	{
		assertEquals(GuideType.PATH_ONLY, GuideType.fromMessageName("path-only"));
		assertFalse(GuideType.PATH_ONLY.isArrow());
		assertTrue(GuideType.PATH_ONLY.isOutline());
		assertNull(GuideType.fromMessageName("guide-status"));
		assertNull(GuideType.fromMessageName("get-all"));
	}

	@Test
	public void guideStatusEchoesTheRequest()
	{
		assertEquals("abc", HouseMessages.guideStatus("WEISS", "shown", "abc").getData().get("requestId"));
		assertFalse(HouseMessages.guideStatus(null, "unknown-target", null).getData().containsKey("target"));
	}
}
