package com.example.mekanismmagic.integration.ae2;

import appeng.api.parts.PartHelper;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.util.AEColor;
import appeng.block.crafting.PatternProviderBlock;
import appeng.block.crafting.PushDirection;
import appeng.blockentity.crafting.PatternProviderBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEParts;
import appeng.menu.me.items.PatternEncodingTermMenu;
import appeng.parts.encoding.EncodingMode;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.astralsorcery.AstralImmersionExecution;
import com.example.mekanismmagic.integration.universal.UniversalFactoryBlockEntity;
import com.example.mekanismmagic.integration.universal.UniversalMachineRegistries;
import com.example.mekanismmagic.integration.universal.UniversalMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.universal.UniversalProcessRecipe;
import com.sammy.malum.common.item.augment.AcceleratingInlayItem;
import com.sammy.malum.common.item.augment.IntricateAssemblyItem;
import hellfirepvp.astralsorcery.common.component.LumenComponent;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.ItemsAS;
import hellfirepvp.astralsorcery.common.lib.LumenAS;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;
import java.util.List;

import static com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity.CHALK_SLOT_START;
import static com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity.CONTAINMENT_SLOT;

@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class Ae2InstalledMediaGameTests {
    @GameTest(template = "igloo/top", templateNamespace = "minecraft", batch = "media_network", timeoutTicks = 400)
    public static void poweredTerminalReadsOnlyAccessibleLocksOnItsOwnGrid(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = FakePlayerFactory.getMinecraft(level);
        var center = helper.absolutePos(new BlockPos(3, 3, 3));
        var assembly = UniversalMachineRegistries.UNIVERSAL_MAGIC_ASSEMBLY_BLOCK.get().defaultBlockState();
        level.setBlockAndUpdate(center.west(), assembly);
        level.setBlockAndUpdate(center.above(), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        level.setBlockAndUpdate(center.east(), AEBlocks.PATTERN_PROVIDER.block().defaultBlockState()
                .setValue(PatternProviderBlock.PUSH_DIRECTION, PushDirection.DOWN));
        level.setBlockAndUpdate(center.east().below(), BuiltInRegistries.BLOCK.get(
                ResourceLocation.parse("mekanism_magic:basic_universal_assembly_factory")).defaultBlockState());
        var direct = (UniversalMagicMachineBlockEntity) level.getBlockEntity(center.west());
        var provider = (PatternProviderBlockEntity) level.getBlockEntity(center.east());
        var factory = (UniversalFactoryBlockEntity) level.getBlockEntity(center.east().below());
        var away = center.north(3);
        level.setBlockAndUpdate(away, assembly);
        level.setBlockAndUpdate(away.above(), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        var unrelated = (UniversalMagicMachineBlockEntity) level.getBlockEntity(away);
        PartHelper.setPart(level, center, null, player, AEParts.GLASS_CABLE.item(AEColor.TRANSPARENT));
        var terminal = PartHelper.setPart(level, center, Direction.SOUTH, player, AEParts.PATTERN_ENCODING_TERMINAL.asItem());
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(terminal != null && terminal.getGridNode() != null
                        && terminal.getGridNode().isActive() && provider.getMainNode().isActive()
                        && terminal.getGridNode().getGrid() == provider.getLogic().getGrid(), "Waiting for a powered encoding terminal"))
        .thenExecute(() -> {
            int checked = 0;
            for (var entry : UniversalProcessRecipe.all(level)) {
                var recipe = entry.value();
                if (!recipe.patternUsesInstalledMedia() || !entry.id().getPath().startsWith("malum_focusing/augmented/")) continue;
                var id = entry.id();
                var items = recipe.items().stream().map(input -> input.ingredient().getItems()[0].copyWithCount(input.count())).toList();
                var impetus = recipe.media().getFirst().ingredient().getItems()[0].copyWithCount(1);
                var augments = recipe.media().getLast().ingredient().getItems();
                var speed = Arrays.stream(augments).filter(stack -> stack.getItem() instanceof AcceleratingInlayItem).findFirst().orElseThrow();
                var lottery = Arrays.stream(augments).filter(stack -> stack.getItem() instanceof IntricateAssemblyItem).findFirst().orElseThrow();
                helper.assertTrue(Ae2UniversalPatternRequest.supports(recipe) && !recipe.patternRequiresFocus(),
                        "Deterministic focusing cannot be transferred: " + id);
                helper.assertTrue(unrelated.lockFromCatalog(id, recipe.branch()), "Failed to lock remote machine");
                unrelated.getLogicalSlot(CONTAINMENT_SLOT).setStack(impetus.copy());
                unrelated.getLogicalSlot(CHALK_SLOT_START).setStack(speed.copy());
                var remote = Ae2InstalledMediaPreview.resolve(player, terminal, id, recipe, items, List.of());
                helper.assertTrue("media_machine_missing".equals(remote.failure()), "Wrong lock or separate ME grid was used for " + id);
                helper.assertTrue(direct.lockFromCatalog(id, recipe.branch()), "Failed to lock " + id);
                direct.getLogicalSlot(CONTAINMENT_SLOT).setStack(impetus.copy());
                direct.getLogicalSlot(CHALK_SLOT_START).setEmpty();
                var missing = Ae2InstalledMediaPreview.resolve(player, terminal, id, recipe, items, List.of());
                helper.assertTrue("media_uncertain".equals(missing.failure()), "Missing augment was accepted: " + id + " / " + missing);
                direct.getLogicalSlot(CHALK_SLOT_START).setStack(lottery.copy());
                var uncertain = Ae2InstalledMediaPreview.resolve(player, terminal, id, recipe, items, List.of());
                helper.assertTrue("media_uncertain".equals(uncertain.failure()), "Chance bonus was promised for " + id);
                direct.getLogicalSlot(CHALK_SLOT_START).setStack(speed.copy());
                var exact = Ae2InstalledMediaPreview.resolve(player, terminal, id, recipe, items, List.of());
                helper.assertTrue(exact.failure() == null && exact.products().size() == 1
                                && ItemStack.matches(recipe.result(), exact.products().getFirst()),
                        "Failed to read actual installed media for " + id + " / " + exact);
                helper.assertTrue(ItemStack.matches(impetus, direct.getLogicalSlot(CONTAINMENT_SLOT).getStack())
                                && ItemStack.matches(speed, direct.getLogicalSlot(CHALK_SLOT_START).getStack()),
                        "Read-only pattern forecast mutated a medium");
                if (checked == 0) {
                    // GameTestServer has no profile cache for Mekanism's owner-name lookup.
                    // Seed only the fixture's UUID and run the real permission check.
                    var security = direct.getSecurity();
                    var previous = security.getOwnerUUID();
                    var mode = security.getMode();
                    try {
                        var owner = security.getClass().getDeclaredField("ownerUUID");
                        owner.setAccessible(true);
                        try {
                            owner.set(security, java.util.UUID.randomUUID());
                            security.setMode(mekanism.api.security.SecurityMode.PRIVATE);
                            var denied = Ae2InstalledMediaPreview.resolve(player, terminal, id, recipe, items, List.of());
                            helper.assertTrue("media_machine_missing".equals(denied.failure()), "Inaccessible machine disclosed a prediction");
                        } finally {
                            security.setMode(mode);
                            owner.set(security, previous);
                        }
                    } catch (ReflectiveOperationException failure) {
                        throw new AssertionError("Failed to set up a private test machine", failure);
                    }
                }
                checked++;
            }
            MekanismMagic.LOGGER.info("AE media preview checked {} augmented focusing recipes", checked);
            if (ModCompatibility.malumIntegrationEnabled()) helper.assertTrue(checked > 0, "Missing Malum focusing recipes");
            if (ModCompatibility.astralSorceryIntegrationEnabled()) {
                var id = ResourceLocation.parse("mekanism_magic:astral_stardew_binding/astralsorcery/liquid_starlight/bind_lumen");
                var recipe = UniversalProcessRecipe.find(level, id).orElseThrow();
                var star = ItemsAS.STARDEW.toStack();
                star.set(DataComponents.POTION_CONTENTS, new PotionContents(Potions.WATER));
                var items = List.of(recipe.items().getFirst().ingredient().getItems()[0].copyWithCount(1), star);
                var fluids = List.of(recipe.fluids().getFirst().stock().copy());
                var seed = ItemsAS.LUMEN_CRYSTAL.toStack();
                seed.set(DataComponentsAS.LUMEN, new LumenComponent(LumenAS.AEVITAS));
                var other = ItemsAS.LUMEN_CRYSTAL.toStack();
                other.set(DataComponentsAS.LUMEN, new LumenComponent(LumenAS.ARMARA));
                helper.assertTrue(recipe.patternRequiresFocus() && recipe.acceptsPatternFocus(1, star)
                                && !recipe.acceptsPatternFocus(0, items.getFirst()), "Stardew must supply the real potion focus");
                helper.assertTrue(factory.lockFromCatalog(id, recipe.branch()), "Cannot lock an assembly factory");
                factory.getLogicalSlot(CONTAINMENT_SLOT).setStack(seed.copy());
                var expected = AstralImmersionExecution.bindStardewAtMinimum(level.registryAccess(), seed, star);
                var exact = Ae2InstalledMediaPreview.resolve(player, terminal, id, recipe, items, fluids);
                helper.assertTrue(!expected.isEmpty() && exact.products().size() == 1 && ItemStack.matches(expected, exact.products().getFirst()),
                        "The provider's factory did not supply its actual typed seed: " + exact);
                helper.assertTrue(direct.lockFromCatalog(id, recipe.branch()), "Failed to lock second machine");
                direct.getLogicalSlot(CONTAINMENT_SLOT).setStack(other);
                direct.getLogicalSlot(CHALK_SLOT_START).setEmpty();
                var conflict = Ae2InstalledMediaPreview.resolve(player, terminal, id, recipe, items, fluids);
                helper.assertTrue("media_conflict".equals(conflict.failure()) && conflict.products().isEmpty(),
                        "Different active seeds on the same ME grid were silently disambiguated: " + conflict);
                var prior = player.containerMenu;
                player.moveTo(center.getX() + .5, center.getY(), center.getZ() + 2.5);
                var menu = new PatternEncodingTermMenu(7, player.getInventory(), terminal);
                player.containerMenu = menu;
                try {
                    terminal.getLogic().setMode(EncodingMode.PROCESSING);
                    menu.setMode(EncodingMode.PROCESSING);
                    var beforeInput = new GenericStack(AEItemKey.of(Items.BRICK), 9);
                    var beforeOutput = new GenericStack(AEItemKey.of(Items.CLAY_BALL), 3);
                    menu.getProcessingInputSlots()[0].set(GenericStack.wrapInItemStack(beforeInput));
                    menu.getProcessingOutputSlots()[0].set(GenericStack.wrapInItemStack(beforeOutput));
                    helper.assertTrue(menu.stillValid(player) && beforeInput.equals(GenericStack.fromItemStack(menu.getProcessingInputSlots()[0].getItem()))
                                    && beforeOutput.equals(GenericStack.fromItemStack(menu.getProcessingOutputSlots()[0].getItem())),
                            "Test terminal did not retain its original filters");
                    var request = new Ae2UniversalPatternRequest(menu.containerId, recipe.profile().ordinal(), id, recipe.branch(), items, fluids);
                    request.apply(player);
                    helper.assertTrue(beforeInput.equals(GenericStack.fromItemStack(menu.getProcessingInputSlots()[0].getItem()))
                                    && beforeOutput.equals(GenericStack.fromItemStack(menu.getProcessingOutputSlots()[0].getItem())),
                            "Ambiguous preview cleared a terminal filter");
                    direct.getLogicalSlot(CONTAINMENT_SLOT).setStack(seed.copy());
                    request.apply(player);
                    helper.assertTrue(GenericStack.fromItemStack(expected).equals(
                            GenericStack.fromItemStack(menu.getProcessingOutputSlots()[0].getItem())),
                            "A consistent forecast did not replace the terminal filter");
                } finally {
                    player.containerMenu = prior;
                    menu.removed(player);
                }
                var same = Ae2InstalledMediaPreview.resolve(player, terminal, id, recipe, items, fluids);
                helper.assertTrue(same.products().size() == 1 && ItemStack.matches(expected, same.products().getFirst()),
                        "Identical products on parallel machines should be encodable");
            }
        }).thenSucceed();
    }
}
