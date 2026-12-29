package com.pohapi;

import com.google.gson.Gson;
import com.google.inject.AbstractModule;
import com.google.inject.Guice;
import com.google.inject.Injector;
import com.google.inject.Provides;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.runelite.api.Client;
import net.runelite.api.DecorativeObject;
import net.runelite.api.GameObject;
import net.runelite.api.GameState;
import net.runelite.api.GroundObject;
import net.runelite.api.NPC;
import net.runelite.api.TileObject;
import net.runelite.api.WallObject;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.DecorativeObjectDespawned;
import net.runelite.api.events.DecorativeObjectSpawned;
import net.runelite.api.events.GameObjectDespawned;
import net.runelite.api.events.GameObjectSpawned;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.GroundObjectDespawned;
import net.runelite.api.events.GroundObjectSpawned;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.events.NpcSpawned;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.events.WallObjectDespawned;
import net.runelite.api.events.WallObjectSpawned;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.config.ChatColorConfig;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.PluginMessage;
import net.runelite.client.ui.overlay.OverlayManager;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

/**
 * Runs the real plugin, turned on, and sends it the events of the game in the order in which the client does.
 */
final class HouseVisit
{
	/** Saves as JSON, as the real one does, so that what is loaded is never the object that was saved. */
	static class Store extends HouseStore
	{
		private final Gson gson = new Gson();
		int saves;
		int loads;
		String json;

		Store()
		{
			super(null, null);
		}

		@Override
		HouseData load()
		{
			loads++;
			return parse(gson, json);
		}

		@Override
		void save(HouseData house)
		{
			json = gson.toJson(house);
			saves++;
		}
	}

	final Store store = new Store();
	final List<PluginMessage> sent = new ArrayList<>();
	/** What was written in the chat. */
	final List<String> chat = new ArrayList<>();
	final EventBus eventBus = new EventBus(e ->
	{
		throw new AssertionError(e);
	});
	final Injector injector;
	private final PohApiPlugin plugin;
	/** The game sends another one each time that the player's own house loads. */
	private int key;
	/** Where the player is. */
	private FakeHouse house = new FakeHouse();

	/** Answers for the house the player is in now. */
	private final Client client = FakeHouse.fake(Client.class);

	HouseVisit()
	{
		when(client.isClientThread()).thenReturn(true);
		when(client.getGameState()).thenAnswer(call -> house.state);
		when(client.getTickCount()).thenAnswer(call -> house.tick);
		when(client.getTopLevelWorldView()).thenAnswer(call -> house.worldView);
		when(client.getLocalPlayer()).thenAnswer(call -> house.localPlayer);
		when(client.getVarbitValue(anyInt()))
			.thenAnswer(call -> house.varbits.getOrDefault(call.<Integer>getArgument(0), 0));
		when(client.getVarpValue(anyInt()))
			.thenAnswer(call -> house.varps.getOrDefault(call.<Integer>getArgument(0), 0));
		when(client.getObjectDefinition(anyInt())).thenAnswer(call -> FakeHouse.definition(call.getArgument(0)));
		when(client.addChatMessage(any(), any(), any(), any())).thenAnswer(call ->
		{
			chat.add(call.getArgument(2));
			return null;
		});
		injector = Guice.createInjector(new AbstractModule()
		{
			@Override
			protected void configure()
			{
				bind(Client.class).toProvider(() -> client);
				bind(EventBus.class).toInstance(eventBus);
				bind(HouseStore.class).toInstance(store);
				bind(PohApiConfig.class).toInstance(new PohApiConfig() {});
				bind(ChatColorConfig.class).toInstance(FakeHouse.fake(ChatColorConfig.class));
				bind(OverlayManager.class).toInstance(FakeHouse.fake(OverlayManager.class));
			}

			@Provides
			HouseGuideOverlay guideOverlay(HouseGuide guide, PohApiConfig config)
			{
				return new HouseGuideOverlay(client, guide, config, null, null);
			}
		});
		plugin = injector.getInstance(PohApiPlugin.class);
		eventBus.register(PluginMessage.class, sent::add, 0);
		plugin.startUp();
		eventBus.register(plugin);
	}

