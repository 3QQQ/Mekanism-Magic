package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.integration.common.energy.MagicMachineEnergyProfiles;
import com.sammy.malum.common.block.curiosities.totem.TotemBaseBlock;
import com.sammy.malum.common.item.spirit.SpiritShardItem;
import com.sammy.malum.common.spiritrite.effect.arcane.UndirectedRiteEffect;
import com.sammy.malum.common.spiritrite.effect.arcane.UnchainedRiteEffect;
import com.sammy.malum.common.spiritrite.effect.aerial.*;
import com.sammy.malum.common.spiritrite.effect.aqueous.*;
import com.sammy.malum.common.spiritrite.effect.earthen.*;
import com.sammy.malum.common.spiritrite.effect.infernal.*;
import com.sammy.malum.common.spiritrite.effect.sacred.*;
import com.sammy.malum.common.spiritrite.effect.wicked.*;
import com.sammy.malum.core.systems.registry.SpiritHolder;
import com.sammy.malum.core.systems.rite.SpiritRiteType;
import com.sammy.malum.core.systems.rite.effect.SpiritRiteEffect;
import com.sammy.malum.core.systems.spirit.type.SpiritArcanaType;
import com.sammy.malum.registry.common.block.MalumBlocks;
import com.sammy.malum.registry.common.magic.rite.MalumSpiritRiteTypes;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableRegistryEntry;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.inventory.slot.InputInventorySlot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Original ordered runes and native effect types; no hidden pole/totem structure exists in the world. */
public final class SpiritRiteEngineBlockEntity extends MalumWorldMachineBlockEntity {
    public static final int WIDTH = MalumWorldWorkLayout.RITE_WIDTH, HEIGHT = MalumWorldWorkLayout.RITE_HEIGHT;
    public static final int BASE_ENERGY_PER_TICK = MagicMachineEnergyProfiles.ADVANCED_RITUAL;
    private static final Set<Class<?>> EFFECT_CLASSES = Set.of(
            UndirectedRiteEffect.class, UnchainedRiteEffect.class, HealEffect.class, NourishingEffect.class, NurturingEffect.class, AnimalLoveEffect.class,
            HurtEffect.class, EmpowermentEffect.class, AnimalCullingEffect.class, MonsterRaisingEffect.class, HowlingGaleRiteEffect.class, SkyTetherRiteEffect.class,
            BlockGravityRiteEffect.class, BlockAscensionRiteEffect.class, FlowingGraspRiteEffect.class, GoodTidesRiteEffect.class, BlockGrowingRiteEffect.class,
            DripstoneFluidExtractionRiteEffect.class, StoneWardRiteEffect.class, OakenMightRiteEffect.class, CreateCobblestoneRiteEffect.class,
            BlockBreakRiteEffect.class, BurningFervorRiteEffect.class, FieryEmbraceRiteEffect.class, BlockSmeltingRiteEffect.class, FurnaceAccelerationRiteEffect.class);
    private InputInventorySlot[] runeInputs;
    private InputInventorySlot wood;
    private BasicInventorySlot base;
    private final List<String> runes = new ArrayList<>();
    private boolean corrupted, enabled, updating, rearmedConversion;
    private int sparkPause, convertedParts;
    private UUID conversionToken;
    private String selectedRite = "";
    public SpiritRiteEngineBlockEntity(BlockPos pos, BlockState state) { super(MalumRegistries.SPIRIT_RITE_ENGINE_BLOCK.get().builtInRegistryHolder(), pos, state); }
    public static boolean isBase(ItemStack stack) { return stack.getItem() instanceof BlockItem item && item.getBlock() instanceof TotemBaseBlock; }
    @Override protected void createMachineSlots(InventorySlotHelper helper, IContentsListener listener) {
        var changed = transactionalListener(listener); runeInputs = new InputInventorySlot[5]; List<mekanism.api.inventory.IInventorySlot> inputs = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            runeInputs[i] = registerLogicalSlot(helper, i, InputInventorySlot.at(s -> s.getItem() instanceof SpiritShardItem, changed, MalumWorldWorkLayout.riteRuneX(i), MalumWorldWorkLayout.RITE_RUNE_Y)); inputs.add(runeInputs[i]);
        }
        wood = registerLogicalSlot(helper, 5, InputInventorySlot.at(s -> s.is(MalumBlocks.RUNEWOOD_LOG.get().asItem()) || s.is(MalumBlocks.SOULWOOD_LOG.get().asItem()), changed, MalumWorldWorkLayout.RITE_WOOD_X, MalumWorldWorkLayout.RITE_WOOD_Y)); inputs.add(wood);
        base = registerLogicalSlot(helper, 6, new BasicInventorySlot((s, automation) -> automation != AutomationType.EXTERNAL && conversionToken == null,
                (s, automation) -> isBase(s), SpiritRiteEngineBlockEntity::isBase, changed, 0, 0) { @Override public int getLimit(ItemStack stack) { return 1; } });
        inputSlot = runeInputs[0]; setupNativeItemIO(inputs, List.of(), List.of());
    }
    private boolean baseCorrupted() { return base.getCount() == 1 && base.getStack().getItem() instanceof BlockItem item && item.getBlock() instanceof TotemBaseBlock block && block.corrupted; }
    public static boolean supported(SpiritRiteType rite) {
        return rite != null && rite.getClass() == SpiritRiteType.class && rite.getRegistryName().getNamespace().equals("malum")
                && EFFECT_CLASSES.contains(rite.getEffect().getClass());
    }
    public static SpiritRiteType matchRite(List<String> runeIds, boolean corrupted) {
        for (Object raw : MalumSpiritRiteTypes.RITE_REGISTRY) {
            SpiritRiteType rite = (SpiritRiteType) raw;
            if (rite.isCorrupted() != corrupted || rite.getSpirits().size() != runeIds.size()) continue;
            boolean matches = true;
            for (int i = 0; i < runeIds.size(); i++) {
                var spirit = (SpiritArcanaType) ((SpiritHolder<?>) rite.getSpirits().get(i)).get();
                if (!runeIds.get(i).equals(spirit.getRegistryName().toString())) { matches = false; break; }
            }
            // Do not bypass an unknown first matching type to get a weaker built-in fallback.
            if (matches) return supported(rite) ? rite : null;
        }
        return null;
    }
    private SpiritRiteType currentRite() {
        if (!isBase(base.getStack()) || base.getCount() != 1 || corrupted != baseCorrupted()) return null;
        return matchRite(runes, corrupted);
    }
    @Override protected boolean handleWorkAction(Player player, int action) {
        if (!canUse(player) || updating || conversionToken != null) return false;
        if (action == 1) {
            if (currentRite() == null) return false;
            operatorId = player.getUUID(); enabled = !enabled; setChanged(); return true;
        }
        if (action != 0 || !isBase(base.getStack()) || base.getCount() != 1) return false;
        List<String> next = new ArrayList<>(); boolean emptySeen = false;
        for (InputInventorySlot slot : runeInputs) {
            if (slot.isEmpty()) { emptySeen = true; continue; }
            if (emptySeen || !(slot.getStack().getItem() instanceof SpiritShardItem spirit)) return false;
            next.add(spirit.getSpirit().getRegistryName().toString());
        }
        boolean nextCorrupted = baseCorrupted(); SpiritRiteType rite = matchRite(next, nextCorrupted);
        if (rite == null || wood.getCount() < next.size() || !(nextCorrupted ? wood.getStack().is(MalumBlocks.SOULWOOD_LOG.get().asItem()) : wood.getStack().is(MalumBlocks.RUNEWOOD_LOG.get().asItem()))) return false;
        runes.clear(); runes.addAll(next); corrupted = nextCorrupted; enabled = false; progress = 0; sparkPause = 0;
        selectedRite = rite.getRegistryName().toString(); operatorId = player.getUUID();
        // This is carving, not a free mode selector: the original rune shards and pole wood are paid.
        editSlots(() -> { for (int i = 0; i < next.size(); i++) runeInputs[i].shrinkStack(1, Action.EXECUTE); wood.shrinkStack(next.size(), Action.EXECUTE); });
        setChanged(); return true;
    }
    void receiveNativeSpark() { sparkPause = 10; }
    public UUID getConversionToken() { return conversionToken; }
    public int getConvertedParts() { return convertedParts; }
    boolean conversionStep(UUID token, int part) {
        if (conversionToken == null || !conversionToken.equals(token) || part != convertedParts || part >= 6) return false;
        if (base.getCount() != 1 || !isBase(base.getStack()) || part == 0 && baseCorrupted() || part > 0 && !baseCorrupted()) return false;
        convertedParts++;
        if (part == 0) {
            ItemStack soulwood = new ItemStack(MalumBlocks.SOULWOOD_TOTEM_BASE.get().asItem()); soulwood.applyComponents(base.getStack().getComponentsPatch());
            corrupted = true; editSlots(() -> base.setStackUnchecked(soulwood));
        }
        if (convertedParts == 6) { conversionToken = null; selectedRite = ""; }
        setChanged(); return true;
    }
    @Override protected boolean onUpdateServer() {
        if (updating) return false; updating = true;
        try {
            boolean changed = nativeBaseUpdate(); clearNativeRecipeWarnings();
            if (!(level instanceof ServerLevel server) || !beginWorldTick(server)) return changed;
            if (conversionToken != null) {
                if (!rearmedConversion) { rearmedConversion = true; RiteTotemConversionEvent.arm(server, worldPosition, conversionToken, convertedParts); }
                return finishWork(true, true, Status.WORKING);
            }
            if (!enabled) return finishWork(changed, false, Status.IDLE);
            if (!canFunction()) return finishWork(changed, false, Status.PAUSED);
            var player = operator(server); if (player == null) return finishWork(changed, false, Status.NO_OPERATOR);
            SpiritRiteType rite = currentRite(); if (rite == null) return finishWork(changed, false, Status.MISSING_INPUT);
            selectedRite = rite.getRegistryName().toString(); progressRequired = Math.max(1, rite.getEffect().getCooldown());
            // Native cooldown continues counting while a locus is alive; timerPause delays only
            // the next trigger. Freezing both clocks would incorrectly add another full period.
            if (progress < progressRequired) {
                if (!spendWork(server)) return finishWork(changed, false, workStatus);
                if (!host(server) || !canFunction() || currentRite() != rite || operator(server) == null) { refundCurrentWork(); return changed; }
                progress++; changed = true;
            }
            if (sparkPause > 0) { sparkPause--; return finishWork(true, progress < progressRequired, Status.READY); }
            if (progress >= progressRequired) {
                progress = 0; setChanged();
                if (rite.getEffect().getClass() == UndirectedRiteEffect.class) {
                    enabled = false; conversionToken = UUID.randomUUID(); convertedParts = 0; rearmedConversion = true; setChanged();
                    RiteTotemConversionEvent.arm(server, worldPosition, conversionToken, 0);
                } else {
                    if (!host(server) || !canFunction() || currentRite() != rite || operator(server) == null) return changed;
                    // Actual registered native entities/world behavior, never a fabricated totem BE.
                    MalumWorldWorkEvents.withSource(this, () -> rite.getEffect().triggerRiteEffect(server, worldPosition,
                            ((SpiritArcanaType) rite.getIdentifyingSpirit().get()), SpiritRiteEffect.builder().setTotemHeight(runes.size()).setTotemDirection(getDirection()).build()));
                }
            }
            return finishWork(changed, true, Status.WORKING);
        } finally { updating = false; }
    }
    @Override public net.minecraft.network.chat.Component getWorkValue() {
        ResourceLocation id = ResourceLocation.tryParse(selectedRite);
        SpiritRiteType rite = id == null ? null : (SpiritRiteType) MalumSpiritRiteTypes.RITE_REGISTRY.get(id);
        return rite == null ? super.getWorkValue() : net.minecraft.network.chat.Component.translatable(rite.getLangKey());
    }
    public List<String> getImprintedRunes() { return List.copyOf(runes); }
    public boolean isEnabled() { return enabled; }
    @Override protected int baseEnergyPerTick() { return BASE_ENERGY_PER_TICK; }
    @Override public void addContainerTrackers(MekanismContainer container) {
        super.addContainerTrackers(container);
        container.track(SyncableRegistryEntry.create(MalumSpiritRiteTypes.RITE_REGISTRY, this::currentRite,
                value -> selectedRite = value == null ? "" : value.getRegistryName().toString()));
    }
    @Override protected void saveWorldWork(CompoundTag data, HolderLookup.Provider registries) {
        ListTag values = new ListTag(); runes.forEach(value -> values.add(StringTag.valueOf(value))); data.put("runes", values);
        data.putBoolean("corrupted", corrupted); data.putBoolean("enabled", enabled); data.putInt("riteProgress", progress); data.putInt("sparkPause", sparkPause); data.putString("selectedRite", selectedRite);
        if (conversionToken != null) data.putUUID("conversionToken", conversionToken); data.putInt("convertedParts", convertedParts);
    }
    @Override protected void loadWorldWork(CompoundTag data, HolderLookup.Provider registries) {
        runes.clear(); var saved = data.getList("runes", net.minecraft.nbt.Tag.TAG_STRING); for (int i = 0; i < saved.size(); i++) runes.add(saved.getString(i));
        corrupted = data.getBoolean("corrupted"); enabled = data.getBoolean("enabled"); progress = Math.max(0, data.getInt("riteProgress")); sparkPause = Math.clamp(data.getInt("sparkPause"), 0, 10); selectedRite = data.getString("selectedRite");
        conversionToken = data.hasUUID("conversionToken") ? data.getUUID("conversionToken") : null; convertedParts = Math.clamp(data.getInt("convertedParts"), 0, 6); rearmedConversion = false;
    }
}
