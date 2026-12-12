package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.api.items.magic.ITotem;
import com.Polarice3.Goety.common.blocks.ModBlocks;
import com.Polarice3.Goety.common.blocks.entities.BrewCauldronBlockEntity;
import com.Polarice3.Goety.common.blocks.properties.ModStateProperties;
import com.Polarice3.Goety.common.crafting.BrewingRecipe;
import com.Polarice3.Goety.common.crafting.CauldronRecipe;
import com.Polarice3.Goety.common.crafting.ModRecipeSerializer;
import com.Polarice3.Goety.common.effects.GoetyEffects;
import com.Polarice3.Goety.common.effects.brew.BrewEffects;
import com.Polarice3.Goety.common.events.spell.ChangeSoulEnergyEvent;
import com.Polarice3.Goety.common.items.ModItems;
import com.Polarice3.Goety.utils.ModDamageSource;
import com.Polarice3.Goety.utils.SEHelper;
import com.example.mekanismmagic.MekanismMagic;
import com.mojang.authlib.GameProfile;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.SerializationConstants;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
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
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.CatVariant;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.BiPredicate;
import mekanism.common.capabilities.fluid.BasicFluidTank;

/** Real native cauldron comparison, water/heat, source events, bottling actors and portable ownership. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GoetyWitchBrewingVatGameTests {
    private static final BlockPos MACHINE = new BlockPos(4, 2, 4), OTHER = new BlockPos(6, 2, 4), NATIVE = new BlockPos(2, 2, 4);
    private GoetyWitchBrewingVatGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void catalogsUseLiveExactNativeClassesAndDoNotClaimConditionalFilesAreLoaded(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager(); var catalog = WitchBrewingVatRecipeBridge.catalog(manager);
        long expectedCrafts = manager.getAllRecipesFor(ModRecipeSerializer.CAULDRON_TYPE.get()).stream().filter(holder ->
                holder.value().getClass() == CauldronRecipe.class || holder.value().getClass() == com.Polarice3.Goety.common.crafting.CauldronSusStewRecipe.class).count();
        long expectedBrews = manager.getAllRecipesFor(ModRecipeSerializer.BREWING_TYPE.get()).stream().filter(holder -> holder.value().getClass() == BrewingRecipe.class).count();
        helper.assertTrue(expectedCrafts > 0 && catalog.crafts().size() == expectedCrafts && catalog.brews().size() == expectedBrews,
                "Live catalogs fabricated the 22 optional other-mod JSON definitions or omitted real native recipes");
        helper.assertTrue(catalog.crafts().stream().anyMatch(view -> view.source().getSoulCost() == 0)
                        && catalog.crafts().stream().anyMatch(view -> view.source().getSoulCost() > 0), "Full cauldron scope was silently reduced to zero-soul recipes");
        helper.assertTrue(catalog.builtins().size() > 50 && WitchBrewingVatRecipeBridge.displayRecipes(manager).size()
                        == catalog.crafts().size() + catalog.brews().size() + catalog.builtins().size(),
                "Actual native hardcoded catalyst/modifier/sacrifice guidance was absent from JEI's live source");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void pausedPhysicalFeedingAndStirringPreserveRealInputsUntilLegitimatelyEnabled(GameTestHelper helper) {
        var vat = place(helper, MACHINE, true); ItemStack physical = new ItemStack(ModItems.NIGHTSHADE_BLOSSOM.get());
        long energy = vat.getNativeEnergyContainer().getEnergy();
        helper.assertTrue(!vat.canFunction() && !vat.feedWorldItem(physical) && physical.getCount() == 1
                        && vat.getMode() == WitchBrewingVatBatch.Mode.IDLE && vat.getNativeEnergyContainer().getEnergy() == energy,
                "Redstone-paused production entry consumed a physical activation item or changed the pot");
        offer(helper, vat, physical); offer(helper, vat, new ItemStack(Items.HONEYCOMB)); offer(helper, vat, new ItemStack(Items.HONEYCOMB));
        helper.assertTrue(!vat.canFunction() && !vat.stir(null) && vat.getPreparedPortion().isEmpty()
                        && vat.getMode() == WitchBrewingVatBatch.Mode.CRAFTING && vat.getNativeEnergyContainer().getEnergy() == energy,
                "Redstone-paused stir prepared or billed a job instead of retaining its already committed materials");
        helper.assertTrue(stir(vat) && vat.getPreparedPortion().is(Items.CANDLE)
                        && !vat.canFunction() && vat.getNativeEnergyContainer().getEnergy() == energy,
                "Legitimately enabled ordinary stir failed, bypassed the fixture's final pause, or invented a preparation fee");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 160)
    public static void actualWaterAndOneHundredWorldTicksPayOnlyInternalHeatAndNeverReplayATick(GameTestHelper helper) {
        var vat = place(helper, MACHINE, false); fillReservoir(vat);
        long energy = vat.getNativeEnergyContainer().getEnergy(); tick(vat);
        for (int retry = 0; retry < 10; retry++) tick(vat);
        helper.assertTrue(vat.getHeatTicks() == 1 && vat.getWaterLevel() == 3 && vat.getWaterTank().isEmpty()
                        && energy - vat.getNativeEnergyContainer().getEnergy() == 200,
                "One real bucket did not become three native water levels, or repeated calls replayed heat fees");
        for (int delay = 1; delay <= 100; delay++) {
            int last = delay;
            helper.runAfterDelay(delay, () -> {
                tick(vat);
                if (last == 100) {
                    helper.assertTrue(vat.getHeatTicks() == 100 && energy - vat.getNativeEnergyContainer().getEnergy() == 20_000
                                    && vat.getWaterLevel() == 3 && vat.getFeedSlot().isEmpty(),
                            "The inbuilt heater shortened original 100-tick heat or charged an idle hot vessel");
                    helper.succeed();
                }
            });
        }
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 20)
    public static void oneCandleBatchConsumesHoneycombOnceAndThreeRealStringsForThreeServings(GameTestHelper helper) {
        var vat = place(helper, MACHINE, true); prepareCraft(helper, vat, new ItemStack(Items.HONEYCOMB), new ItemStack(Items.HONEYCOMB));
        helper.assertTrue(stir(vat), "Zero-soul ordinary preparation required a fake online player or source");
        vat.getTakeWithSlot().setStack(new ItemStack(Items.STRING, 3));
        long energy = vat.getNativeEnergyContainer().getEnergy(); tick(vat); vat.onUpdateServer();
        helper.runAfterDelay(1, () -> { tick(vat); vat.onUpdateServer(); });
        helper.runAfterDelay(2, () -> {
            tick(vat); vat.onUpdateServer();
            helper.assertTrue(vat.getNativeOutputSlot().getStack().is(Items.CANDLE) && vat.getNativeOutputSlot().getCount() == 3
                            && vat.getTakeWithSlot().isEmpty() && vat.getWaterLevel() == 0 && vat.getMode() == WitchBrewingVatBatch.Mode.IDLE
                            && vat.getNativeEnergyContainer().getEnergy() == energy,
                    "Per-serving extraction re-consumed the whole material batch, skipped take_with, or overran three water levels");
            for (int retry = 0; retry < 10; retry++) tick(vat);
            helper.assertTrue(vat.getNativeOutputSlot().getCount() == 3, "Empty paid pot replayed another candle"); helper.succeed();
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void suspiciousStewUsesTheRealFlowerEffectsInsteadOfTheDefaultPreview(GameTestHelper helper) {
        var nativeCauldron = nativeCauldron(helper);
        var first = place(helper, MACHINE, true); var second = place(helper, OTHER, true);
        prepareCraft(helper, first, new ItemStack(Items.RED_MUSHROOM), new ItemStack(Items.BROWN_MUSHROOM), new ItemStack(Items.OXEYE_DAISY));
        prepareCraft(helper, second, new ItemStack(Items.RED_MUSHROOM), new ItemStack(Items.BROWN_MUSHROOM), new ItemStack(Items.WITHER_ROSE));
        nativeCauldron.mode = nativeCauldron.insertItem(new ItemStack(ModItems.NIGHTSHADE_BLOSSOM.get()));
        for (Item item : new Item[]{Items.RED_MUSHROOM, Items.BROWN_MUSHROOM, Items.OXEYE_DAISY}) nativeCauldron.mode = nativeCauldron.insertItem(new ItemStack(item));
        helper.assertTrue(stir(first) && stir(second), "Exact suspicious stew recipes did not prepare");
        ItemStack expected = nativeCauldron.getCraftedItem();
        helper.assertTrue(ItemStack.matches(expected, first.getPreparedPortion())
                        && first.getPreparedPortion().has(DataComponents.SUSPICIOUS_STEW_EFFECTS)
                        && second.getPreparedPortion().has(DataComponents.SUSPICIOUS_STEW_EFFECTS)
                        && !ItemStack.isSameItemSameComponents(first.getPreparedPortion(), second.getPreparedPortion()),
                "True flower assembly lost its native effect or used a fixed misleading stew");
        first.getTakeWithSlot().setStack(new ItemStack(Items.BOWL)); tick(first); first.onUpdateServer();
        helper.assertTrue(ItemStack.matches(expected, first.getNativeOutputSlot().getStack()) && first.getWaterLevel() == 2,
                "One actual bowl did not receive one component-preserving portion"); helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void nativeHardcodedCatalystsAndAllLoadedBrewingDefinitionsMatchTheActualOriginalPot(GameTestHelper helper) {
        var nativeCauldron = nativeCauldron(helper); var effects = new BrewEffects(); int compared = 0;
        List<ItemStack> catalysts = BuiltInRegistries.ITEM.stream().filter(item -> effects.getEffectFromCatalyst(item) != null)
                .map(ItemStack::new).toList();
        for (var catalyst : catalysts) {
            var state = initializeNativePair(helper, nativeCauldron);
            offerBoth(helper, nativeCauldron, state, catalyst);
            compareNative(helper, nativeCauldron, state); compared++;
        }
        helper.assertTrue(compared > 50, "Base Goety hardcoded BrewEffects were mistaken for 22 optional data recipes");
        for (var view : WitchBrewingVatRecipeBridge.catalog(helper.getLevel().getRecipeManager()).brews()) {
            var state = initializeNativePair(helper, nativeCauldron);
            if (!view.source().input.isEmpty() && view.source().input.getItems().length > 0) offerBoth(helper, nativeCauldron, state, view.source().input.getItems()[0].copyWithCount(1));
            else {
                var type = view.source().getEntityType() != null ? view.source().getEntityType() : BuiltInRegistries.ENTITY_TYPE.stream()
                        .filter(entity -> view.source().getEntityTypeTag() != null && entity.is(view.source().getEntityTypeTag())).findFirst().orElseThrow();
                var entity = type.create(helper.getLevel()); helper.assertTrue(entity != null, "Native sacrifice definition has no real entity constructor");
                nativeCauldron.mode = nativeCauldron.addSacrifice(entity); state.sacrifice(type, helper.getLevel(), BrewCauldronBlockEntity.getWitchPoles(nativeCauldron), swamp(nativeCauldron));
            }
            compareNative(helper, nativeCauldron, state);
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void orderedNativeAugmentationFamiliesKeepCostsEffectsAndSavedPreparation(GameTestHelper helper) {
        var original = nativeCauldron(helper);
        List<List<Item>> families = List.of(List.of(Items.REDSTONE, Items.PRISMARINE, Items.CHORUS_FLOWER),
                List.of(Items.GLOWSTONE_DUST, Items.BLAZE_ROD, ModItems.MYSTIC_CORE.get()),
                List.of(Items.CHARCOAL, Items.FIREWORK_STAR, ModBlocks.TALL_SKULL_ITEM.get()),
                List.of(Items.HANGING_ROOTS, Items.BIG_DRIPLEAF, Items.SPORE_BLOSSOM),
                List.of(Items.HONEY_BOTTLE, Items.GLOW_LICHEN, Items.TURTLE_EGG), List.of(Items.SNOWBALL, Items.BOW, Items.CROSSBOW),
                List.of(Items.TUBE_CORAL, Items.NETHERITE_SCRAP, Items.ENDER_EYE),
                List.of(Items.GUNPOWDER, Items.DRAGON_BREATH, ModItems.WIND_CORE.get()));
        for (var family : families) {
            var state = initializeNativePair(helper, original); offerBoth(helper, original, state, new ItemStack(Items.SUGAR));
            for (var item : family) {
                offerBoth(helper, original, state, new ItemStack(item));
                state = WitchBrewingVatBatch.load(state.save(helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
                compareNative(helper, original, state);
            }
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 1200)
    public static void nativeAgingCreamPaysEveryOriginalSoulAndKeepsItsLevelLeftOne(GameTestHelper helper) {
        var view = WitchBrewingVatRecipeBridge.catalog(helper.getLevel().getRecipeManager()).crafts().stream()
                .filter(recipe -> recipe.id().getPath().endsWith("aging_cream")).findFirst().orElseThrow();
        int cost = view.source().getSoulCost(); helper.assertTrue(cost == 1000, "Fixed 3.2.1 native aging cream cost fixture changed");
        var vat = place(helper, MACHINE, true);
        prepareCraft(helper, vat, view.source().getIngredients().stream().map(ingredient -> ingredient.getItems()[0].copyWithCount(1)).toArray(ItemStack[]::new));
        vat.getSoulSourceSlot().setStack(totem(cost + 1)); helper.assertTrue(stir(vat), "Native charged cauldron failed to start");
        long energy = vat.getNativeEnergyContainer().getEnergy(); tick(vat);
        for (int delay = 1; delay <= cost; delay++) {
            int last = delay;
            helper.runAfterDelay(delay, () -> {
                tick(vat);
                if (last == cost) {
                    helper.assertTrue(vat.getMode() == WitchBrewingVatBatch.Mode.CRAFTED && vat.getWaterLevel() == 1
                                    && ITotem.currentSouls(vat.getSoulSourceSlot().getStack()) == 1 && vat.getSoulSourceSlot().getCount() == 1
                                    && energy - vat.getNativeEnergyContainer().getEnergy() == 200L * cost
                                    && ItemStack.matches(vat.getPreparedPortion(), view.source().getResultItem(helper.getLevel().registryAccess())),
                            "Charged native cauldron skipped soul requests, erased its last retained soul, ignored levelLeft, or billed wrong FE");
                    helper.succeed();
                }
            });
        }
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void malformedOrExactLastSoulSourcesPauseWithoutDeletingInventoryOrBilling(GameTestHelper helper) {
        withRecipes(helper, List.of(craftFixture(2)), () -> {
            var malformed = place(helper, MACHINE, true); var last = place(helper, OTHER, true);
            for (var vat : List.of(malformed, last)) { prepareCraft(helper, vat, new ItemStack(Items.EMERALD)); helper.assertTrue(stir(vat), "Charged fixture did not start"); }
            ItemStack stacked = totem(20); stacked.set(DataComponents.MAX_STACK_SIZE, 64); malformed.getSoulSourceSlot().setStack(stacked.copyWithCount(2));
            last.getSoulSourceSlot().setStack(totem(1));
            long firstEnergy = malformed.getNativeEnergyContainer().getEnergy(), secondEnergy = last.getNativeEnergyContainer().getEnergy();
            tick(malformed); tick(last);
            helper.assertTrue(malformed.getSoulSourceSlot().getCount() == 2 && ITotem.currentSouls(malformed.getSoulSourceSlot().getStack()) == 20
                            && malformed.getSoulTime() == 0 && malformed.getNativeEnergyContainer().getEnergy() == firstEnergy
                            && ITotem.currentSouls(last.getSoulSourceSlot().getStack()) == 1 && last.getSoulTime() == 0
                            && last.getNativeEnergyContainer().getEnergy() == secondEnergy,
                    "Malformed physical source or strict one-soul remainder became a free/stack-wide drain");
        }); helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void cancelledRealOwnerLossIsOneNativeRequestAndCannotReenterOrRetryThatWorldTick(GameTestHelper helper) {
        try (var owner = new OwnerFixture(helper)) {
            withRecipes(helper, List.of(craftFixture(2)), () -> {
                var vat = place(helper, MACHINE, true); prepareCraft(helper, vat, new ItemStack(Items.EMERALD));
                vat.getSoulSourceSlot().setStack(gem(owner.player.getUUID())); helper.assertTrue(stir(vat), "Owner source fixture did not start");
                AtomicInteger losses = new AtomicInteger();
                Consumer<ChangeSoulEnergyEvent.Loss> cancel = event -> { if (event.getEntity() == owner.player) { losses.incrementAndGet(); event.setCanceled(true); vat.onUpdateServer(); } };
                NeoForge.EVENT_BUS.addListener(cancel);
                try {
                    tick(vat); for (int retry = 0; retry < 20; retry++) tick(vat);
                    helper.assertTrue(losses.get() == 1 && vat.getSoulTime() == 1 && SEHelper.getSESouls(owner.player) == 100
                                    && vat.getSoulSourceSlot().getCount() == 1,
                            "Cancelled native Loss was bypassed, balance-inferred as failure, retried or charged another owner");
                } finally { NeoForge.EVENT_BUS.unregister(cancel); }
            });
        } helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void realBoilingDamageCancellationCannotCreateASacrificeAndOnlyTheActualDeathCounts(GameTestHelper helper) {
        var vat = place(helper, MACHINE, true); offer(helper, vat, new ItemStack(Items.NETHER_WART));
        for (var item : capacityItems()) offer(helper, vat, new ItemStack(item));
        var victim = EntityType.SILVERFISH.create(helper.getLevel()); helper.assertTrue(victim != null, "No real silverfish entity");
        victim.setPos(vat.getBlockPos().getX() + .5, vat.getBlockPos().getY() + .5, vat.getBlockPos().getZ() + .5); victim.setHealth(1); helper.getLevel().addFreshEntity(victim);
        Consumer<LivingIncomingDamageEvent> cancel = event -> { if (event.getEntity() == victim) event.setCanceled(true); };
        NeoForge.EVENT_BUS.addListener(cancel);
        try { whileRunning(vat, () -> { GoetyRegistries.WITCH_BREWING_VAT_BLOCK.get().entityInside(vat.getBlockState(), helper.getLevel(), vat.getBlockPos(), victim); return true; }); }
        finally { NeoForge.EVENT_BUS.unregister(cancel); }
        helper.assertTrue(victim.isAlive() && vat.getBatchCapacityUsed() == 0, "Cancelled real boiling damage fabricated sacrifice credit");
        victim.invulnerableTime = 0;
        whileRunning(vat, () -> { GoetyRegistries.WITCH_BREWING_VAT_BLOCK.get().entityInside(vat.getBlockState(), helper.getLevel(), vat.getBlockPos(), victim); return true; });
        helper.assertTrue(!victim.isAlive() && vat.getBatchCapacityUsed() > 0 && vat.getMode() == WitchBrewingVatBatch.Mode.BREWING,
                "Actual boiling death was ignored or replaced with an inventory/spawn-egg token");
        int count = vat.getBatchCapacityUsed();
        whileRunning(vat, () -> { GoetyRegistries.WITCH_BREWING_VAT_BLOCK.get().entityInside(vat.getBlockState(), helper.getLevel(), vat.getBlockPos(), victim); return true; });
        helper.assertTrue(vat.getBatchCapacityUsed() == count, "Already-dead entity was sacrificed twice without another accepted hurt"); helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void bottlingSkillAndRealOwnedBlackCatFollowNativeActualPlayerRules(GameTestHelper helper) {
        try (var owner = new OwnerFixture(helper)) {
            var original = nativeCauldron(helper); original.mode = BrewCauldronBlockEntity.Mode.COMPLETED;
            var state = new WitchBrewingVatBatch(); state.mode = WitchBrewingVatBatch.Mode.COMPLETED;
            SEHelper.setBottleLevel(owner.player, 1);
            helper.assertTrue(SEHelper.getBottleLevel(owner.player) == 1, "Native skill fixture did not retain the actual player's bottle level");
            int actual = original.getTargetLevel(new ItemStack(Items.GLASS_BOTTLE), owner.player);
            int adapted = WitchBrewingVatBottling.completedTargetLevel(state, 3, new ItemStack(Items.GLASS_BOTTLE), owner.player);
            helper.assertTrue(actual == 3 && adapted == actual && state.takeBrew == original.takeBrew, "Guaranteed native skill serving was lost or applied to a different actor");
            var cat = EntityType.CAT.create(helper.getLevel()); helper.assertTrue(cat != null, "No real cat fixture");
            cat.setOwnerUUID(owner.player.getUUID()); cat.setTame(true, false); cat.setVariant(helper.getLevel().registryAccess().holderOrThrow(CatVariant.ALL_BLACK));
            cat.setPos(owner.player.getX() + 1, owner.player.getY(), owner.player.getZ()); helper.getLevel().addFreshEntity(cat);
            owner.player.addEffect(new net.minecraft.world.effect.MobEffectInstance(GoetyEffects.BOTTLING, 1200, 0));
            original.takeBrew = state.takeBrew = 0;
            helper.getLevel().random.setSeed(7123); actual = original.getTargetLevel(new ItemStack(Items.GLASS_BOTTLE), owner.player);
            helper.getLevel().random.setSeed(7123); adapted = WitchBrewingVatBottling.completedTargetLevel(state, 3, new ItemStack(Items.GLASS_BOTTLE), owner.player);
            helper.assertTrue(actual == adapted && original.takeBrew == state.takeBrew, "Native real owned-cat/effect/skill combined serving decision diverged"); cat.discard();
        } helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void wrongFluidLoadedThroughActualTankNbtNeverBecomesThreeWaterLevels(GameTestHelper helper) {
        var vat = place(helper, MACHINE, false); fillReservoir(vat);
        CompoundTag saved = vat.saveWithoutMetadata(helper.getLevel().registryAccess());
        var tanks = saved.getList(SerializationConstants.FLUID_TANKS, Tag.TAG_COMPOUND);
        helper.assertTrue(!tanks.isEmpty(), "Actual Mek fluid tank serialization was not exercised");
        tanks.getCompound(0).put(SerializationConstants.STORED, new FluidStack(Fluids.LAVA, 1000).save(helper.getLevel().registryAccess()));
        vat.loadWithComponents(saved, helper.getLevel().registryAccess());
        helper.assertTrue(vat.getWaterTank().getFluid().getFluid() == Fluids.LAVA, "Negative fixture did not reach the real unchecked load boundary");
        long energy = vat.getNativeEnergyContainer().getEnergy(); tick(vat);
        helper.assertTrue(vat.getWaterLevel() == 0 && vat.getHeatTicks() == 0 && vat.getWaterTank().getFluid().getFluid() == Fluids.LAVA
                        && vat.getWaterTank().getFluidAmount() == 1000 && vat.getNativeEnergyContainer().getEnergy() == energy,
                "Non-water persisted tank data was converted into water, erased or charged as a heated working pot"); helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void waterExtractionCallbacksCannotChangeEitherSimulatedOrCommittedFluidIntoWorkingWater(GameTestHelper helper) {
        var simulated = place(helper, MACHINE, false); var committed = place(helper, OTHER, false);
        for (var vat : List.of(simulated, committed)) fillReservoir(vat);
        withFluidExtractionCallback(simulated, 1, () -> simulated.getWaterTank().setStackUnchecked(new FluidStack(Fluids.LAVA, 1000)), () -> tick(simulated));
        withFluidExtractionCallback(committed, 2, () -> committed.getWaterTank().setStackUnchecked(new FluidStack(Fluids.LAVA, 1000)), () -> tick(committed));
        for (var vat : List.of(simulated, committed)) helper.assertTrue(vat.getWaterLevel() == 0 && vat.getHeatTicks() == 0
                        && vat.getWaterTank().getFluid().getFluid() == Fluids.LAVA && vat.getWaterTank().getFluidAmount() == 1000
                        && vat.getNativeEnergyContainer().getEnergy() == 1_000_000,
                "Fluid callback converted/erased a wrong fluid or heated a fake water budget"); helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void realLootAndPortablePlacementPreservePaidPortionRemainingPotSourcesAndAllReturns(GameTestHelper helper) {
        var vat = place(helper, MACHINE, true); prepareCraft(helper, vat, new ItemStack(Items.HONEYCOMB), new ItemStack(Items.HONEYCOMB));
        vat.getSoulSourceSlot().setStack(totem(77)); vat.getPoleSlot(0).setStack(new ItemStack(ModBlocks.WITCH_POLE.get()));
        helper.assertTrue(stir(vat), "Actual candle fixture did not prepare"); vat.getTakeWithSlot().setStack(new ItemStack(Items.STRING)); tick(vat);
        helper.assertTrue(vat.getPendingOutput().is(Items.CANDLE) && vat.getWaterLevel() == 2, "No actual paid per-serving boundary to restore");
        vat.getNativeOutputSlot().setStack(new ItemStack(Items.STONE, 64)); vat.getReturnSlot().setStack(new ItemStack(Items.BUCKET, 7));
        long energy = vat.getNativeEnergyContainer().getEnergy(); var restored = dropAndPlace(helper, vat, OTHER);
        helper.assertTrue(restored.getPendingOutput().is(Items.CANDLE) && restored.getWaterLevel() == 2
                        && restored.getMode() == WitchBrewingVatBatch.Mode.CRAFTED && restored.getPreparedPortion().is(Items.CANDLE)
                        && ITotem.currentSouls(restored.getSoulSourceSlot().getStack()) == 77 && restored.getPoleCount() == 1
                        && restored.getReturnSlot().getCount() == 7 && restored.getTakeWithSlot().isEmpty(),
                "Actual conditional loot/components/place lost paid output, remaining servings, source ownership or returns");
        restored.getNativeOutputSlot().setStack(ItemStack.EMPTY); for (int retry = 0; retry < 10; retry++) restored.onUpdateServer();
        helper.assertTrue(restored.getNativeOutputSlot().getCount() == 1 && restored.getPendingOutput().isEmpty() && restored.getWaterLevel() == 2
                        && restored.getNativeEnergyContainer().getEnergy() == energy, "Paid portable output replayed a string, water level or fee"); helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void nativeSlotListenerSaveSeesCommittedFeedRemainderBeforePhysicalConsumptionReturns(GameTestHelper helper) {
        var vat = place(helper, MACHINE, true); offer(helper, vat, new ItemStack(Items.NETHER_WART));
        vat.getFeedSlot().setStack(new ItemStack(Items.LAVA_BUCKET)); AtomicReference<CompoundTag> observed = new AtomicReference<>();
        withSlotListener(vat.getFeedSlot(), () -> observed.set(vat.saveWithoutMetadata(helper.getLevel().registryAccess())), () -> tick(vat));
        helper.assertTrue(observed.get() != null, "Actual native input post-shrink listener did not save");
        var state = observed.get().getCompound(WitchBrewingVatBlockEntity.STATE_TAG);
        var queued = state.getList("returns", Tag.TAG_COMPOUND);
        helper.assertTrue(vat.getFeedSlot().isEmpty() && !queued.isEmpty(), "Consumed material's real bucket was not reserved before synchronous saving");
        var restored = place(helper, OTHER, false); restored.loadWithComponents(observed.get(), helper.getLevel().registryAccess());
        for (int retry = 0; retry < 5; retry++) restored.onUpdateServer();
        helper.assertTrue(restored.getReturnSlot().getStack().is(Items.BUCKET) && restored.getReturnSlot().getCount() == 1,
                "Native input listener snapshot lost or duplicated the already-consumed lava bucket's remainder"); helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 20)
    public static void unchangedNativeReloadKeepsPaidSoulProgressButSameIdOutputRewritePausesWithoutAnotherDebit(GameTestHelper helper) {
        var first = craftFixture(3); var ingredients = NonNullList.<Ingredient>create(); ingredients.add(Ingredient.of(Items.EMERALD));
        ItemStack changedOutput = new ItemStack(Items.DIAMOND); changedOutput.set(DataComponents.CUSTOM_NAME, Component.literal("Changed native result"));
        var changed = new RecipeHolder<>(first.id(), new CauldronRecipe(first.id(), changedOutput, ingredients, Ingredient.of(Items.BOWL), 1, 3, 0x778899));
        AtomicReference<WitchBrewingVatBlockEntity> tile = new AtomicReference<>();
        withRecipes(helper, List.of(first), () -> {
            var vat = place(helper, MACHINE, true); tile.set(vat); prepareCraft(helper, vat, new ItemStack(Items.EMERALD));
            vat.getSoulSourceSlot().setStack(totem(4)); helper.assertTrue(stir(vat), "Reload fixture did not start"); tick(vat);
            vat.loadWithComponents(vat.saveWithoutMetadata(helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
        });
        helper.runAfterDelay(1, () -> withRecipes(helper, List.of(first), () -> {
            tick(tile.get()); helper.assertTrue(tile.get().getSoulTime() == 2 && ITotem.currentSouls(tile.get().getSoulSourceSlot().getStack()) == 2,
                    "Unchanged native recipe refresh discarded or repeated a saved paid soul request");
        }));
        helper.runAfterDelay(2, () -> withRecipes(helper, List.of(changed), () -> {
            var vat = tile.get(); long energy = vat.getNativeEnergyContainer().getEnergy(); tick(vat);
            helper.assertTrue(vat.getSoulTime() == 2 && ITotem.currentSouls(vat.getSoulSourceSlot().getStack()) == 2
                            && vat.getNativeEnergyContainer().getEnergy() == energy && vat.getPendingOutput().isEmpty()
                            && vat.getStatusKey().endsWith("recipe_changed"),
                    "Same-id native result rewrite reused the old prepared result or consumed another soul/FE"); helper.succeed();
        }));
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void unknownCauldronAndBrewingSubclassesCannotAdvertiseOrExecuteHiddenResults(GameTestHelper helper) {
        AtomicInteger assembled = new AtomicInteger(); var recipeId = id(MekanismMagic.MOD_ID, "vat_test/unknown");
        var ingredients = NonNullList.<Ingredient>create(); ingredients.add(Ingredient.of(Items.EMERALD));
        var unknown = new RecipeHolder<>(recipeId, new CauldronRecipe(recipeId, new ItemStack(Items.DIAMOND), ingredients, Ingredient.of(Items.BOWL), 3, 0, 0) {
            @Override public ItemStack getResultItem(HolderLookup.Provider registries) { assembled.incrementAndGet(); return new ItemStack(Items.NETHER_STAR); }
        });
        var brewId = id(MekanismMagic.MOD_ID, "vat_test/unknown_brew");
        var unknownBrew = new RecipeHolder<>(brewId, new BrewingRecipe(brewId, Ingredient.of(Items.EMERALD), null, null,
                net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED.value(), 0, 0, 600) { });
        withRecipes(helper, List.of(unknown, unknownBrew), () -> {
            var catalog = WitchBrewingVatRecipeBridge.catalog(helper.getLevel().getRecipeManager());
            helper.assertTrue(catalog.crafts().isEmpty() && catalog.brews().isEmpty()
                            && WitchBrewingVatRecipeBridge.findBrew(helper.getLevel(), new ItemStack(Items.EMERALD), null).isEmpty(),
                    "Unknown native recipe subclasses leaked into the new machine's verified definition catalog");
            var vat = place(helper, MACHINE, true); prepareCraft(helper, vat, new ItemStack(Items.EMERALD));
            long energy = vat.getNativeEnergyContainer().getEnergy();
            helper.assertTrue(!stir(vat) && assembled.get() == 0 && vat.getPreparedPortion().isEmpty()
                            && vat.getNativeEnergyContainer().getEnergy() == energy,
                    "Unsupported hidden result was prepared, advertised, or charged despite native-class fail-closed boundary");
        }); helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void missingSavedTakeWithCannotTurnACookedPotIntoFreeEmptyHandServings(GameTestHelper helper) {
        try (var actor = new OwnerFixture(helper)) {
            var vat = place(helper, MACHINE, true); prepareCraft(helper, vat, new ItemStack(Items.HONEYCOMB), new ItemStack(Items.HONEYCOMB));
            helper.assertTrue(stir(vat), "Candle fixture did not start"); tick(vat);
            var saved = vat.saveWithoutMetadata(helper.getLevel().registryAccess()); saved.getCompound(WitchBrewingVatBlockEntity.STATE_TAG).remove("take_with");
            vat.loadWithComponents(saved, helper.getLevel().registryAccess());
            helper.assertTrue(!vat.takeHeld(actor.player, ItemStack.EMPTY) && vat.getPendingOutput().isEmpty() && vat.getWaterLevel() == 3
                            && vat.getPreparedPortion().is(Items.CANDLE),
                    "Damaged take_with NBT silently became an empty-hand recipe or destroyed the recoverable cooked pot");
        } helper.succeed();
    }

    private static WitchBrewingVatBlockEntity place(GameTestHelper helper, BlockPos pos, boolean hot) {
        helper.setBlock(pos, Blocks.AIR); helper.setBlock(pos, GoetyRegistries.WITCH_BREWING_VAT_BLOCK.get());
        WitchBrewingVatBlockEntity vat = helper.getBlockEntity(pos); vat.getNativeEnergyContainer().setEnergy(1_000_000); vat.setControlType(RedstoneControl.HIGH);
        if (hot) { var saved = vat.saveWithoutMetadata(helper.getLevel().registryAccess()); var state = saved.getCompound(WitchBrewingVatBlockEntity.STATE_TAG);
            state.putInt("heat", 100); state.putInt("water_level", 3); vat.loadWithComponents(saved, helper.getLevel().registryAccess()); }
        return vat;
    }
    private static void fillReservoir(WitchBrewingVatBlockEntity vat) {
        if (!vat.getWaterTank().insert(new FluidStack(Fluids.WATER, 1000), Action.EXECUTE, AutomationType.EXTERNAL).isEmpty()) throw new AssertionError("Real water tank rejected a bucket");
    }
    private static void tick(WitchBrewingVatBlockEntity vat) { vat.setControlType(RedstoneControl.DISABLED); try { vat.onUpdateServer(); } finally { vat.setControlType(RedstoneControl.HIGH); } }
    private static boolean whileRunning(WitchBrewingVatBlockEntity vat, java.util.function.BooleanSupplier action) {
        vat.setControlType(RedstoneControl.DISABLED);
        try { return action.getAsBoolean(); } finally { vat.setControlType(RedstoneControl.HIGH); }
    }
    private static boolean stir(WitchBrewingVatBlockEntity vat) { return whileRunning(vat, () -> vat.stir(null)); }
    private static void offer(GameTestHelper helper, WitchBrewingVatBlockEntity vat, ItemStack physical) {
        helper.assertTrue(whileRunning(vat, () -> vat.feedWorldItem(physical)) && physical.isEmpty(), "Production physical feeding failed to commit exactly one native unit");
    }
    private static void prepareCraft(GameTestHelper helper, WitchBrewingVatBlockEntity vat, ItemStack... materials) {
        offer(helper, vat, new ItemStack(ModItems.NIGHTSHADE_BLOSSOM.get())); for (var stack : materials) offer(helper, vat, stack);
    }
    private static BrewCauldronBlockEntity nativeCauldron(GameTestHelper helper) {
        helper.setBlock(NATIVE, Blocks.AIR); helper.setBlock(NATIVE, BuiltInRegistries.BLOCK.get(id("goety", "witch_cauldron")));
        BrewCauldronBlockEntity original = helper.getBlockEntity(NATIVE);
        helper.getLevel().setBlockAndUpdate(original.getBlockPos(), original.getBlockState().setValue(ModStateProperties.LEVEL_BREW, 3)); return original;
    }
    private static Item[] capacityItems() { return new Item[]{Items.CRIMSON_FUNGUS, ModBlocks.SNAP_WARTS_ITEM.get(), ModItems.MAGIC_EMERALD.get(), ModItems.SOUL_EMERALD.get(), ModItems.SOUL_RUBY.get()}; }
    private static WitchBrewingVatBatch initializeNativePair(GameTestHelper helper, BrewCauldronBlockEntity original) {
        original.fullReset(); helper.getLevel().setBlockAndUpdate(original.getBlockPos(), original.getBlockState().setValue(ModStateProperties.LEVEL_BREW, 3));
        var state = new WitchBrewingVatBatch(); offerBoth(helper, original, state, new ItemStack(Items.NETHER_WART));
        for (var item : capacityItems()) offerBoth(helper, original, state, new ItemStack(item)); return state;
    }
    private static void offerBoth(GameTestHelper helper, BrewCauldronBlockEntity original, WitchBrewingVatBatch state, ItemStack unit) {
        original.mode = original.insertItem(unit.copyWithCount(1));
        helper.assertTrue(state.feed(unit.copyWithCount(1), helper.getLevel(), BrewCauldronBlockEntity.getWitchPoles(original), swamp(original)), "Native comparison refused physical unit");
    }
    private static boolean swamp(BrewCauldronBlockEntity original) { return original.getLevel().getBiome(original.getBlockPos()).is(BiomeTags.HAS_SWAMP_HUT); }
    private static void compareNative(GameTestHelper helper, BrewCauldronBlockEntity original, WitchBrewingVatBatch state) {
        helper.assertTrue(original.mode.name().equals(state.mode().name()) && original.getBrewCost() == state.totalCost
                        && original.getCapacityUsed() == state.capacityUsed() && original.getCapacity() == state.capacity
                        && ItemStack.matches(original.getBrew(), state.brew(helper.getLevel())),
                "Ordered original cauldron and inbuilt native preparation diverged in mode, cost, capacity or real effect components");
    }
    private static ItemStack totem(int souls) { var stack = new ItemStack(ModItems.TOTEM_OF_SOULS.get()); ITotem.setMaxSoulAmount(stack, Math.max(10000, souls)); ITotem.setSoulsamount(stack, souls); return stack; }
    private static ItemStack gem(UUID owner) { var stack = new ItemStack(ModItems.SOUL_TRANSFER.get()); CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putUUID("owner", owner)); return stack; }
    private static RecipeHolder<CauldronRecipe> craftFixture(int souls) {
        var id = id(MekanismMagic.MOD_ID, "vat_test/charged"); var ingredients = NonNullList.<Ingredient>create(); ingredients.add(Ingredient.of(Items.EMERALD));
        return new RecipeHolder<>(id, new CauldronRecipe(id, new ItemStack(Items.DIAMOND), ingredients, Ingredient.of(Items.BOWL), 1, souls, 0x778899));
    }
    private static ResourceLocation id(String namespace, String path) { return ResourceLocation.fromNamespaceAndPath(namespace, path); }
    private static void withRecipes(GameTestHelper helper, List<? extends RecipeHolder<?>> recipes, Runnable action) {
        var manager = helper.getLevel().getRecipeManager(); var original = List.copyOf(manager.getRecipes());
        try { manager.replaceRecipes(List.copyOf(recipes)); WitchBrewingVatRecipeBridge.refresh(manager); action.run(); }
        finally { manager.replaceRecipes(original); WitchBrewingVatRecipeBridge.refresh(manager); }
    }
    private static void withSlotListener(mekanism.api.inventory.IInventorySlot slot, Runnable callback, Runnable action) {
        try { var field = BasicInventorySlot.class.getDeclaredField("listener"); field.setAccessible(true); var original = (IContentsListener)field.get(slot);
            field.set(slot, (IContentsListener)() -> { original.onContentsChanged(); callback.run(); }); try { action.run(); } finally { field.set(slot, original); }
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    @SuppressWarnings("unchecked")
    private static void withFluidExtractionCallback(WitchBrewingVatBlockEntity vat, int trigger, Runnable callback, Runnable action) {
        try { var field = BasicFluidTank.class.getDeclaredField("canExtract"); field.setAccessible(true);
            var original = (BiPredicate<FluidStack, AutomationType>)field.get(vat.getWaterTank()); AtomicInteger calls = new AtomicInteger();
            field.set(vat.getWaterTank(), (BiPredicate<FluidStack, AutomationType>)(stack, automation) -> {
                boolean allowed = original.test(stack, automation); if (automation == AutomationType.INTERNAL && calls.incrementAndGet() == trigger) callback.run(); return allowed;
            });
            try { action.run(); } finally { field.set(vat.getWaterTank(), original); }
            if (calls.get() < trigger) throw new AssertionError("Real native fluid admission callback was not exercised");
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    private static WitchBrewingVatBlockEntity dropAndPlace(GameTestHelper helper, WitchBrewingVatBlockEntity original, BlockPos target) {
        var level = helper.getLevel(); var pos = original.getBlockPos(); var state = original.getBlockState();
        var loot = Block.getDrops(state, level, pos, original);
        helper.assertTrue(loot.stream().filter(stack -> stack.is(GoetyRegistries.WITCH_BREWING_VAT_BLOCK.asItem())).mapToInt(ItemStack::getCount).sum() == 1,
                "Actual optional integration loot omitted/duplicated the new vat");
        var drops = new ArrayList<ItemEntity>(); for (var stack : loot) drops.add(new ItemEntity(level, pos.getX(), pos.getY(), pos.getZ(), stack));
        original.setRemoved(); NeoForge.EVENT_BUS.post(new BlockDropsEvent(level, pos, state, original, drops, null, ItemStack.EMPTY));
        var stateful = drops.stream().map(ItemEntity::getItem).filter(stack -> stack.has(DataComponents.BLOCK_ENTITY_DATA)).toList();
        helper.assertTrue(stateful.size() == 1 && stateful.getFirst().getCount() == 1, "Portable state belongs to more/less than one real vat");
        ItemStack item = ItemStack.parse(level.registryAccess(), stateful.getFirst().save(level.registryAccess())).orElseThrow();
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState()); var restored = place(helper, target, false);
        helper.assertTrue(BlockItem.updateCustomBlockEntityTag(level, null, restored.getBlockPos(), item), "Real item placement discarded vat state");
        restored.applyComponentsFromItemStack(item); restored.setControlType(RedstoneControl.HIGH); return restored;
    }
    private static final class OwnerFixture implements AutoCloseable {
        final ServerPlayer player; final Map<UUID, ServerPlayer> online; final net.minecraft.server.level.ServerLevel level;
        @SuppressWarnings("unchecked") OwnerFixture(GameTestHelper helper) {
            level = helper.getLevel(); var server = level.getServer(); var profile = new GameProfile(UUID.randomUUID(), "VatOwnerLab");
            player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), player, CommonListenerCookie.createInitial(profile, false)) {
                @Override public void send(Packet<?> packet) { }
                @Override public void send(Packet<?> packet, PacketSendListener listener) { }
            };
            try { var field = net.minecraft.server.players.PlayerList.class.getDeclaredField("playersByUUID"); field.setAccessible(true); online = (Map<UUID, ServerPlayer>)field.get(server.getPlayerList()); online.put(player.getUUID(), player); }
            catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
            var pos = helper.absolutePos(MACHINE); player.setPos(pos.getX() + .5, pos.getY() + 1, pos.getZ() + 2);
            level.addNewPlayer(player); SEHelper.getCapability(player).setSEActive(true); SEHelper.getCapability(player).setSoulEnergy(100);
        }
        @Override public void close() { online.remove(player.getUUID(), player); level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED); }
    }
}
