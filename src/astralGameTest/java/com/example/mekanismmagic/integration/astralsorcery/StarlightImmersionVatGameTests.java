package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.MekanismMagic;
import hellfirepvp.astralsorcery.common.component.*;
import hellfirepvp.astralsorcery.common.event.CrystalPropertyEvent;
import hellfirepvp.astralsorcery.common.event.RecipeEvent;
import hellfirepvp.astralsorcery.common.lib.*;
import hellfirepvp.astralsorcery.common.item.crystal.RockCrystalItem;
import hellfirepvp.astralsorcery.common.recipe.liquid.ActiveLiquidStarlightRecipe;
import hellfirepvp.astralsorcery.common.recipe.liquid.LiquidStarlightRecipe;
import hellfirepvp.astralsorcery.common.recipe.liquid.LiquidStarlightRecipeInput;
import hellfirepvp.astralsorcery.common.recipe.liquid.output.*;
import hellfirepvp.astralsorcery.common.starlight.StarlightNetworkLevelHelper;
import hellfirepvp.astralsorcery.common.starlight.transmission.StarlightTransmissionPacket;
import hellfirepvp.astralsorcery.common.tile.TileCelestialCrystalCluster;
import hellfirepvp.astralsorcery.common.tile.network.ForwardingStarlightReceiverNode;
import hellfirepvp.astralsorcery.common.util.RecipeFinder;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import mekanism.api.SerializationConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.Weight;
import net.minecraft.util.random.WeightedEntry;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/** Native comparisons below use actual world ItemEntities/tiles, never fabricated recipe input hosts. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class StarlightImmersionVatGameTests {
    private static final BlockPos MACHINE = new BlockPos(2, 2, 2), RESTORED = new BlockPos(4, 2, 2), NATIVE = new BlockPos(6, 2, 4);
    private StarlightImmersionVatGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void allFifteenLiveDefinitionsAreClassifiedWithoutFlatteningDynamicOutputs(GameTestHelper helper) {
        var recipes = AstralImmersionRecipeBridge.scan(helper.getLevel().getRecipeManager());
        helper.assertTrue(recipes.size() == 15, "Pinned .51 immersion must load all 15 definitions, not only the first 11");
        helper.assertTrue(recipes.stream().filter(holder -> holder.value().getOutputModifiers().getFirst() instanceof LiquidStarlightOutputEngraveLumen).count() == 8,
                "Lumen engraving variants disappeared");
        for (var type : List.of(LiquidStarlightOutputDropItem.class, LiquidStarlightOutputGrowSize.class, LiquidStarlightOutputMergeCrystal.class,
                LiquidStarlightOutputBindLumen.class, LiquidStarlightOutputFillLumen.class, LiquidStarlightOutputFormCrystalCluster.class, LiquidStarlightOutputFormGemCrystalCluster.class)) {
            helper.assertTrue(recipes.stream().anyMatch(holder -> holder.value().getOutputModifiers().getFirst().getClass() == type), "Missing native output type " + type.getSimpleName());
        }
        var unknown = new LiquidStarlightRecipe(SizedIngredient.of(Items.EMERALD, 1), List.of(), 1, 0, ColorWrapper.WHITE,
                List.of(LiquidStarlightOutputDropItem.create(new ItemStack(Items.DIAMOND))), false, true) { };
        helper.assertTrue(!AstralImmersionRecipeBridge.supported(unknown), "Unknown recipe subclasses were admitted");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void realEntitySourceAllocationCannotReuseOneStackAcrossTwoGroupsOrIgnoreLeftovers(GameTestHelper helper) {
        var recipe = fixture("source_groups", Items.EMERALD, List.of(new SizedIngredient(Ingredient.of(Items.IRON_NUGGET, Items.GOLD_NUGGET), 1),
                SizedIngredient.of(Items.IRON_NUGGET, 1)), LiquidStarlightOutputDropItem.create(new ItemStack(Items.DIAMOND)), 1, 0, false, true);
        try (var entities = new Entities(helper, List.of(new ItemStack(Items.EMERALD), new ItemStack(Items.IRON_NUGGET, 2)))) {
            helper.assertTrue(!recipe.value().matches(LiquidStarlightRecipeInput.of(entities.primary()), helper.getLevel())
                            && AstralImmersionRecipeBridge.allocate(recipe, entities.stacks()).isEmpty(),
                    "One source identity was reused for two native ingredient groups");
        }
        try (var entities = new Entities(helper, List.of(new ItemStack(Items.EMERALD), new ItemStack(Items.GOLD_NUGGET), new ItemStack(Items.IRON_NUGGET)))) {
            helper.assertTrue(recipe.value().matches(LiquidStarlightRecipeInput.of(entities.primary()), helper.getLevel())
                            && AstralImmersionRecipeBridge.allocate(recipe, entities.stacks()).orElseThrow().uses().size() == 3,
                    "Independent valid native sources were rejected");
            var extra = entities.spawn(new ItemStack(Items.STICK));
            helper.assertTrue(!recipe.value().matches(LiquidStarlightRecipeInput.of(entities.primary()), helper.getLevel())
                            && AstralImmersionRecipeBridge.allocate(recipe, entities.stacks()).isEmpty(),
                    "An unconsumed extra source was silently ignored");
            extra.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void nativeStartCancellationAndOldCounterDurationMatchWithoutFakeEntities(GameTestHelper helper) {
        var recipe = drop("native_counter", 6, 0, new ItemStack(Items.DIAMOND));
        AtomicInteger starts = new AtomicInteger(), ends = new AtomicInteger();
        Consumer<RecipeEvent.LiquidStarlight.Start> cancel = event -> { if (event.getRecipe().id().equals(recipe.id())) { starts.incrementAndGet(); event.setCanceled(true); } };
        Consumer<RecipeEvent.LiquidStarlight.End> completed = event -> { if (event.getRecipe().id().equals(recipe.id())) ends.incrementAndGet(); };
        try (var entities = new Entities(helper, List.of(new ItemStack(Items.EMERALD)))) {
            withRecipes(helper, List.of(recipe), () -> {
                NeoForge.EVENT_BUS.addListener(cancel);
                try { ActiveLiquidStarlightRecipe.tryProgressCraft(entities.primary()); }
                finally { NeoForge.EVENT_BUS.unregister(cancel); }
                helper.assertTrue(starts.get() == 1 && entities.primary().getItem().getCount() == 1 && entities.primary().getPersistentData().getInt("liquidStarlight_craftTick") == 0,
                        "Cancelled native Start consumed/advanced material");
                NeoForge.EVENT_BUS.addListener(completed);
                try {
                    for (int i = 0; i < 6; i++) ActiveLiquidStarlightRecipe.tryProgressCraft(entities.primary());
                    helper.assertTrue(ends.get() == 0 && !entities.primary().getItem().isEmpty(), "Native duration 6 completed at call 6 instead of 7");
                    ActiveLiquidStarlightRecipe.tryProgressCraft(entities.primary());
                    helper.assertTrue(ends.get() == 1 && entities.primary().getItem().isEmpty(), "Native threshold did not finish on the seventh call");
                } finally { NeoForge.EVENT_BUS.unregister(completed); }
                long seed = (entities.primary().blockPosition().asLong() + entities.primary().getId() + entities.primary().getId()) << 16;
                helper.assertTrue(AstralImmersionRecipeBridge.nativeThreshold(recipe.value(), seed) == 6, "Internal native threshold reference changed");
            });
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void nativeGrowChangeEventAndComponentsEqualDetachedExecution(GameTestHelper helper) {
        ItemStack crystal = crystal(nativeRockAttributes().setAttributeTier(CrystalPropertiesAS.PURITY, 1));
        crystal.set(DataComponents.CUSTOM_NAME, Component.literal("Preserved native crystal"));
        var recipe = fixture("grow_event", crystal.getItem(), List.of(), LiquidStarlightOutputGrowSize.getInstance(), 0, 0, false, false);
        var modified = nativeRockAttributes().setAttributeTier(CrystalPropertiesAS.PURITY, 2);
        AtomicInteger events = new AtomicInteger();
        Consumer<CrystalPropertyEvent.Change> observer = event -> {
            if (event.getType() == CrystalPropertyEvent.Change.Type.GROW_SIZE) { events.incrementAndGet(); event.setResultComponent(modified); }
        };
        var entities = new Entities(helper, List.of(crystal));
        NeoForge.EVENT_BUS.addListener(observer);
        AstralImmersionExecution.Outcome actual;
        try {
            var match = AstralImmersionRecipeBridge.allocate(recipe, List.of(crystal)).orElseThrow();
            actual = AstralImmersionExecution.resolve(match, List.of(crystal), RandomSource.create(1));
            helper.assertTrue(recipe.value().matches(LiquidStarlightRecipeInput.of(entities.primary()), helper.getLevel()), "Real registered crystal did not match the native growth fixture");
            recipe.value().createOutput(LiquidStarlightRecipeInput.of(entities.primary()), helper.getLevel().registryAccess());
            helper.assertTrue(events.get() == 2, "Native and detached growth did not both post the real Change event");
        } catch (RuntimeException | Error failure) { entities.close(); throw failure; }
        finally { NeoForge.EVENT_BUS.unregister(observer); }
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(!entities.outputs().isEmpty(), "Waiting for the native custom crystal entity to join the real world"))
                .thenExecute(() -> {
                    try {
                        var nativeOutput = entities.outputs().getFirst();
                        helper.assertTrue(ItemStack.matches(actual.outputs().getFirst(), nativeOutput)
                                && actual.outputs().getFirst().getOrDefault(DataComponentsAS.CRYSTAL_ATTRIBUTES, CrystalAttributesComponent.defaultEmpty()).equals(modified),
                        "Detached growth omitted real event modifications, item type, or native components");
                    } finally { entities.close(); }
                }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void fullCapacityNativeNoOutputStillConsumesSourceAndMachineSettlesOnlyOncePerWorldTick(GameTestHelper helper) {
        var full = nativeRockAttributes().setAttributeTier(CrystalPropertiesAS.SIZE, CrystalPropertiesAS.SIZE.get().getMaxTier())
                .setAttributeTier(CrystalPropertiesAS.PURITY, 1);
        helper.assertTrue(full.getTotalTierCount() == full.getProperties().maxTierCount(), "Pinned native rock crystal fixture is not exactly full");
        ItemStack crystal = crystal(full);
        var recipe = fixture("full_capacity", crystal.getItem(), List.of(), LiquidStarlightOutputGrowSize.getInstance(), 0, 0, true, false);
        try (var entities = new Entities(helper, List.of(crystal))) {
            helper.getLevel().setBlockAndUpdate(entities.primary().blockPosition(), FluidsAS.LIQUID_STARLIGHT.getSource().get().defaultFluidState().createLegacyBlock());
            helper.assertTrue(entities.primary().isAlive() && recipe.value().matches(LiquidStarlightRecipeInput.of(entities.primary()), helper.getLevel()),
                    "Full-capacity fixture did not use a live registered native crystal and a matching source");
            withRecipes(helper, List.of(recipe), () -> ActiveLiquidStarlightRecipe.tryProgressCraft(entities.primary()));
            helper.assertTrue(helper.getLevel().getBlockState(entities.primary().blockPosition()).isAir()
                            && ItemStack.matches(entities.primary().getItem(), crystal) && entities.outputs().isEmpty(),
                    "Native full-capacity no-op did not keep the crystal while spending its real source");
        }
        withRecipes(helper, List.of(recipe), () -> {
            var machine = place(helper, MACHINE); machine.getMaterialSlot(0).setStack(crystal); tick(machine);
            long energy = machine.getNativeEnergyContainer().getEnergy();
            machine.setControlType(RedstoneControl.DISABLED);
            for (int i = 0; i < 10; i++) machine.onUpdateServer();
            machine.setControlType(RedstoneControl.HIGH);
            helper.assertTrue(machine.getInputTank().getFluidAmount() == 1000 && ItemStack.matches(machine.getMaterialSlot(0).getStack(), crystal)
                            && machine.getPendingOutputs().isEmpty() && machine.getNativeEnergyContainer().getEnergy() == energy,
                    "An empty-result paid operation was retried or refunded merely because it had no item output");
        });
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void mergePreservesRealTargetTypeAndNativeMergeEventInsteadOfReturningAFixedCrystal(GameTestHelper helper) {
        ItemStack primary = crystal(nativeRockAttributes().setAttributeTier(CrystalPropertiesAS.PURITY, 2));
        ItemStack other = ItemsAS.CELESTIAL_CRYSTAL.toStack(); other.set(DataComponentsAS.CRYSTAL_ATTRIBUTES,
                nativeAttributes(other).setAttributeTier(CrystalPropertiesAS.SIZE, 1));
        var recipe = fixture("merge_event", primary.getItem(), List.of(SizedIngredient.of(other.getItem(), 1)), LiquidStarlightOutputMergeCrystal.getInstance(), 0, 0, false, false);
        var input = List.of(primary, other); AtomicInteger events = new AtomicInteger();
        var replacement = nativeRockAttributes().setAttributeTier(CrystalPropertiesAS.CUT, 2);
        Consumer<CrystalPropertyEvent.Merge> observer = event -> { if (event.getType() == CrystalPropertyEvent.Merge.Type.MERGE_CRYSTALS) { events.incrementAndGet(); event.setResultComponent(replacement); } };
        var entities = new Entities(helper, input);
        NeoForge.EVENT_BUS.addListener(observer);
        AstralImmersionExecution.Outcome actual;
        try {
            actual = AstralImmersionExecution.resolve(AstralImmersionRecipeBridge.allocate(recipe, input).orElseThrow(), input, RandomSource.create(5));
            helper.assertTrue(recipe.value().matches(LiquidStarlightRecipeInput.of(entities.primary()), helper.getLevel()), "Two real registered crystals did not match native merge");
            recipe.value().createOutput(LiquidStarlightRecipeInput.of(entities.primary()), helper.getLevel().registryAccess());
            helper.assertTrue(events.get() == 2, "The native Merge event was not reached for the actual second crystal");
        } catch (RuntimeException | Error failure) { entities.close(); throw failure; }
        finally { NeoForge.EVENT_BUS.unregister(observer); }
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(!entities.outputs().isEmpty(), "Waiting for native merged crystal entity registration"))
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(ItemStack.matches(actual.outputs().getFirst(), entities.outputs().getFirst())
                                && actual.outputs().getFirst().is(ItemsAS.ROCK_CRYSTAL) && actual.outputs().getFirst().get(DataComponentsAS.CRYSTAL_ATTRIBUTES).equals(replacement),
                        "Merge flattened target identity or omitted the native mutable Merge event");
                    } finally { entities.close(); }
                }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void equipmentBindingReusesServerMappingsAndNativeStoredLumenWithoutSharingAnAnonymousBalance(GameTestHelper helper) {
        var loader = hellfirepvp.astralsorcery.common.lumen.binding.data.LumenBindingTypeLoader.getInstance();
        var key = loader.getLumenApplicationMapping(net.neoforged.fml.LogicalSide.SERVER).keySet().stream()
                .filter(value -> !value.equals(LumenAS.NONE.getKey()) && !value.equals(LumenAS.PRISMATIC.getKey()))
                .sorted(java.util.Comparator.comparing(value -> value.location().toString())).findFirst().orElseThrow();
        var lumenType = RegistriesAS.REGISTRY_LUMEN.getHolder(key).orElseThrow();
        ItemStack lumen = ItemsAS.LUMEN_CRYSTAL.toStack(); lumen.set(DataComponentsAS.LUMEN, new LumenComponent(lumenType));
        ItemStack blade = new ItemStack(Items.IRON_SWORD); blade.set(DataComponents.CUSTOM_NAME, Component.literal("Native binding target"));
        var recipe = fixture("binding_equipment", lumen.getItem(), List.of(SizedIngredient.of(blade.getItem(), 1)), LiquidStarlightOutputBindLumen.getInstance(), 0, 0, false, false);
        var input = List.of(lumen, blade);
        var actual = AstralImmersionExecution.resolve(AstralImmersionRecipeBridge.allocate(recipe, input).orElseThrow(), input, RandomSource.create(6));
        try (var entities = new Entities(helper, input)) {
            recipe.value().createOutput(LiquidStarlightRecipeInput.of(entities.primary()), helper.getLevel().registryAccess());
            ItemStack nativeOutput = entities.outputs().getFirst(); var output = actual.outputs().getFirst();
            helper.assertTrue(actual.consumeItems() && output.is(blade.getItem()) && output.getHoverName().equals(blade.getHoverName())
                            && output.get(DataComponentsAS.STORED_LUMEN).equals(nativeOutput.get(DataComponentsAS.STORED_LUMEN))
                            && output.has(DataComponentsAS.IDENTIFIER) && nativeOutput.has(DataComponentsAS.IDENTIFIER),
                    "Binding skipped real server mapping, per-lumen capacity, existing target components or identifier creation");
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void gemClusterFormationIsNotInstantLootAndEveryMatureDayTypeReceivesNativeDynamicRolls(GameTestHelper helper) {
        ItemStack trigger = ItemsAS.ILLUMINATION_POWDER.toStack(); ItemStack crystal = crystal(CrystalAttributesComponent.empty(1, 10));
        var recipe = fixture("gem_cluster", trigger.getItem(), List.of(SizedIngredient.of(crystal.getItem(), 1)), LiquidStarlightOutputFormGemCrystalCluster.getInstance(), 0, 0, false, false);
        var input = List.of(trigger, crystal);
        var actual = AstralImmersionExecution.resolve(AstralImmersionRecipeBridge.allocate(recipe, input).orElseThrow(), input, RandomSource.create(7));
        try (var entities = new Entities(helper, input)) {
            helper.getLevel().setBlockAndUpdate(entities.primary().blockPosition().below(), Blocks.STONE.defaultBlockState());
            recipe.value().createOutput(LiquidStarlightRecipeInput.of(entities.primary()), helper.getLevel().registryAccess());
            helper.assertTrue(helper.getLevel().getBlockState(entities.primary().blockPosition()).is(BlocksAS.GEM_CRYSTAL_CLUSTER)
                            && actual.outputs().isEmpty() && actual.cluster() != null && actual.cluster().stage() == 0 && !actual.cluster().mature(),
                    "Gem formation was replaced by an immediate fixed-output gem");
        }
        for (var stage : List.of(hellfirepvp.astralsorcery.common.block.tile.GemCrystalClusterBlock.GrowthStageType.STAGE_2_DAY,
                hellfirepvp.astralsorcery.common.block.tile.GemCrystalClusterBlock.GrowthStageType.STAGE_2_NIGHT,
                hellfirepvp.astralsorcery.common.block.tile.GemCrystalClusterBlock.GrowthStageType.STAGE_2_SKY)) {
            var saved = actual.cluster().save(helper.getLevel().registryAccess()); saved.putString("gem_stage", stage.name());
            var restored = AstralImmersionExecution.Cluster.load(saved, helper.getLevel().registryAccess());
            var output = restored.harvest().getFirst();
            var expected = switch (stage) { case STAGE_2_DAY -> ItemsAS.DYNAMISM_GEM_DAY; case STAGE_2_NIGHT -> ItemsAS.DYNAMISM_GEM_NIGHT; default -> ItemsAS.DYNAMISM_GEM_SKY; };
            helper.assertTrue(restored.mature() && output.is(expected) && output.has(DataComponentsAS.DYNAMIC_MODIFIERS),
                    "Mature gem type or native random modifier component was lost in internal crop persistence");
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void fullPropertyEngravingConsumesAuxiliariesAndDoesNotRerollAroundTheFailedChoice(GameTestHelper helper) {
        var component = nativeRockAttributes().setAttributeTier(CrystalPropertiesAS.SIZE, CrystalPropertiesAS.SIZE.get().getMaxTier());
        helper.assertTrue(component.getTotalTierCount() < component.getProperties().maxTierCount(), "Native full-SIZE fixture unexpectedly filled total capacity");
        ItemStack crystal = crystal(component);
        var engraving = LiquidStarlightOutputEngraveLumen.of(new WeightedEntry.Wrapper<>(CrystalPropertiesAS.SIZE.get(), Weight.of(1)));
        var recipe = fixture("full_property", crystal.getItem(), List.of(SizedIngredient.of(Items.IRON_NUGGET, 1)), engraving, 0, 0, false, false);
        var input = List.of(crystal, new ItemStack(Items.IRON_NUGGET));
        var actual = AstralImmersionExecution.resolve(AstralImmersionRecipeBridge.allocate(recipe, input).orElseThrow(), input, RandomSource.create(2));
        var entities = new Entities(helper, input);
        try {
            helper.assertTrue(recipe.value().matches(LiquidStarlightRecipeInput.of(entities.primary()), helper.getLevel()), "Real registered crystal/auxiliary did not match native engraving");
            recipe.value().createOutput(LiquidStarlightRecipeInput.of(entities.primary()), helper.getLevel().registryAccess());
        } catch (RuntimeException | Error failure) { entities.close(); throw failure; }
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(!entities.outputs().isEmpty(), "Waiting for the native failed-choice crystal entity registration"))
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(actual.consumeItems() && ItemStack.matches(actual.outputs().getFirst(), crystal)
                            && ItemStack.matches(entities.outputs().getFirst(), crystal)
                            && entities.inputs.stream().allMatch(entity -> entity.getItem().isEmpty()),
                    "A maxed property was excluded/retried or the original auxiliary cost was waived");
                    } finally { entities.close(); }
                }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void prismaticPotionBindingKeepsVerifiedNativeNoOpInsteadOfInventingAnOutput(GameTestHelper helper) {
        ItemStack lumen = ItemsAS.LUMEN_CRYSTAL.toStack(); lumen.set(DataComponentsAS.LUMEN, new LumenComponent(LumenAS.PRISMATIC));
        ItemStack potion = ItemsAS.STARDEW.toStack(); potion.set(DataComponents.POTION_CONTENTS, new PotionContents(Potions.WATER));
        var recipe = fixture("prismatic_no_op", lumen.getItem(), List.of(SizedIngredient.of(Items.STICK, 1), SizedIngredient.of(potion.getItem(), 1)),
                LiquidStarlightOutputBindLumen.getInstance(), 0, 0, false, false);
        var input = List.of(lumen, new ItemStack(Items.STICK), potion);
        var actual = AstralImmersionExecution.resolve(AstralImmersionRecipeBridge.allocate(recipe, input).orElseThrow(), input, RandomSource.create(3));
        try (var entities = new Entities(helper, input)) {
            recipe.value().createOutput(LiquidStarlightRecipeInput.of(entities.primary()), helper.getLevel().registryAccess());
            helper.assertTrue(actual.outputs().isEmpty() && !actual.consumeItems() && entities.outputs().isEmpty()
                            && ItemStack.matches(entities.inputs.get(2).getItem(), potion) && ItemStack.matches(entities.primary().getItem(), lumen),
                    "Current .51 prismatic-potion no-op was silently repaired or consumed material");
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void lumenFillUsesRealCapacityAndRetainsExistingIdentifier(GameTestHelper helper) {
        ItemStack lumen = ItemsAS.LUMEN_CRYSTAL.toStack(); lumen.set(DataComponentsAS.LUMEN, new LumenComponent(LumenAS.PRISMATIC));
        ItemStack storage = new ItemStack(Items.IRON_SWORD);
        var component = StoredLumenComponent.EMPTY.updateProperties(properties -> properties.withCapacity(3000).allowFill())
                .updateLumenStack(LumenAS.PRISMATIC.get(), 2000, 3000);
        storage.set(DataComponentsAS.STORED_LUMEN, component); IdentifierComponent.createIdentifierIfNotExists(storage);
        var recipe = fixture("fill_storage", lumen.getItem(), List.of(SizedIngredient.of(storage.getItem(), 1)), LiquidStarlightOutputFillLumen.getInstance(), 0, 0, false, false);
        var input = List.of(lumen, storage);
        var actual = AstralImmersionExecution.resolve(AstralImmersionRecipeBridge.allocate(recipe, input).orElseThrow(), input, RandomSource.create(4));
        try (var entities = new Entities(helper, input)) {
            recipe.value().createOutput(LiquidStarlightRecipeInput.of(entities.primary()), helper.getLevel().registryAccess());
            var result = actual.outputs().getFirst();
            helper.assertTrue(ItemStack.matches(result, entities.outputs().getFirst())
                            && result.get(DataComponentsAS.IDENTIFIER).equals(storage.get(DataComponentsAS.IDENTIFIER))
                            && result.get(DataComponentsAS.STORED_LUMEN).getStoredLumen(LumenAS.PRISMATIC.get()).orElseThrow().amount() == 3000,
                    "Fill exceeded native capacity, lost components, or regenerated an existing identifier");
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void nativeClusterFormationUsesTriggerAttributesAndRealForwardingNodeHarvestsOnlyAtMaturity(GameTestHelper helper) {
        ItemStack trigger = ItemsAS.STARDUST.toStack(); trigger.set(DataComponentsAS.CRYSTAL_ATTRIBUTES,
                CrystalAttributesComponent.empty(1, 2).setAttributeTier(CrystalPropertiesAS.PURITY, 1));
        ItemStack auxiliary = crystal(CrystalAttributesComponent.empty(1, 20).setAttributeTier(CrystalPropertiesAS.SIZE, 3));
        var recipe = fixture("celestial_cluster", trigger.getItem(), List.of(SizedIngredient.of(auxiliary.getItem(), 1)),
                LiquidStarlightOutputFormCrystalCluster.getInstance(), 0, 0, false, false);
        try (var entities = new Entities(helper, List.of(trigger, auxiliary))) {
            helper.getLevel().setBlockAndUpdate(entities.primary().blockPosition().below(), Blocks.STONE.defaultBlockState());
            recipe.value().createOutput(LiquidStarlightRecipeInput.of(entities.primary()), helper.getLevel().registryAccess());
            var nativeTile = (TileCelestialCrystalCluster) helper.getLevel().getBlockEntity(entities.primary().blockPosition());
            helper.assertTrue(nativeTile != null && nativeTile.getTileData().getCrystalAttributes().getAttributeTier(CrystalPropertiesAS.PURITY) == 1,
                    "Native formation fixture failed to establish the actual trigger-component rule");
        }
        withRecipes(helper, List.of(recipe), () -> {
            var machine = place(helper, MACHINE); machine.getMaterialSlot(0).setStack(trigger); machine.getMaterialSlot(1).setStack(auxiliary); tick(machine);
            helper.assertTrue(machine.getGrowth() == 0 && machine.getGrowthMaximum() == 4 && machine.getPendingOutputs().isEmpty()
                            && machine.getMaterialSlot(0).isEmpty() && machine.getMaterialSlot(1).isEmpty(),
                    "Formation emitted an instant crystal instead of retaining an unpaid-growth crop");
            var node = StarlightNetworkLevelHelper.get(helper.getLevel()).getNode(machine.getBlockPos()).orElseThrow();
            helper.assertTrue(node instanceof ForwardingStarlightReceiverNode, "Actual native forwarding node was not registered");
            machine.setControlType(RedstoneControl.DISABLED);
            for (int i = 0; i < 4; i++) ((ForwardingStarlightReceiverNode) node).receiveStarlight(helper.getLevel(), new StarlightTransmissionPacket(null, 1_000_000F));
            machine.setControlType(RedstoneControl.HIGH);
            helper.assertTrue(machine.getGrowthMaximum() == 0 && machine.getPendingOutputs().stream().anyMatch(stack -> stack.is(ItemsAS.CELESTIAL_CRYSTAL))
                            && machine.getPendingOutputs().stream().filter(stack -> stack.is(ItemsAS.STARDUST)).mapToInt(ItemStack::getCount).sum() == 2,
                    "Real receiver did not perform four native growth stages and mature loot exactly once");
            helper.getLevel().setBlockAndUpdate(machine.getBlockPos(), Blocks.AIR.defaultBlockState());
            helper.assertTrue(StarlightNetworkLevelHelper.get(helper.getLevel()).getNode(machine.getBlockPos()).isEmpty(), "Breaking the Vat left an orphan native receiver");
        });
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void actualLootDropPlacementPreservesPaidComponentOutputAndNeverConsumesAnotherBatch(GameTestHelper helper) {
        ItemStack result = new ItemStack(Items.DIAMOND, 3); result.set(DataComponents.CUSTOM_NAME, Component.literal("Paid immersion batch"));
        var recipe = drop("portable_paid", 0, 0, result);
        withRecipes(helper, List.of(recipe), () -> {
            var machine = place(helper, MACHINE); machine.getMaterialSlot(0).setStack(new ItemStack(Items.EMERALD, 4)); tick(machine);
            long energy = machine.getNativeEnergyContainer().getEnergy();
            for (int slot = 0; slot < 4; slot++) machine.getProductSlot(slot).setStack(new ItemStack(Items.STONE, 64));
            var restored = dropAndPlace(helper, machine);
            restored.onUpdateServer();
            helper.assertTrue(ItemStack.matches(restored.getPendingOutputs().getFirst(), result), "Blocked paid output disappeared during real placement");
            for (int slot = 0; slot < 4; slot++) restored.getProductSlot(slot).setStack(ItemStack.EMPTY);
            for (int repeat = 0; repeat < 10; repeat++) restored.onUpdateServer();
            helper.assertTrue(ItemStack.matches(restored.getProductSlot(0).getStack(), result) && restored.getPendingOutputs().isEmpty()
                            && restored.getMaterialSlot(0).getCount() == 3 && restored.getInputTank().getFluidAmount() == 2000
                            && restored.getNativeEnergyContainer().getEnergy() == energy,
                    "Portable paid output rerolled, lost components, duplicated, or billed/consumed the next batch");
        });
        helper.succeed();
    }

    private static RecipeHolder<LiquidStarlightRecipe> drop(String id, int duration, int additional, ItemStack result) {
        return fixture(id, Items.EMERALD, List.of(), LiquidStarlightOutputDropItem.create(result), duration, additional, false, true);
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void corruptNonStarlightNbtCannotStartResumeOrCommitEvenANonconsumptiveRecipe(GameTestHelper helper) {
        var recipe = drop("wrong_medium", 10, 0, new ItemStack(Items.DIAMOND));
        withRecipes(helper, List.of(recipe), () -> {
            var machine = place(helper, MACHINE); machine.getMaterialSlot(0).setStack(new ItemStack(Items.EMERALD));
            long energy = machine.getNativeEnergyContainer().getEnergy();
            var corrupt = wrongMediumSave(helper, machine); machine.loadWithComponents(corrupt, helper.getLevel().registryAccess()); tick(machine);
            helper.assertTrue(machine.getProgress() == 0 && machine.getMaterialSlot(0).getCount() == 1 && machine.getPendingOutputs().isEmpty()
                            && machine.getNativeEnergyContainer().getEnergy() == energy && machine.getFluidTank().getFluid().is(Fluids.WATER),
                    "Corrupt saved water started a nonconsumptive immersion recipe or was silently deleted");
            machine.getFluidTank().setStack(FluidsAS.LIQUID_STARLIGHT.stack(2000));
            var resetTick = machine.saveWithoutMetadata(helper.getLevel().registryAccess()); resetTick.getCompound(StarlightImmersionVatBlockEntity.STATE_TAG).putLong("last_work_tick", Long.MIN_VALUE);
            machine.loadWithComponents(resetTick, helper.getLevel().registryAccess()); tick(machine);
            helper.assertTrue(machine.getProgress() == 1, "Control fixture did not start with real starlight");
            var interrupted = wrongMediumSave(helper, machine); interrupted.putInt("magic_progress", 5);
            interrupted.getCompound(StarlightImmersionVatBlockEntity.STATE_TAG).putLong("last_work_tick", Long.MIN_VALUE);
            long paidEnergy = machine.getNativeEnergyContainer().getEnergy();
            machine.loadWithComponents(interrupted, helper.getLevel().registryAccess()); tick(machine);
            helper.assertTrue(machine.getProgress() == 5 && machine.getPendingOutputs().isEmpty() && machine.getMaterialSlot(0).getCount() == 1
                            && machine.getNativeEnergyContainer().getEnergy() == paidEnergy && machine.getFluidTank().getFluid().is(Fluids.WATER),
                    "A valid prepared plan resumed or billed after its persisted medium was corrupted");
        });
        ItemStack crystal = crystal(CrystalAttributesComponent.empty(10, 20));
        var grow = fixture("medium_callback", crystal.getItem(), List.of(), LiquidStarlightOutputGrowSize.getInstance(), 0, 0, true, false);
        withRecipes(helper, List.of(grow), () -> {
            var machine = place(helper, MACHINE); machine.getMaterialSlot(0).setStack(crystal); long energy = machine.getNativeEnergyContainer().getEnergy();
            Consumer<CrystalPropertyEvent.Change> corrupt = event -> {
                if (event.getType() == CrystalPropertyEvent.Change.Type.GROW_SIZE) machine.getFluidTank().setStackUnchecked(new FluidStack(Fluids.WATER, 2000));
            };
            NeoForge.EVENT_BUS.addListener(corrupt); try { tick(machine); } finally { NeoForge.EVENT_BUS.unregister(corrupt); }
            helper.assertTrue(machine.getProgress() == 0 && ItemStack.matches(machine.getMaterialSlot(0).getStack(), crystal)
                            && machine.getPendingOutputs().isEmpty() && machine.getNativeEnergyContainer().getEnergy() == energy
                            && machine.getFluidTank().getFluid().is(Fluids.WATER),
                    "A post-component-event medium replacement committed output/items or retained its tick fee");
        });
        helper.succeed();
    }

    private static CompoundTag wrongMediumSave(GameTestHelper helper, StarlightImmersionVatBlockEntity machine) {
        var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
        var tanks = saved.getList(SerializationConstants.FLUID_TANKS, Tag.TAG_COMPOUND);
        helper.assertTrue(tanks.size() == 1, "Real Mek fluid NBT fixture did not contain exactly one native tank");
        tanks.getCompound(0).put(SerializationConstants.STORED, new FluidStack(Fluids.WATER, 2000).save(helper.getLevel().registryAccess()));
        return saved;
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void machineNativeStartCancellationAndReentryPrecedeRandomSelectionAndEveryDebit(GameTestHelper helper) {
        var recipe = drop("cancel_machine", 0, 10, new ItemStack(Items.DIAMOND));
        withRecipes(helper, List.of(recipe), () -> {
            var machine = place(helper, MACHINE); machine.getMaterialSlot(0).setStack(new ItemStack(Items.EMERALD));
            long energy = machine.getNativeEnergyContainer().getEnergy(); AtomicInteger starts = new AtomicInteger();
            Consumer<RecipeEvent.LiquidStarlight.Start> observer = event -> {
                if (event.getRecipe().id().equals(recipe.id())) { starts.incrementAndGet(); machine.onUpdateServer(); event.setCanceled(true); }
            };
            NeoForge.EVENT_BUS.addListener(observer);
            try { tick(machine); } finally { NeoForge.EVENT_BUS.unregister(observer); }
            var state = machine.saveWithoutMetadata(helper.getLevel().registryAccess()).getCompound(StarlightImmersionVatBlockEntity.STATE_TAG);
            helper.assertTrue(starts.get() == 1 && machine.getProgress() == 0 && machine.getMaterialSlot(0).getCount() == 1
                            && machine.getInputTank().getFluidAmount() == 2000 && machine.getNativeEnergyContainer().getEnergy() == energy
                            && !state.getBoolean("random_initialized") && machine.getPendingOutputs().isEmpty(),
                    "Cancelled or reentrant native Start advanced random state, billed, or consumed physical resources");
        });
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 20)
    public static void canonicalSameIdReloadPreservesEquivalentSavedProgressAndResetsChangedComponents(GameTestHelper helper) {
        ItemStack first = componentResult(false, 7), reordered = componentResult(true, 7), changed = componentResult(true, 8);
        var one = drop("canonical_reload", 20, 0, first); var two = drop("canonical_reload", 20, 0, reordered); var three = drop("canonical_reload", 20, 0, changed);
        var machine = place(helper, MACHINE);
        withRecipes(helper, List.of(one), () -> {
            machine.getMaterialSlot(0).setStack(new ItemStack(Items.EMERALD)); tick(machine);
            var save = machine.saveWithoutMetadata(helper.getLevel().registryAccess()); save.putInt("magic_progress", 5);
            machine.loadWithComponents(save, helper.getLevel().registryAccess());
        });
        helper.runAfterDelay(1, () -> withRecipes(helper, List.of(two), () -> {
            helper.assertTrue(AstralImmersionRecipeBridge.signature(one, helper.getLevel().registryAccess()).equals(AstralImmersionRecipeBridge.signature(two, helper.getLevel().registryAccess())),
                    "Canonical component key order changed the persisted native definition signature");
            tick(machine); helper.assertTrue(machine.getProgress() == 6, "Equivalent saved definition discarded work");
        }));
        helper.runAfterDelay(2, () -> withRecipes(helper, List.of(three), () -> {
            tick(machine); helper.assertTrue(machine.getProgress() == 1 && machine.getMaterialSlot(0).getCount() == 1,
                    "Same-id changed components inherited old paid progress"); helper.succeed();
        }));
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void aRealFailedGrowthRollSpendsMaterialAndFluidOnceAndSurvivesRepeatedBlockedRestore(GameTestHelper helper) {
        ItemStack crystal = crystal(CrystalAttributesComponent.empty(0, 20).setAttributeTier(CrystalPropertiesAS.SIZE, 1));
        var recipe = fixture("failed_growth", crystal.getItem(), List.of(), LiquidStarlightOutputGrowSize.getInstance(), 0, 0, true, false);
        withRecipes(helper, List.of(recipe), () -> {
            var machine = place(helper, MACHINE); machine.getMaterialSlot(0).setStack(crystal);
            long initialState = 0;
            while (RandomSource.create(mixed(initialState + 2 * 0x9E3779B97F4A7C15L)).nextFloat() < .4F) initialState++;
            var seeded = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
            var state = seeded.getCompound(StarlightImmersionVatBlockEntity.STATE_TAG); state.putBoolean("random_initialized", true); state.putLong("random_state", initialState);
            machine.loadWithComponents(seeded, helper.getLevel().registryAccess()); tick(machine);
            helper.assertTrue(machine.getMaterialSlot(0).isEmpty() && machine.getInputTank().getFluidAmount() == 1000
                            && ItemStack.matches(machine.getPendingOutputs().getFirst(), crystal), "Failed .4 growth roll did not preserve the crystal while charging native items/source");
            long energy = machine.getNativeEnergyContainer().getEnergy();
            for (int slot = 0; slot < 4; slot++) machine.getProductSlot(slot).setStack(new ItemStack(Items.STONE, 64));
            var paid = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
            long random = paid.getCompound(StarlightImmersionVatBlockEntity.STATE_TAG).getLong("random_state");
            for (int i = 0; i < 2; i++) { machine.loadWithComponents(paid.copy(), helper.getLevel().registryAccess()); machine.onUpdateServer(); }
            helper.assertTrue(machine.getInputTank().getFluidAmount() == 1000 && machine.getNativeEnergyContainer().getEnergy() == energy
                            && ItemStack.matches(machine.getPendingOutputs().getFirst(), crystal)
                            && machine.saveWithoutMetadata(helper.getLevel().registryAccess()).getCompound(StarlightImmersionVatBlockEntity.STATE_TAG).getLong("random_state") == random,
                    "Restoring a paid failed roll rerolled, refunded fluid or charged energy");
            for (int slot = 0; slot < 4; slot++) machine.getProductSlot(slot).setStack(ItemStack.EMPTY);
            for (int i = 0; i < 5; i++) machine.onUpdateServer();
            helper.assertTrue(ItemStack.matches(machine.getProductSlot(0).getStack(), crystal) && machine.getPendingOutputs().isEmpty(), "The saved failed roll was delivered more than once");
        });
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void realCrystalEventReplacingEvenIdenticalInputCannotAttachPaidWorkToTheReplacement(GameTestHelper helper) {
        ItemStack crystal = crystal(CrystalAttributesComponent.empty(10, 20));
        var recipe = fixture("callback_input", crystal.getItem(), List.of(), LiquidStarlightOutputGrowSize.getInstance(), 0, 0, true, false);
        withRecipes(helper, List.of(recipe), () -> {
            var machine = place(helper, MACHINE); machine.getMaterialSlot(0).setStack(crystal); long energy = machine.getNativeEnergyContainer().getEnergy();
            Consumer<CrystalPropertyEvent.Change> callback = event -> {
                if (event.getType() == CrystalPropertyEvent.Change.Type.GROW_SIZE) {
                    machine.getMaterialSlot(0).setStack(ItemStack.EMPTY); machine.getMaterialSlot(0).setStack(crystal.copy()); machine.onUpdateServer();
                }
            };
            NeoForge.EVENT_BUS.addListener(callback); try { tick(machine); } finally { NeoForge.EVENT_BUS.unregister(callback); }
            helper.assertTrue(machine.getProgress() == 0 && machine.getNativeEnergyContainer().getEnergy() == energy
                            && ItemStack.matches(machine.getMaterialSlot(0).getStack(), crystal) && machine.getInputTank().getFluidAmount() == 2000 && machine.getPendingOutputs().isEmpty(),
                    "A component event consumed/rebound an identical replacement or retained its reserved fee");
        });
        helper.succeed();
    }

    private static ItemStack componentResult(boolean reverse, int cost) {
        ItemStack result = new ItemStack(Items.DIAMOND); CompoundTag data = new CompoundTag();
        if (reverse) { data.putString("z", "same"); data.putInt("a", 1); } else { data.putInt("a", 1); data.putString("z", "same"); }
        result.set(DataComponents.CUSTOM_DATA, CustomData.of(data)); result.set(DataComponents.REPAIR_COST, cost); return result;
    }
    private static long mixed(long value) { value = (value ^ value >>> 30) * 0xBF58476D1CE4E5B9L; value = (value ^ value >>> 27) * 0x94D049BB133111EBL; return value ^ value >>> 31; }
    private static RecipeHolder<LiquidStarlightRecipe> fixture(String name, net.minecraft.world.level.ItemLike primary, List<SizedIngredient> other,
            LiquidStarlightRecipeOutputModifier modifier, int duration, int additional, boolean liquid, boolean consume) {
        return new RecipeHolder<>(ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "immersion_test_" + name),
                new LiquidStarlightRecipe(SizedIngredient.of(primary, 1), other, duration, additional, ColorWrapper.WHITE, List.of(modifier), liquid, consume));
    }
    private static ItemStack crystal(CrystalAttributesComponent component) { ItemStack stack = ItemsAS.ROCK_CRYSTAL.toStack(); stack.set(DataComponentsAS.CRYSTAL_ATTRIBUTES, component); return stack; }
    private static CrystalAttributesComponent nativeAttributes(ItemStack crystal) {
        var defaults = crystal.getOrDefault(DataComponentsAS.CRYSTAL_ATTRIBUTES, CrystalAttributesComponent.defaultEmpty()).getProperties();
        return CrystalAttributesComponent.empty(defaults.generateCount(), defaults.maxTierCount());
    }
    private static CrystalAttributesComponent nativeRockAttributes() { return nativeAttributes(ItemsAS.ROCK_CRYSTAL.toStack()); }
    private static StarlightImmersionVatBlockEntity place(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, Blocks.AIR); helper.setBlock(pos, AstralSorceryRegistries.STARLIGHT_IMMERSION_VAT_BLOCK.get());
        StarlightImmersionVatBlockEntity machine = helper.getBlockEntity(pos);
        machine.getNativeEnergyContainer().setEnergy(2_000_000); machine.getInputTank().setStack(FluidsAS.LIQUID_STARLIGHT.stack(2000));
        machine.setControlType(RedstoneControl.HIGH); return machine;
    }
    private static void tick(StarlightImmersionVatBlockEntity machine) {
        machine.setControlType(RedstoneControl.DISABLED); try { machine.onUpdateServer(); } finally { machine.setControlType(RedstoneControl.HIGH); }
    }
    private static void withRecipes(GameTestHelper helper, List<? extends RecipeHolder<?>> recipes, Runnable action) {
        var manager = helper.getLevel().getRecipeManager(); var original = List.copyOf(manager.getRecipes());
        try { manager.replaceRecipes(List.copyOf(recipes)); action.run(); } finally { manager.replaceRecipes(original); }
    }
    private static StarlightImmersionVatBlockEntity dropAndPlace(GameTestHelper helper, StarlightImmersionVatBlockEntity original) {
        var level = helper.getLevel(); var pos = original.getBlockPos(); var state = original.getBlockState();
        var loot = Block.getDrops(state, level, pos, original); var drops = new ArrayList<ItemEntity>();
        for (var stack : loot) drops.add(new ItemEntity(level, pos.getX(), pos.getY(), pos.getZ(), stack));
        original.setRemoved(); NeoForge.EVENT_BUS.post(new BlockDropsEvent(level, pos, state, original, drops, null, ItemStack.EMPTY));
        var stateful = drops.stream().map(ItemEntity::getItem).filter(stack -> stack.has(DataComponents.BLOCK_ENTITY_DATA)).toList();
        helper.assertTrue(stateful.size() == 1 && stateful.getFirst().getCount() == 1, "Real conditional loot omitted or duplicated the portable machine state");
        ItemStack item = ItemStack.parse(level.registryAccess(), stateful.getFirst().save(level.registryAccess())).orElseThrow();
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState()); var restored = place(helper, RESTORED);
        helper.assertTrue(BlockItem.updateCustomBlockEntityTag(level, null, restored.getBlockPos(), item), "Actual item placement rejected Vat custom data");
        restored.applyComponentsFromItemStack(item); restored.setControlType(RedstoneControl.HIGH); return restored;
    }
    private static final class Entities implements AutoCloseable {
        private final GameTestHelper helper;
        private final List<ItemEntity> inputs = new ArrayList<>();
        private final BlockPos pos;
        Entities(GameTestHelper helper, List<ItemStack> stacks) {
            this.helper = helper; pos = helper.absolutePos(NATIVE); helper.setBlock(NATIVE, Blocks.AIR);
            for (var stack : stacks) spawn(stack);
        }
        ItemEntity spawn(ItemStack stack) {
            ItemEntity entity;
            if (stack.getItem() instanceof RockCrystalItem) {
                entity = EntitiesAS.ITEM_CRYSTAL.get().create(helper.getLevel());
                helper.assertTrue(entity != null, "The registered native crystal EntityType factory returned no actual entity");
                entity.setItem(stack.copy()); entity.setPos(pos.getX() + .5, pos.getY() + .25, pos.getZ() + .5);
            } else entity = new ItemEntity(helper.getLevel(), pos.getX() + .5, pos.getY() + .25, pos.getZ() + .5, stack.copy());
            entity.setNoGravity(true); entity.setUnlimitedLifetime();
            helper.assertTrue(helper.getLevel().addFreshEntity(entity) && !entity.isRemoved() && helper.getLevel().getEntity(entity.getUUID()) == entity,
                    "Native oracle input is not actually registered in the server world");
            inputs.add(entity); return entity;
        }
        ItemEntity primary() { return inputs.getFirst(); }
        List<ItemStack> stacks() { return inputs.stream().filter(entity -> !entity.isRemoved()).map(entity -> entity.getItem().copy()).toList(); }
        List<ItemStack> outputs() { return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2)).stream().filter(entity -> !inputs.contains(entity) && !entity.getItem().isEmpty()).map(entity -> entity.getItem().copy()).toList(); }
        @Override public void close() {
            helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2)).forEach(ItemEntity::discard);
            helper.getLevel().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
    }
}
