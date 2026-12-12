package com.example.mekanismmagic.integration.universal.client.jei;

import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedMachineKind;
import com.example.mekanismmagic.integration.astralsorcery.client.AstralAdvancedJeiRegistration;
import com.example.mekanismmagic.integration.astralsorcery.client.AstralAdvancedRecipeViewerTypes;
import com.example.mekanismmagic.integration.jei.MagicJeiCategory;
import com.example.mekanismmagic.integration.jei.MekanismMagicJeiPlugin;
import com.example.mekanismmagic.integration.universal.UniversalAstralLumenItems;
import com.example.mekanismmagic.integration.universal.UniversalAuraBottles;
import com.example.mekanismmagic.integration.universal.UniversalForbiddenEssence;
import com.example.mekanismmagic.integration.common.resource.EssenceResources;
import com.example.mekanismmagic.integration.universal.UniversalMagicResourceBlockEntity;
import com.example.mekanismmagic.integration.universal.UniversalMagicResourceBlockEntity.ProductionKind;
import com.example.mekanismmagic.integration.universal.UniversalMagicResourceBlockEntity.ProductionMode;
import com.example.mekanismmagic.integration.universal.UniversalMagicResources;
import com.example.mekanismmagic.integration.universal.UniversalOccultismHarvest;
import com.example.mekanismmagic.integration.universal.UniversalProductionRegistries;
import com.example.mekanismmagic.integration.universal.client.UniversalProductionRecipeViewerTypes;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

@JeiPlugin
public final class UniversalProductionJeiPlugin implements IModPlugin {
    static final RecipeType<ProductionMode> POWER = new RecipeType<>(UniversalProductionRecipeViewerTypes.POWER, ProductionMode.class);

    private static final RecipeType<UniversalOccultismHarvest.Display> OCCULTISM_HARVEST = RecipeType.create(
            "mekanism_magic", "occultism_harvest", UniversalOccultismHarvest.Display.class);

    private static boolean hasOccultismHarvest() {
        return ModCompatibility.occultismLoaded() && UniversalProductionRegistries.isCollectorEnabled();
    }

    @Override
    public ResourceLocation getPluginUid() {
        return ResourceLocation.parse("mekanism_magic:universal_production");
    }

    private static List<ProductionMode> powerRecipes() {
        return UniversalMagicResourceBlockEntity.availableProduction().stream()
                .filter(mode -> mode.kind() != ProductionKind.AURA_FUEL).toList();
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        if (hasOccultismHarvest()) registration.addRecipeCategories(new OccultismHarvestCategory(registration.getJeiHelpers().getGuiHelper()));
        if (UniversalProductionRegistries.isResourceEnabled() && !powerRecipes().isEmpty()) {
            registration.addRecipeCategories(new PowerCategory(registration.getJeiHelpers().getGuiHelper()));
        }
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        if (hasOccultismHarvest()) registration.addRecipes(OCCULTISM_HARVEST, UniversalOccultismHarvest.examples());
        if (UniversalProductionRegistries.isResourceEnabled() && !powerRecipes().isEmpty()) {
            registration.addRecipes(POWER, powerRecipes());
        }
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        if (UniversalProductionRegistries.isResourceEnabled()) {
            var resource = UniversalProductionRegistries.RESOURCE_BLOCK;
            if (!powerRecipes().isEmpty()) registration.addRecipeCatalyst(resource, POWER);
        }
        if (UniversalProductionRegistries.isCollectorEnabled()) {
            var collector = UniversalProductionRegistries.COLLECTOR_BLOCK;
            if (ModCompatibility.occultismLoaded()) {
                registration.addRecipeCatalyst(collector, MekanismMagicJeiPlugin.MINER_TYPE, OCCULTISM_HARVEST);
            }
            if (ModCompatibility.astralSorceryIntegrationEnabled()) {
                registration.addRecipeCatalyst(collector, astral(AstralAdvancedMachineKind.TREE_BEACON_HARVESTER));
            }
        }
    }

