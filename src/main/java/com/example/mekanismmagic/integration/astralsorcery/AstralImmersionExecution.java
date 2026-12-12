package com.example.mekanismmagic.integration.astralsorcery;

import com.mojang.serialization.JsonOps;
import hellfirepvp.astralsorcery.EnumExtensions;
import hellfirepvp.astralsorcery.common.block.tile.GemCrystalClusterBlock.GrowthStageType;
import hellfirepvp.astralsorcery.common.component.CrystalAttributesComponent;
import hellfirepvp.astralsorcery.common.component.IdentifierComponent;
import hellfirepvp.astralsorcery.common.component.LumenComponent;
import hellfirepvp.astralsorcery.common.component.StoredLumenComponent;
import hellfirepvp.astralsorcery.common.crystal.CrystalProperty;
import hellfirepvp.astralsorcery.common.crystal.CrystalPropertyGenerator;
import hellfirepvp.astralsorcery.common.event.CrystalPropertyEvent;
import hellfirepvp.astralsorcery.common.ingredient.IsLumenBindableIngredient;
import hellfirepvp.astralsorcery.common.item.tool.CrystalToolItem;
import hellfirepvp.astralsorcery.common.lib.*;
import hellfirepvp.astralsorcery.common.lumen.binding.LumenBindingType;
import hellfirepvp.astralsorcery.common.lumen.binding.data.LumenBindingTypeLoader;
import hellfirepvp.astralsorcery.common.perk.DynamismGemModifierHelper;
import hellfirepvp.astralsorcery.common.recipe.liquid.output.*;
import hellfirepvp.astralsorcery.common.util.MiscUtil;
import hellfirepvp.astralsorcery.common.util.RandomMobEffectInstance;
import hellfirepvp.astralsorcery.common.util.data.IntRange;
import hellfirepvp.astralsorcery.common.util.level.DayTimeHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedRandom;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;

/** Native .51 algorithms over detached material, with their real public components/events. */
public final class AstralImmersionExecution {
    private AstralImmersionExecution() { }

    public static Outcome resolve(AstralImmersionRecipeBridge.Match match, List<ItemStack> material, RandomSource random) {
        var modifier = match.holder().value().getOutputModifiers().getFirst();
        ItemStack primary = material.getFirst();
        List<ItemStack> others = material.subList(1, material.size()).stream().filter(stack -> !stack.isEmpty()).toList();
        if (modifier instanceof LiquidStarlightOutputDropItem drop) return output(drop.getResult());
        if (modifier instanceof LiquidStarlightOutputGrowSize) return grow(primary, random);
        if (modifier instanceof LiquidStarlightOutputMergeCrystal) return merge(primary, others, random);
        if (modifier instanceof LiquidStarlightOutputEngraveLumen engrave) return engrave(primary, engrave, random);
        if (modifier instanceof LiquidStarlightOutputBindLumen) return bind(primary, others);
        if (modifier instanceof LiquidStarlightOutputFillLumen) return fill(primary, others);
        if (modifier instanceof LiquidStarlightOutputFormCrystalCluster) {
            var previous = attributes(primary);
            var defaults = ItemsAS.CELESTIAL_CRYSTAL.get().components().getOrDefault(DataComponentsAS.CRYSTAL_ATTRIBUTES.get(), CrystalAttributesComponent.defaultEmpty());
            var generated = CrystalPropertyGenerator.generateRandomProperties(previous.setProperties(defaults.getProperties()));
            var event = new CrystalPropertyEvent.Change(primary.copy(), CrystalPropertyEvent.Change.Type.FORM_CRYSTAL_CLUSTER, previous, generated);
            NeoForge.EVENT_BUS.post(event);
            ItemStack crystal = ItemsAS.CELESTIAL_CRYSTAL.toStack();
            crystal.set(DataComponentsAS.CRYSTAL_ATTRIBUTES, event.getResultComponent());
            return new Outcome(List.of(), true, new Cluster(false, crystal));
        }
        if (modifier instanceof LiquidStarlightOutputFormGemCrystalCluster) return new Outcome(List.of(), true, new Cluster(true, ItemStack.EMPTY));
        throw new IllegalArgumentException("Unverified immersion modifier");
    }

