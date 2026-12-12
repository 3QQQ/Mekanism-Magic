package com.example.mekanismmagic.integration.mekextras;

import com.example.mekanismmagic.MagicLang;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.block.NativeMachineBlock;
import com.example.mekanismmagic.integration.universal.UniversalFactoryBlockEntity;
import com.example.mekanismmagic.integration.universal.UniversalFactoryRegistries;
import com.example.mekanismmagic.integration.universal.UniversalMachineProfile;
import com.jerry.mekextras.common.block.attribute.ExtraAttributeTier;
import com.jerry.mekextras.common.block.attribute.ExtraAttributeUpgradeable;
import com.jerry.mekextras.common.tier.ExtraFactoryTier;
import mekanism.common.content.blocktype.Machine;
import mekanism.common.registration.impl.BlockDeferredRegister;
import mekanism.common.registration.impl.BlockRegistryObject;
import mekanism.common.registration.impl.TileEntityTypeDeferredRegister;
import mekanism.common.registration.impl.TileEntityTypeRegistryObject;
import net.minecraft.world.item.BlockItem;
import net.neoforged.bus.api.IEventBus;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import static com.example.mekanismmagic.integration.universal.UniversalFactoryRegistries.factoryTile;
import static com.example.mekanismmagic.integration.universal.UniversalFactoryRegistries.registerUniversalFactoryBlock;

/** Optional Extras tier and installer attributes, with the same universal factory implementation. */
public final class MekanismExtrasUniversalFactories {
    private static final BlockDeferredRegister CONVERSION_BLOCKS = new BlockDeferredRegister(MekanismMagic.MOD_ID);
    private static final TileEntityTypeDeferredRegister CONVERSION_TILES = new TileEntityTypeDeferredRegister(MekanismMagic.MOD_ID);
    private static final BlockDeferredRegister ASSEMBLY_BLOCKS = new BlockDeferredRegister(MekanismMagic.MOD_ID);
    private static final TileEntityTypeDeferredRegister ASSEMBLY_TILES = new TileEntityTypeDeferredRegister(MekanismMagic.MOD_ID);

    private static final Machine.FactoryMachine<UniversalFactoryBlockEntity> ABSOLUTE_CONVERSION_TYPE =
            type(() -> MekanismExtrasUniversalFactories.ABSOLUTE_CONVERSION_TILE, MagicLang.ABSOLUTE_UNIVERSAL_CONVERSION_FACTORY,
                    ExtraFactoryTier.ABSOLUTE, () -> MekanismExtrasUniversalFactories.SUPREME_CONVERSION_BLOCK);
    private static final BlockRegistryObject<NativeMachineBlock<UniversalFactoryBlockEntity>, BlockItem> ABSOLUTE_CONVERSION_BLOCK =
            registerUniversalFactoryBlock("absolute_universal_conversion_factory", CONVERSION_BLOCKS, ABSOLUTE_CONVERSION_TYPE);
    private static final TileEntityTypeRegistryObject<UniversalFactoryBlockEntity> ABSOLUTE_CONVERSION_TILE =
            factoryTile(ABSOLUTE_CONVERSION_BLOCK, CONVERSION_TILES);

    private static final Machine.FactoryMachine<UniversalFactoryBlockEntity> SUPREME_CONVERSION_TYPE =
            type(() -> MekanismExtrasUniversalFactories.SUPREME_CONVERSION_TILE, MagicLang.SUPREME_UNIVERSAL_CONVERSION_FACTORY,
                    ExtraFactoryTier.SUPREME, () -> MekanismExtrasUniversalFactories.COSMIC_CONVERSION_BLOCK);
    private static final BlockRegistryObject<NativeMachineBlock<UniversalFactoryBlockEntity>, BlockItem> SUPREME_CONVERSION_BLOCK =
            registerUniversalFactoryBlock("supreme_universal_conversion_factory", CONVERSION_BLOCKS, SUPREME_CONVERSION_TYPE);
    private static final TileEntityTypeRegistryObject<UniversalFactoryBlockEntity> SUPREME_CONVERSION_TILE =
            factoryTile(SUPREME_CONVERSION_BLOCK, CONVERSION_TILES);

