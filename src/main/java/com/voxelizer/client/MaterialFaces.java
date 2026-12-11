package com.voxelizer.client;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * What a material looks like, read once from its baked block model: for each render type and
 * each face direction, the quads that face draws. Cached per block state; cleared when models
 * are rebaked (resource pack reload).
 */
public final class MaterialFaces {
    private static final Map<BlockState, MaterialFaces> CACHE = new ConcurrentHashMap<>();
    private static final AtomicInteger GENERATION = new AtomicInteger();
    private static final long SEED = 42L;

    public final BlockState material;
    public final int stateId;
    public final boolean opaque;
    public final ChunkRenderTypeSet renderTypes;
    public final TextureAtlasSprite particle;
    /** Per render type, per direction ordinal: the material's quads facing that way. */
    private final Map<RenderType, List<BakedQuad>[]> faces;

    @SuppressWarnings("unchecked")
    private MaterialFaces(BlockState material) {
        this.material = material;
        this.stateId = net.minecraft.world.level.block.Block.getId(material);
        this.opaque = material.canOcclude();
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(material);
        this.renderTypes = model.getRenderTypes(material, RandomSource.create(SEED), ModelData.EMPTY);
        this.particle = model.getParticleIcon(ModelData.EMPTY);
        this.faces = new java.util.HashMap<>();
        for (RenderType rt : renderTypes) {
            List<BakedQuad>[] byDir = new List[6];
            for (Direction dir : Direction.values()) {
                List<BakedQuad> list = new ArrayList<>(
                        model.getQuads(material, dir, RandomSource.create(SEED), ModelData.EMPTY, rt));
                // Unculled quads that happen to face this way (rare on full cubes, but some modded models do it).
                for (BakedQuad q : model.getQuads(material, null, RandomSource.create(SEED), ModelData.EMPTY, rt)) {
                    if (q.getDirection() == dir) list.add(q);
                }
                byDir[dir.ordinal()] = List.copyOf(list);
            }
            faces.put(rt, byDir);
        }
    }

    public static MaterialFaces of(BlockState material) {
        return CACHE.computeIfAbsent(material, MaterialFaces::new);
    }

    public List<BakedQuad> quads(RenderType renderType, Direction dir) {
        List<BakedQuad>[] byDir = faces.get(renderType);
        return byDir == null ? List.of() : byDir[dir.ordinal()];
    }

    /** Called when models are rebaked. Meshes built for older models are thrown away. */
    public static void invalidateAll() {
        CACHE.clear();
        GENERATION.incrementAndGet();
    }

    public static int generation() {
        return GENERATION.get();
    }

    /** For the item icon: one map of direction -> quads across all render types. */
    public Map<Direction, List<BakedQuad>> allFaces() {
        Map<Direction, List<BakedQuad>> out = new EnumMap<>(Direction.class);
        for (Direction dir : Direction.values()) {
            List<BakedQuad> list = new ArrayList<>();
            for (List<BakedQuad>[] byDir : faces.values()) list.addAll(byDir[dir.ordinal()]);
            out.put(dir, list);
        }
        return out;
    }
}
