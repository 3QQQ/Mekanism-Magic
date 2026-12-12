package com.example.mekanismmagic.integration.astralsorcery;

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

public final class AstralSorceryRegistries {
    public static final BlockDeferredRegister BLOCKS = new BlockDeferredRegister(MekanismMagic.MOD_ID);
    public static final TileEntityTypeDeferredRegister TILES = new TileEntityTypeDeferredRegister(MekanismMagic.MOD_ID);
    public static final ContainerTypeDeferredRegister CONTAINERS = new ContainerTypeDeferredRegister(MekanismMagic.MOD_ID);

    public static final ContainerTypeRegistryObject<StarlightCondenserContainer> STARLIGHT_CONDENSER_CONTAINER =
            CONTAINERS.register("starlight_condenser", StarlightCondenserBlockEntity.class,
                    StarlightCondenserContainer::new);
    public static final Machine<StarlightCondenserBlockEntity> STARLIGHT_CONDENSER_TYPE =
            Machine.MachineBuilder.createMachine(AstralSorceryRegistries::condenserTile,
                            MagicLang.STARLIGHT_CONDENSER)
                    .withGui(() -> STARLIGHT_CONDENSER_CONTAINER)
                    .withEnergyConfig(() -> (long) StarlightCondenserBlockEntity.BASE_ENERGY_PER_TICK,
                            () -> StarlightCondenserBlockEntity.ENERGY_CAPACITY)
                    .withSideConfig(TransmissionType.ITEM, TransmissionType.FLUID, TransmissionType.ENERGY)
                    .withSupportedUpgrades(Upgrade.SPEED, Upgrade.ENERGY).build();
    public static final BlockRegistryObject<NativeMachineBlock<StarlightCondenserBlockEntity>, BlockItem>
            STARLIGHT_CONDENSER_BLOCK = BLOCKS.register("starlight_condenser",
            () -> new NativeMachineBlock<>(STARLIGHT_CONDENSER_TYPE, BlockBehaviour.Properties.of()
                    .strength(4F).requiresCorrectToolForDrops().noOcclusion()));
    public static final TileEntityTypeRegistryObject<StarlightCondenserBlockEntity> STARLIGHT_CONDENSER_TILE =
            TILES.mekBuilder(STARLIGHT_CONDENSER_BLOCK, StarlightCondenserBlockEntity::new)
                    .serverTicker((level, pos, state, tile) ->
                            mekanism.common.tile.base.TileEntityMekanism.tickServer(level, pos, state, tile)).build();

    public static final ContainerTypeRegistryObject<StarlightInfusionChamberContainer> STARLIGHT_INFUSION_CHAMBER_CONTAINER =
            CONTAINERS.register("starlight_infusion_chamber", StarlightInfusionChamberBlockEntity.class,
                    StarlightInfusionChamberContainer::new);
    public static final Machine<StarlightInfusionChamberBlockEntity> STARLIGHT_INFUSION_CHAMBER_TYPE =
            Machine.MachineBuilder.createMachine(AstralSorceryRegistries::infusionTile,
                            MagicLang.STARLIGHT_INFUSION_CHAMBER)
                    .withGui(() -> STARLIGHT_INFUSION_CHAMBER_CONTAINER)
                    .withEnergyConfig(() -> (long) StarlightInfusionChamberBlockEntity.BASE_ENERGY_PER_TICK,
                            () -> StarlightInfusionChamberBlockEntity.ENERGY_CAPACITY)
                    .withSideConfig(TransmissionType.ITEM, TransmissionType.FLUID, TransmissionType.ENERGY)
                    .withSupportedUpgrades(Upgrade.SPEED, Upgrade.ENERGY).build();
    public static final BlockRegistryObject<NativeMachineBlock<StarlightInfusionChamberBlockEntity>, BlockItem>
            STARLIGHT_INFUSION_CHAMBER_BLOCK = BLOCKS.register("starlight_infusion_chamber",
            () -> new NativeMachineBlock<>(STARLIGHT_INFUSION_CHAMBER_TYPE, BlockBehaviour.Properties.of()
                    .strength(4F).requiresCorrectToolForDrops().noOcclusion()));
    public static final TileEntityTypeRegistryObject<StarlightInfusionChamberBlockEntity> STARLIGHT_INFUSION_CHAMBER_TILE =
            TILES.mekBuilder(STARLIGHT_INFUSION_CHAMBER_BLOCK, StarlightInfusionChamberBlockEntity::new)
                    .serverTicker((level, pos, state, tile) ->
                            mekanism.common.tile.base.TileEntityMekanism.tickServer(level, pos, state, tile)).build();