    private static Outcome grow(ItemStack primary, RandomSource random) {
        ItemStack crystal = primary.copyWithCount(1);
        var component = attributes(crystal);
        if (component.getTotalTierCount() >= component.getProperties().maxTierCount()) return Outcome.NO_ITEM_CHANGE;
        float chance = component.getTotalTierCount() >= component.getProperties().generateCount() ? .4F : 1F;
        if (random.nextFloat() < chance) {
            int current = component.getAttributeTier(CrystalPropertiesAS.SIZE);
            if (current >= CrystalPropertiesAS.SIZE.get().getMaxTier()) return Outcome.NO_ITEM_CHANGE;
            applyChange(crystal, CrystalPropertyEvent.Change.Type.GROW_SIZE, component,
                    component.setAttributeTier(CrystalPropertiesAS.SIZE, current + 1));
        }
        return output(crystal);
    }

    private static Outcome engrave(ItemStack primary, LiquidStarlightOutputEngraveLumen modifier, RandomSource random) {
        ItemStack crystal = primary.copyWithCount(1);
        var component = attributes(crystal);
        if (component.getTotalTierCount() >= component.getProperties().maxTierCount()) return Outcome.NO_ITEM_CHANGE;
        CrystalProperty property = WeightedRandom.getRandomItem(random, modifier.getProperties()).map(net.minecraft.util.random.WeightedEntry.Wrapper::data).orElse(null);
        if (property != null && component.getAttributeTier(property) < property.getMaxTier()) {
            applyChange(crystal, CrystalPropertyEvent.Change.Type.ENGRAVE_PROPERTY, component,
                    component.setAttributeTier(property, component.getAttributeTier(property) + 1));
        }
        return output(crystal);
    }

    private static Outcome merge(ItemStack primary, List<ItemStack> others, RandomSource random) {
        if (others.isEmpty()) return Outcome.NO_ITEM_CHANGE;
        var first = attributes(primary); var second = attributes(others.getFirst());
        var to = first.getTotalTierCount() >= second.getTotalTierCount() ? first : second;
        var from = to == first ? second : first;
        var previousTo = to; var previousFrom = from;
        ItemStack output = to == first ? primary.copy() : others.getFirst().copy();
        int amount = Math.min(to.getProperties().maxTierCount() - to.getTotalTierCount(), from.getTotalTierCount());
        int moved = 0;
        for (int i = 0; i < amount; i++) {
            var selected = MiscUtil.getWeightedRandomEntry(from.getAttributes(), random, CrystalAttributesComponent.TieredAttribute::getTier);
            if (selected.isPresent()) {
                var attribute = selected.get();
                from = from.setAttributeTier(attribute, attribute.getTier() - 1);
                if (random.nextFloat() <= 1F - Math.min(moved, 3) * .2F) to = to.setAttributeTier(attribute, to.getAttributeTier(attribute) + 1);
                moved++;
            }
        }
        var event = new CrystalPropertyEvent.Merge(output.copy(), CrystalPropertyEvent.Merge.Type.MERGE_CRYSTALS, List.of(previousFrom, previousTo), to);
        NeoForge.EVENT_BUS.post(event);
        output.set(DataComponentsAS.CRYSTAL_ATTRIBUTES, event.getResultComponent());
        CrystalToolItem.updateModifiers(output);
        return output(output);
    }

    private static void applyChange(ItemStack crystal, CrystalPropertyEvent.Change.Type type,
                                    CrystalAttributesComponent previous, CrystalAttributesComponent next) {
        var event = new CrystalPropertyEvent.Change(crystal.copy(), type, previous, next);
        NeoForge.EVENT_BUS.post(event);
        crystal.set(DataComponentsAS.CRYSTAL_ATTRIBUTES, event.getResultComponent());
        CrystalToolItem.updateModifiers(crystal);
    }

