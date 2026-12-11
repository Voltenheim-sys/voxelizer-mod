package com.voxelizer.function;

import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Furnace, smoker and blast furnace behaviour for a voxel space. A copy of vanilla's furnace
 * tick (the vanilla block entity can't be reused: it rewrites its own block state to show the
 * flame, which would replace the voxel space). Experience is dropped as orbs when each item
 * finishes cooking, since vanilla's result slot only pays out for vanilla furnaces.
 */
public final class FurnaceLogic {
    public static final int INPUT = 0, FUEL = 1, RESULT = 2;
    private static final int[] SLOTS_UP = {INPUT};
    private static final int[] SLOTS_DOWN = {RESULT, FUEL};
    private static final int[] SLOTS_SIDE = {FUEL};

    private final Runnable onChanged;
    private final Inventory inventory = new Inventory();
    private int litTime, litDuration, cookingProgress, cookingTotalTime;
    private float pendingXp;
    @Nullable
    private RecipeType<? extends AbstractCookingRecipe> checkType;
    @Nullable
    private RecipeManager.CachedCheck<SingleRecipeInput, ? extends AbstractCookingRecipe> quickCheck;
    /** Asked by the inventory whether a player may still use it. */
    private java.util.function.Predicate<Player> stillValid = p -> true;

