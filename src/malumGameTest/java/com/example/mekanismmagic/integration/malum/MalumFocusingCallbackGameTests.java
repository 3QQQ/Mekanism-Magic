package com.example.mekanismmagic.integration.malum;

import com.example.mekanismmagic.MekanismMagic;
import com.sammy.malum.core.systems.artifice.ArtificeAttributeData;
import com.sammy.malum.core.systems.artifice.ArtificeAttributeType;
import com.sammy.malum.core.systems.artifice.ArtificeAttributeValue;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiPredicate;
import java.util.function.Consumer;

/** Instrument actual native callbacks and observe that same real world's post-tick state. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MalumFocusingCallbackGameTests {
    private static final BlockPos MACHINE = new BlockPos(1, 2, 1);
    private MalumFocusingCallbackGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 50)
    public static void actualImpetusSettlementListenerReplacingHostNeverResurrectsOldCrucibleOrWritesLaterSpirits(GameTestHelper helper) {
        Fixture fixture = fixture(helper);
        var machine = fixture.machine();
        AtomicBoolean fired = new AtomicBoolean();
        oneShotListener(machine.getLogicalSlot(0), fired, () -> helper.getLevel().setBlockAndUpdate(machine.getBlockPos(), Blocks.GOLD_BLOCK.defaultBlockState()));
        afterActualWorldTick(helper, fixture, fired, () -> {
            helper.assertTrue(helper.getLevel().getBlockState(machine.getBlockPos()).is(Blocks.GOLD_BLOCK)
                            && helper.getLevel().getBlockEntity(machine.getBlockPos()) == null && machine.isRemoved(),
                    "Old focusing finish resurrected its block after the real impetus listener replaced the host");
            assertSpirits(helper, fixture);
            helper.assertTrue(machine.getPendingOutputs().size() == 1 && visibleOutputs(machine) == 0,
                    "Removed host delivered or rerolled its already owned pending result");
            helper.assertTrue(machine.saveWithoutMetadata(helper.getLevel().registryAccess()).getCompound(SpiritFocusingCrucibleBlockEntity.SAVE_KEY)
                            .getList("settlementInputs", net.minecraft.nbt.Tag.TAG_COMPOUND).size() == 5,
                    "Interrupted physical settlement discarded its replayable paid input state");
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 50)
    public static void actualImpetusListenerClosingRedstoneCommitsPaidInputsButNeverReactivates(GameTestHelper helper) {
        Fixture fixture = fixture(helper);
        var machine = fixture.machine();
        AtomicBoolean fired = new AtomicBoolean();
        oneShotListener(machine.getLogicalSlot(0), fired, () -> machine.setControlType(RedstoneControl.HIGH));
        afterActualWorldTick(helper, fixture, fired, () -> {
            helper.assertTrue(!machine.canFunction() && !machine.getActive(), "Paid input listener disabled work but finish reactivated the machine");
            helper.assertTrue(machine.getPendingOutputs().size() == 1, "Redstone callback lost or duplicated the one completed paid result");
            for (int i = 1; i <= 4; i++) helper.assertTrue(machine.getLogicalSlot(i).isEmpty(), "Redstone pause interrupted an already paid physical settlement");
        });
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 50)
    public static void secondActualOutputAdmissionReplacingImpetusRefundsInsteadOfDonatingPaidWork(GameTestHelper helper) {
        Fixture fixture = fixture(helper);
        var machine = fixture.machine();
        ItemStack replacement = fixture.primary().copy(); replacement.set(DataComponents.CUSTOM_NAME, Component.literal("Different actual impetus"));
        AtomicBoolean fired = new AtomicBoolean();
        secondOutputAdmission(machine, fired, () -> machine.getLogicalSlot(0).setStack(replacement.copy()));
        afterActualWorldTick(helper, fixture, fired, () -> assertRefunded(helper, fixture, replacement));
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 50)
    public static void secondActualOutputAdmissionEditingComponentsInPlaceIsCaughtByDeepInputSnapshot(GameTestHelper helper) {
        Fixture fixture = fixture(helper);
        var machine = fixture.machine();
        ItemStack edited = fixture.primary().copy(); edited.set(DataComponents.CUSTOM_NAME, Component.literal("In-place component replacement"));
        AtomicBoolean fired = new AtomicBoolean();
        secondOutputAdmission(machine, fired, () -> machine.getLogicalSlot(0).getStack().set(DataComponents.CUSTOM_NAME, edited.get(DataComponents.CUSTOM_NAME)));
        afterActualWorldTick(helper, fixture, fired, () -> assertRefunded(helper, fixture, edited));
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 50)
    public static void secondActualOutputAdmissionPullAndIdenticalReturnIsCaughtByPhysicalRevision(GameTestHelper helper) {
        Fixture fixture = fixture(helper);
        var machine = fixture.machine();
        AtomicBoolean fired = new AtomicBoolean();
        secondOutputAdmission(machine, fired, () -> { machine.getLogicalSlot(0).setEmpty(); machine.getLogicalSlot(0).setStack(fixture.primary().copy()); });
        afterActualWorldTick(helper, fixture, fired, () -> assertRefunded(helper, fixture, fixture.primary()));
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 50)
    public static void secondActualOutputAdmissionReplacingHostRefundsAndNeverFinishesOnOldInventory(GameTestHelper helper) {
        Fixture fixture = fixture(helper);
        var machine = fixture.machine();
        AtomicBoolean fired = new AtomicBoolean();
        secondOutputAdmission(machine, fired, () -> helper.getLevel().setBlockAndUpdate(machine.getBlockPos(), Blocks.GOLD_BLOCK.defaultBlockState()));
        afterActualWorldTick(helper, fixture, fired, () -> {
            helper.assertTrue(helper.getLevel().getBlockState(machine.getBlockPos()).is(Blocks.GOLD_BLOCK)
                            && helper.getLevel().getBlockEntity(machine.getBlockPos()) == null && machine.isRemoved(),
                    "Output admission replacement was overwritten by the old focusing host");
            assertRefunded(helper, fixture, fixture.primary());
        });
    }

    private static void assertRefunded(GameTestHelper helper, Fixture fixture, ItemStack expectedPrimary) {
        var machine = fixture.machine();
        helper.assertTrue(machine.getNativeEnergyContainer().getEnergy() == fixture.energy()
                        && machine.getFocusingProgress() == fixture.progress()
                        && ItemStack.matches(expectedPrimary, machine.getLogicalSlot(0).getStack())
                        && machine.getPendingOutputs().isEmpty() && visibleOutputs(machine) == 0,
                "Paid admission callback donated progress/damage/output to a replacement input or failed exact FE refund");
        assertSpirits(helper, fixture);
    }
    private static void assertSpirits(GameTestHelper helper, Fixture fixture) {
        for (int i = 0; i < 4; i++) helper.assertTrue(ItemStack.matches(fixture.spirits().get(i), fixture.machine().getLogicalSlot(i + 1).getStack()),
                "Removed/replaced native context still wrote a later physical spirit slot: " + i);
    }
    private static int visibleOutputs(SpiritFocusingCrucibleBlockEntity machine) {
        int count = 0; for (int i = 16; i < 20; i++) count += machine.getLogicalSlot(i).getCount(); return count;
    }

    /** Pause and assert at the first LevelTick.Post after the callback, before any later legitimate job can begin. */
    private static void afterActualWorldTick(GameTestHelper helper, Fixture fixture, AtomicBoolean fired, Runnable assertions) {
        AtomicBoolean checked = new AtomicBoolean(); AtomicReference<Throwable> failure = new AtomicReference<>();
        AtomicReference<Consumer<LevelTickEvent.Post>> reference = new AtomicReference<>();
        Consumer<LevelTickEvent.Post> observer = event -> {
            if (event.getLevel() != helper.getLevel() || !fired.get() || !checked.compareAndSet(false, true)) return;
            NeoForge.EVENT_BUS.unregister(reference.get());
            try { assertions.run(); } catch (Throwable problem) { failure.set(problem); }
            // This is test cleanup after observation, not part of the adversarial callback.
            if (!fixture.machine().isRemoved()) fixture.machine().setControlType(RedstoneControl.HIGH);
        };
        reference.set(observer); NeoForge.EVENT_BUS.addListener(observer);
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(checked.get(), "Waiting for the real native callback and world Post tick"))
                .thenExecute(() -> { if (failure.get() != null) throw new AssertionError("Real focusing callback regression", failure.get()); }).thenSucceed();
        helper.runAtTickTime(45, () -> NeoForge.EVENT_BUS.unregister(observer));
    }

    private static void oneShotListener(mekanism.api.inventory.IInventorySlot slot, AtomicBoolean fired, Runnable callback) {
        try {
            Field field = BasicInventorySlot.class.getDeclaredField("listener"); field.setAccessible(true);
            IContentsListener original = (IContentsListener) field.get(slot);
            field.set(slot, (IContentsListener) () -> {
                if (original != null) original.onContentsChanged();
                if (!fired.compareAndSet(false, true)) return;
                restore(field, slot, original); callback.run();
            });
        } catch (ReflectiveOperationException failure) { throw new AssertionError("Cannot instrument actual native impetus contents listener", failure); }
    }
    @SuppressWarnings("unchecked")
    private static void secondOutputAdmission(SpiritFocusingCrucibleBlockEntity machine, AtomicBoolean fired, Runnable callback) {
        try {
            var slot = machine.getLogicalSlot(16);
            Field field = BasicInventorySlot.class.getDeclaredField("canInsert"); field.setAccessible(true);
            var original = (BiPredicate<ItemStack, AutomationType>) field.get(slot);
            int[] calls = {0};
            field.set(slot, (BiPredicate<ItemStack, AutomationType>) (stack, automation) -> {
                boolean accepted = original.test(stack, automation);
                if (automation == AutomationType.INTERNAL && ++calls[0] == 2 && fired.compareAndSet(false, true)) {
                    restore(field, slot, original); callback.run();
                }
                return accepted;
            });
        } catch (ReflectiveOperationException failure) { throw new AssertionError("Cannot instrument actual second native output admission", failure); }
    }
    private static void restore(Field field, Object owner, Object original) {
        try { field.set(owner, original); } catch (IllegalAccessException failure) { throw new AssertionError(failure); }
    }
    private static Fixture fixture(GameTestHelper helper) {
        var level = helper.getLevel();
        var recipe = SpiritFocusingRecipeBridge.scan(level.getRecipeManager(), level.registryAccess()).stream()
                .filter(view -> view.source().durabilityCost > 0 && view.source().input.getItems().length > 0
                        && view.source().input.getItems()[0].isDamageableItem())
                .min(Comparator.comparingInt(view -> view.source().time)).orElseThrow();
        helper.setBlock(MACHINE, Blocks.AIR); helper.setBlock(MACHINE, MalumRegistries.SPIRIT_FOCUSING_CRUCIBLE_BLOCK.get());
        SpiritFocusingCrucibleBlockEntity machine = helper.getBlockEntity(MACHINE);
        machine.getNativeEnergyContainer().setEnergy(SpiritFocusingCrucibleBlockEntity.ENERGY_CAPACITY);
        machine.setControlType(RedstoneControl.DISABLED);
        ItemStack primary = recipe.source().input.getItems()[0].copyWithCount(1); machine.getLogicalSlot(0).setStack(primary.copy());
        List<ItemStack> spirits = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            var stack = i < recipe.source().spirits.size() ? recipe.source().spirits.get(i).asItemStack() : ItemStack.EMPTY;
            machine.getLogicalSlot(i + 1).setStack(stack.copy()); spirits.add(stack.copy());
        }
        var actual = SpiritFocusingRecipeBridge.find(level, primary, spirits.stream().filter(stack -> !stack.isEmpty()).toList()).orElseThrow();
        CompoundTag saved = machine.saveWithoutMetadata(level.registryAccess()); CompoundTag state = saved.getCompound(SpiritFocusingCrucibleBlockEntity.SAVE_KEY);
        var attributes = new ArtificeAttributeData(); attributes.instability.copyFrom(new ArtificeAttributeValue(ArtificeAttributeType.INSTABILITY, 0));
        state.put("attributes", FocusingAttributeState.save(attributes)); state.putString("recipe", actual.id() + ":" + actual.signature());
        state.put("impetus", primary.save(level.registryAccess())); state.putFloat("progress", recipe.source().time - .5F);
        ListTag modules = new ListTag(); for (int i = 0; i < 14; i++) modules.add(new CompoundTag()); state.put("modules", modules);
        saved.put(SpiritFocusingCrucibleBlockEntity.SAVE_KEY, state); machine.loadWithComponents(saved, level.registryAccess());
        return new Fixture(machine, primary, List.copyOf(spirits), machine.getNativeEnergyContainer().getEnergy(), machine.getFocusingProgress());
    }
    private record Fixture(SpiritFocusingCrucibleBlockEntity machine, ItemStack primary, List<ItemStack> spirits, long energy, float progress) { }
}
