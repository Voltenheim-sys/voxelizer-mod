package com.voxelizer.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * What a voxel bag holds: a count per material, plus which material it places. Immutable, as
 * data components must be; every change returns a new value.
 */
public record BagContents(List<Entry> entries, int selected) {
    public record Entry(BlockState material, int count) {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("material").forGetter(Entry::material),
                Codec.INT.fieldOf("count").forGetter(Entry::count)).apply(i, Entry::new));
        public static final StreamCodec<ByteBuf, Entry> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY), Entry::material,
                ByteBufCodecs.VAR_INT, Entry::count,
                Entry::new);
    }

    public static final BagContents EMPTY = new BagContents(List.of(), 0);
    public static final Codec<BagContents> CODEC = RecordCodecBuilder.create(i -> i.group(
            Entry.CODEC.listOf().fieldOf("entries").forGetter(BagContents::entries),
            Codec.INT.optionalFieldOf("selected", 0).forGetter(BagContents::selected)).apply(i, BagContents::new));
    public static final StreamCodec<ByteBuf, BagContents> STREAM_CODEC = StreamCodec.composite(
            Entry.STREAM_CODEC.apply(ByteBufCodecs.list()), BagContents::entries,
            ByteBufCodecs.VAR_INT, BagContents::selected,
            BagContents::new);

    public BagContents {
        entries = List.copyOf(entries);
        selected = entries.isEmpty() ? 0 : Math.floorMod(selected, entries.size());
    }

    @Nullable
    public Entry selectedEntry() {
        return entries.isEmpty() ? null : entries.get(selected);
    }

    public long total() {
        long t = 0;
        for (Entry e : entries) t += e.count();
        return t;
    }

    public int count(BlockState material) {
        for (Entry e : entries) if (e.material() == material) return e.count();
        return 0;
    }

    /** Adds voxels of a material (new materials go to the end). */
    public BagContents add(BlockState material, int amount) {
        if (amount <= 0 || material.isAir()) return this;
        List<Entry> list = new ArrayList<>(entries);
        for (int i = 0; i < list.size(); i++) {
            Entry e = list.get(i);
            if (e.material() == material) {
                list.set(i, new Entry(material, (int) Math.min(Integer.MAX_VALUE, (long) e.count() + amount)));
                return new BagContents(list, selected);
            }
        }
        list.add(new Entry(material, amount));
        return new BagContents(list, entries.isEmpty() ? list.size() - 1 : selected);
    }

    /** Removes up to {@code amount} of a material; materials that run out leave the bag. */
    public BagContents remove(BlockState material, int amount) {
        List<Entry> list = new ArrayList<>(entries);
        for (int i = 0; i < list.size(); i++) {
            Entry e = list.get(i);
            if (e.material() != material) continue;
            int left = e.count() - Math.min(amount, e.count());
            int sel = selected;
            if (left > 0) {
                list.set(i, new Entry(material, left));
            } else {
                list.remove(i);
                if (sel > i || sel == list.size()) sel = Math.max(0, sel - 1);
            }
            return new BagContents(list, sel);
        }
        return this;
    }

    public BagContents cycle(int step) {
        return new BagContents(entries, selected + step);
    }
}
