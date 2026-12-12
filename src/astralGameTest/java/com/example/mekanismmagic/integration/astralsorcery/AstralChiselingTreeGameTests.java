package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.MekanismMagic;
import com.mojang.authlib.GameProfile;
import hellfirepvp.astralsorcery.common.component.CrystalAttributesComponent;
import hellfirepvp.astralsorcery.common.entity.ItemEntityChiselAttackable;
import hellfirepvp.astralsorcery.common.event.CrystalPropertyEvent;
import hellfirepvp.astralsorcery.common.item.ArtifactItem;
import hellfirepvp.astralsorcery.common.lib.*;
import hellfirepvp.astralsorcery.common.util.FlagExecutor;
import mekanism.api.IContentsListener;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.Services;
import net.minecraft.server.players.GameProfileCache;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent;
import net.neoforged.neoforge.event.level.BlockGrowFeatureEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.nio.file.Files;
import java.nio.file.Path;

/** Registered native entity oracles and real-world tree fixtures, not fake players or fake native tiles. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AstralChiselingTreeGameTests {
    private static final BlockPos MACHINE = new BlockPos(2, 2, 2), ORACLE = new BlockPos(6, 3, 5);
    private AstralChiselingTreeGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void starmetalAttackMatchesRegisteredNativeEntity(GameTestHelper helper) {
        attackOracle(helper, ItemsAS.STARMETAL_INGOT.toStack().copyWithCount(3), 0);
    }
    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void starmetalAttackUsesTheActualFortuneTool(GameTestHelper helper) {
        attackOracle(helper, ItemsAS.STARMETAL_INGOT.toStack().copyWithCount(3), 3);
    }
    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void crystalSplitMatchesNativeComponentsAndEvent(GameTestHelper helper) {
        attackOracle(helper, crystal(), 0);
    }
    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void crystalSplitMatchesNativeEquippedFortune(GameTestHelper helper) {
        attackOracle(helper, crystal(), 3);
    }
    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void artifactAttackMatchesActualShardComponent(GameTestHelper helper) {
        attackOracle(helper, ArtifactItem.create(RegistriesAS.REGISTRY_ARTIFACT_TYPES.iterator().next()), 3);
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void nativeCrystalEntityUsesEquippedFortuneWhileMachineUsesItsRetainedTool(GameTestHelper helper) {
        var owner = new Owner(helper); var level = helper.getLevel();
        var nativeEntities = new ArrayList<ItemEntityChiselAttackable>(); var expectedDrops = new ArrayList<List<ItemStack>>();
        var positions = new ArrayList<BlockPos>();
        // Select a split whose loss threshold distinguishes equipment level 0 from level 4.
        long seed = 0;
        for (; ; seed++) { var random = RandomSource.create(seed); if (random.nextFloat() >= .5F) continue;
            float loss = random.nextFloat(); if (loss > .18F && loss < .9F) break; }
        try {
            for (int direction = 0; direction < 2; direction++) {
                int heldFortune = direction == 0 ? 0 : 4, inventoryFortune = direction == 0 ? 4 : 0;
                ItemStack held = heldFortune == 0 ? new ItemStack(Items.APPLE) : ItemsAS.CHISEL.toStack();
                if (heldFortune > 0) EnchantmentHelper.updateEnchantments(held, mutable -> mutable.set(level.registryAccess().holderOrThrow(Enchantments.FORTUNE), heldFortune));
                owner.player.setItemInHand(InteractionHand.MAIN_HAND, held);
                ItemStack inventoryTool = ItemsAS.CHISEL.toStack();
                if (inventoryFortune > 0) EnchantmentHelper.updateEnchantments(inventoryTool, mutable -> mutable.set(level.registryAccess().holderOrThrow(Enchantments.FORTUNE), inventoryFortune));
                helper.assertTrue(EnchantmentHelper.getEnchantmentLevel(level.registryAccess().holderOrThrow(Enchantments.FORTUNE), owner.player) == heldFortune,
                        "Real equipment fortune fixture did not establish opposite held/inventory values");
                var source = crystal(); var pos = helper.absolutePos(ORACLE.offset(0, 0, direction * 6));
                var nativeItem = EntitiesAS.ITEM_CRYSTAL.get().create(level); helper.assertTrue(nativeItem != null, "Native crystal entity factory absent");
                nativeItem.setItem(source.copy()); nativeItem.setPos(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5);
                nativeItem.setNoGravity(true); nativeItem.setPickUpDelay(32767); nativeItem.setUnlimitedLifetime();
                helper.assertTrue(level.addFreshEntity(nativeItem), "Opposite-fortune oracle is not an actual world entity");
                nativeItem.getRandom().setSeed(seed);
                // The native real-entity oracle retains its equipment query. The inventory machine is
                // explicitly different: it uses only its actual chisel, including crystal Fortune.
                var nativeEquivalentTool = ItemsAS.CHISEL.toStack();
                EnchantmentHelper.updateEnchantments(nativeEquivalentTool, mutable -> mutable.set(level.registryAccess().holderOrThrow(Enchantments.FORTUNE), heldFortune));
                var result = AstralChiselingExecution.plan(level.registryAccess(), source, nativeEquivalentTool, RandomSource.create(seed));
                var inventoryResult = AstralChiselingExecution.plan(level.registryAccess(), source, inventoryTool.copy(), RandomSource.create(seed));
                helper.assertTrue(!ItemStack.matches(result.remaining(), inventoryResult.remaining()) || !equalMultiset(result.outputs(), inventoryResult.outputs()),
                        "Opposite Fortune fixture no longer distinguishes native equipment from the machine's retained tool");
                nativeItem.onAttack(owner.player, inventoryTool);
                helper.assertTrue(ItemStack.matches(result.remaining(), nativeItem.isRemoved() ? ItemStack.EMPTY : nativeItem.getItem())
                        && inventoryTool.getDamageValue() == result.toolDamage() && ItemStack.matches(owner.player.getMainHandItem(), held),
                        "Native entity stopped using actual equipment Fortune (held=" + heldFortune + ", inventory=" + inventoryFortune + ")");
                nativeEntities.add(nativeItem); positions.add(pos); expectedDrops.add(result.outputs());
            }
        } catch (Throwable failure) { nativeEntities.forEach(Entity::discard); owner.close(); throw failure; }
        helper.runAfterDelay(3, () -> {
            try {
                for (int index = 0; index < positions.size(); index++) {
                    var nativeItem = nativeEntities.get(index);
                    var actual = level.getEntitiesOfClass(ItemEntity.class, new AABB(positions.get(index)).inflate(2), entity -> entity != nativeItem && !entity.getItem().isEmpty())
                            .stream().map(entity -> entity.getItem().copy()).toList();
                    helper.assertTrue(equalMultiset(actual, expectedDrops.get(index)), "Opposite equipped/inventory fortune changed native split output components");
                }
                helper.succeed();
            } finally { for (var pos : positions) level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2)).forEach(Entity::discard); owner.close(); }
        });
    }

    private static void attackOracle(GameTestHelper helper, ItemStack source, int fortune) {
        var owner = new Owner(helper); var level = helper.getLevel(); var pos = helper.absolutePos(ORACLE);
        ItemStack tool = ItemsAS.CHISEL.toStack();
        EnchantmentHelper.updateEnchantments(tool, mutable -> mutable.set(level.registryAccess().holderOrThrow(Enchantments.FORTUNE), fortune));
        // Equipping the test's real player is the native oracle. Product code never swaps player equipment.
        owner.player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        ItemEntityChiselAttackable nativeItem = switch (AstralChiselingExecution.mode(source)) {
            case STARMETAL -> EntitiesAS.ITEM_STARMETAL.get().create(level);
            case CRYSTAL -> EntitiesAS.ITEM_CRYSTAL.get().create(level);
            case ARTIFACT -> EntitiesAS.ITEM_ARTIFACT.get().create(level);
            default -> throw new AssertionError("Invalid native oracle material");
        };
        helper.assertTrue(nativeItem != null, "Real native item factory absent");
        nativeItem.setItem(source.copy()); nativeItem.setPos(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5);
        nativeItem.setNoGravity(true); nativeItem.setPickUpDelay(32767); nativeItem.setUnlimitedLifetime();
        helper.assertTrue(level.addFreshEntity(nativeItem), "Oracle is not a registered actual world entity");
        long seed = 0; while (RandomSource.create(seed).nextFloat() >= .35F) seed++;
        nativeItem.getRandom().setSeed(seed); var splitEvents = new AtomicInteger();
        Consumer<CrystalPropertyEvent.Split> listener = event -> { if (event.getType() == CrystalPropertyEvent.Split.Type.CHISEL_SPLIT_CRYSTAL) splitEvents.incrementAndGet(); };
        NeoForge.EVENT_BUS.addListener(listener);
        AstralChiselingExecution.AttackResult expected;
        try {
            expected = AstralChiselingExecution.plan(level.registryAccess(), source.copy(), tool.copy(), RandomSource.create(seed));
            nativeItem.onAttack(owner.player, tool);
        } finally { NeoForge.EVENT_BUS.unregister(listener); }
        helper.assertTrue(ItemStack.matches(expected.remaining(), nativeItem.isRemoved() ? ItemStack.EMPTY : nativeItem.getItem())
                && tool.getDamageValue() == expected.toolDamage(), "Native attack remaining/tool damage differs");
        if (source.is(ItemsAS.ROCK_CRYSTAL)) helper.assertTrue(splitEvents.get() == 2, "Native and addon split event paths were not both observed");
        helper.runAfterDelay(3, () -> {
            try {
                var outputs = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2), item -> item != nativeItem && !item.getItem().isEmpty())
                        .stream().map(item -> item.getItem().copy()).toList();
                helper.assertTrue(equalMultiset(outputs, expected.outputs()), "Native world drops differ in count or full components");
                helper.succeed();
            } finally {
                level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2)).forEach(Entity::discard);
                owner.close();
            }
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void identicalMaterialSwapImmediatelyInvalidatesUnpaidStrokeButNormalItemRestoreDoesNot(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            var machine = place(helper, AstralAdvancedMachineKind.STARMETAL_CHISELING_WORKBENCH); machine.rememberOperator(owner.player);
            machine.role(0).setStack(ItemsAS.STARMETAL_INGOT.toStack()); machine.role(43).setStack(ItemsAS.CHISEL.toStack());
            bindStroke(machine, 19); long materialEpoch = machine.materialRevision();
            ItemStack portable = new ItemStack(machine.getBlockState().getBlock()); machine.saveToItem(portable, helper.getLevel().registryAccess());
            var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess()); machine.loadWithComponents(saved, helper.getLevel().registryAccess());
            machine.applyComponentsFromItemStack(portable);
            helper.assertTrue(machine.process().getInt("chisel_ticks") == 19 && machine.materialRevision() >= materialEpoch,
                    "Normal saved/components restoration discarded an unpaid but unchanged stroke");
            var tool = machine.stack(43); machine.role(43).setStack(ItemStack.EMPTY); machine.role(43).setStack(tool.copy());
            helper.assertTrue(!machine.process().contains("chisel_ticks") && machine.getProgress() == 0,
                    "Removing and restoring an identical tool retained the old stroke");
        } helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void partialJournalBlocksAnIdenticalOtherSlotSwapAndPersistsWithoutRefundOrOutput(GameTestHelper helper) {
        var machine = place(helper, AstralAdvancedMachineKind.STARMETAL_CHISELING_WORKBENCH);
        machine.role(0).setStack(ItemsAS.STARMETAL_INGOT.toStack()); machine.role(43).setStack(ItemsAS.CHISEL.toStack());
        var tool = machine.stack(43); var worn = tool.copy(); worn.setDamageValue(1);
        var once = new AtomicBoolean(); var original = replaceListener((BasicInventorySlot)machine.role(0), () -> {
            if (!once.compareAndSet(false, true)) return;
            machine.role(43).setStack(ItemStack.EMPTY); machine.role(43).setStack(tool.copy()); machine.onUpdateServer();
        });
        boolean accepted;
        try { var changes = new LinkedHashMap<Integer, ItemStack>(); changes.put(0, ItemStack.EMPTY); changes.put(43, worn);
            machine.setControlType(RedstoneControl.DISABLED); accepted = machine.commit(changes, List.of(ItemsAS.STARDUST.toStack()), Map.of(), Map.of(), Map.of(), new CompoundTag());
        } finally { restoreListener((BasicInventorySlot)machine.role(0), original); machine.setControlType(RedstoneControl.HIGH); }
        var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
        helper.assertTrue(accepted && machine.stack(0).isEmpty() && ItemStack.matches(machine.stack(43), tool)
                && saved.getCompound(AstralAdvancedMachineBlockEntity.STATE_TAG).getCompound("journal").getBoolean("blocked"),
                "A callback identical swap was mistaken for the journal's own physical setter");
        machine.loadWithComponents(saved, helper.getLevel().registryAccess()); machine.onUpdateServer();
        helper.assertTrue(machine.hasUnsettledJournal() && machine.pendingOutputs().isEmpty() && machine.stack(47).isEmpty()
                && machine.stack(0).isEmpty() && ItemStack.matches(machine.stack(43), tool), "Blocked replay charged tool, refunded material or released unpaid result");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void hostReplacementAfterFirstPaymentReplaysOnlyUnpaidAfterImages(GameTestHelper helper) {
        var machine = place(helper, AstralAdvancedMachineKind.STARMETAL_CHISELING_WORKBENCH);
        machine.role(0).setStack(ItemsAS.STARMETAL_INGOT.toStack()); machine.role(43).setStack(ItemsAS.CHISEL.toStack());
        var worn = machine.stack(43); worn.setDamageValue(1); var restored = new AstralAdvancedMachineBlockEntity[1]; var once = new AtomicBoolean();
        var original = replaceListener((BasicInventorySlot)machine.role(0), () -> {
            if (!once.compareAndSet(false, true)) return;
            var save = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
            helper.setBlock(MACHINE, Blocks.AIR); helper.setBlock(MACHINE, AstralAdvancedRegistries.block(AstralAdvancedMachineKind.STARMETAL_CHISELING_WORKBENCH).get());
            restored[0] = helper.getBlockEntity(MACHINE); restored[0].loadWithComponents(save, helper.getLevel().registryAccess());
        });
        try {
            var changes = new LinkedHashMap<Integer, ItemStack>(); changes.put(0, ItemStack.EMPTY); changes.put(43, worn);
            machine.setControlType(RedstoneControl.DISABLED);
            helper.assertTrue(machine.commit(changes, List.of(ItemsAS.STARDUST.toStack()), Map.of(), Map.of(), Map.of(), new CompoundTag()), "Durable journal was not accepted before host callback");
        } finally { restoreListener((BasicInventorySlot)machine.role(0), original); }
        var live = restored[0]; helper.assertTrue(live != null && live.hasUnsettledJournal() && live.stack(0).isEmpty(), "Replacement did not restore first paid image");
        live.setControlType(RedstoneControl.HIGH); live.onUpdateServer(); live.onUpdateServer();
        helper.assertTrue(!live.hasPending() && live.stack(0).isEmpty() && live.stack(43).getDamageValue() == 1
                && live.stack(47).is(ItemsAS.STARDUST) && live.stack(47).getCount() == 1, "Replay repeated first charge or released result more than once");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void toolBreakNotificationIsDeferredAndNeverEquipsTheOperatorsHand(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            var machine = place(helper, AstralAdvancedMachineKind.STARMETAL_CHISELING_WORKBENCH); machine.rememberOperator(owner.player);
            var tool = ItemsAS.CHISEL.toStack(); tool.setDamageValue(tool.getMaxDamage() - 1);
            machine.role(0).setStack(ItemsAS.STARMETAL_INGOT.toStack()); machine.role(43).setStack(tool); bindStroke(machine, 19);
            owner.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.APPLE));
            seedMachine(machine, seedForFirstFloat(.35F)); var notices = new AtomicInteger();
            Consumer<PlayerDestroyItemEvent> listener = event -> { if (event.getEntity() == owner.player) { notices.incrementAndGet(); helper.assertTrue(event.getOriginal().is(ItemsAS.CHISEL), "Break notice lost actual tool"); } };
            NeoForge.EVENT_BUS.addListener(listener);
            try {
                machine.setControlType(RedstoneControl.DISABLED); helper.assertTrue(AstralChiselingExecution.tick(machine), "Last real stroke did not run");
                helper.assertTrue(notices.get() == 0 && machine.stack(43).isEmpty(), "Tool broke before the journal settled its notice");
                var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess()); machine.loadWithComponents(saved, helper.getLevel().registryAccess());
                AstralDeferredEvents.flush(machine); AstralDeferredEvents.flush(machine);
                helper.assertTrue(notices.get() == 1 && owner.player.getMainHandItem().is(Items.APPLE), "Break receipt duplicated or runtime temporarily equipped the operator");
            } finally { NeoForge.EVENT_BUS.unregister(listener); }
        } helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void realSaplingGrowthCreatesClaimsAndRealWorldBlocksNotInventorySamples(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            var machine = place(helper, AstralAdvancedMachineKind.TREE_BEACON_HARVESTER); prepareTree(helper, machine); machine.rememberOperator(owner.player);
            helper.assertTrue(machine.control(owner.player, AstralAdvancedMachineContainer.START), "Real operator failed to arm tree capture");
            var root = machine.target();
            String growth = growFixture(helper, machine);
            var components = machine.process().getList("tree_components", Tag.TAG_COMPOUND);
            helper.assertTrue(!components.isEmpty() && !helper.getLevel().getBlockState(root).is(Blocks.OAK_SAPLING)
                    && machine.role(0) == null && !machine.process().contains("tree_apply"), "Actual planted growth was not captured, or used a sample inventory: " + growth);
            for (var value : components) {
                var entry = (CompoundTag)value; var pos = BlockPos.of(entry.getLong("pos"));
                helper.assertTrue(helper.getLevel().getBlockEntity(pos) == null
                        && helper.getLevel().getBlockState(pos).getBlock() != BlocksAS.TRANSLUCENT_TREE.get(), "Capture created native tiles with a fake beacon owner");
            }
            var first = components.getCompound(0); var pos = BlockPos.of(first.getLong("pos"));
            helper.getLevel().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            machine.setControlType(RedstoneControl.DISABLED); AstralTreeExecution.tick(machine);
            helper.assertTrue(machine.process().getList("tree_components", Tag.TAG_COMPOUND).stream().noneMatch(value -> ((CompoundTag)value).getLong("pos") == pos.asLong()), "Player-broken tree block remained a reusable resource claim");
            var remaining = machine.process().getList("tree_components", Tag.TAG_COMPOUND).copy();
            machine.blockRemoved();
            helper.assertTrue(!machine.process().contains("tree_components") && !machine.process().contains("tree_cycles"), "Real dismantling kept reusable old world claims");
            helper.assertTrue(remaining.stream().anyMatch(value -> !helper.getLevel().getBlockState(BlockPos.of(((CompoundTag)value).getLong("pos"))).isAir()), "Removing machine destroyed the player's actual world tree");
        } helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void actualDestroyAndPhysicalRepositionDropClaimsButKeepPaidWorldTicketsAndOutputs(GameTestHelper helper) {
        try (var owner = new Owner(helper); var profiles = new ProfileServices(helper, owner.player.getGameProfile())) {
            var level = helper.getLevel(); var machine = place(helper, AstralAdvancedMachineKind.TREE_BEACON_HARVESTER);
            prepareTree(helper, machine); machine.rememberOperator(owner.player);
            helper.assertTrue(machine.control(owner.player, AstralAdvancedMachineContainer.START), "Cannot arm real tree-drop fixture");
            String growth = growFixture(helper, machine);
            var components = machine.process().getList("tree_components", Tag.TAG_COMPOUND).copy();
            helper.assertTrue(!components.isEmpty(), "Real growth created no claims for the destroyBlock regression: " + growth);
            var living = new LinkedHashMap<BlockPos, BlockState>();
            for (var value : components) { var pos = BlockPos.of(((CompoundTag)value).getLong("pos")); living.put(pos, level.getBlockState(pos)); }
            var first = living.entrySet().iterator().next();
            var apply = worldTicket(machine, machine.target().above(16), Blocks.AIR.defaultBlockState(), Blocks.OAK_LOG.defaultBlockState()); apply.put("components", new ListTag());
            var cut = worldTicket(machine, first.getKey(), first.getValue(), Blocks.AIR.defaultBlockState());
            var next = machine.process().copy(); next.putLong("tree_cycles", 19); next.put("tree_apply", apply.copy()); next.put("tree_cut", cut.copy());
            // A real accepted journal makes these fixtures paid state before the actual destruction path.
            helper.assertTrue(machine.payWork() && machine.commit(Map.of(), List.of(new ItemStack(Items.OAK_LOG, 2)), Map.of(), Map.of(), Map.of(), next)
                    && machine.pendingOutputs().size() == 1, "Could not establish paid world/output state");
            var kind = machine.kind(); var originalPos = machine.getBlockPos(); var item = machine.getBlockState().getBlock().asItem();
            helper.assertTrue(level.destroyBlock(originalPos, true, owner.player), "Actual player destroyBlock did not remove the machine");
            var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(originalPos).inflate(2), entity -> entity.getItem().is(item));
            helper.assertTrue(drops.size() == 1 && drops.getFirst().getItem().has(DataComponents.BLOCK_ENTITY_DATA), "Actual world item drop did not contain preserved machine data");
            ItemStack portable = ItemStack.parse(level.registryAccess(), drops.getFirst().getItem().save(level.registryAccess())).orElseThrow();
            drops.forEach(Entity::discard);
            var data = portable.get(DataComponents.BLOCK_ENTITY_DATA).copyTag().getCompound(AstralAdvancedMachineBlockEntity.STATE_TAG);
            var process = data.getCompound("process");
            helper.assertTrue(!process.contains("tree_components") && !process.contains("tree_cycles")
                    && !process.contains("tree_claim_machine") && !process.contains("tree_claim_dimension"), "Drop-before-blockRemoved copied reusable world claims into the portable machine");
            helper.assertTrue(process.getCompound("tree_apply").equals(apply) && process.getCompound("tree_cut").equals(cut)
                    && data.getList("paid_outputs", Tag.TAG_COMPOUND).size() == 1, "Releasing claims deleted already-paid tickets or outputs");
            for (var entry : living.entrySet()) helper.assertTrue(level.getBlockState(entry.getKey()).equals(entry.getValue()), "Destroying machine removed its real world tree");

            BlockPos other = helper.absolutePos(new BlockPos(5, 2, 6)); level.setBlockAndUpdate(other.below(), Blocks.STONE.defaultBlockState()); level.setBlockAndUpdate(other, Blocks.AIR.defaultBlockState());
            owner.player.setItemInHand(InteractionHand.MAIN_HAND, portable);
            var hit = new BlockHitResult(Vec3.atCenterOf(other.below()).add(0, .5, 0), Direction.UP, other.below(), false);
            net.minecraft.world.InteractionResult result;
            try { result = ((BlockItem)portable.getItem()).place(new BlockPlaceContext(new UseOnContext(owner.player, InteractionHand.MAIN_HAND, hit))); }
            catch (RuntimeException failure) {
                MekanismMagic.LOGGER.error("Astral real BlockItem placement failed at {}; original={}, operator={}, profileCache={}",
                        other, originalPos, owner.player.getUUID(), level.getServer().getProfileCache(), failure); throw failure;
            }
            helper.assertTrue(result.consumesAction() && level.getBlockEntity(other) instanceof AstralAdvancedMachineBlockEntity, "Actual BlockItem placement did not restore the moved machine");
            var moved = (AstralAdvancedMachineBlockEntity)level.getBlockEntity(other);
            helper.assertTrue(moved.kind() == kind && !moved.process().contains("tree_components") && !moved.process().contains("tree_cycles")
                    && moved.process().getCompound("tree_apply").equals(apply) && moved.process().getCompound("tree_cut").equals(cut)
                    && equalMultiset(moved.pendingOutputs(), List.of(new ItemStack(Items.OAK_LOG, 2))), "Physical moved placement retained claims or lost paid work");
            moved.setControlType(RedstoneControl.HIGH); AstralTreeExecution.finishWorldSteps(moved);
            helper.assertTrue(moved.process().getCompound("tree_apply").equals(apply) && moved.process().getCompound("tree_cut").equals(cut), "Moved machine replayed original-position world tickets");
            for (var entry : living.entrySet()) helper.assertTrue(level.getBlockState(entry.getKey()).equals(entry.getValue()), "Moved placement or maintenance cut the original world tree");
        } helper.succeed();
    }

    private static CompoundTag worldTicket(AstralAdvancedMachineBlockEntity machine, BlockPos position, BlockState before, BlockState after) {
        var ticket = new CompoundTag(); ticket.putString("dimension", machine.server().dimension().location().toString()); ticket.putLong("machine", machine.getBlockPos().asLong());
        var changes = new ListTag(); var change = new CompoundTag(); change.putLong("pos", position.asLong());
        change.put("before", NbtUtils.writeBlockState(before)); change.put("after", NbtUtils.writeBlockState(after)); changes.add(change); ticket.put("changes", changes); return ticket;
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void canceledGrowthAndUnarmedMachinesCannotCaptureOrBill(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            var machine = place(helper, AstralAdvancedMachineKind.TREE_BEACON_HARVESTER); prepareTree(helper, machine); machine.rememberOperator(owner.player);
            var level = helper.getLevel(); var feature = level.registryAccess().lookupOrThrow(Registries.CONFIGURED_FEATURE).getOrThrow(TreeFeatures.OAK);
            long energy = machine.getNativeEnergyContainer().getEnergy();
            NeoForge.EVENT_BUS.post(new BlockGrowFeatureEvent(level, RandomSource.create(2), machine.target(), feature));
            helper.assertTrue(!machine.process().contains("tree_components") && machine.getNativeEnergyContainer().getEnergy() == energy, "Unarmed machine captured natural growth");
            machine.control(owner.player, AstralAdvancedMachineContainer.START);
            Consumer<BlockGrowFeatureEvent> cancel = event -> { if (event.getPos().equals(machine.target())) event.setCanceled(true); };
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, BlockGrowFeatureEvent.class, cancel);
            try { NeoForge.EVENT_BUS.post(new BlockGrowFeatureEvent(level, RandomSource.create(2), machine.target(), feature)); }
            finally { NeoForge.EVENT_BUS.unregister(cancel); }
            helper.assertTrue(!machine.process().contains("tree_components") && machine.getNativeEnergyContainer().getEnergy() == energy
                    && level.getBlockState(machine.target()).is(Blocks.OAK_SAPLING), "Earlier protection cancellation was bypassed or billed");
        } helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void savedWorldTicketNeverLoadsRemoteChunksOrReplaysAtAnotherMachine(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            var machine = place(helper, AstralAdvancedMachineKind.TREE_BEACON_HARVESTER); machine.rememberOperator(owner.player);
            var far = new BlockPos(20_000_000, machine.getBlockPos().getY(), 20_000_000);
            helper.assertTrue(!helper.getLevel().hasChunkAt(far), "Remote test fixture unexpectedly loaded");
            var ticket = new CompoundTag(); ticket.putString("dimension", helper.getLevel().dimension().location().toString()); ticket.putLong("machine", machine.getBlockPos().asLong());
            var changes = new ListTag(); var change = new CompoundTag(); change.putLong("pos", far.asLong());
            change.put("before", NbtUtils.writeBlockState(Blocks.OAK_LOG.defaultBlockState())); change.put("after", NbtUtils.writeBlockState(Blocks.AIR.defaultBlockState())); changes.add(change); ticket.put("changes", changes);
            var state = machine.process().copy(); state.put("tree_cut", ticket); machine.state(state);
            var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess()); machine.loadWithComponents(saved, helper.getLevel().registryAccess());
            long energy = machine.getNativeEnergyContainer().getEnergy(); AstralTreeExecution.finishWorldSteps(machine);
            helper.assertTrue(machine.process().contains("tree_cut") && !helper.getLevel().hasChunkAt(far) && machine.getNativeEnergyContainer().getEnergy() == energy,
                    "Paid maintenance loaded a remote chunk, dropped ticket or billed work again");
            var moved = machine.process().copy(); moved.getCompound("tree_cut").putLong("machine", machine.getBlockPos().above().asLong()); machine.state(moved);
            AstralTreeExecution.finishWorldSteps(machine);
            helper.assertTrue(machine.process().contains("tree_cut") && !helper.getLevel().hasChunkAt(far), "Moved paid ticket was replayed against stale world coordinates");
        } helper.succeed();
    }

    private static void prepareTree(GameTestHelper helper, AstralAdvancedMachineBlockEntity machine) {
        var level = helper.getLevel(); var root = machine.target();
        // Explicit fixture preheat is not runtime chunk forcing by the machine.
        for (int chunkX = (root.getX() - 32) >> 4; chunkX <= (root.getX() + 32) >> 4; chunkX++)
            for (int chunkZ = (root.getZ() - 32) >> 4; chunkZ <= (root.getZ() + 32) >> 4; chunkZ++) level.getChunk(chunkX, chunkZ);
        helper.assertTrue(level.hasChunksAt(root.offset(-32, 0, -32), root.offset(32, 0, 32)), "Fixture failed to preload the full inclusive +/-32 growth area");
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
            level.setBlock(root.offset(x, -1, z), Blocks.DIRT.defaultBlockState(), 3);
            for (int y = 0; y < 18; y++) { var pos = root.offset(x, y, z); if (!pos.equals(machine.getBlockPos())) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3); }
        }
        level.setBlock(root, Blocks.OAK_SAPLING.defaultBlockState().setValue(SaplingBlock.STAGE, 1), 3);
        machine.setControlType(RedstoneControl.DISABLED);
    }
    private static String growFixture(GameTestHelper helper, AstralAdvancedMachineBlockEntity machine) {
        var level = helper.getLevel(); var root = machine.target(); var before = level.getBlockState(root);
        helper.assertTrue(machine.operator() != null && machine.mayWork() && machine.process().getBoolean("armed")
                && level.hasChunksAt(root.offset(-32, 0, -32), root.offset(32, 0, 32)) && level.mayInteract(machine.operator(), root)
                && !level.isOutsideBuildHeight(root) && level.getWorldBorder().isWithinBounds(root), "Real tree fixture failed an operator/power/loaded/permission/border precondition");
        var starts = new AtomicInteger(); var outerEvents = new AtomicInteger(); var afterListener = new ArrayList<String>();
        Consumer<AstralAdvancedMachineEvent> start = event -> { if (event.getMachine() == machine && event.getRecipeId().getPath().equals("tree_capture")) starts.incrementAndGet(); };
        Consumer<BlockGrowFeatureEvent> end = event -> { if (event.getPos().equals(root) && !FlagExecutor.isFlagSet(FlagExecutor.Flag.TREE_GROWTH)) {
            outerEvents.incrementAndGet(); afterListener.add("canceled=" + event.isCanceled() + ",rootAtMonitor=" + level.getBlockState(root));
        } };
        NeoForge.EVENT_BUS.addListener(start); NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, BlockGrowFeatureEvent.class, end);
        try { ((SaplingBlock)Blocks.OAK_SAPLING).advanceTree(level, root, before, RandomSource.create(20)); }
        finally { NeoForge.EVENT_BUS.unregister(start); NeoForge.EVENT_BUS.unregister(end); }
        String diagnostic = "outerEvents=" + outerEvents.get() + ", starts=" + starts.get() + ", before=" + before
                + ", after=" + level.getBlockState(root) + ", monitor=" + afterListener + ", keys=" + machine.process().getAllKeys()
                + ", components=" + machine.process().getList("tree_components", Tag.TAG_COMPOUND).size() + ", status=" + machine.getStatusKey()
                + ", energy=" + machine.getNativeEnergyContainer().getEnergy();
        MekanismMagic.LOGGER.info("Astral real growth fixture: {}", diagnostic); return diagnostic;
    }
    private static AstralAdvancedMachineBlockEntity place(GameTestHelper helper, AstralAdvancedMachineKind kind) {
        helper.setBlock(MACHINE, Blocks.AIR); helper.setBlock(MACHINE, AstralAdvancedRegistries.block(kind).get());
        AstralAdvancedMachineBlockEntity machine = helper.getBlockEntity(MACHINE); machine.getNativeEnergyContainer().setEnergy(2_000_000); machine.setControlType(RedstoneControl.HIGH);
        // These are the original real-world growth/claims fixtures, not the new default internal nursery.
        if (kind.family == AstralAdvancedMachineKind.Family.TREE) { var state = machine.process().copy(); state.putBoolean("internal_mode", false); machine.state(state); }
        return machine;
    }
    private static ItemStack crystal() {
        var stack = ItemsAS.ROCK_CRYSTAL.toStack(); stack.set(DataComponents.CUSTOM_NAME, Component.literal("Native oracle components"));
        stack.set(DataComponentsAS.CRYSTAL_ATTRIBUTES, CrystalAttributesComponent.empty(10, 20).setAttributeTier(CrystalPropertiesAS.SIZE, 3).setAttributeTier(CrystalPropertiesAS.PURITY, 3)); return stack;
    }
    private static boolean equalMultiset(List<ItemStack> actual, List<ItemStack> expected) {
        var remaining = new ArrayList<>(actual); for (var stack : expected) { int found = -1; for (int i = 0; i < remaining.size(); i++) if (ItemStack.matches(remaining.get(i), stack)) { found = i; break; } if (found < 0) return false; remaining.remove(found); } return remaining.isEmpty();
    }
    private static void bindStroke(AstralAdvancedMachineBlockEntity machine, int ticks) {
        var state = machine.process().copy(); state.put("chisel_input", machine.stack(0).save(machine.server().registryAccess())); state.put("chisel_tool", machine.stack(43).save(machine.server().registryAccess())); state.putInt("chisel_ticks", ticks); state.putInt("chisel_tool_rules", 1); state.putLong("chisel_last_tick", Long.MIN_VALUE); machine.state(state); machine.progress(ticks, 20);
    }
    private static long mix(long value) { value = (value ^ value >>> 30) * 0xBF58476D1CE4E5B9L; value = (value ^ value >>> 27) * 0x94D049BB133111EBL; return value ^ value >>> 31; }
    private static long seedForFirstFloat(float threshold) { for (long seed = 0; ; seed++) if (RandomSource.create(mix(seed + 0x9E3779B97F4A7C15L)).nextFloat() < threshold) return seed; }
    private static void seedMachine(AstralAdvancedMachineBlockEntity machine, long seed) { var saved = machine.saveWithoutMetadata(machine.server().registryAccess()); var data = saved.getCompound(AstralAdvancedMachineBlockEntity.STATE_TAG); data.putBoolean("random_initialized", true); data.putLong("random_state", seed); data.putLong("last_work_tick", Long.MIN_VALUE); machine.loadWithComponents(saved, machine.server().registryAccess()); }
    private static IContentsListener replaceListener(BasicInventorySlot slot, Runnable after) {
        try { var field = BasicInventorySlot.class.getDeclaredField("listener"); field.setAccessible(true); var previous = (IContentsListener)field.get(slot); field.set(slot, (IContentsListener)() -> { previous.onContentsChanged(); after.run(); }); return previous; }
        catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
    private static void restoreListener(BasicInventorySlot slot, IContentsListener listener) { try { var field = BasicInventorySlot.class.getDeclaredField("listener"); field.setAccessible(true); field.set(slot, listener); } catch (ReflectiveOperationException error) { throw new AssertionError(error); } }
    /** GameTestServer deliberately omits Services.profileCache; real Mek placement requires its UUID lookup. */
    private static final class ProfileServices implements AutoCloseable {
        private final MinecraftServer server;
        private java.lang.reflect.Field servicesField;
        private Services previous;
        private Path directory;
        private GameProfileCache cache;
        ProfileServices(GameTestHelper helper, GameProfile operator) {
            server = helper.getLevel().getServer();
            try {
                servicesField = MinecraftServer.class.getDeclaredField("services"); servicesField.setAccessible(true);
                previous = (Services)servicesField.get(server);
                directory = Files.createTempDirectory("astral-gametest-profiles-");
                Path file = directory.resolve("usercache.json");
                // Keep the server's real repository, session and signing services; no lookup/player stub.
                cache = new GameProfileCache(previous.profileRepository(), file.toFile()); cache.add(operator);
                helper.assertTrue(Files.isRegularFile(file)
                        && new GameProfileCache(previous.profileRepository(), file.toFile()).get(operator.getId()).filter(operator::equals).isPresent(),
                        "Real vanilla profile cache did not persist the actual operator");
                servicesField.set(server, new Services(previous.sessionService(), previous.servicesKeySet(), previous.profileRepository(), cache));
                helper.assertTrue(server.getProfileCache() == cache
                        && mekanism.common.util.MekanismUtils.getLastKnownUsername(operator.getId()).equals(operator.getName()),
                        "Real Mekanism ownership lookup cannot resolve the test operator");
                MekanismMagic.LOGGER.info("Astral physical placement fixture installed real GameProfileCache for {} (previous cache: {})", operator.getId(), previous.profileCache());
            } catch (ReflectiveOperationException | java.io.IOException failure) {
                close(); throw new AssertionError("Cannot provide the GameTestServer's missing vanilla profile service", failure);
            } catch (RuntimeException | Error failure) { close(); throw failure; }
        }
        @Override public void close() {
            try { if (servicesField != null && previous != null) servicesField.set(server, previous); }
            catch (IllegalAccessException failure) { throw new AssertionError("Cannot restore original GameTestServer services", failure); }
            finally {
                if (cache != null) cache.clearExecutor();
                if (directory != null) {
                    try { Files.deleteIfExists(directory.resolve("usercache.json")); Files.deleteIfExists(directory); }
                    catch (java.io.IOException failure) { MekanismMagic.LOGGER.warn("Could not remove temporary Astral test profile cache {}", directory, failure); }
                }
            }
        }
    }
    private static final class Owner implements AutoCloseable {
        final ServerPlayer player; final Map<UUID, ServerPlayer> online; final net.minecraft.server.level.ServerLevel level;
        @SuppressWarnings("unchecked") Owner(GameTestHelper helper) {
            level = helper.getLevel(); var server = level.getServer(); var profile = new GameProfile(UUID.randomUUID(), "AstralWorldLab");
            player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), player, CommonListenerCookie.createInitial(profile, false)) { @Override public void send(Packet<?> packet) { } @Override public void send(Packet<?> packet, PacketSendListener listener) { } };
            try { var field = net.minecraft.server.players.PlayerList.class.getDeclaredField("playersByUUID"); field.setAccessible(true); online = (Map<UUID, ServerPlayer>)field.get(server.getPlayerList()); online.put(player.getUUID(), player); } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
            var pos = helper.absolutePos(MACHINE); player.setPos(pos.getX() + .5, pos.getY() + 1, pos.getZ() + 2); level.addNewPlayer(player);
        }
        @Override public void close() { online.remove(player.getUUID(), player); level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED); }
    }
}
