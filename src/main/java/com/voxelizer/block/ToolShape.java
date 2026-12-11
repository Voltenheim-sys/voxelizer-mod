package com.voxelizer.block;

/** How a chisel cut or a voxel placement is shaped. The size (1, 2, 4, 8) means something per shape. */
public enum ToolShape {
    /** A cube of size voxels, aligned to multiples of its size. */
    CUBE,
    /** A row right across the block, size voxels thick. */
    LINE,
    /** A whole layer parallel to the clicked face, size voxels thick. */
    PLANE,
    /** A ball around the clicked voxel, about 2 x size - 1 voxels across. */
    SPHERE;

    public static ToolShape byId(int id) {
        ToolShape[] all = values();
        return id >= 0 && id < all.length ? all[id] : CUBE;
    }

    public String key() {
        return "shape.voxelizer." + name().toLowerCase(java.util.Locale.ROOT);
    }
}
