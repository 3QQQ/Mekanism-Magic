package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.arsnouveau.ArsNouveauMachineConfig;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import com.example.mekanismmagic.integration.common.resource.EssenceResourceHost;
import com.example.mekanismmagic.integration.common.resource.EssenceResources;
import com.example.mekanismmagic.integration.common.resource.LumenResourceHost;
import com.example.mekanismmagic.integration.common.resource.LumenResources;
import com.example.mekanismmagic.integration.forbiddenarcanus.EssenceFluidCodec;
import com.example.mekanismmagic.integration.naturesaura.NatureAuraFuelCatalog;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableBoolean;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Owns the Common Magic supply and the directional exchange bank. */
public final class UniversalMagicResourceBlockEntity extends NativeMagicMachineBlockEntity
        implements UniversalMagicResourceHost, EssenceResourceHost, LumenResourceHost {
    public static final int BASE_ENERGY_PER_TICK = 5_000;
    public static final long ENERGY_CAPACITY = 40_000_000L;
    public static final int COMMON_PER_OPERATION = 1_000;
    public static final int COMMON_BASE_TICKS = 100;
    public static final int PRODUCTION_PREVIOUS_BUTTON = 9450;
    public static final int PRODUCTION_NEXT_BUTTON = 9451;
    public static final int PRODUCTION_TOGGLE_BUTTON = 9452;
    public static final int PRODUCTION_CANCEL_BUTTON = 9453;
    public static final int PRODUCTION_SELECT_BUTTON = 9500;
    private static final int LEGACY_AURA_RECOVERY_RATE = 1_000;
    public static final int LUMEN_FILL_TICKS = 80;
    private static final int STATE_SCHEMA = 2;
    private static final String BANK_TAG = "universal_magic_bank";
    private static final String STATE_TAG = "universal_production";
    private static final String LEGACY_SOURCE_RECIPE = "mekanism_magic:production/source/ars_nouveau/source";
    private static final ProductionMode POWER = new ProductionMode(
            ResourceLocation.parse("mekanism_magic:production/common_magic_from_fe"), UniversalMagicResources.COMMON,
            "gui.mekanism_magic.production.mode.common_power", ProductionKind.COMMON_POWER, null);
    private static final ProductionMode LUMEN_FILL = new ProductionMode(
            ResourceLocation.parse("mekanism_magic:production/lumen_fill"), UniversalMagicResources.COMMON,
            "gui.mekanism_magic.production.mode.lumen_fill", ProductionKind.LUMEN_FILL, null);
    private static final ProductionMode AURA_FUEL = new ProductionMode(
            ResourceLocation.parse("mekanism_magic:production/aura_fuel"), UniversalMagicResources.COMMON,
            "gui.mekanism_magic.production.mode.aura_fuel", ProductionKind.AURA_FUEL, null);
    private static List<UniversalMagicExchangeRecipe> cachedExchanges = List.of();
    private static List<ProductionMode> cachedModes = List.of(POWER);

    public enum ProductionKind { COMMON_POWER, EXCHANGE, AURA_BOTTLE, LUMEN_FILL, AURA_FUEL, ESSENCE }
    public enum ProductionStatus { IDLE, RUNNING, NEEDS_POWER, NEEDS_FUEL, NEEDS_ENVIRONMENT, OUTPUT_BLOCKED }
    public record ProductionMode(ResourceLocation id, ResourceLocation output, String titleKey,
                                 ProductionKind kind, @Nullable UniversalMagicExchangeRecipe exchange) { }

    private final Map<ResourceLocation, Integer> bank = new LinkedHashMap<>();
    private final Map<ResourceLocation, Integer> extractedThisTick = new LinkedHashMap<>();
    private final Map<ResourceLocation, Integer> refundedThisTick = new LinkedHashMap<>();
    private final IFluidHandler recovery = new ResourceFluidPort();
    private long extractionTick = Long.MIN_VALUE;
    private ResourceLocation selectedId = POWER.id();
    private boolean enabled = true;
    private int activeUnits;
    private long remainingAuraFuel;
    private ResourceLocation paidAuraType;
    private int liquidStarlight;
    private int syncedStored;
    private int syncedCommonMagic;
    private int syncedInput;
    private int plannedInput;
    private int plannedOutput;
    private ProductionStatus status = ProductionStatus.IDLE;
    private boolean updating;
    private boolean syncedPaidContainer;
    private boolean syncedReservedSeed;
    private UniversalResourceContainerWork paidContainer;
    private final List<ItemStack> containerReturns = new ArrayList<>();
    private final Map<ResourceLocation, Integer> flowerFatigue = new LinkedHashMap<>();
    private CompoundTag deferredContainerState;

    public UniversalMagicResourceBlockEntity(BlockPos pos, BlockState state) {
        super(UniversalProductionRegistries.RESOURCE_BLOCK.get().builtInRegistryHolder(), pos, state);
    }

    @Override
    protected void createMachineSlots(InventorySlotHelper helper, IContentsListener listener) {
        // Preserve the old physical item order so a loaded block or machine item
        // restores the two old inputs and returned container into the same slots.
        var legacyInput = registerLogicalSlot(helper, 0, BasicInventorySlot.at(
                (stack, automation) -> automation == AutomationType.MANUAL,
                (stack, automation) -> acceptsPrimaryContainer(stack), stack -> true, listener, 54, 73));
        var auxiliary = registerLogicalSlot(helper, 1, new UniversalMediaSlot(
                this::acceptsAuxiliaryContainer, this::reservedSeed, listener, 76, 73));
        outputSlot = registerLogicalSlot(helper, OUTPUT_SLOT, OutputInventorySlot.at(listener, 124, 73));
        setupNativeItemIO(List.of(legacyInput, auxiliary), List.of(outputSlot), List.of());
    }

    @Override protected int energySlotX() { return 24; }
    @Override protected int energySlotY() { return 73; }
    @Override protected int baseEnergyPerTick() { return BASE_ENERGY_PER_TICK; }
    @Override protected Optional<MachineRecipeResult> findRecipe(ItemStackHandler inventory) { return Optional.empty(); }
    @Override public boolean mekanismMagicSupportsPatternAutomation() { return false; }

    public static synchronized List<ProductionMode> availableProduction() {
        List<UniversalMagicExchangeRecipe> exchanges = UniversalMagicExchangeRecipe.available();
        if (!exchanges.equals(cachedExchanges)) {
            List<ProductionMode> modes = new ArrayList<>();
            modes.add(POWER);
            if (ModCompatibility.astralSorceryIntegrationEnabled()) modes.add(LUMEN_FILL);
            if (ModCompatibility.naturesAuraLoaded()) modes.add(AURA_FUEL);
            for (var recipe : exchanges) {
                modes.add(new ProductionMode(recipe.id(), recipe.output(), "gui.mekanism_magic.production.mode.exchange",
                        ProductionKind.EXCHANGE, recipe));
                if (UniversalMagicResources.COMMON.equals(recipe.input()) && EssenceResources.channel(recipe.output()) >= 0) {
                    var id = ResourceLocation.fromNamespaceAndPath("mekanism_magic", "production/" + recipe.output().getPath());
                    modes.add(new ProductionMode(id, recipe.output(), "gui.mekanism_magic.production.mode.essence",
                            ProductionKind.ESSENCE, null));
                }
                if (UniversalMagicResources.isAura(recipe.input()) || UniversalMagicResources.isAura(recipe.output())) {
                    var bottle = UniversalAuraBottles.bottleExchange(recipe);
                    modes.add(new ProductionMode(bottle.id(), bottle.output(), "gui.mekanism_magic.production.mode.aura_bottle",
                            ProductionKind.AURA_BOTTLE, bottle));
                }
            }
            cachedExchanges = List.copyOf(exchanges);
            cachedModes = List.copyOf(modes);
        }
        return cachedModes;
    }

    public ProductionMode getSelectedProduction() {
        for (ProductionMode mode : availableProduction()) if (mode.id().equals(selectedId)) return mode;
        return POWER;
    }

    public int getProductionModeCount() { return availableProduction().size(); }
    public boolean isProductionEnabled() { return enabled; }
    public ProductionStatus getProductionStatus() { return status; }
    public int getProductionStored() {
        if (level != null && level.isClientSide()) return syncedStored;
        var mode = getSelectedProduction();
        if (mode.kind() == ProductionKind.LUMEN_FILL) return outputSlot.getCount();
        if (mode.kind() == ProductionKind.AURA_BOTTLE && UniversalAuraBottles.filling(mode.exchange())) {
            return UniversalAuraBottles.amount(outputSlot.getStack(), mode.output()) * outputSlot.getCount();
        }
        if (usesTotemSlot() && !outputSlot.isEmpty() && ModCompatibility.goetyIntegrationEnabled()
                && UniversalMagicResources.GOETY_SOUL.equals(getSelectedProduction().output())) {
            return UniversalGoetyTotem.stored(outputSlot.getStack());
        }
        return getResource(mode.output());
    }
    public int getProductionCapacity() {
        var mode = getSelectedProduction();
        if (mode.kind() == ProductionKind.LUMEN_FILL) return Math.max(1, outputSlot.getStack().getMaxStackSize());
        if (mode.kind() == ProductionKind.AURA_BOTTLE && UniversalAuraBottles.filling(mode.exchange())) {
            return UniversalAuraBottles.CAPACITY * UniversalAuraBottles.output(mode.exchange()).getMaxStackSize();
        }
        return Math.max(getProductionStored(), getResourceCapacity(mode.output()));
    }
    public int getProductionInputStored() {
        if (level != null && level.isClientSide()) return syncedInput;
        if (usesAuraFuel()) return getLogicalSlot(0).getCount();
        if (usesEssenceProduction()) return getLogicalSlot(0).getCount();
        var mode = getSelectedProduction();
        var exchange = mode.exchange();
        if (mode.kind() == ProductionKind.LUMEN_FILL) return getResource(UniversalMagicResources.COMMON);
        if (mode.kind() == ProductionKind.AURA_BOTTLE && !UniversalAuraBottles.filling(exchange)) {
            var stack = getLogicalSlot(0).getStack();
            return UniversalAuraBottles.amount(stack, exchange.input()) * stack.getCount();
        }
        return exchange == null ? 0 : getResource(exchange.input());
    }
    public int getProductionInputCapacity() {
        var mode = getSelectedProduction();
        var exchange = mode.exchange();
        if (mode.kind() == ProductionKind.LUMEN_FILL) return UniversalMagicResources.MAGIC_CAPACITY;
        if (mode.kind() == ProductionKind.AURA_FUEL || mode.kind() == ProductionKind.ESSENCE) {
            var input = getLogicalSlot(0);
            return input.getLimit(input.getStack());
        }
        if (mode.kind() == ProductionKind.AURA_BOTTLE && !UniversalAuraBottles.filling(exchange)) {
            return UniversalAuraBottles.CAPACITY * UniversalAuraBottles.input(exchange).getMaxStackSize();
        }
        return exchange == null ? 0 : Math.max(getProductionInputStored(), getResourceCapacity(exchange.input()));
    }
    public int getProductionPlannedInput() { return enabled ? plannedInput : 0; }
    public int getProductionPlannedOutput() { return enabled ? plannedOutput : 0; }
    public int getLegacyStarlightStored() { return liquidStarlight; }

    public int getCommonMagicStored() {
        return level != null && level.isClientSide ? syncedCommonMagic : getResource(UniversalMagicResources.COMMON);
    }

    public int restoreConvertedStarlight(int requested) {
        if (!hasServerOwner() || !ModCompatibility.astralSorceryIntegrationEnabled()) return 0;
        int restored = Math.clamp(requested, 0, room(UniversalMagicResources.STARLIGHT));
        change(UniversalMagicResources.STARLIGHT, restored);
        return restored;
    }
    public IFluidHandler legacyStarlightRecovery() { return recovery; }

    /** Only refunds an unaccepted reservation to its own output bank. */
    public int restoreGeneratedLightwellFluid(ResourceLocation id, int requested) {
        if (!hasServerOwner() || !ModCompatibility.astralSorceryIntegrationEnabled()
                || !UniversalMagicResources.isLightwellWaterOrLava(id)) return 0;
        int restored = Math.clamp(requested, 0, room(id));
        change(id, restored);
        return restored;
    }

    private int modeIndex() { return availableProduction().indexOf(getSelectedProduction()); }

    private void setModeIndex(int index) {
        if (index >= 0 && index < availableProduction().size()) selectedId = availableProduction().get(index).id();
    }

    static boolean isProductionButton(int buttonId) {
        return buttonId == PRODUCTION_PREVIOUS_BUTTON || buttonId == PRODUCTION_NEXT_BUTTON
                || buttonId == PRODUCTION_TOGGLE_BUTTON || buttonId == PRODUCTION_CANCEL_BUTTON
                || buttonId >= PRODUCTION_SELECT_BUTTON
                && buttonId - PRODUCTION_SELECT_BUTTON < availableProduction().size();
    }

    public boolean handleProductionButton(int buttonId) {
        if (!(level instanceof ServerLevel) || isRemoved() || updating) return false;
        if (buttonId == PRODUCTION_CANCEL_BUTTON) return cancelContainer();
        if (buttonId == PRODUCTION_TOGGLE_BUTTON) {
            if (paidContainer != null) return false;
            selectedId = getSelectedProduction().id();
            enabled = !enabled;
        } else {
            int modeCount = getProductionModeCount();
            int current = modeIndex();
            int target;
            if (buttonId >= PRODUCTION_SELECT_BUTTON) {
                target = buttonId - PRODUCTION_SELECT_BUTTON;
                if (target >= modeCount) return false;
                if (target == current && enabled) return true;
            } else if (modeCount > 1 && buttonId == PRODUCTION_PREVIOUS_BUTTON) {
                target = Math.floorMod(current - 1, modeCount);
            } else if (modeCount > 1 && buttonId == PRODUCTION_NEXT_BUTTON) {
                target = (current + 1) % modeCount;
            } else {
                return false;
            }
            setModeIndex(target);
            enabled = true;
            if (paidContainer == null) clearWork();
        }
        status = ProductionStatus.IDLE;
        invalidateCapabilities();
        setChanged();
        return true;
    }

    @Override
    public void addContainerTrackers(MekanismContainer container) {
        super.addContainerTrackers(container);
        container.track(SyncableInt.create(this::modeIndex, this::setModeIndex));
        container.track(SyncableBoolean.create(this::isProductionEnabled, value -> enabled = value));
        container.track(SyncableBoolean.create(this::hasPaidContainer, value -> syncedPaidContainer = value));
        container.track(SyncableBoolean.create(() -> reservedSeed() > 0, value -> syncedReservedSeed = value));
        container.track(SyncableInt.create(this::getProductionStored, value -> syncedStored = Math.max(0, value)));
        container.track(SyncableInt.create(this::getCommonMagicStored, value -> syncedCommonMagic = Math.max(0, value)));
        container.track(SyncableInt.create(this::getProductionInputStored, value -> syncedInput = Math.max(0, value)));
        container.track(SyncableInt.create(this::getProductionPlannedInput, value -> plannedInput = Math.max(0, value)));
        container.track(SyncableInt.create(this::getProductionPlannedOutput, value -> plannedOutput = Math.max(0, value)));
        container.track(SyncableInt.create(this::getLegacyStarlightStored, value -> liquidStarlight = Math.max(0, value)));
        container.track(SyncableInt.create(() -> status.ordinal(),
                value -> status = ProductionStatus.values()[Math.clamp(value, 0, ProductionStatus.values().length - 1)]));
    }

    @Override
    protected boolean onUpdateServer() {
        if (updating) return false;
        updating = true;
        try {
            boolean changed = nativeBaseUpdate();
            clearNativeRecipeWarnings();
            if (!(level instanceof ServerLevel) || isRemoved()) return finishServerUpdate(changed, false);
            if (getComponent() != null) {
                var legacy = com.example.mekanismmagic.upgrade.MagicUpgrades.environment();
                int installed = getComponent().getUpgrades(legacy);
                if (installed > 0) {
                    getComponent().removeUpgrade(legacy, true);
                    changed |= getComponent().getUpgrades(legacy) != installed;
                }
            }
            if (deferredContainerState != null) {
                var state = new CompoundTag();
                state.put("container_work", deferredContainerState);
                loadContainerState(state, level.registryAccess());
            }
            changed |= recoverPaidAura();
            changed |= flushContainerReturns();
            if (!enabled || !canFunction()) {
                status = ProductionStatus.IDLE;
                return finishServerUpdate(changed, false);
            }
            ProductionMode mode = getSelectedProduction();
            var exchange = mode.exchange();
            if (paidContainer != null) changed |= advanceContainer();
            else if (!containerReturns.isEmpty()) stop(ProductionStatus.OUTPUT_BLOCKED);
            else if (mode.kind() == ProductionKind.AURA_BOTTLE || mode.kind() == ProductionKind.LUMEN_FILL
                    || mode.kind() == ProductionKind.AURA_FUEL || mode.kind() == ProductionKind.ESSENCE) changed |= startContainer(mode);
            else if (exchange != null && isTotemExchange(exchange)) changed |= processTotem(exchange);
            else changed |= processRoute(mode);
            if (changed) setChanged();
            return finishServerUpdate(changed, status == ProductionStatus.RUNNING);
        } finally {
            updating = false;
        }
    }

    private boolean recoverPaidAura() {
        if (remainingAuraFuel <= 0 || paidAuraType == null || !UniversalMagicResources.isAura(paidAuraType)) return false;
        int amount = (int) Math.min(Math.min(remainingAuraFuel, LEGACY_AURA_RECOVERY_RATE), room(paidAuraType));
        if (amount <= 0) return false;
        remainingAuraFuel -= amount;
        change(paidAuraType, amount);
        if (remainingAuraFuel == 0) paidAuraType = null;
        return true;
    }

    public boolean usesTotemSlot() {
        var exchange = getSelectedProduction().exchange();
        return exchange != null && isTotemExchange(exchange);
    }

    public boolean usesLumenFill() { return getSelectedProduction().kind() == ProductionKind.LUMEN_FILL; }

    public boolean usesAuraFuel() { return getSelectedProduction().kind() == ProductionKind.AURA_FUEL; }

    public boolean usesEssenceProduction() { return getSelectedProduction().kind() == ProductionKind.ESSENCE; }

    public boolean usesPrimaryContainerSlot() {
        return usesTotemSlot() || usesLumenFill() || usesAuraFuel() || usesEssenceProduction()
                || getSelectedProduction().kind() == ProductionKind.AURA_BOTTLE;
    }

    public boolean usesAuxiliaryContainerSlot() {
        return usesLumenFill() || usesAuraFuel();
    }

    public boolean hasPaidContainer() {
        return level != null && level.isClientSide() ? syncedPaidContainer : paidContainer != null;
    }

    private int reservedSeed() {
        if (level != null && level.isClientSide()) return syncedReservedSeed ? 1 : 0;
        return paidContainer != null && !paidContainer.seed().isEmpty() ? 1 : 0;
    }

    private boolean acceptsPrimaryContainer(ItemStack stack) {
        var mode = getSelectedProduction();
        if (mode.kind() == ProductionKind.AURA_BOTTLE) return UniversalAuraBottles.accepts(mode.exchange(), stack);
        if (mode.kind() == ProductionKind.AURA_FUEL) return UniversalNatureFuel.accepts(stack);
        if (mode.kind() == ProductionKind.ESSENCE) {
            return UniversalForbiddenEssence.vesselDemand(stack, EssenceResources.channel(mode.output())) > 0;
        }
        if (mode.kind() == ProductionKind.LUMEN_FILL) {
            return ModCompatibility.astralSorceryIntegrationEnabled() && UniversalAstralLumenItems.acceptsFillTarget(stack);
        }
        return usesTotemSlot() && ModCompatibility.goetyIntegrationEnabled() && UniversalGoetyTotem.accepts(stack);
    }

    private boolean acceptsAuxiliaryContainer(ItemStack stack) {
        if (usesAuraFuel()) return UniversalNatureFuel.acceptsAuxiliary(stack);
        if (usesLumenFill()) {
            return ModCompatibility.astralSorceryIntegrationEnabled() && UniversalAstralLumenItems.isCrystal(stack);
        }
        return false;
    }

    /** Pays an exact AE processing order using the current mode and one detached batch. */
    public boolean admitContainerOrder(List<ItemStack> items, List<FluidStack> liquids, PatternStack expected, Direction side) {
        if (!hasServerOwner() || updating || !enabled || !canFunction() || paidContainer != null
                || deferredContainerState != null || !containerReturns.isEmpty() || !getLogicalSlot(0).isEmpty()
                || !getInventorySlots(side).contains(getLogicalSlot(0)) || liquids.size() > 1) return false;
        var mode = getSelectedProduction();
        UniversalResourceContainerWork work;
        if (items.size() != 1) return false;
        var input = items.getFirst();
        if (input.isEmpty() || input.getCount() != 1) return false;
        long usage = MekanismUtils.getEnergyPerTick(this, UniversalMagicMachineBlockEntity.BASE_ENERGY_PER_TICK);
        work = switch (mode.kind()) {
            case AURA_BOTTLE, ESSENCE, LUMEN_FILL -> planVessel(mode, input, Integer.MAX_VALUE, usage);
            case EXCHANGE -> isTotemExchange(mode.exchange()) ? planTotemOrder(mode.exchange(), input, usage) : null;
            default -> null;
        };

        if (work == null || work.result().isEmpty() || work.ticks() > NativeProcessProjection.MAX_DURATION
                || work.result().getCount() != expected.amount()
                || !ItemStack.isSameItemSameComponents(work.result(), expected.stack())) return false;

        int postedEssence = 0;
        int postedStarlight = 0;
        if (!liquids.isEmpty()) {
            var posted = liquids.getFirst();
            if (mode.kind() == ProductionKind.LUMEN_FILL && posted.getAmount() == work.starlight()
                    && FluidStack.isSameFluidSameComponents(posted, new FluidStack(LegacyAstralFluid.starlight(), 1))
                    && room(UniversalMagicResources.STARLIGHT) >= posted.getAmount()) {
                postedStarlight = posted.getAmount();
            } else if (mode.kind() == ProductionKind.ESSENCE && EssenceFluidCodec.available()
                    && posted.getAmount() == work.resourceDebit()
                    && FluidStack.isSameFluidSameComponents(posted, EssenceFluidCodec.canonicalStack(EssenceResources.channel(work.resource()), 1))
                    && room(work.resource()) >= posted.getAmount()) {
                postedEssence = posted.getAmount();
            } else return false;
        }
        if (!canPayContainer(work, postedEssence, postedStarlight)) return false;
        beginContainer(work, postedEssence, postedStarlight);
        return true;
    }

    private @Nullable UniversalResourceContainerWork planVessel(ProductionMode mode, ItemStack input, int availableEssence, long usage) {
        return switch (mode.kind()) {
            case AURA_BOTTLE -> {
                var exchange = mode.exchange();
                boolean filling = UniversalAuraBottles.filling(exchange);
                yield new UniversalResourceContainerWork(input, UniversalAuraBottles.output(exchange), ItemStack.EMPTY,
                        filling ? exchange.inputAmount() : 0, filling ? 0 : exchange.outputAmount(), 0,
                        exchange.inputAmount(), exchange.outputAmount(), Math.max(1, MekanismUtils.getTicks(this, exchange.duration())), usage);
            }
            case ESSENCE -> UniversalForbiddenEssence.fill(input, EssenceResources.channel(mode.output()), availableEssence,
                    Math.max(1, MekanismUtils.getTicks(this, UniversalForbiddenEssence.VESSEL_TICKS)));
            case LUMEN_FILL -> {
                var seed = getLogicalSlot(1).getStack().copyWithCount(1);
                var filled = UniversalAstralLumenItems.fill(seed, input).orElse(null);
                yield filled == null ? null : new UniversalResourceContainerWork(input, filled.result(), seed, filled.amount(), 0,
                        UniversalAstralLumenItems.starlightCost(), filled.amount(), 1,
                        Math.max(1, MekanismUtils.getTicks(this, LUMEN_FILL_TICKS)), usage);
            }
            default -> null;
        };
    }

    private @Nullable UniversalResourceContainerWork planTotemOrder(UniversalMagicExchangeRecipe exchange, ItemStack totem, long usage) {
        boolean charge = UniversalMagicResources.GOETY_SOUL.equals(exchange.output());
        int previous = UniversalGoetyTotem.stored(totem);
        int amount = totemTransfer(charge, UniversalGoetyTotem.capacity(totem), previous);
        if (amount <= 0) return null;
        var result = UniversalGoetyTotem.withSouls(totem, previous + (charge ? amount : -amount));
        return new UniversalResourceContainerWork(totem, result, ItemStack.EMPTY, charge ? amount : 0,
                charge ? 0 : amount, 0, amount, amount, Math.max(1, MekanismUtils.getTicks(this, exchange.duration())), usage);
    }

    private int totemTransfer(boolean charge, int capacity, int stored) {
        if (capacity <= 0) return 0;
        int limit = charge ? Math.max(0, capacity - stored) : stored;
        int fuel = charge ? getResource(UniversalMagicResources.COMMON) : room(UniversalMagicResources.COMMON);
        return Math.min(COMMON_PER_OPERATION, Math.min(limit, fuel));
    }

    private boolean startContainer(ProductionMode mode) {
        var slot = getLogicalSlot(0);
        var input = slot.getStack().copyWithCount(1);
        if (input.isEmpty() || !acceptsPrimaryContainer(input)) {
            return stop(ProductionStatus.NEEDS_FUEL);
        }
        long usage = MekanismUtils.getEnergyPerTick(this, UniversalMagicMachineBlockEntity.BASE_ENERGY_PER_TICK);
        UniversalResourceContainerWork work;
        if (mode.kind() == ProductionKind.ESSENCE) {
            int channel = EssenceResources.channel(mode.output());
            work = planVessel(mode, input, getResource(mode.output()), usage);

        } else if (mode.kind() == ProductionKind.AURA_FUEL) {
            work = UniversalNatureFuel.prepare(input, getLogicalSlot(1).getStack(), flowerFatigue,
                    ticks -> MekanismUtils.getTicks(this, ticks)).orElse(null);
            if (work == null) return stop(ProductionStatus.NEEDS_FUEL);
        } else {
            if (mode.kind() == ProductionKind.LUMEN_FILL && !outputSlot.isEmpty()) return stop(ProductionStatus.OUTPUT_BLOCKED);
            work = planVessel(mode, input, 0, usage);
        }
        if (work == null || work.result().isEmpty() && work.resourceCredit() == 0 && !work.astralProduction()) {
            return stop(ProductionStatus.NEEDS_FUEL);
        }
        if (!canPayContainer(work, 0, 0)) return false;
        var auxiliary = getLogicalSlot(1);
        if (!work.input().isEmpty() && !ItemStack.isSameItemSameComponents(slot.getStack(), work.input())) return false;
        if (!work.seed().isEmpty() && !ItemStack.isSameItemSameComponents(auxiliary.getStack(), work.seed())) return false;
        if (!work.auxiliary().isEmpty() && (!ItemStack.isSameItemSameComponents(auxiliary.getStack(), work.auxiliary())
                || auxiliary.getCount() < work.auxiliary().getCount())) return false;
        beginContainer(work, 0, 0);
        if (!work.input().isEmpty()) slot.shrinkStack(1, Action.EXECUTE);
        if (!work.auxiliary().isEmpty()) auxiliary.shrinkStack(work.auxiliary().getCount(), Action.EXECUTE);
        advanceContainer();
        return true;
    }

    private boolean canPayContainer(UniversalResourceContainerWork work, int postedEssence, int postedStarlight) {
        if (work.resourceDebit() - postedEssence > getResource(work.resource()) || work.starlight() - postedStarlight > liquidStarlight
                || work.nativeDebits().entrySet().stream().anyMatch(cost -> getResource(cost.getKey()) < cost.getValue())) {
            return stop(ProductionStatus.NEEDS_FUEL);
        }
        if (!hasContainerSpace(work.result()) || work.resourceCredit() > room(work.resource())) {
            return stop(ProductionStatus.OUTPUT_BLOCKED);
        }
        if (work.energyPerTick() > 0 && (energyContainer == null
                || energyContainer.extract(work.energyPerTick(), Action.SIMULATE, AutomationType.INTERNAL) != work.energyPerTick())) {
            return stop(ProductionStatus.NEEDS_POWER);
        }
        return true;
    }

    private void beginContainer(UniversalResourceContainerWork work, int postedEssence, int postedStarlight) {
        clearWork();
        paidContainer = work;
        change(work.resource(), postedEssence - work.resourceDebit());
        work.nativeDebits().forEach((id, amount) -> change(id, -amount));
        change(UniversalMagicResources.STARLIGHT, postedStarlight - work.starlight());
        setChanged();
    }

    private boolean advanceContainer() {
        var work = paidContainer;
        plannedInput = work.shownInput();
        plannedOutput = work.shownOutput();
        progressRequired = work.ticks();
        if (!work.seed().isEmpty() && !ItemStack.isSameItemSameComponents(getLogicalSlot(1).getStack(), work.seed())) {
            return stop(ProductionStatus.NEEDS_FUEL);
        }
        if (!hasContainerSpace(work.result()) || work.resourceCredit() > room(work.resource())) {
            return stop(ProductionStatus.OUTPUT_BLOCKED);
        }
        if (work.energyPerTick() > 0 && !spend(work.energyPerTick())) return false;
        if (++progress >= progressRequired) {
            paidContainer = null;
            placeContainer(work.result());
            change(work.resource(), work.resourceCredit());
            if (work.shatterSeed()) getLogicalSlot(1).shrinkStack(1, Action.EXECUTE);
            if (work.flower() != null) NatureAuraFuelCatalog.recordFlowerUse(flowerFatigue, work.flower());
            clearWork();
        }
        status = ProductionStatus.RUNNING;
        return true;
    }

    private boolean cancelContainer() {
        if (paidContainer == null) return false;
        var work = paidContainer;
        paidContainer = null;
        if (!work.input().isEmpty()) containerReturns.add(work.input().copy());
        if (!work.auxiliary().isEmpty()) containerReturns.add(work.auxiliary().copy());
        change(work.resource(), work.resourceDebit());
        work.nativeDebits().forEach(this::change);
        change(UniversalMagicResources.STARLIGHT, work.starlight());
        clearWork();
        enabled = false;
        status = ProductionStatus.IDLE;
        invalidateCapabilities();
        setChanged();
        return true;
    }

    private boolean flushContainerReturns() {
        if (containerReturns.isEmpty() || !hasContainerSpace(containerReturns.getFirst())) return false;
        placeContainer(containerReturns.removeFirst());
        return true;
    }

    private boolean hasContainerSpace(ItemStack result) {
        if (result.isEmpty()) return true;
        var stack = outputSlot.getStack();
        return (stack.isEmpty() || ItemStack.isSameItemSameComponents(stack, result))
                && (long) stack.getCount() + result.getCount() <= Math.min(outputSlot.getLimit(result), result.getMaxStackSize());
    }

    private void placeContainer(ItemStack result) {
        if (!result.isEmpty()) outputSlot.setStack(result.copyWithCount(outputSlot.getCount() + result.getCount()));
    }

    private static boolean isTotemExchange(UniversalMagicExchangeRecipe exchange) {
        return UniversalMagicResources.GOETY_SOUL.equals(exchange.input()) || UniversalMagicResources.GOETY_SOUL.equals(exchange.output());
    }

    private boolean processTotem(UniversalMagicExchangeRecipe exchange) {
        var slot = getLogicalSlot(0);
        var stack = slot.getStack().copy();
        int available = UniversalGoetyTotem.stored(stack);
        int capacity = UniversalGoetyTotem.capacity(stack);
        if (capacity == 0) return stop(ProductionStatus.NEEDS_FUEL);
        boolean charge = UniversalMagicResources.GOETY_SOUL.equals(exchange.output());
        int limit = charge ? Math.max(0, capacity - available) : available;
        int amount = totemTransfer(charge, capacity, available);
        if (amount <= 0) return stop(limit == 0 || !charge && room(UniversalMagicResources.COMMON) == 0
                ? ProductionStatus.OUTPUT_BLOCKED : ProductionStatus.NEEDS_FUEL);
        if (!outputSlot.isEmpty()) return stop(ProductionStatus.OUTPUT_BLOCKED);
        String signature = exchange.id() + "|" + capacity + "|" + available + "|" + amount;
        if (!signature.equals(activeRecipe)) {
            clearWork();
            activeRecipe = signature;
        }
        plannedInput = amount;
        plannedOutput = amount;
        progressRequired = Math.max(1, MekanismUtils.getTicks(this, exchange.duration()));
        if (!spend(MekanismUtils.getEnergyPerTick(this, UniversalMagicMachineBlockEntity.BASE_ENERGY_PER_TICK))) return false;
        status = ProductionStatus.RUNNING;
        if (++progress < progressRequired) return true;
        if (!ItemStack.matches(slot.getStack(), stack) || !outputSlot.isEmpty()) return stop(ProductionStatus.OUTPUT_BLOCKED);
        var output = UniversalGoetyTotem.withSouls(stack, available + (charge ? amount : -amount));
        change(UniversalMagicResources.COMMON, charge ? -amount : amount);
        slot.setEmpty();
        outputSlot.setStack(output);
        clearWork();
        return true;
    }

    /** One balanced ledger transaction for either FE production or a directional resource exchange. */
    private boolean processRoute(ProductionMode mode) {
        var exchange = mode.exchange();
        int nominalInput = exchange == null ? 0 : exchange.inputAmount();
        int nominalOutput = exchange == null ? COMMON_PER_OPERATION : exchange.outputAmount();
        int maximum = exchange == null ? COMMON_PER_OPERATION : gcd(nominalInput, nominalOutput);
        int inputUnit = nominalInput / maximum;
        int outputUnit = nominalOutput / maximum;
        int supply = exchange == null ? maximum : getResource(exchange.input()) / inputUnit;
        int space = room(mode.output()) / outputUnit;
        if (supply == 0) return stop(ProductionStatus.NEEDS_FUEL);
        if (space == 0) return stop(ProductionStatus.OUTPUT_BLOCKED);
        int possible = Math.min(maximum, Math.min(supply, space));
        String key = exchange == null ? mode.id().toString() : exchange.id() + "/" + nominalInput + "/" + nominalOutput + "/" + exchange.duration();
        if (!key.equals(activeRecipe)) {
            clearWork();
            activeRecipe = key;
        }
        // The old FE cycle stored progress but omitted its batch size. Its full nominal batch was 1,000 points.
        if (activeUnits <= 0) activeUnits = possible;
        activeUnits = Math.min(activeUnits, possible);
        plannedInput = activeUnits * inputUnit;
        plannedOutput = activeUnits * outputUnit;
        int duration = exchange == null ? COMMON_BASE_TICKS : exchange.duration();
        int adjusted = Math.max(1, MekanismUtils.getTicks(this, duration));
        progressRequired = (int) Math.max(1L, Math.ceilDiv((long) adjusted * activeUnits, maximum));
        int energy = exchange == null ? BASE_ENERGY_PER_TICK : UniversalMagicMachineBlockEntity.BASE_ENERGY_PER_TICK;
        if (!spend(MekanismUtils.getEnergyPerTick(this, energy))) return false;
        status = ProductionStatus.RUNNING;
        if (++progress >= progressRequired) {
            if (exchange != null) change(exchange.input(), -plannedInput);
            change(mode.output(), plannedOutput);
            clearWork();
        }
        return true;
    }

    private static int gcd(int first, int second) {
        while (second != 0) {
            int rest = first % second;
            first = second;
            second = rest;
        }
        return first;
    }

    private void clearWork() {
        progress = 0;
        progressRequired = 1;
        activeRecipe = "";
        activeUnits = 0;
        plannedInput = 0;
        plannedOutput = 0;
    }

    private boolean spend(long usage) {
        if (energyContainer == null || usage <= 0
                || energyContainer.extract(usage, Action.SIMULATE, AutomationType.INTERNAL) != usage) {
            return stop(ProductionStatus.NEEDS_POWER);
        }
        energyContainer.setEnergyPerTick(usage);
        long taken = energyContainer.extract(usage, Action.EXECUTE, AutomationType.INTERNAL);
        if (taken != usage) {
            refundProcessingEnergy(taken);
            return stop(ProductionStatus.NEEDS_POWER);
        }
        return true;
    }

    private boolean stop(ProductionStatus cause) {
        status = cause;
        if (cause == ProductionStatus.NEEDS_POWER) setNotEnoughEnergyWarning(true);
        return false;
    }

    private int room(ResourceLocation id) {
        int reserved = paidContainer == null ? 0 : paidContainer.resource().equals(id) ? paidContainer.resourceDebit()
                : UniversalMagicResources.STARLIGHT.equals(id) ? paidContainer.starlight() : 0;
        if (paidContainer != null) reserved += paidContainer.nativeDebits().getOrDefault(id, 0);
        return Math.max(0, UniversalMagicResources.capacity(id) - getResource(id) - reserved);
    }

    int productionRoom(ResourceLocation id) { return room(id); }

    private void change(ResourceLocation id, int amount) {
        if (amount == 0) return;
        int next = Math.addExact(getResource(id), amount);
        if (next < 0) throw new IllegalStateException("Negative resource balance: " + id);
        if (UniversalMagicResources.STARLIGHT.equals(id)) liquidStarlight = next;
        else if (next == 0) bank.remove(id);
        else bank.put(id, next);
        setChanged();
    }

    @Override public int getResource(ResourceLocation id) {
        if (id == null) return 0;
        if (UniversalMagicResources.STARLIGHT.equals(id)) return liquidStarlight;
        if (UniversalMagicResources.GOETY_SOUL.equals(id)) {
            return ModCompatibility.goetyIntegrationEnabled() ? UniversalGoetyTotem.stored(getLogicalSlot(0).getStack()) : 0;
        }
        return bank.getOrDefault(id, 0);
    }

    @Override
    public int getResourceCapacity(ResourceLocation id) {
        if (id == null) return 0;
        int capacity = UniversalMagicResources.GOETY_SOUL.equals(id) && ModCompatibility.goetyIntegrationEnabled()
                ? UniversalGoetyTotem.capacity(getLogicalSlot(0).getStack()) : UniversalMagicResources.capacity(id);
        // Old native producer banks can exceed a new exchange bank's nominal capacity.
        return capacity <= 0 ? 0 : Math.max(capacity, getResource(id));
    }

    private int essenceVesselDemand(ResourceLocation id) {
        var mode = getSelectedProduction();
        if (mode.kind() != ProductionKind.ESSENCE || !mode.output().equals(id)) return 0;
        return UniversalForbiddenEssence.vesselDemand(getLogicalSlot(0).getStack(), EssenceResources.channel(id));
    }

    @Override
    public boolean acceptsResource(ResourceLocation id) {
        var mode = getSelectedProduction();
        var exchange = mode.exchange();
        if (mode.kind() == ProductionKind.ESSENCE) return enabled && essenceVesselDemand(id) > getResource(id);
        if (mode.kind() == ProductionKind.LUMEN_FILL || mode.kind() == ProductionKind.AURA_BOTTLE) {
            return enabled && UniversalMagicResources.COMMON.equals(id)
                    && (exchange == null || UniversalAuraBottles.filling(exchange));
        }
        return enabled && id != null && !UniversalMagicResources.STARLIGHT.equals(id) && !UniversalMagicResources.GOETY_SOUL.equals(id) && exchange != null && id.equals(exchange.input())
                && UniversalMagicResources.capacity(id) > 0;
    }

    @Override
    public boolean providesResource(ResourceLocation id) {
        var mode = getSelectedProduction();
        if (mode.kind() == ProductionKind.LUMEN_FILL || mode.kind() == ProductionKind.AURA_BOTTLE) {
            return enabled && UniversalMagicResources.COMMON.equals(id) && mode.exchange() != null
                    && !UniversalAuraBottles.filling(mode.exchange());
        }
        return enabled && id != null && !UniversalMagicResources.STARLIGHT.equals(id) && !UniversalMagicResources.isLightwellWaterOrLava(id)
                && !UniversalMagicResources.GOETY_SOUL.equals(id) && id.equals(getSelectedProduction().output())
                && UniversalMagicResources.capacity(id) > 0;
    }

    @Override
    public int insertResource(ResourceLocation id, int requested, boolean simulate) {
        if (!hasServerOwner() || !acceptsResource(id)) return 0;
        int limit = room(id);
        if (usesEssenceProduction()) limit = Math.min(limit, essenceVesselDemand(id) - getResource(id));
        int accepted = Math.clamp(requested, 0, Math.max(0, limit));
        if (!simulate) change(id, accepted);
        return accepted;
    }

    @Override
    public int extractResource(ResourceLocation id, int requested, boolean simulate) {
        if (!hasServerOwner() || !providesResource(id)) return 0;
        long now = level.getGameTime();
        int rate = UniversalMagicResources.SOURCE.equals(id) ? ArsNouveauMachineConfig.SOURCE_TRANSFER_RATE
                : UniversalMagicResources.isAura(id) ? 64_000 : 10_000;
        int spent = extractionTick == now ? extractedThisTick.getOrDefault(id, 0) : 0;
        int available = getResource(id) - essenceVesselDemand(id);
        int taken = Math.clamp(requested, 0, Math.max(0, Math.min(available, rate - spent)));
        if (!simulate && taken > 0) {
            if (extractionTick != now) {
                extractedThisTick.clear();
                refundedThisTick.clear();
            }
            extractionTick = now;
            extractedThisTick.put(id, spent + taken);
            change(id, -taken);
        }
        return taken;
    }

    @Override public int refundExtractedResource(ResourceLocation id, int amount) { return refund(id, amount, false); }

    private int refund(ResourceLocation id, int requested, boolean simulate) {
        if (!hasServerOwner() || id == null || UniversalMagicResources.GOETY_SOUL.equals(id) || UniversalMagicResources.capacity(id) <= 0) return 0;
        // A failed transport can restore an old over-capacity balance it just extracted.
        if (extractionTick != level.getGameTime()) return 0;
        int restored = refundedThisTick.getOrDefault(id, 0);
        int refundable = Math.max(0, extractedThisTick.getOrDefault(id, 0) - restored);
        int accepted = Math.clamp(requested, 0, Math.min(refundable, Integer.MAX_VALUE - getResource(id)));
        if (!simulate && accepted > 0) {
            refundedThisTick.put(id, restored + accepted);
            change(id, accepted);
        }
        return accepted;
    }

    private boolean hasServerOwner() {
        if (!(level instanceof ServerLevel server) || isRemoved() || !server.getServer().isSameThread()) return false;
        var chunk = server.getChunkSource().getChunkNow(worldPosition.getX() >> 4, worldPosition.getZ() >> 4);
        return chunk != null && chunk.getBlockEntities().get(worldPosition) == this;
    }

    @Override
    public @Nullable ResourceLocation getAuraResource() {
        var mode = getSelectedProduction();
        if (mode.kind() == ProductionKind.AURA_BOTTLE) return null;
        if (UniversalMagicResources.isAura(mode.output())) return mode.output();
        var exchange = mode.exchange();
        return exchange != null && UniversalMagicResources.isAura(exchange.input()) ? exchange.input() : null;
    }

    @Override public int getStoredEssence(int channel) {
        return EssenceResources.validChannel(channel) ? getResource(EssenceResources.IDS.get(channel)) : 0;
    }
    @Override public int getEssenceCapacity(int channel) {
        return EssenceResources.validChannel(channel) ? getResourceCapacity(EssenceResources.IDS.get(channel)) : 0;
    }
    @Override public boolean canInputEssence(int channel) {
        return EssenceResources.validChannel(channel) && acceptsResource(EssenceResources.IDS.get(channel));
    }
    @Override public boolean canOutputEssence(int channel) {
        return EssenceResources.validChannel(channel) && providesResource(EssenceResources.IDS.get(channel));
    }
    @Override public int insertEssence(int channel, int requested, Action action) {
        return EssenceResources.validChannel(channel) ? insertResource(EssenceResources.IDS.get(channel), requested, !action.execute()) : 0;
    }
    @Override public int extractEssence(int channel, int requested, Action action) {
        return EssenceResources.validChannel(channel) ? extractResource(EssenceResources.IDS.get(channel), requested, !action.execute()) : 0;
    }
    @Override public int refundExtractedEssence(int channel, int requested, Action action) {
        return EssenceResources.validChannel(channel) ? refund(EssenceResources.IDS.get(channel), requested, !action.execute()) : 0;
    }

    @Override public boolean supportsLumenInput() { return ModCompatibility.astralSorceryIntegrationEnabled(); }
    @Override public boolean supportsLumenOutput() { return ModCompatibility.astralSorceryIntegrationEnabled(); }
    @Override public long getStoredLumen(ResourceLocation id) { return LumenResources.contains(id) ? getResource(id) : 0; }
    @Override public long getLumenCapacity(ResourceLocation id) { return LumenResources.contains(id) ? getResourceCapacity(id) : 0; }
    @Override public boolean canInputLumen(ResourceLocation id, Direction side) {
        return (side == null || side == Direction.UP) && LumenResources.contains(id) && acceptsResource(id);
    }
    @Override public boolean canOutputLumen(ResourceLocation id, Direction side) {
        return (side == null || side == Direction.DOWN) && LumenResources.contains(id) && providesResource(id);
    }
    @Override public long insertLumen(ResourceLocation id, long amount, Action action) {
        return LumenResources.contains(id) ? insertResource(id, bounded(amount), !action.execute()) : 0;
    }
    @Override public long extractLumen(ResourceLocation id, long amount, Action action) {
        return LumenResources.contains(id) ? extractResource(id, bounded(amount), !action.execute()) : 0;
    }
    @Override public long refundExtractedLumen(ResourceLocation id, long amount, Action action) {
        return LumenResources.contains(id) ? refund(id, bounded(amount), !action.execute()) : 0;
    }
    private static int bounded(long amount) { return (int) Math.clamp(amount, 0L, Integer.MAX_VALUE); }

    private boolean takesStarlight() {
        var exchange = getSelectedProduction().exchange();
        return enabled && (usesLumenFill()
                || exchange != null && UniversalMagicResources.STARLIGHT.equals(exchange.input()));
    }

    private final class ResourceFluidPort implements IFluidHandler {
        private boolean hasEssence() {
            return ModCompatibility.forbiddenArcanusIntegrationEnabled() && EssenceFluidCodec.available();
        }

        private int nativeTanks() { return hasEssence() ? 1 + EssenceResources.CHANNELS : 1; }

        @Override public int getTanks() {
            return nativeTanks() + (ModCompatibility.astralSorceryIntegrationEnabled() ? 2 : 0);
        }

        private @Nullable ResourceLocation lightwellOutputTank(int tank) {
            if (!ModCompatibility.astralSorceryIntegrationEnabled()) return null;
            int offset = tank - nativeTanks();
            return offset == 0 ? UniversalMagicResources.WATER : offset == 1 ? UniversalMagicResources.LAVA : null;
        }

        @Override public FluidStack getFluidInTank(int tank) {
            var output = lightwellOutputTank(tank);
            if (output != null) return new FluidStack(BuiltInRegistries.FLUID.get(output), getResource(output));
            if (tank == 0 && liquidStarlight > 0 && ModCompatibility.astralSorceryIntegrationEnabled()) {
                return new FluidStack(LegacyAstralFluid.starlight(), liquidStarlight);
            }
            return tank > 0 && tank <= EssenceResources.CHANNELS && hasEssence()
                    && (canInputEssence(tank - 1) || canOutputEssence(tank - 1))
                    ? EssenceFluidCodec.canonicalStack(tank - 1, getStoredEssence(tank - 1)) : FluidStack.EMPTY;
        }

        @Override public int getTankCapacity(int tank) {
            if (tank == 0 || lightwellOutputTank(tank) != null) return UniversalMagicResources.STARLIGHT_CAPACITY;
            return tank > 0 && tank <= EssenceResources.CHANNELS && hasEssence() ? getEssenceCapacity(tank - 1) : 0;
        }

        @Override public boolean isFluidValid(int tank, FluidStack stack) {
            if (lightwellOutputTank(tank) != null) return false;
            if (tank == 0) return takesStarlight() && ModCompatibility.astralSorceryIntegrationEnabled() && !stack.isEmpty()
                    && FluidStack.isSameFluidSameComponents(stack, new FluidStack(LegacyAstralFluid.starlight(), 1));
            return tank > 0 && tank <= EssenceResources.CHANNELS && hasEssence()
                    && canInputEssence(tank - 1) && EssenceFluidCodec.channelOf(stack) == tank - 1;
        }

        @Override public int fill(FluidStack stack, FluidAction action) {
            if (!hasServerOwner() || stack.isEmpty()) return 0;
            if (isFluidValid(0, stack)) {
                int amount = Math.min(stack.getAmount(), room(UniversalMagicResources.STARLIGHT));
                if (action.execute()) change(UniversalMagicResources.STARLIGHT, amount);
                return amount;
            }
            int channel = hasEssence() ? EssenceFluidCodec.channelOf(stack) : -1;
            return channel < 0 ? 0 : insertEssence(channel, stack.getAmount(), action.execute() ? Action.EXECUTE : Action.SIMULATE);
        }

        @Override public FluidStack drain(FluidStack stack, FluidAction action) {
            if (stack.isEmpty() || !hasServerOwner()) return FluidStack.EMPTY;
            var id = BuiltInRegistries.FLUID.getKey(stack.getFluid());
            if (UniversalMagicResources.isLightwellWaterOrLava(id)
                    && FluidStack.isSameFluidSameComponents(stack, new FluidStack(BuiltInRegistries.FLUID.get(id), 1))) {
                return drainGeneratedFluid(id, stack.getAmount(), action);
            }
            int channel = hasEssence() ? EssenceFluidCodec.channelOf(stack) : -1;
            if (channel >= 0) {
                return FluidStack.isSameFluidSameComponents(stack, EssenceFluidCodec.canonicalStack(channel, 1))
                        ? drainEssence(channel, stack.getAmount(), action) : FluidStack.EMPTY;
            }
            return ModCompatibility.astralSorceryIntegrationEnabled()
                    && FluidStack.isSameFluidSameComponents(stack, new FluidStack(LegacyAstralFluid.starlight(), 1))
                    ? drainStarlight(stack.getAmount(), action) : FluidStack.EMPTY;
        }

        @Override public FluidStack drain(int requested, FluidAction action) {
            if (!hasServerOwner() || requested <= 0) return FluidStack.EMPTY;
            var selected = getSelectedProduction().output();
            int channel = EssenceResources.channel(selected);
            if (hasEssence() && channel >= 0 && canOutputEssence(channel)) return drainEssence(channel, requested, action);
            if (UniversalMagicResources.isLightwellWaterOrLava(selected)) return drainGeneratedFluid(selected, requested, action);
            var starlight = drainStarlight(requested, action);
            if (!starlight.isEmpty()) return starlight;
            var water = drainGeneratedFluid(UniversalMagicResources.WATER, requested, action);
            return water.isEmpty() ? drainGeneratedFluid(UniversalMagicResources.LAVA, requested, action) : water;
        }

        private FluidStack drainGeneratedFluid(ResourceLocation id, int requested, FluidAction action) {
            if (!ModCompatibility.astralSorceryIntegrationEnabled()) return FluidStack.EMPTY;
            int amount = Math.min(requested, getResource(id));
            if (amount <= 0) return FluidStack.EMPTY;
            if (action.execute()) change(id, -amount);
            return new FluidStack(BuiltInRegistries.FLUID.get(id), amount);
        }

        private FluidStack drainEssence(int channel, int requested, FluidAction action) {
            int amount = extractEssence(channel, requested, action.execute() ? Action.EXECUTE : Action.SIMULATE);
            return EssenceFluidCodec.canonicalStack(channel, amount);
        }

        private FluidStack drainStarlight(int requested, FluidAction action) {
            if (takesStarlight() || liquidStarlight <= 0
                    || !ModCompatibility.astralSorceryIntegrationEnabled()) return FluidStack.EMPTY;
            int amount = Math.min(liquidStarlight, requested);
            if (action.execute()) change(UniversalMagicResources.STARLIGHT, -amount);
            return new FluidStack(LegacyAstralFluid.starlight(), amount);
        }
    }

    /** Resolves the exact native fluid only after its optional API has passed verification. */
    private static class LegacyAstralFluid {
        private static Fluid starlight() {
            return hellfirepvp.astralsorcery.common.lib.FluidsAS.LIQUID_STARLIGHT.getSource().get();
        }
    }

    private CompoundTag saveState() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("schema", STATE_SCHEMA);
        tag.putString("mode", selectedId.toString());
        tag.putBoolean("enabled", enabled);
        tag.putInt("active_units", activeUnits);
        if (paidAuraType != null) tag.putString("aura_type", paidAuraType.toString());
        tag.putLong("paid_aura", remainingAuraFuel);
        if (!flowerFatigue.isEmpty()) {
            var flowers = new CompoundTag();
            flowerFatigue.forEach((id, fatigue) -> flowers.putInt(id.toString(), fatigue));
            tag.put("flower_fatigue", flowers);
        }
        tag.putInt("starlight", liquidStarlight);
        tag.putInt("progress", progress);
        tag.putString("active_recipe", activeRecipe);
        return tag;
    }

    private void loadState(CompoundTag tag) {
        clearWork();
        flowerFatigue.clear();
        var flowers = tag.getCompound("flower_fatigue");
        for (String key : flowers.getAllKeys()) {
            var flower = parse(key);
            int fatigue = Math.clamp(flowers.getInt(key), 0, 250);
            if (flower != null && fatigue > 0) flowerFatigue.put(flower, fatigue);
        }
        paidAuraType = parse(tag.getString("aura_type"));
        remainingAuraFuel = paidAuraType == null ? 0 : Math.max(0L, tag.getLong("paid_aura"));
        liquidStarlight = Math.clamp(tag.getInt("starlight"), 0, UniversalMagicResources.STARLIGHT_CAPACITY);
        selectedId = POWER.id();
        enabled = tag.isEmpty();
        if (tag.getInt("schema") >= STATE_SCHEMA) {
            ResourceLocation previous = parse(tag.getString("mode"));
            boolean retained = previous != null && availableProduction().stream().anyMatch(mode -> mode.id().equals(previous));
            if (retained) selectedId = previous;
            enabled = retained && tag.getBoolean("enabled");
            activeUnits = Math.max(0, tag.getInt("active_units"));
            activeRecipe = tag.getString("active_recipe");
            progress = Math.max(0, tag.getInt("progress"));
        } else if (LEGACY_SOURCE_RECIPE.equals(tag.getString("active_recipe"))) {
            // This old FE cycle has the same per-tick debit and duration.
            activeRecipe = POWER.id().toString();
            progress = Math.max(0, tag.getInt("progress"));
        }
    }

    private static @Nullable ResourceLocation parse(String value) {
        return value.isEmpty() ? null : ResourceLocation.tryParse(value);
    }

    @Override
    protected void saveNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag resources = new CompoundTag();
        bank.forEach((id, amount) -> resources.putInt(id.toString(), amount));
        tag.put(BANK_TAG, resources);
        var state = saveState();
        saveContainerState(state, registries);
        tag.put(STATE_TAG, state);
    }

    @Override
    protected void loadNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        bank.clear();
        CompoundTag resources = tag.getCompound(BANK_TAG);
        for (String key : resources.getAllKeys()) readBank(parse(key), resources.getInt(key));
        var state = tag.getCompound(STATE_TAG);
        loadState(state);
        loadContainerState(state, registries);
    }


    private void saveContainerState(CompoundTag state, @Nullable HolderLookup.Provider registries) {
        if (deferredContainerState != null) {
            state.put("container_work", deferredContainerState.copy());
        } else if (registries != null && (paidContainer != null || !containerReturns.isEmpty())) {
            var container = new CompoundTag();
            if (paidContainer != null) container.put("paid", paidContainer.save(registries));
            if (!containerReturns.isEmpty()) container.put("returns", UniversalPaidTask.saveItems(containerReturns, registries));
            state.put("container_work", container);
        }
    }

    private void loadContainerState(CompoundTag state, @Nullable HolderLookup.Provider registries) {
        var container = state.getCompound("container_work");
        deferredContainerState = registries == null && !container.isEmpty() ? container.copy() : null;
        paidContainer = registries == null ? null : UniversalResourceContainerWork.load(container.getCompound("paid"), registries);
        containerReturns.clear();
        if (registries != null) {
            containerReturns.addAll(UniversalPaidTask.loadItems(container.getList("returns", Tag.TAG_COMPOUND), registries));
            // The previous development version saved single-item refunds under "return".
            if (containerReturns.isEmpty()) {
                var old = ItemStack.parseOptional(registries, container.getCompound("return"));
                if (!old.isEmpty()) containerReturns.add(old);
            }
        }
        if (paidContainer != null) progress = Math.clamp(progress, 0, paidContainer.ticks() - 1);
    }

    /** Normal teardown refunds only the paid input. The held seed remains a physical slot item. */
    public List<ItemStack> recoverNormalDrop(ItemStack portable) {
        if (paidContainer == null && containerReturns.isEmpty()) return List.of();
        var recovered = new ArrayList<ItemStack>();
        for (var slot : getInventorySlots(null)) {
            if (!slot.isEmpty()) recovered.add(slot.getStack().copy());
        }
        portable.remove(mekanism.common.registries.MekanismDataComponents.ATTACHED_ITEMS.get());
        containerReturns.stream().map(ItemStack::copy).forEach(recovered::add);
        var state = saveState();
        state.putInt("progress", 0);
        state.putInt("active_units", 0);
        state.putString("active_recipe", "");
        if (paidContainer != null) {
            if (!paidContainer.input().isEmpty()) recovered.add(paidContainer.input().copy());
            if (!paidContainer.auxiliary().isEmpty()) recovered.add(paidContainer.auxiliary().copy());
            var restored = new LinkedHashMap<>(bank);
            if (paidContainer.resourceDebit() > 0) restored.merge(paidContainer.resource(), paidContainer.resourceDebit(), Math::addExact);
            paidContainer.nativeDebits().forEach((id, amount) -> restored.merge(id, amount, Math::addExact));
            if (paidContainer.resourceDebit() > 0 || !paidContainer.nativeDebits().isEmpty()) {
                portable.set(UniversalMachineRegistries.MAGIC_BANK_COMPONENT, Map.copyOf(restored));
            }
            state.putInt("starlight", liquidStarlight + paidContainer.starlight());
        }
        portable.set(UniversalProductionRegistries.RESOURCE_STATE_COMPONENT, CustomData.of(state));
        return recovered;
    }

    private void readBank(@Nullable ResourceLocation id, int amount) {
        if (id != null && amount > 0) bank.put(id, UniversalMagicResources.isLightwellWaterOrLava(id)
                ? Math.min(amount, UniversalMagicResources.STARLIGHT_CAPACITY) : amount);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (!bank.isEmpty()) builder.set(UniversalMachineRegistries.MAGIC_BANK_COMPONENT, Map.copyOf(bank));
        var state = saveState();
        saveContainerState(state, level == null ? null : level.registryAccess());
        builder.set(UniversalProductionRegistries.RESOURCE_STATE_COMPONENT, CustomData.of(state));
    }

    @Override
    protected void applyImplicitComponents(BlockEntity.DataComponentInput input) {
        super.applyImplicitComponents(input);
        bank.clear();
        Map<ResourceLocation, Integer> resources = input.getOrDefault(UniversalMachineRegistries.MAGIC_BANK_COMPONENT, Map.of());
        resources.forEach(this::readBank);
        var state = input.getOrDefault(UniversalProductionRegistries.RESOURCE_STATE_COMPONENT, CustomData.EMPTY).copyTag();
        loadState(state);
        loadContainerState(state, level == null ? null : level.registryAccess());
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove(BANK_TAG);
        tag.remove(STATE_TAG);
    }
}
