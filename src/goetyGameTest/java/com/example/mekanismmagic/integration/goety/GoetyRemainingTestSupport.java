package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.api.items.magic.ITotem;
import com.Polarice3.Goety.common.crafting.BrazierRecipe;
import com.Polarice3.Goety.common.crafting.RitualRecipe;
import com.Polarice3.Goety.common.items.ModItems;
import com.Polarice3.Goety.utils.SEHelper;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import mekanism.api.IContentsListener;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.NonNullList;
import net.minecraft.core.QuartPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

final class GoetyRemainingTestSupport {
    static final BlockPos MACHINE=new BlockPos(4,2,4), OTHER=new BlockPos(6,2,4), NATIVE=new BlockPos(1,2,4);
    private static final Map<GameTestInfo, DeepDarkFixture> DEEP_DARK_FIXTURES = new IdentityHashMap<>();
    private static final Map<BiomeCell, BiomeLease> DEEP_DARK_CELLS = new HashMap<>();
    private GoetyRemainingTestSupport(){ }
    static <T extends NativeMagicMachineBlockEntity>T place(GameTestHelper helper,BlockPos pos,Block block,Class<T> type){
        helper.setBlock(pos,Blocks.AIR);helper.setBlock(pos,block);T machine=type.cast(helper.getBlockEntity(pos));machine.getNativeEnergyContainer().setEnergy(3_000_000);machine.setControlType(RedstoneControl.HIGH);return machine;
    }
    static void tick(NativeMagicMachineBlockEntity machine){whileRunning(machine,()->{if(machine instanceof NecroticFabricatorBlockEntity value)value.onUpdateServer();else if(machine instanceof PulverizationActuatorBlockEntity value)value.onUpdateServer();else if(machine instanceof DarkRitualMatrixBlockEntity value)value.onUpdateServer();else throw new AssertionError("Unknown fixture machine");return true;});}
    static boolean whileRunning(NativeMagicMachineBlockEntity machine,BooleanSupplier action){machine.setControlType(RedstoneControl.DISABLED);try{return action.getAsBoolean();}finally{machine.setControlType(RedstoneControl.HIGH);}}
    static ItemStack totem(int souls){ItemStack item=new ItemStack(ModItems.TOTEM_OF_SOULS.get());ITotem.setMaxSoulAmount(item,Math.max(10000,souls));ITotem.setSoulsamount(item,souls);return item;}
    static ItemStack gem(UUID owner){ItemStack item=new ItemStack(ModItems.SOUL_TRANSFER.get());CustomData.update(DataComponents.CUSTOM_DATA,item,tag->tag.putUUID("owner",owner));return item;}
    static ResourceLocation id(String path){return ResourceLocation.fromNamespaceAndPath(MekanismMagic.MOD_ID,"remaining_test/"+path);}
    /** Actual command-owned biome data, including every quart the native eight-corner fuzzy lookup may select. */
    static void deepDark(GameTestHelper helper, BlockPos relative) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(relative);
        var minimum = new BlockPos(pos.getX() - 8, Math.max(level.getMinBuildHeight(), pos.getY() - 8), pos.getZ() - 8);
        var maximum = new BlockPos(pos.getX() + 8, Math.min(level.getMaxBuildHeight() - 1, pos.getY() + 8), pos.getZ() + 8);
        helper.assertTrue(minimum.getY() <= maximum.getY(), "Deep Dark fixture target is outside the real build height");
        var fixture = DEEP_DARK_FIXTURES.computeIfAbsent(helper.testInfo, info -> {
            var scope = new DeepDarkFixture(info);
            info.addListener(scope);
            return scope;
        });
        int expected = 0;
        for (int x = QuartPos.fromBlock(minimum.getX()); x <= QuartPos.fromBlock(maximum.getX()); x++)
            for (int y = QuartPos.fromBlock(minimum.getY()); y <= QuartPos.fromBlock(maximum.getY()); y++)
                for (int z = QuartPos.fromBlock(minimum.getZ()); z <= QuartPos.fromBlock(maximum.getZ()); z++) {
                    var cell = new BiomeCell(level, new BlockPos(x, y, z));
                    helper.assertTrue(level.hasChunkAt(cell.blockPos()), "Deep Dark fixture requires an already-loaded bounded neighbor chunk: " + cell.blockPos());
                    fixture.acquire(cell);
                    expected++;
                }
        String command = "fillbiome " + minimum.getX() + " " + minimum.getY() + " " + minimum.getZ() + " "
                + maximum.getX() + " " + maximum.getY() + " " + maximum.getZ() + " minecraft:deep_dark";
        var calls = new AtomicInteger();
        var succeeded = new AtomicBoolean();
        var affected = new AtomicInteger(-1);
        var source = level.getServer().createCommandSourceStack().withLevel(level).withSuppressedOutput()
                .withCallback((success, count) -> { calls.incrementAndGet(); succeeded.set(success); affected.set(count); });
        level.getServer().getCommands().performPrefixedCommand(source, command);
        helper.assertTrue(calls.get() == 1 && succeeded.get() && affected.get() == expected,
                "Real fillbiome command failed/incompletely filled the bounded Deep Dark fixture: callbacks=" + calls.get()
                        + ", success=" + succeeded.get() + ", affected=" + affected.get() + "/" + expected + ", command=" + command);
        for (var cell : fixture.cells) helper.assertTrue(cell.level().getNoiseBiome(cell.quart().getX(), cell.quart().getY(), cell.quart().getZ()).is(Biomes.DEEP_DARK),
                "Real fillbiome fixture omitted an owned native quart: " + cell.blockPos());
        helper.assertTrue(level.getBiome(pos).is(Biomes.DEEP_DARK), "Real fillbiome fixture failed to establish Deep Dark at the actual fuzzy world lookup: " + pos);
    }

    private record BiomeCell(ServerLevel level, BlockPos quart) {
        BlockPos blockPos() { return new BlockPos(QuartPos.toBlock(quart.getX()), QuartPos.toBlock(quart.getY()), QuartPos.toBlock(quart.getZ())); }
    }
    private static final class BiomeLease {
        final Holder<Biome> original;
        int users;
        BiomeLease(BiomeCell cell) { original = cell.level().getNoiseBiome(cell.quart().getX(), cell.quart().getY(), cell.quart().getZ()); }
    }
    /** Concurrent neighboring Deep Dark fixtures share cells; only the last holder restores the exact original biome. */
    private static final class DeepDarkFixture implements GameTestListener {
        private final GameTestInfo info;
        private final Set<BiomeCell> cells = new HashSet<>();
        private boolean closed;
        private DeepDarkFixture(GameTestInfo info) { this.info = info; }
        private void acquire(BiomeCell cell) {
            if (closed) throw new AssertionError("Cannot reuse a completed Deep Dark fixture");
            if (cells.add(cell)) DEEP_DARK_CELLS.computeIfAbsent(cell, BiomeLease::new).users++;
        }
        private void restore() {
            if (closed) return;
            closed = true;
            DEEP_DARK_FIXTURES.remove(info, this);
            AssertionError failure = null;
            for (var cell : cells) {
                var lease = DEEP_DARK_CELLS.get(cell);
                if (lease == null || lease.users <= 0) throw new AssertionError("Deep Dark fixture lost native quart ownership: " + cell.blockPos());
                if (--lease.users != 0) continue;
                DEEP_DARK_CELLS.remove(cell);
                var result = FillBiomeCommand.fill(cell.level(), cell.blockPos(), cell.blockPos(), lease.original);
                var actual = cell.level().getNoiseBiome(cell.quart().getX(), cell.quart().getY(), cell.quart().getZ());
                if (result.left().orElse(-1) != 1 || !actual.equals(lease.original)) {
                    var error = new AssertionError("Real fillbiome failed to restore original biome at " + cell.blockPos() + ": " + result);
                    if (failure == null) failure = error; else failure.addSuppressed(error);
                }
            }
            cells.clear();
            if (failure != null) throw failure;
        }
        @Override public void testStructureLoaded(GameTestInfo test) { }
        @Override public void testPassed(GameTestInfo test, GameTestRunner runner) { restore(); }
        @Override public void testFailed(GameTestInfo test, GameTestRunner runner) { restore(); }
        @Override public void testAddedForRerun(GameTestInfo previous, GameTestInfo retry, GameTestRunner runner) { restore(); }
    }
    static void withRecipes(GameTestHelper helper,List<? extends RecipeHolder<?>> fixtures,Runnable action){var manager=helper.getLevel().getRecipeManager();var original=List.copyOf(manager.getRecipes());try{manager.replaceRecipes(List.copyOf(fixtures));refresh(helper);action.run();}finally{manager.replaceRecipes(original);refresh(helper);}}
    static void refresh(GameTestHelper helper){var manager=helper.getLevel().getRecipeManager();NecroticFabricationRecipeBridge.refresh(manager);PulverizationRecipeBridge.refresh(manager);DarkRitualRecipeBridge.refresh(manager);}
    static RecipeHolder<BrazierRecipe>brazier(int cost){var ingredients=NonNullList.<Ingredient>create();ingredients.add(Ingredient.of(Items.EMERALD));var id=id("brazier");return new RecipeHolder<>(id,new BrazierRecipe(id,new ItemStack(Items.DIAMOND),ingredients,cost));}
    static RecipeHolder<RitualRecipe>ritual(GameTestHelper helper,String name,String factory,String profile,String extra){
        String json="{\"ritual_type\":\"goety:"+factory+"\",\"craftType\":\""+profile+"\",\"activation_item\":{\"item\":\"minecraft:emerald\"},\"ingredients\":[{\"item\":\"minecraft:string\"}],\"result\":{\"id\":\"minecraft:diamond\"},\"duration\":1,\"soulCost\":3"+extra+"}";
        var recipe=(RitualRecipe)RitualRecipe.SERIALIZER.codec().codec().parse(RegistryOps.create(JsonOps.INSTANCE,helper.getLevel().registryAccess()),JsonParser.parseString(json)).getOrThrow();return new RecipeHolder<>(id(name),recipe);
    }
    static List<ItemStack>prototypes(List<?> ingredients){List<ItemStack> result=new ArrayList<>();for(var raw:ingredients){var variants=((Ingredient)raw).getItems();if(variants.length==0)throw new AssertionError("Live fixture ingredient has no actual variants");result.add(variants[0].copyWithCount(1));}return result;}
    static int owned(NativeMagicMachineBlockEntity machine,net.minecraft.world.item.Item item){int count=machine.mekanismMagicPatternOutputs().stream().filter(slot->slot.getStack().is(item)).mapToInt(slot->slot.getCount()).sum();
        if(machine instanceof NecroticFabricatorBlockEntity value)count+=value.getPendingOutputs().stream().filter(s->s.is(item)).mapToInt(ItemStack::getCount).sum();
        if(machine instanceof PulverizationActuatorBlockEntity value&&value.getPendingOutput().is(item))count+=value.getPendingOutput().getCount();
        if(machine instanceof DarkRitualMatrixBlockEntity value)count+=value.getPendingOutputs().stream().filter(s->s.is(item)).mapToInt(ItemStack::getCount).sum();return count;}
    static void withListener(mekanism.api.inventory.IInventorySlot slot,Runnable callback,Runnable action){try{var field=BasicInventorySlot.class.getDeclaredField("listener");field.setAccessible(true);var original=(IContentsListener)field.get(slot);field.set(slot,(IContentsListener)()->{original.onContentsChanged();callback.run();});try{action.run();}finally{field.set(slot,original);}}catch(ReflectiveOperationException failure){throw new AssertionError(failure);}}
    static <T extends NativeMagicMachineBlockEntity> T replaceSnapshot(GameTestHelper helper, T old, Block block, Class<T> type, CompoundTag snapshot) {
        // GameTestHelper.relativePos rotates by an additional 180 degrees in this fixed MC version.
        // Host replacement must preserve absolute position/facing, not silently teleport a paid world ticket.
        var level = helper.getLevel(); var position = old.getBlockPos().immutable(); var state = old.getBlockState();
        helper.assertTrue(state.is(block), "Snapshot fixture attempted to replace a different native machine block");
        old.setRemoved(); level.setBlockAndUpdate(position, Blocks.AIR.defaultBlockState()); level.setBlockAndUpdate(position, state);
        T replacement = type.cast(level.getBlockEntity(position));
        helper.assertTrue(replacement != null && replacement != old && replacement.getBlockPos().equals(position)
                        && replacement.getDirection() == old.getDirection(),
                "Real host replacement changed its absolute position/facing or reused the removed tile");
        replacement.loadWithComponents(snapshot, level.registryAccess()); replacement.setControlType(RedstoneControl.HIGH); return replacement;
    }
    static <T extends NativeMagicMachineBlockEntity>T portable(GameTestHelper helper,T old,Block block,Class<T> type,BlockPos target){
        var level=helper.getLevel();var pos=old.getBlockPos();var state=old.getBlockState();var loot=Block.getDrops(state,level,pos,old);helper.assertTrue(loot.stream().filter(s->s.is(block.asItem())).mapToInt(ItemStack::getCount).sum()==1,"Native conditional loot duplicated/omitted the machine");var drops=new ArrayList<ItemEntity>();for(var stack:loot)drops.add(new ItemEntity(level,pos.getX(),pos.getY(),pos.getZ(),stack));old.setRemoved();NeoForge.EVENT_BUS.post(new BlockDropsEvent(level,pos,state,old,drops,null,ItemStack.EMPTY));var items=drops.stream().map(ItemEntity::getItem).filter(s->s.has(DataComponents.BLOCK_ENTITY_DATA)).toList();helper.assertTrue(items.size()==1&&items.getFirst().getCount()==1,"Portable ownership was copied or omitted");var stack=ItemStack.parse(level.registryAccess(),items.getFirst().save(level.registryAccess())).orElseThrow();level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());T replacement=place(helper,target,block,type);helper.assertTrue(BlockItem.updateCustomBlockEntityTag(level,null,replacement.getBlockPos(),stack),"Real placement rejected machine custom data");replacement.applyComponentsFromItemStack(stack);replacement.setControlType(RedstoneControl.HIGH);return replacement;
    }
    static final class Owner implements AutoCloseable{
        final ServerPlayer player;final Map<UUID,ServerPlayer> online;final ServerLevel level;
        @SuppressWarnings("unchecked")Owner(GameTestHelper helper){level=helper.getLevel();var server=level.getServer();var profile=new GameProfile(UUID.randomUUID(),"RemainingGoetyLab");player=new ServerPlayer(server,level,profile,ClientInformation.createDefault());
            new ServerGamePacketListenerImpl(server,new Connection(PacketFlow.SERVERBOUND),player,CommonListenerCookie.createInitial(profile,false)){
                @Override public void send(Packet<?>packet){ }@Override public void send(Packet<?>packet,PacketSendListener listener){ }
            };
            try{var field=net.minecraft.server.players.PlayerList.class.getDeclaredField("playersByUUID");field.setAccessible(true);online=(Map<UUID,ServerPlayer>)field.get(server.getPlayerList());online.put(player.getUUID(),player);}catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
            var pos=helper.absolutePos(MACHINE);player.setPos(pos.getX()+.5,pos.getY()+1,pos.getZ()+2);level.addNewPlayer(player);SEHelper.getCapability(player).setSEActive(true);SEHelper.getCapability(player).setSoulEnergy(1000);
        }
        @Override public void close(){online.remove(player.getUUID(),player);level.removePlayerImmediately(player,Entity.RemovalReason.DISCARDED);}
    }
}
