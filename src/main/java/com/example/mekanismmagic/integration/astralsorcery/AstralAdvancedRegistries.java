package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.block.NativeMachineBlock;
import mekanism.api.Upgrade;
import mekanism.common.content.blocktype.Machine;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registration.impl.*;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;

/** New advanced workstations only; historical four-machine registry is unchanged. */
public final class AstralAdvancedRegistries {
    public static final BlockDeferredRegister BLOCKS = new BlockDeferredRegister(MekanismMagic.MOD_ID);
    public static final TileEntityTypeDeferredRegister TILES = new TileEntityTypeDeferredRegister(MekanismMagic.MOD_ID);
    public static final ContainerTypeDeferredRegister CONTAINERS = new ContainerTypeDeferredRegister(MekanismMagic.MOD_ID);

    public static final ContainerTypeRegistryObject<AstralAdvancedMachineContainer> ILLUMINATION_ALTAR_ASSEMBLER_CONTAINER =
            CONTAINERS.register("illumination_altar_assembler", AstralAdvancedMachineBlockEntity.class, AstralAdvancedMachineContainer::new);
    public static final Machine<AstralAdvancedMachineBlockEntity> ILLUMINATION_ALTAR_ASSEMBLER_TYPE =
            type(AstralAdvancedMachineKind.ILLUMINATION_ALTAR_ASSEMBLER);
    public static final BlockRegistryObject<NativeMachineBlock<AstralAdvancedMachineBlockEntity>, BlockItem> ILLUMINATION_ALTAR_ASSEMBLER_BLOCK =
            BLOCKS.register("illumination_altar_assembler", () -> new NativeMachineBlock<>(ILLUMINATION_ALTAR_ASSEMBLER_TYPE, properties()));
    public static final TileEntityTypeRegistryObject<AstralAdvancedMachineBlockEntity> ILLUMINATION_ALTAR_ASSEMBLER_TILE =
            TILES.mekBuilder(ILLUMINATION_ALTAR_ASSEMBLER_BLOCK, AstralAdvancedMachineBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism.tickServer(level, pos, state, tile)).build();

    public static final ContainerTypeRegistryObject<AstralAdvancedMachineContainer> RESONANCE_ALTAR_ASSEMBLER_CONTAINER =
            CONTAINERS.register("resonance_altar_assembler", AstralAdvancedMachineBlockEntity.class, AstralAdvancedMachineContainer::new);
    public static final Machine<AstralAdvancedMachineBlockEntity> RESONANCE_ALTAR_ASSEMBLER_TYPE =
            type(AstralAdvancedMachineKind.RESONANCE_ALTAR_ASSEMBLER);
    public static final BlockRegistryObject<NativeMachineBlock<AstralAdvancedMachineBlockEntity>, BlockItem> RESONANCE_ALTAR_ASSEMBLER_BLOCK =
            BLOCKS.register("resonance_altar_assembler", () -> new NativeMachineBlock<>(RESONANCE_ALTAR_ASSEMBLER_TYPE, properties()));
    public static final TileEntityTypeRegistryObject<AstralAdvancedMachineBlockEntity> RESONANCE_ALTAR_ASSEMBLER_TILE =
            TILES.mekBuilder(RESONANCE_ALTAR_ASSEMBLER_BLOCK, AstralAdvancedMachineBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism.tickServer(level, pos, state, tile)).build();

    public static final ContainerTypeRegistryObject<AstralAdvancedMachineContainer> LUMINANCE_ALTAR_ASSEMBLER_CONTAINER =
            CONTAINERS.register("luminance_altar_assembler", AstralAdvancedMachineBlockEntity.class, AstralAdvancedMachineContainer::new);
    public static final Machine<AstralAdvancedMachineBlockEntity> LUMINANCE_ALTAR_ASSEMBLER_TYPE =
            type(AstralAdvancedMachineKind.LUMINANCE_ALTAR_ASSEMBLER);
    public static final BlockRegistryObject<NativeMachineBlock<AstralAdvancedMachineBlockEntity>, BlockItem> LUMINANCE_ALTAR_ASSEMBLER_BLOCK =
            BLOCKS.register("luminance_altar_assembler", () -> new NativeMachineBlock<>(LUMINANCE_ALTAR_ASSEMBLER_TYPE, properties()));
    public static final TileEntityTypeRegistryObject<AstralAdvancedMachineBlockEntity> LUMINANCE_ALTAR_ASSEMBLER_TILE =
            TILES.mekBuilder(LUMINANCE_ALTAR_ASSEMBLER_BLOCK, AstralAdvancedMachineBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism.tickServer(level, pos, state, tile)).build();

