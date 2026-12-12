package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.common.resource.LumenResources;
import com.mojang.authlib.GameProfile;
import hellfirepvp.astralsorcery.common.event.RecipeEvent;
import hellfirepvp.astralsorcery.common.ingredient.IngredientBridge;
import hellfirepvp.astralsorcery.common.recipe.altar.AltarRecipe;
import hellfirepvp.astralsorcery.common.recipe.altar.AltarRecipeGrid;
import hellfirepvp.astralsorcery.common.recipe.lumen.LumenGenerationRecipe;
import hellfirepvp.astralsorcery.common.lib.FluidsAS;
import hellfirepvp.astralsorcery.common.lib.RegistriesAS;
import hellfirepvp.astralsorcery.common.lumen.ILumenHandler;
import hellfirepvp.astralsorcery.common.research.ResearchManager;
import mekanism.api.IContentsListener;
import mekanism.api.security.SecurityMode;
import mekanism.common.attachments.containers.item.AttachedItems;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.registries.MekanismDataComponents;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.Services;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.GameProfileCache;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AstralUnattendedExecutionGameTests {
    private static final BlockPos MACHINE = new BlockPos(2, 2, 2);
    private AstralUnattendedExecutionGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 180)
    public static void allFourAltarsRunTwoNonChainingBatchesAfterTheAuthorizedPlayerMovesFortyEightBlocksAway(GameTestHelper helper) {
        var scope = new Scope(helper);
        var machines = new ArrayList<AstralAdvancedMachineBlockEntity>();
        var recipes = new ArrayList<RecipeHolder<AltarRecipe>>();
        for (int tier = 0; tier < 4; tier++) {
            BlockPos pos = MACHINE.offset(tier % 2 * 3, 0, tier / 2 * 3);
            var machine = place(helper, pos, AstralAdvancedMachineKind.values()[tier]);
            scope.owner.near(machine);
            machine.role(0).setStack(new ItemStack(Items.EMERALD, 2));
            helper.assertTrue(machine.control(scope.owner.player, AstralAdvancedMachineContainer.START), "Real operator could not authorize continuous altar operation");
            machines.add(machine); recipes.add(recipe("remote_" + tier, machine, false));
        }
        var origin = helper.absolutePos(MACHINE);
        scope.owner.player.setPos(origin.getX() + 48, origin.getY() + 1, origin.getZ());
        helper.startSequence().thenWaitUntil(() -> {
            for (int i = 0; i < machines.size(); i++) advance(helper, machines.get(i), recipes.get(i));
            for (var machine : machines) helper.assertTrue(paid(machine) == 2, "Remote operator or ordinary nonchain completion stopped continuous work: " + machine.kind());
        }).thenExecute(() -> {
            for (int i = 0; i < machines.size(); i++) {
                var machine = machines.get(i);
                helper.assertTrue(!recipes.get(i).value().mayChain() && machine.stack(0).isEmpty()
                                && machine.process().getBoolean("armed") && machine.operator() == scope.owner.player
                                && !machine.canUse(scope.owner.player),
                        "Continuous batches changed native chain behavior, used free inputs, or relaxed the GUI interaction radius");
            }
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 180)
    public static void ordinaryNoRecipeGapsKeepAuthorizationAndResumeWhenLogisticsSuppliesTheNextInput(GameTestHelper helper) {
        var scope = new Scope(helper);
        var machine = place(helper, MACHINE, AstralAdvancedMachineKind.ILLUMINATION_ALTAR_ASSEMBLER);
        var recipe = recipe("supply_gap", machine, false);
        helper.assertTrue(machine.control(scope.owner.player, AstralAdvancedMachineContainer.START), "Cannot arm an empty waiting altar");
        long energy = machine.getNativeEnergyContainer().getEnergy();
        helper.startSequence().thenExecuteFor(6, () -> advance(helper, machine, recipe)).thenExecute(() -> {
            helper.assertTrue(machine.process().getBoolean("armed") && machine.getNativeEnergyContainer().getEnergy() == energy,
                    "An empty input gap disarmed the altar or charged work");
            machine.role(0).setStack(new ItemStack(Items.EMERALD));
        }).thenWaitUntil(() -> {
            advance(helper, machine, recipe);
            helper.assertTrue(paid(machine) == 1, "First logistics delivery did not start without another button press");
        }).thenExecuteFor(6, () -> advance(helper, machine, recipe)).thenExecute(() -> {
            helper.assertTrue(machine.process().getBoolean("armed") && machine.stack(0).isEmpty(), "Completed nonchain batch disarmed the second waiting gap");
            machine.role(0).setStack(new ItemStack(Items.EMERALD));
        }).thenWaitUntil(() -> {
            advance(helper, machine, recipe);
            helper.assertTrue(paid(machine) == 2 && machine.stack(0).isEmpty(), "Second physically delivered input required another manual START");
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 160)
    public static void stopKeepsTheCurrentPaidBatchButPreventsAnotherNativeChainAcrossSaveAndReload(GameTestHelper helper) {
        var scope = new Scope(helper);
        var machine = place(helper, MACHINE, AstralAdvancedMachineKind.ILLUMINATION_ALTAR_ASSEMBLER);
        var recipe = recipe("stop_chain", machine, true);
        machine.role(0).setStack(new ItemStack(Items.EMERALD, 3));
        helper.assertTrue(machine.control(scope.owner.player, AstralAdvancedMachineContainer.START), "Cannot arm native-chain fixture");
        helper.startSequence().thenWaitUntil(() -> {
            advance(helper, machine, recipe);
            helper.assertTrue(machine.process().getInt("altar_progress") >= 5, "Fixture has not paid for real partial work");
        }).thenExecute(() -> {
            int progress = machine.process().getInt("altar_progress");
            helper.assertTrue(machine.control(scope.owner.player, AstralAdvancedMachineContainer.STOP)
                            && !machine.process().getBoolean("armed") && machine.process().getInt("altar_progress") == progress,
                    "STOP erased current work instead of stopping only future batches");
            var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
            machine.loadWithComponents(saved.copy(), helper.getLevel().registryAccess());
            machine.loadWithComponents(saved.copy(), helper.getLevel().registryAccess());
        }).thenWaitUntil(() -> {
            advance(helper, machine, recipe);
            helper.assertTrue(paid(machine) == 1, "Stopping future starts prevented the current paid batch from completing");
        }).thenExecuteFor(25, () -> advance(helper, machine, recipe)).thenExecute(() -> {
            helper.assertTrue(paid(machine) == 1 && machine.stack(0).getCount() == 2
                            && !machine.process().getBoolean("armed") && !machine.process().contains("altar_recipe"),
                    "A stopped saved native chain began a further batch or replayed its old completion");
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 180)
    public static void redstoneStillPausesButPureProductionNoLongerRequiresAnOnlineUsablePlayer(GameTestHelper helper) {
        var scope = new Scope(helper);
        var denied = new GameProfile(UUID.randomUUID(), "OtherAstralOwner");
        scope.profiles = new ProfileServices(helper, List.of(scope.owner.player.getGameProfile(), denied));
        var machine = place(helper, MACHINE, AstralAdvancedMachineKind.ILLUMINATION_ALTAR_ASSEMBLER);
        var recipe = recipe("authority", machine, false);
        machine.role(0).setStack(new ItemStack(Items.EMERALD));
        helper.assertTrue(machine.control(scope.owner.player, AstralAdvancedMachineContainer.START), "Cannot authorize security fixture");
        long energy = machine.getNativeEnergyContainer().getEnergy();
        helper.startSequence().thenExecuteFor(5, () -> withRecipes(helper, recipe, machine::onUpdateServer)).thenExecute(() -> {
            waiting(helper, machine, energy);
            scope.owner.online.remove(scope.owner.player.getUUID(), scope.owner.player);
        }).thenExecuteFor(5, () -> advance(helper, machine, recipe)).thenExecute(() -> {
            helper.assertTrue(machine.process().getInt("altar_progress") == 5 && machine.getNativeEnergyContainer().getEnergy() < energy,
                    "Offline pure processing still waited for the bound player");
            helper.assertTrue(machine.operator() == null, "Offline saved UUID became an active operator");
            scope.owner.online.put(scope.owner.player.getUUID(), scope.owner.player);
            scope.owner.player.setGameMode(GameType.SPECTATOR);
        }).thenExecuteFor(5, () -> advance(helper, machine, recipe)).thenExecute(() -> {
            helper.assertTrue(machine.process().getInt("altar_progress") == 10, "Pure processing incorrectly depended on the bound player's game mode");
            helper.assertTrue(machine.operator() == null, "Spectator retained operating authority");
            scope.owner.player.setGameMode(GameType.SURVIVAL);
            machine.getSecurity().setOwnerUUID(denied.getId()); machine.getSecurity().setMode(SecurityMode.PRIVATE);
        }).thenExecuteFor(5, () -> advance(helper, machine, recipe)).thenExecute(() -> {
            helper.assertTrue(machine.process().getInt("altar_progress") == 15, "Independent internal work incorrectly required a live menu actor");
            helper.assertTrue(machine.operator() == null && !machine.canUse(scope.owner.player), "Revoked menu/world permission was relaxed for autonomous production");
            machine.getSecurity().setOwnerUUID(scope.owner.player.getUUID());
            var pos = machine.getBlockPos(); scope.owner.player.setPos(pos.getX() + 48, pos.getY() + 1, pos.getZ());
        }).thenWaitUntil(() -> {
            advance(helper, machine, recipe);
            helper.assertTrue(paid(machine) == 1 && machine.stack(0).isEmpty(), "Restoring real online permission did not resume previously authorized work");
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void openingAnotherRealMenuCannotReplaceTheBoundOwnerOrTheActorOfAnActiveBatch(GameTestHelper helper) {
        try (var owner = new Owner(helper); var visitor = new Owner(helper)) {
            var machine = place(helper, MACHINE, AstralAdvancedMachineKind.ILLUMINATION_ALTAR_ASSEMBLER);
            var recipe = recipe("menu_binding", machine, false);
            machine.role(0).setStack(new ItemStack(Items.EMERALD));
            helper.assertTrue(machine.control(owner.player, AstralAdvancedMachineContainer.START), "Cannot bind real altar owner");
            new AstralAdvancedMachineContainer(31, visitor.player.getInventory(), machine).removed(visitor.player);
            helper.assertTrue(bound(helper, machine).equals(owner.player.getUUID()), "Opening another real menu replaced continuous authority");
            withRecipes(helper, recipe, () -> {
                machine.setControlType(RedstoneControl.DISABLED);
                AstralAltarExecution.tick(machine);
                machine.setControlType(RedstoneControl.HIGH);
            });
            helper.assertTrue(machine.process().getUUID("altar_actor").equals(owner.player.getUUID()), "Active altar did not retain its starting actor");
            new AstralAdvancedMachineContainer(32, visitor.player.getInventory(), machine).removed(visitor.player);
            helper.assertTrue(!machine.control(visitor.player, AstralAdvancedMachineContainer.START)
                            && bound(helper, machine).equals(owner.player.getUUID())
                            && machine.process().getUUID("altar_actor").equals(owner.player.getUUID()),
                    "Another user stole an in-progress batch through GUI access or START");
            var pos = machine.getBlockPos(); owner.player.setPos(pos.getX() + 48, pos.getY() + 1, pos.getZ());
            helper.assertTrue(machine.operator() == owner.player && !machine.canUse(owner.player)
                            && !machine.control(owner.player, AstralAdvancedMachineContainer.STOP),
                    "Unattended operation accidentally granted remote menu/button access");
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void stopDuringSavedPaidSettlementKeepsTheOriginalActorAndEndsOnlyOnce(GameTestHelper helper) {
        try (var owner = new Owner(helper); var visitor = new Owner(helper)) {
            var machine = place(helper, MACHINE, AstralAdvancedMachineKind.ILLUMINATION_ALTAR_ASSEMBLER);
            var recipe = recipe("paid_restore", machine, false);
            machine.role(0).setStack(new ItemStack(Items.EMERALD));
            helper.assertTrue(machine.control(owner.player, AstralAdvancedMachineContainer.START), "Cannot arm paid-settlement fixture");
            AtomicReference<CompoundTag> captured = new AtomicReference<>();
            AtomicInteger ends = new AtomicInteger();
            Consumer<RecipeEvent.Altar.End> listener = event -> { if (event.getRecipe().id().equals(recipe.id())) ends.incrementAndGet(); };
            NeoForge.EVENT_BUS.addListener(listener);
            try {
                withRecipes(helper, recipe, () -> {
                    machine.setControlType(RedstoneControl.DISABLED);
                    withListener((BasicInventorySlot) machine.role(0), () -> {
                        var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
                        var journal = saved.getCompound(AstralAdvancedMachineBlockEntity.STATE_TAG).getCompound("journal");
                        if (captured.get() == null && machine.stack(0).isEmpty() && journal.getCompound("next").contains("altar_end")) {
                            captured.set(saved);
                            owner.online.remove(owner.player.getUUID(), owner.player);
                            machine.loadWithComponents(saved.copy(), helper.getLevel().registryAccess());
                        }
                    }, () -> { for (int i = 0; i < 20; i++) AstralAltarExecution.tick(machine); });
                    helper.assertTrue(captured.get() != null && ends.get() == 0, "Did not capture a genuinely paid resource settlement before its deferred End event");
                    machine.loadWithComponents(captured.get().copy(), helper.getLevel().registryAccess());
                    owner.online.put(owner.player.getUUID(), owner.player);
                    helper.assertTrue(machine.hasUnsettledJournal() && !machine.control(visitor.player, AstralAdvancedMachineContainer.START),
                            "A different player rebound a paid, unsettled altar receipt");
                    helper.assertTrue(machine.control(owner.player, AstralAdvancedMachineContainer.STOP), "STOP was unavailable during paid settlement");
                    var stopped = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
                    helper.assertTrue(!stopped.getCompound(AstralAdvancedMachineBlockEntity.STATE_TAG).getCompound("journal")
                                    .getCompound("next").getBoolean("armed"),
                            "Paid journal retained an old ON preference after STOP");
                    machine.loadWithComponents(stopped.copy(), helper.getLevel().registryAccess());
                    machine.loadWithComponents(stopped.copy(), helper.getLevel().registryAccess());
                    machine.setControlType(RedstoneControl.HIGH);
                    long energy = machine.getNativeEnergyContainer().getEnergy();
                    for (int i = 0; i < 3; i++) machine.onUpdateServer();
                    helper.assertTrue(paid(machine) == 1 && ends.get() == 1 && !machine.hasUnsettledJournal()
                                    && !machine.process().contains("altar_end") && !machine.process().getBoolean("armed")
                                    && machine.getNativeEnergyContainer().getEnergy() == energy
                                    && bound(helper, machine).equals(owner.player.getUUID()),
                            "Paid settlement lost its original owner, replayed output/End, charged again or rearmed future batches");
                });
            } finally { NeoForge.EVENT_BUS.unregister(listener); }
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void oldTreeAndFocalImplicitItemsKeepTheirNativePrefixesAndClearNewLogisticsTails(GameTestHelper helper) {
        for (var kind : List.of(AstralAdvancedMachineKind.TREE_BEACON_HARVESTER, AstralAdvancedMachineKind.FOCAL_TRANSMUTER)) {
            var machine = place(helper, MACHINE, kind);
            int oldSize = kind.family == AstralAdvancedMachineKind.Family.TREE ? 6 : 2;
            var payload = new ArrayList<ItemStack>();
            for (int i = 0; i < oldSize; i++) payload.add(new ItemStack(Items.DIAMOND, i + 1));
            var portable = new ItemStack(AstralAdvancedRegistries.block(kind).get());
            portable.set(MekanismDataComponents.ATTACHED_ITEMS, new AttachedItems(List.copyOf(payload)));
            portable = ItemStack.parse(helper.getLevel().registryAccess(), portable.save(helper.getLevel().registryAccess())).orElseThrow();
            machine.applyComponentsFromItemStack(portable);
            var nativeSlots = machine.getInventorySlots(null);
            helper.assertTrue(nativeSlots.size() == oldSize + 2 && machine.role(0) == null, "New logistics slots changed legacy main input roles");
            for (int i = 0; i < oldSize; i++) helper.assertTrue(ItemStack.matches(payload.get(i), nativeSlots.get(i).getStack()), "Old implicit inventory prefix was not restored: " + kind + "/" + i);
            ((BasicInventorySlot) nativeSlots.get(oldSize)).setStackUnchecked(new ItemStack(Items.STONE, 7));
            ((BasicInventorySlot) nativeSlots.get(oldSize + 1)).setStackUnchecked(new ItemStack(Items.BONE_MEAL, 9));
            machine.applyComponentsFromItemStack(portable); machine.applyComponentsFromItemStack(portable);
            helper.assertTrue(nativeSlots.get(oldSize).isEmpty() && nativeSlots.get(oldSize + 1).isEmpty(), "Repeated old implicit restore merged later logistics contents instead of replacing them");
            for (int i = 0; i < oldSize; i++) helper.assertTrue(ItemStack.matches(payload.get(i), nativeSlots.get(i).getStack()), "Repeated migration duplicated or moved legacy native contents");
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void internalModeDefaultsAndLegacyMigrationPreservePaidWorkAndDoNotRebindAuthority(GameTestHelper helper) {
        try (var owner = new Owner(helper); var visitor = new Owner(helper)) {
            for (var kind : List.of(AstralAdvancedMachineKind.TREE_BEACON_HARVESTER, AstralAdvancedMachineKind.FOCAL_TRANSMUTER)) {
                var machine = place(helper, MACHINE, kind);
                helper.assertTrue(machine.isInternalMode(), "A fresh inventory-processing machine did not default to internal mode");
                machine.rememberOperator(owner.player);
                var fresh = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
                machine.loadWithComponents(fresh.copy(), helper.getLevel().registryAccess());
                helper.assertTrue(machine.isInternalMode(), "Saving a fresh default internal machine silently migrated it to world mode");
                var legacy = fresh.copy(); legacy.getCompound(AstralAdvancedMachineBlockEntity.STATE_TAG).getCompound("process").remove("internal_mode");
                machine.loadWithComponents(legacy, helper.getLevel().registryAccess());
                helper.assertTrue(!machine.isInternalMode(), "A legacy machine without an explicit mode lost its world-processing behavior");
                var defaults = place(helper, MACHINE, kind);
                defaults.rememberOperator(owner.player);
                var rawOld = defaults.saveWithFullMetadata(helper.getLevel().registryAccess());
                rawOld.getCompound(AstralAdvancedMachineBlockEntity.STATE_TAG).getCompound("process").remove("internal_mode");
                rawOld.getCompound(AstralAdvancedMachineBlockEntity.STATE_TAG).getCompound("process").putBoolean("legacy_fixture", true);
                var oldItem = new ItemStack(AstralAdvancedRegistries.block(kind).get());
                oldItem.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(rawOld));
                helper.assertTrue(BlockItem.updateCustomBlockEntityTag(helper.getLevel(), owner.player, defaults.getBlockPos(), oldItem),
                        "Actual BlockItem legacy/default-data merge was not exercised");
                defaults.applyComponentsFromItemStack(oldItem);
                helper.assertTrue(!defaults.isInternalMode() && defaults.process().getBoolean("legacy_fixture"),
                        "A raw legacy block item inherited the newly merged internal=true default");
                machine = defaults;
                helper.assertTrue(machine.control(visitor.player, AstralAdvancedMachineContainer.MODE) && machine.isInternalMode()
                                && bound(helper, machine).equals(owner.player.getUUID()),
                        "An idle public mode switch was refused or silently stole operating authority");
                for (String paid : List.of("nursery_crop", "focal_world_receipt", "tree_apply", "tree_cut", "paid_tree_fixture")) {
                    var state = machine.process().copy(); state.put(paid, new CompoundTag()); machine.state(state);
                    helper.assertTrue(!machine.control(visitor.player, AstralAdvancedMachineContainer.MODE)
                                    && machine.isInternalMode() && machine.process().contains(paid),
                            "Mode switching discarded paid or active work: " + paid);
                    if (kind.family == AstralAdvancedMachineKind.Family.TREE && paid.equals("nursery_crop"))
                        helper.assertTrue(!machine.control(visitor.player, AstralAdvancedMachineContainer.START)
                                        && bound(helper, machine).equals(owner.player.getUUID()),
                                "START transferred another user's already-paid nursery crop");
                    state = machine.process().copy(); state.remove(paid); machine.state(state);
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void paidOutputSetterReloadCannotContinueIntoTheReplacementPendingList(GameTestHelper helper) {
        var machine = place(helper, MACHINE, AstralAdvancedMachineKind.RADIANCE_ALTAR_ASSEMBLER);
        machine.setControlType(RedstoneControl.DISABLED);
        helper.assertTrue(machine.commit(Map.of(), List.of(new ItemStack(Items.DIAMOND, 2)), Map.of(), Map.of(), Map.of(), machine.process().copy()),
                "Could not reserve real paid outputs through the shared journal");
        machine.setControlType(RedstoneControl.HIGH);
        AtomicReference<CompoundTag> captured = new AtomicReference<>();
        long generation = machine.loadGeneration();
        withListener((BasicInventorySlot) machine.role(47), () -> {
            if (captured.get() == null && machine.stack(47).getCount() == 2) {
                var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess()); captured.set(saved);
                machine.loadWithComponents(saved.copy(), helper.getLevel().registryAccess());
            }
        }, machine::onUpdateServer);
        helper.assertTrue(captured.get() != null && machine.loadGeneration() > generation && machine.pendingOutputs().isEmpty()
                        && machine.stack(47).is(Items.DIAMOND) && machine.stack(47).getCount() == 2,
                "Output-list replacement lost paid items or failed to exit the stale physical delivery loop");
        for (int i = 0; i < 3; i++) machine.onUpdateServer();
        helper.assertTrue(paid(machine) == 2 && machine.pendingOutputs().isEmpty(), "A same-instance output reload replayed the already delivered stack");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 100)
    public static void paidLumenDiscoveryFollowsItsOriginalSavedPlayerAtDistanceAfterAnIdleBindingChanges(GameTestHelper helper) {
        var scope = new Scope(helper);
        int delay = (int) (40 - helper.getLevel().getGameTime() % 20);
        helper.runAfterDelay(delay, () -> {
            try (var visitor = new Owner(helper)) {
                var denied = new GameProfile(UUID.randomUUID(), "OtherLumenOwner");
                try (var profiles = new ProfileServices(helper, List.of(scope.owner.player.getGameProfile(), visitor.player.getGameProfile(), denied))) {
                    helper.assertTrue(!hellfirepvp.astralsorcery.common.util.MiscUtil.isPlayerFake(scope.owner.player),
                            "Paid research fixture did not create a native-recognized real ServerPlayer");
                    var types = RegistriesAS.REGISTRY_LUMEN.stream().filter(type -> !type.isElementary()
                            && LumenResources.contains(AstralLumenBuffer.id(type))).toList();
                    helper.assertTrue(types.size() >= 2, "Actual native lumen registry lacks compound research types");
                    var produced = types.get(0); var discovered = types.get(1);
                    var originalProgress = ResearchManager.getProgress(scope.owner.player, LogicalSide.SERVER);
                    var visitorProgress = ResearchManager.getProgress(visitor.player, LogicalSide.SERVER);
                    helper.assertTrue(!originalProgress.hasDiscoveredLumen(discovered) && !visitorProgress.hasDiscoveredLumen(discovered),
                            "Fresh real research identities already know the compound fixture lumen");
                    var machine = place(helper, MACHINE, AstralAdvancedMachineKind.LUMEN_ALCHEMY_FURNACE);
                    machine.rememberOperator(scope.owner.player);
                    var state = machine.process().copy(); state.putString("selected_lumen", AstralLumenBuffer.id(produced).toString()); machine.state(state);
                    machine.role(0).setStack(new ItemStack(Items.EMERALD)); machine.tank(0).setStack(FluidsAS.LIQUID_STARLIGHT.stack(2_000));
                    helper.assertTrue(machine.lumen().fill(produced.stack(2_000), ILumenHandler.Action.EXECUTE) == 2_000
                                    && machine.lumen().fill(discovered.stack(100), ILumenHandler.Action.EXECUTE) == 100,
                            "Actual canonical compound-lumen buffers rejected the fixture reserves");
                    var recipe = new RecipeHolder<>(ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "unattended_test/paid_discovery"),
                            new LumenGenerationRecipe(Ingredient.of(Items.EMERALD), produced, 20, 4, 2.5F, 0, Map.of(discovered, 1)));
                    withRecipes(helper, recipe, () -> {
                        machine.setControlType(RedstoneControl.DISABLED);
                        helper.assertTrue(helper.getLevel().getGameTime() % 20 == 0
                                        && machine.selectedLumenId().equals(AstralLumenBuffer.id(produced))
                                        && AstralLumenExecution.generationRecipe(machine) != null
                                        && AstralLumenExecution.generationRecipe(machine).id().equals(recipe.id()),
                                "Actual native generation fixture did not select the canonical target on a production tick");
                        helper.assertTrue(AstralLumenExecution.generation(machine), "Real native combined-lumen generation did not accept its physical costs");
                        machine.setControlType(RedstoneControl.HIGH);
                        helper.assertTrue(machine.lumen().amount(produced) == 2_040 && machine.lumen().amount(discovered) == 98
                                        && machine.tank(0).getFluidAmount() == 1_995
                                        && machine.process().getList("lumen_discoveries", 10).size() == 1,
                                "Discovery fixture did not make and save an actually paid native generation receipt");
                        // Restore a later idle binding while keeping the original, genuinely paid receipt UUID.
                        var rebound = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
                        rebound.getCompound(AstralAdvancedMachineBlockEntity.STATE_TAG).putUUID("operator", visitor.player.getUUID());
                        machine.loadWithComponents(rebound, helper.getLevel().registryAccess());
                        var pos = machine.getBlockPos(); scope.owner.player.setPos(pos.getX() + 48, pos.getY() + 1, pos.getZ());
                        scope.owner.online.remove(scope.owner.player.getUUID(), scope.owner.player);
                        AstralDeferredEvents.flush(machine);
                        helper.assertTrue(machine.process().getList("lumen_discoveries", 10).size() == 1, "An offline paid player lost the research receipt");
                        scope.owner.online.put(scope.owner.player.getUUID(), scope.owner.player);
                        scope.owner.player.setGameMode(GameType.SPECTATOR); AstralDeferredEvents.flush(machine);
                        helper.assertTrue(machine.process().getList("lumen_discoveries", 10).size() == 1, "A spectator received paid discovery");
                        scope.owner.player.setGameMode(GameType.SURVIVAL);
                        machine.getSecurity().setOwnerUUID(denied.getId()); machine.getSecurity().setMode(SecurityMode.PRIVATE);
                        AstralDeferredEvents.flush(machine);
                        helper.assertTrue(machine.process().getList("lumen_discoveries", 10).size() == 1, "Revoked security consumed the saved player's research receipt");
                        machine.getSecurity().setOwnerUUID(scope.owner.player.getUUID());
                        helper.assertTrue(machine.canSettleFor(scope.owner.player) && !machine.canUse(scope.owner.player)
                                        && bound(helper, machine).equals(visitor.player.getUUID()),
                                "Paid settlement still depends on the menu radius or the current binding");
                        AstralDeferredEvents.flush(machine); AstralDeferredEvents.flush(machine);
                        helper.assertTrue(machine.process().getList("lumen_discoveries", 10).isEmpty()
                                        && originalProgress.hasDiscoveredLumen(discovered) && !visitorProgress.hasDiscoveredLumen(discovered)
                                        && machine.lumen().amount(produced) == 2_040 && machine.lumen().amount(discovered) == 98,
                                "Remote paid discovery was lost, transferred to a visitor or replayed resource generation");
                    });
                }
            }
            helper.succeed();
        });
    }

    private static AstralAdvancedMachineBlockEntity place(GameTestHelper helper, BlockPos pos, AstralAdvancedMachineKind kind) {
        helper.setBlock(pos, Blocks.AIR); helper.setBlock(pos, AstralAdvancedRegistries.block(kind).get());
        var machine = (AstralAdvancedMachineBlockEntity) helper.getBlockEntity(pos);
        machine.getNativeEnergyContainer().setEnergy(2_000_000); machine.setControlType(RedstoneControl.HIGH);
        return machine;
    }
    private static RecipeHolder<AltarRecipe> recipe(String name, AstralAdvancedMachineBlockEntity machine, boolean chain) {
        var grid = AltarRecipeGrid.create(Map.of('E', IngredientBridge.of(Ingredient.of(Items.EMERALD))),
                List.of("E  ", "   ", "   "), List.of("     ", "     ", "     ", "     ", "     "));
        return new RecipeHolder<>(ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "unattended_test/" + name),
                new AltarRecipe(machine.kind().altarType(), grid, List.of(new ItemStack(Items.DIAMOND)), Optional.empty(),
                        0, 20, false, chain, Set.of(), List.of(), List.of(), List.of(), Set.of(), List.of()));
    }
    private static void withRecipes(GameTestHelper helper, RecipeHolder<?> recipe, Runnable body) {
        var manager = helper.getLevel().getRecipeManager(); var previous = List.copyOf(manager.getRecipes());
        try { manager.replaceRecipes(List.of(recipe)); body.run(); } finally { manager.replaceRecipes(previous); }
    }
    private static void advance(GameTestHelper helper, AstralAdvancedMachineBlockEntity machine, RecipeHolder<?> recipe) {
        withRecipes(helper, recipe, () -> {
            machine.setControlType(RedstoneControl.DISABLED);
            try { machine.onUpdateServer(); } finally { machine.setControlType(RedstoneControl.HIGH); }
        });
    }
    private static void waiting(GameTestHelper helper, AstralAdvancedMachineBlockEntity machine, long energy) {
        helper.assertTrue(machine.process().getBoolean("armed") && machine.stack(0).getCount() == 1 && paid(machine) == 0
                        && machine.getNativeEnergyContainer().getEnergy() == energy,
                "Temporarily blocked unattended operation lost intent or charged an unauthorized batch");
    }
    private static UUID bound(GameTestHelper helper, AstralAdvancedMachineBlockEntity machine) {
        return machine.saveWithoutMetadata(helper.getLevel().registryAccess()).getCompound(AstralAdvancedMachineBlockEntity.STATE_TAG).getUUID("operator");
    }
    private static int paid(AstralAdvancedMachineBlockEntity machine) {
        int result = machine.pendingOutputs().stream().filter(stack -> stack.is(Items.DIAMOND)).mapToInt(ItemStack::getCount).sum();
        for (int i = 47; i < 47 + machine.kind().outputCount(); i++) if (machine.stack(i).is(Items.DIAMOND)) result += machine.stack(i).getCount();
        return result;
    }
    private static void withListener(BasicInventorySlot slot, Runnable after, Runnable body) {
        try {
            var field = BasicInventorySlot.class.getDeclaredField("listener"); field.setAccessible(true);
            var previous = (IContentsListener) field.get(slot);
            field.set(slot, (IContentsListener) () -> { previous.onContentsChanged(); after.run(); });
            try { body.run(); } finally { field.set(slot, previous); }
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    static final class Owner implements AutoCloseable {
        final ServerPlayer player; final Map<UUID, ServerPlayer> online; final ServerLevel level;
        @SuppressWarnings("unchecked") Owner(GameTestHelper helper) {
            level = helper.getLevel(); var server = level.getServer();
            var profile = new GameProfile(UUID.randomUUID(), "AstralUnattendedLab");
            player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            var connection = new Connection(PacketFlow.SERVERBOUND) {
                @Override public SocketAddress getRemoteAddress() { return new InetSocketAddress("127.0.0.1", 0); }
            };
            new ServerGamePacketListenerImpl(server, connection, player, CommonListenerCookie.createInitial(profile, false)) {
                @Override public void send(Packet<?> packet) { } @Override public void send(Packet<?> packet, PacketSendListener listener) { }
            };
            try { var field = net.minecraft.server.players.PlayerList.class.getDeclaredField("playersByUUID"); field.setAccessible(true); online = (Map<UUID, ServerPlayer>) field.get(server.getPlayerList()); online.put(player.getUUID(), player); }
            catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
            var pos = helper.absolutePos(MACHINE); player.setPos(pos.getX() + .5, pos.getY() + .5, pos.getZ() + 2); level.addNewPlayer(player);
        }
        void near(AstralAdvancedMachineBlockEntity machine) { var pos = machine.getBlockPos(); player.setPos(pos.getX() + .5, pos.getY() + .5, pos.getZ() + 2); }
        @Override public void close() { online.remove(player.getUUID(), player); level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED); }
    }
    private static final class Scope implements AutoCloseable, GameTestListener {
        final Owner owner; private ProfileServices profiles; private boolean closed;
        Scope(GameTestHelper helper) { owner = new Owner(helper); helper.testInfo.addListener(this); }
        @Override public void close() { if (!closed) { closed = true; try { owner.close(); } finally { if (profiles != null) profiles.close(); } } }
        @Override public void testStructureLoaded(GameTestInfo test) { }
        @Override public void testPassed(GameTestInfo test, GameTestRunner runner) { close(); }
        @Override public void testFailed(GameTestInfo test, GameTestRunner runner) { close(); }
        @Override public void testAddedForRerun(GameTestInfo previous, GameTestInfo retry, GameTestRunner runner) { close(); }
    }
    static final class ProfileServices implements AutoCloseable {
        private final MinecraftServer server; private java.lang.reflect.Field field; private Services previous, installed;
        private Path directory; private GameProfileCache cache; private boolean closed;
        ProfileServices(GameTestHelper helper, List<GameProfile> profiles) {
            server = helper.getLevel().getServer();
            try {
                field = MinecraftServer.class.getDeclaredField("services"); field.setAccessible(true); previous = (Services) field.get(server);
                directory = Files.createTempDirectory("astral-unattended-profiles-");
                cache = new GameProfileCache(previous.profileRepository(), directory.resolve("usercache.json").toFile());
                for (var profile : profiles) cache.add(profile);
                installed = new Services(previous.sessionService(), previous.servicesKeySet(), previous.profileRepository(), cache); field.set(server, installed);
                for (var profile : profiles) helper.assertTrue(server.getProfileCache().get(profile.getId()).filter(profile::equals).isPresent(), "Actual profile service omitted an Astral security identity");
            } catch (ReflectiveOperationException | java.io.IOException failure) { close(); throw new AssertionError(failure); }
            catch (RuntimeException | Error failure) { close(); throw failure; }
        }
        @Override public void close() {
            if (closed) return; closed = true;
            try { if (field != null && previous != null && (installed == null || field.get(server) == installed)) field.set(server, previous); }
            catch (IllegalAccessException failure) { throw new AssertionError(failure); }
            finally {
                if (cache != null) cache.clearExecutor();
                if (directory != null) try { Files.deleteIfExists(directory.resolve("usercache.json")); Files.deleteIfExists(directory); }
                catch (java.io.IOException failure) { MekanismMagic.LOGGER.warn("Could not remove temporary Astral profile fixture {}", directory, failure); }
            }
        }
    }
}
