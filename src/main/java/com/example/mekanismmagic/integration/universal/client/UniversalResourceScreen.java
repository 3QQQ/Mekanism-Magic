package com.example.mekanismmagic.integration.universal.client;

import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.client.gui.GuiMachineInstrument;
import com.example.mekanismmagic.client.gui.MagicGuiTheme;
import com.example.mekanismmagic.client.gui.MagicGuiTheme.MachineStatus;
import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.naturesaura.client.NaturesAuraRecipeViewerTypes;
import com.example.mekanismmagic.integration.universal.UniversalMachineProfile;
import com.example.mekanismmagic.integration.universal.UniversalPanelLayout;
import com.example.mekanismmagic.container.MachinePanelLayout.Box;
import com.example.mekanismmagic.container.RetainedSlotAccess;
import com.example.mekanismmagic.integration.universal.UniversalMagicExchangeRecipe;
import com.example.mekanismmagic.integration.universal.UniversalMagicResourceBlockEntity;
import com.example.mekanismmagic.integration.universal.UniversalMagicResourceBlockEntity.ProductionMode;
import com.example.mekanismmagic.integration.universal.UniversalMagicResourceContainer;
import com.example.mekanismmagic.integration.universal.UniversalMagicResources;
import mekanism.api.inventory.IInventorySlot;
import mekanism.client.gui.element.button.MekanismButton;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.ProgressType;
import mekanism.client.gui.element.slot.GuiSlot;
import mekanism.common.MekanismLang;
import mekanism.common.util.text.EnergyDisplay;
import mekanism.common.util.text.TextUtils;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.ArrayList;
import java.util.List;

