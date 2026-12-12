package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.MekanismMagic;
import com.mojang.serialization.JsonOps;
import hellfirepvp.astralsorcery.common.recipe.liquid.interaction.LiquidInteractionRecipe;
import hellfirepvp.astralsorcery.common.recipe.liquid.interaction.result.LiquidInteractionResultDropItem;
import hellfirepvp.astralsorcery.common.recipe.liquid.interaction.result.LiquidInteractionResultSpawnEntity;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.RegistryOps;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DualFluidReactorGameTests {
    private static final BlockPos FIRST = new BlockPos(2, 2, 2);
    private static final BlockPos SECOND = new BlockPos(4, 2, 2);
    private static final ResourceLocation FIXTURE = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "lab_dual_fluid");
    private DualFluidReactorGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void nativeSixItemResultsAndAmountDependentWeightedGroups(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        var nativeRecipes = AstralLiquidInteractionCatalog.scan(manager);
        helper.assertTrue(nativeRecipes.size() == 6 && AstralLiquidInteractionCatalog.snapshot(manager).excluded().isEmpty(),
                "Pinned .51 must expose six supported item-result reactions");
        helper.assertTrue(AstralLiquidInteractionCatalog.eligible(manager, new FluidStack(Fluids.WATER, 100), new FluidStack(Fluids.LAVA, 100)).size() == 3,
                "All three water/lava results must participate when 100 mB is available");
        var low = AstralLiquidInteractionCatalog.eligible(manager, new FluidStack(Fluids.WATER, 6), new FluidStack(Fluids.LAVA, 6));
        helper.assertTrue(low.size() == 2 && low.stream().noneMatch(value -> value.entry().output().is(Items.OBSIDIAN)),
                "Obsidian entered the weighted group without its 100 mB qualification");
        List<RecipeHolder<?>> original = List.copyOf(manager.getRecipes());
        try {
            for (var entry : nativeRecipes) {
                manager.replaceRecipes(List.of(new RecipeHolder<>(entry.id(), entry.recipe())));
                AstralLiquidInteractionCatalog.refresh(manager);
                var tile = place(helper, FIRST);
                tile.getTankA().setStack(entry.recipe().getReactantA().getFluids()[0].copyWithAmount(1000));
                tile.getTankB().setStack(entry.recipe().getReactantB().getFluids()[0].copyWithAmount(1000));
                seed(helper, tile, 5L);
                tile.onUpdateServer();
                int debitA = tile.getPlannedDebitA(), debitB = tile.getPlannedDebitB();
                for (int i = 1; i < DualFluidReactorBlockEntity.BASE_DURATION; i++) tile.onUpdateServer();
                helper.assertTrue(ItemStack.isSameItemSameComponents(tile.getNativeOutputSlot().getStack(), entry.output())
                                && tile.getNativeOutputSlot().getCount() == entry.output().getCount()
                                && tile.getTankA().getFluidAmount() == 1000 - debitA
                                && tile.getTankB().getFluidAmount() == 1000 - debitB,
                        "Native reaction output or its selected physical debits changed: " + entry.id());
            }
        } finally { manager.replaceRecipes(original); AstralLiquidInteractionCatalog.refresh(manager); }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void reversedFluidsSwapProbabilitiesAndZeroCostStillNeedsMinimum(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        List<RecipeHolder<?>> original = List.copyOf(manager.getRecipes());
        try {
            manager.replaceRecipes(List.of(fixture(1, 0, Items.DIAMOND)));
            AstralLiquidInteractionCatalog.refresh(manager);
            var reversed = place(helper, FIRST);
            reversed.getTankA().setStack(new FluidStack(Fluids.LAVA, 1000));
            reversed.getTankB().setStack(new FluidStack(Fluids.WATER, 1000));
            for (int i = 0; i < 40; i++) reversed.onUpdateServer();
            helper.assertTrue(reversed.getTankA().getFluidAmount() == 1000 && reversed.getTankB().getFluidAmount() == 993
                            && reversed.getNativeOutputSlot().getStack().is(Items.DIAMOND),
                    "Reversed reactants kept the original physical-side consumption probability");
            manager.replaceRecipes(List.of(fixture(0, 0, Items.DIAMOND)));
            AstralLiquidInteractionCatalog.refresh(manager);
            var zero = place(helper, FIRST);
            zero.getTankA().setStack(new FluidStack(Fluids.WATER, 6));
            zero.getTankB().setStack(new FluidStack(Fluids.LAVA, 13));
            seed(helper, zero, 5L);
            long energy = zero.getNativeEnergyContainer().getEnergy();
            for (int i = 0; i < 50; i++) zero.onUpdateServer();
            helper.assertTrue(zero.getNativeOutputSlot().isEmpty() && zero.getNativeEnergyContainer().getEnergy() == energy
                            && state(helper, zero).getLong("random_state") == 5L,
                    "A zero-cost recipe bypassed its minimum reactant quantity");
            zero.getTankA().setStack(new FluidStack(Fluids.WATER, 7));
            for (int i = 0; i < 40; i++) zero.onUpdateServer();
            helper.assertTrue(zero.getNativeOutputSlot().getCount() == 1 && zero.getTankA().getFluidAmount() == 7
                            && zero.getTankB().getFluidAmount() == 13
                            && zero.getNativeEnergyContainer().getEnergy() == energy
                            - 40L * DualFluidReactorBlockEntity.BASE_ENERGY_PER_TICK,
                    "A qualified zero-debit result changed the fluids or skipped the addon energy price");
            helper.assertTrue(!zero.mekanismMagicMatchesPattern(List.of(), List.of())
                            && zero.mekanismMagicPlanExternalItemInputs(List.of(), List.of()).isEmpty(),
                    "An unverified external pattern selector was exposed");
        } finally { manager.replaceRecipes(original); AstralLiquidInteractionCatalog.refresh(manager); }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void blockedOutputRedstoneAndTwoDropCyclesNeverResample(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        List<RecipeHolder<?>> original = List.copyOf(manager.getRecipes());
        try {
            manager.replaceRecipes(List.of(fixture(.5F, .5F, Items.DIAMOND)));
            AstralLiquidInteractionCatalog.refresh(manager);
            var tile = place(helper, FIRST);
            tile.getTankA().setStack(new FluidStack(Fluids.WATER, 1000));
            tile.getTankB().setStack(new FluidStack(Fluids.LAVA, 1000));
            seed(helper, tile, 5L);
            for (int i = 0; i < 10; i++) tile.onUpdateServer();
            long selectedRandom = -2691343689449507772L;
            helper.assertTrue(tile.getPlannedDebitA() == 0 && tile.getPlannedDebitB() == 13
                            && state(helper, tile).getLong("random_state") == selectedRandom,
                    "Fixed seed did not select the expected independent physical fluid debits");
            tile.getNativeOutputSlot().setStack(new ItemStack(Items.COBBLESTONE, 64));
            long energy = tile.getNativeEnergyContainer().getEnergy();
            for (int i = 0; i < 20; i++) tile.onUpdateServer();
            helper.assertTrue(tile.getProgress() == 10 && state(helper, tile).getLong("random_state") == selectedRandom
                            && tile.getNativeEnergyContainer().getEnergy() == energy,
                    "Output blockage advanced progress, fees or selected randomness");
            var restored = dropAndPlace(helper, tile, SECOND);
            restored.setControlType(RedstoneControl.HIGH);
            for (int i = 0; i < 10; i++) restored.onUpdateServer();
            helper.assertTrue(restored.getProgress() == 10 && restored.getPlannedDebitA() == 0 && restored.getPlannedDebitB() == 13
                            && state(helper, restored).getLong("random_state") == selectedRandom,
                    "Paused restored plan changed its weighted result or debit decisions");
            restored.getNativeOutputSlot().setStack(ItemStack.EMPTY);
            restored.setControlType(RedstoneControl.DISABLED);
            for (int i = 0; i < 30; i++) restored.onUpdateServer();
            helper.assertTrue(restored.getNativeOutputSlot().getStack().is(Items.DIAMOND)
                            && restored.getTankA().getFluidAmount() == 1000 && restored.getTankB().getFluidAmount() == 987
                            && state(helper, restored).getLong("completed_reactions") == 1,
                    "Restored plan did not charge exactly the saved selected debits");
            ItemStack paidResult = restored.getNativeOutputSlot().getStack().copy();
            restored.getNativeOutputSlot().setStack(new ItemStack(Items.COBBLESTONE, 64));
            CompoundTag saved = restored.saveWithoutMetadata(helper.getLevel().registryAccess());
            CompoundTag data = saved.getCompound(DualFluidReactorBlockEntity.STATE_TAG);
            data.put("pending_output", paidResult.save(helper.getLevel().registryAccess()));
            saved.put(DualFluidReactorBlockEntity.STATE_TAG, data);
            restored.loadWithComponents(saved, helper.getLevel().registryAccess());
            var paid = dropAndPlace(helper, restored, FIRST);
            paid.setControlType(RedstoneControl.HIGH);
            long paidEnergy = paid.getNativeEnergyContainer().getEnergy();
            paid.getNativeOutputSlot().setStack(ItemStack.EMPTY);
            for (int i = 0; i < 10; i++) paid.onUpdateServer();
            helper.assertTrue(paid.getNativeOutputSlot().getCount() == 1 && paid.getNativeOutputSlot().getStack().is(Items.DIAMOND)
                            && paid.getTankA().getFluidAmount() == 1000 && paid.getTankB().getFluidAmount() == 987
                            && state(helper, paid).getLong("random_state") == selectedRandom
                            && state(helper, paid).getLong("completed_reactions") == 1
                            && paid.getNativeEnergyContainer().getEnergy() == paidEnergy,
                    "Already paid pending result was lost, duplicated or charged again on drop/place");
        } finally { manager.replaceRecipes(original); AstralLiquidInteractionCatalog.refresh(manager); }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void sameIdReloadClearsUncommittedOutputAndCost(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        List<RecipeHolder<?>> original = List.copyOf(manager.getRecipes());
        try {
            manager.replaceRecipes(List.of(fixture(1, 1, Items.DIAMOND)));
            AstralLiquidInteractionCatalog.refresh(manager);
            var tile = place(helper, FIRST);
            tile.getTankA().setStack(new FluidStack(Fluids.WATER, 1000));
            tile.getTankB().setStack(new FluidStack(Fluids.LAVA, 1000));
            for (int i = 0; i < 10; i++) tile.onUpdateServer();
            manager.replaceRecipes(List.of(fixture(0, 0, Items.EMERALD)));
            AstralLiquidInteractionCatalog.refresh(manager);
            tile.onUpdateServer();
            helper.assertTrue(tile.getProgress() == 0 && tile.getNativeOutputSlot().isEmpty()
                            && tile.getTankA().getFluidAmount() == 1000 && tile.getTankB().getFluidAmount() == 1000,
                    "Recipe replacement committed old costs or mixed old and new plans");
            for (int i = 0; i < 40; i++) tile.onUpdateServer();
            helper.assertTrue(tile.getNativeOutputSlot().getStack().is(Items.EMERALD)
                            && tile.getTankA().getFluidAmount() == 1000 && tile.getTankB().getFluidAmount() == 1000,
                    "Rebuilt reaction did not use the new zero-debit item result");
        } finally { manager.replaceRecipes(original); AstralLiquidInteractionCatalog.refresh(manager); }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void liveTagMembershipAndSavedOrientationCannotReuseOppositeDebits(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        List<RecipeHolder<?>> original = List.copyOf(manager.getRecipes());
        Map<TagKey<Fluid>, List<Holder<Fluid>>> originalTags = new LinkedHashMap<>();
        BuiltInRegistries.FLUID.getTags().forEach(pair -> originalTags.put(pair.getFirst(), pair.getSecond().stream().toList()));
        TagKey<Fluid> tagA = TagKey.create(Registries.FLUID,
                ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "lab_reaction_a"));
        TagKey<Fluid> tagB = TagKey.create(Registries.FLUID,
                ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "lab_reaction_b"));
        try {
            Map<TagKey<Fluid>, List<Holder<Fluid>>> forward = new LinkedHashMap<>(originalTags);
            forward.put(tagA, List.of(Fluids.WATER.builtInRegistryHolder()));
            forward.put(tagB, List.of(Fluids.LAVA.builtInRegistryHolder()));
            BuiltInRegistries.FLUID.bindTags(forward);
            var nativeRecipe = new LiquidInteractionRecipe(SizedFluidIngredient.of(tagA, 7),
                    SizedFluidIngredient.of(tagB, 13), 1, 0, 1,
                    new LiquidInteractionResultDropItem(new ItemStack(Items.DIAMOND)));
            manager.replaceRecipes(List.of(new RecipeHolder<>(FIXTURE, nativeRecipe)));
            AstralLiquidInteractionCatalog.refresh(manager);
            var entry = AstralLiquidInteractionCatalog.scan(manager).getFirst();
            String oldSignature = entry.signature(helper.getLevel().registryAccess());
            var ops = RegistryOps.create(JsonOps.INSTANCE, helper.getLevel().registryAccess());
            String codecBefore = LiquidInteractionRecipe.CODEC.codec().encodeStart(ops, nativeRecipe).getOrThrow().toString();
            // Warm the ingredient's display arrays deliberately. A tag-only signature
            // based on these cached examples would miss the following rebind.
            nativeRecipe.getReactantA().getFluids();
            nativeRecipe.getReactantB().getFluids();
            var tile = place(helper, FIRST);
            tile.getTankA().setStack(new FluidStack(Fluids.WATER, 1000));
            tile.getTankB().setStack(new FluidStack(Fluids.LAVA, 1000));
            seed(helper, tile, 5L);
            for (int i = 0; i < 39; i++) tile.onUpdateServer();
            CompoundTag saved = tile.saveWithoutMetadata(helper.getLevel().registryAccess());
            long selectedRandom = state(helper, tile).getLong("random_state");
            long savedEnergy = tile.getNativeEnergyContainer().getEnergy();
            helper.assertTrue(!state(helper, tile).getBoolean("reversed")
                            && tile.getPlannedDebitA() == 7 && tile.getPlannedDebitB() == 0,
                    "Forward fixture did not persist its original asymmetric physical debit assignment");

            tile.getTankA().setStack(new FluidStack(Fluids.LAVA, 1000));
            tile.getTankB().setStack(new FluidStack(Fluids.WATER, 1000));
            tile.onUpdateServer();
            helper.assertTrue(tile.getProgress() == 39 && state(helper, tile).getLong("random_state") == selectedRandom
                            && tile.getPlannedDebitA() == 7 && tile.getPlannedDebitB() == 0,
                    "Player tank swapping discarded an unfavorable saved draw instead of pausing it");
            tile.getTankA().setStack(new FluidStack(Fluids.WATER, 1000));
            tile.getTankB().setStack(new FluidStack(Fluids.LAVA, 1000));

            Map<TagKey<Fluid>, List<Holder<Fluid>>> reverse = new LinkedHashMap<>(originalTags);
            reverse.put(tagA, List.of(Fluids.LAVA.builtInRegistryHolder()));
            reverse.put(tagB, List.of(Fluids.WATER.builtInRegistryHolder()));
            BuiltInRegistries.FLUID.bindTags(reverse);
            String codecAfter = LiquidInteractionRecipe.CODEC.codec().encodeStart(ops, nativeRecipe).getOrThrow().toString();
            helper.assertTrue(codecBefore.equals(codecAfter) && !oldSignature.equals(entry.signature(helper.getLevel().registryAccess())),
                    "Expanded signature did not detect a real tag membership change hidden by unchanged recipe CODEC data");
            // No catalog refresh here: the per-tick predicate guard must still reject
            // the original assignment when both tanks now match only in reverse.
            tile.onUpdateServer();
            helper.assertTrue(tile.getProgress() == 0 && tile.getNativeOutputSlot().isEmpty()
                            && tile.getNativeEnergyContainer().getEnergy() == savedEnergy
                            && tile.getTankA().getFluidAmount() == 1000 && tile.getTankB().getFluidAmount() == 1000,
                    "A live tag flip reused the old physical debit assignment before catalog refresh");

            tile.loadWithComponents(saved.copy(), helper.getLevel().registryAccess());
            AstralLiquidInteractionCatalog.refresh(manager);
            tile.onUpdateServer();
            helper.assertTrue(tile.getProgress() == 0 && tile.getPlannedDebitA() == 0 && tile.getPlannedDebitB() == 0
                            && tile.getNativeEnergyContainer().getEnergy() == savedEnergy,
                    "A restored old-tag plan survived a refreshed catalog with the opposite assignment");
            tile.onUpdateServer();
            helper.assertTrue(state(helper, tile).getBoolean("reversed") && tile.getPlannedDebitA() == 0
                            && tile.getPlannedDebitB() == 7,
                    "Rebuilt plan did not sample the new reversed fluid roles");
            for (int i = 1; i < 40; i++) tile.onUpdateServer();
            helper.assertTrue(tile.getNativeOutputSlot().getStack().is(Items.DIAMOND)
                            && tile.getTankA().getFluidAmount() == 1000 && tile.getTankB().getFluidAmount() == 993,
                    "Tag-reloaded reaction completed using the old forward-side consumption");
        } finally {
            BuiltInRegistries.FLUID.bindTags(originalTags);
            manager.replaceRecipes(original);
            AstralLiquidInteractionCatalog.refresh(manager);
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void entityResultIsReportedAndExcludedRatherThanManufacturingItsEgg(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        List<RecipeHolder<?>> original = List.copyOf(manager.getRecipes());
        ResourceLocation entityId = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "lab_dual_entity");
        try {
            var entity = new RecipeHolder<>(entityId, new LiquidInteractionRecipe(SizedFluidIngredient.of(Fluids.WATER, 7),
                    SizedFluidIngredient.of(Fluids.LAVA, 13), 0, 0, 1000, new LiquidInteractionResultSpawnEntity(EntityType.COW)));
            manager.replaceRecipes(List.of(fixture(0, 0, Items.DIAMOND), entity));
            AstralLiquidInteractionCatalog.refresh(manager);
            helper.assertTrue(AstralLiquidInteractionCatalog.scan(manager).size() == 1
                            && AstralLiquidInteractionCatalog.snapshot(manager).excluded().containsKey(entityId),
                    "A real entity result was silently treated as an item output");
            var tile = place(helper, FIRST);
            tile.getTankA().setStack(new FluidStack(Fluids.WATER, 1000));
            tile.getTankB().setStack(new FluidStack(Fluids.LAVA, 1000));
            for (int i = 0; i < 40; i++) tile.onUpdateServer();
            helper.assertTrue(tile.getNativeOutputSlot().isEmpty() && tile.getStatusKey().endsWith("unsupported_result")
                            && tile.getTankA().getFluidAmount() == 1000 && tile.getTankB().getFluidAmount() == 1000,
                    "A mixed world-result group silently renormalized item weights or manufactured a display egg");
        } finally { manager.replaceRecipes(original); AstralLiquidInteractionCatalog.refresh(manager); }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void everyUnsupportedPositiveBranchBlocksWithoutCallingSubclassLogic(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        List<RecipeHolder<?>> original = List.copyOf(manager.getRecipes());
        AtomicInteger unauditedCalls = new AtomicInteger();
        var water = SizedFluidIngredient.of(Fluids.WATER, 7);
        var lava = SizedFluidIngredient.of(Fluids.LAVA, 13);
        var subclassRecipe = new LiquidInteractionRecipe(water, lava, 0, 0, 1000,
                new LiquidInteractionResultDropItem(new ItemStack(Items.DIAMOND))) {
            @Override public boolean matches(FluidStack a, FluidStack b) {
                unauditedCalls.incrementAndGet();
                return true;
            }
        };
        var subclassResult = new LiquidInteractionResultDropItem(new ItemStack(Items.DIAMOND)) {
            @Override public ItemStack getOutput() {
                unauditedCalls.incrementAndGet();
                return new ItemStack(Items.COW_SPAWN_EGG);
            }
        };
        List<LiquidInteractionRecipe> unsupported = List.of(
                new LiquidInteractionRecipe(water, lava, 0, 0, 1000, new LiquidInteractionResultDropItem(ItemStack.EMPTY)),
                new LiquidInteractionRecipe(water, lava, Float.NaN, 0, 1000,
                        new LiquidInteractionResultDropItem(new ItemStack(Items.DIAMOND))),
                subclassRecipe,
                new LiquidInteractionRecipe(water, lava, 0, 0, 1000, subclassResult));
        try {
            for (int index = 0; index < unsupported.size(); index++) {
                ResourceLocation id = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "lab_dual_unsupported_" + index);
                manager.replaceRecipes(List.of(fixture(0, 0, Items.DIAMOND), new RecipeHolder<>(id, unsupported.get(index))));
                AstralLiquidInteractionCatalog.refresh(manager);
                helper.assertTrue(AstralLiquidInteractionCatalog.snapshot(manager).excluded().containsKey(id)
                                && AstralLiquidInteractionCatalog.scan(manager).size() == 1,
                        "Unsupported branch was not individually reported: " + index);
                var tile = place(helper, FIRST);
                tile.getTankA().setStack(new FluidStack(Fluids.WATER, 1000));
                tile.getTankB().setStack(new FluidStack(Fluids.LAVA, 1000));
                long energy = tile.getNativeEnergyContainer().getEnergy();
                for (int tick = 0; tick < 40; tick++) tile.onUpdateServer();
                helper.assertTrue(tile.getNativeOutputSlot().isEmpty()
                                && tile.getStatusKey().endsWith("unsupported_result")
                                && tile.getNativeEnergyContainer().getEnergy() == energy
                                && tile.getTankA().getFluidAmount() == 1000 && tile.getTankB().getFluidAmount() == 1000,
                        "Dropping a positive unsupported branch silently biased the valid item pool: " + index);
            }
            helper.assertTrue(unauditedCalls.get() == 0,
                    "The exact-class whitelist executed an unaudited matching/output override");
        } finally {
            manager.replaceRecipes(original);
            AstralLiquidInteractionCatalog.refresh(manager);
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void twoActualFluidPortsRespectSimulationAndInputOnlyContract(GameTestHelper helper) {
        var tile = place(helper, FIRST);
        var handler = helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, tile.getBlockPos(), Direction.UP);
        helper.assertTrue(handler != null && handler.getTanks() == 2, "Top port must expose two independent real tanks");
        helper.assertTrue(handler.fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.SIMULATE) == 1000
                        && tile.getTankA().isEmpty() && tile.getTankB().isEmpty(), "Fill simulation changed the fluid banks");
        handler.fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.EXECUTE);
        handler.fill(new FluidStack(Fluids.LAVA, 1000), IFluidHandler.FluidAction.EXECUTE);
        helper.assertTrue(tile.getTankA().getFluidAmount() == 1000 && tile.getTankB().getFluidAmount() == 1000
                        && tile.getTankA().getFluid().is(Fluids.WATER) && tile.getTankB().getFluid().is(Fluids.LAVA)
                        && handler.drain(1000, IFluidHandler.FluidAction.EXECUTE).isEmpty(),
                "External fluid routing merged reactants or extracted from an input-only port");
        helper.succeed();
    }

    private static RecipeHolder<LiquidInteractionRecipe> fixture(float chanceA, float chanceB, net.minecraft.world.item.Item output) {
        return new RecipeHolder<>(FIXTURE, new LiquidInteractionRecipe(SizedFluidIngredient.of(Fluids.WATER, 7),
                SizedFluidIngredient.of(Fluids.LAVA, 13), chanceA, chanceB, 1,
                new LiquidInteractionResultDropItem(new ItemStack(output))));
    }
    private static DualFluidReactorBlockEntity place(GameTestHelper helper, BlockPos position) {
        helper.setBlock(position, Blocks.AIR);
        for (Direction side : Direction.values()) helper.setBlock(position.relative(side), Blocks.AIR);
        helper.setBlock(position, AstralSorceryRegistries.DUAL_FLUID_REACTOR_BLOCK.get());
        var tile = (DualFluidReactorBlockEntity) helper.getBlockEntity(position);
        tile.getEjector().setOutputData(tile.getConfig());
        tile.getNativeEnergyContainer().setEnergy(tile.getNativeEnergyContainer().getMaxEnergy());
        return tile;
    }
    private static void seed(GameTestHelper helper, DualFluidReactorBlockEntity tile, long seed) {
        CompoundTag saved = tile.saveWithoutMetadata(helper.getLevel().registryAccess());
        CompoundTag data = saved.getCompound(DualFluidReactorBlockEntity.STATE_TAG);
        data.putBoolean("random_initialized", true);
        data.putLong("random_state", seed);
        saved.put(DualFluidReactorBlockEntity.STATE_TAG, data);
        tile.loadWithComponents(saved, helper.getLevel().registryAccess());
    }
    private static CompoundTag state(GameTestHelper helper, DualFluidReactorBlockEntity tile) {
        return tile.saveWithoutMetadata(helper.getLevel().registryAccess()).getCompound(DualFluidReactorBlockEntity.STATE_TAG);
    }
    private static DualFluidReactorBlockEntity dropAndPlace(GameTestHelper helper, DualFluidReactorBlockEntity original, BlockPos target) {
        var pos = original.getBlockPos();
        var drops = new ArrayList<ItemEntity>();
        drops.add(new ItemEntity(helper.getLevel(), pos.getX(), pos.getY(), pos.getZ(),
                new ItemStack(AstralSorceryRegistries.DUAL_FLUID_REACTOR_BLOCK, 2)));
        original.setRemoved();
        NeoForge.EVENT_BUS.post(new BlockDropsEvent(helper.getLevel(), pos, original.getBlockState(), original, drops, null, ItemStack.EMPTY));
        var stateful = drops.stream().map(ItemEntity::getItem).filter(stack -> stack.has(DataComponents.BLOCK_ENTITY_DATA)).toList();
        helper.assertTrue(stateful.size() == 1 && stateful.getFirst().getCount() == 1, "Only one dropped reactor may carry operation state");
        ItemStack item = ItemStack.parse(helper.getLevel().registryAccess(), stateful.getFirst().save(helper.getLevel().registryAccess())).orElseThrow();
        helper.getLevel().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        var restored = place(helper, target);
        helper.assertTrue(BlockItem.updateCustomBlockEntityTag(helper.getLevel(), null, restored.getBlockPos(), item), "Dropped reactor lost custom data");
        restored.applyComponentsFromItemStack(item);
        return restored;
    }
}
