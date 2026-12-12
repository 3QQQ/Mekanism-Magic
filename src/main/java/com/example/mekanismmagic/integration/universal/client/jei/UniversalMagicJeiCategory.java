package com.example.mekanismmagic.integration.universal.client.jei;

import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.integration.jei.MagicJeiCategory;
import com.example.mekanismmagic.integration.universal.UniversalMagicResources;
import com.example.mekanismmagic.integration.universal.UniversalMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.universal.UniversalMachineProfile;
import com.example.mekanismmagic.integration.universal.UniversalProcessRecipe;
import com.example.mekanismmagic.integration.universal.UniversalRecipeCatalog;
import com.example.mekanismmagic.integration.universal.UniversalRecipeDisplay;
import com.example.mekanismmagic.integration.universal.client.UniversalRecipeViewerTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class UniversalMagicJeiCategory extends MagicJeiCategory<UniversalRecipeDisplay> {
    private static final String KEY = "jei.mekanism_magic.universal.";
    private static final int OUTPUT_X = 144;
    private static final int OUTPUT_Y = 41;
    private final UniversalMachineProfile profile;

    UniversalMagicJeiCategory(IGuiHelper gui, RecipeType<UniversalRecipeDisplay> type, UniversalMachineProfile profile) {
        super(gui, type, UniversalRecipeViewerTypes.type(profile).getTextComponent(),
                gui.createDrawableItemStack(UniversalRecipeViewerTypes.type(profile).iconStack()),
                UniversalRecipeViewerTypes.WIDTH, UniversalRecipeViewerTypes.HEIGHT);
        this.profile = profile;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, UniversalRecipeDisplay recipe, IFocusGroup focuses) {
        var focus = focusedInput(recipe, focuses);
        for (var slot : recipe.slots()) {
            boolean retained = slot.role() == UniversalRecipeDisplay.Role.RETAINED
                    || slot.role() == UniversalRecipeDisplay.Role.SELECTOR;
            RecipeIngredientRole role = retained ? RecipeIngredientRole.CATALYST : RecipeIngredientRole.INPUT;
            var visual = input(builder.addSlot(role, x(slot.logicalIndex()), y(slot.logicalIndex())));
            if (focus != null && slot == focus.slot()) {
                visual.setSlotName(UniversalMagicJeiPlugin.FOCUSED_INPUT).addItemStack(focus.stack());
            } else {
                visual.addItemStacks(slot.variants());
            }
            switch (slot.role()) {
                case RETAINED -> visual.addRichTooltipCallback((view, tooltip) -> tooltip.add(text("retained")));
                case SELECTOR -> visual.addRichTooltipCallback((view, tooltip) -> tooltip.add(text("selector")));
                case ACTIVATION -> visual.addRichTooltipCallback((view, tooltip) -> tooltip.add(text("activation")));
                default -> { }
            }
        }
        var liquids = recipe.fluidInputs();
        var level = Minecraft.getInstance().level;
        var declaration = UniversalProcessRecipe.find(level, recipe.id()).orElse(null);
        for (int i = 0; i < liquids.size(); i++) {
            var stack = liquids.get(i);
            var liquid = input(builder.addInputSlot(93 + i * 21, 61)).addIngredients(NeoForgeTypes.FLUID_STACK, List.of(stack))
                    .setFluidRenderer(stack.getAmount(), true, 16, 16);
            if (declaration != null && declaration.retainsPatternFluid()) {
                liquid.addRichTooltipCallback((view, tooltip) -> tooltip.add(text("working_fluid")));
            }
        }
        var fluidOutput = recipe.fluidOutput();
        if (!fluidOutput.isEmpty()) {
            output(builder.addOutputSlot(OUTPUT_X, 61)).addIngredients(NeoForgeTypes.FLUID_STACK, List.of(fluidOutput))
                    .setFluidRenderer(fluidOutput.getAmount(), true, 16, 16);
        }
        var bonus = recipe.byproduct();
        if (!bonus.isEmpty()) output(builder.addOutputSlot(OUTPUT_X, 21)).addItemStack(bonus);
        var result = focus != null && !focus.result().isEmpty() ? focus.result() : recipe.output();
        if (!result.isEmpty()) {
            var display = output(builder.addOutputSlot(OUTPUT_X, OUTPUT_Y));
            if (declaration != null && declaration.patternUsesInstalledMedia()) {
                display.addRichTooltipCallback((view, tooltip) -> tooltip.add(text("installed_media_preview")));
            } else if (recipe.dynamic() && (focus == null || focus.result().isEmpty())
                    && (declaration == null ? UniversalRecipeCatalog.canLock(level, recipe)
                    : declaration.supportsComponentPattern())) {
                display.addRichTooltipCallback((view, tooltip) -> tooltip.add(text("component_preview")));
            }
            if (level != null && liquids.size() == 2 && recipe.id().getNamespace().equals("mekanism_magic")
                    && recipe.id().getPath().startsWith("astral_reaction_pool/")
                    && com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) {
                var results = com.example.mekanismmagic.integration.astralsorcery.AstralLiquidInteractionCatalog
                        .eligible(level.getRecipeManager(), liquids.get(0).copyWithAmount(16_000), liquids.get(1).copyWithAmount(16_000))
                        .stream().map(row -> row.entry().output()).toList();
                display.addItemStacks(results.isEmpty() ? List.of(result) : results)
                        .addRichTooltipCallback((view, tooltip) ->
                                tooltip.add(Component.translatable("jei.mekanism_magic.universal.astral_weighted_result")));
            } else {
                display.addItemStack(result);
            }
        }
    }

    private record FocusedInput(UniversalRecipeDisplay.Slot slot, ItemStack stack, ItemStack result) { }

    private static FocusedInput focusedInput(UniversalRecipeDisplay display, IFocusGroup focuses) {
        var level = Minecraft.getInstance().level;
        if (!display.dynamic() || level == null || focuses.isEmpty() || display.slots().isEmpty()) return null;
        var actual = focuses.getItemStackFocuses(RecipeIngredientRole.INPUT)
                .map(focus -> focus.getTypedValue().getIngredient()).filter(stack -> !stack.isEmpty()).limit(2).toList();
        if (actual.size() != 1) return null;
        var target = actual.getFirst();
        var declared = UniversalProcessRecipe.find(level, display.id()).orElse(null);
        if (declared != null) {
            for (var slot : display.slots()) {
                if (slot.role() == UniversalRecipeDisplay.Role.CONSUMED && declared.acceptsPatternFocus(slot.logicalIndex(), target)) {
                    int count = declared.items().get(slot.logicalIndex()).count();
                    return new FocusedInput(slot, target.copyWithCount(count), ItemStack.EMPTY);
                }
            }
            return null;
        }
        var inputs = new ArrayList<ItemStack>();
        var primary = display.slots().getFirst();
        for (var slot : display.slots()) {
            if (slot.role() != UniversalRecipeDisplay.Role.CONSUMED || slot.variants().isEmpty()) return null;
            inputs.add(slot == primary ? target.copyWithCount(1) : slot.variants().getFirst());
        }
        return UniversalRecipeCatalog.exactDynamicPreview(level, display.profile(), display.id(), inputs)
                .map(plan -> new FocusedInput(primary, inputs.getFirst(), plan.output())).orElse(null);
    }

    private int x(int index) {
        if (index == NativeMagicMachineBlockEntity.RITUAL_SLOT) return 105;
        if (index == NativeMagicMachineBlockEntity.ACTIVATION_SLOT) return 129;
        if (index == UniversalMagicMachineBlockEntity.CONTEXT_SLOT) return 105;
        if (index == UniversalMagicMachineBlockEntity.FUEL_SLOT) return profile == UniversalMachineProfile.RITUAL ? 152 : 129;
        if (profile == UniversalMachineProfile.CONVERSION) return 36 + 21 * (index % 4);
        int columns = profile == UniversalMachineProfile.ASSEMBLY ? 3 : 4;
        return 9 + 20 * (index % columns);
    }

    private int y(int index) {
        if (index == NativeMagicMachineBlockEntity.RITUAL_SLOT
                || index == NativeMagicMachineBlockEntity.ACTIVATION_SLOT) return 12;
        if (index == UniversalMagicMachineBlockEntity.CONTEXT_SLOT) {
            return profile == UniversalMachineProfile.RITUAL ? 36 : 12;
        }
        if (index == UniversalMagicMachineBlockEntity.FUEL_SLOT) return 12;
        if (profile == UniversalMachineProfile.CONVERSION) return recipeRow(index);
        int columns = profile == UniversalMachineProfile.ASSEMBLY ? 3 : 4;
        return 9 + 19 * (index / columns);
    }

    private static int recipeRow(int index) { return OUTPUT_Y - 19 * (index / 4); }

    @Override
    public void draw(UniversalRecipeDisplay recipe, IRecipeSlotsView slots, GuiGraphics graphics,
                     double mouseX, double mouseY) {
        super.draw(recipe, slots, graphics, mouseX, mouseY);
        Font font = Minecraft.getInstance().font;
        graphics.drawString(font, "→", 116, OUTPUT_Y + 4, MagicGuiTheme.textMuted(), false);
        if (!recipe.supportedForgeTiers().isEmpty()) {
            String tiers = String.join("/", recipe.supportedForgeTiers().stream().map(String::valueOf).toList());
            Component tier = recipe.targetForgeTier() > 0
                    ? text("forge_upgrade", tiers, recipe.targetForgeTier()) : text("forge_tier", tiers);
            centered(graphics, tier, 76, MagicGuiTheme.textMuted());
        }
        if (recipe.id().getPath().startsWith("astral_stardew_binding/")) {
            centered(graphics, Component.translatable("gui.mekanism_magic.universal.stardew_minimum"), 76, MagicGuiTheme.textMuted());
        } else if (recipe.dynamic() && !UniversalRecipeCatalog.canLock(Minecraft.getInstance().level, recipe)) {
            centered(graphics, Component.translatable("gui.mekanism_magic.universal.dynamic_pattern"), 76, MagicGuiTheme.textMuted());
        }
        long points = UniversalMagicResources.commonCost(recipe.resourceCosts(), 1);
        if (points > 0 && points != Long.MAX_VALUE) {
            centered(graphics, text("magic_cost", points), 91, MagicGuiTheme.textPrimary());
        }
        Component duration = profile == UniversalMachineProfile.MATRIX
                ? text("matrix_timing", recipe.duration(), UniversalMagicMachineBlockEntity.MATRIX_PARALLEL)
                : text("duration", recipe.duration());
        centered(graphics, duration, 110, MagicGuiTheme.textMuted());
    }

    @Override
    public void getTooltip(ITooltipBuilder tooltip, UniversalRecipeDisplay recipe, IRecipeSlotsView slots,
                           double mouseX, double mouseY) {
        if (com.example.mekanismmagic.integration.universal.UniversalProcessRecipe.find(Minecraft.getInstance().level, recipe.id())
                .map(com.example.mekanismmagic.integration.universal.UniversalProcessRecipe::requiresEnvironment).orElse(false)) {
            tooltip.add(text("environment_required"));
        }
        if (mouseY >= 85 && mouseY < 109 && !recipe.resourceCosts().isEmpty()) {
            tooltip.add(text("native_reference", amounts(recipe.resourceCosts())));
        }
    }

    private static Component amounts(Map<ResourceLocation, Integer> values) {
        MutableComponent result = Component.empty();
        boolean first = true;
        for (var entry : values.entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
            if (!first) result.append(", ");
            first = false;
            result.append(text("amount", entry.getValue(), UniversalMagicResources.name(entry.getKey())));
        }
        return result;
    }

    private void centered(GuiGraphics graphics, Component message, int y, int color) {
        Font font = Minecraft.getInstance().font;
        int limit = getWidth() - 12;
        String value = message.getString();
        if (font.width(value) > limit) {
            value = font.plainSubstrByWidth(value, limit - font.width("…")) + "…";
        }
        graphics.drawString(font, value, (getWidth() - font.width(value)) / 2, y, color, false);
    }

    private static Component text(String key, Object... arguments) {
        return Component.translatable(KEY + key, arguments);
    }

    @Override
    public ResourceLocation getRegistryName(UniversalRecipeDisplay recipe) {
        return recipe.id();
    }
}
