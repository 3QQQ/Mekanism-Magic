package com.example.mekanismmagic.integration.ae2.storage;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.common.resource.EssenceResources;
import com.example.mekanismmagic.integration.common.resource.LumenResources;
import io.netty.buffer.Unpooled;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** No Astral native class references: the same decoder/storage tests run with that provider absent. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LumenStorageCellGameTests {
    private static final List<String> STABLE_NAMES = List.of("aevitas", "armara", "discidia", "evorsio", "vicio",
            "virel", "solyn", "nullae", "caldor", "hyle", "dynamis", "aion", "akasha", "prismatic");
    private static final ResourceLocation SOURCE = ResourceLocation.parse("ars_nouveau:source");
    private static final ResourceLocation AURA = ResourceLocation.parse("naturesaura:overworld");
    private LumenStorageCellGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void fourteenStableLumenKeysHaveIndependentIntegerBalancesAndRejectItemsAndFluids(GameTestHelper helper) {
        helper.assertTrue(LumenResources.CHANNELS == 14 && LumenResources.NAMES.equals(STABLE_NAMES)
                && LumenResources.IDS.size() == 14 && LumenResources.FLASK_POINTS == 500, "Stable Lumen resource identities or native point unit changed");
        var disk = disk(helper); var cell = inventory(disk); var before = MagicStorageCellItem.contents(disk);
        for (int channel = 0; channel < 14; channel++) {
            var id = ResourceLocation.fromNamespaceAndPath("astralsorcery", STABLE_NAMES.get(channel)); var key = required(helper, id);
            helper.assertTrue(id.equals(LumenResources.IDS.get(channel)) && LumenResources.channel(id) == channel
                    && key instanceof MagicResourceKey && !(key instanceof AEItemKey) && !(key instanceof AEFluidKey)
                    && key.getType() == MagicResourceKeys.TYPE, "Lumen channel aliased to a different identity, item or fluid");
            long amount = 123L + 17L * channel;
            helper.assertTrue(cell.insert(key, amount, Actionable.SIMULATE, IActionSource.empty()) == amount
                    && cell.storedAmount(id) == 0, "Lumen insert simulation wrote a balance");
            helper.assertTrue(cell.insert(key, amount, Actionable.MODULATE, IActionSource.empty()) == amount, "Disk rejected Lumen channel " + id);
            helper.assertTrue(cell.extract(key, 7, Actionable.SIMULATE, IActionSource.empty()) == 7 && cell.storedAmount(id) == amount, "Lumen extraction simulation charged points");
            for (int previous = 0; previous <= channel; previous++) helper.assertTrue(cell.storedAmount(LumenResources.IDS.get(previous)) == 123L + 17L * previous, "Inserting one Lumen type changed another balance");
        }
        helper.assertTrue(before.amounts().isEmpty() && cell.storedTypes() == 14 && cell.getAvailableStacks().size() == 14,
                "Lumen insertion mutated an immutable old component or collapsed types");
        helper.assertTrue(cell.insert(AEItemKey.of(Items.STONE), 1, Actionable.MODULATE, IActionSource.empty()) == 0
                && cell.insert(AEFluidKey.of(Fluids.WATER), 500, Actionable.MODULATE, IActionSource.empty()) == 0,
                "Magic disk accepted an item/fluid in place of actual Lumen keys");
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void allLumenKeysKeepPrimaryIdentityAcrossRegisteredNbtPacketAndCounters(GameTestHelper helper) {
        var counter = new KeyCounter();
        for (int channel = 0; channel < 14; channel++) {
            AEKey key = required(helper, LumenResources.IDS.get(channel));
            AEKey nbt = AEKey.fromTagGeneric(helper.getLevel().registryAccess(), key.toTagGeneric(helper.getLevel().registryAccess()));
            AEKey separate = new MagicResourceKey(ResourceLocation.parse(key.getId().toString()));
            helper.assertTrue(key.equals(nbt) && key.equals(separate) && key.getPrimaryKey() == nbt.getPrimaryKey()
                    && key.getPrimaryKey() == separate.getPrimaryKey(), "NBT/newly decoded Lumen resource lost canonical primary reference");
            var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
            try {
                AEKey.writeKey(buffer, key); AEKey packet = AEKey.readKey(buffer);
                helper.assertTrue(key.equals(packet) && key.getPrimaryKey() == packet.getPrimaryKey()
                        && LumenResources.IDS.get(channel).equals(MagicResourceKeys.resourceId(packet)), "Registered packet codec changed Lumen identity");
                counter.add(key, 17 + channel); counter.add(nbt, 23 + channel); counter.add(packet, 5 + channel);
                helper.assertTrue(counter.get(separate) == 45 + 3L * channel && counter.size() == channel + 1,
                        "Independent Lumen decodes made duplicate/missing KeyCounter balances");
            } finally { buffer.release(); }
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void lumenPartitionMarkersAlwaysRepresentZeroOwnedPoints(GameTestHelper helper) {
        var disk = disk(helper); var cell = inventory(disk);
        for (var id : LumenResources.IDS) {
            var marker = new ItemStack(MagicStorageCells.MARKER.get()); MagicResourceMarkerItem.select(marker, id);
            marker = ItemStack.parse(helper.getLevel().registryAccess(), marker.save(helper.getLevel().registryAccess())).orElseThrow();
            var ghost = GenericStack.unwrapItemStack(marker); var key = required(helper, id);
            helper.assertTrue(ghost != null && key.equals(ghost.what()) && ghost.amount() == 0
                    && MagicResourceMarkerItem.selectedResource(marker).equals(id), "Lumen marker gained stored points or lost selected type");
            helper.assertTrue(cell.insert(ghost.what(), ghost.amount(), Actionable.MODULATE, IActionSource.empty()) == 0
                    && cell.insert(AEItemKey.of(marker), 1, Actionable.MODULATE, IActionSource.empty()) == 0
                    && cell.storedAmount(id) == 0, "A reusable partition selector minted actual Lumen");
            ((MagicStorageCellItem)disk.getItem()).getConfigInventory(disk).setStack(0, ghost);
            helper.assertTrue(MagicStorageCellItem.contents(disk).amounts().isEmpty(), "Configuring a Lumen partition deposited its displayed amount");
        }
        helper.assertTrue(cell.getAvailableStacks().isEmpty(), "Zero-amount markers created enumerable disk balances"); helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void mixedOldResourcesAndAllLumenPersistExactlyThroughItemNbtAndPacket(GameTestHelper helper) {
        var amounts = new LinkedHashMap<ResourceLocation, Long>(); amounts.put(SOURCE, 17L); amounts.put(AURA, 23L);
        for (int channel = 0; channel < EssenceResources.CHANNELS; channel++) amounts.put(EssenceResources.IDS.get(channel), 101L + channel);
        for (int channel = 0; channel < 14; channel++) amounts.put(LumenResources.IDS.get(channel), 500L + channel);
        var filter = List.copyOf(amounts.keySet()); var original = new MagicCellContents(amounts, filter); var disk = disk(helper);
        disk.set(MagicStorageCells.CONTENTS, original);
        var nbt = ItemStack.parse(helper.getLevel().registryAccess(), disk.save(helper.getLevel().registryAccess())).orElseThrow();
        helper.assertTrue(MagicStorageCellItem.contents(nbt).equals(original), "Adding Lumen lost historical Source/Aura/essence NBT or filters");
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        try {
            ItemStack.STREAM_CODEC.encode(buffer, nbt); var packet = ItemStack.STREAM_CODEC.decode(buffer);
            helper.assertTrue(MagicStorageCellItem.contents(packet).equals(original), "Cell item packet dropped old balances, Lumen or partition identities");
            var cell = inventory(packet); var expected = new LinkedHashMap<>(amounts);
            for (int channel = 0; channel < 14; channel++) {
                var id = LumenResources.IDS.get(channel); var key = required(helper, id);
                helper.assertTrue(cell.extract(key, 1, Actionable.MODULATE, IActionSource.empty()) == 1 && cell.storedAmount(id) == 499L + channel,
                        "500 points were treated as a flask conversion, rounded amount or shared balance"); expected.put(id, 499L + channel);
            }
            helper.assertTrue(MagicStorageCellItem.contents(packet).amounts().equals(expected)
                    && MagicStorageCellItem.contents(packet).filter().equals(filter)
                    && MagicStorageCellItem.contents(disk).equals(original), "Lumen extraction altered old resources/filter or a separate saved item");
        } finally { buffer.release(); }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void providerPresenceOnlyChangesSelectorNotLumenDecodeAndRecovery(GameTestHelper helper) {
        boolean installed = ModList.get().isLoaded("astralsorcery"); var disk = disk(helper);
        var saved = new LinkedHashMap<ResourceLocation, Long>(); for (var id : LumenResources.IDS) saved.put(id, 500L);
        disk.set(MagicStorageCells.CONTENTS, new MagicCellContents(saved, List.of()));
        disk = ItemStack.parse(helper.getLevel().registryAccess(), disk.save(helper.getLevel().registryAccess())).orElseThrow(); var cell = inventory(disk);
        for (var id : LumenResources.IDS) {
            helper.assertTrue(MagicResourceKeys.resources().contains(id) == installed, "Selector advertises an absent Lumen provider, or hides an installed one");
            var key = required(helper, id); var decoded = AEKey.fromTagGeneric(helper.getLevel().registryAccess(), key.toTagGeneric(helper.getLevel().registryAccess()));
            helper.assertTrue(decoded != null && cell.getAvailableStacks().get(decoded) == 500
                    && cell.extract(decoded, 500, Actionable.SIMULATE, IActionSource.empty()) == 500 && cell.storedAmount(id) == 500
                    && cell.extract(decoded, 500, Actionable.MODULATE, IActionSource.empty()) == 500, "Saved Lumen cannot be decoded, listed or recovered without its provider");
        }
        helper.assertTrue(cell.getAvailableStacks().isEmpty() && MagicStorageCellItem.contents(disk).amounts().isEmpty(), "Recovering absent-provider balances left ghost Lumen"); helper.succeed();
    }

    private static AEKey required(GameTestHelper helper, ResourceLocation id) {
        var key = MagicResourceKeys.key(id); helper.assertTrue(key != null && id.equals(MagicResourceKeys.resourceId(key)), "Registered stable Lumen key unavailable: " + id); return key;
    }
    private static ItemStack disk(GameTestHelper helper) {
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse("mekanism_magic:magic_storage_cell_1k"));
        helper.assertTrue(item instanceof MagicStorageCellItem, "Registered magic storage cell unavailable"); return new ItemStack(item);
    }
    private static MagicStorageCellInventory inventory(ItemStack disk) { return new MagicStorageCellInventory((MagicStorageCellItem)disk.getItem(), disk, null); }
}
