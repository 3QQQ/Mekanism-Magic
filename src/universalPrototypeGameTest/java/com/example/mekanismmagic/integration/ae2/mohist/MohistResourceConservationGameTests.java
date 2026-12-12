package com.example.mekanismmagic.integration.ae2.mohist;

import appeng.api.config.Actionable;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.ae2.storage.MagicResourceKeys;
import com.example.mekanismmagic.integration.universal.UniversalMagicResources;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MohistResourceConservationGameTests {
    private static final IActionSource SOURCE = IActionSource.empty();

    private MohistResourceConservationGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void mohistPaidMagicSurvivesStorageRejectionAndReload(GameTestHelper helper) {
        var generator = enabledGenerator();
        var common = MagicResourceKeys.key(UniversalMagicResources.COMMON);
        var storage = new Storage();
        var battery = new Battery();
        storage.rejectSimulation = true;
        generator.advance(0, storage, battery.service, SOURCE);
        helper.assertTrue(battery.paid == 0 && generator.status == MohistResources.Status.OUTPUT_BLOCKED,
                "The generator paid energy with no writable magic cell");

        storage.rejectSimulation = false;
        storage.rejectInsertion = true;
        generator.advance(1, storage, battery.service, SOURCE);
        double expectedPayment = MohistResources.RATES[0] * MohistResources.aePerPoint();
        helper.assertTrue(battery.paid == expectedPayment && storage.count(common) == 0,
                "The fixture did not leave exactly one batch paid and pending");
        generator.advance(2, storage, battery.service, SOURCE);
        helper.assertTrue(battery.paid == expectedPayment, "A blocked paid batch was charged again");

        var registry = helper.getLevel().registryAccess();
        var reloaded = new MohistResources();
        generator.enabled = false;
        reloaded.load(registry, generator.save(registry));
        storage.rejectInsertion = false;
        reloaded.advance(3, storage, battery.service, SOURCE);
        reloaded.advance(4, storage, battery.service, SOURCE);
        helper.assertTrue(storage.count(common) == MohistResources.RATES[0] && battery.paid == expectedPayment,
                "The paid batch did not settle exactly once after reload");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void mohistFractionalEnergySurvivesReload(GameTestHelper helper) {
        var common = MagicResourceKeys.key(UniversalMagicResources.COMMON);
        var generator = enabledGenerator();
        var storage = new Storage();
        var battery = new Battery();
        double point = MohistResources.aePerPoint();
        battery.debitLimit = point / 2;
        generator.advance(0, storage, battery.service, SOURCE);
        helper.assertTrue(battery.paid == point / 2 && storage.count(common) == 0,
                "The fractional payment produced an unearned point");
        var registry = helper.getLevel().registryAccess();
        var reloaded = new MohistResources();
        reloaded.load(registry, generator.save(registry));
        reloaded.advance(1, storage, battery.service, SOURCE);
        helper.assertTrue(battery.paid == point && storage.count(common) == 1,
                "Fractional electricity was lost across reload");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void mohistMigratesPreviouslyPaidNativeSettlementsOnce(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        var refund = AEItemKey.of(Items.DANDELION);
        var output = AEFluidKey.of(Fluids.WATER);
        var record = new CompoundTag();
        record.putBoolean("enabled", true);
        record.put("refund", MohistCoreBlockEntity.saveKeys(registries, Map.of(refund, 1L)));
        record.put("output", MohistCoreBlockEntity.saveKeys(registries, Map.of(output, 39L)));
        var legacy = new ListTag();
        legacy.add(record);
        var generator = new MohistResources();
        generator.migratePrograms(registries, legacy);
        var battery = new Battery();
        var storage = new Storage();
        storage.rejectInsertion = true;
        generator.advance(0, storage, battery.service, SOURCE);
        var reloaded = new MohistResources();
        reloaded.load(registries, generator.save(registries));
        helper.assertTrue(!reloaded.enabled, "The old producer restart automatically enabled the new one");
        storage.rejectInsertion = false;
        reloaded.advance(1, storage, battery.service, SOURCE);
        reloaded.advance(2, storage, battery.service, SOURCE);
        helper.assertTrue(storage.count(refund) == 1 && storage.count(output) == 39 && battery.paid == 0,
                "An already-paid native output or refund was lost or duplicated during migration");
        helper.succeed();
    }

    private static MohistResources enabledGenerator() {
        var generator = new MohistResources();
        generator.enabled = true;
        generator.interval = 3;
        generator.rate = 0;
        return generator;
    }

    private static final class Battery {
        double paid;
        double debitLimit = Double.POSITIVE_INFINITY;
        final IEnergyService service = (IEnergyService) Proxy.newProxyInstance(
                IEnergyService.class.getClassLoader(), new Class<?>[]{IEnergyService.class}, (instance, method, arguments) -> {
                    return switch (method.getName()) {
                        case "getStoredPower" -> 100_000.0 - paid;
                        case "getMaxStoredPower" -> 100_000.0;
                        case "extractAEPower" -> {
                            double debit = Math.min((Double) arguments[0], debitLimit);
                            if (arguments[1] == Actionable.MODULATE) paid += debit;
                            yield debit;
                        }
                        default -> throw new AssertionError(method.toString());
                    };
                });
    }

    private static final class Storage implements MEStorage {
        private final Map<AEKey, Long> stocks = new HashMap<>();
        boolean rejectSimulation;
        boolean rejectInsertion;

        @Override
        public long insert(AEKey key, long amount, Actionable mode, IActionSource source) {
            if (mode == Actionable.SIMULATE) return rejectSimulation ? 0 : amount;
            if (rejectInsertion) return 0;
            stocks.merge(key, amount, Long::sum);
            return amount;
        }

        @Override
        public void getAvailableStacks(KeyCounter out) { stocks.forEach(out::add); }

        @Override
        public Component getDescription() { return Component.literal("Test ME storage"); }

        long count(AEKey key) { return stocks.getOrDefault(key, 0L); }
    }
}
