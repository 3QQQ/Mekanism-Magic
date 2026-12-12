package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.api.items.magic.ITotem;
import com.Polarice3.Goety.common.crafting.CauldronRecipe;
import com.Polarice3.Goety.common.crafting.PulverizeRecipe;
import com.Polarice3.Goety.common.events.spell.ChangeSoulEnergyEvent;
import com.Polarice3.Goety.common.items.ModItems;
import com.Polarice3.Goety.common.magic.spells.geomancy.PulverizeSpell;
import com.Polarice3.Goety.utils.SEHelper;
import com.example.mekanismmagic.MekanismMagic;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.common.NeoForge;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static com.example.mekanismmagic.integration.goety.GoetyRemainingTestSupport.*;

/** Real inventory/energy transactions with no acting player and no synthetic account or world target. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GoetyOfflineProcessingGameTests {
    private GoetyOfflineProcessingGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void ownerlessInternalCastPaysExactNativeDefaultsWithoutTouchingTheFrontBlock(GameTestHelper helper) {
        var machine = internal(helper);
        var front = machine.getBlockPos().relative(machine.getDirection());
        helper.getLevel().setBlockAndUpdate(front, Blocks.DIAMOND_BLOCK.defaultBlockState());
        long energy = machine.getNativeEnergyContainer().getEnergy();
        var spell = new PulverizeSpell();
        withRecipes(helper, List.of(pulverize()), () -> tick(machine));
        helper.assertTrue(machine.getBlockInputSlot().isEmpty() && owned(machine, Items.DIAMOND) == 3
                        && blocks(machine) == 1 && ITotem.currentSouls(machine.getSoulSourceSlot().getStack()) == 1_000 - spell.defaultSoulCost()
                        && energy - machine.getNativeEnergyContainer().getEnergy()
                        == MekanismUtils.getEnergyPerTick(machine, PulverizationActuatorBlockEntity.BASE_ENERGY_PER_TICK)
                            * Math.max(1, spell.defaultCastDuration())
                        && machine.getSoulCost() == spell.defaultSoulCost()
                        && helper.getLevel().getBlockState(front).is(Blocks.DIAMOND_BLOCK),
                "Ownerless processing skipped a real cost, used a player discount, or acted on the external world");
        var state = machine.saveWithoutMetadata(helper.getLevel().registryAccess()).getCompound("goety_pulverization");
        helper.assertTrue(!state.hasUUID("operator") && state.getLong("next_cast")
                        == helper.getLevel().getGameTime() + Math.max(0, spell.defaultSpellCooldown()),
                "Internal processing synthesized an operator or failed to retain the native default cooldown");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void internalItemSourceWorksAfterLogoutAndInAnotherDimensionButWorldCastingDoesNot(GameTestHelper helper) {
        try (var scope = new Scope(helper)) {
            for (int condition = 0; condition < 2; condition++) {
                var machine = internal(helper);
                var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
                saved.getCompound("goety_pulverization").putUUID("operator", scope.owner.player.getUUID());
                machine.loadWithComponents(saved, helper.getLevel().registryAccess());
                if (condition == 0) scope.owner.online.remove(scope.owner.player.getUUID(), scope.owner.player);
                else {
                    scope.owner.online.put(scope.owner.player.getUUID(), scope.owner.player);
                    var other = helper.getLevel().getServer().getLevel(Level.NETHER);
                    helper.assertTrue(other != null, "Actual Nether level is required");
                    scope.owner.player.setServerLevel(other);
                }
                withRecipes(helper, List.of(pulverize()), () -> tick(machine));
                helper.assertTrue(owned(machine, Items.DIAMOND) == 3 && machine.getBlockInputSlot().isEmpty(),
                        "A player's logout/dimension blocked a genuine item-funded internal cast");
            }
            scope.owner.player.setServerLevel(helper.getLevel());
            scope.owner.online.put(scope.owner.player.getUUID(), scope.owner.player);
            var world = place(helper, MACHINE, GoetyRegistries.PULVERIZATION_ACTUATOR_BLOCK.get(), PulverizationActuatorBlockEntity.class);
            world.getFocusSlot().setStack(new ItemStack(ModItems.PULVERIZE_FOCUS.get()));
            world.getSoulSourceSlot().setStack(totem(1_000));
            helper.assertTrue(world.toggleMode(scope.owner.player) && world.toggle(scope.owner.player), "Real nearby authorization failed");
            var front = world.getBlockPos().relative(world.getDirection());
            helper.getLevel().setBlockAndUpdate(front, Blocks.POLISHED_ANDESITE.defaultBlockState());
            scope.owner.online.remove(scope.owner.player.getUUID(), scope.owner.player);
            long energy = world.getNativeEnergyContainer().getEnergy();
            withRecipes(helper, List.of(pulverize()), () -> tick(world));
            helper.assertTrue(helper.getLevel().getBlockState(front).is(Blocks.POLISHED_ANDESITE)
                            && ITotem.currentSouls(world.getSoulSourceSlot().getStack()) == 1_000
                            && world.getNativeEnergyContainer().getEnergy() == energy && owned(world, Items.DIAMOND) == 0,
                    "Internal independence leaked into the original permission-checked world mode");
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void transferSourceStillNeedsItsOwnGenuineOnlineSameDimensionAccount(GameTestHelper helper) {
        try (var scope = new Scope(helper)) {
            var machine = internal(helper);
            machine.getSoulSourceSlot().setStack(gem(scope.owner.player.getUUID()));
            long energy = machine.getNativeEnergyContainer().getEnergy();
            scope.owner.online.remove(scope.owner.player.getUUID(), scope.owner.player);
            withRecipes(helper, List.of(pulverize()), () -> tick(machine));
            assertUnpaid(helper, machine, energy);
            scope.owner.online.put(scope.owner.player.getUUID(), scope.owner.player);
            var other = helper.getLevel().getServer().getLevel(Level.NETHER);
            helper.assertTrue(other != null, "Actual Nether level is required");
            scope.owner.player.setServerLevel(other);
            withRecipes(helper, List.of(pulverize()), () -> tick(machine));
            assertUnpaid(helper, machine, energy);
            scope.owner.player.setServerLevel(helper.getLevel());
            withRecipes(helper, List.of(pulverize()), () -> tick(machine));
            helper.assertTrue(machine.getBlockInputSlot().isEmpty() && owned(machine, Items.DIAMOND) == 3
                            && SEHelper.getSESouls(scope.owner.player) == 1_000 - new PulverizeSpell().defaultSoulCost(),
                    "The genuine transfer account failed to pay exactly the independent machine cost");
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void ownerlessBlockedOutputsAndNoPowerDoNotConsumeMaterialsOrSoulComponents(GameTestHelper helper) {
        var machine = internal(helper);
        long energy = machine.getNativeEnergyContainer().getEnergy();
        machine.getBlockOutputSlot().setStack(new ItemStack(Items.DIRT, 64));
        withRecipes(helper, List.of(pulverize()), () -> tick(machine));
        assertUnpaid(helper, machine, energy);
        machine.getBlockOutputSlot().setStack(ItemStack.EMPTY);
        machine.getNativeEnergyContainer().setEnergy(0);
        withRecipes(helper, List.of(pulverize()), () -> tick(machine));
        assertUnpaid(helper, machine, 0);
        helper.assertTrue(ITotem.currentSouls(machine.getSoulSourceSlot().getStack()) == 1_000,
                "Blocked or unpowered offline processing depleted a real totem");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void ownerlessInputCallbackReloadCannotApplyAnOldPaidImageToTheNewInstanceEpoch(GameTestHelper helper) {
        var machine = internal(helper);
        var restored = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
        restored.getCompound("goety_pulverization").putBoolean("enabled", false);
        var reloaded = new AtomicInteger();
        withRecipes(helper, List.of(pulverize()), () -> withListener(machine.getBlockInputSlot(), () -> {
            if (machine.getBlockInputSlot().isEmpty() && reloaded.compareAndSet(0, 1))
                machine.loadWithComponents(restored.copy(), helper.getLevel().registryAccess());
        }, () -> tick(machine)));
        helper.assertTrue(reloaded.get() == 1 && !machine.isEnabled() && machine.getBlockInputSlot().getCount() == 1
                        && ITotem.currentSouls(machine.getSoulSourceSlot().getStack()) == 1_000
                        && owned(machine, Items.DIAMOND) == 0 && blocks(machine) == 0,
                "Removing the actor gate allowed a stale offline journal to overwrite a restored physical source or publish old output");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 80)
    public static void ownerlessCraftAutoStartsPaysRealSoulsAndServesAfterPortableReload(GameTestHelper helper) {
        var vat = hotVat(helper);
        vat.getSoulSourceSlot().setStack(totem(1_000));
        vat.getTakeWithSlot().setStack(new ItemStack(Items.BOWL));
        var recipe = craft();
        withCraft(helper, recipe, () -> {
            for (var item : List.of(ModItems.NIGHTSHADE_BLOSSOM.get(), Items.EMERALD)) {
                var physical = new ItemStack(item);
                helper.assertTrue(whileRunning(vat, () -> vat.feedWorldItem(physical)) && physical.isEmpty(),
                        "Real ordered crafting input did not enter an ownerless machine");
            }
            tickVat(vat);
        });
        helper.assertTrue(vat.getSoulTime() == 1 && ITotem.currentSouls(vat.getSoulSourceSlot().getStack()) == 999,
                "Ownerless complete recipe did not automatically pay one real native soul step");
        var resumed = replaceSnapshot(helper, vat, GoetyRegistries.WITCH_BREWING_VAT_BLOCK.get(),
                WitchBrewingVatBlockEntity.class, vat.saveWithoutMetadata(helper.getLevel().registryAccess()));
        helper.startSequence().thenExecuteFor(5, () -> withCraft(helper, recipe, () -> tickVat(resumed)))
                .thenExecute(() -> helper.assertTrue(resumed.getNativeOutputSlot().getStack().is(Items.DIAMOND)
                                && resumed.getNativeOutputSlot().getCount() == 1 && resumed.getPendingOutput().isEmpty()
                                && resumed.getTakeWithSlot().isEmpty() && resumed.getWaterLevel() == 0
                                && ITotem.currentSouls(resumed.getSoulSourceSlot().getStack()) == 997
                                && !resumed.saveWithoutMetadata(helper.getLevel().registryAccess()).getCompound(WitchBrewingVatBlockEntity.STATE_TAG).hasUUID("operator"),
                        "Offline reload duplicated/deleted ingredients, skipped real souls/take-with, or manufactured a player owner"))
                .thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void cauldronTransferLinksDoNotBorrowLoggedOutEntitiesOrOtherDimensions(GameTestHelper helper) {
        try (var scope = new Scope(helper)) {
            ItemStack source = gem(scope.owner.player.getUUID());
            scope.owner.online.remove(scope.owner.player.getUUID(), scope.owner.player);
            helper.assertTrue(WitchBrewingVatSoulSource.souls(helper.getLevel(), source) == 0
                            && !WitchBrewingVatSoulSource.drainOne(helper.getLevel(), source),
                    "An entity lingering in the world during logout acted as an offline transfer-account cache");
            scope.owner.online.put(scope.owner.player.getUUID(), scope.owner.player);
            var other = helper.getLevel().getServer().getLevel(Level.NETHER);
            helper.assertTrue(other != null, "Actual Nether level is required");
            scope.owner.player.setServerLevel(other);
            helper.assertTrue(WitchBrewingVatSoulSource.souls(helper.getLevel(), source) == 0
                            && SEHelper.getSESouls(scope.owner.player) == 1_000,
                    "The internal cauldron bypassed its transfer item's genuine native dimension restriction");
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void realSoulLossCallbackReloadDoesNotCompleteOrMutateTheNewOwnerlessCauldronBatch(GameTestHelper helper) {
        try (var scope = new Scope(helper)) {
            var vat = hotVat(helper); vat.getSoulSourceSlot().setStack(gem(scope.owner.player.getUUID()));
            var restored = vat.saveWithoutMetadata(helper.getLevel().registryAccess());
            var requests = new AtomicInteger();
            Consumer<ChangeSoulEnergyEvent.Loss> reload = event -> {
                if (event.getEntity() == scope.owner.player && requests.incrementAndGet() == 1)
                    vat.loadWithComponents(restored.copy(), helper.getLevel().registryAccess());
            };
            withCraft(helper, craft(), () -> {
                for (var item : List.of(ModItems.NIGHTSHADE_BLOSSOM.get(), Items.EMERALD)) {
                    var physical = new ItemStack(item);
                    helper.assertTrue(whileRunning(vat, () -> vat.feedWorldItem(physical)) && physical.isEmpty(),
                            "Physical crafting materials did not enter the ownerless batch");
                }
                NeoForge.EVENT_BUS.addListener(reload);
                try { tickVat(vat); } finally { NeoForge.EVENT_BUS.unregister(reload); }
            });
            helper.assertTrue(requests.get() == 1 && SEHelper.getSESouls(scope.owner.player) == 999
                            && vat.getMode() == WitchBrewingVatBatch.Mode.IDLE && vat.getSoulTime() == 0
                            && vat.getWaterLevel() == 3 && vat.getPreparedPortion().isEmpty()
                            && vat.getPendingOutput().isEmpty() && vat.getNativeOutputSlot().isEmpty(),
                    "A foreign native Loss callback allowed stale machine work to modify or complete a newly loaded batch");
        }
        helper.succeed();
    }

    private static PulverizationActuatorBlockEntity internal(GameTestHelper helper) {
        var machine = place(helper, MACHINE, GoetyRegistries.PULVERIZATION_ACTUATOR_BLOCK.get(), PulverizationActuatorBlockEntity.class);
        machine.getFocusSlot().setStack(new ItemStack(ModItems.PULVERIZE_FOCUS.get()));
        machine.getSoulSourceSlot().setStack(totem(1_000));
        machine.getBlockInputSlot().setStack(new ItemStack(Items.POLISHED_ANDESITE));
        var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess());
        var state = saved.getCompound("goety_pulverization");
        state.putBoolean("enabled", true); state.remove("operator");
        // Migration must not reuse any old player-dependent unpaid progress.
        state.putInt("progress", 37); state.putString("identity", "internal|legacy-player-parameters");
        machine.loadWithComponents(saved, helper.getLevel().registryAccess());
        return machine;
    }
    private static RecipeHolder<PulverizeRecipe> pulverize() {
        var id = id("offline_pulverize");
        return new RecipeHolder<>(id, new PulverizeRecipe(id, Ingredient.of(Items.POLISHED_ANDESITE), new ItemStack(Items.DIAMOND, 3), Blocks.ANDESITE));
    }
    private static int blocks(PulverizationActuatorBlockEntity machine) {
        return (machine.getBlockOutputSlot().getStack().is(Items.ANDESITE) ? machine.getBlockOutputSlot().getCount() : 0)
                + (machine.getPendingBlockOutput().is(Items.ANDESITE) ? machine.getPendingBlockOutput().getCount() : 0);
    }
    private static void assertUnpaid(GameTestHelper helper, PulverizationActuatorBlockEntity machine, long energy) {
        helper.assertTrue(machine.getBlockInputSlot().getCount() == 1 && machine.getNativeEnergyContainer().getEnergy() == energy
                        && owned(machine, Items.DIAMOND) == 0 && machine.getPendingBlockOutput().isEmpty(),
                "A denied offline request consumed real input/energy or minted output");
    }
    private static WitchBrewingVatBlockEntity hotVat(GameTestHelper helper) {
        var vat = place(helper, MACHINE, GoetyRegistries.WITCH_BREWING_VAT_BLOCK.get(), WitchBrewingVatBlockEntity.class);
        var saved = vat.saveWithoutMetadata(helper.getLevel().registryAccess());
        var state = saved.getCompound(WitchBrewingVatBlockEntity.STATE_TAG);
        state.putInt("heat", WitchBrewingVatBlockEntity.HEAT_TICKS); state.putInt("water_level", 3); state.remove("operator");
        vat.loadWithComponents(saved, helper.getLevel().registryAccess());
        return vat;
    }
    private static RecipeHolder<CauldronRecipe> craft() {
        var ingredients = NonNullList.<Ingredient>create(); ingredients.add(Ingredient.of(Items.EMERALD));
        var id = id("offline_craft");
        return new RecipeHolder<>(id, new CauldronRecipe(id, new ItemStack(Items.DIAMOND), ingredients, Ingredient.of(Items.BOWL), 1, 3, 0x778899));
    }
    private static void withCraft(GameTestHelper helper, RecipeHolder<CauldronRecipe> recipe, Runnable action) {
        var manager = helper.getLevel().getRecipeManager(); var original = List.copyOf(manager.getRecipes());
        try { manager.replaceRecipes(List.of(recipe)); WitchBrewingVatRecipeBridge.refresh(manager); action.run(); }
        finally { manager.replaceRecipes(original); WitchBrewingVatRecipeBridge.refresh(manager); }
    }
    private static void tickVat(WitchBrewingVatBlockEntity vat) { whileRunning(vat, () -> { vat.onUpdateServer(); return true; }); }
    private static final class Scope implements AutoCloseable, GameTestListener {
        final Owner owner; private boolean closed;
        Scope(GameTestHelper helper) { owner = new Owner(helper); helper.testInfo.addListener(this); }
        @Override public void close() { if (!closed) { closed = true; owner.player.setServerLevel(owner.level); owner.close(); } }
        @Override public void testStructureLoaded(GameTestInfo test) { }
        @Override public void testPassed(GameTestInfo test, GameTestRunner runner) { close(); }
        @Override public void testFailed(GameTestInfo test, GameTestRunner runner) { close(); }
        @Override public void testAddedForRerun(GameTestInfo previous, GameTestInfo retry, GameTestRunner runner) { close(); }
    }
}
