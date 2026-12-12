package com.example.mekanismmagic.integration.astralsorcery.client;

import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.client.gui.MekEnergisticsGuiCompat;
import com.example.mekanismmagic.container.DockedPanelLayout;
import com.example.mekanismmagic.container.RetainedSlotAccess;
import com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedMachineBlockEntity;
import com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedMachineContainer;
import com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedMachineKind;
import mekanism.api.inventory.IInventorySlot;
import mekanism.client.gui.IGuiWrapper;
import mekanism.client.gui.element.GuiElement;
import mekanism.client.gui.element.button.MekanismButton;
import mekanism.client.gui.element.slot.GuiSlot;
import mekanism.client.gui.element.tab.GuiInsetToggleElement;
import mekanism.client.render.MekanismRenderer;
import mekanism.common.inventory.container.slot.InventoryContainerSlot;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Nonmodal native slot presentation. Inventory order, contents, permissions and save data never change. */
public final class AstralMaterialModule {
    private final IGuiWrapper gui;
    private final AstralAdvancedMachineBlockEntity tile;
    private final List<Binding> bindings;
    private final List<Integer> roles;
    private final Runnable extentChanged;
    private final boolean altar;
    private AstralModuleLayout layout;
    private @Nullable MekanismButton previous, next;
    private @Nullable GuiElement panelFrame;
    private boolean open, visible, patternHidden;

