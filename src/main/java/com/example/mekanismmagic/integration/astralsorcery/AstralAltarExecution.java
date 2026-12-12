package com.example.mekanismmagic.integration.astralsorcery;

import hellfirepvp.astralsorcery.common.component.AttunedConstellationComponent;
import hellfirepvp.astralsorcery.common.component.CrystalAttributesComponent;
import hellfirepvp.astralsorcery.common.component.DynamicModifiersComponent;
import hellfirepvp.astralsorcery.common.component.StoredItemsComponent;
import hellfirepvp.astralsorcery.common.constellation.BaseConstellation;
import hellfirepvp.astralsorcery.common.event.CrystalPropertyEvent;
import hellfirepvp.astralsorcery.common.event.RecipeEvent;
import hellfirepvp.astralsorcery.common.ingredient.IngredientBridge;
import hellfirepvp.astralsorcery.common.item.tool.CrystalToolItem;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.RecipeTypesAS;
import hellfirepvp.astralsorcery.common.lib.RegistriesAS;
import hellfirepvp.astralsorcery.common.lib.constants.TagsAS;
import hellfirepvp.astralsorcery.common.lumen.Lumen;
import hellfirepvp.astralsorcery.common.lumen.LumenStack;
import hellfirepvp.astralsorcery.common.perk.DynamismGemModifierHelper;
import hellfirepvp.astralsorcery.common.perk.modifier.DynamicAttributeModifier;
import hellfirepvp.astralsorcery.common.recipe.altar.ActiveAltarRecipe;
import hellfirepvp.astralsorcery.common.recipe.altar.AltarCraftingInput;
import hellfirepvp.astralsorcery.common.recipe.altar.AltarRecipe;
import hellfirepvp.astralsorcery.common.recipe.altar.output.*;
import hellfirepvp.astralsorcery.common.research.ResearchTier;
import hellfirepvp.astralsorcery.common.util.LootUtil;
import hellfirepvp.astralsorcery.common.util.level.DayTimeHelper;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedRandom;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.*;

import static com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedMachineBlockEntity.Status;

