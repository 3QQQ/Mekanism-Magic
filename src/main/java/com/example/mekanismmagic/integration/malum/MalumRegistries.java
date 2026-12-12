package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.MagicLang;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.block.NativeMachineBlock;
import mekanism.api.Upgrade;
import mekanism.common.content.blocktype.Machine;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registration.impl.BlockDeferredRegister;
import mekanism.common.registration.impl.BlockRegistryObject;
import mekanism.common.registration.impl.ContainerTypeDeferredRegister;
import mekanism.common.registration.impl.ContainerTypeRegistryObject;
import mekanism.common.registration.impl.TileEntityTypeDeferredRegister;
import mekanism.common.registration.impl.TileEntityTypeRegistryObject;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;

/** Stable ids are registered only by the installed, exact-version module. */
public final class MalumRegistries {
    public static final net.neoforged.neoforge.registries.DeferredRegister.Items ITEMS =
            net.neoforged.neoforge.registries.DeferredRegister.createItems(MekanismMagic.MOD_ID);
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.Item> UNCHAINED_TOTEM_ASSEMBLY =
            ITEMS.registerSimpleItem("unchained_totem_assembly", new net.minecraft.world.item.Item.Properties());
    public static final net.neoforged.neoforge.registries.DeferredRegister<team.lodestar.lodestone.systems.worldevent.WorldEventType> WORLD_EVENTS =
            net.neoforged.neoforge.registries.DeferredRegister.create(team.lodestar.lodestone.registry.common.LodestoneWorldEventTypes.WORLD_EVENT_TYPE_REGISTRY, MekanismMagic.MOD_ID);
    public static final net.neoforged.neoforge.registries.DeferredHolder<team.lodestar.lodestone.systems.worldevent.WorldEventType, team.lodestar.lodestone.systems.worldevent.WorldEventType> FOCUSING_SUSPICIOUS_DEVICE =
            WORLD_EVENTS.register("focusing_suspicious_device", id -> new team.lodestar.lodestone.systems.worldevent.WorldEventType(id, FocusingSuspiciousDeviceEvent::new, false));
    public static final BlockDeferredRegister BLOCKS = new BlockDeferredRegister(MekanismMagic.MOD_ID);
    public static final TileEntityTypeDeferredRegister TILES = new TileEntityTypeDeferredRegister(MekanismMagic.MOD_ID);
    public static final ContainerTypeDeferredRegister CONTAINERS = new ContainerTypeDeferredRegister(MekanismMagic.MOD_ID);
    public static final ContainerTypeRegistryObject<SpiritInfusionChamberContainer> SPIRIT_INFUSION_CHAMBER_CONTAINER =
            CONTAINERS.register("spirit_infusion_chamber", SpiritInfusionChamberBlockEntity.class, SpiritInfusionChamberContainer::new);
    public static final Machine<SpiritInfusionChamberBlockEntity> SPIRIT_INFUSION_CHAMBER_TYPE =
            Machine.MachineBuilder.createMachine(MalumRegistries::chamberTile, MagicLang.SPIRIT_INFUSION_CHAMBER)
                    .withGui(() -> SPIRIT_INFUSION_CHAMBER_CONTAINER)
                    .withEnergyConfig(() -> (long) SpiritInfusionChamberBlockEntity.BASE_ENERGY_PER_TICK,
                            () -> SpiritInfusionChamberBlockEntity.ENERGY_CAPACITY)
                    .withSideConfig(TransmissionType.ITEM, TransmissionType.ENERGY)
                    .withSupportedUpgrades(Upgrade.SPEED, Upgrade.ENERGY).build();
    public static final BlockRegistryObject<NativeMachineBlock<SpiritInfusionChamberBlockEntity>, BlockItem> SPIRIT_INFUSION_CHAMBER_BLOCK =
            BLOCKS.register("spirit_infusion_chamber", () -> new NativeMachineBlock<>(SPIRIT_INFUSION_CHAMBER_TYPE,
                    BlockBehaviour.Properties.of().strength(4F).requiresCorrectToolForDrops().noOcclusion()));
    public static final TileEntityTypeRegistryObject<SpiritInfusionChamberBlockEntity> SPIRIT_INFUSION_CHAMBER_TILE =
            TILES.mekBuilder(SPIRIT_INFUSION_CHAMBER_BLOCK, SpiritInfusionChamberBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism.tickServer(level, pos, state, tile)).build();

