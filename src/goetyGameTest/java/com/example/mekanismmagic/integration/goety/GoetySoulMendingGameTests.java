package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.api.items.magic.ITotem;
import com.Polarice3.Goety.config.MainConfig;
import com.Polarice3.Goety.common.events.spell.ChangeSoulEnergyEvent;
import com.Polarice3.Goety.utils.SEHelper;
import com.example.mekanismmagic.MekanismMagic;
import com.mojang.authlib.GameProfile;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/** Physical source/target conservation and native Loss semantics on the actual single-block machine. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GoetySoulMendingGameTests {
    private static final BlockPos MACHINE = new BlockPos(4, 2, 4);
    private GoetySoulMendingGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 35)
    public static void defaultHalfSecondConfigurationRepairsOnceAcrossElevenWorldTicks(GameTestHelper helper) {
        var machine = place(helper, MACHINE);
        machine.getTargetSlot().setStack(tool(3));
        machine.getSourceSlot().setStack(totem(100, 100));
        long energy = machine.getNativeEnergyContainer().getEnergy();
        withConfig(1, 0.5D, () -> {
            helper.assertTrue(SoulMendingPolicy.period() == 11, "Native seconds-to-ticks plus one was rounded to ten ticks");
            tick(machine);
        });
        for (int delay = 1; delay <= 10; delay++) {
            int last = delay;
            helper.runAfterDelay(delay, () -> {
                withConfig(1, 0.5D, () -> tick(machine));
                if (last == 10) {
                    helper.assertTrue(machine.getTargetSlot().getStack().getDamageValue() == 2
                                    && ITotem.currentSouls(machine.getSourceSlot().getStack()) == 99
                                    && machine.getNativeEnergyContainer().getEnergy() == energy - 50,
                            "Eleven distinct native world ticks repaired more/less than one point or billed idle waiting ticks");
                    helper.succeed();
                }
            });
        }
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void exactFeeIsInsufficientAndDifferentEnchantmentLevelsHaveTheSameCountMultiplier(GameTestHelper helper) {
        withConfig(1, 0D, () -> {
            var machine = place(helper, MACHINE);
            ItemStack target = tool(3);
            target.enchant(helper.getLevel().registryAccess().holderOrThrow(Enchantments.EFFICIENCY), 1);
            target.enchant(helper.getLevel().registryAccess().holderOrThrow(Enchantments.UNBREAKING), 1);
            ItemStack higherLevels = target.copy();
            higherLevels.enchant(helper.getLevel().registryAccess().holderOrThrow(Enchantments.EFFICIENCY), 5);
            higherLevels.enchant(helper.getLevel().registryAccess().holderOrThrow(Enchantments.UNBREAKING), 3);
            helper.assertTrue(SoulMendingPolicy.threshold(helper.getLevel(), target) == 3
                            && SoulMendingPolicy.threshold(helper.getLevel(), higherLevels) == 3,
                    "Fee counted enchantment levels instead of distinct native enchantments");
            machine.getTargetSlot().setStack(higherLevels);
            machine.getSourceSlot().setStack(totem(3, 100));
            long energy = machine.getNativeEnergyContainer().getEnergy();
            tick(machine);
            helper.assertTrue(machine.getMendingStatus() == SoulMendingChamberBlockEntity.Status.INSUFFICIENT
                            && machine.getTargetSlot().getStack().getDamageValue() == 3
                            && ITotem.currentSouls(machine.getSourceSlot().getStack()) == 3
                            && machine.getNativeEnergyContainer().getEnergy() == energy,
                    "Source exactly equal to the native threshold was spent");
            machine.getSourceSlot().setStack(totem(4, 100));
            tick(machine);
            helper.assertTrue(machine.getTargetSlot().getStack().getDamageValue() == 2
                            && ITotem.currentSouls(machine.getSourceSlot().getStack()) == 1
                            && machine.getNativeEnergyContainer().getEnergy() == energy - 50,
                    "Repair did not change exactly one durability and debit its complete three-soul price");
            for (int retry = 0; retry < 10; retry++) tick(machine);
            helper.assertTrue(machine.getTargetSlot().getStack().getDamageValue() == 2, "Same-tick calls bypassed the native repair cadence");
        });
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void slotAdmissionCannotMergeOrBulkMutateStackableTargetsAndSourceTotems(GameTestHelper helper) {
        withConfig(1, 0D, () -> {
            var machine = place(helper, MACHINE);
            ItemStack target = tool(2);
            target.set(DataComponents.MAX_STACK_SIZE, 64);
            ItemStack bulkTarget = target.copyWithCount(2);
            helper.assertTrue(machine.getTargetSlot().insertItem(bulkTarget, Action.EXECUTE, AutomationType.EXTERNAL).getCount() == 2
                            && machine.getTargetSlot().isEmpty(), "Bulk target admission could mutate an entire stack");
            helper.assertTrue(machine.getTargetSlot().insertItem(target, Action.EXECUTE, AutomationType.EXTERNAL).isEmpty()
                            && machine.getTargetSlot().insertItem(target, Action.EXECUTE, AutomationType.EXTERNAL).getCount() == 1
                            && machine.getTargetSlot().getCount() == 1, "Target admission merged another physical item");
            ItemStack source = totem(10, 100);
            source.set(DataComponents.MAX_STACK_SIZE, 64);
            helper.assertTrue(machine.getSourceSlot().insertItem(source.copyWithCount(2), Action.EXECUTE, AutomationType.EXTERNAL).getCount() == 2
                            && machine.getSourceSlot().isEmpty(), "Bulk source admission would modify shared stack soul data");
            helper.assertTrue(machine.getSourceSlot().insertItem(source, Action.EXECUTE, AutomationType.EXTERNAL).isEmpty()
                            && machine.getSourceSlot().insertItem(source, Action.EXECUTE, AutomationType.EXTERNAL).getCount() == 1,
                    "Source admission merged distinct physical totems");
            helper.assertTrue(machine.getTargetSlot().extractItem(1, Action.EXECUTE, AutomationType.EXTERNAL).isEmpty()
                            && machine.getSourceSlot().extractItem(1, Action.EXECUTE, AutomationType.EXTERNAL).isEmpty(),
                    "An external port can steal the committed target or retained energy source");
            tick(machine);
            helper.assertTrue(machine.getTargetSlot().getCount() == 1 && machine.getTargetSlot().getStack().getDamageValue() == 1
                            && machine.getSourceSlot().getCount() == 1 && ITotem.currentSouls(machine.getSourceSlot().getStack()) == 9,
                    "One physical step multiplied a stackable target or source");
            helper.assertTrue(!machine.mekanismMagicSupportsPatternAutomation()
                            && !machine.mekanismMagicCanAdvertisePatterns()
                            && !machine.mekanismMagicMatchesPattern(List.of(), List.of())
                            && machine.mekanismMagicPlanExternalItemInputs(List.of(), List.of()).isEmpty(),
                    "Unvalidated dynamic mending pattern automation was exposed");
        });
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void chargedTotemAndEmptyEnergyTotemRemainDistinctPhysicalItems(GameTestHelper helper) {
        withConfig(0, 0D, () -> {
            var machine = place(helper, MACHINE);
            machine.getTargetSlot().setStack(totem(0, 1));
            machine.getSourceSlot().setStack(totem(1, 100));
            helper.assertTrue(machine.getTargetSlot().getStack() != machine.getSourceSlot().getStack(), "Source and target alias the same object");
            tick(machine);
            helper.assertTrue(machine.getTargetSlot().isEmpty() && ITotem.currentSouls(machine.getPendingOutput()) == 1
                            && machine.getPendingOutput().getCount() == 1 && machine.getSourceSlot().getCount() == 1
                            && ITotem.currentSouls(machine.getSourceSlot().getStack()) == 0,
                    "Charging created souls, destroyed the exhausted source, or returned more than one real target");
            machine.onUpdateServer(); // Paid result can be delivered while redstone remains paused.
            helper.assertTrue(ITotem.currentSouls(machine.getNativeOutputSlot().getStack()) == 1
                            && machine.getSourceSlot().getCount() == 1, "Delivery discarded the empty retained energy totem");
        });
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void completedRealComponentsAndPaidPendingOutputSurviveDropPlacement(GameTestHelper helper) {
        withConfig(1, 0D, () -> {
            var machine = place(helper, MACHINE);
            ItemStack target = tool(1);
            target.set(DataComponents.CUSTOM_NAME, Component.literal("The original repair target"));
            target.set(DataComponents.CUSTOM_DATA, CustomData.of(new CompoundTag()));
            target.set(DataComponents.REPAIR_COST, 7);
            target.enchant(helper.getLevel().registryAccess().holderOrThrow(Enchantments.EFFICIENCY), 3);
            target.enchant(helper.getLevel().registryAccess().holderOrThrow(Enchantments.UNBREAKING), 2);
            ItemStack expected = target.copy();
            expected.setDamageValue(0);
            machine.getTargetSlot().setStack(target);
            machine.getSourceSlot().setStack(totem(100, 100));
            machine.getNativeOutputSlot().setStack(new ItemStack(Items.STONE, 64));
            long energy = machine.getNativeEnergyContainer().getEnergy();
            tick(machine);
            helper.assertTrue(ItemStack.matches(machine.getPendingOutput(), expected)
                            && machine.getTargetSlot().isEmpty() && ITotem.currentSouls(machine.getSourceSlot().getStack()) == 97,
                    "Repair rebuilt the item instead of preserving its real components, or did not commit three souls once");
            var restored = dropAndPlace(helper, machine, new BlockPos(6, 2, 4));
            helper.assertTrue(ItemStack.matches(restored.getPendingOutput(), expected)
                            && ITotem.currentSouls(restored.getSourceSlot().getStack()) == 97,
                    "Drop/place lost the paid target or restored an unspent source");
            restored.getNativeOutputSlot().setStack(ItemStack.EMPTY);
            for (int retry = 0; retry < 10; retry++) restored.onUpdateServer();
            helper.assertTrue(ItemStack.matches(restored.getNativeOutputSlot().getStack(), expected)
                            && restored.getPendingOutput().isEmpty() && restored.getTargetSlot().isEmpty()
                            && ITotem.currentSouls(restored.getSourceSlot().getStack()) == 97
                            && restored.getNativeEnergyContainer().getEnergy() == energy - 50,
                    "Paid pending delivery charged, repaired or produced a second target after drop/place");
        });
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void transferGemLossUsesItsActualOwnerAndCancelledLossDoesNotRetry(GameTestHelper helper) {
        withConfig(2, 0D, () -> {
            try (OwnerFixture owner = new OwnerFixture(helper, helper.getLevel())) {
                var machine = place(helper, MACHINE);
                machine.getTargetSlot().setStack(tool(2));
                machine.getSourceSlot().setStack(gem(owner.player.getUUID()));
                AtomicInteger losses = new AtomicInteger();
                Consumer<ChangeSoulEnergyEvent.Loss> cancel = event -> {
                    if (event.getEntity() == owner.player) { losses.incrementAndGet(); event.setCanceled(true); machine.onUpdateServer(); }
                };
                NeoForge.EVENT_BUS.addListener(cancel);
                try {
                    tick(machine);
                    for (int repeat = 0; repeat < 20; repeat++) tick(machine);
                    helper.assertTrue(losses.get() == 1 && SEHelper.getSESouls(owner.player) == 100
                                    && machine.getTargetSlot().getStack().getDamageValue() == 1
                                    && machine.getSourceSlot().getStack().is(gem(owner.player.getUUID()).getItem()),
                            "Native cancelled Loss was bypassed, inferred as failure and retried, or repaired more than one point");
                } finally { NeoForge.EVENT_BUS.unregister(cancel); }
                var charged = place(helper, new BlockPos(6, 2, 4));
                charged.getTargetSlot().setStack(tool(2));
                charged.getSourceSlot().setStack(gem(owner.player.getUUID()));
                tick(charged);
                helper.assertTrue(SEHelper.getSESouls(owner.player) == 98 && charged.getTargetSlot().getStack().getDamageValue() == 1,
                        "Valid gem failed to debit its actual owner through the native loss helper");
                owner.disconnect();
                var offline = place(helper, new BlockPos(4, 2, 6));
                offline.getTargetSlot().setStack(tool(2));
                offline.getSourceSlot().setStack(gem(owner.player.getUUID()));
                tick(offline);
                helper.assertTrue(offline.getMendingStatus() == SoulMendingChamberBlockEntity.Status.OFFLINE
                                && offline.getTargetSlot().getStack().getDamageValue() == 2,
                        "Offline gem authority was replaced with another player");
            }
        });
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void foreignLevelInactiveAndInvalidConfigurationCannotSpendPlayerOrItemSouls(GameTestHelper helper) {
        withConfig(1, 0D, () -> {
            ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
            helper.assertTrue(nether != null, "Fixture requires the ordinary Nether level");
            try (OwnerFixture foreign = new OwnerFixture(helper, nether); OwnerFixture inactive = new OwnerFixture(helper, helper.getLevel())) {
                var machine = place(helper, MACHINE);
                machine.getTargetSlot().setStack(tool(2));
                machine.getSourceSlot().setStack(gem(foreign.player.getUUID()));
                tick(machine);
                helper.assertTrue(machine.getMendingStatus() == SoulMendingChamberBlockEntity.Status.OTHER_LEVEL
                                && SEHelper.getSESouls(foreign.player) == 100,
                        "Cross-level gem spent a remote player's souls");
                SEHelper.getCapability(inactive.player).setSEActive(false);
                machine.getSourceSlot().setStack(gem(inactive.player.getUUID()));
                tick(machine);
                helper.assertTrue(machine.getMendingStatus() == SoulMendingChamberBlockEntity.Status.INACTIVE
                                && machine.getTargetSlot().getStack().getDamageValue() == 2,
                        "Inactive Arca binding was treated as a generic owner tank");
                machine.getSourceSlot().setStack(totem(100, 100));
                machine.getTargetSlot().getStack().enchant(helper.getLevel().registryAccess().holderOrThrow(Enchantments.EFFICIENCY), 1);
                withConfig(Integer.MAX_VALUE, 0D, () -> tick(machine));
                helper.assertTrue(machine.getMendingStatus() == SoulMendingChamberBlockEntity.Status.INVALID_CONFIG
                                && ITotem.currentSouls(machine.getSourceSlot().getStack()) == 100,
                        "Overflowing configured repair price became a free or negative debit");
                withConfig(1, Double.MAX_VALUE, () -> tick(machine));
                helper.assertTrue(machine.getMendingStatus() == SoulMendingChamberBlockEntity.Status.INVALID_CONFIG,
                        "Overflowing native tick period became a fast/free repair loop");
            }
        });
        helper.succeed();
    }

    private static void withConfig(int cost, double seconds, Runnable action) {
        int oldCost = MainConfig.SoulMenderCost.get();
        double oldSeconds = MainConfig.SoulMenderSeconds.get();
        try { MainConfig.SoulMenderCost.set(cost); MainConfig.SoulMenderSeconds.set(seconds); action.run(); }
        finally { MainConfig.SoulMenderCost.set(oldCost); MainConfig.SoulMenderSeconds.set(oldSeconds); }
    }
    private static ItemStack tool(int damage) { ItemStack stack = new ItemStack(Items.DIAMOND_PICKAXE); stack.setDamageValue(damage); return stack; }
    private static ItemStack totem(int souls, int maximum) {
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("goety", "totem_of_souls")));
        ITotem.setMaxSoulAmount(stack, maximum); ITotem.setSoulsamount(stack, souls); return stack;
    }
    private static ItemStack gem(UUID owner) {
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(SoulMendingPolicy.TRANSFER_GEM));
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putUUID("owner", owner)); return stack;
    }
    private static SoulMendingChamberBlockEntity place(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, Blocks.AIR); helper.setBlock(pos, GoetyRegistries.SOUL_MENDING_CHAMBER_BLOCK.get());
        SoulMendingChamberBlockEntity machine = helper.getBlockEntity(pos);
        machine.getNativeEnergyContainer().setEnergy(1_000_000L); machine.setControlType(RedstoneControl.HIGH); return machine;
    }
    private static void tick(SoulMendingChamberBlockEntity machine) {
        machine.setControlType(RedstoneControl.DISABLED);
        try { machine.onUpdateServer(); } finally { machine.setControlType(RedstoneControl.HIGH); }
    }
    private static SoulMendingChamberBlockEntity dropAndPlace(GameTestHelper helper, SoulMendingChamberBlockEntity original, BlockPos target) {
        var drops = new ArrayList<ItemEntity>();
        drops.add(new ItemEntity(helper.getLevel(), original.getBlockPos().getX(), original.getBlockPos().getY(), original.getBlockPos().getZ(),
                new ItemStack(GoetyRegistries.SOUL_MENDING_CHAMBER_BLOCK, 2)));
        original.setRemoved();
        NeoForge.EVENT_BUS.post(new BlockDropsEvent(helper.getLevel(), original.getBlockPos(), original.getBlockState(), original,
                drops, null, ItemStack.EMPTY));
        var stateful = drops.stream().map(ItemEntity::getItem).filter(stack -> stack.has(DataComponents.BLOCK_ENTITY_DATA)).toList();
        helper.assertTrue(stateful.size() == 1 && stateful.getFirst().getCount() == 1, "More than one dropped machine copied mending state");
        ItemStack item = ItemStack.parse(helper.getLevel().registryAccess(), stateful.getFirst().save(helper.getLevel().registryAccess())).orElseThrow();
        helper.getLevel().setBlockAndUpdate(original.getBlockPos(), Blocks.AIR.defaultBlockState());
        var restored = place(helper, target);
        helper.assertTrue(BlockItem.updateCustomBlockEntityTag(helper.getLevel(), null, restored.getBlockPos(), item), "Placement lost mending block state");
        restored.applyComponentsFromItemStack(item); restored.setControlType(RedstoneControl.HIGH); return restored;
    }
    private static final class OwnerFixture implements AutoCloseable {
        final ServerPlayer player;
        final Map<UUID, ServerPlayer> online;
        @SuppressWarnings("unchecked") OwnerFixture(GameTestHelper helper, ServerLevel level) {
            var server = helper.getLevel().getServer();
            var profile = new GameProfile(UUID.randomUUID(), "MendingLab");
            player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), player, CommonListenerCookie.createInitial(profile, false)) {
                @Override public void send(Packet<?> packet) { }
                @Override public void send(Packet<?> packet, PacketSendListener listener) { }
            };
            try { var field = net.minecraft.server.players.PlayerList.class.getDeclaredField("playersByUUID"); field.setAccessible(true);
                online = (Map<UUID, ServerPlayer>) field.get(server.getPlayerList()); online.put(player.getUUID(), player);
            } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
            SEHelper.getCapability(player).setSEActive(true); SEHelper.getCapability(player).setSoulEnergy(100);
        }
        void disconnect() { online.remove(player.getUUID(), player); }
        @Override public void close() { disconnect(); }
    }
}