/** Paid native altar state, without an original TileAltar, captured fake entities or hidden structures. */
public final class AstralAltarExecution {
    private AstralAltarExecution() { }
    private static final int[] EXTRA = {34, 35, 36, 37, 38, 39, 40, 41, 56, 57};
    private record Epoch(long load, long material) { }
    private static final Map<AstralAdvancedMachineBlockEntity, Epoch> EPOCHS = new WeakHashMap<>();
    private static final Set<Class<?>> MODIFIERS = Set.of(AltarOutputAddEnchantmentModifier.class,
            AltarOutputAddGemModifier.class, AltarOutputCopyDataComponents.class, AltarOutputEngraveLumen.class,
            AltarOutputGenerateArtifactShardLoot.class, AltarOutputGenerateIdentifier.class,
            AltarOutputIncreaseEnchantments.class, AltarOutputMergeCrystalProperties.class,
            AltarOutputReplaceWithInput.class, AltarOutputSetBlock.class, AltarOutputSetCrystalCount.class,
            AltarOutputSetDataComponent.class, AltarOutputSetFlag.class, AltarOutputUpdateResearchTier.class);
    public static void materialChanged(AstralAdvancedMachineBlockEntity m) {
        if (m.process().contains("altar_recipe")) {
            var next = m.process().copy(); next.putInt("altar_progress", 0); next.putBoolean("altar_restart", true); m.state(next); m.progress(0, 1);
        }
    }
    /** A read-only value adapter: getAltar is deliberately null and no strong-tile modifier is called. */
    private static final class Input extends AltarCraftingInput {
        private final List<ItemStack> main, relays;
        Input(AstralAdvancedMachineBlockEntity m) {
            super(null, actorId(m), focus(m));
            main = new ArrayList<>(); relays = new ArrayList<>();
            for (int i = 0; i < 9; i++) main.add(m.stack(i));
            for (int i = 0; i < 25; i++) relays.add(i == 12 ? ItemStack.EMPTY : m.stack(9 + i));
        }
        @Override public List<ItemStack> getGridInputs() { return Collections.unmodifiableList(main); }
        @Override public List<ItemStack> getRelayInputs() { return Collections.unmodifiableList(relays); }
        @Override public boolean isEmpty() { return main.stream().allMatch(ItemStack::isEmpty) && relays.stream().allMatch(ItemStack::isEmpty); }
    }
    private static UUID actorId(AstralAdvancedMachineBlockEntity m) {
        return m.process().hasUUID("altar_actor") ? m.process().getUUID("altar_actor") : m.boundOperatorId();
    }
    private static BaseConstellation focus(AstralAdvancedMachineBlockEntity m) {
        ItemStack stack = m.stack(42);
        return stack.is(TagsAS.Items.FUNCTIONAL_ALTAR_CONSTELLATION_ITEM)
                ? stack.getOrDefault(DataComponentsAS.ATTUNED_CONSTELLATION, AttunedConstellationComponent.EMPTY).getConstellation().orElse(null) : null;
    }
    public static boolean supported(AltarRecipe recipe) {
        if (recipe.getClass() != AltarRecipe.class || recipe.getRequiredAdditionalInputs().size() > EXTRA.length
                || recipe.getRequiredFluid().size() > 64 || !Float.isFinite(recipe.getBaseFocusShatterChance())) return false;
        for (var modifier : recipe.getOutputModifiers()) {
            if (!MODIFIERS.contains(modifier.getClass())) return false;
            if (modifier instanceof AltarOutputReplaceWithInput source && (source.getInputSlot() < 0
                    || source.getInputSlot() >= (source.getSlotType() == AltarOutputReplaceWithInput.SlotType.ALTAR_GRID ? 9 : 25))) return false;
            if (modifier instanceof AltarOutputIncreaseEnchantments ench && (!Float.isFinite(ench.getAdditionalLevelChance())
                    || ench.getAdditionalLevelChance() < 0 || ench.getAdditionalLevelChance() >= 1)) return false;
            if (modifier instanceof AltarOutputSetBlock block) for (var entry : block.getBlockStates()) if (upgradeKind(entry.data()) == null) return false;
        }
        return true;
    }
    private static boolean matches(AstralAdvancedMachineBlockEntity m, AltarRecipe recipe, Input input) {
        return m.kind().altarType().isThisLaterOrEqual(recipe.getRequiredType())
                && (!recipe.isOnlyNight() || DayTimeHelper.isNight(m.server()))
                && (recipe.getFocusConstellation().isEmpty() || recipe.getFocusConstellation().get().equals(focus(m)))
                && recipe.getGrid().matches(input.getGridInputs(), input.getRelayInputs());
    }
    private static Optional<RecipeHolder<AltarRecipe>> select(AstralAdvancedMachineBlockEntity m, Input input) {
        for (var holder : m.server().getRecipeManager().getAllRecipesFor(RecipeTypesAS.ALTAR_CRAFTING_TYPE.get())) {
            if (holder.value().getClass() != AltarRecipe.class) return Optional.empty();
            if (matches(m, holder.value(), input)) return Optional.of(holder);
        }
        return Optional.empty();
    }
    public static Set<ResourceLocation> inputLumenTypes(AstralAdvancedMachineBlockEntity m) {
        if (!m.live() || m.kind().family != AstralAdvancedMachineKind.Family.ALTAR) return Set.of();
        var selected = select(m, new Input(m)); if (selected.isEmpty() || !supported(selected.get().value())) return Set.of();
        Set<ResourceLocation> result = new LinkedHashSet<>();
        for (var required : selected.get().value().getRequiredLumen()) if (!required.isEmpty()) result.add(AstralLumenBuffer.id(required.getLumen()));
        return result;
    }
    public static boolean tick(AstralAdvancedMachineBlockEntity m) {
        long generation = m.loadGeneration();
        Epoch previous = EPOCHS.put(m, new Epoch(m.loadGeneration(), m.materialRevision()));
        if (previous != null && previous.load() == m.loadGeneration() && previous.material() != m.materialRevision()) materialChanged(m);
        if (m.process().contains("altar_end")) { finishEvents(m); return false; }
        UUID actor = actorId(m);
        // Native activities retain a real START actor UUID, not an online player or a dimension-bound actor surrogate.
        if (actor == null) { m.status(Status.NO_PLAYER); return false; }
        Input input = new Input(m); var selected = select(m, input);
        if (selected.isEmpty() || !supported(selected.get().value())) { abort(m); m.status(Status.NO_RECIPE); return false; }
        var holder = selected.get(); AltarRecipe recipe = holder.value(); String signature = AstralFocalExecution.signature(AltarRecipe.CODEC.codec(), recipe, m);
        var state = m.process(); boolean same = holder.id().toString().equals(state.getString("altar_recipe")) && signature.equals(state.getString("altar_signature"));
        if (!same && state.contains("altar_recipe")) { abort(m); return false; }
        if (!same || state.getBoolean("altar_restart")) {
            if (!state.getBoolean("armed")) { m.status(Status.IDLE); return false; }
            long revision = m.inputRevision(); ListTag before = snapshots(m);
            var active = ActiveAltarRecipe.of(holder, actor, m.getDirection());
            if (!m.allowStart(holder.id())) return false;
            var event = new RecipeEvent.Altar.Start(holder, active); NeoForge.EVENT_BUS.post(event);
            if (event.isCanceled() || !m.mayWork() || m.loadGeneration() != generation || !actor.equals(actorId(m)) || revision != m.inputRevision() || !before.equals(snapshots(m))) { m.status(Status.CANCELED); return false; }
            var next = m.process().copy(); next.putString("altar_recipe", holder.id().toString()); next.putString("altar_signature", signature);
            next.putInt("altar_progress", 0); next.remove("altar_restart"); next.putUUID("altar_actor", actor); m.state(next);
        }
        if (!m.hasOutputSpace()) { m.status(Status.OUTPUT_FULL); return false; }
        long revision = m.inputRevision(); ListTag before = snapshots(m);
        if (!m.payWork()) return false;
        if (!m.mayWork() || m.loadGeneration() != generation || !actor.equals(actorId(m)) || revision != m.inputRevision() || !before.equals(snapshots(m))
                || !matches(m, recipe, new Input(m)) || !signature.equals(AstralFocalExecution.signature(AltarRecipe.CODEC.codec(), recipe, m))) { m.refundWork(); return false; }
        var next = m.process().copy(); int clock = next.getInt("altar_clock") + 1; next.putInt("altar_clock", clock);
        Map<Integer, ItemStack> after = new LinkedHashMap<>(); List<ItemStack> captured = readItems(next, "altar_paid_extra", m);
        boolean extraReady = captured.size() == recipe.getRequiredAdditionalInputs().size();
        if (!extraReady) {
            var extraPlan = additionalPlan(m, recipe.getRequiredAdditionalInputs());
            if (extraPlan.isPresent()) {
                for (int i = 0; i < EXTRA.length; i++) if (extraPlan.get().debit()[i] > 0) { var stack = m.stack(EXTRA[i]); stack.shrink(extraPlan.get().debit()[i]); after.put(EXTRA[i], stack); }
                captured = extraPlan.get().captured(); writeItems(next, "altar_paid_extra", captured, m); extraReady = true;
            }
        }
        Map<Integer, Integer> fluidDebits = new LinkedHashMap<>(); int[] drawn = next.getIntArray("altar_drawn_fluid");
        if (drawn.length != recipe.getRequiredFluid().size()) drawn = new int[recipe.getRequiredFluid().size()];
        if ((clock + 10) % 40 == 0) for (int i = 0; i < drawn.length; i++) {
            FluidStack required = recipe.getRequiredFluid().get(i); int amount = Math.min(250, required.getAmount() - drawn[i]); if (amount <= 0) continue;
            int left = amount; Map<Integer, Integer> attempt = new LinkedHashMap<>();
            for (int t = 0; t < m.tanks().size(); t++) if (FluidStack.isSameFluidSameComponents(required, m.tank(t).getFluid())) {
                int available = m.tank(t).getFluidAmount() - fluidDebits.getOrDefault(t, 0), take = Math.min(left, available);
                if (take > 0) { attempt.put(t, take); left -= take; } if (left == 0) break;
            }
            if (left == 0) { attempt.forEach((t, amountPaid) -> fluidDebits.merge(t, amountPaid, Integer::sum)); drawn[i] += amount; }
        }
        next.putIntArray("altar_drawn_fluid", drawn); CompoundTag lumenPaid = next.getCompound("altar_drawn_lumen").copy(); Map<Lumen, Integer> lumenDebits = new LinkedHashMap<>();
        if (clock % 40 == 0) for (var required : recipe.getRequiredLumen()) {
            String key = AstralLumenBuffer.id(required.getLumen()).toString(); int amount = Math.min(100, required.getAmount() - lumenPaid.getInt(key));
            amount = Math.min(amount, m.lumen().amount(required.getLumen()));
            if (amount > 0) { lumenDebits.put(required.getLumen(), amount); lumenPaid.putInt(key, lumenPaid.getInt(key) + amount); break; }
        }
        next.put("altar_drawn_lumen", lumenPaid);
        boolean fluidReady = true, lumenReady = true;
        for (int i = 0; i < drawn.length; i++) fluidReady &= drawn[i] >= recipe.getRequiredFluid().get(i).getAmount();
        for (var required : recipe.getRequiredLumen()) lumenReady &= lumenPaid.getInt(AstralLumenBuffer.id(required.getLumen()).toString()) >= required.getAmount();
        boolean stars = recipe.getRequiredStarlight().stream().allMatch(c -> m.receivedStarlight(RegistriesAS.REGISTRY_CONSTELLATIONS.getKey(c)) > 0);
        int progress = extraReady && fluidReady && lumenReady && stars ? next.getInt("altar_progress") + 1 : 0;
        next.putInt("altar_progress", progress); m.progress(progress, recipe.getDuration());
        m.status(!extraReady ? Status.NO_RECIPE : !fluidReady ? Status.NO_FLUID : !lumenReady ? Status.NO_LUMEN : !stars ? Status.NO_CONSTELLATION : Status.PROCESSING);
        if (progress < recipe.getDuration()) {
            boolean paid = m.commit(after, List.of(), lumenDebits, Map.of(), fluidDebits, next); if (!paid) m.refundWork(); return paid;
        }
        List<ItemStack> outputs = new ArrayList<>();
        if (!consumeGrid(m, recipe, after, outputs)) { m.refundWork(); return false; }
        Input outputInput = new Input(m); var effects = new CompoundTag(); List<ItemStack> crafted = applyModifiers(m, recipe, outputInput, effects);
        if (crafted == null || !m.mayWork() || m.loadGeneration() != generation || revision != m.inputRevision() || !before.equals(snapshots(m)) || !actor.equals(actorId(m))) { m.refundWork(); return false; }
        outputs.addAll(crafted);
        if (recipe.getBaseFocusShatterChance() > 0 && recipe.getFocusConstellation().isPresent() && m.random().nextFloat() < recipe.getBaseFocusShatterChance()) after.put(42, ItemStack.EMPTY);
        next.remove("altar_paid_extra");
        boolean chain = recipe.mayChain() && afterMatches(m, recipe, after);
        // Native chaining remains its own recipe behavior. The user's continuous-start preference
        // survives an ordinary finished batch; STOP prevents another chain/batch after this one.
        if (!chain || !next.getBoolean("armed")) next = cleared(next);
        effects.putString("recipe", holder.id().toString()); effects.putUUID("actor", actor); effects.putInt("progress", progress); effects.putInt("clock", clock);
        ListTag paidLumen = new ListTag();
        for (String key : lumenPaid.getAllKeys()) { var type = AstralLumenBuffer.resolve(ResourceLocation.tryParse(key)); if (type != null)
            paidLumen.add(LumenStack.CODEC.encodeStart(RegistryOps.create(NbtOps.INSTANCE, m.server().registryAccess()), type.stack(lumenPaid.getInt(key))).getOrThrow()); }
        effects.put("drawn_lumen", paidLumen); CompoundTag paidFluids = new CompoundTag();
        for (int i = 0; i < drawn.length; i++) if (drawn[i] > 0) paidFluids.put(Integer.toString(i), FluidStack.CODEC.encodeStart(RegistryOps.create(NbtOps.INSTANCE, m.server().registryAccess()), recipe.getRequiredFluid().get(i).copyWithAmount(drawn[i])).getOrThrow());
        effects.put("drawn_fluid", paidFluids);
        effects.put("definition", AltarRecipe.CODEC.codec().encodeStart(RegistryOps.create(NbtOps.INSTANCE, m.server().registryAccess()), recipe).getOrThrow());
        next.put("altar_end", effects);
        boolean paid = m.commit(after, outputs, lumenDebits, Map.of(), fluidDebits, next); if (!paid) m.refundWork();
        if (paid && m.live() && m.loadGeneration() == generation && !m.hasUnsettledJournal()) finishEvents(m); return paid;
    }
    private static boolean afterMatches(AstralAdvancedMachineBlockEntity m, AltarRecipe recipe, Map<Integer, ItemStack> after) {
        var main = new ArrayList<ItemStack>(); var relay = new ArrayList<ItemStack>();
        for (int i = 0; i < 9; i++) main.add(after.getOrDefault(i, m.stack(i)));
        for (int i = 0; i < 25; i++) relay.add(i == 12 ? ItemStack.EMPTY : after.getOrDefault(9 + i, m.stack(9 + i)));
        return recipe.getGrid().matches(main, relay) && (recipe.getFocusConstellation().isEmpty() || !after.getOrDefault(42, m.stack(42)).isEmpty());
    }
    private record ExtraPlan(int[] debit, List<ItemStack> captured) { }
    /** Each counted ingredient uses one component-identical group, as native collectMergeableItems does. */
    private static Optional<ExtraPlan> additionalPlan(AstralAdvancedMachineBlockEntity m, List<SizedIngredient> needs) {
        int[] available = Arrays.stream(EXTRA).map(role -> m.stack(role).getCount()).toArray();
        return allocateExtra(m, needs, 0, available, new int[EXTRA.length], new ArrayList<>());
    }
    private static Optional<ExtraPlan> allocateExtra(AstralAdvancedMachineBlockEntity m, List<SizedIngredient> needs, int index, int[] available, int[] debit, List<ItemStack> paid) {
        if (index == needs.size()) return Optional.of(new ExtraPlan(debit, paid));
        SizedIngredient need = needs.get(index); if (need.count() <= 0) return Optional.empty();
        List<ItemStack> tried = new ArrayList<>();
        for (int candidate = 0; candidate < EXTRA.length; candidate++) {
            ItemStack type = m.stack(EXTRA[candidate]); if (type.isEmpty() || !need.ingredient().test(type) || tried.stream().anyMatch(stack -> ItemStack.isSameItemSameComponents(stack, type))) continue;
            tried.add(type); int total = 0; for (int i = 0; i < EXTRA.length; i++) if (ItemStack.isSameItemSameComponents(type, m.stack(EXTRA[i]))) total += available[i];
            if (total < need.count()) continue;
            int[] remaining = available.clone(), spent = debit.clone(); int amount = need.count();
            for (int i = 0; i < EXTRA.length && amount > 0; i++) if (ItemStack.isSameItemSameComponents(type, m.stack(EXTRA[i]))) { int take = Math.min(amount, remaining[i]); remaining[i] -= take; spent[i] += take; amount -= take; }
            var captured = new ArrayList<>(paid); captured.add(type.copyWithCount(need.count()));
            var result = allocateExtra(m, needs, index + 1, remaining, spent, captured); if (result.isPresent()) return result;
        }
        return Optional.empty();
    }
    private static boolean consumeGrid(AstralAdvancedMachineBlockEntity m, AltarRecipe recipe, Map<Integer, ItemStack> after, List<ItemStack> remainder) {
        for (int slot = 0; slot < 34; slot++) {
            if (slot == 21) continue; IngredientBridge ingredient = slot < 9 ? recipe.getGrid().getInputs().get(slot) : recipe.getGrid().getRelayInputs().get(slot - 9);
            if (ingredient.isEmpty()) continue; ItemStack[] value = {m.stack(slot)};
            boolean success = ingredient.consume(() -> { var extracted = value[0].copyWithCount(1); value[0].shrink(1); return extracted; }, returned -> {
                if (value[0].isEmpty()) { value[0] = returned.copy(); return ItemStack.EMPTY; }
                if (ItemStack.isSameItemSameComponents(value[0], returned) && value[0].getCount() + returned.getCount() <= value[0].getMaxStackSize()) { value[0].grow(returned.getCount()); return ItemStack.EMPTY; }
                return returned;
            }, stack -> remainder.add(stack.copy()), false);
            if (!success) return false; after.put(slot, value[0]);
        }
        return true;
    }
    private static List<ItemStack> applyModifiers(AstralAdvancedMachineBlockEntity m, AltarRecipe recipe, Input input, CompoundTag effects) {
        List<ItemStack> current = recipe.getOutputs();
        for (AltarRecipeOutputModifier modifier : recipe.getOutputModifiers()) {
            List<ItemStack> next = new ArrayList<>();
            for (ItemStack original : current) {
                ItemStack output = original.copy();
                if (modifier instanceof AltarOutputUpdateResearchTier research) effects.putString("research", research.getTier().getSerializedName());
                else if (modifier instanceof AltarOutputSetBlock block) {
                    var state = WeightedRandom.getRandomItem(m.random(), block.getBlockStates()).map(entry -> entry.data()).orElse(null);
                    var target = state == null ? null : upgradeKind(state); if (target == null || target.tier <= m.kind().tier) return null;
                    effects.putString("upgrade", target.name()); output = ItemStack.EMPTY;
                } else output = applyInventoryModifier(modifier, output, input, m.server(), m.random());
                if (!output.isEmpty()) next.add(output);
            }
            current = next;
        }
        return current;
    }
    private static final Set<Class<?>> INVENTORY_MODIFIERS = Set.of(
            AltarOutputAddEnchantmentModifier.class, AltarOutputAddGemModifier.class, AltarOutputCopyDataComponents.class,
            AltarOutputEngraveLumen.class, AltarOutputGenerateArtifactShardLoot.class, AltarOutputGenerateIdentifier.class,
            AltarOutputIncreaseEnchantments.class,
            AltarOutputMergeCrystalProperties.class, AltarOutputReplaceWithInput.class, AltarOutputSetCrystalCount.class,
            AltarOutputSetDataComponent.class, AltarOutputSetFlag.class);

