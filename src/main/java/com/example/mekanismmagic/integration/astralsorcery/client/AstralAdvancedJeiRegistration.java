package com.example.mekanismmagic.integration.astralsorcery.client;

import com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedMachineKind;
import com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedRecipeCatalog;
import com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedRegistries;
import com.example.mekanismmagic.integration.jei.MagicJeiCategory;
import hellfirepvp.astralsorcery.common.integration.jei.ingredient.LumenIngredientType;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.EnumMap;
import java.util.List;

/** Optional JEI leaf. All real lumen slots use Astral's registered ingredient type, not counterfeit item stacks. */
public final class AstralAdvancedJeiRegistration {
    private static final EnumMap<AstralAdvancedMachineKind, RecipeType<AstralAdvancedRecipeCatalog.Entry>> TYPES = new EnumMap<>(AstralAdvancedMachineKind.class);
    private static final EnumMap<AstralAdvancedMachineKind, List<AstralAdvancedRecipeCatalog.Entry>> PUBLISHED = new EnumMap<>(AstralAdvancedMachineKind.class);
    private static IJeiRuntime runtime;
    static { for (var kind : AstralAdvancedMachineKind.values()) TYPES.put(kind,
            RecipeType.create("mekanism_magic", kind.id + "_work", AstralAdvancedRecipeCatalog.Entry.class)); }
    private AstralAdvancedJeiRegistration() { }
    public static void categories(IRecipeCategoryRegistration event) { for (var kind : AstralAdvancedMachineKind.values()) event.addRecipeCategories(new Category(event.getJeiHelpers().getGuiHelper(), kind)); }
    public static void recipes(IRecipeRegistration event) {
        var level = Minecraft.getInstance().level; if (level == null) return;
        for (var kind : AstralAdvancedMachineKind.values()) { var entries = AstralAdvancedRecipeCatalog.scan(kind, level.getRecipeManager()); PUBLISHED.put(kind, entries); event.addRecipes(TYPES.get(kind), entries); }
    }
    public static void catalysts(IRecipeCatalystRegistration event) { for (var kind : AstralAdvancedMachineKind.values()) event.addRecipeCatalyst(AstralAdvancedRegistries.block(kind), TYPES.get(kind)); }
    public static RecipeType<?> find(ResourceLocation id) { return TYPES.values().stream().filter(type -> type.getUid().equals(id)).findFirst().orElse(null); }
    public static void available(IJeiRuntime value) { runtime = value; }
    public static void unavailable() { runtime = null; PUBLISHED.clear(); }
    public static void updated() {
        Minecraft.getInstance().execute(() -> {
            var level = Minecraft.getInstance().level; if (runtime == null || level == null) return;
            for (var kind : AstralAdvancedMachineKind.values()) {
                var previous = PUBLISHED.getOrDefault(kind, List.of()); var next = AstralAdvancedRecipeCatalog.scan(kind, level.getRecipeManager());
                runtime.getRecipeManager().hideRecipes(TYPES.get(kind), previous);
                runtime.getRecipeManager().addRecipes(TYPES.get(kind), next); runtime.getRecipeManager().unhideRecipes(TYPES.get(kind), next); PUBLISHED.put(kind, next);
            }
        });
    }
    private static final class Category extends MagicJeiCategory<AstralAdvancedRecipeCatalog.Entry> {
        Category(IGuiHelper helper, AstralAdvancedMachineKind kind) {
            super(helper, TYPES.get(kind), Component.translatable("jei.mekanism_magic." + kind.id), helper.createDrawableItemLike(AstralAdvancedRegistries.block(kind)), 194, 188);
        }
        @Override public void setRecipe(IRecipeLayoutBuilder builder, AstralAdvancedRecipeCatalog.Entry entry, IFocusGroup focuses) {
            for (int i = 0; i < entry.inputs().size(); i++) {
                var slot = input(builder.addInputSlot(4 + i % 6 * 18, 12 + i / 6 * 18)).addItemStacks(entry.inputs().get(i));
                slot.addRichTooltipCallback((view, tooltip) -> entry.notes().forEach(tooltip::add));
            }
            for (int i = 0; i < entry.outputs().size(); i++) output(builder.addOutputSlot(144 + i % 2 * 18, 12 + i / 2 * 18)).addItemStack(entry.outputs().get(i));
            for (int i = 0; i < entry.fluids().size(); i++) {
                var fluid = entry.fluids().get(i); input(builder.addInputSlot(144 + i % 2 * 18, 92 + i / 2 * 18)).addFluidStack(fluid.getFluid(), fluid.getAmount());
            }
            for (int i = 0; i < entry.lumenInputs().size(); i++) input(builder.addInputSlot(144 + i % 2 * 18, 132 + i / 2 * 18)).addIngredient(LumenIngredientType.INSTANCE, entry.lumenInputs().get(i));
            for (int i = 0; i < entry.lumenOutputs().size(); i++) output(builder.addOutputSlot(144 + i % 2 * 18, 12 + i / 2 * 18)).addIngredient(LumenIngredientType.INSTANCE, entry.lumenOutputs().get(i));
        }
        @Override public void draw(AstralAdvancedRecipeCatalog.Entry entry, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
            super.draw(entry, slots, graphics, mouseX, mouseY);
            if (entry.dynamic()) graphics.drawString(Minecraft.getInstance().font, Component.translatable("jei.mekanism_magic.astral_advanced.dynamic"), 4, 174, 0xFF93A7BC, false);
        }
        @Override public ResourceLocation getRegistryName(AstralAdvancedRecipeCatalog.Entry entry) { return entry.id(); }
    }
}