    public static final ContainerTypeRegistryObject<AstralAdvancedMachineContainer> RADIANCE_ALTAR_ASSEMBLER_CONTAINER =
            CONTAINERS.register("radiance_altar_assembler", AstralAdvancedMachineBlockEntity.class, AstralAdvancedMachineContainer::new);
    public static final Machine<AstralAdvancedMachineBlockEntity> RADIANCE_ALTAR_ASSEMBLER_TYPE =
            type(AstralAdvancedMachineKind.RADIANCE_ALTAR_ASSEMBLER);
    public static final BlockRegistryObject<NativeMachineBlock<AstralAdvancedMachineBlockEntity>, BlockItem> RADIANCE_ALTAR_ASSEMBLER_BLOCK =
            BLOCKS.register("radiance_altar_assembler", () -> new NativeMachineBlock<>(RADIANCE_ALTAR_ASSEMBLER_TYPE, properties()));
    public static final TileEntityTypeRegistryObject<AstralAdvancedMachineBlockEntity> RADIANCE_ALTAR_ASSEMBLER_TILE =
            TILES.mekBuilder(RADIANCE_ALTAR_ASSEMBLER_BLOCK, AstralAdvancedMachineBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism.tickServer(level, pos, state, tile)).build();

    public static final ContainerTypeRegistryObject<AstralAdvancedMachineContainer> FOCAL_TRANSMUTER_CONTAINER =
            CONTAINERS.register("focal_transmuter", AstralAdvancedMachineBlockEntity.class, AstralAdvancedMachineContainer::new);
    public static final Machine<AstralAdvancedMachineBlockEntity> FOCAL_TRANSMUTER_TYPE =
            type(AstralAdvancedMachineKind.FOCAL_TRANSMUTER);
    public static final BlockRegistryObject<NativeMachineBlock<AstralAdvancedMachineBlockEntity>, BlockItem> FOCAL_TRANSMUTER_BLOCK =
            BLOCKS.register("focal_transmuter", () -> new NativeMachineBlock<>(FOCAL_TRANSMUTER_TYPE, properties()));
    public static final TileEntityTypeRegistryObject<AstralAdvancedMachineBlockEntity> FOCAL_TRANSMUTER_TILE =
            TILES.mekBuilder(FOCAL_TRANSMUTER_BLOCK, AstralAdvancedMachineBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism.tickServer(level, pos, state, tile)).build();

    public static final ContainerTypeRegistryObject<AstralAdvancedMachineContainer> FOCAL_COMBINER_CONTAINER =
            CONTAINERS.register("focal_combiner", AstralAdvancedMachineBlockEntity.class, AstralAdvancedMachineContainer::new);
    public static final Machine<AstralAdvancedMachineBlockEntity> FOCAL_COMBINER_TYPE =
            type(AstralAdvancedMachineKind.FOCAL_COMBINER);
    public static final BlockRegistryObject<NativeMachineBlock<AstralAdvancedMachineBlockEntity>, BlockItem> FOCAL_COMBINER_BLOCK =
            BLOCKS.register("focal_combiner", () -> new NativeMachineBlock<>(FOCAL_COMBINER_TYPE, properties()));
    public static final TileEntityTypeRegistryObject<AstralAdvancedMachineBlockEntity> FOCAL_COMBINER_TILE =
            TILES.mekBuilder(FOCAL_COMBINER_BLOCK, AstralAdvancedMachineBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism.tickServer(level, pos, state, tile)).build();

