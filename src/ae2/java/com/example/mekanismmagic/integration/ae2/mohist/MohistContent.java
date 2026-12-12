package com.example.mekanismmagic.integration.ae2.mohist;

import appeng.api.AECapabilities;
import com.example.mekanismmagic.MekanismMagic;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class MohistContent {
    private static final String MOD = MekanismMagic.MOD_ID;
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MOD);
    private static final DeferredRegister.Blocks STRUCTURE = DeferredRegister.createBlocks(MOD);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD);
    private static final DeferredRegister<BlockEntityType<?>> TILES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MOD);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, MOD);

    public static final net.neoforged.neoforge.registries.DeferredBlock<MohistCoreBlock> CORE_BLOCK =
            BLOCKS.register("mohist_core", () -> new MohistCoreBlock(properties().noOcclusion()));
    public static final net.neoforged.neoforge.registries.DeferredBlock<Block> BASE_BLOCK =
            STRUCTURE.register("mohist_base", () -> new Block(properties()));
    public static final net.neoforged.neoforge.registries.DeferredBlock<Block> AXIS_BLOCK =
            STRUCTURE.register("mohist_axis", () -> new MohistBearingBlock(properties().noOcclusion(), true));
    public static final net.neoforged.neoforge.registries.DeferredBlock<Block> ARC_BLOCK =
            STRUCTURE.register("mohist_arc", () -> new MohistBearingBlock(properties().noOcclusion(), false));
    public static final net.neoforged.neoforge.registries.DeferredBlock<MohistVaultBlock> VAULT_BLOCK =
            STRUCTURE.register("mohist_pattern_vault", () -> new MohistVaultBlock(properties().noOcclusion()));

    static final net.neoforged.neoforge.registries.DeferredHolder<BlockEntityType<?>, BlockEntityType<MohistCoreBlockEntity>> CORE_TILE =
            TILES.register("mohist_core", () -> BlockEntityType.Builder.of(MohistCoreBlockEntity::new, CORE_BLOCK.get()).build(null));
    static final net.neoforged.neoforge.registries.DeferredHolder<MenuType<?>, MenuType<MohistMenu>> MENU =
            MENUS.register("mohist_core", () -> IMenuTypeExtension.create(MohistMenu::client));

    private MohistContent() { }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        STRUCTURE.register(bus);
        for (var part : java.util.List.of(CORE_BLOCK, BASE_BLOCK, AXIS_BLOCK, ARC_BLOCK, VAULT_BLOCK)) {
            ITEMS.register(part.getId().getPath(), () -> new BlockItem(part.get(), new Item.Properties()));
        }
        ITEMS.register(bus);
        TILES.register(bus);
        MENUS.register(bus);
        bus.addListener((net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) ->
                event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, CORE_TILE.get(), (tile, context) -> tile));
        if (FMLEnvironment.dist == Dist.CLIENT) MohistClient.register(bus);
    }

    private static BlockBehaviour.Properties properties() {
        return BlockBehaviour.Properties.of().strength(4, 12).requiresCorrectToolForDrops();
    }
}