    private static RecipeType<?> astral(AstralAdvancedMachineKind kind) {
        return AstralAdvancedJeiRegistration.find(AstralAdvancedRecipeViewerTypes.id(kind));
    }

    private static final class OccultismHarvestCategory extends MagicJeiCategory<UniversalOccultismHarvest.Display> {
        OccultismHarvestCategory(IGuiHelper helper) {
            super(helper, OCCULTISM_HARVEST, Component.translatable("jei.mekanism_magic.occultism_harvest"),
                    helper.createDrawableItemLike(UniversalProductionRegistries.COLLECTOR_BLOCK), 168, 76);
        }

        @Override public void setRecipe(IRecipeLayoutBuilder builder, UniversalOccultismHarvest.Display row, IFocusGroup focuses) {
            var catalyst = mezz.jei.api.recipe.RecipeIngredientRole.CATALYST;
            input(builder.addSlot(catalyst, 12, 22)).addItemStack(row.worker());
            input(builder.addSlot(catalyst, 36, 22)).addItemStack(row.sample());
            for (int i = 0; i < row.products().size(); i++) {
                var slot = output(builder.addOutputSlot(91 + 22 * i, 22)).addItemStack(row.products().get(i));
                if (row.variable()) slot.addRichTooltipCallback((view, tooltip) ->
                        tooltip.add(Component.translatable("jei.mekanism_magic.occultism_harvest.variable")));
            }
        }

        @Override public void draw(UniversalOccultismHarvest.Display row, IRecipeSlotsView slots,
                GuiGraphics graphics, double mouseX, double mouseY) {
            super.draw(row, slots, graphics, mouseX, mouseY);
            var font = Minecraft.getInstance().font;
            graphics.drawString(font, "→", 66, 26, MagicGuiTheme.textMuted(), false);
            graphics.drawCenteredString(font, Component.translatable("jei.mekanism_magic.occultism_harvest.time", row.ticks()),
                    84, 54, MagicGuiTheme.textMuted());
        }
    }

    private static final class PowerCategory extends MagicJeiCategory<ProductionMode> {
        PowerCategory(IGuiHelper helper) {
            super(helper, POWER, Component.translatable("jei.mekanism_magic.universal_magic_resource"),
                    helper.createDrawableItemLike(UniversalProductionRegistries.RESOURCE_BLOCK), 170, 78);
        }

        @Override public void setRecipe(IRecipeLayoutBuilder builder, ProductionMode mode, IFocusGroup focuses) {
            var exchange = mode.exchange();
            if (mode.kind() == ProductionKind.AURA_BOTTLE) {
                input(builder.addInputSlot(7, 12)).addItemStack(UniversalAuraBottles.input(exchange));
                output(builder.addOutputSlot(147, 44)).addItemStack(UniversalAuraBottles.output(exchange));
                return;
            }
            if (mode.kind() == ProductionKind.ESSENCE) {
                int channel = EssenceResources.channel(mode.output());
                input(builder.addInputSlot(7, 32)).addItemStacks(UniversalForbiddenEssence.vesselExamples(channel, false));
                output(builder.addOutputSlot(147, 32)).addItemStacks(UniversalForbiddenEssence.vesselExamples(channel, true));
                return;
            }
            if (!ModCompatibility.astralSorceryIntegrationEnabled()) return;
            if (mode.kind() == ProductionKind.LUMEN_FILL) {
                var samples = java.util.Arrays.asList(UniversalAstralLumenItems.crystalExamples());
                input(builder.addInputSlot(7, 12)).addItemStacks(samples.stream()
                        .map(seed -> UniversalAstralLumenItems.fillExample(seed, false)).toList());
                input(builder.addSlot(mezz.jei.api.recipe.RecipeIngredientRole.CATALYST, 7, 32)).addItemStacks(samples);
                input(builder.addInputSlot(7, 52)).addFluidStack(
                        hellfirepvp.astralsorcery.common.lib.FluidsAS.LIQUID_STARLIGHT.getSource().get(), UniversalAstralLumenItems.starlightCost());
                output(builder.addOutputSlot(147, 44)).addItemStacks(samples.stream()
                        .map(seed -> UniversalAstralLumenItems.fillExample(seed, true)).toList());
                return;
            }
            if (exchange == null) return;
            if (UniversalMagicResources.STARLIGHT.equals(exchange.input())) {
                input(builder.addInputSlot(7, 12)).addFluidStack(
                        hellfirepvp.astralsorcery.common.lib.FluidsAS.LIQUID_STARLIGHT.getSource().get(), exchange.inputAmount());
            }
            if (UniversalMagicResources.STARLIGHT.equals(exchange.output())) {
                output(builder.addOutputSlot(147, 44)).addFluidStack(
                        hellfirepvp.astralsorcery.common.lib.FluidsAS.LIQUID_STARLIGHT.getSource().get(), exchange.outputAmount());
            }
        }

