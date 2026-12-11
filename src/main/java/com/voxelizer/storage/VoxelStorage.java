package com.voxelizer.storage;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A 16x16x16 grid of voxels stored as palette indices, like a chunk section.
 * Palette index 0 is always air (an empty voxel). Every other entry is a vanilla
 * {@link BlockState}, so any block (modded ones included) can be a material.
 *
 * <p>Not thread-safe: only touch it from the owning level's thread.
 */
public final class VoxelStorage {
    public static final int SIZE = 16;
    public static final int VOLUME = SIZE * SIZE * SIZE; // 4,096
    /** Bump when the NBT layout changes, and keep a reader for older versions. */
    public static final int FORMAT_VERSION = 1;

    private static final BlockState EMPTY = Blocks.AIR.defaultBlockState();

    private final List<BlockState> palette = new ArrayList<>();
    private final Object2IntOpenHashMap<BlockState> paletteLookup = new Object2IntOpenHashMap<>();
    private int[] counts = new int[4];
    private short[] data = new short[VOLUME];
    private int filled;

    public VoxelStorage() {
        paletteLookup.defaultReturnValue(-1);
        reset();
    }

    public static int index(int x, int y, int z) {
        return (y << 8) | (z << 4) | x;
    }

    public static boolean inBounds(int x, int y, int z) {
        return x >= 0 && x < SIZE && y >= 0 && y < SIZE && z >= 0 && z < SIZE;
    }

    /** Returns the material at a voxel, or air if it is empty. */
    public BlockState get(int x, int y, int z) {
        return palette.get(data[index(x, y, z)]);
    }

    /** Raw palette id of a voxel (0 = empty). Ids are only stable until the next {@link #compact()}. */
    public int rawId(int x, int y, int z) {
        return data[index(x, y, z)];
    }

    public int paletteSize() {
        return palette.size();
    }

    public BlockState paletteEntry(int id) {
        return palette.get(id);
    }

    /**
     * A coarse 2x2x2 summary: bit {@code (y<<2)|(z<<1)|x} (each 0 or 1 for the low/high half) is set
     * when at least half of that 8x8x8 octant is filled. Used where only the block state is
     * visible (physics mods that bake colliders per state, such as Sable).
     */
    public int octantMask() {
        int[] filledPer = new int[8];
        for (int i = 0; i < VOLUME; i++) {
            if (data[i] != 0) {
                int x = i & 15, z = (i >> 4) & 15, y = i >> 8;
                filledPer[((y >> 3) << 2) | ((z >> 3) << 1) | (x >> 3)]++;
            }
        }
        int mask = 0;
        for (int o = 0; o < 8; o++) if (filledPer[o] >= 256) mask |= 1 << o;
        return mask;
    }

    /** True when every voxel is filled and every material is a solid, light-blocking block. */
    public boolean isFullAndOpaque() {
        if (!isFull()) return false;
        for (BlockState m : materials()) {
            if (!m.canOcclude()) return false;
        }
        return true;
    }

    public boolean isFilled(int x, int y, int z) {
        return data[index(x, y, z)] != 0;
    }

    /**
     * Sets one voxel and returns what was there before. Pass air to empty the voxel.
     */
    public BlockState set(int x, int y, int z, BlockState state) {
        int i = index(x, y, z);
        int newId = idFor(state); // first: idFor may compact and renumber
        int oldId = data[i];
        if (oldId == newId) {
            return palette.get(oldId);
        }
        counts[oldId]--;
        counts[newId]++;
        if (oldId == 0) filled++;
        if (newId == 0) filled--;
        data[i] = (short) newId;
        return palette.get(oldId);
    }

    /** Fills every voxel with one material, discarding what was there. */
    public void fill(BlockState state) {
        reset();
        if (state.isAir()) return;
        int id = idFor(state);
        java.util.Arrays.fill(data, (short) id);
        counts[0] = 0;
        counts[id] = VOLUME;
        filled = VOLUME;
    }

    public int filledCount() {
        return filled;
    }

    public boolean isEmpty() {
        return filled == 0;
    }

    public boolean isFull() {
        return filled == VOLUME;
    }

    /** How many voxels of this material the space holds. */
    public int count(BlockState state) {
        int id = paletteLookup.getInt(state);
        return id < 0 ? 0 : counts[id];
    }

    /** The materials present, air excluded. */
    public List<BlockState> materials() {
        List<BlockState> out = new ArrayList<>();
        for (int id = 1; id < palette.size(); id++) {
            if (counts[id] > 0) out.add(palette.get(id));
        }
        return Collections.unmodifiableList(out);
    }

    /** The material with the most voxels, or air when empty. Handy for sounds, particles and map colour. */
    public BlockState dominantMaterial() {
        int best = 0;
        for (int id = 1; id < palette.size(); id++) {
            if (counts[id] > counts[best] || best == 0 && counts[id] > 0) best = id;
        }
        return palette.get(best);
    }

