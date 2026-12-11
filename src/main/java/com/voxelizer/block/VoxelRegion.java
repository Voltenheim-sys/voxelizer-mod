package com.voxelizer.block;

import com.voxelizer.storage.VoxelStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A grid-aligned cube of voxels inside one block: the target of a chisel cut or a voxel placement.
 * {@code size} is 1, 2, 4 or 8 voxels; the cube is aligned to multiples of its size, so repeated
 * cuts tile neatly.
 */
public record VoxelRegion(BlockPos pos, int x0, int y0, int z0, int size) {
    public static final int[] SIZES = {1, 2, 4, 8};

    /**
     * The voxel cube a ray hit points at.
     *
     * @param place true for placement (the empty voxel in front of the hit face), false for
     *              carving (the voxel that was hit)
     */
    public static VoxelRegion target(BlockHitResult hit, int size, boolean place) {
        Vec3 loc = hit.getLocation();
        Direction face = hit.getDirection();
        double nudge = place ? 1.0E-3 : -1.0E-3;
        int vx = Mth.floor((loc.x + face.getStepX() * nudge) * VoxelStorage.SIZE);
        int vy = Mth.floor((loc.y + face.getStepY() * nudge) * VoxelStorage.SIZE);
        int vz = Mth.floor((loc.z + face.getStepZ() * nudge) * VoxelStorage.SIZE);
        BlockPos pos = new BlockPos(Math.floorDiv(vx, VoxelStorage.SIZE), Math.floorDiv(vy, VoxelStorage.SIZE),
                Math.floorDiv(vz, VoxelStorage.SIZE));
        int s = sanitize(size);
        return new VoxelRegion(pos,
                Math.floorMod(vx, VoxelStorage.SIZE) / s * s,
                Math.floorMod(vy, VoxelStorage.SIZE) / s * s,
                Math.floorMod(vz, VoxelStorage.SIZE) / s * s,
                s);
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

    /** World-space box of the region, for outlines and entity checks. */
    public AABB worldBox() {
        double p = 1.0 / VoxelStorage.SIZE;
        return new AABB(pos.getX() + x0 * p, pos.getY() + y0 * p, pos.getZ() + z0 * p,
                pos.getX() + (x0 + size) * p, pos.getY() + (y0 + size) * p, pos.getZ() + (z0 + size) * p);
    }
}