    public static final ContainerTypeRegistryObject<AstralAdvancedMachineContainer> LUMEN_GENERATOR_CONTAINER =
            CONTAINERS.register("lumen_generator", AstralAdvancedMachineBlockEntity.class, AstralAdvancedMachineContainer::new);
    public static final Machine<AstralAdvancedMachineBlockEntity> LUMEN_GENERATOR_TYPE =
            type(AstralAdvancedMachineKind.LUMEN_GENERATOR);
    public static final BlockRegistryObject<NativeMachineBlock<AstralAdvancedMachineBlockEntity>, BlockItem> LUMEN_GENERATOR_BLOCK =
            BLOCKS.register("lumen_generator", () -> new NativeMachineBlock<>(LUMEN_GENERATOR_TYPE, properties()));
    public static final TileEntityTypeRegistryObject<AstralAdvancedMachineBlockEntity> LUMEN_GENERATOR_TILE =
            TILES.mekBuilder(LUMEN_GENERATOR_BLOCK, AstralAdvancedMachineBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism.tickServer(level, pos, state, tile)).build();

    public static final ContainerTypeRegistryObject<AstralAdvancedMachineContainer> LUMEN_ALCHEMY_FURNACE_CONTAINER =
            CONTAINERS.register("lumen_alchemy_furnace", AstralAdvancedMachineBlockEntity.class, AstralAdvancedMachineContainer::new);
    public static final Machine<AstralAdvancedMachineBlockEntity> LUMEN_ALCHEMY_FURNACE_TYPE =
            type(AstralAdvancedMachineKind.LUMEN_ALCHEMY_FURNACE);
    public static final BlockRegistryObject<NativeMachineBlock<AstralAdvancedMachineBlockEntity>, BlockItem> LUMEN_ALCHEMY_FURNACE_BLOCK =
            BLOCKS.register("lumen_alchemy_furnace", () -> new NativeMachineBlock<>(LUMEN_ALCHEMY_FURNACE_TYPE, properties()));
    public static final TileEntityTypeRegistryObject<AstralAdvancedMachineBlockEntity> LUMEN_ALCHEMY_FURNACE_TILE =
            TILES.mekBuilder(LUMEN_ALCHEMY_FURNACE_BLOCK, AstralAdvancedMachineBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism.tickServer(level, pos, state, tile)).build();

    public static final ContainerTypeRegistryObject<AstralAdvancedMachineContainer> LUMEN_CRYSTALLIZATION_CHAMBER_CONTAINER =
            CONTAINERS.register("lumen_crystallization_chamber", AstralAdvancedMachineBlockEntity.class, AstralAdvancedMachineContainer::new);
    public static final Machine<AstralAdvancedMachineBlockEntity> LUMEN_CRYSTALLIZATION_CHAMBER_TYPE =
            type(AstralAdvancedMachineKind.LUMEN_CRYSTALLIZATION_CHAMBER);
    public static final BlockRegistryObject<NativeMachineBlock<AstralAdvancedMachineBlockEntity>, BlockItem> LUMEN_CRYSTALLIZATION_CHAMBER_BLOCK =
            BLOCKS.register("lumen_crystallization_chamber", () -> new NativeMachineBlock<>(LUMEN_CRYSTALLIZATION_CHAMBER_TYPE, properties()));
    public static final TileEntityTypeRegistryObject<AstralAdvancedMachineBlockEntity> LUMEN_CRYSTALLIZATION_CHAMBER_TILE =
            TILES.mekBuilder(LUMEN_CRYSTALLIZATION_CHAMBER_BLOCK, AstralAdvancedMachineBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism.tickServer(level, pos, state, tile)).build();

    public static final ContainerTypeRegistryObject<AstralAdvancedMachineContainer> CELESTIAL_CRYSTAL_CULTIVATOR_CONTAINER =
            CONTAINERS.register("celestial_crystal_cultivator", AstralAdvancedMachineBlockEntity.class, AstralAdvancedMachineContainer::new);
    public static final Machine<AstralAdvancedMachineBlockEntity> CELESTIAL_CRYSTAL_CULTIVATOR_TYPE =
            type(AstralAdvancedMachineKind.CELESTIAL_CRYSTAL_CULTIVATOR);
    public static final BlockRegistryObject<NativeMachineBlock<AstralAdvancedMachineBlockEntity>, BlockItem> CELESTIAL_CRYSTAL_CULTIVATOR_BLOCK =
            BLOCKS.register("celestial_crystal_cultivator", () -> new NativeMachineBlock<>(CELESTIAL_CRYSTAL_CULTIVATOR_TYPE, properties()));
    public static final TileEntityTypeRegistryObject<AstralAdvancedMachineBlockEntity> CELESTIAL_CRYSTAL_CULTIVATOR_TILE =
            TILES.mekBuilder(CELESTIAL_CRYSTAL_CULTIVATOR_BLOCK, AstralAdvancedMachineBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism.tickServer(level, pos, state, tile)).build();

