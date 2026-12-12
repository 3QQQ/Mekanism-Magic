package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.arsnouveau.ArsApparatusRecipeViews;
import com.example.mekanismmagic.integration.arsnouveau.ArsNouveauRecipeBridge;
import com.example.mekanismmagic.integration.arsnouveau.ArsNouveauRecipeScanner;
import com.hollingsworth.arsnouveau.common.crafting.recipes.ArmorUpgradeRecipe;
import com.hollingsworth.arsnouveau.common.crafting.recipes.EnchantmentRecipe;
import com.hollingsworth.arsnouveau.setup.registry.DataComponentRegistry;
import com.example.mekanismmagic.integration.forbiddenarcanus.ForbiddenArcanusRecipeCatalog;
import com.example.mekanismmagic.integration.forbiddenarcanus.ForbiddenArcanusRecipeCatalog.FireType;
import com.example.mekanismmagic.integration.forbiddenarcanus.ForbiddenRecipeDisplayCatalog;
import hellfirepvp.astralsorcery.common.block.tile.GemCrystalClusterBlock.GrowthStageType;
import hellfirepvp.astralsorcery.common.component.AttunedConstellationComponent;
import hellfirepvp.astralsorcery.common.component.ConstellationPaperComponent;
import hellfirepvp.astralsorcery.common.component.CrystalAttributesComponent;
import hellfirepvp.astralsorcery.common.lib.ConstellationsAS;
import hellfirepvp.astralsorcery.common.item.block.CelestialCrystalClusterBlockItem;
import hellfirepvp.astralsorcery.common.item.block.GemCrystalClusterBlockItem;
import hellfirepvp.astralsorcery.common.lib.CrystalPropertiesAS;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.ItemsAS;
import mekanism.api.inventory.IInventorySlot;
import mekanism.api.tier.BaseTier;
import mekanism.common.block.attribute.Attribute;
import mekanism.common.block.attribute.AttributeUpgradeable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;

/** Real native recipes and paid transactions; no stub recipes, fake players or automatic orders. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class UniversalPrototypeGameTests {
    private static final BlockPos POS = new BlockPos(5, 7, 1);
    private static final ResourceLocation AMETHYST = ResourceLocation.fromNamespaceAndPath("ars_nouveau", "imbuement_amethyst");
    private static final WeakHashMap<UniversalMagicMachineBlockEntity, Long> MANUAL_TIMES = new WeakHashMap<>();

    private UniversalPrototypeGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void arsFixedNativeRecipesAdmitExactAeOrders(GameTestHelper helper) {
        var level = helper.getLevel();
        var conversion = place(helper, UniversalMachineProfile.CONVERSION);
        var imbuement = UniversalProcessRecipe.find(level, AMETHYST).orElseThrow();
        helper.assertTrue(offerProcessingPattern(conversion, List.of(aeStack(new ItemStack(Items.AMETHYST_SHARD))),
                List.of(aeStack(imbuement.result()))), "The native gem imbuement did not admit an ordinary AE processing pattern");
        conversion.insertResource(UniversalMagicResources.COMMON, imbuement.magic(), false);
        untilOutput(helper, conversion, 1);
        helper.assertTrue(ItemStack.matches(output(conversion).getStack(), imbuement.result()), "The imbuement order never returned its gem");

        var assembly = place(helper, UniversalMachineProfile.ASSEMBLY);
        var fixed = ArsApparatusRecipeViews.recipes(level).stream()
                .filter(view -> ArsApparatusRecipeViews.isFixedUniversal(view.recipe()) && !ArsApparatusRecipeViews.pedestalIngredients(view.recipe()).isEmpty())
                .filter(view -> UniversalProcessRecipe.find(level, view.id()).isPresent()).findFirst().orElseThrow();
        var declaration = UniversalProcessRecipe.find(level, fixed.id()).orElseThrow();
        helper.assertTrue(assembly.lockFromCatalog(fixed.id(), declaration.branch()), "The native apparatus entry cannot be locked");
        var offered = declaration.items().stream().map(need -> aeStack(need.ingredient().getItems()[0].copyWithCount(need.count()))).toList();
        var product = List.of(aeStack(declaration.result()));
        helper.assertTrue(!offerProcessingPattern(assembly, offered.subList(1, offered.size()), product)
                        && assembly.mekanismMagicPatternInputs().stream().allMatch(IInventorySlot::isEmpty),
                "An incomplete apparatus order changed the stock");
        helper.assertTrue(offerProcessingPattern(assembly, offered, product), "The exact locked apparatus order was rejected: " + fixed.id());
        assembly.insertResource(UniversalMagicResources.COMMON, declaration.magic(), false);
        untilOutput(helper, assembly, declaration.result().getCount());
        helper.assertTrue(ItemStack.matches(output(assembly).getStack(), declaration.result())
                        && assembly.mekanismMagicPatternInputs().stream().allMatch(IInventorySlot::isEmpty),
                "The fixed apparatus job did not settle its exact inputs and output");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void arsDynamicApparatusLocksAndKeepsTheActualReagentComponents(GameTestHelper helper) {
        var level = helper.getLevel();
        var id = ResourceLocation.parse("ars_nouveau:enchanters_sword");
        var catalog = UniversalRecipeCatalog.read(level);
        helper.assertTrue(catalog.stream().anyMatch(row -> row.id().equals(id) && row.dynamic() && UniversalRecipeCatalog.canLock(level, row)),
                "The native component-preserving apparatus entry cannot be locked");
        for (var view : ArsApparatusRecipeViews.recipes(level)) {
            if (!(view.recipe() instanceof EnchantmentRecipe || view.recipe() instanceof ArmorUpgradeRecipe)) continue;
            helper.assertTrue(catalog.stream().anyMatch(row -> row.id().equals(view.id()) && row.dynamic()),
                    "A native apparatus enchantment or armor tier is absent from the universal catalog: " + view.id());
        }

        var tile = place(helper, UniversalMachineProfile.ASSEMBLY);
        helper.assertTrue(tile.lockFromCatalog(id, UniversalProcessRecipe.DEFAULT_BRANCH), "Lock request was rejected");
        var view = ArsApparatusRecipeViews.recipes(level).stream().filter(row -> row.id().equals(id)).findFirst().orElseThrow();
        var sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.set(DataComponents.CUSTOM_NAME, Component.literal("Paid Ars blade"));
        sword.enchant(level.registryAccess().holderOrThrow(Enchantments.SHARPNESS), 3);
        var parts = new ArrayList<ItemStack>();
        parts.add(sword);
        ArsApparatusRecipeViews.pedestalIngredients(view.recipe()).forEach(part -> parts.add(part.getItems()[0].copyWithCount(1)));
        var expected = ArsApparatusRecipeViews.assembleExact(level, view.recipe(), parts).orElseThrow();
        var offered = parts.stream().map(UniversalPrototypeGameTests::aeStack).toList();
        var incorrect = expected.copy();
        incorrect.remove(DataComponents.CUSTOM_NAME);
        helper.assertTrue(!offerProcessingPattern(tile, offered, List.of(aeStack(incorrect)))
                        && tile.mekanismMagicPatternInputs().stream().allMatch(IInventorySlot::isEmpty),
                "An advertised output without the actual sword's components was admitted");
        helper.assertTrue(offerProcessingPattern(tile, offered, List.of(aeStack(expected))),
                "The exact component-preserving apparatus order was rejected");
        tile.insertResource(UniversalMagicResources.COMMON, 20_000, false);
        startPaidProcess(helper, tile, id);
        var registries = level.registryAccess();
        tile.loadWithComponents(tile.saveWithoutMetadata(registries), registries);
        untilOutput(helper, tile, 1);
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), expected)
                        && sword.get(DataComponents.CUSTOM_NAME).equals(output(tile).getStack().get(DataComponents.CUSTOM_NAME)),
                "The paid apparatus job lost the actual sword's components after reload");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void arsCatalystIdentifierIsProducedAndReusedUnderItsCatalogLock(GameTestHelper helper) {
        var level = helper.getLevel();
        var assembler = place(helper, UniversalMachineProfile.ASSEMBLY);
        var creation = UniversalRecipeCatalog.read(level).stream()
                .filter(row -> row.id().getPath().startsWith("catalyst_identifier/")).findFirst().orElseThrow();
        helper.assertTrue(assembler.lockFromCatalog(creation.id(), UniversalProcessRecipe.DEFAULT_BRANCH),
                "The catalyst identifier could not be locked for production");
        var offered = creation.slots().stream().map(role -> aeStack(role.variants().getFirst())).toList();
        helper.assertFalse(offerProcessingPattern(assembler, offered, List.of(aeStack(creation.output().copyWithCount(2)))),
                "The identifier order accepted an incorrect declared count");
        helper.assertTrue(offerProcessingPattern(assembler, offered, List.of(aeStack(creation.output()))),
                "AE did not admit the exact catalyst identifier");
        untilOutput(helper, assembler, 1);
        var identifier = output(assembler).getStack().copy();
        helper.assertTrue(ItemStack.matches(identifier, creation.output()), "The locked identifier produced the wrong binding");
        var use = ArsNouveauRecipeBridge.identifierImbuementJeiRecipes(level).stream()
                .filter(row -> ArsNouveauRecipeBridge.identifierMatchesRecipe(level, identifier,
                        ArsNouveauRecipeBridge.patternRecipe(row.identifier()))).findFirst().orElseThrow();
        var id = use.id().withPrefix("universal_retained_identifier/");
        var synthesis = place(helper, UniversalMachineProfile.ASSEMBLY);
        helper.assertTrue(synthesis.lockFromCatalog(id, UniversalProcessRecipe.DEFAULT_BRANCH), "Could not lock the reusable identifier recipe");
        input(synthesis, 8).setStack(identifier.copy());
        input(synthesis, 5).setStack(use.input().getItems()[0].copyWithCount(1));
        synthesis.insertResource(UniversalMagicResources.COMMON, use.sourceCost(), false);
        startPaidProcess(helper, synthesis, id);
        var medium = input(synthesis, UniversalMagicMachineBlockEntity.CONTEXT_SLOT);
        helper.assertTrue(input(synthesis, 8).isEmpty() && ItemStack.matches(medium.getStack(), identifier)
                        && medium.extractItem(1, mekanism.api.Action.SIMULATE, mekanism.api.AutomationType.MANUAL).isEmpty()
                        && medium.extractItem(1, mekanism.api.Action.SIMULATE, mekanism.api.AutomationType.EXTERNAL).isEmpty(),
                "The working catalyst identifier was not protected in the media slot");
        untilOutput(helper, synthesis, use.output().getCount());
        helper.assertTrue(ItemStack.matches(output(synthesis).getStack(), use.output())
                        && ItemStack.matches(medium.getStack(), identifier),
                "The identifier was spent or the wrong imbuement settled");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void arsPedestalMaterialsAreHeldByCountAndNotConsumed(GameTestHelper helper) {
        var level = helper.getLevel();
        var id = ResourceLocation.parse("ars_nouveau:imbuement_water_essence");
        var tile = place(helper, UniversalMachineProfile.ASSEMBLY);
        var row = UniversalRecipeCatalog.read(level).stream().filter(view -> view.id().equals(id)).findFirst().orElseThrow();
        helper.assertTrue(tile.lockFromCatalog(id, UniversalProcessRecipe.DEFAULT_BRANCH), "Could not lock the native pedestal path");
        var reagent = row.slots().getFirst().variants().getFirst();
        var offered = List.of(aeStack(reagent));
        var promised = List.of(aeStack(row.output()));
        helper.assertFalse(offerProcessingPattern(tile, offered, promised), "AE admitted imbuement without the native pedestals");
        for (var requirement : row.slots()) {
            if (requirement.role() == UniversalRecipeDisplay.Role.CONSUMED) continue;
            var stack = requirement.variants().getFirst();
            int slot = requirement.logicalIndex();
            var inventory = input(tile, slot);
            helper.assertTrue(inventory.insertItem(stack, mekanism.api.Action.EXECUTE, mekanism.api.AutomationType.EXTERNAL).isEmpty(),
                    "A valid pedestal or reagent was rejected at " + slot);
            if (stack.is(Items.KELP)) inventory.setStack(stack.copyWithCount(2));
        }
        helper.assertFalse(offerProcessingPattern(tile, offered, List.of(aeStack(row.output().copyWithCount(row.output().getCount() + 1)))),
                "AE imbuement accepted an incorrect result count");
        helper.assertTrue(offerProcessingPattern(tile, offered, promised), "AE rejected the installed native pedestals");
        tile.insertResource(UniversalMagicResources.COMMON, row.resourceCosts().get(UniversalMagicResources.SOURCE), false);
        startPaidProcess(helper, tile, id);
        var paid = savedPaidProcess(helper, tile);
        helper.assertTrue(paid.media().size() == 3 && paid.media().values().stream().allMatch(count -> count == 1),
                "The pedestal job did not reserve the actual three copies");
        for (var held : paid.media().keySet()) {
            var slot = input(tile, held);
            int free = slot.getStack().is(Items.KELP) ? 1 : 0;
            helper.assertTrue(slot.extractItem(64, mekanism.api.Action.SIMULATE, mekanism.api.AutomationType.MANUAL).getCount() == free
                            && slot.extractItem(64, mekanism.api.Action.SIMULATE, mekanism.api.AutomationType.EXTERNAL).getCount() <= free,
                    "The pedestal extraction guard did not distinguish held stock from excess");
        }
        untilOutput(helper, tile, row.output().getCount());
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), row.output()), "Wrong native water essence");
        for (var held : paid.media().keySet()) {
            helper.assertTrue(!input(tile, held).isEmpty() && tile.occupied(held) == 0, "A used pedestal was lost or stayed occupied");
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void arsSignedAeImbuementOnlyUsesAnInstalledPhysicalIdentifier(GameTestHelper helper) {
        var level = helper.getLevel();
        var nativeId = ResourceLocation.parse("ars_nouveau:imbuement_earth_essence");
        var nativeRecipe = ArsNouveauRecipeScanner.find(level.getRecipeManager(), nativeId);
        var id = ArsNouveauRecipeBridge.retainedImbuementId(nativeId);
        var tile = place(helper, UniversalMachineProfile.ASSEMBLY);
        helper.assertTrue(tile.lockFromCatalog(id, UniversalProcessRecipe.DEFAULT_BRANCH), "The retained recipe lock was missing");
        var physical = ArsNouveauRecipeBridge.createIdentifierForRecipe(level, nativeId);
        var signed = ArsNouveauRecipeBridge.createPatternIdentifierForRecipe(level, nativeId);
        var reagent = nativeRecipe.value().getInput().getItems()[0].copyWithCount(1);
        var result = nativeRecipe.value().getResultItem(level.registryAccess());
        var offered = List.of(aeStack(reagent), aeStack(signed));
        var outputs = List.of(aeStack(result));
        helper.assertTrue(!offerProcessingPattern(tile, offered, outputs)
                        && tile.mekanismMagicPatternInputs().stream().allMatch(IInventorySlot::isEmpty),
                "A signed virtual input granted an unpaid physical catalyst");
        var medium = input(tile, UniversalMediaRef.DEDICATED[0]);
        medium.setStack(signed.copy());
        helper.assertTrue(!offerProcessingPattern(tile, offered, outputs), "A pattern-only identifier counted as physical");
        medium.setStack(ArsNouveauRecipeBridge.createIdentifierForRecipe(level, ResourceLocation.parse("ars_nouveau:imbuement_air_essence")));
        helper.assertTrue(!offerProcessingPattern(tile, offered, outputs), "A different identifier admitted the earth recipe");
        medium.setStack(physical.copy());
        helper.assertTrue(offerProcessingPattern(tile, offered, outputs)
                        && tile.mekanismMagicPatternInputs().stream().mapToInt(IInventorySlot::getCount).sum() == 1,
                "The valid signed pattern failed to deliver exactly one clean reagent");
        tile.insertResource(UniversalMagicResources.COMMON, nativeRecipe.value().getSource(), false);
        startPaidProcess(helper, tile, id);
        helper.assertTrue(tile.occupied(UniversalMediaRef.DEDICATED[0]) == 1,
                "The signed order did not reserve the physical identifier");
        untilOutput(helper, tile, result.getCount());
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), result) && ItemStack.matches(medium.getStack(), physical),
                "The signed order lost its reusable actual identifier or product");
        helper.succeed();
    }

    private static appeng.api.stacks.GenericStack aeStack(ItemStack stack) {
        return new appeng.api.stacks.GenericStack(appeng.api.stacks.AEItemKey.of(stack), stack.getCount());
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 100)
    public static void factoryInstallerTargetsPreserveNamedMachineAndLaneStock(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        var machine = place(helper, false);
        machine.setCustomName(Component.literal("Tier test"));
        machine.getNativeEnergyContainer().setEnergy(18_000);
        machine.insertResource(UniversalMagicResources.COMMON, 4_700, false);
        machine.getLogicalSlot(0).setStack(new ItemStack(Items.AMETHYST_SHARD, 8));
        machine.getLogicalSlot(UniversalMagicMachineBlockEntity.CONTEXT_SLOT).setStack(new ItemStack(Items.WITHER_ROSE, 3));
        machine.getLogicalSlot(UniversalMagicMachineBlockEntity.RETURN_SLOT).setStack(new ItemStack(Items.BLACK_DYE, 4));
        var first = Attribute.get(machine.getBlockState(), AttributeUpgradeable.class)
                .upgradeResult(machine.getBlockState(), BaseTier.BASIC);
        helper.assertTrue(first != null, "The converter has no native Basic tier-installer target");
        var upgrade = machine.getUpgradeData(registries);
        helper.setBlock(POS, first);
        var factory = (UniversalFactoryBlockEntity) helper.getBlockEntity(POS);
        factory.parseUpgradeData(registries, upgrade);
        helper.assertTrue(factory.laneCount() == 3
                        && factory.getLaneInput(0, 0).getCount() == 8
                        && factory.getLaneInput(1, 0).isEmpty()
                        && factory.getLaneReturn(0).getCount() == 4
                        && factory.getLogicalSlot(UniversalMagicMachineBlockEntity.CONTEXT_SLOT).getCount() == 3
                        && factory.getResource(UniversalMagicResources.COMMON) == 4_700
                        && factory.getNativeEnergyContainer().getEnergy() == 18_000
                        && Component.literal("Tier test").equals(factory.getCustomName()),
                "A converter upgrade lost or duplicated lane inputs, return, name or shared resources");

        factory.getLaneInput(1, 0).setStack(new ItemStack(Items.LAPIS_LAZULI, 6));
        var next = Attribute.get(factory.getBlockState(), AttributeUpgradeable.class)
                .upgradeResult(factory.getBlockState(), BaseTier.ADVANCED);
        helper.assertTrue(next != null, "The Basic factory has no native Advanced tier-installer target");
        var secondUpgrade = factory.getUpgradeData(registries);
        helper.setBlock(POS, next);
        var advanced = (UniversalFactoryBlockEntity) helper.getBlockEntity(POS);
        advanced.parseUpgradeData(registries, secondUpgrade);
        helper.assertTrue(advanced.laneCount() == 5
                        && advanced.getLaneInput(0, 0).getCount() == 8
                        && advanced.getLaneInput(1, 0).getStack().is(Items.LAPIS_LAZULI)
                        && advanced.getLaneInput(1, 0).getCount() == 6
                        && advanced.getLaneInput(3, 0).isEmpty()
                        && advanced.getLaneReturn(0).getCount() == 4
                        && advanced.getResource(UniversalMagicResources.COMMON) == 4_700,
                "Factory tier upgrade moved work to the wrong lane or altered its shared resources");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 500)
    public static void basicFactoryPaysEachOfThreeNativeRecipesExactlyOnce(GameTestHelper helper) {
        var recipe = ArsNouveauRecipeScanner.find(helper.getLevel().getRecipeManager(), AMETHYST);
        helper.assertTrue(recipe != null && recipe.value().getSource() > 0, "Missing stock Ars imbuement");
        int fee = recipe.value().getSource();
        helper.setBlock(POS, UniversalFactoryRegistries.basicBlock(UniversalMachineProfile.CONVERSION).get());
        var factory = (UniversalFactoryBlockEntity) helper.getBlockEntity(POS);
        helper.assertTrue(factory.lockFromCatalog(AMETHYST, UniversalProcessRecipe.DEFAULT_BRANCH), "Could not select the intended Ars recipe");
        factory.getNativeEnergyContainer().setEnergy(factory.getNativeEnergyContainer().getMaxEnergy());
        factory.insertResource(UniversalMagicResources.COMMON, 3 * fee, false);
        feedThroughSide(helper, factory, new ItemStack(Items.AMETHYST_SHARD, 3));
        helper.succeedWhen(() -> {
            helper.assertTrue(factory.sharedInputs().stream().allMatch(IInventorySlot::isEmpty)
                    && factory.sharedOutputs().stream().mapToInt(IInventorySlot::getCount).sum() == 3,
                    "Three paid lanes did not use the single pool");
            helper.assertTrue(factory.getResource(UniversalMagicResources.COMMON) == 0, "Parallel operation did not pay three native fees");
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void resourceMachineExchangesASinglePointInBothDirections(GameTestHelper helper) {
        helper.setBlock(POS, UniversalProductionRegistries.RESOURCE_BLOCK.get());
        var tile = (UniversalMagicResourceBlockEntity) helper.getBlockEntity(POS);
        var source = UniversalMagicResources.SOURCE;
        var magic = UniversalMagicResources.COMMON;
        tile.getNativeEnergyContainer().setEnergy(tile.getNativeEnergyContainer().getMaxEnergy());

        helper.assertTrue(tile.isProductionEnabled() && tile.getSelectedProduction().exchange() == null,
                "A new resource machine did not default to producing Common Magic");
        selectExchange(helper, tile, source, magic);
        helper.assertTrue(tile.isProductionEnabled(), "Selecting an exchange must start it");
        tile.handleProductionButton(UniversalMagicResourceBlockEntity.PRODUCTION_TOGGLE_BUTTON);
        helper.assertTrue(tile.insertResource(source, 1, false) == 0, "A paused exchange accepted an input");
        tile.handleProductionButton(UniversalMagicResourceBlockEntity.PRODUCTION_TOGGLE_BUTTON);
        helper.assertTrue(tile.insertResource(source, 1, false) == 1, "Active Source input was unavailable");
        for (int tick = 0; tick < 40 && tile.getResource(magic) == 0; tick++) tile.onUpdateServer();
        helper.assertTrue(tile.getResource(magic) == 1 && tile.getResource(source) == 0,
                "A partial Source exchange lost or duplicated a point");

        selectExchange(helper, tile, magic, source);
        helper.assertTrue(tile.isProductionEnabled(), "Changing direction must resume the selected exchange");
        for (int tick = 0; tick < 40 && tile.getResource(source) == 0; tick++) tile.onUpdateServer();
        helper.assertTrue(tile.getResource(source) == 1 && tile.getResource(magic) == 0,
                "Reversing a partial exchange lost or duplicated a point");
        helper.succeed();
    }

    private static void selectExchange(GameTestHelper helper, UniversalMagicResourceBlockEntity tile,
                                       ResourceLocation input, ResourceLocation output) {
        for (int i = 0; i < tile.getProductionModeCount(); i++) {
            var recipe = tile.getSelectedProduction().exchange();
            if (recipe != null && recipe.input().equals(input) && recipe.output().equals(output)) return;
            tile.handleProductionButton(UniversalMagicResourceBlockEntity.PRODUCTION_NEXT_BUTTON);
        }
        helper.fail("Missing resource exchange " + input + " -> " + output);
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void resourceMachineSettlesRemainingRoomAndRestoresRoute(GameTestHelper helper) {
        helper.setBlock(POS, UniversalProductionRegistries.RESOURCE_BLOCK.get());
        var tile = (UniversalMagicResourceBlockEntity) helper.getBlockEntity(POS);
        var common = UniversalMagicResources.COMMON;
        int capacity = tile.getResourceCapacity(common);
        var initial = tile.saveWithoutMetadata(helper.getLevel().registryAccess());
        var bank = new net.minecraft.nbt.CompoundTag();
        bank.putInt(common.toString(), capacity - 3);
        initial.put("universal_magic_bank", bank);
        tile.loadWithComponents(initial, helper.getLevel().registryAccess());
        tile.getNativeEnergyContainer().setEnergy(tile.getNativeEnergyContainer().getMaxEnergy());
        for (int i = 0; i < 3 && tile.getResource(common) < capacity; i++) tile.onUpdateServer();
        helper.assertTrue(tile.getResource(common) == capacity, "The last three points of storage should still be usable");
        selectExchange(helper, tile, common, UniversalMagicResources.SOURCE);
        tile.handleProductionButton(UniversalMagicResourceBlockEntity.PRODUCTION_TOGGLE_BUTTON);
        var saved = tile.saveWithoutMetadata(helper.getLevel().registryAccess());
        tile.loadWithComponents(saved, helper.getLevel().registryAccess());
        helper.assertTrue(!tile.isProductionEnabled() && tile.getSelectedProduction().output().equals(UniversalMagicResources.SOURCE),
                "The exchange or paused state changed when reloading");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void workstationPaysCommonMagicAndDoesNotSpendBlockedInputs(GameTestHelper helper) {
        var nativeRecipe = ArsNouveauRecipeScanner.find(helper.getLevel().getRecipeManager(), AMETHYST);
        helper.assertTrue(nativeRecipe != null && nativeRecipe.value().getPedestalItems().isEmpty(), "Missing native catalyst-free Ars recipe");
        int sourceCost = nativeRecipe.value().getSource();
        ItemStack expected = nativeRecipe.value().getResultItem(helper.getLevel().registryAccess()).copy();
        var tile = place(helper, false);
        helper.assertTrue(tile.lockFromCatalog(AMETHYST, UniversalProcessRecipe.DEFAULT_BRANCH), "Could not select the intended Ars recipe");
        input(tile, 0).setStack(new ItemStack(Items.AMETHYST_SHARD, 2));

        helper.assertTrue(tile.insertResource(UniversalMagicResources.SOURCE, sourceCost, false) == 0,
                "A processing machine accepted a native Source refill");
        tile.refundExtractedResource(UniversalMagicResources.SOURCE, sourceCost);
        helper.assertTrue(tile.extractResource(UniversalMagicResources.SOURCE, sourceCost, true) == sourceCost,
                "An earlier Source balance was not available for recovery");
        long fullEnergy = tile.getNativeEnergyContainer().getEnergy();
        tick(tile, 15);
        helper.assertTrue(input(tile, 0).getCount() == 2 && output(tile).isEmpty() && tile.getProgress() == 0
                        && tile.getNativeEnergyContainer().getEnergy() == fullEnergy,
                "An empty Common Magic buffer consumed input, FE or advanced processing");
        tile.insertResource(UniversalMagicResources.COMMON, sourceCost, false);
        tile.getNativeEnergyContainer().setEnergy(0);
        tick(tile, 15);
        helper.assertTrue(input(tile, 0).getCount() == 2 && output(tile).isEmpty() && tile.getResource(UniversalMagicResources.COMMON) == sourceCost
                        && tile.getProgress() == 0,
                "Missing FE bypassed a paid native recipe");
        fillEnergy(tile);
        output(tile).setStack(new ItemStack(Items.COBBLESTONE, 64));
        long blockedEnergy = tile.getNativeEnergyContainer().getEnergy();
        tick(tile, 15);
        helper.assertTrue(input(tile, 0).getCount() == 2 && output(tile).getStack().is(Items.COBBLESTONE)
                        && tile.getResource(UniversalMagicResources.COMMON) == sourceCost && tile.getNativeEnergyContainer().getEnergy() == blockedEnergy,
                "A blocked result slot consumed paid resources");
        output(tile).setEmpty();
        untilOutput(helper, tile, expected.getCount());
        helper.assertTrue(ItemStack.matches(expected, output(tile).getStack()) && input(tile, 0).getCount() == 1
                        && tile.getResource(UniversalMagicResources.COMMON) == 0,
                "The workstation changed native output or failed to pay exactly one Common Magic cost derived from the native Source cost");
        helper.assertTrue(tile.getResource(UniversalMagicResources.SOURCE) == sourceCost,
                "Processing spent a retained native balance instead of Common Magic");
        tick(tile, 20);
        helper.assertTrue(input(tile, 0).getCount() == 1 && output(tile).getCount() == expected.getCount(),
                "The following unpaid operation reused the previous Common Magic payment");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void matrixEightPaidOperationsProduceTwoWhitelistedExtraMaterials(GameTestHelper helper) {
        var tile = place(helper, true);
        var frame = buildFrame(helper, tile);
        try {
            int sourceCost = ArsNouveauRecipeScanner.find(helper.getLevel().getRecipeManager(), AMETHYST).value().getSource();
            input(tile, 0).setStack(new ItemStack(Items.AMETHYST_SHARD, 8));
            tile.insertResource(UniversalMagicResources.COMMON, 8 * sourceCost, false);
            untilOutput(helper, tile, 10);
            helper.assertTrue(tile.isStructureFormed() && tile.getSpeedMultiplier() == 4
                            && input(tile, 0).isEmpty() && tile.getResource(UniversalMagicResources.COMMON) == 0
                            && output(tile).getStack().is(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("ars_nouveau", "source_gem"))),
                    "Matrix batch failed to conserve all eight native input/Source payments or applied the wrong material bonus");
        } finally { clearFrame(helper, frame); }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void brokenMatrixCannotCommitAndRepairResumesRealWork(GameTestHelper helper) {
        var tile = place(helper, true);
        var frame = buildFrame(helper, tile);
        try {
            int sourceCost = ArsNouveauRecipeScanner.find(helper.getLevel().getRecipeManager(), AMETHYST).value().getSource();
            input(tile, 0).setStack(new ItemStack(Items.AMETHYST_SHARD, 8));
            tile.insertResource(UniversalMagicResources.COMMON, 8 * sourceCost, false);
            for (int count = 0; count < 40 && tile.getProgress() == 0; count++) tick(tile, 1);
            helper.assertTrue(tile.getProgress() > 0 && output(tile).isEmpty(), "The intact frame never started actual processing");
            BlockPos core = tile.getBlockPos().relative(tile.getDirection().getOpposite(), 4);
            helper.getLevel().setBlock(core, Blocks.AIR.defaultBlockState(), 3);
            tick(tile, 250);
            helper.assertTrue(!tile.isStructureFormed() && output(tile).isEmpty()
                            && input(tile, 0).getCount() == 8 && tile.getResource(UniversalMagicResources.COMMON) == 8 * sourceCost,
                    "Breaking the core allowed an unfinished batch to consume material/Source or commit results");
            helper.getLevel().setBlock(core, casing().defaultBlockState(), 3);
            untilOutput(helper, tile, 10);
            helper.assertTrue(input(tile, 0).isEmpty() && tile.getResource(UniversalMagicResources.COMMON) == 0,
                    "Repairing the structure lost the pending operation or charged it twice");
        } finally { clearFrame(helper, frame); }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void retiredMatrixResumesAnInFlightBatchFromSave(GameTestHelper helper) {
        var tile = place(helper, true);
        var frame = buildFrame(helper, tile);
        try {
            var level = helper.getLevel();
            var id = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, "universal_magic_matrix");
            helper.assertTrue(level.getRecipeManager().byKey(id).isEmpty() && BuiltInRegistries.ITEM.containsKey(id),
                    "Retired matrix must still load from saves without a crafting recipe");
            int cost = 8 * ArsNouveauRecipeScanner.find(level.getRecipeManager(), AMETHYST).value().getSource();
            input(tile, 0).setStack(new ItemStack(Items.AMETHYST_SHARD, 8));
            tile.insertResource(UniversalMagicResources.COMMON, cost, false);
            for (int i = 0; i < 40 && tile.getProgress() == 0; i++) tick(tile, 1);
            int progress = tile.getProgress();
            helper.assertTrue(progress > 0 && output(tile).isEmpty(), "Fixture never started a legacy batch");
            var saved = tile.saveWithoutMetadata(level.registryAccess());
            var restored = place(helper, true);
            restored.loadAdditional(saved, level.registryAccess());
            helper.assertTrue(restored.getProgress() == progress && input(restored, 0).getCount() == 8
                            && restored.getResource(UniversalMagicResources.COMMON) == cost,
                    "Restoration lost legacy progress, inventory or stored magic");
            fillEnergy(restored);
            untilOutput(helper, restored, 10);
            tick(restored, 40);
            helper.assertTrue(output(restored).getCount() == 10 && input(restored, 0).isEmpty()
                            && restored.getResource(UniversalMagicResources.COMMON) == 0,
                    "Restored legacy batch was paid or delivered more than once");
        } finally { clearFrame(helper, frame); }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void savedMatrixRetainsFractionalMaterialYieldWithoutRoundingEveryBatch(GameTestHelper helper) {
        var tile = place(helper, true);
        var frame = buildFrame(helper, tile);
        try {
            int sourceCost = ArsNouveauRecipeScanner.find(helper.getLevel().getRecipeManager(), AMETHYST).value().getSource();
            input(tile, 0).setStack(new ItemStack(Items.AMETHYST_SHARD, 3));
            tile.insertResource(UniversalMagicResources.COMMON, 3 * sourceCost, false);
            untilOutput(helper, tile, 3);
            output(tile).setEmpty();
            var saved = tile.saveWithoutMetadata(helper.getLevel().registryAccess());
            helper.getLevel().setBlock(tile.getBlockPos(), Blocks.AIR.defaultBlockState(), 3);
            var restored = place(helper, true);
            restored.loadAdditional(saved, helper.getLevel().registryAccess());
            fillEnergy(restored);
            input(restored, 0).setStack(new ItemStack(Items.AMETHYST_SHARD));
            restored.insertResource(UniversalMagicResources.COMMON, sourceCost, false);
            untilOutput(helper, restored, 2);
            helper.assertTrue(input(restored, 0).isEmpty() && restored.getResource(UniversalMagicResources.COMMON) == 0,
                    "The fourth paid operation after save/reload did not preserve the accumulated one-quarter yield credit");
        } finally { clearFrame(helper, frame); }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void magicAssemblerConsumesNativeAlloyInputsAndRetainsArtisanRelic(GameTestHelper helper) {
        var level = helper.getLevel();
        var recipeId = ResourceLocation.parse("forbidden_arcanus:clibano_combustion/obsidiansteel_ingot_from_clibano_combustion");
        var display = ForbiddenRecipeDisplayCatalog.read(level.getRecipeManager(), level.registryAccess())
                .clibano().stream().filter(entry -> entry.recipe().id().equals(recipeId)).findFirst().orElseThrow();
        var recipe = display.recipe();
        ItemStack enhancer = display.enhancerExamples().getFirst().copyWithCount(1);
        ItemStack first = recipe.ingredients().getFirst().examples().getFirst().copyWithCount(1);
        ItemStack second = recipe.ingredients().get(1).examples().getFirst().copyWithCount(1);
        ItemStack expected = ForbiddenArcanusRecipeCatalog.assembleClibano(level, recipe.id(),
                first, second, FireType.FIRE, enhancer).orElseThrow();
        for (boolean reverse : new boolean[]{false, true}) {
            var tile = place(helper, UniversalMachineProfile.ASSEMBLY);
            input(tile, 0).setStack((reverse ? second : first).copy());
            input(tile, 1).setStack((reverse ? first : second).copy());
            var context = tile.getLogicalSlot(UniversalMagicMachineBlockEntity.CONTEXT_SLOT);
            context.setStack(enhancer.copy());
            untilOutput(helper, tile, expected.getCount());
            helper.assertTrue(ItemStack.matches(expected, output(tile).getStack()) && input(tile, 0).isEmpty()
                            && input(tile, 1).isEmpty() && tile.getResource(UniversalMagicResources.COMMON) == 0
                            && ItemStack.matches(enhancer, context.getStack()),
                    "Native alloy inputs were not consumed exactly or the Artisan Relic was changed");
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void magicRitualPaysActivationAndIngredientsAndKeepsTheSelector(GameTestHelper helper) {
        var tile = place(helper, UniversalMachineProfile.RITUAL);
        var selector = new ItemStack(occultismItem("ritual_dummy/craft_fragile_soul_gem"));
        var selectorSlot = tile.getLogicalSlot(NativeMagicMachineBlockEntity.RITUAL_SLOT);
        var activationSlot = tile.getLogicalSlot(NativeMagicMachineBlockEntity.ACTIVATION_SLOT);
        input(tile, 3).setStack(selector.copy());
        input(tile, 4).setStack(new ItemStack(occultismItem("book_of_binding_bound_foliot")));
        input(tile, 0).setStack(new ItemStack(Items.IRON_INGOT, 2));
        input(tile, 1).setStack(new ItemStack(Items.EGG, 2));
        input(tile, 2).setStack(new ItemStack(Items.GLASS, 2));
        untilOutput(helper, tile, 1);
        tick(tile, 40);
        helper.assertTrue(output(tile).getStack().is(occultismItem("fragile_soul_gem"))
                        && output(tile).getCount() == 1 && ItemStack.matches(selector, selectorSlot.getStack())
                        && activationSlot.isEmpty() && input(tile, 3).isEmpty() && input(tile, 4).isEmpty()
                        && input(tile, 0).getCount() == 1
                        && input(tile, 1).getCount() == 1 && input(tile, 2).getCount() == 1,
                "Native item ritual did not retain its selector and pay exactly one activation and ingredient set");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void nonWhitelistedClibanoOutputNeverReceivesMaterialMultiplier(GameTestHelper helper) {
        var tile = place(helper, true);
        var frame = buildFrame(helper, tile);
        try {
            input(tile, 0).setStack(new ItemStack(Items.RAW_IRON, 8));
            untilOutput(helper, tile, 8);
            helper.assertTrue(input(tile, 0).isEmpty() && output(tile).getStack().is(Items.IRON_INGOT),
                    "A recipe outside the explicit safe bonus whitelist received extra output");
        } finally { clearFrame(helper, frame); }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void matrixFeedsFourStationsFromOneStack(GameTestHelper helper) {
        var tile = (UniversalMagicMatrixBlockEntity) place(helper, true);
        var frame = buildFrame(helper, tile);
        try {
            int fee = ArsNouveauRecipeScanner.find(helper.getLevel().getRecipeManager(), AMETHYST).value().getSource();
            input(tile, 12).setStack(new ItemStack(Items.AMETHYST_SHARD, 32));
            tile.insertResource(UniversalMagicResources.COMMON, 32 * fee, false);
            untilOutput(helper, tile, 10);
            for (int lane = 0; lane < UniversalMagicMatrixBlockEntity.WORKSTATIONS; lane++) {
                ItemStack result = tile.getLogicalSlot(UniversalMagicMatrixBlockEntity.outputIndex(lane)).getStack();
                helper.assertTrue(ItemStack.matches(result, output(tile).getStack()), "Unequal matrix settlement on lane " + lane);
            }
            helper.assertTrue(input(tile, 12).isEmpty() && tile.getResource(UniversalMagicResources.COMMON) == 0,
                    "The four stations did not settle exactly 32 input and resource payments");
        } finally { clearFrame(helper, frame); }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void occultismFixedAeOrderRequiresTheActualSelectorAndRoutesActivation(GameTestHelper helper) {
        var id = ResourceLocation.parse("occultism:ritual/craft_fragile_soul_gem");
        var tile = place(helper, UniversalMachineProfile.RITUAL);
        var selector = new ItemStack(occultismItem("ritual_dummy/craft_fragile_soul_gem"));
        var activation = new ItemStack(occultismItem("book_of_binding_bound_foliot"));
        var result = new ItemStack(occultismItem("fragile_soul_gem"));
        var offered = List.of(aeStack(activation), aeStack(new ItemStack(Items.EGG)),
                aeStack(new ItemStack(Items.GLASS)), aeStack(new ItemStack(Items.IRON_INGOT)));
        var outputs = List.of(aeStack(result));
        helper.assertTrue(tile.lockFromCatalog(id, UniversalProcessRecipe.DEFAULT_BRANCH), "The fixed ritual could not be locked");
        helper.assertTrue(!offerProcessingPattern(tile, offered, outputs), "An AE order bypassed its uninstalled ritual conditions");
        var fitted = input(tile, NativeMagicMachineBlockEntity.RITUAL_SLOT);
        fitted.setStack(new ItemStack(occultismItem("ritual_dummy/craft_soul_gem")));
        helper.assertTrue(!offerProcessingPattern(tile, offered, outputs), "A different physical selector admitted this order");
        fitted.setStack(selector.copy());
        helper.assertTrue(!offerProcessingPattern(tile, offered, List.of(aeStack(result.copyWithCount(2))))
                        && tile.mekanismMagicPatternInputs().stream().allMatch(IInventorySlot::isEmpty),
                "The wrong declared output entered inventory");
        helper.assertTrue(offerProcessingPattern(tile, offered, outputs)
                        && ItemStack.matches(input(tile, NativeMagicMachineBlockEntity.ACTIVATION_SLOT).getStack(), activation)
                        && tile.mekanismMagicPatternInputs().stream().mapToInt(IInventorySlot::getCount).sum() == 3,
                "The exact order did not route three physical materials and the original bound book");
        helper.assertFalse(offerProcessingPattern(tile, offered, outputs), "A second order joined the first payment");
        startPaidProcess(helper, tile, id);
        var registries = helper.getLevel().registryAccess();
        tile.loadWithComponents(tile.saveWithoutMetadata(registries), registries);
        untilOutput(helper, tile, 1);
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), result)
                        && ItemStack.matches(fitted.getStack(), selector)
                        && input(tile, NativeMagicMachineBlockEntity.ACTIVATION_SLOT).isEmpty(),
                "Ritual reload lost the fixed product, retained selector or activation debit");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void occultismEnvironmentAndPhysicalDictionaryAllowTheExactUnboundBook(GameTestHelper helper) {
        var id = ResourceLocation.parse("occultism:ritual/craft_fragile_soul_gem");
        var tile = place(helper, UniversalMachineProfile.RITUAL);
        var result = new ItemStack(occultismItem("fragile_soul_gem"));
        var unbound = new ItemStack(occultismItem("book_of_binding_foliot"));
        var dictionary = new ItemStack(occultismItem("dictionary_of_spirits"));
        var offered = List.of(aeStack(unbound), aeStack(new ItemStack(Items.EGG)),
                aeStack(new ItemStack(Items.GLASS)), aeStack(new ItemStack(Items.IRON_INGOT)));
        var outputs = List.of(aeStack(result));
        helper.assertTrue(tile.lockFromCatalog(id, UniversalProcessRecipe.DEFAULT_BRANCH), "Could not lock the selected native ritual");
        tile.getComponent().addUpgrades(com.example.mekanismmagic.upgrade.MagicUpgrades.environment(), 1);
        var medium = input(tile, UniversalMediaRef.DEDICATED[0]);
        helper.assertTrue(!offerProcessingPattern(tile, offered, outputs), "An unbound book bypassed its dictionary");
        helper.assertTrue(medium.insertItem(dictionary.copy(), mekanism.api.Action.EXECUTE, mekanism.api.AutomationType.MANUAL).isEmpty(),
                "A production lock rejected the physical dictionary");
        helper.assertTrue(offerProcessingPattern(tile, offered, outputs), "AE rejected the valid environment and dictionary combination");
        startPaidProcess(helper, tile, id);
        helper.assertTrue(tile.occupied(UniversalMediaRef.DEDICATED[0]) == 1
                        && savedPaidProcess(helper, tile).paidItems().stream().anyMatch(stack -> ItemStack.matches(stack, unbound)),
                "The task missed the book debit or dictionary reservation");
        untilOutput(helper, tile, 1);
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), result) && ItemStack.matches(medium.getStack(), dictionary),
                "The environment-based order changed the dictionary or the product");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void occultismFixedSacrificeRitualPaysTheExactEggRoleThroughAe(GameTestHelper helper) {
        var tile = place(helper, UniversalMachineProfile.RITUAL);
        var id = ResourceLocation.parse("occultism:ritual/misc_bell");
        var result = new ItemStack(Items.BELL);
        helper.assertTrue(tile.lockFromCatalog(id, UniversalProcessRecipe.DEFAULT_BRANCH), "The native bell ritual was not lockable");
        input(tile, NativeMagicMachineBlockEntity.RITUAL_SLOT).setStack(new ItemStack(occultismItem("ritual_dummy/misc_bell")));
        var materials = List.of(aeStack(new ItemStack(Items.GOLD_BLOCK)), aeStack(new ItemStack(Items.GOLD_NUGGET)),
                aeStack(new ItemStack(Items.CHAIN)), aeStack(new ItemStack(Items.STONE, 2)), aeStack(new ItemStack(Items.OAK_LOG)));
        var incorrect = new ArrayList<>(materials);
        incorrect.add(aeStack(new ItemStack(Items.CHICKEN_SPAWN_EGG)));
        helper.assertTrue(!offerProcessingPattern(tile, incorrect, List.of(aeStack(result)))
                        && tile.mekanismMagicPatternInputs().stream().allMatch(IInventorySlot::isEmpty),
                "A wrong native entity tag touched the inventory");
        var offered = new ArrayList<>(materials);
        var egg = new ItemStack(Items.GOAT_SPAWN_EGG);
        offered.add(aeStack(egg));
        helper.assertTrue(offerProcessingPattern(tile, offered, List.of(aeStack(result)))
                        && ItemStack.matches(input(tile, NativeMagicMachineBlockEntity.SACRIFICE_SLOT).getStack(), egg),
                "The complete bell order failed to route the real goat egg");
        startPaidProcess(helper, tile, id);
        helper.assertTrue(input(tile, NativeMagicMachineBlockEntity.SACRIFICE_SLOT).isEmpty()
                        && savedPaidProcess(helper, tile).paidItems().stream().anyMatch(stack -> ItemStack.matches(stack, egg)),
                "The native ritual did not debit one typed sacrifice");
        untilOutput(helper, tile, 1);
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), result), "The fixed sacrifice order changed its native result");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void occultismAeRepairKeepsComponentsFromTheOfferedTool(GameTestHelper helper) {
        var id = ResourceLocation.parse("occultism:ritual/repair_tools");
        var tile = place(helper, UniversalMachineProfile.RITUAL);
        var tool = new ItemStack(Items.DIAMOND_PICKAXE);
        tool.setDamageValue(42);
        tool.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal("Tool from the AE network"));
        var desired = tool.copy();
        desired.setDamageValue(0);
        var offered = List.of(aeStack(tool), aeStack(new ItemStack(occultismItem("otherworld_essence"), 3)),
                aeStack(new ItemStack(occultismItem("spirit_attuned_gem"))));
        tile.getComponent().addUpgrades(com.example.mekanismmagic.upgrade.MagicUpgrades.environment(), 1);
        helper.assertTrue(!offerProcessingPattern(tile, offered, List.of(aeStack(new ItemStack(Items.DIAMOND_PICKAXE))))
                        && !tile.hasAnyRecipeInput(),
                "A plain pickaxe pattern admitted a named repair result");
        helper.assertTrue(tile.lockFromCatalog(id, UniversalProcessRecipe.DEFAULT_BRANCH)
                        && offerProcessingPattern(tile, offered, List.of(aeStack(desired))),
                "The exact named repair order was rejected");
        startPaidProcess(helper, tile, id);
        helper.assertTrue(savedPaidProcess(helper, tile).paidItems().stream().anyMatch(stack -> ItemStack.matches(stack, tool)),
                "The original damaged tool was not paid");
        untilOutput(helper, tile, 1);
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), desired), "AE repair changed the tool identity");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void occultismAeSummonProducesTheExactWorkerCredential(GameTestHelper helper) {
        var tile = place(helper, UniversalMachineProfile.RITUAL);
        var id = ResourceLocation.parse("occultism:ritual/summon_foliot_farmer");
        var selector = new ItemStack(occultismItem("ritual_dummy/summon_foliot_farmer"));
        var parts = List.of(new ItemStack(occultismItem("book_of_binding_bound_foliot")), new ItemStack(occultismItem("datura")),
                new ItemStack(Items.WHEAT), new ItemStack(Items.CARROT), new ItemStack(Items.POTATO), new ItemStack(Items.STONE_HOE));
        var supplied = parts.stream().map(stack -> new com.example.mekanismmagic.integration.occultism.OccultismRecipeBridge
                .RitualAutomationInput(stack, stack.getCount())).toList();
        var plan = com.example.mekanismmagic.integration.occultism.OccultismRecipeBridge
                .planRitualAutomation(helper.getLevel(), selector, supplied, false).orElseThrow();
        var result = plan.output();
        var credential = result.get(net.minecraft.core.component.DataComponents.ENTITY_DATA);
        helper.assertTrue(plan.recipeId().equals(id) && credential != null && "occultism:farmer".equals(
                credential.copyTag().getCompound("spiritJob").getString("factoryId")),
                "The promised output did not describe the actual farmer");
        helper.assertTrue(tile.lockFromCatalog(id, UniversalProcessRecipe.DEFAULT_BRANCH), "The worker ritual is not lockable");
        input(tile, NativeMagicMachineBlockEntity.RITUAL_SLOT).setStack(selector);
        var offered = parts.stream().map(UniversalPrototypeGameTests::aeStack).toList();
        helper.assertTrue(!offerProcessingPattern(tile, offered, List.of(aeStack(new ItemStack(occultismItem("book_of_calling_foliot_farmer")))))
                        && offerProcessingPattern(tile, offered, List.of(aeStack(result))),
                "The ritual failed to distinguish the exact worker credential from a plain calling book");
        startPaidProcess(helper, tile, id);
        untilOutput(helper, tile, 1);
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), result), "The worker credential components changed after admission");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 200)
    public static void collectorRecognizesPipedSamples(GameTestHelper helper) {
        helper.setBlock(POS, UniversalProductionRegistries.COLLECTOR_BLOCK.get());
        var tile = (UniversalMagicCollectorBlockEntity) helper.getBlockEntity(POS);
        ItemStack miner = BuiltInRegistries.ITEM.stream().filter(item -> item != Items.AIR)
                .map(ItemStack::new)
                .filter(com.example.mekanismmagic.integration.occultism.OccultismRecipeBridge::isMinerItem)
                .findFirst().orElseThrow();
        for (ItemStack sample : List.of(miner, new ItemStack(Items.COW_SPAWN_EGG), new ItemStack(Items.OAK_SAPLING))) {
            if (sample.is(Items.OAK_SAPLING) && !UniversalMagicCollectorBlockEntity.available(UniversalMagicCollectorBlockEntity.Mode.TREE)) {
                helper.assertTrue(ItemStack.matches(tile.getLogicalSlot(0).insertItem(sample, mekanism.api.Action.SIMULATE,
                                mekanism.api.AutomationType.EXTERNAL), sample),
                        "A lone sapling was accepted without Astral Sorcery or an Occultism lumberjack");
                continue;
            }
            feedThroughSide(helper, tile, sample);
            tile.onUpdateServer();
            var expected = sample.is(Items.OAK_SAPLING) ? UniversalMagicCollectorBlockEntity.Mode.TREE
                    : sample.is(Items.COW_SPAWN_EGG) ? UniversalMagicCollectorBlockEntity.Mode.DRYGMY
                    : UniversalMagicCollectorBlockEntity.Mode.MINING;
            helper.assertTrue(tile.getMode() == expected, "Piped sample failed to select " + expected);
            for (int slot = 0; slot < 9; slot++) tile.getLogicalSlot(slot).setEmpty();
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void collectorResumesAJobWithUnrelatedSamplesPresent(GameTestHelper helper) {
        helper.setBlock(POS, UniversalProductionRegistries.COLLECTOR_BLOCK.get());
        var tile = (UniversalMagicCollectorBlockEntity) helper.getBlockEntity(POS);
        var level = helper.getLevel();
        ItemStack miner = BuiltInRegistries.ITEM.stream().map(ItemStack::new)
                .filter(com.example.mekanismmagic.integration.occultism.OccultismRecipeBridge::isMinerItem)
                .filter(sample -> !com.example.mekanismmagic.integration.occultism.OccultismRecipeBridge.rollMinerOutputs(level, sample, 1).isEmpty())
                .findFirst().orElseThrow();
        tile.getNativeEnergyContainer().setEnergy(tile.getNativeEnergyContainer().getMaxEnergy());
        tile.getLogicalSlot(2).setStack(new ItemStack(Items.COW_SPAWN_EGG));
        helper.assertTrue(tile.getLogicalSlot(7).isItemValid(miner), "Miner requires the old fixed slot");
        tile.getLogicalSlot(7).setStack(miner.copy());
        tile.onUpdateServer();
        helper.assertTrue(tile.getMode() == CollectorProgram.MINING && tile.getProgress() > 0, "Mining should run while another sample is waiting for magic");
        int progress = tile.getProgress();
        var saved = tile.saveWithoutMetadata(level.registryAccess());
        tile.loadWithComponents(saved, level.registryAccess());
        tile.onUpdateServer();
        helper.assertTrue(tile.getMode() == CollectorProgram.MINING && tile.getProgress() > progress
                        && ItemStack.matches(tile.getLogicalSlot(7).getStack(), miner) && tile.getLogicalSlot(4).getStack().is(Items.COW_SPAWN_EGG),
                "Reload reset the job or consumed a reusable sample");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 500)
    public static void factoryLockFiltersTheWholeIntakeAfterReload(GameTestHelper helper) {
        helper.setBlock(POS, UniversalFactoryRegistries.basicBlock(UniversalMachineProfile.CONVERSION).get());
        var tile = (UniversalFactoryBlockEntity) helper.getBlockEntity(POS);
        tile.getNativeEnergyContainer().setEnergy(tile.getNativeEnergyContainer().getMaxEnergy());
        feedThroughSide(helper, tile, new ItemStack(Items.DEBUG_STICK));
        tile.onUpdateServer();
        var choice = tile.factorySelection().options().stream().filter(o -> o.output().is(Items.DIAMOND)).findFirst().orElseThrow();
        helper.assertTrue(tile.handleRecipeButton(UniversalRecipeSelection.button(0, choice.token(), true)), "Could not lock factory");
        var saved = tile.saveWithoutMetadata(helper.getLevel().registryAccess());
        tile.loadWithComponents(saved, helper.getLevel().registryAccess());
        helper.assertTrue(tile.factorySelection().locked(), "Whole-factory lock was not restored");
        helper.assertTrue(!canPipeInsert(helper, tile, new ItemStack(Items.AMETHYST_SHARD)),
                "An unlocked lane bypassed the factory input filter");
        helper.succeedWhen(() -> {
            helper.assertTrue(tile.sharedOutputs().stream().anyMatch(slot -> slot.getStack().is(Items.DIAMOND)),
                    "The persisted recipe did not run");
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void matrixRejectsStalePatternWithoutFallback(GameTestHelper helper) {
        var tile = place(helper, true);
        var frame = buildFrame(helper, tile);
        try {
            ItemStack marked = com.example.mekanismmagic.integration.arsnouveau.ArsNouveauRecipeBridge.markPatternInput(
                    new ItemStack(Items.AMETHYST_SHARD), AMETHYST, "obsolete");
            input(tile, 0).setStack(marked.copy());
            input(tile, 8).setStack(new ItemStack(Items.RAW_IRON));
            tile.insertResource(UniversalMagicResources.COMMON, 4000, false);
            tick(tile, 100);
            helper.assertTrue(ItemStack.matches(marked, input(tile, 0).getStack()) && !input(tile, 8).isEmpty()
                    && output(tile).isEmpty() && tile.getResource(UniversalMagicResources.COMMON) == 4000,
                    "Matrix split a signed request and fell back to independent unmarked inputs");
        } finally { clearFrame(helper, frame); }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 500)
    public static void factorySelectionPaysOnlyOneAmbiguousBatch(GameTestHelper helper) {
        helper.setBlock(POS, UniversalFactoryRegistries.basicBlock(UniversalMachineProfile.CONVERSION).get());
        var tile = (UniversalFactoryBlockEntity) helper.getBlockEntity(POS);
        tile.getNativeEnergyContainer().setEnergy(tile.getNativeEnergyContainer().getMaxEnergy());
        tile.getLaneInput(0, 0).setStack(new ItemStack(Items.DEBUG_STICK));
        tile.getLaneInput(1, 0).setStack(new ItemStack(Items.DEBUG_STICK));
        tile.onUpdateServer();
        var option = tile.factorySelection().options().stream().filter(o -> o.output().is(Items.EMERALD)).findFirst().orElseThrow();
        helper.assertTrue(tile.handleRecipeButton(UniversalRecipeSelection.button(0, option.token(), false)), "Could not confirm factory work");
        helper.succeedWhen(() -> {
            int complete = tile.sharedOutputs().stream().mapToInt(IInventorySlot::getCount).sum();
            int unconsumed = tile.sharedInputs().stream().mapToInt(IInventorySlot::getCount).sum();
            helper.assertTrue(complete == 1 && unconsumed == 1, "One confirmation must pay for only one ambiguous operation");
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void natureOfferingAeValidatesOneTriggerAndTheExactWholeBatch(GameTestHelper helper) {
        var level = helper.getLevel();
        var id = ResourceLocation.parse("naturesaura:offering/sky_ingot_from_gold");
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
        var nativeOffers = com.example.mekanismmagic.integration.naturesaura.NatureAuraRecipeScanner.scanOfferings(level.getRecipeManager());
        var display = UniversalRecipeCatalog.read(level);
        helper.assertTrue(nativeOffers.stream().filter(offer -> offer.id().getNamespace().equals("naturesaura")).count() == 7,
                "The real offering table definitions did not load");
        for (var nativeOffer : nativeOffers) {
            var declaration = UniversalProcessRecipe.find(level, nativeOffer.id()).orElseThrow();
            helper.assertTrue(declaration.supportsFixedPattern() && ItemStack.matches(declaration.result(), nativeOffer.output())
                            && display.stream().filter(row -> row.id().equals(nativeOffer.id())).count() == 1,
                    "The native offering failed to produce exactly one usable row: " + nativeOffer.id());
        }
        var tile = place(helper, UniversalMachineProfile.CONVERSION);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()), "The native offering could not be locked");
        var main = recipe.items().getFirst().ingredient().getItems()[0].copyWithCount(12);
        var trigger = recipe.items().getLast().ingredient().getItems()[0].copyWithCount(1);
        var result = recipe.result().copyWithCount(24);
        var offered = List.of(aeStack(trigger), aeStack(main));
        var outputs = List.of(aeStack(result));
        helper.assertTrue(!offerProcessingPattern(tile, offered, List.of(aeStack(result.copyWithCount(12))))
                        && !offerProcessingPattern(tile, List.of(aeStack(trigger.copyWithCount(2)), aeStack(main)), outputs)
                        && tile.mekanismMagicPatternInputs().stream().allMatch(IInventorySlot::isEmpty),
                "Wrong output count or multiple triggers changed the physical stock");
        var context = input(tile, UniversalMediaRef.DEDICATED[0]);
        context.setStack(new ItemStack(Items.COBBLESTONE));
        helper.assertTrue(!offerProcessingPattern(tile, offered, outputs), "An incompatible medium admitted a never-payable order");
        context.setEmpty();
        helper.assertTrue(offerProcessingPattern(tile, offered, outputs), "The built-in AE provider rejected the exact batch");
        startPaidProcess(helper, tile, id);
        var paid = savedPaidProcess(helper, tile);
        helper.assertTrue(paid.paidItems().stream().anyMatch(stack -> ItemStack.matches(stack, trigger))
                        && paid.paidItems().stream().anyMatch(stack -> ItemStack.matches(stack, main))
                        && ItemStack.matches(paid.output(), result) && paid.byproduct().isEmpty(),
                "The snapshot did not record exactly one trigger, the full stock and its expected result");
        untilOutput(helper, tile, 24);
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), result)
                        && tile.mekanismMagicPatternInputs().stream().allMatch(IInventorySlot::isEmpty),
                "The whole AE offering was not delivered once");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void natureOfferingStoresItsOptionalRoseRewardAcrossReload(GameTestHelper helper) {
        var id = ResourceLocation.parse("naturesaura:offering/sky_ingot_from_gold");
        var recipe = UniversalProcessRecipe.find(helper.getLevel(), id).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.CONVERSION);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()), "The production lock was missing");
        var medium = input(tile, UniversalMediaRef.DEDICATED[0]);
        var roses = new ItemStack(Items.WITHER_ROSE, 40);
        helper.assertTrue(medium.insertItem(roses, mekanism.api.Action.EXECUTE, mekanism.api.AutomationType.MANUAL).isEmpty(),
                "A production lock rejected its optional physical medium");
        var parts = natureOrderParts(recipe);
        parts.getFirst().setCount(8);
        var trigger = parts.getLast().copy();
        var result = recipe.result().copyWithCount(16);
        helper.assertTrue(offerProcessingPattern(tile, parts.stream().map(UniversalPrototypeGameTests::aeStack).toList(), List.of(aeStack(result))),
                "Optional roses blocked an order for a predictable primary output");
        startPaidProcess(helper, tile, id);
        var paid = savedPaidProcess(helper, tile);
        helper.assertTrue(paid.byproduct().is(Items.BLACK_DYE) && paid.byproduct().getCount() >= 4 && paid.byproduct().getCount() <= 8
                        && tile.occupied(UniversalMediaRef.DEDICATED[0]) == 36
                        && medium.extractItem(40, mekanism.api.Action.SIMULATE, mekanism.api.AutomationType.MANUAL).getCount() == 4
                        && paid.paidItems().stream().anyMatch(stack -> ItemStack.matches(stack, trigger)),
                "Roses were not reserved by count or the native bonus was absent from the paid snapshot");
        var registries = helper.getLevel().registryAccess();
        tile.loadWithComponents(tile.saveWithoutMetadata(registries), registries);
        untilOutput(helper, tile, 16);
        tick(tile, 40);
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), result)
                        && ItemStack.matches(input(tile, UniversalMagicMachineBlockEntity.RETURN_SLOT).getStack(), paid.byproduct())
                        && ItemStack.matches(medium.getStack(), roses) && tile.occupied(UniversalMediaRef.DEDICATED[0]) == 0,
                "Reload rerolled the bonus, delivered twice or consumed the reusable roses");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void natureOfferingFactoryDeliversOversizedAeBatches(GameTestHelper helper) {
        var id = ResourceLocation.parse("naturesaura:offering/sky_ingot_from_gold");
        var recipe = UniversalProcessRecipe.find(helper.getLevel(), id).orElseThrow();
        helper.setBlock(POS, UniversalFactoryRegistries.basicBlock(UniversalMachineProfile.CONVERSION).get());
        var factory = (UniversalFactoryBlockEntity) helper.getBlockEntity(POS);
        helper.assertTrue(factory.lockFromCatalog(id, recipe.branch()), "Native offering could not be locked in a factory");
        var main = recipe.items().getFirst().ingredient().getItems()[0].copyWithCount(64);
        var trigger = recipe.items().getLast().ingredient().getItems()[0].copyWithCount(1);
        var product = recipe.result().copyWithCount(128);
        helper.assertTrue(offerProcessingPattern(factory, List.of(aeStack(main), aeStack(trigger)), List.of(aeStack(product))),
                "The factory did not admit a 128-item primary batch");
        factory.getNativeEnergyContainer().setEnergy(factory.getNativeEnergyContainer().getMaxEnergy());
        factory.onUpdateServer();
        var paid = factory.snapshotFactoryState().lanes().stream().map(UniversalFactoryBlockEntity.LaneState::paidTask)
                .filter(java.util.Objects::nonNull).findFirst().orElseThrow();
        helper.assertTrue(ItemStack.matches(paid.output(), product) && factory.sharedInputs().stream().allMatch(IInventorySlot::isEmpty),
                "The factory truncated the primary or spent an incomplete input batch");
        for (int count = 0; count <= paid.ticks(); count++) factory.onUpdateServer();
        int delivered = factory.sharedOutputs().stream().map(IInventorySlot::getStack)
                .filter(stack -> ItemStack.isSameItemSameComponents(stack, product)).mapToInt(ItemStack::getCount).sum();
        helper.assertTrue(delivered == 128 && factory.sharedOutputs().stream().allMatch(slot -> slot.getCount() <= 64),
                "The oversized factory offering was not split into valid output stacks");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void natureOfferingAcceptsAMergedKeyWhenTheTriggerMatchesTheMainIngredient(GameTestHelper helper) {
        var id = ResourceLocation.parse("mekanism_magic:test_offering_combined_roles");
        var recipe = UniversalProcessRecipe.find(helper.getLevel(), id).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.CONVERSION);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()), "Fixture offering was not projected");
        var stock = new ItemStack(Items.CHAIN_COMMAND_BLOCK, 7);
        var result = recipe.result().copyWithCount(12);
        helper.assertTrue(offerProcessingPattern(tile, List.of(aeStack(stock)), List.of(aeStack(result))),
                "AE's merged keys couldn't pay distinct input and activation roles");
        startPaidProcess(helper, tile, id);
        var paid = savedPaidProcess(helper, tile);
        helper.assertTrue(paid.paidItems().size() == 1 && ItemStack.matches(paid.paidItems().getFirst(), stock),
                "The combined roles did not debit exactly six offerings and one trigger");
        untilOutput(helper, tile, 12);
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), result), "The trigger was counted in the output");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void natureAltarOrdinaryPatternPaysTheExactNativeRecipe(GameTestHelper helper) {
        var level = helper.getLevel();
        var id = ResourceLocation.parse("naturesaura:altar/infused_stone");
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.CONVERSION);
        var material = recipe.items().getFirst().ingredient().getItems()[0];
        var offered = List.of(aeStack(material));
        var result = recipe.result();
        helper.assertTrue(recipe.media().isEmpty() && recipe.supportsFixedPattern()
                        && UniversalRecipeCatalog.read(level).stream().filter(row -> row.id().equals(id)).count() == 1,
                "The fixed altar recipe did not enter the common declaration and JEI catalog");
        helper.assertTrue(offerProcessingPattern(tile, offered, List.of(aeStack(result))),
                "The ordinary AE altar pattern was rejected");
        tile.insertResource(UniversalMagicResources.COMMON, recipe.magic(), false);
        startPaidProcess(helper, tile, id);
        helper.assertTrue(savedPaidProcess(helper, tile).magic() == recipe.magic(), "Incorrect converted Aura debit");
        untilOutput(helper, tile, result.getCount());
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), result), "The ordinary pattern did not deliver its native output");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void natureAltarPatternRequiresAndReservesOneRealMedium(GameTestHelper helper) {
        var id = ResourceLocation.parse("naturesaura:altar/soul_sand_crushing");
        var recipe = UniversalProcessRecipe.find(helper.getLevel(), id).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.CONVERSION);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()), "Could not lock the native crushing branch");
        var offered = List.of(aeStack(new ItemStack(Items.SOUL_SOIL)));
        var result = recipe.result();
        var outputs = List.of(aeStack(result));
        var medium = input(tile, UniversalMediaRef.DEDICATED[0]);
        helper.assertTrue(!offerProcessingPattern(tile, offered, outputs) && input(tile, 0).isEmpty(),
                "The crushing order admitted input with no catalyst");
        medium.setStack(new ItemStack(Items.COBBLESTONE));
        helper.assertTrue(!offerProcessingPattern(tile, offered, outputs) && input(tile, 0).isEmpty(),
                "A wrong catalyst admitted the crushing order");
        var catalyst = recipe.media().getFirst().ingredient().getItems()[0];
        medium.setStack(catalyst.copyWithCount(2));
        helper.assertTrue(offerProcessingPattern(tile, offered, outputs), "The genuine installed catalyst was rejected");
        tile.insertResource(UniversalMagicResources.COMMON, recipe.magic(), false);
        startPaidProcess(helper, tile, id);
        helper.assertTrue(tile.occupied(UniversalMediaRef.DEDICATED[0]) == 1
                        && medium.extractItem(2, mekanism.api.Action.SIMULATE, mekanism.api.AutomationType.MANUAL).getCount() == 1,
                "The machine failed to distinguish the borrowed catalyst from free stock");
        untilOutput(helper, tile, result.getCount());
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), result)
                        && ItemStack.matches(medium.getStack(), catalyst.copyWithCount(2)),
                "Settlement consumed the catalyst or returned a different product");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void natureAltarSignedPatternPinsTheRecipeOnAUniversalFactory(GameTestHelper helper) {
        var level = helper.getLevel();
        var id = ResourceLocation.parse("naturesaura:altar/soul_sand_crushing");
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
        helper.setBlock(POS, UniversalFactoryRegistries.basicBlock(UniversalMachineProfile.CONVERSION).get());
        var factory = (UniversalFactoryBlockEntity) helper.getBlockEntity(POS);
        var material = new ItemStack(Items.SOUL_SOIL);
        var context = com.example.mekanismmagic.integration.naturesaura.NatureAuraRecipeBridge.createPatternContext(level, id);
        var offered = List.of(aeStack(material), aeStack(context));
        var outputs = List.of(aeStack(recipe.result()));
        helper.assertTrue(factory.lockFromCatalog(ResourceLocation.parse("naturesaura:altar/infused_stone"), recipe.branch()),
                "Could not set the conflicting lock");
        var catalyst = recipe.media().getFirst().ingredient().getItems()[0];
        var medium = factory.getLogicalSlot(UniversalMediaRef.DEDICATED[0]);
        medium.setStack(catalyst.copy());
        helper.assertTrue(!offerProcessingPattern(factory, offered, outputs)
                        && factory.sharedInputs().stream().allMatch(IInventorySlot::isEmpty),
                "A signed order bypassed the wrong lock");
        helper.assertTrue(factory.lockFromCatalog(id, recipe.branch()) && offerProcessingPattern(factory, offered, outputs),
                "The correctly keyed signed order did not enter the factory");
        helper.assertTrue(factory.sharedInputs().stream().filter(slot -> !slot.isEmpty()).count() == 1
                        && ItemStack.matches(factory.sharedInputs().getFirst().getStack(), material),
                "The virtual pattern context entered physical inventory");
        factory.getNativeEnergyContainer().setEnergy(factory.getNativeEnergyContainer().getMaxEnergy());
        factory.insertResource(UniversalMagicResources.COMMON, recipe.magic(), false);
        for (int step = 0; step <= recipe.duration() + 2; step++) factory.onUpdateServer();
        helper.assertTrue(factory.sharedOutputs().stream().anyMatch(slot -> ItemStack.matches(slot.getStack(), recipe.result()))
                        && ItemStack.matches(medium.getStack(), catalyst)
                        && factory.sharedInputs().stream().allMatch(IInventorySlot::isEmpty),
                "The factory did not settle the original altar branch exactly once");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void natureTreeRitualAcceptsMaterialsInAnySlot(GameTestHelper helper) {
        var tile = place(helper, UniversalMachineProfile.RITUAL);
        var recipe = com.example.mekanismmagic.integration.naturesaura.TreeRitualRecipeBridge.scan(helper.getLevel().getRecipeManager()).stream()
                .filter(r -> r.sapling().getItems().length > 0 && r.ingredients().stream().allMatch(i -> i.getItems().length > 0))
                .findFirst().orElseThrow();
        input(tile, 13).setStack(recipe.sapling().getItems()[0].copyWithCount(1));
        input(tile, 2).setStack(new ItemStack(de.ellpeck.naturesaura.blocks.ModBlocks.GOLD_POWDER, 16));
        int[] slots = {15, 5, 12, 7, 0, 10, 3, 6};
        for (int i = 0; i < recipe.ingredients().size(); i++) {
            input(tile, slots[i]).setStack(recipe.ingredients().get(i).getItems()[0].copyWithCount(1));
        }
        tick(tile, 1);
        if (tile.getWorkStatus() == UniversalMagicMachineBlockEntity.WorkStatus.SELECT_RECIPE) {
            var choice = tile.recipeSelection().options().stream().filter(o -> o.recipe().equals(recipe.id())).findFirst().orElseThrow();
            helper.assertTrue(tile.handleRecipeButton(UniversalRecipeSelection.button(0, choice.token(), false)), "Could not pick tree ritual");
        }
        untilOutput(helper, tile, recipe.output().getCount());
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), recipe.output()) && input(tile, 13).isEmpty()
                && input(tile, 2).isEmpty(), "The tree ritual did not settle its real output, sapling and gold powder");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void natureRitualCatalogMatchesLoadedTreeAndAnimalDefinitions(GameTestHelper helper) {
        var level = helper.getLevel();
        var display = UniversalRecipeCatalog.read(level);
        var trees = com.example.mekanismmagic.integration.naturesaura.TreeRitualRecipeBridge.scan(level.getRecipeManager());
        var animals = com.example.mekanismmagic.integration.naturesaura.AnimalSpawnerRecipeBridge.scan(level.getRecipeManager());
        helper.assertTrue(!trees.isEmpty() && !animals.isEmpty(), "The Nature's Aura test pack did not load native recipes");
        for (var tree : trees) {
            assertNatureRitualProjection(helper, display, tree.id(), tree.output(), tree.time(), tree.ingredients().size() + 17, 0);
        }
        for (var animal : animals) {
            int quantity = animal.inputAmounts().stream().mapToInt(Integer::intValue).sum();
            int common = Math.ceilDiv(animal.auraCost(), UniversalMagicResources.AURA_PER_MAGIC);
            assertNatureRitualProjection(helper, display, animal.id(), animal.outputEgg(), animal.time(), quantity, common);
        }
        helper.succeed();
    }

    private static void assertNatureRitualProjection(GameTestHelper helper, List<UniversalRecipeDisplay> display,
            ResourceLocation id, ItemStack result, int duration, int quantity, int magic) {
        var recipe = UniversalProcessRecipe.find(helper.getLevel(), id).orElseThrow(() -> new AssertionError("Missing " + id));
        var rows = display.stream().filter(row -> row.id().equals(id)).toList();
        helper.assertTrue(recipe.profile() == UniversalMachineProfile.RITUAL && recipe.supportsFixedPattern()
                        && recipe.items().stream().mapToInt(UniversalProcessRecipe.Need::count).sum() == quantity
                        && recipe.magic() == magic && recipe.duration() == duration && ItemStack.matches(recipe.result(), result)
                        && rows.size() == 1 && ItemStack.matches(rows.getFirst().output(), result),
                "Native requirements, result or the unique JEI row changed for " + id);
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void natureTreePowderPaysBothGoldRequirementsInOneExactAeOrder(GameTestHelper helper) {
        var id = ResourceLocation.parse("naturesaura:tree_ritual/nether_grass_powder");
        var recipe = UniversalProcessRecipe.find(helper.getLevel(), id).orElseThrow();
        var gold = de.ellpeck.naturesaura.blocks.ModBlocks.GOLD_POWDER.asItem();
        var tile = place(helper, UniversalMachineProfile.RITUAL);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()), "The tree ritual cannot be locked");
        var parts = natureOrderParts(recipe);
        var powder = parts.stream().filter(stack -> stack.is(gold)).findFirst().orElseThrow();
        helper.assertTrue(powder.getCount() == 18 && parts.stream().filter(stack -> stack.is(gold)).count() == 1,
                "Two golden inputs and sixteen activation powder were not added");
        var promised = List.of(aeStack(recipe.result()));
        var incomplete = parts.stream().map(stack -> aeStack(stack.is(gold) ? stack.copyWithCount(16) : stack)).toList();
        helper.assertTrue(!offerProcessingPattern(tile, incomplete, promised)
                        && tile.mekanismMagicPatternInputs().stream().allMatch(IInventorySlot::isEmpty),
                "An underfunded gold powder pattern modified machine stock");

        var other = parts.stream().filter(stack -> !stack.is(gold)).toList();
        for (var part : other) feedThroughSide(helper, tile, part);
        feedThroughSide(helper, tile, powder.copyWithCount(16));
        tick(tile, 5);
        helper.assertTrue(!tile.hasPaidTask() && tile.mekanismMagicPatternInputs().stream().filter(slot -> slot.getStack().is(gold))
                        .mapToInt(IInventorySlot::getCount).sum() == 16, "Partial pipe delivery consumed golden powder early");
        var materials = tile.mekanismMagicPatternInputs();
        materials.forEach(IInventorySlot::setEmpty);
        helper.assertTrue(offerProcessingPattern(tile, parts.stream().map(UniversalPrototypeGameTests::aeStack).toList(), promised),
                "The full AE tree ritual did not enter the machine");
        startPaidProcess(helper, tile, id);
        untilOutput(helper, tile, recipe.result().getCount());
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), recipe.result())
                        && materials.stream().allMatch(IInventorySlot::isEmpty),
                "The ritual dropped the effect powder component or left paid ingredients behind");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void natureTreeAuraBottleOrderRequiresTheActualAuraType(GameTestHelper helper) {
        var level = helper.getLevel();
        var id = ResourceLocation.parse("naturesaura:tree_ritual/token_anger");
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.RITUAL);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()), "The bottle ritual cannot be locked");
        var bottle = BuiltInRegistries.ITEM.get(ResourceLocation.parse("naturesaura:aura_bottle"));
        var wrong = natureOrderParts(UniversalProcessRecipe.find(level, ResourceLocation.parse("naturesaura:tree_ritual/token_joy"))
                .orElseThrow()).stream().filter(stack -> stack.is(bottle)).findFirst().orElseThrow();
        var parts = natureOrderParts(recipe);
        var supplied = parts.stream().map(stack -> aeStack(stack.is(bottle) ? wrong : stack)).toList();
        var right = parts.stream().filter(stack -> stack.is(bottle)).findFirst().orElseThrow();
        helper.assertTrue(!canPipeInsert(helper, tile, wrong) && canPipeInsert(helper, tile, right),
                "The locked item port used the bottle item ID instead of its Aura component");
        var promised = List.of(aeStack(recipe.result()));
        helper.assertTrue(!offerProcessingPattern(tile, supplied, promised)
                        && tile.mekanismMagicPatternInputs().stream().allMatch(IInventorySlot::isEmpty),
                "AE accepted an overworld bottle for a nether ingredient on the locked ritual");
        helper.assertTrue(offerProcessingPattern(tile, parts.stream().map(UniversalPrototypeGameTests::aeStack).toList(), promised),
                "The exact bottle components were rejected");
        startPaidProcess(helper, tile, id);
        untilOutput(helper, tile, recipe.result().getCount());
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), recipe.result()), "The proper bottle did not produce the native token");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void natureAnimalAeOrderKeepsTypedEggAndPaidMagicAcrossReload(GameTestHelper helper) {
        var level = helper.getLevel();
        var id = ResourceLocation.parse("mekanism_magic:test_nature_animal_giant");
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.RITUAL);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()) && recipe.magic() == 51,
                "The custom animal ritual cannot be locked or its fractional Aura cost was rounded down");
        var result = recipe.result();
        var data = result.get(DataComponents.ENTITY_DATA);
        helper.assertTrue(data != null && data.copyTag().getString("id").equals("minecraft:giant"),
                "An entity without a native egg lost its type");
        var parts = natureOrderParts(recipe);
        var offered = parts.stream().map(UniversalPrototypeGameTests::aeStack).toList();
        var wrong = result.copy();
        wrong.remove(DataComponents.ENTITY_DATA);
        helper.assertTrue(!offerProcessingPattern(tile, offered, List.of(aeStack(wrong)))
                        && tile.mekanismMagicPatternInputs().stream().allMatch(IInventorySlot::isEmpty),
                "AE ignored the declared egg's actual entity component");
        helper.assertTrue(offerProcessingPattern(tile, offered, List.of(aeStack(result))), "The exact typed egg order was rejected");
        tile.insertResource(UniversalMagicResources.COMMON, recipe.magic(), false);
        startPaidProcess(helper, tile, id);
        var paid = savedPaidProcess(helper, tile);
        helper.assertTrue(paid.magic() == 51 && tile.getResource(UniversalMagicResources.COMMON) == 0,
                "The paid animal job did not consume exactly the converted Common Magic");
        var registries = level.registryAccess();
        tile.loadWithComponents(tile.saveWithoutMetadata(registries), registries);
        untilOutput(helper, tile, 1);
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), result)
                        && tile.mekanismMagicPatternInputs().stream().allMatch(IInventorySlot::isEmpty),
                "The restored order lost its exact egg or paid items");
        helper.succeed();
    }

    private static List<ItemStack> natureOrderParts(UniversalProcessRecipe recipe) {
        return recipe.items().stream().map(need -> need.ingredient().getItems()[0].copyWithCount(need.count())).toList();
    }

    private static boolean canPipeInsert(GameTestHelper helper, NativeMagicMachineBlockEntity tile, ItemStack stack) {
        for (Direction side : Direction.values()) {
            var port = helper.getLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, tile.getBlockPos(), side);
            if (port == null) continue;
            for (int i = 0; i < port.getSlots(); i++) if (port.insertItem(i, stack, true).isEmpty()) return true;
        }
        return false;
    }

    private static void feedThroughSide(GameTestHelper helper, NativeMagicMachineBlockEntity tile, ItemStack stack) {
        for (Direction side : Direction.values()) {
            var port = helper.getLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
                    tile.getBlockPos(), side);
            if (port == null) continue;
            for (int slot = 0; slot < port.getSlots(); slot++) {
                if (port.insertItem(slot, stack.copy(), true).isEmpty()) {
                    helper.assertTrue(port.insertItem(slot, stack.copy(), false).isEmpty(), "Simulated pipe insertion disagreed");
                    return;
                }
            }
        }
        helper.fail("No item input side accepted " + stack);
    }

    private static UniversalMagicMachineBlockEntity place(GameTestHelper helper, boolean matrix) {
        return place(helper, matrix ? UniversalMachineProfile.MATRIX : UniversalMachineProfile.CONVERSION);
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void ambiguousInputWaitsForEachManualConfirmation(GameTestHelper helper) {
        var tile = place(helper, false);
        var stock = input(tile, 0);
        stock.setStack(new ItemStack(Items.DEBUG_STICK, 1));
        long energy = tile.getNativeEnergyContainer().getEnergy();
        tick(tile, 10);
        var selection = tile.recipeSelection();
        helper.assertTrue(tile.getWorkStatus() == UniversalMagicMachineBlockEntity.WorkStatus.SELECT_RECIPE
                        && stock.getCount() == 1 && output(tile).isEmpty() && tile.getNativeEnergyContainer().getEnergy() == energy,
                "Ambiguous input consumed energy or chose an output automatically");
        var choice = selection.options().stream().filter(o -> o.output().is(Items.DIAMOND)).findFirst().orElseThrow();
        helper.assertTrue(tile.handleRecipeButton(UniversalRecipeSelection.button(0, choice.token(), false)), "Product selection failed");
        untilOutput(helper, tile, 1);
        helper.assertTrue(output(tile).getStack().is(Items.DIAMOND) && stock.isEmpty(), "Wrong selected product");
        output(tile).setEmpty();
        var saved = tile.saveWithoutMetadata(helper.getLevel().registryAccess());
        tile.loadWithComponents(saved, helper.getLevel().registryAccess());
        stock.setStack(new ItemStack(Items.DEBUG_STICK));
        tick(tile, 80);
        helper.assertTrue(stock.getCount() == 1 && output(tile).isEmpty() && tile.getWorkStatus() == UniversalMagicMachineBlockEntity.WorkStatus.SELECT_RECIPE,
                "A previously confirmed batch selected future material after a save reload");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void converterProcessesIndependentStocksWithoutPrompting(GameTestHelper helper) {
        var tile = place(helper, false);
        var waiting = UniversalProcessRecipe.find(helper.getLevel(), ResourceLocation.parse("mekanism_magic:stage4_independent_wait")).orElseThrow();
        input(tile, 0).setStack(new ItemStack(Items.JIGSAW));
        input(tile, 1).setStack(new ItemStack(Items.KNOWLEDGE_BOOK));
        untilOutput(helper, tile, 1);
        helper.assertTrue(output(tile).getStack().is(Items.IRON_INGOT) && input(tile, 0).getCount() == 1 && input(tile, 1).isEmpty(),
                "One material was blocked by the unrelated material waiting for magic");
        output(tile).setEmpty();
        tile.insertResource(UniversalMagicResources.COMMON, waiting.magic(), false);
        untilOutput(helper, tile, 1);
        helper.assertTrue(output(tile).getStack().is(Items.GOLD_INGOT) && input(tile, 0).isEmpty() && tile.getResource(UniversalMagicResources.COMMON) == 0,
                "The second material failed to advance");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void rejectedPatternDoesNotFallThroughToAnotherIngredient(GameTestHelper helper) {
        var tile = place(helper, false);
        var stamped = com.example.mekanismmagic.integration.arsnouveau.ArsNouveauRecipeBridge.markPatternInput(
                new ItemStack(Items.AMETHYST_SHARD), AMETHYST, "outdated recipe signature");
        input(tile, 0).setStack(stamped.copy());
        input(tile, 1).setStack(new ItemStack(Items.RAW_IRON));
        tile.insertResource(UniversalMagicResources.COMMON, 3000, false);
        tick(tile, 90);
        helper.assertTrue(output(tile).isEmpty() && ItemStack.matches(input(tile, 0).getStack(), stamped)
                        && input(tile, 1).getStack().is(Items.RAW_IRON) && tile.getResource(UniversalMagicResources.COMMON) == 3000,
                "Ordinary processing consumed items while an exact, invalid pattern occupied the intake");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void malumUsesTheSameRitualIntakeAndRecipeCatalog(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.malumIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var recipes = com.example.mekanismmagic.integration.malum.MalumRecipeCatalog.snapshot(level.getRecipeManager(), level.registryAccess());
        var recipe = recipes.recipes().stream().filter(r -> r.carriesComponents() && !r.primary().examples().isEmpty()
                        && java.util.stream.Stream.concat(r.extras().stream(), r.spirits().stream()).allMatch(d -> !d.examples().isEmpty()))
                .findFirst().orElseThrow();
        var primary = recipe.primary().examples().getFirst();
        primary.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal("Ritual input"));
        var fixture = new net.neoforged.neoforge.items.ItemStackHandler(16);
        fixture.setStackInSlot(0, primary.copy());
        var demands = new ArrayList<>(recipe.extras());
        demands.addAll(recipe.spirits());
        for (int i = 0; i < demands.size(); i++) fixture.setStackInSlot(i + 1, demands.get(i).examples().getFirst());
        var expected = recipe.prepare(level, fixture).orElseThrow().output();
        var tile = place(helper, UniversalMachineProfile.RITUAL);
        for (int i = 0; i < fixture.getSlots(); i++) input(tile, 15 - i).setStack(fixture.getStackInSlot(i).copy());
        tick(tile, 1);
        if (tile.getWorkStatus() == UniversalMagicMachineBlockEntity.WorkStatus.SELECT_RECIPE) {
            var match = tile.recipeSelection().options().stream().filter(o -> o.recipe().equals(recipe.id())).findFirst().orElseThrow();
            helper.assertTrue(tile.handleRecipeButton(UniversalRecipeSelection.button(0, match.token(), false)), "Ritual result could not be selected");
        }
        untilOutput(helper, tile, expected.getCount());
        helper.assertTrue(ItemStack.matches(expected, output(tile).getStack()) && input(tile, 15).isEmpty(),
                "Ritual discarded the original item's components or failed to debit materials");
        helper.assertTrue(UniversalRecipeCatalog.read(level).stream().anyMatch(r -> r.id().equals(recipe.id()) && r.profile() == tile.getProfile()),
                "The adapter's executing recipe is missing from JEI");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void countedPrefixUsesRealMaterialAndQuantity(GameTestHelper helper) {
        var iron = new ItemStack(Items.IRON_INGOT, 2);
        var low = new UniversalRecipeDisplay.Slot(0, UniversalRecipeDisplay.Role.CONSUMED, List.of(iron));
        var high = new UniversalRecipeDisplay.Slot(0, UniversalRecipeDisplay.Role.CONSUMED, List.of(iron.copyWithCount(4)));
        var fuel = new UniversalRecipeDisplay.Slot(1, UniversalRecipeDisplay.Role.CONSUMED, List.of(new ItemStack(Items.COAL)));
        helper.assertTrue(!UniversalIntake.strictPrefix(List.of(iron), List.of(low)), "Identical counts are not a strict prefix");
        helper.assertTrue(UniversalIntake.strictPrefix(List.of(iron), List.of(high)), "2 iron must not preempt an explicitly counted 4 iron recipe");
        helper.assertTrue(UniversalIntake.strictPrefix(List.of(iron), List.of(low, fuel)), "Later optional-arrival fuel can identify a longer recipe");
        helper.assertTrue(!UniversalIntake.strictPrefix(List.of(iron, new ItemStack(Items.COAL)), List.of(high)), "Wrong material matched a longer recipe");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void paidWorkSurvivesLockChangeAndReload(GameTestHelper helper) {
        var tile = place(helper, false);
        int fee = ArsNouveauRecipeScanner.find(helper.getLevel().getRecipeManager(), AMETHYST).value().getSource();
        tile.insertResource(UniversalMagicResources.COMMON, fee, false);
        input(tile, 0).setStack(new ItemStack(Items.AMETHYST_SHARD));
        tick(tile, 1);
        if (!tile.hasPaidTask()) {
            var choice = tile.recipeSelection().options().stream().filter(option -> option.recipe().equals(AMETHYST)).findFirst().orElseThrow();
            helper.assertTrue(tile.handleRecipeButton(UniversalRecipeSelection.button(0, choice.token(), false)),
                    "Could not confirm one Ars batch");
            tick(tile, 1);
        }
        helper.assertTrue(tile.hasPaidTask() && output(tile).isEmpty() && input(tile, 0).isEmpty()
                && tile.getResource(UniversalMagicResources.COMMON) == 0, "Materials must be paid before work finishes");
        input(tile, 1).setStack(new ItemStack(Items.DEBUG_STICK));
        tick(tile, 1);
        var lock = tile.recipeSelection().options().stream().filter(o -> o.output().is(Items.DIAMOND)).findFirst().orElseThrow();
        helper.assertTrue(tile.handleRecipeButton(UniversalRecipeSelection.button(0, lock.token(), true)) && tile.hasPaidTask(), "Changing the lock canceled paid work");
        var saved = tile.saveWithoutMetadata(helper.getLevel().registryAccess());
        tile.loadWithComponents(saved, helper.getLevel().registryAccess());
        helper.assertTrue(!canPipeInsert(helper, tile, new ItemStack(Items.AMETHYST_SHARD)), "Reload disabled pipe lock");
        untilOutput(helper, tile, 1);
        helper.assertTrue(!output(tile).getStack().is(Items.DIAMOND) && tile.getResource(UniversalMagicResources.COMMON) == 0
                && input(tile, 1).getCount() == 1, "New lock changed paid settlement");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void mediaProtectedAndCanceledOperationRefundedExactlyOnce(GameTestHelper helper) {
        var tile = place(helper, false);
        var catalyst = BuiltInRegistries.ITEM.get(ResourceLocation.parse("naturesaura:crushing_catalyst"));
        var fee = 600;
        tile.insertResource(UniversalMagicResources.COMMON, fee, false);
        input(tile, 0).setStack(new ItemStack(Items.SOUL_SOIL));
        input(tile, 1).setStack(new ItemStack(catalyst));
        tick(tile, 1);
        helper.assertTrue(tile.hasPaidTask() && input(tile, 0).isEmpty(), "The catalyst recipe failed to open a paid job");
        helper.assertTrue(input(tile, 1).extractItem(1, mekanism.api.Action.SIMULATE, mekanism.api.AutomationType.MANUAL).isEmpty(),
                "Manual slot interaction could remove a borrowed catalyst");
        helper.assertTrue(tile.handleRecipeButton(UniversalMagicRecipeControls.CANCEL_BUTTON), "Cancel failed");
        helper.assertTrue(!tile.handleRecipeButton(UniversalMagicRecipeControls.CANCEL_BUTTON), "Cancel paid twice");
        helper.assertTrue(input(tile, 1).extractItem(1, mekanism.api.Action.SIMULATE, mekanism.api.AutomationType.MANUAL).is(catalyst)
                && tile.getResource(UniversalMagicResources.COMMON) == fee
                && tile.getLogicalSlot(UniversalMagicMachineBlockEntity.RETURN_SLOT).getStack().is(Items.SOUL_SOIL) && output(tile).isEmpty(),
                "Refund or media release did not match the original storage");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 500)
    public static void factoryRecoveryIncludesCompletedPendingOutput(GameTestHelper helper) {
        helper.setBlock(POS, UniversalFactoryRegistries.basicBlock(UniversalMachineProfile.CONVERSION).get());
        var factory = (UniversalFactoryBlockEntity) helper.getBlockEntity(POS);
        helper.assertTrue(factory.lockFromCatalog(AMETHYST, UniversalProcessRecipe.DEFAULT_BRANCH), "Could not select the intended Ars recipe");
        factory.getNativeEnergyContainer().setEnergy(factory.getNativeEnergyContainer().getMaxEnergy());
        var level = helper.getLevel();
        int fee = ArsNouveauRecipeScanner.find(level.getRecipeManager(), AMETHYST).value().getSource();
        factory.insertResource(UniversalMagicResources.COMMON, fee, false);
        factory.getLaneInput(0, 0).setStack(new ItemStack(Items.AMETHYST_SHARD));
        factory.sharedOutputs().forEach(slot -> slot.setStack(new ItemStack(Items.COBBLESTONE, 64)));
        factory.onUpdateServer();
        helper.assertTrue(java.util.stream.IntStream.range(0, factory.laneCount()).anyMatch(factory::hasPaidTask) && factory.sharedInputs().stream().allMatch(IInventorySlot::isEmpty),
                "An occupied result slot must not preclude starting when the pending buffer is empty");
        helper.succeedWhen(() -> {
            var loot = normalMachineDrops(factory, level);
            var gem = BuiltInRegistries.ITEM.get(ResourceLocation.parse("ars_nouveau:source_gem"));
            helper.assertTrue(loot.stream().filter(i -> i.is(gem)).mapToInt(ItemStack::getCount).sum() == 1
                    && loot.stream().noneMatch(i -> i.is(Items.AMETHYST_SHARD)) && java.util.stream.IntStream.range(0, factory.laneCount()).noneMatch(factory::hasPaidTask)
                    && loot.stream().filter(stack -> stack.is(factory.getBlockState().getBlock().asItem()))
                            .noneMatch(stack -> stack.has(mekanism.common.registries.MekanismDataComponents.ATTACHED_ITEMS.get())),
                    "The successful output remained stuck or was also serialized into the recovered factory");
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void normalDropKeepsPaidMagicAndOnePhysicalCatalyst(GameTestHelper helper) {
        var tile = place(helper, false);
        var crusher = BuiltInRegistries.ITEM.get(ResourceLocation.parse("naturesaura:crushing_catalyst"));
        tile.insertResource(UniversalMagicResources.COMMON, 600, false);
        input(tile, 0).setStack(new ItemStack(Items.SOUL_SOIL));
        input(tile, 1).setStack(new ItemStack(crusher));
        tick(tile, 1);
        helper.assertTrue(tile.hasPaidTask(), "No paid operation in the recovery fixture");
        var level = helper.getLevel();
        var loot = normalMachineDrops(tile, level);
        var droppedMachine = loot.stream().filter(stack -> stack.is(tile.getBlockState().getBlock().asItem())).findFirst().orElseThrow();
        var bank = droppedMachine.get(UniversalMachineRegistries.MAGIC_BANK_COMPONENT);
        helper.assertTrue(loot.stream().filter(stack -> stack.is(crusher)).mapToInt(ItemStack::getCount).sum() == 1
                && loot.stream().filter(stack -> stack.is(Items.SOUL_SOIL)).mapToInt(ItemStack::getCount).sum() == 1
                && loot.stream().noneMatch(stack -> stack.is(Items.SOUL_SAND))
                && bank != null && Integer.valueOf(600).equals(bank.get(UniversalMagicResources.COMMON)),
                "Break did not refund the exact unfinished payment once");
        helper.succeed();
    }

    private static List<ItemStack> normalMachineDrops(NativeMagicMachineBlockEntity tile, net.minecraft.server.level.ServerLevel level) {
        var pos = tile.getBlockPos();
        var state = tile.getBlockState();
        var drop = new net.minecraft.world.entity.item.ItemEntity(level, pos.getX(), pos.getY(), pos.getZ(), new ItemStack(state.getBlock()));
        var drops = new ArrayList<net.minecraft.world.entity.item.ItemEntity>();
        drops.add(drop);
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(level);
        var event = new net.neoforged.neoforge.event.level.BlockDropsEvent(level, pos, state, tile, drops, player, new ItemStack(Items.DIAMOND_PICKAXE));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.getDrops().stream().map(net.minecraft.world.entity.item.ItemEntity::getItem).toList();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void configuratorPathReturnsPaidStockOnce(GameTestHelper helper) {
        helper.setBlock(POS, UniversalFactoryRegistries.basicBlock(UniversalMachineProfile.ASSEMBLY).get());
        var factory = (UniversalFactoryBlockEntity) helper.getBlockEntity(POS);
        var level = helper.getLevel();
        var position = factory.getBlockPos();
        var block = factory.getBlockState();
        factory.getNativeEnergyContainer().setEnergy(factory.getNativeEnergyContainer().getMaxEnergy());
        factory.insertResource(UniversalMagicResources.COMMON, 100, false);
        factory.getLogicalSlot(NativeMagicMachineBlockEntity.CONTAINMENT_SLOT).setStack(new ItemStack(Items.WITHER_ROSE, 64));
        factory.sharedInputs().get(0).setStack(new ItemStack(Items.STRUCTURE_VOID));
        factory.sharedInputs().get(1).setStack(new ItemStack(Items.STRUCTURE_BLOCK));
        factory.sharedOutputs().forEach(slot -> slot.setStack(new ItemStack(Items.COBBLESTONE, 64)));
        var water = new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 150);
        factory.fluids().port(true, true).fill(water, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        for (int tick = 0; tick < 60; tick++) factory.onUpdateServer();
        helper.assertTrue(factory.hasPendingOutput()
                && java.util.stream.IntStream.range(0, factory.laneCount()).filter(factory::hasPaidTask).count() == 1,
                "Recovery needs one finished and one paid work item");
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "paid_recovery"));
        var tool = new ItemStack(mekanism.common.registries.MekanismItems.CONFIGURATOR.get());
        mekanism.common.util.WorldUtils.dismantleBlock(block, level, position, factory, player, tool);
        var loot = player.getInventory().items;
        var portable = loot.stream().filter(stack -> stack.is(block.getBlock().asItem())).findFirst().orElseThrow();
        var bank = portable.get(UniversalMachineRegistries.MAGIC_BANK_COMPONENT);
        var state = portable.get(UniversalFactoryRegistries.FACTORY_STATE_COMPONENT);
        var tanks = new UniversalFluidInventory(stack -> true, () -> {});
        tanks.load(state.copyTag().getCompound("fluids"), level.registryAccess());
        helper.assertTrue(level.getBlockState(position).isAir() && loot.stream().filter(stack -> stack.is(Items.STRUCTURE_BLOCK)).mapToInt(ItemStack::getCount).sum() == 1
                && loot.stream().filter(stack -> stack.is(Items.WITHER_ROSE)).mapToInt(ItemStack::getCount).sum() == 64
                && loot.stream().filter(stack -> stack.is(Items.GOLD_INGOT)).mapToInt(ItemStack::getCount).sum() == 1
                && loot.stream().noneMatch(stack -> stack.is(Items.STRUCTURE_VOID)) && tanks.stack(0).getAmount() == 150
                && bank != null && Integer.valueOf(50).equals(bank.get(UniversalMagicResources.COMMON))
                && !portable.has(mekanism.common.registries.MekanismDataComponents.ATTACHED_ITEMS.get()), "Wrench recovery duplicated or lost paid stock");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void creativeBreakUsesNativeNoDropPath(GameTestHelper helper) {
        var tile = place(helper, false);
        var level = helper.getLevel();
        int fee = ArsNouveauRecipeScanner.find(level.getRecipeManager(), AMETHYST).value().getSource();
        tile.insertResource(UniversalMagicResources.COMMON, fee, false);
        input(tile, 0).setStack(new ItemStack(Items.AMETHYST_SHARD));
        tick(tile, 1);
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "creative_recovery"));
        player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        var position = tile.getBlockPos();
        player.setPos(position.getX() + .5, position.getY(), position.getZ() + .5);
        helper.assertTrue(player.gameMode.destroyBlock(position), "Creative destruction path did not remove the machine");
        var box = new net.minecraft.world.phys.AABB(position).inflate(1);
        helper.assertTrue(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box).isEmpty(),
                "Creative break introduced an extra item or refund drop");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void recipePreviewFollowsReplacementAndUnlockOnEmptyMachines(GameTestHelper helper) {
        var tile = place(helper, false);
        var factoryPos = POS.east(2);
        helper.setBlock(factoryPos, UniversalFactoryRegistries.basicBlock(UniversalMachineProfile.CONVERSION).get());
        var factory = (UniversalFactoryBlockEntity) helper.getBlockEntity(factoryPos);
        var first = ResourceLocation.parse("mekanism_magic:stage23_lock_a");
        var second = ResourceLocation.parse("mekanism_magic:stage23_lock_b");
        var branch = ResourceLocation.parse("mekanism_magic:b");
        helper.assertTrue(tile.lockFromCatalog(first, UniversalProcessRecipe.DEFAULT_BRANCH)
                        && factory.lockFromCatalog(first, UniversalProcessRecipe.DEFAULT_BRANCH),
                "Cannot lock the first preview recipe");
        tile.onUpdateServer();
        factory.onUpdateServer();
        helper.assertTrue(tile.recipeSelection().lockedPreview().is(Items.PRISMARINE_SHARD)
                        && factory.factorySelection().lockedPreview().is(Items.PRISMARINE_SHARD),
                "The initial lock does not show its product");
        feedThroughSide(helper, tile, new ItemStack(Items.CHAIN_COMMAND_BLOCK, 2));
        untilOutput(helper, tile, 1);
        helper.assertTrue(output(tile).getStack().is(Items.PRISMARINE_SHARD) && input(tile, 0).isEmpty(),
                "The first recipe must finish before replacing its lock");
        helper.assertTrue(tile.lockFromCatalog(second, branch) && factory.lockFromCatalog(second, branch),
                "Cannot replace the lock on an empty machine");
        tile.onUpdateServer();
        factory.onUpdateServer();
        helper.assertTrue(tile.recipeSelection().options().isEmpty() && factory.factorySelection().options().isEmpty()
                        && tile.recipeSelection().lockedPreview().is(Items.NAUTILUS_SHELL)
                        && factory.factorySelection().lockedPreview().is(Items.NAUTILUS_SHELL),
                "Replacing a lock kept the old product preview");
        int unlock = UniversalRecipeSelection.button(0, 0, true);
        helper.assertTrue(tile.handleRecipeButton(unlock) && factory.handleRecipeButton(unlock)
                        && tile.recipeSelection().lockedPreview().isEmpty()
                        && factory.factorySelection().lockedPreview().isEmpty(),
                "Unlocking an empty machine kept the previous product preview");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void emptyPacketLockWaitsForFourAndRejectsOtherBranch(GameTestHelper helper) {
        var tile = place(helper, false);
        var level = helper.getLevel();
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(level);
        player.setPos(tile.getBlockPos().getX() + .5, tile.getBlockPos().getY(), tile.getBlockPos().getZ() + .5);
        var menu = new UniversalMagicMachineContainer(37, player.getInventory(), tile);
        player.containerMenu = menu;
        var b = ResourceLocation.parse("mekanism_magic:stage23_lock_b");
        helper.assertTrue(new UniversalRecipeLockPacket(tile.getBlockPos(), b, ResourceLocation.parse("mekanism_magic:b")).apply(player),
                "The authenticated empty-machine menu refused recipe B");
        var requested = appeng.api.stacks.AEItemKey.of(Items.PRISMARINE_SHARD);
        var material = appeng.api.stacks.AEItemKey.of(Items.CHAIN_COMMAND_BLOCK);
        var encoded = appeng.api.crafting.PatternDetailsHelper.encodeProcessingPattern(
                List.of(new appeng.api.stacks.GenericStack(material, 2)),
                List.of(new appeng.api.stacks.GenericStack(requested, 1)));
        var order = appeng.api.crafting.PatternDetailsHelper.decodePattern(encoded, level);
        var supplied = new appeng.api.stacks.KeyCounter();
        supplied.add(material, 2);
        boolean rejected = false;
        for (Direction side : Direction.values()) {
            var provider = level.getCapability(appeng.api.AECapabilities.CRAFTING_MACHINE, tile.getBlockPos(), side);
            if (provider != null && !provider.pushPattern(order, new appeng.api.stacks.KeyCounter[]{supplied}, side)
                    && tile.rejectedOrder().contains("stage23_lock_a")) { rejected = true; break; }
        }
        helper.assertTrue(rejected && input(tile, 0).isEmpty(), "The AE order reached the lane or was not recorded before rejection");
        feedThroughSide(helper, tile, new ItemStack(Items.CHAIN_COMMAND_BLOCK, 2));
        tick(tile, 70);
        helper.assertTrue(!tile.hasPaidTask() && output(tile).isEmpty() && input(tile, 0).getCount() == 2,
                "Recipe A preempted the exact lock on B");
        feedThroughSide(helper, tile, new ItemStack(Items.CHAIN_COMMAND_BLOCK, 2));
        untilOutput(helper, tile, 1);
        helper.assertTrue(output(tile).getStack().is(Items.NAUTILUS_SHELL), "Wrong locked result");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void measuredDualLiquidDebitAndRollSurviveReload(GameTestHelper helper) {
        var tile = place(helper, false);
        var level = helper.getLevel();
        var water = new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 450);
        var lava = new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.LAVA, 500);
        var execute = net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
        net.neoforged.neoforge.fluids.capability.IFluidHandler inputPort = null;
        for (Direction side : Direction.values()) {
            var port = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, tile.getBlockPos(), side);
            if (port != null && port.fill(water, execute) == 450) { inputPort = port; break; }
        }
        helper.assertTrue(inputPort != null && inputPort.fill(lava, execute) == 500, "Two-fluid port could not store distinct liquid identities");
        input(tile, 0).setStack(new ItemStack(Items.BARRIER));
        tile.insertResource(UniversalMagicResources.COMMON, 50, false);
        tick(tile, 1);
        var saved = tile.saveWithoutMetadata(level.registryAccess());
        var paid = UniversalPaidTask.load(saved.getCompound("universal_paid_task"), level.registryAccess());
        helper.assertTrue(paid != null && !tile.fluids().hasInput() && input(tile, 0).isEmpty()
                && paid.fluid().paid().stream().mapToInt(net.neoforged.neoforge.fluids.FluidStack::getAmount).sum() == 950,
                "The liquid ceiling and item were not paid in the same start");
        int rolledRefund = paid.fluid().refundedOnSuccess().stream().mapToInt(net.neoforged.neoforge.fluids.FluidStack::getAmount).sum();
        tile.loadWithComponents(saved, level.registryAccess());
        untilOutput(helper, tile, 1);
        tick(tile, 2);
        helper.assertTrue(tile.fluids().stack(0).getAmount() == rolledRefund
                && tile.fluids().stack(UniversalFluidInventory.OUTPUT).getAmount() == 200
                && tile.getResource(UniversalMagicResources.COMMON) == 0, "Reload changed the saved roll or delivered the fluid result twice");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void aeProviderAdmitsAnExactFluidOrder(GameTestHelper helper) {
        var tile = place(helper, false);
        var level = helper.getLevel();
        var water = appeng.api.stacks.AEFluidKey.of(net.minecraft.world.level.material.Fluids.WATER);
        var lava = appeng.api.stacks.AEFluidKey.of(net.minecraft.world.level.material.Fluids.LAVA);
        var item = appeng.api.stacks.AEItemKey.of(Items.BARRIER);
        var result = appeng.api.stacks.AEItemKey.of(Items.BEACON);
        var encoded = appeng.api.crafting.PatternDetailsHelper.encodeProcessingPattern(
                List.of(new appeng.api.stacks.GenericStack(item, 1), new appeng.api.stacks.GenericStack(water, 450),
                        new appeng.api.stacks.GenericStack(lava, 500)),
                List.of(new appeng.api.stacks.GenericStack(result, 1), new appeng.api.stacks.GenericStack(lava, 200)));
        var order = appeng.api.crafting.PatternDetailsHelper.decodePattern(encoded, level);
        var amounts = java.util.Map.of(item, 1L, water, 450L, lava, 500L);
        var supplied = java.util.Arrays.stream(order.getInputs()).map(declared -> {
            var count = new appeng.api.stacks.KeyCounter();
            var key = declared.getPossibleInputs()[0].what();
            count.add(key, amounts.get(key));
            return count;
        }).toArray(appeng.api.stacks.KeyCounter[]::new);
        boolean accepted = false;
        for (Direction side : Direction.values()) {
            var provider = level.getCapability(appeng.api.AECapabilities.CRAFTING_MACHINE, tile.getBlockPos(), side);
            if (provider != null && provider.pushPattern(order, supplied, side)) { accepted = true; break; }
        }
        helper.assertTrue(accepted && input(tile, 0).getStack().is(Items.BARRIER)
                && tile.fluids().stack(0).getAmount() + tile.fluids().stack(1).getAmount() == 950,
                "The real AE provider did not stage the whole fluid order");
        tile.insertResource(UniversalMagicResources.COMMON, 50, false);
        untilOutput(helper, tile, 1);
        tick(tile, 2);
        helper.assertTrue(output(tile).getStack().is(Items.BEACON)
                && tile.fluids().stack(UniversalFluidInventory.OUTPUT).getAmount() == 200, "AE fluid order did not settle its declared outputs");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 500)
    public static void sharedMediaReservationsProtectAllVanillaClicks(GameTestHelper helper) {
        helper.setBlock(POS, UniversalFactoryRegistries.basicBlock(UniversalMachineProfile.ASSEMBLY).get());
        var tile = (UniversalFactoryBlockEntity) helper.getBlockEntity(POS);
        var level = helper.getLevel();
        tile.getNativeEnergyContainer().setEnergy(tile.getNativeEnergyContainer().getMaxEnergy());
        tile.insertResource(UniversalMagicResources.COMMON, 100, false);
        tile.sharedInputs().get(0).setStack(new ItemStack(Items.STRUCTURE_VOID));
        var media = (UniversalMediaSlot) tile.getLogicalSlot(NativeMagicMachineBlockEntity.CONTAINMENT_SLOT);
        media.setStack(new ItemStack(Items.WITHER_ROSE, 64));
        tile.onUpdateServer();
        helper.assertTrue(media.reservedAmount() == 36
                && media.extractItem(64, mekanism.api.Action.SIMULATE, mekanism.api.AutomationType.MANUAL).getCount() == 28,
                "A single paid lane must leave the 28 unused roses available");
        tile.sharedInputs().get(1).setStack(new ItemStack(Items.STRUCTURE_BLOCK));
        tile.onUpdateServer();
        helper.assertTrue(media.reservedAmount() == 64 && java.util.stream.IntStream.range(0, tile.laneCount()).filter(tile::hasPaidTask).count() == 2,
                "These jobs should reserve 36 and 28 from one physical stack");
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(level);
        var menu = new UniversalFactoryContainer(39, player.getInventory(), tile);
        player.containerMenu = menu;
        int slot = java.util.stream.IntStream.range(0, menu.slots.size()).filter(i -> menu.getSlot(i)
                instanceof mekanism.common.inventory.container.slot.InventoryContainerSlot inventory && inventory.getInventorySlot() == media)
                .findFirst().orElseThrow();
        for (var click : net.minecraft.world.inventory.ClickType.values()) {
            if (click == net.minecraft.world.inventory.ClickType.PICKUP_ALL) menu.setCarried(new ItemStack(Items.WITHER_ROSE));
            else menu.setCarried(ItemStack.EMPTY);
            menu.clicked(slot, 0, click, player);
            helper.assertTrue(media.getCount() == 64, "A reserved count was removed by " + click);
        }
        menu.clicked(slot, 40, net.minecraft.world.inventory.ClickType.SWAP, player);
        helper.assertTrue(media.getCount() == 64 && media.extractItem(64, mekanism.api.Action.EXECUTE, mekanism.api.AutomationType.EXTERNAL).isEmpty(),
                "Offhand swapping or external extraction bypassed reservations");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 100)
    public static void factoryWorkerButtonsRejectStalePages(GameTestHelper helper) {
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(helper.getLevel());
        var oldMenu = player.containerMenu;
        var oldPosition = player.position();
        try {
            for (var profile : List.of("conversion", "assembly")) {
                for (var tier : List.of("absolute", "supreme", "cosmic", "infinite")) {
                    String id = tier + "_universal_" + profile + "_factory";
                    var block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, id));
                    if (block.isEmpty()) continue; // Higher factory tiers are optional.
                    helper.setBlock(POS, block.get());
                    UniversalFactoryBlockEntity tile = helper.getBlockEntity(POS);
                    var menu = new UniversalFactoryContainer(38, player.getInventory(), tile);
                    player.containerMenu = menu;
                    var position = tile.getBlockPos();
                    player.setPos(position.getX() + 0.5, position.getY() + 1.5, position.getZ() + 0.5);
                    int firstLastPage = UniversalFactoryLayout.PAGE_SIZE;
                    int last = tile.laneCount() - 1;
                    int laneButton = UniversalFactoryContainer.LANE_BUTTON;
                    for (int repeat = 0; repeat < 4; repeat++) {
                        helper.assertTrue(menu.clickMenuButton(player, UniversalFactoryContainer.NEXT_PAGE)
                                        && menu.selectedLane() == firstLastPage, id + " did not reach the last page");
                        helper.assertTrue(!menu.clickMenuButton(player, laneButton + 2)
                                        && !menu.clickMenuButton(player, laneButton + last + 1)
                                        && menu.selectedLane() == firstLastPage, id + " accepted an old or empty worker button");
                        helper.assertTrue(menu.clickMenuButton(player, laneButton + last)
                                        && menu.selectedLane() == last, id + " did not select its last worker");
                        helper.assertTrue(menu.clickMenuButton(player, UniversalFactoryContainer.PREVIOUS_PAGE)
                                        && !menu.clickMenuButton(player, laneButton + last)
                                        && menu.selectedLane() == 0, id + " accepted a delayed click from the last page");
                    }
                }
            }
        } finally {
            player.containerMenu = oldMenu;
            player.setPos(oldPosition.x, oldPosition.y, oldPosition.z);
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void goetyFixedRecipesUseUniversalSettlement(GameTestHelper helper) {
        var level = helper.getLevel();
        if (!com.example.mekanismmagic.integration.ModCompatibility.goetyIntegrationEnabled()) {
            helper.assertTrue(UniversalProcessRecipe.all(level).stream()
                    .noneMatch(recipe -> recipe.id().getNamespace().equals("goety")), "Goety imports leaked without Goety");
            helper.succeed();
            return;
        }
        var sharedInput = place(helper, UniversalMachineProfile.CONVERSION);
        var focusId = ResourceLocation.parse("goety:empty_focus_burner");
        var focus = UniversalProcessRecipe.find(level, focusId).orElseThrow();
        sharedInput.insertResource(UniversalMagicResources.COMMON, 2000, false);
        feedThroughSide(helper, sharedInput, new ItemStack(Items.AMETHYST_SHARD));
        tick(sharedInput, 5);
        var choices = sharedInput.recipeSelection().options();
        helper.assertTrue(!sharedInput.hasPaidTask() && input(sharedInput, 0).getCount() == 1
                        && choices.stream().anyMatch(choice -> choice.recipe().equals(AMETHYST)),
                "The shared amethyst input started before the player chose Ars or Goety");
        var focusOption = choices.stream().filter(choice -> choice.recipe().equals(focusId)).findFirst().orElseThrow();
        helper.assertTrue(sharedInput.handleRecipeButton(UniversalRecipeSelection.button(0, focusOption.token(), false)),
                "Could not choose the Goety branch for this batch");
        untilOutput(helper, sharedInput, focus.result().getCount());
        helper.assertTrue(ItemStack.matches(output(sharedInput).getStack(), focus.result())
                && sharedInput.getResource(UniversalMagicResources.COMMON) == 2000 - focus.magic(),
                "The selected Goety branch did not settle once");

        var curseId = ResourceLocation.parse("goety:corpse_blossom_burner");
        var curse = UniversalProcessRecipe.find(level, curseId).orElseThrow();
        var converter = place(helper, UniversalMachineProfile.CONVERSION);
        helper.assertTrue(converter.lockFromCatalog(curseId, curse.branch()), "Infusion cannot be locked from the catalog");
        converter.insertResource(UniversalMagicResources.COMMON, curse.magic(), false);
        feedThroughSide(helper, converter, new ItemStack(Items.SPORE_BLOSSOM));
        untilOutput(helper, converter, curse.result().getCount());
        helper.assertTrue(ItemStack.matches(output(converter).getStack(), curse.result())
                && converter.getResource(UniversalMagicResources.COMMON) == 0, "Infusion lost its native result or Common Magic cost");

        var brazierId = ResourceLocation.parse("goety:echo_shard");
        var brazier = UniversalProcessRecipe.find(level, brazierId).orElseThrow();
        var assembly = place(helper, UniversalMachineProfile.ASSEMBLY);
        helper.assertTrue(brazier.magic() == 250 && assembly.lockFromCatalog(brazierId, brazier.branch()), "Wrong brazier cost or profile");
        assembly.insertResource(UniversalMagicResources.COMMON, brazier.magic(), false);
        feedThroughSide(helper, assembly, new ItemStack(Items.AMETHYST_SHARD));
        feedThroughSide(helper, assembly, new ItemStack(Items.SCULK_SENSOR));
        feedThroughSide(helper, assembly, new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("goety:grave_dust"))));
        untilOutput(helper, assembly, 1);
        helper.assertTrue(output(assembly).getStack().is(Items.ECHO_SHARD)
                && assembly.getResource(UniversalMagicResources.COMMON) == 0, "The brazier did not use common settlement");

        var cauldronId = ResourceLocation.parse("goety:cauldron/candle");
        var cauldron = UniversalProcessRecipe.find(level, cauldronId).orElseThrow();
        var pot = place(helper, UniversalMachineProfile.ASSEMBLY);
        var display = UniversalRecipeCatalog.read(level).stream().filter(row -> row.id().equals(cauldronId)).findFirst().orElseThrow();
        helper.assertTrue(display.fluidInputs().size() == 1 && display.fluidInputs().getFirst().getAmount() == 1000
                && pot.lockFromCatalog(cauldronId, cauldron.branch()), "Water is missing from JEI data or lock intake");
        int count = cauldron.result().getCount();
        var honeycomb = appeng.api.stacks.AEItemKey.of(Items.HONEYCOMB);
        var string = appeng.api.stacks.AEItemKey.of(Items.STRING);
        var water = appeng.api.stacks.AEFluidKey.of(net.minecraft.world.level.material.Fluids.WATER);
        var candle = appeng.api.stacks.AEItemKey.of(Items.CANDLE);
        pot.insertResource(UniversalMagicResources.COMMON, cauldron.magic(), false);
        var products = List.of(new appeng.api.stacks.GenericStack(candle, count));
        var dryPattern = List.of(new appeng.api.stacks.GenericStack(honeycomb, 2), new appeng.api.stacks.GenericStack(string, count));
        helper.assertTrue(!offerProcessingPattern(pot, dryPattern, products) && input(pot, 0).isEmpty() && !pot.fluids().hasInput(),
                "The dry AE pattern staged cauldron inputs");
        var wetPattern = new ArrayList<>(dryPattern);
        wetPattern.add(new appeng.api.stacks.GenericStack(water, 1000));
        helper.assertTrue(offerProcessingPattern(pot, wetPattern, products)
                && pot.fluids().stack(0).getAmount() == 1000, "AE did not send real tank water for the native recipe");
        tick(pot, 1);
        helper.assertTrue(pot.hasPaidTask() && !pot.fluids().hasInput() && input(pot, 0).isEmpty(),
                "Cauldron ingredients and water were not paid together");
        pot.loadWithComponents(pot.saveWithoutMetadata(level.registryAccess()), level.registryAccess());
        untilOutput(helper, pot, count);
        tick(pot, 2);
        helper.assertTrue(ItemStack.matches(output(pot).getStack(), cauldron.result())
                && pot.getResource(UniversalMagicResources.COMMON) == 0, "Restored Goety work did not settle exactly once");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void goetyStewOrdersDeliverThreeSeparateNativeServingsAfterReload(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.goetyIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var water = appeng.api.stacks.AEFluidKey.of(net.minecraft.world.level.material.Fluids.WATER);
        for (var name : List.of("mushroom_stew", "suspicious_stew")) {
            var id = ResourceLocation.parse("goety:cauldron/" + name);
            var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
            var tile = place(helper, UniversalMachineProfile.ASSEMBLY);
            helper.assertTrue(recipe.fluids().getFirst().stock().getAmount() == 1_000
                            && recipe.result().getCount() == 3 && tile.lockFromCatalog(id, recipe.branch()),
                    "The full native serving batch is missing from the catalog: " + id);
            var red = new ItemStack(Items.RED_MUSHROOM);
            var brown = new ItemStack(Items.BROWN_MUSHROOM);
            var offered = new ArrayList<>(List.of(aeStack(red), aeStack(brown), aeStack(new ItemStack(Items.BOWL, 3)),
                    new appeng.api.stacks.GenericStack(water, 1_000)));
            var result = recipe.result().copyWithCount(1);
            if (result.is(Items.SUSPICIOUS_STEW)) {
                var flower = new ItemStack(Items.DANDELION);
                offered.add(aeStack(flower));
                result.set(DataComponents.SUSPICIOUS_STEW_EFFECTS,
                        ((net.minecraft.world.level.block.FlowerBlock) Blocks.DANDELION).getSuspiciousEffects());
                helper.assertTrue(!offerProcessingPattern(tile, offered, List.of(aeStack(new ItemStack(Items.SUSPICIOUS_STEW, 3))))
                                && !tile.fluids().hasInput(),
                        "A plain stew pattern took the flower, bowls or water");
            }
            var output = result.copyWithCount(3);
            helper.assertTrue(offerProcessingPattern(tile, offered, List.of(aeStack(output))),
                    "AE rejected the exact cauldron batch: " + id);
            tile.insertResource(UniversalMagicResources.COMMON, recipe.magic(), false);
            if (result.is(Items.SUSPICIOUS_STEW)) {
                var flowerSlot = tile.mekanismMagicPatternInputs().stream().filter(slot -> slot.getStack().is(Items.DANDELION))
                        .findFirst().orElseThrow();
                var originalFlower = flowerSlot.getStack().copy();
                flowerSlot.setStack(new ItemStack(Items.POPPY));
                tick(tile, 2);
                helper.assertTrue(!tile.hasPaidTask() && tile.fluids().hasInput() && tile.orderSelection().hasExactOrder(),
                        "Changing the flower spent an already assigned AE order");
                flowerSlot.setStack(originalFlower);
            }
            startPaidProcess(helper, tile, id);
            var task = savedPaidProcess(helper, tile);
            helper.assertTrue(ItemStack.matches(task.output(), output) && !tile.fluids().hasInput(),
                    "The paid snapshot lost a serving, changed the flower effect or skipped water: " + id);
            var registries = level.registryAccess();
            tile.loadWithComponents(tile.saveWithoutMetadata(registries), registries);
            tick(tile, task.ticks() + 3);
            int served = 0;
            for (var slot : tile.mekanismMagicPatternOutputs()) {
                if (slot.isEmpty()) continue;
                helper.assertTrue(ItemStack.matches(slot.getStack(), result), "An unstackable serving was merged or changed");
                served++;
            }
            helper.assertTrue(served == 3 && !tile.hasPaidTask(), "The loaded batch did not deliver all three servings: " + id);
            helper.setBlock(POS, UniversalFactoryRegistries.basicBlock(UniversalMachineProfile.ASSEMBLY).get());
            var factory = (UniversalFactoryBlockEntity) helper.getBlockEntity(POS);
            helper.assertTrue(offerProcessingPattern(factory, offered, List.of(aeStack(output))),
                    "The factory failed to admit the same native cauldron order");
            factory.insertResource(UniversalMagicResources.COMMON, recipe.magic(), false);
            factory.getNativeEnergyContainer().setEnergy(factory.getNativeEnergyContainer().getMaxEnergy());
            for (int tick = 0; tick <= recipe.duration() + 2; tick++) factory.onUpdateServer();
            helper.assertTrue(factory.sharedOutputs().stream().filter(slot -> ItemStack.matches(slot.getStack(), result)).count() == 3,
                    "The factory did not deliver the full native portion count");
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void goetyGrimAndPulverizationKeepTheirNativeMedia(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.goetyIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var grimId = ResourceLocation.parse("goety:crypt_stone");
        var grimRecipe = UniversalProcessRecipe.find(level, grimId).orElseThrow();
        var grim = place(helper, UniversalMachineProfile.CONVERSION);
        helper.assertTrue(grim.lockFromCatalog(grimId, grimRecipe.branch()) && grimRecipe.media().size() == 1,
                "The Grim recipe is missing its reusable medium");
        grim.insertResource(UniversalMagicResources.COMMON, grimRecipe.magic(), false);
        var medium = grim.getLogicalSlot(UniversalMediaRef.DEDICATED[0]);
        feedThroughSide(helper, grim, new ItemStack(Items.OBSIDIAN));
        medium.setStack(new ItemStack(com.Polarice3.Goety.common.blocks.ModBlocks.CURSED_INFUSER.get()));
        tick(grim, 5);
        helper.assertTrue(!grim.hasPaidTask() && input(grim, 0).getCount() == 1
                        && grim.getResource(UniversalMagicResources.COMMON) == grimRecipe.magic(),
                "A regular infuser qualified for Grim processing or caused an early debit");
        ItemStack core = new ItemStack(com.Polarice3.Goety.common.blocks.ModBlocks.GRIM_INFUSER.get());
        medium.setStack(core.copy());
        untilOutput(helper, grim, grimRecipe.result().getCount());
        helper.assertTrue(ItemStack.matches(output(grim).getStack(), grimRecipe.result())
                        && ItemStack.matches(medium.getStack(), core), "Grim processing consumed the medium or produced the wrong item");

        var pulverizeId = ResourceLocation.parse("goety:pulverize/amethyst_shard_pulverize");
        var pulverize = UniversalProcessRecipe.find(level, pulverizeId).orElseThrow();
        var converter = place(helper, UniversalMachineProfile.CONVERSION);
        helper.assertTrue(converter.lockFromCatalog(pulverizeId, pulverize.branch()), "Pure item pulverization is not lockable");
        var sample = new ItemStack(Items.AMETHYST_BLOCK);
        sample.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal("Preserve me"));
        helper.assertTrue(!pulverize.matchesExactInputs(List.of(sample), List.of()),
                "Fixed pulverization accepted a block carrying custom components");
        converter.insertResource(UniversalMagicResources.COMMON, pulverize.magic(), false);
        ItemStack focus = new ItemStack(com.Polarice3.Goety.common.items.ModItems.PULVERIZE_FOCUS.get());
        converter.getLogicalSlot(UniversalMediaRef.DEDICATED[0]).setStack(focus.copy());
        feedThroughSide(helper, converter, new ItemStack(Items.AMETHYST_BLOCK));
        untilOutput(helper, converter, 4);
        helper.assertTrue(output(converter).getStack().is(Items.AMETHYST_SHARD)
                        && ItemStack.matches(converter.getLogicalSlot(UniversalMediaRef.DEDICATED[0]).getStack(), focus),
                "The pulverization did not use a real reusable focus");
        var transform = UniversalProcessRecipe.find(level, ResourceLocation.parse("goety:pulverize/andesite_pulverize")).orElseThrow();
        helper.assertTrue(transform.result().is(Items.ANDESITE), "A native block conversion did not project to a block item");
        var dualId = ResourceLocation.parse("mekanism_magic:stage4_goety_dual");
        var dual = UniversalProcessRecipe.find(level, dualId).orElseThrow();
        var dualTile = place(helper, UniversalMachineProfile.CONVERSION);
        helper.assertTrue(dualTile.lockFromCatalog(dualId, dual.branch()), "Dual output is missing from the universal catalog");
        dualTile.insertResource(UniversalMagicResources.COMMON, dual.magic(), false);
        dualTile.getLogicalSlot(UniversalMediaRef.DEDICATED[0]).setStack(focus.copy());
        feedThroughSide(helper, dualTile, new ItemStack(Items.POLISHED_ANDESITE));
        tick(dualTile, 1);
        helper.assertTrue(dualTile.hasPaidTask(), "Dual output did not start");
        dualTile.loadWithComponents(dualTile.saveWithoutMetadata(level.registryAccess()), level.registryAccess());
        untilOutput(helper, dualTile, 1);
        helper.assertTrue(output(dualTile).getStack().is(Items.ANDESITE)
                        && dualTile.getLogicalSlot(UniversalMagicMachineBlockEntity.RETURN_SLOT).getStack().is(Items.FLINT)
                        && dualTile.getLogicalSlot(UniversalMagicMachineBlockEntity.RETURN_SLOT).getCount() == 2,
                "Reloaded pulverization dropped one of the two native products");

        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void goetyRitualsProduceItemsBeforePlayerRelease(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.goetyIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var moduleId = ResourceLocation.parse("mekanism_magic:dark_ritual_structure/animation");
        var animation = finishGoetyProcess(helper, moduleId, UniversalMachineProfile.ASSEMBLY, ItemStack.EMPTY);
        var profile = com.example.mekanismmagic.integration.goety.DarkRitualStructureModules.Profile.ANIMATION;
        helper.assertTrue(com.example.mekanismmagic.integration.goety.DarkRitualStructureModules.profile(animation).orElseThrow() == profile,
                "The assembly machine did not produce a paid Animation module");
        var crafted = finishGoetyProcess(helper, ResourceLocation.parse("goety:animation_core"), UniversalMachineProfile.RITUAL, animation);
        helper.assertTrue(crafted.is(BuiltInRegistries.ITEM.get(ResourceLocation.parse("goety:animation_core"))) && crafted.getCount() == 2,
                "The fixed item ritual did not preserve its native result count");

        var forgeModule = finishGoetyProcess(helper, ResourceLocation.parse("mekanism_magic:dark_ritual_structure/forge"),
                UniversalMachineProfile.ASSEMBLY, ItemStack.EMPTY);
        var forgeId = ResourceLocation.parse("goety:black_crystal");
        var forge = UniversalProcessRecipe.find(level, forgeId).orElseThrow();
        var furnace = place(helper, UniversalMachineProfile.RITUAL);
        helper.assertTrue(furnace.lockFromCatalog(forgeId, forge.branch()) && forge.fluids().size() == 1
                && forge.fluids().getFirst().consumeChance() == 0, "The Forge ritual lost its retained lava requirement");
        furnace.insertResource(UniversalMagicResources.COMMON, forge.magic(), false);
        furnace.getLogicalSlot(UniversalMediaRef.DEDICATED[0]).setStack(forgeModule);
        for (var part : forge.items()) {
            feedThroughSide(helper, furnace, part.ingredient().getItems()[0].copyWithCount(part.count()));
        }
        tick(furnace, 4);
        helper.assertTrue(!furnace.hasPaidTask(), "A dry Forge ritual started");
        var liquidPort = furnace.fluids().port(true, false);
        var execute = net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
        helper.assertTrue(liquidPort.fill(forge.fluids().getFirst().stock().copy(), execute) == 1000,
                "The native environment fluid was rejected");
        untilOutput(helper, furnace, forge.result().getCount());
        helper.assertTrue(furnace.fluids().stack(0).getAmount() == 1000 && ItemStack.matches(output(furnace).getStack(), forge.result()),
                "The Forge ritual did not release its reserved lava");

        helper.assertTrue(UniversalProcessRecipe.find(level, ResourceLocation.parse("goety:summon_apostle")).isEmpty()
                && UniversalProcessRecipe.find(level, ResourceLocation.parse("goety:convert_polar_bear_to_polar_bear_servant")).isEmpty(),
                "A native boss or world conversion leaked into the fixed item path");
        var summon = ResourceLocation.parse("goety:thrall/summon_black_wolf_thrall");
        var overgrown = finishGoetyProcess(helper, ResourceLocation.parse("mekanism_magic:dark_ritual_structure/overgrown"),
                UniversalMachineProfile.ASSEMBLY, ItemStack.EMPTY);
        var location = helper.absolutePos(POS.offset(-2, 3, 2));
        var range = new net.minecraft.world.phys.AABB(location).inflate(6);
        Class<com.Polarice3.Goety.common.entities.ally.BlackWolf> wolfType = com.Polarice3.Goety.common.entities.ally.BlackWolf.class;
        int before = level.getEntitiesOfClass(wolfType, range).size();
        var imprint = finishGoetyProcess(helper, summon, UniversalMachineProfile.RITUAL, overgrown);
        helper.assertTrue(imprint.is(MekanismMagic.RITUAL_SPAWN_EGG.get()) && level.getEntitiesOfClass(wolfType, range).size() == before,
                "The machine created a world entity instead of a consumable imprint");

        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(level);
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        var oldHand = player.getItemInHand(hand);
        boolean oldCreative = player.getAbilities().instabuild;
        try {
            player.getAbilities().instabuild = false;
            player.setItemInHand(hand, imprint);
            level.setBlockAndUpdate(location, Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(location.above(), Blocks.STONE.defaultBlockState());
            var hit = new net.minecraft.world.phys.BlockHitResult(location.getCenter(), Direction.UP, location, false);
            var context = new net.minecraft.world.item.context.UseOnContext(player, hand, hit);
            helper.assertTrue(!imprint.useOn(context).consumesAction() && imprint.getCount() == 1,
                    "A blocked position consumed the paid imprint");
            level.setBlockAndUpdate(location.above(), Blocks.AIR.defaultBlockState());
            var forged = imprint.copy();
            var fakeTarget = new net.minecraft.nbt.CompoundTag();
            fakeTarget.putString("id", "goety:winter_wolf");
            forged.set(net.minecraft.core.component.DataComponents.ENTITY_DATA, net.minecraft.world.item.component.CustomData.of(fakeTarget));
            player.setItemInHand(hand, forged);
            var forgedContext = new net.minecraft.world.item.context.UseOnContext(player, hand, hit);
            helper.assertTrue(!forged.useOn(forgedContext).consumesAction() && forged.getCount() == 1,
                    "An imprint was allowed to release an entity other than the one paid for");
            player.setItemInHand(hand, imprint);

            helper.assertTrue(imprint.useOn(context).consumesAction() && imprint.isEmpty(), "A valid click did not consume the imprint");
            var wolves = level.getEntitiesOfClass(wolfType, range);
            helper.assertTrue(wolves.size() == before + 1 && wolves.stream().anyMatch(wolf -> player.getUUID().equals(wolf.getOwnerId())),
                    "The release did not assign a single Goety servant to the actual player");
        } finally {
            player.setItemInHand(hand, oldHand);
            player.getAbilities().instabuild = oldCreative;
        }
        helper.succeed();
    }

    private static ItemStack finishGoetyProcess(GameTestHelper helper, ResourceLocation id,
                                                  UniversalMachineProfile profile, ItemStack medium) {
        var recipe = UniversalProcessRecipe.find(helper.getLevel(), id).orElseThrow();
        var tile = place(helper, profile);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()), "Could not lock native Goety process " + id);
        tile.insertResource(UniversalMagicResources.COMMON, recipe.magic(), false);
        for (var need : recipe.items()) {
            feedThroughSide(helper, tile, need.ingredient().getItems()[0].copyWithCount(need.count()));
        }
        var slot = tile.getLogicalSlot(UniversalMediaRef.DEDICATED[0]);
        if (!medium.isEmpty()) {
            tick(tile, 4);
            helper.assertTrue(!tile.hasPaidTask() && tile.getResource(UniversalMagicResources.COMMON) == recipe.magic(),
                    "Structure-bound ritual started with no paid module");
            slot.setStack(medium.copy());
        }
        untilOutput(helper, tile, recipe.result().getCount());
        helper.assertTrue(tile.getResource(UniversalMagicResources.COMMON) == 0 && ItemStack.matches(slot.getStack(), medium),
                "Processing paid a different fee or consumed the reusable module");
        return output(tile).getStack().copy();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void nativeResourceRoutesMoveRealStarlightAndTotems(GameTestHelper helper) {
        helper.setBlock(POS, UniversalProductionRegistries.RESOURCE_BLOCK.get());
        var tile = (UniversalMagicResourceBlockEntity) helper.getBlockEntity(POS);
        fillEnergyForResources(tile);
        var common = UniversalMagicResources.COMMON;
        if (com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) {
            var starlight = UniversalMagicResources.STARLIGHT;
            selectExchange(helper, tile, common, starlight);
            tile.insertResource(common, 1000, false);
            for (int i = 0; i < 45; i++) tile.onUpdateServer();
            var fluid = tile.legacyStarlightRecovery();
            var execute = net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
            var drained = fluid.drain(1000, execute);
            helper.assertTrue(drained.getAmount() == 1000 && tile.getResource(common) == 0
                    && drained.getFluid() == hellfirepvp.astralsorcery.common.lib.FluidsAS.LIQUID_STARLIGHT.getSource().get(),
                    "Common Magic did not produce real liquid starlight");
            selectExchange(helper, tile, starlight, common);
            helper.assertTrue(fluid.fill(drained, execute) == 1000 && fluid.drain(1000, execute).isEmpty(),
                    "The reverse route did not accept or hold real starlight");
            for (int i = 0; i < 45; i++) tile.onUpdateServer();
            helper.assertTrue(tile.getResource(common) == 1000 && tile.getLegacyStarlightStored() == 0,
                    "The starlight round trip lost or duplicated a unit");
        }
        if (com.example.mekanismmagic.integration.ModCompatibility.goetyIntegrationEnabled()) {
            var souls = UniversalMagicResources.GOETY_SOUL;
            var totem = BuiltInRegistries.ITEM.stream().map(ItemStack::new)
                    .filter(stack -> UniversalGoetyTotem.capacity(stack) >= 2).findFirst().orElseThrow();
            totem = UniversalGoetyTotem.withSouls(totem, 0);
            totem.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal("Paid test totem"));
            selectExchange(helper, tile, common, souls);
            tile.extractResource(common, 2_000_000, false);
            int before = tile.getResource(common);
            int expected = Math.min(1000, UniversalGoetyTotem.capacity(totem));
            if (before == 0) tile.insertResource(common, expected, false);
            else expected = Math.min(expected, before);
            var input = tile.getLogicalSlot(0);
            input.setStack(totem.copy());
            for (int i = 0; i < 45; i++) tile.onUpdateServer();
            var out = tile.getLogicalSlot(NativeMagicMachineBlockEntity.OUTPUT_SLOT);
            helper.assertTrue(input.isEmpty() && UniversalGoetyTotem.stored(out.getStack()) == expected
                    && ItemStack.matches(out.getStack(), UniversalGoetyTotem.withSouls(totem, expected)),
                    "Charging did not return the actual named totem and its original components");
            var charged = out.getStack().copy();
            out.setEmpty();
            selectExchange(helper, tile, souls, common);
            int commonBefore = tile.getResource(common);
            input.setStack(charged);
            for (int i = 0; i < 45; i++) tile.onUpdateServer();
            helper.assertTrue(input.isEmpty() && UniversalGoetyTotem.stored(out.getStack()) == 0
                    && tile.getResource(common) == commonBefore + expected, "Discharge was not a real item-to-magic exchange");
        }
        helper.succeed();
    }

    private static void fillEnergyForResources(UniversalMagicResourceBlockEntity tile) {
        tile.getNativeEnergyContainer().setEnergy(tile.getNativeEnergyContainer().getMaxEnergy());
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void astralFixedAltarUsesANativeTierItem(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var altar = UniversalProcessRecipe.all(level).stream().filter(holder -> holder.id().getNamespace().equals("astralsorcery")
                && holder.id().getPath().startsWith("altar/") && holder.value().fluids().isEmpty()
                && holder.value().items().size() >= 1 && holder.value().items().size() <= 4 && holder.value().requiresEnvironment()).findFirst().orElseThrow();
        var terminal = place(helper, UniversalMachineProfile.RITUAL);
        var recipe = altar.value();
        helper.assertTrue(recipe.media().size() == 1 && terminal.lockFromCatalog(altar.id(), recipe.branch()),
                "Astral altar is missing the tier or common catalog");
        for (var part : recipe.items()) feedThroughSide(helper, terminal,
                part.ingredient().getItems()[0].copyWithCount(part.count()));
        terminal.insertResource(UniversalMagicResources.COMMON, recipe.magic(), false);
        tick(terminal, 5);
        helper.assertTrue(!terminal.hasPaidTask() && terminal.getResource(UniversalMagicResources.COMMON) == recipe.magic(),
                "Astral crafting bypassed the reusable tier item");
        var medium = recipe.media().getFirst().ingredient().getItems()[0].copy();
        terminal.getLogicalSlot(UniversalMediaRef.DEDICATED[0]).setStack(medium.copy());
        tick(terminal, 5);
        helper.assertTrue(!terminal.hasPaidTask(), "A night-only altar started without its environment upgrade");
        terminal.getComponent().addUpgrades(com.example.mekanismmagic.upgrade.MagicUpgrades.environment(), 1);
        untilOutput(helper, terminal, recipe.result().getCount());
        helper.assertTrue(ItemStack.matches(output(terminal).getStack(), recipe.result())
                        && ItemStack.matches(terminal.getLogicalSlot(UniversalMediaRef.DEDICATED[0]).getStack(), medium),
                "Astral altar changed its output or consumed the tier item");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void astralGridLiquidsCanBePaidThroughTheAeTank(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        for (var name : List.of("infuser", "illumination_powder", "cave_illuminator", "enchantment_amulet_reroll")) {
            var id = ResourceLocation.parse("astralsorcery:altar/" + name);
            var recipe = UniversalProcessRecipe.find(level, id).orElseThrow(() -> new AssertionError("Missing fluid-grid recipe: " + id));
            helper.assertTrue(recipe.supportsFixedPattern() && recipe.fluids().size() == 1
                    && recipe.fluids().getFirst().stock().getAmount() == 1000, "The native fluid role was not projected: " + id);
        }
        var id = ResourceLocation.parse("astralsorcery:altar/illumination_powder");
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.RITUAL);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()), "Cannot lock the native liquid recipe");
        input(tile, UniversalMediaRef.DEDICATED[0]).setStack(recipe.media().getFirst().ingredient().getItems()[0]);
        tile.getComponent().addUpgrades(com.example.mekanismmagic.upgrade.MagicUpgrades.environment(), 1);
        var offered = new ArrayList<>(natureOrderParts(recipe).stream().map(UniversalPrototypeGameTests::aeStack).toList());
        var liquid = recipe.fluids().getFirst().stock();
        var promised = List.of(aeStack(recipe.result()));
        offered.add(new appeng.api.stacks.GenericStack(appeng.api.stacks.AEFluidKey.of(liquid), 999));
        helper.assertFalse(offerProcessingPattern(tile, offered, promised), "AE admitted less than the native grid's fluid requirement");
        offered.set(offered.size() - 1, new appeng.api.stacks.GenericStack(appeng.api.stacks.AEFluidKey.of(liquid), 1000));
        helper.assertTrue(offerProcessingPattern(tile, offered, promised), "AE failed to dispatch the liquid-grid ritual");
        tile.insertResource(UniversalMagicResources.COMMON, recipe.magic(), false);
        startPaidProcess(helper, tile, id);
        helper.assertTrue(savedPaidProcess(helper, tile).fluid().paid().getFirst().getAmount() == 1000,
                "The job did not pay one bucket of native liquid");
        untilOutput(helper, tile, recipe.result().getCount());
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), recipe.result()), "Grid fluid changed the native result");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void astralOriginalAltarsUpgradeInInventoryWithTheirNativeFluidCost(GameTestHelper helper) {
        var level = helper.getLevel();
        if (!com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var previous = new ItemStack(hellfirepvp.astralsorcery.common.lib.BlocksAS.ALTAR_ILLUMINATION.get());
        for (var stage : List.of("resonance", "luminance")) {
            var id = ResourceLocation.parse("mekanism_magic:astral_altar_upgrade/" + stage);
            var recipe = UniversalProcessRecipe.find(level, id).orElseThrow(() -> new AssertionError("Missing " + id));
            int fluidAmount = stage.equals("resonance") ? 1_000 : 3_000;
            var altarMaterial = recipe.items().getFirst();
            helper.assertTrue(altarMaterial.count() == 1 && altarMaterial.ingredient().test(previous)
                            && !altarMaterial.ingredient().test(recipe.result()) && recipe.requiresEnvironment()
                            && recipe.fluids().getFirst().stock().getAmount() == fluidAmount,
                    "The altar upgrade lost the preceding rank, nighttime or native liquid: " + id);
            var tile = place(helper, UniversalMachineProfile.RITUAL);
            helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()), "The real altar upgrade is not lockable");
            tile.getComponent().addUpgrades(com.example.mekanismmagic.upgrade.MagicUpgrades.environment(), 1);
            var materials = natureOrderParts(recipe);
            var offered = new ArrayList<>(materials.stream().map(UniversalPrototypeGameTests::aeStack).toList());
            var promised = List.of(aeStack(recipe.result()));
            helper.assertTrue(!offerProcessingPattern(tile, offered, promised) && input(tile, 0).isEmpty(),
                    "An AE order paid no star liquid");
            var liquid = recipe.fluids().getFirst().stock();
            offered.add(new appeng.api.stacks.GenericStack(appeng.api.stacks.AEFluidKey.of(liquid), liquid.getAmount()));
            helper.assertTrue(offerProcessingPattern(tile, offered, promised), "The actual altar recipe was rejected by AE");
            tile.insertResource(UniversalMagicResources.COMMON, recipe.magic(), false);
            startPaidProcess(helper, tile, id);
            var paid = savedPaidProcess(helper, tile);
            helper.assertTrue(paid.fluid().paid().stream().mapToInt(net.neoforged.neoforge.fluids.FluidStack::getAmount).sum() == fluidAmount,
                    "Altar upgrade changed the liquid debit");
            untilOutput(helper, tile, 1);
            previous = output(tile).getStack().copy();
            helper.assertTrue(ItemStack.matches(previous, recipe.result()), "Upgrade did not return the original higher-tier altar");
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void astralRadianceUpgradeRequiresARealFocusAndSettlesItsCrystalOnce(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var id = ResourceLocation.parse("mekanism_magic:astral_altar_upgrade/radiance");
        var recipe = UniversalProcessRecipe.find(helper.getLevel(), id).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.RITUAL);
        helper.assertTrue(recipe.media().size() == 2 && recipe.magic() == 1000 && tile.lockFromCatalog(id, recipe.branch()),
                "Radiance lost its typed physical media or the native lumen budget");
        var materials = natureOrderParts(recipe);
        var offered = new ArrayList<>(materials.stream().map(UniversalPrototypeGameTests::aeStack).toList());
        for (var need : recipe.fluids()) {
            var liquid = need.stock();
            offered.add(new appeng.api.stacks.GenericStack(appeng.api.stacks.AEFluidKey.of(liquid), liquid.getAmount()));
        }
        var promised = List.of(aeStack(recipe.result()));
        var crystal = input(tile, UniversalMediaRef.DEDICATED[0]);
        var focus = input(tile, UniversalMediaRef.DEDICATED[1]);
        crystal.setStack(recipe.media().getFirst().ingredient().getItems()[0]);
        tile.getComponent().addUpgrades(com.example.mekanismmagic.upgrade.MagicUpgrades.environment(), 1);
        helper.assertFalse(offerProcessingPattern(tile, offered, promised), "Radiance admitted an order without a focused source");
        var owned = recipe.media().get(1).ingredient().getItems()[0].copy();
        focus.setStack(owned.copy());
        helper.assertFalse(offerProcessingPattern(tile, offered, promised), "An empty crystal authenticated the AE order");
        owned.set(DataComponentsAS.CRYSTAL_ATTRIBUTES, CrystalAttributesComponent.empty(10, 20)
                .setAttributeTier(CrystalPropertiesAS.PURITY, 2));
        focus.setStack(owned.copy());
        helper.assertTrue(offerProcessingPattern(tile, offered, promised), "AE rejected the virtual altar with both real media");
        tile.insertResource(UniversalMagicResources.COMMON, recipe.magic(), false);
        startPaidProcess(helper, tile, id);
        var paid = savedPaidProcess(helper, tile);
        helper.assertTrue(paid.mediaChanges().size() == 1 && paid.mediaChanges().getFirst().after().isEmpty(),
                "The paid upgrade lost its guaranteed crystal shatter");
        untilOutput(helper, tile, 1);
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), recipe.result())
                        && crystal.isEmpty() && ItemStack.matches(focus.getStack(), owned),
                "The highest altar failed to settle its exact physical media");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void craftedChickenEggFeedsARealOccultismSacrifice(GameTestHelper helper) throws ReflectiveOperationException {
        var level = helper.getLevel();
        var id = ResourceLocation.parse("mekanism_magic:sacrifice_egg/chicken");
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
        var eggs = UniversalProcessRecipe.all(level).stream()
                .filter(holder -> holder.id().getNamespace().equals("mekanism_magic") && holder.id().getPath().startsWith("sacrifice_egg/")).toList();
        helper.assertTrue(eggs.size() == 26 && eggs.stream().allMatch(holder -> holder.value().result().getItem() instanceof net.minecraft.world.item.SpawnEggItem
                        && holder.value().result().getCount() == 1 && holder.value().supportsFixedPattern()),
                "A sacrifice production entry failed to load as a fixed, real spawn egg");
        var entityTypes = eggs.stream().map(holder -> holder.value().result())
                .map(stack -> ((net.minecraft.world.item.SpawnEggItem) stack.getItem()).getType(stack)).toList();
        var nativeType = BuiltInRegistries.RECIPE_TYPE.getOptional(ResourceLocation.parse("occultism:ritual")).orElseThrow();
        int sacrificeRecipes = 0;
        for (var holder : level.getRecipeManager().getRecipes()) {
            // The prototype suite keeps Occultism on the optional runtime classpath.
            var nativeRitual = holder.value();
            if (nativeRitual.getType() != nativeType) continue;
            if (!Boolean.TRUE.equals(nativeRitual.getClass().getMethod("requiresSacrifice").invoke(nativeRitual))) continue;
            var key = (net.minecraft.tags.TagKey<?>) nativeRitual.getClass().getMethod("getEntityToSacrifice").invoke(nativeRitual);
            var tag = key.cast(net.minecraft.core.registries.Registries.ENTITY_TYPE).orElseThrow();
            helper.assertTrue(entityTypes.stream().anyMatch(entity -> entity.is(tag)),
                    "No craftable egg matches the native sacrifice tag: " + tag.location());
            sacrificeRecipes++;
        }
        helper.assertTrue(sacrificeRecipes > 0, "The native sacrifice audit never checked a recipe");
        var producer = place(helper, UniversalMachineProfile.RITUAL);
        helper.assertTrue(producer.lockFromCatalog(id, recipe.branch())
                        && offerProcessingPattern(producer, natureOrderParts(recipe).stream().map(UniversalPrototypeGameTests::aeStack).toList(),
                                List.of(aeStack(recipe.result()))),
                "The planned chicken egg failed normal AE admission");
        producer.insertResource(UniversalMagicResources.COMMON, recipe.magic(), false);
        startPaidProcess(helper, producer, id);
        untilOutput(helper, producer, 1);
        var egg = output(producer).getStack().copy();
        helper.assertTrue(egg.is(Items.CHICKEN_SPAWN_EGG), "Egg production yielded the wrong entity");

        var idToRun = ResourceLocation.parse("occultism:ritual/possess_unbound_parrot");
        var ritual = com.example.mekanismmagic.integration.occultism.OccultismRecipeBridge.ritualJeiRecipes(level).stream()
                .filter(entry -> entry.recipeId().equals(idToRun)).findFirst().orElseThrow();
        var tile = place(helper, UniversalMachineProfile.RITUAL);
        helper.assertTrue(tile.lockFromCatalog(idToRun, UniversalProcessRecipe.DEFAULT_BRANCH), "The real sacrifice ritual could not be locked");
        input(tile, NativeMagicMachineBlockEntity.RITUAL_SLOT).setStack(ritual.selector().copy());
        input(tile, NativeMagicMachineBlockEntity.ACTIVATION_SLOT)
                .setStack(new ItemStack(occultismItem("book_of_binding_bound_foliot")));
        for (int i = 0; i < ritual.ingredients().size(); i++) {
            input(tile, i).setStack(ritual.ingredients().get(i).getItems()[0].copyWithCount(1));
        }
        var sacrifice = input(tile, NativeMagicMachineBlockEntity.SACRIFICE_SLOT);
        sacrifice.setStack(new ItemStack(Items.COD_SPAWN_EGG));
        tick(tile, 3);
        helper.assertFalse(tile.hasPaidTask(), "The parrot ritual used a mismatched sacrifice");
        sacrifice.setStack(egg.copy());
        startPaidProcess(helper, tile, idToRun);
        helper.assertTrue(sacrifice.isEmpty() && savedPaidProcess(helper, tile).paidItems().stream().anyMatch(stack -> ItemStack.matches(stack, egg)),
                "The ritual did not consume the chicken egg exactly once");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void upgradingStockedWorkstationsPreservesEveryInputAndOutputExactlyOnce(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        for (var profile : List.of(UniversalMachineProfile.CONVERSION, UniversalMachineProfile.ASSEMBLY)) {
            var tile = place(helper, profile);
            var inventory = tile.getInventorySlots(null);
            var inputs = tile.mekanismMagicPatternInputs();
            var outputs = tile.mekanismMagicPatternOutputs();
            if (profile == UniversalMachineProfile.CONVERSION) {
                helper.assertTrue(inputs.size() == 6 && inventory.get(6) == inputs.get(2)
                                && inventory.get(7) == inputs.get(3) && inventory.get(8) == input(tile, UniversalMediaRef.DEDICATED[1])
                                && inventory.get(11) == outputs.get(2) && inventory.get(12) == outputs.get(3)
                                && inventory.get(13) == inputs.get(4) && inventory.get(14) == inputs.get(5),
                        "Converter upgrade moved a saved inventory index");
            }
            for (int i = 0; i < inputs.size(); i++) inputs.get(i).setStack(new ItemStack(Items.STONE, i + 1));
            for (int i = 0; i < outputs.size(); i++) outputs.get(i).setStack(new ItemStack(Items.BRICKS, i + 1));
            tile.loadWithComponents(tile.saveWithoutMetadata(registries), registries);
            var expected = inventory.stream().filter(slot -> !slot.isEmpty()).map(slot -> slot.getStack().copy()).toList();
            helper.assertTrue(expected.size() == inputs.size() + outputs.size(), "Save lost workstation inventory");
            var upgrade = tile.getUpgradeData(registries);
            helper.setBlock(POS, UniversalFactoryRegistries.basicBlock(profile).get());
            var factory = (UniversalFactoryBlockEntity) helper.getBlockEntity(POS);
            factory.parseUpgradeData(registries, upgrade);
            var drop = factory.recoverNormalDrop(new ItemStack(factory.getBlockState().getBlock()));
            helper.assertTrue(drop.size() == expected.size()
                            && expected.stream().allMatch(stack -> drop.stream().filter(item -> ItemStack.matches(stack, item)).count() == 1),
                    "Tier conversion duplicated or lost " + profile + " stock: " + drop);
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 500)
    public static void malumRepairsFitAndChargeEveryRealIngredient(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.malumIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        int checked = 0;
        int largest = 0;
        for (var repair : com.example.mekanismmagic.integration.malum.MalumRecipeCatalog
                .snapshot(level.getRecipeManager(), level.registryAccess()).repairRecipes()) {
            if (repair.examples().isEmpty()) continue;
            var example = repair.examples().getFirst();
            var tile = place(helper, false);
            helper.assertTrue(tile.lockFromCatalog(repair.id(), UniversalProcessRecipe.DEFAULT_BRANCH),
                    "Cannot select " + repair.id());
            var parts = new ArrayList<ItemStack>();
            parts.add(repair.material().examples().getFirst());
            for (var spirit : repair.spirits()) parts.add(spirit.examples().getFirst());
            parts.add(example.input());
            largest = Math.max(largest, parts.size());
            for (var part : parts) feedThroughSide(helper, tile, part);
            tile.insertResource(UniversalMagicResources.COMMON, 1, false);
            tick(tile, 1);
            helper.assertTrue(tile.hasPaidTask() && tile.mekanismMagicPatternInputs().stream().allMatch(IInventorySlot::isEmpty),
                    "Incomplete debits for " + repair.id() + " / " + parts + " / " + tile.getWorkStatus());
            var paid = savedPaidProcess(helper, tile);
            helper.assertTrue(ItemStack.matches(paid.output(), example.output()) && paid.id().equals(repair.id())
                            && paid.paidItems().stream().mapToInt(ItemStack::getCount).sum() == parts.stream().mapToInt(ItemStack::getCount).sum(),
                    "Mismatched repair snapshot for " + repair.id());
            checked++;
        }
        helper.assertTrue(checked > 0, "No Malum repair was exercised");
        MekanismMagic.LOGGER.info("Verified {} paid Malum repair recipes, maximum material stacks {}", checked, largest);
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 500)
    public static void allRepairLocksUseRealTargetsOnMachinesAndFactories(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.malumIntegrationEnabled()
                || !com.example.mekanismmagic.integration.ModCompatibility.goetyIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var tile = place(helper, false);
        var pos = POS.east(2);
        helper.setBlock(pos, UniversalFactoryRegistries.basicBlock(UniversalMachineProfile.CONVERSION).get());
        var factory = (UniversalFactoryBlockEntity) helper.getBlockEntity(pos);
        var catalog = UniversalRecipeCatalog.read(level);
        var malum = com.example.mekanismmagic.integration.malum.MalumRecipeCatalog
                .snapshot(level.getRecipeManager(), level.registryAccess()).repairRecipes();
        int checked = 0;
        for (var repair : malum) {
            if (repair.examples().isEmpty()) continue;
            var id = repair.id();
            var row = catalog.stream().filter(view -> view.id().equals(id)).findFirst().orElseThrow();
            helper.assertTrue(UniversalRecipeCatalog.canLock(level, row)
                            && tile.lockFromCatalog(id, UniversalProcessRecipe.DEFAULT_BRANCH)
                            && factory.lockFromCatalog(id, UniversalProcessRecipe.DEFAULT_BRANCH),
                    "Missing repair lock: " + id);
            for (var host : List.<NativeMagicMachineBlockEntity>of(tile, factory)) {
                for (var example : repair.examples()) {
                    helper.assertTrue(canPipeInsert(helper, host, example.input()), "Rejected real alternative for " + id);
                }
                helper.assertTrue(canPipeInsert(helper, host, repair.material().examples().getFirst()),
                        "Repair material was rejected: " + id);
                for (var spirit : repair.spirits()) {
                    helper.assertTrue(canPipeInsert(helper, host, spirit.examples().getFirst()), "Missing spirit for " + id);
                }
                helper.assertFalse(canPipeInsert(helper, host, new ItemStack(Items.BARRIER)), "Unrelated input for " + id);
            }
            checked++;
        }
        var mending = ResourceLocation.parse("mekanism_magic:soul_mending_equipment");
        helper.assertTrue(checked > 0 && tile.lockFromCatalog(mending, UniversalProcessRecipe.DEFAULT_BRANCH)
                        && factory.lockFromCatalog(mending, UniversalProcessRecipe.DEFAULT_BRANCH),
                "Goety did not replace the active Malum lock");
        var gear = new ItemStack(Items.DIAMOND_SHOVEL);
        gear.setDamageValue(2);
        gear.set(DataComponents.CUSTOM_NAME, Component.literal("Keep after repair"));
        gear.enchant(level.registryAccess().holderOrThrow(Enchantments.UNBREAKING), 1);
        var repaired = gear.copy();
        repaired.setDamageValue(0);
        for (var host : List.<NativeMagicMachineBlockEntity>of(tile, factory)) {
            host.loadWithComponents(host.saveWithoutMetadata(level.registryAccess()), level.registryAccess());
            helper.assertTrue(canPipeInsert(helper, host, gear) && !canPipeInsert(helper, host, repaired)
                            && !canPipeInsert(helper, host, new ItemStack(Items.IRON_INGOT)),
                    "Goety allowed an undamaged target or stale auxiliary after reload");
            feedThroughSide(helper, host, gear);
            host.getNativeEnergyContainer().setEnergy(host.getNativeEnergyContainer().getMaxEnergy());
        }
        tile.insertResource(UniversalMagicResources.COMMON, 20_000, false);
        factory.insertResource(UniversalMagicResources.COMMON, 20_000, false);
        untilOutput(helper, tile, 1);
        for (int tick = 0; tick < 400 && factory.sharedOutputs().stream().allMatch(IInventorySlot::isEmpty); tick++) {
            factory.onUpdateServer();
        }
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), repaired)
                        && factory.sharedOutputs().stream().anyMatch(slot -> ItemStack.matches(slot.getStack(), repaired)),
                "The actual tool lost its name, enchantment or repair under lock");
        MekanismMagic.LOGGER.info("Verified repair intake on single and factory: {} Malum and 1 Goety", checked);
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 500)
    public static void lockedMalumRepairWaitsForMaterialsAndPreservesThePaidItem(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.malumIntegrationEnabled()
                || !com.example.mekanismmagic.integration.ModCompatibility.goetyIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var tile = place(helper, false);
        var level = helper.getLevel();
        var id = ResourceLocation.parse("malum:spirit_repair/iron_restoration");
        var recipe = com.example.mekanismmagic.integration.malum.MalumRecipeCatalog.snapshot(level.getRecipeManager(), level.registryAccess())
                .repairRecipes().stream().filter(row -> row.id().equals(id)).findFirst().orElseThrow();
        var tool = new ItemStack(Items.IRON_AXE);
        tool.setDamageValue(90);
        tool.set(DataComponents.CUSTOM_NAME, Component.literal("Shared tools"));
        var wrong = new ItemStack(Items.DIAMOND_AXE);
        wrong.setDamageValue(90);
        helper.assertTrue(tile.lockFromCatalog(id, UniversalProcessRecipe.DEFAULT_BRANCH)
                        && !canPipeInsert(helper, tile, wrong) && !canPipeInsert(helper, tile, new ItemStack(Items.IRON_AXE)),
                "Iron repair accepted another material or a fully repaired item");
        var product = recipe.result(tool).orElseThrow();
        var wrongProduct = tool.copy();
        wrongProduct.setDamageValue(0);
        helper.assertFalse(offerProcessingPattern(tile, List.of(aeStack(tool)), List.of(aeStack(wrongProduct))),
                "A conflicting Goety order bypassed the Malum lock");
        tile.insertResource(UniversalMagicResources.COMMON, 20_000, false);
        feedThroughSide(helper, tile, recipe.material().examples().getFirst());
        feedThroughSide(helper, tile, tool);
        tick(tile, 3);
        helper.assertTrue(!tile.hasPaidTask() && output(tile).isEmpty(), "An incomplete order used a different repair");
        for (var spirit : recipe.spirits()) feedThroughSide(helper, tile, spirit.examples().getFirst());
        tick(tile, 1);
        helper.assertTrue(tile.hasPaidTask(), "Complete repair never started");
        tile.loadWithComponents(tile.saveWithoutMetadata(level.registryAccess()), level.registryAccess());
        untilOutput(helper, tile, 1);
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), product), "Reload lost the selected repair result");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void goetyRepairAcceptsOnlyAnExactComponentPattern(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.goetyIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var tile = place(helper, UniversalMachineProfile.CONVERSION);
        var damaged = new ItemStack(Items.IRON_PICKAXE);
        damaged.setDamageValue(2);
        damaged.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal("Keep this name"));
        var repaired = damaged.copy();
        repaired.setDamageValue(0);
        var offered = List.of(aeStack(damaged));
        helper.assertTrue(!offerProcessingPattern(tile, offered, List.of(aeStack(new ItemStack(Items.IRON_PICKAXE))))
                        && input(tile, 0).isEmpty(), "AE admitted an incorrect repair result");
        helper.assertTrue(offerProcessingPattern(tile, offered, List.of(aeStack(repaired))),
                "AE did not admit the exact equipment repair");
        tile.insertResource(UniversalMagicResources.COMMON, 20_000, false);
        untilOutput(helper, tile, 1);
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), repaired),
                "The actual equipment components were not preserved during repair");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void malumAeRepairPaysItsNativeMaterialsAndReturnsActualGear(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.malumIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var id = ResourceLocation.parse("malum:spirit_repair/iron_restoration");
        var recipe = com.example.mekanismmagic.integration.malum.MalumRecipeCatalog.snapshot(level.getRecipeManager(), level.registryAccess())
                .repairRecipes().stream().filter(candidate -> candidate.id().equals(id)).findFirst()
                .orElseThrow(() -> new AssertionError("The original iron restoration or its fallback was missing"));
        var gear = new ItemStack(Items.IRON_PICKAXE);
        gear.set(DataComponents.CUSTOM_NAME, Component.literal("Actual repair input"));
        gear.setDamageValue(80);
        var expected = recipe.result(gear).orElseThrow(() -> new AssertionError("The native recipe did not repair the real gear"));
        var offered = new ArrayList<appeng.api.stacks.GenericStack>();
        offered.add(aeStack(gear));
        offered.add(aeStack(recipe.material().examples().getFirst()));
        for (var spirit : recipe.spirits()) offered.add(aeStack(spirit.examples().getFirst()));
        var tile = place(helper, UniversalMachineProfile.CONVERSION);
        var incorrect = expected.copy();
        incorrect.remove(DataComponents.CUSTOM_NAME);
        helper.assertTrue(!offerProcessingPattern(tile, offered, List.of(aeStack(incorrect)))
                        && !tile.hasAnyRecipeInput(), "An incorrect repair output took custody of the materials");
        helper.assertTrue(offerProcessingPattern(tile, offered, List.of(aeStack(expected))),
                "AE rejected the exact Malum repair recipe");
        tile.insertResource(UniversalMagicResources.COMMON, 1, false);
        tick(tile, 2);
        helper.assertTrue(tile.hasPaidTask(), "The AE repair did not start automatically: " + tile.getWorkStatus());
        var paid = savedPaidProcess(helper, tile);
        helper.assertTrue(id.equals(paid.id()), "Another repair used the AE order's materials: " + paid.id());
        helper.assertTrue(paid.paidItems().size() == 3 && paid.paidItems().stream().anyMatch(stack -> ItemStack.matches(stack, gear)),
                "Malum repair lost the real equipment or skipped some native costs");
        untilOutput(helper, tile, 1);
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), expected), "Malum repair did not deliver the exact AE key");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void malumCollectorUsesASampleWithoutSpawningOrConsumingIt(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.malumIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        helper.setBlock(POS, UniversalProductionRegistries.COLLECTOR_BLOCK.get());
        var collector = (UniversalMagicCollectorBlockEntity) helper.getBlockEntity(POS);
        collector.getNativeEnergyContainer().setEnergy(collector.getNativeEnergyContainer().getMaxEnergy());
        var scythe = BuiltInRegistries.ITEM.stream()
                .filter(item -> item instanceof com.sammy.malum.common.item.curiosities.weapons.scythe.MalumScytheItem)
                .findFirst().orElseThrow();
        collector.insertResource(UniversalMagicResources.COMMON, 100, false);
        var sample = new ItemStack(Items.ZOMBIE_SPAWN_EGG);
        collector.getLogicalSlot(0).setStack(new ItemStack(scythe));
        collector.getLogicalSlot(1).setStack(sample.copy());
        for (int i = 0; i < 230; i++) collector.onUpdateServer();
        var collected = collector.getLogicalSlot(NativeMagicMachineBlockEntity.OUTPUT_SLOT).getStack();
        helper.assertTrue(collector.getMode() == UniversalMalumHarvest.PROGRAM && !collected.isEmpty()
                && java.util.stream.IntStream.range(0, 9).anyMatch(slot -> ItemStack.matches(collector.getLogicalSlot(slot).getStack(), sample))
                && collector.getCommonMagicStored() == 0,
                "Malum harvest did not settle. Mode=" + collector.getMode() + ", status=" + collector.getWorkStatus()
                        + ", result=" + collected + ", magic=" + collector.getCommonMagicStored());
        helper.succeed();
    }


    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void astralChiselKeepsItsRolledResultAndPhysicalToolAfterReload(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var tile = place(helper, UniversalMachineProfile.CONVERSION);
        var source = hellfirepvp.astralsorcery.common.lib.ItemsAS.STARMETAL_INGOT.toStack();
        source.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal("Marked ingot"));
        var chisel = hellfirepvp.astralsorcery.common.lib.ItemsAS.CHISEL.toStack();
        var medium = input(tile, UniversalMediaRef.DEDICATED[0]);
        var id = ResourceLocation.parse("mekanism_magic:chisel/starmetal");
        medium.setStack(chisel.copy());
        input(tile, 0).setStack(source.copy());
        tile.insertResource(UniversalMagicResources.COMMON, 1, false);
        startPaidProcess(helper, tile, id);
        var canceled = savedPaidProcess(helper, tile);
        helper.assertTrue(canceled.mediaChanges().size() == 1 && ItemStack.matches(medium.getStack(), chisel)
                        && medium.extractItem(1, mekanism.api.Action.SIMULATE, mekanism.api.AutomationType.MANUAL).isEmpty(),
                "Chisel changed or could be removed before settlement");
        helper.assertTrue(tile.handleRecipeButton(UniversalMagicRecipeControls.CANCEL_BUTTON)
                        && !tile.handleRecipeButton(UniversalMagicRecipeControls.CANCEL_BUTTON)
                        && ItemStack.matches(input(tile, UniversalMagicMachineBlockEntity.RETURN_SLOT).getStack(), source)
                        && ItemStack.matches(medium.getStack(), chisel) && tile.getResource(UniversalMagicResources.COMMON) == 1,
                "Cancel did not return exactly the paid ingot and Common Magic");
        input(tile, UniversalMagicMachineBlockEntity.RETURN_SLOT).setStack(ItemStack.EMPTY);
        input(tile, 0).setStack(source.copy());
        startPaidProcess(helper, tile, id);

        var paid = savedPaidProcess(helper, tile);
        var saved = tile.saveWithoutMetadata(level.registryAccess());
        tile.loadWithComponents(saved, level.registryAccess());
        tick(tile, paid.ticks() + 3);
        helper.assertTrue(!tile.hasPaidTask() && tile.getResource(UniversalMagicResources.COMMON) == 0
                        && ItemStack.matches(output(tile).getStack(), paid.output())
                        && ItemStack.matches(input(tile, UniversalMagicMachineBlockEntity.RETURN_SLOT).getStack(), paid.byproduct())
                        && ItemStack.matches(medium.getStack(), paid.mediaChanges().getFirst().after()),
                "Saving or reloading rerolled the chisel result or settled the tool more than once");
        var definition = UniversalProcessRecipe.find(level, id).orElseThrow();
        helper.assertTrue(!definition.matchesExactInputs(List.of(source), List.of()),
                "The chisel recipe advertised a deterministic AE order");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void malumFocusingFracturesRealImpetusOnlyAfterPaidCompletion(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.malumIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var view = com.example.mekanismmagic.integration.malum.SpiritFocusingRecipeBridge
                .scan(level.getRecipeManager(), level.registryAccess()).stream()
                .filter(found -> found.source().time > 1 && found.source().time < 2500 && found.source().durabilityCost > 0
                        && !found.source().spirits.isEmpty() && found.source().input.getItems().length > 0)
                .filter(found -> {
                    var candidate = found.source().input.getItems()[0];
                    return candidate.isDamageableItem() && candidate.getItem().builtInRegistryHolder()
                            .getData(com.sammy.malum.registry.common.MalumDataMaps.FRACTURED_IMPETUS_VARIANT) != null;
                }).findFirst().orElseThrow();
        var source = view.source();
        var tile = place(helper, UniversalMachineProfile.ASSEMBLY);
        helper.assertTrue(tile.lockFromCatalog(view.id(), UniversalProcessRecipe.DEFAULT_BRANCH), "The focusing recipe could not be locked");
        var impetus = source.input.getItems()[0].copyWithCount(1);
        impetus.setDamageValue(impetus.getMaxDamage() - 1);
        var fracture = impetus.getItem().builtInRegistryHolder()
                .getData(com.sammy.malum.registry.common.MalumDataMaps.FRACTURED_IMPETUS_VARIANT)
                .otherImpetus().value().getDefaultInstance();
        var offered = source.spirits.stream().map(spirit -> aeStack(spirit.asItemStack())).toList();
        var promised = List.of(aeStack(source.output));
        helper.assertFalse(offerProcessingPattern(tile, offered, promised), "AE admitted focusing without its physical impetus");
        var medium = input(tile, UniversalMediaRef.DEDICATED[0]);
        medium.setStack(impetus.copy());
        helper.assertFalse(offerProcessingPattern(tile, offered, List.of(aeStack(source.output.copyWithCount(source.output.getCount() + 1)))),
                "AE accepted the wrong focusing output count");
        helper.assertTrue(offerProcessingPattern(tile, offered, promised), "AE rejected focusing with the actual impetus");
        tile.insertResource(UniversalMagicResources.COMMON, 1, false);
        startPaidProcess(helper, tile, view.id());
        var task = savedPaidProcess(helper, tile);
        helper.assertTrue(task.mediaChanges().size() == 1 && ItemStack.matches(medium.getStack(), impetus)
                        && ItemStack.matches(task.mediaChanges().getFirst().after(), fracture),
                "The paid task did not retain the native fractured impetus");
        var saved = tile.saveWithoutMetadata(level.registryAccess());
        tile.loadWithComponents(saved, level.registryAccess());
        untilOutput(helper, tile, source.output.getCount());
        tick(tile, 2);
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), source.output) && ItemStack.matches(medium.getStack(), fracture)
                        && tile.getResource(UniversalMagicResources.COMMON) == 0
                        && !tile.handleRecipeButton(UniversalMagicRecipeControls.CANCEL_BUTTON),
                "Focusing lost the fractured item, repeated its result or refunded completed work");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void astralImmersionPreservesTheRealCrystalAndMeasuredStarlight(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var holder = level.getRecipeManager().getAllRecipesFor(hellfirepvp.astralsorcery.common.lib.RecipeTypesAS.LIQUID_STARLIGHT_TYPE.get())
                .stream().filter(entry -> entry.value().getOutputModifiers().size() == 1
                        && entry.value().getOutputModifiers().getFirst() instanceof
                                hellfirepvp.astralsorcery.common.recipe.liquid.output.LiquidStarlightOutputGrowSize)
                .findFirst().orElseThrow();
        var size = hellfirepvp.astralsorcery.common.lib.CrystalPropertiesAS.SIZE;
        var attributesKey = hellfirepvp.astralsorcery.common.lib.DataComponentsAS.CRYSTAL_ATTRIBUTES;
        var crystal = holder.value().getInput().ingredient().getItems()[0].copyWithCount(1);
        crystal.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal("Crystal sample"));
        crystal.set(attributesKey, hellfirepvp.astralsorcery.common.component.CrystalAttributesComponent.empty(10, 20)
                .setAttributeTier(size, 1));
        var tile = place(helper, UniversalMachineProfile.CONVERSION);
        var fluid = hellfirepvp.astralsorcery.common.lib.FluidsAS.LIQUID_STARLIGHT.stack(1000);
        helper.assertTrue(tile.fluids().port(true, false).fill(fluid, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE)
                        == fluid.getAmount(), "The immersion branch did not accept real starlight");
        input(tile, 0).setStack(crystal.copy());
        tile.insertResource(UniversalMagicResources.COMMON, 1, false);
        startPaidProcess(helper, tile, holder.id());
        var paid = savedPaidProcess(helper, tile);
        helper.assertTrue(ItemStack.isSameItem(paid.output(), crystal) && paid.output().get(net.minecraft.core.component.DataComponents.CUSTOM_NAME)
                        .equals(crystal.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME))
                        && paid.output().get(attributesKey).getAttributeTier(size) == 2
                        && paid.fluid().paid().stream().mapToInt(net.neoforged.neoforge.fluids.FluidStack::getAmount).sum() == 1000,
                "Immersion discarded a component or did not reserve the source volume");
        var saved = tile.saveWithoutMetadata(level.registryAccess());
        tile.loadWithComponents(saved, level.registryAccess());
        untilOutput(helper, tile, 1);
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), paid.output())
                        && tile.fluids().stack(0).getAmount() == (holder.value().consumesLiquid() ? 0 : 1000),
                "Reload changed the crystal or refunded the wrong star fluid amount");
        helper.succeed();
    }


    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void astralFactoryLocksOnePhysicalChiselAcrossLanes(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        helper.setBlock(POS, UniversalFactoryRegistries.basicBlock(UniversalMachineProfile.CONVERSION).get());
        var factory = (UniversalFactoryBlockEntity) helper.getBlockEntity(POS);
        var recipe = ResourceLocation.parse("mekanism_magic:chisel/starmetal");
        helper.assertTrue(factory.lockFromCatalog(recipe, UniversalProcessRecipe.DEFAULT_BRANCH),
                "A typed dynamic recipe could not be locked from its catalog");
        var ingot = hellfirepvp.astralsorcery.common.lib.ItemsAS.STARMETAL_INGOT.toStack();
        var tool = hellfirepvp.astralsorcery.common.lib.ItemsAS.CHISEL.toStack();
        var medium = factory.getLogicalSlot(UniversalMediaRef.DEDICATED[0]);
        medium.setStack(tool.copy());
        factory.sharedInputs().getFirst().setStack(ingot.copyWithCount(2));
        factory.insertResource(UniversalMagicResources.COMMON, 2, false);
        factory.getNativeEnergyContainer().setEnergy(factory.getNativeEnergyContainer().getMaxEnergy());
        factory.onUpdateServer();
        int active = 0;
        for (int lane = 0; lane < factory.laneCount(); lane++) if (factory.hasPaidTask(lane)) active++;
        helper.assertTrue(active == 1 && factory.sharedInputs().getFirst().getCount() == 1
                        && factory.getResource(UniversalMagicResources.COMMON) == 1
                        && medium.extractItem(1, mekanism.api.Action.SIMULATE, mekanism.api.AutomationType.MANUAL).isEmpty(),
                "Parallel lanes shared an exclusive chisel or paid for more jobs than the tool allowed");
        helper.succeed();
    }


    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void astralEngravingUsesTheTypedLumenCrystalAsReusableMedia(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var id = ResourceLocation.parse("astralsorcery:liquid_starlight/engrave_lumen_hyle");
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
        var alternate = UniversalProcessRecipe.find(level, ResourceLocation.parse("astralsorcery:liquid_starlight/engrave_lumen_aion")).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.ASSEMBLY);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()), "The engraved crystal recipe could not be locked");
        var lumen = recipe.media().getFirst().ingredient().getItems()[0].copyWithCount(1);
        var wrongLumen = alternate.media().getFirst().ingredient().getItems()[0].copyWithCount(1);
        var medium = input(tile, UniversalMediaRef.DEDICATED[0]);
        var simulate = mekanism.api.Action.SIMULATE;
        var external = mekanism.api.AutomationType.EXTERNAL;
        helper.assertTrue(ItemStack.matches(medium.insertItem(wrongLumen, simulate, external), wrongLumen)
                        && medium.insertItem(lumen, simulate, external).isEmpty(),
                "The locked medium port did not distinguish between two lumen types on the same item");
        medium.setStack(lumen.copy());
        var crystal = recipe.items().getFirst().ingredient().getItems()[0].copyWithCount(1);
        var attributes = hellfirepvp.astralsorcery.common.lib.DataComponentsAS.CRYSTAL_ATTRIBUTES;
        crystal.set(attributes, hellfirepvp.astralsorcery.common.component.CrystalAttributesComponent.empty(10, 20));
        input(tile, 0).setStack(recipe.items().get(1).ingredient().getItems()[0].copyWithCount(1));
        input(tile, 1).setStack(crystal);
        tile.insertResource(UniversalMagicResources.COMMON, 1, false);
        var fluid = recipe.fluids().getFirst().stock();
        helper.assertTrue(tile.fluids().port(true, false).fill(fluid, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE)
                        == fluid.getAmount(), "The locked engraving flask did not accept starlight");
        startPaidProcess(helper, tile, id);
        helper.assertTrue(medium.extractItem(1, simulate, mekanism.api.AutomationType.MANUAL).isEmpty(),
                "The active engraving recipe released its medium too early");
        untilOutput(helper, tile, 1);
        helper.assertTrue(output(tile).getStack().get(attributes).getTotalTierCount() == 1
                        && ItemStack.matches(medium.getStack(), lumen) && input(tile, 0).isEmpty()
                        && !tile.fluids().hasInput(), "Engraving failed to preserve its typed medium or update the crystal");
        helper.succeed();
    }


    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void astralCrystalFusionUsesBothActualComponents(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var id = ResourceLocation.parse("astralsorcery:liquid_starlight/merge_crystals");
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.ASSEMBLY);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()), "The crystal fusion branch could not be locked");
        var name = Component.literal("Primary crystal");
        var properties = hellfirepvp.astralsorcery.common.component.CrystalAttributesComponent.empty(10, 20);
        var size = hellfirepvp.astralsorcery.common.lib.CrystalPropertiesAS.SIZE;
        var purity = hellfirepvp.astralsorcery.common.lib.CrystalPropertiesAS.PURITY;
        var attributes = hellfirepvp.astralsorcery.common.lib.DataComponentsAS.CRYSTAL_ATTRIBUTES;
        var first = recipe.items().getFirst().ingredient().getItems()[0].copyWithCount(1);
        var second = first.copy();
        first.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, name);
        first.set(attributes, properties.setAttributeTier(size, 3));
        second.set(attributes, properties.setAttributeTier(purity, 1));
        input(tile, 0).setStack(second);
        input(tile, 2).setStack(first);
        tile.insertResource(UniversalMagicResources.COMMON, 1, false);
        var fluid = recipe.fluids().getFirst().stock();
        helper.assertTrue(tile.fluids().port(true, false).fill(fluid, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE)
                        == fluid.getAmount(), "The locked fusion recipe did not receive the real liquid");
        startPaidProcess(helper, tile, id);
        untilOutput(helper, tile, 1);
        var result = output(tile).getStack();
        helper.assertTrue(name.equals(result.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME))
                        && result.get(attributes).getAttributeTier(size) == 3 && result.get(attributes).getAttributeTier(purity) == 1
                        && input(tile, 0).isEmpty() && input(tile, 2).isEmpty(),
                "The output did not combine the original crystal components exactly once");
        helper.succeed();
    }


    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void astralCelestialCultivationCarriesTheCrystalThroughBothPaidStages(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var formation = ResourceLocation.parse("astralsorcery:liquid_starlight/form_crystal_cluster");
        var recipe = UniversalProcessRecipe.find(level, formation).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.ASSEMBLY);
        helper.assertTrue(tile.lockFromCatalog(formation, recipe.branch()), "The physical cluster formation branch is missing");
        var attributes = DataComponentsAS.CRYSTAL_ATTRIBUTES;
        var crystal = recipe.items().get(1).ingredient().getItems()[0].copyWithCount(1);
        crystal.set(attributes, CrystalAttributesComponent.empty(10, 20).setAttributeTier(CrystalPropertiesAS.PURITY, 2));
        input(tile, 0).setStack(crystal);
        input(tile, 2).setStack(recipe.items().getFirst().ingredient().getItems()[0].copyWithCount(1));
        payAstralStock(helper, tile, recipe);
        startPaidProcess(helper, tile, formation);
        untilOutput(helper, tile, 1);
        var seed = output(tile).getStack().copy();
        var planted = seed.get(attributes);
        helper.assertTrue(seed.getItem() instanceof CelestialCrystalClusterBlockItem && CelestialCrystalClusterBlockItem.getStage(seed) == 0
                        && planted != null && planted.getAttributeTier(CrystalPropertiesAS.PURITY) >= 2,
                "Formation did not deliver an actual cluster with the input crystal properties");

        tile = place(helper, UniversalMachineProfile.RITUAL);
        var maturity = ResourceLocation.parse("mekanism_magic:astral_cultivation/celestial_crystal");
        var growing = UniversalProcessRecipe.find(level, maturity).orElseThrow();
        helper.assertTrue(tile.lockFromCatalog(maturity, growing.branch()), "The maturation branch cannot be locked");
        input(tile, 0).setStack(seed);
        payAstralStock(helper, tile, growing);
        tick(tile, 4);
        helper.assertTrue(!tile.hasPaidTask() && tile.getResource(UniversalMagicResources.COMMON) == growing.magic(),
                "Maturation failed to require its installed environment");
        tile.getComponent().addUpgrades(com.example.mekanismmagic.upgrade.MagicUpgrades.environment(), 1);
        startPaidProcess(helper, tile, maturity);
        var paid = savedPaidProcess(helper, tile);
        tile.loadWithComponents(tile.saveWithoutMetadata(level.registryAccess()), level.registryAccess());
        untilOutput(helper, tile, 1);
        helper.assertTrue(paid.ticks() == 2400 && output(tile).getStack().is(ItemsAS.CELESTIAL_CRYSTAL)
                        && planted.equals(output(tile).getStack().get(attributes))
                        && input(tile, UniversalMagicMachineBlockEntity.RETURN_SLOT).getStack().is(ItemsAS.STARDUST)
                        && input(tile, UniversalMagicMachineBlockEntity.RETURN_SLOT).getCount() == 2,
                "Maturity changed the formed properties, stage time or stardust return");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void astralGemCultivationUsesTheLockedVariantAndNativeSeedStage(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var formation = ResourceLocation.parse("astralsorcery:liquid_starlight/form_gem_crystal_cluster");
        var recipe = UniversalProcessRecipe.find(level, formation).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.ASSEMBLY);
        helper.assertTrue(tile.lockFromCatalog(formation, recipe.branch()), "Gem clustering is missing from the catalog");
        for (int slot = 0; slot < recipe.items().size(); slot++) {
            var sample = recipe.items().get(slot).ingredient().getItems()[0].copyWithCount(1);
            if (slot == 1) sample.set(DataComponentsAS.CRYSTAL_ATTRIBUTES, CrystalAttributesComponent.empty(10, 20));
            input(tile, slot).setStack(sample);
        }
        payAstralStock(helper, tile, recipe);
        startPaidProcess(helper, tile, formation);
        untilOutput(helper, tile, 1);
        var seed = output(tile).getStack().copy();
        helper.assertTrue(seed.getItem() instanceof GemCrystalClusterBlockItem && GemCrystalClusterBlockItem.getStage(seed) == GrowthStageType.STAGE_0,
                "Gem formation did not deliver a genuine stage-zero cluster");
        GemCrystalClusterBlockItem.setStage(seed, GrowthStageType.STAGE_1);
        tile = place(helper, UniversalMachineProfile.RITUAL);
        var id = ResourceLocation.parse("mekanism_magic:astral_cultivation/dynamism_night");
        var growing = UniversalProcessRecipe.find(level, id).orElseThrow();
        helper.assertTrue(tile.lockFromCatalog(id, growing.branch()), "Night gem maturation cannot be locked");
        tile.getComponent().addUpgrades(com.example.mekanismmagic.upgrade.MagicUpgrades.environment(), 1);
        var aeInput = new appeng.api.stacks.GenericStack(appeng.api.stacks.AEItemKey.of(seed), 1);
        var aeOutput = new appeng.api.stacks.GenericStack(appeng.api.stacks.AEItemKey.of(growing.result()), 1);
        helper.assertTrue(UniversalRecipeCatalog.matchesDynamicInputs(level, UniversalMachineProfile.RITUAL, List.of(seed))
                        && !offerProcessingPattern(tile, List.of(aeInput), List.of(aeOutput)) && input(tile, 0).isEmpty(),
                "A fixed AE pattern was accepted for the random gem result");
        input(tile, 0).setStack(seed);
        payAstralStock(helper, tile, growing);
        startPaidProcess(helper, tile, id);
        var paid = savedPaidProcess(helper, tile);
        tile.loadWithComponents(tile.saveWithoutMetadata(level.registryAccess()), level.registryAccess());
        untilOutput(helper, tile, 1);
        helper.assertTrue(paid.ticks() == 600 && ItemStack.matches(paid.output(), output(tile).getStack())
                        && output(tile).getStack().is(ItemsAS.DYNAMISM_GEM_NIGHT),
                "The saved maturation did not honor the native stage or locked night result");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void astralLumenCrystallizationPaysCommonMagicAndReturnsTheSeed(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var id = ResourceLocation.parse("astralsorcery:lumen_crystallization/hyle_crystal");
        var recipe = UniversalProcessRecipe.find(helper.getLevel(), id).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.CONVERSION);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()), "The typed crystallization seed route cannot be locked");
        var seed = input(tile, UniversalMediaRef.DEDICATED[0]);
        var source = recipe.media().getFirst().ingredient().getItems()[0].copyWithCount(1);
        seed.setStack(source.copy());
        payAstralStock(helper, tile, recipe);
        startPaidProcess(helper, tile, id);
        var paid = savedPaidProcess(helper, tile);
        helper.assertTrue(paid.magic() > 1 && paid.paidItems().isEmpty() && !tile.fluids().hasInput()
                        && seed.extractItem(1, mekanism.api.Action.SIMULATE, mekanism.api.AutomationType.MANUAL).isEmpty(),
                "The route did not pay starlight and Common Magic or failed to reserve its real seed");
        untilOutput(helper, tile, 1);
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), recipe.result()) && ItemStack.matches(seed.getStack(), source)
                        && tile.getResource(UniversalMagicResources.COMMON) == 0,
                "Crystallization changed the typed seed or returned an unpaid result");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void malumPassiveAugmentAppliesRealSpeedAndStaysReservedThroughReload(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.malumIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var eligible = com.example.mekanismmagic.integration.malum.SpiritFocusingRecipeBridge.scan(level.getRecipeManager(), level.registryAccess()).stream()
                .filter(view -> view.source().time >= 10 && view.source().time < 2000 && !view.source().spirits.isEmpty()
                        && view.source().input.getItems().length > 0 && view.source().input.getItems()[0].isDamageableItem())
                .filter(view -> com.example.mekanismmagic.integration.malum.SpiritFocusingRecipeBridge.find(level,
                        view.source().input.getItems()[0].copyWithCount(1), view.source().spirits.stream().map(spirit -> spirit.asItemStack()).toList())
                        .filter(winner -> winner.id().equals(view.id())).isPresent())
                .findFirst().orElseThrow();
        var id = ResourceLocation.fromNamespaceAndPath("mekanism_magic",
                "malum_focusing/augmented/" + eligible.id().getNamespace() + "/" + eligible.id().getPath());
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
        var augment = recipe.media().get(1).ingredient().getItems();
        var acceleration = java.util.Arrays.stream(augment)
                .filter(stack -> stack.getItem() instanceof com.sammy.malum.common.item.augment.AcceleratingInlayItem).findFirst().orElseThrow();
        var tile = place(helper, UniversalMachineProfile.ASSEMBLY);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()), "The enhanced analogue cannot be locked");
        var impetus = input(tile, UniversalMediaRef.DEDICATED[0]);
        var module = input(tile, UniversalMediaRef.DEDICATED[1]);
        impetus.setStack(eligible.source().input.getItems()[0].copyWithCount(1));
        var offered = eligible.source().spirits.stream().map(spirit -> aeStack(spirit.asItemStack())).toList();
        var promised = List.of(aeStack(recipe.result()));
        var lottery = java.util.Arrays.stream(augment)
                .filter(stack -> stack.getItem() instanceof com.sammy.malum.common.item.augment.IntricateAssemblyItem)
                .findFirst().orElseThrow();
        module.setStack(lottery.copy());
        helper.assertFalse(offerProcessingPattern(tile, offered, promised), "Fractional fortune was admitted as a fixed output");
        module.setStack(acceleration.copy());
        helper.assertTrue(offerProcessingPattern(tile, offered, promised), "An installed speed augment did not admit an exact order");
        tile.insertResource(UniversalMagicResources.COMMON, recipe.magic(), false);
        module.setStack(lottery.copy());
        tick(tile, 3);
        helper.assertTrue(!tile.hasPaidTask() && tile.orderSelection().hasExactOrder()
                        && tile.getResource(UniversalMagicResources.COMMON) == recipe.magic(),
                "Replacing the retained augment with random fortune took the accepted batch");
        module.setStack(acceleration.copy());
        startPaidProcess(helper, tile, id);
        var paid = savedPaidProcess(helper, tile);
        var registries = level.registryAccess();
        tile.loadWithComponents(tile.saveWithoutMetadata(registries), registries);
        helper.assertTrue(paid.ticks() < eligible.source().time && paid.media().size() == 2
                        && module.extractItem(1, mekanism.api.Action.SIMULATE, mekanism.api.AutomationType.MANUAL).isEmpty(),
                "Real acceleration did not affect the paid time or the passive augment became movable");
        untilOutput(helper, tile, paid.output().getCount());
        helper.assertTrue(ItemStack.matches(paid.output(), output(tile).getStack()) && ItemStack.matches(module.getStack(), acceleration)
                        && !module.extractItem(1, mekanism.api.Action.SIMULATE, mekanism.api.AutomationType.MANUAL).isEmpty(),
                "The paid augment was consumed, displaced or stayed locked after completion");
        helper.succeed();
    }

    private static void payAstralStock(GameTestHelper helper, UniversalMagicMachineBlockEntity tile, UniversalProcessRecipe recipe) {
        tile.insertResource(UniversalMagicResources.COMMON, recipe.magic(), false);
        for (var tank : recipe.fluids()) {
            var fluid = tank.stock();
            helper.assertTrue(tile.fluids().port(true, false).fill(fluid, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE)
                            == fluid.getAmount(), "The Astral route refused its real starlight input");
        }
    }

    private static void startPaidProcess(GameTestHelper helper, UniversalMagicMachineBlockEntity tile, ResourceLocation id) {
        tick(tile, 2);
        if (!tile.hasPaidTask()) {
            var options = tile.recipeSelection().options();
            var choice = options.stream().filter(option -> option.recipe().equals(id)).findFirst()
                    .orElseThrow(() -> new AssertionError("Missing candidate " + id + ", got " + options));
            helper.assertTrue(tile.handleRecipeButton(UniversalRecipeSelection.button(0, choice.token(), false)),
                    "Could not confirm the real recipe " + id);
            tick(tile, 2);
        }
        helper.assertTrue(tile.hasPaidTask() && savedPaidProcess(helper, tile).id().equals(id), "Wrong recipe started for " + id);
    }

    private static UniversalPaidTask savedPaidProcess(GameTestHelper helper, UniversalMagicMachineBlockEntity tile) {
        var registries = helper.getLevel().registryAccess();
        var snapshot = UniversalPaidTask.load(tile.saveWithoutMetadata(registries).getCompound("universal_paid_task"), registries);
        if (snapshot == null) throw new AssertionError("No valid paid snapshot in the real machine save");
        return snapshot;
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void astralBindingAndRefillKeepActualGearAndSeparateTheCharge(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var registries = level.registryAccess();
        var id = ResourceLocation.parse("astralsorcery:liquid_starlight/bind_lumen");
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow(() -> new AssertionError("Missing the normalized native bind_lumen recipe"));
        var tile = place(helper, UniversalMachineProfile.ASSEMBLY);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()), "Native binding is missing from the paid catalog");
        var seed = java.util.Arrays.stream(UniversalAstralLumenItems.crystalExamples())
                .filter(stack -> stack.get(DataComponentsAS.LUMEN).lumen().is(hellfirepvp.astralsorcery.common.lib.LumenAS.AEVITAS.getKey()))
                .findFirst().orElseThrow(() -> new AssertionError("The Aevitas Lumen Crystal has no native component"));
        var targetIngredient = recipe.items().getLast().ingredient();
        var target = java.util.Arrays.stream(targetIngredient.getItems())
                .map(example -> new ItemStack(example.getItem()))
                .filter(stack -> stack.isDamageableItem() && targetIngredient.test(stack))
                .findFirst().orElseThrow(() -> new AssertionError("Native binder offered no damageable equipment"));
        var name = Component.literal("Lumen workpiece");
        target.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, name);
        target.setDamageValue(3);
        input(tile, UniversalMediaRef.DEDICATED[0]).setStack(seed.copy());
        var sampledGear = com.example.mekanismmagic.integration.astralsorcery.AstralImmersionExecution.bindLumen(seed, target, false);
        var gearFluid = recipe.fluids().getFirst().stock();
        var gearCost = recipe.items().getFirst().ingredient().getItems()[0].copyWithCount(1);
        helper.assertTrue(!offerProcessingPattern(tile, List.of(aeStack(gearCost), aeStack(target),
                        new appeng.api.stacks.GenericStack(appeng.api.stacks.AEFluidKey.of(gearFluid), gearFluid.getAmount())),
                        List.of(aeStack(sampledGear))) && !tile.hasAnyRecipeInput(),
                "AE accepted a sampled random equipment identifier as a fixed result");
        input(tile, 1).setStack(target);
        input(tile, 0).setStack(recipe.items().getFirst().ingredient().getItems()[0].copyWithCount(1));
        input(tile, UniversalMediaRef.DEDICATED[0]).setStack(seed.copy());
        payAstralStock(helper, tile, recipe);
        startPaidProcess(helper, tile, id);
        var binding = savedPaidProcess(helper, tile);
        tile.loadWithComponents(tile.saveWithoutMetadata(registries), registries);
        untilOutput(helper, tile, 1);
        var bound = output(tile).getStack().copy();
        var storage = bound.get(DataComponentsAS.STORED_LUMEN);
        var type = seed.get(DataComponentsAS.LUMEN).lumen().value();
        helper.assertTrue(ItemStack.matches(binding.output(), bound)
                        && name.equals(bound.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME))
                        && bound.getDamageValue() == 3 && storage != null && storage.boundLumen().containsKey(type)
                        && storage.getStoredLumen(type).map(entry -> entry.amount()).orElse(0) == 0
                        && ItemStack.matches(input(tile, UniversalMediaRef.DEDICATED[0]).getStack(), seed),
                "Binding lost the real gear, charged it for free or consumed the reusable crystal");

        var resource = placeResource(helper);
        var refill = resourceMode(UniversalMagicResourceBlockEntity.ProductionKind.LUMEN_FILL, null, null);
        selectResourceMode(helper, resource, refill);
        resource.getLogicalSlot(0).setStack(bound.copy());
        resource.getLogicalSlot(1).setStack(seed.copy());
        var filled = UniversalAstralLumenItems.fill(seed, bound).orElseThrow(() -> new AssertionError("The bound gear cannot accept its own Lumen"));
        var starlight = hellfirepvp.astralsorcery.common.lib.FluidsAS.LIQUID_STARLIGHT.stack(UniversalAstralLumenItems.starlightCost());
        var execute = net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
        int fee = filled.amount();
        helper.assertTrue(resource.insertResource(UniversalMagicResources.COMMON, fee - 1, false) == fee - 1
                        && resource.legacyStarlightRecovery().fill(starlight, execute) == starlight.getAmount(),
                "Refill did not accept physical starlight and Common Magic");
        resource.onUpdateServer();
        helper.assertTrue(!resource.hasPaidContainer() && ItemStack.matches(resource.getLogicalSlot(0).getStack(), bound),
                "An underpaid refill admitted the input");
        resource.insertResource(UniversalMagicResources.COMMON, 1, false);
        resource.onUpdateServer();
        helper.assertTrue(resource.hasPaidContainer() && resource.getLogicalSlot(0).isEmpty()
                        && resource.getResource(UniversalMagicResources.COMMON) == 0 && resource.getLegacyStarlightStored() == 0
                        && resource.getLogicalSlot(1).extractItem(1, mekanism.api.Action.SIMULATE, mekanism.api.AutomationType.MANUAL).isEmpty(),
                "Refill did not debit the original gear atomically or left its crystal extractable");
        var saved = resource.saveWithoutMetadata(registries);
        var paid = UniversalResourceContainerWork.load(saved.getCompound("universal_production").getCompound("container_work")
                .getCompound("paid"), registries);
        resource.loadWithComponents(saved, registries);
        helper.assertTrue(paid != null && resource.hasPaidContainer()
                        && resource.getLogicalSlot(1).extractItem(1, mekanism.api.Action.SIMULATE, mekanism.api.AutomationType.MANUAL).isEmpty(),
                "Reload lost the paid work or its crystal reservation");
        for (int i = 0; i < paid.ticks() + 1; i++) resource.onUpdateServer();
        var output = resource.getLogicalSlot(NativeMagicMachineBlockEntity.OUTPUT_SLOT).getStack();
        helper.assertTrue(!resource.hasPaidContainer() && ItemStack.matches(paid.result(), output)
                        && output.get(DataComponentsAS.STORED_LUMEN).getStoredLumen(type).orElseThrow().amount() == fee
                        && ItemStack.matches(resource.getLogicalSlot(1).getStack(), seed),
                "Refill lost the paid amount, changed the saved result or consumed the seed");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void astralStardewPatternWaitsForItsActualLumenAndSurvivesReload(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var nativeId = ResourceLocation.parse("astralsorcery:liquid_starlight/bind_lumen");
        var id = UniversalAstralLumenItems.stardewBindingId(nativeId);
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
        helper.assertFalse(UniversalProcessRecipe.find(level, nativeId).orElseThrow().supportsComponentPattern(),
                "The native random gear and potion binding advertised an exact AE output");
        var potion = ItemsAS.STARDEW.toStack();
        potion.set(DataComponents.POTION_CONTENTS, new net.minecraft.world.item.alchemy.PotionContents(net.minecraft.world.item.alchemy.Potions.WATER));
        potion.set(DataComponents.CUSTOM_NAME, Component.literal("Stardew exact order"));
        var crystal = ItemsAS.LUMEN_CRYSTAL.toStack();
        crystal.set(DataComponentsAS.LUMEN, new hellfirepvp.astralsorcery.common.component.LumenComponent(
                hellfirepvp.astralsorcery.common.lib.LumenAS.AEVITAS));
        var alternate = ItemsAS.LUMEN_CRYSTAL.toStack();
        alternate.set(DataComponentsAS.LUMEN, new hellfirepvp.astralsorcery.common.component.LumenComponent(
                hellfirepvp.astralsorcery.common.lib.LumenAS.ARMARA));
        var result = com.example.mekanismmagic.integration.astralsorcery.AstralImmersionExecution
                .bindStardewAtMinimum(level.registryAccess(), crystal, potion);
        var effect = result.get(DataComponents.POTION_CONTENTS);
        helper.assertTrue(effect != null && effect.customEffects().size() == 1
                        && effect.customEffects().getFirst().is(net.minecraft.world.effect.MobEffects.REGENERATION)
                        && effect.customEffects().getFirst().getDuration() == 4_800
                        && effect.customEffects().getFirst().getAmplifier() == 0,
                "The fixed branch did not use the native minimum Aevitas effect");
        var reagent = recipe.items().getFirst().ingredient().getItems()[0].copyWithCount(1);
        var liquid = recipe.fluids().getFirst().stock();
        var offered = List.of(aeStack(reagent), aeStack(potion),
                new appeng.api.stacks.GenericStack(appeng.api.stacks.AEFluidKey.of(liquid), liquid.getAmount()));
        var promised = List.of(aeStack(result));
        var tile = place(helper, UniversalMachineProfile.ASSEMBLY);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()), "The native binding could not be locked");
        var medium = input(tile, UniversalMediaRef.DEDICATED[2]);
        helper.assertFalse(offerProcessingPattern(tile, offered, promised), "AE accepted a binding without its physical seed");
        medium.setStack(alternate.copy());
        helper.assertFalse(offerProcessingPattern(tile, offered, promised), "AE accepted a seed that would produce a different potion");
        medium.setStack(crystal.copy());
        var forecast = recipe.exactPatternItems(level, List.of(reagent, potion), List.of(liquid), tile);
        helper.assertTrue(forecast.filter(products -> products.size() == 1 && ItemStack.matches(result, products.getFirst())).isPresent(),
                "The binding forecast did not match the native potion: " + forecast + " / " + result
                        + ", recipe accepts target=" + recipe.items().getLast().ingredient().test(potion)
                        + ", recipe accepts crystal=" + recipe.media().getFirst().ingredient().test(crystal));
        helper.assertTrue(offerProcessingPattern(tile, offered, promised),
                "The correct Stardew, fluid and typed seed failed AE admission");
        helper.assertTrue(tile.orderSelection().hasExactOrder(), "AE accepted the potion without saving its exact result");
        tile.insertResource(UniversalMagicResources.COMMON, recipe.magic(), false);
        medium.setStack(alternate.copy());
        var registries = level.registryAccess();
        tile.loadWithComponents(tile.saveWithoutMetadata(registries), registries);
        tick(tile, 4);
        helper.assertTrue(!tile.hasPaidTask() && tile.orderSelection().hasExactOrder()
                        && tile.mekanismMagicPatternInputs().stream().anyMatch(slot -> ItemStack.matches(slot.getStack(), potion))
                        && tile.fluids().stack(0).getAmount() == liquid.getAmount()
                        && tile.getResource(UniversalMagicResources.COMMON) == recipe.magic(),
                "Changing the seed after admission spent the reserved order");
        medium.setStack(crystal.copy());
        tick(tile, 2);
        helper.assertTrue(tile.hasPaidTask() && savedPaidProcess(helper, tile).media().getOrDefault(UniversalMediaRef.DEDICATED[2], 0) == 1,
                "Restoring the correct real seed did not start and reserve the job");
        untilOutput(helper, tile, 1);
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), result) && ItemStack.matches(medium.getStack(), crystal),
                "Stardew settlement changed the promised output or consumed its seed");

        helper.setBlock(POS, UniversalFactoryRegistries.basicBlock(UniversalMachineProfile.ASSEMBLY).get());
        var factory = (UniversalFactoryBlockEntity) helper.getBlockEntity(POS);
        var factoryMedium = factory.getLogicalSlot(UniversalMediaRef.DEDICATED[2]);
        factoryMedium.setStack(crystal.copy());
        helper.assertTrue(offerProcessingPattern(factory, offered, promised), "The factory did not admit the same exact pattern");
        factoryMedium.setStack(alternate.copy());
        factory.insertResource(UniversalMagicResources.COMMON, recipe.magic(), false);
        factory.getNativeEnergyContainer().setEnergy(factory.getNativeEnergyContainer().getMaxEnergy());
        factory.onUpdateServer();
        helper.assertTrue(factory.orderSelection().hasExactOrder() && factory.sharedInputs().stream().anyMatch(slot -> ItemStack.matches(slot.getStack(), potion)),
                "The factory spent material with the wrong seed");
        factoryMedium.setStack(crystal.copy());
        for (int tick = 0; tick <= recipe.duration() + 2; tick++) factory.onUpdateServer();
        helper.assertTrue(factory.sharedOutputs().stream().anyMatch(slot -> ItemStack.matches(slot.getStack(), result))
                        && ItemStack.matches(factoryMedium.getStack(), crystal),
                "The factory did not resume upon restoring a seed in the additional medium slot");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void resourceMachineBottlesAndEmptiesTheSelectedAuraExactlyOnce(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.naturesAuraLoaded()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var registries = level.registryAccess();
        var tile = placeResource(helper);
        var common = UniversalMagicResources.COMMON;
        var type = ResourceLocation.parse("naturesaura:nether");
        var other = ResourceLocation.parse("naturesaura:overworld");
        var kind = UniversalMagicResourceBlockEntity.ProductionKind.AURA_BOTTLE;
        var fill = resourceMode(kind, common, type);
        var empty = resourceMode(kind, type, common);
        var wrong = resourceMode(kind, common, other);
        selectResourceMode(helper, tile, fill);
        int cost = fill.exchange().inputAmount();
        var cork = UniversalAuraBottles.input(fill.exchange());
        var charged = UniversalAuraBottles.output(fill.exchange());
        var input = tile.getLogicalSlot(0);
        var out = tile.getLogicalSlot(NativeMagicMachineBlockEntity.OUTPUT_SLOT);
        var external = mekanism.api.AutomationType.EXTERNAL;
        var simulate = mekanism.api.Action.SIMULATE;
        helper.assertTrue(input.insertItem(cork, simulate, external).isEmpty() && !tile.providesResource(type)
                        && tile.getAuraResource() == null && cost == 2_000 && fill.exchange().outputAmount() == 20_000,
                "Bottling did not enable the physical input or used a different unit than AE2");
        helper.assertTrue(!offerProcessingPattern(tile, List.of(aeStack(cork)), List.of(aeStack(charged)))
                        && input.isEmpty(), "An unfunded AE aura bottle took the container");
        tile.insertResource(common, cost, false);
        helper.assertFalse(offerProcessingPattern(tile, List.of(aeStack(cork)),
                List.of(aeStack(UniversalAuraBottles.output(wrong.exchange())))), "AE admitted the wrong typed aura result");
        helper.assertTrue(offerProcessingPattern(tile, List.of(aeStack(cork)), List.of(aeStack(charged))),
                "AE rejected the exact aura bottle");
        helper.assertTrue(tile.hasPaidContainer() && input.isEmpty() && tile.getResource(common) == 0 && out.isEmpty(),
                "The bottle or its exact Common Magic cost was not paid at start");
        tile.loadWithComponents(tile.saveWithoutMetadata(registries), registries);
        selectResourceMode(helper, tile, empty);
        for (int i = 0; i < fill.exchange().duration() + 2; i++) tile.onUpdateServer();
        helper.assertTrue(ItemStack.matches(out.getStack(), charged) && tile.getResource(type) == 0 && tile.getResource(common) == 0,
                "A mode change or reload lost the paid bottle or produced loose aura");
        out.setEmpty();
        var wrongBottle = UniversalAuraBottles.output(wrong.exchange());
        helper.assertTrue(ItemStack.matches(input.insertItem(wrongBottle, simulate, external), wrongBottle)
                        && input.insertItem(charged, simulate, external).isEmpty() && !tile.acceptsResource(type),
                "Opening the bottle admitted a mismatched aura type or a loose aura input");
        helper.assertTrue(offerProcessingPattern(tile, List.of(aeStack(charged)), List.of(aeStack(cork))),
                "AE rejected the exact bottle-emptying recipe");
        for (int i = 0; i < empty.exchange().duration() + 3; i++) tile.onUpdateServer();
        helper.assertTrue(ItemStack.matches(out.getStack(), cork) && tile.getResource(common) == cost
                        && tile.getResource(type) == 0 && !tile.hasPaidContainer(),
                "The native bottle did not return its cork and exactly the paid resource");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void resourceLumenAeOrderPaysPostedStarlightAndRetainsTheActualCrystal(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var tile = placeResource(helper);
        var refill = resourceMode(UniversalMagicResourceBlockEntity.ProductionKind.LUMEN_FILL, null, null);
        selectResourceMode(helper, tile, refill);
        var seed = ItemsAS.LUMEN_CRYSTAL.toStack();
        seed.set(DataComponentsAS.LUMEN, new hellfirepvp.astralsorcery.common.component.LumenComponent(
                hellfirepvp.astralsorcery.common.lib.LumenAS.AEVITAS));
        var original = UniversalAstralLumenItems.fillExample(seed, false);
        original.set(DataComponents.CUSTOM_NAME, Component.literal("Exact charge"));
        hellfirepvp.astralsorcery.common.component.IdentifierComponent.createIdentifierIfNotExists(original);
        var plan = UniversalAstralLumenItems.fill(seed, original).orElseThrow();
        var liquid = hellfirepvp.astralsorcery.common.lib.FluidsAS.LIQUID_STARLIGHT.stack(UniversalAstralLumenItems.starlightCost());
        var exact = new appeng.api.stacks.GenericStack(appeng.api.stacks.AEFluidKey.of(liquid), liquid.getAmount());
        var partial = new appeng.api.stacks.GenericStack(appeng.api.stacks.AEFluidKey.of(liquid), liquid.getAmount() - 1);
        var offer = List.of(aeStack(original), exact);
        var promised = List.of(aeStack(plan.result()));
        var common = UniversalMagicResources.COMMON;
        tile.insertResource(common, plan.amount(), false);
        helper.assertFalse(offerProcessingPattern(tile, offer, promised), "AE charged the gear with no physical crystal");
        var held = tile.getLogicalSlot(1);
        held.setStack(seed.copy());
        helper.assertTrue(!offerProcessingPattern(tile, List.of(aeStack(original), partial), promised)
                        && tile.getResource(common) == plan.amount() && tile.getLegacyStarlightStored() == 0,
                "A partial external fluid order changed either bank");
        helper.assertTrue(offerProcessingPattern(tile, offer, promised) && tile.hasPaidContainer()
                        && tile.getResource(common) == 0 && tile.getLegacyStarlightStored() == 0
                        && held.extractItem(1, mekanism.api.Action.SIMULATE, mekanism.api.AutomationType.MANUAL).isEmpty(),
                "The AE resource order did not pay into the actual snapshot or lock its catalyst");
        var registries = level.registryAccess();
        tile.loadWithComponents(tile.saveWithoutMetadata(registries), registries);
        int cancel = UniversalMagicResourceBlockEntity.PRODUCTION_CANCEL_BUTTON;
        helper.assertTrue(tile.handleProductionButton(cancel) && !tile.handleProductionButton(cancel)
                        && tile.getResource(common) == plan.amount() && tile.getLegacyStarlightStored() == liquid.getAmount(),
                "Cancel did not refund the actual transferred fluid exactly once");
        tile.onUpdateServer();
        var output = tile.getLogicalSlot(NativeMagicMachineBlockEntity.OUTPUT_SLOT);
        helper.assertTrue(ItemStack.matches(output.getStack(), original) && ItemStack.matches(held.getStack(), seed),
                "The canceled order changed the original item's components or catalyst");
        output.setEmpty();
        selectResourceMode(helper, tile, refill);
        helper.assertTrue(offerProcessingPattern(tile, List.of(aeStack(original)), promised),
                "An equally funded order could not use the preloaded liquid");
        for (int tick = 0; tick <= UniversalMagicResourceBlockEntity.LUMEN_FILL_TICKS + 1; tick++) tile.onUpdateServer();
        helper.assertTrue(ItemStack.matches(output.getStack(), plan.result()) && ItemStack.matches(held.getStack(), seed)
                        && tile.getLegacyStarlightStored() == 0, "The resource machine did not settle the exact advertised charge");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void resourceEssenceAeOrderUsesOnlyThePostedNativeChannel(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.forbiddenArcanusIntegrationEnabled()
                || !com.example.mekanismmagic.integration.forbiddenarcanus.EssenceFluidCodec.available()) {
            helper.succeed();
            return;
        }
        var tile = placeResource(helper);
        int blood = com.example.mekanismmagic.integration.common.resource.EssenceResources.BLOOD;
        int gold = com.example.mekanismmagic.integration.common.resource.EssenceResources.AUREAL;
        selectResourceMode(helper, tile, essenceMode(blood));
        var vial = new ItemStack(com.stal111.forbidden_arcanus.core.init.ModItems.TEST_TUBE.get());
        var result = UniversalForbiddenEssence.fill(vial, blood, Integer.MAX_VALUE, 1);
        helper.assertTrue(result != null && result.resourceDebit() > 0, "The native test tube needed no essence");
        var wrong = com.example.mekanismmagic.integration.forbiddenarcanus.EssenceFluidCodec.canonicalStack(gold, result.resourceDebit());
        var right = com.example.mekanismmagic.integration.forbiddenarcanus.EssenceFluidCodec.canonicalStack(blood, result.resourceDebit());
        var promised = List.of(aeStack(result.result()));
        helper.assertFalse(offerProcessingPattern(tile, List.of(aeStack(vial),
                new appeng.api.stacks.GenericStack(appeng.api.stacks.AEFluidKey.of(wrong), wrong.getAmount())), promised),
                "The blood vial admitted a different native essence channel");
        helper.assertTrue(offerProcessingPattern(tile, List.of(aeStack(vial),
                        new appeng.api.stacks.GenericStack(appeng.api.stacks.AEFluidKey.of(right), right.getAmount())), promised)
                        && tile.hasPaidContainer() && tile.getStoredEssence(blood) == 0 && tile.getStoredEssence(gold) == 0,
                "The exact native blood fluid was not paid to the vessel");
        for (int tick = 0; tick <= UniversalForbiddenEssence.VESSEL_TICKS; tick++) tile.onUpdateServer();
        helper.assertTrue(ItemStack.matches(tile.getLogicalSlot(NativeMagicMachineBlockEntity.OUTPUT_SLOT).getStack(), result.result()),
                "The AE result did not retain the real filled native tube data");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void resourceRefillRefundsExactlyOnceWhenCanceledOrBroken(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var registries = level.registryAccess();
        var tile = placeResource(helper);
        selectResourceMode(helper, tile, resourceMode(UniversalMagicResourceBlockEntity.ProductionKind.LUMEN_FILL, null, null));
        var seed = UniversalAstralLumenItems.crystalExamples()[0];
        var target = UniversalAstralLumenItems.fillExample(seed, false);
        var fill = UniversalAstralLumenItems.fill(seed, target).orElseThrow();
        var fluid = hellfirepvp.astralsorcery.common.lib.FluidsAS.LIQUID_STARLIGHT.stack(UniversalAstralLumenItems.starlightCost());
        var execute = net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
        tile.getLogicalSlot(0).setStack(target.copy());
        tile.getLogicalSlot(1).setStack(seed.copy());
        tile.insertResource(UniversalMagicResources.COMMON, fill.amount(), false);
        tile.legacyStarlightRecovery().fill(fluid, execute);
        tile.onUpdateServer();
        helper.assertTrue(tile.hasPaidContainer(), "The refill did not reserve the test stock");
        var drops = normalMachineDrops(tile, level);
        var machine = drops.stream().filter(stack -> stack.is(tile.getBlockState().getBlock().asItem())).findFirst().orElseThrow();
        var restoredBank = machine.get(UniversalMachineRegistries.MAGIC_BANK_COMPONENT);
        var machineState = machine.get(UniversalProductionRegistries.RESOURCE_STATE_COMPONENT).copyTag();
        helper.assertTrue(drops.stream().filter(stack -> ItemStack.matches(stack, seed)).count() == 1
                        && drops.stream().filter(stack -> ItemStack.matches(stack, target)).count() == 1
                        && drops.stream().noneMatch(stack -> ItemStack.matches(stack, fill.result()))
                        && !machine.has(mekanism.common.registries.MekanismDataComponents.ATTACHED_ITEMS.get())
                        && restoredBank.getOrDefault(UniversalMagicResources.COMMON, 0) == fill.amount()
                        && machineState.getInt("starlight") == fluid.getAmount()
                        && !machineState.contains("container_work"),
                "Normal dismantling duplicated the crystal, retained work or lost a paid resource");

        var out = tile.getLogicalSlot(NativeMagicMachineBlockEntity.OUTPUT_SLOT);
        out.setStack(new ItemStack(Items.STONE));
        int cancel = UniversalMagicResourceBlockEntity.PRODUCTION_CANCEL_BUTTON;
        helper.assertTrue(tile.handleProductionButton(cancel) && !tile.handleProductionButton(cancel)
                        && tile.getResource(UniversalMagicResources.COMMON) == fill.amount()
                        && tile.getLegacyStarlightStored() == fluid.getAmount() && ItemStack.matches(tile.getLogicalSlot(1).getStack(), seed),
                "Cancellation failed to refund once and release the physical seed");
        tile.loadWithComponents(tile.saveWithoutMetadata(registries), registries);
        tile.onUpdateServer();
        helper.assertTrue(out.getStack().is(Items.STONE), "A held refund overwrote a blocked output");
        out.setEmpty();
        tile.onUpdateServer();
        helper.assertTrue(ItemStack.matches(out.getStack(), target) && !tile.hasPaidContainer(), "Held refund failed after reload");
        out.setEmpty();
        tile.onUpdateServer();
        helper.assertTrue(out.isEmpty(), "The refunded item was replayed");
        helper.succeed();
    }


    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void resourceAuraFuelPreservesFlowerRotationAcrossReloadAndCancellation(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.naturesAuraLoaded()) {
            helper.succeed();
            return;
        }
        var tile = placeResource(helper);
        var level = helper.getLevel();
        var registries = level.registryAccess();
        selectResourceMode(helper, tile, resourceMode(UniversalMagicResourceBlockEntity.ProductionKind.AURA_FUEL, null, null));
        tile.getNativeEnergyContainer().setEnergy(0);
        var common = UniversalMagicResources.COMMON;
        var input = tile.getLogicalSlot(0);
        var out = tile.getLogicalSlot(NativeMagicMachineBlockEntity.OUTPUT_SLOT);

        input.setStack(new ItemStack(Items.DANDELION));
        tile.onUpdateServer();
        helper.assertTrue(tile.hasPaidContainer() && input.isEmpty() && tile.getResource(common) == 0,
                "The flower was not paid once at start");
        tile.loadWithComponents(tile.saveWithoutMetadata(registries), registries);
        for (int i = 0; i < 30; i++) tile.onUpdateServer();
        helper.assertTrue(tile.getResource(common) == 2500 && out.isEmpty(), "Fresh flower produced the wrong Common Magic");

        input.setStack(new ItemStack(Items.DANDELION));
        tile.onUpdateServer();
        helper.assertTrue(tile.handleProductionButton(UniversalMagicResourceBlockEntity.PRODUCTION_CANCEL_BUTTON),
                "The unfinished flower could not be canceled");
        tile.onUpdateServer();
        helper.assertTrue(out.getStack().is(Items.DANDELION) && tile.getResource(common) == 2500,
                "Canceling a flower credited it or lost its physical refund");
        out.setEmpty();
        selectResourceMode(helper, tile, resourceMode(UniversalMagicResourceBlockEntity.ProductionKind.AURA_FUEL, null, null));
        input.setStack(new ItemStack(Items.DANDELION));
        for (int i = 0; i < 30; i++) tile.onUpdateServer();
        helper.assertTrue(tile.getResource(common) == 4950, "Cancel or reload changed the repeated-flower penalty");

        input.setStack(new ItemStack(Items.POPPY));
        for (int i = 0; i < 30; i++) tile.onUpdateServer();
        tile.loadWithComponents(tile.saveWithoutMetadata(registries), registries);
        input.setStack(new ItemStack(Items.DANDELION));
        for (int i = 0; i < 30; i++) tile.onUpdateServer();
        helper.assertTrue(tile.getResource(common) == 9860 && tile.getNativeEnergyContainer().getEnergy() == 0
                        && tile.getResource(ResourceLocation.parse("naturesaura:overworld")) == 0,
                "Rotating flowers did not recover part of the yield or touched a different resource");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void resourceAuraFuelPaysAndRefundsBothEndFlowerIngredients(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.naturesAuraLoaded()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var registries = level.registryAccess();
        var tile = placeResource(helper);
        var mode = resourceMode(UniversalMagicResourceBlockEntity.ProductionKind.AURA_FUEL, null, null);
        selectResourceMode(helper, tile, mode);
        tile.getNativeEnergyContainer().setEnergy(0);
        var primary = tile.getLogicalSlot(0);
        var secondary = tile.getLogicalSlot(1);
        var out = tile.getLogicalSlot(NativeMagicMachineBlockEntity.OUTPUT_SLOT);
        var flower = new ItemStack(de.ellpeck.naturesaura.blocks.ModBlocks.END_FLOWER.asItem());
        var eye = new ItemStack(Items.ENDER_EYE);
        eye.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal("Test eye"));
        var external = mekanism.api.AutomationType.EXTERNAL;
        var simulate = mekanism.api.Action.SIMULATE;
        helper.assertTrue(primary.insertItem(flower, simulate, external).isEmpty()
                        && secondary.insertItem(eye, simulate, external).isEmpty()
                        && ItemStack.matches(primary.insertItem(eye, simulate, external), eye),
                "The two fuel slots did not filter the primary and auxiliary materials");
        primary.setStack(flower.copy());
        tile.onUpdateServer();
        helper.assertTrue(!tile.hasPaidContainer() && primary.getCount() == 1,
                "Missing auxiliary caused an early primary debit");
        secondary.setStack(eye.copy());
        out.setStack(new ItemStack(Items.STONE));
        tile.onUpdateServer();
        helper.assertTrue(!tile.hasPaidContainer() && primary.getCount() == 1 && secondary.getCount() == 1,
                "Blocked fuel remains caused a partial debit");
        out.setEmpty();
        tile.onUpdateServer();
        helper.assertTrue(tile.hasPaidContainer() && primary.isEmpty() && secondary.isEmpty()
                        && tile.getResource(UniversalMagicResources.COMMON) == 0,
                "The exact two ingredients were not paid at open");
        var drop = normalMachineDrops(tile, level);
        helper.assertTrue(drop.stream().filter(stack -> ItemStack.matches(stack, flower)).count() == 1
                        && drop.stream().filter(stack -> ItemStack.matches(stack, eye)).count() == 1
                        && drop.stream().noneMatch(stack -> stack.is(Items.DEAD_BUSH)),
                "Normal teardown duplicated the settlement or lost a paid ingredient");
        tile.loadWithComponents(tile.saveWithoutMetadata(registries), registries);
        out.setStack(new ItemStack(Items.STONE));
        tile.onUpdateServer();
        helper.assertTrue(tile.getProductionStatus() == UniversalMagicResourceBlockEntity.ProductionStatus.OUTPUT_BLOCKED
                        && tile.handleProductionButton(UniversalMagicResourceBlockEntity.PRODUCTION_CANCEL_BUTTON),
                "The reloaded job did not block or allow cancellation");
        tile.loadWithComponents(tile.saveWithoutMetadata(registries), registries);
        out.setEmpty();
        tile.onUpdateServer();
        helper.assertTrue(ItemStack.matches(out.getStack(), flower), "The first refunded input was lost after a blocked reload");
        out.setEmpty();
        tile.onUpdateServer();
        helper.assertTrue(ItemStack.matches(out.getStack(), eye), "The second refunded input lost its original name or was dropped");
        out.setEmpty();
        tile.onUpdateServer();
        helper.assertTrue(out.isEmpty() && tile.getResource(UniversalMagicResources.COMMON) == 0,
                "Cancel produced Common Magic or duplicated a refund");

        selectResourceMode(helper, tile, mode);
        primary.setStack(flower.copy());
        secondary.setStack(eye.copy());
        for (int i = 0; i < 505; i++) tile.onUpdateServer();
        helper.assertTrue(!tile.hasPaidContainer() && out.getStack().is(Items.DEAD_BUSH) && out.getCount() == 1
                        && tile.getResource(UniversalMagicResources.COMMON) == 50_000
                        && tile.getNativeEnergyContainer().getEnergy() == 0,
                "The finished two-input route did not produce the exact balance and native residual item");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void resourceAuraFuelUsesActualFireworkAndPotionComponents(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.naturesAuraLoaded()) {
            helper.succeed();
            return;
        }
        var tile = placeResource(helper);
        selectResourceMode(helper, tile, resourceMode(UniversalMagicResourceBlockEntity.ProductionKind.AURA_FUEL, null, null));
        tile.getNativeEnergyContainer().setEnergy(0);
        var input = tile.getLogicalSlot(0);
        var bare = new ItemStack(Items.FIREWORK_ROCKET);
        helper.assertTrue(ItemStack.matches(input.insertItem(bare, mekanism.api.Action.SIMULATE, mekanism.api.AutomationType.EXTERNAL), bare),
                "A rocket without a star was accepted as fuel");
        var rocket = bare.copy();
        var star = new net.minecraft.world.item.component.FireworkExplosion(
                net.minecraft.world.item.component.FireworkExplosion.Shape.SMALL_BALL,
                it.unimi.dsi.fastutil.ints.IntArrayList.of(0xFF0000),
                it.unimi.dsi.fastutil.ints.IntArrayList.of(), false, false);
        rocket.set(net.minecraft.core.component.DataComponents.FIREWORKS,
                new net.minecraft.world.item.component.Fireworks(1, List.of(star)));
        input.setStack(rocket);
        for (int i = 0; i < 40; i++) tile.onUpdateServer();
        helper.assertTrue(tile.getResource(UniversalMagicResources.COMMON) == 3250,
                "Firework components were ignored or their yield was not paid at the correct ratio");
        var potion = net.minecraft.world.item.alchemy.PotionContents.createItemStack(
                Items.LINGERING_POTION, net.minecraft.world.item.alchemy.Potions.SWIFTNESS);
        input.setStack(potion);
        for (int i = 0; i < 1000 && (!input.isEmpty() || tile.hasPaidContainer()); i++) tile.onUpdateServer();
        long expected = com.example.mekanismmagic.integration.naturesaura.NatureAuraFuelCatalog.potionAura(potion)
                / UniversalMagicResources.AURA_PER_MAGIC;
        helper.assertTrue(expected > 0 && tile.getResource(UniversalMagicResources.COMMON) == 3250 + expected
                        && !tile.hasPaidContainer(),
                "The beneficial lingering potion did not produce its actual quota");
        helper.succeed();
    }


    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void resourceEssenceConvertsCommonMagicIntoAllFourChannels(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.forbiddenArcanusIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var tile = placeResource(helper);
        var common = UniversalMagicResources.COMMON;
        var ids = com.example.mekanismmagic.integration.common.resource.EssenceResources.IDS;
        var host = helper.getLevel().getCapability(com.example.mekanismmagic.integration.common.resource.EssenceResourceCapabilities.ESSENCE,
                tile.getBlockPos(), Direction.EAST);
        helper.assertTrue(host == tile && ids.size() == 4, "Missing essence pipe capability or an essence channel");
        for (int channel = 0; channel < ids.size(); channel++) {
            selectExchange(helper, tile, common, ids.get(channel));
            var exchange = tile.getSelectedProduction().exchange();
            helper.assertTrue(tile.insertResource(common, exchange.inputAmount(), false) == exchange.inputAmount(),
                    "The exchange did not take the exact Common Magic cost");
            for (int tick = 0; tick < 45; tick++) tile.onUpdateServer();
            helper.assertTrue(tile.getResource(common) == 0 && tile.getStoredEssence(channel) == exchange.outputAmount(),
                    "The exchange lost its Common Magic payment or filled the wrong essence");
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void resourceEssenceVesselsReserveAndRefundOnlyTheirTypedBalance(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.forbiddenArcanusIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var tile = placeResource(helper);
        var registry = helper.getLevel().registryAccess();
        int channel = com.example.mekanismmagic.integration.common.resource.EssenceResources.BLOOD;
        var mode = essenceMode(channel);
        selectResourceMode(helper, tile, mode);
        tile.getNativeEnergyContainer().setEnergy(0);
        var empty = new ItemStack(com.stal111.forbidden_arcanus.core.init.ModItems.TEST_TUBE.get());
        empty.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal("Original tube"));
        int needed = com.example.mekanismmagic.integration.forbiddenarcanus.NativeEssenceVessel261Bridge.pointsToFill(empty, channel);
        var input = tile.getLogicalSlot(0);
        var output = tile.getLogicalSlot(NativeMagicMachineBlockEntity.OUTPUT_SLOT);
        input.setStack(empty.copy());
        var execute = mekanism.api.Action.EXECUTE;
        helper.assertTrue(needed > 0 && tile.insertEssence(channel, needed - 1, execute) == needed - 1
                        && tile.insertEssence(0, 1, execute) == 0 && tile.extractEssence(channel, needed, execute) == 0,
                "The vessel did not limit and reserve its own essence channel");
        tile.onUpdateServer();
        helper.assertTrue(!tile.hasPaidContainer() && output.isEmpty() && ItemStack.matches(input.getStack(), empty),
                "The resource machine exported a partial vessel");
        helper.assertTrue(tile.insertEssence(channel, 20, execute) == 1, "Refill pulled more than the queued vessel needed");
        tile.onUpdateServer();
        helper.assertTrue(tile.hasPaidContainer() && input.isEmpty() && tile.getStoredEssence(channel) == 0,
                "The whole vessel and its points were not debited at start");
        var recovered = normalMachineDrops(tile, helper.getLevel());
        var machine = recovered.stream().filter(stack -> stack.is(tile.getBlockState().getBlock().asItem())).findFirst().orElseThrow();
        helper.assertTrue(recovered.stream().filter(stack -> ItemStack.matches(stack, empty)).count() == 1
                        && machine.get(UniversalMachineRegistries.MAGIC_BANK_COMPONENT).getOrDefault(mode.output(), 0) == needed,
                "Normal teardown did not refund the exact original vessel and typed bank credit");
        tile.loadWithComponents(tile.saveWithoutMetadata(registry), registry);
        int cancel = UniversalMagicResourceBlockEntity.PRODUCTION_CANCEL_BUTTON;
        helper.assertTrue(tile.handleProductionButton(cancel) && !tile.handleProductionButton(cancel),
                "The reloaded fill could not be canceled once");
        tile.onUpdateServer();
        helper.assertTrue(ItemStack.matches(output.getStack(), empty) && tile.getStoredEssence(channel) == needed,
                "Cancellation replayed an output or refunded the wrong bank");
        output.setEmpty();
        input.setStack(empty.copy());
        selectResourceMode(helper, tile, mode);
        for (int i = 0; i <= UniversalForbiddenEssence.VESSEL_TICKS; i++) tile.onUpdateServer();
        helper.assertTrue(com.example.mekanismmagic.integration.forbiddenarcanus.NativeEssenceVessel261Bridge
                        .isFullVesselForChannel(output.getStack(), channel)
                        && output.getStack().getHoverName().equals(empty.getHoverName()) && tile.getStoredEssence(channel) == 0,
                "The completed native vessel lost its components or retained the points");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void resourceEssenceFluidsShareTheBankWhenPackagedFaaIsPresent(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.forbiddenArcanusIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var tile = placeResource(helper);
        var level = helper.getLevel();
        var cap = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, tile.getBlockPos(), Direction.UP);
        int baseTanks = com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled() ? 3 : 1;
        if (!com.example.mekanismmagic.integration.forbiddenarcanus.EssenceFluidCodec.available()) {
            helper.assertTrue(cap == null || cap.getTanks() == baseTanks, "Missing PackagedFAA exposed a phantom essence tank");
            helper.succeed();
            return;
        }
        int channel = com.example.mekanismmagic.integration.common.resource.EssenceResources.AUREAL;
        var mode = essenceMode(channel);
        selectResourceMode(helper, tile, mode);
        var source = com.example.mekanismmagic.integration.forbiddenarcanus.EssenceFluidCodec.canonicalStack(channel, 12);
        var other = com.example.mekanismmagic.integration.forbiddenarcanus.EssenceFluidCodec.canonicalStack(2, 12);
        var execute = net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
        helper.assertTrue(cap != null && cap.getTanks() == baseTanks + 4 && cap.fill(source, execute) == 0,
                "The pipe-less mode could receive AE or fluid input without a vessel demand");
        tile.getLogicalSlot(0).setStack(new ItemStack(com.stal111.forbidden_arcanus.core.init.ModItems.UTREM_JAR.get()));
        helper.assertTrue(cap.fill(other, execute) == 0 && cap.fill(source, execute) == 12
                        && tile.getStoredEssence(channel) == 12 && cap.drain(source, execute).isEmpty(),
                "The fluid port failed to filter channel or reserve its vessel balance");
        tile.getLogicalSlot(0).setEmpty();
        helper.assertTrue(cap.drain(4, execute).getAmount() == 4 && cap.getFluidInTank(1).getAmount() == 8
                        && tile.extractEssence(channel, 8, mekanism.api.Action.EXECUTE) == 8 && cap.getFluidInTank(1).isEmpty(),
                "Fluid and scalar pipe paths used separate points");
        selectExchange(helper, tile, UniversalMagicResources.COMMON, mode.output());
        helper.assertTrue(tile.insertResource(UniversalMagicResources.COMMON, 30, false) == 30,
                "The original conversion route could not accept Common Magic");
        for (int i = 0; i < 40; i++) tile.onUpdateServer();
        var made = cap.drain(30, execute);
        helper.assertTrue(made.getAmount() == 30 && made.getFluid() == source.getFluid() && tile.getStoredEssence(channel) == 0,
                "The old scalar conversion was bypassed or changed identity");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 180)
    public static void physicalMagicPipeMovesConvertedEssenceIntoLegacyForge(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.forbiddenArcanusIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var donor = placeResource(helper);
        int channel = com.example.mekanismmagic.integration.common.resource.EssenceResources.AUREAL;
        selectExchange(helper, donor, UniversalMagicResources.COMMON, essenceMode(channel).output());
        var pipePosition = POS.west();
        var targetPosition = pipePosition.west();
        helper.setBlock(pipePosition, com.example.mekanismmagic.integration.common.network.MagicPipeRegistries.MAGIC_SOURCE_PIPE_BLOCK.get());
        helper.setBlock(targetPosition, com.example.mekanismmagic.integration.forbiddenarcanus.ForbiddenArcanusRegistries.HEPHAESTUS_FORGE_PROCESSOR_BLOCK.get());
        var pipe = ((com.example.mekanismmagic.integration.arsnouveau.MagicSourcePipeBlockEntity)
                helper.getBlockEntity(pipePosition)).getTransmitter();
        pipe.setConnectionTypeRaw(Direction.EAST, mekanism.common.lib.transmitter.ConnectionType.PULL);
        pipe.onModeChange(Direction.EAST);
        pipe.setConnectionTypeRaw(Direction.WEST, mekanism.common.lib.transmitter.ConnectionType.PUSH);
        pipe.onModeChange(Direction.WEST);
        var target = (com.example.mekanismmagic.integration.forbiddenarcanus.HephaestusForgeProcessorBlockEntity)
                helper.getBlockEntity(targetPosition);
        var exchange = donor.getSelectedProduction().exchange();
        donor.insertResource(UniversalMagicResources.COMMON, exchange.inputAmount(), false);
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(target.getStoredEssence(channel) == exchange.outputAmount()
                        && donor.getStoredEssence(channel) == 0 && target.getStoredEssence(1) == 0,
                "The real pipe did not transfer the exact resource-machine output to the selected forge channel"))
                .thenSucceed();
    }

    private static UniversalMagicResourceBlockEntity.ProductionMode essenceMode(int channel) {
        var id = com.example.mekanismmagic.integration.common.resource.EssenceResources.IDS.get(channel);
        return UniversalMagicResourceBlockEntity.availableProduction().stream()
                .filter(mode -> mode.kind() == UniversalMagicResourceBlockEntity.ProductionKind.ESSENCE && id.equals(mode.output()))
                .findFirst().orElseThrow();
    }


    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void universalForgePaysEveryExactTierAndKeepsTransmutedEquipment(GameTestHelper helper) {
        var level = helper.getLevel();
        var registry = level.registryAccess();
        var catalog = ForbiddenRecipeDisplayCatalog.read(level.getRecipeManager(), registry);
        var tile = place(helper, UniversalMachineProfile.ASSEMBLY);
        var unavailable = catalog.rituals().stream().filter(row -> row.upgradeTier() == 3).findFirst().orElseThrow();
        helper.assertTrue(tile.lockFromCatalog(unavailable.recipe().id(), UniversalProcessRecipe.DEFAULT_BRANCH),
                "The forge branch must still be lockable for pipe input at the wrong tier");
        putForgeInputs(tile, unavailable, unavailable.examples().getFirst().input());
        tile.insertResource(UniversalMagicResources.COMMON, 100_000, false);
        tick(tile, 4);
        helper.assertTrue(!tile.hasPaidTask() && tile.getForgeTier() == 1 && !input(tile, 0).isEmpty(),
                "The machine skipped an exact native prerequisite tier");
        for (int i = 0; i < 9; i++) input(tile, i).setEmpty();
        for (int tier = 2; tier <= 5; tier++) {
            int target = tier;
            var row = catalog.rituals().stream().filter(ritual -> ritual.upgradeTier() == target).findFirst().orElseThrow();
            var id = row.recipe().id();
            helper.assertTrue(tile.lockFromCatalog(id, UniversalProcessRecipe.DEFAULT_BRANCH),
                    "A native tier branch is missing from the lock catalog");
            putForgeInputs(tile, row, row.examples().getFirst().input());
            fillEnergy(tile);
            startPaidProcess(helper, tile, id);
            var work = savedPaidProcess(helper, tile);
            helper.assertTrue(work.upgradeTier() == tier && work.output().isEmpty() && work.magic() > 0,
                    "Tier progression did not use a paid, itemless step");
            tile.loadWithComponents(tile.saveWithoutMetadata(registry), registry);
            tick(tile, work.ticks() + 2);
            helper.assertTrue(tile.getForgeTier() == tier && output(tile).isEmpty() && !tile.hasPaidTask(),
                    "Native tier progression did not settle once after reload");
        }
        var transmute = catalog.rituals().stream().filter(row -> row.recipe().id().getPath().equals("draco_arcanus_boots")).findFirst().orElseThrow();
        var id = transmute.recipe().id();
        helper.assertTrue(tile.lockFromCatalog(id, UniversalProcessRecipe.DEFAULT_BRANCH), "The component-bearing transmutation is not lockable");
        var boots = transmute.examples().getFirst().input();
        var name = Component.literal("Owned Netherite Boots");
        boots.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, name);
        boots.setDamageValue(24);
        var expected = com.example.mekanismmagic.integration.forbiddenarcanus.HephaestusForge261Bridge
                .previewRitual(registry, id, boots, 5).orElseThrow();
        var offered = forgeParts(transmute, boots).stream().map(UniversalPrototypeGameTests::aeStack).toList();
        var incorrect = expected.copy();
        incorrect.remove(DataComponents.CUSTOM_NAME);
        helper.assertTrue(!offerProcessingPattern(tile, offered, List.of(aeStack(incorrect))) && !tile.hasAnyRecipeInput(),
                "The forge admitted a result that omitted the equipment's name");
        helper.assertTrue(offerProcessingPattern(tile, offered, List.of(aeStack(expected))), "AE rejected the exact transmutation");
        fillEnergy(tile);
        untilOutput(helper, tile, 1);
        helper.assertTrue(ItemStack.matches(expected, output(tile).getStack())
                        && name.equals(output(tile).getStack().get(net.minecraft.core.component.DataComponents.CUSTOM_NAME)),
                "The migrated ritual discarded the actual equipment's components");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void highTierForgeUsesTheFourthEnhancerAndKeepsItThroughFactoryUpgrade(GameTestHelper helper) {
        var level = helper.getLevel();
        var registry = level.registryAccess();
        var row = ForbiddenRecipeDisplayCatalog.read(level.getRecipeManager(), registry).rituals().stream()
                .filter(entry -> entry.recipe().id().getPath().equals("soul_binding_crystal")).findFirst().orElseThrow();
        var single = place(helper, UniversalMachineProfile.ASSEMBLY);
        var saved = single.saveWithoutMetadata(registry);
        saved.putInt("universal_forge_tier", 4);
        single.loadWithComponents(saved, registry);
        var slot = UniversalMediaRef.FIRST_EXTRA + 1;
        var actualEnhancer = row.enhancers().getFirst().getFirst().copyWithCount(1);
        var id = row.recipe().id();
        helper.assertTrue(single.getForgeTier() == 4 && !single.hasPaidTask(),
                "Reloading an idle forge invented a paid operation or changed its tier");
        var inputs = forgeParts(row, row.examples().getFirst().input()).stream().map(UniversalPrototypeGameTests::aeStack).toList();
        var promised = List.of(aeStack(row.examples().getFirst().output()));
        helper.assertTrue(!offerProcessingPattern(single, inputs, promised) && !single.hasAnyRecipeInput(),
                "AE fell through to ordinary insertion without the required enhancer");
        helper.assertTrue(single.lockFromCatalog(id, UniversalProcessRecipe.DEFAULT_BRANCH), "Could not lock the native enhancer branch");
        single.getLogicalSlot(slot).setStack(actualEnhancer.copy());
        helper.assertTrue(offerProcessingPattern(single, inputs, promised), "AE rejected the actual fourth enhancer");
        single.insertResource(UniversalMagicResources.COMMON, 10_000, false);
        fillEnergy(single);
        startPaidProcess(helper, single, id);
        var task = savedPaidProcess(helper, single);
        helper.assertTrue(task.media().getOrDefault(slot, 0) == 1, "The fourth enhancer did not enter the paid reservation");
        var upgraded = single.getUpgradeData(registry);
        helper.setBlock(POS, UniversalFactoryRegistries.basicBlock(UniversalMachineProfile.ASSEMBLY).get());
        var factory = (UniversalFactoryBlockEntity) helper.getBlockEntity(POS);
        factory.parseUpgradeData(registry, upgraded);
        helper.assertTrue(factory.getForgeTier() == 4 && factory.hasPaidTask(0)
                        && factory.getLogicalSlot(slot).extractItem(1, mekanism.api.Action.SIMULATE, mekanism.api.AutomationType.MANUAL).isEmpty(),
                "Factory upgrade lost the paid forge tier or exposed its held enhancer");
        factory.getNativeEnergyContainer().setEnergy(factory.getNativeEnergyContainer().getMaxEnergy());
        for (int i = 0; i <= task.ticks(); i++) factory.onUpdateServer();
        helper.assertTrue(factory.sharedOutputs().stream().anyMatch(out -> ItemStack.matches(out.getStack(), task.output()))
                        && ItemStack.matches(factory.getLogicalSlot(slot).getStack(), actualEnhancer),
                "The upgraded factory could not settle the retained-enhancer ritual");
        factory.sharedOutputs().forEach(IInventorySlot::setEmpty);
        factory.insertResource(UniversalMagicResources.COMMON, 10_000, false);
        helper.assertTrue(offerProcessingPattern(factory, inputs, promised), "The factory did not admit the next exact order");
        for (int i = 0; i <= task.ticks() + 2; i++) factory.onUpdateServer();
        helper.assertTrue(factory.sharedOutputs().stream().anyMatch(out -> ItemStack.matches(out.getStack(), task.output()))
                        && ItemStack.matches(factory.getLogicalSlot(slot).getStack(), actualEnhancer),
                "The factory's direct AE order did not pay and settle the original native recipe");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void clibanoAeExperienceOnlySettlesCompletedBatchesAndRetainsTheFraction(GameTestHelper helper) {
        var level = helper.getLevel();
        var id = ResourceLocation.parse("forbidden_arcanus:clibano_combustion/diamond_from_clibano_combustion");
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.CONVERSION);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()), "The native recipe was not lockable");
        var ore = new ItemStack(Items.DIAMOND_ORE);
        var inputOrder = List.of(aeStack(ore));
        var outputOrder = List.of(aeStack(new ItemStack(Items.DIAMOND)));
        helper.assertTrue(offerProcessingPattern(tile, inputOrder, outputOrder), "Ordinary fire lost its fixed AE recipe");
        startPaidProcess(helper, tile, id);
        helper.assertTrue(savedPaidProcess(helper, tile).experience() == 0.5
                        && tile.handleRecipeButton(UniversalMagicRecipeControls.CANCEL_BUTTON),
                "The paid job was missing its original credit or couldn't be canceled");
        var returns = input(tile, UniversalMagicMachineBlockEntity.RETURN_SLOT);
        helper.assertTrue(ItemStack.matches(returns.getStack(), ore)
                        && tile.saveWithoutMetadata(level.registryAccess()).getCompound(UniversalProcessResidues.TAG).isEmpty(),
                "Cancellation converted an unfinished credit into experience");
        returns.setEmpty();

        helper.assertTrue(offerProcessingPattern(tile, inputOrder, outputOrder), "The replacement job could not be admitted");
        untilOutput(helper, tile, 1);
        var saved = tile.saveWithoutMetadata(level.registryAccess());
        helper.assertTrue(returns.isEmpty() && saved.getCompound(UniversalProcessResidues.TAG).getString("experience_remainder").equals("0.5"),
                "The first complete operation did not save its half point");
        helper.assertTrue(offerProcessingPattern(tile, inputOrder, outputOrder), "An idle machine could not admit the second exact order");
        startPaidProcess(helper, tile, id);
        tile.loadWithComponents(tile.saveWithoutMetadata(level.registryAccess()), level.registryAccess());
        untilOutput(helper, tile, 2);
        tick(tile, 10);
        helper.assertTrue(xpetrifiedPoints(returns.getStack()) == 1 && returns.getCount() == 1
                        && tile.saveWithoutMetadata(level.registryAccess()).getCompound(UniversalProcessResidues.TAG).isEmpty(),
                "Reload duplicated, dropped or rounded the earned XP incorrectly");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void clibanoExperienceCarrySurvivesARealFactoryUpgrade(GameTestHelper helper) {
        var registry = helper.getLevel().registryAccess();
        var id = ResourceLocation.parse("forbidden_arcanus:clibano_combustion/diamond_from_clibano_combustion");
        var recipe = UniversalProcessRecipe.find(helper.getLevel(), id).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.CONVERSION);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()), "The starting machine could not lock the native fire");
        input(tile, 0).setStack(new ItemStack(Items.DIAMOND_ORE));
        untilOutput(helper, tile, 1);
        var snapshot = tile.getUpgradeData(registry);
        helper.setBlock(POS, UniversalFactoryRegistries.basicBlock(UniversalMachineProfile.CONVERSION).get());
        var factory = (UniversalFactoryBlockEntity) helper.getBlockEntity(POS);
        factory.parseUpgradeData(registry, snapshot);
        factory.getNativeEnergyContainer().setEnergy(factory.getNativeEnergyContainer().getMaxEnergy());
        factory.sharedInputs().getFirst().setStack(new ItemStack(Items.DIAMOND_ORE));
        for (int i = 0; i <= recipe.duration() + 2; i++) factory.onUpdateServer();
        helper.assertTrue(factory.sharedOutputs().stream().map(IInventorySlot::getStack)
                        .mapToInt(UniversalPrototypeGameTests::xpetrifiedPoints).sum() == 1,
                "The installed factory dropped the saved fractional credit or emitted more than it earned");
        helper.succeed();
    }

    private static int xpetrifiedPoints(ItemStack stack) {
        if (!stack.is(BuiltInRegistries.ITEM.get(ResourceLocation.parse("forbidden_arcanus:xpetrified_orb")))) return 0;
        return com.stal111.forbidden_arcanus.common.essence.EssenceHelper.getEssenceAmount(stack,
                com.stal111.forbidden_arcanus.common.block.entity.forge.essence.EssenceType.EXPERIENCE) * stack.getCount();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void clibanoSpecialFirePaysOnceAndCombinesNativeResidueAfterReload(GameTestHelper helper) {
        var level = helper.getLevel();
        var registry = level.registryAccess();
        var original = ResourceLocation.parse("mekanism_magic:test_clibano_requires_soul_fire");
        var soulId = UniversalClibanoProcesses.branchId(original, FireType.SOUL_FIRE);
        var enchantedId = UniversalClibanoProcesses.branchId(original, FireType.ENCHANTED_FIRE);
        var soul = UniversalProcessRecipe.find(level, soulId).orElseThrow();
        var enchanted = UniversalProcessRecipe.find(level, enchantedId).orElseThrow();
        helper.assertTrue(UniversalProcessRecipe.find(level, original).isEmpty() && soul.duration() != enchanted.duration(),
                "The native fire requirement or distinct cooking times were collapsed");
        var tile = place(helper, UniversalMachineProfile.CONVERSION);
        helper.assertTrue(tile.lockFromCatalog(enchantedId, enchanted.branch()), "The exact enchanted fire branch could not be locked");
        var catalyst = tile.getLogicalSlot(UniversalMediaRef.DEDICATED[1]);
        var wrongFire = soul.media().getFirst().ingredient().getItems()[0].copyWithCount(1);
        var rightFire = enchanted.media().getFirst().ingredient().getItems()[0].copyWithCount(1);
        catalyst.setStack(wrongFire);
        tile.insertResource(UniversalMagicResources.COMMON, 2, false);
        input(tile, 0).setStack(new ItemStack(Items.HEART_OF_THE_SEA));
        tick(tile, 4);
        helper.assertTrue(!tile.hasPaidTask() && input(tile, 0).getCount() == 1,
                "A mismatched flame started the explicitly locked branch");
        catalyst.setStack(rightFire.copy());
        var baseline = tile.saveWithoutMetadata(registry);
        var residues = new net.minecraft.nbt.CompoundTag();
        residues.putInt("forbidden_arcanus:iron", 8);
        baseline.put(UniversalProcessResidues.TAG, residues);
        tile.loadWithComponents(baseline, registry);
        startPaidProcess(helper, tile, enchantedId);
        var work = savedPaidProcess(helper, tile);
        helper.assertTrue(work.residue() != null && work.ticks() == enchanted.duration()
                        && work.residue().required() == 9 && work.magic() == 1
                        && catalyst.extractItem(1, mekanism.api.Action.SIMULATE, mekanism.api.AutomationType.MANUAL).isEmpty(),
                "The first residue draw was not fixed in the paid snapshot");
        tile.loadWithComponents(tile.saveWithoutMetadata(registry), registry);
        untilOutput(helper, tile, 1);
        var combined = input(tile, UniversalMagicMachineBlockEntity.RETURN_SLOT);
        helper.assertTrue(ItemStack.matches(work.residue().result(), combined.getStack())
                        && output(tile).getStack().is(Items.PRISMARINE_CRYSTALS)
                        && ItemStack.matches(catalyst.getStack(), rightFire)
                        && tile.saveWithoutMetadata(registry).getCompound(UniversalProcessResidues.TAG).isEmpty(),
                "Reload rerolled the residue or failed to combine the ninth native unit exactly once");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void clibanoExactSpecialFireRejectsResidueAndRequiresTheActualFlame(GameTestHelper helper) {
        var level = helper.getLevel();
        var original = ResourceLocation.parse("mekanism_magic:test_clibano_exact_soul_fire");
        for (var fire : List.of(FireType.SOUL_FIRE, FireType.ENCHANTED_FIRE)) {
            var id = UniversalClibanoProcesses.branchId(original, fire);
            var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
            var tile = place(helper, UniversalMachineProfile.CONVERSION);
            helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()), "A precise fire branch could not be locked");
            var offered = List.of(aeStack(new ItemStack(Items.PRISMARINE_SHARD)));
            var promised = List.of(aeStack(recipe.result()));
            helper.assertFalse(offerProcessingPattern(tile, offered, promised), "An exact fire order used a missing flame");
            var flame = recipe.media().getFirst().ingredient().getItems()[0].copyWithCount(1);
            var slot = input(tile, UniversalMediaRef.DEDICATED[1]);
            slot.setStack(flame.copy());
            helper.assertTrue(offerProcessingPattern(tile, offered, promised), "The configured precise fire rejected the exact pattern");
            tile.insertResource(UniversalMagicResources.COMMON, 1, false);
            startPaidProcess(helper, tile, id);
            var paid = savedPaidProcess(helper, tile);
            helper.assertTrue(paid.residue() == null && paid.experience() == 0 && paid.ticks() == recipe.duration(),
                    "The precise fire introduced unfunded residue, experience or cooking time");
            untilOutput(helper, tile, 1);
            helper.assertTrue(ItemStack.matches(output(tile).getStack(), recipe.result()) && ItemStack.matches(slot.getStack(), flame),
                    "The precise fire lost either its actual output or retained flame");
        }
        var residue = ResourceLocation.parse("mekanism_magic:test_clibano_requires_soul_fire");
        var id = UniversalClibanoProcesses.branchId(residue, FireType.ENCHANTED_FIRE);
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.CONVERSION);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()), "Existing residue recipe was not lockable");
        input(tile, UniversalMediaRef.DEDICATED[0]).setStack(recipe.media().getFirst().ingredient().getItems()[0]);
        helper.assertFalse(offerProcessingPattern(tile, List.of(aeStack(new ItemStack(Items.HEART_OF_THE_SEA))),
                List.of(aeStack(recipe.result()))), "A state-dependent residue was admitted as a fixed result");
        helper.succeed();
    }

    private static void putForgeInputs(UniversalMagicMachineBlockEntity tile,
            ForbiddenRecipeDisplayCatalog.RitualDisplay row, ItemStack main) {
        var parts = forgeParts(row, main);
        for (int slot = 0; slot < parts.size(); slot++) input(tile, slot).setStack(parts.get(slot));
    }

    private static List<ItemStack> forgeParts(ForbiddenRecipeDisplayCatalog.RitualDisplay row, ItemStack main) {
        var parts = new ArrayList<ItemStack>();
        parts.add(main.copy());
        for (var demand : row.recipe().inputs()) {
            parts.add(demand.ingredient().examples().getFirst().copyWithCount(demand.amount()));
        }
        return parts;
    }


    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void astralPaidPoolKeepsItsNativeFluidRollAndDelay(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var id = ResourceLocation.parse("mekanism_magic:astral_infusion_pool/astralsorcery/infusion/resonating_gem");
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
        var ordinaryId = ResourceLocation.parse("astralsorcery:infusion/resonating_gem");
        var ordinary = UniversalProcessRecipe.find(level, ordinaryId).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.CONVERSION);
        // The opt-in 12-bucket branch must not block the same input's ordinary small-batch route.
        input(tile, 0).setStack(ItemsAS.AQUAMARINE.toStack());
        payAstralStock(helper, tile, ordinary);
        startPaidProcess(helper, tile, ordinaryId);
        helper.assertTrue(tile.handleRecipeButton(UniversalMagicRecipeControls.CANCEL_BUTTON),
                "The default infusion failed to produce a separately cancelable payment");

        tile = place(helper, UniversalMachineProfile.CONVERSION);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()), "The alternate native pool branch could not be selected");
        var offered = List.of(aeStack(ItemsAS.AQUAMARINE.toStack()));
        var promised = List.of(aeStack(recipe.result()));
        helper.assertFalse(offerProcessingPattern(tile, offered, promised), "A dry pool accepted a deterministic sample");
        payAstralStock(helper, tile, recipe);
        helper.assertTrue(offerProcessingPattern(tile, offered, promised), "AE rejected the real prefilled pool");
        startPaidProcess(helper, tile, id);
        var work = savedPaidProcess(helper, tile);
        int paid = work.fluid().paid().stream().mapToInt(net.neoforged.neoforge.fluids.FluidStack::getAmount).sum();
        int returned = work.fluid().refundedOnSuccess().stream().mapToInt(net.neoforged.neoforge.fluids.FluidStack::getAmount).sum();
        helper.assertTrue(paid == 12_000 && returned == 11_000 && work.ticks() >= recipe.duration() && !recipe.matchesExactInputs(
                        List.of(ItemsAS.AQUAMARINE.toStack()), List.of(recipe.fluids().getFirst().stock())),
                "The real pool did not capture its working volume, first-success cost or dynamic pattern boundary");
        var registries = level.registryAccess();
        tile.loadWithComponents(tile.saveWithoutMetadata(registries), registries);
        untilOutput(helper, tile, 1);
        helper.assertTrue(ItemStack.matches(work.output(), output(tile).getStack())
                        && tile.fluids().stack(0).getAmount() == returned && !tile.hasPaidTask(),
                "Reload changed the paid result or the exact amount returned to the input tank");
        output(tile).setEmpty();
        helper.assertFalse(offerProcessingPattern(tile, offered, promised), "A partially depleted pool admitted a second recipe");
        var dose = recipe.fluids().getFirst().stock().copyWithAmount(1_000);
        helper.assertTrue(tile.fluids().port(true, false)
                        .fill(dose, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE) == 1_000
                        && offerProcessingPattern(tile, offered, promised),
                "Refilling the native pool did not admit the next AE batch");
        tile.insertResource(UniversalMagicResources.COMMON, recipe.magic(), false);
        untilOutput(helper, tile, 1);
        helper.assertTrue(tile.fluids().stack(0).getAmount() == returned, "The second infusion did not preserve its unused fluid");
        var plan = com.example.mekanismmagic.integration.astralsorcery.StarlightInfusionMath.planPool(
                net.minecraft.util.RandomSource.create(5), 0.001F, true, 2_000);
        helper.assertTrue(plan.delay() > 0 && plan.fluidCost() >= 1_000 && plan.fluidCost() % 1_000 == 0,
                "The native first success did not include retry time or whole source costs");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void astralImmersionAeCanReuseItsReturnedStarlight(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var id = ResourceLocation.parse("astralsorcery:liquid_starlight/infused_wood");
        var recipe = UniversalProcessRecipe.find(helper.getLevel(), id).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.CONVERSION);
        var material = List.of(aeStack(new ItemStack(Items.OAK_LOG)));
        var promised = List.of(aeStack(recipe.result()));
        var stock = recipe.fluids().getFirst().stock();
        var sent = new appeng.api.stacks.GenericStack(appeng.api.stacks.AEFluidKey.of(stock), stock.getAmount());
        helper.assertTrue(!offerProcessingPattern(tile, material, promised) && !tile.hasAnyRecipeInput(),
                "An unlocked machine staged the wood without working liquid");
        helper.assertTrue(offerProcessingPattern(tile, List.of(material.getFirst(), sent), promised),
                "An existing pattern that explicitly supplies the working liquid was rejected");
        tile.insertResource(UniversalMagicResources.COMMON, recipe.magic() * 2, false);
        untilOutput(helper, tile, recipe.result().getCount());
        output(tile).setEmpty();
        helper.assertTrue(!offerProcessingPattern(tile, material, List.of(aeStack(recipe.result().copyWithCount(2))))
                        && tile.mekanismMagicPatternInputs().stream().allMatch(IInventorySlot::isEmpty),
                "The working-liquid route accepted the wrong declared output count");
        helper.assertTrue(tile.fluids().stack(0).getAmount() == stock.getAmount()
                        && offerProcessingPattern(tile, material, promised), "The machine rejected its own retained liquid");
        untilOutput(helper, tile, recipe.result().getCount());
        helper.assertTrue(tile.fluids().stack(0).getAmount() == stock.getAmount(), "A repeated recipe spent reusable liquid");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void astralDualLiquidCanBeLockedFromTheMachinePicker(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var id = ResourceLocation.parse("mekanism_magic:astral_reaction_pool/minecraft/lava/minecraft/water/pair_14");
        var tile = place(helper, UniversalMachineProfile.ASSEMBLY);
        var factoryPos = POS.east(2);
        helper.setBlock(factoryPos, UniversalFactoryRegistries.basicBlock(UniversalMachineProfile.ASSEMBLY).get());
        var factory = (UniversalFactoryBlockEntity) helper.getBlockEntity(factoryPos);
        for (var machine : List.<UniversalOrderHost>of(tile, factory)) {
            var port = machine.fluids().port(true, false);
            for (var fluid : List.of(net.minecraft.world.level.material.Fluids.WATER, net.minecraft.world.level.material.Fluids.LAVA)) {
                var stack = new net.neoforged.neoforge.fluids.FluidStack(fluid, 6);
                helper.assertTrue(port.fill(stack, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE) == 6,
                        "Missing reactant for the fluid-only recipe");
            }
        }
        tile.onUpdateServer();
        factory.onUpdateServer();
        var single = tile.recipeSelection().options().stream().filter(o -> o.recipe().equals(id)).findFirst().orElseThrow();
        var shared = factory.factorySelection().options().stream().filter(o -> o.recipe().equals(id)).findFirst().orElseThrow();
        helper.assertTrue(tile.handleRecipeButton(UniversalRecipeSelection.button(0, single.token(), true))
                        && factory.handleRecipeButton(UniversalRecipeSelection.button(0, shared.token(), true))
                        && id.equals(tile.recipeSelection().lockId()) && id.equals(factory.factorySelection().lockId()),
                "The picker rejected a valid reaction solely because it has no item inputs");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void astralWeightedLiquidsRespectTheActualVolumeAndRetainTheChosenBranch(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var id = ResourceLocation.parse("mekanism_magic:astral_reaction_pool/minecraft/lava/minecraft/water/pair_14");
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.ASSEMBLY);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()), "The water-lava weighted pool was missing from the catalog");
        var port = tile.fluids().port(true, false);
        var water = new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 6);
        var lava = new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.LAVA, 6);
        var execute = net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
        helper.assertTrue(port.fill(water, execute) == 6 && port.fill(lava, execute) == 6,
                "Reversed fluid input order did not accept both real reactants");
        tile.insertResource(UniversalMagicResources.COMMON, 1, false);
        startPaidProcess(helper, tile, id);
        var paid = savedPaidProcess(helper, tile);
        helper.assertTrue((paid.output().is(Items.STONE) || paid.output().is(Items.COBBLESTONE))
                        && paid.fluid().paid().size() == 2
                        && paid.fluid().paid().stream().allMatch(stack -> stack.getAmount() == 6)
                        && !recipe.matchesExactInputs(List.of(), List.of(water, lava)),
                "The low-volume pool admitted the 100 mB obsidian branch or advertised a fixed result");
        var registries = level.registryAccess();
        tile.loadWithComponents(tile.saveWithoutMetadata(registries), registries);
        untilOutput(helper, tile, 1);
        var first = tile.fluids().stack(0);
        var second = tile.fluids().stack(1);
        for (var fluid : List.of(water, lava)) {
            var expected = paid.fluid().refundedOnSuccess().stream()
                    .filter(stock -> net.neoforged.neoforge.fluids.FluidStack.isSameFluidSameComponents(stock, fluid))
                    .mapToInt(net.neoforged.neoforge.fluids.FluidStack::getAmount).sum();
            int actual = (first.getFluid() == fluid.getFluid() ? first.getAmount() : 0)
                    + (second.getFluid() == fluid.getFluid() ? second.getAmount() : 0);
            helper.assertTrue(expected == actual, "The reload rerolled one fluid's independent consume chance");
        }
        helper.assertTrue(ItemStack.matches(paid.output(), output(tile).getStack()) && tile.getResource(UniversalMagicResources.COMMON) == 0,
                "The native weighted item selection was not retained");
        helper.succeed();
    }


    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void astralFocalBlockTagAndExactAeOrderUseTheLockedNativeBranch(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) { helper.succeed(); return; }
        var level = helper.getLevel();
        var id = ResourceLocation.parse("astralsorcery:focal_transmutation/starmetal_ore");
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow(() -> new AssertionError("Missing native projection " + id));
        var combination = UniversalProcessRecipe.find(level, ResourceLocation.parse("astralsorcery:focal_combine/starmetal_ore"))
                .orElseThrow(() -> new AssertionError("Missing focal combine starmetal"));

        var ore = new ItemStack(Items.DEEPSLATE_IRON_ORE);
        var result = recipe.result();
        helper.assertTrue(recipe.matchesExactInputs(List.of(ore), List.of()) &&
                        combination.matchesExactInputs(List.of(ore), List.of()) && ItemStack.matches(result, combination.result()),
                "The UI example narrowed the real block tag, or the two native orders no longer share an exact signature");
        var named = ore.copy();
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Preserve this block"));
        helper.assertFalse(recipe.matchesExactInputs(List.of(named), List.of()), "A named block lost components in fixed transmutation");

        var tile = place(helper, UniversalMachineProfile.RITUAL);
        var offered = List.of(aeStack(ore));
        var promised = List.of(aeStack(result));
        helper.assertTrue(!offerProcessingPattern(tile, offered, promised) && input(tile, 0).isEmpty(),
                "AE silently picked between two identical but distinct native branches");
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()), "The block predicate route could not be locked");
        var lens = input(tile, UniversalMediaRef.DEDICATED[0]);
        lens.setStack(recipe.media().getFirst().ingredient().getItems()[0]);
        helper.assertTrue(offerProcessingPattern(tile, offered, promised), "The AE order ignored the explicit focal recipe ID");
        payAstralStock(helper, tile, recipe);
        startPaidProcess(helper, tile, id);
        untilOutput(helper, tile, result.getCount());
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), result) && !lens.isEmpty(),
                "The locked focal transmutation failed to deliver the ore or consumed its lens");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void astralFocalFlowersRequireTheirOwnConstellationInBothBranches(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) { helper.succeed(); return; }
        var level = helper.getLevel();
        for (var path : List.of("focal_transmutation/iris", "focal_combine/iris")) {
            var id = ResourceLocation.fromNamespaceAndPath("astralsorcery", path);
            var recipe = UniversalProcessRecipe.find(level, id).orElseThrow(() -> new AssertionError("Missing native flower projection " + id));
            var tile = place(helper, UniversalMachineProfile.RITUAL);
            helper.assertTrue(recipe.requiresEnvironment() && recipe.media().size() == 2 && tile.lockFromCatalog(id, recipe.branch()),
                    "The native flower did not expose an environment and constellation lock");
            var lens = input(tile, UniversalMediaRef.DEDICATED[0]);
            var focus = input(tile, UniversalMediaRef.DEDICATED[1]);
            lens.setStack(recipe.media().getFirst().ingredient().getItems()[0]);
            var crystal = ItemsAS.ATTUNED_ROCK_CRYSTAL.toStack();
            crystal.set(DataComponentsAS.CRYSTAL_ATTRIBUTES, CrystalAttributesComponent.empty(10, 20)
                    .setAttributeTier(CrystalPropertiesAS.PURITY, 2));
            crystal.set(DataComponentsAS.ATTUNED_CONSTELLATION, new AttunedConstellationComponent(ConstellationsAS.ARMARA.get()));
            var offered = List.of(aeStack(new ItemStack(Items.DANDELION)));
            var promised = List.of(aeStack(recipe.result()));
            tile.getComponent().addUpgrades(com.example.mekanismmagic.upgrade.MagicUpgrades.environment(), 1);
            focus.setStack(crystal.copy());
            helper.assertTrue(!offerProcessingPattern(tile, offered, promised) && input(tile, 0).isEmpty(),
                    "AE admitted a branch with a conflicting crystal");
            input(tile, 0).setStack(new ItemStack(Items.DANDELION));
            payAstralStock(helper, tile, recipe);
            tick(tile, 4);
            helper.assertTrue(!tile.hasPaidTask() && input(tile, 0).getCount() == 1,
                    "The wrong constellation consumed the common flower");
            input(tile, 0).setEmpty();
            crystal.set(DataComponentsAS.ATTUNED_CONSTELLATION, new AttunedConstellationComponent(ConstellationsAS.VICIO.get()));
            focus.setStack(crystal.copy());
            helper.assertTrue(offerProcessingPattern(tile, offered, promised), "The exact flower branch with the proper crystal was rejected");
            startPaidProcess(helper, tile, id);
            helper.assertTrue(savedPaidProcess(helper, tile).media().size() == 2 && tile.occupied(UniversalMediaRef.DEDICATED[1]) == 1,
                    "The paid flower did not reserve its real constellation");
            untilOutput(helper, tile, 1);
            helper.assertTrue(ItemStack.matches(output(tile).getStack(), recipe.result()) && ItemStack.matches(focus.getStack(), crystal),
                    "The wrong flower settled or the focus was consumed");
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void astralFocusedTransmutationRequiresRealFocusedCrystal(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) { helper.succeed(); return; }
        var id = ResourceLocation.parse("astralsorcery:focal_transmutation/end_stone");
        var recipe = UniversalProcessRecipe.find(helper.getLevel(), id).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.RITUAL);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()) && recipe.requiresEnvironment(), "Focused native definition was not lockable");
        input(tile, UniversalMediaRef.DEDICATED[0]).setStack(recipe.media().getFirst().ingredient().getItems()[0]);
        input(tile, 7).setStack(new ItemStack(Items.SANDSTONE));
        payAstralStock(helper, tile, recipe);
        tile.getComponent().addUpgrades(com.example.mekanismmagic.upgrade.MagicUpgrades.environment(), 1);
        tick(tile, 4);
        helper.assertFalse(tile.hasPaidTask(), "The original lens alone bypassed focused starlight");
        var focus = ItemsAS.BLOCK_STARLIGHT_FOCUS_ROCK_CRYSTAL.toStack();
        focus.set(DataComponentsAS.ATTUNED_CONSTELLATION, new AttunedConstellationComponent(ConstellationsAS.VICIO.get()));
        var inventory = input(tile, UniversalMediaRef.DEDICATED[1]);
        inventory.setStack(focus.copy());
        tick(tile, 4);
        helper.assertFalse(tile.hasPaidTask(), "A focus with missing crystal attributes bypassed its physical requirement");
        focus.set(DataComponentsAS.CRYSTAL_ATTRIBUTES, CrystalAttributesComponent.empty(10, 20)
                .setAttributeTier(CrystalPropertiesAS.PURITY, 2));
        inventory.setStack(focus.copy());
        startPaidProcess(helper, tile, id);
        untilOutput(helper, tile, 1);
        helper.assertTrue(output(tile).getStack().is(Items.END_STONE) && ItemStack.matches(inventory.getStack(), focus),
                "The focused recipe lost its reusable crystal or gave the wrong block");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void astralAttunementUsesThePaperAndPreservesRealCrystalComponents(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) { helper.succeed(); return; }
        var level = helper.getLevel();
        var id = ResourceLocation.parse("mekanism_magic:astral_attunement/astralsorcery/vicio/celestial_crystal");
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.RITUAL);
        helper.assertTrue(!recipe.supportsFixedPattern() && recipe.requiresEnvironment() && tile.lockFromCatalog(id, recipe.branch()),
                "Crystal attunement should be lockable and component-sensitive");
        var original = ItemsAS.CELESTIAL_CRYSTAL.toStack();
        original.set(DataComponents.CUSTOM_NAME, Component.literal("The actual crystal"));
        var attributes = CrystalAttributesComponent.empty(10, 20).setAttributeTier(CrystalPropertiesAS.PURITY, 2);
        original.set(DataComponentsAS.CRYSTAL_ATTRIBUTES, attributes);
        var offered = List.of(aeStack(original));
        var expected = com.example.mekanismmagic.integration.astralsorcery.AstralAttunementExecution
                .attuneItem(level.registryAccess(), original, ConstellationsAS.VICIO.get());
        var promised = List.of(aeStack(expected));
        var altar = input(tile, UniversalMediaRef.DEDICATED[0]);
        var paper = input(tile, UniversalMediaRef.DEDICATED[1]);
        altar.setStack(recipe.media().getFirst().ingredient().getItems()[0]);
        paper.setStack(recipe.media().getLast().ingredient().getItems()[0]);
        helper.assertFalse(offerProcessingPattern(tile, offered, promised), "AE attunement bypassed the environment upgrade");
        tile.getComponent().addUpgrades(com.example.mekanismmagic.upgrade.MagicUpgrades.environment(), 1);
        var wrong = ItemsAS.CONSTELLATION_PAPER.toStack();
        wrong.set(DataComponentsAS.CONSTELLATION_PAPER, new ConstellationPaperComponent(ConstellationsAS.ARMARA.get()));
        var right = paper.getStack().copy();
        paper.setStack(wrong);
        helper.assertFalse(offerProcessingPattern(tile, offered, promised), "AE attunement bypassed the selected constellation paper");
        paper.setStack(right.copy());
        helper.assertTrue(!offerProcessingPattern(tile, offered, List.of(aeStack(recipe.result())))
                        && !tile.hasAnyRecipeInput(), "AE attunement accepted a result without the crystal's components");
        helper.assertTrue(offerProcessingPattern(tile, offered, promised), "The exact crystal attunement order was refused");
        tile.insertResource(UniversalMagicResources.COMMON, recipe.magic(), false);
        startPaidProcess(helper, tile, id);
        var paid = savedPaidProcess(helper, tile);
        helper.assertTrue(paid.paidItems().size() == 1 && ItemStack.matches(paid.paidItems().getFirst(), original)
                        && paid.media().size() == 2, "Attunement failed to reserve its altar and paper or did not debit the actual crystal");
        var registries = level.registryAccess();
        tile.loadWithComponents(tile.saveWithoutMetadata(registries), registries);
        untilOutput(helper, tile, 1);
        var output = output(tile).getStack();
        helper.assertTrue(output.is(ItemsAS.ATTUNED_CELESTIAL_CRYSTAL)
                        && attributes.equals(output.get(DataComponentsAS.CRYSTAL_ATTRIBUTES))
                        && original.get(DataComponents.CUSTOM_NAME).equals(output.get(DataComponents.CUSTOM_NAME))
                        && output.get(DataComponentsAS.ATTUNED_CONSTELLATION).getConstellation().orElseThrow().equals(ConstellationsAS.VICIO.get())
                        && ItemStack.matches(paper.getStack(), right) && !altar.isEmpty(),
                "Reload lost the crystal's native name, attunement or attributes, or consumed its media");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void astralWeightedFocalPersistsItsSingleDrawAndExcludesAdjacentPredicates(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) { helper.succeed(); return; }
        var level = helper.getLevel();
        var id = ResourceLocation.parse("mekanism_magic:test_focal_weighted");
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
        helper.assertTrue(UniversalProcessRecipe.find(level, ResourceLocation.parse("mekanism_magic:test_focal_neighbor")).isEmpty()
                        && !recipe.supportsFixedPattern(),
                "A real adjacent block was ignored or a random result was advertised as fixed");
        var tile = place(helper, UniversalMachineProfile.RITUAL);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()), "The weighted pool could not be locked");
        var lens = input(tile, UniversalMediaRef.DEDICATED[0]);
        lens.setStack(recipe.media().getFirst().ingredient().getItems()[0]);
        input(tile, 0).setStack(new ItemStack(Items.CALCITE));
        payAstralStock(helper, tile, recipe);
        startPaidProcess(helper, tile, id);
        var paid = savedPaidProcess(helper, tile);
        helper.assertTrue(paid.output().is(Items.LAPIS_ORE) || paid.output().is(Items.REDSTONE_ORE),
                "The paid result did not come from the native weighted pool");
        var registries = level.registryAccess();
        tile.loadWithComponents(tile.saveWithoutMetadata(registries), registries);
        untilOutput(helper, tile, 1);
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), paid.output()) && !lens.isEmpty(),
                "The weighted result was rerolled or the lens was consumed after reload");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void astralAkashicSingularityKeepsItsOriginalLootAcrossReload(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var id = ResourceLocation.parse("astralsorcery:altar/akashic_singularity_with_generated_artifact_loot");
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.RITUAL);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()) && !recipe.supportsFixedPattern(),
                "The native loot-bearing product must support a lock and remain a component-dependent result");
        var altar = input(tile, UniversalMediaRef.DEDICATED[0]);
        var source = recipe.media().getFirst().ingredient().getItems()[0].copy();
        altar.setStack(source.copy());
        tile.getComponent().addUpgrades(com.example.mekanismmagic.upgrade.MagicUpgrades.environment(), 1);
        var materials = natureOrderParts(recipe);
        helper.assertFalse(offerProcessingPattern(tile, materials.stream().map(UniversalPrototypeGameTests::aeStack).toList(),
                List.of(aeStack(recipe.result()))), "AE accepted a plain singularity as the output of random paid contents");
        for (int slot = 0; slot < materials.size(); slot++) input(tile, slot).setStack(materials.get(slot));
        payAstralStock(helper, tile, recipe);
        startPaidProcess(helper, tile, id);
        var paid = savedPaidProcess(helper, tile);
        var contents = paid.output().get(hellfirepvp.astralsorcery.common.lib.DataComponentsAS.STORED_ITEMS);
        helper.assertTrue(paid.output().is(recipe.result().getItem()) && contents != null && !contents.isEmpty(),
                "The start paid no native loot into the original product's component");
        var registries = level.registryAccess();
        tile.loadWithComponents(tile.saveWithoutMetadata(registries), registries);
        untilOutput(helper, tile, 1);
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), paid.output()) && ItemStack.matches(altar.getStack(), source),
                "Reload changed the generated loot or consumed its physical altar");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void astralIridescentAltarTransfersActualSwordAndSettlesTheFocusOnce(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var id = ResourceLocation.parse("astralsorcery:altar/iridescent_crystal_sword");
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.RITUAL);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()) && recipe.requiresEnvironment() && recipe.media().size() == 2
                        && recipe.fluids().size() == 1 && recipe.fluids().getFirst().stock().getAmount() == 5_000,
                "The real shaped altar did not retain a tier, typed focus and all five source charges");
        var mark = Component.literal("Ordinary inventory order should not select the wrong sword");
        var sword = ItemsAS.CRYSTAL_SWORD.toStack();
        sword.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, mark);
        sword.setDamageValue(17);
        var materials = new ArrayList<>(natureOrderParts(recipe));
        for (int index = 0; index < recipe.items().size(); index++) {
            if (recipe.items().get(index).ingredient().test(sword)) {
                materials.set(index, sword.copy());
                break;
            }
        }
        var liquid = recipe.fluids().getFirst().stock();
        var promised = recipe.exactPatternItems(level, materials, List.of(liquid)).orElseThrow().getFirst();
        var offered = new ArrayList<>(materials.stream().map(UniversalPrototypeGameTests::aeStack).toList());
        offered.add(new appeng.api.stacks.GenericStack(appeng.api.stacks.AEFluidKey.of(liquid), liquid.getAmount()));
        var altar = input(tile, UniversalMediaRef.DEDICATED[0]);
        var focus = input(tile, UniversalMediaRef.DEDICATED[1]);
        var properFocus = recipe.media().get(1).ingredient().getItems()[0].copyWithCount(1);
        var emptyFocus = properFocus.copy();
        emptyFocus.remove(DataComponentsAS.ATTUNED_CONSTELLATION);
        helper.assertTrue(ItemStack.matches(focus.insertItem(emptyFocus, mekanism.api.Action.SIMULATE,
                        mekanism.api.AutomationType.EXTERNAL), emptyFocus), "Untuned crystal passed the production filter");
        focus.setStack(properFocus.copy());
        helper.assertFalse(offerProcessingPattern(tile, offered, List.of(aeStack(promised))),
                "The constellation alone bypassed altar tier and environment");
        altar.setStack(recipe.media().getFirst().ingredient().getItems()[0].copyWithCount(1));
        helper.assertFalse(offerProcessingPattern(tile, offered, List.of(aeStack(promised))),
                "The night-only route bypassed its environment plugin");
        tile.getComponent().addUpgrades(com.example.mekanismmagic.upgrade.MagicUpgrades.environment(), 1);
        helper.assertTrue(!offerProcessingPattern(tile, offered, List.of(aeStack(recipe.result())))
                        && offerProcessingPattern(tile, offered, List.of(aeStack(promised))),
                "AE did not distinguish the components on the actual iridescent sword");
        tile.insertResource(UniversalMagicResources.COMMON, recipe.magic(), false);
        startPaidProcess(helper, tile, id);
        var paid = savedPaidProcess(helper, tile);
        helper.assertTrue(paid.mediaChanges().size() == 1 && paid.mediaChanges().getFirst().after().isEmpty()
                        && focus.extractItem(1, mekanism.api.Action.SIMULATE, mekanism.api.AutomationType.MANUAL).isEmpty()
                        && paid.fluid().paid().stream().mapToInt(net.neoforged.neoforge.fluids.FluidStack::getAmount).sum() == 5_000,
                "The original held constellation or its guaranteed shatter was missing from the snapshot");
        var registries = level.registryAccess();
        tile.loadWithComponents(tile.saveWithoutMetadata(registries), registries);
        untilOutput(helper, tile, 1);
        var product = output(tile).getStack();
        helper.assertTrue(ItemStack.matches(product, paid.output()) && product.is(ItemsAS.IRIDESCENT_CRYSTAL_SWORD)
                        && mark.equals(product.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME)) && product.getDamageValue() == 17
                        && focus.isEmpty() && !altar.isEmpty(),
                "Reload changed the input sword's actual components or settled the retained items incorrectly");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void astralAltarEngravingPreservesTheActualCenterCrystal(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.astralSorceryIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var id = ResourceLocation.parse("astralsorcery:altar/altar_lumen_engraving_aion");
        var recipe = UniversalProcessRecipe.find(helper.getLevel(), id).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.RITUAL);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()), "The actual engraving route is missing");
        tile.getComponent().addUpgrades(com.example.mekanismmagic.upgrade.MagicUpgrades.environment(), 1);
        input(tile, UniversalMediaRef.DEDICATED[0]).setStack(recipe.media().getFirst().ingredient().getItems()[0].copyWithCount(1));
        var sample = ItemsAS.ROCK_CRYSTAL.toStack();
        var mark = Component.literal("My paid crystal");
        sample.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, mark);
        sample.set(DataComponentsAS.CRYSTAL_ATTRIBUTES, CrystalAttributesComponent.empty(1, 20)
                .setAttributeTier(CrystalPropertiesAS.SIZE, 2));
        stockRitualParts(tile, recipe, sample);
        payAstralStock(helper, tile, recipe);
        startPaidProcess(helper, tile, id);
        var paid = savedPaidProcess(helper, tile);
        untilOutput(helper, tile, 1);
        var result = output(tile).getStack();
        var stats = result.get(DataComponentsAS.CRYSTAL_ATTRIBUTES);
        helper.assertTrue(ItemStack.matches(result, paid.output()) && mark.equals(result.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME))
                        && stats.getAttributeTier(CrystalPropertiesAS.SIZE) == 2 && stats.getTotalTierCount() == 3,
                "The native replace-and-engrave effects did not operate on the actual center crystal");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void goetyVoidStaffUsesTheOwnedWandAndInstalledEnvironment(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.goetyIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var id = ResourceLocation.parse("goety:void_staff");
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.RITUAL);
        helper.assertTrue(recipe.requiresEnvironment() && tile.lockFromCatalog(id, recipe.branch()),
                "The End manufacturing variant did not preserve its paid environment gate");
        var module = input(tile, UniversalMediaRef.DEDICATED[0]);
        module.setStack(recipe.media().getFirst().ingredient().getItems()[0].copyWithCount(1));
        var wand = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("goety:dark_wand")));
        var focus = new ItemStack(com.Polarice3.Goety.common.items.ModItems.PULVERIZE_FOCUS.get());
        var handler = com.Polarice3.Goety.common.items.handler.SoulUsingItemHandler.get(wand);
        helper.assertTrue(handler.insertItem(focus.copy()).isEmpty(), "The actual native wand could not hold a focus");
        var parts = new ArrayList<>(natureOrderParts(recipe));
        helper.assertTrue(recipe.items().getFirst().ingredient().test(wand), "The wand does not match its activation role");
        parts.set(0, wand.copy());
        var offered = parts.stream().map(UniversalPrototypeGameTests::aeStack).toList();
        var view = com.example.mekanismmagic.integration.goety.DarkRitualRecipeBridge.byId(level.getRecipeManager(), id.toString()).orElseThrow();
        var expected = com.example.mekanismmagic.integration.goety.DarkRitualExecution.itemResult(level, view, wand);
        var promised = List.of(aeStack(expected), aeStack(new ItemStack(Items.GLASS_BOTTLE)));
        helper.assertTrue(!offerProcessingPattern(tile, offered, promised) && !tile.hasAnyRecipeInput(),
                "AE bypassed the required environment upgrade");
        tile.getComponent().addUpgrades(com.example.mekanismmagic.upgrade.MagicUpgrades.environment(), 1);
        helper.assertTrue(!offerProcessingPattern(tile, offered, List.of(aeStack(expected))) && !tile.hasAnyRecipeInput(),
                "AE admitted a pattern that omitted the returned container");
        helper.assertTrue(!offerProcessingPattern(tile, offered, List.of(aeStack(recipe.result()), promised.getLast()))
                        && offerProcessingPattern(tile, offered, promised),
                "AE failed to distinguish a blank staff from the actual staff and bottle");
        tile.insertResource(UniversalMagicResources.COMMON, recipe.magic(), false);
        startPaidProcess(helper, tile, id);
        var paid = savedPaidProcess(helper, tile);
        var registries = level.registryAccess();
        tile.loadWithComponents(tile.saveWithoutMetadata(registries), registries);
        untilOutput(helper, tile, 1);
        var result = output(tile).getStack();
        helper.assertTrue(result.is(BuiltInRegistries.ITEM.get(ResourceLocation.parse("goety:void_staff"))) && ItemStack.matches(result, paid.output())
                        && ItemStack.matches(com.Polarice3.Goety.common.items.handler.SoulUsingItemHandler.get(result).getStackInSlot(0), focus)
                        && !module.isEmpty() && tile.getResource(UniversalMagicResources.COMMON) == 0
                        && ItemStack.matches(input(tile, UniversalMagicMachineBlockEntity.RETURN_SLOT).getStack(), new ItemStack(Items.GLASS_BOTTLE)),
                "Stored focus, bottle return or environment structure was lost during the actual ritual");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void goetyForgeKeepsTheRealBootsAndDoesNotSpendItsWorkingLava(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.goetyIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var id = ResourceLocation.parse("goety:black_iron/black_iron_boots");
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
        var source = com.example.mekanismmagic.integration.goety.DarkRitualRecipeBridge.byId(level.getRecipeManager(), id.toString()).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.RITUAL);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()), "The dynamic forge recipe is not lockable");
        var boots = new ItemStack(Items.IRON_BOOTS);
        boots.setDamageValue(boots.getMaxDamage() / 2);
        boots.enchant(level.registryAccess().holderOrThrow(net.minecraft.world.item.enchantment.Enchantments.UNBREAKING), 2);
        var expected = com.example.mekanismmagic.integration.goety.DarkRitualExecution.itemResult(level, source, boots);
        stockRitualParts(tile, recipe, boots);
        input(tile, UniversalMediaRef.DEDICATED[0]).setStack(recipe.media().getFirst().ingredient().getItems()[0].copyWithCount(1));
        payAstralStock(helper, tile, recipe);
        startPaidProcess(helper, tile, id);
        var paid = savedPaidProcess(helper, tile);
        helper.assertTrue(ItemStack.matches(paid.output(), expected) && paid.paidItems().stream().anyMatch(item -> ItemStack.matches(item, boots)),
                "The actual equipment was not selected as the activation item");
        untilOutput(helper, tile, 1);
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), expected) && tile.fluids().stack(0).getAmount() == 1_000,
                "Native equipment inheritance or the nonconsuming environment liquid changed");
        helper.succeed();
    }

    private static void stockRitualParts(UniversalMagicMachineBlockEntity tile, UniversalProcessRecipe recipe, ItemStack owned) {
        boolean inserted = false;
        for (int i = 0; i < recipe.items().size(); i++) {
            var part = recipe.items().get(i);
            if (!inserted && part.count() == 1 && part.ingredient().test(owned)) {
                input(tile, recipe.items().size() - 1 - i).setStack(owned.copy());
                inserted = true;
            } else {
                input(tile, recipe.items().size() - 1 - i).setStack(part.ingredient().getItems()[0].copyWithCount(part.count()));
            }
        }
        if (!inserted) throw new AssertionError("The actual owned object did not match any paid ritual role");
    }


    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void occultismFarmerHarvestsARealSeedSampleThroughReload(GameTestHelper helper) {
        var level = helper.getLevel();
        var registries = level.registryAccess();
        helper.setBlock(POS, UniversalProductionRegistries.COLLECTOR_BLOCK.get());
        var tile = (UniversalMagicCollectorBlockEntity) helper.getBlockEntity(POS);
        tile.getNativeEnergyContainer().setEnergy(tile.getNativeEnergyContainer().getMaxEnergy());
        var worker = com.example.mekanismmagic.integration.occultism.OccultismRecipeBridge.spiritJobExample("occultism:farmer");
        var workerSlot = tile.getLogicalSlot(4);
        var seedSlot = tile.getLogicalSlot(5);
        var sample = new ItemStack(Items.WHEAT_SEEDS);
        var simulate = mekanism.api.Action.SIMULATE;
        var external = mekanism.api.AutomationType.EXTERNAL;
        helper.assertTrue(!worker.isEmpty() && ItemStack.matches(seedSlot.insertItem(sample, simulate, external), sample),
                "A planting sample alone passed the worker gate");
        workerSlot.setStack(worker.copy());
        helper.assertTrue(seedSlot.insertItem(sample, simulate, external).isEmpty(), "The configured Foliot farmer did not admit wheat seeds");
        seedSlot.setStack(sample.copy());
        tile.onUpdateServer();
        helper.assertTrue(tile.getMode() == UniversalOccultismHarvest.FARMER && tile.getProgress() == 1
                        && workerSlot.extractItem(1, mekanism.api.Action.SIMULATE, mekanism.api.AutomationType.MANUAL).isEmpty()
                        && seedSlot.extractItem(1, mekanism.api.Action.SIMULATE, mekanism.api.AutomationType.MANUAL).isEmpty(),
                "The mature crop plan was not prepared or its held samples were removable");
        var saved = tile.saveWithoutMetadata(registries);
        var state = saved.getCompound("universal_collector");
        var prepared = state.getList("prepared", net.minecraft.nbt.Tag.TAG_COMPOUND).copy();
        helper.assertTrue(prepared.size() == 2 && state.getInt("duration") == UniversalOccultismHarvest.FARM_TICKS,
                "The no-Fortune mature wheat plan did not snapshot actual food and seed yields");
        tile.loadWithComponents(saved, registries);
        tile.onUpdateServer();
        helper.assertTrue(tile.getProgress() == 2 && prepared.equals(tile.saveWithoutMetadata(registries)
                        .getCompound("universal_collector").getList("prepared", net.minecraft.nbt.Tag.TAG_COMPOUND)),
                "Reload picked another crop yield");
        var nearby = tile.getBlockPos().above();
        var before = level.getBlockState(nearby);
        for (int i = 2; i < UniversalOccultismHarvest.FARM_TICKS; i++) tile.onUpdateServer();
        int wheat = 0;
        int seeds = 0;
        for (int slot = 0; slot < 4; slot++) {
            var product = tile.getLogicalSlot(NativeMagicMachineBlockEntity.OUTPUT_SLOT + slot).getStack();
            if (product.is(Items.WHEAT)) wheat += product.getCount();
            if (product.is(Items.WHEAT_SEEDS)) seeds += product.getCount();
        }
        helper.assertTrue(wheat == 1 && seeds >= 1 && seeds <= 4
                        && ItemStack.matches(workerSlot.getStack(), worker) && ItemStack.matches(seedSlot.getStack(), sample)
                        && before.equals(level.getBlockState(nearby)),
                "The farm did not settle one mature batch or changed its real sample and surrounding block");
        tile.onUpdateServer();
        helper.assertTrue(tile.canCancelHarvest() && tile.cancelHarvest() && !tile.cancelHarvest()
                        && ItemStack.matches(seedSlot.extractItem(1, mekanism.api.Action.SIMULATE, mekanism.api.AutomationType.MANUAL), sample)
                        && ItemStack.matches(workerSlot.getStack(), worker),
                "Cancel did not release the original sample once");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void occultismLumberjackUsesTheMatchedSaplingWithoutAstralGrowth(GameTestHelper helper) {
        var level = helper.getLevel();
        helper.setBlock(POS, UniversalProductionRegistries.COLLECTOR_BLOCK.get());
        var tile = (UniversalMagicCollectorBlockEntity) helper.getBlockEntity(POS);
        tile.getNativeEnergyContainer().setEnergy(tile.getNativeEnergyContainer().getMaxEnergy());
        var worker = com.example.mekanismmagic.integration.occultism.OccultismRecipeBridge.spiritJobExample("occultism:lumberjack");
        var sample = new ItemStack(Items.SPRUCE_SAPLING);
        tile.getLogicalSlot(4).setStack(worker.copy());
        tile.getLogicalSlot(5).setStack(sample.copy());
        tile.onUpdateServer();
        helper.assertTrue(tile.getMode() == UniversalOccultismHarvest.LUMBERJACK,
                "An actual lumberjack and sapling were routed to another integration");
        for (int i = 1; i < UniversalOccultismHarvest.TREE_TICKS; i++) tile.onUpdateServer();
        var product = tile.getLogicalSlot(NativeMagicMachineBlockEntity.OUTPUT_SLOT).getStack();
        helper.assertTrue(product.is(Items.SPRUCE_LOG) && product.getCount() == 4
                        && ItemStack.matches(tile.getLogicalSlot(4).getStack(), worker)
                        && ItemStack.matches(tile.getLogicalSlot(5).getStack(), sample)
                        && tile.saveWithoutMetadata(level.registryAccess()).getCompound("universal_collector").getCompound("crop").isEmpty(),
                "The lumberjack spent the reusable sample, used the Astral nursery or produced the wrong wood");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void occultismNativeProcessingJobsUseTheSharedConverter(GameTestHelper helper) {
        var level = helper.getLevel();
        record Batch(String job, ItemStack material, String path) { }
        var cases = List.of(new Batch("crush_tier1", new ItemStack(Items.IRON_ORE), "crushing/"),
                new Batch("crystal_tier2", new ItemStack(Items.AMETHYST_BLOCK), "crystallize/"),
                new Batch("smelt_tier2", new ItemStack(Items.RAW_GOLD), "gold_ingot"),
                new Batch("trader_otherstone", new ItemStack(Items.STONE), "spirit_trade/stone_to_otherstone"),
                new Batch("cleaner", new ItemStack(Items.DIORITE), "spirit_fire/"));
        for (var batch : cases) {
            var tile = place(helper, UniversalMachineProfile.CONVERSION);
            var worker = com.example.mekanismmagic.integration.occultism.OccultismRecipeBridge.spiritJobExample("occultism:" + batch.job());
            input(tile, UniversalMediaRef.DEDICATED[0]).setStack(worker.copy());
            var trial = UniversalOrderState.trialStock(List.of(batch.material()));
            var forecast = com.example.mekanismmagic.integration.occultism.OccultismRecipeBridge
                    .findSpiritMachineRecipe(level, trial, worker, 0).orElseThrow();
            var direct = UniversalRecipeCatalog.exactDynamicOrders(level, tile, List.of(batch.material()), null);
            helper.assertTrue(direct.stream().anyMatch(plan -> plan.id().equals(forecast.recipe().id())
                            && ItemStack.matches(plan.output(), forecast.recipe().output())),
                    "The order planner lost the native candidate: " + batch.job() + " / " + direct + " / " + forecast);
            helper.assertTrue(!forecast.randomTrade() && offerProcessingPattern(tile,
                    List.of(aeStack(batch.material())), List.of(aeStack(forecast.recipe().output()))),
                    "The deterministic worker failed its native AE order: " + batch.job());
            helper.assertTrue(tile.orderSelection().hasExactOrder(),
                    "The AE accepted materials without recording the worker recipe: " + batch.job());
            tick(tile, 2);
            helper.assertTrue(tile.hasPaidTask(), "No active job for " + batch.job() + " with " + batch.material()
                    + " status=" + tile.getWorkStatus() + " options=" + tile.recipeSelection().options());
            var paid = savedPaidProcess(helper, tile);
            helper.assertTrue(paid.id().getPath().contains(batch.path()) && paid.paidItems().stream().anyMatch(item -> item.is(batch.material().getItem())),
                    "The native job selected the wrong paid branch: " + batch.job() + " / " + paid.id());
            tick(tile, paid.ticks() + 2);
            helper.assertTrue(ItemStack.matches(output(tile).getStack(), paid.output())
                            && ItemStack.matches(input(tile, UniversalMediaRef.DEDICATED[0]).getStack(), worker),
                    "The real job returned a wrong result or consumed the worker: " + batch.job());
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void occultismGamblerKeepsTheWeightedOutcomeAcrossReload(GameTestHelper helper) {
        var level = helper.getLevel();
        var registries = level.registryAccess();
        var tile = place(helper, UniversalMachineProfile.CONVERSION);
        var worker = com.example.mekanismmagic.integration.occultism.OccultismRecipeBridge.spiritJobExample("occultism:gambler");
        var gem = new ItemStack(Items.AMETHYST_SHARD);
        input(tile, UniversalMediaRef.DEDICATED[0]).setStack(worker.copy());
        var trial = UniversalOrderState.trialStock(List.of(gem));
        var preview = com.example.mekanismmagic.integration.occultism.OccultismRecipeBridge
                .findSpiritMachineRecipe(level, trial, worker, 0).orElseThrow();
        helper.assertTrue(preview.randomTrade() && !offerProcessingPattern(tile, List.of(aeStack(gem)),
                        List.of(aeStack(preview.recipe().output()))) && !tile.hasAnyRecipeInput(),
                "An AE processing pattern accepted one of the gambler's random results");
        input(tile, 0).setStack(gem);
        tick(tile, 2);
        helper.assertTrue(tile.hasPaidTask(), "No running trade, status=" + tile.getWorkStatus() + " options=" + tile.recipeSelection().options());
        var paid = savedPaidProcess(helper, tile);
        helper.assertTrue(paid.spiritTrade() && paid.id().getPath().startsWith("spirit_trade/gambler")
                        && paid.paidItems().size() == 1 && ItemStack.matches(paid.paidItems().getFirst(), gem)
                        && !paid.output().isEmpty() && output(tile).isEmpty(),
                "The real trader did not commit exactly one weighted trade");
        tile.loadWithComponents(tile.saveWithoutMetadata(registries), registries);
        tick(tile, paid.ticks() + 2);
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), paid.output())
                        && ItemStack.matches(input(tile, UniversalMediaRef.DEDICATED[0]).getStack(), worker),
                "Reload rerolled the native trade or spent the worker");
        helper.succeed();
    }


    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void occultismExactTradeVerifiesTheWorkerAgainAfterReload(GameTestHelper helper) {
        var level = helper.getLevel();
        var registries = level.registryAccess();
        var tile = place(helper, UniversalMachineProfile.CONVERSION);
        var worker = com.example.mekanismmagic.integration.occultism.OccultismRecipeBridge.spiritJobExample("occultism:trader_otherstone");
        var wrongWorker = com.example.mekanismmagic.integration.occultism.OccultismRecipeBridge.spiritJobExample("occultism:farmer");
        var stone = new ItemStack(Items.STONE);
        var product = new ItemStack(occultismItem("otherstone"), 2);
        var offered = List.of(aeStack(stone));
        var promised = List.of(aeStack(product));
        helper.assertTrue(!offerProcessingPattern(tile, offered, promised) && !tile.hasAnyRecipeInput(),
                "A spiritless machine fell through to an unchecked AE order");
        var medium = input(tile, UniversalMediaRef.DEDICATED[0]);
        medium.setStack(worker.copy());
        helper.assertFalse(offerProcessingPattern(tile, offered, List.of(aeStack(product.copyWithCount(1)))),
                "Applied Energistics accepted an incorrect trade output count");
        helper.assertTrue(offerProcessingPattern(tile, offered, promised), "The deterministic trade was rejected");
        medium.setStack(wrongWorker);
        tile.loadWithComponents(tile.saveWithoutMetadata(registries), registries);
        tick(tile, 4);
        helper.assertTrue(!tile.hasPaidTask() && tile.orderSelection().hasExactOrder() && ItemStack.matches(input(tile, 0).getStack(), stone),
                "Reload or the incorrect worker consumed an already assigned AE order");
        medium.setStack(worker.copy());
        tile.insertResource(UniversalMagicResources.COMMON, 1, false);
        startPaidProcess(helper, tile, ResourceLocation.parse("occultism:spirit_trade/stone_to_otherstone"));
        untilOutput(helper, tile, product.getCount());
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), product) && ItemStack.matches(medium.getStack(), worker),
                "The correct worker failed to deliver the exact native trade");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void occultismMiniPentaclesUseDedicatedChalkAndExactAeOutput(GameTestHelper helper) {
        var level = helper.getLevel();
        var rows = com.example.mekanismmagic.integration.occultism.OccultismRecipeBridge.pentacleJeiRecipes(level);
        var pentacle = rows.stream().filter(row -> row.chalkColors().size() > 1)
                .filter(row -> UniversalProcessRecipe.find(level, UniversalOccultismPentacles.processId(row.pentacleId())).isPresent())
                .findFirst().orElseThrow();
        var id = UniversalOccultismPentacles.processId(pentacle.pentacleId());
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.RITUAL);
        var parts = natureOrderParts(recipe).stream().map(UniversalPrototypeGameTests::aeStack).toList();
        var promised = List.of(aeStack(pentacle.output()));
        helper.assertFalse(offerProcessingPattern(tile, parts, promised), "AE admitted a pentacle without its chalk");
        var chalk = new ItemStack(occultismItem("chalk_rainbow"));
        var medium = input(tile, UniversalMediaRef.DEDICATED[1]);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()) && medium.insertItem(chalk.copy(), mekanism.api.Action.EXECUTE,
                mekanism.api.AutomationType.MANUAL).isEmpty(), "The locked formula could not accept a universal chalk in its dedicated slot");
        helper.assertTrue(offerProcessingPattern(tile, parts, promised), "The real universal chalk did not cover multiple colors");
        tile.insertResource(UniversalMagicResources.COMMON, recipe.magic(), false);
        startPaidProcess(helper, tile, id);
        helper.assertTrue(tile.occupied(UniversalMediaRef.DEDICATED[1]) == 1,
                "The payable pentacle did not reserve the real chalk");
        untilOutput(helper, tile, 1);
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), pentacle.output()) && ItemStack.matches(medium.getStack(), chalk),
                "The pentacle lost its native identity or consumed reusable chalk");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void occultismTraderUsesSharedFactoryStockPastTheFirstTwoInputs(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        helper.setBlock(POS, UniversalFactoryRegistries.basicBlock(UniversalMachineProfile.CONVERSION).get());
        var factory = (UniversalFactoryBlockEntity) helper.getBlockEntity(POS);
        var worker = com.example.mekanismmagic.integration.occultism.OccultismRecipeBridge.spiritJobExample("occultism:trader_otherstone");
        var stone = new ItemStack(Items.STONE);
        factory.getLogicalSlot(UniversalMediaRef.DEDICATED[0]).setStack(worker.copy());
        factory.sharedInputs().get(8).setStack(stone);
        factory.getNativeEnergyContainer().setEnergy(factory.getNativeEnergyContainer().getMaxEnergy());
        factory.onUpdateServer();
        var paid = factory.snapshotFactoryState().lanes().stream().map(UniversalFactoryBlockEntity.LaneState::paidTask)
                .filter(java.util.Objects::nonNull).findFirst().orElseThrow(() -> new AssertionError("No typed trade paid from shared input eight"));
        helper.assertTrue(paid.id().getPath().equals("spirit_trade/stone_to_otherstone") && !paid.spiritTrade()
                        && factory.sharedInputs().get(8).isEmpty() && paid.paidItems().size() == 1
                        && paid.paidItems().getFirst().is(Items.STONE),
                "The guaranteed trade fell back, lost its true input index or was treated as random");
        factory.loadWithComponents(factory.saveWithoutMetadata(registries), registries);
        for (int i = 0; i <= paid.ticks(); i++) factory.onUpdateServer();
        helper.assertTrue(factory.sharedOutputs().stream().anyMatch(slot -> ItemStack.matches(slot.getStack(), paid.output()))
                        && ItemStack.matches(factory.getLogicalSlot(UniversalMediaRef.DEDICATED[0]).getStack(), worker),
                "The shared factory did not deliver one exact typed trade after reload");
        factory.sharedOutputs().forEach(IInventorySlot::setEmpty);
        helper.assertTrue(offerProcessingPattern(factory, List.of(aeStack(stone)), List.of(aeStack(paid.output()))),
                "AE did not admit the exact spirit trade to the factory");
        for (int i = 0; i <= paid.ticks() + 2; i++) factory.onUpdateServer();
        helper.assertTrue(factory.sharedOutputs().stream().anyMatch(slot -> ItemStack.matches(slot.getStack(), paid.output())),
                "The factory did not deliver its exact AE spirit order");
        helper.succeed();
    }


    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void malumVoidFavorUsesTheWholeNativeStackAndKeepsThePaidResult(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.malumIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var id = ResourceLocation.parse("malum:void_favor/mnemonic_fragment_from_cluster");
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
        for (var nativeRecipe : level.getRecipeManager().getAllRecipesFor(com.sammy.malum.registry.common.recipe.MalumRecipeTypes.VOID_FAVOR.get())) {
            helper.assertTrue(UniversalProcessRecipe.find(level, nativeRecipe.id()).isPresent(),
                    "Missing native transformation " + nativeRecipe.id());
        }
        var tile = place(helper, UniversalMachineProfile.CONVERSION);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()), "Void favor did not expose a production lock");
        var stack = recipe.items().getFirst().ingredient().getItems()[0].copyWithCount(7);
        var product = recipe.result().copyWithCount(7);
        var offered = List.of(aeStack(stack));
        helper.assertTrue(!offerProcessingPattern(tile, offered, List.of(aeStack(product.copyWithCount(14))))
                        && tile.mekanismMagicPatternInputs().stream().allMatch(IInventorySlot::isEmpty),
                "An incorrect AE yield entered the inventory");
        helper.assertTrue(offerProcessingPattern(tile, offered, List.of(aeStack(product))),
                "AE could not admit a correctly quantified native well batch");
        startPaidProcess(helper, tile, id);
        var paid = savedPaidProcess(helper, tile);
        helper.assertTrue(paid.paidItems().size() == 1 && ItemStack.matches(paid.paidItems().getFirst(), stack)
                        && ItemStack.matches(paid.output(), product),
                "The native input count was replaced by the result template count");
        var registries = level.registryAccess();
        tile.loadWithComponents(tile.saveWithoutMetadata(registries), registries);
        untilOutput(helper, tile, 7);
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), product), "Reload changed the exact paid lot");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void malumVoidFavorDoesNotTakeRawIronFromACompetingSmeltingRecipe(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.malumIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var tile = place(helper, UniversalMachineProfile.CONVERSION);
        input(tile, 0).setStack(new ItemStack(Items.RAW_IRON, 8));
        tick(tile, 4);
        var options = tile.recipeSelection().options();
        helper.assertTrue(!tile.hasPaidTask() && input(tile, 0).getCount() == 8
                        && options.stream().anyMatch(option -> option.output().is(Items.IRON_INGOT))
                        && options.stream().anyMatch(option -> option.recipe().equals(ResourceLocation.parse("malum:void_favor/raw_soulstone"))),
                "Shared stock should wait for a choice between the actual native outputs");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void malumVoidFavorFactoryDeliversEveryUnstackableResultFromOneBatch(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.malumIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var id = ResourceLocation.parse("malum:void_favor/tophat");
        var recipe = UniversalProcessRecipe.find(helper.getLevel(), id).orElseThrow();
        helper.setBlock(POS, UniversalFactoryRegistries.basicBlock(UniversalMachineProfile.CONVERSION).get());
        var factory = (UniversalFactoryBlockEntity) helper.getBlockEntity(POS);
        helper.assertTrue(factory.lockFromCatalog(id, recipe.branch()) && recipe.result().getMaxStackSize() == 1,
                "The actual unstackable transformation was missing");
        var wool = new ItemStack(Items.BLACK_WOOL, 4);
        factory.sharedInputs().get(3).setStack(wool.copy());
        factory.getNativeEnergyContainer().setEnergy(factory.getNativeEnergyContainer().getMaxEnergy());
        factory.onUpdateServer();
        var paid = factory.snapshotFactoryState().lanes().stream().map(UniversalFactoryBlockEntity.LaneState::paidTask)
                .filter(java.util.Objects::nonNull).findFirst().orElseThrow();
        helper.assertTrue(ItemStack.matches(paid.output(), recipe.result().copyWithCount(4))
                        && factory.sharedInputs().stream().allMatch(IInventorySlot::isEmpty),
                "The factory split one native batch or truncated its paid output");
        for (int count = 0; count <= paid.ticks(); count++) factory.onUpdateServer();
        int delivered = factory.sharedOutputs().stream().map(IInventorySlot::getStack)
                .filter(stack -> ItemStack.isSameItemSameComponents(stack, recipe.result())).mapToInt(ItemStack::getCount).sum();
        helper.assertTrue(delivered == 4 && factory.sharedOutputs().stream().allMatch(slot -> slot.getCount() <= 1),
                "The factory failed to split the unstackable outputs into legal stacks");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void malumProjectsAllLoadedInfusionAndRunicRecipesWithExactPatternRules(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.malumIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var nativeCatalog = com.example.mekanismmagic.integration.malum.MalumRecipeCatalog.snapshot(level.getRecipeManager(), level.registryAccess());
        helper.assertTrue(!nativeCatalog.recipes().isEmpty() && !nativeCatalog.runicRecipes().isEmpty(),
                "Missing real Malum definitions");
        var displays = UniversalRecipeCatalog.read(level);
        for (var nativeRecipe : nativeCatalog.recipes()) {
            var declaration = UniversalProcessRecipe.find(level, nativeRecipe.id()).orElseThrow(() -> new AssertionError(nativeRecipe.id()));
            helper.assertTrue(declaration.profile() == UniversalMachineProfile.RITUAL
                            && declaration.supportsFixedPattern() == !nativeRecipe.carriesComponents()
                            && displays.stream().anyMatch(row -> row.id().equals(nativeRecipe.id()) && row.dynamic() == nativeRecipe.carriesComponents()),
                    "The actual infusion coverage or its component/AE type drifted: " + nativeRecipe.id());
        }
        for (var nativeRecipe : nativeCatalog.runicRecipes()) {
            var declaration = UniversalProcessRecipe.find(level, nativeRecipe.id()).orElseThrow(() -> new AssertionError(nativeRecipe.id()));
            helper.assertTrue(declaration.profile() == UniversalMachineProfile.ASSEMBLY && declaration.supportsFixedPattern()
                            && displays.stream().anyMatch(row -> row.id().equals(nativeRecipe.id()) && !row.dynamic()),
                    "The fixed runic definition or display was missing: " + nativeRecipe.id());
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void malumRunicFixedRecipeAcceptsOnlyTheExactAeOrder(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.malumIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var id = ResourceLocation.parse("malum:runeworking/rune_of_ailment_cleansing");
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.ASSEMBLY);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()), "The fixed native rune is missing from the lock catalog");
        var main = recipe.items().getFirst().ingredient().getItems()[0].copyWithCount(recipe.items().getFirst().count());
        var side = recipe.items().getLast().ingredient().getItems()[0].copyWithCount(recipe.items().getLast().count());
        var ore = new appeng.api.stacks.GenericStack(appeng.api.stacks.AEItemKey.of(main), main.getCount());
        var incomplete = new appeng.api.stacks.GenericStack(appeng.api.stacks.AEItemKey.of(side), side.getCount() - 1L);
        var correct = new appeng.api.stacks.GenericStack(appeng.api.stacks.AEItemKey.of(side), side.getCount());
        var result = recipe.result();
        var output = new appeng.api.stacks.GenericStack(appeng.api.stacks.AEItemKey.of(result), result.getCount());
        helper.assertTrue(!offerProcessingPattern(tile, List.of(ore, incomplete), List.of(output))
                        && tile.mekanismMagicPatternInputs().stream().allMatch(IInventorySlot::isEmpty),
                "An incomplete runic AE order changed the inventory");
        helper.assertTrue(offerProcessingPattern(tile, List.of(ore, correct), List.of(output)),
                "The exact locked runic order was rejected");
        untilOutput(helper, tile, result.getCount());
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), result)
                        && tile.mekanismMagicPatternInputs().stream().allMatch(IInventorySlot::isEmpty),
                "The fixed runic order did not settle exactly once");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void malumRunicFactoryRequiresOnePrimaryStackAndAcceptsSplitSideInputs(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.malumIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var id = ResourceLocation.parse("malum:runeworking/rune_of_ailment_cleansing");
        var recipe = UniversalProcessRecipe.find(helper.getLevel(), id).orElseThrow();
        helper.setBlock(POS, UniversalFactoryRegistries.basicBlock(UniversalMachineProfile.ASSEMBLY).get());
        var factory = (UniversalFactoryBlockEntity) helper.getBlockEntity(POS);
        helper.assertTrue(factory.lockFromCatalog(id, recipe.branch()), "The actual rune is missing from the factory lock catalog");
        var main = recipe.items().getFirst().ingredient().getItems()[0];
        var auxiliary = recipe.items().getLast().ingredient().getItems()[0];
        var stock = factory.sharedInputs();
        stock.get(8).setStack(main.copyWithCount(2));
        stock.get(6).setStack(main.copyWithCount(2));
        stock.get(0).setStack(auxiliary.copyWithCount(7));
        stock.get(3).setStack(auxiliary.copyWithCount(9));
        factory.getNativeEnergyContainer().setEnergy(factory.getNativeEnergyContainer().getMaxEnergy());
        factory.onUpdateServer();
        helper.assertTrue(factory.snapshotFactoryState().lanes().stream().allMatch(lane -> lane.paidTask() == null)
                        && stock.get(8).getCount() == 2 && stock.get(6).getCount() == 2,
                "Split primary stacks wrongfully satisfied the pinned native rune role");
        stock.get(6).setEmpty();
        stock.get(8).setStack(main.copyWithCount(4));
        factory.onUpdateServer();
        var paid = factory.snapshotFactoryState().lanes().stream().map(UniversalFactoryBlockEntity.LaneState::paidTask)
                .filter(java.util.Objects::nonNull).findFirst().orElseThrow(() -> new AssertionError("The exact pooled secondary stacks never started"));
        helper.assertTrue(paid.id().equals(id) && paid.paidItems().size() == 3 && stock.get(8).isEmpty()
                        && stock.get(0).isEmpty() && stock.get(3).isEmpty(),
                "Runeworking did not debit the real primary and both side stacks");
        for (int i = 0; i <= paid.ticks(); i++) factory.onUpdateServer();
        helper.assertTrue(factory.sharedOutputs().stream().anyMatch(slot -> ItemStack.matches(slot.getStack(), recipe.result())),
                "The correct native result was not settled through factory output");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void malumInfusionPaysTheActualToolAndKeepsItsComponentsThroughReload(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.malumIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var registries = level.registryAccess();
        var id = ResourceLocation.parse("malum:spirit_infusion/edge_of_deliverance");
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
        var nativeRecipe = com.example.mekanismmagic.integration.malum.MalumRecipeCatalog.snapshot(level.getRecipeManager(), registries)
                .recipes().stream().filter(candidate -> candidate.id().equals(id)).findFirst().orElseThrow();
        var tile = place(helper, UniversalMachineProfile.RITUAL);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()) && nativeRecipe.carriesComponents(), "The dynamic infusion was not lockable");
        var original = recipe.items().getFirst().ingredient().getItems()[0].copyWithCount(1);
        var name = Component.literal("Owned infused tool");
        original.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, name);
        original.setDamageValue(77);
        original.enchant(registries.holderOrThrow(net.minecraft.world.item.enchantment.Enchantments.UNBREAKING), 2);
        var expected = nativeRecipe.resolveOutput(level, original.copy());
        var actualMaterials = new ArrayList<ItemStack>();
        actualMaterials.add(original.copy());
        for (int i = 1; i < recipe.items().size(); i++) {
            var part = recipe.items().get(i);
            actualMaterials.add(part.ingredient().getItems()[0].copyWithCount(part.count()));
        }
        var encoded = actualMaterials.stream().map(item -> new appeng.api.stacks.GenericStack(appeng.api.stacks.AEItemKey.of(item), item.getCount())).toList();
        var out = new appeng.api.stacks.GenericStack(appeng.api.stacks.AEItemKey.of(expected), expected.getCount());
        helper.assertTrue(!offerProcessingPattern(tile, encoded.subList(0, encoded.size() - 1), List.of(out))
                        && !offerProcessingPattern(tile, encoded, List.of(aeStack(recipe.result())))
                        && tile.mekanismMagicPatternInputs().stream().allMatch(IInventorySlot::isEmpty),
                "An incomplete or component-mismatched infusion order took ownership");
        helper.assertTrue(offerProcessingPattern(tile, encoded, List.of(out)), "The exact component-bearing order was rejected");
        startPaidProcess(helper, tile, id);
        var paid = savedPaidProcess(helper, tile);
        helper.assertTrue(paid.paidItems().stream().anyMatch(stack -> ItemStack.matches(stack, original))
                        && ItemStack.matches(paid.output(), expected)
                        && name.equals(paid.output().get(net.minecraft.core.component.DataComponents.CUSTOM_NAME)),
                "The native output did not inherit components from the actual paid input stack");
        var saved = tile.saveWithoutMetadata(registries);
        tile.loadWithComponents(saved, registries);
        untilOutput(helper, tile, expected.getCount());
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), expected)
                        && !tile.handleRecipeButton(UniversalMagicRecipeControls.CANCEL_BUTTON),
                "Reload changed the result or duplicated its payment after completion");
        helper.succeed();
    }


    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void malumFixedInfusionPostsItsTrueCountThroughAe(GameTestHelper helper) {
        if (!com.example.mekanismmagic.integration.ModCompatibility.malumIntegrationEnabled()) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var id = ResourceLocation.parse("malum:spirit_infusion/arcane_charcoal");
        var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
        var tile = place(helper, UniversalMachineProfile.RITUAL);
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()) && recipe.supportsFixedPattern(),
                "The fixed native infusion is missing its exact AE declaration");
        var offered = recipe.items().stream().map(need -> new appeng.api.stacks.GenericStack(
                appeng.api.stacks.AEItemKey.of(need.ingredient().getItems()[0]), need.count())).toList();
        var result = recipe.result();
        var key = appeng.api.stacks.AEItemKey.of(result);
        helper.assertTrue(result.getCount() == 4 && !offerProcessingPattern(tile, offered, List.of(new appeng.api.stacks.GenericStack(key, 1)))
                        && tile.mekanismMagicPatternInputs().stream().allMatch(IInventorySlot::isEmpty),
                "The fixed infusion accepted a mismatched output quantity");
        helper.assertTrue(offerProcessingPattern(tile, offered, List.of(new appeng.api.stacks.GenericStack(key, result.getCount()))),
                "The exact ritual-machine AE interface refused its native fixed recipe");
        untilOutput(helper, tile, result.getCount());
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), result)
                        && tile.mekanismMagicPatternInputs().stream().allMatch(IInventorySlot::isEmpty),
                "The native fixed infusion did not consume and deliver exactly one batch");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 300)
    public static void fullWidthNativeRecipesSettleThroughTheirRealSlots(GameTestHelper helper) {
        exerciseWideRecipe(helper, "ars_nouveau:thread_spellpower", 9);
        if (com.example.mekanismmagic.integration.ModCompatibility.malumIntegrationEnabled()) {
            exerciseWideRecipe(helper, "malum:spirit_infusion/waveform_runewood_totem_base", 11);
        }
        helper.succeed();
    }

    private static void exerciseWideRecipe(GameTestHelper helper, String name, int minimumSlots) {
        var id = ResourceLocation.parse(name);
        var recipe = UniversalProcessRecipe.find(helper.getLevel(), id).orElseThrow();
        var tile = place(helper, recipe.profile());
        helper.assertTrue(tile.lockFromCatalog(id, recipe.branch()), "The tested native recipe could not be locked: " + name);
        int slot = 0;
        for (var need : recipe.items()) {
            var example = need.ingredient().getItems()[0];
            for (int count = need.count(); count > 0; count -= example.getMaxStackSize()) {
                var input = example.copyWithCount(Math.min(count, example.getMaxStackSize()));
                var machineSlot = tile.getLogicalSlot(slot++);
                helper.assertTrue(machineSlot != null
                                && machineSlot.insertItem(input, mekanism.api.Action.EXECUTE, mekanism.api.AutomationType.MANUAL).isEmpty(),
                        "The actual input slot refused recipe material: " + name + ", slot " + slot);
            }
        }
        helper.assertTrue(slot >= minimumSlots, "The test did not exercise the expected maximum input width: " + name);
        tile.insertResource(UniversalMagicResources.COMMON, recipe.magic(), false);
        untilOutput(helper, tile, recipe.result().getCount());
        helper.assertTrue(ItemStack.matches(output(tile).getStack(), recipe.result()),
                "The native recipe did not settle the expected product: " + name);
    }

    private static UniversalMagicResourceBlockEntity placeResource(GameTestHelper helper) {
        helper.setBlock(POS, Blocks.AIR);
        helper.setBlock(POS, UniversalProductionRegistries.RESOURCE_BLOCK.get());
        var result = (UniversalMagicResourceBlockEntity) helper.getBlockEntity(POS);
        fillEnergyForResources(result);
        return result;
    }

    private static UniversalMagicResourceBlockEntity.ProductionMode resourceMode(UniversalMagicResourceBlockEntity.ProductionKind kind,
            ResourceLocation from, ResourceLocation to) {
        return UniversalMagicResourceBlockEntity.availableProduction().stream().filter(mode -> mode.kind() == kind)
                .filter(mode -> from == null || mode.exchange() != null && mode.exchange().input().equals(from) && mode.exchange().output().equals(to))
                .findFirst().orElseThrow();
    }

    private static void selectResourceMode(GameTestHelper helper, UniversalMagicResourceBlockEntity tile,
            UniversalMagicResourceBlockEntity.ProductionMode mode) {
        int index = UniversalMagicResourceBlockEntity.availableProduction().indexOf(mode);
        helper.assertTrue(index >= 0 && tile.handleProductionButton(UniversalMagicResourceBlockEntity.PRODUCTION_SELECT_BUTTON + index),
                "Could not select the native container route");
    }

    private static boolean offerProcessingPattern(NativeMagicMachineBlockEntity tile,
                                                   List<appeng.api.stacks.GenericStack> inputs,
                                                   List<appeng.api.stacks.GenericStack> outputs) {
        var level = tile.getLevel();
        var encoded = appeng.api.crafting.PatternDetailsHelper.encodeProcessingPattern(inputs, outputs);
        var order = appeng.api.crafting.PatternDetailsHelper.decodePattern(encoded, level);
        if (order == null) return false;
        var amounts = new java.util.HashMap<appeng.api.stacks.AEKey, Long>();
        for (var input : inputs) amounts.merge(input.what(), input.amount(), Long::sum);
        var supplied = java.util.Arrays.stream(order.getInputs()).map(declared -> {
            var count = new appeng.api.stacks.KeyCounter();
            var key = declared.getPossibleInputs()[0].what();
            count.add(key, amounts.get(key));
            return count;
        }).toArray(appeng.api.stacks.KeyCounter[]::new);
        for (Direction side : Direction.values()) {
            var provider = level.getCapability(appeng.api.AECapabilities.CRAFTING_MACHINE, tile.getBlockPos(), side);
            if (provider != null && provider.pushPattern(order, supplied, side)) return true;
        }
        return false;
    }

    private static UniversalMagicMachineBlockEntity place(GameTestHelper helper, UniversalMachineProfile profile) {
        helper.setBlock(POS, Blocks.AIR);
        String id = switch (profile) {
            case CONVERSION -> "universal_magic_machine";
            case ASSEMBLY -> "universal_magic_assembly";
            case RITUAL -> "universal_magic_ritual";
            case MATRIX -> "universal_magic_matrix";
        };
        var key = ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, id);
        helper.assertTrue(BuiltInRegistries.BLOCK.containsKey(key), "Missing prototype block: " + key);
        helper.setBlock(POS, BuiltInRegistries.BLOCK.get(key));
        UniversalMagicMachineBlockEntity tile = helper.getBlockEntity(POS);
        helper.assertTrue(tile.getProfile() == profile, "The controller selected the wrong processing profile");
        fillEnergy(tile);
        return tile;
    }

    private static net.minecraft.world.item.Item occultismItem(String path) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath("occultism", path)).orElseThrow();
    }

    private static List<BlockPos> buildFrame(GameTestHelper helper, UniversalMagicMachineBlockEntity tile) {
        Direction right = tile.getDirection().getClockWise();
        Direction behind = tile.getDirection().getOpposite();
        var frame = new ArrayList<BlockPos>();
        for (int x = -4; x <= 4; x++) for (int y = -4; y <= 4; y++) for (int z = 0; z <= 8; z++) {
            int edgeCoordinates = (Math.abs(x) == 4 ? 1 : 0) + (Math.abs(y) == 4 ? 1 : 0) + (z == 0 || z == 8 ? 1 : 0);
            if (edgeCoordinates < 2) continue;
            frame.add(tile.getBlockPos().relative(right, x).above(y).relative(behind, z));
        }
        frame.add(tile.getBlockPos().relative(behind, 4));
        helper.assertTrue(frame.size() == 93, "The fixture must contain exactly 92 frame edges and one core");
        frame.forEach(pos -> helper.getLevel().setBlock(pos, casing().defaultBlockState(), 3));
        return List.copyOf(frame);
    }

    private static net.minecraft.world.level.block.Block casing() {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("mekanism", "steel_casing"));
    }
    private static void clearFrame(GameTestHelper helper, List<BlockPos> frame) {
        frame.forEach(pos -> helper.getLevel().setBlock(pos, Blocks.AIR.defaultBlockState(), 3));
    }
    private static IInventorySlot input(UniversalMagicMachineBlockEntity tile, int slot) { return tile.getLogicalSlot(slot); }
    private static IInventorySlot output(UniversalMagicMachineBlockEntity tile) { return tile.getLogicalSlot(NativeMagicMachineBlockEntity.OUTPUT_SLOT); }
    private static void fillEnergy(UniversalMagicMachineBlockEntity tile) { tile.getNativeEnergyContainer().setEnergy(tile.getNativeEnergyContainer().getMaxEnergy()); }

    private static void tick(UniversalMagicMachineBlockEntity tile, int count) {
        var levelData = (net.minecraft.world.level.storage.ServerLevelData) tile.getLevel().getLevelData();
        long realTime = tile.getLevel().getGameTime();
        long simulatedTime = Math.max(realTime, MANUAL_TIMES.getOrDefault(tile, realTime));
        try {
            var update = UniversalMagicMachineBlockEntity.class.getDeclaredMethod("onUpdateServer");
            update.setAccessible(true);
            // Native polling observes a progressing clock, while the isolated fixture
            // restores world time before returning to the real GameTest scheduler.
            for (int index = 0; index < count; index++) {
                levelData.setGameTime(++simulatedTime);
                update.invoke(tile);
            }
        } catch (InvocationTargetException failure) {
            throw new AssertionError("Actual universal machine update failed", failure.getCause());
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("Unable to tick the actual protected native processing hook", failure);
        } finally {
            MANUAL_TIMES.put(tile, simulatedTime);
            levelData.setGameTime(realTime);
        }
    }
    private static void untilOutput(GameTestHelper helper, UniversalMagicMachineBlockEntity tile, int expected) {
        for (int count = 0; count < 4000 && output(tile).getCount() < expected; count++) tick(tile, 1);
        helper.assertTrue(output(tile).getCount() == expected, "Expected " + expected + " actual results, got " + output(tile).getStack()
                + ", progress=" + tile.getProgress() + ", Common Magic=" + tile.getResource(UniversalMagicResources.COMMON)
                + ", structure=" + tile.isStructureFormed() + ", inputs=" + input(tile, 0).getStack() + "/" + input(tile, 1).getStack());
    }
}
