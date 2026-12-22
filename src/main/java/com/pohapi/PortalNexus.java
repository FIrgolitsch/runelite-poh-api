package com.pohapi;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.IntUnaryOperator;
import java.util.stream.Collectors;
import net.runelite.api.gameval.VarbitID;

/**
 * Reads the destinations stored in the player's portal nexus. The game sends them at login, and when they change.
 */
final class PortalNexus
{
	private static final int[] SLOTS = {
		VarbitID.POH_NEXUS_TELE_1, VarbitID.POH_NEXUS_TELE_2, VarbitID.POH_NEXUS_TELE_3, VarbitID.POH_NEXUS_TELE_4,
		VarbitID.POH_NEXUS_TELE_5, VarbitID.POH_NEXUS_TELE_6, VarbitID.POH_NEXUS_TELE_7, VarbitID.POH_NEXUS_TELE_8,
		VarbitID.POH_NEXUS_TELE_9, VarbitID.POH_NEXUS_TELE_10, VarbitID.POH_NEXUS_TELE_11, VarbitID.POH_NEXUS_TELE_12,
		VarbitID.POH_NEXUS_TELE_13, VarbitID.POH_NEXUS_TELE_14, VarbitID.POH_NEXUS_TELE_15, VarbitID.POH_NEXUS_TELE_16,
		VarbitID.POH_NEXUS_TELE_17, VarbitID.POH_NEXUS_TELE_18, VarbitID.POH_NEXUS_TELE_19, VarbitID.POH_NEXUS_TELE_20,
		VarbitID.POH_NEXUS_TELE_21, VarbitID.POH_NEXUS_TELE_22, VarbitID.POH_NEXUS_TELE_23, VarbitID.POH_NEXUS_TELE_24,
		VarbitID.POH_NEXUS_TELE_25, VarbitID.POH_NEXUS_TELE_26, VarbitID.POH_NEXUS_TELE_27, VarbitID.POH_NEXUS_TELE_28,
		VarbitID.POH_NEXUS_TELE_29, VarbitID.POH_NEXUS_TELE_30, VarbitID.POH_NEXUS_TELE_31, VarbitID.POH_NEXUS_TELE_32,
		VarbitID.POH_NEXUS_TELE_33, VarbitID.POH_NEXUS_TELE_34, VarbitID.POH_NEXUS_TELE_35, VarbitID.POH_NEXUS_TELE_36,
		VarbitID.POH_NEXUS_TELE_37, VarbitID.POH_NEXUS_TELE_38, VarbitID.POH_NEXUS_TELE_39, VarbitID.POH_NEXUS_TELE_40,
		VarbitID.POH_NEXUS_TELE_41, VarbitID.POH_NEXUS_TELE_42, VarbitID.POH_NEXUS_TELE_43, VarbitID.POH_NEXUS_TELE_44,
		VarbitID.POH_NEXUS_TELE_45
	};

	private PortalNexus()
	{
	}

	static boolean isSlot(int varbitId)
	{
		return Arrays.stream(SLOTS).anyMatch(slot -> slot == varbitId);
	}

	static List<String> destinations(IntUnaryOperator varbits)
	{
		return Arrays.stream(SLOTS)
			.map(varbits)
			.mapToObj(HousePortal::fromNexusValue)
			.filter(Objects::nonNull)
			.sorted()
			.distinct()
			.map(Enum::name)
			.collect(Collectors.toList());
	}
}
