package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.MekanismMagic;
import com.mojang.authlib.GameProfile;
import com.sammy.malum.common.entity.spirit.SpiritItemEntity;
import com.sammy.malum.core.handlers.GeasEffectHandler;
import com.sammy.malum.registry.common.MalumAttachmentTypes;
import com.sammy.malum.registry.common.block.MalumBlocks;
import com.sammy.malum.registry.common.item.MalumItems;
import com.sammy.malum.registry.common.magic.MalumGeasEffectTypes;
import com.sammy.malum.registry.common.magic.MalumSpiritTypes;
import com.sammy.malum.registry.common.magic.rite.MalumSpiritRiteTypes;
import com.sammy.malum.registry.common.recipe.MalumRecipeTypes;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** All work advances through real world ticks, with real ServerPlayer/native attachment fixtures. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MalumWorldMachineGameTests {
    private static final BlockPos MACHINE = new BlockPos(2, 2, 2);
    private MalumWorldMachineGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void nativeWorldCatalogsAndAllTwentySixOrderedRitesHaveNoFixedOutputSubstitution(GameTestHelper helper) {
        var level = helper.getLevel(); var bindings = level.getRecipeManager().getAllRecipesFor(MalumRecipeTypes.SOUL_BINDING.get());
        helper.assertTrue(!bindings.isEmpty(), "No real soul-binding definitions loaded");
        for (var holder : bindings) {
            var recipe = holder.value();
            List<ItemStack> materials = emptyStacks(9), spirits = emptyStacks(9);
            materials.set(0, recipe.input.getItems()[0].copyWithCount(recipe.input.count()));
            for (int i = 0; i < recipe.extraInputs.size(); i++) materials.set(i + 1, recipe.extraInputs.get(i).getItems()[0].copyWithCount(recipe.extraInputs.get(i).count()));
            for (int i = 0; i < recipe.spirits.size(); i++) spirits.set(i, recipe.spirits.get(i).asItemStack());
            var plan = MalumWorldRecipeBridge.binding(level, materials, spirits);
            helper.assertTrue(plan.isPresent() && Arrays.stream(plan.get().debits()).sum() > 0, "Native binding could not pay full classified batch " + holder.id());
        }
        int rites = 0;
        for (var rite : MalumSpiritRiteTypes.RITE_REGISTRY) {
            List<String> runes = new ArrayList<>();
            for (var spirit : rite.getSpirits()) runes.add(spirit.get().getRegistryName().toString());
            helper.assertTrue(SpiritRiteEngineBlockEntity.matchRite(runes, rite.isCorrupted()) == rite,
                    "Native ordered/corrupted rune identity changed " + rite.getRegistryName()); rites++;
        }
        helper.assertTrue(rites == 26 && !level.getRecipeManager().getAllRecipesFor(MalumRecipeTypes.UNCHAINED_TRANSMUTATION.get()).isEmpty()
                && !level.getRecipeManager().getAllRecipesFor(MalumRecipeTypes.VOID_FAVOR.get()).isEmpty(), "Missing original world catalogs");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 680)
    public static void soulbindingKeepsSixHundredOneTicksRealBloodActualGeasAndUnbinding(GameTestHelper helper) {
        var tile = place(helper, MACHINE, MalumRegistries.SOULBINDING_FURNACE_BLOCK.get(), SoulbindingFurnaceBlockEntity.class);
        var owner = new OwnerFixture(helper); var recipe = helper.getLevel().getRecipeManager().getAllRecipesFor(MalumRecipeTypes.SOUL_BINDING.get()).getFirst().value();
        helper.runAtTickTime(5, () -> {
            seedBinding(tile, recipe); tile.getLogicalSlot(18).setStack(MalumItems.ETHER.get().getDefaultInstance());
            helper.assertTrue(tile.workAction(owner.player, 0), "Could not ignite actual binding");
            float health = owner.player.getHealth(); helper.assertTrue(tile.workAction(owner.player, 2), "Actual player sacrifice refused");
            helper.assertTrue(owner.player.getHealth() == health - owner.player.getMaxHealth() / 4F && !tile.workAction(owner.player, 2) && tile.getParticipantCount() == 1,
                    "Blood was simulated or same participant was charged twice: before=" + health + ",after=" + owner.player.getHealth() + ",participants=" + tile.getParticipantCount());
        });
        helper.runAtTickTime(590, () -> helper.assertTrue(tile.getBindingMode() == 1 && !GeasEffectHandler.hasGeasEffect(owner.player, recipe.result), "Binding completed before its native 601-tick gate"));
        helper.runAtTickTime(620, () -> {
            helper.assertTrue(tile.getBindingMode() == 0 && GeasEffectHandler.hasGeasEffect(owner.player, recipe.result), "Paid native Geas was not applied to actual participant");
            helper.assertTrue(tile.mekanismMagicPatternOutputs().isEmpty(), "A world Geas was fabricated as inventory output");
            seedBinding(tile, recipe); tile.getLogicalSlot(18).setStack(MalumItems.PARACAUSAL_FLAME.get().getDefaultInstance()); owner.player.setHealth(owner.player.getMaxHealth());
            helper.assertTrue(tile.workAction(owner.player, 1) && tile.workAction(owner.player, 2), "Actual unbinding/blood path refused");
            CompoundTag saved = tile.saveWithoutMetadata(helper.getLevel().registryAccess()); saved.getCompound("malum_world_work").putInt("bindingProgress", 600);
            tile.loadWithComponents(saved, helper.getLevel().registryAccess());
        });
        helper.runAtTickTime(636, () -> { try {
            helper.assertTrue(tile.getBindingMode() == 0 && !GeasEffectHandler.hasGeasEffect(owner.player, recipe.result), "Unbinding produced a token instead of removing actual native Geas"); helper.succeed();
        } finally { owner.close(); } });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 80)
    public static void bindingOfflineRedstoneAndSavedParticipantsDoNotSpendOrRepeatBlood(GameTestHelper helper) {
        var tile = place(helper, MACHINE, MalumRegistries.SOULBINDING_FURNACE_BLOCK.get(), SoulbindingFurnaceBlockEntity.class); var owner = new OwnerFixture(helper);
        var recipe = helper.getLevel().getRecipeManager().getAllRecipesFor(MalumRecipeTypes.SOUL_BINDING.get()).getFirst().value(); long[] energy = {0}; int[] progress = {0};
        helper.runAtTickTime(5, () -> { seedBinding(tile, recipe); tile.getLogicalSlot(18).setStack(MalumItems.ETHER.get().getDefaultInstance()); tile.workAction(owner.player, 0); tile.workAction(owner.player, 2); });
        helper.runAtTickTime(12, () -> { owner.online.remove(owner.player.getUUID()); energy[0] = tile.getNativeEnergyContainer().getEnergy(); progress[0] = tile.getProgress(); tile.loadWithComponents(tile.saveWithoutMetadata(helper.getLevel().registryAccess()), helper.getLevel().registryAccess()); });
        helper.runAtTickTime(30, () -> {
            helper.assertTrue(tile.getProgress() == progress[0] && tile.getNativeEnergyContainer().getEnergy() == energy[0] && tile.getParticipantCount() == 1, "Offline/reload lost participant or charged work");
            owner.online.put(owner.player.getUUID(), owner.player); tile.setControlType(RedstoneControl.HIGH);
        });
        helper.runAtTickTime(44, () -> { try {
            helper.assertTrue(tile.getProgress() == progress[0] && !tile.workAction(owner.player, 2), "Redstone pause or UUID blood guard failed");
            helper.assertTrue(tile.workAction(owner.player, 3) && tile.getBindingMode() == 0 && tile.getLogicalSlot(0).getCount() == recipe.input.count(), "Abort spent untouched binding materials"); helper.succeed();
        } finally { owner.close(); } });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 150)
    public static void wellKeepsNativeLifoWholeStacksEightyThenTwentyTicksAndInvalidComponents(GameTestHelper helper) {
        var tile = place(helper, MACHINE, MalumRegistries.MINIATURE_WEEPING_WELL_BLOCK.get(), MiniatureWeepingWellBlockEntity.class);
        // Deliberately use the real TWO-result template: choosing an arbitrary first recipe can
        // select a one-result template and never actually detect erroneous count multiplication.
        var holder = helper.getLevel().getRecipeManager().getAllRecipesFor(MalumRecipeTypes.VOID_FAVOR.get()).stream()
                .filter(value -> value.id().equals(ResourceLocation.parse("malum:void_favor/mnemonic_fragment_from_cluster"))).findFirst().orElseThrow();
        var recipe = holder.value(); helper.assertTrue(recipe.result.getCount() == 2, "Native two-result favor fixture changed");
        ItemStack gift = recipe.input.getItems()[0].copyWithCount(2); ItemStack rejected = new ItemStack(Items.DIRT, 7); rejected.set(DataComponents.CUSTOM_NAME, Component.literal("Untouched rejected gift"));
        long[] capturedAt = {-1};
        helper.startSequence().thenExecuteAfter(5, () -> {
            helper.assertTrue(MalumWorldRecipeBridge.favor(helper.getLevel(), gift).map(value -> value.id().equals(holder.id())).orElse(false),
                    "Actual native winner differs from the named count-two fixture" + wellDiagnostic(tile, gift, holder.id(), capturedAt[0]));
            tile.getLogicalSlot(0).setStack(gift);
        }).thenWaitUntil(() -> helper.assertTrue(tile.getLogicalSlot(0).isEmpty() && tile.getEatenItems().size() == 1
                        && ItemStack.matches(tile.getEatenItems().getFirst(), gift),
                "First gift was not actually captured before the test overwrites its feed slot" + wellDiagnostic(tile, gift, holder.id(), capturedAt[0])))
                .thenExecute(() -> { capturedAt[0] = helper.getLevel().getGameTime(); tile.getLogicalSlot(0).setStack(rejected); })
                .thenExecuteAfter(78, () -> helper.assertTrue(outputs(tile) == 0,
                        "Well bypassed first 80-tick gate" + wellDiagnostic(tile, gift, holder.id(), capturedAt[0])))
                .thenExecuteAfter(7, () -> {
                    helper.assertTrue(tile.mekanismMagicPatternOutputs().stream().anyMatch(slot -> ItemStack.matches(slot.getStack(), rejected))
                                    && tile.mekanismMagicPatternOutputs().stream().noneMatch(slot -> slot.getStack().is(recipe.result.getItem())),
                            "LIFO invalid gift/components were consumed, replaced or overtaken by the older favor" + wellDiagnostic(tile, gift, holder.id(), capturedAt[0]));
                }).thenExecuteAfter(20, () -> {
            helper.assertTrue(tile.mekanismMagicPatternOutputs().stream().filter(slot -> slot.getStack().is(recipe.result.getItem())).mapToInt(slot -> slot.getCount()).sum() == 2,
                    "Native favor should replace the whole input stack count, not multiply its result template count" + wellDiagnostic(tile, gift, holder.id(), capturedAt[0]));
            helper.assertTrue(tile.getEatenItems().isEmpty() && tile.getPendingOutputs().isEmpty() && outputs(tile) == 9,
                    "Well never settled its older gift or duplicated/retained its paid remainder" + wellDiagnostic(tile, gift, holder.id(), capturedAt[0]));
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 125)
    public static void gunkBoundaryAndSavedGoalRequireActualPlayerContactAndNativeRejection(GameTestHelper helper) {
        var tile = place(helper, MACHINE, MalumRegistries.MINIATURE_WEEPING_WELL_BLOCK.get(), MiniatureWeepingWellBlockEntity.class); var owner = new OwnerFixture(helper);
        helper.runAtTickTime(5, () -> {
            CompoundTag saved = tile.saveWithoutMetadata(helper.getLevel().registryAccess()); CompoundTag data = saved.getCompound("malum_world_work");
            data.putInt("streak", 4032); data.putInt("wellProgress", 79); ListTag queue = new ListTag(); queue.add(new ItemStack(MalumItems.BLIGHTED_GUNK.get(), 64).save(helper.getLevel().registryAccess())); data.put("eaten", queue);
            tile.loadWithComponents(saved, helper.getLevel().registryAccess()); helper.assertTrue(!tile.hasStreakReward(), "Unpaid boundary fixture already had the 4096 goal");
        });
        helper.runAtTickTime(12, () -> {
            helper.assertTrue(tile.hasStreakReward() && !GeasEffectHandler.hasGeasEffect(owner.player, MalumGeasEffectTypes.CREED_OF_THE_BLIGHT_EATER), "64 actual gunk did not finish the continuous boundary, or rewarded without contact");
            tile.loadWithComponents(tile.saveWithoutMetadata(helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
            var pos = tile.getBlockPos(); owner.player.setPos(pos.getX() + .5, pos.getY() + 1, pos.getZ() + .5);
        });
        helper.runAtTickTime(92, () -> { try {
            helper.assertTrue(GeasEffectHandler.hasGeasEffect(owner.player, MalumGeasEffectTypes.CREED_OF_THE_BLIGHT_EATER) && !tile.hasStreakReward(), "Saved 4096 qualification did not pay actual native rejection oath exactly once");
            helper.assertTrue(owner.player.getData(MalumAttachmentTypes.PROGRESSION_DATA).hasBeenRejected && owner.player.getHealth() < owner.player.getMaxHealth(), "Player rejection was a free GUI claim rather than actual damage/progression"); helper.succeed();
        } finally { owner.close(); } });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 165)
    public static void transmuterChangesRealFrontBlockWithAxisAndRetainsCatalystThroughPause(GameTestHelper helper) {
        var tile = place(helper, MACHINE, MalumRegistries.UNCHAINED_TRANSMUTER_BLOCK.get(), UnchainedTransmuterBlockEntity.class); var owner = new OwnerFixture(helper);
        helper.assertTrue(tile.workAction(owner.player, 1) && !tile.isInternalMode(), "World-target oracle could not select world mode");
        var input = MalumBlocks.RUNEWOOD_LOG.get().defaultBlockState().setValue(BlockStateProperties.AXIS, net.minecraft.core.Direction.Axis.X);
        helper.setBlock(MACHINE.north(), input); tile.getLogicalSlot(0).setStack(new ItemStack(MalumBlocks.BLIGHTED_EARTH.get()));
        int[] progress = {0};
        helper.runAtTickTime(5, () -> helper.assertTrue(tile.workAction(owner.player, 0), "Real operator could not enable fixed-front transmutation"));
        helper.runAtTickTime(30, () -> { tile.setControlType(RedstoneControl.HIGH); progress[0] = tile.getProgress(); });
        helper.runAtTickTime(48, () -> { helper.assertTrue(tile.getProgress() == progress[0], "Redstone stopped neither real target work nor fee"); tile.setControlType(RedstoneControl.DISABLED); });
        helper.runAtTickTime(145, () -> { try {
            var changed = helper.getBlockState(MACHINE.north());
            helper.assertTrue(changed.is(MalumBlocks.SOULWOOD_LOG.get()) && changed.getValue(BlockStateProperties.AXIS) == net.minecraft.core.Direction.Axis.X, "Real target/axis was replaced by a displayed inventory result");
            helper.assertTrue(tile.getLogicalSlot(0).getCount() == 1 && tile.mekanismMagicPatternOutputs().isEmpty() && !tile.mekanismMagicSupportsPatternAutomation(), "Retained catalyst or world-result automation boundary changed"); helper.succeed();
        } finally { owner.close(); } });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 180)
    public static void riteCarvingPaysOrderedSpiritAndPoleWoodAndObservesNativeBlockLocusPause(GameTestHelper helper) {
        var tile = place(helper, MACHINE, MalumRegistries.SPIRIT_RITE_ENGINE_BLOCK.get(), SpiritRiteEngineBlockEntity.class); var owner = new OwnerFixture(helper);
        helper.runAtTickTime(5, () -> {
            seedRite(tile, List.of(MalumSpiritTypes.ELDRITCH_SPIRIT.get(), MalumSpiritTypes.ARCANE_SPIRIT.get(), MalumSpiritTypes.EARTHEN_SPIRIT.get(), MalumSpiritTypes.EARTHEN_SPIRIT.get()));
            helper.assertTrue(tile.workAction(owner.player, 0) && tile.getLogicalSlot(5).isEmpty() && tile.getLogicalSlot(0).isEmpty(), "Imprint was a free selector, not actual paid rune/wood carving");
            helper.assertTrue(tile.workAction(owner.player, 1), "Could not toggle the imprinted real rite");
        });
        helper.runAtTickTime(125, () -> {
            var sparks = helper.getLevel().getEntitiesOfClass(com.sammy.malum.common.entity.activator.BlockRiteEffectActivatorEntity.class, new AABB(tile.getBlockPos()).inflate(16));
            helper.assertTrue(!sparks.isEmpty() && tile.getProgress() >= 10 && tile.getProgress() <= 30,
                    "Native cooldown should continue while its active locus delays only the next trigger");
            helper.assertTrue(tile.getImprintedRunes().size() == 4 && tile.getLogicalSlot(6).getCount() == 1, "Paid physical base/runes vanished during native effect");
            tile.setControlType(RedstoneControl.HIGH); var saved = tile.saveWithoutMetadata(helper.getLevel().registryAccess()); tile.loadWithComponents(saved, helper.getLevel().registryAccess());
        });
        helper.runAtTickTime(145, () -> { try {
            helper.assertTrue(tile.getImprintedRunes().equals(List.of("malum:eldritch", "malum:arcane", "malum:earthen", "malum:earthen")) && !tile.mekanismMagicSupportsPatternAutomation(), "Normal restart lost ordered runes or advertised unverified crafting"); helper.succeed();
        } finally { owner.close(); } });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 85)
    public static void undirectedRiteConvertsPaidInternalTotemAndKeepsActualBlightWithoutReplacingMachine(GameTestHelper helper) {
        var tile = place(helper, MACHINE, MalumRegistries.SPIRIT_RITE_ENGINE_BLOCK.get(), SpiritRiteEngineBlockEntity.class); var owner = new OwnerFixture(helper);
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) helper.setBlock(MACHINE.offset(x, -1, z), Blocks.DIRT);
        helper.runAtTickTime(5, () -> {
            seedRite(tile, java.util.Collections.nCopies(5, MalumSpiritTypes.ARCANE_SPIRIT.get()));
            helper.assertTrue(tile.workAction(owner.player, 0) && tile.workAction(owner.player, 1), "Undirected paid rune configuration failed");
            CompoundTag saved = tile.saveWithoutMetadata(helper.getLevel().registryAccess()); saved.getCompound("malum_world_work").putInt("riteProgress", 99); tile.loadWithComponents(saved, helper.getLevel().registryAccess());
        });
        helper.runAtTickTime(65, () -> { try {
            helper.assertTrue(helper.getLevel().getBlockEntity(tile.getBlockPos()) == tile && tile.getLogicalSlot(6).getStack().is(MalumBlocks.SOULWOOD_TOTEM_BASE.get().asItem()), "Native Undirected event overwrote the Mek enclosure or did not convert its actual base");
            helper.assertTrue(tile.getConvertedParts() == 6 && tile.getConversionToken() == null && !tile.isEnabled(), "Native six conversion waves did not settle once");
            boolean blight = false; for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) blight |= helper.getBlockState(MACHINE.offset(x, -1, z)).is(MalumBlocks.BLIGHTED_EARTH.get());
            helper.assertTrue(blight, "Undirected rite was accepted as a harmless core swap without actual native blight"); helper.succeed();
        } finally { owner.close(); } });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 85)
    public static void collectorUsesOneActualNativeDeathReceiptAndDoesNotHarvestSoullessAgain(GameTestHelper helper) {
        var tile = place(helper, MACHINE, MalumRegistries.SPIRIT_COLLECTOR_BLOCK.get(), SpiritCollectorBlockEntity.class); var owner = new OwnerFixture(helper); int[] receipt = {0};
        for (int z = 1; z <= 4; z++) for (int y = 0; y <= 2; y++) helper.setBlock(MACHINE.offset(0, y, z), Blocks.AIR);
        helper.runAtTickTime(5, () -> {
            tile.workAction(owner.player, 0); tile.workAction(owner.player, 1);
            var victim = EntityType.COW.create(helper.getLevel()); var pos = tile.getBlockPos(); victim.setPos(pos.getX() + .5, pos.getY() + 1.1, pos.getZ() + 3); victim.setNoAi(true); helper.getLevel().addFreshEntity(victim);
            victim.getData(MalumAttachmentTypes.LIVING_SOUL_INFO).setExposed();
            helper.assertTrue(victim.hurt(helper.getLevel().damageSources().playerAttack(owner.player), 1000), "Actual test victim never died through native event routing");
            receipt[0] = helper.getLevel().getEntitiesOfClass(SpiritItemEntity.class, new AABB(pos).inflate(6)).stream().filter(s -> s.getItem().getItem() instanceof com.sammy.malum.common.item.spirit.SpiritShardItem).mapToInt(s -> s.getItem().getCount()).sum();
            helper.assertTrue(receipt[0] > 0 && victim.getData(MalumAttachmentTypes.LIVING_SOUL_INFO).isSoulless(), "Native death produced no real receipt/once-only soul mark");
        });
        helper.runAtTickTime(30, () -> { try {
            helper.assertTrue(outputs(tile) == receipt[0] && tile.getCollected() == receipt[0], "Collector reran loot or failed the one real spawned receipt");
            long before = tile.getCollected();
            var soulless = EntityType.COW.create(helper.getLevel()); var pos = tile.getBlockPos(); soulless.setPos(pos.getX() + .5, pos.getY() + 1.1, pos.getZ() + 3); helper.getLevel().addFreshEntity(soulless);
            soulless.getData(MalumAttachmentTypes.LIVING_SOUL_INFO).setExposed(); soulless.getData(MalumAttachmentTypes.LIVING_SOUL_INFO).setSoulless(true); soulless.hurt(helper.getLevel().damageSources().playerAttack(owner.player), 1000);
            helper.assertTrue(tile.getCollected() == before && !tile.mekanismMagicSupportsPatternAutomation(), "A soulless/sample fixture manufactured another soul"); helper.succeed();
        } finally { owner.close(); } });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 85)
    public static void collectorRetainsOthersPreferredSpiritAndOfflineBoundPlayerDoesNotSpend(GameTestHelper helper) {
        var tile = place(helper, MACHINE, MalumRegistries.SPIRIT_COLLECTOR_BLOCK.get(), SpiritCollectorBlockEntity.class); var owner = new OwnerFixture(helper); long[] energy = {0};
        helper.runAtTickTime(5, () -> {
            tile.workAction(owner.player, 0); tile.workAction(owner.player, 1); var pos = tile.getBlockPos();
            var item = new ItemEntity(helper.getLevel(), pos.getX() + .5, pos.getY() + 1.1, pos.getZ() + 1, MalumSpiritTypes.ARCANE_SPIRIT.get().getSpiritShard().getDefaultInstance());
            item.setNoPickUpDelay(); item.setNoGravity(true); item.setTarget(UUID.randomUUID()); helper.getLevel().addFreshEntity(item);
            owner.online.remove(owner.player.getUUID()); energy[0] = tile.getNativeEnergyContainer().getEnergy();
        });
        helper.runAtTickTime(30, () -> {
            helper.assertTrue(tile.getCollected() == 0 && tile.getNativeEnergyContainer().getEnergy() == energy[0], "Offline collector spent work or stole another preferred receipt"); owner.online.put(owner.player.getUUID(), owner.player);
        });
        helper.runAtTickTime(48, () -> { try { helper.assertTrue(tile.getCollected() == 0, "Collector stole another player's targeted ItemEntity"); helper.succeed(); } finally { owner.close(); } });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void existingMekanismSmeltingImportsRealNodeTagResultQuantityWithoutNewDuplicateFurnace(GameTestHelper helper) {
        int nodes = 0;
        for (var holder : helper.getLevel().getRecipeManager().getAllRecipesFor(net.minecraft.world.item.crafting.RecipeType.SMELTING)) {
            if (!(holder.value() instanceof com.sammy.malum.common.recipe.node_cooking.MetalNodeSmeltingRecipe nativeRecipe)) continue;
            ItemStack input = nativeRecipe.getInput().getItems()[0]; ItemStack output = nativeRecipe.getResultItem(helper.getLevel().registryAccess());
            if (output.isEmpty()) continue; // A missing optional metal tag is not a fabricated effective result.
            var imported = mekanism.common.recipe.MekanismRecipeType.SMELTING.getRecipes(helper.getLevel()).stream().filter(recipe -> recipe.value().getInput().test(input)).findFirst();
            helper.assertTrue(imported.isPresent() && ItemStack.matches(imported.get().value().getOutput(input), output), "Mek node smelting lost real output tag/quantity " + holder.id()); nodes++;
        }
        helper.assertTrue(nodes > 0, "No conditionally enabled native node smelting recipe was actually inspected"); helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void unknownNativeRecipeSubclassesCannotWinThenFallThroughToSimplerWorldResults(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager(); var original = List.copyOf(manager.getRecipes());
        var nativeBinding = manager.getAllRecipesFor(MalumRecipeTypes.SOUL_BINDING.get()).getFirst().value();
        try {
            var unknown = new com.sammy.malum.common.recipe.VoidFavorRecipe(net.minecraft.world.item.crafting.Ingredient.of(Items.DIRT), new ItemStack(Items.DIAMOND)) { };
            manager.replaceRecipes(List.of(new net.minecraft.world.item.crafting.RecipeHolder<>(ResourceLocation.fromNamespaceAndPath("mekanism_magic", "unknown_native_favor"), unknown)));
            helper.assertTrue(MalumWorldRecipeBridge.unknownFavorWinner(helper.getLevel(), new ItemStack(Items.DIRT))
                    && MalumWorldRecipeBridge.favor(helper.getLevel(), new ItemStack(Items.DIRT)).isEmpty(), "Unknown winner became a normal favor or invalid-item fallback");
            String before = MalumWorldRecipeBridge.bindingSignature(nativeBinding, helper.getLevel().registryAccess());
            var changed = new com.sammy.malum.common.recipe.SoulBindingRecipe(nativeBinding.input, nativeBinding.result,
                    nativeBinding.extraInputs, List.of(new com.sammy.malum.core.systems.recipe.SpiritIngredient(MalumSpiritTypes.ARCANE_SPIRIT, 1)));
            helper.assertTrue(!before.equals(MalumWorldRecipeBridge.bindingSignature(changed, helper.getLevel().registryAccess())), "Same-ID classified cost changes did not invalidate a signed binding");
        } finally { manager.replaceRecipes(original); }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 80)
    public static void allFiveRealLootAndPlacementPreserveComponentsPendingQueuesAndRetainedPermissions(GameTestHelper helper) {
        var blocks = List.of(MalumRegistries.SOULBINDING_FURNACE_BLOCK.get(), MalumRegistries.UNCHAINED_TRANSMUTER_BLOCK.get(),
                MalumRegistries.MINIATURE_WEEPING_WELL_BLOCK.get(), MalumRegistries.SPIRIT_RITE_ENGINE_BLOCK.get(), MalumRegistries.SPIRIT_COLLECTOR_BLOCK.get());
        var tiles = new ArrayList<MalumWorldMachineBlockEntity>();
        for (int i = 0; i < blocks.size(); i++) {
            var pos = MACHINE.offset(i * 3, 0, 0); helper.setBlock(pos, blocks.get(i));
            var tile = (MalumWorldMachineBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pos)); tile.setControlType(RedstoneControl.HIGH); tile.getNativeEnergyContainer().setEnergy(MalumWorldMachineBlockEntity.ENERGY_CAPACITY); tiles.add(tile);
            ItemStack item = i == 1 ? new ItemStack(MalumBlocks.BLIGHTED_EARTH.get()) : i == 3 ? MalumSpiritTypes.ARCANE_SPIRIT.get().getSpiritShard().getDefaultInstance() : new ItemStack(Items.DIRT);
            item.set(DataComponents.CUSTOM_NAME, Component.literal("Actual portable machine " + i)); tile.getLogicalSlot(0).setStack(item);
            if (i == 3) tile.getLogicalSlot(6).setStack(new ItemStack(MalumBlocks.RUNEWOOD_TOTEM_BASE.get()));
            if (i == 2 || i == 4) {
                for (var slot : tile.mekanismMagicPatternOutputs()) {
                    ItemStack full = new ItemStack(Items.DIRT, 64);
                    if (slot == tile.getLogicalSlot(0)) full.set(DataComponents.CUSTOM_NAME, Component.literal("Actual portable machine " + i));
                    slot.setStack(full);
                }
                tile.pending.add(new ItemStack(Items.DIAMOND, 3));
            }
        }
        helper.runAtTickTime(8, () -> {
            var level = helper.getLevel();
            for (int i = 0; i < tiles.size(); i++) {
                var source = tiles.get(i); var sourceState = source.getBlockState(); var sourcePos = source.getBlockPos();
                ItemStack actualInput = source.getLogicalSlot(0).getStack().copy(); var queues = source.getPendingOutputs();
                var loot = Block.getDrops(sourceState, level, sourcePos, source);
                var drops = new ArrayList<ItemEntity>(); loot.forEach(stack -> drops.add(new ItemEntity(level, sourcePos.getX(), sourcePos.getY(), sourcePos.getZ(), stack)));
                source.setRemoved(); net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.BlockDropsEvent(level, sourcePos, sourceState, source, drops, null, ItemStack.EMPTY));
                var portable = drops.stream().map(ItemEntity::getItem).filter(stack -> stack.has(DataComponents.BLOCK_ENTITY_DATA)).toList();
                helper.assertTrue(portable.size() == 1 && portable.getFirst().getCount() == 1, "Real new-machine loot lost/duplicated its portable state " + i);
                ItemStack item = ItemStack.parse(level.registryAccess(), portable.getFirst().save(level.registryAccess())).orElseThrow(); level.setBlockAndUpdate(sourcePos, Blocks.AIR.defaultBlockState());
                BlockPos target = sourcePos.south(4); level.setBlockAndUpdate(target, sourceState); var restored = (MalumWorldMachineBlockEntity) level.getBlockEntity(target);
                helper.assertTrue(BlockItem.updateCustomBlockEntityTag(level, null, target, item), "Real placement discarded saved machine payload " + i); restored.applyComponentsFromItemStack(item);
                helper.assertTrue(ItemStack.matches(actualInput, restored.getLogicalSlot(0).getStack()) && restored.getPendingOutputs().size() == queues.size(), "Actual components/pending output changed during real break/place " + i);
                helper.assertTrue(restored.getNativeEnergyContainer().getEnergy() == MalumWorldMachineBlockEntity.ENERGY_CAPACITY, "Portable machine lost real J balance " + i);
                if (i == 1 || i == 3) {
                    var retained = restored.getLogicalSlot(i == 1 ? 0 : 6);
                    helper.assertTrue(retained.extractItem(1, mekanism.api.Action.SIMULATE, mekanism.api.AutomationType.EXTERNAL).isEmpty(), "External extraction stole a retained catalyst/base " + i);
                }
            }
            helper.succeed();
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 65)
    public static void paidQueueListenerSnapshotContainsExactlyOneCopyWhenLastRemainderEntersOutput(GameTestHelper helper) {
        var tile = place(helper, MACHINE, MalumRegistries.MINIATURE_WEEPING_WELL_BLOCK.get(), MiniatureWeepingWellBlockEntity.class);
        tile.setControlType(RedstoneControl.HIGH); for (var slot : tile.mekanismMagicPatternOutputs()) slot.setStack(new ItemStack(Items.DIRT, 64));
        tile.pending.add(new ItemStack(Items.DIAMOND, 3)); CompoundTag[] captured = {null};
        helper.runAtTickTime(5, () -> {
            try {
                var slot = tile.getLogicalSlot(1); var field = mekanism.common.inventory.slot.BasicInventorySlot.class.getDeclaredField("listener"); field.setAccessible(true);
                var old = (mekanism.api.IContentsListener) field.get(slot);
                field.set(slot, (mekanism.api.IContentsListener) () -> { old.onContentsChanged(); if (slot.getStack().is(Items.DIAMOND)) captured[0] = tile.saveWithoutMetadata(helper.getLevel().registryAccess()); });
                slot.setEmpty();
            } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
        });
        helper.runAtTickTime(15, () -> {
            helper.assertTrue(captured[0] != null, "Real output listener never observed paid queue publication");
            tile.loadWithComponents(captured[0], helper.getLevel().registryAccess());
            helper.assertTrue(tile.getPendingOutputs().isEmpty() && tile.getLogicalSlot(1).getCount() == 3 && tile.getLogicalSlot(1).getStack().is(Items.DIAMOND), "Listener save replay duplicated the paid result or serialized an empty pending stack"); helper.succeed();
        });
    }

    private static <T extends MalumWorldMachineBlockEntity> T place(GameTestHelper helper, BlockPos relative, Block block, Class<T> type) {
        helper.setBlock(relative, Blocks.AIR); helper.setBlock(relative, block); T tile = type.cast(helper.getLevel().getBlockEntity(helper.absolutePos(relative)));
        tile.getNativeEnergyContainer().setEnergy(MalumWorldMachineBlockEntity.ENERGY_CAPACITY); tile.setControlType(RedstoneControl.DISABLED); return tile;
    }
    private static List<ItemStack> emptyStacks(int count) { var stacks = new ArrayList<ItemStack>(); for (int i = 0; i < count; i++) stacks.add(ItemStack.EMPTY); return stacks; }
    private static void seedBinding(SoulbindingFurnaceBlockEntity tile, com.sammy.malum.common.recipe.SoulBindingRecipe recipe) {
        for (int i = 0; i < 18; i++) tile.getLogicalSlot(i).setEmpty(); tile.getLogicalSlot(0).setStack(recipe.input.getItems()[0].copyWithCount(recipe.input.count()));
        for (int i = 0; i < recipe.extraInputs.size(); i++) tile.getLogicalSlot(i + 1).setStack(recipe.extraInputs.get(i).getItems()[0].copyWithCount(recipe.extraInputs.get(i).count()));
        for (int i = 0; i < recipe.spirits.size(); i++) tile.getLogicalSlot(i + 9).setStack(recipe.spirits.get(i).asItemStack());
    }
    private static void seedRite(SpiritRiteEngineBlockEntity tile, List<com.sammy.malum.core.systems.spirit.type.SpiritArcanaType> spirits) {
        tile.getLogicalSlot(6).setStack(new ItemStack(MalumBlocks.RUNEWOOD_TOTEM_BASE.get())); tile.getLogicalSlot(5).setStack(new ItemStack(MalumBlocks.RUNEWOOD_LOG.get(), spirits.size()));
        for (int i = 0; i < spirits.size(); i++) tile.getLogicalSlot(i).setStack(spirits.get(i).getSpiritShard().getDefaultInstance());
    }
    private static int outputs(MalumWorldMachineBlockEntity tile) { return tile.mekanismMagicPatternOutputs().stream().mapToInt(slot -> slot.getCount()).sum() + tile.getPendingOutputs().stream().mapToInt(ItemStack::getCount).sum(); }
    private static String wellDiagnostic(MiniatureWeepingWellBlockEntity tile, ItemStack gift, ResourceLocation expected, long capturedAt) {
        var level = tile.getLevel(); var actual = MalumWorldRecipeBridge.favor(level, gift);
        return " [expected=" + expected + ",actualWinner=" + actual.map(value -> value.id().toString()).orElse("none")
                + ",nativeTemplate=" + actual.map(value -> value.value().result.saveOptional(level.registryAccess()).toString()).orElse("none")
                + ",worldTick=" + level.getGameTime() + ",capturedAt=" + capturedAt + ",progress=" + tile.getProgress()
                + ",status=" + tile.getWorkStatus() + ",energy=" + tile.getNativeEnergyContainer().getEnergy()
                + ",feed=" + tile.getLogicalSlot(0).getStack().saveOptional(level.registryAccess())
                + ",eaten=" + tile.getEatenItems().stream().map(stack -> stack.saveOptional(level.registryAccess()).toString()).toList()
                + ",pending=" + tile.getPendingOutputs().stream().map(stack -> stack.saveOptional(level.registryAccess()).toString()).toList()
                + ",outputs=" + tile.mekanismMagicPatternOutputs().stream().map(slot -> slot.getStack().saveOptional(level.registryAccess()).toString()).toList() + "]";
    }
    private static final class OwnerFixture implements AutoCloseable {
        final ServerPlayer player; final Map<UUID, ServerPlayer> online; final net.minecraft.server.level.ServerLevel level;
        @SuppressWarnings("unchecked") OwnerFixture(GameTestHelper helper) {
            level = helper.getLevel(); var server = level.getServer(); var profile = new GameProfile(UUID.randomUUID(), "MalumWorldLab");
            player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), player, CommonListenerCookie.createInitial(profile, false)) {
                @Override public void send(Packet<?> packet) { }
                @Override public void send(Packet<?> packet, PacketSendListener listener) { }
            };
            try { var field = net.minecraft.server.players.PlayerList.class.getDeclaredField("playersByUUID"); field.setAccessible(true); online = (Map<UUID, ServerPlayer>) field.get(server.getPlayerList()); online.put(player.getUUID(), player); }
            catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
            // A newly constructed real ServerPlayer has 60 ticks of vanilla spawn immunity, unlike a
            // survival player using this machine. Keep the actual native hurt path and remove only this fixture grace period.
            try { var field = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime"); field.setAccessible(true); field.setInt(player, 0); }
            catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
            var pos = helper.absolutePos(MACHINE); player.setPos(pos.getX() + .5, pos.getY() + 1, pos.getZ() + 2);
            player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100); player.setHealth(100); level.addNewPlayer(player);
        }
        @Override public void close() { online.remove(player.getUUID(), player); level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED); }
    }
}
