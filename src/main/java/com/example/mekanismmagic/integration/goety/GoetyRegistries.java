package com.example.mekanismmagic.integration.goety;

import com.example.mekanismmagic.MagicLang;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.block.NativeMachineBlock;
import com.example.mekanismmagic.integration.common.energy.MagicMachineEnergyProfiles;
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

/** Registers only after the verified Goety integration gate passes. */
public final class GoetyRegistries {
    public static final BlockDeferredRegister BLOCKS = new BlockDeferredRegister(MekanismMagic.MOD_ID);
    public static final TileEntityTypeDeferredRegister TILES = new TileEntityTypeDeferredRegister(MekanismMagic.MOD_ID);
    public static final ContainerTypeDeferredRegister CONTAINERS = new ContainerTypeDeferredRegister(MekanismMagic.MOD_ID);

    public static final ContainerTypeRegistryObject<NecroticFabricatorContainer> NECROTIC_FABRICATOR_CONTAINER =
            CONTAINERS.register("necrotic_fabricator", NecroticFabricatorBlockEntity.class, NecroticFabricatorContainer::new);
    public static final Machine<NecroticFabricatorBlockEntity> NECROTIC_FABRICATOR_TYPE =
            Machine.MachineBuilder.createMachine(GoetyRegistries::necroticFabricatorTile, MagicLang.NECROTIC_FABRICATOR)
                    .withGui(() -> NECROTIC_FABRICATOR_CONTAINER)
                    .withEnergyConfig(() -> (long)NecroticFabricatorBlockEntity.BASE_ENERGY_PER_TICK, () -> NecroticFabricatorBlockEntity.ENERGY_CAPACITY)
                    .withSideConfig(TransmissionType.ITEM, TransmissionType.ENERGY).withSupportedUpgrades(Upgrade.ENERGY).build();
    public static final BlockRegistryObject<NativeMachineBlock<NecroticFabricatorBlockEntity>, BlockItem> NECROTIC_FABRICATOR_BLOCK =
            BLOCKS.register("necrotic_fabricator", () -> new NativeMachineBlock<>(NECROTIC_FABRICATOR_TYPE,
                    BlockBehaviour.Properties.of().strength(4).requiresCorrectToolForDrops().noOcclusion()));
    public static final TileEntityTypeRegistryObject<NecroticFabricatorBlockEntity> NECROTIC_FABRICATOR_TILE =
            TILES.mekBuilder(NECROTIC_FABRICATOR_BLOCK, NecroticFabricatorBlockEntity::new)
                    .serverTicker((level,pos,state,tile) -> mekanism.common.tile.base.TileEntityMekanism.tickServer(level,pos,state,tile)).build();
    public static final ContainerTypeRegistryObject<PulverizationActuatorContainer> PULVERIZATION_ACTUATOR_CONTAINER =
            CONTAINERS.register("pulverization_actuator", PulverizationActuatorBlockEntity.class, PulverizationActuatorContainer::new);
    public static final Machine<PulverizationActuatorBlockEntity> PULVERIZATION_ACTUATOR_TYPE =
            Machine.MachineBuilder.createMachine(GoetyRegistries::pulverizationActuatorTile, MagicLang.PULVERIZATION_ACTUATOR)
                    .withGui(() -> PULVERIZATION_ACTUATOR_CONTAINER)
                    .withEnergyConfig(() -> (long)PulverizationActuatorBlockEntity.BASE_ENERGY_PER_TICK, () -> PulverizationActuatorBlockEntity.ENERGY_CAPACITY)
                    .withSideConfig(TransmissionType.ITEM,TransmissionType.ENERGY).withSupportedUpgrades(Upgrade.ENERGY).build();
    public static final BlockRegistryObject<NativeMachineBlock<PulverizationActuatorBlockEntity>,BlockItem> PULVERIZATION_ACTUATOR_BLOCK =
            BLOCKS.register("pulverization_actuator", () -> new NativeMachineBlock<>(PULVERIZATION_ACTUATOR_TYPE,
                    BlockBehaviour.Properties.of().strength(4).requiresCorrectToolForDrops().noOcclusion()));
    public static final TileEntityTypeRegistryObject<PulverizationActuatorBlockEntity> PULVERIZATION_ACTUATOR_TILE =
            TILES.mekBuilder(PULVERIZATION_ACTUATOR_BLOCK,PulverizationActuatorBlockEntity::new)
                    .serverTicker((level,pos,state,tile)->mekanism.common.tile.base.TileEntityMekanism.tickServer(level,pos,state,tile)).build();
    public static final ContainerTypeRegistryObject<DarkRitualMatrixContainer> DARK_RITUAL_MATRIX_CONTAINER =
            CONTAINERS.register("dark_ritual_matrix",DarkRitualMatrixBlockEntity.class,DarkRitualMatrixContainer::new);
    public static final Machine<DarkRitualMatrixBlockEntity> DARK_RITUAL_MATRIX_TYPE =
            Machine.MachineBuilder.createMachine(GoetyRegistries::darkRitualMatrixTile,MagicLang.DARK_RITUAL_MATRIX)
                    .withGui(()->DARK_RITUAL_MATRIX_CONTAINER)
                    .withEnergyConfig(()->(long)DarkRitualMatrixBlockEntity.BASE_ENERGY_PER_TICK,()->DarkRitualMatrixBlockEntity.ENERGY_CAPACITY)
                    .withSideConfig(TransmissionType.ITEM,TransmissionType.ENERGY,TransmissionType.FLUID).withSupportedUpgrades(Upgrade.ENERGY).build();
    public static final BlockRegistryObject<DarkRitualMatrixBlock,BlockItem> DARK_RITUAL_MATRIX_BLOCK =
            BLOCKS.register("dark_ritual_matrix",()->new DarkRitualMatrixBlock(DARK_RITUAL_MATRIX_TYPE,
                    BlockBehaviour.Properties.of().strength(4).requiresCorrectToolForDrops().noOcclusion()));
    public static final TileEntityTypeRegistryObject<DarkRitualMatrixBlockEntity> DARK_RITUAL_MATRIX_TILE =
            TILES.mekBuilder(DARK_RITUAL_MATRIX_BLOCK,DarkRitualMatrixBlockEntity::new)
                    .serverTicker((level,pos,state,tile)->mekanism.common.tile.base.TileEntityMekanism.tickServer(level,pos,state,tile)).build();

