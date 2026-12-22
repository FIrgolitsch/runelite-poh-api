package com.pohapi;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Spirit tree teleports. The constant names are part of the public API: do not rename them.
 */
@Getter
@RequiredArgsConstructor
enum SpiritTreeDestination
{
	TREE_GNOME_VILLAGE("1", "Tree Gnome Village"),
	GNOME_STRONGHOLD("2", "Gnome Stronghold"),
	BATTLEFIELD_OF_KHAZARD("3", "Battlefield of Khazard"),
	GRAND_EXCHANGE("4", "Grand Exchange"),
	FELDIP_HILLS("5", "Feldip Hills"),
	PRIFDDINAS("6", "Prifddinas"),
	PORT_SARIM("7", "Port Sarim"),
	ETCETERIA("8", "Etceteria"),
	BRIMHAVEN("9", "Brimhaven"),
	HOSIDIUS("A", "Hosidius"),
	FARMING_GUILD("B", "Farming Guild"),
	// C is the player's own house
	POISON_WASTE("D", "Poison Waste"),
	LAGUNA_AURORAE("E", "Laguna Aurorae");

	/** Trees that the player cannot use are greyed out but keep their key, so this is the same for every player. */
	private final String key;

	/** As written in the game's menu. */
	private final String menuText;

	static SpiritTreeDestination fromName(String name)
	{
		for (SpiritTreeDestination destination : values())
		{
			if (destination.name().equals(name))
			{
				return destination;
			}
		}
		return null;
	}
}
