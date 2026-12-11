package com.voxelizer.client;

import com.voxelizer.block.VoxelRenderData;
import com.voxelizer.storage.VoxelStorage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;

/**
 * Builds the quads for a voxel space: only exposed faces, with neighbouring faces of the same
 * material merged into larger rectangles (greedy meshing, one 16x16 slice at a time).
 */
public final class VoxelMesher {
    private static final int N = VoxelStorage.SIZE;
    private static final float P = 1.0F / N;

    private VoxelMesher() {}

    /** The finished mesh: quads per render type, per cull face (index 6 = no cull face). */
    public static final class Mesh {
        final int generation;
        final ChunkRenderTypeSet renderTypes;
        final Map<RenderType, List<BakedQuad>[]> quads;
        final MaterialFaces dominant;

        Mesh(int generation, ChunkRenderTypeSet renderTypes, Map<RenderType, List<BakedQuad>[]> quads, MaterialFaces dominant) {
            this.generation = generation;
            this.renderTypes = renderTypes;
            this.quads = quads;
            this.dominant = dominant;
        }

        public List<BakedQuad> get(RenderType renderType, Direction side) {
            int slot = side == null ? 6 : side.ordinal();
            if (renderType != null) {
                List<BakedQuad>[] lists = quads.get(renderType);
                return lists == null ? List.of() : lists[slot];
            }
            List<BakedQuad> all = new ArrayList<>();
            for (List<BakedQuad>[] lists : quads.values()) all.addAll(lists[slot]);
            return all;
        }
    }

    public static Mesh get(VoxelRenderData data) {
        Object cached = data.meshCache;
        int gen = MaterialFaces.generation();
        if (cached instanceof Mesh mesh && mesh.generation == gen) return mesh;
        Mesh mesh = build(data.storage(), gen);
        data.meshCache = mesh; // benign race: two threads may both build, either result is fine
        return mesh;
    }

    @SuppressWarnings("unchecked")
    private static Mesh build(VoxelStorage s, int generation) {
        int paletteSize = s.paletteSize();
        MaterialFaces[] mats = new MaterialFaces[paletteSize];
        List<ChunkRenderTypeSet> sets = new ArrayList<>();
        for (int id = 1; id < paletteSize; id++) {
            if (s.count(s.paletteEntry(id)) > 0) {
                mats[id] = MaterialFaces.of(s.paletteEntry(id));
                sets.add(mats[id].renderTypes);
            }
        }
        ChunkRenderTypeSet renderTypes = ChunkRenderTypeSet.union(sets);
        Map<RenderType, List<BakedQuad>[]> out = new HashMap<>();
        for (RenderType rt : renderTypes) {
            List<BakedQuad>[] lists = new List[7];
            for (int i = 0; i < 7; i++) lists[i] = new ArrayList<>();
            out.put(rt, lists);
        }

        int[] mask = new int[N * N];
        int[] pos = new int[3];
        for (Direction dir : Direction.values()) {
            int axis = dir.getAxis().ordinal(); // 0 = x, 1 = y, 2 = z
            int ua = axis == 0 ? 2 : 0;         // first in-plane axis
            int ub = axis == 1 ? 2 : 1;         // second in-plane axis
            int step = dir.getAxisDirection().getStep();

            for (int k = 0; k < N; k++) {
                int nk = k + step;
                boolean boundary = nk < 0 || nk >= N;
                // 1. Which voxels in this slice show a face this way, and of what material.
                for (int j = 0; j < N; j++) {
                    for (int i = 0; i < N; i++) {
                        pos[axis] = k; pos[ua] = i; pos[ub] = j;
                        int id = s.rawId(pos[0], pos[1], pos[2]);
                        int shown = 0;
                        if (id != 0) {
                            shown = id;
                            if (!boundary) {
                                pos[axis] = nk;
                                int nid = s.rawId(pos[0], pos[1], pos[2]);
                                // Hidden behind a solid voxel, or inside a run of the same see-through material.
                                if (nid != 0 && (nid == id || mats[nid].opaque)) shown = 0;
                            }
                        }
                        mask[j * N + i] = shown;
                    }
                }
                // 2. Greedy merge equal cells into rectangles and emit quads.
                for (int j = 0; j < N; j++) {
                    for (int i = 0; i < N; ) {
                        int id = mask[j * N + i];
                        if (id == 0) { i++; continue; }
                        int w = 1;
                        while (i + w < N && mask[j * N + i + w] == id) w++;
                        int h = 1;
                        outer:
                        while (j + h < N) {
                            for (int d = 0; d < w; d++) if (mask[(j + h) * N + i + d] != id) break outer;
                            h++;
                        }
                        for (int hh = 0; hh < h; hh++) for (int d = 0; d < w; d++) mask[(j + hh) * N + i + d] = 0;
                        emit(out, mats[id], dir, axis, ua, ub, k, step, i, j, w, h, boundary);
                        i += w;
                    }
                }
            }
        }

        MaterialFaces dominant = s.isEmpty() ? null : MaterialFaces.of(s.dominantMaterial());
        return new Mesh(generation, renderTypes, out, dominant);
    }

    private static void emit(Map<RenderType, List<BakedQuad>[]> out, MaterialFaces mat, Direction dir,
                             int axis, int ua, int ub, int k, int step, int i, int j, int w, int h, boolean boundary) {
        float plane = (step > 0 ? k + 1 : k) * P;
        float[] min = new float[3], max = new float[3];
        min[axis] = max[axis] = plane;
        min[ua] = i * P; max[ua] = (i + w) * P;
        min[ub] = j * P; max[ub] = (j + h) * P;
        int slot = boundary ? dir.ordinal() : 6; // outer faces can be culled by the neighbouring block
        for (RenderType rt : mat.renderTypes) {
            List<BakedQuad>[] lists = out.get(rt);
            for (BakedQuad src : mat.quads(rt, dir)) {
                int tint = QuadMaker.encodeTint(mat.stateId, src.getTintIndex());
                lists[slot].add(QuadMaker.remap(src, dir, min, max, tint));
            }
        }
    }
}
