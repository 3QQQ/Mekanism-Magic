package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.common.blocks.ModBlocks;
import com.example.mekanismmagic.MekanismMagic;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** One physical item with fifteen paid profiles; never a claim that a world structure or weather was placed. */
public final class DarkRitualStructureModules {
    private static final String COMPONENT = "mekanism_magic_ritual_structure";
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MekanismMagic.MOD_ID);
    public static final DeferredItem<StructureModuleItem> ITEM = ITEMS.register("dark_ritual_structure_module", () -> new StructureModuleItem(new Item.Properties().stacksTo(1)));
    private DarkRitualStructureModules() { }
    public static void register(IEventBus modBus) { ITEMS.register(modBus); }
    public enum Profile {
        ANIMATION, NECROTURGY, FORGE, MAGIC, ADEPT_NETHER, EXPERT_NETHER, SABBATH, END,
        SKY, STORM, GEOTURGY, FROST, DEEP, OVERGROWN, DIVINATION;
        public String id() { return name().toLowerCase(Locale.ROOT); }
        public static Optional<Profile> byId(String id) { return java.util.Arrays.stream(values()).filter(p -> p.id().equals(id)).findFirst(); }
        public List<Cost> costs() {
            // Canonical obtainable materials satisfying the native predicates. No non-obtainable
            // potted-plant item or pretend lit/world block is used as a crafting ingredient.
            return switch (this) {
                case ANIMATION -> List.of(cost(Items.LADDER, 15), cost(Items.RAIL, 15), cost(Items.CARVED_PUMPKIN, 1));
                case NECROTURGY -> List.of(cost(Items.SCULK, 16), cost(Items.STONE_SLAB, 16), cost(Items.FLOWER_POT, 8), cost(Items.POPPY, 8));
                case FORGE -> List.of(cost(Items.CAULDRON, 1), cost(Items.FURNACE, 2), cost(Items.ANVIL, 1));
                case MAGIC -> List.of(cost(Items.BOOKSHELF, 16), cost(Items.LECTERN, 1), cost(Items.ENCHANTING_TABLE, 1));
                case ADEPT_NETHER -> List.of(cost(Items.BASALT, 8), cost(Items.BLACKSTONE, 16), cost(Items.GLOWSTONE, 4));
                case EXPERT_NETHER -> List.of(cost(Items.WITHER_SKELETON_SKULL, 4), cost(Items.NETHER_BRICKS, 32), cost(Items.NETHER_WART, 8));
                case SABBATH -> List.of(cost(Items.CRYING_OBSIDIAN, 8), cost(Items.OBSIDIAN, 16), cost(Items.SOUL_SAND, 4));
                case END -> List.of(cost(ModBlocks.VOID_BLOCK.get(), 16), cost(Items.END_STONE, 64), cost(Items.PURPUR_BLOCK, 32));
                case SKY -> List.of(cost(ModBlocks.MARBLE_BLOCK.get(), 8), cost(ModBlocks.JADE_TILES.get(), 16), cost(ModBlocks.INDENTED_GOLD_BLOCK.get(), 4));
                case STORM -> List.of(cost(Items.COPPER_BLOCK, 12), cost(Items.LIGHTNING_ROD, 4), cost(Items.CHAIN, 20),
                        cost(ModBlocks.MARBLE_BLOCK.get(), 8), cost(ModBlocks.JADE_TILES.get(), 16), cost(ModBlocks.INDENTED_GOLD_BLOCK.get(), 4));
                case GEOTURGY -> List.of(cost(Items.AMETHYST_BLOCK, 8), cost(Items.SMITHING_TABLE, 1), cost(Items.DEEPSLATE, 16));
                case FROST -> List.of(cost(Items.ICE, 16), cost(Items.SNOW_BLOCK, 8), cost(ModBlocks.FREEZING_LAMP.get(), 4));
                case DEEP -> List.of(cost(Items.SEA_LANTERN, 4), cost(Items.PRISMARINE, 16), cost(Items.GRANITE, 16));
                case OVERGROWN -> List.of(cost(Items.JUNGLE_LEAVES, 32), cost(ModBlocks.OVERGROWN_ROOTS.get(), 16), cost(Items.MOSS_BLOCK, 16));
                case DIVINATION -> List.of(cost(ModBlocks.PALE_CRYSTAL_BALL.get(), 1), cost(Items.SKELETON_SKULL, 1), cost(Items.CANDLE, 16));
            };
        }
        public boolean usesLamps() { return this == SABBATH || this == DIVINATION; }
    }
    private static Cost cost(ItemLike item, int amount) { return new Cost(Ingredient.of(item), amount); }
    public record Cost(Ingredient ingredient, int amount) { }
    public static Optional<Profile> profile(ItemStack stack) {
        if (stack.getCount() != 1 || !stack.is(ITEM.get())) return Optional.empty();
        var data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? Optional.empty() : Profile.byId(data.copyTag().getCompound(COMPONENT).getString("profile"));
    }
    public static int lights(ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if(profile(stack).filter(Profile::usesLamps).isEmpty()||data==null)return 0;
        int bits=data.copyTag().getCompound(COMPONENT).getInt("lights");return bits<0||bits>15?0:bits;
    }
    public static ItemStack withLights(ItemStack stack, int lights) {
        ItemStack result = stack.copy();
        CustomData.update(DataComponents.CUSTOM_DATA, result, tag -> { var state = tag.getCompound(COMPONENT); state.putInt("lights", lights & 15); tag.put(COMPONENT, state); });
        return result;
    }
    public static ItemStack create(Profile profile) {
        ItemStack item = new ItemStack(ITEM.get());
        CompoundTag module = new CompoundTag(); module.putString("profile", profile.id()); module.putInt("lights", 0);
        CustomData.update(DataComponents.CUSTOM_DATA, item, tag -> tag.put(COMPONENT, module));
        return item;
    }
    /** Whole-count plan; a physical unit cannot pay two costs, no partial insertion/extraction. */
    public static Optional<List<ItemStack>> assemble(Profile profile, List<ItemStack> materials) {
        if (materials.size() != 12 || materials.stream().anyMatch(s -> s.getCount() > s.getMaxStackSize())) return Optional.empty();
        List<ItemStack> remaining = new ArrayList<>(materials.stream().map(ItemStack::copy).toList());
        for (var cost : profile.costs()) {
            int needed = cost.amount;
            for (var stack : remaining) if (cost.ingredient.test(stack)) {
                int consume = Math.min(needed, stack.getCount()); stack.shrink(consume); needed -= consume;
                if (needed == 0) break;
            }
            if (needed != 0) return Optional.empty();
        }
        return Optional.of(List.copyOf(remaining));
    }
    public static final class StructureModuleItem extends Item {
        public StructureModuleItem(Properties properties) { super(properties); }
        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            super.appendHoverText(stack, context, tooltip, flag);
            profile(stack).ifPresent(profile -> tooltip.add(Component.translatable("gui.mekanism_magic.dark_ritual.profile." + profile.id()).withStyle(ChatFormatting.GRAY)));
            if (profile(stack).map(Profile::usesLamps).orElse(false)) tooltip.add(Component.translatable("gui.mekanism_magic.dark_ritual.lights", Integer.bitCount(lights(stack)), 4).withStyle(ChatFormatting.GRAY));
        }
    }
}
