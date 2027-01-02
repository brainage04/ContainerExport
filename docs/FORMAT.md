# Recorded format

Each record has `schemaVersion: 1` and:

- `kind`: `container` or `hovered_item`.
- `serverAddress`: the connected address, or `singleplayer` for an integrated world.
- `timestamp`: ISO-8601 date/time with UTC offset. Filename dates use local time.
- `title`: `{ "plain": "…", "json": <Minecraft text component> }`. JSON is an actual component value, not a string containing JSON; styles, colours, translation keys, siblings, and text events are retained by Minecraft's codec.
- `menuType`: the registered menu identifier, or `null` when a locally constructed menu has no registered type (for example, player/creative inventory or mount menus). `menuClass` identifies those implementations.
- `size`: total number of menu slots, including player slots. `containerSize` and `playerInventorySize` split the count. `rows` is the chest grid's row count, or `null` for a nongeneric layout.
- `slots`: every menu slot, in order, including empty slots. Hovered records instead have one `slot` object.

Each slot records:

- `index`: Index in the menu's slot list (not an item ID).
- `inventoryIndex`: Slot index in its backing inventory.
- `inventory`: `player` when backed by the local player's inventory; otherwise `container` (including crafting inputs/results).
- `x`, `y`, `active`: Slot layout coordinates and active state.
- `empty`, `itemId`, `count`: Explicit emptiness, namespaced item ID (`null` when empty), and stack count.
- `stack`: Minecraft 26.4.1 `ItemStack.OPTIONAL_CODEC` JSON; nonempty stacks use the normal ItemStack encoding.
- `componentPatch`: `DataComponentPatch.CODEC` JSON, including removed components (`!minecraft:…` keys).
- `components`: `DataComponentMap.CODEC` JSON of all effective serializable components, including item defaults.
- `displayName`: Styled hover name, as plain text and component JSON; `null` when empty.
- `tooltips.normal`, `tooltips.advanced`: Ordered text lines from the open screen's actual tooltip method, with advanced tooltips disabled/enabled respectively. Each line contains plain text and component JSON. Both are empty arrays for empty slots.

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
