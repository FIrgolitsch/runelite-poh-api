package com.pohapi;

import java.util.HashMap;
import java.util.Map;
import lombok.Getter;
import net.runelite.api.gameval.ObjectID;

/**
 * The objects of a house that lead to the floor above or below. A straight staircase is used from one side only, the
 * others from any side.
 */
enum HouseConnector
{
	STAIRS(true, false, ObjectID.POH_STAIRS_3, ObjectID.POH_STAIRS_4, ObjectID.POH_STAIRS_5),
	STAIRS_TOP(false, true, ObjectID.POH_STAIRSTOP_3, ObjectID.POH_STAIRSTOP_4, ObjectID.POH_STAIRSTOP_5),
	SPIRAL_STAIRS(true, true, ObjectID.POH_SPIRALSTAIRS, ObjectID.POH_SPIRALSTAIRS_2),
	// The entrance in a garden that leads down to the dungeon
	DUNGEON_ENTRANCE(false, true, ObjectID.POH_CRUDE_GARDEN_CENTREPIECE5),
	LADDER(true, false,
		ObjectID.POH_DUNGEON_LADDER_OAK, ObjectID.POH_DUNGEON_LADDER_TEAK, ObjectID.POH_DUNGEON_LADDER_MAG),
	TRAPDOOR(false, true,
		ObjectID.POH_TRAPDOOR_OAK_7, ObjectID.POH_TRAPDOOR_TEAK_7, ObjectID.POH_TRAPDOOR_MAG_7,
		ObjectID.POH_TRAPDOOR_OAK_OPEN_7, ObjectID.POH_TRAPDOOR_TEAK_OPEN_7, ObjectID.POH_TRAPDOOR_MAG_OPEN_7);

	/** The sides of an object, each a quarter turn clockwise from the one before: south, west, north and east. */
	private static final int[][] SIDES = {{0, -1}, {-1, 0}, {0, 1}, {1, 0}};

	// Asked for every object that appears
	private static final Map<Integer, HouseConnector> BY_OBJECT_ID = new HashMap<>();

	static
	{
		for (HouseConnector connector : values())
		{
			for (int id : connector.objectIds)
			{
				BY_OBJECT_ID.put(id, connector);
			}
		}
	}

	/** Whether it leads to the floor above. */
	@Getter
	private final boolean up;
	/** Whether it leads to the floor below. */
	@Getter
	private final boolean down;
	private final int[] objectIds;

	HouseConnector(boolean up, boolean down, int... objectIds)
	{
		this.up = up;
		this.down = down;
		this.objectIds = objectIds;
	}

	/** Returns the connector with that object ID, or null if the object is none. */
	static HouseConnector fromObjectId(int objectId)
	{
		return BY_OBJECT_ID.get(objectId);
	}

	/**
	 * Returns whether it can be used from a tile that lies there. Unturned, the lower end of a straight staircase is
	 * used from the south and its upper end from the north.
	 *
	 * @param dx where the tile lies from the object: -1 to the west, 1 to the east, 0 neither
	 * @param dy -1 to the south, 1 to the north, 0 neither
	 * @param rotation quarter turns clockwise, 0 to 3
	 */
	boolean isUsedFrom(int dx, int dy, int rotation)
	{
		if (this != STAIRS && this != STAIRS_TOP)
		{
			return true;
		}
		int[] side = SIDES[(rotation + (this == STAIRS ? 0 : 2)) % SIDES.length];
		return dx == side[0] && dy == side[1];
	}
}