    public static final ContainerTypeRegistryObject<AstralAdvancedMachineContainer> DYNAMISM_GEM_CULTIVATOR_CONTAINER =
            CONTAINERS.register("dynamism_gem_cultivator", AstralAdvancedMachineBlockEntity.class, AstralAdvancedMachineContainer::new);
    public static final Machine<AstralAdvancedMachineBlockEntity> DYNAMISM_GEM_CULTIVATOR_TYPE =
            type(AstralAdvancedMachineKind.DYNAMISM_GEM_CULTIVATOR);
    public static final BlockRegistryObject<NativeMachineBlock<AstralAdvancedMachineBlockEntity>, BlockItem> DYNAMISM_GEM_CULTIVATOR_BLOCK =
            BLOCKS.register("dynamism_gem_cultivator", () -> new NativeMachineBlock<>(DYNAMISM_GEM_CULTIVATOR_TYPE, properties()));
    public static final TileEntityTypeRegistryObject<AstralAdvancedMachineBlockEntity> DYNAMISM_GEM_CULTIVATOR_TILE =
            TILES.mekBuilder(DYNAMISM_GEM_CULTIVATOR_BLOCK, AstralAdvancedMachineBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism.tickServer(level, pos, state, tile)).build();

    public static final ContainerTypeRegistryObject<AstralAdvancedMachineContainer> ITEM_ATTUNEMENT_STATION_CONTAINER =
            CONTAINERS.register("item_attunement_station", AstralAdvancedMachineBlockEntity.class, AstralAdvancedMachineContainer::new);
    public static final Machine<AstralAdvancedMachineBlockEntity> ITEM_ATTUNEMENT_STATION_TYPE =
            type(AstralAdvancedMachineKind.ITEM_ATTUNEMENT_STATION);
    public static final BlockRegistryObject<NativeMachineBlock<AstralAdvancedMachineBlockEntity>, BlockItem> ITEM_ATTUNEMENT_STATION_BLOCK =
            BLOCKS.register("item_attunement_station", () -> new NativeMachineBlock<>(ITEM_ATTUNEMENT_STATION_TYPE, properties()));
    public static final TileEntityTypeRegistryObject<AstralAdvancedMachineBlockEntity> ITEM_ATTUNEMENT_STATION_TILE =
            TILES.mekBuilder(ITEM_ATTUNEMENT_STATION_BLOCK, AstralAdvancedMachineBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism.tickServer(level, pos, state, tile)).build();

    public static final ContainerTypeRegistryObject<AstralAdvancedMachineContainer> STARMETAL_CHISELING_WORKBENCH_CONTAINER =
            CONTAINERS.register("starmetal_chiseling_workbench", AstralAdvancedMachineBlockEntity.class, AstralAdvancedMachineContainer::new);
    public static final Machine<AstralAdvancedMachineBlockEntity> STARMETAL_CHISELING_WORKBENCH_TYPE =
            type(AstralAdvancedMachineKind.STARMETAL_CHISELING_WORKBENCH);
    public static final BlockRegistryObject<NativeMachineBlock<AstralAdvancedMachineBlockEntity>, BlockItem> STARMETAL_CHISELING_WORKBENCH_BLOCK =
            BLOCKS.register("starmetal_chiseling_workbench", () -> new NativeMachineBlock<>(STARMETAL_CHISELING_WORKBENCH_TYPE, properties()));
    public static final TileEntityTypeRegistryObject<AstralAdvancedMachineBlockEntity> STARMETAL_CHISELING_WORKBENCH_TILE =
            TILES.mekBuilder(STARMETAL_CHISELING_WORKBENCH_BLOCK, AstralAdvancedMachineBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism.tickServer(level, pos, state, tile)).build();

