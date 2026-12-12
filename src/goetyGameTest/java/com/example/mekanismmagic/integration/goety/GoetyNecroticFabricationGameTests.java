package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.api.items.magic.ITotem;
import com.Polarice3.Goety.common.crafting.ModRecipeSerializer;
import com.example.mekanismmagic.MekanismMagic;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static com.example.mekanismmagic.integration.goety.GoetyRemainingTestSupport.*;

@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GoetyNecroticFabricationGameTests {
    private GoetyNecroticFabricationGameTests(){ }
    @GameTest(template="igloo/top",templateNamespace="minecraft",batch="goety_necrotic_deep_dark")
    public static void liveNativeBrazierDefinitionsMatchTheOriginalRecipeOracle(GameTestHelper helper){
        var nativeRecipes=helper.getLevel().getRecipeManager().getAllRecipesFor(ModRecipeSerializer.BRAZIER_TYPE.get());var views=NecroticFabricationRecipeBridge.scan(helper.getLevel().getRecipeManager());
        helper.assertTrue(!nativeRecipes.isEmpty()&&views.size()==nativeRecipes.size(),"Live brazier catalog was reduced or replaced with invented definitions");
        for(var view:views){var physical=prototypes(view.recipe().getIngredients());var input=NecroticFabricationRecipeBridge.input(physical);helper.assertTrue(view.recipe().matches(input,helper.getLevel()),"Actual native input prototype did not match its original recipe");var result=view.recipe().assemble(input,helper.getLevel().registryAccess());helper.assertTrue(!result.isEmpty()&&!NecroticFabricationRecipeBridge.signature(view,helper.getLevel()).isEmpty(),"Native result or complete persistent signature was omitted");}
        helper.succeed();
    }
    @GameTest(template="igloo/top",templateNamespace="minecraft",timeoutTicks=1100,batch="goety_necrotic_deep_dark")
    public static void actualBrazierRecipePaysSoulsAndWorkOncePerWorldTick(GameTestHelper helper){
        deepDark(helper,MACHINE);var machine=place(helper,MACHINE,GoetyRegistries.NECROTIC_FABRICATOR_BLOCK.get(),NecroticFabricatorBlockEntity.class);
        var candidate=NecroticFabricationRecipeBridge.scan(helper.getLevel().getRecipeManager()).stream().min(java.util.Comparator.comparingInt(v->v.recipe().getSoulCost())).orElseThrow();var inputs=prototypes(candidate.recipe().getIngredients());for(int i=0;i<inputs.size();i++)machine.getMaterialSlot(i).setStack(inputs.get(i));
        var selected=NecroticFabricationRecipeBridge.find(helper.getLevel(),java.util.stream.IntStream.range(0,5).mapToObj(i->machine.getMaterialSlot(i).getStack()).toList()).orElseThrow();int cost=selected.recipe().getSoulCost();var expected=selected.recipe().assemble(NecroticFabricationRecipeBridge.input(inputs),helper.getLevel().registryAccess());
        helper.assertTrue(cost<1000,"Selected native fixture exceeds this explicit world-tick budget");machine.getSoulSourceSlot().setStack(totem(cost+50));long energy=machine.getNativeEnergyContainer().getEnergy();tick(machine);for(int retry=0;retry<8;retry++)tick(machine);
        for(int delay=1;delay<=cost+1;delay++){int end=delay;helper.runAfterDelay(delay,()->{tick(machine);if(end==cost+1){helper.assertTrue(owned(machine,expected.getItem())==expected.getCount()&&ITotem.currentSouls(machine.getSoulSourceSlot().getStack())==50,"Native cost/result was repeated or material price changed");helper.assertTrue(energy-machine.getNativeEnergyContainer().getEnergy()==200L*cost,"Real world ticks did not pay the actual 200 J working tier");for(int i=0;i<5;i++)helper.assertTrue(machine.getMaterialSlot(i).isEmpty(),"A consumed native material survived completion");helper.succeed();}});}
    }
    @GameTest(template="igloo/top",templateNamespace="minecraft",batch="goety_necrotic_deep_dark")
    public static void interruptedSupplyReturnsMaterialsButNeverRefundsSoulSteps(GameTestHelper helper){deepDark(helper,MACHINE);var fixture=brazier(4);withRecipes(helper,List.of(fixture),()->{
        var machine=place(helper,MACHINE,GoetyRegistries.NECROTIC_FABRICATOR_BLOCK.get(),NecroticFabricatorBlockEntity.class);machine.getMaterialSlot(0).setStack(new ItemStack(Items.EMERALD));machine.getSoulSourceSlot().setStack(totem(20));tick(machine);var paidSource=machine.getSoulSourceSlot().getStack().copy();machine.getSoulSourceSlot().setStack(ItemStack.EMPTY);tick(machine);
        helper.assertTrue(ITotem.currentSouls(paidSource)==19&&machine.getProgress()==0&&owned(machine,Items.EMERALD)==1&&owned(machine,Items.DIAMOND)==0,"Interruption refunded paid souls, deleted a material or minted an unpaid result");
    });helper.succeed();}
    @GameTest(template="igloo/top",templateNamespace="minecraft",batch="goety_necrotic_deep_dark")
    public static void nativeLastSoulQuirkDoesNotBecomeFreeMachineProduction(GameTestHelper helper){deepDark(helper,MACHINE);withRecipes(helper,List.of(brazier(2)),()->{
        var machine=place(helper,MACHINE,GoetyRegistries.NECROTIC_FABRICATOR_BLOCK.get(),NecroticFabricatorBlockEntity.class);machine.getMaterialSlot(0).setStack(new ItemStack(Items.EMERALD));machine.getSoulSourceSlot().setStack(totem(1));long energy=machine.getNativeEnergyContainer().getEnergy();for(int i=0;i<20;i++)tick(machine);
        helper.assertTrue(machine.getProgress()==0&&machine.getNativeEnergyContainer().getEnergy()==energy&&machine.getMaterialSlot(0).getCount()==1&&ITotem.currentSouls(machine.getSoulSourceSlot().getStack())==1&&owned(machine,Items.DIAMOND)==0,"One remaining soul paid a free candle step");
    });helper.succeed();}
    @GameTest(template="igloo/top",templateNamespace="minecraft",batch="goety_necrotic_deep_dark")
    public static void sourceListenerSaveRetainsTheCompletePaidInputJournal(GameTestHelper helper){deepDark(helper,MACHINE);withRecipes(helper,List.of(brazier(1)),()->{
        var machine=place(helper,MACHINE,GoetyRegistries.NECROTIC_FABRICATOR_BLOCK.get(),NecroticFabricatorBlockEntity.class);machine.getMaterialSlot(0).setStack(new ItemStack(Items.EMERALD));machine.getSoulSourceSlot().setStack(totem(20));AtomicReference<CompoundTag>saved=new AtomicReference<>();
        withListener(machine.getMaterialSlot(0),()->{if(machine.getMaterialSlot(0).isEmpty())saved.compareAndSet(null,machine.saveWithoutMetadata(helper.getLevel().registryAccess()));},()->tick(machine));
        helper.assertTrue(saved.get()!=null,"Real physical debit callback did not save its journal");var restored=replaceSnapshot(helper,machine,GoetyRegistries.NECROTIC_FABRICATOR_BLOCK.get(),NecroticFabricatorBlockEntity.class,saved.get());for(int i=0;i<5;i++)tick(restored);
        helper.assertTrue(owned(restored,Items.DIAMOND)==1&&restored.getMaterialSlot(0).isEmpty()&&ITotem.currentSouls(restored.getSoulSourceSlot().getStack())==19,"Restoring a mid-debit snapshot created a free input or replayed the result");
    });helper.succeed();}
    @GameTest(template="igloo/top",templateNamespace="minecraft",batch="goety_necrotic_deep_dark")
    public static void actualConditionalLootCarriesPaidProductAndSourceExactlyOnce(GameTestHelper helper){deepDark(helper,MACHINE);deepDark(helper,OTHER);withRecipes(helper,List.of(brazier(1)),()->{
        var machine=place(helper,MACHINE,GoetyRegistries.NECROTIC_FABRICATOR_BLOCK.get(),NecroticFabricatorBlockEntity.class);machine.getMaterialSlot(0).setStack(new ItemStack(Items.EMERALD));machine.getSoulSourceSlot().setStack(totem(20));tick(machine);var restored=portable(helper,machine,GoetyRegistries.NECROTIC_FABRICATOR_BLOCK.get(),NecroticFabricatorBlockEntity.class,OTHER);for(int i=0;i<5;i++)tick(restored);
        helper.assertTrue(owned(restored,Items.DIAMOND)==1&&ITotem.currentSouls(restored.getSoulSourceSlot().getStack())==19&&restored.getMaterialSlot(0).isEmpty(),"Real loot placement duplicated a paid batch or lost its physical source");
    });helper.succeed();}
    @GameTest(template="igloo/top",templateNamespace="minecraft",batch="goety_necrotic_deep_dark")
    public static void unknownNativeSubclassCannotHideAnUnrepresentedAssembleOverride(GameTestHelper helper){deepDark(helper,MACHINE);var ingredients=net.minecraft.core.NonNullList.<net.minecraft.world.item.crafting.Ingredient>create();ingredients.add(net.minecraft.world.item.crafting.Ingredient.of(Items.EMERALD));var calls=new java.util.concurrent.atomic.AtomicInteger();var key=id("unknown_brazier");var recipe=new com.Polarice3.Goety.common.crafting.BrazierRecipe(key,new ItemStack(Items.DIAMOND),ingredients,1){@Override public ItemStack assemble(net.minecraft.world.item.crafting.CraftingInput input,net.minecraft.core.HolderLookup.Provider registry){calls.incrementAndGet();return new ItemStack(Items.NETHER_STAR);}};
        withRecipes(helper,List.of(new net.minecraft.world.item.crafting.RecipeHolder<>(key,recipe)),()->{var machine=place(helper,MACHINE,GoetyRegistries.NECROTIC_FABRICATOR_BLOCK.get(),NecroticFabricatorBlockEntity.class);machine.getMaterialSlot(0).setStack(new ItemStack(Items.EMERALD));machine.getSoulSourceSlot().setStack(totem(20));long energy=machine.getNativeEnergyContainer().getEnergy();tick(machine);helper.assertTrue(calls.get()==0&&machine.getMaterialSlot(0).getCount()==1&&ITotem.currentSouls(machine.getSoulSourceSlot().getStack())==20&&machine.getNativeEnergyContainer().getEnergy()==energy,"Unknown native subclass executed hidden assemble logic or paid for an incomplete definition");});helper.succeed();
    }
    @GameTest(template="igloo/top",templateNamespace="minecraft",batch="goety_necrotic_deep_dark")
    public static void sameIdChangedDefinitionCannotKeepAnOldPaidProgressLock(GameTestHelper helper){deepDark(helper,MACHINE);var fixture=brazier(5);var machine=place(helper,MACHINE,GoetyRegistries.NECROTIC_FABRICATOR_BLOCK.get(),NecroticFabricatorBlockEntity.class);machine.getMaterialSlot(0).setStack(new ItemStack(Items.EMERALD));machine.getSoulSourceSlot().setStack(totem(20));withRecipes(helper,List.of(fixture),()->tick(machine));helper.assertTrue(machine.getProgress()==1,"Native progress fixture did not pay its first real step");withRecipes(helper,List.of(brazier(4)),()->tick(machine));helper.assertTrue(machine.getProgress()==0&&ITotem.currentSouls(machine.getSoulSourceSlot().getStack())==19&&owned(machine,Items.EMERALD)==1&&owned(machine,Items.DIAMOND)==0,"Same-ID content change resumed stale cost/progress or refunded an already paid soul");helper.succeed();}
}