    private static Outcome bind(ItemStack primary, List<ItemStack> others) {
        ItemStack input = others.stream().filter(IsLumenBindableIngredient.INSTANCE::test).findFirst().orElse(ItemStack.EMPTY);
        var bound = bindLumen(primary, input, true);
        return bound.isEmpty() ? Outcome.NO_ITEM_CHANGE : output(bound);
    }

    /** Operates on one detached item. Universal binding leaves replenishment to the resource machine. */
    public static ItemStack bindLumen(ItemStack primary, ItemStack input, boolean initialCharge) {
        var lumen = primary.getOrDefault(DataComponentsAS.LUMEN, LumenComponent.EMPTY).lumen();
        if (input.isEmpty() || lumen.is(LumenAS.NONE.getKey()) || !IsLumenBindableIngredient.INSTANCE.test(input))
            return ItemStack.EMPTY;
        var loader = LumenBindingTypeLoader.getInstance();
        var binding = loader.getLumenBindingType(LogicalSide.SERVER, lumen.getKey());
        if (binding.isEmpty()) return ItemStack.EMPTY;
        ItemStack output = input.copyWithCount(1);
        if (IsLumenBindableIngredient.INSTANCE.isPotionLumenBindable(output)) {
            // Actual .51 prismatic branch changes only a discarded local copy; it never consumes/drops.
            if (lumen.is(LumenAS.PRISMATIC.getKey())) return ItemStack.EMPTY;
            var effect = loader.getBindingType(LogicalSide.SERVER, binding.get()).flatMap(LumenBindingType::getPotionEffect);
            if (effect.isEmpty()) return ItemStack.EMPTY;
            return applyPotionEffect(output, effect.get());
        }
        var component = output.getOrDefault(DataComponentsAS.STORED_LUMEN, StoredLumenComponent.EMPTY);
        int maximum = component.getStoredLumen(lumen.value()).map(StoredLumenComponent.StoredLumen::maxAmount).orElse(component.properties().capacity());
        int stored = component.getStoredLumen(lumen.value()).map(StoredLumenComponent.StoredLumen::amount).orElse(0);
        if (!lumen.is(LumenAS.PRISMATIC.getKey())) {
            for (var other : new HashSet<>(component.boundLumen().keySet())) {
                if (other.getRegistryKey().isEmpty() || !LumenAS.PRISMATIC.is(other.getRegistryKey().get())) {
                    component = component.removeBinding(other).updateLumenStack(other, 0, component.properties().capacity());
                }
            }
        }
        component = component.updateLumenStack(lumen.value(), (int) Math.min((long) stored + (initialCharge ? StoredLumenComponent.DEFAULT_CAPACITY : 0), maximum), maximum)
                .updateProperties(StoredLumenComponent.Properties::allowFill);
        output.set(DataComponentsAS.STORED_LUMEN, component);
        LumenBindingType.applyBinding(lumen.value(), binding.get(), output);
        return output;
    }

    /** An opt-in automation recipe uses the lower limits of the loaded Astral effect. */
    public static ItemStack bindStardewAtMinimum(HolderLookup.Provider registries, ItemStack seed, ItemStack potion) {
        if (!IsLumenBindableIngredient.INSTANCE.isPotionLumenBindable(potion)) return ItemStack.EMPTY;
        var lumen = seed.getOrDefault(DataComponentsAS.LUMEN, LumenComponent.EMPTY).lumen();
        if (lumen.is(LumenAS.NONE.getKey()) || lumen.is(LumenAS.PRISMATIC.getKey())) return ItemStack.EMPTY;
        var loader = LumenBindingTypeLoader.getInstance();
        var binding = loader.getLumenBindingType(LogicalSide.SERVER, lumen.getKey())
                .flatMap(id -> loader.getBindingType(LogicalSide.SERVER, id));
        var ops = RegistryOps.create(JsonOps.INSTANCE, registries);
        return binding.flatMap(value -> LumenBindingType.CODEC.encodeStart(ops, value).result())
                .filter(encoded -> encoded.isJsonObject() && encoded.getAsJsonObject().has("potion_effect"))
                .flatMap(encoded -> RandomMobEffectInstance.CODEC.parse(ops, encoded.getAsJsonObject().get("potion_effect")).result())
                .map(effect -> applyPotionEffect(potion.copyWithCount(1), minimumEffect(effect).createEffect(RandomSource.create(0))))
                .orElse(ItemStack.EMPTY);
    }