/** Provides direct access to power generation and the native resource exchange routes. */
public final class UniversalResourceScreen
        extends UniversalWorkbenchScreen<UniversalMagicResourceBlockEntity, UniversalMagicResourceContainer> {
    private static final UniversalPanelLayout PANEL = UniversalPanelLayout.RESOURCE;
    private static final String GUI = "gui.mekanism_magic.production.";
    private final List<RecoverySlot> recoverySlots = new ArrayList<>();
    private MekanismButton exchangeButton;
    private MekanismButton toggle;
    private UniversalPanelControls.Gauge legacyFluid;
    private String displayedAction;
    private ProductionMode displayedRoute;
    private ProductionMode lastExchange;

    public UniversalResourceScreen(UniversalMagicResourceContainer container, Inventory inventory, Component title) {
        super(container, inventory, title, UniversalMagicResourceContainer.SCREEN_HEIGHT);
    }

    @Override protected UniversalPanelLayout workbench() { return PANEL; }
    @Override protected WorkshopGuiSkin.Process workshopProcess() { return WorkshopGuiSkin.Process.RESOURCE; }
    @Override protected boolean usesRetainedModule() { return false; }
    @Override protected boolean showUpArrow() { return false; }
    @Override protected boolean showProgress() { return false; }

    @Override
    protected void addPowerReadout(Box box) {
        var tile = getTileEntity();
        var energy = tile.getNativeEnergyContainer();
        addRenderableWidget(new UniversalPanelControls.BalanceMeter(this, box, text("power_label"),
                () -> EnergyDisplay.of(energy.getEnergy()).getTextComponent(),
                () -> energy.getEnergy() / (double) Math.max(1, energy.getMaxEnergy()),
                () -> MagicGuiTheme.isLight() ? 0xFF287B52 : 0xFF60D493,
                () -> List.of(MekanismLang.USING.translate(EnergyDisplay.of(tile.getLastProcessingEnergyUsed())),
                        EnergyDisplay.of(energy.getEnergy(), energy.getMaxEnergy()).getTextComponent())));
    }

    @Override
    protected void addMachineGuiElements() {
        exchangeButton = addRenderableWidget(UniversalPanelControls.recipeIcon(this, PANEL.selector(),
                () -> text("mode.exchange.hint"), () -> UniversalResourceExchangeWindow.toggle(this, lastExchange)));
        toggle = addRenderableWidget(new MekanismButton(this, 92, 19, 36, 14, Component.empty(), (element, x, y) -> {
            clickMenuButton(getTileEntity().hasPaidContainer() ? UniversalMagicResourceBlockEntity.PRODUCTION_CANCEL_BUTTON
                    : UniversalMagicResourceBlockEntity.PRODUCTION_TOGGLE_BUTTON);
            return true;
        }, null));

        addRenderableWidget(GuiMachineInstrument.stacked(this, PANEL.resourceInput(),
                this::inputLabel, this::inputValue, () -> MagicGuiTheme.isLight() ? 0xff916d45 : 0xffd5b27e, this::inputDetails, this::inputFill, WorkshopGuiSkin::readoutInk));
        addRenderableWidget(GuiMachineInstrument.stacked(this, PANEL.resourceOutput(),
                this::outputLabel, this::outputValue, () -> MagicGuiTheme.isLight() ? 0xff38775e : 0xff8ccba9, this::outputDetails, this::outputFill, WorkshopGuiSkin::readoutInk));
        UniversalMagicResourceBlockEntity tile = getTileEntity();
        var progress = new GuiProgress(() -> (double) tile.getProgress() / tile.getProgressRequired(),
                ProgressType.TALL_RIGHT, this, PANEL.resourceArrow().x(), PANEL.resourceArrow().y());
        var recipes = new ArrayList<mekanism.client.recipe_viewer.type.IRecipeViewerRecipeType<?>>();
        recipes.add(UniversalProductionRecipeViewerTypes.power());
        if (ModCompatibility.naturesAuraLoaded()) recipes.add(NaturesAuraRecipeViewerTypes.UNIVERSAL_AURA_FUEL);
        progress.recipeViewerCategories(recipes.toArray(mekanism.client.recipe_viewer.type.IRecipeViewerRecipeType<?>[]::new));
        addRenderableWidget(progress);

        legacyFluid = addRenderableWidget(new UniversalPanelControls.Gauge(this, PANEL.liquid(2),
                tile::getLegacyStarlightStored, 16_000, 0xFF58A3DE, 0xFF3753A2,
                () -> text("legacy_starlight.amount", tile.getLegacyStarlightStored())));
        addRenderableWidget(new UniversalPanelControls.BalanceMeter(this, PANEL.magic(UniversalMachineProfile.CONVERSION),
                Component.translatable("gui.mekanism_magic.universal.magic"),
                () -> Component.literal(TextUtils.format(tile.getCommonMagicStored())),
                () -> tile.getCommonMagicStored() / (double) UniversalMagicResources.MAGIC_CAPACITY,
                () -> MagicGuiTheme.isLight() ? 0xFF7650AE : 0xFFB08FEC,
                () -> List.of(Component.translatable("gui.mekanism_magic.universal.magic_detail",
                        tile.getCommonMagicStored(), UniversalMagicResources.MAGIC_CAPACITY))));
        displayedAction = null;
        displayedRoute = null;
        updateControls();
    }

    @Override
    public void containerTick() {
        super.containerTick();
        updateControls();
        updateRecoverySlots();
    }

    private void updateControls() {
        UniversalMagicResourceBlockEntity tile = getTileEntity();
        ProductionMode mode = tile.getSelectedProduction();
        if (exchangeButton != null) {
            exchangeButton.active = tile.getProductionModeCount() > 1;
            exchangeButton.visible = exchangeButton.active;
            if (!mode.equals(displayedRoute)) {
                displayedRoute = mode;
                if (mode.exchange() != null || tile.usesLumenFill() || tile.usesAuraFuel() || tile.usesEssenceProduction()) lastExchange = mode;
                var hint = exchangeButton.active ? text("mode.exchange.hint") : text("exchange_unavailable");
                exchangeButton.setTooltip(Tooltip.create(hint));
            }
        }
        if (legacyFluid != null) legacyFluid.visible = tile.usesLumenFill() || tile.getLegacyStarlightStored() > 0;
        if (toggle != null) {
            String action = tile.hasPaidContainer() ? "cancel" : tile.isProductionEnabled() ? "stop" : "start";
            if (!action.equals(displayedAction)) {
                displayedAction = action;
                toggle.setMessage(text(action));
                toggle.setTooltip(Tooltip.create(text(action + ".hint")));
            }
        }
    }

    void selectExchange(ProductionMode mode) {
        int index = UniversalMagicResourceBlockEntity.availableProduction().indexOf(mode);
        if (index >= 0) {
            lastExchange = mode.kind() == UniversalMagicResourceBlockEntity.ProductionKind.COMMON_POWER ? null : mode;
            clickMenuButton(UniversalMagicResourceBlockEntity.PRODUCTION_SELECT_BUTTON + index);
        }
    }

    private boolean isPowerSelected() {
        return exchange() == null && !getTileEntity().usesAuxiliaryContainerSlot();
    }

    @Override
    public void drawMachineHeader(GuiGraphics graphics, Component title, MachineStatus phase, int width) {
        drawWorkbenchTitle(graphics, title);
    }

    private UniversalMagicExchangeRecipe exchange() { return getTileEntity().getSelectedProduction().exchange(); }

    private Component inputLabel() {
        var exchange = exchange();
        if (getTileEntity().usesLumenFill()) return UniversalMagicResources.name(UniversalMagicResources.COMMON);
        if (getTileEntity().usesAuraFuel()) return text("fuel_label");
        if (getTileEntity().usesEssenceProduction()) return text("essence_vessel");
        return exchange == null ? text("power_label") : UniversalMagicResources.name(exchange.input());
    }

    private Component inputValue() {
        UniversalMagicResourceBlockEntity tile = getTileEntity();
        return isPowerSelected() ? EnergyDisplay.of(tile.getNativeEnergyContainer().getEnergy()).getTextComponent()
                : Component.literal(TextUtils.format(tile.getProductionInputStored()));
    }

    private double inputFill() {
        var tile = getTileEntity();
        if (isPowerSelected()) {
            var energy = tile.getNativeEnergyContainer();
            return energy.getEnergy() / (double) Math.max(1, energy.getMaxEnergy());
        }
        return tile.getProductionInputStored() / (double) Math.max(1, tile.getProductionInputCapacity());
    }

    private double outputFill() {
        var tile = getTileEntity();
        return tile.getProductionStored() / (double) Math.max(1, tile.getProductionCapacity());
    }

    private List<Component> inputDetails() {
        UniversalMagicResourceBlockEntity tile = getTileEntity();
        var exchange = exchange();
        if (tile.usesLumenFill()) return List.of(text("lumen_fill_hint"));
        if (tile.usesAuraFuel()) return List.of(text("aura_fuel_hint"));
        if (tile.usesEssenceProduction()) return List.of(text("essence_hint"));
        if (exchange == null) {
            long cost = (long) UniversalMagicResourceBlockEntity.COMMON_BASE_TICKS
                    * UniversalMagicResourceBlockEntity.BASE_ENERGY_PER_TICK;
            return List.of(text("power_cost", EnergyDisplay.of(cost).getTextComponent()));
        }
        int planned = tile.getProductionPlannedInput();
        return List.of(text(planned > 0 ? "per_operation_input" : "per_operation_input_max",
                        planned > 0 ? planned : exchange.inputAmount()),
                text("balance", tile.getProductionInputStored(), tile.getProductionInputCapacity()));
    }

    private Component outputLabel() {
        return getTileEntity().usesLumenFill() ? text("filled_item") : UniversalMagicResources.name(getTileEntity().getSelectedProduction().output());
    }

    private Component outputValue() {
        return Component.literal(TextUtils.format(getTileEntity().getProductionStored()));
    }

    private List<Component> outputDetails() {
        UniversalMagicResourceBlockEntity tile = getTileEntity();
        if (tile.usesEssenceProduction()) {
            return List.of(text("essence_yield"), text("balance", tile.getProductionStored(), tile.getProductionCapacity()));
        }
        if (tile.usesAuraFuel() && tile.getProductionPlannedOutput() == 0) {
            return List.of(text("fuel_varies"), text("balance", tile.getProductionStored(), tile.getProductionCapacity()));
        }
        String amount = !isPowerSelected() && tile.getProductionPlannedOutput() == 0
                ? "per_operation_output_max" : "per_operation_output";
        return List.of(text(amount, outputAmount()),
                text("balance", tile.getProductionStored(), tile.getProductionCapacity()));
    }

    private int outputAmount() {
        int planned = getTileEntity().getProductionPlannedOutput();
        var exchange = exchange();
        if (planned > 0) return planned;
        if (getTileEntity().usesLumenFill()) return 1;
        return exchange == null ? UniversalMagicResourceBlockEntity.COMMON_PER_OPERATION : exchange.outputAmount();
    }

    @Override
    protected MachineStatus machineStatus() {
        if (!getTileEntity().isProductionEnabled()) return MachineStatus.IDLE;
        return switch (getTileEntity().getProductionStatus()) {
            case RUNNING -> MachineStatus.RUNNING;
            case NEEDS_POWER -> MachineStatus.NO_POWER;
            case IDLE -> MachineStatus.IDLE;
            default -> MachineStatus.WAITING;
        };
    }

    @Override
    protected void addSlots() {
        super.addSlots();
        recoverySlots.clear();
        for (var child : children()) {
            if (child instanceof GuiSlot visual) {
                trackRecoverySlot(visual, 0);
                trackRecoverySlot(visual, 1);
                trackRecoverySlot(visual, NativeMagicMachineBlockEntity.OUTPUT_SLOT);
            }
        }
        updateRecoverySlots();
    }

    private void trackRecoverySlot(GuiSlot visual, int index) {
        var inventory = getTileEntity().getLogicalSlot(index);
        if (inventory == null || !isGuiSlotForInventory(visual, inventory)) return;
        for (var slot : menu.getInventoryContainerSlots()) {
            if (slot.getInventorySlot() == inventory && slot instanceof RetainedSlotAccess access) {
                access.mekanismMagic$positionRetainedSlot(slot.x, slot.y, !inventory.isEmpty());
                recoverySlots.add(new RecoverySlot(index, visual, inventory, access));
                break;
            }
        }
    }

    private void updateRecoverySlots() {
        for (var recovery : recoverySlots) {
            boolean visible = !recovery.inventory().isEmpty() || recovery.index() == 0 && getTileEntity().usesPrimaryContainerSlot()
                    || recovery.index() == 1 && getTileEntity().usesAuxiliaryContainerSlot()
                    || recovery.index() == NativeMagicMachineBlockEntity.OUTPUT_SLOT && getTileEntity().usesPrimaryContainerSlot();
            recovery.visual().visible = visible;
            recovery.access().mekanismMagic$setRetainedVisible(visible);
        }
    }

    @Override public void removed() {
        recoverySlots.forEach(slot -> slot.access().mekanismMagic$restoreRetainedSlot());
        super.removed();
    }

    private record RecoverySlot(int index, GuiSlot visual, IInventorySlot inventory, RetainedSlotAccess access) { }

    static Component text(String key, Object... args) {
        return Component.translatable(GUI + key, args);
    }
}