    public final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> litTime;
                case 1 -> litDuration;
                case 2 -> cookingProgress;
                case 3 -> cookingTotalTime;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            switch (index) {
                case 0 -> litTime = value;
                case 1 -> litDuration = value;
                case 2 -> cookingProgress = value;
                case 3 -> cookingTotalTime = value;
                default -> { }
            }
        }

        @Override
        public int getCount() {
            return 4;
        }
    };

    public FurnaceLogic(Runnable onChanged) {
        this.onChanged = onChanged;
    }

    public void setStillValid(java.util.function.Predicate<Player> rule) {
        this.stillValid = rule;
    }

    public WorldlyContainer container() {
        return inventory;
    }

    public boolean isLit() {
        return litTime > 0;
    }

    /** Fuel value for this furnace kind, NeoForge-aware (modded fuels, per-type burn times). */
    private static int burnTime(ItemStack fuel, RecipeType<? extends AbstractCookingRecipe> type) {
        return fuel.isEmpty() ? 0 : fuel.getBurnTime(type);
    }

    public void tick(ServerLevel level, net.minecraft.core.BlockPos pos, RecipeType<? extends AbstractCookingRecipe> type) {
        if (type != checkType) {
            checkType = type;
            quickCheck = RecipeManager.createCheck(type);
        }
        NonNullList<ItemStack> items = inventory.getItems();
        boolean changed = false;
        if (isLit()) litTime--;

        ItemStack fuel = items.get(FUEL);
        ItemStack input = items.get(INPUT);
        boolean hasInput = !input.isEmpty();
        boolean hasFuel = !fuel.isEmpty();
        if (isLit() || hasFuel && hasInput) {
            RecipeHolder<? extends AbstractCookingRecipe> recipe = hasInput
                    ? quickCheck.getRecipeFor(new SingleRecipeInput(input), level).orElse(null)
                    : null;
            int max = inventory.getMaxStackSize();
            if (!isLit() && canBurn(level.registryAccess(), recipe, items, max)) {
                litTime = burnTime(fuel, type);
                litDuration = litTime;
                if (isLit()) {
                    changed = true;
                    if (fuel.hasCraftingRemainingItem()) {
                        items.set(FUEL, fuel.getCraftingRemainingItem());
                    } else if (hasFuel) {
                        fuel.shrink(1);
                        if (fuel.isEmpty()) items.set(FUEL, fuel.getCraftingRemainingItem());
                    }
                }
            }
            if (isLit() && canBurn(level.registryAccess(), recipe, items, max)) {
                if (cookingTotalTime <= 0) cookingTotalTime = cookTime(level, input);
                cookingProgress++;
                if (cookingProgress >= cookingTotalTime) {
                    cookingProgress = 0;
                    cookingTotalTime = cookTime(level, items.get(INPUT));
                    if (burn(level.registryAccess(), recipe, items, max)) {
                        pendingXp += recipe.value().getExperience();
                        int whole = Mth.floor(pendingXp);
                        if (whole > 0) {
                            pendingXp -= whole;
                            ExperienceOrb.award(level, Vec3.atCenterOf(pos), whole);
                        }
                    }
                    changed = true;
                }
            } else {
                cookingProgress = 0;
            }
        } else if (!isLit() && cookingProgress > 0) {
            cookingProgress = Mth.clamp(cookingProgress - 2, 0, cookingTotalTime);
        }
        if (changed) onChanged.run();
    }

    private int cookTime(Level level, ItemStack input) {
        if (input.isEmpty() || quickCheck == null) return 200;
        return quickCheck.getRecipeFor(new SingleRecipeInput(input), level)
                .map(r -> r.value().getCookingTime()).orElse(200);
    }

    private static boolean canBurn(RegistryAccess access, @Nullable RecipeHolder<? extends AbstractCookingRecipe> recipe,
                                   NonNullList<ItemStack> items, int max) {
        if (items.get(INPUT).isEmpty() || recipe == null) return false;
        ItemStack result = recipe.value().assemble(new SingleRecipeInput(items.get(INPUT)), access);
        if (result.isEmpty()) return false;
        ItemStack out = items.get(RESULT);
        if (out.isEmpty()) return true;
        if (!ItemStack.isSameItemSameComponents(out, result)) return false;
        int total = out.getCount() + result.getCount();
        return total <= max && total <= out.getMaxStackSize();
    }

    private static boolean burn(RegistryAccess access, @Nullable RecipeHolder<? extends AbstractCookingRecipe> recipe,
                                NonNullList<ItemStack> items, int max) {
        if (!canBurn(access, recipe, items, max)) return false;
        ItemStack input = items.get(INPUT);
        ItemStack result = recipe.value().assemble(new SingleRecipeInput(input), access);
        ItemStack out = items.get(RESULT);
        if (out.isEmpty()) items.set(RESULT, result.copy());
        else out.grow(result.getCount());
        if (input.is(Items.WET_SPONGE.asItem()) && !items.get(FUEL).isEmpty() && items.get(FUEL).is(Items.BUCKET)) {
            items.set(FUEL, new ItemStack(Items.WATER_BUCKET));
        }
        input.shrink(1);
        return true;
    }

    public void save(CompoundTag tag, HolderLookup.Provider registries) {
        ContainerHelper.saveAllItems(tag, inventory.getItems(), registries);
        tag.putInt("lit_time", litTime);
        tag.putInt("lit_duration", litDuration);
        tag.putInt("cooking_progress", cookingProgress);
        tag.putInt("cooking_total", cookingTotalTime);
        tag.putFloat("xp", pendingXp);
    }

    public void load(CompoundTag tag, HolderLookup.Provider registries) {
        inventory.clearContent();
        ContainerHelper.loadAllItems(tag, inventory.getItems(), registries);
        litTime = tag.getInt("lit_time");
        litDuration = tag.getInt("lit_duration");
        cookingProgress = tag.getInt("cooking_progress");
        cookingTotalTime = tag.getInt("cooking_total");
        pendingXp = tag.getFloat("xp");
    }

    public boolean isEmpty() {
        return inventory.isEmpty() && litTime == 0 && cookingProgress == 0;
    }

    /** Clears everything (after the contents were dropped). */
    public void reset() {
        inventory.clearContent();
        litTime = litDuration = cookingProgress = cookingTotalTime = 0;
    }

    /** The 3-slot furnace inventory, sided like vanilla: input on top, fuel on the sides, output below. */
    private final class Inventory extends SimpleContainer implements WorldlyContainer {
        Inventory() {
            super(3);
        }

        @Override
        public void setChanged() {
            super.setChanged();
            onChanged.run();
        }

        @Override
        public boolean stillValid(Player player) {
            return stillValid.test(player);
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            ItemStack old = getItem(slot);
            boolean same = !stack.isEmpty() && ItemStack.isSameItemSameComponents(old, stack);
            super.setItem(slot, stack);
            if (slot == INPUT && !same) {
                cookingTotalTime = 0; // recomputed on the next tick from the new recipe
                cookingProgress = 0;
            }
        }

        @Override
        public boolean canPlaceItem(int slot, ItemStack stack) {
            if (slot == RESULT) return false;
            if (slot == FUEL) {
                RecipeType<? extends AbstractCookingRecipe> type = checkType != null ? checkType : RecipeType.SMELTING;
                return burnTime(stack, type) > 0 || stack.is(Items.BUCKET) && !getItem(FUEL).is(Items.BUCKET);
            }
            return true;
        }

        @Override
        public int[] getSlotsForFace(Direction side) {
            return side == Direction.DOWN ? SLOTS_DOWN : side == Direction.UP ? SLOTS_UP : SLOTS_SIDE;
        }

        @Override
        public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) {
            return canPlaceItem(slot, stack);
        }

        @Override
        public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
            return side != Direction.DOWN || slot != FUEL || stack.is(Items.WATER_BUCKET) || stack.is(Items.BUCKET);
        }
    }
}
