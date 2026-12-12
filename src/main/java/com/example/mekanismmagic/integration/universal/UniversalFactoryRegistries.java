package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.MagicLang;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.block.NativeMachineBlock;
import com.example.mekanismmagic.integration.ModCompatibility;
import mekanism.api.Upgrade;
import mekanism.common.block.attribute.Attribute;
import mekanism.common.block.attribute.AttributeTier;
import mekanism.common.block.attribute.AttributeUpgradeable;
import mekanism.common.content.blocktype.FactoryType;
import mekanism.common.content.blocktype.Machine;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registration.impl.BlockDeferredRegister;
import mekanism.common.registration.impl.BlockRegistryObject;
import mekanism.common.registration.impl.ContainerTypeDeferredRegister;
import mekanism.common.registration.impl.ContainerTypeRegistryObject;
import mekanism.common.registration.impl.TileEntityTypeDeferredRegister;
import mekanism.common.registration.impl.TileEntityTypeRegistryObject;
import mekanism.common.tier.FactoryTier;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Native Mekanism factory tiers for the converter and assembler families. */
public final class UniversalFactoryRegistries {
    private static final String EXTRAS_BRIDGE =
            "com.example.mekanismmagic.integration.mekextras.MekanismExtrasUniversalFactories";
    private static final BlockDeferredRegister CONVERSION_BLOCKS = new BlockDeferredRegister(MekanismMagic.MOD_ID);
    private static final TileEntityTypeDeferredRegister CONVERSION_TILES = new TileEntityTypeDeferredRegister(MekanismMagic.MOD_ID);
    private static final BlockDeferredRegister ASSEMBLY_BLOCKS = new BlockDeferredRegister(MekanismMagic.MOD_ID);
    private static final TileEntityTypeDeferredRegister ASSEMBLY_TILES = new TileEntityTypeDeferredRegister(MekanismMagic.MOD_ID);
    private static final ContainerTypeDeferredRegister CONTAINERS = new ContainerTypeDeferredRegister(MekanismMagic.MOD_ID);
    private static final DeferredRegister<DataComponentType<?>> DATA_COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, MekanismMagic.MOD_ID);

    public static final DataComponentType<CustomData> FACTORY_STATE_COMPONENT =
            DataComponentType.<CustomData>builder().persistent(CustomData.CODEC)
                    .networkSynchronized(CustomData.STREAM_CODEC).build();
    public static final ContainerTypeRegistryObject<UniversalFactoryContainer> CONTAINER =
            CONTAINERS.register("universal_factory", UniversalFactoryBlockEntity.class, UniversalFactoryContainer::new);

    static {
        DATA_COMPONENTS.register("universal_factory_state", () -> FACTORY_STATE_COMPONENT);
    }

    private static final Machine.FactoryMachine<UniversalFactoryBlockEntity> BASIC_CONVERSION_TYPE =
            standardType(() -> UniversalFactoryRegistries.BASIC_CONVERSION_TILE, MagicLang.BASIC_UNIVERSAL_CONVERSION_FACTORY,
                    FactoryTier.BASIC, () -> UniversalFactoryRegistries.ADVANCED_CONVERSION_BLOCK);
    private static final BlockRegistryObject<NativeMachineBlock<UniversalFactoryBlockEntity>, BlockItem> BASIC_CONVERSION_BLOCK =
            registerUniversalFactoryBlock("basic_universal_conversion_factory", CONVERSION_BLOCKS, BASIC_CONVERSION_TYPE);
    private static final TileEntityTypeRegistryObject<UniversalFactoryBlockEntity> BASIC_CONVERSION_TILE =
            factoryTile(BASIC_CONVERSION_BLOCK, CONVERSION_TILES);

    private static final Machine.FactoryMachine<UniversalFactoryBlockEntity> ADVANCED_CONVERSION_TYPE =
            standardType(() -> UniversalFactoryRegistries.ADVANCED_CONVERSION_TILE, MagicLang.ADVANCED_UNIVERSAL_CONVERSION_FACTORY,
                    FactoryTier.ADVANCED, () -> UniversalFactoryRegistries.ELITE_CONVERSION_BLOCK);
    private static final BlockRegistryObject<NativeMachineBlock<UniversalFactoryBlockEntity>, BlockItem> ADVANCED_CONVERSION_BLOCK =
            registerUniversalFactoryBlock("advanced_universal_conversion_factory", CONVERSION_BLOCKS, ADVANCED_CONVERSION_TYPE);
    private static final TileEntityTypeRegistryObject<UniversalFactoryBlockEntity> ADVANCED_CONVERSION_TILE =
            factoryTile(ADVANCED_CONVERSION_BLOCK, CONVERSION_TILES);

    private static final Machine.FactoryMachine<UniversalFactoryBlockEntity> ELITE_CONVERSION_TYPE =
            standardType(() -> UniversalFactoryRegistries.ELITE_CONVERSION_TILE, MagicLang.ELITE_UNIVERSAL_CONVERSION_FACTORY,
                    FactoryTier.ELITE, () -> UniversalFactoryRegistries.ULTIMATE_CONVERSION_BLOCK);
    private static final BlockRegistryObject<NativeMachineBlock<UniversalFactoryBlockEntity>, BlockItem> ELITE_CONVERSION_BLOCK =
            registerUniversalFactoryBlock("elite_universal_conversion_factory", CONVERSION_BLOCKS, ELITE_CONVERSION_TYPE);
    private static final TileEntityTypeRegistryObject<UniversalFactoryBlockEntity> ELITE_CONVERSION_TILE =
            factoryTile(ELITE_CONVERSION_BLOCK, CONVERSION_TILES);

    private static final Machine.FactoryMachine<UniversalFactoryBlockEntity> ULTIMATE_CONVERSION_TYPE =
            standardType(() -> UniversalFactoryRegistries.ULTIMATE_CONVERSION_TILE, MagicLang.ULTIMATE_UNIVERSAL_CONVERSION_FACTORY,
                    FactoryTier.ULTIMATE, null);
    private static final BlockRegistryObject<NativeMachineBlock<UniversalFactoryBlockEntity>, BlockItem> ULTIMATE_CONVERSION_BLOCK =
            registerUniversalFactoryBlock("ultimate_universal_conversion_factory", CONVERSION_BLOCKS, ULTIMATE_CONVERSION_TYPE);
    private static final TileEntityTypeRegistryObject<UniversalFactoryBlockEntity> ULTIMATE_CONVERSION_TILE =
            factoryTile(ULTIMATE_CONVERSION_BLOCK, CONVERSION_TILES);

    private static final Machine.FactoryMachine<UniversalFactoryBlockEntity> BASIC_ASSEMBLY_TYPE =
            standardType(() -> UniversalFactoryRegistries.BASIC_ASSEMBLY_TILE, MagicLang.BASIC_UNIVERSAL_ASSEMBLY_FACTORY,
                    FactoryTier.BASIC, () -> UniversalFactoryRegistries.ADVANCED_ASSEMBLY_BLOCK);
    private static final BlockRegistryObject<NativeMachineBlock<UniversalFactoryBlockEntity>, BlockItem> BASIC_ASSEMBLY_BLOCK =
            registerUniversalFactoryBlock("basic_universal_assembly_factory", ASSEMBLY_BLOCKS, BASIC_ASSEMBLY_TYPE);
    private static final TileEntityTypeRegistryObject<UniversalFactoryBlockEntity> BASIC_ASSEMBLY_TILE =
            factoryTile(BASIC_ASSEMBLY_BLOCK, ASSEMBLY_TILES);

    private static final Machine.FactoryMachine<UniversalFactoryBlockEntity> ADVANCED_ASSEMBLY_TYPE =
            standardType(() -> UniversalFactoryRegistries.ADVANCED_ASSEMBLY_TILE, MagicLang.ADVANCED_UNIVERSAL_ASSEMBLY_FACTORY,
                    FactoryTier.ADVANCED, () -> UniversalFactoryRegistries.ELITE_ASSEMBLY_BLOCK);
    private static final BlockRegistryObject<NativeMachineBlock<UniversalFactoryBlockEntity>, BlockItem> ADVANCED_ASSEMBLY_BLOCK =
            registerUniversalFactoryBlock("advanced_universal_assembly_factory", ASSEMBLY_BLOCKS, ADVANCED_ASSEMBLY_TYPE);
    private static final TileEntityTypeRegistryObject<UniversalFactoryBlockEntity> ADVANCED_ASSEMBLY_TILE =
            factoryTile(ADVANCED_ASSEMBLY_BLOCK, ASSEMBLY_TILES);

    private static final Machine.FactoryMachine<UniversalFactoryBlockEntity> ELITE_ASSEMBLY_TYPE =
            standardType(() -> UniversalFactoryRegistries.ELITE_ASSEMBLY_TILE, MagicLang.ELITE_UNIVERSAL_ASSEMBLY_FACTORY,
                    FactoryTier.ELITE, () -> UniversalFactoryRegistries.ULTIMATE_ASSEMBLY_BLOCK);
    private static final BlockRegistryObject<NativeMachineBlock<UniversalFactoryBlockEntity>, BlockItem> ELITE_ASSEMBLY_BLOCK =
            registerUniversalFactoryBlock("elite_universal_assembly_factory", ASSEMBLY_BLOCKS, ELITE_ASSEMBLY_TYPE);
    private static final TileEntityTypeRegistryObject<UniversalFactoryBlockEntity> ELITE_ASSEMBLY_TILE =
            factoryTile(ELITE_ASSEMBLY_BLOCK, ASSEMBLY_TILES);

    private static final Machine.FactoryMachine<UniversalFactoryBlockEntity> ULTIMATE_ASSEMBLY_TYPE =
            standardType(() -> UniversalFactoryRegistries.ULTIMATE_ASSEMBLY_TILE, MagicLang.ULTIMATE_UNIVERSAL_ASSEMBLY_FACTORY,
                    FactoryTier.ULTIMATE, null);
    private static final BlockRegistryObject<NativeMachineBlock<UniversalFactoryBlockEntity>, BlockItem> ULTIMATE_ASSEMBLY_BLOCK =
            registerUniversalFactoryBlock("ultimate_universal_assembly_factory", ASSEMBLY_BLOCKS, ULTIMATE_ASSEMBLY_TYPE);
    private static final TileEntityTypeRegistryObject<UniversalFactoryBlockEntity> ULTIMATE_ASSEMBLY_TILE =
            factoryTile(ULTIMATE_ASSEMBLY_BLOCK, ASSEMBLY_TILES);

    private static boolean registered;
    private static List<TileEntityTypeRegistryObject<UniversalFactoryBlockEntity>> extraTiles = List.of();

    private UniversalFactoryRegistries() { }

    public static BlockRegistryObject<?, ?> basicBlock(UniversalMachineProfile profile) {
        return switch (profile) {
            case CONVERSION -> BASIC_CONVERSION_BLOCK;
            case ASSEMBLY -> BASIC_ASSEMBLY_BLOCK;
            default -> throw new IllegalArgumentException("No factory for " + profile);
        };
    }

    public static boolean isEnabled(UniversalMachineProfile profile) {
        return switch (profile) {
            case CONVERSION -> UniversalMachineContentModule.isConversionEnabled();
            case ASSEMBLY -> UniversalMachineContentModule.isAssemblyEnabled();
            default -> false;
        };
    }

    public static boolean isEnabled() {
        return isEnabled(UniversalMachineProfile.CONVERSION) || isEnabled(UniversalMachineProfile.ASSEMBLY);
    }

    public static boolean extrasEnabled(UniversalMachineProfile profile) {
        return isEnabled(profile) && extrasBridge() != null;
    }

    public static List<TileEntityTypeRegistryObject<UniversalFactoryBlockEntity>> enabledTiles() {
        List<TileEntityTypeRegistryObject<UniversalFactoryBlockEntity>> result = new ArrayList<>();
        if (isEnabled(UniversalMachineProfile.CONVERSION)) {
            result.addAll(List.of(BASIC_CONVERSION_TILE, ADVANCED_CONVERSION_TILE, ELITE_CONVERSION_TILE, ULTIMATE_CONVERSION_TILE));
        }
        if (isEnabled(UniversalMachineProfile.ASSEMBLY)) {
            result.addAll(List.of(BASIC_ASSEMBLY_TILE, ADVANCED_ASSEMBLY_TILE, ELITE_ASSEMBLY_TILE, ULTIMATE_ASSEMBLY_TILE));
        }
        result.addAll(extraTiles);
        return List.copyOf(result);
    }

    public static synchronized void register(IEventBus bus) {
        boolean conversion = isEnabled(UniversalMachineProfile.CONVERSION);
        boolean assembly = isEnabled(UniversalMachineProfile.ASSEMBLY);
        if (registered || !conversion && !assembly) return;
        CONTAINERS.register(bus);
        DATA_COMPONENTS.register(bus);
        if (conversion) {
            CONVERSION_BLOCKS.register(bus);
            CONVERSION_TILES.register(bus);
        }
        if (assembly) {
            ASSEMBLY_BLOCKS.register(bus);
            ASSEMBLY_TILES.register(bus);
        }
        Class<?> extras = extrasBridge();
        if (extras != null) {
            try {
                extraTiles = registerExtras(extras, bus);
            } catch (ReflectiveOperationException | LinkageError failure) {
                throw new IllegalStateException("Unable to register universal Mekanism Extras factories", failure);
            }
        }
        registered = true;
    }

    private static Class<?> extrasBridge() {
        if (!ModCompatibility.mekanismExtrasLoaded()) return null;
        try {
            return Class.forName(EXTRAS_BRIDGE, false, UniversalFactoryRegistries.class.getClassLoader());
        } catch (ClassNotFoundException coreArtifact) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static List<TileEntityTypeRegistryObject<UniversalFactoryBlockEntity>> registerExtras(Class<?> extras,
            IEventBus bus) throws ReflectiveOperationException {
        return List.copyOf((List<TileEntityTypeRegistryObject<UniversalFactoryBlockEntity>>)
                extras.getMethod("register", IEventBus.class).invoke(null, bus));
    }

    private static Machine.FactoryMachine<UniversalFactoryBlockEntity> standardType(
            Supplier<TileEntityTypeRegistryObject<UniversalFactoryBlockEntity>> tile, MagicLang name, FactoryTier tier,
            Supplier<BlockRegistryObject<?, ?>> next) {
        return createType(tile, name, tier.processes, new AttributeTier<>(tier),
                next == null ? null : new AttributeUpgradeable(next));
    }

    public static Machine.FactoryMachine<UniversalFactoryBlockEntity> createType(
            Supplier<TileEntityTypeRegistryObject<UniversalFactoryBlockEntity>> tile, MagicLang name, int lanes,
            Attribute tier, Attribute upgrade) {
        var builder = Machine.MachineBuilder.createFactoryMachine(tile, name, FactoryType.SMELTING)
                .withGui(() -> CONTAINER)
                .withEnergyConfig(() -> (long) UniversalMagicMachineBlockEntity.BASE_ENERGY_PER_TICK,
                        () -> UniversalMagicMachineBlockEntity.ENERGY_CAPACITY * lanes)
                .withSideConfig(TransmissionType.ITEM, TransmissionType.ENERGY)
                .withSupportedUpgrades(Upgrade.SPEED, Upgrade.ENERGY)
                .with(tier);
        if (upgrade != null) builder.with(upgrade);
        return builder.build();
    }

    public static BlockRegistryObject<NativeMachineBlock<UniversalFactoryBlockEntity>, BlockItem>
    registerUniversalFactoryBlock(String name, BlockDeferredRegister blocks,
                                  Machine.FactoryMachine<UniversalFactoryBlockEntity> type) {
        return blocks.register(name, () -> new NativeMachineBlock<>(type,
                BlockBehaviour.Properties.of().strength(4F).requiresCorrectToolForDrops()));
    }

    public static TileEntityTypeRegistryObject<UniversalFactoryBlockEntity> factoryTile(
            BlockRegistryObject<?, ?> block, TileEntityTypeDeferredRegister tiles) {
        return tiles.mekBuilder(block, (pos, state) ->
                        new UniversalFactoryBlockEntity(block.get().builtInRegistryHolder(), pos, state))
                .serverTicker(TileEntityMekanism::tickServer).build();
    }

    public static void attachExtrasUpgrade(UniversalMachineProfile profile, Attribute upgrade) {
        switch (profile) {
            case CONVERSION -> ULTIMATE_CONVERSION_TYPE.add(upgrade);
            case ASSEMBLY -> ULTIMATE_ASSEMBLY_TYPE.add(upgrade);
            default -> throw new IllegalArgumentException("No factory for " + profile);
        }
    }
}