    private static RandomMobEffectInstance minimumEffect(RandomMobEffectInstance source) {
        var duration = IntRange.of(source.getDurationRange().getMinInclusive());
        var amplifier = IntRange.of(source.getAmplifierRange().getMinInclusive());
        return source.getHiddenEffect().map(AstralImmersionExecution::minimumEffect)
                .map(hidden -> RandomMobEffectInstance.of(source.getEffect(), duration, amplifier, hidden))
                .orElseGet(() -> RandomMobEffectInstance.of(source.getEffect(), duration, amplifier));
    }

    private static ItemStack applyPotionEffect(ItemStack output, MobEffectInstance effect) {
        var previous = output.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
        var contents = new PotionContents(Optional.empty(), previous.customColor(), previous.customEffects()).withEffectAdded(effect);
        output.set(DataComponents.POTION_CONTENTS, contents);
        output.set(DataComponents.RARITY, EnumExtensions.RARITY_RELIC.getValue());
        return output;
    }

    private static Outcome fill(ItemStack primary, List<ItemStack> others) {
        var lumen = primary.getOrDefault(DataComponentsAS.LUMEN, LumenComponent.EMPTY).lumen();
        if (lumen.is(LumenAS.NONE.getKey())) return Outcome.NO_ITEM_CHANGE;
        ItemStack input = others.stream().filter(stack -> stack.getOrDefault(DataComponentsAS.STORED_LUMEN, StoredLumenComponent.EMPTY)
                .canStoreFromExistingLumen(lumen.value())).findFirst().orElse(ItemStack.EMPTY);
        var filled = fillLumen(primary, input, StoredLumenComponent.DEFAULT_CAPACITY);
        return filled.isEmpty() ? Outcome.NO_ITEM_CHANGE : output(filled);
    }

    public static ItemStack fillLumen(ItemStack primary, ItemStack input, int amount) {
        var lumen = primary.getOrDefault(DataComponentsAS.LUMEN, LumenComponent.EMPTY).lumen();
        if (input.isEmpty() || amount <= 0 || lumen.is(LumenAS.NONE.getKey())) return ItemStack.EMPTY;
        ItemStack output = input.copyWithCount(1);
        var component = output.getOrDefault(DataComponentsAS.STORED_LUMEN, StoredLumenComponent.EMPTY);
        if (!component.canStoreFromExistingLumen(lumen.value())) return ItemStack.EMPTY;
        int maximum = component.getStoredLumen(lumen.value()).map(StoredLumenComponent.StoredLumen::maxAmount).orElse(component.properties().capacity());
        int stored = component.getStoredLumen(lumen.value()).map(StoredLumenComponent.StoredLumen::amount).orElse(0);
        output.set(DataComponentsAS.STORED_LUMEN, component.updateLumenStack(lumen.value(), (int) Math.min((long) stored + amount, maximum), maximum));
        IdentifierComponent.createIdentifierIfNotExists(output);
        return output;
    }

    private static CrystalAttributesComponent attributes(ItemStack stack) {
        return stack.getOrDefault(DataComponentsAS.CRYSTAL_ATTRIBUTES, CrystalAttributesComponent.defaultEmpty());
    }
    private static Outcome output(ItemStack stack) { return new Outcome(List.of(stack.copy()), true, null); }
    public record Outcome(List<ItemStack> outputs, boolean consumeItems, Cluster cluster) {
        public static final Outcome NO_ITEM_CHANGE = new Outcome(List.of(), false, null);
    }

