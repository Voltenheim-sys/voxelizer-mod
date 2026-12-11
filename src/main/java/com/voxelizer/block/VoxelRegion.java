package com.voxelizer.block;

import com.voxelizer.storage.VoxelStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The voxels inside one block that a chisel cut or a voxel placement covers: a box
 * [x0, x1) x [y0, y1) x [z0, z1), optionally trimmed to a ball (centre in voxel units, r2 the
 * squared radius; r2 &lt; 0 means a plain box).
 */
public record VoxelRegion(BlockPos pos, int x0, int y0, int z0, int x1, int y1, int z1,
                          double cx, double cy, double cz, double r2) {
    public static final int[] SIZES = {1, 2, 4, 8};
    private static final int N = VoxelStorage.SIZE;

    /** An aligned cube (the original chisel shape). */
    public VoxelRegion(BlockPos pos, int x0, int y0, int z0, int size) {
        this(pos, x0, y0, z0, x0 + size, y0 + size, z0 + size, 0, 0, 0, -1);
    }

    /** Cube target, kept for callers that have no shape. */
    public static VoxelRegion target(BlockHitResult hit, int size, boolean place) {
        return target(hit, ToolShape.CUBE, size, place, Direction.NORTH);
    }

    /**
     * The region a ray hit points at.
     *
     * @param place  true for placement (starts at the empty voxel in front of the hit face), false
     *               for carving (starts at the voxel that was hit)
     * @param facing the player's horizontal facing; picks the direction of a line on top and
     *               bottom faces
     */
    public static VoxelRegion target(BlockHitResult hit, ToolShape shape, int size, boolean place, Direction facing) {
        Vec3 loc = hit.getLocation();
        Direction face = hit.getDirection();
        double nudge = place ? 1.0E-3 : -1.0E-3;
        int vx = Mth.floor((loc.x + face.getStepX() * nudge) * N);
        int vy = Mth.floor((loc.y + face.getStepY() * nudge) * N);
        int vz = Mth.floor((loc.z + face.getStepZ() * nudge) * N);
        BlockPos pos = new BlockPos(Math.floorDiv(vx, N), Math.floorDiv(vy, N), Math.floorDiv(vz, N));
        int[] h = {Math.floorMod(vx, N), Math.floorMod(vy, N), Math.floorMod(vz, N)};
        int s = sanitize(size);
        int[] lo = new int[3], hi = new int[3];
        for (int a = 0; a < 3; a++) {
            lo[a] = h[a] / s * s;
            hi[a] = lo[a] + s;
        }
        switch (shape) {
            case CUBE -> {}
            case PLANE -> {
                int along = face.getAxis().ordinal();
                for (int a = 0; a < 3; a++) if (a != along) { lo[a] = 0; hi[a] = N; }
            }
            case LINE -> {
                Direction.Axis axis = face.getAxis().isHorizontal()
                        ? face.getClockWise().getAxis()
                        : (facing.getAxis().isHorizontal() ? facing.getAxis() : Direction.Axis.X);
                lo[axis.ordinal()] = 0;
                hi[axis.ordinal()] = N;
            }
            case SPHERE -> {
                double r = s - 0.5;
                int reach = (int) Math.ceil(r);
                for (int a = 0; a < 3; a++) {
                    lo[a] = Math.max(0, h[a] - reach);
                    hi[a] = Math.min(N, h[a] + reach + 1);
                }
                return new VoxelRegion(pos, lo[0], lo[1], lo[2], hi[0], hi[1], hi[2],
                        h[0] + 0.5, h[1] + 0.5, h[2] + 0.5, r * r + 1.0E-6);
            }
        }
        return new VoxelRegion(pos, lo[0], lo[1], lo[2], hi[0], hi[1], hi[2], 0, 0, 0, -1);
    }

    public boolean contains(int x, int y, int z) {
        if (x < x0 || x >= x1 || y < y0 || y >= y1 || z < z0 || z >= z1) return false;
        if (r2 < 0) return true;
        double dx = x + 0.5 - cx, dy = y + 0.5 - cy, dz = z + 0.5 - cz;
        return dx * dx + dy * dy + dz * dz <= r2;
    }

    public interface VoxelVisitor {
        void accept(int x, int y, int z);
    }

    /** Visits every voxel of the region, y-major like the storage. */
    public void forEach(VoxelVisitor visitor) {
        for (int y = y0; y < y1; y++)
            for (int z = z0; z < z1; z++)
                for (int x = x0; x < x1; x++)
                    if (contains(x, y, z)) visitor.accept(x, y, z);
    }

    public int volume() {
        int[] n = {0};
        forEach((x, y, z) -> n[0]++);
        return n[0];
    }

    public static int sanitize(int size) {
        for (int s : SIZES) if (s == size) return s;
        return 1;
    }

    /** The next size in the 1 -> 2 -> 4 -> 8 -> 1 cycle. */
    public static int next(int size) {
        int s = sanitize(size);
        return s >= 8 ? 1 : s * 2;
    }

    /** World-space bounding box of the region, for entity checks. */
    public AABB worldBox() {
        double p = 1.0 / N;
        return new AABB(pos.getX() + x0 * p, pos.getY() + y0 * p, pos.getZ() + z0 * p,
                pos.getX() + x1 * p, pos.getY() + y1 * p, pos.getZ() + z1 * p);
    }

    /** The region's exact outline in block-local coordinates, for the highlight. */
    public VoxelShape localShape() {
        double p = 1.0 / N;
        if (r2 < 0) return Shapes.box(x0 * p, y0 * p, z0 * p, x1 * p, y1 * p, z1 * p);
        // Ball: one box per (y, z) row run; Shapes.or keeps it merged enough for an outline.
        VoxelShape shape = Shapes.empty();
        for (int y = y0; y < y1; y++)
            for (int z = z0; z < z1; z++) {
                int start = -1;
                for (int x = x0; x <= x1; x++) {
                    boolean in = x < x1 && contains(x, y, z);
                    if (in && start < 0) start = x;
                    if (!in && start >= 0) {
                        shape = Shapes.joinUnoptimized(shape,
                                Shapes.box(start * p, y * p, z * p, x * p, (y + 1) * p, (z + 1) * p), BooleanOp.OR);
                        start = -1;
                    }
                }
            }
        return shape.optimize();
    }
}