    public static final ContainerTypeRegistryObject<RunicInscriberContainer> RUNIC_INSCRIBER_CONTAINER =
            CONTAINERS.register("runic_inscriber", RunicInscriberBlockEntity.class, RunicInscriberContainer::new);
    public static final Machine<RunicInscriberBlockEntity> RUNIC_INSCRIBER_TYPE =
            Machine.MachineBuilder.createMachine(MalumRegistries::runicTile, MagicLang.RUNIC_INSCRIBER)
                    .withGui(() -> RUNIC_INSCRIBER_CONTAINER)
                    .withEnergyConfig(() -> (long) RunicInscriberBlockEntity.BASE_ENERGY_PER_TICK, () -> RunicInscriberBlockEntity.ENERGY_CAPACITY)
                    .withSideConfig(TransmissionType.ITEM, TransmissionType.ENERGY)
                    .withSupportedUpgrades(Upgrade.SPEED, Upgrade.ENERGY).build();
    public static final BlockRegistryObject<NativeMachineBlock<RunicInscriberBlockEntity>, BlockItem> RUNIC_INSCRIBER_BLOCK =
            BLOCKS.register("runic_inscriber", () -> new NativeMachineBlock<>(RUNIC_INSCRIBER_TYPE,
                    BlockBehaviour.Properties.of().strength(4F).requiresCorrectToolForDrops().noOcclusion()));
    public static final TileEntityTypeRegistryObject<RunicInscriberBlockEntity> RUNIC_INSCRIBER_TILE =
            TILES.mekBuilder(RUNIC_INSCRIBER_BLOCK, RunicInscriberBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism.tickServer(level, pos, state, tile)).build();

    public static final ContainerTypeRegistryObject<SpiritRepairChamberContainer> SPIRIT_REPAIR_CHAMBER_CONTAINER =
            CONTAINERS.register("spirit_repair_chamber", SpiritRepairChamberBlockEntity.class, SpiritRepairChamberContainer::new);
    public static final Machine<SpiritRepairChamberBlockEntity> SPIRIT_REPAIR_CHAMBER_TYPE =
            Machine.MachineBuilder.createMachine(MalumRegistries::repairTile, MagicLang.SPIRIT_REPAIR_CHAMBER)
                    .withGui(() -> SPIRIT_REPAIR_CHAMBER_CONTAINER)
                    .withEnergyConfig(() -> (long) SpiritRepairChamberBlockEntity.BASE_ENERGY_PER_TICK, () -> SpiritRepairChamberBlockEntity.ENERGY_CAPACITY)
                    .withSideConfig(TransmissionType.ITEM, TransmissionType.ENERGY)
                    .withSupportedUpgrades(Upgrade.SPEED, Upgrade.ENERGY).build();
    public static final BlockRegistryObject<NativeMachineBlock<SpiritRepairChamberBlockEntity>, BlockItem> SPIRIT_REPAIR_CHAMBER_BLOCK =
            BLOCKS.register("spirit_repair_chamber", () -> new NativeMachineBlock<>(SPIRIT_REPAIR_CHAMBER_TYPE,
                    BlockBehaviour.Properties.of().strength(4F).requiresCorrectToolForDrops().noOcclusion()));
    public static final TileEntityTypeRegistryObject<SpiritRepairChamberBlockEntity> SPIRIT_REPAIR_CHAMBER_TILE =
            TILES.mekBuilder(SPIRIT_REPAIR_CHAMBER_BLOCK, SpiritRepairChamberBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism.tickServer(level, pos, state, tile)).build();