    public static boolean isInventoryModifier(AltarRecipeOutputModifier modifier) {
        if (!INVENTORY_MODIFIERS.contains(modifier.getClass())) return false;
        if (modifier instanceof AltarOutputReplaceWithInput selected) {
            return selected.getInputSlot() >= 0
                    && selected.getInputSlot() < (selected.getSlotType() == AltarOutputReplaceWithInput.SlotType.ALTAR_GRID ? 9 : 25);
        }
        return !(modifier instanceof AltarOutputIncreaseEnchantments enchantment)
                || Float.isFinite(enchantment.getAdditionalLevelChance())
                && enchantment.getAdditionalLevelChance() >= 0 && enchantment.getAdditionalLevelChance() < 1;
    }

    public static ItemStack applyInventoryModifier(AltarRecipeOutputModifier modifier, ItemStack output,
            AltarCraftingInput input, ServerLevel server, RandomSource random) {
        if (modifier instanceof AltarOutputGenerateArtifactShardLoot loot) {
            var stored = output.getOrDefault(DataComponentsAS.STORED_ITEMS, StoredItemsComponent.EMPTY);
            for (var generated : LootUtil.generateArtifactLoot(server, loot.getCountRange(), random)) {
                stored = stored.accept(generated);
            }
            output.set(DataComponentsAS.STORED_ITEMS, stored);
        } else if (modifier instanceof AltarOutputIncreaseEnchantments enchantments) {
            EnchantmentHelper.updateEnchantments(output, mutable -> mutable.keySet().forEach(enchantment -> {
                if (!enchantment.is(EnchantmentTags.CURSE) && enchantment.value().getMaxLevel() != 1) {
                    int level = mutable.getLevel(enchantment) + 1;
                    while (random.nextFloat() < enchantments.getAdditionalLevelChance()) level++;
                    mutable.upgrade(enchantment, level);
                }
            }));
        } else if (modifier instanceof AltarOutputEngraveLumen engraving) {
            var previous = output.getOrDefault(DataComponentsAS.CRYSTAL_ATTRIBUTES, CrystalAttributesComponent.defaultEmpty());
            if (previous.getTotalTierCount() < previous.getProperties().maxTierCount()) {
                var property = WeightedRandom.getRandomItem(random, engraving.getProperties()).map(entry -> entry.data()).orElse(null);
                if (property != null && previous.getAttributeTier(property) < property.getMaxTier()) {
                    var event = new CrystalPropertyEvent.Change(output.copy(), CrystalPropertyEvent.Change.Type.ENGRAVE_PROPERTY,
                            previous, previous.setAttributeTier(property, previous.getAttributeTier(property) + 1));
                    NeoForge.EVENT_BUS.post(event);
                    output.set(DataComponentsAS.CRYSTAL_ATTRIBUTES, event.getResultComponent());
                    CrystalToolItem.updateModifiers(output);
                }
            }
        } else if (modifier instanceof AltarOutputAddGemModifier) {
            var existing = output.get(DataComponentsAS.DYNAMIC_MODIFIERS);
            if (existing != null) {
                var modifiers = new ArrayList<>(existing.modifiers());
                DynamicAttributeModifier generated = null;
                for (int attempts = 0; attempts < 50 && generated == null; attempts++) {
                    generated = DynamismGemModifierHelper.generateModifier(modifiers, random, 3F);
                }
                if (generated != null) {
                    modifiers.add(generated);
                    output.set(DataComponentsAS.DYNAMIC_MODIFIERS, new DynamicModifiersComponent(modifiers));
                }
            }
        } else {
            output = modifier.modifyOutput(output, input, server.registryAccess());
        }
        return output;
    }

