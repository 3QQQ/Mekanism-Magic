package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.astralsorcery.AstralImmersionRecipeBridge;
import com.example.mekanismmagic.integration.common.resource.LumenResources;
import hellfirepvp.astralsorcery.common.lib.FluidsAS;
import hellfirepvp.astralsorcery.common.lib.RecipeTypesAS;
import hellfirepvp.astralsorcery.common.recipe.liquid.output.LiquidStarlightOutputDropItem;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.List;

import static com.example.mekanismmagic.integration.universal.NativeProcessProjection.*;
import static com.example.mekanismmagic.integration.universal.UniversalMachineProfile.*;

/** Fixed native Astral definitions expressed only as machine inventory, FE, common magic and real fluids. */
final class UniversalAstralAdapter implements EarlyMagicSource {
    static final UniversalAstralAdapter WORKSTATION = new UniversalAstralAdapter();

    private UniversalAstralAdapter() { }

    @Override public List<CollectorProgram> collectors() { return List.of(CollectorProgram.TREE); }

    @Override public List<ExchangeType> exchanges() {
        var types = new ArrayList<ExchangeType>();
        for (var id : LumenResources.IDS) {
            types.add(new ExchangeType(id, 1, 4000, "mekanism_magic.storage.lumen." + id.getPath()));
        }
        types.add(new ExchangeType(UniversalMagicResources.STARLIGHT, 1, UniversalMagicResources.STARLIGHT_CAPACITY,
                "mekanism_magic.storage.liquid_starlight"));
        return List.copyOf(types);
    }

    @Override public void processes(Level level, List<RecipeHolder<UniversalProcessRecipe>> out) {
        UniversalAstralFluidProcesses.infusion(level, out);
        immersion(level, out);
        UniversalAstralItemProcesses.append(level, out);
        UniversalAstralCultivation.append(level, out);
        UniversalAstralLumenItems.append(level, out);
        UniversalAstralFluidProcesses.reactions(level, out);
        UniversalAstralAltar.append(level, out);
        UniversalAstralAltarUpgrades.append(level, out);
        UniversalAstralFocal.append(level, out);
        UniversalAstralAttunement.append(level, out);
    }

    private static void immersion(Level level, List<RecipeHolder<UniversalProcessRecipe>> out) {
        var manager = level.getRecipeManager();
        var unsupported = manager.getAllRecipesFor(RecipeTypesAS.LIQUID_STARLIGHT_TYPE.get()).stream()
                .filter(holder -> !AstralImmersionRecipeBridge.supported(holder.value())).toList();
        for (var holder : AstralImmersionRecipeBridge.scan(manager)) {
            var recipe = holder.value();
            if (!(recipe.getOutputModifiers().getFirst() instanceof LiquidStarlightOutputDropItem output)) continue;
            var raw = recipe.getInput().ingredient();
            // An unknown world modifier may have been the native winner for the same real input.
            var primary = strictVariants(raw, sample -> unsupported.stream()
                    .noneMatch(option -> option.value().getInput().ingredient().test(sample)));
            var items = new ArrayList<UniversalProcessRecipe.Need>();
            items.add(new UniversalProcessRecipe.Need(primary, recipe.getInput().count()));
            recipe.getOtherInputs().forEach(part -> items.add(new UniversalProcessRecipe.Need(part.ingredient(), part.count())));
            add(out, holder.id(), recipe.getOtherInputs().isEmpty() ? CONVERSION : ASSEMBLY, items, List.of(),
                    List.of(liquid(starlight(AstralImmersionRecipeBridge.SOURCE_EQUIVALENT_MB), recipe.consumesLiquid() ? 10_000 : 0)),
                    output.getResult(), Math.max(1, recipe.getDuration() + recipe.getRandomAdditionalDuration()), 1);
        }
    }

    private static UniversalProcessRecipe.Liquid liquid(FluidStack stack, int chance) {
        return new UniversalProcessRecipe.Liquid(stack.copy(), chance);
    }

    private static FluidStack starlight(int amount) { return FluidsAS.LIQUID_STARLIGHT.stack(amount); }
}
