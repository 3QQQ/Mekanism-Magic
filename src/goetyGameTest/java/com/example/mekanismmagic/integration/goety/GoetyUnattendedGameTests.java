package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.api.items.magic.ITotem;
import com.Polarice3.Goety.common.items.ModItems;
import com.Polarice3.Goety.common.magic.spells.geomancy.PulverizeSpell;
import com.Polarice3.Goety.common.crafting.CauldronRecipe;
import com.Polarice3.Goety.common.events.spell.ChangeSoulEnergyEvent;
import com.Polarice3.Goety.utils.SEHelper;
import com.example.mekanismmagic.MekanismMagic;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.MapCodec;
import mekanism.api.security.SecurityMode;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import mekanism.common.util.MekanismUtils;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.Services;
import net.minecraft.server.players.GameProfileCache;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static com.example.mekanismmagic.integration.goety.GoetyRemainingTestSupport.*;

/** Actual paid world/brewing operations keep their bound player without requiring a nearby menu user. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
@SuppressWarnings("removal")
@EventBusSubscriber(modid = MekanismMagic.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class GoetyUnattendedGameTests {
    private static final ThreadLocal<Runnable> INGREDIENT_CALLBACK = new ThreadLocal<>();
    private static final IngredientType<CallbackIngredient> CALLBACK_TYPE = new IngredientType<>(MapCodec.unit(CallbackIngredient::new));
    private GoetyUnattendedGameTests() { }

    @SubscribeEvent public static void registerCallbackIngredient(RegisterEvent event) {
        event.register(NeoForgeRegistries.Keys.INGREDIENT_TYPES,
                registry -> registry.register(id("unattended_reentrant_ingredient"), CALLBACK_TYPE));
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void automaticCraftPreparationCannotOverwriteABatchLoadedByARealIngredientCallback(GameTestHelper helper) {
        try (var scope = new Scope(helper)) {
            var vat = hotVat(helper); vat.rememberOperator(scope.owner.player);
            var replacement = vat.saveWithoutMetadata(helper.getLevel().registryAccess());
            var ingredients = NonNullList.<Ingredient>create(); ingredients.add(Ingredient.of(Items.EMERALD));
            var recipeId = id("unattended_reentrant_craft");
            var initial = new RecipeHolder<>(recipeId, new CauldronRecipe(recipeId, new ItemStack(Items.DIAMOND), ingredients,
                    Ingredient.EMPTY, 1, 0, 0x778899));
            withCauldronRecipe(helper, initial, () -> {
                for (var item : List.of(ModItems.NIGHTSHADE_BLOSSOM.get(), Items.EMERALD)) {
                    var unit = new ItemStack(item);
                    helper.assertTrue(whileRunning(vat, () -> vat.feedWorldItem(unit)) && unit.isEmpty(),
                            "Real crafting inputs were not consumed into the original batch");
                }
            });
            var hookedInputs = NonNullList.<Ingredient>create(); hookedInputs.add(new CallbackIngredient().toVanilla());
            var hooked = new RecipeHolder<>(recipeId, new CauldronRecipe(recipeId, new ItemStack(Items.DIAMOND), hookedInputs,
                    Ingredient.EMPTY, 1, 0, 0x778899));
            var fired = new AtomicInteger();
            withCauldronRecipe(helper, hooked, () -> {
                INGREDIENT_CALLBACK.set(() -> {
                    fired.incrementAndGet();
                    vat.loadWithComponents(replacement.copy(), helper.getLevel().registryAccess());
                });
                try {
                    var method = WitchBrewingVatBlockEntity.class.getDeclaredMethod("prepareStir", net.minecraft.server.level.ServerLevel.class,
                            net.minecraft.world.entity.player.Player.class, boolean.class);
                    method.setAccessible(true);
                    helper.assertTrue(!whileRunning(vat, () -> {
                        try { return (boolean) method.invoke(vat, helper.getLevel(), null, true); }
                        catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
                    }), "Automatic preparation committed an old result after a same-instance batch load");
                } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
                finally { INGREDIENT_CALLBACK.remove(); }
            });
            helper.assertTrue(fired.get() == 1 && vat.getMode() == WitchBrewingVatBatch.Mode.IDLE
                            && vat.getPreparedPortion().isEmpty() && vat.getPendingOutput().isEmpty()
                            && vat.getSoulTime() == 0 && vat.getNativeOutputSlot().isEmpty() && vat.getWaterLevel() == 3,
                    "A stale automatic candidate changed the newly loaded batch, water, fee state or outputs");
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 50)
    public static void emptyTakeWithAutomaticCraftServesItsPrepaidResultAfterTheRealSourceOwnerDisconnects(GameTestHelper helper) {
            var scope = new Scope(helper);
            var vat = hotVat(helper); vat.rememberOperator(scope.owner.player);
            vat.getSoulSourceSlot().setStack(gem(scope.owner.player.getUUID()));
            var ingredients = NonNullList.<Ingredient>create(); ingredients.add(Ingredient.of(Items.EMERALD));
            var recipeId = id("unattended_empty_take_with");
            var recipe = new RecipeHolder<>(recipeId, new CauldronRecipe(recipeId, new ItemStack(Items.DIAMOND), ingredients,
                    Ingredient.EMPTY, 1, 1, 0x778899));
            withCauldronRecipe(helper, recipe, () -> {
                for (var item : List.of(ModItems.NIGHTSHADE_BLOSSOM.get(), Items.EMERALD)) {
                    var unit = new ItemStack(item);
                    helper.assertTrue(whileRunning(vat, () -> vat.feedWorldItem(unit)) && unit.isEmpty(),
                            "Real empty-take-with crafting material did not enter the actual pot");
                }
                var requests = new AtomicInteger();
                Consumer<ChangeSoulEnergyEvent.Loss> disconnect = event -> {
                    if (event.getEntity() == scope.owner.player) {
                        requests.incrementAndGet();
                        scope.owner.online.remove(scope.owner.player.getUUID(), scope.owner.player);
                    }
                };
                NeoForge.EVENT_BUS.addListener(disconnect);
                try { tickVat(vat); } finally { NeoForge.EVENT_BUS.unregister(disconnect); }
                helper.assertTrue(requests.get() == 1 && vat.getMode() == WitchBrewingVatBatch.Mode.IDLE
                                && vat.getSoulTime() == 0 && SEHelper.getSESouls(scope.owner.player) == 999
                                && vat.getTakeWithSlot().isEmpty() && vat.getPendingOutput().is(Items.DIAMOND)
                                && vat.getNativeOutputSlot().isEmpty() && vat.getWaterLevel() == 0,
                        "Disconnecting after the genuine native soul request blocked or duplicated the prepaid empty-hand serving");
            });
            helper.startSequence().thenIdle(2).thenExecute(() -> withCauldronRecipe(helper, recipe, () -> {
                tickVat(vat);
                helper.assertTrue(vat.getPendingOutput().isEmpty() && vat.getNativeOutputSlot().getStack().is(Items.DIAMOND)
                                && vat.getNativeOutputSlot().getCount() == 1 && vat.getWaterLevel() == 0,
                        "The paid item did not flush exactly once with its source owner still offline");
            })).thenIdle(1).thenExecute(() -> withCauldronRecipe(helper, recipe, () -> {
                tickVat(vat);
                int count = vat.getNativeOutputSlot().getStack().is(Items.DIAMOND) ? vat.getNativeOutputSlot().getCount() : 0;
                if (vat.getPendingOutput().is(Items.DIAMOND)) count += vat.getPendingOutput().getCount();
                helper.assertTrue(count == 1 && SEHelper.getSESouls(scope.owner.player) == 999 && vat.getWaterLevel() == 0,
                        "Offline retry duplicated a prepaid serving or retried the player's native soul account");
            })).thenSucceed();
    }

    /** A registered, serializable NeoForge ingredient exercises the actual recipe matcher callback boundary. */
    private static final class CallbackIngredient implements ICustomIngredient {
        @Override public boolean test(ItemStack stack) {
            var callback = INGREDIENT_CALLBACK.get();
            if (callback != null) { INGREDIENT_CALLBACK.remove(); callback.run(); }
            return stack.is(Items.EMERALD);
        }
        @Override public Stream<ItemStack> getItems() { return Stream.of(new ItemStack(Items.EMERALD)); }
        @Override public boolean isSimple() { return false; }
        @Override public IngredientType<?> getType() { return CALLBACK_TYPE; }
        @Override public boolean equals(Object value) { return value instanceof CallbackIngredient; }
        @Override public int hashCode() { return 0x47A3; }
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 100)
    public static void completeInternalCauldronRecipeKeepsProcessingWithItsRealItemSourceAfterOwnerGoesOffline(GameTestHelper helper) {
        var scope = new Scope(helper);
        var vat = hotVat(helper);
        vat.rememberOperator(scope.owner.player);
        vat.getSoulSourceSlot().setStack(totem(1_000));
        var ingredients = NonNullList.<Ingredient>create(); ingredients.add(Ingredient.of(Items.EMERALD));
        var recipeId = id("unattended_cauldron_craft");
        var recipe = new RecipeHolder<>(recipeId, new CauldronRecipe(recipeId, new ItemStack(Items.DIAMOND), ingredients,
                Ingredient.of(Items.BOWL), 1, 3, 0x778899));
        withCauldronRecipe(helper, recipe, () -> {
            for (var item : List.of(ModItems.NIGHTSHADE_BLOSSOM.get(), Items.EMERALD)) {
                var unit = new ItemStack(item);
                helper.assertTrue(whileRunning(vat, () -> vat.feedWorldItem(unit)) && unit.isEmpty(), "Actual ordered crafting material did not enter the cauldron");
            }
        });
        vat.getTakeWithSlot().setStack(new ItemStack(Items.BOWL));
        far(scope.owner, vat.getBlockPos());
        var pausedEnergy = new AtomicLong();
        helper.startSequence().thenExecute(() -> {
            withCauldronRecipe(helper, recipe, () -> tickVat(vat));
            helper.assertTrue(vat.getSoulTime() == 1 && ITotem.currentSouls(vat.getSoulSourceSlot().getStack()) == 999,
                    "Complete physical cauldron recipe did not auto-stir and request exactly one original soul step");
            pausedEnergy.set(vat.getNativeEnergyContainer().getEnergy());
            scope.owner.online.remove(scope.owner.player.getUUID(), scope.owner.player);
        }).thenExecuteFor(4, () -> withCauldronRecipe(helper, recipe, () -> tickVat(vat))).thenExecute(() -> {
            helper.assertTrue(ITotem.currentSouls(vat.getSoulSourceSlot().getStack()) == 997
                            && vat.getNativeEnergyContainer().getEnergy() < pausedEnergy.get()
                            && vat.getTakeWithSlot().isEmpty(),
                    "A genuine item-funded automatic craft stopped offline or skipped its native soul/take-with costs");
            vat.rememberOperator(scope.visitor.player);
            helper.assertTrue(savedOperator(helper, vat).equals(scope.owner.player.getUUID()), "Nearby menu visitor replaced the automatic cauldron owner");
        }).thenWaitUntil(() -> {
            withCauldronRecipe(helper, recipe, () -> tickVat(vat));
            int diamonds = vat.getNativeOutputSlot().getStack().is(Items.DIAMOND) ? vat.getNativeOutputSlot().getCount() : 0;
            if (vat.getPendingOutput().is(Items.DIAMOND)) diamonds += vat.getPendingOutput().getCount();
            helper.assertTrue(diamonds == 1, "Waiting for the offline machine to deliver its existing paid crafting batch");
        }).thenExecute(() -> helper.assertTrue(ITotem.currentSouls(vat.getSoulSourceSlot().getStack()) == 997
                        && vat.getTakeWithSlot().isEmpty(), "Automatic stirring/serving repeated the native cost or skipped its real take-with item"))
                .thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 60)
    public static void ordinaryBrewingDoesNotGuessTheEndOfItsIngredientOrSacrificeSequence(GameTestHelper helper) {
        var scope = new Scope(helper);
        var vat = hotVat(helper); vat.rememberOperator(scope.owner.player); vat.getSoulSourceSlot().setStack(totem(1_000));
        for (var item : List.of(Items.NETHER_WART, Items.SUGAR)) {
            var unit = new ItemStack(item);
            helper.assertTrue(whileRunning(vat, () -> vat.feedWorldItem(unit)) && unit.isEmpty(), "Actual brewing material sequence was not admitted");
        }
        far(scope.owner, vat.getBlockPos()); long energy = vat.getNativeEnergyContainer().getEnergy();
        helper.startSequence().thenExecuteFor(8, () -> tickVat(vat)).thenExecute(() -> helper.assertTrue(
                vat.getMode() == WitchBrewingVatBatch.Mode.BREWING && vat.getSoulTime() == 0 && vat.getPreparedPortion().isEmpty()
                        && vat.getNativeEnergyContainer().getEnergy() == energy && ITotem.currentSouls(vat.getSoulSourceSlot().getStack()) == 1_000,
                "Safe crafting automation silently ended an unfinished native brew or substituted for its real sacrifice sequence")).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 160)
    public static void distantBoundOperatorPulverizesWithTheOriginalSoulCostAndCastTime(GameTestHelper helper) {
        var scope = new Scope(helper);
        var machine = actuator(helper, scope.owner);
        var target = machine.getBlockPos().relative(machine.getDirection());
        helper.getLevel().setBlockAndUpdate(target, Blocks.AMETHYST_BLOCK.defaultBlockState());
        far(scope.owner, machine.getBlockPos());
        helper.assertTrue(!machine.canUse(scope.owner.player), "Distant operator unexpectedly retained eight-block menu access");
        var spell = new PulverizeSpell();
        int duration = Math.max(1, spell.castDuration(scope.owner.player, machine.getFocusSlot().getStack()));
        int soulCost = spell.soulCost(scope.owner.player, machine.getFocusSlot().getStack());
        long energy = machine.getNativeEnergyContainer().getEnergy();
        long tickCost = MekanismUtils.getEnergyPerTick(machine, PulverizationActuatorBlockEntity.BASE_ENERGY_PER_TICK);
        helper.startSequence().thenExecuteFor(duration + 3, () -> tick(machine)).thenExecute(() -> {
            helper.assertTrue(helper.getLevel().getBlockState(target).isAir() && owned(machine, Items.AMETHYST_SHARD) == 4,
                    "Authorized distant operator could not complete the actual world transition/byproduct");
            helper.assertTrue(ITotem.currentSouls(machine.getSoulSourceSlot().getStack()) == 1_000 - soulCost
                            && energy - machine.getNativeEnergyContainer().getEnergy() == tickCost * duration,
                    "Removing the menu-distance gate changed native cast duration or actual FE/soul charges");
            helper.assertTrue(savedOperator(helper, machine).equals(scope.owner.player.getUUID()), "Unattended cast rebound its operator");
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void pulverizerRejectsOfflineOtherDimensionSpectatorDeadAndRevokedOwnerWithoutNearbySubstitution(GameTestHelper helper) {
        try (var scope = new Scope(helper)) {
            var machine = actuator(helper, scope.owner);
            var target = machine.getBlockPos().relative(machine.getDirection());
            helper.getLevel().setBlockAndUpdate(target, Blocks.AMETHYST_BLOCK.defaultBlockState());
            far(scope.owner, machine.getBlockPos());
            long energy = machine.getNativeEnergyContainer().getEnergy();
            scope.owner.online.remove(scope.owner.player.getUUID(), scope.owner.player);
            tick(machine);
            assertActuatorUntouched(helper, machine, energy, target, scope.owner.player.getUUID());
            scope.owner.online.put(scope.owner.player.getUUID(), scope.owner.player);

            var otherLevel = helper.getLevel().getServer().getLevel(Level.NETHER);
            helper.assertTrue(otherLevel != null && otherLevel != helper.getLevel(), "Cross-dimension guard needs the real Nether server level");
            scope.owner.player.setServerLevel(otherLevel);
            tick(machine);
            assertActuatorUntouched(helper, machine, energy, target, scope.owner.player.getUUID());
            scope.owner.player.setServerLevel(helper.getLevel());
            scope.owner.player.setGameMode(GameType.SPECTATOR);
            tick(machine);
            assertActuatorUntouched(helper, machine, energy, target, scope.owner.player.getUUID());
            scope.owner.player.setGameMode(GameType.SURVIVAL);
            float health = scope.owner.player.getHealth();
            scope.owner.player.setHealth(0);
            tick(machine);
            assertActuatorUntouched(helper, machine, energy, target, scope.owner.player.getUUID());
            scope.owner.player.setHealth(health);

            try (var profiles = new ProfileServices(helper, List.of(scope.owner.player.getGameProfile(), scope.visitor.player.getGameProfile()))) {
                machine.getSecurity().setOwnerUUID(scope.visitor.player.getUUID());
                machine.getSecurity().setMode(SecurityMode.PRIVATE);
                tick(machine);
                assertActuatorUntouched(helper, machine, energy, target, scope.owner.player.getUUID());
            }
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void completedRealBrewUsesDistantBoundBottlingActorAndMenuVisitorsCannotRebindIt(GameTestHelper helper) {
        var scope = new Scope(helper);
        var vat = brew(helper, scope.owner);
        int cost = vat.getSoulCost();
        far(scope.owner, vat.getBlockPos());
        helper.assertTrue(!vat.canUse(scope.owner.player), "Distant brewer unexpectedly retained eight-block menu access");
        new WitchBrewingVatContainer(91, scope.visitor.player.getInventory(), vat);
        helper.assertTrue(savedOperator(helper, vat).equals(scope.owner.player.getUUID()), "Opening a public cauldron menu transferred another player's batch");
        vat.getTakeWithSlot().setStack(new ItemStack(Items.GLASS_BOTTLE));
        helper.startSequence().thenWaitUntil(() -> {
            tickVat(vat);
            helper.assertTrue(ownedBrew(vat) == 1, "Waiting for the actual paid brew and distant-owner bottle serving");
        }).thenExecute(() -> {
            helper.assertTrue(vat.getSoulTime() == cost && ITotem.currentSouls(vat.getSoulSourceSlot().getStack()) == 1_000 - cost,
                    "Distant brewing/serving skipped or repeated native source soul requests");
            helper.assertTrue(vat.getTakeWithSlot().isEmpty() && savedOperator(helper, vat).equals(scope.owner.player.getUUID()),
                    "Automatic serving did not consume exactly one real bottle under its original bound actor");
        }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 360)
    public static void machineBrewServingUsesOneWaterLevelOfflineWithoutBorrowingTheOwnersBottlingSkill(GameTestHelper helper) {
        var scope = new Scope(helper);
        var vat = brew(helper, scope.owner);
        far(scope.owner, vat.getBlockPos());
        var otherLevel = helper.getLevel().getServer().getLevel(Level.NETHER);
        helper.assertTrue(otherLevel != null && otherLevel != helper.getLevel(), "Cross-dimension guard needs the real Nether server level");
        SEHelper.setBottleLevel(scope.owner.player, 5);
        int bottlingBefore = SEHelper.getBottling(scope.owner.player);
        var sequence = helper.startSequence().thenWaitUntil(() -> {
            tickVat(vat);
            helper.assertTrue(vat.getMode() == WitchBrewingVatBatch.Mode.COMPLETED, "Waiting for the real complete brew before bottling denial cases");
        });
        var servings = new AtomicInteger();
        for (int condition = 0; condition < 4; condition++) {
            int current = condition;
            sequence.thenExecute(() -> {
                if (current == 0) scope.owner.online.remove(scope.owner.player.getUUID(), scope.owner.player);
                if (current == 1) scope.owner.player.setServerLevel(otherLevel);
                if (current == 2) scope.owner.player.setGameMode(GameType.SPECTATOR);
                if (current == 3) scope.owner.player.setHealth(0);
                vat.rememberOperator(scope.visitor.player);
                vat.getTakeWithSlot().setStack(new ItemStack(Items.GLASS_BOTTLE));
            }).thenExecuteFor(3, () -> tickVat(vat)).thenExecute(() -> {
                int delivered = ownedBrew(vat); int expected = Math.min(3, current + 1);
                helper.assertTrue(delivered == (current < 3 ? 1 : 0)
                                && servings.addAndGet(delivered) == expected && vat.getWaterLevel() == Math.max(0, 3 - expected)
                                && SEHelper.getBottling(scope.owner.player) == bottlingBefore
                                && savedOperator(helper, vat).equals(scope.owner.player.getUUID()),
                        "Automatic bottling depended on a player, stole skill-based free servings, awarded offline skill or rebound its owner");
                if (current < 3) helper.assertTrue(vat.getTakeWithSlot().isEmpty(), "A machine serving skipped its real bottle");
                helper.assertTrue(vat.getPendingOutput().isEmpty(), "A machine serving did not flush before collection");
                vat.getNativeOutputSlot().setStack(ItemStack.EMPTY);
                scope.owner.online.put(scope.owner.player.getUUID(), scope.owner.player);
                scope.owner.player.setServerLevel(helper.getLevel());
                scope.owner.player.setGameMode(GameType.SURVIVAL);
                scope.owner.player.setHealth(scope.owner.player.getMaxHealth());
            });
        }
        sequence.thenExecute(() -> helper.assertTrue(servings.get() == 3 && vat.getTakeWithSlot().getCount() == 1,
                "A fourth automatic bottle received a player's free serving after all three real water levels were consumed")).thenSucceed();
    }

    private static PulverizationActuatorBlockEntity actuator(GameTestHelper helper, Owner owner) {
        var machine = place(helper, MACHINE, GoetyRegistries.PULVERIZATION_ACTUATOR_BLOCK.get(), PulverizationActuatorBlockEntity.class);
        machine.getFocusSlot().setStack(new ItemStack(ModItems.PULVERIZE_FOCUS.get()));
        machine.getSoulSourceSlot().setStack(totem(1_000));
        helper.assertTrue(machine.toggleMode(owner.player) && !machine.isInternalMode(), "World unattended fixture did not explicitly select world mode");
        helper.assertTrue(whileRunning(machine, () -> machine.toggle(owner.player)), "Nearby real operator could not explicitly enable the actuator");
        return machine;
    }

    private static WitchBrewingVatBlockEntity brew(GameTestHelper helper, Owner owner) {
        var vat = hotVat(helper);
        vat.getSoulSourceSlot().setStack(totem(1_000));
        for (var item : List.of(Items.NETHER_WART, Items.SUGAR)) {
            var physical = new ItemStack(item);
            helper.assertTrue(whileRunning(vat, () -> vat.feedWorldItem(physical)) && physical.isEmpty(), "Real ordered brew ingredient was not committed");
        }
        helper.assertTrue(whileRunning(vat, () -> vat.stir(owner.player)) && !vat.getPreparedPortion().isEmpty()
                        && vat.getSoulCost() > 0 && vat.getSoulCost() < 250,
                "Real nearby stirring did not authorize a finite nonzero-cost brew");
        return vat;
    }
    private static WitchBrewingVatBlockEntity hotVat(GameTestHelper helper) {
        var vat = place(helper, MACHINE, GoetyRegistries.WITCH_BREWING_VAT_BLOCK.get(), WitchBrewingVatBlockEntity.class);
        var saved = vat.saveWithoutMetadata(helper.getLevel().registryAccess());
        var state = saved.getCompound(WitchBrewingVatBlockEntity.STATE_TAG);
        state.putInt("heat", WitchBrewingVatBlockEntity.HEAT_TICKS); state.putInt("water_level", 3);
        vat.loadWithComponents(saved, helper.getLevel().registryAccess());
        return vat;
    }
    private static void withCauldronRecipe(GameTestHelper helper, RecipeHolder<CauldronRecipe> recipe, Runnable action) {
        var manager = helper.getLevel().getRecipeManager(); var original = List.copyOf(manager.getRecipes());
        try { manager.replaceRecipes(List.of(recipe)); WitchBrewingVatRecipeBridge.refresh(manager); action.run(); }
        finally { manager.replaceRecipes(original); WitchBrewingVatRecipeBridge.refresh(manager); }
    }

    private static void tickVat(WitchBrewingVatBlockEntity vat) {
        whileRunning(vat, () -> { vat.onUpdateServer(); return true; });
    }

    private static void far(Owner owner, net.minecraft.core.BlockPos pos) {
        owner.player.setNoGravity(true);
        owner.player.setPos(pos.getX() + 32.5, pos.getY() + 2, pos.getZ() + .5);
    }

    private static UUID savedOperator(GameTestHelper helper, com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity machine) {
        String key = machine instanceof WitchBrewingVatBlockEntity ? WitchBrewingVatBlockEntity.STATE_TAG : "goety_pulverization";
        return machine.saveWithoutMetadata(helper.getLevel().registryAccess()).getCompound(key).getUUID("operator");
    }

    private static int ownedBrew(WitchBrewingVatBlockEntity vat) {
        int count = vat.getNativeOutputSlot().getStack().is(ModItems.BREW.get()) ? vat.getNativeOutputSlot().getCount() : 0;
        return count + (vat.getPendingOutput().is(ModItems.BREW.get()) ? vat.getPendingOutput().getCount() : 0);
    }

    private static void assertActuatorUntouched(GameTestHelper helper, PulverizationActuatorBlockEntity machine,
                                                long energy, net.minecraft.core.BlockPos target, UUID owner) {
        helper.assertTrue(machine.getNativeEnergyContainer().getEnergy() == energy
                        && ITotem.currentSouls(machine.getSoulSourceSlot().getStack()) == 1_000
                        && helper.getLevel().getBlockState(target).is(Blocks.AMETHYST_BLOCK)
                        && owned(machine, Items.AMETHYST_SHARD) == 0 && savedOperator(helper, machine).equals(owner),
                "Invalid bound operator charged/replaced the world target or silently rebound to a nearby visitor");
    }

    private static final class Scope implements AutoCloseable, GameTestListener {
        final Owner owner, visitor;
        private ProfileServices profiles;
        private boolean closed;
        Scope(GameTestHelper helper) {
            owner = new Owner(helper); visitor = new Owner(helper);
            owner.player.setGameMode(GameType.SURVIVAL); visitor.player.setGameMode(GameType.SURVIVAL);
            helper.testInfo.addListener(this);
        }
        @Override public void close() {
            if (closed) return; closed = true;
            owner.player.setServerLevel(owner.level); visitor.player.setServerLevel(visitor.level);
            try { owner.close(); } finally { try { visitor.close(); } finally { if (profiles != null) profiles.close(); } }
        }
        @Override public void testStructureLoaded(GameTestInfo test) { }
        @Override public void testPassed(GameTestInfo test, GameTestRunner runner) { close(); }
        @Override public void testFailed(GameTestInfo test, GameTestRunner runner) { close(); }
        @Override public void testAddedForRerun(GameTestInfo previous, GameTestInfo retry, GameTestRunner runner) { close(); }
    }

    /** Real GameTestServer security resolution, retained until an asynchronous denial test finishes. */
    private static final class ProfileServices implements AutoCloseable {
        private final MinecraftServer server;
        private java.lang.reflect.Field field;
        private Services previous, installed;
        private GameProfileCache cache;
        private Path directory;
        private boolean closed;
        ProfileServices(GameTestHelper helper, List<GameProfile> profiles) {
            server = helper.getLevel().getServer();
            try {
                field = MinecraftServer.class.getDeclaredField("services"); field.setAccessible(true);
                previous = (Services)field.get(server);
                directory = Files.createTempDirectory("goety-unattended-profiles-");
                cache = new GameProfileCache(previous.profileRepository(), directory.resolve("usercache.json").toFile());
                for (var profile : profiles) cache.add(profile);
                installed = new Services(previous.sessionService(), previous.servicesKeySet(), previous.profileRepository(), cache);
                field.set(server, installed);
            } catch (ReflectiveOperationException | java.io.IOException failure) {
                close(); throw new AssertionError("Could not install actual native security profile services", failure);
            } catch (RuntimeException | Error failure) {
                close(); throw failure;
            }
        }
        @Override public void close() {
            if (closed) return; closed = true;
            try { if (field != null && previous != null && (installed == null || field.get(server) == installed)) field.set(server, previous); }
            catch (IllegalAccessException failure) { throw new AssertionError(failure); }
            finally {
                if (cache != null) cache.clearExecutor();
                if (directory != null) try { Files.deleteIfExists(directory.resolve("usercache.json")); Files.deleteIfExists(directory); }
                catch (java.io.IOException failure) { MekanismMagic.LOGGER.warn("Could not remove unattended-test profile cache {}", directory, failure); }
            }
        }
    }
}
