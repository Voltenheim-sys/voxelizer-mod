# Voxelizer (NeoForge 1.21.1)

Chisels & Bits style sculpting at 1/16 scale. Done so far: step 1 (storage, items, the voxel_space block) and step 2 (rendering and collision). The chisel tool and Sable compat come next.

## Build on the laptop (Windows)

You need JDK 21 (for example Eclipse Temurin 21). Gradle itself is downloaded by the wrapper on first run.

```powershell
cd $HOME\Documents\Voxelizer\voxelizer-mod
.\gradlew.bat build
```

The first build downloads Minecraft and NeoForge, which takes a few minutes. The mod jar lands in `build\libs\voxelizer-0.1.0.jar`.

To test in a dev client without touching your modpack:

```powershell
.\gradlew.bat runClient
```

To try it in the modpack, copy the jar into the instance's `mods` folder. Make a backup of your world first.

## What step 1 does

- **Voxelizer** (Tools tab, or craft it: iron block, ender pearl, iron block / redstone, crafting table, redstone / gold ingot, redstone, gold ingot). Right-click a placed full-cube block to turn it into a voxel space with exactly 4,096 voxels of that block. It refuses blocks with block entities, non-full blocks, unbreakable blocks, waterlogged blocks and anything in the `voxelizer:not_convertible` block tag, and it respects claim mods (it fires the normal block-break event first).
- **Voxel** item: one item; the material is a block state in the `voxelizer:material` data component. Same material stacks, up to 64. Try `/give @s voxelizer:voxel[voxelizer:material={Name:"minecraft:oak_log",Properties:{axis:"y"}}] 64`.
- **voxel_space** block + block entity: 16x16x16 palette storage, saved with the chunk and synced to clients. Collision and the outline follow the voxels (merged boxes). Light comes from the brightest material inside.

## Rendering (step 2)

- Voxel spaces are drawn into the normal chunk mesh through a NeoForge dynamic baked model, so Sodium, Iris shaders and (later) Sable sub-levels handle them like any other block. Each material's own baked model supplies the texture, tint and render type (glass stays translucent, leaves stay cutout). Only exposed faces are drawn, and faces of the same material are merged into larger rectangles. The mesh is rebuilt only when the space changes.
- A space that is completely full of solid materials blocks light and sky like a normal block. Light comes from the brightest material inside.
- The voxel item shows a small cube of its material.
- The grey checker texture now only appears for a moment if a space renders before its data arrives.

## Known limits

- A voxel space can't be mined in survival (spec: removal only with the chisel). Creative players can break it. The chisel arrives in step 3.

## Save format (NBT, extensible)

Block entity tag: `voxels` = `{format: 1, palette: [block states, index 0 = air], data: byte[4096] or int[4096]}`, index = `y*256 + z*16 + x`. `functions` is reserved for the step 5 function layer and is preserved as-is.

## Choices that may need checking on first build

This was written without compiling, since the cloud can't reach the NeoForge or Mojang servers. Method names were checked against the NeoForge 1.21.1 source and the official MDK template; vanilla method names follow Mojang mappings and are from memory. If `gradlew build` reports an error, paste the output back and it will be fixed.

- `neo_version` is pinned to 21.1.264, the version your modpack runs. Parchment mappings 2024.11.17.
- Gradle 9.2.1 and ModDevGradle 2.0.150, both straight from the official MDK.
