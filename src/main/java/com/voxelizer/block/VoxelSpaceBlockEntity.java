package com.voxelizer.block;

import com.voxelizer.registry.ModBlockEntities;
import com.voxelizer.storage.VoxelShapeBuilder;
import com.voxelizer.storage.VoxelStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;

/**
 * Holds the voxels of one voxel_space block. Saved to NBT with the chunk and synced to
 * clients through the vanilla block entity update packet.
 */
public class VoxelSpaceBlockEntity extends BlockEntity {
    private static final String KEY_VOXELS = "voxels";
    /** Reserved for the function layer (step 5): kept as-is through save/load until then. */
    private static final String KEY_FUNCTIONS = "functions";

    private final VoxelStorage storage = new VoxelStorage();
    private CompoundTag functions = new CompoundTag();
    @Nullable
    private VoxelShape cachedShape;
    /** Client only: snapshot for the chunk mesher. */
    @Nullable
    private volatile VoxelRenderData renderData;

    public VoxelSpaceBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.VOXEL_SPACE.get(), pos, state);
    }

    /** Read-only use. Change voxels through {@link #setVoxel} or {@link #fill} so clients get updates. */
    public VoxelStorage storage() {
        return storage;
    }

    public void fill(BlockState material) {
        storage.fill(material);
        onContentsChanged();
    }

    /**
     * Applies several voxel changes at once and sends one update afterwards. The editor may
     * only change voxels; an empty result turns the space back into air.
     */
    public void edit(java.util.function.Consumer<VoxelStorage> editor) {
        editor.accept(storage);
        onContentsChanged();
    }

    /** Sets one voxel (air = remove) and returns what was there. */
    public BlockState setVoxel(int x, int y, int z, BlockState material) {
        BlockState previous = storage.set(x, y, z, material);
        if (previous != material) onContentsChanged();
        return previous;
    }

    public VoxelShape getShape() {
        if (cachedShape == null) cachedShape = VoxelShapeBuilder.build(storage);
        return cachedShape;
    }

    /** The brightest light any material in the space gives off. */
    @SuppressWarnings("deprecation")
    public int lightEmission() {
        int max = 0;
        // Position-less overload: a material inside a space has no world position of its own.
        for (BlockState m : storage.materials()) {
            max = Math.max(max, m.getLightEmission());
        }
        return max;
    }

    private void onContentsChanged() {
        cachedShape = null;
        setChanged();
        if (level == null) return;
        if (level.isClientSide) {
            refreshClientModel();
            return;
        }
        if (storage.isEmpty()) {
            // Spec: when the last voxel is removed the space turns back into air.
            level.setBlock(worldPosition, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            return;
        }
        BlockState state = getBlockState();
        BlockState wanted = state.hasProperty(VoxelSpaceBlock.LIGHT)
                ? VoxelSpaceBlock.stateFor(state, lightEmission(), storage.isFullAndOpaque(), storage.octantMask())
                : state;
        if (wanted != state) {
            // Same block, new state: the block entity is kept and the light engine is told.
            level.setBlock(worldPosition, wanted, Block.UPDATE_ALL);
        } else {
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_ALL);
        }
    }

    private void refreshClientModel() {
        renderData = new VoxelRenderData(storage);
        requestModelDataUpdate();
        if (level != null) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_ALL);
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && level.isClientSide && renderData == null) {
            refreshClientModel();
        }
    }

    @Override
    public ModelData getModelData() {
        VoxelRenderData data = renderData;
        if (data == null) {
            data = new VoxelRenderData(storage);
            renderData = data;
        }
        return ModelData.builder().with(VoxelRenderData.PROPERTY, data).build();
    }

    // ---- save / load ----

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put(KEY_VOXELS, storage.save());
        if (!functions.isEmpty()) tag.put(KEY_FUNCTIONS, functions.copy());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        storage.load(tag.getCompound(KEY_VOXELS), registries.lookupOrThrow(Registries.BLOCK));
        functions = tag.contains(KEY_FUNCTIONS, Tag.TAG_COMPOUND) ? tag.getCompound(KEY_FUNCTIONS).copy() : new CompoundTag();
        cachedShape = null;
        if (level != null && level.isClientSide) {
            // New data from the server: rebuild the mesh.
            refreshClientModel();
        } else {
            renderData = null;
        }
    }

    // ---- client sync ----

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