        @Override
        public void draw(ProductionMode mode, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
            super.draw(mode, slots, graphics, mouseX, mouseY);
            var font = Minecraft.getInstance().font;
            var exchange = mode.exchange();
            if (mode.kind() == ProductionKind.ESSENCE) {
                graphics.drawCenteredString(font, Component.translatable(mode.titleKey(), UniversalMagicResources.name(mode.output())),
                        85, 15, MagicGuiTheme.textPrimary());
                graphics.drawCenteredString(font, Component.translatable("jei.mekanism_magic.production.essence_packaging"),
                        85, 60, MagicGuiTheme.textMuted());
                return;
            }
            if (mode.kind() == ProductionKind.LUMEN_FILL) {
                graphics.drawCenteredString(font, Component.translatable(mode.titleKey()), 85, 14, MagicGuiTheme.textPrimary());
                graphics.drawCenteredString(font, Component.translatable("jei.mekanism_magic.production.lumen_cost"),
                        85, 34, MagicGuiTheme.textMuted());
                graphics.drawCenteredString(font, Component.translatable("jei.mekanism_magic.production.exchange_limit",
                        UniversalMagicResourceBlockEntity.LUMEN_FILL_TICKS), 85, 60, MagicGuiTheme.textMuted());
                return;
            }
            if (exchange != null) {
                graphics.drawCenteredString(font, Component.translatable("jei.mekanism_magic.production.exchange_input",
                        exchange.inputAmount(), UniversalMagicResources.name(exchange.input())), 85, 16, MagicGuiTheme.textPrimary());
                graphics.drawCenteredString(font, Component.literal("↓"), 85, 32, MagicGuiTheme.textMuted());
                graphics.drawCenteredString(font, Component.translatable("jei.mekanism_magic.production.exchange_output",
                        exchange.outputAmount(), UniversalMagicResources.name(exchange.output())), 85, 48, MagicGuiTheme.textPrimary());
                graphics.drawCenteredString(font, Component.translatable("jei.mekanism_magic.production.exchange_limit",
                        exchange.duration()), 85, 64, MagicGuiTheme.textMuted());
                return;
            }
            graphics.blit(UniversalMagicResources.COMMON_ICON,
                    8, 13, 16, 16, 0, 0, 32, 32, 32, 32);
            Component type = UniversalMagicResources.name(mode.output());
            Component rate = Component.translatable("jei.mekanism_magic.production.power_batch",
                            UniversalMagicResourceBlockEntity.COMMON_PER_OPERATION,
                            UniversalMagicResourceBlockEntity.COMMON_BASE_TICKS);
            Component cost = Component.translatable("jei.mekanism_magic.production.power_cost",
                            UniversalMagicResourceBlockEntity.BASE_ENERGY_PER_TICK);
            graphics.drawCenteredString(font, type, 85, 15, MagicGuiTheme.textPrimary());
            graphics.drawCenteredString(font, rate, 85, 33, MagicGuiTheme.textPrimary());
            graphics.drawCenteredString(font, cost, 85, 54, MagicGuiTheme.textMuted());
        }

        @Override public ResourceLocation getRegistryName(ProductionMode mode) { return mode.id(); }
    }
}
