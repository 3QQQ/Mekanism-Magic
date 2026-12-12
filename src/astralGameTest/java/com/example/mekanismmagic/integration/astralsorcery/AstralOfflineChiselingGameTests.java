package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.MekanismMagic;
import com.mojang.authlib.GameProfile;
import hellfirepvp.astralsorcery.common.component.CrystalAttributesComponent;
import hellfirepvp.astralsorcery.common.event.CrystalPropertyEvent;
import hellfirepvp.astralsorcery.common.item.ArtifactItem;
import hellfirepvp.astralsorcery.common.lib.CrystalPropertiesAS;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.ItemsAS;
import hellfirepvp.astralsorcery.common.lib.RegistriesAS;
import mekanism.api.IContentsListener;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/** Inventory tools, original split events and paid journals work without borrowing an actual player. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AstralOfflineChiselingGameTests {
    private static final BlockPos MACHINE = new BlockPos(2, 2, 2);
    private static final long STEP = 0x9E3779B97F4A7C15L;
    private AstralOfflineChiselingGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void allThreeInventoryModesUseRealToolFortuneWithoutAnyOwner(GameTestHelper helper) {
        for (var source : sources()) {
            var machine = place(helper);
            helper.assertTrue(machine.boundOperatorId() == null, "Ownerless fixture acquired a fabricated player");
            onePaidStroke(helper, machine, source, tool(helper, 4), chooseSplitSeed());
            helper.assertTrue(machine.boundOperatorId() == null, "Internal processing invented an owner binding");
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 100)
    public static void actualOwnerlessServerTicksPayTheWholeTwentyTickStrokeAndSaveOneOutcome(GameTestHelper helper) {
        var machine = place(helper); machine.role(0).setStack(ItemsAS.STARMETAL_INGOT.toStack()); machine.role(43).setStack(tool(helper, 0));
        seedMachine(machine, chooseSplitSeed()); long energy = machine.getNativeEnergyContainer().getEnergy();
        machine.setControlType(RedstoneControl.DISABLED);
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(outputs(machine).stream().filter(stack -> stack.is(ItemsAS.STARDUST))
                        .mapToInt(ItemStack::getCount).sum() == 1, "Waiting for a full real ownerless server-ticked stroke"))
                .thenExecute(() -> {
                    machine.setControlType(RedstoneControl.HIGH);
                    helper.assertTrue(machine.stack(0).isEmpty() && machine.stack(43).getDamageValue() == 1
                                    && machine.boundOperatorId() == null
                                    && machine.getNativeEnergyContainer().getEnergy() == energy - 20L * AstralAdvancedMachineBlockEntity.BASE_ENERGY_PER_TICK,
                            "Ownerless real server processing skipped a tick, input or true chisel wear");
                    var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess()); machine.loadWithComponents(saved, helper.getLevel().registryAccess());
                    machine.onUpdateServer(); machine.onUpdateServer();
                    helper.assertTrue(outputs(machine).stream().filter(stack -> stack.is(ItemsAS.STARDUST)).mapToInt(ItemStack::getCount).sum() == 1,
                            "Ownerless completed outcome was replayed by a real saved reload");
                }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void offlineOwnerDoesNotBlockMetalCrystalOrArtifactWork(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            for (var source : sources()) {
                var machine = place(helper); machine.rememberOperator(owner.player);
                owner.online.remove(owner.player.getUUID());
                onePaidStroke(helper, machine, source, tool(helper, 3), chooseSplitSeed());
                helper.assertTrue(machine.boundOperatorId().equals(owner.player.getUUID()), "Paid work replaced its original notification recipient");
                owner.online.put(owner.player.getUUID(), owner.player);
            }
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void otherDimensionAndCreativeEquipmentCannotChangeTheMachineFortuneOrDurability(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            var other = helper.getLevel().getServer().getLevel(Level.NETHER);
            helper.assertTrue(other != null, "Real second dimension is absent");
            owner.player.setGameMode(GameType.CREATIVE);
            var held = tool(helper, 10); owner.player.setItemInHand(InteractionHand.MAIN_HAND, held);
            for (var source : sources()) {
                owner.player.setServerLevel(owner.level);
                var machine = place(helper); machine.rememberOperator(owner.player); owner.player.setServerLevel(other);
                onePaidStroke(helper, machine, source, tool(helper, 0), chooseSplitSeed());
                helper.assertTrue(ItemStack.matches(held, owner.player.getMainHandItem()), "Machine temporarily equipped or damaged its owner's hand");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void crystalFortuneComesFromTheRetainedChiselAndStillPublishesTheNativeSplitEvent(GameTestHelper helper) {
        var machine = place(helper); var events = new AtomicInteger(); var tool = tool(helper, 4); var source = crystal();
        Consumer<CrystalPropertyEvent.Split> listener = event -> {
            if (event.getType() == CrystalPropertyEvent.Split.Type.CHISEL_SPLIT_CRYSTAL) events.incrementAndGet();
        };
        NeoForge.EVENT_BUS.addListener(listener);
        try {
            long seed = chooseSplitSeed();
            var withFortune = AstralChiselingExecution.plan(helper.getLevel().registryAccess(), source, tool, random(seed));
            var withoutFortune = AstralChiselingExecution.plan(helper.getLevel().registryAccess(), source, tool(helper, 0), random(seed));
            helper.assertTrue(!equalMultiset(withFortune.outputs(), withoutFortune.outputs()), "Seed did not distinguish native Fortune loss probabilities");
            events.set(0);
            machine.role(0).setStack(source); machine.role(43).setStack(tool); bindStroke(machine, 19); seedMachine(machine, seed);
            machine.setControlType(RedstoneControl.DISABLED);
            helper.assertTrue(AstralChiselingExecution.tick(machine) && events.get() == 1,
                    "Ownerless crystal processing bypassed or duplicated the actual native Split event");
            machine.setControlType(RedstoneControl.HIGH); machine.onUpdateServer();
            helper.assertTrue(equalMultiset(outputs(machine), withFortune.outputs()) && ItemStack.matches(machine.stack(0), withFortune.remaining()),
                    "Actual inventory Fortune was replaced with absent-player or equipment Fortune");
        } finally { NeoForge.EVENT_BUS.unregister(listener); }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void blockedOwnerlessOutputAndSavedUnpaidStrokeKeepEveryRealCostAndComponent(GameTestHelper helper) {
        var machine = place(helper); var source = ItemsAS.STARMETAL_INGOT.toStack().copyWithCount(3); var tool = tool(helper, 3);
        machine.role(0).setStack(source); machine.role(43).setStack(tool); bindStroke(machine, 19); seedMachine(machine, chooseSplitSeed());
        for (int i = 47; i < 51; i++) machine.role(i).setStack(new ItemStack(Items.DIRT, 64));
        long energy = machine.getNativeEnergyContainer().getEnergy(); machine.setControlType(RedstoneControl.DISABLED);
        helper.assertTrue(!AstralChiselingExecution.tick(machine) && machine.getNativeEnergyContainer().getEnergy() == energy
                        && machine.process().getInt("chisel_ticks") == 19 && ItemStack.matches(source, machine.stack(0)) && ItemStack.matches(tool, machine.stack(43)),
                "Blocked ownerless output spent work, material or durability");
        var save = machine.saveWithoutMetadata(helper.getLevel().registryAccess()); machine.loadWithComponents(save, helper.getLevel().registryAccess());
        machine.role(47).setStack(ItemStack.EMPTY);
        // Output changes do not alter the material/tool stroke binding.
        var expected = AstralChiselingExecution.plan(helper.getLevel().registryAccess(), source, tool, random(chooseSplitSeed()));
        helper.assertTrue(AstralChiselingExecution.tick(machine), "Saved ownerless stroke stalled after freeing real output capacity");
        machine.setControlType(RedstoneControl.HIGH); machine.onUpdateServer();
        helper.assertTrue(machine.getNativeEnergyContainer().getEnergy() == energy - AstralAdvancedMachineBlockEntity.BASE_ENERGY_PER_TICK
                        && ItemStack.matches(expected.remaining(), machine.stack(0))
                        && machine.stack(43).getDamageValue() == tool.getDamageValue() + expected.toolDamage()
                        && machine.stack(47).is(ItemsAS.STARDUST),
                "Ownerless reload repeated its saved work or lost tool/components/output");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void offlineToolBreakDoesNotBlockNewBatchesAndOnlyOriginalOwnerGetsOneSettledNotice(GameTestHelper helper) {
        try (var owner = new Owner(helper)) {
            var machine = place(helper); machine.rememberOperator(owner.player);
            var broken = tool(helper, 0); broken.setDamageValue(broken.getMaxDamage() - 1);
            machine.role(0).setStack(ItemsAS.STARMETAL_INGOT.toStack()); machine.role(43).setStack(broken);
            bindStroke(machine, 19); seedMachine(machine, chooseSplitSeed()); owner.online.remove(owner.player.getUUID());
            owner.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.APPLE));
            var notices = new AtomicInteger(); var reloaded = new AtomicBoolean();
            Consumer<PlayerDestroyItemEvent> listener = event -> {
                if (event.getEntity() != owner.player) return;
                notices.incrementAndGet(); helper.assertTrue(ItemStack.matches(event.getOriginal(), broken), "Deferred break lost its exact actual tool components");
                if (reloaded.compareAndSet(false, true)) machine.loadWithComponents(machine.saveWithoutMetadata(helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
            };
            NeoForge.EVENT_BUS.addListener(listener);
            try {
                machine.setControlType(RedstoneControl.DISABLED); helper.assertTrue(AstralChiselingExecution.tick(machine) && machine.stack(43).isEmpty(), "Offline real tool did not break");
                machine.setControlType(RedstoneControl.HIGH); machine.onUpdateServer();
                helper.assertTrue(notices.get() == 0, "Offline machine borrowed an unavailable actual player for its break event");
                machine.loadWithComponents(machine.saveWithoutMetadata(helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
                onePaidStroke(helper, machine, ItemsAS.STARMETAL_INGOT.toStack(), tool(helper, 0), chooseSplitSeed());
                owner.online.put(owner.player.getUUID(), owner.player);
                AstralDeferredEvents.flush(machine); AstralDeferredEvents.flush(machine);
                helper.assertTrue(notices.get() == 1 && reloaded.get() && owner.player.getMainHandItem().is(Items.APPLE),
                        "Pending break blocked a new batch, replayed after reload or equipped the owner's hand");
            } finally { NeoForge.EVENT_BUS.unregister(listener); }
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void ownerlessPaidDebitCallbackReloadAndReentryCannotMintDuplicateProductsOrRefundTools(GameTestHelper helper) {
        var machine = place(helper); var source = ItemsAS.STARMETAL_INGOT.toStack(); var tool = tool(helper, 0);
        machine.role(0).setStack(source); machine.role(43).setStack(tool); bindStroke(machine, 19); seedMachine(machine, chooseSplitSeed());
        var once = new AtomicBoolean(); var slot = (BasicInventorySlot) machine.role(0);
        var original = replaceListener(slot, () -> {
            if (!once.compareAndSet(false, true)) return;
            var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
            machine.loadWithComponents(saved, helper.getLevel().registryAccess()); machine.onUpdateServer();
        });
        long energy = machine.getNativeEnergyContainer().getEnergy();
        try { machine.setControlType(RedstoneControl.DISABLED); helper.assertTrue(AstralChiselingExecution.tick(machine), "Ownerless paid stroke failed before durable commit"); }
        finally { restoreListener(slot, original); machine.setControlType(RedstoneControl.HIGH); }
        machine.onUpdateServer(); machine.onUpdateServer();
        helper.assertTrue(once.get() && !machine.hasUnsettledJournal() && machine.stack(0).isEmpty()
                        && machine.stack(43).getDamageValue() == 1 && machine.stack(47).is(ItemsAS.STARDUST) && machine.stack(47).getCount() == 1
                        && machine.getNativeEnergyContainer().getEnergy() == energy - AstralAdvancedMachineBlockEntity.BASE_ENERGY_PER_TICK,
                "Offline paid callback reload duplicated a result/input or skipped/repeated durability and FE");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void splitListenerReloadCannotUseAnOldInvocationToOverwriteTheNewInventory(GameTestHelper helper) {
        var machine = place(helper); var source = crystal(); var tool = tool(helper, 2);
        machine.role(0).setStack(source); machine.role(43).setStack(tool); bindStroke(machine, 19); seedMachine(machine, chooseSplitSeed());
        var once = new AtomicBoolean();
        Consumer<CrystalPropertyEvent.Split> listener = event -> {
            if (event.getType() != CrystalPropertyEvent.Split.Type.CHISEL_SPLIT_CRYSTAL || !once.compareAndSet(false, true)) return;
            var save = machine.saveWithoutMetadata(helper.getLevel().registryAccess()); machine.loadWithComponents(save, helper.getLevel().registryAccess());
            machine.role(0).setStack(new ItemStack(Items.APPLE));
        };
        NeoForge.EVENT_BUS.addListener(listener);
        try { machine.setControlType(RedstoneControl.DISABLED); helper.assertTrue(!AstralChiselingExecution.tick(machine), "Stale split invocation committed after an actual reload"); }
        finally { NeoForge.EVENT_BUS.unregister(listener); machine.setControlType(RedstoneControl.HIGH); }
        helper.assertTrue(once.get() && machine.stack(0).is(Items.APPLE) && ItemStack.matches(tool, machine.stack(43))
                        && outputs(machine).isEmpty() && !machine.hasUnsettledJournal(),
                "Old split callback overwrote a new inventory or released stale paid products");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void legacyPlayerDependentUnpaidStrokeCannotBecomeAOneTickToolBasedSplit(GameTestHelper helper) {
        var machine = place(helper); var source = crystal(); var tool = tool(helper, 4);
        machine.role(0).setStack(source); machine.role(43).setStack(tool); bindStroke(machine, 19);
        var legacy = machine.process().copy(); legacy.remove("chisel_tool_rules"); machine.state(legacy); seedMachine(machine, chooseSplitSeed());
        long energy = machine.getNativeEnergyContainer().getEnergy(); machine.setControlType(RedstoneControl.DISABLED);
        helper.assertTrue(AstralChiselingExecution.tick(machine) && machine.process().getInt("chisel_ticks") == 1
                        && machine.process().getInt("chisel_tool_rules") == 1 && ItemStack.matches(source, machine.stack(0))
                        && ItemStack.matches(tool, machine.stack(43)) && outputs(machine).isEmpty()
                        && machine.getNativeEnergyContainer().getEnergy() == energy - AstralAdvancedMachineBlockEntity.BASE_ENERGY_PER_TICK,
                "A legacy equipment-dependent unpaid stroke inherited the new tool-only Fortune result");
        machine.setControlType(RedstoneControl.HIGH); helper.succeed();
    }

    private static void onePaidStroke(GameTestHelper helper, AstralAdvancedMachineBlockEntity machine, ItemStack source, ItemStack tool, long seed) {
        for (int i = 47; i < 51; i++) machine.role(i).setStack(ItemStack.EMPTY);
        machine.role(0).setStack(source.copy()); machine.role(43).setStack(tool.copy());
        bindStroke(machine, 19); seedMachine(machine, seed);
        var expected = AstralChiselingExecution.plan(helper.getLevel().registryAccess(), source.copy(), tool.copy(), random(seed));
        long energy = machine.getNativeEnergyContainer().getEnergy();
        machine.setControlType(RedstoneControl.DISABLED);
        helper.assertTrue(AstralChiselingExecution.tick(machine), "Actual inventory stroke required a player: " + AstralChiselingExecution.mode(source));
        machine.setControlType(RedstoneControl.HIGH); machine.onUpdateServer();
        helper.assertTrue(ItemStack.matches(expected.remaining(), machine.stack(0)) && equalMultiset(outputs(machine), expected.outputs()),
                "Owner state or equipment changed native input loss, split components or product counts");
        var expectedTool = tool.copy(); expectedTool.setDamageValue(tool.getDamageValue() + expected.toolDamage());
        helper.assertTrue(ItemStack.matches(expectedTool, machine.stack(43))
                        && machine.getNativeEnergyContainer().getEnergy() == energy - AstralAdvancedMachineBlockEntity.BASE_ENERGY_PER_TICK,
                "Owner state skipped/changed the real retained tool durability or paid final tick");
    }
    private static AstralAdvancedMachineBlockEntity place(GameTestHelper helper) {
        helper.setBlock(MACHINE, Blocks.AIR); helper.setBlock(MACHINE, AstralAdvancedRegistries.block(AstralAdvancedMachineKind.STARMETAL_CHISELING_WORKBENCH).get());
        AstralAdvancedMachineBlockEntity machine = helper.getBlockEntity(MACHINE); machine.getNativeEnergyContainer().setEnergy(2_000_000); machine.setControlType(RedstoneControl.HIGH); return machine;
    }
    private static ItemStack tool(GameTestHelper helper, int fortune) {
        var stack = ItemsAS.CHISEL.toStack(); stack.set(DataComponents.CUSTOM_NAME, Component.literal("Actual retained Fortune " + fortune));
        EnchantmentHelper.updateEnchantments(stack, mutable -> mutable.set(helper.getLevel().registryAccess().holderOrThrow(Enchantments.FORTUNE), fortune)); return stack;
    }
    private static ItemStack crystal() {
        var stack = ItemsAS.ROCK_CRYSTAL.toStack(); stack.set(DataComponents.CUSTOM_NAME, Component.literal("Actual internal crystal"));
        stack.set(DataComponentsAS.CRYSTAL_ATTRIBUTES, CrystalAttributesComponent.empty(10, 20).setAttributeTier(CrystalPropertiesAS.SIZE, 3).setAttributeTier(CrystalPropertiesAS.PURITY, 3)); return stack;
    }
    private static List<ItemStack> sources() { return List.of(ItemsAS.STARMETAL_INGOT.toStack().copyWithCount(3), crystal(), ArtifactItem.create(RegistriesAS.REGISTRY_ARTIFACT_TYPES.iterator().next())); }
    private static List<ItemStack> outputs(AstralAdvancedMachineBlockEntity machine) {
        var all = new ArrayList<>(machine.pendingOutputs()); for (int i = 47; i < 51; i++) if (!machine.stack(i).isEmpty()) all.add(machine.stack(i)); return all;
    }
    private static boolean equalMultiset(List<ItemStack> actual, List<ItemStack> expected) {
        var remaining = new ArrayList<>(actual);
        for (var stack : expected) { int found = -1; for (int i = 0; i < remaining.size(); i++) if (ItemStack.matches(remaining.get(i), stack)) { found = i; break; } if (found < 0) return false; remaining.remove(found); }
        return remaining.isEmpty();
    }
    private static long chooseSplitSeed() {
        for (long seed = 0; ; seed++) { var random = random(seed); if (random.nextFloat() >= .35F) continue; float loss = random.nextFloat(); if (loss > .18F && loss < .7F) return seed; }
    }
    private static RandomSource random(long state) { long value = state + STEP; value = (value ^ value >>> 30) * 0xBF58476D1CE4E5B9L; value = (value ^ value >>> 27) * 0x94D049BB133111EBL; return RandomSource.create(value ^ value >>> 31); }
    private static void seedMachine(AstralAdvancedMachineBlockEntity machine, long seed) {
        var save = machine.saveWithoutMetadata(machine.server().registryAccess()); var data = save.getCompound(AstralAdvancedMachineBlockEntity.STATE_TAG);
        data.putBoolean("random_initialized", true); data.putLong("random_state", seed); data.putLong("last_work_tick", Long.MIN_VALUE);
        machine.loadWithComponents(save, machine.server().registryAccess());
    }
    private static void bindStroke(AstralAdvancedMachineBlockEntity machine, int ticks) {
        var state = machine.process().copy(); state.put("chisel_input", machine.stack(0).save(machine.server().registryAccess())); state.put("chisel_tool", machine.stack(43).save(machine.server().registryAccess()));
        state.putInt("chisel_ticks", ticks); state.putInt("chisel_tool_rules", 1); state.putLong("chisel_last_tick", Long.MIN_VALUE); machine.state(state); machine.progress(ticks, 20);
    }
    private static IContentsListener replaceListener(BasicInventorySlot slot, Runnable callback) {
        try { var field = BasicInventorySlot.class.getDeclaredField("listener"); field.setAccessible(true); var before = (IContentsListener) field.get(slot); field.set(slot, (IContentsListener) () -> { before.onContentsChanged(); callback.run(); }); return before; }
        catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
    private static void restoreListener(BasicInventorySlot slot, IContentsListener listener) {
        try { var field = BasicInventorySlot.class.getDeclaredField("listener"); field.setAccessible(true); field.set(slot, listener); }
        catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
    private static final class Owner implements AutoCloseable {
        final ServerLevel level; final ServerPlayer player; final Map<UUID, ServerPlayer> online;
        @SuppressWarnings("unchecked") Owner(GameTestHelper helper) {
            level = helper.getLevel(); var server = level.getServer(); var profile = new GameProfile(UUID.randomUUID(), "OfflineChiselLab");
            player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), player, CommonListenerCookie.createInitial(profile, false)) {
                @Override public void send(Packet<?> packet) { }
                @Override public void send(Packet<?> packet, PacketSendListener listener) { }
            };
            try { var field = net.minecraft.server.players.PlayerList.class.getDeclaredField("playersByUUID"); field.setAccessible(true); online = (Map<UUID, ServerPlayer>) field.get(server.getPlayerList()); online.put(player.getUUID(), player); }
            catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
            var position = helper.absolutePos(MACHINE); player.setPos(position.getX() + .5, position.getY() + 1, position.getZ() + 2); level.addNewPlayer(player);
        }
        @Override public void close() { player.setServerLevel(level); online.remove(player.getUUID(), player); level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED); }
    }
}