    /** A real internal crop, not a hidden native block entity or a preselected instant crystal. */
    public static final class Cluster {
        private final boolean gem;
        private final ItemStack crystal;
        private int stage;
        private GrowthStageType gemStage = GrowthStageType.STAGE_0;
        public Cluster(boolean gem, ItemStack crystal) { this.gem = gem; this.crystal = crystal.copy(); }
        public boolean mature() { return gem ? gemStage.getGrowthStage() == 2 : stage >= 4; }
        public int stage() { return gem ? gemStage.getGrowthStage() : stage; }
        public int maximum() { return gem ? 2 : 4; }
        public boolean gem() { return gem; }
        public static boolean seesSky(ServerLevel level, BlockPos pos) { return MiscUtil.canSeeSky(level, pos.above(), false, false, false); }
        public boolean tick(ServerLevel level, BlockPos pos, RandomSource random) {
            if (mature() || !seesSky(level, pos)) return false;
            if (gem) {
                int chance = (int) (12_000 * (1F - .3F * DayTimeHelper.getCurrentDaytimeDistribution(level)));
                if (random.nextInt(Math.max(1, chance)) == 0) { gemStage = gemStage.grow(level); return true; }
            } else return growCelestial(level, pos, random, 1F);
            return false;
        }
        public boolean receiveStarlight(ServerLevel level, BlockPos pos, RandomSource random, float amount) {
            return !gem && !mature() && Float.isFinite(amount) && amount > 0 && growCelestial(level, pos, random, 1F / amount);
        }
        private boolean growCelestial(ServerLevel level, BlockPos pos, RandomSource random, float multiplier) {
            float chance = 18_000;
            if (level.getBlockState(pos.below()).is(BlocksAS.STARMETAL_ORE)) {
                chance /= 2;
                if (random.nextInt(24_000) == 0) level.setBlockAndUpdate(pos.below(), Blocks.IRON_ORE.defaultBlockState());
            }
            chance *= 1F - .4F * DayTimeHelper.getCurrentDaytimeDistribution(level);
            chance *= multiplier;
            if (random.nextInt(Math.max(1, Mth.ceil(chance))) == 0) { stage++; return true; }
            return false;
        }
        public List<ItemStack> harvest() {
            if (!mature()) return List.of();
            if (gem) {
                ItemStack output = switch (gemStage) {
                    case STAGE_2_DAY -> ItemsAS.DYNAMISM_GEM_DAY.toStack();
                    case STAGE_2_NIGHT -> ItemsAS.DYNAMISM_GEM_NIGHT.toStack();
                    default -> ItemsAS.DYNAMISM_GEM_SKY.toStack();
                };
                DynamismGemModifierHelper.rollGem(output);
                return List.of(output);
            }
            ItemStack output = crystal.copy();
            CrystalToolItem.updateModifiers(output);
            return List.of(output, ItemsAS.STARDUST.toStack().copyWithCount(2));
        }
        public CompoundTag save(HolderLookup.Provider registries) {
            CompoundTag tag = new CompoundTag();
            tag.putBoolean("gem", gem); tag.putInt("stage", stage); tag.putString("gem_stage", gemStage.name());
            if (!crystal.isEmpty()) tag.put("crystal", crystal.save(registries));
            return tag;
        }
        public static Cluster load(CompoundTag tag, HolderLookup.Provider registries) {
            Cluster cluster = new Cluster(tag.getBoolean("gem"), ItemStack.parseOptional(registries, tag.getCompound("crystal")));
            cluster.stage = Math.clamp(tag.getInt("stage"), 0, 4);
            try { cluster.gemStage = GrowthStageType.valueOf(tag.getString("gem_stage")); } catch (IllegalArgumentException ignored) { }
            return cluster;
        }
    }
}
