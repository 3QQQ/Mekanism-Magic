package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.container.MachinePanelLayout;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.inventory.container.SelectedWindowData;
import mekanism.common.inventory.container.slot.ContainerSlotType;
import mekanism.common.inventory.container.slot.HotBarSlot;
import mekanism.common.inventory.container.slot.InventoryContainerSlot;
import mekanism.common.inventory.container.slot.MainInventorySlot;
import mekanism.common.inventory.container.sync.SyncableBoolean;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** A player's view selects which of the factory's physical lane slots are presented. */
public final class UniversalFactoryContainer extends MekanismTileContainer<UniversalFactoryBlockEntity> {
    public static final int PREVIOUS_PAGE = 9470;
    public static final int NEXT_PAGE = 9471;
    public static final int TOGGLE_RETURNS = 9472;
    public static final int LANE_BUTTON = 9480;

    private final Map<IInventorySlot, LaneSlot> laneSlots = new IdentityHashMap<>();
    private int selectedLane;
    private boolean showingReturns;

    public UniversalFactoryContainer(int id, Inventory inventory, UniversalFactoryBlockEntity tile) {
        super(UniversalFactoryRegistries.CONTAINER, id, inventory, tile);
        for (int lane = 0; lane < tile.laneCount(); lane++) {
            for (int input = 0; input < tile.factoryProfile().inputCount(); input++) {
                laneSlots.put(tile.getLaneInput(lane, input), new LaneSlot(lane, Kind.INPUT, input));
            }
            laneSlots.put(tile.getLaneOutput(lane), new LaneSlot(lane, Kind.OUTPUT, -1));
            laneSlots.put(tile.getLaneReturn(lane), new LaneSlot(lane, Kind.RETURN, -1));
        }
    }

    public UniversalFactoryLayout layout() {
        return UniversalFactoryLayout.from(getTileEntity().getBlockState());
    }

    public int selectedLane() { return selectedLane; }
    public int page() { return selectedLane / UniversalFactoryLayout.PAGE_SIZE; }
    public int laneOnCurrentPage(int column) { return layout().laneAt(page(), column); }
    public boolean showingReturns() { return showingReturns; }
    public LaneSlot laneSlot(IInventorySlot slot) { return laneSlots.get(slot); }

    public boolean presents(LaneSlot slot) {
        return false;
    }

    @Override protected int getInventoryXOffset() {
        return MachinePanelLayout.inventoryX(layout().width());
    }

    @Override protected int getInventoryYOffset() {
        return MachinePanelLayout.inventoryY(UniversalFactoryLayout.HEIGHT);
    }

    @Override
    protected void addContainerTrackers() {
        super.addContainerTrackers();
        track(SyncableInt.create(this::selectedLane, value -> selectedLane = Math.clamp(value, 0, tile.laneCount() - 1)));
        track(SyncableBoolean.create(this::showingReturns, value -> showingReturns = value));
    }

    @Override
    public boolean clickMenuButton(Player player, int buttonId) {
        if (UniversalMagicRecipeControls.isDropperButton(buttonId)) {
            return UniversalProductionControls.canChangeMode(this, player)
                    && tile.fluids().useDropper(buttonId - UniversalMagicRecipeControls.DROPPER_BUTTON, this);
        }
        boolean laneButton = buttonId >= LANE_BUTTON && buttonId < LANE_BUTTON + UniversalFactoryLayout.MAX_LANES;
        if (buttonId != PREVIOUS_PAGE && buttonId != NEXT_PAGE && buttonId != TOGGLE_RETURNS
                && !laneButton
                && buttonId < UniversalRecipeSelection.BUTTON_BASE && !UniversalMagicRecipeControls.isCancelButton(buttonId)) {
            return super.clickMenuButton(player, buttonId);
        }
        if (!UniversalProductionControls.canChangeMode(this, player) || !getCarried().isEmpty()) {
            return false;
        }
        if (buttonId >= UniversalRecipeSelection.BUTTON_BASE || UniversalMagicRecipeControls.isCancelButton(buttonId)) {
            return tile.handleRecipeButton(buttonId);
        }
        boolean assembly = tile.factoryProfile() == UniversalMachineProfile.ASSEMBLY;
        if (buttonId == TOGGLE_RETURNS) {
            if (assembly) return false;
            showingReturns = !showingReturns;
            return true;
        }
        UniversalFactoryLayout layout = layout();
        if (laneButton) {
            int requested = buttonId - LANE_BUTTON;
            int selectedPage = page();
            int column = requested - layout.firstLane(selectedPage);
            // The button carries the lane that was displayed, so a late click cannot select a worker on a different page.
            if (layout.laneAt(selectedPage, column) != requested) return false;
            selectedLane = requested;
        } else {
            int target = layout.laneAt(page() + (buttonId == PREVIOUS_PAGE ? -1 : 1), 0);
            if (target < 0) return false;
            selectedLane = target;
        }
        return true;
    }

    @Override
    public void clicked(int slotId, int button, ClickType type, Player player) {
        if (slotId >= 0 && slotId < slots.size() && !presents(slots.get(slotId))) return;
        super.clicked(slotId, button, type, player);
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return presents(slot) && super.canTakeItemForPickAll(stack, slot);
    }

    @Override
    public boolean canDragTo(Slot slot) {
        return presents(slot) && super.canDragTo(slot);
    }

    private boolean presents(Slot slot) {
        if (slot instanceof InventoryContainerSlot inventorySlot) {
            LaneSlot role = laneSlot(inventorySlot.getInventorySlot());
            return role == null || presents(role);
        }
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slotId) {
        if (slotId < 0 || slotId >= slots.size()) return ItemStack.EMPTY;
        Slot source = slots.get(slotId);
        if (!source.hasItem() || !source.mayPickup(player) || !presents(source)
                || !UniversalMediaSlot.permitsMenuClick(source, getCarried(), ClickType.QUICK_MOVE)) return ItemStack.EMPTY;
        if (!(source instanceof MainInventorySlot || source instanceof HotBarSlot)) {
            return super.quickMoveStack(player, slotId);
        }

        SelectedWindowData window = player.level().isClientSide()
                ? getSelectedWindow() : getSelectedWindow(player.getUUID());
        List<InventoryContainerSlot> targets = getInventoryContainerSlots().stream()
                .filter(this::isQuickMoveInput).toList();
        ItemStack stack = source.getItem();
        ItemStack remaining = insertItem(targets, stack, true, window);
        if (remaining.getCount() == stack.getCount()) {
            remaining = insertItem(targets, stack, false, window);
        }
        if (remaining.getCount() == stack.getCount()) {
            remaining = source instanceof MainInventorySlot ? insertItem(getHotBarSlots(), stack, window)
                    : insertItem(getMainInventorySlots(), stack, window);
        }
        return remaining.getCount() == stack.getCount() ? ItemStack.EMPTY
                : transferSuccess(source, player, stack, remaining);
    }

    private boolean isQuickMoveInput(InventoryContainerSlot slot) {
        if (slot == getUpgradeSlot() || slot.getSlotType() == ContainerSlotType.POWER) {
            return true;
        }
        LaneSlot role = laneSlot(slot.getInventorySlot());
        return role == null && (tile.sharedInputs().contains(slot.getInventorySlot()) || slot.getSlotType() == ContainerSlotType.EXTRA);
    }

    public enum Kind { INPUT, OUTPUT, RETURN }

    public record LaneSlot(int lane, Kind kind, int inputIndex) { }
}
