# POH API

Lets any RuneLite plugin read what is built in the player's own house, using `PluginMessage`.
You do not need a dependency on this plugin.

- **Namespace:** `poh-api`
- **Payload version:** `1`, sent as `version` in every message
- Payloads only contain `String`, `Boolean`, `Integer`, `List` and `Map`, and cannot be modified.

## Requests

| Send | Reply | Reply data |
|---|---|---|
| `get-house-location` | `house-location` | `available`, `houseLocation` |
| `get-teleports` | `teleports` | `available`, `teleports` |
| `get-utilities` | `utilities` | `available`, `utilities` |
| `get-skilling` | `skilling` | `available`, `skilling` |
| `get-storage` | `storage` | `available`, `storage` |
| `get-all` | `all-data` | `available`, and every data field that is known |

- `available` is `false` when nothing has been detected for this account yet. The data field is then missing.
- With `get-all`, check each field separately: the house location is often known before the first house visit.
- Replies go to every plugin. Add a `requestId` to your request to recognise your own reply: it is echoed back.
- If POH API is not installed or is turned off, there is no reply.

## Updates

`poh-data-updated` is sent whenever saved data changes. It contains:

- `changedCategories`: a list with one or more of `house-location`, `teleports`, `utilities`, `skilling` and `storage`
- `houseLocation`, `teleports`, `utilities`, `skilling` and `storage`: everything currently known, not only what changed

Data is kept per account, so send a new request after the player switches account.

## Data

`houseLocation` is one of:
`RIMMINGTON`, `TAVERLEY`, `POLLNIVNEACH`, `RELLEKKA`, `BRIMHAVEN`, `YANILLE`, `HOSIDIUS`, `PRIFDDINAS`, `ALDARIN`.

`teleports` is a map:

| Key | Type | Value |
|---|---|---|
| `portals` | `List<String>` | Portal chamber destinations, listed below. Does not include the nexus |
| `portalNexus` | `String` | `NONE`, `MARBLE_PORTAL_NEXUS`, `GILDED_PORTAL_NEXUS` or `CRYSTALLINE_PORTAL_NEXUS` |
| `portalNexusDestinations` | `List<String>` | Destinations stored in the Portal Nexus, listed below. Empty if there is no nexus |
| `jewelleryBox` | `String` | `NONE`, `BASIC_JEWELLERY_BOX`, `FANCY_JEWELLERY_BOX` or `ORNATE_JEWELLERY_BOX` |
| `mountedItems` | `List<String>` | Any of `AMULET_OF_GLORY`, `DIGSITE_PENDANT`, `XERICS_TALISMAN`, `MYTHICAL_CAPE` |
| `spiritTree` | `Boolean` | Also true for the combined spirit tree and fairy ring |
| `fairyRing` | `Boolean` | Also true for the combined spirit tree and fairy ring |
| `obelisk` | `Boolean` | Wilderness obelisk |

Destinations of portals and the Portal Nexus:
`VARROCK`, `LUMBRIDGE`, `FALADOR`, `CAMELOT`, `ARDOUGNE`, `YANILLE`, `KHARYRLL`, `LUNAR_ISLE`, `SENNTISTEN`, `ANNAKARL`, `WATERBIRTH_ISLAND`, `FISHING_GUILD`, `MARIM`, `KOUREND`, `CIVITAS_ILLA_FORTIS`, `TROLL_STRONGHOLD`, `CATHERBY`, `GHORROCK`, `CARRALLANGER`, `WEISS`, `ARCEUUS_LIBRARY`, `DRAYNOR_MANOR`, `BATTLEFRONT`, `MIND_ALTAR`, `SALVE_GRAVEYARD`, `FENKENSTRAINS_CASTLE`, `WEST_ARDOUGNE`, `HARMONY_ISLAND`, `CEMETERY`, `BARROWS`, `APE_ATOLL_DUNGEON`, `TROLLHEIM`, `PADDEWWA`, `LASSAR`, `DAREEYAK`, `OURANIA`, `BARBARIAN_OUTPOST`, `PORT_KHAZARD`, `ICE_PLATEAU`, `RESPAWN`, `BOAT`.

