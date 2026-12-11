package com.voxelizer.item;

import com.voxelizer.block.VoxelSpaceBlock;
import com.voxelizer.block.VoxelSpaceBlockEntity;
import com.voxelizer.registry.ModBlocks;
import com.voxelizer.VoxelizerMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.neoforge.common.CommonHooks;
import org.jetbrains.annotations.Nullable;

/** Right-click a placed block to turn it into a voxel space full of that block's material. */
public class VoxelizerItem extends Item {
    /** Pack makers can block more blocks with this tag (data/voxelizer/tags/block/not_convertible.json). */
    public static final TagKey<Block> NOT_CONVERTIBLE =
            TagKey.create(Registries.BLOCK, VoxelizerMod.id("not_convertible"));

    public VoxelizerItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        Player player = context.getPlayer();

        String refusal = whyNotConvertible(level, pos, state);
        if (refusal != null) {
            if (!level.isClientSide && player != null) {
                player.displayClientMessage(Component.translatable("message.voxelizer.cannot_convert." + refusal), true);
            }
            return InteractionResult.FAIL;
        }
        if (player != null && !player.mayUseItemAt(pos, context.getClickedFace(), context.getItemInHand())) {
            return InteractionResult.FAIL;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        // Converting removes the original block, so let claim/protection mods veto it like a break.
        if (player instanceof ServerPlayer serverPlayer
                && CommonHooks.fireBlockBreak(level, serverPlayer.gameMode.getGameModeForPlayer(), serverPlayer, pos, state).isCanceled()) {
            return InteractionResult.FAIL;
        }

        BlockState space = VoxelSpaceBlock.stateFor(ModBlocks.VOXEL_SPACE.get().defaultBlockState(),
                state.getLightEmission(level, pos), state.canOcclude());
        SoundType sound = state.getSoundType(level, pos, player);
        // Swap the block without neighbour updates first: until the block entity is filled the
        // space is empty, and a neighbour checking it now (a torch on its side) would pop off.
        if (!level.setBlock(pos, space, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)) {
            return InteractionResult.FAIL;
        }
        if (level.getBlockEntity(pos) instanceof VoxelSpaceBlockEntity be) {
            be.fill(state); // exactly 4,096 voxels of the original material
        }
        level.blockUpdated(pos, space.getBlock());
        space.updateNeighbourShapes(level, pos, Block.UPDATE_ALL);
        level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);
        level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(player, space));
        return InteractionResult.CONSUME;
    }

    /** Returns a lang key suffix explaining the refusal, or null if the block can be converted. */
    @Nullable
    public static String whyNotConvertible(Level level, BlockPos pos, BlockState state) {
        if (state.isAir() || state.getBlock() instanceof VoxelSpaceBlock) return "already";
        if (state.hasBlockEntity()) return "block_entity";
        if (state.getDestroySpeed(level, pos) < 0) return "unbreakable";
        if (state.is(NOT_CONVERTIBLE)) return "blocked";
        if (!state.getFluidState().isEmpty()) return "fluid";
        if (state.getRenderShape() != RenderShape.MODEL) return "not_full";
        if (!Block.isShapeFullBlock(state.getShape(level, pos))
                || !Block.isShapeFullBlock(state.getCollisionShape(level, pos))) {
            return "not_full";
        }
        return null;
    }
}