    public static final ContainerTypeRegistryObject<WitchBrewingVatContainer> WITCH_BREWING_VAT_CONTAINER =
            CONTAINERS.register("witch_brewing_vat", WitchBrewingVatBlockEntity.class, WitchBrewingVatContainer::new);
    public static final Machine<WitchBrewingVatBlockEntity> WITCH_BREWING_VAT_TYPE =
            Machine.MachineBuilder.createMachine(GoetyRegistries::witchBrewingVatTile, MagicLang.WITCH_BREWING_VAT)
                    .withGui(() -> WITCH_BREWING_VAT_CONTAINER)
                    .withEnergyConfig(() -> (long)WitchBrewingVatBlockEntity.BASE_ENERGY_PER_TICK, () -> WitchBrewingVatBlockEntity.ENERGY_CAPACITY)
                    .withSideConfig(TransmissionType.ITEM, TransmissionType.ENERGY, TransmissionType.FLUID)
                    .withSupportedUpgrades(Upgrade.ENERGY).build();
    public static final BlockRegistryObject<WitchBrewingVatBlock, BlockItem> WITCH_BREWING_VAT_BLOCK =
            BLOCKS.register("witch_brewing_vat", () -> new WitchBrewingVatBlock(WITCH_BREWING_VAT_TYPE,
                    BlockBehaviour.Properties.of().strength(4).requiresCorrectToolForDrops().noOcclusion()));
    public static final TileEntityTypeRegistryObject<WitchBrewingVatBlockEntity> WITCH_BREWING_VAT_TILE =
            TILES.mekBuilder(WITCH_BREWING_VAT_BLOCK, WitchBrewingVatBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism.tickServer(level, pos, state, tile)).build();

