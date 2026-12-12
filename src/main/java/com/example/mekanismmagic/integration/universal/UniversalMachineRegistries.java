package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.MagicLang;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.block.NativeMachineBlock;
import com.mojang.serialization.Codec;
import mekanism.api.Upgrade;
import mekanism.common.block.attribute.AttributeUpgradeable;
import mekanism.common.content.blocktype.Machine;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registration.impl.BlockDeferredRegister;
import mekanism.common.registration.impl.BlockRegistryObject;
import mekanism.common.registration.impl.ContainerTypeDeferredRegister;
import mekanism.common.registration.impl.ContainerTypeRegistryObject;
import mekanism.common.registration.impl.TileEntityTypeDeferredRegister;
import mekanism.common.registration.impl.TileEntityTypeRegistryObject;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Map;

/** Registers the early processing profiles and their common late-game matrix. */
public final class UniversalMachineRegistries {
    public static final BlockDeferredRegister BLOCKS = new BlockDeferredRegister(MekanismMagic.MOD_ID);
    public static final TileEntityTypeDeferredRegister TILES = new TileEntityTypeDeferredRegister(MekanismMagic.MOD_ID);
    public static final ContainerTypeDeferredRegister CONTAINERS = new ContainerTypeDeferredRegister(MekanismMagic.MOD_ID);
    private static final BlockDeferredRegister ASSEMBLY_BLOCKS = new BlockDeferredRegister(MekanismMagic.MOD_ID);
    private static final TileEntityTypeDeferredRegister ASSEMBLY_TILES = new TileEntityTypeDeferredRegister(MekanismMagic.MOD_ID);
    private static final ContainerTypeDeferredRegister ASSEMBLY_CONTAINERS = new ContainerTypeDeferredRegister(MekanismMagic.MOD_ID);
    private static final BlockDeferredRegister RITUAL_BLOCKS = new BlockDeferredRegister(MekanismMagic.MOD_ID);
    private static final TileEntityTypeDeferredRegister RITUAL_TILES = new TileEntityTypeDeferredRegister(MekanismMagic.MOD_ID);
    private static final ContainerTypeDeferredRegister RITUAL_CONTAINERS = new ContainerTypeDeferredRegister(MekanismMagic.MOD_ID);
    private static final BlockDeferredRegister MATRIX_BLOCKS = new BlockDeferredRegister(MekanismMagic.MOD_ID);
    private static final TileEntityTypeDeferredRegister MATRIX_TILES = new TileEntityTypeDeferredRegister(MekanismMagic.MOD_ID);
    private static final ContainerTypeDeferredRegister MATRIX_CONTAINERS = new ContainerTypeDeferredRegister(MekanismMagic.MOD_ID);
    public static final DeferredRegister<DataComponentType<?>> DATA_COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, MekanismMagic.MOD_ID);
    public static final DataComponentType<Integer> SOURCE_COMPONENT = DataComponentType.<Integer>builder()
            .persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT).build();
    public static final DataComponentType<Integer> YIELD_REMAINDER_COMPONENT = DataComponentType.<Integer>builder()
            .persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT).build();
    public static final DataComponentType<Map<ResourceLocation, Integer>> MAGIC_BANK_COMPONENT =
            DataComponentType.<Map<ResourceLocation, Integer>>builder()
                    .persistent(Codec.unboundedMap(ResourceLocation.CODEC, Codec.INT)).build();
    static final DataComponentType<Integer> FORGE_TIER_COMPONENT = DataComponentType.<Integer>builder()
            .persistent(Codec.intRange(1, 5)).networkSynchronized(ByteBufCodecs.VAR_INT).build();
    static final DataComponentType<net.minecraft.world.item.component.CustomData> CLIBANO_RESIDUES_COMPONENT =
            DataComponentType.<net.minecraft.world.item.component.CustomData>builder()
                    .persistent(net.minecraft.world.item.component.CustomData.CODEC).build();
    static final DataComponentType<UniversalPendingOutput> PENDING_OUTPUT_COMPONENT =
            DataComponentType.<UniversalPendingOutput>builder().persistent(UniversalPendingOutput.CODEC)
                    .networkSynchronized(UniversalPendingOutput.STREAM_CODEC).build();
    static final DataComponentType<net.minecraft.world.item.component.CustomData> SELECTION_COMPONENT =
            DataComponentType.<net.minecraft.world.item.component.CustomData>builder()
                    .persistent(net.minecraft.world.item.component.CustomData.CODEC).build();

    static {
        DATA_COMPONENTS.register("universal_fluids", () -> UniversalMachineRegistries.FLUIDS_COMPONENT);
        DATA_COMPONENTS.register("universal_source", () -> SOURCE_COMPONENT);
        DATA_COMPONENTS.register("universal_yield_remainder", () -> YIELD_REMAINDER_COMPONENT);
        DATA_COMPONENTS.register("universal_magic_bank", () -> MAGIC_BANK_COMPONENT);
        DATA_COMPONENTS.register("universal_forge_tier", () -> FORGE_TIER_COMPONENT);
        DATA_COMPONENTS.register("universal_pending_output", () -> PENDING_OUTPUT_COMPONENT);
        DATA_COMPONENTS.register(UniversalProcessResidues.TAG, () -> CLIBANO_RESIDUES_COMPONENT);
        DATA_COMPONENTS.register("universal_selection", () -> SELECTION_COMPONENT);
    }

    public static final DataComponentType<net.minecraft.world.item.component.CustomData> FLUIDS_COMPONENT =
            DataComponentType.<net.minecraft.world.item.component.CustomData>builder()
                    .persistent(net.minecraft.world.item.component.CustomData.CODEC).build();

    public static final ContainerTypeRegistryObject<UniversalMagicMachineContainer> UNIVERSAL_MAGIC_MACHINE_CONTAINER =
            CONTAINERS.register("universal_magic_machine", UniversalMagicMachineBlockEntity.class,
                    UniversalMagicMachineContainer::new);
    public static final Machine<UniversalMagicMachineBlockEntity> UNIVERSAL_MAGIC_MACHINE_TYPE =
            Machine.MachineBuilder.createMachine(UniversalMachineRegistries::converterTile,
                            MagicLang.UNIVERSAL_MAGIC_MACHINE)
                    .withGui(() -> UNIVERSAL_MAGIC_MACHINE_CONTAINER)
                    .withEnergyConfig(() -> (long) UniversalMagicMachineBlockEntity.BASE_ENERGY_PER_TICK,
                            () -> UniversalMagicMachineBlockEntity.ENERGY_CAPACITY)
                    .withSideConfig(TransmissionType.ITEM, TransmissionType.ENERGY)
                    .withSupportedUpgrades(Upgrade.SPEED, Upgrade.ENERGY)
                    .with(new AttributeUpgradeable(() -> UniversalFactoryRegistries.basicBlock(UniversalMachineProfile.CONVERSION)))
                    .build();
    public static final BlockRegistryObject<NativeMachineBlock<UniversalMagicMachineBlockEntity>, BlockItem> UNIVERSAL_MAGIC_MACHINE_BLOCK =
            BLOCKS.register("universal_magic_machine", () -> new NativeMachineBlock<>(UNIVERSAL_MAGIC_MACHINE_TYPE,
                    BlockBehaviour.Properties.of().strength(4F).requiresCorrectToolForDrops().noOcclusion()));
    public static final TileEntityTypeRegistryObject<UniversalMagicMachineBlockEntity> UNIVERSAL_MAGIC_MACHINE_TILE =
            TILES.mekBuilder(UNIVERSAL_MAGIC_MACHINE_BLOCK, UniversalMagicMachineBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism
                            .tickServer(level, pos, state, tile)).build();

    public static final ContainerTypeRegistryObject<UniversalMagicAssemblyContainer> UNIVERSAL_MAGIC_ASSEMBLY_CONTAINER =
            ASSEMBLY_CONTAINERS.register("universal_magic_assembly", UniversalMagicAssemblyBlockEntity.class,
                    UniversalMagicAssemblyContainer::new);
    public static final Machine<UniversalMagicAssemblyBlockEntity> UNIVERSAL_MAGIC_ASSEMBLY_TYPE =
            Machine.MachineBuilder.createMachine(UniversalMachineRegistries::assemblyTile,
                            MagicLang.UNIVERSAL_MAGIC_ASSEMBLY)
                    .withGui(() -> UNIVERSAL_MAGIC_ASSEMBLY_CONTAINER)
                    .withEnergyConfig(() -> (long) UniversalMagicMachineBlockEntity.BASE_ENERGY_PER_TICK,
                            () -> UniversalMagicMachineBlockEntity.ENERGY_CAPACITY)
                    .withSideConfig(TransmissionType.ITEM, TransmissionType.ENERGY)
                    .withSupportedUpgrades(Upgrade.SPEED, Upgrade.ENERGY)
                    .with(new AttributeUpgradeable(() -> UniversalFactoryRegistries.basicBlock(UniversalMachineProfile.ASSEMBLY)))
                    .build();
    public static final BlockRegistryObject<NativeMachineBlock<UniversalMagicAssemblyBlockEntity>, BlockItem> UNIVERSAL_MAGIC_ASSEMBLY_BLOCK =
            ASSEMBLY_BLOCKS.register("universal_magic_assembly", () -> new NativeMachineBlock<>(UNIVERSAL_MAGIC_ASSEMBLY_TYPE,
                    BlockBehaviour.Properties.of().strength(4F).requiresCorrectToolForDrops().noOcclusion()));
    public static final TileEntityTypeRegistryObject<UniversalMagicAssemblyBlockEntity> UNIVERSAL_MAGIC_ASSEMBLY_TILE =
            ASSEMBLY_TILES.mekBuilder(UNIVERSAL_MAGIC_ASSEMBLY_BLOCK, UniversalMagicAssemblyBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism
                            .tickServer(level, pos, state, tile)).build();

    public static final ContainerTypeRegistryObject<UniversalMagicRitualContainer> UNIVERSAL_MAGIC_RITUAL_CONTAINER =
            RITUAL_CONTAINERS.register("universal_magic_ritual", UniversalMagicRitualBlockEntity.class,
                    UniversalMagicRitualContainer::new);
    public static final Machine<UniversalMagicRitualBlockEntity> UNIVERSAL_MAGIC_RITUAL_TYPE =
            Machine.MachineBuilder.createMachine(UniversalMachineRegistries::ritualTile,
                            MagicLang.UNIVERSAL_MAGIC_RITUAL)
                    .withGui(() -> UNIVERSAL_MAGIC_RITUAL_CONTAINER)
                    .withEnergyConfig(() -> (long) UniversalMagicMachineBlockEntity.BASE_ENERGY_PER_TICK,
                            () -> UniversalMagicMachineBlockEntity.ENERGY_CAPACITY)
                    .withSideConfig(TransmissionType.ITEM, TransmissionType.ENERGY)
                    .withSupportedUpgrades(Upgrade.SPEED, Upgrade.ENERGY,
                            com.example.mekanismmagic.upgrade.MagicUpgrades.environment()).build();
    public static final BlockRegistryObject<NativeMachineBlock<UniversalMagicRitualBlockEntity>, BlockItem> UNIVERSAL_MAGIC_RITUAL_BLOCK =
            RITUAL_BLOCKS.register("universal_magic_ritual", () -> new NativeMachineBlock<>(UNIVERSAL_MAGIC_RITUAL_TYPE,
                    BlockBehaviour.Properties.of().strength(4F).requiresCorrectToolForDrops().noOcclusion()));
    public static final TileEntityTypeRegistryObject<UniversalMagicRitualBlockEntity> UNIVERSAL_MAGIC_RITUAL_TILE =
            RITUAL_TILES.mekBuilder(UNIVERSAL_MAGIC_RITUAL_BLOCK, UniversalMagicRitualBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism
                            .tickServer(level, pos, state, tile)).build();

    public static final ContainerTypeRegistryObject<UniversalMagicMatrixContainer> UNIVERSAL_MAGIC_MATRIX_CONTAINER =
            MATRIX_CONTAINERS.register("universal_magic_matrix", UniversalMagicMatrixBlockEntity.class,
                    UniversalMagicMatrixContainer::new);
    public static final Machine<UniversalMagicMatrixBlockEntity> UNIVERSAL_MAGIC_MATRIX_TYPE =
            Machine.MachineBuilder.createMachine(UniversalMachineRegistries::matrixTile,
                            MagicLang.UNIVERSAL_MAGIC_MATRIX)
                    .withGui(() -> UNIVERSAL_MAGIC_MATRIX_CONTAINER)
                    .withEnergyConfig(() -> (long) UniversalMagicMachineBlockEntity.BASE_ENERGY_PER_TICK,
                            () -> UniversalMagicMachineBlockEntity.ENERGY_CAPACITY)
                    .withSideConfig(TransmissionType.ITEM, TransmissionType.ENERGY)
                    .withSupportedUpgrades(Upgrade.SPEED, Upgrade.ENERGY).build();
    public static final BlockRegistryObject<NativeMachineBlock<UniversalMagicMatrixBlockEntity>, BlockItem> UNIVERSAL_MAGIC_MATRIX_BLOCK =
            MATRIX_BLOCKS.register("universal_magic_matrix", () -> new NativeMachineBlock<>(UNIVERSAL_MAGIC_MATRIX_TYPE,
                    BlockBehaviour.Properties.of().strength(4F).requiresCorrectToolForDrops().noOcclusion()));
    public static final TileEntityTypeRegistryObject<UniversalMagicMatrixBlockEntity> UNIVERSAL_MAGIC_MATRIX_TILE =
            MATRIX_TILES.mekBuilder(UNIVERSAL_MAGIC_MATRIX_BLOCK, UniversalMagicMatrixBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism
                            .tickServer(level, pos, state, tile)).build();

    private UniversalMachineRegistries() { }

    private static TileEntityTypeRegistryObject<UniversalMagicMachineBlockEntity> converterTile() {
        return UNIVERSAL_MAGIC_MACHINE_TILE;
    }

    private static TileEntityTypeRegistryObject<UniversalMagicAssemblyBlockEntity> assemblyTile() {
        return UNIVERSAL_MAGIC_ASSEMBLY_TILE;
    }

    private static TileEntityTypeRegistryObject<UniversalMagicRitualBlockEntity> ritualTile() {
        return UNIVERSAL_MAGIC_RITUAL_TILE;
    }

    private static TileEntityTypeRegistryObject<UniversalMagicMatrixBlockEntity> matrixTile() {
        return UNIVERSAL_MAGIC_MATRIX_TILE;
    }

    private static boolean dataComponentsRegistered;

    static synchronized void registerDataComponents(IEventBus modBus) {
        if (!dataComponentsRegistered) {
            DATA_COMPONENTS.register(modBus);
            dataComponentsRegistered = true;
        }
    }

    public static void register(IEventBus modBus) {
        registerDataComponents(modBus);
        if (UniversalMachineContentModule.isConversionEnabled()) {
            BLOCKS.register(modBus);
            TILES.register(modBus);
            CONTAINERS.register(modBus);
        }
        if (UniversalMachineContentModule.isAssemblyEnabled()) {
            ASSEMBLY_BLOCKS.register(modBus);
            ASSEMBLY_TILES.register(modBus);
            ASSEMBLY_CONTAINERS.register(modBus);
        }
        if (UniversalMachineContentModule.isRitualEnabled()) {
            RITUAL_BLOCKS.register(modBus);
            RITUAL_TILES.register(modBus);
            RITUAL_CONTAINERS.register(modBus);
        }
        if (UniversalMachineContentModule.isMatrixEnabled()) {
            MATRIX_BLOCKS.register(modBus);
            MATRIX_TILES.register(modBus);
            MATRIX_CONTAINERS.register(modBus);
        }
        modBus.addListener(UniversalRecipeBridge::registerCapabilities);
        modBus.addListener(CommonMagicTransport::registerMachineCapabilities);
    }
}
