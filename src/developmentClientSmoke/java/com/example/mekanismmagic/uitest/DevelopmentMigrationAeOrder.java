package com.example.mekanismmagic.uitest;

import appeng.api.config.Actionable;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.security.IActionSource;
import appeng.api.parts.PartHelper;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.util.AEColor;
import appeng.block.crafting.PatternProviderBlock;
import appeng.block.crafting.PushDirection;
import appeng.blockentity.crafting.PatternProviderBlockEntity;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import appeng.core.definitions.AEParts;
import appeng.menu.MenuOpener;
import appeng.menu.SlotSemantics;
import appeng.menu.locator.MenuLocators;
import appeng.menu.me.items.PatternEncodingTermMenu;
import appeng.parts.encoding.EncodingMode;
import com.example.mekanismmagic.integration.universal.UniversalMachineProfile;
import com.example.mekanismmagic.integration.universal.UniversalMachineRegistries;
import com.example.mekanismmagic.integration.universal.UniversalMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.universal.UniversalMagicMachineContainer;
import com.example.mekanismmagic.integration.universal.UniversalMagicResources;
import com.example.mekanismmagic.integration.universal.UniversalProcessRecipe;
import com.example.mekanismmagic.integration.universal.UniversalRecipeCatalog;
import com.example.mekanismmagic.integration.universal.UniversalRepair;
import com.example.mekanismmagic.integration.universal.client.jei.UniversalMagicJeiPlugin;
import com.example.mekanismmagic.integration.arsnouveau.ArsApparatusRecipeViews;
import com.example.mekanismmagic.integration.goety.DarkRitualExecution;
import com.example.mekanismmagic.integration.goety.DarkRitualRecipeBridge;
import com.example.mekanismmagic.upgrade.MagicUpgrades;
import com.sammy.malum.common.item.augment.AcceleratingInlayItem;
import hellfirepvp.astralsorcery.common.lib.DataComponentsAS;
import hellfirepvp.astralsorcery.common.lib.ItemsAS;
import hellfirepvp.astralsorcery.common.lib.LumenAS;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerBlock;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Future;

final class DevelopmentMigrationAeOrder {
    // The drive is north of the terminal cable. The screen must face the player, leaving the drive side connected.
    private static final Direction TERMINAL_FACE = Direction.SOUTH;
    enum Scenario {
        STEW("goety:cauldron/mushroom_stew", UniversalMachineProfile.ASSEMBLY),
        GOETY("mekanism_magic:soul_mending_equipment", UniversalMachineProfile.CONVERSION),
        MALUM("malum:spirit_repair/iron_restoration", UniversalMachineProfile.CONVERSION),
        APPARATUS("ars_nouveau:enchanters_sword", UniversalMachineProfile.ASSEMBLY),
        FLOWER("goety:cauldron/suspicious_stew", UniversalMachineProfile.ASSEMBLY),
        FORGE("goety:black_iron/black_iron_boots", UniversalMachineProfile.RITUAL),
        STAFF("goety:void_staff", UniversalMachineProfile.RITUAL),
        FOCUSING("mekanism_magic:malum_focusing/augmented/minecraft/spirit_crucible/prismarine_shard", UniversalMachineProfile.ASSEMBLY),
        STARDEW("mekanism_magic:astral_stardew_binding/astralsorcery/liquid_starlight/bind_lumen", UniversalMachineProfile.ASSEMBLY);

        final ResourceLocation recipe;
        final UniversalMachineProfile profile;

        Scenario(String recipe, UniversalMachineProfile profile) {
            this.recipe = ResourceLocation.parse(recipe);
            this.profile = profile;
        }
    }

    private final Scenario scenario;
    private final ResourceLocation recipeId;
    private final int station;
    private ItemStack focus = ItemStack.EMPTY;
    private int focusSlot = -1;
    private AEItemKey product;
    private int quantity;
    private volatile int stage;
    private int observedStage = -1;
    private int ticksAtStage;
    private volatile Throwable failure;
    private volatile Map<String, Object> receipt;
    private PatternProviderBlockEntity provider;
    private UniversalMagicMachineBlockEntity machine;
    private BlockPos terminalPos;
    private Future<ICraftingPlan> calculation;

