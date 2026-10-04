# ContainerExport

A **client-only Minecraft 26.2** mod that saves the item data and text already visible in container screens as JSON. It is useful for comparing server shop, kit, perk, and recipe menus with a local implementation, without taking screenshots.

Fabric is supported with Fabric Loader 0.19.3+ and Fabric API for 26.2. The template's NeoForge adapter is also included, targeting NeoForge 26.2.0.88+. Install exactly one loader JAR. Java 25 is required. No server installation, Cloth Config, or Mod Menu dependency is needed.

## Controls

| Default | Action |
| --- | --- |
| **F8** | Export every slot in the open container or player inventory screen. |
| **F9** | Append the single hovered item to the current session's JSON Lines file. |
| **F10** | Toggle automatic exports (off by default). |

All three bindings are rebindable, including to mouse buttons, in **Options → Controls → Key Binds → Container Export**. F10 works in a container or while in-world with no screen open. Bindings do not intercept the Controls screen or other non-container screens.

Chest/custom server menus, crafting, merchants, furnaces, and the player inventory are handled through Minecraft's container-screen API. F9 reports an error if the cursor is not over a nonempty slot.

Automatic mode waits for **10 client ticks without slot/title changes** (about half a second at 20 TPS). It exports each new screen once after that quiet interval. A server replacing the container contents or title in-place is treated as a new page; player-inventory changes alone do not produce another export. Closing/reopening a screen allows another export. Automatic mode and the hovered-item session reset on disconnect, and automatic mode is never saved as enabled across launches.

The quiet interval is a heuristic: a server can send another update later. Continuously animated menus might never settle. F8 is the immediate manual override.

## Files and feedback

Files are saved under the active instance's game directory:

```text
container-exports/
  20261004-143205-UHC-Shop.json
  20261004-143205-UHC-Shop-1.json
  20261004-143206-hovered-session.jsonl
```

Container exports use `<yyyyMMdd-HHmmss>-<sanitized title>.json`. Titles are restricted to ASCII letters, digits, dots, underscores, and hyphens, capped at 80 characters, with an `untitled` fallback. A numerical suffix prevents overwriting exports taken within the same second. Files use UTF-8; their contents retain Unicode text.

A hovered session starts on the first F9 export after connecting and appends one complete JSON object per line. This is **JSON Lines**, not one JSON array; each line can be parsed separately. Disconnecting ends the session.

Successful exports report `Exported <n> slots to <file>` in local chat. Clicking that message opens the export folder. Failures produce a red local chat message and a diagnostic in the client log. Nothing is uploaded or published.

## Recorded format

Each record has `schemaVersion: 1` and:

- `kind`: `container` or `hovered_item`.
- `serverAddress`: the connected address, or `singleplayer` for an integrated world.
- `timestamp`: ISO-8601 date/time with UTC offset. Filename dates use local time.
- `title`: `{ "plain": "…", "json": <Minecraft text component> }`. JSON is an actual component value, not a string containing JSON; styles, colours, translation keys, siblings, and text events are retained by Minecraft's codec.
- `menuType`: the registered menu identifier, or `null` when a locally constructed menu has no registered type (for example, player/creative inventory or mount menus). `menuClass` identifies those implementations.
- `size`: total number of menu slots, including player slots. `containerSize` and `playerInventorySize` split the count. `rows` is the chest grid's row count, or `null` for a nongeneric layout.
- `slots`: every menu slot, in order, including empty slots. Hovered records instead have one `slot` object.

Each slot records:

| Field | Meaning |
| --- | --- |
| `index` | Index in the menu's slot list (not an item ID). |
| `inventoryIndex` | Slot index in its backing inventory. |
| `inventory` | `player` when backed by the local player's inventory; otherwise `container` (including crafting inputs/results). |
| `x`, `y`, `active` | Slot layout coordinates and active state. |
| `empty`, `itemId`, `count` | Explicit emptiness, namespaced item ID (`null` when empty), and stack count. |
| `stack` | Minecraft 26.2 `ItemStack.OPTIONAL_CODEC` JSON; nonempty stacks use the normal ItemStack encoding. |
| `componentPatch` | `DataComponentPatch.CODEC` JSON, including removed components (`!minecraft:…` keys). |
| `components` | `DataComponentMap.CODEC` JSON of all effective serializable components, including item defaults. |
| `displayName` | Styled hover name, as plain text and component JSON; `null` when empty. |
| `tooltips.normal`, `tooltips.advanced` | Ordered text lines from the open screen's actual tooltip method, with advanced tooltips disabled/enabled respectively. Each line contains plain text and component JSON. Both are empty arrays for empty slots. |