    public static final ContainerTypeRegistryObject<SpiritFocusingCrucibleContainer> SPIRIT_FOCUSING_CRUCIBLE_CONTAINER =
            CONTAINERS.register("spirit_focusing_crucible", SpiritFocusingCrucibleBlockEntity.class, SpiritFocusingCrucibleContainer::new);
    public static final Machine<SpiritFocusingCrucibleBlockEntity> SPIRIT_FOCUSING_CRUCIBLE_TYPE =
            Machine.MachineBuilder.createMachine(MalumRegistries::focusingTile, MagicLang.SPIRIT_FOCUSING_CRUCIBLE)
                    .withGui(() -> SPIRIT_FOCUSING_CRUCIBLE_CONTAINER)
                    .withEnergyConfig(() -> (long) SpiritFocusingCrucibleBlockEntity.BASE_ENERGY_PER_TICK, () -> SpiritFocusingCrucibleBlockEntity.ENERGY_CAPACITY)
                    .withSideConfig(TransmissionType.ITEM, TransmissionType.ENERGY)
                    .withSupportedUpgrades(Upgrade.SPEED, Upgrade.ENERGY).build();
    public static final BlockRegistryObject<NativeMachineBlock<SpiritFocusingCrucibleBlockEntity>, BlockItem> SPIRIT_FOCUSING_CRUCIBLE_BLOCK =
            BLOCKS.register("spirit_focusing_crucible", () -> new NativeMachineBlock<>(SPIRIT_FOCUSING_CRUCIBLE_TYPE,
                    BlockBehaviour.Properties.of().strength(4F).requiresCorrectToolForDrops().noOcclusion()));
    public static final TileEntityTypeRegistryObject<SpiritFocusingCrucibleBlockEntity> SPIRIT_FOCUSING_CRUCIBLE_TILE =
            TILES.mekBuilder(SPIRIT_FOCUSING_CRUCIBLE_BLOCK, SpiritFocusingCrucibleBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism.tickServer(level, pos, state, tile)).build();

    public static final ContainerTypeRegistryObject<SoulbindingFurnaceContainer> SOULBINDING_FURNACE_CONTAINER =
            CONTAINERS.register("soulbinding_furnace", SoulbindingFurnaceBlockEntity.class, SoulbindingFurnaceContainer::new);
    public static final Machine<SoulbindingFurnaceBlockEntity> SOULBINDING_FURNACE_TYPE =
            Machine.MachineBuilder.createMachine(MalumRegistries::soulbindingFurnaceTile, MagicLang.SOULBINDING_FURNACE)
                    .withGui(() -> SOULBINDING_FURNACE_CONTAINER)
                    .withEnergyConfig(() -> (long) SoulbindingFurnaceBlockEntity.BASE_ENERGY_PER_TICK, () -> MalumWorldMachineBlockEntity.ENERGY_CAPACITY)
                    .withSideConfig(TransmissionType.ITEM, TransmissionType.ENERGY)
                    .withSupportedUpgrades(Upgrade.ENERGY).build();
    public static final BlockRegistryObject<NativeMachineBlock<SoulbindingFurnaceBlockEntity>, BlockItem> SOULBINDING_FURNACE_BLOCK =
            BLOCKS.register("soulbinding_furnace", () -> new NativeMachineBlock<>(SOULBINDING_FURNACE_TYPE,
                    BlockBehaviour.Properties.of().strength(4F).requiresCorrectToolForDrops().noOcclusion()));
    public static final TileEntityTypeRegistryObject<SoulbindingFurnaceBlockEntity> SOULBINDING_FURNACE_TILE =
            TILES.mekBuilder(SOULBINDING_FURNACE_BLOCK, SoulbindingFurnaceBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism.tickServer(level, pos, state, tile)).build();
    private static TileEntityTypeRegistryObject<SoulbindingFurnaceBlockEntity> soulbindingFurnaceTile() { return SOULBINDING_FURNACE_TILE; }

