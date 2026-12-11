package com.voxelizer.block;

import com.voxelizer.item.VoxelItem;
import com.voxelizer.item.VoxelizerItem;
import com.voxelizer.registry.ModBlocks;
import com.voxelizer.storage.VoxelStorage;
import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import org.jetbrains.annotations.Nullable;

/**
 * Server-side voxel operations shared by the items and the game tests. Every method here
 * keeps conservation: voxels are only moved between blocks, items and spaces, never created.
 */
public final class VoxelOps {
    private VoxelOps() {}

    // ---- conversion ----

    /**
     * Turns the block at {@code pos} into a voxel space full of its material (4,096 voxels).
     * Caller has already checked {@link VoxelizerItem#whyNotConvertible}.
     */
    public static boolean convert(Level level, BlockPos pos, @Nullable Player player) {
        BlockState state = level.getBlockState(pos);
        BlockState space = VoxelSpaceBlock.stateFor(ModBlocks.VOXEL_SPACE.get().defaultBlockState(),
                state.getLightEmission(level, pos), state.canOcclude(), 0xFF);
        SoundType sound = state.getSoundType(level, pos, player);
        // Swap the block without neighbour updates first: until the block entity is filled the
        // space is empty, and a neighbour checking it now (a torch on its side) would pop off.
        if (!level.setBlock(pos, space, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)) {
            return false;
        }
        if (level.getBlockEntity(pos) instanceof VoxelSpaceBlockEntity be) {
            be.fill(state);
        }
        BlockState now = level.getBlockState(pos);
        level.blockUpdated(pos, now.getBlock());
        now.updateNeighbourShapes(level, pos, Block.UPDATE_ALL);
        level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);
        level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(player, now));
        return true;
    }

    // ---- carving ----

    /**
     * Removes every voxel in the region and returns how many of each material came out.
     * Empty spaces turn back into air on their own.
     */
    public static Object2IntMap<BlockState> carve(Level level, VoxelRegion region) {
        Object2IntLinkedOpenHashMap<BlockState> removed = new Object2IntLinkedOpenHashMap<>();
        if (!(level.getBlockEntity(region.pos()) instanceof VoxelSpaceBlockEntity be)) return removed;
        BlockState sample = null;
        for (int y = region.y0(); y < region.y0() + region.size(); y++)
            for (int z = region.z0(); z < region.z0() + region.size(); z++)
                for (int x = region.x0(); x < region.x0() + region.size(); x++) {
                    BlockState m = be.storage().get(x, y, z);
                    if (!m.isAir()) {
                        removed.addTo(m, 1);
                        sample = m;
                    }
                }
        if (removed.isEmpty()) return removed;
        be.edit(storage -> {
            for (int y = region.y0(); y < region.y0() + region.size(); y++)
                for (int z = region.z0(); z < region.z0() + region.size(); z++)
                    for (int x = region.x0(); x < region.x0() + region.size(); x++)
                        storage.set(x, y, z, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        });
        // Break particles and sound of the material that was cut.
        level.levelEvent(2001, region.pos(), Block.getId(sample));
        return removed;
    }

    /** Hands carved voxels to the player (or drops them if there is no player or no room). */
    public static void giveVoxels(Level level, BlockPos pos, @Nullable Player player, Object2IntMap<BlockState> voxels) {
        // A voxel bag anywhere in the inventory takes everything.
        ItemStack bag = player == null ? null : com.voxelizer.item.VoxelBagItem.findBag(player);
        if (bag != null) {
            var contents = com.voxelizer.item.VoxelBagItem.contents(bag);
            for (Object2IntMap.Entry<BlockState> e : voxels.object2IntEntrySet()) {
                contents = contents.add(e.getKey(), e.getIntValue());
            }
            bag.set(com.voxelizer.registry.ModDataComponents.BAG_CONTENTS.get(), contents);
            return;
        }
        for (Object2IntMap.Entry<BlockState> e : voxels.object2IntEntrySet()) {
            int left = e.getIntValue();
            while (left > 0) {
                int n = Math.min(left, 64);
                left -= n;
                ItemStack stack = VoxelItem.of(e.getKey(), n);
                if (player != null) {
                    player.getInventory().placeItemBackInInventory(stack);
                } else {
                    Block.popResource(level, pos, stack);
                }
            }
        }
    }

    // ---- placing ----

    /**
     * Fills empty voxels in the region with one material, up to {@code max} voxels. Creates a new
     * empty voxel space first when the target block is air or replaceable (tall grass, snow
     * layer). Returns the number of voxels placed.
     */
    public static int place(Level level, VoxelRegion region, BlockState material, int max,
                            @Nullable Player player, Direction face) {
        if (max <= 0 || material.isAir()) return 0;
        BlockPos pos = region.pos();
        BlockState current = level.getBlockState(pos);
        boolean isSpace = current.getBlock() instanceof VoxelSpaceBlock;
        if (!isSpace && !(current.canBeReplaced() && current.getFluidState().isEmpty())) return 0;
        // Don't put voxels inside players or mobs.
        if (!level.getEntitiesOfClass(LivingEntity.class, region.worldBox()).isEmpty()) return 0;
        // Let claim and protection mods veto it like any block placement.
        if (player instanceof ServerPlayer
                && EventHooks.onBlockPlace(player, BlockSnapshot.create(level.dimension(), level, pos), face)) {
            return 0;
        }

        if (!isSpace) {
            BlockState space = ModBlocks.VOXEL_SPACE.get().defaultBlockState();
            if (!level.setBlock(pos, space, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)) return 0;
        }
        if (!(level.getBlockEntity(pos) instanceof VoxelSpaceBlockEntity be)) return 0;

        int[] placed = {0};
        be.edit(storage -> {
            for (int y = region.y0(); y < region.y0() + region.size(); y++)
                for (int z = region.z0(); z < region.z0() + region.size(); z++)
                    for (int x = region.x0(); x < region.x0() + region.size(); x++) {
                        if (placed[0] >= max) return;
                        if (!storage.isFilled(x, y, z)) {
                            storage.set(x, y, z, material);
                            placed[0]++;
                        }
                    }
        });
        if (!isSpace && placed[0] > 0) {
            BlockState now = level.getBlockState(pos);
            level.blockUpdated(pos, now.getBlock());
            now.updateNeighbourShapes(level, pos, Block.UPDATE_ALL);
        }
        if (placed[0] > 0) {
            SoundType sound = material.getSoundType(level, pos, player);
            level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);
            level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(player, level.getBlockState(pos)));
        }
        return placed[0];
    }

    /**
     * Permission check before carving or converting: adventure mode, spawn protection, and claim
     * mods (which cancel the block-break event). The event is posted directly rather than through
     * CommonHooks.fireBlockBreak, which pre-cancels it whenever the held item can't break blocks,
     * and the chisel deliberately can't.
     */
    public static boolean mayCarve(Level level, BlockPos pos, @Nullable Player player) {
        if (!(player instanceof ServerPlayer sp)) return true;
        if (sp.blockActionRestricted(level, pos, sp.gameMode.getGameModeForPlayer())) return false;
        BlockEvent.BreakEvent event = new BlockEvent.BreakEvent(level, pos, level.getBlockState(pos), sp);
        return !NeoForge.EVENT_BUS.post(event).isCanceled();
    }

    /** Voxels in a full space, for tests and tooltips. */
    public static final int FULL = VoxelStorage.VOLUME;
}
