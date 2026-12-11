package com.voxelizer.registry;

import com.voxelizer.VoxelizerMod;
import com.voxelizer.menu.FunctionCoreMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, VoxelizerMod.MODID);

    public static final DeferredHolder<MenuType<?>, MenuType<FunctionCoreMenu>> FUNCTION_CORE =
            MENUS.register("function_core", () -> IMenuTypeExtension.create(FunctionCoreMenu::new));

    private ModMenus() {}
}