    public static final ContainerTypeRegistryObject<UnchainedTransmuterContainer> UNCHAINED_TRANSMUTER_CONTAINER =
            CONTAINERS.register("unchained_transmuter", UnchainedTransmuterBlockEntity.class, UnchainedTransmuterContainer::new);
    public static final Machine<UnchainedTransmuterBlockEntity> UNCHAINED_TRANSMUTER_TYPE =
            Machine.MachineBuilder.createMachine(MalumRegistries::unchainedTransmuterTile, MagicLang.UNCHAINED_TRANSMUTER)
                    .withGui(() -> UNCHAINED_TRANSMUTER_CONTAINER)
                    .withEnergyConfig(() -> (long) UnchainedTransmuterBlockEntity.BASE_ENERGY_PER_TICK, () -> MalumWorldMachineBlockEntity.ENERGY_CAPACITY)
                    .withSideConfig(TransmissionType.ITEM, TransmissionType.ENERGY)
                    .withSupportedUpgrades(Upgrade.ENERGY).build();
    public static final BlockRegistryObject<NativeMachineBlock<UnchainedTransmuterBlockEntity>, BlockItem> UNCHAINED_TRANSMUTER_BLOCK =
            BLOCKS.register("unchained_transmuter", () -> new NativeMachineBlock<>(UNCHAINED_TRANSMUTER_TYPE,
                    BlockBehaviour.Properties.of().strength(4F).requiresCorrectToolForDrops().noOcclusion()));
    public static final TileEntityTypeRegistryObject<UnchainedTransmuterBlockEntity> UNCHAINED_TRANSMUTER_TILE =
            TILES.mekBuilder(UNCHAINED_TRANSMUTER_BLOCK, UnchainedTransmuterBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism.tickServer(level, pos, state, tile)).build();
    private static TileEntityTypeRegistryObject<UnchainedTransmuterBlockEntity> unchainedTransmuterTile() { return UNCHAINED_TRANSMUTER_TILE; }

    public static final ContainerTypeRegistryObject<MiniatureWeepingWellContainer> MINIATURE_WEEPING_WELL_CONTAINER =
            CONTAINERS.register("miniature_weeping_well", MiniatureWeepingWellBlockEntity.class, MiniatureWeepingWellContainer::new);
    public static final Machine<MiniatureWeepingWellBlockEntity> MINIATURE_WEEPING_WELL_TYPE =
            Machine.MachineBuilder.createMachine(MalumRegistries::miniatureWeepingWellTile, MagicLang.MINIATURE_WEEPING_WELL)
                    .withGui(() -> MINIATURE_WEEPING_WELL_CONTAINER)
                    .withEnergyConfig(() -> (long) MiniatureWeepingWellBlockEntity.BASE_ENERGY_PER_TICK, () -> MalumWorldMachineBlockEntity.ENERGY_CAPACITY)
                    .withSideConfig(TransmissionType.ITEM, TransmissionType.ENERGY)
                    .withSupportedUpgrades(Upgrade.ENERGY).build();
    public static final BlockRegistryObject<NativeMachineBlock<MiniatureWeepingWellBlockEntity>, BlockItem> MINIATURE_WEEPING_WELL_BLOCK =
            BLOCKS.register("miniature_weeping_well", () -> new NativeMachineBlock<>(MINIATURE_WEEPING_WELL_TYPE,
                    BlockBehaviour.Properties.of().strength(4F).requiresCorrectToolForDrops().noOcclusion()));
    public static final TileEntityTypeRegistryObject<MiniatureWeepingWellBlockEntity> MINIATURE_WEEPING_WELL_TILE =
            TILES.mekBuilder(MINIATURE_WEEPING_WELL_BLOCK, MiniatureWeepingWellBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism.tickServer(level, pos, state, tile)).build();
    private static TileEntityTypeRegistryObject<MiniatureWeepingWellBlockEntity> miniatureWeepingWellTile() { return MINIATURE_WEEPING_WELL_TILE; }

