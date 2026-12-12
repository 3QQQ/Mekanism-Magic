package com.example.mekanismmagic.integration.ae2;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.integration.modules.itemlists.EncodingHelper;
import appeng.menu.me.items.PatternEncodingTermMenu;
import com.example.mekanismmagic.integration.universal.UniversalMachineProfile;
import com.example.mekanismmagic.integration.universal.UniversalProcessRecipe;
import com.example.mekanismmagic.integration.universal.UniversalRecipeCatalog;
import com.example.mekanismmagic.integration.universal.UniversalRecipeDisplay;
import com.example.mekanismmagic.integration.universal.client.jei.UniversalMagicJeiPlugin;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Encodes only exact, declared products; installed media remain in the machine. */
public final class Ae2UniversalJeiTransfer implements IRecipeTransferHandler<PatternEncodingTermMenu, UniversalRecipeDisplay> {
    private final RecipeType<UniversalRecipeDisplay> type;
    private final IRecipeTransferHandlerHelper helper;

    private Ae2UniversalJeiTransfer(RecipeType<UniversalRecipeDisplay> type, IRecipeTransferHandlerHelper helper) {
        this.type = type;
        this.helper = helper;
    }

    public static void register(IRecipeTransferRegistration registration) {
        for (var profile : List.of(UniversalMachineProfile.CONVERSION, UniversalMachineProfile.ASSEMBLY,
                UniversalMachineProfile.RITUAL)) {
            var type = UniversalMagicJeiPlugin.recipeType(profile);
            registration.addRecipeTransferHandler(new Ae2UniversalJeiTransfer(type, registration.getTransferHelper()), type);
        }
    }

    @Override public Class<PatternEncodingTermMenu> getContainerClass() { return PatternEncodingTermMenu.class; }
    @Override public Optional<MenuType<PatternEncodingTermMenu>> getMenuType() { return Optional.empty(); }
    @Override public RecipeType<UniversalRecipeDisplay> getRecipeType() { return type; }

    @Override
    public IRecipeTransferError transferRecipe(PatternEncodingTermMenu menu, UniversalRecipeDisplay display,
            IRecipeSlotsView slots, Player player, boolean maxTransfer, boolean doTransfer) {
        var recipe = UniversalProcessRecipe.find(player.level(), display.id()).orElse(null);
        var items = slots.getSlotViews(RecipeIngredientRole.INPUT).stream()
                .flatMap(slot -> slot.getDisplayedItemStack().stream()).map(ItemStack::copy).toList();
        var liquids = display.fluidInputs();
        if (recipe == null || recipe.supportsComponentPattern()) {
            if (recipe == null && (!display.dynamic() || !liquids.isEmpty() || !UniversalRecipeCatalog.canLock(player.level(), display))
                    || recipe != null && (recipe.profile() != display.profile() || !Ae2UniversalPatternRequest.supports(recipe))) {
                return userError("gui.mekanism_magic.universal.pattern_requires_exact_items");
            }
            // Plain spirits can use the displayed materials. A component-bearing input (e.g. Stardew) still needs a real focus.
            if ((recipe == null || recipe.patternRequiresFocus()) && slots.findSlotByName(UniversalMagicJeiPlugin.FOCUSED_INPUT)
                    .filter(slot -> slot.getRole() == RecipeIngredientRole.INPUT)
                    .flatMap(slot -> slot.getDisplayedItemStack()).isEmpty()) {
                return userError("jei.mekanism_magic.dynamic_recipe.exact_input_required");
            }
            if (items.size() > 16 || liquids.size() > 2 || items.stream().anyMatch(item -> item.getCount() > 64)) {
                return userError("jei.mekanism_magic.dynamic_recipe.terminal_too_small");
            }
            if (recipe == null && UniversalRecipeCatalog.exactDynamicPreview(player.level(), display.profile(), display.id(), items)
                    .filter(plan -> slots.getSlotViews(RecipeIngredientRole.OUTPUT).stream()
                            .anyMatch(slot -> slot.getDisplayedItemStack().filter(stack -> ItemStack.matches(stack, plan.output())).isPresent()))
                    .isEmpty()) return userError("jei.mekanism_magic.dynamic_recipe.stale_output");
            if (doTransfer) {
                var branch = recipe == null ? UniversalProcessRecipe.DEFAULT_BRANCH : recipe.branch();
                PacketDistributor.sendToServer(new Ae2UniversalPatternRequest(menu.containerId, display.profile().ordinal(),
                        display.id(), branch, items, liquids));
            }
            return null;
        }
        if (recipe.profile() != display.profile() || !recipe.hasExactPatternFluids()) {
            return userError("gui.mekanism_magic.universal.pattern_requires_exact_items");
        }
        if (recipe.exactPatternResult(items, liquids).filter(result -> ItemStack.matches(result, display.output())).isEmpty()
                || !ItemStack.matches(recipe.byproduct(), display.byproduct())
                || !FluidStack.matches(recipe.fluidResult(), display.fluidOutput())) {
            return userError("gui.mekanism_magic.universal.pattern_requires_exact_items");
        }
        Map<AEKey, Long> inputs = new LinkedHashMap<>();
        items.forEach(stack -> collect(inputs, GenericStack.fromItemStack(stack)));
        if (!recipe.retainsPatternFluid()) {
            liquids.forEach(stack -> collect(inputs, new GenericStack(AEFluidKey.of(stack), stack.getAmount())));
        }
        Map<AEKey, Long> outputs = new LinkedHashMap<>();
        collect(outputs, GenericStack.fromItemStack(recipe.result()));
        collect(outputs, GenericStack.fromItemStack(recipe.byproduct()));
        var fluidResult = recipe.fluidResult();
        if (!fluidResult.isEmpty()) collect(outputs, new GenericStack(AEFluidKey.of(fluidResult), fluidResult.getAmount()));
        if (inputs.isEmpty() || outputs.isEmpty()) return userError("gui.mekanism_magic.universal.pattern_requires_exact_items");
        if (inputs.size() > menu.getProcessingInputSlots().length || outputs.size() > menu.getProcessingOutputSlots().length) {
            return userError("jei.mekanism_magic.dynamic_recipe.terminal_too_small");
        }
        if (doTransfer) {
            EncodingHelper.encodeProcessingRecipe(menu, stacks(inputs).stream().map(List::of).toList(), stacks(outputs));
        }
        return null;
    }

    private static void collect(Map<AEKey, Long> amounts, GenericStack stack) {
        if (stack != null) amounts.merge(stack.what(), stack.amount(), Math::addExact);
    }

    private static List<GenericStack> stacks(Map<AEKey, Long> amounts) {
        return amounts.entrySet().stream().map(entry -> new GenericStack(entry.getKey(), entry.getValue())).toList();
    }

    private IRecipeTransferError userError(String key) {
        return helper.createUserErrorWithTooltip(Component.translatable(key));
    }
}
