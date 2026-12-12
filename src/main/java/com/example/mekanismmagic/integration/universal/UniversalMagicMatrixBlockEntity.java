package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.occultism.OccultismRecipeBridge;
import com.example.mekanismmagic.integration.common.recipe.InputUse;
import com.example.mekanismmagic.integration.common.recipe.MachineRecipeResult;
import com.example.mekanismmagic.integration.common.recipe.RecipeCompletion;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Four workers reserve real ingredients in the shared input bank and settle to separate output slots.
 */
public final class UniversalMagicMatrixBlockEntity extends UniversalMagicMachineBlockEntity {
    public static final int WORKSTATIONS = 4;
    private static final String JOBS = "universal_matrix_workers";
    private final List<Worker> workers = IntStream.range(0, WORKSTATIONS).mapToObj(i -> new Worker()).toList();
    private List<Group> groups = List.of();
    private long nextScan;

    static int outputIndex(int lane) {
        return lane == 0 ? OUTPUT_SLOT : CHALK_SLOT_START + lane - 1;
    }

    private static final class Worker {
        final UniversalRecipeSelection selection = new UniversalRecipeSelection();
        String key = "";
        int ticks, batch;

        void reset() {
            key = "";
            ticks = batch = 0;
        }
    }

    private record Group(List<Integer> slots, List<MachineRecipeResult> recipes, List<Plan> plans) {
    }

    private record Plan(MachineRecipeResult recipe, int[] costs, String key, boolean bonus) {
    }

    public UniversalMagicMatrixBlockEntity(BlockPos position, BlockState state) {
        super(UniversalMachineRegistries.UNIVERSAL_MAGIC_MATRIX_BLOCK.get()
                .builtInRegistryHolder(), position, state);
    }

    @Override
    public UniversalMachineProfile getProfile() {
        return UniversalMachineProfile.MATRIX;
    }

    public UniversalRecipeSelection selectionForLane(int index) {
        return workers.get(index).selection;
    }

    @Override
    public void addContainerTrackers(MekanismContainer menu) {
        super.addContainerTrackers(menu);
        for (Worker worker : workers) worker.selection.track(menu);
    }

    private void addGroup(List<Group> result, List<Integer> occupied, List<MachineRecipeResult> matches) {
        var plans = new ArrayList<Plan>();
        for (var recipe : UniversalRecipeSelection.distinct(matches)) {
            if (recipe.output().isEmpty() || recipe.specialInputSlot() >= 0 || recipe.completion() != RecipeCompletion.NONE)
                continue;
            int[] costs = ingredientCosts(recipe);
            if (costs != null) plans.add(new Plan(recipe, costs, recipeKey(recipe), hasSafeYieldBonus(recipe)));
        }
        if (!plans.isEmpty()) result.add(new Group(occupied, plans.stream().map(Plan::recipe).toList(), plans));
    }