    public static final ContainerTypeRegistryObject<SpiritRiteEngineContainer> SPIRIT_RITE_ENGINE_CONTAINER =
            CONTAINERS.register("spirit_rite_engine", SpiritRiteEngineBlockEntity.class, SpiritRiteEngineContainer::new);
    public static final Machine<SpiritRiteEngineBlockEntity> SPIRIT_RITE_ENGINE_TYPE =
            Machine.MachineBuilder.createMachine(MalumRegistries::spiritRiteEngineTile, MagicLang.SPIRIT_RITE_ENGINE)
                    .withGui(() -> SPIRIT_RITE_ENGINE_CONTAINER)
                    .withEnergyConfig(() -> (long) SpiritRiteEngineBlockEntity.BASE_ENERGY_PER_TICK, () -> MalumWorldMachineBlockEntity.ENERGY_CAPACITY)
                    .withSideConfig(TransmissionType.ITEM, TransmissionType.ENERGY)
                    .withSupportedUpgrades(Upgrade.ENERGY).build();
    public static final BlockRegistryObject<NativeMachineBlock<SpiritRiteEngineBlockEntity>, BlockItem> SPIRIT_RITE_ENGINE_BLOCK =
            BLOCKS.register("spirit_rite_engine", () -> new NativeMachineBlock<>(SPIRIT_RITE_ENGINE_TYPE,
                    BlockBehaviour.Properties.of().strength(4F).requiresCorrectToolForDrops().noOcclusion()));
    public static final TileEntityTypeRegistryObject<SpiritRiteEngineBlockEntity> SPIRIT_RITE_ENGINE_TILE =
            TILES.mekBuilder(SPIRIT_RITE_ENGINE_BLOCK, SpiritRiteEngineBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism.tickServer(level, pos, state, tile)).build();
    private static TileEntityTypeRegistryObject<SpiritRiteEngineBlockEntity> spiritRiteEngineTile() { return SPIRIT_RITE_ENGINE_TILE; }

    public static final ContainerTypeRegistryObject<SpiritCollectorContainer> SPIRIT_COLLECTOR_CONTAINER =
            CONTAINERS.register("spirit_collector", SpiritCollectorBlockEntity.class, SpiritCollectorContainer::new);
    public static final Machine<SpiritCollectorBlockEntity> SPIRIT_COLLECTOR_TYPE =
            Machine.MachineBuilder.createMachine(MalumRegistries::spiritCollectorTile, MagicLang.SPIRIT_COLLECTOR)
                    .withGui(() -> SPIRIT_COLLECTOR_CONTAINER)
                    .withEnergyConfig(() -> (long) SpiritCollectorBlockEntity.BASE_ENERGY_PER_TICK, () -> MalumWorldMachineBlockEntity.ENERGY_CAPACITY)
                    .withSideConfig(TransmissionType.ITEM, TransmissionType.ENERGY)
                    .withSupportedUpgrades(Upgrade.ENERGY).build();
    public static final BlockRegistryObject<NativeMachineBlock<SpiritCollectorBlockEntity>, BlockItem> SPIRIT_COLLECTOR_BLOCK =
            BLOCKS.register("spirit_collector", () -> new NativeMachineBlock<>(SPIRIT_COLLECTOR_TYPE,
                    BlockBehaviour.Properties.of().strength(4F).requiresCorrectToolForDrops().noOcclusion()));
    public static final TileEntityTypeRegistryObject<SpiritCollectorBlockEntity> SPIRIT_COLLECTOR_TILE =
            TILES.mekBuilder(SPIRIT_COLLECTOR_BLOCK, SpiritCollectorBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism.tickServer(level, pos, state, tile)).build();
    private static TileEntityTypeRegistryObject<SpiritCollectorBlockEntity> spiritCollectorTile() { return SPIRIT_COLLECTOR_TILE; }

    public static final net.neoforged.neoforge.registries.DeferredHolder<team.lodestar.lodestone.systems.worldevent.WorldEventType, team.lodestar.lodestone.systems.worldevent.WorldEventType> RITE_TOTEM_CONVERSION =
            WORLD_EVENTS.register("rite_totem_conversion", id -> new team.lodestar.lodestone.systems.worldevent.WorldEventType(id, RiteTotemConversionEvent::new, false));

    private MalumRegistries() { }
    private static TileEntityTypeRegistryObject<SpiritInfusionChamberBlockEntity> chamberTile() { return SPIRIT_INFUSION_CHAMBER_TILE; }
    private static TileEntityTypeRegistryObject<RunicInscriberBlockEntity> runicTile() { return RUNIC_INSCRIBER_TILE; }
    private static TileEntityTypeRegistryObject<SpiritRepairChamberBlockEntity> repairTile() { return SPIRIT_REPAIR_CHAMBER_TILE; }
    private static TileEntityTypeRegistryObject<SpiritFocusingCrucibleBlockEntity> focusingTile() { return SPIRIT_FOCUSING_CRUCIBLE_TILE; }

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
        BLOCKS.register(bus);
        TILES.register(bus);
        CONTAINERS.register(bus);
        WORLD_EVENTS.register(bus);
    }
}
