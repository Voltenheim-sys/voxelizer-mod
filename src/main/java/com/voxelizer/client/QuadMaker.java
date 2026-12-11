package com.voxelizer.client;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;

/**
 * Builds sub-face quads that reuse a material's own quad: same sprite, shading and tint, with
 * texture coordinates mapped from the position on the face. That keeps rotated textures (log
 * axis, glazed terracotta) and modded models looking right at voxel scale.
 *
 * <p>Vertex layout is the vanilla block format: 8 ints per vertex (x, y, z, colour, u, v, light,
 * normal), corners in the same order vanilla's FaceBakery uses for each direction.
 */
public final class QuadMaker {
    private static final int STRIDE = 8;

    private QuadMaker() {}

    /** Encodes a material's tint so {@link VoxelBlockColor} can find the material again. */
    public static int encodeTint(int materialStateId, int originalTint) {
        if (originalTint < 0) return -1;
        return (materialStateId << 4) | (originalTint & 15);
    }

    /**
     * @param source a quad from the material's model facing {@code dir}
     * @param min    the rectangle's minimum corner in block units (0..1)
     * @param max    the rectangle's maximum corner; along the face normal min == max
     */
    public static BakedQuad remap(BakedQuad source, Direction dir, float[] min, float[] max, int tint) {
        int[] src = source.getVertices();
        // Affine map from face-plane coordinates (a, b) to (u, v), solved from three source corners.
        float[] a = new float[4], b = new float[4], u = new float[4], v = new float[4];
        for (int i = 0; i < 4; i++) {
            float x = Float.intBitsToFloat(src[i * STRIDE]);
            float y = Float.intBitsToFloat(src[i * STRIDE + 1]);
            float z = Float.intBitsToFloat(src[i * STRIDE + 2]);
            a[i] = planeA(dir, x, y, z);
            b[i] = planeB(dir, x, y, z);
            u[i] = Float.intBitsToFloat(src[i * STRIDE + 4]);
            v[i] = Float.intBitsToFloat(src[i * STRIDE + 5]);
        }
        float[] mu = solve(a, b, u);
        float[] mv = solve(a, b, v);
        if (mu == null || mv == null) {
            return source; // degenerate source quad; nothing sensible to remap
        }

        float[][] corners = corners(dir, min, max);
        int[] out = new int[STRIDE * 4];
        int normal = packNormal(dir);
        for (int i = 0; i < 4; i++) {
            float x = corners[i][0], y = corners[i][1], z = corners[i][2];
            float pa = planeA(dir, x, y, z), pb = planeB(dir, x, y, z);
            int o = i * STRIDE;
            out[o] = Float.floatToRawIntBits(x);
            out[o + 1] = Float.floatToRawIntBits(y);
            out[o + 2] = Float.floatToRawIntBits(z);
            out[o + 3] = src[i * STRIDE + 3]; // colour (normally white)
            out[o + 4] = Float.floatToRawIntBits(mu[0] * pa + mu[1] * pb + mu[2]);
            out[o + 5] = Float.floatToRawIntBits(mv[0] * pa + mv[1] * pb + mv[2]);
            out[o + 6] = 0; // light: filled in by the chunk renderer
            out[o + 7] = normal;
        }
        return new BakedQuad(out, tint, dir, source.getSprite(), source.isShade(), source.hasAmbientOcclusion());
    }

    private static float planeA(Direction dir, float x, float y, float z) {
        return dir.getAxis() == Direction.Axis.X ? z : x;
    }

    private static float planeB(Direction dir, float x, float y, float z) {
        return dir.getAxis() == Direction.Axis.Y ? z : y;
    }

    /** Solves t = c0*a + c1*b + c2 from the corners; returns null if they are collinear. */
    private static float[] solve(float[] a, float[] b, float[] t) {
        // Use corners 0, 1, 2 (any three corners of a quad are non-collinear).
        float a0 = a[0], b0 = b[0];
        float da1 = a[1] - a0, db1 = b[1] - b0, dt1 = t[1] - t[0];
        float da2 = a[2] - a0, db2 = b[2] - b0, dt2 = t[2] - t[0];
        float det = da1 * db2 - da2 * db1;
        if (Math.abs(det) < 1.0E-7F) return null;
        float c0 = (dt1 * db2 - dt2 * db1) / det;
        float c1 = (da1 * dt2 - da2 * dt1) / det;
        float c2 = t[0] - c0 * a0 - c1 * b0;
        return new float[] {c0, c1, c2};
    }

    /** Corner order matches vanilla FaceInfo so culling, AO and winding behave like normal faces. */
    private static float[][] corners(Direction dir, float[] mn, float[] mx) {
        float x0 = mn[0], y0 = mn[1], z0 = mn[2], x1 = mx[0], y1 = mx[1], z1 = mx[2];
        return switch (dir) {
            case DOWN -> new float[][] {{x0, y0, z1}, {x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}};
            case UP -> new float[][] {{x0, y1, z0}, {x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}};
            case NORTH -> new float[][] {{x1, y1, z0}, {x1, y0, z0}, {x0, y0, z0}, {x0, y1, z0}};
            case SOUTH -> new float[][] {{x0, y1, z1}, {x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}};
            case WEST -> new float[][] {{x0, y1, z0}, {x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}};
            case EAST -> new float[][] {{x1, y1, z1}, {x1, y0, z1}, {x1, y0, z0}, {x1, y1, z0}};
        };
    }

    private static int packNormal(Direction dir) {
        int nx = dir.getStepX() * 127, ny = dir.getStepY() * 127, nz = dir.getStepZ() * 127;
        return (nx & 0xFF) | ((ny & 0xFF) << 8) | ((nz & 0xFF) << 16);
    }
}