    private DevelopmentMigrationAeOrder(Scenario scenario, ResourceLocation id, int station) {
        this.scenario = scenario;
        this.recipeId = id;
        this.station = station;
    }

    static List<DevelopmentMigrationAeOrder> cases(Minecraft mc, boolean dynamic, boolean allMedia) {
        var cases = new ArrayList<DevelopmentMigrationAeOrder>();
        for (var scenario : Scenario.values()) {
            if (!dynamic && scenario != Scenario.STEW) continue;
            if (allMedia && scenario == Scenario.FOCUSING) {
                for (var entry : UniversalProcessRecipe.all(mc.level)) {
                    if (entry.value().patternUsesInstalledMedia() && entry.id().getPath().startsWith("malum_focusing/augmented/")) {
                        cases.add(new DevelopmentMigrationAeOrder(scenario, entry.id(), cases.size()));
                    }
                }
                check(cases.stream().anyMatch(order -> order.scenario == Scenario.FOCUSING), "No focusing orders found");
            } else {
                cases.add(new DevelopmentMigrationAeOrder(scenario, scenario.recipe, cases.size()));
            }
        }
        return cases;
    }

    Map<String, Object> tick(Minecraft mc, IJeiRuntime jei) {
        if (failure != null) throw new IllegalStateException("Real AE order did not complete: " + scenario, failure);
        if (receipt != null) return receipt;
        if (observedStage != stage) {
            observedStage = stage;
            ticksAtStage = 0;
            com.example.mekanismmagic.MekanismMagic.LOGGER.info("AE acceptance {} stage {}", recipeId, stage);
        }
        if (++ticksAtStage > (stage == 8 ? 4000 : 400)) {
            String terminal = mc.player != null && mc.player.containerMenu instanceof PatternEncodingTermMenu menu
                    ? menu.getMode() + ", first output: " + menu.getProcessingOutputSlots()[0].getItem() : "closed";
            throw new IllegalStateException(recipeId + " timed out at stage " + stage + ", terminal " + terminal);
        }
        check(mc.player != null, "Client disconnected during the AE test at stage " + stage);
        if (stage == 0) {
            stage = 1;
            onServer(mc, this::place);
        } else if (stage == 10 && PartHelper.getPart(mc.level, terminalPos, TERMINAL_FACE) != null) {
            stage = 11;
            if (scenario.profile == UniversalMachineProfile.CONVERSION) {
                onServer(mc, player -> {
                    machine.openGui(player);
                    stage = 12;
                });
            } else stage = 15;
        } else if (stage == 15) {
            onServer(mc, player -> {
                if (stage != 15) return;
                var terminal = PartHelper.getPart(AEParts.PATTERN_ENCODING_TERMINAL.asItem(), player.serverLevel(), terminalPos, TERMINAL_FACE);
                if (terminal != null && terminal.getGridNode() != null && terminal.getGridNode().isActive()
                        && provider.getMainNode().isActive() && terminal.getGridNode().getGrid() == provider.getLogic().getGrid()) {
                    openTerminal(player);
                }
            });
        } else if (stage == 12 && mc.player.containerMenu instanceof UniversalMagicMachineContainer machineMenu) {
            var manager = jei.getRecipeManager();
            var type = UniversalMagicJeiPlugin.recipeType(scenario.profile);
            var recipe = manager.createRecipeLookup(type).get().filter(row -> row.id().equals(recipeId)).findFirst().orElseThrow();
            var category = manager.getRecipeCategory(type);
            var layout = manager.createRecipeLayoutDrawable(category, recipe, jei.getJeiHelpers().getFocusFactory().getEmptyFocusGroup())
                    .orElseThrow();
            var handler = jei.getRecipeTransferManager().getRecipeTransferHandler(machineMenu, category).orElseThrow();
            check(handler.transferRecipe(machineMenu, recipe, layout.getRecipeSlotsView(), mc.player, false, false) == null
                            && handler.transferRecipe(machineMenu, recipe, layout.getRecipeSlotsView(), mc.player, false, true) == null,
                    "JEI machine lock failed for " + scenario);
            stage = 13;
        } else if (stage == 13 && mc.player.containerMenu instanceof UniversalMagicMachineContainer machineMenu
                && machineMenu.getTileEntity().recipeSelection().locked()) {
            stage = 15;
        } else if (stage == 2 && mc.player.containerMenu instanceof PatternEncodingTermMenu menu) {
            var manager = jei.getRecipeManager();
            var type = UniversalMagicJeiPlugin.recipeType(scenario.profile);
            var factory = jei.getJeiHelpers().getFocusFactory();
            // Enchantment holders must come through the real client registry and inventory sync.
            var actual = focusSlot < 0 ? ItemStack.EMPTY : mc.player.getInventory().getItem(focusSlot).copy();
            if (focusSlot >= 0 && !actual.is(focus.getItem())) return null;
            var focuses = actual.isEmpty() ? factory.getEmptyFocusGroup() : factory.createFocusGroup(
                    List.of(factory.createFocus(RecipeIngredientRole.INPUT, VanillaTypes.ITEM_STACK, actual)));
            var matches = manager.createRecipeLookup(type).limitFocus(focuses.getAllFocuses()).get()
                    .filter(row -> row.id().equals(recipeId)).toList();
            check(matches.size() == 1, scenario + " focused JEI rows: " + matches.size());
            var recipe = matches.getFirst();
            var category = manager.getRecipeCategory(type);
            var layout = manager.createRecipeLayoutDrawable(category, recipe, focuses).orElseThrow();
            var handler = jei.getRecipeTransferManager().getRecipeTransferHandler(menu, category).orElseThrow();
            if (!actual.isEmpty()) {
                var sample = manager.createRecipeLayoutDrawable(category, recipe, factory.getEmptyFocusGroup()).orElseThrow();
                check(handler.transferRecipe(menu, recipe, sample.getRecipeSlotsView(), mc.player, false, false) != null,
                        scenario + " accepted a generic example as an exact order");
                check(layout.getRecipeSlotsView().findSlotByName(UniversalMagicJeiPlugin.FOCUSED_INPUT)
                        .flatMap(slot -> slot.getDisplayedItemStack()).filter(stack -> ItemStack.matches(stack, actual)).isPresent(),
                        scenario + " JEI did not display the exact focused input");
            }
            check(handler.transferRecipe(menu, recipe, layout.getRecipeSlotsView(), mc.player, false, false) == null,
                    "JEI cannot transfer " + scenario);
            check(menu.getProcessingOutputSlots()[0].getItem().isEmpty(), "Transfer preview modified the terminal");
            check(handler.transferRecipe(menu, recipe, layout.getRecipeSlotsView(), mc.player, false, true) == null,
                    "JEI refused to transfer the recipe");
            stage = 3;
        } else if (stage == 3 && mc.player.containerMenu instanceof PatternEncodingTermMenu menu
                && menu.getMode() == EncodingMode.PROCESSING && !menu.getProcessingOutputSlots()[0].getItem().isEmpty()) {
            menu.encode();
            stage = 4;
        } else if (stage == 4 && mc.player.containerMenu instanceof PatternEncodingTermMenu menu
                && !menu.getSlots(SlotSemantics.ENCODED_PATTERN).getFirst().getItem().isEmpty()) {
            stage = 5;
            onServer(mc, this::publish);
        } else if (stage == 6 || stage == 7 || stage == 8) {
            onServer(mc, this::advance);
        }
        return null;
    }

