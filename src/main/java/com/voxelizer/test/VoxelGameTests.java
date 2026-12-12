package com.voxelizer.test;

import com.voxelizer.VoxelizerMod;
import com.voxelizer.block.VoxelOps;
import com.voxelizer.block.VoxelRegion;
import com.voxelizer.block.VoxelSpaceBlock;
import com.voxelizer.block.VoxelSpaceBlockEntity;
import com.voxelizer.item.VoxelizerItem;
import com.voxelizer.storage.VoxelStorage;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Automated checks for the voxel core. Run on the laptop with {@code gradlew runGameTestServer}.
 * Each test uses the empty 3x3x3 structure at data/voxelizer/structure/empty.nbt.
 */
@GameTestHolder(VoxelizerMod.MODID)
@PrefixGameTestTemplate(false)
public final class VoxelGameTests {
    // @GameTestHolder already prefixes the "voxelizer:" namespace.
    private static final String EMPTY = "empty";
    private static final BlockPos MID = new BlockPos(1, 1, 1);

    private VoxelGameTests() {}

    @GameTest(template = EMPTY)
    public static void storageSaveLoadRoundTrip(GameTestHelper h) {
        BlockState stone = Blocks.STONE.defaultBlockState();
        BlockState log = Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
        VoxelStorage s = new VoxelStorage();
        s.fill(stone);
        s.set(0, 0, 0, Blocks.AIR.defaultBlockState());
        s.set(15, 15, 15, log);
        s.set(3, 7, 9, log);

        CompoundTag tag = s.save();
        VoxelStorage loaded = new VoxelStorage();
        loaded.load(tag, h.getLevel().registryAccess().lookupOrThrow(Registries.BLOCK));

        h.assertTrue(loaded.filledCount() == VoxelStorage.VOLUME - 1, "filled count " + loaded.filledCount());
        h.assertTrue(loaded.count(log) == 2, "log count " + loaded.count(log));
        h.assertTrue(loaded.count(stone) == VoxelStorage.VOLUME - 3, "stone count " + loaded.count(stone));
        h.assertTrue(loaded.get(15, 15, 15) == log, "log state (axis) kept");
        h.assertTrue(!loaded.isFilled(0, 0, 0), "removed voxel stays empty");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void storageCompactDropsUnusedMaterials(GameTestHelper h) {
        VoxelStorage s = new VoxelStorage();
        s.fill(Blocks.STONE.defaultBlockState());
        s.set(1, 1, 1, Blocks.DIRT.defaultBlockState());
        s.set(1, 1, 1, Blocks.STONE.defaultBlockState());
        s.compact();
        h.assertTrue(s.paletteSize() == 2, "palette should be air + stone, was " + s.paletteSize());
        h.assertTrue(s.isFull(), "still full");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void convertStoneGivesFullSpace(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        h.setBlock(MID, Blocks.STONE);
        BlockPos abs = h.absolutePos(MID);
        h.assertTrue(VoxelizerItem.whyNotConvertible(level, abs, level.getBlockState(abs)) == null, "stone convertible");
        h.assertTrue(VoxelOps.convert(level, abs, null), "convert ran");

        BlockState state = level.getBlockState(abs);
        h.assertTrue(state.getBlock() instanceof VoxelSpaceBlock, "became voxel space");
        h.assertTrue(state.getValue(VoxelSpaceBlock.OPAQUE), "full stone space is opaque");
        VoxelSpaceBlockEntity be = (VoxelSpaceBlockEntity) level.getBlockEntity(abs);
        h.assertTrue(be != null && be.storage().count(Blocks.STONE.defaultBlockState()) == VoxelStorage.VOLUME,
                "exactly 4096 stone voxels");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void refusesChestsSlabsAndBedrock(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos abs = h.absolutePos(MID);
        h.setBlock(MID, Blocks.CHEST);
        h.assertTrue("block_entity".equals(VoxelizerItem.whyNotConvertible(level, abs, level.getBlockState(abs))), "chest refused");
        h.setBlock(MID, Blocks.STONE_SLAB);
        h.assertTrue("not_full".equals(VoxelizerItem.whyNotConvertible(level, abs, level.getBlockState(abs))), "slab refused");
        h.setBlock(MID, Blocks.BEDROCK);
        h.assertTrue("unbreakable".equals(VoxelizerItem.whyNotConvertible(level, abs, level.getBlockState(abs))), "bedrock refused");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void carvingConservesVoxelsAndEmptySpaceBecomesAir(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        h.setBlock(MID, Blocks.GLOWSTONE);
        BlockPos abs = h.absolutePos(MID);
        VoxelOps.convert(level, abs, null);
        h.assertTrue(level.getBlockState(abs).getValue(VoxelSpaceBlock.LIGHT) == 15, "glowstone light kept");

        int total = 0;
        // Eight 8x8x8 cuts empty the whole space.
        for (int y = 0; y < 16; y += 8)
            for (int z = 0; z < 16; z += 8)
                for (int x = 0; x < 16; x += 8) {
                    Object2IntMap<BlockState> out = VoxelOps.carve(level, new VoxelRegion(abs, x, y, z, 8));
                    total += out.getInt(Blocks.GLOWSTONE.defaultBlockState());
                    if (total < VoxelStorage.VOLUME) {
                        h.assertTrue(level.getBlockState(abs).getBlock() instanceof VoxelSpaceBlock, "still a space mid-way");
                        h.assertTrue(!level.getBlockState(abs).getValue(VoxelSpaceBlock.OPAQUE), "carved space not opaque");
                    }
                }
        h.assertTrue(total == VoxelStorage.VOLUME, "carved exactly 4096, got " + total);
        h.assertTrue(level.getBlockState(abs).isAir(), "empty space turned into air");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void placingCreatesSpaceAndRespectsBudget(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos abs = h.absolutePos(MID);
        BlockState planks = Blocks.OAK_PLANKS.defaultBlockState();

        int placed = VoxelOps.place(level, new VoxelRegion(abs, 0, 0, 0, 4), planks, 10, null, Direction.UP);
        h.assertTrue(placed == 10, "budget of 10 respected, placed " + placed);
        h.assertTrue(level.getBlockState(abs).getBlock() instanceof VoxelSpaceBlock, "new space created in air");

        int more = VoxelOps.place(level, new VoxelRegion(abs, 0, 0, 0, 4), planks, 1000, null, Direction.UP);
        h.assertTrue(more == 64 - 10, "fills only the empty voxels of the 4x4x4 cube, placed " + more);

        VoxelSpaceBlockEntity be = (VoxelSpaceBlockEntity) level.getBlockEntity(abs);
        h.assertTrue(be != null && be.storage().count(planks) == 64, "64 plank voxels in total");
        h.assertTrue(!be.getShape().isEmpty() && be.getShape().bounds().maxX <= 4.0 / 16.0 + 1.0E-6, "shape follows voxels");

        h.setBlock(new BlockPos(1, 1, 0), Blocks.STONE);
        int blocked = VoxelOps.place(level, new VoxelRegion(h.absolutePos(new BlockPos(1, 1, 0)), 0, 0, 0, 1), planks, 1, null, Direction.UP);
        h.assertTrue(blocked == 0, "can't place into a normal block");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void blockEntitySurvivesSaveAndLoad(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        h.setBlock(MID, Blocks.STONE);
        BlockPos abs = h.absolutePos(MID);
        VoxelOps.convert(level, abs, null);
        VoxelOps.carve(level, new VoxelRegion(abs, 0, 0, 0, 8));
        VoxelSpaceBlockEntity be = (VoxelSpaceBlockEntity) level.getBlockEntity(abs);
        CompoundTag tag = be.saveWithFullMetadata(level.registryAccess());

        VoxelSpaceBlockEntity copy = new VoxelSpaceBlockEntity(abs, level.getBlockState(abs));
        copy.loadWithComponents(tag, level.registryAccess());
        h.assertTrue(copy.storage().filledCount() == VoxelStorage.VOLUME - 512, "filled after reload " + copy.storage().filledCount());
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void stateCarriesCoarseShapeForPhysicsMods(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        h.setBlock(MID, Blocks.STONE);
        BlockPos abs = h.absolutePos(MID);
        VoxelOps.convert(level, abs, null);
        h.assertTrue(level.getBlockState(abs).getValue(VoxelSpaceBlock.OCTANTS) == 0xFF, "full space has all octants");
        // Cut the top-north-east... octant at x 8-15, y 8-15, z 0-7: bit (1<<2)|(0<<1)|1 = 5.
        VoxelOps.carve(level, new VoxelRegion(abs, 8, 8, 0, 8));
        BlockState state = level.getBlockState(abs);
        h.assertTrue(state.getValue(VoxelSpaceBlock.OCTANTS) == (0xFF & ~(1 << 5)), "octant 5 cleared, got " + state.getValue(VoxelSpaceBlock.OCTANTS));
        // Without a block entity (what Sable's collider baker sees) the shape comes from the state.
        net.minecraft.world.phys.shapes.VoxelShape coarse = state.getShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        h.assertTrue(!coarse.isEmpty() && coarse.bounds().maxY == 1.0, "coarse shape present");
        h.assertTrue(!net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(coarse,
                net.minecraft.world.phys.shapes.Shapes.box(0.6, 0.6, 0.1, 0.9, 0.9, 0.4),
                net.minecraft.world.phys.shapes.BooleanOp.AND), "carved octant is open in the coarse shape");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void functionCoreSwitchesFunctionsAndKeepsItems(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        h.setBlock(MID, Blocks.OAK_PLANKS);
        BlockPos abs = h.absolutePos(MID);
        VoxelOps.convert(level, abs, null);
        VoxelSpaceBlockEntity be = (VoxelSpaceBlockEntity) level.getBlockEntity(abs);

        be.coreContainer().setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CHEST));
        h.assertTrue(be.function() == com.voxelizer.function.VoxelFunction.STORAGE, "chest core gives storage");
        h.assertTrue(be.itemHandler(null) != null, "storage exposes an item handler");
        be.storageContainer().setItem(3, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 5));

        // Chest -> barrel keeps the contents (both are storage).
        be.coreContainer().setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BARREL));
        h.assertTrue(be.storageContainer().getItem(3).getCount() == 5, "contents kept when swapping storage blocks");

        // Survives a save/load.
        CompoundTag tag = be.saveWithFullMetadata(level.registryAccess());
        VoxelSpaceBlockEntity copy = new VoxelSpaceBlockEntity(abs, level.getBlockState(abs));
        copy.loadWithComponents(tag, level.registryAccess());
        h.assertTrue(copy.function() == com.voxelizer.function.VoxelFunction.STORAGE, "function restored after load");
        h.assertTrue(copy.storageContainer().getItem(3).is(net.minecraft.world.item.Items.DIAMOND), "items restored after load");

        // Switching to a crafting table spills the stored items instead of deleting them.
        be.coreContainer().setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CRAFTING_TABLE));
        h.assertTrue(be.function() == com.voxelizer.function.VoxelFunction.CRAFTING, "crafting table core gives crafting");
        h.assertTrue(be.storageContainer().isEmpty(), "storage emptied");
        int dropped = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        new net.minecraft.world.phys.AABB(abs).inflate(2.0),
                        e -> e.getItem().is(net.minecraft.world.item.Items.DIAMOND))
                .stream().mapToInt(e -> e.getItem().getCount()).sum();
        h.assertTrue(dropped == 5, "5 diamonds dropped, found " + dropped);
        h.assertTrue(com.voxelizer.function.VoxelFunction.of(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIRT))
                == com.voxelizer.function.VoxelFunction.NONE, "dirt has no function");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void furnaceFunctionSmelts(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        h.setBlock(MID, Blocks.COBBLESTONE);
        BlockPos abs = h.absolutePos(MID);
        VoxelOps.convert(level, abs, null);
        VoxelSpaceBlockEntity be = (VoxelSpaceBlockEntity) level.getBlockEntity(abs);
        be.coreContainer().setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FURNACE));
        h.assertTrue(be.function() == com.voxelizer.function.VoxelFunction.FURNACE, "furnace core gives furnace");

        var inv = be.furnace().container();
        inv.setItem(com.voxelizer.function.FurnaceLogic.INPUT, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.RAW_IRON, 2));
        inv.setItem(com.voxelizer.function.FurnaceLogic.FUEL, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL, 1));
        // Hoppers may only put fuel in the fuel slot from the side.
        h.assertTrue(!inv.canPlaceItemThroughFace(com.voxelizer.function.FurnaceLogic.FUEL,
                new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIRT), Direction.NORTH), "dirt is not fuel");

        for (int t = 0; t < 201; t++) be.furnace().tick(level, abs, net.minecraft.world.item.crafting.RecipeType.SMELTING);
        net.minecraft.world.item.ItemStack out = inv.getItem(com.voxelizer.function.FurnaceLogic.RESULT);
        h.assertTrue(out.is(net.minecraft.world.item.Items.IRON_INGOT) && out.getCount() == 1, "one iron ingot after 200 ticks, got " + out);
        h.assertTrue(be.furnace().isLit(), "coal still burning");
        h.assertTrue(be.itemHandler(Direction.DOWN) != null, "furnace exposes sided item access");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void carvedVoxelsGoIntoTheBag(GameTestHelper h) {
        var bagStack = new net.minecraft.world.item.ItemStack(com.voxelizer.registry.ModItems.VOXEL_BAG.get());
        var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.getInventory().setItem(5, bagStack);

        var carved = new it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap<BlockState>();
        carved.put(Blocks.STONE.defaultBlockState(), 100);
        carved.put(Blocks.OAK_PLANKS.defaultBlockState(), 8);
        VoxelOps.giveVoxels(h.getLevel(), h.absolutePos(MID), player, carved);

        var contents = com.voxelizer.item.VoxelBagItem.contents(player.getInventory().getItem(5));
        h.assertTrue(contents.count(Blocks.STONE.defaultBlockState()) == 100, "bag holds 100 stone, got " + contents);
        h.assertTrue(contents.total() == 108, "bag holds all 108 voxels, got " + contents.total());
        h.assertTrue(player.getInventory().countItem(com.voxelizer.registry.ModItems.VOXEL.get()) == 0, "no loose voxel items");

        // Sorted by colour: grey stone comes before brown planks whatever order they arrived in.
        h.assertTrue(contents.entries().get(0).material() == Blocks.STONE.defaultBlockState(), "greys sort first, got " + contents);
        var picked = contents.select(contents.indexOf(Blocks.OAK_PLANKS.defaultBlockState()))
                .add(Blocks.COBBLESTONE.defaultBlockState(), 5);
        h.assertTrue(picked.selectedEntry().material() == Blocks.OAK_PLANKS.defaultBlockState(), "selection follows its material when entries move");

        var less = contents.remove(Blocks.OAK_PLANKS.defaultBlockState(), 8);
        h.assertTrue(less.entries().size() == 1 && less.total() == 100, "used-up material leaves the bag");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void toolShapesCoverTheRightVoxels(GameTestHelper h) {
        var top = new net.minecraft.world.phys.BlockHitResult(new net.minecraft.world.phys.Vec3(0.53, 1.0, 0.53), Direction.UP, BlockPos.ZERO, false);
        var side = new net.minecraft.world.phys.BlockHitResult(new net.minecraft.world.phys.Vec3(0.53, 0.53, 0.0), Direction.NORTH, BlockPos.ZERO, false);
        h.assertTrue(VoxelRegion.target(top, com.voxelizer.block.ToolShape.CUBE, 4, false, Direction.NORTH).volume() == 64, "4-cube is 64 voxels");
        h.assertTrue(VoxelRegion.target(top, com.voxelizer.block.ToolShape.PLANE, 2, false, Direction.NORTH).volume() == 512, "2-thick top layer is 512");
        VoxelRegion line = VoxelRegion.target(top, com.voxelizer.block.ToolShape.LINE, 1, false, Direction.NORTH);
        h.assertTrue(line.volume() == 16 && line.z0() == 0 && line.z1() == 16, "line on top runs the way you face: " + line);
        VoxelRegion sideLine = VoxelRegion.target(side, com.voxelizer.block.ToolShape.LINE, 1, false, Direction.SOUTH);
        h.assertTrue(sideLine.volume() == 16 && sideLine.x0() == 0 && sideLine.x1() == 16, "line on a side runs across it: " + sideLine);

        // Carving a plane really empties the layer and conserves voxels.
        ServerLevel level = h.getLevel();
        h.setBlock(MID, Blocks.STONE);
        BlockPos abs = h.absolutePos(MID);
        VoxelOps.convert(level, abs, null);
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atLowerCornerOf(abs).add(0.53, 1.0, 0.53), Direction.UP, abs, false);
        var out = VoxelOps.carve(level, VoxelRegion.target(hit, com.voxelizer.block.ToolShape.PLANE, 1, false, Direction.NORTH));
        VoxelSpaceBlockEntity be = (VoxelSpaceBlockEntity) level.getBlockEntity(abs);
        h.assertTrue(out.getInt(Blocks.STONE.defaultBlockState()) == 256, "a 1-thick plane gives 256 voxels");
        h.assertTrue(be.storage().filledCount() == VoxelOps.FULL - 256 && !be.storage().isFilled(3, 15, 11), "top layer gone");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void chiselCarvesIntoBagAndPlacesFromIt(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        h.setBlock(MID, Blocks.STONE);
        BlockPos abs = h.absolutePos(MID);
        VoxelOps.convert(level, abs, null);

        // Creative on purpose: the bag still collects there.
        var player = h.makeMockPlayer(net.minecraft.world.level.GameType.CREATIVE);
        var chisel = new net.minecraft.world.item.ItemStack(com.voxelizer.registry.ModItems.CHISEL.get());
        com.voxelizer.item.ToolMode.set(chisel, com.voxelizer.block.ToolShape.LINE, 1);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, chisel);
        player.getInventory().setItem(9, new net.minecraft.world.item.ItemStack(com.voxelizer.registry.ModItems.VOXEL_BAG.get()));

        var top = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atLowerCornerOf(abs).add(0.53, 1.0, 0.53), Direction.UP, abs, false);
        h.assertTrue(com.voxelizer.item.ChiselItem.carve(level, player, chisel, net.minecraft.world.InteractionHand.MAIN_HAND, top), "carve succeeds");
        var bag = player.getInventory().getItem(9);
        h.assertTrue(com.voxelizer.item.VoxelBagItem.contents(bag).count(Blocks.STONE.defaultBlockState()) == 16,
                "a 16-voxel line went into the bag, got " + com.voxelizer.item.VoxelBagItem.contents(bag));

        // Right-click with the chisel puts them back from the bag, same shape.
        var ctx = new net.minecraft.world.item.context.UseOnContext(player, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atLowerCornerOf(abs).add(0.53, 15.0 / 16, 0.53), Direction.UP, abs, false));
        player.getAbilities().instabuild = false;
        var result = chisel.useOn(ctx);
        VoxelSpaceBlockEntity be = (VoxelSpaceBlockEntity) level.getBlockEntity(abs);
        h.assertTrue(be.storage().filledCount() == VoxelOps.FULL, "line refilled (" + result + ", " + be.storage().filledCount() + ")");
        h.assertTrue(com.voxelizer.item.VoxelBagItem.contents(bag).total() == 0, "bag paid for it");
        h.succeed();
    }
}
