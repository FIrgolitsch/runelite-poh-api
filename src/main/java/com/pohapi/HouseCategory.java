package com.pohapi;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Groups of furniture that can be requested separately. The keys are part of the public API and the saved data.
 */
@Getter
@RequiredArgsConstructor
enum HouseCategory
{
	TELEPORTS("teleports"),
	UTILITIES("utilities"),
	SKILLING("skilling"),
	STORAGE("storage");

	private final String key;
}