    public static final ContainerTypeRegistryObject<AstralAdvancedMachineContainer> TREE_BEACON_HARVESTER_CONTAINER =
            CONTAINERS.register("tree_beacon_harvester", AstralAdvancedMachineBlockEntity.class, AstralAdvancedMachineContainer::new);
    public static final Machine<AstralAdvancedMachineBlockEntity> TREE_BEACON_HARVESTER_TYPE =
            type(AstralAdvancedMachineKind.TREE_BEACON_HARVESTER);
    public static final BlockRegistryObject<NativeMachineBlock<AstralAdvancedMachineBlockEntity>, BlockItem> TREE_BEACON_HARVESTER_BLOCK =
            BLOCKS.register("tree_beacon_harvester", () -> new NativeMachineBlock<>(TREE_BEACON_HARVESTER_TYPE, properties()));
    public static final TileEntityTypeRegistryObject<AstralAdvancedMachineBlockEntity> TREE_BEACON_HARVESTER_TILE =
            TILES.mekBuilder(TREE_BEACON_HARVESTER_BLOCK, AstralAdvancedMachineBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism.tickServer(level, pos, state, tile)).build();

    private AstralAdvancedRegistries() { }
    private static BlockBehaviour.Properties properties() { return BlockBehaviour.Properties.of().strength(4F).requiresCorrectToolForDrops().noOcclusion(); }
    private static Machine<AstralAdvancedMachineBlockEntity> type(AstralAdvancedMachineKind kind) {
        return Machine.MachineBuilder.createMachine(() -> tile(kind), kind)
                .withGui(() -> menu(kind))
                .withEnergyConfig(() -> (long)AstralAdvancedMachineBlockEntity.BASE_ENERGY_PER_TICK,
                        () -> AstralAdvancedMachineBlockEntity.ENERGY_CAPACITY)
                .withSideConfig(kind.hasFluid()
                        ? new TransmissionType[]{TransmissionType.ITEM, TransmissionType.FLUID, TransmissionType.ENERGY}
                        : new TransmissionType[]{TransmissionType.ITEM, TransmissionType.ENERGY})
                .withSupportedUpgrades(Upgrade.ENERGY).build();
    }
    public static BlockRegistryObject<NativeMachineBlock<AstralAdvancedMachineBlockEntity>, BlockItem> block(AstralAdvancedMachineKind kind) {
        return switch (kind) {
            case ILLUMINATION_ALTAR_ASSEMBLER -> ILLUMINATION_ALTAR_ASSEMBLER_BLOCK;
            case RESONANCE_ALTAR_ASSEMBLER -> RESONANCE_ALTAR_ASSEMBLER_BLOCK;
            case LUMINANCE_ALTAR_ASSEMBLER -> LUMINANCE_ALTAR_ASSEMBLER_BLOCK;
            case RADIANCE_ALTAR_ASSEMBLER -> RADIANCE_ALTAR_ASSEMBLER_BLOCK;
            case FOCAL_TRANSMUTER -> FOCAL_TRANSMUTER_BLOCK;
            case FOCAL_COMBINER -> FOCAL_COMBINER_BLOCK;
            case LUMEN_GENERATOR -> LUMEN_GENERATOR_BLOCK;
            case LUMEN_ALCHEMY_FURNACE -> LUMEN_ALCHEMY_FURNACE_BLOCK;
            case LUMEN_CRYSTALLIZATION_CHAMBER -> LUMEN_CRYSTALLIZATION_CHAMBER_BLOCK;
            case CELESTIAL_CRYSTAL_CULTIVATOR -> CELESTIAL_CRYSTAL_CULTIVATOR_BLOCK;
            case DYNAMISM_GEM_CULTIVATOR -> DYNAMISM_GEM_CULTIVATOR_BLOCK;
            case ITEM_ATTUNEMENT_STATION -> ITEM_ATTUNEMENT_STATION_BLOCK;
            case STARMETAL_CHISELING_WORKBENCH -> STARMETAL_CHISELING_WORKBENCH_BLOCK;
            case TREE_BEACON_HARVESTER -> TREE_BEACON_HARVESTER_BLOCK;
        };
    }
    public static TileEntityTypeRegistryObject<AstralAdvancedMachineBlockEntity> tile(AstralAdvancedMachineKind kind) {
        return switch (kind) {
            case ILLUMINATION_ALTAR_ASSEMBLER -> ILLUMINATION_ALTAR_ASSEMBLER_TILE;
            case RESONANCE_ALTAR_ASSEMBLER -> RESONANCE_ALTAR_ASSEMBLER_TILE;
            case LUMINANCE_ALTAR_ASSEMBLER -> LUMINANCE_ALTAR_ASSEMBLER_TILE;
            case RADIANCE_ALTAR_ASSEMBLER -> RADIANCE_ALTAR_ASSEMBLER_TILE;
            case FOCAL_TRANSMUTER -> FOCAL_TRANSMUTER_TILE;
            case FOCAL_COMBINER -> FOCAL_COMBINER_TILE;
            case LUMEN_GENERATOR -> LUMEN_GENERATOR_TILE;
            case LUMEN_ALCHEMY_FURNACE -> LUMEN_ALCHEMY_FURNACE_TILE;
            case LUMEN_CRYSTALLIZATION_CHAMBER -> LUMEN_CRYSTALLIZATION_CHAMBER_TILE;
            case CELESTIAL_CRYSTAL_CULTIVATOR -> CELESTIAL_CRYSTAL_CULTIVATOR_TILE;
            case DYNAMISM_GEM_CULTIVATOR -> DYNAMISM_GEM_CULTIVATOR_TILE;
            case ITEM_ATTUNEMENT_STATION -> ITEM_ATTUNEMENT_STATION_TILE;
            case STARMETAL_CHISELING_WORKBENCH -> STARMETAL_CHISELING_WORKBENCH_TILE;
            case TREE_BEACON_HARVESTER -> TREE_BEACON_HARVESTER_TILE;
        };
    }
    public static ContainerTypeRegistryObject<AstralAdvancedMachineContainer> menu(AstralAdvancedMachineKind kind) {
        return switch (kind) {
            case ILLUMINATION_ALTAR_ASSEMBLER -> ILLUMINATION_ALTAR_ASSEMBLER_CONTAINER;
            case RESONANCE_ALTAR_ASSEMBLER -> RESONANCE_ALTAR_ASSEMBLER_CONTAINER;
            case LUMINANCE_ALTAR_ASSEMBLER -> LUMINANCE_ALTAR_ASSEMBLER_CONTAINER;
            case RADIANCE_ALTAR_ASSEMBLER -> RADIANCE_ALTAR_ASSEMBLER_CONTAINER;
            case FOCAL_TRANSMUTER -> FOCAL_TRANSMUTER_CONTAINER;
            case FOCAL_COMBINER -> FOCAL_COMBINER_CONTAINER;
            case LUMEN_GENERATOR -> LUMEN_GENERATOR_CONTAINER;
            case LUMEN_ALCHEMY_FURNACE -> LUMEN_ALCHEMY_FURNACE_CONTAINER;
            case LUMEN_CRYSTALLIZATION_CHAMBER -> LUMEN_CRYSTALLIZATION_CHAMBER_CONTAINER;
            case CELESTIAL_CRYSTAL_CULTIVATOR -> CELESTIAL_CRYSTAL_CULTIVATOR_CONTAINER;
            case DYNAMISM_GEM_CULTIVATOR -> DYNAMISM_GEM_CULTIVATOR_CONTAINER;
            case ITEM_ATTUNEMENT_STATION -> ITEM_ATTUNEMENT_STATION_CONTAINER;
            case STARMETAL_CHISELING_WORKBENCH -> STARMETAL_CHISELING_WORKBENCH_CONTAINER;
            case TREE_BEACON_HARVESTER -> TREE_BEACON_HARVESTER_CONTAINER;
        };
    }
    public static void register(IEventBus bus) {
        BLOCKS.register(bus); TILES.register(bus); CONTAINERS.register(bus);
        bus.addListener(AstralLumenCapabilities::register);
    }
}