    public static final ContainerTypeRegistryObject<DualFluidReactorContainer> DUAL_FLUID_REACTOR_CONTAINER =
            CONTAINERS.register("dual_fluid_reactor", DualFluidReactorBlockEntity.class, DualFluidReactorContainer::new);
    public static final Machine<DualFluidReactorBlockEntity> DUAL_FLUID_REACTOR_TYPE =
            Machine.MachineBuilder.createMachine(AstralSorceryRegistries::dualFluidTile, MagicLang.DUAL_FLUID_REACTOR)
                    .withGui(() -> DUAL_FLUID_REACTOR_CONTAINER)
                    .withEnergyConfig(() -> (long) DualFluidReactorBlockEntity.BASE_ENERGY_PER_TICK,
                            () -> DualFluidReactorBlockEntity.ENERGY_CAPACITY)
                    .withSideConfig(TransmissionType.ITEM, TransmissionType.FLUID, TransmissionType.ENERGY)
                    .withSupportedUpgrades(Upgrade.SPEED, Upgrade.ENERGY).build();
    public static final BlockRegistryObject<NativeMachineBlock<DualFluidReactorBlockEntity>, BlockItem> DUAL_FLUID_REACTOR_BLOCK =
            BLOCKS.register("dual_fluid_reactor", () -> new NativeMachineBlock<>(DUAL_FLUID_REACTOR_TYPE,
                    BlockBehaviour.Properties.of().strength(4F).requiresCorrectToolForDrops().noOcclusion()));
    public static final TileEntityTypeRegistryObject<DualFluidReactorBlockEntity> DUAL_FLUID_REACTOR_TILE =
            TILES.mekBuilder(DUAL_FLUID_REACTOR_BLOCK, DualFluidReactorBlockEntity::new)
                    .serverTicker((level, pos, state, tile) ->
                            mekanism.common.tile.base.TileEntityMekanism.tickServer(level, pos, state, tile)).build();

    public static final ContainerTypeRegistryObject<StarlightImmersionVatContainer> STARLIGHT_IMMERSION_VAT_CONTAINER =
            CONTAINERS.register("starlight_immersion_vat", StarlightImmersionVatBlockEntity.class, StarlightImmersionVatContainer::new);
    public static final Machine<StarlightImmersionVatBlockEntity> STARLIGHT_IMMERSION_VAT_TYPE =
            Machine.MachineBuilder.createMachine(AstralSorceryRegistries::immersionTile, MagicLang.STARLIGHT_IMMERSION_VAT)
                    .withGui(() -> STARLIGHT_IMMERSION_VAT_CONTAINER)
                    .withEnergyConfig(() -> (long) StarlightImmersionVatBlockEntity.BASE_ENERGY_PER_TICK, () -> StarlightImmersionVatBlockEntity.ENERGY_CAPACITY)
                    .withSideConfig(TransmissionType.ITEM, TransmissionType.FLUID, TransmissionType.ENERGY)
                    .withSupportedUpgrades(Upgrade.ENERGY).build();
    public static final BlockRegistryObject<NativeMachineBlock<StarlightImmersionVatBlockEntity>, BlockItem> STARLIGHT_IMMERSION_VAT_BLOCK =
            BLOCKS.register("starlight_immersion_vat", () -> new NativeMachineBlock<>(STARLIGHT_IMMERSION_VAT_TYPE,
                    BlockBehaviour.Properties.of().strength(4F).requiresCorrectToolForDrops().noOcclusion()));
    public static final TileEntityTypeRegistryObject<StarlightImmersionVatBlockEntity> STARLIGHT_IMMERSION_VAT_TILE =
            TILES.mekBuilder(STARLIGHT_IMMERSION_VAT_BLOCK, StarlightImmersionVatBlockEntity::new)
                    .serverTicker((level, pos, state, tile) -> mekanism.common.tile.base.TileEntityMekanism.tickServer(level, pos, state, tile)).build();

    private AstralSorceryRegistries() { }
    private static TileEntityTypeRegistryObject<StarlightImmersionVatBlockEntity> immersionTile() { return STARLIGHT_IMMERSION_VAT_TILE; }
    private static TileEntityTypeRegistryObject<StarlightCondenserBlockEntity> condenserTile() {
        return STARLIGHT_CONDENSER_TILE;
    }
    private static TileEntityTypeRegistryObject<StarlightInfusionChamberBlockEntity> infusionTile() {
        return STARLIGHT_INFUSION_CHAMBER_TILE;
    }
    private static TileEntityTypeRegistryObject<DualFluidReactorBlockEntity> dualFluidTile() { return DUAL_FLUID_REACTOR_TILE; }
    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        TILES.register(bus);
        CONTAINERS.register(bus);
    }
}
