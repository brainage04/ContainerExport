# ContainerExport

ContainerExport is a **client-only Minecraft 26.2** mod that saves the item data and text already visible in container screens as JSON. It is useful for comparing server shop, kit, perk, and recipe menus with a local implementation, without taking screenshots.

## Features

### Files and feedback

Files are saved under the active instance's game directory:

```text
container-exports/
  20261004-143205-UHC-Shop.json
  20261004-143205-UHC-Shop-1.json
  20261004-143206-hovered-session.jsonl
```

Container exports use `<yyyyMMdd-HHmmss>-<sanitized title>.json`. Titles are restricted to ASCII letters, digits, dots, underscores, and hyphens, capped at 80 characters, with an `untitled` fallback. A numerical suffix prevents overwriting exports taken within the same second. Files use UTF-8; their contents retain Unicode text.

A hovered session starts on the first F9 export after connecting and appends one complete JSON object per line. The file is **JSON Lines**, not a single JSON array, so each line can be parsed on its own. Disconnecting ends the session.

Successful exports report `Exported <n> slots to <file>` in local chat. Clicking that message opens the export folder. Failures produce a red local chat message and a diagnostic in the client log. Nothing is uploaded or published.

## Getting started

Fabric is supported with Fabric Loader 0.19.3+ and Fabric API for 26.2. The template's NeoForge adapter is also included, targeting NeoForge 26.2.0.88+. Install exactly one loader JAR. Java 25 is required. No server installation, Cloth Config, or Mod Menu dependency is needed.

## Commands

- `F8` - export every slot in the open container or player inventory screen.
- `F9` - append the single hovered item to the current session's JSON Lines file.
- `F10` - toggle automatic exports (off by default).

All three bindings are rebindable, including to mouse buttons, in **Options → Controls → Key Binds → Container Export**. F10 works in a container or while in-world with no screen open. Bindings do not intercept the Controls screen or other non-container screens.

Chest/custom server menus, crafting, merchants, furnaces, and the player inventory are handled through Minecraft's container-screen API. F9 reports an error if the cursor is not over a nonempty slot.

Automatic mode waits for **10 client ticks without slot/title changes** (about half a second at 20 TPS). It exports each new screen once after that quiet interval. A server replacing the container contents or title in-place is treated as a new page; player-inventory changes alone do not produce another export. Closing/reopening a screen allows another export. Automatic mode and the hovered-item session reset on disconnect, and automatic mode is never saved as enabled across launches.

The quiet interval is a heuristic: a server can send another update later. Continuously animated menus might never settle. F8 exports at once, without waiting for the quiet interval.

## Configuration

No configuration file; keybinds are changed in Minecraft's Controls screen.

## Compatibility

This records **received slot data and textual tooltips**, not screenshots, rendered pixels, item models, graphical tooltip payloads, or non-slot widgets (for example, an unselected merchant offer list). Text appearance still depends on client language, resource packs, and other tooltip mods. Only codec-serializable data components are representable in JSON. Codec failures are reported rather than replaced with fabricated values. Server-side information that was never sent to the client cannot be exported.

The mod sends **no network packets**, does not click menu entries, and does not automate menu navigation. It only reads client state and writes local files. Exports can contain server addresses, item custom data, and text embedded by the server; inspect files before sharing them.

## Documentation

- [docs/FORMAT.md](docs/FORMAT.md) - JSON fields and an example export.
- [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md) - build and headless test commands.