    private List<Group> scan(ItemStackHandler stock) {
        var occupied = IntStream.range(0, INPUT_SLOTS).filter(i -> !stock.getStackInSlot(i).isEmpty()).boxed().toList();
        List<Group> result = new ArrayList<>();
        boolean receipt = ModCompatibility.arsNouveauMachineContentEnabled() && UniversalArsAdapter.hasPatternRequest(stock, INPUT_SLOTS)
                || ModCompatibility.naturesAuraLoaded() && UniversalNatureAdapter.hasPatternRequest(stock, INPUT_SLOTS);
        if (receipt) {
            addGroup(result, occupied, UniversalRecipeBridge.findRecipe(level, stock, getProfile()).stream().toList());
            return result;
        }
        if (!stock.getStackInSlot(RITUAL_SLOT).isEmpty()) {
            if (ModCompatibility.occultismLoaded()) {
                addGroup(result, occupied, OccultismRecipeBridge.universalRitualChoices(level, stock, true, false, true));
            }
            return result;
        }
        if (occupied.size() >= 2 && occupied.size() <= UniversalMachineProfile.ASSEMBLY.inputCount()) {
            addGroup(result, occupied, mapped(stock, occupied, UniversalMachineProfile.ASSEMBLY));
        }
        List<List<MachineRecipeResult>> singles = new ArrayList<>();
        for (int index : occupied) singles.add(mapped(stock, List.of(index), UniversalMachineProfile.CONVERSION));
        if (ModCompatibility.naturesAuraLoaded()) {
            for (int trigger : occupied) {
                if (!UniversalNatureAdapter.isConversionPartner(level, stock.getStackInSlot(trigger))) continue;
                for (int reagent : occupied) {
                    if (reagent == trigger) continue;
                    var slots = List.of(reagent, trigger);
                    var view = new ItemStackHandler(MACHINE_INVENTORY_SIZE);
                    view.setStackInSlot(0, stock.getStackInSlot(reagent));
                    view.setStackInSlot(1, stock.getStackInSlot(trigger));
                    var pair = new ArrayList<MachineRecipeResult>();
                    pair.addAll(UniversalNatureAdapter.offerings(level, view));
                    UniversalNatureAdapter.conversions(level, view).stream().filter(UniversalNatureAdapter.Conversion::requiresCatalyst)
                            .map(UniversalNatureAdapter.Conversion::recipe).forEach(pair::add);
                    addGroup(result, slots, remap(pair, slots));
                }
            }
        }
        for (int i = 0; i < occupied.size(); i++) addGroup(result, List.of(occupied.get(i)), singles.get(i));
        var byInputs = new LinkedHashMap<List<Integer>, List<MachineRecipeResult>>();
        for (Group group : result) {
            var key = group.slots.stream().sorted().toList();
            byInputs.computeIfAbsent(key, ignored -> new ArrayList<>()).addAll(group.recipes);
        }
        result.clear();
        byInputs.forEach((slots, recipes) -> addGroup(result, slots, recipes));
        return result;
    }

    private List<MachineRecipeResult> mapped(ItemStackHandler stock, List<Integer> slots, UniversalMachineProfile role) {
        var view = new ItemStackHandler(MACHINE_INVENTORY_SIZE);
        for (int i = 0; i < slots.size(); i++) view.setStackInSlot(i, stock.getStackInSlot(slots.get(i)));
        var results = UniversalRecipeBridge.findMachineRecipes(level, view, role, 0L, 1, false);
        return remap(results, slots);
    }

    private static List<MachineRecipeResult> remap(List<MachineRecipeResult> results, List<Integer> slots) {
        return results.stream().filter(r -> r.inputs().stream().allMatch(use -> use.slot() < slots.size()))
                .map(r -> new MachineRecipeResult(r.id(), r.output(), r.duration(), r.inputs().stream()
                        .map(use -> new InputUse(slots.get(use.slot()), use.count())).toList(), r.activationSlot(),
                        r.specialInputSlot(), r.completion(), r.specialInputHandler(), r.resourceCosts())).toList();
    }

    private void refreshGroups() {
        installSetupItems();
        groups = scan(snapshot());
        var options = UniversalRecipeSelection.distinct(groups.stream().flatMap(group -> group.recipes.stream()).toList());
        for (var worker : workers) {
            worker.selection.show(options);
            if (worker.ticks > 0 && groups.stream().noneMatch(group -> {
                var recipe = worker.selection.selected(group.recipes);
                return recipe != null && group.plans.get(group.recipes.indexOf(recipe)).key.equals(worker.key);
            })) {
                worker.reset();
                setChanged();
            }
        }
    }

    @Override
    public boolean handleRecipeButton(int buttonId) {
        if (level == null || level.isClientSide() || buttonId < UniversalRecipeSelection.BUTTON_BASE) return false;
        int code = buttonId - UniversalRecipeSelection.BUTTON_BASE;
        int lane = (code % 64) / 2, token = code / 64;
        if (lane >= WORKSTATIONS) return false;
        refreshGroups();
        Worker worker = workers.get(lane);
        var chosen = worker.selection.options().stream().filter(o -> o.token() == token).findFirst();
        if (!worker.selection.choose(token, (code & 1) != 0)) return false;
        if ((code & 1) == 0) chosen.ifPresent(option -> {
            for (var group : groups) {
                for (var other : workers) other.selection.rememberMatchingGroups(group.recipes, option.recipe());
            }
        });
        worker.reset();
        nextScan = 0;
        setChanged();
        return true;
    }