    public static final ContainerTypeRegistryObject<CursedInfusionChamberContainer> CURSED_INFUSION_CHAMBER_CONTAINER =
            CONTAINERS.register("cursed_infusion_chamber", CursedInfusionChamberBlockEntity.class,
                    CursedInfusionChamberContainer::new);
    public static final Machine<CursedInfusionChamberBlockEntity> CURSED_INFUSION_CHAMBER_TYPE =
            Machine.MachineBuilder.createMachine(GoetyRegistries::cursedInfusionTile, MagicLang.CURSED_INFUSION_CHAMBER)
                    .withGui(() -> CURSED_INFUSION_CHAMBER_CONTAINER)
                    .withEnergyConfig(() -> (long) MagicMachineEnergyProfiles.MATERIAL_PROCESSING, () -> 2_000_000L)
                    .withSideConfig(TransmissionType.ITEM, TransmissionType.ENERGY)
                    .withSupportedUpgrades(Upgrade.SPEED, Upgrade.ENERGY)
                    .build();
    public static final BlockRegistryObject<NativeMachineBlock<CursedInfusionChamberBlockEntity>, BlockItem>
            CURSED_INFUSION_CHAMBER_BLOCK = BLOCKS.register("cursed_infusion_chamber",
            () -> new NativeMachineBlock<>(CURSED_INFUSION_CHAMBER_TYPE, BlockBehaviour.Properties.of()
                    .strength(4.0F).requiresCorrectToolForDrops().noOcclusion()));
    public static final TileEntityTypeRegistryObject<CursedInfusionChamberBlockEntity> CURSED_INFUSION_CHAMBER_TILE =
            TILES.mekBuilder(CURSED_INFUSION_CHAMBER_BLOCK, CursedInfusionChamberBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism
                            .tickServer(level, pos, state, tile)).build();

    public static final ContainerTypeRegistryObject<GrimInfusionChamberContainer> GRIM_INFUSION_CHAMBER_CONTAINER =
            CONTAINERS.register("grim_infusion_chamber", GrimInfusionChamberBlockEntity.class, GrimInfusionChamberContainer::new);
    public static final Machine<GrimInfusionChamberBlockEntity> GRIM_INFUSION_CHAMBER_TYPE =
            Machine.MachineBuilder.createMachine(GoetyRegistries::grimInfusionTile, MagicLang.GRIM_INFUSION_CHAMBER)
                    .withGui(() -> GRIM_INFUSION_CHAMBER_CONTAINER)
                    .withEnergyConfig(() -> (long) GrimInfusionChamberBlockEntity.BASE_ENERGY_PER_LANE,
                            () -> GrimInfusionChamberBlockEntity.ENERGY_CAPACITY)
                    .withSideConfig(TransmissionType.ITEM, TransmissionType.ENERGY)
                    .withSupportedUpgrades(Upgrade.SPEED, Upgrade.ENERGY).build();
    public static final BlockRegistryObject<NativeMachineBlock<GrimInfusionChamberBlockEntity>, BlockItem>
            GRIM_INFUSION_CHAMBER_BLOCK = BLOCKS.register("grim_infusion_chamber",
            () -> new NativeMachineBlock<>(GRIM_INFUSION_CHAMBER_TYPE, BlockBehaviour.Properties.of()
                    .strength(4.0F).requiresCorrectToolForDrops().noOcclusion()));
    public static final TileEntityTypeRegistryObject<GrimInfusionChamberBlockEntity> GRIM_INFUSION_CHAMBER_TILE =
            TILES.mekBuilder(GRIM_INFUSION_CHAMBER_BLOCK, GrimInfusionChamberBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism
                            .tickServer(level, pos, state, tile)).build();

    public static final ContainerTypeRegistryObject<SoulAbsorptionChamberContainer> SOUL_ABSORPTION_CHAMBER_CONTAINER =
            CONTAINERS.register("soul_absorption_chamber", SoulAbsorptionChamberBlockEntity.class, SoulAbsorptionChamberContainer::new);
    public static final Machine<SoulAbsorptionChamberBlockEntity> SOUL_ABSORPTION_CHAMBER_TYPE =
            Machine.MachineBuilder.createMachine(GoetyRegistries::soulAbsorptionTile, MagicLang.SOUL_ABSORPTION_CHAMBER)
                    .withGui(() -> SOUL_ABSORPTION_CHAMBER_CONTAINER)
                    .withEnergyConfig(() -> (long) SoulAbsorptionChamberBlockEntity.BASE_ENERGY_PER_TICK,
                            () -> SoulAbsorptionChamberBlockEntity.ENERGY_CAPACITY)
                    .withSideConfig(TransmissionType.ITEM, TransmissionType.ENERGY)
                    .withSupportedUpgrades(Upgrade.ENERGY).build();
    public static final BlockRegistryObject<NativeMachineBlock<SoulAbsorptionChamberBlockEntity>, BlockItem>
            SOUL_ABSORPTION_CHAMBER_BLOCK = BLOCKS.register("soul_absorption_chamber",
            () -> new NativeMachineBlock<>(SOUL_ABSORPTION_CHAMBER_TYPE, BlockBehaviour.Properties.of()
                    .strength(4.0F).requiresCorrectToolForDrops().noOcclusion()));
    public static final TileEntityTypeRegistryObject<SoulAbsorptionChamberBlockEntity> SOUL_ABSORPTION_CHAMBER_TILE =
            TILES.mekBuilder(SOUL_ABSORPTION_CHAMBER_BLOCK, SoulAbsorptionChamberBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism
                            .tickServer(level, pos, state, tile)).build();

