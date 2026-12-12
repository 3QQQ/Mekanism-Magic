package com.example.mekanismmagic.integration.astralsorcery.client;

import com.example.mekanismmagic.client.gui.GuiMachineSummary;
import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.client.screen.NativeMagicMachineScreen;
import com.example.mekanismmagic.container.MachinePanelLayout;
import com.example.mekanismmagic.integration.astralsorcery.*;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.client.gui.element.gauge.GaugeType;
import mekanism.client.gui.element.gauge.GuiFluidGauge;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.ProgressType;
import mekanism.client.gui.element.GuiElement;
import mekanism.client.gui.element.slot.GuiSlot;
import mekanism.client.gui.tooltip.TooltipUtils;
import mekanism.client.recipe_viewer.type.IRecipeViewerRecipeType;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;

public final class AstralAdvancedMachineScreen extends NativeMagicMachineScreen<AstralAdvancedMachineBlockEntity, AstralAdvancedMachineContainer> {
    private AstralMaterialModule module;
    public AstralAdvancedMachineScreen(AstralAdvancedMachineContainer menu, Inventory inventory, Component title) {
        super(menu, inventory, title, menu.getTileEntity().kind().height()); imageWidth = AstralAdvancedMachineKind.WIDTH;
        inventoryLabelX = MachinePanelLayout.inventoryX(imageWidth);
    }
    @Override protected boolean usesRetainedModule() { return false; }
    @Override protected boolean showUpArrow() { return false; }
    @Override protected boolean showProgress() { return false; }
    @Override protected void prepareMachineGuiElements() {
        module = AstralMaterialModule.prepare(module, this, menu, this::recenterModule);
        // This hook runs before native widgets are constructed, so they start at the correct absolute origin.
        positionForModule(false);
    }
    private void recenterModule() { positionForModule(true); }
    private void positionForModule(boolean moveExistingWidgets) {
        if (module == null) return;
        var bounds = module.layout().envelope(imageWidth, imageHeight, module.isOpen());
        int nextLeft = bounds.centeredLeft(width), nextTop = bounds.centeredTop(height);
        int previousLeft = leftPos, previousTop = topPos;
        if (previousLeft == nextLeft && previousTop == nextTop) return;
        leftPos = nextLeft; topPos = nextTop;
        if (moveExistingWidgets) {
            // Native resize translates absolute widgets only. Relative machine/player slots and open
            // nonmodal windows retain their identity, contents, focus and interaction strategy.
            for (var child : children()) if (child instanceof GuiElement element) element.resize(previousLeft, previousTop, leftPos, topPos);
            for (var window : getWindows()) window.resize(previousLeft, previousTop, leftPos, topPos);
        }
    }
    public AstralMaterialModule.Snapshot astralModuleSnapshot() { return module == null ? null : module.snapshot(); }
    @Override protected void addSlots() {
        super.addSlots(); if (module != null) module.capture(children());
        var tile = getTileEntity();
        for (var child : children()) if (child instanceof GuiSlot slot) {
            String key = isGuiSlotForInventory(slot, tile.role(58))
                    ? tile.kind().family == AstralAdvancedMachineKind.Family.TREE ? "nursery_seed" : "internal_block_input"
                    : isGuiSlotForInventory(slot, tile.role(59)) ? "nursery_fertilizer" : null;
            if (key != null) slot.hover(ignored -> List.of(Component.translatable("gui.mekanism_magic.astral_advanced." + key)));
        }
    }
    public static int arrowCount(AstralAdvancedMachineKind kind) {
        return switch (kind.family) { case ALTAR, TRANSMUTATION, COMBINATION, CRYSTALLIZATION, CELESTIAL, GEM, ATTUNEMENT, CHISELING, TREE -> 1; default -> 0; };
    }
    @Override protected IRecipeViewerRecipeType<?>[] recipeViewerTypes() { return new IRecipeViewerRecipeType<?>[]{AstralAdvancedRecipeViewerTypes.type(getTileEntity().kind())}; }
    @Override protected void addMachineGuiElements() {
        var tile = getTileEntity(); if (module != null) { addRenderableWidget(module.panelFrame()); addRenderableWidget(module.tab()); for (var control : module.controls()) addRenderableWidget(control); }
        if (!tile.tanks().isEmpty()) addRenderableWidget(new GuiFluidGauge(() -> tile.tank(0), () -> List.<IExtendedFluidTank>of(tile.tank(0)), GaugeType.SMALL, this,
                tile.kind().producesLumen() ? AstralWorkAreaLayout.LUMEN_GAUGE_X : AstralWorkAreaLayout.COMPLEX_GAUGE_X,
                tile.kind().producesLumen() ? AstralWorkAreaLayout.LUMEN_GAUGE_Y : AstralWorkAreaLayout.COMPLEX_GAUGE_Y,
                16, tile.kind().producesLumen() ? AstralWorkAreaLayout.LUMEN_GAUGE_HEIGHT : AstralWorkAreaLayout.COMPLEX_GAUGE_HEIGHT));
        int progressX = tile.kind().family == AstralAdvancedMachineKind.Family.TREE ? AstralWorkAreaLayout.TREE_ARROW_X
                : tile.kind().family == AstralAdvancedMachineKind.Family.TRANSMUTATION || tile.kind().mainCount() == 1
                ? AstralWorkAreaLayout.SINGLE_ARROW_X : AstralWorkAreaLayout.BANK_ARROW_X;
        if (arrowCount(tile.kind()) > 0) addRenderableWidget(new GuiProgress(() -> tile.getProgress() / (double)Math.max(1, tile.getProgressRequired()), ProgressType.BAR, this, progressX, AstralWorkAreaLayout.ARROW_Y) {
            @Override public void updateTooltip(int mouseX, int mouseY) { setTooltip(TooltipUtils.create(Component.translatable(tile.getStatusKey()), Component.translatable("gui.mekanism_magic.astral_advanced.progress", tile.getProgress(), tile.getProgressRequired()))); }
        }.recipeViewerCategories(recipeViewerTypes()));
        if (tile.kind().producesLumen()) {
            addRenderableWidget(GuiMachineSummary.fullText(this, 38, tile.kind().instrumentY(), 84, 12, MagicGuiTheme::accentSource,
                    () -> Component.translatable("lumen.astralsorcery." + tile.selectedLumenId().getPath()).append(" · ")
                            .append(Long.toString(tile.getStoredLumen(tile.selectedLumenId()))),
                    () -> List.of(Component.translatable("lumen.astralsorcery." + tile.selectedLumenId().getPath()),
                            Component.literal(Long.toString(tile.getStoredLumen(tile.selectedLumenId()))),
                            Component.translatable(tile.getStatusKey()), Component.translatable("tooltip.mekanism_magic.astral_advanced.real_resources"))));
        } else {
            addRenderableWidget(GuiMachineSummary.fullText(this, 28, tile.kind().instrumentY(), 142, 12, MagicGuiTheme::accentSource,
                    this::workSummary, () -> List.of(Component.translatable(tile.getStatusKey()),
                            Component.translatable("gui.mekanism_magic.astral_advanced.progress", tile.getProgress(), tile.getProgressRequired()),
                            Component.translatable("tooltip.mekanism_magic.astral_advanced.real_resources"))));
        }
    }
    private Component workSummary() {
        var tile = getTileEntity();
        Component status = switch (tile.kind().family) {
            case TREE, TRANSMUTATION, COMBINATION -> Component.translatable("gui.mekanism_magic.astral_advanced.mode." + (tile.isInternalMode() ? "internal" : "world"));
            default -> Component.translatable(tile.getStatusKey());
        };
        return tile.getProgress() > 0 ? status.copy().append(" · ").append(Component.translatable(
                "gui.mekanism_magic.astral_advanced.progress", tile.getProgress(), tile.getProgressRequired())) : status;
    }
    @Override protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        super.renderBg(graphics, partialTick, mouseX, mouseY); if (module != null) module.render(graphics, leftPos, topPos, getWindows());
    }
    @Override protected void drawForegroundText(GuiGraphics graphics, int mouseX, int mouseY) {
        super.drawForegroundText(graphics, mouseX, mouseY); if (module != null) module.caption(graphics, font);
    }
    @Override protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top, int button) {
        return !(module != null && module.contains(mouseX, mouseY, leftPos, topPos)) && super.hasClickedOutside(mouseX, mouseY, left, top, button);
    }
    @Override public void removed() { if (module != null) module.dispose(); super.removed(); }
}