Some destinations have a second destination, chosen in game. They are always reported by the main name:
`VARROCK` (also Grand Exchange), `CAMELOT` (also Seers' Village) and `YANILLE` (also Watchtower).

In the tables below, a `String` is `NONE` if nothing is built, and otherwise the best one built.
A `List` contains everything built, and may be empty.

`utilities` is a map:

| Key | Type | Values |
|---|---|---|
| `pool` | `String` | `RESTORATION_POOL`, `REVITALISATION_POOL`, `REJUVENATION_POOL`, `FANCY_REJUVENATION_POOL`, `ORNATE_REJUVENATION_POOL` |
| `chapelAltar` | `String` | `OAK_ALTAR`, `TEAK_ALTAR`, `CLOTH_ALTAR`, `MAHOGANY_ALTAR`, `LIMESTONE_ALTAR`, `MARBLE_ALTAR`, `GILDED_ALTAR` |
| `altarBurners` | `String` | `WOODEN_TORCHES`, `STEEL_TORCHES`, `STEEL_CANDLESTICKS`, `GOLD_CANDLESTICKS`, `OAK_INCENSE_BURNERS`, `MAHOGANY_INCENSE_BURNERS`, `MARBLE_INCENSE_BURNERS` |
| `spellbookAltar` | `String` | `ANCIENT_ALTAR`, `LUNAR_ALTAR`, `DARK_ALTAR`, `OCCULT_ALTAR` |

`altarBurners` says what is built, not whether it is lit.

`skilling` is a map:

| Key | Type | Values |
|---|---|---|
| `repairStation` | `String` | `REPAIR_BENCH`, `WHETSTONE`, `ARMOUR_STAND` |
| `craftingTable` | `String` | `CRAFTING_TABLE_1`, `CRAFTING_TABLE_2`, `CRAFTING_TABLE_3`, `CRAFTING_TABLE_4` |
| `workbench` | `String` | `WOODEN_WORKBENCH`, `OAK_WORKBENCH`, `STEEL_FRAMED_WORKBENCH`, `BENCH_WITH_VICE`, `BENCH_WITH_LATHE` |
| `toolStores` | `List<String>` | `TOOL_STORE_1`, `TOOL_STORE_2`, `TOOL_STORE_3`, `TOOL_STORE_4`, `TOOL_STORE_5` |
| `lecterns` | `List<String>` | `OAK_LECTERN`, `EAGLE_LECTERN`, `DEMON_LECTERN`, `TEAK_EAGLE_LECTERN`, `TEAK_DEMON_LECTERN`, `MAHOGANY_EAGLE_LECTERN`, `MAHOGANY_DEMON_LECTERN`, `MARBLE_LECTERN` |
| `telescope` | `String` | `OAK_TELESCOPE`, `TEAK_TELESCOPE`, `MAHOGANY_TELESCOPE` |
| `larder` | `String` | `WOODEN_LARDER`, `OAK_LARDER`, `TEAK_LARDER` |
| `stove` | `String` | `FIREPIT`, `FIREPIT_WITH_HOOK`, `FIREPIT_WITH_POT`, `SMALL_OVEN`, `LARGE_OVEN`, `STEEL_RANGE`, `FANCY_RANGE` |
| `shelves` | `String` | `WOODEN_SHELVES_1`, `WOODEN_SHELVES_2`, `WOODEN_SHELVES_3`, `OAK_SHELVES_1`, `OAK_SHELVES_2`, `TEAK_SHELVES_1`, `TEAK_SHELVES_2` |
| `sink` | `String` | `PUMP_AND_DRAIN`, `PUMP_AND_TUB`, `SINK`, `GOLD_SINK` |

`craftingTable` is the clockmaker's bench in the workshop.

`storage` is a map:

| Key | Type | Values |
|---|---|---|
| `capeRack` | `String` | `OAK_CAPE_RACK`, `TEAK_CAPE_RACK`, `MAHOGANY_CAPE_RACK`, `GILDED_CAPE_RACK`, `MARBLE_CAPE_RACK`, `MAGICAL_CAPE_RACK` |
| `magicWardrobe` | `String` | `OAK_MAGIC_WARDROBE`, `CARVED_OAK_MAGIC_WARDROBE`, `TEAK_MAGIC_WARDROBE`, `CARVED_TEAK_MAGIC_WARDROBE`, `MAHOGANY_MAGIC_WARDROBE`, `GILDED_MAGIC_WARDROBE`, `MARBLE_MAGIC_WARDROBE` |
| `toyBox` | `String` | `OAK_TOY_BOX`, `TEAK_TOY_BOX`, `MAHOGANY_TOY_BOX` |
| `treasureChest` | `String` | `OAK_TREASURE_CHEST`, `TEAK_TREASURE_CHEST`, `MAHOGANY_TREASURE_CHEST` |
| `fancyDressBox` | `String` | `OAK_FANCY_DRESS_BOX`, `TEAK_FANCY_DRESS_BOX`, `MAHOGANY_FANCY_DRESS_BOX` |
| `armourCase` | `String` | `OAK_ARMOUR_CASE`, `TEAK_ARMOUR_CASE`, `MAHOGANY_ARMOUR_CASE` |
| `petHouse` | `String` | `OAK_PET_HOUSE`, `TEAK_PET_HOUSE`, `MAHOGANY_PET_HOUSE`, `CONSECRATED_PET_HOUSE`, `DESECRATED_PET_HOUSE`, `NATURE_PET_HOUSE` |

New keys and names may be added without a version change. Ignore names you do not know, and expect a new key
to be missing until the player next visits their house.

**Not detected yet:** combat dummies and mounted skill capes.
A missing destination does not mean the player cannot reach that destination from their house.

## Example

```java
import java.util.List;
import java.util.Map;
import javax.inject.Inject;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.PluginMessage;

// In your plugin class:

@Inject
private EventBus eventBus;

private void requestTeleports()
{
	eventBus.post(new PluginMessage("poh-api", "get-teleports", Map.of("requestId", "my-plugin")));
}

@Subscribe
public void onPluginMessage(PluginMessage message)
{
	if (!"poh-api".equals(message.getNamespace()))
	{
		return;
	}

	Map<String, Object> data = message.getData();
	boolean myReply = "teleports".equals(message.getName()) && "my-plugin".equals(data.get("requestId"));
	boolean update = "poh-data-updated".equals(message.getName());
	if ((myReply || update) && data.get("teleports") instanceof Map)
	{
		Map<?, ?> teleports = (Map<?, ?>) data.get("teleports");
		List<?> portals = (List<?>) teleports.get("portals");
		boolean hasFairyRing = Boolean.TRUE.equals(teleports.get("fairyRing"));
		// Use the data here
	}
}
```

Call `requestTeleports()` once the player has logged in. After that, updates arrive on their own.
