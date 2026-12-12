package com.example.mekanismmagic.integration.universal;

import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.common.network.MachineDirectOutputHooks;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Two independent inputs and a persisted delivery buffer behind one output tank. */
public final class UniversalFluidInventory {
    public static final int CAPACITY = 16_000;
    public static final int OUTPUT = 2;
    private final FluidTank[] tanks = { new FluidTank(CAPACITY), new FluidTank(CAPACITY), new FluidTank(CAPACITY) };
    private final List<FluidStack> pending = new ArrayList<>();
    private final Predicate<FluidStack> filter;
    private final Runnable changed;

    public UniversalFluidInventory(Predicate<FluidStack> filter, Runnable changed) {
        this.filter = filter;
        this.changed = changed;
    }

    public FluidStack stack(int index) { return tanks[index].getFluid().copy(); }

    boolean useDropper(int index, mekanism.common.inventory.container.MekanismContainer menu) {
        if (index < 0 || index >= tanks.length || tanks[index].isEmpty()) return false;
        var carried = menu.getCarried();
        if (!(carried.getItem() instanceof mekanism.common.item.ItemGaugeDropper)) return false;
        var handler = carried.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM);
        if (handler == null) return false;
        var stock = tanks[index].getFluid();
        int moved = handler.fill(stock.copy(), IFluidHandler.FluidAction.EXECUTE);
        if (moved <= 0) return false;
        tanks[index].drain(moved, IFluidHandler.FluidAction.EXECUTE);
        menu.setCarried(handler.getContainer());
        changed.run();
        return true;
    }
    public void sync(int index, FluidStack stack) { tanks[index].setFluid(stack.copy()); }
    public boolean blocked() { return !pending.isEmpty(); }
    public boolean hasInput() { return !tanks[0].isEmpty() || !tanks[1].isEmpty(); }

    void track(mekanism.common.inventory.container.MekanismContainer menu) {
        for (int i = 0; i < tanks.length; i++) {
            final int tank = i;
            menu.track(mekanism.common.inventory.container.sync.SyncableFluidStack.create(() -> stack(tank), fluid -> sync(tank, fluid)));
        }
    }

    public IFluidHandler port(boolean input, boolean output) {
        return new IFluidHandler() {
            @Override public int getTanks() { return tanks.length; }
            @Override public FluidStack getFluidInTank(int tank) { return stack(tank); }
            @Override public int getTankCapacity(int tank) { return CAPACITY; }
            @Override public boolean isFluidValid(int tank, FluidStack fluid) { return tank < OUTPUT && input && filter.test(fluid); }
            @Override public int fill(FluidStack stack, FluidAction action) { return input && filter.test(stack) ? receive(stack, action) : 0; }
            @Override public FluidStack drain(FluidStack fluid, FluidAction action) {
                var moved = output ? tanks[OUTPUT].drain(fluid, action) : FluidStack.EMPTY;
                if (action.execute() && !moved.isEmpty()) changed.run();
                return moved;
            }
            @Override public FluidStack drain(int amount, FluidAction action) {
                return output ? drain(tanks[OUTPUT].getFluid().copyWithAmount(amount), action) : FluidStack.EMPTY;
            }
        };
    }

    /** Restores an unaccepted ME reservation to the paid output tank. */
    public int restoreOutputFluid(FluidStack stack) {
        int restored = tanks[OUTPUT].fill(stack, IFluidHandler.FluidAction.EXECUTE);
        if (restored > 0) changed.run();
        return restored;
    }

    private int receive(FluidStack stack, IFluidHandler.FluidAction action) {
        int moved = 0;
        for (int pass = 0; pass < 2; pass++) {
            for (int slot = 0; slot < OUTPUT; slot++) {
                var tank = tanks[slot];
                if (tank.isEmpty() != (pass == 1)) continue;
                moved += tank.fill(stack.copyWithAmount(stack.getAmount() - moved), action);
                if (moved >= stack.getAmount()) break;
            }
            if (moved >= stack.getAmount()) break;
        }
        if (action.execute() && moved > 0) changed.run();
        return moved;
    }

    boolean canPay(List<UniversalProcessRecipe.Liquid> costs) {
        return allocation(costs.stream().map(UniversalProcessRecipe.Liquid::stock).toList()) != null;
    }

    private int[] allocation(List<FluidStack> costs) {
        int[] paid = new int[OUTPUT];
        for (var need : costs) {
            int outstanding = need.getAmount();
            for (int slot = 0; slot < OUTPUT && outstanding > 0; slot++) {
                var tank = tanks[slot];
                if (!FluidStack.isSameFluidSameComponents(tank.getFluid(), need)) continue;
                int amount = Math.min(outstanding, tank.getFluidAmount() - paid[slot]);
                paid[slot] += amount;
                outstanding -= amount;
            }
            if (outstanding > 0) return null;
        }
        return paid;
    }

    record Payment(List<FluidStack> paid, List<FluidStack> refundedOnSuccess, FluidStack output) {
        static final Payment EMPTY = new Payment(List.of(), List.of(), FluidStack.EMPTY);
        CompoundTag save(HolderLookup.Provider registries) {
            var tag = new CompoundTag();
            tag.put("paid", write(paid, registries));
            tag.put("unused", write(refundedOnSuccess, registries));
            if (!output.isEmpty()) tag.put("product", output.save(registries));
            return tag;
        }
        static Payment load(CompoundTag tag, HolderLookup.Provider registries) {
            return new Payment(read(tag, "paid", registries), read(tag, "unused", registries),
                    FluidStack.parseOptional(registries, tag.getCompound("product")));
        }
    }

    /** Exact working stock and the amount spent from it upon success. */
    record Portion(FluidStack stock, int spent) {
        Portion {
            if (stock.isEmpty() || spent < 0 || spent > stock.getAmount()) throw new IllegalArgumentException("Invalid paid fluid portion");
            stock = stock.copy();
        }
    }

    Payment debit(UniversalProcessRecipe recipe, RandomSource random) { return debit(recipe, random, List.of()); }

    Payment debit(UniversalProcessRecipe recipe, RandomSource random, List<Portion> plan) {
        if (recipe == null) return Payment.EMPTY;
        var stock = plan.isEmpty() ? recipe.fluids().stream().map(UniversalProcessRecipe.Liquid::stock).toList()
                : plan.stream().map(Portion::stock).toList();
        int[] counts = allocation(stock);
        if (counts == null) return null;
        var paid = new ArrayList<FluidStack>();
        var retained = new ArrayList<FluidStack>();
        if (plan.isEmpty()) {
            for (var cost : recipe.fluids()) {
                if (cost.consumeChance() < 10_000 && random.nextInt(10_000) >= cost.consumeChance()) retained.add(cost.stock().copy());
            }
        } else {
            for (var portion : plan) if (portion.spent() < portion.stock().getAmount()) {
                retained.add(portion.stock().copyWithAmount(portion.stock().getAmount() - portion.spent()));
            }
        }
        for (int i = 0; i < counts.length; i++) if (counts[i] > 0) paid.add(tanks[i].drain(counts[i], IFluidHandler.FluidAction.EXECUTE));
        if (!paid.isEmpty()) changed.run();
        return new Payment(paid, retained, recipe.fluidResult().copy());
    }

    void settle(Payment payment, boolean cancel) {
        // Refunds prefer input storage. A filled/changed tank leaves an exact output credit.
        for (var fluid : cancel ? payment.paid : payment.refundedOnSuccess) {
            int accepted = receive(fluid, IFluidHandler.FluidAction.EXECUTE);
            enqueue(fluid.copyWithAmount(fluid.getAmount() - accepted));
        }
        if (!cancel) enqueue(payment.output);
    }

    private void enqueue(FluidStack stack) {
        if (stack.isEmpty()) return;
        pending.add(stack.copy());
        changed.run();
    }

    boolean flush(NativeMagicMachineBlockEntity owner) {
        boolean moved = false;
        if (!tanks[OUTPUT].isEmpty()) {
            var fluid = tanks[OUTPUT].getFluid();
            var export = MachineDirectOutputHooks.insertFluidDetailed(owner, fluid, fluid.getAmount());
            int amount = (int) Math.min(fluid.getAmount(), export.accepted());
            if (amount > 0) {
                tanks[OUTPUT].drain(amount, IFluidHandler.FluidAction.EXECUTE);
                moved = true;
            }
        }
        for (var iterator = pending.listIterator(); iterator.hasNext();) {
            var stack = iterator.next();
            int count = tanks[OUTPUT].fill(stack, IFluidHandler.FluidAction.EXECUTE);
            if (count == 0) continue;
            moved = true;
            var rest = stack.copyWithAmount(stack.getAmount() - count);
            if (rest.isEmpty()) iterator.remove();
            else iterator.set(rest);
        }
        if (moved) changed.run();
        return moved;
    }

    CompoundTag save(HolderLookup.Provider registries, List<FluidStack> cancellationCredit) {
        var tag = new CompoundTag();
        for (int i = 0; i < tanks.length; i++) {
            if (!tanks[i].isEmpty()) tag.put("tank_" + i, tanks[i].getFluid().save(registries));
        }
        var queued = new ArrayList<>(pending);
        queued.addAll(cancellationCredit);
        tag.put("pending", write(queued, registries));
        return tag;
    }

    void load(CompoundTag tag, HolderLookup.Provider registries) {
        for (int i = 0; i < tanks.length; i++) tanks[i].setFluid(FluidStack.parseOptional(registries, tag.getCompound("tank_" + i)));
        pending.clear();
        pending.addAll(read(tag, "pending", registries));
    }

    private static ListTag write(List<FluidStack> stacks, HolderLookup.Provider registries) {
        var result = new ListTag();
        for (var stack : stacks) if (!stack.isEmpty()) result.add(stack.save(registries));
        return result;
    }

    private static List<FluidStack> read(CompoundTag parent, String key, HolderLookup.Provider registries) {
        var result = new ArrayList<FluidStack>();
        var raw = parent.getList(key, Tag.TAG_COMPOUND);
        for (int i = 0; i < raw.size(); i++) {
            var stack = FluidStack.parseOptional(registries, raw.getCompound(i));
            if (!stack.isEmpty()) result.add(stack);
        }
        return result;
    }
}