    @Override
    protected boolean tickProcessing(boolean changed, long now) {
        if (now >= nextScan || recipeInputsChanged()) {
            refreshGroups();
            nextScan = now + 20;
        }
        int[] free = new int[SACRIFICE_SLOT + 1];
        for (int i = 0; i < free.length; i++) if (getLogicalSlot(i) != null) free[i] = getLogicalSlot(i).getCount();
        long magic = getResource(UniversalMagicResources.COMMON);
        WorkStatus state = hasAnyRecipeInput() ? WorkStatus.INVALID_RECIPE : WorkStatus.IDLE;
        MachineRecipeResult preview = null;
        int busy = 0, shownTicks = 0, shownRequired = 1;
        boolean frameChecked = false;
        // Resume in-flight work first, then give locked stations first access to their materials.
        var order = IntStream.range(0, WORKSTATIONS).boxed().sorted(Comparator.comparingInt(i ->
                (workers.get(i).ticks > 0 ? 0 : 2) + (workers.get(i).selection.locked() ? 0 : 1))).toList();
        for (int index : order) {
            Worker worker = workers.get(index);
            boolean advanced = false;
            boolean[] needsChoice = new boolean[INPUT_SLOTS];
            for (Group group : groups) {
                if (group.slots.stream().anyMatch(slot -> free[slot] < 1 || needsChoice[slot])) continue;
                var recipe = worker.selection.selected(group.recipes);
                if (recipe == null) {
                    if (worker.selection.locked()) {
                        if (state == WorkStatus.INVALID_RECIPE) state = WorkStatus.LOCKED_RECIPE;
                    } else {
                        for (int slot : group.slots) needsChoice[slot] = true;
                        if (busy == 0) state = WorkStatus.SELECT_RECIPE;
                    }
                    continue;
                }
                Plan plan = group.plans.get(group.recipes.indexOf(recipe));
                if (worker.ticks > 0 && !worker.key.equals(plan.key)) continue;
                if (preview == null) preview = recipe;
                int batch = worker.key.equals(plan.key) && worker.ticks > 0 ? worker.batch : MATRIX_PARALLEL;
                for (int slot = 0; slot < free.length; slot++)
                    if (plan.costs[slot] > 0) batch = Math.min(batch, free[slot] / plan.costs[slot]);
                if (batch < 1) continue;
                while (batch > 0 && UniversalMagicResources.commonCost(recipe.resourceCosts(), batch) > magic) batch--;
                if (batch < 1) {
                    if (busy == 0) state = WorkStatus.NEEDS_MAGIC;
                    continue;
                }
                var destination = getLogicalSlot(outputIndex(index));
                while (batch > 0 && !hasOutputSpace(destination, recipe.output(), outputCount(recipe, batch, plan.bonus), false))
                    batch--;
                if (batch < 1) {
                    if (busy == 0) state = WorkStatus.OUTPUT_BLOCKED;
                    continue;
                }
                long baseFE = energyUsagePerTick(recipe);
                if (baseFE > Long.MAX_VALUE / getSpeedMultiplier()) {
                    if (busy == 0) state = WorkStatus.NEEDS_POWER;
                    continue;
                }
                long unitFE = baseFE * getSpeedMultiplier();
                if (unitFE > 0) batch = (int) Math.min(batch, energyContainer.getEnergy() / unitFE);
                if (batch < 1) {
                    if (busy == 0) state = WorkStatus.NEEDS_POWER;
                    continue;
                }
                long use = unitFE * batch;
                // A smaller batch has already paid for every elapsed tick. Never add fresh units to it halfway.
                worker.key = plan.key;
                worker.batch = batch;
                int required = Math.max(1, Math.ceilDiv(MekanismUtils.getTicks(this, recipe.duration()), getSpeedMultiplier()));
                boolean complete = worker.ticks + 1 >= required;
                if (complete) {
                    if (!frameChecked) {
                        checkStructure(now);
                        frameChecked = true;
                    }
                    if (!isStructureFormed()) return finishWork(changed, WorkStatus.STRUCTURE_INCOMPLETE);
                    var fresh = scan(snapshot());
                    if (fresh.stream().noneMatch(g -> {
                        var selected = worker.selection.selected(g.recipes);
                        return selected != null && g.plans.get(g.recipes.indexOf(selected)).key.equals(plan.key);
                    })) {
                        worker.reset();
                        nextScan = 0;
                        changed = true;
                        break;
                    }
                }
                long paid = energyContainer.extract(use, Action.EXECUTE, AutomationType.INTERNAL);
                if (paid != use) {
                    refundProcessingEnergy(paid);
                    if (busy == 0) state = WorkStatus.NEEDS_POWER;
                    break;
                }
                // A retained physical item cannot qualify two different stations on the same tick.
                for (int slot : group.slots) if (plan.costs[slot] == 0) free[slot]--;
                for (int slot = 0; slot < free.length; slot++) free[slot] -= batch * plan.costs[slot];
                magic -= UniversalMagicResources.commonCost(recipe.resourceCosts(), batch);
                worker.ticks++;
                if (busy == 0) {
                    preview = recipe;
                    shownTicks = complete ? 0 : worker.ticks;
                    shownRequired = required;
                }
                busy += batch;
                state = WorkStatus.RUNNING;
                changed = advanced = true;
                if (complete) {
                    commit(recipe, plan.bonus, null, ItemStack.EMPTY, batch, plan.costs, destination);
                    worker.reset();
                    nextScan = 0;
                }
                break;
            }
            if (!advanced && groups.isEmpty() && worker.ticks > 0) {
                worker.reset();
                changed = true;
            }
        }
        displayMatrixWork(preview, shownTicks, shownRequired, busy);
        setNotEnoughEnergyWarning(state == WorkStatus.NEEDS_POWER);
        return finishWork(changed, state);
    }

