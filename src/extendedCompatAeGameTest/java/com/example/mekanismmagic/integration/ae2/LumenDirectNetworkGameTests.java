package com.example.mekanismmagic.integration.ae2;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.ae2.storage.MagicResourceKeys;
import com.example.mekanismmagic.integration.ae2.storage.MagicStorageCells;
import com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedMachineBlockEntity;
import com.example.mekanismmagic.integration.astralsorcery.AstralLumenBuffer;
import com.example.mekanismmagic.integration.common.network.MachineAeResourceHooks;
import com.example.mekanismmagic.integration.common.resource.LumenResources;
import hellfirepvp.astralsorcery.common.lumen.ILumenHandler;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Real ME drive/cell/node acceptance; seeding a paid local bank is not a production oracle. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LumenDirectNetworkGameTests {
    private static final IActionSource ACTOR = IActionSource.empty();
    private LumenDirectNetworkGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 340)
    public static void directInputUsesOnlyActualAcceptedTypeAndBothSavedSwitches(GameTestHelper helper) {
        var network = network(helper, "tree_beacon_harvester");
        var tile = tile(network);
        AEKey[] keys = LumenResources.IDS.stream().map(MagicResourceKeys::key).toArray(AEKey[]::new);
        helper.startSequence().thenWaitUntil(() -> network.ready(keys)).thenExecute(() -> {
            helper.assertTrue(MachineAeResourceHooks.inputSupportMask(tile) == (MachineAeResourceHooks.ENERGY | MachineAeResourceHooks.LUMEN)
                            && Ae2MachineResourceAccess.resourceMask(tile) == MachineAeResourceHooks.ENERGY,
                    "Tree machine did not expose its actual typed input feature independently of legacy snapshot bits");
            for (AEKey key : keys) helper.assertTrue(network.storage().insert(key, 2101, Actionable.MODULATE, ACTOR) == 2101,
                    "Physical magic disk rejected a canonical typed lumen key");
            flip(helper, tile, true);
        }).thenIdle(25).thenExecute(() -> {
            assertUntouched(helper, network, keys, 2101);
            helper.assertTrue(MachineAeResourceHooks.toggleSupply(tile), "Could not enable supply master");
        }).thenIdle(25).thenExecute(() -> {
            assertUntouched(helper, network, keys, 2101);
            var saved = tile.saveWithoutMetadata(helper.getLevel().registryAccess());
            tile.loadWithComponents(saved, helper.getLevel().registryAccess());
            helper.assertTrue(!MachineAeResourceHooks.isInputEnabled(tile, MachineAeResourceHooks.LUMEN),
                    "Reload reset the separate high-bit lumen preference");
            flip(helper, tile, true);
        }).thenWaitUntil(() -> helper.assertTrue(tile.getStoredLumen(LumenResources.IDS.getFirst()) == 2101
                        && network.stored(keys[0]) == 0,
                "Direct native Aevitas input did not withdraw exactly its integer points"))
                .thenIdle(20).thenExecute(() -> {
                    for (int i = 1; i < keys.length; i++) helper.assertTrue(network.stored(keys[i]) == 2101
                                    && tile.getStoredLumen(LumenResources.IDS.get(i)) == 0,
                            "AE supply filled a type the native consumer does not accept: " + i);
                    helper.assertTrue(tile.getNativeEnergyContainer().getEnergy() == 0,
                            "Resource supply unexpectedly generated work FE");
                    network.assertSingleNode();
                }).thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 340)
    public static void directOutputReturnsSelectedPaidBankOnceAndPreservesOtherTypes(GameTestHelper helper) {
        var network = network(helper, "lumen_generator");
        var tile = tile(network);
        var first = LumenResources.IDS.getFirst();
        var other = LumenResources.IDS.getLast();
        AEKey key = MagicResourceKeys.key(first);
        helper.startSequence().thenWaitUntil(() -> network.ready(key)).thenExecute(() -> {
            network.setOutputEnabled(false);
            seed(helper, tile, first, 777);
            seed(helper, tile, other, 5);
            flip(helper, tile, false);
        }).thenIdle(25).thenExecute(() -> {
            assertBanks(helper, network, 777, 5, 0);
            network.setOutputEnabled(true);
        }).thenIdle(25).thenExecute(() -> {
            assertBanks(helper, network, 777, 5, 0);
            var saved = tile.saveWithoutMetadata(helper.getLevel().registryAccess());
            tile.loadWithComponents(saved, helper.getLevel().registryAccess());
            helper.assertTrue(!MachineAeResourceHooks.isOutputEnabled(tile, MachineAeResourceHooks.LUMEN),
                    "Reload reset the per-kind lumen output switch");
            flip(helper, tile, false);
        }).thenWaitUntil(() -> helper.assertTrue(tile.getStoredLumen(first) == 0 && network.stored(key) == 777,
                "Direct ME cell did not receive the paid selected lumen bank"))
                .thenExecute(() -> {
                    ItemStack disk = network.removeDisk();
                    network.install(ItemStack.parse(helper.getLevel().registryAccess(),
                            disk.save(helper.getLevel().registryAccess())).orElseThrow());
                }).thenWaitUntil(() -> network.ready(key)).thenIdle(25).thenExecute(() -> {
                    assertBanks(helper, network, 0, 5, 777);
                    helper.assertTrue(network.stored(MagicResourceKeys.key(other)) == 0,
                            "An unselected bank was exported or converted to the selected type");
                    helper.assertTrue(!MachineAeResourceHooks.isEnabled(tile), "Output reenabled input supply");
                    network.assertSingleNode();
                }).thenSucceed();
    }

    private static ExtendedAeTestNetwork network(GameTestHelper helper, String id) {
        var block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID, id)).orElseThrow();
        var network = ExtendedAeTestNetwork.place(helper, block, true, new ItemStack(MagicStorageCells.CELLS.get(1).get()));
        network.supplyOff();
        helper.assertTrue(MachineAeResourceHooks.toggleFunction(tile(network),
                        MachineAeResourceHooks.buttonIdForInput(MachineAeResourceHooks.ENERGY)),
                "Could not isolate lumen supply from the machine's independent energy input");
        tile(network).setControlType(RedstoneControl.HIGH);
        tile(network).getNativeEnergyContainer().setEnergy(0);
        return network;
    }
    private static AstralAdvancedMachineBlockEntity tile(ExtendedAeTestNetwork network) {
        return (AstralAdvancedMachineBlockEntity) network.machine();
    }
    private static void flip(GameTestHelper helper, AstralAdvancedMachineBlockEntity tile, boolean input) {
        int button = input ? MachineAeResourceHooks.buttonIdForInput(MachineAeResourceHooks.LUMEN)
                : MachineAeResourceHooks.buttonIdForOutput(MachineAeResourceHooks.LUMEN);
        helper.assertTrue(MachineAeResourceHooks.toggleFunction(tile, button), "Server rejected applicable lumen feature setting");
    }
    private static void seed(GameTestHelper helper, AstralAdvancedMachineBlockEntity tile, ResourceLocation id, int amount) {
        helper.assertTrue(tile.lumen().fill(AstralLumenBuffer.resolve(id).stack(amount), ILumenHandler.Action.EXECUTE) == amount,
                "Could not seed a preexisting real native lumen bank fixture");
    }
    private static void assertUntouched(GameTestHelper helper, ExtendedAeTestNetwork network, AEKey[] keys, int amount) {
        for (int i = 0; i < keys.length; i++) helper.assertTrue(network.stored(keys[i]) == amount
                        && tile(network).getStoredLumen(LumenResources.IDS.get(i)) == 0,
                "Disabled input moved or retyped channel " + i);
    }
    private static void assertBanks(GameTestHelper helper, ExtendedAeTestNetwork network, int first, int other, long stored) {
        helper.assertTrue(tile(network).getStoredLumen(LumenResources.IDS.getFirst()) == first
                        && tile(network).getStoredLumen(LumenResources.IDS.getLast()) == other
                        && network.stored(MagicResourceKeys.key(LumenResources.IDS.getFirst())) == stored,
                "Selected/unselected native bank and physical ME cell were not conserved");
    }
}
