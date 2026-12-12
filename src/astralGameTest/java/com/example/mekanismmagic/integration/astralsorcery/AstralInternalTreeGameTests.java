package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.MekanismMagic;
import com.mojang.authlib.GameProfile;
import hellfirepvp.astralsorcery.common.tile.TileTreeBeacon;
import hellfirepvp.astralsorcery.common.util.MiscUtil;
import hellfirepvp.astralsorcery.common.util.level.DayTimeHelper;
import mekanism.api.IContentsListener;
import mekanism.common.attachments.containers.item.AttachedItems;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.registries.MekanismDataComponents;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/** Real registered owners and paid native tree plans; no sample saplings or temporary world planting. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AstralInternalTreeGameTests {
    private static final BlockPos MACHINE = new BlockPos(2, 2, 2);
    private static final int SEED = AstralInternalTreeExecution.SEED_SLOT, FERTILIZER = AstralInternalTreeExecution.BONE_MEAL_SLOT;
    private static final String CROP = AstralInternalTreeExecution.CROP;
    private AstralInternalTreeGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void realWorldReaderStillRunsNativeSoilHookAndDirtSelection(GameTestHelper helper) {
        var level = helper.getLevel(); var root = helper.absolutePos(new BlockPos(5, 2, 4));
        helper.assertTrue(!((Object)level instanceof com.example.mekanismmagic.integration.common.world.InternalTreeGrowthBed),
                "A real ServerLevel must never opt into the internal soil override");
        var feature = level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).getOrThrow(TreeFeatures.OAK);
        var config = (TreeConfiguration)feature.config();
        level.setBlockAndUpdate(root.below(), Blocks.GRASS_BLOCK.defaultBlockState());
        for (int y = 0; y < 14; y++) level.setBlockAndUpdate(root.above(y), Blocks.AIR.defaultBlockState());
        var expected = config.dirtProvider.getState(RandomSource.create(7), root.below());
        var writes = new AtomicInteger();
        var attachments = config.trunkPlacer.placeTrunk(level, (pos, state) -> {
            if (pos.equals(root.below())) writes.incrementAndGet();
            level.setBlock(pos, state, 3);
        }, RandomSource.create(7), 5, root, config);
        helper.assertTrue(writes.get() == 1 && level.getBlockState(root.below()).equals(expected)
                        && level.getBlockState(root).is(BlockTags.LOGS) && !attachments.isEmpty(),
                "Internal nursery soil adapter canceled the real LevelReader onTreeGrow/dirt fallback or native trunk placement");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void nativeSpeciesPlansDebitOneRealSaplingAndDarkOakDebitsFour(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            for (var item : List.of(Items.OAK_SAPLING, Items.BIRCH_SAPLING, Items.DARK_OAK_SAPLING)) {
                var machine = ready(helper, owner); int consumed = item == Items.DARK_OAK_SAPLING ? 4 : 1;
                machine.role(SEED).setStack(new ItemStack(item, consumed + 1));
                long energy = machine.getNativeEnergyContainer().getEnergy();
                helper.assertTrue(tick(machine), "Actual sapling failed to produce its native configured-feature plan: " + item);
                var crop = machine.process().getCompound(CROP);
                var paidSeed = ItemStack.parseOptional(helper.getLevel().registryAccess(), crop.getCompound("seed"));
                helper.assertTrue(machine.stack(SEED).getCount() == 1 && paidSeed.is(item) && paidSeed.getCount() == consumed
                                && energy - machine.getNativeEnergyContainer().getEnergy() == fee(machine),
                        "Native planning used a free sample, the wrong sapling quantity, or the wrong start fee");
                assertNativePlan(helper, crop);
            }
        } helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void nativePaidPlanProducesRealLootAndStopFinishesWithoutReplantingOrWorldChanges(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            var machine = ready(helper, owner); var level = helper.getLevel();
            var front = machine.target(); level.setBlockAndUpdate(front, Blocks.CHEST.defaultBlockState());
            var chest = level.getBlockEntity(front); var world = snapshot(machine);
            machine.role(SEED).setStack(new ItemStack(Items.BIRCH_SAPLING, 2));
            helper.assertTrue(tick(machine), "Real birch sapling was not paid into a native plan");
            assertNativePlan(helper, machine.process().getCompound(CROP));
            helper.assertTrue(machine.control(owner.player, AstralAdvancedMachineContainer.STOP), "Nearby owner could not stop future batches");
            // A saved mature crop may retain a single native component after earlier dissipation.
            // Keep the actual generated log, not a fabricated output/feature fixture.
            BlockState log = matureLastNativeLog(helper, machine);
            seedMachine(machine, collectionSeed(machine, true, true));
            long energy = machine.getNativeEnergyContainer().getEnergy();
            helper.assertTrue(tick(machine) && !machine.process().contains(CROP)
                            && machine.pendingOutputs().size() == 1
                            && ItemStack.matches(machine.pendingOutputs().getFirst(), new ItemStack(log.getBlock().asItem())),
                    "The real native tree plan did not produce its actual log loot and dissipate its last paid component");
            helper.assertTrue(machine.getNativeEnergyContainer().getEnergy() < energy && !machine.process().getBoolean("armed")
                            && machine.stack(SEED).getCount() == 1,
                    "STOP discarded the paid crop, skipped collection fees, or charged another sapling");
            machine.onUpdateServer(); // Physical native output settlement is allowed while redstone-paused.
            clearTickFixture(machine);
            helper.assertTrue(!tick(machine) && machine.stack(SEED).getCount() == 1 && !machine.process().contains(CROP)
                            && owned(machine, log.getBlock().asItem()) == 1,
                    "Stopped nursery opened a new batch or delivered the paid log twice");
            assertWorld(helper, machine, world);
            helper.assertTrue(level.getBlockEntity(front) == chest, "Nursery replaced the external chest block entity");
        } helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 80)
    public static void boneMealIsReallyConsumedAndUsesVanillaSuccessRatherThanFreeGrowth(GameTestHelper helper) {
        var scope = new Scope(helper); var machine = ready(helper, scope.owner);
        machine.role(SEED).setStack(new ItemStack(Items.OAK_SAPLING));
        helper.assertTrue(tick(machine), "Real seed was not paid before the fertilizer test");
        machine.role(FERTILIZER).setStack(new ItemStack(Items.BONE_MEAL, 2));
        var lastCadence = new AtomicLong(helper.getLevel().getGameTime());
        helper.startSequence()
                .thenWaitUntil(() -> assertFertilizerCadence(helper, lastCadence.get()))
                .thenExecute(() -> fertilizeWithNativeOracle(helper, machine, true, lastCadence))
                .thenWaitUntil(() -> assertFertilizerCadence(helper, lastCadence.get()))
                .thenExecute(() -> fertilizeWithNativeOracle(helper, machine, false, lastCadence))
                .thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void fullOutputsBlockUnpaidStartAndPreserveTheReloadedPaidCrop(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            var machine = ready(helper, owner); machine.role(SEED).setStack(new ItemStack(Items.OAK_SAPLING, 2));
            fillOutputs(machine); long energy = machine.getNativeEnergyContainer().getEnergy();
            helper.assertTrue(!tick(machine) && machine.stack(SEED).getCount() == 2 && !machine.process().contains(CROP)
                            && machine.getNativeEnergyContainer().getEnergy() == energy,
                    "Full native outputs charged a new batch or sampled its sapling");
            for (int role = 47; role < 51; role++) machine.role(role).setStack(ItemStack.EMPTY);
            clearTickFixture(machine); helper.assertTrue(tick(machine), "Unblocked nursery could not start");
            matureLastNativeLog(helper, machine); fillOutputs(machine);
            var paid = machine.process().getCompound(CROP).copy();
            var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
            machine.loadWithComponents(saved, helper.getLevel().registryAccess()); machine.loadWithComponents(saved, helper.getLevel().registryAccess());
            energy = machine.getNativeEnergyContainer().getEnergy(); clearTickFixture(machine);
            helper.assertTrue(machine.isInternalMode() && !tick(machine) && machine.process().getCompound(CROP).equals(paid)
                            && machine.stack(SEED).getCount() == 1 && machine.pendingOutputs().isEmpty()
                            && machine.getNativeEnergyContainer().getEnergy() == energy,
                    "Reload/full output lost or duplicated a paid crop, seed, pending product, or collection fee");
        } helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void unsupportedSeedsComponentsAndIncompleteMegaTreesDoNotCharge(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            var named = new ItemStack(Items.OAK_SAPLING); named.set(DataComponents.CUSTOM_NAME, Component.literal("Not an ordinary seed"));
            for (var input : List.of(new ItemStack(Items.STONE), new ItemStack(Items.AZALEA), new ItemStack(Items.MANGROVE_PROPAGULE),
                    new ItemStack(Items.DARK_OAK_SAPLING, 3), named)) {
                var machine = ready(helper, owner); machine.role(SEED).setStack(input.copy());
                long energy = machine.getNativeEnergyContainer().getEnergy();
                helper.assertTrue(!tick(machine) && ItemStack.matches(machine.stack(SEED), input)
                                && !machine.process().contains(CROP) && machine.pendingOutputs().isEmpty()
                                && machine.getNativeEnergyContainer().getEnergy() == energy,
                        "Unsupported/component-bearing/insufficient saplings were consumed or billed: " + input);
            }
        } helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void internalNurseryKeepsGrowingWithoutOnlineSameDimensionOrActivePlayerAndNeverRebinds(GameTestHelper helper) {
        try (var owner = new Owner(helper); var visitor = new Owner(helper)) {
            var machine = ready(helper, owner); machine.role(SEED).setStack(new ItemStack(Items.OAK_SAPLING, 2));
            var pos = machine.getBlockPos(); owner.player.setPos(pos.getX() + 32.5, pos.getY() + 1, pos.getZ() + .5);
            machine.rememberOperator(visitor.player);
            helper.assertTrue(!machine.canUse(owner.player) && machine.operator() == owner.player && tick(machine)
                            && machine.stack(SEED).getCount() == 1,
                    "A distant real bound owner stopped working or a nearby visitor replaced their authority");
            owner.online.remove(owner.player.getUUID()); clearTickFixture(machine); machine.rememberOperator(visitor.player);
            assertNoActorNeeded(helper, machine, owner.player.getUUID());
            owner.online.put(owner.player.getUUID(), owner.player); owner.player.setGameMode(GameType.SPECTATOR); clearTickFixture(machine);
            assertNoActorNeeded(helper, machine, owner.player.getUUID());
            owner.player.setGameMode(GameType.SURVIVAL);
            var other = helper.getLevel().getServer().getLevel(net.minecraft.world.level.Level.NETHER);
            helper.assertTrue(other != null, "Real second dimension is absent"); owner.player.setServerLevel(other); clearTickFixture(machine);
            assertNoActorNeeded(helper, machine, owner.player.getUUID());
        } helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void actorlessSavedPaidNurseryCollectsRealLootAndStopsWithoutAnotherSeedOrWorldTarget(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            var machine = ready(helper, owner); machine.role(SEED).setStack(new ItemStack(Items.BIRCH_SAPLING, 2));
            helper.assertTrue(tick(machine), "A real sapling was not paid before owner removal");
            var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
            saved.getCompound(AstralAdvancedMachineBlockEntity.STATE_TAG).remove("operator");
            machine.loadWithComponents(saved, helper.getLevel().registryAccess());
            machine.loadWithComponents(saved, helper.getLevel().registryAccess());
            helper.assertTrue(machine.operator() == null && machine.control(owner.player, AstralAdvancedMachineContainer.STOP), "Ownerless paid nursery lost its authorized stop control");
            owner.online.remove(owner.player.getUUID());
            var beforeWorld = snapshot(machine); var log = matureLastNativeLog(helper, machine);
            // Pin a successful FIRST mechanical attempt before asserting exactly one work fee.
            seedMachine(machine, collectionSeed(machine, true, true, 1));
            long energy = machine.getNativeEnergyContainer().getEnergy();
            helper.assertTrue(tick(machine) && !machine.process().contains(CROP) && machine.pendingOutputs().size() == 1
                            && ItemStack.matches(machine.pendingOutputs().getFirst(), new ItemStack(log.getBlock().asItem()))
                            && energy - machine.getNativeEnergyContainer().getEnergy() == fee(machine),
                    "An actorless restored paid tree could not settle its actual loot exactly once");
            machine.onUpdateServer(); machine.onUpdateServer(); clearTickFixture(machine);
            helper.assertTrue(!tick(machine) && owned(machine, log.getBlock().asItem()) == 1 && machine.stack(SEED).getCount() == 1,
                    "STOP/ownerless reload replanted a free sample or delivered paid loot twice");
            assertWorld(helper, machine, beforeWorld);
        } helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void replacementDuringRealSeedDebitRestoresOnePaidCropWithoutAnotherSeed(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            var machine = ready(helper, owner); machine.role(SEED).setStack(new ItemStack(Items.OAK_SAPLING, 2));
            var replacement = new AtomicReference<AstralAdvancedMachineBlockEntity>(); var fired = new AtomicBoolean();
            var previous = replaceListener((BasicInventorySlot)machine.role(SEED), () -> {
                if (!fired.compareAndSet(false, true)) return;
                var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess()); var pos = machine.getBlockPos();
                var state = machine.getBlockState(); helper.getLevel().removeBlockEntity(pos);
                var moved = new AstralAdvancedMachineBlockEntity(pos, state); helper.getLevel().setBlockEntity(moved);
                moved.loadWithComponents(saved, helper.getLevel().registryAccess()); moved.setControlType(RedstoneControl.HIGH); replacement.set(moved);
                machine.onUpdateServer();
            });
            long energy = machine.getNativeEnergyContainer().getEnergy();
            try { helper.assertTrue(tick(machine), "Paid seed journal was not accepted before replacement"); }
            finally { restoreListener((BasicInventorySlot)machine.role(SEED), previous); }
            var restored = replacement.get();
            helper.assertTrue(fired.get() && restored != null && !machine.live() && restored.live()
                            && restored.hasUnsettledJournal() && restored.stack(SEED).getCount() == 1,
                    "Seed setter replacement did not preserve the already-paid physical debit and journal");
            restored.onUpdateServer(); restored.onUpdateServer();
            helper.assertTrue(!restored.hasPending() && restored.process().contains(CROP) && restored.stack(SEED).getCount() == 1
                            && energy - restored.getNativeEnergyContainer().getEnergy() == fee(restored),
                    "Recovered native journal charged another seed/fee or lost its paid crop");
            assertNativePlan(helper, restored.process().getCompound(CROP));
        } helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void sameInstanceSeedSetterReloadNeverContinuesThroughAnotherJournalGeneration(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            for (boolean paidSnapshot : List.of(false, true)) {
                var machine = ready(helper, owner); machine.role(SEED).setStack(new ItemStack(Items.OAK_SAPLING, 2));
                var process = machine.process().copy(); process.putString("fixture_marker", "real-before-image"); machine.state(process);
                var before = machine.saveWithoutMetadata(helper.getLevel().registryAccess()); var once = new AtomicBoolean();
                long energy = machine.getNativeEnergyContainer().getEnergy();
                var previous = replaceListener((BasicInventorySlot)machine.role(SEED), () -> {
                    if (!once.compareAndSet(false, true)) return;
                    // Both are real serialized states: one predates payment, the other contains the
                    // durable paid journal with seed after-image already physically installed.
                    var saved = paidSnapshot ? machine.saveWithoutMetadata(helper.getLevel().registryAccess()) : before;
                    machine.loadWithComponents(saved, helper.getLevel().registryAccess());
                    machine.loadWithComponents(saved, helper.getLevel().registryAccess());
                    machine.onUpdateServer();
                });
                try { tick(machine); } finally { restoreListener((BasicInventorySlot)machine.role(SEED), previous); }
                helper.assertTrue(once.get() && machine.process().getString("fixture_marker").equals("real-before-image")
                                && machine.pendingOutputs().isEmpty(),
                        "Old seed settlement continued through a same-instance load and replaced the newly loaded process");
                if (paidSnapshot) {
                    helper.assertTrue(machine.hasUnsettledJournal() && machine.stack(SEED).getCount() == 1,
                            "Same-instance paid snapshot lost its recoverable seed journal");
                    machine.onUpdateServer(); machine.onUpdateServer();
                    helper.assertTrue(!machine.hasPending() && machine.process().contains(CROP) && machine.stack(SEED).getCount() == 1
                                    && energy - machine.getNativeEnergyContainer().getEnergy() == fee(machine),
                            "Same-instance journal replay charged the paid seed twice or lost its native crop");
                    assertNativePlan(helper, machine.process().getCompound(CROP));
                } else {
                    helper.assertTrue(!machine.hasPending() && !machine.process().contains(CROP) && machine.stack(SEED).getCount() == 2
                                    && machine.getNativeEnergyContainer().getEnergy() == energy,
                            "Unpaid saved state was overwritten by the obsolete outer seed settlement");
                }
            }
        } helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void canceledOrReloadedStartEventCannotChargeAnUnpaidSeed(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            for (boolean reload : List.of(false, true)) {
                var machine = ready(helper, owner); machine.role(SEED).setStack(new ItemStack(Items.OAK_SAPLING));
                var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess()); long energy = machine.getNativeEnergyContainer().getEnergy();
                var starts = new AtomicInteger();
                Consumer<AstralAdvancedMachineEvent> listener = event -> {
                    if (event.getMachine() != machine) return;
                    starts.incrementAndGet();
                    if (reload) machine.loadWithComponents(saved, helper.getLevel().registryAccess()); else event.setCanceled(true);
                };
                NeoForge.EVENT_BUS.addListener(listener);
                try { helper.assertTrue(!tick(machine), "Canceled/reloaded unpaid start was accepted"); }
                finally { NeoForge.EVENT_BUS.unregister(listener); }
                helper.assertTrue(starts.get() == 1 && machine.stack(SEED).getCount() == 1 && machine.getNativeEnergyContainer().getEnergy() == energy
                                && !machine.process().contains(CROP) && !machine.hasPending(),
                        "Real native planning did not reach exactly one start callback, or that callback still consumed seed, FE, or created a crop");
            }
        } helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void oldSixSlotAttachmentKeepsItsPrefixAndClearsBothNewInputs(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            var machine = ready(helper, owner); var slots = machine.getInventorySlots(null);
            helper.assertTrue(slots.size() == 8 && slots.get(6) == machine.role(SEED) && slots.get(7) == machine.role(FERTILIZER),
                    "New nursery inputs moved the original six native inventory indices");
            machine.role(47).setStack(new ItemStack(Items.OAK_LOG, 7));
            ItemStack old = new ItemStack(machine.getBlockState().getBlock()); machine.saveToItem(old, helper.getLevel().registryAccess());
            var attached = old.get(MekanismDataComponents.ATTACHED_ITEMS);
            old.set(MekanismDataComponents.ATTACHED_ITEMS, new AttachedItems(attached.containers().subList(0, 6)));
            var data = old.getOrDefault(DataComponents.BLOCK_ENTITY_DATA, CustomData.EMPTY).copyTag();
            data.getCompound(AstralAdvancedMachineBlockEntity.STATE_TAG).getCompound("process").remove("internal_mode");
            old.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(data));
            var target = ready(helper, owner); target.role(SEED).setStack(new ItemStack(Items.BIRCH_SAPLING, 9)); target.role(FERTILIZER).setStack(new ItemStack(Items.BONE_MEAL, 8));
            target.applyComponentsFromItemStack(old); target.applyComponentsFromItemStack(old);
            helper.assertTrue(!target.isInternalMode() && target.stack(SEED).isEmpty() && target.stack(FERTILIZER).isEmpty()
                            && target.stack(47).is(Items.OAK_LOG) && target.stack(47).getCount() == 7,
                    "Legacy six-slot restoration retained appended items, lost old output, or silently changed to internal mode");
        } helper.succeed();
    }

    private static AstralAdvancedMachineBlockEntity ready(GameTestHelper helper, Owner owner) {
        helper.setBlock(MACHINE, Blocks.AIR); helper.setBlock(MACHINE, AstralAdvancedRegistries.block(AstralAdvancedMachineKind.TREE_BEACON_HARVESTER).get());
        AstralAdvancedMachineBlockEntity machine = helper.getBlockEntity(MACHINE);
        machine.getNativeEnergyContainer().setEnergy(2_000_000); machine.setControlType(RedstoneControl.HIGH);
        helper.assertTrue(machine.isInternalMode() && machine.control(owner.player, AstralAdvancedMachineContainer.START), "New real nursery failed to default internal/authorize START");
        return machine;
    }
    private static boolean tick(AstralAdvancedMachineBlockEntity machine) {
        machine.setControlType(RedstoneControl.DISABLED);
        try { return AstralInternalTreeExecution.tick(machine); } finally { machine.setControlType(RedstoneControl.HIGH); }
    }
    private static void assertFertilizerCadence(GameTestHelper helper, long previous) {
        long now = helper.getLevel().getGameTime();
        helper.assertTrue(now % 20 == 0 && now > previous, "Waiting for the next real fertilizer cadence: now=" + now + ", previous=" + previous);
    }
    private static void fertilizeWithNativeOracle(GameTestHelper helper, AstralAdvancedMachineBlockEntity machine, boolean success, AtomicLong previous) {
        long now = helper.getLevel().getGameTime(); assertFertilizerCadence(helper, previous.get());
        int growth = machine.process().getCompound(CROP).getInt("growth"), required = machine.process().getCompound(CROP).getInt("required");
        int bone = machine.stack(FERTILIZER).getCount(); long energy = machine.getNativeEnergyContainer().getEnergy();
        long seed = 0; while ((RandomSource.create(seed).nextFloat() < .45F) != success) seed++;
        long selectedSeed = seed;
        var controlled = RandomSource.create(seed); float roll = RandomSource.create(seed).nextFloat();
        machine.setControlType(RedstoneControl.DISABLED);
        try {
            withWorldRandom(helper.getLevel(), controlled, () -> {
                // Vanilla 1.21.1 ignores this method's RandomSource parameter and reads Level.random.
                // Use the actual vanilla method as the oracle, then replay the same world roll once.
                boolean nativeSuccess = ((SaplingBlock)Blocks.OAK_SAPLING).isBonemealSuccess(helper.getLevel(), nextRandom(0),
                        machine.getBlockPos(), Blocks.OAK_SAPLING.defaultBlockState());
                helper.assertTrue(nativeSuccess == success && helper.getLevel().random == controlled, "Native world-random fertilizer fixture did not establish its branch");
                controlled.setSeed(selectedSeed);
                boolean worked = AstralInternalTreeExecution.tick(machine);
                int expectedGrowth = Math.min(required, growth + 1 + (nativeSuccess ? AstralInternalTreeExecution.BONE_MEAL_BOOST : 0));
                String details = "t=" + now + ", actualT=" + helper.getLevel().getGameTime() + ", nativeSuccess=" + nativeSuccess + ", roll=" + roll
                        + ", growth=" + growth + "->" + machine.process().getCompound(CROP).getInt("growth") + ", expected=" + expectedGrowth
                        + ", bone=" + bone + "->" + machine.stack(FERTILIZER).getCount() + ", FE=" + energy + "->" + machine.getNativeEnergyContainer().getEnergy()
                        + ", fee=" + fee(machine) + ", worked=" + worked + ", status=" + machine.getStatusKey();
                MekanismMagic.LOGGER.info("Internal tree native fertilizer oracle: {}", details);
                helper.assertTrue(worked && helper.getLevel().getGameTime() == now && machine.stack(FERTILIZER).getCount() == bone - 1
                                && machine.process().getCompound(CROP).getInt("growth") == expectedGrowth
                                && energy - machine.getNativeEnergyContainer().getEnergy() == fee(machine) && machine.stack(SEED).isEmpty(),
                        "Fertilizer/native success/physical growth fee differs: " + details);
            });
        } finally { machine.setControlType(RedstoneControl.HIGH); }
        previous.set(now);
    }
    /** Restore the original real RNG object, rather than permanently reseeding the shared GameTest world. */
    private static void withWorldRandom(ServerLevel level, RandomSource controlled, Runnable action) {
        try {
            var field = Level.class.getDeclaredField("random"); field.setAccessible(true); var original = field.get(level);
            try { field.set(level, controlled); action.run(); } finally { field.set(level, original); }
        } catch (ReflectiveOperationException failure) { throw new AssertionError("Could not scope the real vanilla bone-meal RNG", failure); }
    }
    private static long fee(AstralAdvancedMachineBlockEntity machine) { return MekanismUtils.getEnergyPerTick(machine, AstralAdvancedMachineBlockEntity.BASE_ENERGY_PER_TICK); }
    private static void clearTickFixture(AstralAdvancedMachineBlockEntity machine) { var state = machine.process().copy(); state.remove("nursery_last_tick"); machine.state(state); }
    private static void fillOutputs(AstralAdvancedMachineBlockEntity machine) { for (int role = 47; role < 51; role++) machine.role(role).setStack(new ItemStack(Items.COBBLESTONE, 64)); }
    private static int owned(AstralAdvancedMachineBlockEntity machine, net.minecraft.world.item.Item item) {
        int count = machine.pendingOutputs().stream().filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
        for (int role = 47; role < 51; role++) if (machine.stack(role).is(item)) count += machine.stack(role).getCount(); return count;
    }
    private static void assertNativePlan(GameTestHelper helper, CompoundTag crop) {
        var id = ResourceLocation.tryParse(crop.getString("feature"));
        var feature = id == null ? null : helper.getLevel().registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).get(id);
        helper.assertTrue(feature != null && feature.feature() == Feature.TREE && feature.config() instanceof TreeConfiguration, "Crop does not reference a real vanilla tree configured feature");
        var config = (TreeConfiguration)feature.config(); var nativeTrunk = config.trunkProvider.getState(RandomSource.create(0), BlockPos.ZERO).getBlock();
        var parts = crop.getList("components", Tag.TAG_COMPOUND); boolean trunk = false, foliage = false;
        for (var value : parts) {
            var state = NbtUtils.readBlockState(helper.getLevel().registryAccess().lookupOrThrow(Registries.BLOCK), ((CompoundTag)value).getCompound("state"));
            trunk |= state.is(nativeTrunk); foliage |= state.is(BlockTags.LEAVES);
        }
        helper.assertTrue(trunk && foliage && crop.getInt("required") == AstralInternalTreeExecution.BASE_GROWTH_TICKS + parts.size() * 2,
                "Native trunk/foliage configuration or real component-dependent growth duration was replaced with a sample wood table");
    }
    private static BlockState matureLastNativeLog(GameTestHelper helper, AstralAdvancedMachineBlockEntity machine) {
        var state = machine.process().copy(); var crop = state.getCompound(CROP).copy(); CompoundTag selected = null; BlockState log = null;
        for (var value : crop.getList("components", Tag.TAG_COMPOUND)) {
            var part = (CompoundTag)value; var block = NbtUtils.readBlockState(helper.getLevel().registryAccess().lookupOrThrow(Registries.BLOCK), part.getCompound("state"));
            if (block.is(BlockTags.LOGS)) { selected = part.copy(); log = block; break; }
        }
        helper.assertTrue(selected != null, "Native paid tree has no actual log component");
        var remaining = new ListTag(); remaining.add(selected); crop.put("components", remaining); crop.putInt("growth", crop.getInt("required")); crop.putLong("cycles", 64);
        state.put(CROP, crop); state.remove("nursery_last_tick"); machine.state(state); return log;
    }
    /** Select only random state, never change native harvest/break configuration or fabricate output. */
    private static long collectionSeed(AstralAdvancedMachineBlockEntity machine, boolean requireHarvest, boolean requireBreak) {
        return collectionSeed(machine, requireHarvest, requireBreak, AstralTreeExecution.MAX_CYCLES_PER_TICK);
    }
    private static long collectionSeed(AstralAdvancedMachineBlockEntity machine, boolean requireHarvest, boolean requireBreak, int attempts) {
        int weight = Math.max(1, machine.process().getCompound(CROP).getList("components", Tag.TAG_COMPOUND).getCompound(0).getInt("weight"));
        for (long seed = 0; seed < 2_000_000; seed++) {
            var random = nextRandom(seed); double starlight = 0;
            for (var packet : machine.receivedPackets()) starlight += MiscUtil.roundChanced(packet.amount(), random);
            if (machine.server().canSeeSky(machine.getBlockPos().above()) && DayTimeHelper.isNight(machine.server()))
                starlight += MiscUtil.roundChanced(DayTimeHelper.getCurrentDaytimeDistribution(machine.server()) * .4F, random);
            MiscUtil.roundChanced((float)Math.min(Integer.MAX_VALUE, starlight * .75D), random);
            for (int i = 0; i < attempts; i++) {
                if (random.nextFloat() >= 1F / TileTreeBeacon.CONFIG.productionPivot.getAsInt()) continue;
                random.nextInt(weight);
                boolean harvest = random.nextInt(Math.max(1, TileTreeBeacon.CONFIG.harvestChance.getAsInt())) == 0;
                boolean dissipate = random.nextInt(Math.max(1, TileTreeBeacon.CONFIG.breakChance.getAsInt())) == 0;
                if (!harvest && !dissipate) continue;
                if ((!requireHarvest || harvest) && (!requireBreak || dissipate)) return seed;
                break; // Production commits the first real harvest/dissipation event.
            }
        }
        throw new AssertionError("Could not select deterministic native tree collection rolls");
    }
    private static RandomSource nextRandom(long state) {
        long value = state + 0x9E3779B97F4A7C15L; value = (value ^ value >>> 30) * 0xBF58476D1CE4E5B9L;
        value = (value ^ value >>> 27) * 0x94D049BB133111EBL; return RandomSource.create(value ^ value >>> 31);
    }
    private static void seedMachine(AstralAdvancedMachineBlockEntity machine, long seed) {
        var saved = machine.saveWithoutMetadata(machine.server().registryAccess()); var data = saved.getCompound(AstralAdvancedMachineBlockEntity.STATE_TAG);
        data.putBoolean("random_initialized", true); data.putLong("random_state", seed); data.putLong("last_work_tick", Long.MIN_VALUE);
        machine.loadWithComponents(saved, machine.server().registryAccess());
    }
    private static Map<BlockPos, BlockState> snapshot(AstralAdvancedMachineBlockEntity machine) {
        Map<BlockPos, BlockState> result = new LinkedHashMap<>(); var pos = machine.getBlockPos();
        for (int x = -2; x <= 2; x++) for (int y = -1; y <= 4; y++) for (int z = -2; z <= 2; z++) {
            var at = pos.offset(x, y, z); if (!at.equals(pos)) result.put(at, machine.server().getBlockState(at));
        } return result;
    }
    private static void assertWorld(GameTestHelper helper, AstralAdvancedMachineBlockEntity machine, Map<BlockPos, BlockState> before) {
        for (var entry : before.entrySet()) helper.assertTrue(machine.server().getBlockState(entry.getKey()).equals(entry.getValue()), "Internal native growth or collection changed external block " + entry.getKey());
    }
    private static void assertNoActorNeeded(GameTestHelper helper, AstralAdvancedMachineBlockEntity machine, UUID owner) {
        long energy = machine.getNativeEnergyContainer().getEnergy(); var crop = machine.process().getCompound(CROP).copy();
        helper.assertTrue(tick(machine) && machine.operator() == null && machine.stack(SEED).getCount() == 1
                        && machine.process().getCompound(CROP).getInt("growth") == crop.getInt("growth") + 1
                        && machine.process().getCompound(CROP).getList("components", Tag.TAG_COMPOUND).equals(crop.getList("components", Tag.TAG_COMPOUND))
                        && energy - machine.getNativeEnergyContainer().getEnergy() == fee(machine)
                        && machine.saveWithoutMetadata(helper.getLevel().registryAccess()).getCompound(AstralAdvancedMachineBlockEntity.STATE_TAG).getUUID("operator").equals(owner),
                "Internal nursery still requires a live/same-dimension actor, skipped its fee, or rebound to a nearby visitor");
    }
    private static IContentsListener replaceListener(BasicInventorySlot slot, Runnable after) {
        try { var field = BasicInventorySlot.class.getDeclaredField("listener"); field.setAccessible(true); var previous = (IContentsListener)field.get(slot);
            field.set(slot, (IContentsListener)() -> { previous.onContentsChanged(); after.run(); }); return previous;
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    private static void restoreListener(BasicInventorySlot slot, IContentsListener listener) {
        try { var field = BasicInventorySlot.class.getDeclaredField("listener"); field.setAccessible(true); field.set(slot, listener); }
        catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    private static final class Scope implements GameTestListener {
        final Owner owner;
        Scope(GameTestHelper helper) { owner = new Owner(helper); helper.testInfo.addListener(this); }
        @Override public void testStructureLoaded(GameTestInfo test) { }
        @Override public void testPassed(GameTestInfo test, GameTestRunner runner) { owner.close(); }
        @Override public void testFailed(GameTestInfo test, GameTestRunner runner) { owner.close(); }
        @Override public void testAddedForRerun(GameTestInfo previous, GameTestInfo retry, GameTestRunner runner) { owner.close(); }
    }
    /** A real ServerPlayer registered in both level and player list, matching the existing world-tree tests. */
    private static final class Owner implements AutoCloseable {
        final ServerPlayer player; final Map<UUID, ServerPlayer> online; final ServerLevel level; private boolean closed;
        @SuppressWarnings("unchecked") Owner(GameTestHelper helper) {
            level = helper.getLevel(); var server = level.getServer(); var profile = new GameProfile(UUID.randomUUID(), "AstralNurseryLab");
            player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), player, CommonListenerCookie.createInitial(profile, false)) {
                @Override public void send(Packet<?> packet) { } @Override public void send(Packet<?> packet, PacketSendListener listener) { }
            };
            try { var field = net.minecraft.server.players.PlayerList.class.getDeclaredField("playersByUUID"); field.setAccessible(true);
                online = (Map<UUID, ServerPlayer>)field.get(server.getPlayerList()); online.put(player.getUUID(), player);
            } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
            var pos = helper.absolutePos(MACHINE); player.setPos(pos.getX() + .5, pos.getY() + 1, pos.getZ() + 2); player.setNoGravity(true); level.addNewPlayer(player);
        }
        @Override public void close() { if (closed) return; closed = true; player.setServerLevel(level); online.remove(player.getUUID(), player); level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED); }
    }
}