    @Override
    public boolean mekanismMagicIsBusy() {
        return workers != null && workers.stream().anyMatch(worker -> worker.ticks > 0);
    }

    private CompoundTag saveWorkers() {
        var state = new CompoundTag();
        var rows = new ListTag();
        for (var worker : workers) {
            CompoundTag row = worker.selection.save();
            row.putString("key", worker.key);
            row.putInt("ticks", worker.ticks);
            row.putInt("batch", worker.batch);
            rows.add(row);
        }
        state.put("jobs", rows);
        return state;
    }

    private void loadWorkers(CompoundTag state) {
        var rows = state.getList("jobs", Tag.TAG_COMPOUND);
        for (int i = 0; i < workers.size(); i++) {
            var worker = workers.get(i);
            var row = i < rows.size() ? rows.getCompound(i) : new CompoundTag();
            worker.selection.load(row);
            worker.key = row.getString("key");
            worker.batch = Math.clamp(row.getInt("batch"), 0, MATRIX_PARALLEL);
            worker.ticks = Math.max(0, row.getInt("ticks"));
        }
        nextScan = 0;
    }

    @Override
    protected void saveNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveNativeMachineData(tag, registries);
        tag.put(JOBS, saveWorkers());
    }

    @Override
    protected void loadNativeMachineData(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadNativeMachineData(tag, registries);
        loadWorkers(tag.getCompound(JOBS));
        if (!tag.contains(JOBS) && !activeRecipe.isEmpty()) {
            var first = workers.getFirst();
            first.key = activeRecipe;
            first.ticks = progress;
            first.batch = getBatchSize();
        }
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        builder.set(UniversalMachineRegistries.SELECTION_COMPONENT, CustomData.of(saveWorkers()));
    }

    @Override
    protected void applyImplicitComponents(BlockEntity.DataComponentInput input) {
        super.applyImplicitComponents(input);
        var state = input.get(UniversalMachineRegistries.SELECTION_COMPONENT);
        if (state != null) loadWorkers(state.copyTag());
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove(JOBS);
    }
}
