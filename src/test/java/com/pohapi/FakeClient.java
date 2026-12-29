package com.pohapi;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.CollisionData;
import net.runelite.api.EnumComposition;
import net.runelite.api.GameObject;
import net.runelite.api.GameState;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.StructComposition;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

/**
 * The parts of the game client that the plugin uses. Everything else answers null, 0, false or an empty collection.
 */
final class FakeClient
{
	private static final int SCENE_SIZE = 104;
	/** Where the player arrives in a scene, both ways. */
	static final int ARRIVAL = 50;

	/** In the game's table of nexus destinations. The other ones are named after their value. */
	private static final Map<Integer, String> NEXUS_NAMES = Map.of(1, "Varrock", 151, "Grand Exchange", 19, "Weiss",
		29, "Barrows");

	final Map<Integer, Integer> varbits = new HashMap<>();
	GameState state = GameState.LOGGED_IN;
	int tick = 100;
	WorldPoint player;

	private WorldPoint base;
	private boolean instance;
	/** Null while the nexus menu is closed. */
	private Widget[] nexusRows;

	/** Everything handed out. Mockito does not, so one made for a single answer could be gone while it gives it. */
	private final List<Object> fakes = new ArrayList<>();
	private final WorldView worldView = fake(WorldView.class);
	final Client client = fake(Client.class);

	FakeClient()
	{
		CollisionData openFloor = fake(CollisionData.class);
		when(openFloor.getFlags()).thenAnswer(call -> new int[SCENE_SIZE][SCENE_SIZE]);

		when(worldView.isTopLevel()).thenReturn(true);
		when(worldView.isInstance()).thenAnswer(call -> instance);
		when(worldView.getBaseX()).thenAnswer(call -> base.getX());
		when(worldView.getBaseY()).thenAnswer(call -> base.getY());
		when(worldView.getSizeX()).thenReturn(SCENE_SIZE);
		when(worldView.getSizeY()).thenReturn(SCENE_SIZE);
		when(worldView.getCollisionMaps()).thenReturn(new CollisionData[]{openFloor});
		when(worldView.getInstanceTemplateChunks()).thenReturn(new int[1][SCENE_SIZE / 8][SCENE_SIZE / 8]);

		Player localPlayer = fake(Player.class);
		when(localPlayer.getWorldLocation()).thenAnswer(call -> player);

		EnumComposition sameValue = fake(EnumComposition.class);
		when(sameValue.getIntValue(anyInt())).thenAnswer(call -> call.getArgument(0));

		when(client.isClientThread()).thenReturn(true);
		when(client.getGameState()).thenAnswer(call -> state);
		when(client.getTickCount()).thenAnswer(call -> tick);
		when(client.getTopLevelWorldView()).thenReturn(worldView);
		when(client.getLocalPlayer()).thenReturn(localPlayer);
		when(client.getVarbitValue(anyInt())).thenAnswer(call -> varbits.getOrDefault(call.<Integer>getArgument(0), 0));
		when(client.getWidget(anyInt())).thenAnswer(call -> widget(call.getArgument(0)));
		when(client.getEnum(anyInt())).thenReturn(sameValue);
		when(client.getStructComposition(anyInt())).thenAnswer(call -> nexusDestination(call.getArgument(0)));

		moveTo(3200, false);
	}

	/** The south-west corner of the next scene, and whether it is an instance, as houses are. The player moves along. */
	void moveTo(int baseX, boolean instance)
	{
		base = new WorldPoint(baseX, 3200, 0);
		this.instance = instance;
		player = base.dx(ARRIVAL).dy(ARRIVAL);
	}

	/** An object of one tile in the current scene. */
	GameObject object(int id, int sceneX, int sceneY)
	{
		LocalPoint middle = LocalPoint.fromScene(sceneX, sceneY, worldView);
		Point tile = new Point(sceneX, sceneY);
		GameObject object = fake(GameObject.class);
		when(object.getId()).thenReturn(id);
		when(object.getWorldView()).thenReturn(worldView);
		when(object.getWorldLocation()).thenReturn(base.dx(sceneX).dy(sceneY));
		when(object.getLocalLocation()).thenReturn(middle);
		when(object.getSceneMinLocation()).thenReturn(tile);
		when(object.getSceneMaxLocation()).thenReturn(tile);
		return object;
	}

	void openNexus(String... rows)
	{
		nexusRows = Arrays.stream(rows).map(this::row).toArray(Widget[]::new);
	}

	void closeNexus()
	{
		nexusRows = null;
	}

	private Widget row(String text)
	{
		Widget row = fake(Widget.class);
		when(row.getText()).thenReturn(text);
		return row;
	}

	private Widget widget(int componentId)
	{
		if (nexusRows == null || componentId != InterfaceID.TelenexusTeleport.TEXT1)
		{
			return null;
		}
		Widget list = fake(Widget.class);
		when(list.getDynamicChildren()).thenReturn(nexusRows);
		return list;
	}

	private StructComposition nexusDestination(int value)
	{
		StructComposition destination = fake(StructComposition.class);
		when(destination.getStringValue(anyInt())).thenReturn(NEXUS_NAMES.getOrDefault(value, "Destination " + value));
		return destination;
	}

	/** Compares by identity, as the client's own objects do. Does not keep its calls, which can be very many. */
	private <T> T fake(Class<T> type)
	{
		T fake = mock(type, withSettings().stubOnly());
		fakes.add(fake);
		return fake;
	}
}
