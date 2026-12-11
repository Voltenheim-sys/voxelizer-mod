package com.voxelizer.client;

import com.voxelizer.item.VoxelItem;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Item model for the voxel: swaps the generic icon for a small cube textured with the stack's
 * material. Built once per material and cached until models are rebaked.
 */
public final class VoxelItemModel {
    private static final float LO = 4.0F / 16.0F, HI = 12.0F / 16.0F;
    private static final Map<BlockState, BakedModel> CUBES = new ConcurrentHashMap<>();
    private static int cubesGeneration = -1;

    private VoxelItemModel() {}

    /** Overrides that pick the cube for the stack's material, or the generic icon if it has none. */
    public static final class Overrides extends ItemOverrides {
        @Nullable
        @Override
        public BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level,
                                  @Nullable LivingEntity entity, int seed) {
            BlockState material = VoxelItem.materialOf(stack);
            if (material == null || material.isAir()) return model;
            int gen = MaterialFaces.generation();
            if (gen != cubesGeneration) {
                CUBES.clear();
                cubesGeneration = gen;
            }
            return CUBES.computeIfAbsent(material, Cube::new);
        }
    }

    /** Wraps the generic voxel item model so its overrides point at {@link Overrides}. */
    public static BakedModel wrap(BakedModel generic) {
        return new net.neoforged.neoforge.client.model.BakedModelWrapper<>(generic) {
            private final ItemOverrides overrides = new Overrides();

            @Override
            public ItemOverrides getOverrides() {
                return overrides;
            }
        };
    }

    private static final class Cube implements BakedModel {
        private final Map<Direction, List<BakedQuad>> quads = new EnumMap<>(Direction.class);
        private final TextureAtlasSprite particle;
        private final ItemTransforms transforms;

        Cube(BlockState material) {
            MaterialFaces faces = MaterialFaces.of(material);
            this.particle = faces.particle;
            this.transforms = net.minecraft.client.Minecraft.getInstance().getBlockRenderer()
                    .getBlockModel(material).getTransforms();
            Map<Direction, List<BakedQuad>> src = faces.allFaces();
            for (Direction dir : Direction.values()) {
                float[] min = {LO, LO, LO}, max = {HI, HI, HI};
                int axis = dir.getAxis().ordinal();
                float plane = dir.getAxisDirection().getStep() > 0 ? HI : LO;
                min[axis] = max[axis] = plane;
                List<BakedQuad> list = new ArrayList<>();
                for (BakedQuad q : src.get(dir)) {
                    list.add(QuadMaker.remap(q, dir, min, max, QuadMaker.encodeTint(faces.stateId, q.getTintIndex())));
                }
                quads.put(dir, List.copyOf(list));
            }
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand) {
            if (side == null) {
                // Item rendering asks for null-side quads too; the cube puts everything in side lists.
                return List.of();
            }
            return quads.get(side);
        }

        @Override public boolean useAmbientOcclusion() { return true; }
        @Override public boolean isGui3d() { return true; }
        @Override public boolean usesBlockLight() { return true; }
        @Override public boolean isCustomRenderer() { return false; }
        @SuppressWarnings("deprecation")
        @Override public TextureAtlasSprite getParticleIcon() { return particle; }
        @Override public ItemTransforms getTransforms() { return transforms; }
        @Override public ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }
    }
}
