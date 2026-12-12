package com.example.mekanismmagic.integration.universal.client;

import com.example.mekanismmagic.integration.universal.UniversalMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.universal.UniversalMachineContentModule;
import com.example.mekanismmagic.integration.universal.UniversalMachineRegistries;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

public final class UniversalMachineClient {
    private UniversalMachineClient() { }

    public static void registerScreens(RegisterMenuScreensEvent event) {
        if (UniversalMachineContentModule.isConversionEnabled()) {
            register(event, UniversalMachineRegistries.UNIVERSAL_MAGIC_MACHINE_CONTAINER.get());
        }
        if (UniversalMachineContentModule.isAssemblyEnabled()) {
            register(event, UniversalMachineRegistries.UNIVERSAL_MAGIC_ASSEMBLY_CONTAINER.get());
        }
        if (UniversalMachineContentModule.isRitualEnabled()) {
            register(event, UniversalMachineRegistries.UNIVERSAL_MAGIC_RITUAL_CONTAINER.get());
        }
        if (UniversalMachineContentModule.isMatrixEnabled()) {
            register(event, UniversalMachineRegistries.UNIVERSAL_MAGIC_MATRIX_CONTAINER.get());
        }
    }

    private static <TILE extends UniversalMagicMachineBlockEntity, MENU extends MekanismTileContainer<TILE>>
    void register(RegisterMenuScreensEvent event, MenuType<MENU> menuType) {
        event.<MENU, UniversalMachineScreen<TILE, MENU>>register(menuType, UniversalMachineScreen::new);
    }
}
