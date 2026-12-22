package com.pohapi;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Jewellery box teleports, in the order of the game's menu, which decides their key. The constant names are part of the
 * public API: do not rename them.
 */
@RequiredArgsConstructor
enum JewelleryDestination
{
	EMIRS_ARENA("Emir's Arena"),
	CASTLE_WARS("Castle Wars"),
	FEROX_ENCLAVE("Ferox Enclave"),
	FORTIS_COLOSSEUM("Fortis Colosseum"),
	BURTHORPE("Burthorpe"),
	BARBARIAN_OUTPOST("Barbarian Outpost"),
	CORPOREAL_BEAST("Corporeal Beast"),
	TEARS_OF_GUTHIX("Tears of Guthix"),
	WINTERTODT_CAMP("Wintertodt Camp"),
	WARRIORS_GUILD("Warriors' Guild"),
	CHAMPIONS_GUILD("Champions' Guild"),
	MONASTERY("Monastery"),
	RANGING_GUILD("Ranging Guild"),
	FISHING_GUILD("Fishing Guild"),
	MINING_GUILD("Mining Guild"),
	CRAFTING_GUILD("Crafting Guild"),
	COOKING_GUILD("Cooking Guild"),
	WOODCUTTING_GUILD("Woodcutting Guild"),
	FARMING_GUILD("Farming Guild"),
	MISCELLANIA("Miscellania"),
	GRAND_EXCHANGE("Grand Exchange"),
	FALADOR_PARK("Falador Park"),
	DONDAKANS_ROCK("Dondakan's Rock"),
	EDGEVILLE("Edgeville"),
	KARAMJA("Karamja"),
	DRAYNOR_VILLAGE("Draynor Village"),
	AL_KHARID("Al Kharid");

	/** As written in the game's menu. */
	@Getter
	private final String menuText;

	/** Locked destinations keep their key, so this is the same for every player. */
	String getKey()
	{
		return MenuKeys.forRow(ordinal() + 1);
	}

	HouseFurniture getSmallestBox()
	{
		return compareTo(WARRIORS_GUILD) < 0 ? HouseFurniture.BASIC_JEWELLERY_BOX
			: compareTo(MISCELLANIA) < 0 ? HouseFurniture.FANCY_JEWELLERY_BOX
			: HouseFurniture.ORNATE_JEWELLERY_BOX;
	}

	static JewelleryDestination fromName(String name)
	{
		for (JewelleryDestination destination : values())
		{
			if (destination.name().equals(name))
			{
				return destination;
			}
		}
		return null;
	}
}
