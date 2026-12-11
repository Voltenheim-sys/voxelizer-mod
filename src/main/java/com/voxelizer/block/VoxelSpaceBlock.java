package com.voxelizer.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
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

    public VoxelSpaceBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LIGHT, 0).setValue(OPAQUE, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIGHT, OPAQUE);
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
        return Shapes.block();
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

    /** The state a space with this content should have (light level and opacity). */
    public static BlockState stateFor(BlockState current, int light, boolean opaque) {
        return current.setValue(LIGHT, light).setValue(OPAQUE, opaque);
    }
}
