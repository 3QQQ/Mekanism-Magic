package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.MekanismMagic;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import hellfirepvp.astralsorcery.common.component.AttunedConstellationComponent;
import hellfirepvp.astralsorcery.common.component.CrystalAttributesComponent;
import hellfirepvp.astralsorcery.common.constellation.BaseConstellation;
import hellfirepvp.astralsorcery.common.constellation.level.LevelSkyHandler;
import hellfirepvp.astralsorcery.common.event.RecipeEvent;
import hellfirepvp.astralsorcery.common.lib.*;
import hellfirepvp.astralsorcery.common.recipe.focal.drop.FocalCombineRecipe;
import hellfirepvp.astralsorcery.common.recipe.focal.place.FocalTransmutationRecipe;
import hellfirepvp.astralsorcery.common.starlight.transmission.StarlightTransmissionPacket;
import hellfirepvp.astralsorcery.common.tile.network.FocusCrystalSourceNode;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import mekanism.api.IContentsListener;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.random.WeightedEntry;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.blockpredicates.BlockPredicate;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/** Native predicates, real crystal data/sky, paid inventories and saved journals without fake world inputs. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AstralInternalFocalGameTests {
    private static final BlockPos MACHINE = new BlockPos(2, 2, 2);
    private AstralInternalFocalGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void nativeZeroOffsetPredicatesMatchRetainedStatesAndRejectNeighborWorldRequirements(GameTestHelper helper) {
        var known = predicate(helper, "{\"type\":\"minecraft:all_of\",\"predicates\":[{\"type\":\"minecraft:matching_blocks\",\"blocks\":\"minecraft:stone\"},{\"type\":\"minecraft:not\",\"predicate\":{\"type\":\"minecraft:matching_fluids\",\"fluids\":\"minecraft:water\"}}]}");
        helper.assertTrue(AstralInternalBlockPredicates.matches(helper.getLevel(), List.of(known), Blocks.STONE.defaultBlockState()).orElseThrow(),
                "Actual native all_of/not/block/fluid predicates were not interpreted from their CODEC");
        helper.assertTrue(!AstralInternalBlockPredicates.matches(helper.getLevel(), List.of(known), Blocks.DIRT.defaultBlockState()).orElseThrow(),
                "A false retained-state predicate became true");
        var tagged = predicate(helper, "{\"type\":\"minecraft:matching_block_tag\",\"tag\":\"minecraft:sand\"}");
        helper.assertTrue(AstralInternalBlockPredicates.matches(helper.getLevel(), List.of(tagged), Blocks.SAND.defaultBlockState()).orElseThrow(),
                "Live native block tags were replaced by display ingredients");
        var neighbor = predicate(helper, "{\"type\":\"minecraft:matching_blocks\",\"offset\":[1,0,0],\"blocks\":\"minecraft:stone\"}");
        helper.assertTrue(AstralInternalBlockPredicates.matches(helper.getLevel(), List.of(neighbor), Blocks.STONE.defaultBlockState()).isEmpty(),
                "A neighboring-world condition was treated as the retained block itself");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void focusedInventoryTransmutationUsesActualPredicatesAndOnePulsePerPacketWithoutTouchingTheFrontBlock(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            var machine = place(helper, AstralAdvancedMachineKind.FOCAL_TRANSMUTER, owner);
            var recipe = transmute("predicate_not_display", 3, List.of(BlockPredicate.matchesBlocks(Blocks.STONE)),
                    Ingredient.of(Items.DIRT), List.of(WeightedEntry.wrap(Blocks.GOLD_BLOCK.defaultBlockState(), 1)), true);
            machine.role(58).setStack(new ItemStack(Items.STONE, 2));
            helper.getLevel().setBlockAndUpdate(machine.target(), Blocks.DEEPSLATE.defaultBlockState());
            long energy = machine.getNativeEnergyContainer().getEnergy();
            long fee = MekanismUtils.getEnergyPerTick(machine, AstralAdvancedMachineBlockEntity.BASE_ENERGY_PER_TICK);
            withRecipes(helper, List.of(recipe), () -> {
                pulse(machine, .01F); helper.assertTrue(machine.process().getInt("focal_progress") == 1 && owned(machine) == 0, "Tiny real packet advanced by amount or skipped duration");
                pulse(machine, 1000F); helper.assertTrue(machine.process().getInt("focal_progress") == 2 && owned(machine) == 0, "A large packet counted as extra focused pulses");
                pulse(machine, .25F);
                helper.assertTrue(machine.stack(58).getCount() == 1 && owned(machine) == 1 && machine.stack(47).is(Items.GOLD_BLOCK)
                                && energy - machine.getNativeEnergyContainer().getEnergy() == fee * 3,
                        "Internal transmutation used its JEI display, free blocks, a different pulse count or wrong FE duration");
                helper.assertTrue(helper.getLevel().getBlockState(machine.target()).is(Blocks.DEEPSLATE)
                                && DataAS.DOMAIN_AS.getData(helper.getLevel(), DataAS.KEY_FOCAL_POINT_DATA).getNode(machine.getBlockPos()).isEmpty(),
                        "Inventory transmutation modified the front block or manufactured a focal-point node");
            });
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void unsupportedEarlierWorldPredicateAndUnrepresentableWeightedOutputsCannotFallThroughOrCharge(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            var machine = place(helper, AstralAdvancedMachineKind.FOCAL_TRANSMUTER, owner);
            machine.role(58).setStack(new ItemStack(Items.STONE));
            var neighbor = predicate(helper, "{\"type\":\"minecraft:matching_blocks\",\"offset\":[1,0,0],\"blocks\":\"minecraft:stone\"}");
            var first = transmute("a_neighbor_first", 1, List.of(neighbor), Ingredient.of(Items.STONE),
                    List.of(WeightedEntry.wrap(Blocks.IRON_BLOCK.defaultBlockState(), 1)), true);
            var weaker = transmute("z_weaker", 1, List.of(BlockPredicate.matchesBlocks(Blocks.STONE)), Ingredient.of(Items.STONE),
                    List.of(WeightedEntry.wrap(Blocks.GOLD_BLOCK.defaultBlockState(), 1)), true);
            long energy = machine.getNativeEnergyContainer().getEnergy();
            withRecipes(helper, List.of(first, weaker), () -> {
                helper.assertTrue(helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeTypesAS.FOCAL_TRANSMUTATION_TYPE.get()).getFirst().id().equals(first.id()),
                        "Fixture did not establish the native earlier world predicate");
                pulse(machine, 1);
                unchanged(helper, machine, energy);
            });
            for (BlockState forbidden : List.of(Blocks.CHEST.defaultBlockState(),
                    Blocks.OAK_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X), Blocks.AIR.defaultBlockState(),
                    Blocks.BEDROCK.defaultBlockState(), Blocks.DANDELION.defaultBlockState(), Blocks.WATER.defaultBlockState())) {
                var recipe = transmute("invalid_output", 1, List.of(BlockPredicate.matchesBlocks(Blocks.STONE)), Ingredient.of(Items.STONE),
                        List.of(WeightedEntry.wrap(Blocks.GOLD_BLOCK.defaultBlockState(), 1), WeightedEntry.wrap(forbidden, 1)), true);
                withRecipes(helper, List.of(recipe), () -> { pulse(machine, 1); unchanged(helper, machine, energy); });
            }
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 100)
    public static void internalCombinationRequiresARealAttributedCrystalAndNativeNightSkyWithoutExternalFocalPoint(GameTestHelper helper) {
        var owner = new Owner(helper);
            var machine = place(helper, AstralAdvancedMachineKind.FOCAL_COMBINER, owner); clearSky(helper, machine);
            var recipe = new RecipeHolder<>(id("combine"), new FocalCombineRecipe(3, ColorWrapper.WHITE,
                    List.of(Ingredient.of(Items.EMERALD, Items.DIAMOND), Ingredient.of(Items.EMERALD), Ingredient.of(Items.EMERALD)),
                    List.of(new ItemStack(Items.NETHER_STAR)), Optional.of(ConstellationsAS.ARMARA.get())));
            machine.role(0).setStack(new ItemStack(Items.EMERALD, 2)); machine.role(1).setStack(new ItemStack(Items.DIAMOND));
            long energy = machine.getNativeEnergyContainer().getEnergy();
            withRecipes(helper, List.of(recipe), () -> atTime(helper, 18000, () -> {
                var paper = new ItemStack(Items.PAPER); paper.set(DataComponentsAS.ATTUNED_CONSTELLATION, new AttunedConstellationComponent(ConstellationsAS.ARMARA.get()));
                paper.set(DataComponentsAS.CRYSTAL_ATTRIBUTES, attributes()); machine.role(42).setStack(paper);
                direct(machine); helper.assertTrue(machine.getNativeEnergyContainer().getEnergy() == energy && machine.stack(0).getCount() == 2,
                        "A constellation paper with copied components impersonated a real crystal");
                var emptyCrystal = ItemsAS.ATTUNED_ROCK_CRYSTAL.toStack();
                emptyCrystal.set(DataComponentsAS.ATTUNED_CONSTELLATION, new AttunedConstellationComponent(ConstellationsAS.ARMARA.get()));
                emptyCrystal.set(DataComponentsAS.CRYSTAL_ATTRIBUTES, CrystalAttributesComponent.defaultEmpty());
                machine.role(42).setStack(emptyCrystal); direct(machine);
                helper.assertTrue(machine.getNativeEnergyContainer().getEnergy() == energy, "An empty real crystal supplied fictional focus properties");
                machine.role(42).setStack(crystal(ConstellationsAS.ARMARA.get()));
                atTime(helper, 6000, () -> direct(machine));
                helper.assertTrue(machine.getNativeEnergyContainer().getEnergy() == energy, "Internal ambient combination bypassed native night time");
            }));
            // canSeeSky reads propagated native SKY light, not a synchronous height-map predicate.
            // Wait for the real server light engine after placing/removing this roof.
            helper.getLevel().setBlockAndUpdate(machine.getBlockPos().above(2), Blocks.STONE.defaultBlockState());
            helper.startSequence().thenWaitUntil(() -> helper.assertTrue(
                    !hellfirepvp.astralsorcery.common.util.MiscUtil.canSeeSky(helper.getLevel(), machine.getBlockPos().above(), false, false, false),
                    "Waiting for actual native skylight propagation below the roof"))
                    .thenExecute(() -> {
                        withRecipes(helper, List.of(recipe), () -> atTime(helper, 18000, () -> direct(machine)));
                        helper.assertTrue(machine.getNativeEnergyContainer().getEnergy() == energy, "Internal ambient combination bypassed the real sky obstruction");
                        helper.getLevel().setBlockAndUpdate(machine.getBlockPos().above(2), Blocks.AIR.defaultBlockState());
                    }).thenWaitUntil(() -> helper.assertTrue(
                            hellfirepvp.astralsorcery.common.util.MiscUtil.canSeeSky(helper.getLevel(), machine.getBlockPos().above(), false, false, false),
                            "Waiting for actual native skylight propagation after removing the roof"))
                    .thenExecute(() -> withRecipes(helper, List.of(recipe), () -> atTime(helper, 18000, () -> {
                var plan = AstralFocalExecution.planCombination(machine).orElseThrow();
                helper.assertTrue(plan.debit()[0] == 2 && plan.debit()[1] == 1, "Internal combination double-spent overlapping ingredient groups");
                for (int i = 0; i < 3; i++) direct(machine);
                helper.assertTrue(machine.stack(0).isEmpty() && machine.stack(1).isEmpty() && machine.stack(47).is(Items.NETHER_STAR)
                                && machine.stack(47).getCount() == 1
                                && DataAS.DOMAIN_AS.getData(helper.getLevel(), DataAS.KEY_FOCAL_POINT_DATA).getNode(machine.getBlockPos()).isEmpty(),
                        "Internal combination required an invented external node or changed actual input/output quantities");
            }))).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void nativeCollectorProducesRealTypedFocusedPacketsFromTheInternalCrystalButNotAWorldModeWithoutItsColumn(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            var machine = place(helper, AstralAdvancedMachineKind.FOCAL_TRANSMUTER, owner); clearSky(helper, machine);
            atTime(helper, 18000, () -> {
                var context = LevelSkyHandler.getContext(helper.getLevel()).orElseThrow(); context.getConstellationHandler().tick(helper.getLevel());
                var constellation = context.getConstellationHandler().getActiveConstellations().getFirst();
                var crystal = crystal(constellation); machine.role(42).setStack(crystal); machine.role(58).setStack(new ItemStack(Items.STONE));
                var recipe = transmute("collector", 1, List.of(BlockPredicate.matchesBlocks(Blocks.STONE)), Ingredient.of(Items.STONE),
                        List.of(WeightedEntry.wrap(Blocks.GOLD_BLOCK.defaultBlockState(), 1)), true);
                withRecipes(helper, List.of(recipe), () -> {
                    var oracle = new FocusCrystalSourceNode(machine.getBlockPos()); oracle.setConstellation(constellation); oracle.setCrystalProperties(attributes());
                    var nativePacket = oracle.produceStarlight(helper.getLevel()).orElseThrow();
                    helper.assertTrue(nativePacket.amount() > 0 && Float.isFinite(nativePacket.amount()), "Real active native constellation did not produce valid crystal starlight");
                    machine.setControlType(RedstoneControl.DISABLED); AstralAdvancedNetworks.ensure(machine);
                    helper.assertTrue(machine.receivedPackets().stream().anyMatch(packet -> packet.constellation().equals(constellation)
                                    && packet.amount() == nativePacket.amount()),
                            "Internal crystal bypassed or replaced the native collector amount/distribution formula");
                    AstralFocalExecution.tick(machine); machine.setControlType(RedstoneControl.HIGH); machine.onUpdateServer();
                    helper.assertTrue(machine.stack(47).is(Items.GOLD_BLOCK) && machine.stack(58).isEmpty(), "Real internally collected typed starlight did not power the focused recipe");
                    helper.assertTrue(machine.control(owner.player, AstralAdvancedMachineContainer.MODE) && !machine.isInternalMode(), "Could not return the idle machine to native world mode");
                    machine.setControlType(RedstoneControl.DISABLED); AstralAdvancedNetworks.ensure(machine);
                    helper.assertTrue(machine.receivedPackets().isEmpty(), "World mode collected without its required real native focal column");
                    machine.setControlType(RedstoneControl.HIGH);
                });
            });
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void blockedOutputDoesNotDrawAndSavedPaidWeightedResultCannotRerollOrReplay(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            var machine = place(helper, AstralAdvancedMachineKind.FOCAL_TRANSMUTER, owner);
            var recipe = transmute("weighted_saved", 1, List.of(BlockPredicate.matchesBlocks(Blocks.STONE)), Ingredient.of(Items.STONE),
                    List.of(WeightedEntry.wrap(Blocks.GOLD_BLOCK.defaultBlockState(), 1), WeightedEntry.wrap(Blocks.IRON_BLOCK.defaultBlockState(), 3)), true);
            machine.role(58).setStack(new ItemStack(Items.STONE)); ((BasicInventorySlot) machine.role(47)).setStackUnchecked(new ItemStack(Items.COBBLESTONE, 64));
            AtomicReference<CompoundTag> saved = new AtomicReference<>(); AtomicInteger ends = new AtomicInteger();
            Consumer<RecipeEvent.FocalTransmutation.End> end = event -> { if (event.getRecipe().id().equals(recipe.id())) ends.incrementAndGet(); };
            NeoForge.EVENT_BUS.addListener(end);
            try {
                withRecipes(helper, List.of(recipe), () -> {
                    long energy = machine.getNativeEnergyContainer().getEnergy();
                    for (int i = 0; i < 5; i++) pulse(machine, 1);
                    helper.assertTrue(machine.stack(58).getCount() == 1 && machine.getNativeEnergyContainer().getEnergy() == energy
                                    && !machine.saveWithoutMetadata(helper.getLevel().registryAccess()).getCompound(AstralAdvancedMachineBlockEntity.STATE_TAG).getBoolean("random_initialized"),
                            "Backpressure charged input/FE or drew an unpaid random product");
                    machine.role(47).setEmpty();
                    withListener((BasicInventorySlot) machine.role(58), () -> {
                        if (machine.stack(58).isEmpty() && saved.get() == null) {
                            ((BasicInventorySlot) machine.role(47)).setStackUnchecked(new ItemStack(Items.COBBLESTONE, 64));
                            saved.set(machine.saveWithoutMetadata(helper.getLevel().registryAccess()));
                            // Preserve an actual unfinished payment, rather than using player absence to block a pure End.
                            saved.get().getCompound(AstralAdvancedMachineBlockEntity.STATE_TAG).getCompound("journal").getCompound("next")
                                    .getCompound("focal_internal_receipt").putUUID("actor", owner.player.getUUID());
                            owner.online.remove(owner.player.getUUID(), owner.player);
                            machine.loadWithComponents(saved.get().copy(), helper.getLevel().registryAccess());
                        }
                    }, () -> {
                        machine.setControlType(RedstoneControl.DISABLED);
                        machine.receiveStarlight(machine.server(), new StarlightTransmissionPacket(ConstellationsAS.ARMARA.get(), 1));
                        try { AstralFocalExecution.tick(machine); } finally { machine.setControlType(RedstoneControl.HIGH); }
                    });
                    helper.assertTrue(saved.get() != null && machine.hasUnsettledJournal() && ends.get() == 0,
                            "Did not capture a genuinely unfinished weighted journal before its actor-free End");
                    machine.loadWithComponents(saved.get().copy(), helper.getLevel().registryAccess());
                    machine.loadWithComponents(saved.get().copy(), helper.getLevel().registryAccess());
                    long paidRandom = saved.get().getCompound(AstralAdvancedMachineBlockEntity.STATE_TAG).getLong("random_state");
                    machine.onUpdateServer();
                    helper.assertTrue(machine.pendingOutputs().size() == 1 && machine.stack(58).isEmpty() && ends.get() == 1,
                            "Paid weighted journal lost/duplicated its output, source debit or completion event");
                    ItemStack chosen = machine.pendingOutputs().getFirst().copy();
                    helper.assertTrue(chosen.is(Items.GOLD_BLOCK) || chosen.is(Items.IRON_BLOCK), "Weighted native result changed into another item");
                    machine.role(47).setEmpty(); machine.onUpdateServer(); machine.onUpdateServer();
                    helper.assertTrue(ItemStack.matches(chosen, machine.stack(47)) && machine.pendingOutputs().isEmpty() && ends.get() == 1
                                    && machine.saveWithoutMetadata(helper.getLevel().registryAccess()).getCompound(AstralAdvancedMachineBlockEntity.STATE_TAG).getLong("random_state") == paidRandom,
                            "Unblocking/reloading the original paid result rerolled, replayed or lost its native random choice");
                });
            } finally { NeoForge.EVENT_BUS.unregister(end); }
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void canceledNativeStartAndSpecialInputComponentsNeverChargeOrMutateWorld(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            var machine = place(helper, AstralAdvancedMachineKind.FOCAL_TRANSMUTER, owner);
            var recipe = transmute("cancel", 1, List.of(BlockPredicate.matchesBlocks(Blocks.STONE)), Ingredient.of(Items.STONE),
                    List.of(WeightedEntry.wrap(Blocks.GOLD_BLOCK.defaultBlockState(), 1)), true);
            machine.role(58).setStack(new ItemStack(Items.STONE)); long energy = machine.getNativeEnergyContainer().getEnergy();
            Consumer<RecipeEvent.FocalTransmutation.Start> cancel = event -> { if (event.getRecipe().id().equals(recipe.id())) event.setCanceled(true); };
            NeoForge.EVENT_BUS.addListener(cancel);
            try { withRecipes(helper, List.of(recipe), () -> { pulse(machine, 1); unchanged(helper, machine, energy); }); }
            finally { NeoForge.EVENT_BUS.unregister(cancel); }
            var named = new ItemStack(Items.STONE); named.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Special retained item"));
            machine.role(58).setStack(named);
            withRecipes(helper, List.of(recipe), () -> { pulse(machine, 1); unchanged(helper, machine, energy); });
            machine.role(58).setStack(new ItemStack(Items.STONE));
            Consumer<RecipeEvent.FocalTransmutation.Start> reload = event -> {
                if (event.getRecipe().id().equals(recipe.id())) {
                    var snapshot = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
                    machine.loadWithComponents(snapshot, helper.getLevel().registryAccess());
                }
            };
            NeoForge.EVENT_BUS.addListener(reload);
            try {
                withRecipes(helper, List.of(recipe), () -> {
                    long generation = machine.loadGeneration(); pulse(machine, 1);
                    unchanged(helper, machine, energy);
                    helper.assertTrue(machine.loadGeneration() > generation && !machine.process().contains("focal_recipe"),
                            "A same-instance load during the native Start callback continued writing stale progress");
                });
            } finally { NeoForge.EVENT_BUS.unregister(reload); }
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void realInventoryFocalBatchesAndNativeEndEventsDoNotNeedAnOnlineSameDimensionOrBoundActor(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            var machine = place(helper, AstralAdvancedMachineKind.FOCAL_TRANSMUTER, owner);
            var recipe = transmute("offline_batches", 2, List.of(BlockPredicate.matchesBlocks(Blocks.STONE)), Ingredient.of(Items.DIRT),
                    List.of(WeightedEntry.wrap(Blocks.GOLD_BLOCK.defaultBlockState(), 1)), true);
            machine.role(58).setStack(new ItemStack(Items.STONE, 3));
            var front = machine.target(); helper.getLevel().setBlockAndUpdate(front, Blocks.DEEPSLATE.defaultBlockState());
            long energy = machine.getNativeEnergyContainer().getEnergy(); long fee = MekanismUtils.getEnergyPerTick(machine, AstralAdvancedMachineBlockEntity.BASE_ENERGY_PER_TICK);
            var starts = new AtomicInteger(); var ends = new AtomicInteger();
            Consumer<RecipeEvent.FocalTransmutation.Start> start = event -> { if (event.getRecipe().id().equals(recipe.id())) starts.incrementAndGet(); };
            Consumer<RecipeEvent.FocalTransmutation.End> end = event -> { if (event.getRecipe().id().equals(recipe.id())) ends.incrementAndGet(); };
            NeoForge.EVENT_BUS.addListener(start); NeoForge.EVENT_BUS.addListener(end);
            try {
                withRecipes(helper, List.of(recipe), () -> {
                    owner.online.remove(owner.player.getUUID());
                    helper.assertTrue(machine.operator() == null, "Offline fixture accidentally retained a live operator");
                    pulse(machine, 1); pulse(machine, 1);
                    helper.assertTrue(owned(machine) == 1, "Offline owner blocked the first real inventory batch");
                    // Logistics removes each real product from this deliberately single-slot output.
                    machine.role(47).setEmpty();
                    owner.online.put(owner.player.getUUID(), owner.player);
                    var nether = helper.getLevel().getServer().getLevel(net.minecraft.world.level.Level.NETHER);
                    helper.assertTrue(nether != null, "Missing actual second dimension"); owner.player.setServerLevel(nether);
                    helper.assertTrue(machine.operator() == null && !machine.canUse(owner.player), "Cross-dimension menu/actor restrictions were weakened");
                    pulse(machine, 1); pulse(machine, 1);
                    helper.assertTrue(owned(machine) == 1, "Owner dimension blocked the second real inventory batch");
                    machine.role(47).setEmpty();
                    owner.player.setServerLevel(owner.level);
                    var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
                    saved.getCompound(AstralAdvancedMachineBlockEntity.STATE_TAG).remove("operator");
                    machine.loadWithComponents(saved, helper.getLevel().registryAccess()); machine.loadWithComponents(saved, helper.getLevel().registryAccess());
                    helper.assertTrue(machine.operator() == null, "Ownerless snapshot still resolved a live actor");
                    pulse(machine, 1); pulse(machine, 1);
                    helper.assertTrue(machine.stack(58).isEmpty() && owned(machine) == 1 && starts.get() == 3 && ends.get() == 3
                                    && energy - machine.getNativeEnergyContainer().getEnergy() == fee * 6
                                    && !machine.process().contains("focal_internal_receipt")
                                    && helper.getLevel().getBlockState(front).is(Blocks.DEEPSLATE),
                            "Actorless processing lost/duplicated a paid result, blocked End, changed a world block or skipped native duration/FE");
                });
            } finally {
                owner.player.setServerLevel(owner.level); NeoForge.EVENT_BUS.unregister(start); NeoForge.EVENT_BUS.unregister(end);
            }
        } helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 100)
    public static void ownerlessInternalCombinationUsesRealCrystalInputsAndNightWithoutExternalFocalPoint(GameTestHelper helper) {
        var owner = new Owner(helper); var machine = place(helper, AstralAdvancedMachineKind.FOCAL_COMBINER, owner); clearSky(helper, machine);
        machine.role(42).setStack(crystal(ConstellationsAS.ARMARA.get())); machine.role(0).setStack(new ItemStack(Items.EMERALD, 2));
        var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
        saved.getCompound(AstralAdvancedMachineBlockEntity.STATE_TAG).remove("operator"); machine.loadWithComponents(saved, helper.getLevel().registryAccess());
        owner.online.remove(owner.player.getUUID());
        var recipe = new RecipeHolder<>(id("ownerless_combination"), new FocalCombineRecipe(2, ColorWrapper.WHITE,
                List.of(Ingredient.of(Items.EMERALD)), List.of(new ItemStack(Items.NETHER_STAR)), Optional.of(ConstellationsAS.ARMARA.get())));
        long energy = machine.getNativeEnergyContainer().getEnergy(); long fee = MekanismUtils.getEnergyPerTick(machine, AstralAdvancedMachineBlockEntity.BASE_ENERGY_PER_TICK);
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(
                hellfirepvp.astralsorcery.common.util.MiscUtil.canSeeSky(helper.getLevel(), machine.getBlockPos().above(), false, false, false), "Waiting for actual nursery sky visibility"))
                .thenExecute(() -> withRecipes(helper, List.of(recipe), () -> atTime(helper, 18000, () -> {
                    helper.assertTrue(machine.operator() == null, "Combination fixture was not ownerless");
                    for (int i = 0; i < 4; i++) direct(machine);
                    helper.assertTrue(machine.stack(0).isEmpty() && owned(machine) == 2 && machine.stack(42).getCount() == 1
                                    && energy - machine.getNativeEnergyContainer().getEnergy() == fee * 4
                                    && DataAS.DOMAIN_AS.getData(helper.getLevel(), DataAS.KEY_FOCAL_POINT_DATA).getNode(machine.getBlockPos()).isEmpty(),
                            "Ownerless combination required a player, consumed a retained crystal, invented a focal point or skipped physical batch costs");
                }))).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void offlineAndOtherDimensionActorsStillCannotAuthorizeWorldFocalReplacement(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            var machine = place(helper, AstralAdvancedMachineKind.FOCAL_TRANSMUTER, owner);
            helper.assertTrue(machine.control(owner.player, AstralAdvancedMachineContainer.MODE) && !machine.isInternalMode(), "Cannot select actual world mode");
            var front = machine.target(); helper.getLevel().setBlockAndUpdate(front, Blocks.STONE.defaultBlockState());
            var recipe = transmute("world_actor_stays_required", 1, List.of(BlockPredicate.matchesBlocks(Blocks.STONE)), Ingredient.of(Items.STONE),
                    List.of(WeightedEntry.wrap(Blocks.GOLD_BLOCK.defaultBlockState(), 1)), true);
            long energy = machine.getNativeEnergyContainer().getEnergy();
            withRecipes(helper, List.of(recipe), () -> {
                owner.online.remove(owner.player.getUUID()); pulse(machine, 1);
                owner.online.put(owner.player.getUUID(), owner.player);
                var nether = helper.getLevel().getServer().getLevel(net.minecraft.world.level.Level.NETHER);
                helper.assertTrue(nether != null, "Missing actual second dimension"); owner.player.setServerLevel(nether);
                try { pulse(machine, 1); }
                finally { owner.player.setServerLevel(owner.level); }
                helper.assertTrue(helper.getLevel().getBlockState(front).is(Blocks.STONE)
                                && machine.getNativeEnergyContainer().getEnergy() == energy && owned(machine) == 0,
                        "Removing internal player dependency also bypassed real world replacement permissions");
            });
        } helper.succeed();
    }

    private static BlockPredicate predicate(GameTestHelper helper, String json) {
        return BlockPredicate.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, helper.getLevel().registryAccess()), JsonParser.parseString(json)).getOrThrow();
    }
    private static RecipeHolder<FocalTransmutationRecipe> transmute(String name, int duration, List<BlockPredicate> predicates,
            Ingredient display, List<WeightedEntry.Wrapper<BlockState>> outputs, boolean focused) {
        return new RecipeHolder<>(id(name), new FocalTransmutationRecipe(duration, ColorWrapper.WHITE, predicates, display, outputs, Optional.empty(), focused));
    }
    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "internal_focal_test/" + path); }
    private static AstralAdvancedMachineBlockEntity place(GameTestHelper helper, AstralAdvancedMachineKind kind, Owner owner) {
        helper.setBlock(MACHINE, Blocks.AIR); helper.setBlock(MACHINE, AstralAdvancedRegistries.block(kind).get());
        var machine = (AstralAdvancedMachineBlockEntity) helper.getBlockEntity(MACHINE); machine.getNativeEnergyContainer().setEnergy(2_000_000);
        machine.setControlType(RedstoneControl.HIGH); machine.rememberOperator(owner.player); return machine;
    }
    private static void direct(AstralAdvancedMachineBlockEntity machine) {
        machine.setControlType(RedstoneControl.DISABLED);
        try { AstralFocalExecution.tick(machine); } finally { machine.setControlType(RedstoneControl.HIGH); machine.onUpdateServer(); }
    }
    private static void pulse(AstralAdvancedMachineBlockEntity machine, float amount) {
        machine.setControlType(RedstoneControl.DISABLED);
        machine.receiveStarlight(machine.server(), new StarlightTransmissionPacket(ConstellationsAS.ARMARA.get(), amount));
        direct(machine);
    }
    private static int owned(AstralAdvancedMachineBlockEntity machine) {
        int result = machine.pendingOutputs().stream().mapToInt(ItemStack::getCount).sum();
        for (int role = 47; role < 47 + machine.kind().outputCount(); role++) result += machine.stack(role).getCount();
        return result;
    }
    private static void unchanged(GameTestHelper helper, AstralAdvancedMachineBlockEntity machine, long energy) {
        helper.assertTrue(machine.stack(58).getCount() == 1 && machine.stack(47).isEmpty() && machine.pendingOutputs().isEmpty()
                        && machine.getNativeEnergyContainer().getEnergy() == energy, "Unsupported or canceled internal focal operation charged input, FE or produced an invented item");
    }
    private static CrystalAttributesComponent attributes() { return CrystalAttributesComponent.empty(10, 20)
            .setAttributeTier(CrystalPropertiesAS.SIZE, 3).setAttributeTier(CrystalPropertiesAS.CUT, 3); }
    private static ItemStack crystal(BaseConstellation constellation) {
        var stack = ItemsAS.ATTUNED_ROCK_CRYSTAL.toStack(); stack.set(DataComponentsAS.CRYSTAL_ATTRIBUTES, attributes());
        stack.set(DataComponentsAS.ATTUNED_CONSTELLATION, new AttunedConstellationComponent(constellation)); return stack;
    }
    private static void clearSky(GameTestHelper helper, AstralAdvancedMachineBlockEntity machine) {
        var pos = machine.getBlockPos(); for (int y = pos.getY() + 1; y < helper.getLevel().getMaxBuildHeight(); y++) helper.getLevel().setBlockAndUpdate(new BlockPos(pos.getX(), y, pos.getZ()), Blocks.AIR.defaultBlockState());
    }
    private static void atTime(GameTestHelper helper, long time, Runnable body) {
        long previous = helper.getLevel().getDayTime(); try { helper.getLevel().setDayTime(time); body.run(); } finally { helper.getLevel().setDayTime(previous); }
    }
    private static void withRecipes(GameTestHelper helper, List<? extends RecipeHolder<?>> recipes, Runnable body) {
        var manager = helper.getLevel().getRecipeManager(); var previous = List.copyOf(manager.getRecipes());
        try { manager.replaceRecipes(List.copyOf(recipes)); body.run(); } finally { manager.replaceRecipes(previous); }
    }
    private static void withListener(BasicInventorySlot slot, Runnable callback, Runnable body) {
        try {
            var field = BasicInventorySlot.class.getDeclaredField("listener"); field.setAccessible(true); var previous = (IContentsListener) field.get(slot);
            field.set(slot, (IContentsListener) () -> { previous.onContentsChanged(); callback.run(); });
            try { body.run(); } finally { field.set(slot, previous); }
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
    private static final class Owner implements AutoCloseable, GameTestListener {
        final ServerPlayer player; final Map<UUID, ServerPlayer> online; final ServerLevel level;
        private boolean closed;
        @SuppressWarnings("unchecked") Owner(GameTestHelper helper) {
            level = helper.getLevel(); var server = level.getServer(); var profile = new GameProfile(UUID.randomUUID(), "InternalFocalLab");
            player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), player, CommonListenerCookie.createInitial(profile, false)) {
                @Override public void send(Packet<?> packet) { } @Override public void send(Packet<?> packet, PacketSendListener listener) { }
            };
            try { var field = net.minecraft.server.players.PlayerList.class.getDeclaredField("playersByUUID"); field.setAccessible(true); online = (Map<UUID, ServerPlayer>) field.get(server.getPlayerList()); online.put(player.getUUID(), player); }
            catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
            var pos = helper.absolutePos(MACHINE); player.setPos(pos.getX() + .5, pos.getY() + .5, pos.getZ() + 2); level.addNewPlayer(player);
            helper.testInfo.addListener(this);
        }
        @Override public void close() { if (!closed) { closed = true; online.remove(player.getUUID(), player); level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED); } }
        @Override public void testStructureLoaded(GameTestInfo test) { }
        @Override public void testPassed(GameTestInfo test, GameTestRunner runner) { close(); }
        @Override public void testFailed(GameTestInfo test, GameTestRunner runner) { close(); }
        @Override public void testAddedForRerun(GameTestInfo previous, GameTestInfo retry, GameTestRunner runner) { close(); }
    }
}