    private static AstralAdvancedMachineKind upgradeKind(BlockState state) {
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        return switch (id) { case "astralsorcery:altar_resonance" -> AstralAdvancedMachineKind.RESONANCE_ALTAR_ASSEMBLER;
            case "astralsorcery:altar_luminance" -> AstralAdvancedMachineKind.LUMINANCE_ALTAR_ASSEMBLER;
            case "astralsorcery:altar_radiance" -> AstralAdvancedMachineKind.RADIANCE_ALTAR_ASSEMBLER; default -> null; };
    }
    private static ListTag snapshots(AstralAdvancedMachineBlockEntity m) {
        ListTag tag = AstralFocalExecution.inputSnapshot(m, 0, 43); for (int role : new int[]{56, 57}) tag.add(m.stack(role).saveOptional(m.server().registryAccess())); return tag;
    }
    private static List<ItemStack> readItems(CompoundTag tag, String key, AstralAdvancedMachineBlockEntity m) {
        List<ItemStack> items = new ArrayList<>(); for (Tag raw : tag.getList(key, Tag.TAG_COMPOUND)) items.add(ItemStack.parseOptional(m.server().registryAccess(), (CompoundTag)raw)); return items;
    }
    private static void writeItems(CompoundTag tag, String key, List<ItemStack> items, AstralAdvancedMachineBlockEntity m) {
        ListTag result = new ListTag(); for (ItemStack item : items) result.add(item.saveOptional(m.server().registryAccess())); tag.put(key, result);
    }
    private static CompoundTag cleared(CompoundTag state) { var next = state.copy(); for (String key : new ArrayList<>(next.getAllKeys())) if (key.startsWith("altar_") && !key.equals("altar_end")) next.remove(key); return next; }
    private static void abort(AstralAdvancedMachineBlockEntity m) {
        if (!m.process().contains("altar_recipe")) return;
        var next = cleared(m.process()); var refund = readItems(m.process(), "altar_paid_extra", m);
        if (refund.isEmpty()) m.state(next); else m.commit(Map.of(), refund, Map.of(), Map.of(), Map.of(), next); m.progress(0, 1);
    }
    /** Invoked only after the shared resource journal is fully settled. */
    public static void finishEvents(AstralAdvancedMachineBlockEntity m) {
        if (!m.live() || m.hasUnsettledJournal() || !m.process().contains("altar_end")) return;
        CompoundTag receipt = m.process().getCompound("altar_end").copy();
        if (!receipt.hasUUID("actor")) { m.status(Status.INPUT_CHANGED); return; }
        UUID actor = receipt.getUUID("actor");
        ResourceLocation id = ResourceLocation.tryParse(receipt.getString("recipe"));
        var definition = AltarRecipe.CODEC.codec().parse(RegistryOps.create(NbtOps.INSTANCE, m.server().registryAccess()), receipt.get("definition")).result();
        if (definition.isEmpty() || id == null) { m.status(Status.INPUT_CHANGED); return; }
        if (receipt.contains("research")) {
            ResearchTier tier = Arrays.stream(ResearchTier.values()).filter(value -> value.getSerializedName().equals(receipt.getString("research"))).findFirst().orElse(null);
            // A paid personal reward is independent of product settlement and subsequent mechanical batches.
            receipt.remove("research"); var next = m.process().copy(); next.put("altar_end", receipt.copy());
            if (tier != null) AstralDeferredEvents.queueResearch(next, actor, tier);
            m.state(next);
        }
        if (receipt.contains("upgrade")) {
            AstralAdvancedMachineKind target;
            try { target = AstralAdvancedMachineKind.valueOf(receipt.getString("upgrade")); } catch (IllegalArgumentException invalid) { return; }
            // Keep this paid ticket inside the full saved payload until the replacement has really loaded it.
            // The new real machine completes the same ticket next tick; a canceled replacement cannot fire End.
            if (m.kind() != target) { upgrade(m, target); return; }
        }
        var next = m.process().copy(); next.remove("altar_end"); m.state(next);
        var active = ActiveAltarRecipe.of(new RecipeHolder<>(id, definition.get()), actor, m.getDirection());
        // A genuine activity DTO carries paid progress; no imaginary native altar is attached.
        CompoundTag activeTag = (CompoundTag)ActiveAltarRecipe.CODEC.encodeStart(RegistryOps.create(NbtOps.INSTANCE, m.server().registryAccess()), active).getOrThrow();
        activeTag.putInt("progress_tick", receipt.getInt("progress")); activeTag.putInt("tick", receipt.getInt("clock"));
        activeTag.put("drawn_lumen", receipt.getList("drawn_lumen", Tag.TAG_COMPOUND).copy()); activeTag.put("drawn_fluid", receipt.getCompound("drawn_fluid").copy());
        active = ActiveAltarRecipe.CODEC.parse(RegistryOps.create(NbtOps.INSTANCE, m.server().registryAccess()), activeTag).getOrThrow();
        NeoForge.EVENT_BUS.post(new RecipeEvent.Altar.End(definition.get(), active));
    }
    private static boolean upgrade(AstralAdvancedMachineBlockEntity m, AstralAdvancedMachineKind target) {
        if (!m.live() || m.hasUnsettledJournal() || target.family != AstralAdvancedMachineKind.Family.ALTAR || target.tier <= m.kind().tier) return false;
        var registries = m.server().registryAccess(); var oldState = m.getBlockState(); long energy = m.getNativeEnergyContainer().getEnergy();
        CompoundTag saved = m.saveWithFullMetadata(registries); BlockState replacement = AstralAdvancedRegistries.block(target).get().defaultBlockState();
        for (var property : oldState.getProperties()) replacement = copyProperty(oldState, replacement, property);
        var server = m.server(); var pos = m.getBlockPos();
        if (!server.setBlock(pos, replacement, 3)) return false;
        if (!(server.getBlockEntity(pos) instanceof AstralAdvancedMachineBlockEntity upgraded) || upgraded.kind() != target) return false;
        saved.putString("id", BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(upgraded.getType()).toString()); saved.putInt("x", pos.getX()); saved.putInt("y", pos.getY()); saved.putInt("z", pos.getZ());
        upgraded.loadWithComponents(saved, registries); upgraded.getNativeEnergyContainer().setEnergy(energy); upgraded.setChanged(); return true;
    }
    private static <T extends Comparable<T>> BlockState copyProperty(BlockState source, BlockState target, net.minecraft.world.level.block.state.properties.Property<T> property) {
        return target.hasProperty(property) ? target.setValue(property, source.getValue(property)) : target;
    }
}
