package com.voxelizer.storage;

import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Turns filled voxels into a block shape by greedily merging neighbours into boxes
 * (grow along x, then z, then y). Step 2 of the spec refines this; it's here so a
 * partly carved space already collides correctly.
 */
public final class VoxelShapeBuilder {
    private static final double P = 1.0 / VoxelStorage.SIZE;

    private VoxelShapeBuilder() {}

    public static VoxelShape build(VoxelStorage storage) {
        if (storage.isEmpty()) return Shapes.empty();
        if (storage.isFull()) return Shapes.block();

        final int n = VoxelStorage.SIZE;
        boolean[] used = new boolean[VoxelStorage.VOLUME];
        VoxelShape shape = Shapes.empty();

        for (int y = 0; y < n; y++) {
            for (int z = 0; z < n; z++) {
                for (int x = 0; x < n; x++) {
                    if (!open(storage, used, x, y, z)) continue;

                    int x2 = x + 1;
                    while (x2 < n && open(storage, used, x2, y, z)) x2++;

                    int z2 = z + 1;
                    while (z2 < n && rowOpen(storage, used, x, x2, y, z2)) z2++;

                    int y2 = y + 1;
                    while (y2 < n && layerOpen(storage, used, x, x2, y2, z, z2)) y2++;

                    for (int yy = y; yy < y2; yy++)
                        for (int zz = z; zz < z2; zz++)
                            for (int xx = x; xx < x2; xx++)
                                used[VoxelStorage.index(xx, yy, zz)] = true;

                    shape = Shapes.joinUnoptimized(shape,
                            Shapes.box(x * P, y * P, z * P, x2 * P, y2 * P, z2 * P), BooleanOp.OR);
                }
            }
        }
        return shape.optimize();
    }

    private static boolean open(VoxelStorage s, boolean[] used, int x, int y, int z) {
        return s.isFilled(x, y, z) && !used[VoxelStorage.index(x, y, z)];
    }

    private static boolean rowOpen(VoxelStorage s, boolean[] used, int x1, int x2, int y, int z) {
        for (int x = x1; x < x2; x++) if (!open(s, used, x, y, z)) return false;
        return true;
    }

    private static boolean layerOpen(VoxelStorage s, boolean[] used, int x1, int x2, int y, int z1, int z2) {
        for (int z = z1; z < z2; z++) if (!rowOpen(s, used, x1, x2, y, z)) return false;
        return true;
    }
}
