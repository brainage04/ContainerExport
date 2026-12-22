# ContainerExport icon

The icon is Minecraft's paper (`item/paper.png`) coming out of an open chest (`entity/chest/normal.png`), rendered in 3D. Mojang owns both textures, and this repo holds only the finished icon.

## Files

| File | Size | Bytes | sha256 |
|---|---|---|---|
| `icon.png` | 1024x1024 | 71099 | `c30478dc614d57d567b17c72a3155c829a419f4e7aa41ba52d4b3b88878fd656` |
| `icon-128.png` (in-jar) | 128x128 | 12994 | `61ea54b49ea73f17726fe932d637196599f17debb7df0019a76b66c299703167` |

`common/src/main/resources/assets/containerexport/icon.png` is byte identical to `icon-128.png` and goes into both the Fabric and the NeoForge jar.

## How to regenerate

The script needs NumPy and Pillow. It reads both textures from a Minecraft 26.3 client JAR and writes all three files:

```sh
python3 docs/icon/provenance/render.py <path to the 26.3 client JAR>
```

## Where it is declared

- `fabric/src/main/resources/fabric.mod.json`: `"icon": "assets/containerexport/icon.png"`
- `neoforge/src/main/resources/META-INF/neoforge.mods.toml`: `iconFile` and `logoFile`, both `assets/containerexport/icon.png`

The GameTest mod (`fabric/src/gametest/resources/fabric.mod.json`) is a separate test-only mod and gets no icon.
