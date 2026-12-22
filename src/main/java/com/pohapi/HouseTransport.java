package com.pohapi;

import lombok.Getter;
import net.runelite.api.gameval.ObjectID;

/**
 * Teleports that are reported as built or not. The constant names and keys are part of the public API.
 */
@Getter
enum HouseTransport
{
	// The combined spirit tree and fairy ring counts as both. The extra IDs are event decorations
	SPIRIT_TREE("spiritTree", ObjectID.POH_SPIRIT_TREE, ObjectID.XMAS20_POH_SPIRIT_TREE, ObjectID.LEAGUE_5_POH_SPIRIT_TREE,
		ObjectID.POH_SPIRIT_RING, ObjectID.XMAS20_POH_SPIRIT_RING, ObjectID.LEAGUE_5_POH_SPIRIT_RING),
	FAIRY_RING("fairyRing", ObjectID.POH_FAIRY_RING,
		ObjectID.POH_SPIRIT_RING, ObjectID.XMAS20_POH_SPIRIT_RING, ObjectID.LEAGUE_5_POH_SPIRIT_RING),
	OBELISK("obelisk", ObjectID.POH_WILDERNESS_OBELISK);

	private final String key;
	private final int[] objectIds;

	HouseTransport(String key, int... objectIds)
	{
		this.key = key;
		this.objectIds = objectIds;
	}
}