    private AstralMaterialModule(IGuiWrapper gui, AstralAdvancedMachineContainer menu, boolean open, int page, Runnable extentChanged) {
        this.gui = gui; tile = menu.getTileEntity(); this.open = open; this.extentChanged = extentChanged;
        roles = tile.kind().moduleRoles(); altar = tile.kind().family == AstralAdvancedMachineKind.Family.ALTAR;
        if (altar && tile.role(21) != null) throw new IllegalStateException("The native relay-matrix center must not have an inventory role");
        bindings = roles.stream().map(role -> {
            var matches = menu.getInventoryContainerSlots().stream().filter(slot -> slot.getInventorySlot() == tile.role(role)).toList();
            if (matches.size() != 1 || !(matches.getFirst() instanceof RetainedSlotAccess access))
                throw new IllegalStateException("Astral role must have exactly one original menu binding: " + role);
            return new Binding(matches.getFirst(), access, role);
        }).toList();
        layout = AstralModuleLayout.of(gui.getXSize(), roles, altar, page); positionSlots();
    }
    static @Nullable AstralMaterialModule prepare(@Nullable AstralMaterialModule previous, IGuiWrapper gui,
                                                 AstralAdvancedMachineContainer menu, Runnable extentChanged) {
        boolean wasOpen = previous != null && previous.open; int page = previous == null ? 0 : previous.layout.page();
        if (previous != null) previous.dispose();
        return menu.getTileEntity().kind().moduleRoles().isEmpty() ? null : new AstralMaterialModule(gui, menu, wasOpen, page, extentChanged);
    }
    private void positionSlots() {
        for (var binding : bindings) {
            var position = layout.placement(binding.logical);
            binding.access.mekanismMagic$positionRetainedSlot(position.itemX(), position.itemY(), visible && position.currentPage());
            if (binding.frame != null) binding.frame.move(position.itemX() - 1 - binding.frame.getRelativeX(), position.itemY() - 1 - binding.frame.getRelativeY());
        }
        if (previous != null) previous.move(layout.previousX() - previous.getRelativeX(), layout.footerY() - previous.getRelativeY());
        if (next != null) next.move(layout.nextX() - next.getRelativeX(), layout.footerY() - next.getRelativeY());
        if (panelFrame != null) { var panel = layout.panel(); panelFrame.move(panel.x() - panelFrame.getRelativeX(), panel.y() - panelFrame.getRelativeY()); panelFrame.setWidth(panel.width()); panelFrame.setHeight(panel.height()); }
    }
    void capture(List<? extends GuiEventListener> children) {
        for (var binding : bindings) {
            var matches = children.stream().filter(child -> child instanceof GuiSlot frame
                    && frame.getRelativeX() + 1 == binding.slot.x && frame.getRelativeY() + 1 == binding.slot.y).map(GuiSlot.class::cast).toList();
            if (matches.size() != 1) throw new IllegalStateException("Astral physical role has no unique native overlay: " + binding.logical);
            binding.frame = matches.getFirst(); binding.frame.active = false;
            binding.frame.hover(ignored -> binding.slot.hasItem() ? List.of() : List.of(roleTooltip(binding.logical)));
        }
        visibility(open && !patternHidden);
    }
    private static Component roleTooltip(int role) {
        String name = AstralModuleLayout.isRelay(role) ? "relay" : role < 42 || role == 56 || role == 57 ? "additional" : role == 42 ? "focus" : role == 43 ? "chisel" : "constellation";
        Component caption = Component.translatable("gui.mekanism_magic.astral_advanced.role." + name);
        return AstralModuleLayout.isRelay(role) ? caption.copy().append(" [" + ((role - 9) / 5 + 1) + ", " + ((role - 9) % 5 + 1) + "]") : caption;
    }
    GuiInsetToggleElement<AstralAdvancedMachineBlockEntity> tab() { return new ModuleTab(); }
    GuiElement panelFrame() {
        if (panelFrame == null) { var panel = layout.panel(); panelFrame = new GuiElement(gui, panel.x(), panel.y(), panel.width(), panel.height()) { }; panelFrame.active = false; panelFrame.visible = visible; }
        // Native Mek's GuiElementHandler discovers this entire visible area for JEI/EMI exclusion.
        // Header, empty matrix center and footer whitespace belong to the real panel, not the ingredient list.
        return panelFrame;
    }
    List<MekanismButton> controls() {
        if (layout.pageCount() == 1) return List.of();
        if (previous == null) {
            previous = new MekanismButton(gui, layout.previousX(), layout.footerY(), AstralModuleLayout.BUTTON_SIZE, AstralModuleLayout.BUTTON_SIZE,
                    Component.literal("‹"), (element, x, y) -> { changePage(-1); return true; }, null);
            next = new MekanismButton(gui, layout.nextX(), layout.footerY(), AstralModuleLayout.BUTTON_SIZE, AstralModuleLayout.BUTTON_SIZE,
                    Component.literal("›"), (element, x, y) -> { changePage(1); return true; }, null);
        }
        visibility(open && !patternHidden); return List.of(previous, next);
    }
    private void changePage(int delta) {
        int page = Math.clamp(layout.page() + delta, 0, layout.pageCount() - 1);
        if (!open || page == layout.page()) return;
        layout = AstralModuleLayout.of(gui.getXSize(), roles, altar, page); positionSlots(); visibility(!patternHidden); extentChanged.run();
    }
    void render(GuiGraphics graphics, int left, int top, Iterable<?> windows) {
        patternHidden = MekEnergisticsGuiCompat.isPatternWindowOpen(windows); visibility(open && !patternHidden);
        if (visible) { var panel = layout.panel(); MagicGuiTheme.renderDockedPanel(graphics, left + panel.x(), top + panel.y(), panel.width(), panel.height(), panel.headerHeight()); }
    }
    void caption(GuiGraphics graphics, Font font) {
        if (!visible) return; var panel = layout.panel();
        MagicGuiTheme.renderPanelCaption(graphics, font, Component.translatable(layout.captionKey()), panel.x(), panel.y(), panel.width(), panel.headerHeight());
        if (layout.pageCount() > 1) MagicGuiTheme.renderPageNumber(graphics, font, layout.page(), layout.pageCount(), panel.x() + panel.width() / 2, layout.footerY() + 2);
    }
    boolean contains(double mouseX, double mouseY, int left, int top) { return visible && layout.panel().contains(mouseX - left, mouseY - top); }
    private void visibility(boolean show) {
        visible = show;
        if (panelFrame != null) panelFrame.visible = visible;
        for (var binding : bindings) {
            boolean available = visible && layout.placement(binding.logical).currentPage(); binding.access.mekanismMagic$setRetainedVisible(available);
            if (binding.frame != null) { binding.frame.visible = available; binding.frame.active = false; }
        }
        if (previous != null) { previous.visible = visible; previous.active = visible && layout.page() > 0; }
        if (next != null) { next.visible = visible; next.active = visible && layout.page() + 1 < layout.pageCount(); }
    }
    void dispose() { for (var binding : bindings) { binding.access.mekanismMagic$restoreRetainedSlot(); if (binding.frame != null) binding.frame.visible = false; } if (panelFrame != null) panelFrame.visible = false; }
    public AstralModuleLayout layout() { return layout; }
    public boolean isOpen() { return open; }
    /** Immutable read-only coordinates plus exact live identities used by native input/rendering. */
    public Snapshot snapshot() {
        return new Snapshot(open, visible, layout, bindings.stream().map(binding -> {
            var position = layout.placement(binding.logical);
            return new RoleSnapshot(binding.logical, position.page(), binding.slot.x, binding.slot.y, binding.originalX, binding.originalY,
                    visible && position.currentPage(), binding.slot, binding.slot.getInventorySlot(), binding.frame);
        }).toList(), previous, next, panelFrame);
    }
    public record RoleSnapshot(int logicalRole, int page, int itemX, int itemY, int originalX, int originalY, boolean visible,
                               InventoryContainerSlot slot, IInventorySlot backing, @Nullable GuiSlot frame) { }
    public record Snapshot(boolean open, boolean visible, AstralModuleLayout layout, List<RoleSnapshot> roles,
                           @Nullable MekanismButton previous, @Nullable MekanismButton next, @Nullable GuiElement panelFrame) { }
    private static final class Binding {
        private final InventoryContainerSlot slot; private final RetainedSlotAccess access; private final int logical, originalX, originalY;
        private @Nullable GuiSlot frame;
        private Binding(InventoryContainerSlot slot, RetainedSlotAccess access, int logical) { this.slot = slot; this.access = access; this.logical = logical; originalX = slot.x; originalY = slot.y; }
    }
    private final class ModuleTab extends GuiInsetToggleElement<AstralAdvancedMachineBlockEntity> {
        private static final ResourceLocation ICON = ResourceLocation.withDefaultNamespace("textures/item/ender_eye.png");
        private ModuleTab() {
            super(AstralMaterialModule.this.gui, tile, AstralMaterialModule.this.gui.getXSize(), 90, 26, 18, false, ICON, ICON, () -> open);
            setTooltip(Tooltip.create(Component.translatable("gui.mekanism_magic.astral_advanced.inventory_module")));
        }
        @Override protected void colorTab(GuiGraphics graphics) { MekanismRenderer.color(graphics, MagicGuiTheme.accentSource()); }
        @Override public void onClick(double x, double y, int button) { open = !open; visibility(open && !patternHidden); extentChanged.run(); }
    }
}
