package com.pohapi;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import net.runelite.api.gameval.ObjectID;

/**
 * Teleports of mounted items. The constant names are part of the public API: do not rename them.
 */
@Getter
@RequiredArgsConstructor
enum MountedDestination
{
	// Right-click options, without a menu
	EDGEVILLE(HouseFurniture.AMULET_OF_GLORY, null, "Edgeville", -1),
	KARAMJA(HouseFurniture.AMULET_OF_GLORY, null, "Karamja", -1),
	DRAYNOR_VILLAGE(HouseFurniture.AMULET_OF_GLORY, null, "Draynor Village", -1),
	AL_KHARID(HouseFurniture.AMULET_OF_GLORY, null, "Al Kharid", -1),

	DIGSITE(HouseFurniture.DIGSITE_PENDANT, "1", "Digsite", ObjectID.POH_AMULET_DIG_DIGSITE),
	FOSSIL_ISLAND(HouseFurniture.DIGSITE_PENDANT, "2", "Fossil Island", ObjectID.POH_AMULET_DIG_FOSSIL),
	LITHKREN(HouseFurniture.DIGSITE_PENDANT, "3", "Lithkren", ObjectID.POH_AMULET_DIG_LITHKREN),

	XERICS_LOOKOUT(HouseFurniture.XERICS_TALISMAN, "1", "Xeric's Lookout", ObjectID.POH_AMULET_XERIC_LOOKOUT),
	XERICS_GLADE(HouseFurniture.XERICS_TALISMAN, "2", "Xeric's Glade", ObjectID.POH_AMULET_XERIC_GLADE),
	XERICS_INFERNO(HouseFurniture.XERICS_TALISMAN, "3", "Xeric's Inferno", ObjectID.POH_AMULET_XERIC_INFERNO),
	XERICS_HEART(HouseFurniture.XERICS_TALISMAN, "4", "Xeric's Heart", ObjectID.POH_AMULET_XERIC_HEART),
	XERICS_HONOUR(HouseFurniture.XERICS_TALISMAN, "5", "Xeric's Honour", ObjectID.POH_AMULET_XERIC_HONOUR);

	private final HouseFurniture item;

	/** Null if there is no menu. */
	private final String key;

	/** As written in the game's menu. */
	private final String menuText;

	/** The item becomes this object when the player sets this teleport as its left-click option. */
	private final int leftClickObjectId;

	static MountedDestination of(HouseFurniture item, String name)
	{
		for (MountedDestination destination : values())
		{
			if (destination.item == item && destination.name().equals(name))
			{
				return destination;
			}
		}
		return null;
	}

	static boolean isLeftClick(int objectId, String name)
	{
		MountedDestination destination = of(HouseFurniture.fromObjectId(objectId), name);
		return destination != null && destination.leftClickObjectId == objectId;
	}
}
