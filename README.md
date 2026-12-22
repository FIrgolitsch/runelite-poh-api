# POH API

Detects what is built in your player-owned house and shares it with other RuneLite plugins.
There is nothing to set up: install it and visit your own house once.

- Detects your house location, teleports, pool, altars, and skilling and storage furniture.
- Remembers the result for each account.
- Shows a chat reminder at login until you have visited your house. You can turn this off in the settings.
- Only saves your own house, never one you visit.
- Can outline, point at or show a path to something in your house when another plugin asks. You can turn this off in the settings.
- Sends nothing over the network.

Combat dummies and mounted skill capes are not detected yet.

**Plugin authors:** see [API.md](API.md).

## Development

Requires JDK 11.

```bash
JAVA_HOME=/usr/lib/jvm/java-11-openjdk ./gradlew run
```
