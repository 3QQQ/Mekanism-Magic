package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.MekanismMagic;
import com.mojang.authlib.GameProfile;
import hellfirepvp.astralsorcery.common.component.AttunedConstellationComponent;
import hellfirepvp.astralsorcery.common.constellation.BaseConstellation;
import hellfirepvp.astralsorcery.common.focal.node.BasicFocalPointNode;
import hellfirepvp.astralsorcery.common.ingredient.IngredientBridge;
import hellfirepvp.astralsorcery.common.lib.*;
import hellfirepvp.astralsorcery.common.lumen.ILumenHandler;
import hellfirepvp.astralsorcery.common.recipe.altar.ActiveAltarRecipe;
import hellfirepvp.astralsorcery.common.recipe.altar.AltarRecipe;
import hellfirepvp.astralsorcery.common.recipe.altar.AltarRecipeGrid;
import hellfirepvp.astralsorcery.common.recipe.altar.output.*;
import hellfirepvp.astralsorcery.common.recipe.focal.drop.FocalCombineRecipe;
import hellfirepvp.astralsorcery.common.recipe.focal.place.FocalTransmutationRecipe;
import hellfirepvp.astralsorcery.common.starlight.transmission.StarlightTransmissionPacket;
import hellfirepvp.astralsorcery.common.tile.TileAltar;
import hellfirepvp.astralsorcery.common.util.data.ColorWrapper;
import hellfirepvp.astralsorcery.common.util.data.ColumnPos;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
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
import net.minecraft.world.level.levelgen.blockpredicates.BlockPredicate;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AstralAltarFocalGameTests {
    private static final BlockPos MACHINE = new BlockPos(2, 2, 2);
    private AstralAltarFocalGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void nativeAltarRecipesKeepExecutableModifiersAfterMachineRetirement(GameTestHelper helper) {
        var recipes = helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeTypesAS.ALTAR_CRAFTING_TYPE.get());
        long nativeCount = recipes.stream().filter(holder -> holder.id().getNamespace().equals("astralsorcery")).count();
        helper.assertTrue(nativeCount >= 94, "Expected all 94 native AS.51 altar recipes, found " + nativeCount);
        for (var holder : recipes) {
            var id = holder.id();
            helper.assertFalse(id.getNamespace().equals(MekanismMagic.MOD_ID)
                            && com.example.mekanismmagic.item.MagicCreativeTabOrder.isRetiredMachine(id.getPath()),
                    "A retired machine can still be crafted at an altar: " + id);
            helper.assertTrue(AstralAltarExecution.supported(holder.value()), "Unsupported real native altar definition " + id);
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void allFourRealAltarKindsEnforceExactMainAndRelayPositionsAndPayTheirOwnGrid(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            for (int tier = 0; tier < 4; tier++) {
                var kind = AstralAdvancedMachineKind.values()[tier]; var machine = place(helper, kind, owner.player);
                var grid = AltarRecipeGrid.create(Map.of('E', IngredientBridge.of(Ingredient.of(Items.EMERALD))), List.of(" E ", "   ", "   "), List.of("E    ", "     ", "     ", "     ", "     "));
                var holder = recipe("tier_" + tier, kind.altarType(), grid, List.of(), List.of(), List.of(), Set.of(), false, List.of());
                withRecipes(helper, List.of(holder), () -> {
                    machine.role(1).setStack(new ItemStack(Items.EMERALD, 2)); machine.role(9).setStack(new ItemStack(Items.EMERALD, 2)); machine.role(0).setStack(new ItemStack(Items.DIRT)); arm(machine);
                    AstralAltarExecution.tick(machine); helper.assertTrue(!machine.process().contains("altar_recipe"), "Extra material in an empty grid position was silently ignored " + kind);
                    machine.role(0).setEmpty(); arm(machine); for (int i = 0; i < 20; i++) AstralAltarExecution.tick(machine);
                    helper.assertTrue(machine.stack(1).getCount() == 1 && machine.stack(9).getCount() == 1 && paid(machine, Items.DIAMOND) == 1,
                            "Altar main/relay were not each paid exactly once " + kind);
                    var active = ActiveAltarRecipe.of(holder, owner.player.getUUID(), Direction.NORTH); for (int i = 0; i < 20; i++) active.tick(helper.getLevel());
                    helper.assertTrue(active.getProgressTick() == 20 && active.isFinished(helper.getLevel()), "Actual native activity duration differs from the machine");
                });
            }
        } helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void tenCountedAdditionalGroupsAndFiveFluidBillsArePaidOnceAcrossSaveAndStarWait(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            var machine = place(helper, AstralAdvancedMachineKind.RADIANCE_ALTAR_ASSEMBLER, owner.player);
            var extras = new ArrayList<SizedIngredient>(); for (int i = 0; i < 10; i++) extras.add(new SizedIngredient(Ingredient.of(Items.EMERALD), 2));
            // Native iridescent tools have five bills of the SAME fluid, not five physical fluid types.
            var fluids = List.of(new FluidStack(Fluids.WATER, 250), new FluidStack(Fluids.WATER, 250), new FluidStack(Fluids.WATER, 250), new FluidStack(Fluids.WATER, 250), new FluidStack(Fluids.WATER, 250));
            var holder = recipe("typed_escrow", machine.kind().altarType(), simpleGrid(), extras, fluids,
                    List.of(LumenAS.AEVITAS.stack(150), LumenAS.ARMARA.stack(100)), Set.of(ConstellationsAS.ARMARA.get()), false, List.of());
            withRecipes(helper, List.of(holder), () -> {
                machine.role(0).setStack(new ItemStack(Items.EMERALD)); for (int role : new int[]{34,35,36,37,38,39,40,41,56,57}) machine.role(role).setStack(new ItemStack(Items.EMERALD, 2));
                machine.tank(0).setStack(new FluidStack(Fluids.WATER, 1250)); machine.lumen().fill(LumenAS.AEVITAS.stack(150), ILumenHandler.Action.EXECUTE); machine.lumen().fill(LumenAS.ARMARA.stack(100), ILumenHandler.Action.EXECUTE); arm(machine);
                for (int i = 0; i < 50; i++) AstralAltarExecution.tick(machine);
                helper.assertTrue(machine.process().getList("altar_paid_extra", 10).size() == 10 && machine.tank(0).isEmpty()
                        && machine.lumen().amount(LumenAS.AEVITAS.get()) == 50 && machine.lumen().amount(LumenAS.ARMARA.get()) == 100, "Counted groups or native 250/100 phased absorption were changed");
                var saved = machine.saveWithFullMetadata(helper.getLevel().registryAccess()); machine.loadWithComponents(saved, helper.getLevel().registryAccess());
                for (int i = 0; i < 90; i++) AstralAltarExecution.tick(machine);
                helper.assertTrue(machine.process().getInt("altar_progress") == 0 && machine.lumen().getContainedLumen().isEmpty() && machine.tank(0).isEmpty(), "Waiting for actual star packets advanced work or recharged saved escrow");
                machine.receiveStarlight(helper.getLevel(), new StarlightTransmissionPacket(ConstellationsAS.ARMARA.get(), .25F));
                for (int i = 0; i < 20; i++) AstralAltarExecution.tick(machine);
                helper.assertTrue(machine.stack(0).isEmpty() && paid(machine, Items.DIAMOND) == 1 && !machine.process().contains("altar_paid_extra"), "Previously paid escrow did not complete exactly once after true star input");
            });
        } helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void realMaterialEpochResetsWithdrawAndReplaceButActualLoadKeepsNormalProgress(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            var machine = place(helper, AstralAdvancedMachineKind.ILLUMINATION_ALTAR_ASSEMBLER, owner.player); var holder = recipe("epoch", machine.kind().altarType(), simpleGrid(), List.of(), List.of(), List.of(), Set.of(), false, List.of());
            withRecipes(helper, List.of(holder), () -> {
                machine.role(0).setStack(new ItemStack(Items.EMERALD)); arm(machine); for (int i = 0; i < 7; i++) AstralAltarExecution.tick(machine);
                var saved = machine.saveWithFullMetadata(helper.getLevel().registryAccess()); machine.loadWithComponents(saved, helper.getLevel().registryAccess()); AstralAltarExecution.tick(machine);
                helper.assertTrue(machine.process().getInt("altar_progress") == 8, "Legitimate NBT load discarded paid/unpaid saved progress");
                ItemStack same = machine.stack(0); machine.role(0).setEmpty(); machine.role(0).setStack(same); AstralAltarExecution.tick(machine);
                helper.assertTrue(machine.process().getInt("altar_progress") == 1, "Withdraw and replace of the identical stack resumed stale work");
            });
        } helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void orderedDynamicComponentsAndInPlaceUpgradeKeepInventoryEnergyAndPaidEndTicket(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            var machine = place(helper, AstralAdvancedMachineKind.ILLUMINATION_ALTAR_ASSEMBLER, owner.player);
            var copied = recipe("component_copy", machine.kind().altarType(), simpleGrid(), List.of(), List.of(), List.of(), Set.of(), false,
                    List.of(AltarOutputCopyDataComponents.ofAll(AltarOutputReplaceWithInput.SlotType.ALTAR_GRID, 0)));
            withRecipes(helper, List.of(copied), () -> {
                var input = new ItemStack(Items.EMERALD); input.set(DataComponents.CUSTOM_NAME, Component.literal("Actual component payload")); machine.role(0).setStack(input); arm(machine);
                for (int i = 0; i < 20; i++) AstralAltarExecution.tick(machine);
                helper.assertTrue(machine.pendingOutputs().getFirst().getHoverName().equals(input.getHoverName()) && machine.stack(0).isEmpty(), "Native ordered component modifier used a JEI template rather than real input");
            });
            var upgrade = place(helper, AstralAdvancedMachineKind.ILLUMINATION_ALTAR_ASSEMBLER, owner.player);
            var holder = recipe("upgrade", upgrade.kind().altarType(), simpleGrid(), List.of(), List.of(), List.of(), Set.of(), false,
                    List.of(AltarOutputSetBlock.builder().add(BlocksAS.ALTAR_RESONANCE).build()));
            withRecipes(helper, List.of(holder), () -> {
                upgrade.role(0).setStack(new ItemStack(Items.EMERALD, 2)); upgrade.role(42).setStack(ItemsAS.ATTUNED_ROCK_CRYSTAL.toStack()); upgrade.role(56).setStack(new ItemStack(Items.STICK, 37)); arm(upgrade);
                long beforeEnergy = upgrade.getNativeEnergyContainer().getEnergy(); for (int i = 0; i < 20 && upgrade.live(); i++) AstralAltarExecution.tick(upgrade);
                var restored = (AstralAdvancedMachineBlockEntity)helper.getLevel().getBlockEntity(helper.absolutePos(MACHINE));
                helper.assertTrue(restored.kind() == AstralAdvancedMachineKind.RESONANCE_ALTAR_ASSEMBLER && restored.stack(0).getCount() == 1
                        && restored.stack(56).getCount() == 37 && !restored.stack(42).isEmpty() && restored.getNativeEnergyContainer().getEnergy() == beforeEnergy - 4000,
                        "Real in-place native altar upgrade replaced itself with a native altar or lost inventory/energy");
                helper.assertTrue(restored.process().contains("altar_end"), "Paid End ticket was cleared before the real replacement restored it");
                AstralAltarExecution.finishEvents(restored); helper.assertTrue(!restored.process().contains("altar_end"), "Restored upgrade repeated or failed its paid completion");
            });
        } helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void nativeCancelableAltarStartCannotBillAndSameIdChangedDefinitionCannotReuseEscrow(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            var machine = place(helper, AstralAdvancedMachineKind.ILLUMINATION_ALTAR_ASSEMBLER, owner.player); var holder = recipe("cancel", machine.kind().altarType(), simpleGrid(), List.of(), List.of(), List.of(), Set.of(), false, List.of());
            withRecipes(helper, List.of(holder), () -> {
                machine.role(0).setStack(new ItemStack(Items.EMERALD)); arm(machine); long energy = machine.getNativeEnergyContainer().getEnergy(); AtomicInteger calls = new AtomicInteger();
                Consumer<hellfirepvp.astralsorcery.common.event.RecipeEvent.Altar.Start> cancel = event -> { if (event.getRecipe().id().equals(holder.id())) { calls.incrementAndGet(); event.setCanceled(true); } };
                NeoForge.EVENT_BUS.addListener(cancel); try { AstralAltarExecution.tick(machine); } finally { NeoForge.EVENT_BUS.unregister(cancel); }
                helper.assertTrue(calls.get() == 1 && machine.getNativeEnergyContainer().getEnergy() == energy && !machine.process().contains("altar_recipe"), "Canceled native Start billed work or persisted a fake recipe");
                for (int i = 0; i < 7; i++) AstralAltarExecution.tick(machine);
                var changed = new RecipeHolder<>(holder.id(), new AltarRecipe(holder.value().getRequiredType(), simpleGrid(), List.of(new ItemStack(Items.NETHER_STAR)), Optional.empty(), 0, 20, false, false, Set.of(), List.of(), List.of(), List.of(), Set.of(), List.of()));
                helper.getLevel().getRecipeManager().replaceRecipes(List.of(changed)); AstralAltarExecution.tick(machine);
                helper.assertTrue(!machine.process().contains("altar_recipe") && paid(machine, Items.NETHER_STAR) == 0 && machine.stack(0).getCount() == 1, "Same-id recipe replacement retained old progress/output");
            });
        } helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void actualFocalPointAndIntegralMultiInputAllocationAreRequiredForCombination(GameTestHelper helper) {
        long oldTime = helper.getLevel().getDayTime(); helper.getLevel().setDayTime(18000);
        try (var owner = new Owner(helper)) {
            var machine = place(helper, AstralAdvancedMachineKind.FOCAL_COMBINER, owner.player); clearSky(helper);
            var holder = new RecipeHolder<>(id("combine"), new FocalCombineRecipe(3, ColorWrapper.WHITE,
                    List.of(Ingredient.of(Items.EMERALD, Items.DIAMOND), Ingredient.of(Items.EMERALD), Ingredient.of(Items.EMERALD)), List.of(new ItemStack(Items.NETHER_STAR)), Optional.of(ConstellationsAS.ARMARA.get())));
            withRecipes(helper, List.of(holder), () -> {
                machine.role(0).setStack(new ItemStack(Items.EMERALD, 2)); machine.role(1).setStack(new ItemStack(Items.DIAMOND));
                var data = DataAS.DOMAIN_AS.getData(helper.getLevel(), DataAS.KEY_FOCAL_POINT_DATA); var prior = data.getNode(machine.getBlockPos()); prior.ifPresent(data::removeNode);
                var node = new BasicFocalPointNode(ColumnPos.of(machine.getBlockPos()), ConstellationsAS.ARMARA.get());
                try {
                    helper.assertTrue(AstralFocalExecution.planCombination(machine).isEmpty(), "Invented a focal point from a JEI constellation"); data.addNode(node);
                    helper.assertTrue(AstralFocalExecution.hasEligibleFocus(machine, ConstellationsAS.ARMARA.get()), "Real native focal column was rejected");
                    var plan = AstralFocalExecution.planCombination(machine).orElseThrow(); helper.assertTrue(plan.debit()[0] == 2 && plan.debit()[1] == 1, "Overlapping ingredient groups spent the same emerald twice");
                    for (int i = 0; i < 3; i++) AstralFocalExecution.tick(machine);
                    helper.assertTrue(machine.stack(0).isEmpty() && machine.stack(1).isEmpty() && paid(machine, Items.NETHER_STAR) == 1, "Real focal combination failed exact quantities/duration");
                } finally { data.removeNode(node); prior.ifPresent(data::addNode); }
            });
        } finally { helper.getLevel().setDayTime(oldTime); } helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void nativeFluidIngredientReturnsItsActualContainerInsteadOfConsumingASecondTankBill(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            var machine = place(helper, AstralAdvancedMachineKind.ILLUMINATION_ALTAR_ASSEMBLER, owner.player);
            var bridge = IngredientBridge.of(new net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient(net.neoforged.neoforge.fluids.crafting.FluidIngredient.of(Fluids.WATER), 1000));
            var grid = AltarRecipeGrid.create(Map.of('W', bridge), List.of("W  ", "   ", "   "), emptyRelay());
            var holder = recipe("real_fluid_container", machine.kind().altarType(), grid, List.of(), List.of(), List.of(), Set.of(), false, List.of());
            withRecipes(helper, List.of(holder), () -> {
                machine.role(0).setStack(new ItemStack(Items.WATER_BUCKET)); arm(machine); for (int i = 0; i < 20; i++) AstralAltarExecution.tick(machine);
                helper.assertTrue(machine.stack(0).is(Items.BUCKET) && machine.stack(0).getCount() == 1 && paid(machine, Items.DIAMOND) == 1
                        && machine.tank(0).isEmpty(), "Native IngredientBridge did not return its real emptied container, or billed an unrelated tank");
            });
        } helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void nightFocusShatterAndNativeChainRetainTheirActualRules(GameTestHelper helper) {
        long oldTime = helper.getLevel().getDayTime();
        try (var owner = new Owner(helper)) {
            var machine = place(helper, AstralAdvancedMachineKind.RADIANCE_ALTAR_ASSEMBLER, owner.player);
            var focused = new RecipeHolder<>(id("night_focus"), new AltarRecipe(machine.kind().altarType(), simpleGrid(), List.of(new ItemStack(Items.DIAMOND)),
                    Optional.of(ConstellationsAS.ARMARA.get()), 1, 20, true, true, Set.of(), List.of(), List.of(), List.of(), Set.of(), List.of()));
            withRecipes(helper, List.of(focused), () -> {
                machine.role(0).setStack(new ItemStack(Items.EMERALD, 2)); var focus = ItemsAS.ATTUNED_ROCK_CRYSTAL.toStack();
                focus.set(DataComponentsAS.ATTUNED_CONSTELLATION, new AttunedConstellationComponent(ConstellationsAS.ARMARA.get())); machine.role(42).setStack(focus); arm(machine);
                helper.getLevel().setDayTime(6000); AstralAltarExecution.tick(machine); helper.assertTrue(!machine.process().contains("altar_recipe"), "Only-night native recipe worked in daytime");
                helper.getLevel().setDayTime(18000); arm(machine); for (int i = 0; i < 20; i++) AstralAltarExecution.tick(machine);
                helper.assertTrue(machine.stack(42).isEmpty() && machine.stack(0).getCount() == 1 && paid(machine, Items.DIAMOND) == 1
                        && !machine.process().contains("altar_recipe"), "Guaranteed native focus shatter was ignored or an invalid chain was retained");
            });
            var chain = place(helper, AstralAdvancedMachineKind.RADIANCE_ALTAR_ASSEMBLER, owner.player);
            var holder = recipe("chain_escrow", chain.kind().altarType(), simpleGrid(), List.of(), List.of(new FluidStack(Fluids.WATER, 250)), List.of(LumenAS.AEVITAS.stack(100)), Set.of(), true, List.of());
            withRecipes(helper, List.of(holder), () -> {
                chain.role(0).setStack(new ItemStack(Items.EMERALD, 3)); chain.tank(0).setStack(new FluidStack(Fluids.WATER, 250)); chain.lumen().fill(LumenAS.AEVITAS.stack(100), ILumenHandler.Action.EXECUTE); arm(chain);
                for (int i = 0; i < 59; i++) AstralAltarExecution.tick(chain);
                helper.assertTrue(paid(chain, Items.DIAMOND) == 1 && chain.process().getInt("altar_progress") >= 20 && chain.process().contains("altar_recipe"), "Native may_chain was reset to a fresh duration");
                chain.onUpdateServer(); helper.assertTrue(paid(chain, Items.DIAMOND) == 2 && chain.stack(0).getCount() == 1 && chain.tank(0).isEmpty()
                        && chain.lumen().getContainedLumen().isEmpty(), "Native chain repaid already absorbed lumen/fluid or duplicated its main input");
            });
        } finally { helper.getLevel().setDayTime(oldTime); } helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void focusedTransmutationUsesActualWorldPredicateNotDisplayAndCountsPacketsNotTheirAmount(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            var machine = place(helper, AstralAdvancedMachineKind.FOCAL_TRANSMUTER, owner.player); var target = machine.target(); helper.getLevel().setBlockAndUpdate(target, Blocks.STONE.defaultBlockState());
            var holder = new RecipeHolder<>(id("transmute"), new FocalTransmutationRecipe(2, ColorWrapper.WHITE,
                    List.of(BlockPredicate.matchesBlocks(Blocks.STONE)), Ingredient.of(Items.DIRT), List.of(WeightedEntry.wrap(Blocks.GOLD_BLOCK.defaultBlockState(), 1)), Optional.of(ConstellationsAS.ARMARA.get()), true));
            withRecipes(helper, List.of(holder), () -> {
                machine.receiveStarlight(helper.getLevel(), new StarlightTransmissionPacket(ConstellationsAS.ARMARA.get(), 9000)); AstralFocalExecution.tick(machine);
                helper.assertTrue(machine.process().getInt("focal_progress") == 1 && helper.getLevel().getBlockState(target).is(Blocks.STONE), "Packet amount became progress or display dirt replaced true stone predicate");
                // The actual shared receiver accumulates packets until its end-of-server-tick clear.
                var saved = machine.saveWithFullMetadata(helper.getLevel().registryAccess()); machine.loadWithComponents(saved, helper.getLevel().registryAccess());
                machine.receiveStarlight(helper.getLevel(), new StarlightTransmissionPacket(ConstellationsAS.ARMARA.get(), .1F)); AstralFocalExecution.tick(machine);
                helper.assertTrue(helper.getLevel().getBlockState(target).is(Blocks.GOLD_BLOCK) && !machine.process().contains("focal_world_receipt"), "Saved paid weighted world operation failed or repeated");
            });
        } helper.succeed();
    }

    private static List<String> emptyRelay() { return List.of("     ", "     ", "     ", "     ", "     "); }
    private static AltarRecipeGrid simpleGrid() { return AltarRecipeGrid.create(Map.of('E', IngredientBridge.of(Ingredient.of(Items.EMERALD))), List.of("E  ", "   ", "   "), emptyRelay()); }
    private static RecipeHolder<AltarRecipe> recipe(String name, TileAltar.AltarType tier, AltarRecipeGrid grid, List<SizedIngredient> extra, List<FluidStack> fluids,
                                                   List<hellfirepvp.astralsorcery.common.lumen.LumenStack> lumen, Set<BaseConstellation> stars, boolean chain, List<AltarRecipeOutputModifier> modifiers) {
        return new RecipeHolder<>(id(name), new AltarRecipe(tier, grid, List.of(new ItemStack(Items.DIAMOND)), Optional.empty(), 0, 20, false, chain, stars, lumen, fluids, extra, Set.of(), modifiers));
    }
    private static void arm(AstralAdvancedMachineBlockEntity machine) { var state = machine.process().copy(); state.putBoolean("armed", true); machine.state(state); }
    private static int paid(AstralAdvancedMachineBlockEntity machine, net.minecraft.world.item.Item item) { int count = machine.pendingOutputs().stream().filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
        for (int i = 47; i < 47 + machine.kind().outputCount(); i++) if (machine.stack(i).is(item)) count += machine.stack(i).getCount(); return count; }
    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath("mekanism_magic", "altar_focal_test_" + path); }
    private static void withRecipes(GameTestHelper helper, List<? extends RecipeHolder<?>> recipes, Runnable body) { var mgr = helper.getLevel().getRecipeManager(); var before = List.copyOf(mgr.getRecipes());
        try { mgr.replaceRecipes(List.copyOf(recipes)); body.run(); } finally { mgr.replaceRecipes(before); } }
    private static AstralAdvancedMachineBlockEntity place(GameTestHelper helper, AstralAdvancedMachineKind kind, ServerPlayer owner) {
        helper.setBlock(MACHINE, Blocks.AIR); helper.setBlock(MACHINE, AstralAdvancedRegistries.block(kind).get()); var machine = (AstralAdvancedMachineBlockEntity)helper.getBlockEntity(MACHINE);
        // These are world-target/native-node oracles, independent of the new machine's internal default.
        if (kind.family == AstralAdvancedMachineKind.Family.TRANSMUTATION || kind.family == AstralAdvancedMachineKind.Family.COMBINATION) {
            var state = machine.process().copy(); state.putBoolean("internal_mode", false); machine.state(state);
        }
        machine.getNativeEnergyContainer().setEnergy(2_000_000); machine.setControlType(RedstoneControl.DISABLED); machine.rememberOperator(owner); return machine;
    }
    private static void clearSky(GameTestHelper helper) { var pos = helper.absolutePos(MACHINE); for (int y = pos.getY() + 1; y < helper.getLevel().getMaxBuildHeight(); y++) helper.getLevel().setBlockAndUpdate(new BlockPos(pos.getX(), y, pos.getZ()), Blocks.AIR.defaultBlockState()); }
    private static final class Owner implements AutoCloseable {
        final ServerPlayer player; final Map<UUID, ServerPlayer> online; final net.minecraft.server.level.ServerLevel level;
        @SuppressWarnings("unchecked") Owner(GameTestHelper helper) {
            level = helper.getLevel(); var server = level.getServer(); var profile = new GameProfile(UUID.randomUUID(), "AltarFocalLab"); player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), player, CommonListenerCookie.createInitial(profile, false)) {
                @Override public void send(Packet<?> packet) { } @Override public void send(Packet<?> packet, PacketSendListener listener) { }
            };
            try { var field = net.minecraft.server.players.PlayerList.class.getDeclaredField("playersByUUID"); field.setAccessible(true); online = (Map<UUID, ServerPlayer>)field.get(server.getPlayerList()); online.put(player.getUUID(), player); }
            catch (ReflectiveOperationException error) { throw new AssertionError(error); }
            var pos = helper.absolutePos(MACHINE); player.setPos(pos.getX() + .5, pos.getY() + .5, pos.getZ() + 2); level.addNewPlayer(player);
        }
        @Override public void close() { online.remove(player.getUUID(), player); level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED); }
    }
}
