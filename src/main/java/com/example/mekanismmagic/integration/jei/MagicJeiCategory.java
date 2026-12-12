package com.example.mekanismmagic.integration.jei;

import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.client.gui.MagicGuiTextures;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

/** Shared themed frame and slot chrome for every recipe category. */
public abstract class MagicJeiCategory<RECIPE>
        extends AbstractRecipeCategory<RECIPE> {
    private final IDrawable inputSlot;
    private final IDrawable outputSlot;

    protected MagicJeiCategory(IGuiHelper guiHelper, RecipeType<RECIPE> type,
                               Component title, IDrawable icon,
                               int width, int height) {
        super(type, title, icon, width, height);
        inputSlot = slot(guiHelper, "normal");
        outputSlot = slot(guiHelper, "output");
    }

    protected final IRecipeSlotBuilder input(IRecipeSlotBuilder slot) {
        return slot.setBackground(inputSlot, -1, -1);
    }

    protected final IRecipeSlotBuilder output(IRecipeSlotBuilder slot) {
        return slot.setBackground(outputSlot, -1, -1);
    }

    @Override
    public void draw(RECIPE recipe, IRecipeSlotsView recipeSlotsView,
                     GuiGraphics graphics, double mouseX, double mouseY) {
        MagicGuiTheme.renderRecipePanel(graphics, getWidth(), getHeight());
    }

    private static IDrawable slot(IGuiHelper guiHelper, String name) {
        ResourceLocation original = ResourceLocation.fromNamespaceAndPath("mekanism", "gui/slot/" + name + ".png");
        return new IDrawable() {
            private final Map<ResourceLocation, IDrawable> textures = new HashMap<>();
            @Override public int getWidth() { return 18; }
            @Override public int getHeight() { return 18; }
            @Override public void draw(GuiGraphics graphics, int x, int y) {
                ResourceLocation texture = MagicGuiTextures.forOwnGui(original);
                textures.computeIfAbsent(texture, key -> guiHelper.createDrawable(key, 0, 0, 18, 18)).draw(graphics, x, y);
            }
        };
    }
}
