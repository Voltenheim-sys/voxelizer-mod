package com.voxelizer.block;

import com.mojang.serialization.MapCodec;
import com.voxelizer.function.VoxelFunction;
import com.voxelizer.item.ChiselItem;
import com.voxelizer.item.VoxelItem;
import com.voxelizer.item.VoxelizerItem;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import com.voxelizer.registry.ModBlockEntities;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** One block that holds a 16x16x16 voxel space. Contents live in {@link VoxelSpaceBlockEntity}. */
public class VoxelSpaceBlock extends BaseEntityBlock {
    public static final MapCodec<VoxelSpaceBlock> CODEC = simpleCodec(VoxelSpaceBlock::new);
    /**
     * Light from the brightest material inside, cached in the block state so the light engine
     * (which can run off the main thread) never has to read the block entity.
     */
    public static final IntegerProperty LIGHT = IntegerProperty.create("light", 0, 15);
    /**
     * True when the space is completely full of solid materials, so it blocks light and sky
     * like the original block did. Also cached in the state for the light engine.
     */
    public static final BooleanProperty OPAQUE = BooleanProperty.create("opaque");
    /**
     * Coarse 2x2x2 occupancy (see {@link com.voxelizer.storage.VoxelStorage#octantMask()}). Code that
     * only sees the block state (Sable's physics colliders, mass and solidity; contraption
     * renderers without block entities) gets a shape close to the real one instead of a full cube.
     */
    public static final IntegerProperty OCTANTS = IntegerProperty.create("octants", 0, 255);
    private static final VoxelShape[] OCTANT_SHAPES = new VoxelShape[256];

    static {
        for (int mask = 0; mask < 256; mask++) {
            VoxelShape shape = Shapes.empty();
            for (int o = 0; o < 8; o++) {
                if ((mask & (1 << o)) == 0) continue;
                double x = (o & 1) * 0.5, z = ((o >> 1) & 1) * 0.5, y = ((o >> 2) & 1) * 0.5;
                shape = Shapes.or(shape, Shapes.box(x, y, z, x + 0.5, y + 0.5, z + 0.5));
            }
            OCTANT_SHAPES[mask] = shape.optimize();
        }
    }

    public VoxelSpaceBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LIGHT, 0).setValue(OPAQUE, false).setValue(OCTANTS, 0));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIGHT, OPAQUE, OCTANTS);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new VoxelSpaceBlockEntity(pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        // BaseEntityBlock defaults to INVISIBLE. The client model builds the mesh from the voxels.
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (level.getBlockEntity(pos) instanceof VoxelSpaceBlockEntity space) {
            return space.getShape();
        }
        // No block entity visible (physics bakers, contraption worlds): use the coarse summary.
        return OCTANT_SHAPES[state.getValue(OCTANTS)];
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return state.getValue(OPAQUE) ? Shapes.block() : Shapes.empty();
    }

    @Override
    protected int getLightBlock(BlockState state, BlockGetter level, BlockPos pos) {
        return state.getValue(OPAQUE) ? 15 : 0;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return !state.getValue(OPAQUE);
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        // Darken neighbours' ambient occlusion only when full, like a normal solid block.
        return state.getValue(OPAQUE) ? 0.2F : 1.0F;
    }

    // ---- function layer ----

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        // Our own tools act on the voxels themselves, so the function screen must not get in the way.
        if (stack.getItem() instanceof ChiselItem || stack.getItem() instanceof VoxelItem
                || stack.getItem() instanceof VoxelizerItem || stack.getItem() instanceof com.voxelizer.item.VoxelBagItem) {
            return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof VoxelSpaceBlockEntity space) || space.function() == VoxelFunction.NONE) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) return InteractionResult.SUCCESS;
        space.function().open(player, level, pos, space);
        return InteractionResult.CONSUME;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof VoxelSpaceBlockEntity space) {
            space.dropFunctionContents();
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        // Only furnace-type functions do anything per tick; the ticker returns at once otherwise.
        return level.isClientSide ? null
                : createTickerHelper(type, ModBlockEntities.VOXEL_SPACE.get(), VoxelSpaceBlockEntity::serverTick);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        // Comparators read the storage like a chest.
        if (level.getBlockEntity(pos) instanceof VoxelSpaceBlockEntity space && space.function() == VoxelFunction.STORAGE) {
            return AbstractContainerMenu.getRedstoneSignalFromContainer(space.storageContainer());
        }
        if (level.getBlockEntity(pos) instanceof VoxelSpaceBlockEntity space && space.function().cookingType() != null) {
            return AbstractContainerMenu.getRedstoneSignalFromContainer(space.furnace().container());
        }
        return 0;
    }

    /** The state a space with this content should have (light, opacity, coarse shape). */
    public static BlockState stateFor(BlockState current, int light, boolean opaque, int octants) {
        return current.setValue(LIGHT, light).setValue(OPAQUE, opaque).setValue(OCTANTS, octants);
    }
}
