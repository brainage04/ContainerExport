# ContainerExport

ContainerExport is a client-only Fabric and NeoForge mod for Minecraft 26.4.1 that saves the item data and text already visible in container screens as JSON. It is useful for comparing server shop, kit, perk and recipe menus with a local implementation, without taking screenshots.

## Features

- **Container export**: saves every slot of the open container or player inventory screen, covering chest and custom server menus, crafting, merchants, furnaces and the player inventory, to `container-exports/<yyyyMMdd-HHmmss>-<title>.json` in the instance's game directory
- **Hovered session**: appends the single hovered item to a JSON Lines file, one complete JSON object per line, which starts on the first export after connecting and ends when you disconnect
- **Automatic exports**: saves a menu as soon as Minecraft receives its full contents, including empty slots. A new full page in the same menu saves immediately too. Opening your inventory needs no server update.
- **Safe file names**: titles keep only ASCII letters, digits, dots, underscores and hyphens, are capped at 80 characters and fall back to `untitled`, and a numerical suffix prevents overwriting exports taken within the same second
- **Chat feedback**: a successful export reports `[ContainerExport] Exported <n> slots to <file>` in local chat. Click the filename to open it with your system's default application. A failure produces a red local chat message and a diagnostic in the client log.
- **Local only**: the mod sends no network packets, clicks no menu entries and uploads nothing, and it only reads client state and writes local files

## Requirements

- Minecraft 26.4.1
- Java 25+
- [Fabric Loader](https://fabricmc.net/use/) 0.20.0+ with [Fabric API](https://modrinth.com/mod/fabric-api) ([download the latest release](https://modrinth.com/mod/fabric-api/versions)), or [NeoForge](https://neoforged.net/) 26.4.0.0-beta+

## Commands/Keybinds

- `F8` - exports every slot in the open container or player inventory screen at once
- `F9` - appends the single hovered item to the current session's JSON Lines file, and reports an error if the cursor is not over a nonempty slot
- `F10` - toggles automatic exports, which are off by default and work in a container or in-world with no screen open

## Config

- The mod has no config file, and all three keybinds are rebindable, including to mouse buttons, in Options > Controls > Key Binds > Container Export

## Compatibility

Exports hold received slot data and textual tooltips, not screenshots, rendered pixels, item models, graphical tooltip payloads or non-slot widgets such as an unselected merchant offer list. Text appearance still depends on client language and resource packs. Exports can contain server addresses, item custom data and text embedded by the server, so inspect a file before sharing it.

Automatic mode does not request slots. It waits for the server's first complete menu update. Later changes sent one slot at a time have no completion signal, so the mod waits for 10 quiet client ticks (normally half a second) before saving them. Use F8 to capture the current view if a custom menu never sends a complete update or keeps animating.

## Documentation

- [Building and GameTests](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/GRADLE_RUN_TASKS.md)
- [Releases](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/RELEASE.md)
- [Modrinth publishing](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/MODRINTH.md)
- [CurseForge publishing](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/CURSEFORGE.md)
- [Export format](docs/FORMAT.md) - JSON fields and an example export
- [Development](docs/DEVELOPMENT.md) - what the client-only side changes in the build
- [Icon](docs/icon/README.md) - artwork source and credits
