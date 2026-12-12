package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.common.resource.LumenResources;
import hellfirepvp.astralsorcery.common.component.ConstellationPaperComponent;
import hellfirepvp.astralsorcery.common.constellation.level.LevelSkyHandler;
import hellfirepvp.astralsorcery.common.event.RecipeEvent;
import hellfirepvp.astralsorcery.common.ingredient.IngredientBridge;
import hellfirepvp.astralsorcery.common.lib.BlocksAS;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.FluidsAS;
import hellfirepvp.astralsorcery.common.lib.ItemsAS;
import hellfirepvp.astralsorcery.common.lib.RegistriesAS;
import hellfirepvp.astralsorcery.common.lumen.ILumenHandler;
import hellfirepvp.astralsorcery.common.recipe.altar.AltarRecipe;
import hellfirepvp.astralsorcery.common.recipe.altar.AltarRecipeGrid;
import hellfirepvp.astralsorcery.common.recipe.altar.output.AltarOutputSetBlock;
import hellfirepvp.astralsorcery.common.recipe.altar.output.AltarOutputUpdateResearchTier;
import hellfirepvp.astralsorcery.common.recipe.altar.output.AltarRecipeOutputModifier;
import hellfirepvp.astralsorcery.common.recipe.lumen.LumenGenerationRecipe;
import hellfirepvp.astralsorcery.common.research.ResearchManager;
import hellfirepvp.astralsorcery.common.research.ResearchTier;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AstralOfflineAltarRewardGameTests {
    private static final BlockPos MACHINE = new BlockPos(2, 2, 2);
    private AstralOfflineAltarRewardGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void aRealDeferredNotificationReloadEndsTheOldHostTickBeforeItCanDeliverOrWorkTheReplacementState(GameTestHelper helper) {
        try (var owner = new AstralUnattendedExecutionGameTests.Owner(helper)) {
            var machine = place(helper, AstralAdvancedMachineKind.ILLUMINATION_ALTAR_ASSEMBLER);
            machine.role(0).setStack(new ItemStack(Items.EMERALD, 2));
            helper.assertTrue(machine.control(owner.player, AstralAdvancedMachineContainer.START), "Could not authorize the replacement-state fixture");
            machine.setControlType(RedstoneControl.DISABLED);
            var next = machine.process().copy(); AstralDeferredEvents.queueChiselBreak(machine, next, ItemsAS.CHISEL.toStack());
            helper.assertTrue(machine.commit(Map.of(0, new ItemStack(Items.EMERALD)), List.of(new ItemStack(Items.DIAMOND)), Map.of(), Map.of(), Map.of(), next),
                    "Could not reserve an actually debited material/result and deferred notification");
            var restored = new AtomicReference<CompoundTag>(); var energyAtReload = new AtomicLong(); var callbacks = new AtomicInteger();
            Consumer<PlayerDestroyItemEvent> listener = event -> {
                if (event.getEntity() != owner.player) return;
                callbacks.incrementAndGet();
                if (restored.get() == null) {
                    var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess()); restored.set(saved); energyAtReload.set(machine.getNativeEnergyContainer().getEnergy());
                    machine.loadWithComponents(saved.copy(), helper.getLevel().registryAccess());
                }
            };
            NeoForge.EVENT_BUS.addListener(listener);
            try {
                withRecipes(helper, recipe("callback_reload", machine, List.of()), machine::onUpdateServer);
                helper.assertTrue(restored.get() != null && callbacks.get() == 1 && machine.stack(0).getCount() == 1
                                && machine.stack(47).isEmpty() && machine.pendingOutputs().size() == 1
                                && !machine.process().contains("altar_recipe") && machine.getNativeEnergyContainer().getEnergy() == energyAtReload.get(),
                        "The stale host tick continued delivery or charged/started new work after its deferred event reloaded the same instance");
                machine.setControlType(RedstoneControl.HIGH); machine.onUpdateServer(); machine.onUpdateServer();
                helper.assertTrue(callbacks.get() == 1 && paid(machine) == 1 && machine.pendingOutputs().isEmpty() && machine.stack(0).getCount() == 1,
                        "The replacement state lost its paid output or replayed a notification on the next update");
            } finally { NeoForge.EVENT_BUS.unregister(listener); }
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void oneHundredDistinctOptionalObservationsMergeToBoundedOriginalRecipientQueues(GameTestHelper helper) {
        try (var owner = new AstralUnattendedExecutionGameTests.Owner(helper); var visitor = new AstralUnattendedExecutionGameTests.Owner(helper)) {
            var machine = place(helper, AstralAdvancedMachineKind.STARMETAL_CHISELING_WORKBENCH); machine.rememberOperator(owner.player);
            var constellation = RegistriesAS.REGISTRY_CONSTELLATIONS.keySet().iterator().next();
            var next = machine.process().copy();
            for (int index = 0; index < 100; index++) {
                var tool = ItemsAS.CHISEL.toStack(); tool.set(DataComponents.CUSTOM_NAME, Component.literal("Actual mechanical tool " + index));
                AstralDeferredEvents.queueChiselBreak(machine, next, tool); AstralDeferredEvents.queueChiselDurability(machine, next, tool, index);
                var result = ItemsAS.ATTUNED_ROCK_CRYSTAL.toStack(); result.set(DataComponents.CUSTOM_NAME, Component.literal("Actual attuned output " + index));
                AstralDeferredEvents.queueAttunement(machine, next, constellation, result);
            }
            machine.state(next); owner.online.remove(owner.player.getUUID(), owner.player); machine.rememberOperator(visitor.player);
            var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess()); machine.loadWithComponents(saved.copy(), helper.getLevel().registryAccess());
            AstralDeferredEvents.flush(machine);
            for (String key : List.of(AstralDeferredEvents.TOOL_BREAK_REWARDS, AstralDeferredEvents.TOOL_DURABILITY_REWARDS, AstralDeferredEvents.ATTUNEMENT_REWARDS)) {
                var rewards = machine.process().getList(key, 10);
                helper.assertTrue(rewards.size() == 1 && rewards.getCompound(0).getUUID("actor").equals(owner.player.getUUID()), "Offline optional observations grew with each stroke/component or transferred to the visitor: " + key);
            }
            helper.assertTrue(machine.process().getList(AstralDeferredEvents.TOOL_DURABILITY_REWARDS, 10).getCompound(0).getInt("damage") == 99,
                    "Merged notification did not retain the latest actual tool observation");
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void allFourAltarsPayTwoBatchesWithOwnerOfflineThenInAnotherRealDimension(GameTestHelper helper) {
        try (var owner = new AstralUnattendedExecutionGameTests.Owner(helper)) {
            var other = helper.getLevel().getServer().getLevel(Level.NETHER);
            helper.assertTrue(other != null, "Missing real second dimension");
            for (int tier = 0; tier < 4; tier++) {
                var machine = place(helper, AstralAdvancedMachineKind.values()[tier]);
                owner.near(machine); machine.role(0).setStack(new ItemStack(Items.EMERALD, 2));
                helper.assertTrue(machine.control(owner.player, AstralAdvancedMachineContainer.START), "Real initial START was refused");
                var recipe = recipe("two_batches_" + tier, machine, List.of());
                var ends = new AtomicInteger();
                Consumer<RecipeEvent.Altar.End> listener = event -> {
                    if (event.getRecipe().id().equals(recipe.id())) {
                        helper.assertTrue(event.getActiveRecipe().getPlayerUUID().equals(owner.player.getUUID()), "Offline native End invented or transferred its actor"); ends.incrementAndGet();
                    }
                };
                NeoForge.EVENT_BUS.addListener(listener);
                try {
                    withRecipes(helper, recipe, () -> {
                        owner.online.remove(owner.player.getUUID(), owner.player);
                        helper.assertTrue(machine.operator() == null, "Historical UUID became a live player");
                        work(machine, 20); flushOutputs(machine);
                        var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess()); machine.loadWithComponents(saved.copy(), helper.getLevel().registryAccess());
                        owner.online.put(owner.player.getUUID(), owner.player); owner.player.setServerLevel(other);
                        helper.assertTrue(machine.operator() == null && !machine.canUse(owner.player), "Offline automation relaxed world/menu actor rules");
                        work(machine, 20);
                        helper.assertTrue(ends.get() == 2 && machine.stack(0).isEmpty() && paid(machine) == 2
                                        && !machine.process().contains("altar_end") && machine.process().getBoolean("armed"),
                                "Offline/cross-dimension production lost costs, End settlement, continuous intent or the next batch");
                    });
                } finally { owner.player.setServerLevel(owner.level); owner.online.put(owner.player.getUUID(), owner.player); NeoForge.EVENT_BUS.unregister(listener); }
            }
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void paidResearchMergesAcrossOfflineBatchesAndReloadAndOnlyTheOriginalPersonReceivesItAcrossDimensions(GameTestHelper helper) {
        try (var owner = new AstralUnattendedExecutionGameTests.Owner(helper); var visitor = new AstralUnattendedExecutionGameTests.Owner(helper);
             var profiles = new AstralUnattendedExecutionGameTests.ProfileServices(helper, List.of(owner.player.getGameProfile(), visitor.player.getGameProfile()))) {
            var machine = place(helper, AstralAdvancedMachineKind.RADIANCE_ALTAR_ASSEMBLER);
            var original = ResearchManager.getProgress(owner.player, LogicalSide.SERVER); var visiting = ResearchManager.getProgress(visitor.player, LogicalSide.SERVER);
            var highest = Arrays.stream(ResearchTier.values()).reduce((a, b) -> b.isThisLater(a) ? b : a).orElseThrow();
            var lower = Arrays.stream(ResearchTier.values()).filter(tier -> tier.isThisLater(original.getTierReached()) && highest.isThisLater(tier)).findFirst().orElse(highest);
            helper.assertTrue(original.isValid() && highest.isThisLater(original.getTierReached()), "Fresh legitimate research identity is not usable");
            machine.role(0).setStack(new ItemStack(Items.EMERALD, 2));
            helper.assertTrue(machine.control(owner.player, AstralAdvancedMachineContainer.START), "Cannot authorize research fixture");
            owner.online.remove(owner.player.getUUID(), owner.player);
            withRecipes(helper, recipe("lower_research", machine, List.of(AltarOutputUpdateResearchTier.create(lower))), () -> work(machine, 20)); flushOutputs(machine);
            withRecipes(helper, recipe("higher_research", machine, List.of(AltarOutputUpdateResearchTier.create(highest))), () -> work(machine, 20));
            helper.assertTrue(paid(machine) == 2 && !machine.process().contains("altar_end")
                            && machine.process().getList(AstralDeferredEvents.RESEARCH_REWARDS, 10).size() == 1
                            && !original.getTierReached().equals(highest),
                    "Paid personal research blocked manufacture, was lost/duplicated, or changed an offline player's progress");
            var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
            saved.getCompound(AstralAdvancedMachineBlockEntity.STATE_TAG).putUUID("operator", visitor.player.getUUID());
            machine.loadWithComponents(saved.copy(), helper.getLevel().registryAccess()); machine.loadWithComponents(saved.copy(), helper.getLevel().registryAccess());
            AstralDeferredEvents.flush(machine);
            helper.assertTrue(machine.process().getList(AstralDeferredEvents.RESEARCH_REWARDS, 10).size() == 1 && !visiting.getTierReached().equals(highest), "A later GUI binding stole or discarded offline paid research");
            var other = helper.getLevel().getServer().getLevel(Level.NETHER); helper.assertTrue(other != null, "Missing real second dimension");
            owner.online.put(owner.player.getUUID(), owner.player); owner.player.setServerLevel(other);
            try {
                helper.assertTrue(machine.canRewardFor(owner.player) && machine.operator() == visitor.player, "Cross-dimension reward path changed the strict operator binding");
                AstralDeferredEvents.flush(machine); AstralDeferredEvents.flush(machine);
                helper.assertTrue(original.getTierReached().equals(highest) && !visiting.getTierReached().equals(highest)
                                && machine.process().getList(AstralDeferredEvents.RESEARCH_REWARDS, 10).isEmpty() && paid(machine) == 2,
                        "Original real recipient did not settle research exactly once, or settlement replayed products");
            } finally { owner.player.setServerLevel(owner.level); }
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void offlineSelfUpgradePreservesItsPaidResearchAndNativeEndTicket(GameTestHelper helper) {
        try (var owner = new AstralUnattendedExecutionGameTests.Owner(helper)) {
            var machine = place(helper, AstralAdvancedMachineKind.ILLUMINATION_ALTAR_ASSEMBLER);
            var targetTier = ResearchTier.values()[ResearchTier.values().length - 1];
            var recipe = recipe("offline_upgrade", machine, List.of(AltarOutputUpdateResearchTier.create(targetTier), AltarOutputSetBlock.builder().add(BlocksAS.ALTAR_RESONANCE).build()));
            machine.role(0).setStack(new ItemStack(Items.EMERALD, 2)); machine.role(56).setStack(new ItemStack(Items.STICK, 17));
            helper.assertTrue(machine.control(owner.player, AstralAdvancedMachineContainer.START), "Cannot authorize offline upgrade");
            owner.online.remove(owner.player.getUUID(), owner.player);
            var ends = new AtomicInteger(); Consumer<RecipeEvent.Altar.End> listener = event -> { if (event.getRecipe().id().equals(recipe.id())) ends.incrementAndGet(); };
            NeoForge.EVENT_BUS.addListener(listener);
            try {
                withRecipes(helper, recipe, () -> {
                    work(machine, 20);
                    var upgraded = (AstralAdvancedMachineBlockEntity) helper.getBlockEntity(MACHINE);
                    helper.assertTrue(upgraded.kind() == AstralAdvancedMachineKind.RESONANCE_ALTAR_ASSEMBLER && upgraded.stack(0).getCount() == 1
                                    && upgraded.stack(56).getCount() == 17 && upgraded.process().contains("altar_end")
                                    && upgraded.process().getList(AstralDeferredEvents.RESEARCH_REWARDS, 10).size() == 1 && ends.get() == 0,
                            "Offline self-upgrade lost paid state or waited for an online owner");
                    AstralAltarExecution.finishEvents(upgraded); AstralAltarExecution.finishEvents(upgraded); AstralDeferredEvents.flush(upgraded);
                    helper.assertTrue(ends.get() == 1 && !upgraded.process().contains("altar_end")
                                    && upgraded.process().getList(AstralDeferredEvents.RESEARCH_REWARDS, 10).size() == 1,
                            "Offline native End was replayed or independent research disappeared");
                });
            } finally { owner.online.put(owner.player.getUUID(), owner.player); NeoForge.EVENT_BUS.unregister(listener); }
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void offlineItemAttunementQueuesItsOriginalRewardButUnboundProductionCannotAwardALaterVisitor(GameTestHelper helper) {
        long time = helper.getLevel().getDayTime(); helper.getLevel().setDayTime(18000);
        try (var owner = new AstralUnattendedExecutionGameTests.Owner(helper); var visitor = new AstralUnattendedExecutionGameTests.Owner(helper)) {
            var context = LevelSkyHandler.getContext(helper.getLevel()).orElseThrow(); context.getConstellationHandler().tick(helper.getLevel());
            var constellation = context.getConstellationHandler().getActiveConstellations().getFirst();
            var id = RegistriesAS.REGISTRY_CONSTELLATIONS.getKey(constellation);
            for (boolean bound : List.of(true, false)) {
                var machine = place(helper, AstralAdvancedMachineKind.ITEM_ATTUNEMENT_STATION); clearSky(helper);
                if (bound) machine.rememberOperator(owner.player);
                var paper = ItemsAS.CONSTELLATION_PAPER.toStack(); paper.set(DataComponentsAS.CONSTELLATION_PAPER, new ConstellationPaperComponent(constellation));
                machine.role(0).setStack(ItemsAS.ROCK_CRYSTAL.toStack()); machine.role(55).setStack(paper);
                owner.online.remove(owner.player.getUUID(), owner.player); machine.setControlType(RedstoneControl.DISABLED);
                for (int i = 0; i < 500; i++) AstralAttunementExecution.tick(machine);
                helper.assertTrue(machine.stack(0).isEmpty() && machine.pendingOutputs().size() == 1, "Offline native item attunement did not consume and produce real items");
                var rewards = machine.process().getList(AstralDeferredEvents.ATTUNEMENT_REWARDS, 10);
                helper.assertTrue(rewards.size() == (bound ? 1 : 0), "Item attunement did not distinguish a real original binding from unowned automation");
                if (bound) helper.assertTrue(rewards.getCompound(0).getUUID("actor").equals(owner.player.getUUID()) && rewards.getCompound(0).getString("constellation").equals(id.toString()), "Attunement paid receipt lost its original recipient/result");
                machine.rememberOperator(visitor.player); AstralDeferredEvents.flush(machine);
                helper.assertTrue(machine.process().getList(AstralDeferredEvents.ATTUNEMENT_REWARDS, 10).size() == (bound ? 1 : 0), "A subsequent visitor claimed or created an attunement reward");
                var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess()); machine.loadWithComponents(saved.copy(), helper.getLevel().registryAccess());
                owner.online.put(owner.player.getUUID(), owner.player); AstralDeferredEvents.flush(machine); AstralDeferredEvents.flush(machine);
                helper.assertTrue(machine.process().getList(AstralDeferredEvents.ATTUNEMENT_REWARDS, 10).isEmpty(), "A real original attunement recipient could not settle after reload");
            }
        } finally { helper.getLevel().setDayTime(time); }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 140)
    public static void realOfflineLumenGenerationQueuesOnlyItsActualBoundResearchRecipient(GameTestHelper helper) {
        int delay = (int) (40 - helper.getLevel().getGameTime() % 20);
        helper.runAfterDelay(delay, () -> {
            try (var owner = new AstralUnattendedExecutionGameTests.Owner(helper); var visitor = new AstralUnattendedExecutionGameTests.Owner(helper)) {
                var types = RegistriesAS.REGISTRY_LUMEN.stream().filter(type -> !type.isElementary() && LumenResources.contains(AstralLumenBuffer.id(type))).toList();
                helper.assertTrue(types.size() >= 2, "Missing native compound lumen types"); var produced = types.get(0); var consumed = types.get(1);
                for (boolean bound : List.of(true, false)) {
                    var machine = place(helper, AstralAdvancedMachineKind.LUMEN_ALCHEMY_FURNACE);
                    if (bound) machine.rememberOperator(owner.player);
                    owner.online.remove(owner.player.getUUID(), owner.player);
                    var state = machine.process().copy(); state.putString("selected_lumen", AstralLumenBuffer.id(produced).toString()); machine.state(state);
                    machine.role(0).setStack(new ItemStack(Items.EMERALD)); machine.tank(0).setStack(FluidsAS.LIQUID_STARLIGHT.stack(2000));
                    machine.lumen().fill(produced.stack(2000), ILumenHandler.Action.EXECUTE); machine.lumen().fill(consumed.stack(100), ILumenHandler.Action.EXECUTE);
                    var recipe = new RecipeHolder<>(id("offline_lumen"), new LumenGenerationRecipe(Ingredient.of(Items.EMERALD), produced, 20, 4, 2.5F, 0, Map.of(consumed, 1)));
                    withRecipes(helper, recipe, () -> {
                        machine.setControlType(RedstoneControl.DISABLED); helper.assertTrue(AstralLumenExecution.generation(machine), "Offline native generation failed its paid operation");
                    });
                    helper.assertTrue(machine.lumen().amount(produced) == 2040 && machine.lumen().amount(consumed) == 98 && machine.tank(0).getFluidAmount() == 1995,
                            "Offline native generation changed actual costs/results");
                    helper.assertTrue(machine.process().getList("lumen_discoveries", 10).size() == (bound ? 1 : 0), "Offline generation assigned research to an invented recipient");
                    machine.rememberOperator(visitor.player); AstralDeferredEvents.flush(machine);
                    helper.assertTrue(machine.process().getList("lumen_discoveries", 10).size() == (bound ? 1 : 0), "Later visitor stole or created a lumen discovery");
                    owner.online.put(owner.player.getUUID(), owner.player);
                }
            }
            helper.succeed();
        });
    }

    private static AstralAdvancedMachineBlockEntity place(GameTestHelper helper, AstralAdvancedMachineKind kind) {
        helper.setBlock(MACHINE, Blocks.AIR); helper.setBlock(MACHINE, AstralAdvancedRegistries.block(kind).get());
        AstralAdvancedMachineBlockEntity machine = helper.getBlockEntity(MACHINE); machine.getNativeEnergyContainer().setEnergy(2_000_000); machine.setControlType(RedstoneControl.HIGH); return machine;
    }
    private static RecipeHolder<AltarRecipe> recipe(String name, AstralAdvancedMachineBlockEntity machine, List<AltarRecipeOutputModifier> modifiers) {
        var grid = AltarRecipeGrid.create(Map.of('E', IngredientBridge.of(Ingredient.of(Items.EMERALD))), List.of("E  ", "   ", "   "), List.of("     ", "     ", "     ", "     ", "     "));
        return new RecipeHolder<>(id(name), new AltarRecipe(machine.kind().altarType(), grid, List.of(new ItemStack(Items.DIAMOND)), Optional.empty(), 0, 20, false, false, Set.of(), List.of(), List.of(), List.of(), Set.of(), modifiers));
    }
    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "offline_altar_test/" + path); }
    private static void withRecipes(GameTestHelper helper, RecipeHolder<?> recipe, Runnable body) {
        var manager = helper.getLevel().getRecipeManager(); var saved = List.copyOf(manager.getRecipes());
        try { manager.replaceRecipes(List.of(recipe)); body.run(); } finally { manager.replaceRecipes(saved); }
    }
    private static void work(AstralAdvancedMachineBlockEntity machine, int ticks) { machine.setControlType(RedstoneControl.DISABLED); for (int i = 0; i < ticks && machine.live(); i++) AstralAltarExecution.tick(machine); machine.setControlType(RedstoneControl.HIGH); }
    private static void flushOutputs(AstralAdvancedMachineBlockEntity machine) { machine.setControlType(RedstoneControl.HIGH); machine.onUpdateServer(); }
    private static int paid(AstralAdvancedMachineBlockEntity machine) { return machine.pendingOutputs().stream().filter(stack -> stack.is(Items.DIAMOND)).mapToInt(ItemStack::getCount).sum() + java.util.stream.IntStream.range(47, 47 + machine.kind().outputCount()).mapToObj(machine::stack).filter(stack -> stack.is(Items.DIAMOND)).mapToInt(ItemStack::getCount).sum(); }
    private static void clearSky(GameTestHelper helper) { var pos = helper.absolutePos(MACHINE); for (int y = pos.getY() + 1; y < helper.getLevel().getMaxBuildHeight(); y++) helper.getLevel().setBlockAndUpdate(new BlockPos(pos.getX(), y, pos.getZ()), Blocks.AIR.defaultBlockState()); }
}
