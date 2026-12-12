package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.MagicLang;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.block.NativeMachineBlock;
import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.upgrade.MagicUpgrades;
import mekanism.api.Upgrade;
import mekanism.common.content.blocktype.Machine;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registration.impl.BlockDeferredRegister;
import mekanism.common.registration.impl.BlockRegistryObject;
import mekanism.common.registration.impl.ContainerTypeDeferredRegister;
import mekanism.common.registration.impl.ContainerTypeRegistryObject;
import mekanism.common.registration.impl.TileEntityTypeDeferredRegister;
import mekanism.common.registration.impl.TileEntityTypeRegistryObject;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Independent content gates for resource production and item collection. */
public final class UniversalProductionRegistries {
    private static final BlockDeferredRegister RESOURCE_BLOCKS = new BlockDeferredRegister(MekanismMagic.MOD_ID);
    private static final TileEntityTypeDeferredRegister RESOURCE_TILES = new TileEntityTypeDeferredRegister(MekanismMagic.MOD_ID);
    private static final ContainerTypeDeferredRegister RESOURCE_CONTAINERS = new ContainerTypeDeferredRegister(MekanismMagic.MOD_ID);
    private static final BlockDeferredRegister COLLECTOR_BLOCKS = new BlockDeferredRegister(MekanismMagic.MOD_ID);
    private static final TileEntityTypeDeferredRegister COLLECTOR_TILES = new TileEntityTypeDeferredRegister(MekanismMagic.MOD_ID);
    private static final ContainerTypeDeferredRegister COLLECTOR_CONTAINERS = new ContainerTypeDeferredRegister(MekanismMagic.MOD_ID);
    private static final DeferredRegister<DataComponentType<?>> DATA_COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, MekanismMagic.MOD_ID);

    public static final DataComponentType<CustomData> RESOURCE_STATE_COMPONENT =
            DataComponentType.<CustomData>builder().persistent(CustomData.CODEC).build();
    public static final DataComponentType<CustomData> COLLECTOR_STATE_COMPONENT =
            DataComponentType.<CustomData>builder().persistent(CustomData.CODEC).build();

    static {
        DATA_COMPONENTS.register("universal_production_state", () -> RESOURCE_STATE_COMPONENT);
        DATA_COMPONENTS.register("universal_collector_state", () -> COLLECTOR_STATE_COMPONENT);
    }

    public static final ContainerTypeRegistryObject<UniversalMagicResourceContainer> RESOURCE_CONTAINER =
            RESOURCE_CONTAINERS.register("universal_magic_resource", UniversalMagicResourceBlockEntity.class,
                    UniversalMagicResourceContainer::new);
    public static final Machine<UniversalMagicResourceBlockEntity> RESOURCE_TYPE =
            Machine.MachineBuilder.createMachine(UniversalProductionRegistries::resourceTile, MagicLang.UNIVERSAL_MAGIC_RESOURCE)
                    .withGui(() -> RESOURCE_CONTAINER)
                    .withEnergyConfig(() -> (long) UniversalMagicResourceBlockEntity.BASE_ENERGY_PER_TICK,
                            () -> UniversalMagicResourceBlockEntity.ENERGY_CAPACITY)
                    .withSideConfig(TransmissionType.ITEM, TransmissionType.ENERGY)
                    .withSupportedUpgrades(Upgrade.SPEED, Upgrade.ENERGY).build();
    public static final BlockRegistryObject<NativeMachineBlock<UniversalMagicResourceBlockEntity>, BlockItem> RESOURCE_BLOCK =
            RESOURCE_BLOCKS.register("universal_magic_resource", () -> new NativeMachineBlock<>(RESOURCE_TYPE,
                    BlockBehaviour.Properties.of().strength(4F).requiresCorrectToolForDrops()));
    public static final TileEntityTypeRegistryObject<UniversalMagicResourceBlockEntity> RESOURCE_TILE =
            RESOURCE_TILES.mekBuilder(RESOURCE_BLOCK, UniversalMagicResourceBlockEntity::new)
                    .serverTicker(TileEntityMekanism::tickServer).build();

    public static final ContainerTypeRegistryObject<UniversalMagicCollectorContainer> COLLECTOR_CONTAINER =
            COLLECTOR_CONTAINERS.register("universal_magic_collector", UniversalMagicCollectorBlockEntity.class,
                    UniversalMagicCollectorContainer::new);
    public static final Machine<UniversalMagicCollectorBlockEntity> COLLECTOR_TYPE =
            Machine.MachineBuilder.createMachine(UniversalProductionRegistries::collectorTile, MagicLang.UNIVERSAL_MAGIC_COLLECTOR)
                    .withGui(() -> COLLECTOR_CONTAINER)
                    .withEnergyConfig(() -> (long) UniversalMagicCollectorBlockEntity.BASE_ENERGY_PER_TICK,
                            () -> UniversalMagicCollectorBlockEntity.ENERGY_CAPACITY)
                    .withSideConfig(TransmissionType.ITEM, TransmissionType.ENERGY)
                    .withSupportedUpgrades(Upgrade.SPEED, Upgrade.ENERGY).build();
    public static final BlockRegistryObject<NativeMachineBlock<UniversalMagicCollectorBlockEntity>, BlockItem> COLLECTOR_BLOCK =
            COLLECTOR_BLOCKS.register("universal_magic_collector", () -> new NativeMachineBlock<>(COLLECTOR_TYPE,
                    BlockBehaviour.Properties.of().strength(4F).requiresCorrectToolForDrops()));
    public static final TileEntityTypeRegistryObject<UniversalMagicCollectorBlockEntity> COLLECTOR_TILE =
            COLLECTOR_TILES.mekBuilder(COLLECTOR_BLOCK, UniversalMagicCollectorBlockEntity::new)
                    .serverTicker(TileEntityMekanism::tickServer).build();

    private UniversalProductionRegistries() { }

    public static boolean isResourceEnabled() {
        return true;
    }

    public static boolean isCollectorEnabled() {
        return !EarlyMagicSource.collectorPrograms().isEmpty();
    }

    public static boolean isEnabled() {
        return isResourceEnabled() || isCollectorEnabled();
    }

    public static void register(IEventBus modBus) {
        if (isEnabled()) {
            DATA_COMPONENTS.register(modBus);
        }
        if (isResourceEnabled()) {
            RESOURCE_BLOCKS.register(modBus);
            RESOURCE_TILES.register(modBus);
            RESOURCE_CONTAINERS.register(modBus);
        }
        if (isCollectorEnabled()) {
            COLLECTOR_BLOCKS.register(modBus);
            COLLECTOR_TILES.register(modBus);
            COLLECTOR_CONTAINERS.register(modBus);
        }
    }

    private static TileEntityTypeRegistryObject<UniversalMagicResourceBlockEntity> resourceTile() {
        return RESOURCE_TILE;
    }

    private static TileEntityTypeRegistryObject<UniversalMagicCollectorBlockEntity> collectorTile() {
        return COLLECTOR_TILE;
    }
}