    public static final ContainerTypeRegistryObject<SoulMendingChamberContainer> SOUL_MENDING_CHAMBER_CONTAINER =
            CONTAINERS.register("soul_mending_chamber", SoulMendingChamberBlockEntity.class, SoulMendingChamberContainer::new);
    public static final Machine<SoulMendingChamberBlockEntity> SOUL_MENDING_CHAMBER_TYPE =
            Machine.MachineBuilder.createMachine(GoetyRegistries::soulMendingTile, MagicLang.SOUL_MENDING_CHAMBER)
                    .withGui(() -> SOUL_MENDING_CHAMBER_CONTAINER)
                    .withEnergyConfig(() -> (long) SoulMendingChamberBlockEntity.BASE_ENERGY_PER_STEP,
                            () -> SoulMendingChamberBlockEntity.ENERGY_CAPACITY)
                    .withSideConfig(TransmissionType.ITEM, TransmissionType.ENERGY)
                    .withSupportedUpgrades(Upgrade.ENERGY).build();
    public static final BlockRegistryObject<NativeMachineBlock<SoulMendingChamberBlockEntity>, BlockItem>
            SOUL_MENDING_CHAMBER_BLOCK = BLOCKS.register("soul_mending_chamber",
            () -> new NativeMachineBlock<>(SOUL_MENDING_CHAMBER_TYPE, BlockBehaviour.Properties.of()
                    .strength(4.0F).requiresCorrectToolForDrops().noOcclusion()));
    public static final TileEntityTypeRegistryObject<SoulMendingChamberBlockEntity> SOUL_MENDING_CHAMBER_TILE =
            TILES.mekBuilder(SOUL_MENDING_CHAMBER_BLOCK, SoulMendingChamberBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism
                            .tickServer(level, pos, state, tile)).build();

    private GoetyRegistries() { }
    private static TileEntityTypeRegistryObject<NecroticFabricatorBlockEntity> necroticFabricatorTile(){return NECROTIC_FABRICATOR_TILE;}
    private static TileEntityTypeRegistryObject<PulverizationActuatorBlockEntity> pulverizationActuatorTile(){return PULVERIZATION_ACTUATOR_TILE;}
    private static TileEntityTypeRegistryObject<DarkRitualMatrixBlockEntity> darkRitualMatrixTile(){return DARK_RITUAL_MATRIX_TILE;}
    private static TileEntityTypeRegistryObject<WitchBrewingVatBlockEntity> witchBrewingVatTile() { return WITCH_BREWING_VAT_TILE; }
    private static TileEntityTypeRegistryObject<CursedInfusionChamberBlockEntity> cursedInfusionTile() {
        return CURSED_INFUSION_CHAMBER_TILE;
    }
    private static TileEntityTypeRegistryObject<GrimInfusionChamberBlockEntity> grimInfusionTile() {
        return GRIM_INFUSION_CHAMBER_TILE;
    }
    private static TileEntityTypeRegistryObject<SoulAbsorptionChamberBlockEntity> soulAbsorptionTile() {
        return SOUL_ABSORPTION_CHAMBER_TILE;
    }
    private static TileEntityTypeRegistryObject<SoulMendingChamberBlockEntity> soulMendingTile() {
        return SOUL_MENDING_CHAMBER_TILE;
    }

    public static void register(IEventBus modBus) {
        DarkRitualStructureModules.register(modBus);
        BLOCKS.register(modBus);
        TILES.register(modBus);
        CONTAINERS.register(modBus);
    }
}