	/** The game only says that a house is the player's own by sending a new house key as it loads. */
	void enterOwn(FakeHouse next)
	{
		VarbitChanged event = new VarbitChanged();
		event.setVarbitId(VarbitID.POH_HOUSE_KEY);
		event.setValue(++key);
		eventBus.post(event);
		enter(next);
	}

	/**
	 * Loads a scene. The client first says that it is loading, only then has the new scene and its place in the world,
	 * spawns the objects, and says that it is logged in again. The NPCs appear after that. A scene other than the
	 * current one is in another place; loading the current one again leaves it where it is.
	 */
	void enter(FakeHouse next)
	{
		next.tick = house.tick;
		next.varbits.putAll(house.varbits);
		next.varps.putAll(house.varps);
		if (next != house)
		{
			next.base = new WorldPoint(house.base.getX() + 2 * FakeHouse.SIZE, house.base.getY(), 0);
		}
		state(GameState.LOADING);
		next.state = GameState.LOADING;
		house = next;
		next.objects.forEach(this::spawn);
		state(GameState.LOGGED_IN);
		next.npcs.forEach(this::spawn);
	}

	/** Goes somewhere that is not a house. */
	void leave()
	{
		FakeHouse town = new FakeHouse();
		town.instance = false;
		enter(town);
	}

	void spawn(TileObject object)
	{
		if (object instanceof GameObject)
		{
			GameObjectSpawned event = new GameObjectSpawned();
			event.setGameObject((GameObject) object);
			eventBus.post(event);
		}
		else if (object instanceof WallObject)
		{
			WallObjectSpawned event = new WallObjectSpawned();
			event.setWallObject((WallObject) object);
			eventBus.post(event);
		}
		else if (object instanceof GroundObject)
		{
			GroundObjectSpawned event = new GroundObjectSpawned();
			event.setGroundObject((GroundObject) object);
			eventBus.post(event);
		}
		else
		{
			DecorativeObjectSpawned event = new DecorativeObjectSpawned();
			event.setDecorativeObject((DecorativeObject) object);
			eventBus.post(event);
		}
	}

	void despawn(TileObject object)
	{
		if (object instanceof GameObject)
		{
			GameObjectDespawned event = new GameObjectDespawned();
			event.setGameObject((GameObject) object);
			eventBus.post(event);
		}
		else if (object instanceof WallObject)
		{
			WallObjectDespawned event = new WallObjectDespawned();
			event.setWallObject((WallObject) object);
			eventBus.post(event);
		}
		else if (object instanceof GroundObject)
		{
			GroundObjectDespawned event = new GroundObjectDespawned();
			event.setGroundObject((GroundObject) object);
			eventBus.post(event);
		}
		else
		{
			DecorativeObjectDespawned event = new DecorativeObjectDespawned();
			event.setDecorativeObject((DecorativeObject) object);
			eventBus.post(event);
		}
	}

	void spawn(NPC npc)
	{
		eventBus.post(new NpcSpawned(npc));
	}

	void despawn(NPC npc)
	{
		eventBus.post(new NpcDespawned(npc));
	}

	void tick(int ticks)
	{
		for (int i = 0; i < ticks; i++)
		{
			house.tick++;
			eventBus.post(new GameTick());
		}
	}

	/** Long enough for the plugin to take the house as complete. */
	void settle()
	{
		tick(HouseScanner.SETTLE_TICKS);
	}

	/** Posts the request, and returns the data of the last message with the name of the reply. */
	Map<String, Object> ask(String request, String reply)
	{
		eventBus.post(new PluginMessage("poh-api", request, Collections.emptyMap()));
		List<PluginMessage> replies = sent(reply);
		return replies.get(replies.size() - 1).getData();
	}

	List<PluginMessage> sent(String name)
	{
		return sent.stream().filter(message -> name.equals(message.getName())).collect(Collectors.toList());
	}

	private void state(GameState state)
	{
		house.state = state;
		GameStateChanged event = new GameStateChanged();
		event.setGameState(state);
		eventBus.post(event);
	}
}
