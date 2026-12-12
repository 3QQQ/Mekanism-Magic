package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.api.items.magic.ITotem;
import com.Polarice3.Goety.common.crafting.ModRecipeSerializer;
import com.Polarice3.Goety.common.items.ModItems;
import com.Polarice3.Goety.common.magic.spells.geomancy.PulverizeSpell;
import com.example.mekanismmagic.MekanismMagic;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static com.example.mekanismmagic.integration.goety.GoetyRemainingTestSupport.*;

@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GoetyPulverizationGameTests {
    private GoetyPulverizationGameTests(){ }
    @GameTest(template="igloo/top",templateNamespace="minecraft")
    public static void nativeWorldCatalogDoesNotTurnBlockResultsIntoInventoryOutputs(GameTestHelper helper){
        var nativeRecipes=helper.getLevel().getRecipeManager().getAllRecipesFor(ModRecipeSerializer.PULVERIZE_TYPE.get());var views=PulverizationRecipeBridge.scan(helper.getLevel().getRecipeManager());
        helper.assertTrue(!views.isEmpty()&&views.size()==nativeRecipes.size(),"Live native world recipes were filtered to an invented fixed-output subset");
        helper.assertTrue(views.stream().anyMatch(v->v.recipe().getBlockResult()!=Blocks.CAVE_AIR)&&views.stream().anyMatch(v->!v.product(helper.getLevel()).isEmpty()),"Fixture did not contain both real world transitions and physical byproducts");
        var machine=place(helper,MACHINE,GoetyRegistries.PULVERIZATION_ACTUATOR_BLOCK.get(),PulverizationActuatorBlockEntity.class);
        helper.assertTrue(machine.mekanismMagicPatternOutputs().size()==2&&!machine.mekanismMagicSupportsPatternAutomation(),"Native byproduct and internal transformed-block outputs must be distinct, without an unverified pattern recipe");helper.succeed();
    }
    @GameTest(template="igloo/top",templateNamespace="minecraft",timeoutTicks=100)
    public static void realBlockAndByproductMatchOriginalSpellWithActualPlayerCost(GameTestHelper helper){
        var owner=new Owner(helper);var machine=ready(helper,owner);var level=helper.getLevel();var target=machine.getBlockPos().relative(machine.getDirection());var nativePos=helper.absolutePos(NATIVE);level.setBlockAndUpdate(target,Blocks.AMETHYST_BLOCK.defaultBlockState());level.setBlockAndUpdate(nativePos,Blocks.AMETHYST_BLOCK.defaultBlockState());
        var spell=new PulverizeSpell();int duration=Math.max(1,spell.castDuration(owner.player,machine.getFocusSlot().getStack()));int cost=spell.soulCost(owner.player,machine.getFocusSlot().getStack());long energy=machine.getNativeEnergyContainer().getEnergy();
        spell.pulverize(level,owner.player,nativePos);tick(machine);
        for(int delay=1;delay<=duration+3;delay++){int step=delay;helper.runAfterDelay(delay,()->{try{tick(machine);if(step==duration+3){int originalCount=level.getEntitiesOfClass(ItemEntity.class,new AABB(nativePos).inflate(1.5),e->e.getItem().is(Items.AMETHYST_SHARD)).stream().mapToInt(e->e.getItem().getCount()).sum();
            helper.assertTrue(level.getBlockState(target).equals(level.getBlockState(nativePos))&&owned(machine,Items.AMETHYST_SHARD)==4&&originalCount==4,"Machine changed the native block transition or minted/dropped its byproduct twice");
            helper.assertTrue(ITotem.currentSouls(machine.getSoulSourceSlot().getStack())==1000-cost&&energy-machine.getNativeEnergyContainer().getEnergy()==1000L*duration&&machine.getFocusSlot().getCount()==1,"Actual player price, cast time or retained focus diverged");helper.succeed();}
        }finally{if(step==duration+3)owner.close();}});}
    }
    @GameTest(template="igloo/top",templateNamespace="minecraft",timeoutTicks=100)
    public static void cancelledActualBlockPermissionNeverChargesSoulsOrReplacesTarget(GameTestHelper helper){
        var owner=new Owner(helper);var machine=ready(helper,owner);var level=helper.getLevel();var target=machine.getBlockPos().relative(machine.getDirection());level.setBlockAndUpdate(target,Blocks.AMETHYST_BLOCK.defaultBlockState());int duration=Math.max(1,new PulverizeSpell().castDuration(owner.player,machine.getFocusSlot().getStack()));AtomicInteger checks=new AtomicInteger();
        Consumer<BlockEvent.BreakEvent>deny=event->{if(event.getPos().equals(target)){checks.incrementAndGet();event.setCanceled(true);}};NeoForge.EVENT_BUS.addListener(deny);tick(machine);
        for(int delay=1;delay<=duration;delay++){int step=delay;helper.runAfterDelay(delay,()->{try{tick(machine);if(step==duration){helper.assertTrue(checks.get()>0&&level.getBlockState(target).is(Blocks.AMETHYST_BLOCK)&&owned(machine,Items.AMETHYST_SHARD)==0&&ITotem.currentSouls(machine.getSoulSourceSlot().getStack())==1000,"A denied real world operation spent soul materials or produced output");helper.succeed();}}finally{if(step==duration){NeoForge.EVENT_BUS.unregister(deny);owner.close();}}});}
    }
    @GameTest(template="igloo/top",templateNamespace="minecraft",timeoutTicks=100)
    public static void hostReplacementWithinRealSourceDebitResumesOnePaidWorldTransition(GameTestHelper helper){
        var owner=new Owner(helper);var original=ready(helper,owner);var level=helper.getLevel();var target=original.getBlockPos().relative(original.getDirection());level.setBlockAndUpdate(target,Blocks.AMETHYST_BLOCK.defaultBlockState());int duration=Math.max(1,new PulverizeSpell().castDuration(owner.player,original.getFocusSlot().getStack()));int cost=new PulverizeSpell().soulCost(owner.player,original.getFocusSlot().getStack());AtomicReference<PulverizationActuatorBlockEntity>live=new AtomicReference<>(original);AtomicInteger saves=new AtomicInteger();
        for(int delay=0;delay<=duration+3;delay++){int step=delay;Runnable work=()->{try{var machine=live.get();if(machine==original)withListener(machine.getSoulSourceSlot(),()->{if(ITotem.currentSouls(machine.getSoulSourceSlot().getStack())<1000&&saves.compareAndSet(0,1))live.set(replaceSnapshot(helper,machine,GoetyRegistries.PULVERIZATION_ACTUATOR_BLOCK.get(),PulverizationActuatorBlockEntity.class,machine.saveWithoutMetadata(level.registryAccess())));},()->tick(machine));else tick(machine);
            if(step==duration+3){helper.assertTrue(saves.get()==1&&live.get()!=original&&level.getBlockState(target).isAir()&&owned(live.get(),Items.AMETHYST_SHARD)==4&&ITotem.currentSouls(live.get().getSoulSourceSlot().getStack())==1000-cost,"Paid source snapshot lost the world ticket, replayed the fee, or delivered more than one byproduct batch: saves="+saves.get()+", old="+original.getBlockPos()+", live="+live.get().getBlockPos()+", target="+target+"/"+level.getBlockState(target)+", output="+owned(live.get(),Items.AMETHYST_SHARD)+", souls="+ITotem.currentSouls(live.get().getSoulSourceSlot().getStack())+", status="+live.get().getStatusKey()+", ticket="+live.get().saveWithoutMetadata(level.registryAccess()).getCompound("goety_pulverization"));helper.succeed();}
        }finally{if(step==duration+3)owner.close();}};if(delay==0)work.run();else helper.runAfterDelay(delay,work);}
    }
    @GameTest(template="igloo/top",templateNamespace="minecraft",timeoutTicks=100)
    public static void realLootRestoresPaidByproductWithoutRecastingOrExportingFocus(GameTestHelper helper){
        var owner=new Owner(helper);var machine=ready(helper,owner);var level=helper.getLevel();var target=machine.getBlockPos().relative(machine.getDirection());level.setBlockAndUpdate(target,Blocks.AMETHYST_BLOCK.defaultBlockState());int duration=Math.max(1,new PulverizeSpell().castDuration(owner.player,machine.getFocusSlot().getStack()));int cost=new PulverizeSpell().soulCost(owner.player,machine.getFocusSlot().getStack());tick(machine);
        for(int delay=1;delay<=duration+1;delay++){int step=delay;helper.runAfterDelay(delay,()->{try{tick(machine);if(step==duration+1){var restored=portable(helper,machine,GoetyRegistries.PULVERIZATION_ACTUATOR_BLOCK.get(),PulverizationActuatorBlockEntity.class,OTHER);for(int retry=0;retry<5;retry++)tick(restored);
            helper.assertTrue(owned(restored,Items.AMETHYST_SHARD)==4&&restored.getFocusSlot().getCount()==1&&ITotem.currentSouls(restored.getSoulSourceSlot().getStack())==1000-cost,"Portable world machine replayed a paid cast or exported/duplicated its retained core");helper.succeed();}}finally{if(step==duration+1)owner.close();}});}
    }
    private static PulverizationActuatorBlockEntity ready(GameTestHelper helper,Owner owner){var machine=place(helper,MACHINE,GoetyRegistries.PULVERIZATION_ACTUATOR_BLOCK.get(),PulverizationActuatorBlockEntity.class);machine.getFocusSlot().setStack(new ItemStack(ModItems.PULVERIZE_FOCUS.get()));machine.getSoulSourceSlot().setStack(totem(1000));helper.assertTrue(machine.toggleMode(owner.player)&&!machine.isInternalMode(),"World oracle fixture did not explicitly select the retained world mode");helper.assertTrue(whileRunning(machine,()->machine.toggle(owner.player)),"Actual authorized operator did not enable the actuator");return machine;}
}