    private static final Machine.FactoryMachine<UniversalFactoryBlockEntity> COSMIC_CONVERSION_TYPE =
            type(() -> MekanismExtrasUniversalFactories.COSMIC_CONVERSION_TILE, MagicLang.COSMIC_UNIVERSAL_CONVERSION_FACTORY,
                    ExtraFactoryTier.COSMIC, () -> MekanismExtrasUniversalFactories.INFINITE_CONVERSION_BLOCK);
    private static final BlockRegistryObject<NativeMachineBlock<UniversalFactoryBlockEntity>, BlockItem> COSMIC_CONVERSION_BLOCK =
            registerUniversalFactoryBlock("cosmic_universal_conversion_factory", CONVERSION_BLOCKS, COSMIC_CONVERSION_TYPE);
    private static final TileEntityTypeRegistryObject<UniversalFactoryBlockEntity> COSMIC_CONVERSION_TILE =
            factoryTile(COSMIC_CONVERSION_BLOCK, CONVERSION_TILES);

    private static final Machine.FactoryMachine<UniversalFactoryBlockEntity> INFINITE_CONVERSION_TYPE =
            type(() -> MekanismExtrasUniversalFactories.INFINITE_CONVERSION_TILE, MagicLang.INFINITE_UNIVERSAL_CONVERSION_FACTORY,
                    ExtraFactoryTier.INFINITE, null);
    private static final BlockRegistryObject<NativeMachineBlock<UniversalFactoryBlockEntity>, BlockItem> INFINITE_CONVERSION_BLOCK =
            registerUniversalFactoryBlock("infinite_universal_conversion_factory", CONVERSION_BLOCKS, INFINITE_CONVERSION_TYPE);
    private static final TileEntityTypeRegistryObject<UniversalFactoryBlockEntity> INFINITE_CONVERSION_TILE =
            factoryTile(INFINITE_CONVERSION_BLOCK, CONVERSION_TILES);

    private static final Machine.FactoryMachine<UniversalFactoryBlockEntity> ABSOLUTE_ASSEMBLY_TYPE =
            type(() -> MekanismExtrasUniversalFactories.ABSOLUTE_ASSEMBLY_TILE, MagicLang.ABSOLUTE_UNIVERSAL_ASSEMBLY_FACTORY,
                    ExtraFactoryTier.ABSOLUTE, () -> MekanismExtrasUniversalFactories.SUPREME_ASSEMBLY_BLOCK);
    private static final BlockRegistryObject<NativeMachineBlock<UniversalFactoryBlockEntity>, BlockItem> ABSOLUTE_ASSEMBLY_BLOCK =
            registerUniversalFactoryBlock("absolute_universal_assembly_factory", ASSEMBLY_BLOCKS, ABSOLUTE_ASSEMBLY_TYPE);
    private static final TileEntityTypeRegistryObject<UniversalFactoryBlockEntity> ABSOLUTE_ASSEMBLY_TILE =
            factoryTile(ABSOLUTE_ASSEMBLY_BLOCK, ASSEMBLY_TILES);

    private static final Machine.FactoryMachine<UniversalFactoryBlockEntity> SUPREME_ASSEMBLY_TYPE =
            type(() -> MekanismExtrasUniversalFactories.SUPREME_ASSEMBLY_TILE, MagicLang.SUPREME_UNIVERSAL_ASSEMBLY_FACTORY,
                    ExtraFactoryTier.SUPREME, () -> MekanismExtrasUniversalFactories.COSMIC_ASSEMBLY_BLOCK);
    private static final BlockRegistryObject<NativeMachineBlock<UniversalFactoryBlockEntity>, BlockItem> SUPREME_ASSEMBLY_BLOCK =
            registerUniversalFactoryBlock("supreme_universal_assembly_factory", ASSEMBLY_BLOCKS, SUPREME_ASSEMBLY_TYPE);
    private static final TileEntityTypeRegistryObject<UniversalFactoryBlockEntity> SUPREME_ASSEMBLY_TILE =
            factoryTile(SUPREME_ASSEMBLY_BLOCK, ASSEMBLY_TILES);

