package com.pohapi;

/**
 * The keys that the game gives to the rows of a teleport menu.
 */
final class MenuKeys
{
	private static final String KEYS = "123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";

	private MenuKeys()
	{
	}

	/** Returns null for rows without a key. The first row is 1. */
	static String forRow(int row)
	{
		return row <= KEYS.length() ? KEYS.substring(row - 1, row) : null;
	}
}
