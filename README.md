# Voxelizer (NeoForge 1.21.1)

Chisels & Bits style sculpting at 1/16 scale. Steps 1-5 of the spec are done, plus the voxel bag from the first playtest.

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

## Carving and placing (step 3)

- **Chisel** (Tools tab, or craft: amethyst shard top-right, iron ingot centre, stick bottom-left; 512 uses). Left-click (or right-click) a voxel space to cut a cube of voxels; the cut voxels go to your inventory (none in creative). Sneak + right-click the air to switch the size between 1, 2, 4 and 8 voxels. Each cut costs one durability. It never breaks a whole block by accident.
- **Placing:** right-click with voxels to fill a cube in front of the face you're looking at, at your placement size (sneak + right-click the air with voxels to switch 1/2/4/8). Placing against a normal block creates a new voxel space in the air in front of it. Only empty voxels are filled, and never more than the stack holds.
- When the last voxel is cut, the space turns back into air.
- The outline shows the exact voxel cube a click will cut or fill.
- Claim mods (Open Parties and Claims, etc.) are respected: carving fires the block-break event, placing fires the block-place event.
- A voxel space still can't be mined whole in survival; only the chisel removes voxels. Creative players can break it.
- **Voxel Bag** (craft: leather U-shape with string top-middle). While it is anywhere in your inventory, every voxel you carve goes into it instead of loose items. Right-click a block with it to place the selected material, sneak + right-click the air to pick the next material, right-click the air to take out a stack of 64. Click voxel items onto it in the inventory to put them in.
- **Chisel controls**: left-click carves, right-click adds voxels of the material picked in your voxel bag (the bag pays for them; creative is free). Both use the chisel's shape and size. Hold **R** for the shape menu (outer ring: Cube, Line, Plane; inner ring: size 1/2/4/8; point and release, or click). Press **G** to open your bag and pick the voxel to add. Both keys only work with the chisel in hand and can be rebound under Controls > Voxelizer. Line runs right across the block (on a top or bottom face, the way you face); Plane is the whole layer along the clicked face; size is the thickness. The outline shows what each click does: dark for carving, light for adding.

## Sable and other contraption mods (step 4)

- Voxel spaces are ordinary chunk-mesh blocks, so Sable's vehicle renderer draws them with the rest of the ship, and the voxel outline uses the camera Sable hands to the highlight event, so it lands on the moving ship.
- Sable bakes physics colliders, mass and solidity per *block state*, without block entities. The block state therefore carries a coarse 2x2x2 summary of the voxels (`octants`), and code that can't see the block entity gets that shape instead of a full cube. Sable's mass and buoyancy volume are set per state too, through `data/voxelizer/physics_block_properties/voxel_space.json`, scaled by how many octants are filled. Sable's single-block ship renderer asks a model for its render layers with empty model data, so the voxel model then offers every layer and fills them from the real data it gets afterwards (glass voxels stay translucent on one-block ships). Voxel-exact physics on ships would need mixins into Sable internals; that's left until in-game testing shows it's needed.

## Function shells (step 5)

Sneak + right-click a voxel space with the Voxelizer to open its **Function Core**: one slot for a block that gives the space that block's function. Right-click the space (with anything but the mod's own tools) to use it.

- **Storage:** chest, trapped chest, barrel (27 slots of its own; hoppers, pipes, Create funnels and comparators work with it). Add modded storage blocks to `#voxelizer:functions/storage`.
- **Ender chest:** opens your ender chest inventory.
- **Stations:** crafting table (`#voxelizer:functions/crafting` for modded ones), stonecutter, smithing table, loom, grindstone, cartography table, anvil (a voxel anvil never gets damaged).
- The core block is a real item: take it out to get it back. Changing storage to a non-storage function, or removing the space, drops the stored items instead of deleting them.
- **Furnaces:** furnace, smoker, blast furnace. They keep cooking while you're away, take fuel and input from hoppers like the vanilla blocks (input on top, fuel on the sides, output below), and drop the experience as orbs at the space when each item is done. Swapping between furnace kinds keeps the contents.

## Tests

`gradlew runGameTestServer` runs the automated checks in `com.voxelizer.test.VoxelGameTests` (storage save/load, conversion rules, conservation when carving, placement) and exits.

## Save format (NBT, extensible)

Block entity tag: `voxels` = `{format: 1, palette: [block states, index 0 = air], data: byte[4096] or int[4096]}`, index = `y*256 + z*16 + x`. `functions` is reserved for the step 5 function layer and is preserved as-is.

## Choices that may need checking on first build

This was written without compiling, since the cloud can't reach the NeoForge or Mojang servers. Method names were checked against the NeoForge 1.21.1 source and the official MDK template; vanilla method names follow Mojang mappings and are from memory. If `gradlew build` reports an error, paste the output back and it will be fixed.

- `neo_version` is pinned to 21.1.264, the version your modpack runs. Parchment mappings 2024.11.17.
- Gradle 9.2.1 and ModDevGradle 2.0.150, both straight from the official MDK.
