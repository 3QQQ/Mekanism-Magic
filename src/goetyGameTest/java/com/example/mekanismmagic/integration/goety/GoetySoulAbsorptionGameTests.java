package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.api.items.magic.ITotem;
import com.Polarice3.Goety.common.events.spell.ChangeSoulEnergyEvent;
import com.Polarice3.Goety.common.crafting.SoulAbsorberRecipes;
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
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/** Real ServerPlayer/Goety attachment and totem routes; only packet transport is discarded. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GoetySoulAbsorptionGameTests {
    private static final BlockPos MACHINE = new BlockPos(4, 2, 4);
    private GoetySoulAbsorptionGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void stackableTotemAdmissionRejectsBatchesAndMergesButKeepsMaterialStacking(GameTestHelper helper) {
        var machine = place(helper, MACHINE);
        var slot = machine.getLogicalSlot(0);
        ItemStack source = totem(7);
        source.set(DataComponents.MAX_STACK_SIZE, 64);
        for (AutomationType automation : new AutomationType[]{AutomationType.EXTERNAL, AutomationType.MANUAL}) {
            ItemStack batch = source.copyWithCount(2);
            helper.assertTrue(slot.insertItem(batch, Action.SIMULATE, automation).getCount() == 2
                            && slot.insertItem(batch, Action.EXECUTE, automation).getCount() == 2 && slot.isEmpty(),
                    "Stackable soul totems were admitted as a shared-component batch");
            helper.assertTrue(slot.insertItem(source, Action.EXECUTE, automation).isEmpty()
                            && slot.insertItem(source, Action.SIMULATE, automation).getCount() == 1
                            && slot.insertItem(source, Action.EXECUTE, automation).getCount() == 1
                            && slot.getCount() == 1 && ITotem.currentSouls(slot.getStack()) == 7,
                    "A second stackable totem merged into the already-owned physical source");
            helper.assertTrue(slot.extractItem(1, Action.SIMULATE, AutomationType.EXTERNAL).isEmpty(),
                    "Totem admission change weakened the native input's external extraction permission");
            helper.assertTrue(ItemStack.matches(slot.extractItem(1, Action.EXECUTE, AutomationType.MANUAL), source)
                            && slot.isEmpty(), "The player could not retrieve the one intact physical totem");
        }
        ItemStack material = material();
        helper.assertTrue(slot.insertItem(material.copyWithCount(16), Action.EXECUTE, AutomationType.EXTERNAL).isEmpty()
                        && slot.insertItem(material.copyWithCount(8), Action.EXECUTE, AutomationType.MANUAL).isEmpty()
                        && slot.getCount() == 24 && ItemStack.isSameItemSameComponents(slot.getStack(), material),
                "Single-totem admission accidentally restricted ordinary material stacks");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void savedMalformedTotemStacksPauseWithoutLosingInventoryOrChargingEnergy(GameTestHelper helper) {
        try (OwnerFixture owner = new OwnerFixture(helper)) {
            var machine = place(helper, MACHINE);
            bind(machine, owner.player.getUUID());
            for (int souls : new int[]{0, 2}) {
                ItemStack malformed = totem(souls);
                malformed.set(DataComponents.MAX_STACK_SIZE, 64);
                malformed.setCount(2);
                // NBT/plugin writes do not use the normal insertion predicate.
                machine.getLogicalSlot(0).setStack(malformed.copy());
                machine.loadWithComponents(machine.saveWithoutMetadata(helper.getLevel().registryAccess()),
                        helper.getLevel().registryAccess());
                long energy = machine.getNativeEnergyContainer().getEnergy();
                long workTick = machine.getLastWorkTick();
                for (int repeat = 0; repeat < 20; repeat++) tickOnce(machine);
                helper.assertTrue(ItemStack.matches(machine.getLogicalSlot(0).getStack(), malformed)
                                && machine.getNativeEnergyContainer().getEnergy() == energy
                                && machine.getLastWorkTick() == workTick && SEHelper.getSESouls(owner.player) == 0
                                && machine.hasInputDoesntProduceOutputWarning(),
                        "Malformed saved totems were drained, cleaned up, billed, or replayed instead of preserved and paused");
                machine.loadWithComponents(machine.saveWithoutMetadata(helper.getLevel().registryAccess()),
                        helper.getLevel().registryAccess());
                helper.assertTrue(ItemStack.matches(machine.getLogicalSlot(0).getStack(), malformed),
                        "Paused malformed totems did not survive another ordinary save/load unchanged");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void singleStackableTotemsKeepNativeOwnerAndInventoryRouting(GameTestHelper helper) {
        try (OwnerFixture owner = new OwnerFixture(helper)) {
            var ledgerMachine = place(helper, MACHINE);
            bind(ledgerMachine, owner.player.getUUID());
            ItemStack source = totem(2);
            source.set(DataComponents.MAX_STACK_SIZE, 64);
            helper.assertTrue(ledgerMachine.getLogicalSlot(0).insertItem(source, Action.EXECUTE,
                    AutomationType.EXTERNAL).isEmpty(), "One stackable totem could not enter the absorption chamber");
            long ledgerEnergy = ledgerMachine.getNativeEnergyContainer().getEnergy();
            tickOnce(ledgerMachine);
            for (int repeat = 0; repeat < 10; repeat++) tickOnce(ledgerMachine);
            helper.assertTrue(SEHelper.getSESouls(owner.player) == 1
                            && ledgerMachine.getLogicalSlot(0).getCount() == 1
                            && ITotem.currentSouls(ledgerMachine.getLogicalSlot(0).getStack()) == 1
                            && ledgerMachine.getNativeEnergyContainer().getEnergy() == ledgerEnergy - 50,
                    "A legal one-unit stackable totem lost one-per-world-tick native owner routing or energy accounting");

            SEHelper.getCapability(owner.player).setSEActive(false);
            ItemStack recipient = totem(0);
            owner.player.getInventory().setItem(0, recipient);
            var inventoryMachine = place(helper, new BlockPos(6, 2, 4));
            bind(inventoryMachine, owner.player.getUUID());
            helper.assertTrue(inventoryMachine.getLogicalSlot(0).insertItem(source, Action.EXECUTE,
                    AutomationType.MANUAL).isEmpty(), "One stackable totem could not enter by manual insertion");
            long inventoryEnergy = inventoryMachine.getNativeEnergyContainer().getEnergy();
            tickOnce(inventoryMachine);
            for (int repeat = 0; repeat < 10; repeat++) tickOnce(inventoryMachine);
            helper.assertTrue(SEHelper.getSESouls(owner.player) == 1 && ITotem.currentSouls(recipient) == 1
                            && inventoryMachine.getLogicalSlot(0).getCount() == 1
                            && ITotem.currentSouls(inventoryMachine.getLogicalSlot(0).getStack()) == 1
                            && inventoryMachine.getNativeEnergyContainer().getEnergy() == inventoryEnergy - 50,
                    "The valid stackable source bypassed the actual recipient totem or replayed its native soul award");
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void materialAwardIsOwnerBoundAndNeverReplayedInOneTickOrOnSameTickLoad(GameTestHelper helper) {
        try (OwnerFixture owner = new OwnerFixture(helper)) {
            var machine = place(helper, MACHINE);
            ItemStack material = material();
            var recipe = SoulAbsorptionRecipeBridge.find(helper.getLevel(), material).orElseThrow();
            helper.assertTrue(!machine.mekanismMagicSupportsPatternAutomation()
                            && !machine.mekanismMagicCanAdvertisePatterns()
                            && !machine.mekanismMagicMatchesPattern(List.of(
                            new com.example.mekanismmagic.api.IMekanismMagicAutomation.PatternStack(material, 1)), List.of())
                            && machine.mekanismMagicPlanExternalItemInputs(List.of(
                            new com.example.mekanismmagic.api.IMekanismMagicAutomation.PatternStack(material, 1)), List.of()).isEmpty(),
                    "Soul absorption advertised item-output patterns or inherited unvalidated external batch planning");
            machine.getLogicalSlot(0).setStack(material.copyWithCount(2));
            long energy = machine.getNativeEnergyContainer().getEnergy();
            // No security owner: no source reservation, FE charge or player award.
            tickOnce(machine);
            helper.assertTrue(machine.getBindingStatus() == SoulAbsorptionChamberBlockEntity.BindingStatus.UNBOUND
                            && machine.getLogicalSlot(0).getCount() == 2 && machine.getNativeEnergyContainer().getEnergy() == energy,
                    "Unbound absorption consumed material or energy");
            bind(machine, owner.player.getUUID());
            resumeLastMaterialTick(helper, machine, recipe, owner.player.getUUID());
            tickOnce(machine);
            helper.assertTrue(SEHelper.getSESouls(owner.player) == recipe.souls() && machine.getLogicalSlot(0).getCount() == 1
                            && machine.getNativeEnergyContainer().getEnergy() == energy - 50,
                    "Material completion did not reserve one input, charge one working tick and award the real owner");
            for (int retry = 0; retry < 20; retry++) tickOnce(machine);
            machine.loadWithComponents(machine.saveWithoutMetadata(helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
            tickOnce(machine);
            helper.assertTrue(SEHelper.getSESouls(owner.player) == recipe.souls() && machine.getLogicalSlot(0).getCount() == 1
                            && machine.getNativeEnergyContainer().getEnergy() == energy - 50,
                    "Repeated update or same-tick saved-state restoration replayed a paid owner award");
            owner.disconnect();
            tickOnce(machine);
            helper.assertTrue(machine.getBindingStatus() == SoulAbsorptionChamberBlockEntity.BindingStatus.OFFLINE
                            && machine.getLogicalSlot(0).getCount() == 1 && machine.getNativeEnergyContainer().getEnergy() == energy - 50,
                    "Unavailable owner was replaced or billed while offline");
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 30)
    public static void totemMovesOneSoulPerWorldTickAndConsumesOnlyTheEmptySourceTotem(GameTestHelper helper) {
        OwnerFixture owner = new OwnerFixture(helper);
        var machine = place(helper, MACHINE);
        bind(machine, owner.player.getUUID());
        ItemStack source = totem(2);
        machine.getLogicalSlot(0).setStack(source);
        long energy = machine.getNativeEnergyContainer().getEnergy();
        try {
            tickOnce(machine);
            for (int retry = 0; retry < 10; retry++) tickOnce(machine);
            helper.assertTrue(SEHelper.getSESouls(owner.player) == 1 && ITotem.currentSouls(machine.getLogicalSlot(0).getStack()) == 1,
                    "Totem transfer exceeded one soul in a world tick or failed to drain its real item data");
        } catch (RuntimeException | Error failure) { owner.close(); throw failure; }
        helper.runAfterDelay(1, () -> {
            try {
                tickOnce(machine);
                helper.assertTrue(SEHelper.getSESouls(owner.player) == 2 && !machine.getLogicalSlot(0).isEmpty()
                                && ITotem.currentSouls(machine.getLogicalSlot(0).getStack()) == 0,
                        "Second totem soul was lost/duplicated, or source totem disappeared before the native empty step");
            } catch (RuntimeException | Error failure) { owner.close(); throw failure; }
        });
        helper.runAfterDelay(2, () -> {
            try {
                tickOnce(machine);
                helper.assertTrue(machine.getLogicalSlot(0).isEmpty() && SEHelper.getSESouls(owner.player) == 2
                                && machine.getNativeEnergyContainer().getEnergy() == energy - 100,
                        "Empty-source cleanup generated souls, charged a phantom transfer, or failed to consume this port's empty totem");
                helper.succeed();
            } finally { owner.close(); }
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void helperRoutesToOwnersInventoryTotemAndCancelledGainIsNotRetried(GameTestHelper helper) {
        try (OwnerFixture owner = new OwnerFixture(helper)) {
            SEHelper.getCapability(owner.player).setSEActive(false);
            ItemStack receiver = totem(0);
            owner.player.getInventory().setItem(0, receiver);
            var machine = place(helper, MACHINE);
            bind(machine, owner.player.getUUID());
            var recipe = SoulAbsorptionRecipeBridge.find(helper.getLevel(), material()).orElseThrow();
            machine.getLogicalSlot(0).setStack(material());
            resumeLastMaterialTick(helper, machine, recipe, owner.player.getUUID());
            tickOnce(machine);
            helper.assertTrue(ITotem.currentSouls(receiver) == recipe.souls() && SEHelper.getSESouls(owner.player) == 0,
                    "Helper fallback was replaced by a direct player-capability write");
            var cancelled = place(helper, new BlockPos(6, 2, 4));
            bind(cancelled, owner.player.getUUID());
            cancelled.getLogicalSlot(0).setStack(material().copyWithCount(2));
            resumeLastMaterialTick(helper, cancelled, recipe, owner.player.getUUID());
            AtomicInteger events = new AtomicInteger();
            Consumer<ChangeSoulEnergyEvent.Gain> cancellation = event -> {
                if (event.getEntity() == owner.player) { events.incrementAndGet(); event.setCanceled(true); }
            };
            NeoForge.EVENT_BUS.addListener(cancellation);
            try {
                tickOnce(cancelled);
                for (int retry = 0; retry < 20; retry++) tickOnce(cancelled);
                helper.assertTrue(events.get() == 1 && cancelled.getLogicalSlot(0).getCount() == 1
                                && ITotem.currentSouls(receiver) == recipe.souls(),
                        "A legal zero/cancelled Gain triggered balance-inference replay or material refund");
            } finally { NeoForge.EVENT_BUS.unregister(cancellation); }
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void noRecipientFullRecipientRedstoneAndNoPowerPreserveTheReservedSource(GameTestHelper helper) {
        try (OwnerFixture owner = new OwnerFixture(helper)) {
            var machine = place(helper, MACHINE);
            bind(machine, owner.player.getUUID());
            machine.getLogicalSlot(0).setStack(material());
            SEHelper.getCapability(owner.player).setSEActive(false);
            long energy = machine.getNativeEnergyContainer().getEnergy();
            tickOnce(machine);
            helper.assertTrue(machine.getBindingStatus() == SoulAbsorptionChamberBlockEntity.BindingStatus.NO_RECIPIENT,
                    "Missing receiver did not pause the machine");
            ItemStack receiver = totem(500);
            owner.player.getInventory().setItem(0, receiver);
            tickOnce(machine);
            helper.assertTrue(machine.getBindingStatus() == SoulAbsorptionChamberBlockEntity.BindingStatus.FULL,
                    "Full native receiver did not apply backpressure");
            ITotem.setSoulsamount(receiver, 0);
            machine.onUpdateServer(); // HIGH redstone control remains stopped.
            machine.getNativeEnergyContainer().setEnergy(0);
            tickOnce(machine);
            helper.assertTrue(machine.getProgress() == 0 && machine.getLogicalSlot(0).getCount() == 1
                            && ITotem.currentSouls(receiver) == 0 && energy > 0,
                    "Blocked/stopped/unpowered owner transfer consumed source or granted souls");
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 200)
    public static void changingSecurityOwnerMidCycleDiscardsOldProgressAndAwardsOnlyTheNewOwner(GameTestHelper helper) {
        OwnerFixture originalOwner = new OwnerFixture(helper);
        OwnerFixture replacementOwner = new OwnerFixture(helper);
        List<OwnerFixture> owners = List.of(originalOwner, replacementOwner);
        var machine = place(helper, MACHINE);
        bind(machine, originalOwner.player.getUUID());
        machine.getLogicalSlot(0).setStack(material());
        var recipe = SoulAbsorptionRecipeBridge.find(helper.getLevel(), material()).orElseThrow();
        int halfCycle = Math.max(1, recipe.duration() / 2);
        long initialEnergy = machine.getNativeEnergyContainer().getEnergy();
        var sequence = helper.startSequence();
        for (int tick = 0; tick < halfCycle; tick++) {
            sequence.thenIdle(1).thenExecute(guard(owners, () -> tickOnce(machine)));
        }
        sequence.thenExecute(guard(owners, () -> {
            helper.assertTrue(machine.getProgress() == halfCycle && machine.getLogicalSlot(0).getCount() == 1
                            && SEHelper.getSESouls(originalOwner.player) == 0,
                    "The first actual owner did not reach an uncommitted half-cycle");
            bind(machine, replacementOwner.player.getUUID());
        }));
        sequence.thenIdle(1).thenExecute(guard(owners, () -> {
            tickOnce(machine);
            helper.assertTrue(machine.getProgress() == 1 && machine.getLogicalSlot(0).getCount() == 1
                            && SEHelper.getSESouls(originalOwner.player) == 0 && SEHelper.getSESouls(replacementOwner.player) == 0,
                    "Changing Mekanism security owner reused the previous owner's paid progress or prematurely awarded souls");
        }));
        for (int tick = 1; tick < recipe.duration(); tick++) {
            sequence.thenIdle(1).thenExecute(guard(owners, () -> tickOnce(machine)));
        }
        sequence.thenExecute(guard(owners, () -> {
            try {
                helper.assertTrue(machine.getLogicalSlot(0).isEmpty()
                                && SEHelper.getSESouls(originalOwner.player) == 0
                                && SEHelper.getSESouls(replacementOwner.player) == recipe.souls()
                                && initialEnergy - machine.getNativeEnergyContainer().getEnergy()
                                == 50L * (halfCycle + recipe.duration()),
                        "Owner replacement redirected an award, consumed a second material, or retained the previous cycle's work price");
            } finally { owners.forEach(OwnerFixture::close); }
        })).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 40)
    public static void sameIdSoulAndDurationRewriteCannotCombineOldWorkWithANewAward(GameTestHelper helper) {
        OwnerFixture owner = new OwnerFixture(helper);
        List<OwnerFixture> owners = List.of(owner);
        var machine = place(helper, MACHINE);
        bind(machine, owner.player.getUUID());
        machine.getLogicalSlot(0).setStack(material().copyWithCount(2));
        long initialEnergy = machine.getNativeEnergyContainer().getEnergy();
        try {
            withAbsorptionFixture(helper, 5, 4, () -> tickOnce(machine));
            helper.assertTrue(machine.getProgress() == 1, "Original same-id fixture did not start");
        } catch (RuntimeException | Error failure) { owner.close(); throw failure; }
        var sequence = helper.startSequence();
        sequence.thenIdle(1).thenExecute(guard(owners, () -> {
            withAbsorptionFixture(helper, 5, 4, () -> tickOnce(machine));
            helper.assertTrue(machine.getProgress() == 2 && SEHelper.getSESouls(owner.player) == 0,
                    "Original same-id fixture did not reach an uncommitted half-cycle");
        }));
        for (int tick = 1; tick <= 6; tick++) {
            int expectedProgress = tick;
            sequence.thenIdle(1).thenExecute(guard(owners, () -> {
                // Each fixture mutation is scoped to this synchronous callback so parallel
                // GameTests never see the temporary global RecipeManager replacement.
                withAbsorptionFixture(helper, 17, 6, () -> tickOnce(machine));
                if (expectedProgress < 6) {
                    helper.assertTrue(machine.getProgress() == expectedProgress
                                    && machine.getLogicalSlot(0).getCount() == 2 && SEHelper.getSESouls(owner.player) == 0,
                            "Same-id rewrite retained old progress/cost or produced the replacement gain before its full new duration");
                } else {
                    try {
                        helper.assertTrue(machine.getProgress() == 0 && machine.getLogicalSlot(0).getCount() == 1
                                        && SEHelper.getSESouls(owner.player) == 17
                                        && initialEnergy - machine.getNativeEnergyContainer().getEnergy() == 50L * 8,
                                "Replacement recipe did not charge two old work ticks plus all six new ticks for exactly one new 17-soul award");
                    } finally { owner.close(); }
                }
            }));
        }
        sequence.thenSucceed();
    }

    private static Runnable guard(List<OwnerFixture> owners, Runnable action) {
        return () -> {
            try { action.run(); }
            catch (RuntimeException | Error failure) {
                owners.forEach(OwnerFixture::close);
                throw failure;
            }
        };
    }

    private static void withAbsorptionFixture(GameTestHelper helper, int souls, int duration, Runnable action) {
        var manager = helper.getLevel().getRecipeManager();
        List<RecipeHolder<?>> original = List.copyOf(manager.getRecipes());
        var id = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "soul_absorption_reload_fixture");
        try {
            manager.replaceRecipes(List.of(new RecipeHolder<>(id, new SoulAbsorberRecipes(
                    id, Ingredient.of(material().getItem()), souls, duration))));
            SoulAbsorptionRecipeBridge.refresh(manager);
            action.run();
        } finally {
            manager.replaceRecipes(original);
            SoulAbsorptionRecipeBridge.refresh(manager);
        }
    }

    private static SoulAbsorptionChamberBlockEntity place(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, Blocks.AIR);
        helper.setBlock(pos, GoetyRegistries.SOUL_ABSORPTION_CHAMBER_BLOCK.get());
        SoulAbsorptionChamberBlockEntity machine = helper.getBlockEntity(pos);
        machine.getNativeEnergyContainer().setEnergy(1_000_000L);
        machine.setControlType(RedstoneControl.HIGH); // Tests explicitly invoke one work tick; ordinary world ticks cannot race them.
        return machine;
    }
    private static void tickOnce(SoulAbsorptionChamberBlockEntity machine) {
        machine.setControlType(RedstoneControl.DISABLED);
        try { machine.onUpdateServer(); }
        finally { machine.setControlType(RedstoneControl.HIGH); }
    }
    private static void resumeLastMaterialTick(GameTestHelper helper, SoulAbsorptionChamberBlockEntity machine,
                                               SoulAbsorptionRecipeBridge.RecipeView recipe, UUID owner) {
        var data = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
        data.putInt("magic_progress", recipe.duration() - 1);
        data.putString("magic_active_recipe", recipe.signature() + "|" + owner);
        machine.loadWithComponents(data, helper.getLevel().registryAccess());
    }
    private static ItemStack material() {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("goety", "ectoplasm")));
    }
    private static ItemStack totem(int souls) {
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("goety", "totem_of_souls")));
        ITotem.setMaxSoulAmount(stack, 500);
        ITotem.setSoulsamount(stack, souls);
        return stack;
    }
    private static void bind(SoulAbsorptionChamberBlockEntity machine, UUID owner) {
        try {
            // GameTestServer has no profile cache; set only the real Mekanism ownership field.
            var field = machine.getSecurity().getClass().getDeclaredField("ownerUUID");
            field.setAccessible(true);
            field.set(machine.getSecurity(), owner);
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }

    private static final class OwnerFixture implements AutoCloseable {
        final ServerPlayer player;
        final Map<UUID, ServerPlayer> onlinePlayers;
        final Map<UUID, String> usernames;
        @SuppressWarnings("unchecked")
        OwnerFixture(GameTestHelper helper) {
            var server = helper.getLevel().getServer();
            GameProfile profile = new GameProfile(UUID.randomUUID(), "SoulLab");
            player = new ServerPlayer(server, helper.getLevel(), profile, ClientInformation.createDefault());
            // The ledger, player attachment and UUID lookup are real. The fixture has no remote client.
            new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), player,
                    CommonListenerCookie.createInitial(profile, false)) {
                @Override public void send(Packet<?> packet) { }
                @Override public void send(Packet<?> packet, PacketSendListener listener) { }
            };
            try {
                var field = net.minecraft.server.players.PlayerList.class.getDeclaredField("playersByUUID");
                field.setAccessible(true);
                onlinePlayers = (Map<UUID, ServerPlayer>) field.get(server.getPlayerList());
                onlinePlayers.put(player.getUUID(), player);
                var names = net.neoforged.neoforge.common.UsernameCache.class.getDeclaredField("map");
                names.setAccessible(true);
                usernames = (Map<UUID, String>) names.get(null);
                usernames.put(player.getUUID(), profile.getName());
            } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
            SEHelper.getCapability(player).setSEActive(true);
            SEHelper.getCapability(player).setSoulEnergy(0);
        }
        void disconnect() { onlinePlayers.remove(player.getUUID(), player); }
        @Override public void close() {
            disconnect();
            usernames.remove(player.getUUID());
        }
    }
}