All Minecraft codecs use the **connected client's registry access**, preserving registry-backed data such as enchantments. Tooltip capture temporarily selects the requested advanced flag, then restores the original option without saving or changing the server state. Screen-specific tooltip handling is retained.

For example, this is an **excerpt** from a chest export (other slots, defaults, and tooltip lines omitted for readability):

```json
{
  "schemaVersion": 1,
  "kind": "container",
  "timestamp": "2026-10-04T14:32:05+10:00",
  "serverAddress": "mc.example.net",
  "title": {
    "plain": "UHC Shop",
    "json": { "text": "UHC Shop", "color": "gold" }
  },
  "menuType": "minecraft:generic_9x3",
  "menuClass": "net.minecraft.world.inventory.ChestMenu",
  "size": 63,
  "containerSize": 27,
  "playerInventorySize": 36,
  "rows": 3,
  "slots": [
    {
      "index": 0,
      "inventoryIndex": 0,
      "inventory": "container",
      "x": 8,
      "y": 18,
      "active": true,
      "empty": false,
      "itemId": "minecraft:diamond",
      "count": 5,
      "stack": { "id": "minecraft:diamond", "count": 5 },
      "componentPatch": {},
      "components": { "minecraft:max_stack_size": 64 },
      "displayName": { "plain": "Diamond", "json": { "text": "Diamond" } },
      "tooltips": {
        "normal": [{ "plain": "Diamond", "json": { "text": "Diamond" } }],
        "advanced": [
          { "plain": "Diamond", "json": { "text": "Diamond" } },
          { "plain": "minecraft:diamond", "json": { "text": "minecraft:diamond", "color": "dark_gray" } }
        ]
      }
    }
  ]
}
```

This records **received slot data and textual tooltips**, not screenshots, rendered pixels, item models, graphical tooltip payloads, or non-slot widgets (for example, an unselected merchant offer list). Text appearance still depends on client language, resource packs, and other tooltip mods. Only codec-serializable data components are representable in JSON. Codec failures are reported rather than replaced with fabricated values. Server-side information that was never sent to the client cannot be exported.

The mod sends **no network packets**, does not click menu entries, and does not automate menu navigation. It only reads client state and writes local files. Exports can contain server addresses, item custom data, and text embedded by the server; inspect files before sharing them.

## Development and tests

Initialized from ModernMinecraftModTemplate with `./init.sh --side=client ContainerExport`, using the `io.github.brainage04.multiloader-mod-conventions` plugin from FabricModdingConventions **2.4.20**. `mod_side=client` disables server GameTests; NeoForge has no client GameTest harness in this template.

```shell
./gradlew --no-daemon build
ALSOFT_DRIVERS=null LIBGL_ALWAYS_SOFTWARE=1 ./gradlew --no-daemon runAllGameTests
# The aggregate client-only task runs this Fabric production task:
ALSOFT_DRIVERS=null LIBGL_ALWAYS_SOFTWARE=1 ./gradlew --no-daemon :fabric:runProductionClientGameTest
```

The convention's production client runner uses Xvfb. Headless runs need Xvfb and Mesa/OpenGL/windowing libraries, as documented by ModernMinecraftModTemplate. Recording is optional (`:fabric:recordClientGameTest`) and additionally requires ffmpeg and PipeWire tools.

The client GameTest connects to an in-process dedicated server, opens a real chest containing known named/lore/custom-data and enchanted/damaged ItemStacks, presses F8/F9/F10, reads the actual files, checks full-stack codec round trips and both rendered tooltip variants, verifies automatic settling/deduplication, exports the player inventory, and exercises a rebound key. Unit tests cover metadata, safe filenames, collision-safe exports, JSONL appends, and filesystem failures.

Build artifacts are collected under `build/libs/`: `containerexport-1.0.0.jar` (Fabric) and `containerexport-neoforge-1.0.0.jar` (NeoForge). Publishing integration is disabled, there is no release workflow, and the repository has no remote configured.
