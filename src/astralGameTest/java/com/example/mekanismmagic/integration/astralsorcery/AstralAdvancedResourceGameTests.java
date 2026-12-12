package com.example.mekanismmagic.integration.astralsorcery;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.common.resource.LumenResources;
import hellfirepvp.astralsorcery.common.block.tile.CelestialCrystalClusterBlock;
import hellfirepvp.astralsorcery.common.block.tile.GemCrystalClusterBlock;
import hellfirepvp.astralsorcery.common.block.tile.LumenArrayBlock;
import hellfirepvp.astralsorcery.common.component.ConstellationPaperComponent;
import hellfirepvp.astralsorcery.common.component.CrystalAttributesComponent;
import hellfirepvp.astralsorcery.common.constellation.level.LevelSkyHandler;
import hellfirepvp.astralsorcery.common.entity.item.ItemEntityCrystal;
import hellfirepvp.astralsorcery.common.event.RecipeEvent;
import hellfirepvp.astralsorcery.common.lib.*;
import hellfirepvp.astralsorcery.common.lumen.ILumenHandler;
import hellfirepvp.astralsorcery.common.lumen.Lumen;
import hellfirepvp.astralsorcery.common.lumen.LumenStack;
import hellfirepvp.astralsorcery.common.recipe.attunement.ItemAttunementRecipe;
import hellfirepvp.astralsorcery.common.recipe.liquid.LiquidStarlightRecipe;
import hellfirepvp.astralsorcery.common.recipe.liquid.output.LiquidStarlightOutputFormCrystalCluster;
import hellfirepvp.astralsorcery.common.recipe.lumen.LumenGenerationRecipe;
import hellfirepvp.astralsorcery.common.tile.TileAttunementAltar;
import hellfirepvp.astralsorcery.common.tile.TileCelestialCrystalCluster;
import hellfirepvp.astralsorcery.common.tile.TileGemCrystalCluster;
import hellfirepvp.astralsorcery.common.tile.TileLumenArray;
import hellfirepvp.astralsorcery.common.tile.base.TileEntitySynchronized;
import mekanism.api.Action;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/** Real registered machines/native tiles; detached tests are explicitly limited to inventory/math contracts. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AstralAdvancedResourceGameTests {
    private static final BlockPos MACHINE = new BlockPos(2, 2, 2), RESTORED = new BlockPos(4, 2, 2), NATIVE = new BlockPos(6, 2, 4);
    private AstralAdvancedResourceGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void fourteenNativeIntegerBuffersSimulateAndSaveWithoutCrossTypeMixing(GameTestHelper helper) {
        AtomicInteger notifications = new AtomicInteger();
        var buffer = new AstralLumenBuffer(4000, type -> LumenResources.contains(AstralLumenBuffer.id(type)), notifications::incrementAndGet);
        for (var id : LumenResources.IDS) {
            Lumen type = AstralLumenBuffer.resolve(id);
            helper.assertTrue(type != null && buffer.fill(type.stack(123), ILumenHandler.Action.SIMULATE) == 123 && buffer.amount(type) == 0, "Lumen simulation mutated native type " + id);
            helper.assertTrue(buffer.fill(type.stack(123), ILumenHandler.Action.EXECUTE) == 123, "Native type fill failed " + id);
            helper.assertTrue(buffer.drain(type, 74, ILumenHandler.Action.SIMULATE).getAmount() == 74 && buffer.amount(type) == 123, "Drain simulation mutated type " + id);
            helper.assertTrue(buffer.drain(type, 74, ILumenHandler.Action.EXECUTE).getAmount() == 74 && buffer.amount(type) == 49, "Native points were rounded into flask units " + id);
        }
        var saved = buffer.save(); var restored = new AstralLumenBuffer(4000, type -> true, () -> { }); restored.load(saved);
        helper.assertTrue(restored.save().equals(saved) && restored.getContainedLumen().size() == 14 && notifications.get() == 28, "Fourteen-type save/callback contract failed");
        helper.assertTrue(!restored.exchange(Map.of(LumenAS.AEVITAS.get(), 50), Map.of(LumenAS.ARMARA.get(), 100), ILumenHandler.Action.EXECUTE)
                && restored.save().equals(saved), "Failed combined debit partially charged another type");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 220)
    public static void generationMatchesActualNativeMidInventoryProductionAndLiquidBill(GameTestHelper helper) {
        atProductionTick(helper, () -> {
            var recipe = generation("native_midpoint", 4F, 2.5F, Map.of());
            withRecipes(helper, List.of(recipe), () -> {
                var machine = place(helper, MACHINE, AstralAdvancedMachineKind.LUMEN_GENERATOR);
                machine.role(0).setStack(new ItemStack(Items.EMERALD)); machine.lumen().fill(LumenAS.AEVITAS.stack(2000), ILumenHandler.Action.EXECUTE);
                helper.setBlock(NATIVE, BlocksAS.LUMEN_ARRAY.get().defaultBlockState().setValue(LumenArrayBlock.ENABLED, true));
                TileLumenArray nativeArray = helper.getBlockEntity(NATIVE); var data = nativeArray.getTileData();
                data.getFluidTank().fill(FluidsAS.LIQUID_STARLIGHT.stack(2000), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
                data.getLumenHandler().fill(LumenAS.AEVITAS.stack(2000), ILumenHandler.Action.EXECUTE);
                data.getInventory().setStackInSlot(0, new ItemStack(Items.EMERALD));
                nativeArray.serverTick(helper.getLevel()); tick(machine);
                int nativePoints = data.getLumenHandler().getContainedLumen(LumenAS.AEVITAS).orElseThrow().getAmount();
                helper.assertTrue(nativePoints == 2040 && machine.getStoredLumen(LumenAS.AEVITAS.getKey().location()) == nativePoints,
                        "Midpoint attempts do not match the actual native array");
                helper.assertTrue(data.getContainedFluid().getAmount() == 1995 && machine.tank(0).getFluidAmount() == 1995,
                        "Native attempt liquid cost was replaced with a fixed amount or omitted");
                helper.assertTrue(machine.role(0).getCount() == 1, "Unshattered native catalyst was consumed");
            });
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 220)
    public static void zeroNativeOutputStillPaysAttemptLiquidAndAlchemyDebitsEveryRequiredType(GameTestHelper helper) {
        atProductionTick(helper, () -> {
            var zero = generation("zero_output", 0F, 2.5F, Map.of());
            withRecipes(helper, List.of(zero), () -> {
                var machine = place(helper, MACHINE, AstralAdvancedMachineKind.LUMEN_GENERATOR); machine.role(0).setStack(new ItemStack(Items.EMERALD)); tick(machine);
                helper.assertTrue(machine.tank(0).getFluidAmount() == 1995 && machine.lumen().getContainedLumen().isEmpty(), "Zero successful attempts refunded the native maintenance loss");
            });
            var combination = new RecipeHolder<>(id("alchemy"), new LumenGenerationRecipe(Ingredient.of(Items.EMERALD), LumenAS.SOLYN.get(), 20, 4, 2.5F, 0,
                    Map.of(LumenAS.AEVITAS.get(), 2, LumenAS.ARMARA.get(), 3)));
            withRecipes(helper, List.of(combination), () -> {
                var machine = place(helper, RESTORED, AstralAdvancedMachineKind.LUMEN_ALCHEMY_FURNACE);
                var state = machine.process().copy(); state.putString("selected_lumen", "astralsorcery:solyn"); machine.state(state); machine.role(0).setStack(new ItemStack(Items.EMERALD));
                machine.lumen().fill(LumenAS.SOLYN.stack(2000), ILumenHandler.Action.EXECUTE);
                machine.lumen().fill(LumenAS.AEVITAS.stack(100), ILumenHandler.Action.EXECUTE); machine.lumen().fill(LumenAS.ARMARA.stack(100), ILumenHandler.Action.EXECUTE);
                tick(machine);
                helper.assertTrue(machine.lumen().amount(LumenAS.SOLYN.get()) == 2040 && machine.lumen().amount(LumenAS.AEVITAS.get()) == 96
                        && machine.lumen().amount(LumenAS.ARMARA.get()) == 94 && machine.tank(0).getFluidAmount() == 1995, "Combined lumen missed one native input or billed twice");
                helper.assertTrue(!machine.canInputLumen(ResourceLocation.parse("astralsorcery:solyn"), null)
                        && machine.canOutputLumen(ResourceLocation.parse("astralsorcery:solyn"), null)
                        && machine.extractLumen(ResourceLocation.parse("astralsorcery:aevitas"), Long.MAX_VALUE, Action.EXECUTE) == 0,
                        "Input cache became an AE product or generated lumen admitted free external input");
            });
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 220)
    public static void canceledReentrantStartAndUnknownSubclassCannotBillOrReroll(GameTestHelper helper) {
        atProductionTick(helper, () -> {
            var recipe = generation("cancel", 4, 1, Map.of());
            withRecipes(helper, List.of(recipe), () -> {
                var machine = place(helper, MACHINE, AstralAdvancedMachineKind.LUMEN_GENERATOR); machine.role(0).setStack(new ItemStack(Items.EMERALD)); long energy = machine.getNativeEnergyContainer().getEnergy();
                AtomicInteger starts = new AtomicInteger(); Consumer<AstralAdvancedMachineEvent> listener = event -> {
                    if (event.getMachine() == machine) { starts.incrementAndGet(); machine.onUpdateServer(); event.setCanceled(true); }
                };
                NeoForge.EVENT_BUS.addListener(listener); try { tick(machine); } finally { NeoForge.EVENT_BUS.unregister(listener); }
                var state = machine.saveWithoutMetadata(helper.getLevel().registryAccess()).getCompound(AstralAdvancedMachineBlockEntity.STATE_TAG);
                helper.assertTrue(starts.get() == 1 && !state.getBoolean("random_initialized") && machine.getNativeEnergyContainer().getEnergy() == energy
                        && machine.tank(0).getFluidAmount() == 2000 && machine.role(0).getCount() == 1, "Canceled nested callback advanced or charged the real machine");
            });
            var unknown = new RecipeHolder<>(id("unknown"), new LumenGenerationRecipe(Ingredient.of(Items.EMERALD), LumenAS.AEVITAS.get(), 20, 4, 1, 0, Map.of()) { });
            withRecipes(helper, List.of(unknown), () -> {
                var machine = place(helper, RESTORED, AstralAdvancedMachineKind.LUMEN_GENERATOR); machine.role(0).setStack(new ItemStack(Items.EMERALD)); long energy = machine.getNativeEnergyContainer().getEnergy(); tick(machine);
                helper.assertTrue(machine.getNativeEnergyContainer().getEnergy() == energy && machine.tank(0).getFluidAmount() == 2000, "Unknown native subclass executed through the generic path");
            });
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void wrongSavedMediumAndRedstoneCannotConsumeUnpaidCatalyst(GameTestHelper helper) {
        withRecipes(helper, List.of(generation("medium", 4, 1, Map.of())), () -> {
            var machine = place(helper, MACHINE, AstralAdvancedMachineKind.LUMEN_GENERATOR); machine.role(0).setStack(new ItemStack(Items.EMERALD));
            long energy = machine.getNativeEnergyContainer().getEnergy(); machine.tank(0).setStackUnchecked(new FluidStack(Fluids.WATER, 2000));
            var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess()); machine.loadWithComponents(saved, helper.getLevel().registryAccess()); tick(machine);
            helper.assertTrue(machine.role(0).getCount() == 1 && machine.tank(0).getFluid().is(Fluids.WATER)
                    && machine.getNativeEnergyContainer().getEnergy() == energy && machine.lumen().getContainedLumen().isEmpty(), "Malformed saved water was billed as starlight or deleted");
            machine.tank(0).setStack(FluidsAS.LIQUID_STARLIGHT.stack(2000)); machine.setControlType(RedstoneControl.HIGH);
            machine.onUpdateServer(); helper.assertTrue(machine.tank(0).getFluidAmount() == 2000 && machine.getNativeEnergyContainer().getEnergy() == energy, "Redstone stop was treated as a processing attempt");
        }); helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void crystallizerHarvestLowersOneStageAndPaidOutputSurvivesRealDrops(GameTestHelper helper) {
        var machine = place(helper, MACHINE, AstralAdvancedMachineKind.LUMEN_CRYSTALLIZATION_CHAMBER);
        var holder = helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeTypesAS.LUMEN_CRYSTALLIZATION_TYPE.get()).stream()
                .filter(h -> h.value().getLumenToCrystallize() == LumenAS.AEVITAS.get()).findFirst().orElseThrow();
        var state = machine.process().copy(); state.putString("cluster_lumen", "astralsorcery:aevitas"); state.putInt("cluster_stage", 4); state.putString("cluster_recipe", holder.id().toString());
        state.put("cluster_definition", holder.value().CODEC.codec().encodeStart(RegistryOps.create(NbtOps.INSTANCE, helper.getLevel().registryAccess()), holder.value()).getOrThrow()); machine.state(state);
        machine.lumen().fill(LumenAS.AEVITAS.stack(400), ILumenHandler.Action.EXECUTE); long energy = machine.getNativeEnergyContainer().getEnergy(); tick(machine);
        helper.assertTrue(machine.process().getInt("cluster_stage") == 3 && machine.pendingOutputs().size() == 1
                && machine.lumen().amount(LumenAS.AEVITAS.get()) == 400 && machine.getNativeEnergyContainer().getEnergy() == energy,
                "Harvest destroyed the cluster, duplicated growth cost or billed mature maintenance");
        var restored = dropAndPlace(helper, machine); restored.onUpdateServer(); restored.onUpdateServer();
        helper.assertTrue(restored.process().getInt("cluster_stage") == 3 && restored.role(47).getCount() == 1
                && restored.role(47).getStack().getOrDefault(DataComponentsAS.LUMEN, hellfirepvp.astralsorcery.common.component.LumenComponent.EMPTY).lumen().value() == LumenAS.AEVITAS.get()
                && restored.lumen().amount(LumenAS.AEVITAS.get()) == 400 && restored.pendingOutputs().isEmpty(), "Actual loot/placement repeated paid harvest or lost type/stage");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void gemOverripeningMatchesAnActualNativeClusterWithoutChoosingItsType(GameTestHelper helper) {
        var machine = place(helper, MACHINE, AstralAdvancedMachineKind.DYNAMISM_GEM_CULTIVATOR);
        var state = machine.process().copy(); state.putBoolean("manual_harvest", true);
        CompoundTag crop = new CompoundTag(); crop.putBoolean("gem", true); crop.putString("gem_stage", "STAGE_2_DAY"); state.put("crop", crop); machine.state(state);
        helper.setBlock(NATIVE, BlocksAS.GEM_CRYSTAL_CLUSTER.get().defaultBlockState().setValue(GemCrystalClusterBlock.STAGE, GemCrystalClusterBlock.GrowthStageType.STAGE_2_DAY));
        TileGemCrystalCluster nativeCrop = helper.getBlockEntity(NATIVE);
        long seed = seedFor(7200); seedMachine(machine, seed); nativeRandom(nativeCrop).setSeed(mix(seed + 0x9E3779B97F4A7C15L));
        nativeCrop.serverTick(helper.getLevel()); tick(machine);
        helper.assertTrue(nativeCrop.getBlockState().getValue(GemCrystalClusterBlock.STAGE) == GemCrystalClusterBlock.GrowthStageType.STAGE_1
                && machine.process().getCompound("crop").getString("gem_stage").equals("STAGE_1") && machine.pendingOutputs().isEmpty(),
                "Delayed harvesting froze the mature gem or selected an arbitrary final gem type"); helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void celestialInternalOreDegeneratesWithActualNativeChanceAndReturnsRealIron(GameTestHelper helper) {
        var machine = place(helper, MACHINE, AstralAdvancedMachineKind.CELESTIAL_CRYSTAL_CULTIVATOR); clearSky(helper, MACHINE); clearSky(helper, NATIVE);
        var state = machine.process().copy(); state.putBoolean("manual_harvest", true); CompoundTag crop = new CompoundTag(); crop.putBoolean("gem", false); crop.putInt("stage", 0);
        crop.put("crystal", ItemsAS.CELESTIAL_CRYSTAL.toStack().save(helper.getLevel().registryAccess())); state.put("crop", crop); machine.state(state);
        machine.role(44).setStack(new ItemStack(BlocksAS.STARMETAL_ORE, 2));
        helper.setBlock(NATIVE.below(), BlocksAS.STARMETAL_ORE.get()); helper.setBlock(NATIVE, BlocksAS.CELESTIAL_CRYSTAL_CLUSTER.get());
        TileCelestialCrystalCluster nativeCrop = helper.getBlockEntity(NATIVE); long seed = seedFor(24000); seedMachine(machine, seed); nativeRandom(nativeCrop).setSeed(mix(seed + 0x9E3779B97F4A7C15L));
        nativeCrop.serverTick(helper.getLevel()); tick(machine);
        helper.assertTrue(helper.getLevel().getBlockState(helper.absolutePos(NATIVE.below())).is(Blocks.IRON_ORE)
                && machine.role(44).getCount() == 1 && machine.pendingOutputs().stream().anyMatch(stack -> stack.is(Items.IRON_ORE) && stack.getCount() == 1),
                "Internal catalyst was free, consumed the whole stack or omitted native ore degradation"); helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void survivalSeedFormationUsesRealInputsAndNativeCancelableStart(GameTestHelper helper) {
        var nativeHolder = AstralImmersionRecipeBridge.scan(helper.getLevel().getRecipeManager()).stream()
                .filter(holder -> holder.value().getOutputModifiers().getFirst().getClass() == LiquidStarlightOutputFormCrystalCluster.class).findFirst().orElseThrow();
        var source = nativeHolder.value(); var fixture = new RecipeHolder<>(id("formation"), new LiquidStarlightRecipe(source.getInput(), source.getOtherInputs(), 0, 0,
                source.getColor(), source.getOutputModifiers(), source.consumesLiquid(), source.consumesInputs()));
        withRecipes(helper, List.of(fixture), () -> {
            var machine = place(helper, MACHINE, AstralAdvancedMachineKind.CELESTIAL_CRYSTAL_CULTIVATOR);
            machine.role(0).setStack(source.getInput().ingredient().getItems()[0].copyWithCount(source.getInput().count()));
            for (int i = 0; i < source.getOtherInputs().size(); i++) { var input = source.getOtherInputs().get(i); machine.role(i + 1).setStack(input.ingredient().getItems()[0].copyWithCount(input.count())); }
            long energy = machine.getNativeEnergyContainer().getEnergy(); AtomicInteger starts = new AtomicInteger();
            Consumer<RecipeEvent.LiquidStarlight.Start> cancel = event -> { if (event.getRecipe().id().equals(fixture.id())) { starts.incrementAndGet(); event.setCanceled(true); machine.onUpdateServer(); } };
            NeoForge.EVENT_BUS.addListener(cancel); try { tick(machine); } finally { NeoForge.EVENT_BUS.unregister(cancel); }
            helper.assertTrue(starts.get() == 1 && !machine.process().contains("crop") && machine.tank(0).getFluidAmount() == 2000
                    && machine.getNativeEnergyContainer().getEnergy() == energy, "Native formation cancellation billed or used a fake preselected crop: starts="
                    + starts.get() + ", crop=" + machine.process().contains("crop") + ", fluid=" + machine.tank(0).getFluidAmount()
                    + ", energy=" + machine.getNativeEnergyContainer().getEnergy() + "/" + energy + ", status=" + machine.getStatusKey());
            var saved = machine.saveWithoutMetadata(helper.getLevel().registryAccess()); saved.getCompound(AstralAdvancedMachineBlockEntity.STATE_TAG).putLong("last_work_tick", Long.MIN_VALUE); machine.loadWithComponents(saved, helper.getLevel().registryAccess()); tick(machine);
            helper.assertTrue(machine.process().contains("crop") && machine.tank(0).getFluidAmount() == 1000 && machine.stack(0).isEmpty(), "Survival seed formation skipped native ingredients/liquid or emitted an instant mature crystal");
        }); helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void itemAttunementMatchesTheActualNativeActiveRecipeAndPreservesComponents(GameTestHelper helper) {
        long oldTime = helper.getLevel().getDayTime(); helper.getLevel().setDayTime(18000);
        ItemEntityCrystal entity = null;
        try {
            var context = LevelSkyHandler.getContext(helper.getLevel()).orElseThrow(); context.getConstellationHandler().tick(helper.getLevel());
            var constellation = context.getConstellationHandler().getActiveConstellations().getFirst();
            var machine = place(helper, MACHINE, AstralAdvancedMachineKind.ITEM_ATTUNEMENT_STATION); clearSky(helper, MACHINE);
            ItemStack input = ItemsAS.ROCK_CRYSTAL.toStack(); input.set(DataComponents.CUSTOM_NAME, Component.literal("Real attunement component")); machine.role(0).setStack(input.copy());
            ItemStack paper = ItemsAS.CONSTELLATION_PAPER.toStack(); paper.set(DataComponentsAS.CONSTELLATION_PAPER, new ConstellationPaperComponent(constellation)); machine.role(55).setStack(paper);
            helper.setBlock(NATIVE, BlocksAS.ATTUNEMENT_ALTAR.get()); TileAttunementAltar nativeAltar = helper.getBlockEntity(NATIVE);
            var nativeSave = nativeAltar.saveWithoutMetadata(helper.getLevel().registryAccess()); nativeSave.getCompound(TileEntitySynchronized.KEY_SAVE_DATA).putString("activeConstellation", RegistriesAS.REGISTRY_CONSTELLATIONS.getKey(constellation).toString()); nativeAltar.loadWithComponents(nativeSave, helper.getLevel().registryAccess());
            entity = EntitiesAS.ITEM_CRYSTAL.get().create(helper.getLevel()); helper.assertTrue(entity != null, "Missing real native crystal entity factory");
            entity.setItem(input.copy()); var pos = helper.absolutePos(NATIVE).above(); entity.setPos(pos.getX() + .5, pos.getY() + .2, pos.getZ() + .5); entity.setNoGravity(true); entity.setUnlimitedLifetime();
            helper.assertTrue(helper.getLevel().addFreshEntity(entity) && !entity.isRemoved(), "Native oracle entity was not registered");
            var active = ItemAttunementRecipe.INSTANCE.createActiveRecipe(nativeAltar); helper.assertTrue(active != null, "Real native attunement did not accept the same item/constellation");
            machine.setControlType(RedstoneControl.DISABLED);
            for (int i = 0; i < 500; i++) { active.tick(LogicalSide.SERVER, nativeAltar); AstralAttunementExecution.tick(machine); }
            helper.assertTrue(active.isFinished(nativeAltar), "Native active attunement counter did not reach 500"); active.finishRecipe(nativeAltar);
            helper.assertTrue(machine.pendingOutputs().size() == 1 && ItemStack.matches(machine.pendingOutputs().getFirst(), entity.getItem())
                    && machine.stack(0).isEmpty(), "Internal attunement lost native item replacement/components or did not pay its input");
        } finally { helper.getLevel().setDayTime(oldTime); if (entity != null) entity.discard(); }
        helper.succeed();
    }

    private static RecipeHolder<LumenGenerationRecipe> generation(String name, float multiplier, float liquid, Map<Lumen, Integer> inputs) {
        return new RecipeHolder<>(id(name), new LumenGenerationRecipe(Ingredient.of(Items.EMERALD), LumenAS.AEVITAS.get(), 20, multiplier, liquid, 0, inputs));
    }
    private static ResourceLocation id(String name) { return ResourceLocation.fromNamespaceAndPath("mekanism_magic", "advanced_test_" + name); }
    private static void atProductionTick(GameTestHelper helper, Runnable body) {
        long now = helper.getLevel().getGameTime(); int delay = (int)(120 - now % 20);
        helper.runAfterDelay(delay, () -> { body.run(); helper.succeed(); });
    }
    private static void withRecipes(GameTestHelper helper, List<? extends RecipeHolder<?>> recipes, Runnable body) {
        var manager = helper.getLevel().getRecipeManager(); var before = List.copyOf(manager.getRecipes());
        try { manager.replaceRecipes(List.copyOf(recipes)); body.run(); } finally { manager.replaceRecipes(before); }
    }
    private static AstralAdvancedMachineBlockEntity place(GameTestHelper helper, BlockPos position, AstralAdvancedMachineKind kind) {
        helper.setBlock(position, Blocks.AIR); helper.setBlock(position, AstralAdvancedRegistries.block(kind).get());
        AstralAdvancedMachineBlockEntity machine = helper.getBlockEntity(position); machine.getNativeEnergyContainer().setEnergy(2_000_000);
        if (machine.tank(0) != null) machine.tank(0).setStack(FluidsAS.LIQUID_STARLIGHT.stack(2000)); machine.setControlType(RedstoneControl.HIGH); return machine;
    }
    private static void tick(AstralAdvancedMachineBlockEntity machine) {
        machine.setControlType(RedstoneControl.DISABLED); try { machine.onUpdateServer(); } finally { machine.setControlType(RedstoneControl.HIGH); }
    }
    private static void clearSky(GameTestHelper helper, BlockPos position) {
        var absolute = helper.absolutePos(position); for (int y = absolute.getY() + 1; y < helper.getLevel().getMaxBuildHeight(); y++) helper.getLevel().setBlockAndUpdate(new BlockPos(absolute.getX(), y, absolute.getZ()), Blocks.AIR.defaultBlockState());
    }
    private static long seedFor(int bound) { for (long seed = 0; ; seed++) if (RandomSource.create(mix(seed + 0x9E3779B97F4A7C15L)).nextInt(bound) == 0) return seed; }
    private static long mix(long value) { value = (value ^ value >>> 30) * 0xBF58476D1CE4E5B9L; value = (value ^ value >>> 27) * 0x94D049BB133111EBL; return value ^ value >>> 31; }
    private static void seedMachine(AstralAdvancedMachineBlockEntity machine, long seed) {
        var saved = machine.saveWithoutMetadata(machine.server().registryAccess()); var data = saved.getCompound(AstralAdvancedMachineBlockEntity.STATE_TAG);
        data.putBoolean("random_initialized", true); data.putLong("random_state", seed); data.putLong("last_work_tick", Long.MIN_VALUE); machine.loadWithComponents(saved, machine.server().registryAccess());
    }
    private static RandomSource nativeRandom(TileEntitySynchronized<?> tile) {
        try { var field = TileEntitySynchronized.class.getDeclaredField("rand"); field.setAccessible(true); return (RandomSource)field.get(tile); }
        catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
    private static AstralAdvancedMachineBlockEntity dropAndPlace(GameTestHelper helper, AstralAdvancedMachineBlockEntity original) {
        var level = helper.getLevel(); var pos = original.getBlockPos(); var state = original.getBlockState(); var kind = original.kind();
        var drops = new ArrayList<ItemEntity>(); for (var stack : Block.getDrops(state, level, pos, original)) drops.add(new ItemEntity(level, pos.getX(), pos.getY(), pos.getZ(), stack));
        original.setRemoved(); NeoForge.EVENT_BUS.post(new BlockDropsEvent(level, pos, state, original, drops, null, ItemStack.EMPTY));
        var machines = drops.stream().map(ItemEntity::getItem).filter(stack -> stack.has(DataComponents.BLOCK_ENTITY_DATA)).toList();
        helper.assertTrue(machines.size() == 1, "Native conditional loot omitted portable paid state");
        var item = ItemStack.parse(level.registryAccess(), machines.getFirst().save(level.registryAccess())).orElseThrow(); level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        var restored = place(helper, RESTORED, kind); helper.assertTrue(BlockItem.updateCustomBlockEntityTag(level, null, restored.getBlockPos(), item), "Actual placement refused advanced tile data");
        restored.applyComponentsFromItemStack(item); restored.setControlType(RedstoneControl.HIGH); return restored;
    }
}
