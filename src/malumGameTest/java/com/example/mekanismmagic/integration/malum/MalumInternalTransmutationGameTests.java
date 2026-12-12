package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.MekanismMagic;
import com.mojang.authlib.GameProfile;
import com.sammy.malum.common.recipe.UnchainedTransmutationRecipe;
import com.sammy.malum.registry.common.block.MalumBlocks;
import mekanism.api.IContentsListener;
import mekanism.api.SerializationConstants;
import mekanism.common.attachments.containers.item.AttachedItems;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.registries.MekanismDataComponents;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** Real world-ticked inventory processing. The dedicated batch keeps temporary recipes out of native-catalog tests. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MalumInternalTransmutationGameTests {
    private static final BlockPos MACHINE = new BlockPos(2, 2, 2), OTHER = new BlockPos(5, 2, 2);
    private static final String STATE = "malum_world_work";
    private static final Map<RecipeManager, Recipes> RECIPE_SCOPES = new IdentityHashMap<>();
    private MalumInternalTransmutationGameTests() { }

    @GameTest(batch = "malum_internal_transmutation", template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 400)
    public static void actualTwoInputsProduceTwoPaidBlocksContinuouslyWithoutTouchingTheWorld(GameTestHelper helper) {
        var scope = new Scope(helper, recipe("continuous", Items.STONE, new ItemStack(Items.COBBLESTONE)));
        var machine = machine(helper, MACHINE);
        machine.getMaterialInput().setStack(new ItemStack(Items.STONE, 2));
        helper.getLevel().setBlockAndUpdate(machine.getTargetPos(), Blocks.DIAMOND_BLOCK.defaultBlockState());
        long energy = machine.getNativeEnergyContainer().getEnergy();
        enable(helper, scope, machine);
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(owned(machine, Items.COBBLESTONE) == 2,
                        "Waiting for two real automatically repeated inventory batches"))
                .thenIdle(8).thenExecute(() -> {
                    helper.assertTrue(machine.getMaterialInput().isEmpty() && machine.getLogicalSlot(0).getCount() == 1,
                            "Inventory conversion used a sample, duplicated an input or consumed its retained catalyst");
                    helper.assertTrue(machine.getNativeEnergyContainer().getEnergy() == energy - 200L * UnchainedTransmuterBlockEntity.BASE_ENERGY_PER_TICK,
                            "Two batches did not pay exactly two hundred original working ticks");
                    helper.assertTrue(helper.getLevel().getBlockState(machine.getTargetPos()).is(Blocks.DIAMOND_BLOCK),
                            "Inventory mode read/overwrote its external world target");
                }).thenSucceed();
    }

    @GameTest(batch = "malum_internal_transmutation", template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 80)
    public static void retainedCatalystAloneNeverCreatesAProductOrBuysWork(GameTestHelper helper) {
        var scope = new Scope(helper);
        var machine = machine(helper, MACHINE);
        long energy = machine.getNativeEnergyContainer().getEnergy();
        enable(helper, scope, machine);
        helper.startSequence().thenIdle(35).thenExecute(() -> helper.assertTrue(machine.getMaterialInput().isEmpty()
                        && machine.getProductOutput().isEmpty() && machine.getPendingOutputs().isEmpty()
                        && machine.getProgress() == 0 && machine.getNativeEnergyContainer().getEnergy() == energy,
                "A retained catalyst was treated as an infinitely reusable production sample")).thenSucceed();
    }

    @GameTest(batch = "malum_internal_transmutation", template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 220)
    public static void blockedPhysicalOutputPausesBeforeAnyInputOrEnergyDebit(GameTestHelper helper) {
        var scope = new Scope(helper, recipe("blocked", Items.ANDESITE, new ItemStack(Items.STONE)));
        var machine = machine(helper, MACHINE);
        machine.getMaterialInput().setStack(new ItemStack(Items.ANDESITE));
        machine.getProductOutput().setStack(new ItemStack(Items.STONE, 64));
        long energy = machine.getNativeEnergyContainer().getEnergy();
        enable(helper, scope, machine);
        helper.startSequence().thenIdle(20).thenExecute(() -> {
            helper.assertTrue(machine.getProgress() == 0 && machine.getMaterialInput().getCount() == 1
                            && machine.getNativeEnergyContainer().getEnergy() == energy,
                    "Blocked output consumed input or bought invisible new work");
            machine.getProductOutput().setStack(ItemStack.EMPTY);
        }).thenWaitUntil(() -> helper.assertTrue(owned(machine, Items.STONE) == 1, "Waiting for the same paid batch after clearing output"))
                .thenExecute(() -> helper.assertTrue(machine.getMaterialInput().isEmpty()
                                && machine.getNativeEnergyContainer().getEnergy() == energy - 100L * UnchainedTransmuterBlockEntity.BASE_ENERGY_PER_TICK,
                        "Resuming blocked output skipped/repeated its original work cost")).thenSucceed();
    }

    @GameTest(batch = "malum_internal_transmutation", template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 220)
    public static void nativeTemplateCountAndComponentsDoNotInventMoreThanOneDefaultBlock(GameTestHelper helper) {
        var template = new ItemStack(Items.DIORITE, 17);
        template.set(DataComponents.CUSTOM_NAME, Component.literal("Not a placed-world block component"));
        var scope = new Scope(helper, recipe("template", Items.GRANITE, template));
        var machine = machine(helper, MACHINE);
        machine.getMaterialInput().setStack(new ItemStack(Items.GRANITE));
        enable(helper, scope, machine);
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(owned(machine, Items.DIORITE) == 1,
                        "Waiting for exactly the one block placed by the native conversion semantics"))
                .thenIdle(8).thenExecute(() -> {
                    helper.assertTrue(machine.getMaterialInput().isEmpty() && owned(machine, Items.DIORITE) == 1,
                            "Native output preview count was multiplied into inventory products");
                    for (var stack : outputs(machine)) helper.assertTrue(ItemStack.matches(stack, new ItemStack(Items.DIORITE)),
                            "Template NBT/components were copied although native world conversion ignores them");
                }).thenSucceed();
    }

    @GameTest(batch = "malum_internal_transmutation", template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 80)
    public static void blockEntitiesSpecialInputComponentsAndBlockEntityResultsAreRejectedWithoutFees(GameTestHelper helper) {
        var scope = new Scope(helper,
                recipe("be_input", Items.CHEST, new ItemStack(Items.STONE)),
                recipe("special_input", Items.BIRCH_LOG, new ItemStack(Items.OAK_LOG)),
                recipe("be_result", Items.POLISHED_GRANITE, new ItemStack(Items.CHEST)));
        var be = machine(helper, MACHINE);
        var special = machine(helper, OTHER);
        var outputBe = machine(helper, new BlockPos(2, 2, 5));
        be.getMaterialInput().setStack(new ItemStack(Items.CHEST));
        var named = new ItemStack(Items.BIRCH_LOG); named.set(DataComponents.CUSTOM_NAME, Component.literal("Preserve my components"));
        special.getMaterialInput().setStack(named);
        outputBe.getMaterialInput().setStack(new ItemStack(Items.POLISHED_GRANITE));
        var machines = List.of(be, special, outputBe);
        long[] energy = machines.stream().mapToLong(m -> m.getNativeEnergyContainer().getEnergy()).toArray();
        for (var machine : machines) enable(helper, scope, machine);
        helper.startSequence().thenIdle(35).thenExecute(() -> {
            for (int i = 0; i < machines.size(); i++) {
                var machine = machines.get(i);
                helper.assertTrue(machine.getWorkStatus() == MalumWorldMachineBlockEntity.Status.INVALID
                                && machine.getMaterialInput().getCount() == 1 && machine.getProductOutput().isEmpty()
                                && machine.getPendingOutputs().isEmpty() && machine.getNativeEnergyContainer().getEnergy() == energy[i],
                        "Unsupported input/result was charged, lost or converted into an ordinary preview");
            }
            helper.assertTrue(ItemStack.matches(named, special.getMaterialInput().getStack()), "Rejected special component input was modified");
        }).thenSucceed();
    }

    @GameTest(batch = "malum_internal_transmutation", template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void enabledInventoryProcessingContinuesWithExactRealCostsAfterOwnerGoesOffline(GameTestHelper helper) {
        var scope = new Scope(helper, recipe("distance", Items.SANDSTONE, new ItemStack(Items.RED_SANDSTONE)));
        var machine = machine(helper, MACHINE);
        machine.getMaterialInput().setStack(new ItemStack(Items.SANDSTONE));
        long energy = machine.getNativeEnergyContainer().getEnergy();
        enable(helper, scope, machine);
        scope.player.setPos(machine.getBlockPos().getX() + 40, machine.getBlockPos().getY() + 1, machine.getBlockPos().getZ());
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(owned(machine, Items.RED_SANDSTONE) == 1,
                        "Real online same-dimension owner was incorrectly required to remain within eight blocks"))
                .thenExecute(() -> {
                    scope.online.remove(scope.player.getUUID());
                    machine.getMaterialInput().setStack(new ItemStack(Items.SANDSTONE));
                }).thenWaitUntil(() -> helper.assertTrue(owned(machine, Items.RED_SANDSTONE) == 2,
                        "Offline inventory processing stalled before its next real batch"))
                .thenExecute(() -> helper.assertTrue(machine.getMaterialInput().isEmpty()
                                && machine.getNativeEnergyContainer().getEnergy() == energy - 200L * UnchainedTransmuterBlockEntity.BASE_ENERGY_PER_TICK,
                        "Offline production skipped a real input or its original work cost")).thenSucceed();
    }

    @GameTest(batch = "malum_internal_transmutation", template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 220)
    public static void inventoryProcessingUsesNoOwnerDimensionOrEquipment(GameTestHelper helper) {
        var scope = new Scope(helper, recipe("cross_dimension", Items.CALCITE, new ItemStack(Items.TUFF)));
        var machine = machine(helper, MACHINE); machine.getMaterialInput().setStack(new ItemStack(Items.CALCITE));
        enable(helper, scope, machine);
        var other = helper.getLevel().getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        helper.assertTrue(other != null, "Real second dimension is absent"); scope.player.setServerLevel(other);
        long energy = machine.getNativeEnergyContainer().getEnergy();
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(owned(machine, Items.TUFF) == 1,
                        "Inventory processing required the owner's physical dimension"))
                .thenExecute(() -> helper.assertTrue(machine.getMaterialInput().isEmpty()
                                && machine.getNativeEnergyContainer().getEnergy() == energy - 100L * UnchainedTransmuterBlockEntity.BASE_ENERGY_PER_TICK,
                        "Cross-dimension owner changed inventory production costs")).thenSucceed();
    }

    @GameTest(batch = "malum_internal_transmutation", template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 220)
    public static void ownerlessEnabledSaveReloadFinishesItsRealInventoryWork(GameTestHelper helper) {
        var scope = new Scope(helper, recipe("no_owner", Items.DEEPSLATE, new ItemStack(Items.COBBLED_DEEPSLATE)));
        var machine = machine(helper, MACHINE); machine.getMaterialInput().setStack(new ItemStack(Items.DEEPSLATE));
        enable(helper, scope, machine);
        var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess()); saved.getCompound(STATE).remove("operator");
        machine.loadWithComponents(saved, helper.getLevel().registryAccess()); scope.online.remove(scope.player.getUUID());
        long energy = machine.getNativeEnergyContainer().getEnergy();
        helper.startSequence().thenIdle(45).thenExecute(() -> {
                    helper.assertTrue(machine.getProgress() > 0 && machine.getProgress() < 100, "Ownerless real batch did not enter progress");
                    var midway = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
                    helper.assertTrue(!midway.getCompound(STATE).hasUUID("operator"), "Inventory runtime fabricated an owner binding");
                    machine.loadWithComponents(midway, helper.getLevel().registryAccess());
                }).thenWaitUntil(() -> helper.assertTrue(owned(machine, Items.COBBLED_DEEPSLATE) == 1,
                        "Ownerless saved batch did not resume"))
                .thenIdle(10).thenExecute(() -> helper.assertTrue(machine.getMaterialInput().isEmpty()
                                && owned(machine, Items.COBBLED_DEEPSLATE) == 1
                                && machine.getNativeEnergyContainer().getEnergy() == energy - 100L * UnchainedTransmuterBlockEntity.BASE_ENERGY_PER_TICK,
                        "Ownerless reload repeated a paid tick/input or output")).thenSucceed();
    }

    @GameTest(batch = "malum_internal_transmutation", template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 100)
    public static void worldModeStillNeedsAnOnlineSameDimensionActorBeforeChargingOrTouchingBlocks(GameTestHelper helper) {
        var scope = new Scope(helper, recipe("world_owner_gate", Items.OAK_LOG, new ItemStack(Items.BIRCH_LOG)));
        var machine = machine(helper, MACHINE);
        helper.assertTrue(machine.workAction(scope.player, 1) && !machine.isInternalMode(), "Could not select actual world mode");
        helper.getLevel().setBlockAndUpdate(machine.getTargetPos(), Blocks.OAK_LOG.defaultBlockState()); enable(helper, scope, machine);
        scope.online.remove(scope.player.getUUID()); long energy = machine.getNativeEnergyContainer().getEnergy();
        helper.startSequence().thenIdle(20).thenExecute(() -> {
                    helper.assertTrue(machine.getProgress() == 0 && machine.getWorkStatus() == MalumWorldMachineBlockEntity.Status.NO_OPERATOR,
                            "World mode silently lost its real online actor guard");
                    scope.online.put(scope.player.getUUID(), scope.player);
                    var other = helper.getLevel().getServer().getLevel(net.minecraft.world.level.Level.NETHER);
                    helper.assertTrue(other != null, "Real second dimension is absent"); scope.player.setServerLevel(other);
                }).thenIdle(20).thenExecute(() -> helper.assertTrue(machine.getProgress() == 0
                                && machine.getWorkStatus() == MalumWorldMachineBlockEntity.Status.NO_OPERATOR
                                && machine.getNativeEnergyContainer().getEnergy() == energy
                                && helper.getLevel().getBlockState(machine.getTargetPos()).is(Blocks.OAK_LOG),
                        "Offline/cross-dimension world mode consumed power or bypassed real world authorization")).thenSucceed();
    }

    @GameTest(batch = "malum_internal_transmutation", template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void savedDebitCallbackReloadsTheSameInstanceWithoutDuplicatingOutputOrInputs(GameTestHelper helper) {
        var scope = new Scope(helper, recipe("callback", Items.BRICKS, new ItemStack(Items.STONE_BRICKS)));
        var machine = machine(helper, MACHINE);
        machine.getMaterialInput().setStack(new ItemStack(Items.BRICKS));
        AtomicBoolean loaded = new AtomicBoolean();
        scope.listener((BasicInventorySlot) machine.getMaterialInput(), () -> {
            var snapshot = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
            if (!loaded.get() && !snapshot.getCompound(STATE).getCompound("internal_settlement").isEmpty()) {
                loaded.set(true);
                machine.loadWithComponents(snapshot.copy(), helper.getLevel().registryAccess());
            }
        });
        enable(helper, scope, machine);
        scope.online.remove(scope.player.getUUID());
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(loaded.get() && owned(machine, Items.STONE_BRICKS) == 1,
                        "Waiting for paid callback snapshot/reload to finish its one result"))
                .thenIdle(15).thenExecute(() -> helper.assertTrue(machine.getMaterialInput().isEmpty()
                                && owned(machine, Items.STONE_BRICKS) == 1
                                && machine.saveWithoutMetadata(helper.getLevel().registryAccess()).getCompound(STATE).getCompound("internal_settlement").isEmpty(),
                        "Reentrant save/load minted another result, restored paid input or retained a replayable receipt")).thenSucceed();
    }

    @GameTest(batch = "malum_internal_transmutation", template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 260)
    public static void aSynchronousReplacementCannotReceiveTheOriginalInputsPaidResult(GameTestHelper helper) {
        var scope = new Scope(helper, recipe("interference", Items.NETHERRACK, new ItemStack(Items.BASALT)));
        var machine = machine(helper, MACHINE);
        machine.getMaterialInput().setStack(new ItemStack(Items.NETHERRACK));
        AtomicBoolean changed = new AtomicBoolean();
        scope.listener((BasicInventorySlot) machine.getMaterialInput(), () -> {
            var state = machine.saveWithoutMetadata(helper.getLevel().registryAccess()).getCompound(STATE);
            if (!changed.get() && !state.getCompound("internal_settlement").isEmpty()) {
                changed.set(true);
                ((BasicInventorySlot) machine.getMaterialInput()).setStackUnchecked(new ItemStack(Items.DIRT));
            }
        });
        enable(helper, scope, machine);
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(changed.get(), "Waiting for a real debit-listener replacement"))
                .thenIdle(20).thenExecute(() -> helper.assertTrue(owned(machine, Items.BASALT) == 0
                                && machine.getMaterialInput().getStack().is(Items.DIRT)
                                && machine.saveWithoutMetadata(helper.getLevel().registryAccess()).getCompound(STATE)
                                .getCompound("internal_settlement").getBoolean("blocked"),
                        "A changed physical input inherited paid work or a blocked receipt rerolled/published output")).thenSucceed();
    }

    @GameTest(batch = "malum_internal_transmutation", template = "igloo/top", templateNamespace = "minecraft")
    public static void legacyTwoSlotItemsAndModeLessNbtKeepPrefixAndWorldBehaviorWithoutStaleNewStock(GameTestHelper helper) {
        var scope = new Scope(helper);
        var original = machine(helper, MACHINE);
        var saved = original.saveWithFullMetadata(helper.getLevel().registryAccess());
        var data = saved.getCompound(STATE);
        for (String key : List.of("internal_mode", "material_present", "product_present", "internal_settlement")) data.remove(key);
        var nativeItems = new ListTag();
        for (Tag entry : saved.getList(SerializationConstants.ITEMS, Tag.TAG_COMPOUND)) {
            var item = (CompoundTag) entry;
            if (item.getByte(SerializationConstants.SLOT) >= 0 && item.getByte(SerializationConstants.SLOT) < 2) nativeItems.add(item.copy());
        }
        saved.put(SerializationConstants.ITEMS, nativeItems);
        var restored = machine(helper, OTHER);
        restored.getMaterialInput().setStack(new ItemStack(Items.STONE));
        restored.getProductOutput().setStack(new ItemStack(Items.COBBLESTONE));
        restored.loadWithComponents(saved.copy(), helper.getLevel().registryAccess());
        helper.assertTrue(!restored.isInternalMode() && restored.getLogicalSlot(0).getCount() == 1
                        && restored.getMaterialInput().isEmpty() && restored.getProductOutput().isEmpty(),
                "Old mode-less native NBT changed its world behavior, catalyst or merged later input/output");
        var item = new ItemStack(MalumRegistries.UNCHAINED_TRANSMUTER_BLOCK.get());
        original.saveToItem(item, helper.getLevel().registryAccess());
        var attached = item.get(MekanismDataComponents.ATTACHED_ITEMS);
        helper.assertTrue(attached != null && attached.containers().size() == 4, "Actual current native inventory did not append its two new slots");
        item.set(MekanismDataComponents.ATTACHED_ITEMS, new AttachedItems(List.of(
                attached.containers().get(0).copy(), attached.containers().get(1).copy())));
        item.set(DataComponents.BLOCK_ENTITY_DATA, net.minecraft.world.item.component.CustomData.of(saved));
        restored = machine(helper, OTHER);
        helper.assertTrue(restored.isInternalMode(), "Fresh placement fixture did not use the new default before receiving an old block item");
        restored.getMaterialInput().setStack(new ItemStack(Items.STONE));
        restored.getProductOutput().setStack(new ItemStack(Items.COBBLESTONE));
        helper.assertTrue(net.minecraft.world.item.BlockItem.updateCustomBlockEntityTag(helper.getLevel(), scope.player, restored.getBlockPos(), item),
                "Real BlockItem custom-data restoration rejected the old native prefix");
        restored.applyComponentsFromItemStack(item);
        restored.applyComponentsFromItemStack(item);
        helper.assertTrue(!restored.isInternalMode() && restored.getLogicalSlot(0).getCount() == 1
                        && restored.getMaterialInput().isEmpty() && restored.getProductOutput().isEmpty(),
                "Old two-element implicit items failed authoritative prefix restoration");
        var onlyNbt = machine(helper, new BlockPos(2, 2, 5));
        var nbtItem = item.copy(); nbtItem.remove(MekanismDataComponents.ATTACHED_ITEMS);
        helper.assertTrue(net.minecraft.world.item.BlockItem.updateCustomBlockEntityTag(helper.getLevel(), scope.player, onlyNbt.getBlockPos(), nbtItem),
                "Native custom-data placement rejected a legacy item without implicit inventory");
        onlyNbt.applyComponentsFromItemStack(nbtItem);
        helper.assertTrue(!onlyNbt.isInternalMode() && onlyNbt.getMaterialInput().isEmpty() && onlyNbt.getProductOutput().isEmpty(),
                "Merging old item NBT inherited the new BE's inventory-mode default");
        helper.succeed();
    }

    @GameTest(batch = "malum_internal_transmutation", template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 230)
    public static void explicitlySelectedWorldModeStillTransformsTheActualTargetAndPreservesAxis(GameTestHelper helper) {
        var scope = new Scope(helper, recipe("world", Items.OAK_LOG, new ItemStack(Items.BIRCH_LOG)));
        var machine = machine(helper, MACHINE);
        helper.assertTrue(machine.isInternalMode() && machine.workAction(scope.player, 1) && !machine.isInternalMode(),
                "New-machine default or explicit old world-mode command changed");
        helper.getLevel().setBlockAndUpdate(machine.getTargetPos(), Blocks.OAK_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        enable(helper, scope, machine);
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(helper.getLevel().getBlockState(machine.getTargetPos()).is(Blocks.BIRCH_LOG),
                        "Waiting for original real-world transformation"))
                .thenExecute(() -> helper.assertTrue(helper.getLevel().getBlockState(machine.getTargetPos()).getValue(BlockStateProperties.AXIS) == Direction.Axis.X
                                && machine.getMaterialInput().isEmpty() && machine.getProductOutput().isEmpty()
                                && machine.mekanismMagicPatternOutputs().isEmpty(),
                        "World mode was replaced by an inventory preview or lost its actual block properties")).thenSucceed();
    }

    private static UnchainedTransmuterBlockEntity machine(GameTestHelper helper, BlockPos position) {
        helper.setBlock(position, Blocks.AIR);
        helper.setBlock(position, MalumRegistries.UNCHAINED_TRANSMUTER_BLOCK.get());
        UnchainedTransmuterBlockEntity machine = helper.getBlockEntity(position);
        machine.getLogicalSlot(0).setStack(new ItemStack(MalumBlocks.BLIGHTED_EARTH.get()));
        machine.getNativeEnergyContainer().setEnergy(3_000_000);
        machine.setControlType(RedstoneControl.DISABLED);
        return machine;
    }
    private static void enable(GameTestHelper helper, Scope scope, UnchainedTransmuterBlockEntity machine) {
        var position = machine.getBlockPos();
        scope.player.setPos(position.getX() + .5, position.getY() + 1, position.getZ() + 1.5);
        helper.assertTrue(machine.workAction(scope.player, 0) && machine.isEnabled(), "Real authorized operator could not enable continuous processing");
    }
    private static int owned(UnchainedTransmuterBlockEntity machine, Item item) {
        return outputs(machine).stream().filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
    }
    private static List<ItemStack> outputs(UnchainedTransmuterBlockEntity machine) {
        var outputs = new ArrayList<>(machine.getPendingOutputs());
        if (!machine.getProductOutput().isEmpty()) outputs.add(machine.getProductOutput().getStack());
        return outputs;
    }
    private static RecipeHolder<UnchainedTransmutationRecipe> recipe(String name, Item input, ItemStack result) {
        return new RecipeHolder<>(ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "internal_transmutation_test/" + name),
                new UnchainedTransmutationRecipe(Ingredient.of(input), result, ""));
    }

    /** Dedicated-batch fixtures share the real RecipeManager; the full original catalog returns after the last lease. */
    private static final class Recipes {
        final RecipeManager manager;
        final List<RecipeHolder<?>> original;
        final Map<Scope, List<RecipeHolder<?>>> active = new LinkedHashMap<>();
        Recipes(RecipeManager manager) { this.manager = manager; original = List.copyOf(manager.getRecipes()); }
        void refresh() {
            List<RecipeHolder<?>> live = new ArrayList<>();
            active.values().forEach(live::addAll);
            manager.replaceRecipes(live);
        }
    }
    private static final class Scope implements AutoCloseable {
        final GameTestHelper helper;
        final ServerLevel level;
        final ServerPlayer player;
        final Map<UUID, ServerPlayer> online;
        final Recipes recipes;
        BasicInventorySlot observed;
        IContentsListener previousListener;
        boolean closed;
        @SuppressWarnings("unchecked")
        Scope(GameTestHelper helper, RecipeHolder<?>... fixtures) {
            this.helper = helper; level = helper.getLevel();
            var server = level.getServer();
            var profile = new GameProfile(UUID.randomUUID(), "InternalMalumLab");
            player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), player, CommonListenerCookie.createInitial(profile, false)) {
                @Override public void send(Packet<?> packet) { }
                @Override public void send(Packet<?> packet, PacketSendListener listener) { }
            };
            try {
                var field = net.minecraft.server.players.PlayerList.class.getDeclaredField("playersByUUID"); field.setAccessible(true);
                online = (Map<UUID, ServerPlayer>) field.get(server.getPlayerList());
            } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
            online.put(player.getUUID(), player);
            var position = helper.absolutePos(MACHINE);
            player.setPos(position.getX() + .5, position.getY() + 1, position.getZ() + 1.5);
            level.addNewPlayer(player);
            var manager = level.getRecipeManager();
            recipes = RECIPE_SCOPES.computeIfAbsent(manager, Recipes::new);
            recipes.active.put(this, List.of(fixtures)); recipes.refresh();
            helper.testInfo.addListener(new GameTestListener() {
                @Override public void testStructureLoaded(GameTestInfo test) { }
                @Override public void testPassed(GameTestInfo test, GameTestRunner runner) { close(); }
                @Override public void testFailed(GameTestInfo test, GameTestRunner runner) { close(); }
                @Override public void testAddedForRerun(GameTestInfo previous, GameTestInfo retry, GameTestRunner runner) { close(); }
            });
        }
        void listener(BasicInventorySlot slot, Runnable callback) {
            try {
                var field = BasicInventorySlot.class.getDeclaredField("listener"); field.setAccessible(true);
                observed = slot; previousListener = (IContentsListener) field.get(slot);
                field.set(slot, (IContentsListener) () -> { previousListener.onContentsChanged(); callback.run(); });
            } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
        }
        @Override public void close() {
            if (closed) return; closed = true;
            try {
                if (observed != null) {
                    var field = BasicInventorySlot.class.getDeclaredField("listener"); field.setAccessible(true); field.set(observed, previousListener);
                }
            } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
            finally { release(); }
        }
        private void release() {
            player.setServerLevel(level);
            online.remove(player.getUUID(), player);
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            recipes.active.remove(this);
            if (recipes.active.isEmpty()) {
                recipes.manager.replaceRecipes(recipes.original); RECIPE_SCOPES.remove(recipes.manager);
            } else recipes.refresh();
        }
    }
}