    /** Drops palette entries with no voxels left and renumbers the rest. */
    public void compact() {
        int size = palette.size();
        int[] remap = new int[size];
        List<BlockState> kept = new ArrayList<>();
        kept.add(EMPTY);
        for (int id = 1; id < size; id++) {
            if (counts[id] > 0) {
                remap[id] = kept.size();
                kept.add(palette.get(id));
            }
        }
        if (kept.size() == size) return;
        for (int i = 0; i < VOLUME; i++) {
            data[i] = (short) remap[data[i]];
        }
        int[] newCounts = new int[Math.max(4, kept.size())];
        for (int id = 0; id < size; id++) {
            if (id == 0 || counts[id] > 0) newCounts[remap[id]] = counts[id];
        }
        palette.clear();
        paletteLookup.clear();
        for (BlockState s : kept) {
            paletteLookup.put(s, palette.size());
            palette.add(s);
        }
        counts = newCounts;
    }

    public VoxelStorage copy() {
        VoxelStorage c = new VoxelStorage();
        c.palette.clear();
        c.paletteLookup.clear();
        for (BlockState s : palette) {
            c.paletteLookup.put(s, c.palette.size());
            c.palette.add(s);
        }
        c.counts = counts.clone();
        c.data = data.clone();
        c.filled = filled;
        return c;
    }

    // ---- NBT ----

    /**
     * Layout: {@code format} (int), {@code palette} (list of block state compounds, index 0 = air),
     * {@code data} (byte array when the palette has 256 entries or fewer, int array otherwise).
     */
    public CompoundTag save() {
        compact();
        CompoundTag tag = new CompoundTag();
        tag.putInt("format", FORMAT_VERSION);
        ListTag paletteTag = new ListTag();
        for (BlockState s : palette) {
            paletteTag.add(NbtUtils.writeBlockState(s));
        }
        tag.put("palette", paletteTag);
        if (palette.size() <= 256) {
            byte[] bytes = new byte[VOLUME];
            for (int i = 0; i < VOLUME; i++) bytes[i] = (byte) data[i];
            tag.put("data", new ByteArrayTag(bytes));
        } else {
            int[] ints = new int[VOLUME];
            for (int i = 0; i < VOLUME; i++) ints[i] = data[i];
            tag.put("data", new IntArrayTag(ints));
        }
        return tag;
    }

    /**
     * Replaces the contents from NBT written by {@link #save()}. Unknown blocks (for example
     * from a removed mod) load as air, the same way vanilla chunks handle them.
     */
    public void load(CompoundTag tag, HolderGetter<Block> blocks) {
        reset();
        ListTag paletteTag = tag.getList("palette", Tag.TAG_COMPOUND);
        // Map saved ids to live ids; two saved entries can collapse into one (e.g. both unknown -> air).
        int[] remap = new int[paletteTag.size()];
        for (int saved = 0; saved < paletteTag.size(); saved++) {
            BlockState s = NbtUtils.readBlockState(blocks, paletteTag.getCompound(saved));
            remap[saved] = idFor(s);
        }
        int[] raw = readData(tag);
        for (int i = 0; i < VOLUME; i++) {
            int saved = raw[i];
            int id = saved >= 0 && saved < remap.length ? remap[saved] : 0;
            data[i] = (short) id;
            counts[id]++;
            if (id != 0) filled++;
        }
        counts[0] = VOLUME - filled;
    }

    private static int[] readData(CompoundTag tag) {
        int[] out = new int[VOLUME];
        if (tag.contains("data", Tag.TAG_BYTE_ARRAY)) {
            byte[] bytes = tag.getByteArray("data");
            for (int i = 0; i < Math.min(VOLUME, bytes.length); i++) out[i] = bytes[i] & 0xFF;
        } else if (tag.contains("data", Tag.TAG_INT_ARRAY)) {
            int[] ints = tag.getIntArray("data");
            System.arraycopy(ints, 0, out, 0, Math.min(VOLUME, ints.length));
        }
        return out;
    }

    // ---- internals ----

    private void reset() {
        palette.clear();
        paletteLookup.clear();
        palette.add(EMPTY);
        paletteLookup.put(EMPTY, 0);
        counts = new int[4];
        counts[0] = VOLUME;
        java.util.Arrays.fill(data, (short) 0);
        filled = 0;
    }

    private int idFor(BlockState state) {
        if (state.isAir()) return 0;
        int id = paletteLookup.getInt(state);
        if (id >= 0) return id;
        if (palette.size() >= Short.MAX_VALUE) {
            // Can't happen with 4,096 voxels after compaction, but never corrupt data silently.
            compact();
            if (palette.size() >= Short.MAX_VALUE) throw new IllegalStateException("Voxel palette overflow");
        }
        id = palette.size();
        palette.add(state);
        paletteLookup.put(state, id);
        if (id >= counts.length) counts = java.util.Arrays.copyOf(counts, counts.length * 2);
        return id;
    }
}
