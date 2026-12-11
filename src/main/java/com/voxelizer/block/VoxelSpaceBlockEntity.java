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
import com.voxelizer.function.FurnaceLogic;
import com.voxelizer.function.VoxelFunction;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.wrapper.SidedInvWrapper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import org.jetbrains.annotations.Nullable;

/**
 * Holds the voxels of one voxel_space block. Saved to NBT with the chunk and synced to
 * clients through the vanilla block entity update packet.
 */
public class VoxelSpaceBlockEntity extends BlockEntity {
    private static final String KEY_VOXELS = "voxels";
    /** Function layer: {core: item, storage: [items]}. */
    private static final String KEY_FUNCTIONS = "functions";
    public static final int STORAGE_SIZE = 27;

    private final VoxelStorage storage = new VoxelStorage();
    private VoxelFunction function = VoxelFunction.NONE;
    private boolean loading;
    /** The function core slot: the block whose function this space takes on. */
    private final SimpleContainer core = new SimpleContainer(1) {
        @Override
        public void setChanged() {
            super.setChanged();
            onCoreChanged();
        }

        @Override
        public boolean stillValid(Player player) {
            return Container.stillValidBlockEntity(VoxelSpaceBlockEntity.this, player);
        }
    };
    /** The space's own inventory, used by the storage function. */
    private final SimpleContainer items = new SimpleContainer(STORAGE_SIZE) {
        @Override
        public void setChanged() {
            super.setChanged();
            VoxelSpaceBlockEntity.this.setChanged(); // also updates comparators
        }

        @Override
        public boolean stillValid(Player player) {
            return function == VoxelFunction.STORAGE && Container.stillValidBlockEntity(VoxelSpaceBlockEntity.this, player);
        }
    };
    private final InvWrapper storageHandler = new InvWrapper(items);
    private final FurnaceLogic furnace = new FurnaceLogic(this::setChanged);
    private final IItemHandler[] furnaceHandlers = new IItemHandler[6];

    {
        furnace.setStillValid(p -> function.cookingType() != null && Container.stillValidBlockEntity(this, p));
    }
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

    // ---- function layer ----

    public VoxelFunction function() {
        return function;
    }

    public Container coreContainer() {
        return core;
    }

    public Container storageContainer() {
        return items;
    }

    public FurnaceLogic furnace() {
        return furnace;
    }

    /** Item access for hoppers, pipes and Create funnels, for storage and furnace functions. */
    @Nullable
    public IItemHandler itemHandler(@Nullable Direction side) {
        if (function == VoxelFunction.STORAGE) return storageHandler;
        if (function.cookingType() != null) {
            Direction d = side == null ? Direction.UP : side;
            IItemHandler h = furnaceHandlers[d.ordinal()];
            if (h == null) furnaceHandlers[d.ordinal()] = h = new SidedInvWrapper(furnace.container(), d);
            return h;
        }
        return null;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, VoxelSpaceBlockEntity be) {
        var type = be.function.cookingType();
        if (type != null && level instanceof ServerLevel serverLevel) {
            be.furnace.tick(serverLevel, pos, type);
        }
    }

    /** The name shown on the function's screen: the core block's name. */
    public Component functionTitle() {
        ItemStack stack = core.getItem(0);
        return stack.isEmpty() ? Component.translatable("block.voxelizer.voxel_space") : stack.getHoverName();
    }

    private void onCoreChanged() {
        if (loading) return;
        VoxelFunction next = VoxelFunction.of(core.getItem(0));
        if (next != function) {
            if (function.inventoryGroup() != next.inventoryGroup() && level != null && !level.isClientSide) {
                // Conservation for items too: the old inventory spills out rather than vanishing.
                if (function.inventoryGroup() == VoxelFunction.InventoryGroup.STORAGE) {
                    Containers.dropContents(level, worldPosition, items);
                } else if (function.inventoryGroup() == VoxelFunction.InventoryGroup.FURNACE) {
                    Containers.dropContents(level, worldPosition, furnace.container());
                    furnace.reset();
                }
            }
            function = next;
            if (level != null) {
                level.invalidateCapabilities(worldPosition);
                level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
            }
        }
        setChanged();
    }

    /** Drops the core block and stored items, for when the space is removed. */
    public void dropFunctionContents() {
        if (level == null || level.isClientSide) return;
        Containers.dropContents(level, worldPosition, items);
        Containers.dropContents(level, worldPosition, furnace.container());
        Containers.dropContents(level, worldPosition, core);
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
        if (!core.isEmpty() || !items.isEmpty() || !furnace.isEmpty()) {
            CompoundTag f = new CompoundTag();
            if (!core.getItem(0).isEmpty()) f.put("core", core.getItem(0).save(registries));
            ContainerHelper.saveAllItems(f, items.getItems(), registries);
            if (!furnace.isEmpty()) {
                CompoundTag ft = new CompoundTag();
                furnace.save(ft, registries);
                f.put("furnace", ft);
            }
            tag.put(KEY_FUNCTIONS, f);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        storage.load(tag.getCompound(KEY_VOXELS), registries.lookupOrThrow(Registries.BLOCK));
        CompoundTag f = tag.getCompound(KEY_FUNCTIONS);
        loading = true;
        try {
            core.setItem(0, f.contains("core", Tag.TAG_COMPOUND) ? ItemStack.parseOptional(registries, f.getCompound("core")) : ItemStack.EMPTY);
            items.clearContent();
            ContainerHelper.loadAllItems(f, items.getItems(), registries);
            furnace.load(f.getCompound("furnace"), registries);
        } finally {
            loading = false;
        }
        function = VoxelFunction.of(core.getItem(0));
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