    private BlockPos freeSite(ServerLevel level) {
        // Save copies may already contain a previous test grid. Leave a gap on every side.
        for (int y = 301; y + 3 < level.getMaxBuildHeight(); y += 5) {
            var origin = new BlockPos(27 + 5 * (station % 8), y, 4 + 8 * (station / 8));
            if (BlockPos.betweenClosedStream(origin.offset(-1, -1, -1), origin.offset(2, 3, 5))
                    .allMatch(level::isEmptyBlock)) return origin;
        }
        throw new IllegalStateException("No free space for an isolated AE test grid");
    }

    private void place(ServerPlayer player) {
        var level = player.serverLevel();
        var origin = freeSite(level);
        terminalPos = origin.offset(1, 1, 2);
        var block = switch (scenario.profile) {
            case CONVERSION -> UniversalMachineRegistries.UNIVERSAL_MAGIC_MACHINE_BLOCK.get();
            case ASSEMBLY -> UniversalMachineRegistries.UNIVERSAL_MAGIC_ASSEMBLY_BLOCK.get();
            case RITUAL -> UniversalMachineRegistries.UNIVERSAL_MAGIC_RITUAL_BLOCK.get();
            default -> throw new IllegalStateException("Unknown terminal fixture " + scenario);
        };
        level.setBlockAndUpdate(origin, block.defaultBlockState());
        level.setBlockAndUpdate(origin.above(), AEBlocks.PATTERN_PROVIDER.block().defaultBlockState()
                .setValue(PatternProviderBlock.PUSH_DIRECTION, PushDirection.DOWN));
        level.setBlockAndUpdate(origin.offset(1, 1, 0), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        level.setBlockAndUpdate(origin.offset(1, 1, 1), AEBlocks.DRIVE.block().defaultBlockState());
        level.setBlockAndUpdate(origin.offset(0, 1, 1), AEBlocks.CRAFTING_STORAGE_4K.block().defaultBlockState());
        check(PartHelper.setPart(level, origin.east(), null, player, AEParts.GLASS_CABLE.item(AEColor.TRANSPARENT)) != null,
                "Failed to install machine ME cable");
        check(PartHelper.setPart(level, terminalPos, null, player, AEParts.GLASS_CABLE.item(AEColor.TRANSPARENT)) != null,
                "Failed to install terminal ME cable");
        var terminal = PartHelper.setPart(level, terminalPos, TERMINAL_FACE, player, AEParts.PATTERN_ENCODING_TERMINAL.asItem());
        check(terminal != null, "Failed to install native encoding terminal");
        machine = (UniversalMagicMachineBlockEntity) level.getBlockEntity(origin);
        provider = (PatternProviderBlockEntity) level.getBlockEntity(origin.above());
        var drive = (DriveBlockEntity) level.getBlockEntity(origin.offset(1, 1, 1));
        check(drive.getInternalInventory().insertItem(0, AEItems.ITEM_CELL_16K.stack(), false).isEmpty(), "ME item disk rejected");
        check(drive.getInternalInventory().insertItem(1, AEItems.FLUID_CELL_1K.stack(), false).isEmpty(), "ME fluid disk rejected");
        machine.getNativeEnergyContainer().setEnergy(machine.getNativeEnergyContainer().getMaxEnergy());
        var expected = expectedProduct(level);
        if (!focus.isEmpty()) {
            focusSlot = player.getInventory().getFreeSlot();
            check(focusSlot >= 0, "No inventory space for the JEI focus");
            player.getInventory().setItem(focusSlot, focus.copy());
            player.inventoryMenu.broadcastChanges();
        }
        product = AEItemKey.of(expected);
        quantity = expected.getCount();
        var branch = UniversalProcessRecipe.find(level, recipeId).map(UniversalProcessRecipe::branch)
                .orElse(UniversalProcessRecipe.DEFAULT_BRANCH);
        if (scenario.profile != UniversalMachineProfile.CONVERSION) {
            check(machine.lockFromCatalog(recipeId, branch), "Cannot lock " + scenario);
        }
        if (scenario.profile == UniversalMachineProfile.RITUAL) {
            var recipe = UniversalProcessRecipe.find(level, recipeId).orElseThrow();
            machine.getLogicalSlot(UniversalMagicMachineBlockEntity.CONTEXT_SLOT)
                    .setStack(recipe.media().getFirst().ingredient().getItems()[0].copyWithCount(1));
            if (recipe.requiresEnvironment()) machine.getComponent().addUpgrades(MagicUpgrades.environment(), 1);
            for (var liquid : recipe.fluids()) {
                check(liquid.consumeChance() == 0 && machine.fluids().port(true, false)
                        .fill(liquid.stock().copy(), IFluidHandler.FluidAction.EXECUTE) == liquid.stock().getAmount(),
                        "Could not install the working bath " + scenario);
            }
        }
        player.connection.teleport(terminalPos.getX() + .5, terminalPos.getY() + .1, terminalPos.getZ() + 2.5, 180, 10);
        player.getAbilities().mayfly = true;
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        stage = 10;
    }

    private ItemStack expectedProduct(ServerLevel level) {
        if (scenario == Scenario.FOCUSING) {
            var recipe = UniversalProcessRecipe.find(level, recipeId).orElseThrow();
            machine.getLogicalSlot(UniversalMagicMachineBlockEntity.CONTEXT_SLOT)
                    .setStack(recipe.media().getFirst().ingredient().getItems()[0].copyWithCount(1));
            var speed = java.util.Arrays.stream(recipe.media().getLast().ingredient().getItems())
                    .filter(stack -> stack.getItem() instanceof AcceleratingInlayItem).findFirst().orElseThrow();
            machine.getLogicalSlot(UniversalMagicMachineBlockEntity.CHALK_SLOT_START).setStack(speed.copyWithCount(1));
            return recipe.result().copy();
        }
        if (scenario == Scenario.STARDEW) {
            focus = ItemsAS.STARDEW.toStack();
            focus.set(DataComponents.POTION_CONTENTS, new net.minecraft.world.item.alchemy.PotionContents(net.minecraft.world.item.alchemy.Potions.WATER));
            focus.set(DataComponents.CUSTOM_NAME, Component.literal("JEI Stardew"));
            var crystal = ItemsAS.LUMEN_CRYSTAL.toStack();
            crystal.set(DataComponentsAS.LUMEN, new hellfirepvp.astralsorcery.common.component.LumenComponent(LumenAS.AEVITAS));
            machine.getLogicalSlot(UniversalMagicMachineBlockEntity.CONTEXT_SLOT).setStack(crystal.copy());
            return com.example.mekanismmagic.integration.astralsorcery.AstralImmersionExecution
                    .bindStardewAtMinimum(level.registryAccess(), crystal, focus);
        }
        if (scenario == Scenario.STEW) return new ItemStack(Items.MUSHROOM_STEW, 3);
        if (scenario == Scenario.FLOWER) {
            focus = new ItemStack(Items.DANDELION);
            var stew = new ItemStack(Items.SUSPICIOUS_STEW, 3);
            stew.set(DataComponents.SUSPICIOUS_STEW_EFFECTS, ((FlowerBlock) Blocks.DANDELION).getSuspiciousEffects());
            return stew;
        }
        if (scenario.profile == UniversalMachineProfile.RITUAL) {
            if (scenario == Scenario.FORGE) {
                focus = new ItemStack(Items.IRON_BOOTS);
                focus.setDamageValue(focus.getMaxDamage() / 2);
                focus.enchant(level.registryAccess().holderOrThrow(Enchantments.UNBREAKING), 2);
            } else {
                focus = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("goety:dark_wand")));
                var spell = new ItemStack(com.Polarice3.Goety.common.items.ModItems.PULVERIZE_FOCUS.get());
                var handler = com.Polarice3.Goety.common.items.handler.SoulUsingItemHandler.get(focus);
                check(handler.insertItem(spell).isEmpty(), "The wand did not take its focus");
            }
            var view = DarkRitualRecipeBridge.byId(level.getRecipeManager(), recipeId.toString()).orElseThrow();
            return DarkRitualExecution.itemResult(level, view, focus);
        }
        focus = new ItemStack(switch (scenario) {
            case GOETY -> Items.DIAMOND_SHOVEL;
            case MALUM -> Items.IRON_AXE;
            default -> Items.DIAMOND_SWORD;
        });
        focus.set(DataComponents.CUSTOM_NAME, Component.literal("JEI " + scenario.name()));
        focus.enchant(level.registryAccess().holderOrThrow(Enchantments.UNBREAKING), 1);
        if (scenario == Scenario.APPARATUS) {
            var recipe = ArsApparatusRecipeViews.recipes(level).stream().filter(view -> view.id().equals(recipeId))
                    .findFirst().orElseThrow().recipe();
            var parts = new ArrayList<ItemStack>();
            parts.add(focus.copy());
            ArsApparatusRecipeViews.pedestalIngredients(recipe).forEach(i -> parts.add(i.getItems()[0].copyWithCount(1)));
            return ArsApparatusRecipeViews.assembleExact(level, recipe, parts).orElseThrow();
        }
        focus.setDamageValue(scenario == Scenario.GOETY ? 2 : 90);
        return UniversalRepair.find(level, scenario.profile, recipeId).orElseThrow().result(focus).orElseThrow();
    }

    private void openTerminal(ServerPlayer player) {
        if (scenario.profile == UniversalMachineProfile.CONVERSION) {
            check(machine.recipeSelection().locked()
                            && machine.recipeSelection().accepts(recipeId, UniversalProcessRecipe.DEFAULT_BRANCH),
                    "JEI did not install the selected repair lock on the server");
        }
        var terminal = PartHelper.getPart(AEParts.PATTERN_ENCODING_TERMINAL.asItem(), player.serverLevel(), terminalPos, TERMINAL_FACE);
        check(terminal != null && MenuOpener.open(PatternEncodingTermMenu.TYPE, player, MenuLocators.forPart(terminal)),
                "Could not open native encoding terminal");
        var menu = (PatternEncodingTermMenu) player.containerMenu;
        menu.getSlots(SlotSemantics.BLANK_PATTERN).getFirst().set(AEItems.BLANK_PATTERN.stack());
        stage = 2;
    }

    private void publish(ServerPlayer player) {
        var menu = (PatternEncodingTermMenu) player.containerMenu;
        ItemStack pattern = menu.getSlots(SlotSemantics.ENCODED_PATTERN).getFirst().getItem().copy();
        var definition = PatternDetailsHelper.decodePattern(pattern, player.serverLevel());
        var expectedOutputs = new ArrayList<GenericStack>();
        expectedOutputs.add(new GenericStack(product, quantity));
        if (scenario == Scenario.STAFF) expectedOutputs.add(new GenericStack(AEItemKey.of(Items.GLASS_BOTTLE), 1));
        check(definition != null && definition.getOutputs().equals(expectedOutputs),
                "Encoded product lost quantity or components for " + scenario);
        var grid = provider.getLogic().getGrid();
        var source = IActionSource.ofMachine(() -> provider.getMainNode().getNode());
        var stock = grid.getStorageService().getInventory();
        boolean water = false;
        var items = new ArrayList<ItemStack>();
        for (var input : definition.getInputs()) {
            var key = input.getPossibleInputs()[0];
            long count = key.amount() * input.getMultiplier();
            check(stock.insert(key.what(), count, Actionable.MODULATE, source) == count, "Physical drive rejected " + key);
            if (key.what() instanceof AEFluidKey) water = true;
            if (key.what() instanceof AEItemKey item) items.add(item.toStack(Math.toIntExact(count)));
        }
        check(water == (scenario == Scenario.STEW || scenario == Scenario.FLOWER || scenario == Scenario.STARDEW),
                "Wrong fluid input for " + scenario);
        if (scenario == Scenario.FOCUSING || scenario == Scenario.STARDEW) {
            var media = UniversalProcessRecipe.find(player.serverLevel(), recipeId).orElseThrow().media();
            check(items.stream().noneMatch(stack -> media.stream().anyMatch(need -> need.ingredient().test(stack))),
                    "A medium was encoded as a consumable");
        }
        if (focusSlot >= 0) {
            // A Goety wand initializes spell data on inventory ticks before the player opens JEI.
            var actual = player.getInventory().getItem(focusSlot);
            check(actual.is(focus.getItem()) && actual.getCount() == focus.getCount(), "JEI consumed the original item");
            check(items.stream().anyMatch(stack -> ItemStack.matches(stack, actual)),
                    "Encoded item differs from the real inventory stack: " + scenario);
            if (scenario == Scenario.STAFF) {
                var spell = com.Polarice3.Goety.common.items.handler.SoulUsingItemHandler.get(actual.copy()).getSlot();
                check(spell.is(com.Polarice3.Goety.common.items.ModItems.PULVERIZE_FOCUS.get()), "Wand lost its embedded focus");
            }
            player.getInventory().setItem(focusSlot, ItemStack.EMPTY);
        }
        int cost = UniversalProcessRecipe.find(player.serverLevel(), recipeId).map(UniversalProcessRecipe::magic)
                .orElseGet(() -> {
                    var plan = UniversalRecipeCatalog.exactDynamicPreview(player.serverLevel(), scenario.profile, recipeId, items)
                            .orElseThrow();
                    return Math.toIntExact(UniversalMagicResources.commonCost(plan.resourceCosts(), 1));
                });
        check(machine.insertResource(UniversalMagicResources.COMMON, cost, false) == cost,
                "Cannot fund " + scenario + " with " + cost + " Common Magic");
        provider.getLogic().getPatternInv().setItemDirect(0, pattern);
        provider.getLogic().updatePatterns();
        stage = 6;
    }

    private void advance(ServerPlayer player) throws Exception {
        var grid = provider.getLogic().getGrid();
        var service = grid.getCraftingService();
        var source = IActionSource.ofMachine(() -> provider.getMainNode().getNode());
        if (stage == 6 && service.isCraftable(product) && !service.getCpus().isEmpty()) {
            calculation = service.beginCraftingCalculation(player.serverLevel(), () -> source, product, quantity,
                    CalculationStrategy.REPORT_MISSING_ITEMS);
            stage = 7;
        } else if (stage == 7 && calculation.isDone()) {
            var plan = calculation.get();
            check(!plan.simulation() && plan.missingItems().isEmpty(), "AE could not fund " + scenario);
            var cpu = service.getCpus().stream().filter(c -> !c.isBusy() && c.getAvailableStorage() >= plan.bytes()).findFirst().orElseThrow();
            var result = service.submitJob(plan, null, cpu, false, source);
            check(result.successful(), "AE CPU rejected the encoded job: " + result.errorCode());
            stage = 8;
        } else if (stage == 8 && grid.getStorageService().getInventory().getAvailableStacks().get(product) == quantity) {
            if (scenario == Scenario.FORGE) {
                var bath = machine.fluids().stack(0);
                check(bath.getFluid() == net.minecraft.world.level.material.Fluids.LAVA && bath.getAmount() == 1000,
                        "Processing used up the installed working lava");
            } else check(!machine.fluids().hasInput(), "AE job did not consume the specified fluid");
            if (scenario == Scenario.STAFF && grid.getStorageService().getInventory().getAvailableStacks()
                    .get(AEItemKey.of(Items.GLASS_BOTTLE)) != 1) return;
            check(machine.getResource(UniversalMagicResources.COMMON) == 0, "AE job did not settle magic");
            if (scenario == Scenario.FOCUSING) {
                check(machine.getLogicalSlot(UniversalMagicMachineBlockEntity.CHALK_SLOT_START).getStack().getItem()
                        instanceof AcceleratingInlayItem, "Speed augment was consumed");
            }
            if (scenario == Scenario.STARDEW) {
                var seed = machine.getLogicalSlot(UniversalMagicMachineBlockEntity.CONTEXT_SLOT).getStack();
                check(seed.has(DataComponentsAS.LUMEN) && seed.get(DataComponentsAS.LUMEN).lumen().is(LumenAS.AEVITAS.getKey()),
                        "Star binding consumed or changed the physical lumen");
            }
            receipt = Map.of("recipe", recipeId.toString(), "patternOutput", product.toString(),
                    "quantityInDrive", quantity, "jeiTransfer", true, "nativeTerminalEncoded", true, "realCpu", true,
                    "jeiMachineLock", scenario.profile == UniversalMachineProfile.CONVERSION,
                    "returnedBottles", scenario == Scenario.STAFF ? 1 : 0,
                    "retainedLavaMb", scenario == Scenario.FORGE ? machine.fluids().stack(0).getAmount() : 0);
            stage = 9;
        }
    }

    private void onServer(Minecraft mc, ServerAction run) {
        var server = mc.getSingleplayerServer();
        var player = mc.player.getUUID();
        server.execute(() -> {
            try {
                run.accept(server.getPlayerList().getPlayer(player));
            } catch (Throwable problem) {
                failure = problem;
            }
        });
    }

    @FunctionalInterface
    private interface ServerAction { void accept(ServerPlayer player) throws Exception; }

    private static void check(boolean pass, String message) {
        if (!pass) throw new IllegalStateException(message);
    }
}