    private static final Machine.FactoryMachine<UniversalFactoryBlockEntity> COSMIC_ASSEMBLY_TYPE =
            type(() -> MekanismExtrasUniversalFactories.COSMIC_ASSEMBLY_TILE, MagicLang.COSMIC_UNIVERSAL_ASSEMBLY_FACTORY,
                    ExtraFactoryTier.COSMIC, () -> MekanismExtrasUniversalFactories.INFINITE_ASSEMBLY_BLOCK);
    private static final BlockRegistryObject<NativeMachineBlock<UniversalFactoryBlockEntity>, BlockItem> COSMIC_ASSEMBLY_BLOCK =
            registerUniversalFactoryBlock("cosmic_universal_assembly_factory", ASSEMBLY_BLOCKS, COSMIC_ASSEMBLY_TYPE);
    private static final TileEntityTypeRegistryObject<UniversalFactoryBlockEntity> COSMIC_ASSEMBLY_TILE =
            factoryTile(COSMIC_ASSEMBLY_BLOCK, ASSEMBLY_TILES);

    private static final Machine.FactoryMachine<UniversalFactoryBlockEntity> INFINITE_ASSEMBLY_TYPE =
            type(() -> MekanismExtrasUniversalFactories.INFINITE_ASSEMBLY_TILE, MagicLang.INFINITE_UNIVERSAL_ASSEMBLY_FACTORY,
                    ExtraFactoryTier.INFINITE, null);
    private static final BlockRegistryObject<NativeMachineBlock<UniversalFactoryBlockEntity>, BlockItem> INFINITE_ASSEMBLY_BLOCK =
            registerUniversalFactoryBlock("infinite_universal_assembly_factory", ASSEMBLY_BLOCKS, INFINITE_ASSEMBLY_TYPE);
    private static final TileEntityTypeRegistryObject<UniversalFactoryBlockEntity> INFINITE_ASSEMBLY_TILE =
            factoryTile(INFINITE_ASSEMBLY_BLOCK, ASSEMBLY_TILES);

    private MekanismExtrasUniversalFactories() { }

    public static List<TileEntityTypeRegistryObject<UniversalFactoryBlockEntity>> register(IEventBus bus) {
        List<TileEntityTypeRegistryObject<UniversalFactoryBlockEntity>> result = new ArrayList<>();
        if (UniversalFactoryRegistries.isEnabled(UniversalMachineProfile.CONVERSION)) {
            CONVERSION_BLOCKS.register(bus);
            CONVERSION_TILES.register(bus);
            UniversalFactoryRegistries.attachExtrasUpgrade(UniversalMachineProfile.CONVERSION,
                    new ExtraAttributeUpgradeable(() -> ABSOLUTE_CONVERSION_BLOCK));
            result.addAll(List.of(ABSOLUTE_CONVERSION_TILE, SUPREME_CONVERSION_TILE, COSMIC_CONVERSION_TILE, INFINITE_CONVERSION_TILE));
        }
        if (UniversalFactoryRegistries.isEnabled(UniversalMachineProfile.ASSEMBLY)) {
            ASSEMBLY_BLOCKS.register(bus);
            ASSEMBLY_TILES.register(bus);
            UniversalFactoryRegistries.attachExtrasUpgrade(UniversalMachineProfile.ASSEMBLY,
                    new ExtraAttributeUpgradeable(() -> ABSOLUTE_ASSEMBLY_BLOCK));
            result.addAll(List.of(ABSOLUTE_ASSEMBLY_TILE, SUPREME_ASSEMBLY_TILE, COSMIC_ASSEMBLY_TILE, INFINITE_ASSEMBLY_TILE));
        }
        return List.copyOf(result);
    }

    private static Machine.FactoryMachine<UniversalFactoryBlockEntity> type(
            Supplier<TileEntityTypeRegistryObject<UniversalFactoryBlockEntity>> tile, MagicLang name,
            ExtraFactoryTier tier, Supplier<BlockRegistryObject<?, ?>> next) {
        return UniversalFactoryRegistries.createType(tile, name, tier.processes, new ExtraAttributeTier<>(tier),
                next == null ? null : new ExtraAttributeUpgradeable(next));
    }
}
