package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.api.entities.IOwned;
import com.Polarice3.Goety.api.items.magic.ITotem;
import com.Polarice3.Goety.common.blocks.ModBlocks;
import com.Polarice3.Goety.common.blocks.entities.DarkAltarBlockEntity;
import com.Polarice3.Goety.common.crafting.ModRecipeSerializer;
import com.Polarice3.Goety.common.events.spell.ChangeSoulEnergyEvent;
import com.Polarice3.Goety.common.items.ModItems;
import com.Polarice3.Goety.common.items.WaystoneItem;
import com.Polarice3.Goety.utils.SEHelper;
import com.example.mekanismmagic.MekanismMagic;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static com.example.mekanismmagic.integration.goety.GoetyRemainingTestSupport.*;

@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GoetyDarkRitualGameTests {
    private GoetyDarkRitualGameTests(){ }
    @GameTest(template="igloo/top",templateNamespace="minecraft")
    public static void completeLiveCatalogContainsAllSixNativeOutcomesAndFifteenProfiles(GameTestHelper helper){
        var nativeRecipes=helper.getLevel().getRecipeManager().getAllRecipesFor(ModRecipeSerializer.RITUAL_TYPE.get());var views=DarkRitualRecipeBridge.scan(helper.getLevel().getRecipeManager());
        helper.assertTrue(!nativeRecipes.isEmpty()&&views.size()==nativeRecipes.size(),"Ritual bridge omitted live native world recipes or counted static optional JSON instead");
        var kinds=EnumSet.noneOf(DarkRitualRecipeBridge.Kind.class);for(var view:views){kinds.add(view.kind());helper.assertTrue(!DarkRitualRecipeBridge.signature(view,helper.getLevel()).isBlank(),"A native ritual has no complete persistent definition");}
        helper.assertTrue(kinds.equals(EnumSet.allOf(DarkRitualRecipeBridge.Kind.class))&&DarkRitualStructureModules.Profile.values().length==15,"A world family or divination profile was silently omitted");helper.succeed();
    }
    @GameTest(template="igloo/top",templateNamespace="minecraft")
    public static void allProfilesRequireWholeRealQuantitiesAndNeverPartiallyConsume(GameTestHelper helper){
        for(var profile:DarkRitualStructureModules.Profile.values()){
            var inputs=new ArrayList<ItemStack>();for(var cost:profile.costs())inputs.add(cost.ingredient().getItems()[0].copyWithCount(cost.amount()));while(inputs.size()<12)inputs.add(ItemStack.EMPTY);
            var before=inputs.stream().map(ItemStack::copy).toList();var plan=DarkRitualStructureModules.assemble(profile,inputs);
            helper.assertTrue(plan.isPresent()&&plan.get().stream().allMatch(ItemStack::isEmpty),"Canonical paid structure quantities did not assemble: "+profile);
            for(int i=0;i<12;i++)helper.assertTrue(ItemStack.matches(before.get(i),inputs.get(i)),"Pure structure planning mutated a physical input");
            int last=profile.costs().size()-1;inputs.get(last).shrink(1);helper.assertTrue(DarkRitualStructureModules.assemble(profile,inputs).isEmpty(),"A short structure material was accepted: "+profile);
        }helper.succeed();
    }
    @GameTest(template="igloo/top",templateNamespace="minecraft",timeoutTicks=30)
    public static void machineStructureAssemblyPaysTwentyActualWorkingTicksWithoutSouls(GameTestHelper helper){
        var owner=new Owner(helper);var machine=placeMatrix(helper);var profile=DarkRitualStructureModules.Profile.ANIMATION;var costs=profile.costs();for(int i=0;i<costs.size();i++)machine.getMaterialSlot(i).setStack(costs.get(i).ingredient().getItems()[0].copyWithCount(costs.get(i).amount()));
        helper.assertTrue(machine.configure(owner.player,DarkRitualMatrixContainer.MODE)&&whileRunning(machine,()->machine.configure(owner.player,DarkRitualMatrixContainer.START)),"Authorized whole-quantity structure assembly did not start");long energy=machine.getNativeEnergyContainer().getEnergy();tick(machine);
        for(int delay=1;delay<=21;delay++){int step=delay;helper.runAfterDelay(delay,()->{try{tick(machine);if(step==21){helper.assertTrue(owned(machine,DarkRitualStructureModules.ITEM.get())==1&&machine.getSoulSourceSlot().isEmpty()&&energy-machine.getNativeEnergyContainer().getEnergy()==2000,"Assembly skipped material cost, invented souls or billed a non-twenty-tick batch");for(int i=0;i<12;i++)helper.assertTrue(machine.getMaterialSlot(i).isEmpty(),"Paid assembly left a canonical material behind");helper.succeed();}}finally{if(step==21)owner.close();}});}
    }
    @GameTest(template="igloo/top",templateNamespace="minecraft")
    public static void oneRemainingIgniterDurabilityLightsOnlyOnePositionAndPersistsOnTheModule(GameTestHelper helper){
        try(var owner=new Owner(helper)){var machine=placeMatrix(helper);machine.getStructureModuleSlot().setStack(DarkRitualStructureModules.create(DarkRitualStructureModules.Profile.SABBATH));var tool=new ItemStack(Items.FLINT_AND_STEEL);tool.setDamageValue(tool.getMaxDamage()-1);machine.getIgniterSlot().setStack(tool);
            helper.assertTrue(machine.configure(owner.player,DarkRitualMatrixContainer.LIGHT)&&machine.getIgniterSlot().isEmpty()&&Integer.bitCount(DarkRitualStructureModules.lights(machine.getStructureModuleSlot().getStack()))==1,"A final-durability tool lit the entire fire/candle assembly");
            helper.assertTrue(!machine.configure(owner.player,DarkRitualMatrixContainer.LIGHT),"Missing real igniter lit another position");var portable=ItemStack.parse(helper.getLevel().registryAccess(),machine.getStructureModuleSlot().getStack().save(helper.getLevel().registryAccess())).orElseThrow();helper.assertTrue(Integer.bitCount(DarkRitualStructureModules.lights(portable))==1,"Normal module serialization lost or multiplied paid ignition");
        }helper.succeed();
    }
    @GameTest(template="igloo/top",templateNamespace="minecraft")
    public static void liveMediaAndRealLecternBookCannotBeReplacedByAModuleBit(GameTestHelper helper){
        var level=helper.getLevel();var pos=helper.absolutePos(MACHINE);var deep=DarkRitualStructureModules.create(DarkRitualStructureModules.Profile.DEEP);var forge=DarkRitualStructureModules.create(DarkRitualStructureModules.Profile.FORGE);var magic=DarkRitualStructureModules.create(DarkRitualStructureModules.Profile.MAGIC);
        helper.assertTrue(!DarkRitualEnvironment.qualifies(DarkRitualStructureModules.Profile.DEEP,level,pos,deep,ItemStack.EMPTY,new FluidStack(Fluids.LAVA,1000))&&DarkRitualEnvironment.qualifies(DarkRitualStructureModules.Profile.DEEP,level,pos,deep,ItemStack.EMPTY,new FluidStack(Fluids.WATER,1000)),"Deep profile treated wrong fluid or a static flag as real water");
        helper.assertTrue(!DarkRitualEnvironment.qualifies(DarkRitualStructureModules.Profile.FORGE,level,pos,forge,ItemStack.EMPTY,new FluidStack(Fluids.WATER,1000))&&DarkRitualEnvironment.qualifies(DarkRitualStructureModules.Profile.FORGE,level,pos,forge,ItemStack.EMPTY,new FluidStack(Fluids.LAVA,1000)),"Forge profile invented a lava environment");
        helper.assertTrue(!DarkRitualEnvironment.qualifies(DarkRitualStructureModules.Profile.MAGIC,level,pos,magic,ItemStack.EMPTY,FluidStack.EMPTY)&&DarkRitualEnvironment.qualifies(DarkRitualStructureModules.Profile.MAGIC,level,pos,magic,new ItemStack(Items.WRITABLE_BOOK),FluidStack.EMPTY),"Static lectern module replaced its real retained book");helper.succeed();
    }
    @GameTest(template="igloo/top",templateNamespace="minecraft")
    public static void nativeCraftFinishOracleRetainsActualWandEnchantmentsAndDamage(GameTestHelper helper){
        try(var owner=new Owner(helper)){
            var view=DarkRitualRecipeBridge.scan(helper.getLevel().getRecipeManager()).stream().filter(v->v.kind()==DarkRitualRecipeBridge.Kind.CRAFT&&v.recipe().getActivationItem().getItems().length>0).findFirst().orElseThrow();var input=view.recipe().getActivationItem().getItems()[0].copyWithCount(1);
            if(input.isDamageableItem())input.setDamageValue(input.getMaxDamage()/2);input.enchant(helper.getLevel().registryAccess().holderOrThrow(Enchantments.UNBREAKING),2);
            assertNativeCraftOracle(helper, owner, view, input);
            var wandView=DarkRitualRecipeBridge.scan(helper.getLevel().getRecipeManager()).stream().filter(v->v.kind()==DarkRitualRecipeBridge.Kind.CRAFT
                    &&v.recipe().getResultItem(helper.getLevel().registryAccess()).getItem() instanceof com.Polarice3.Goety.api.items.magic.IWand
                    &&java.util.Arrays.stream(v.recipe().getActivationItem().getItems()).anyMatch(item->item.getItem() instanceof com.Polarice3.Goety.api.items.magic.IWand)).findFirst().orElseThrow();
            var wand=java.util.Arrays.stream(wandView.recipe().getActivationItem().getItems()).filter(item->item.getItem() instanceof com.Polarice3.Goety.api.items.magic.IWand).findFirst().orElseThrow().copyWithCount(1);
            var focus=new ItemStack(ModItems.PULVERIZE_FOCUS.get());
            helper.assertTrue(com.Polarice3.Goety.common.items.handler.SoulUsingItemHandler.get(wand).insertItem(focus.copy()).isEmpty(),"Real wand oracle rejected its actual focus payload");
            wand.enchant(helper.getLevel().registryAccess().holderOrThrow(Enchantments.UNBREAKING),2);
            var wandResult=assertNativeCraftOracle(helper,owner,wandView,wand);
            helper.assertTrue(ItemStack.matches(com.Polarice3.Goety.common.items.handler.SoulUsingItemHandler.get(wandResult).getStackInSlot(0),focus),"Native craft oracle lost or replaced the real retained focus");
            var damageFixture=ritual(helper,"craft_damage_oracle","craft","animation",",\"activation_item\":{\"item\":\"minecraft:iron_sword\"},\"result\":{\"id\":\"minecraft:netherite_sword\"}");
            withRecipes(helper,List.of(damageFixture),()->{var damageView=DarkRitualRecipeBridge.scan(helper.getLevel().getRecipeManager()).getFirst();var sword=new ItemStack(Items.IRON_SWORD);sword.setDamageValue(sword.getMaxDamage()/2);sword.enchant(helper.getLevel().registryAccess().holderOrThrow(Enchantments.UNBREAKING),2);assertNativeCraftOracle(helper,owner,damageView,sword);});
        }helper.succeed();
    }
    @GameTest(template="igloo/top",templateNamespace="minecraft",timeoutTicks=45)
    public static void completeCraftCyclePaysOneNativeSecondAndOneUnitPerRole(GameTestHelper helper){
        var owner=new Owner(helper);var machine=placeMatrix(helper);var fixture=ritual(helper,"craft","craft","animation","");prepare(machine,DarkRitualStructureModules.Profile.ANIMATION);machine.getActivationSlot().setStack(new ItemStack(Items.EMERALD));machine.getMaterialSlot(0).setStack(new ItemStack(Items.STRING,3));start(helper,machine,owner,fixture);
        run(helper,owner,List.of(fixture),new AtomicReference<>(machine),30,()->{helper.assertTrue(owned(machine,Items.DIAMOND)==1&&machine.getActivationSlot().isEmpty()&&machine.getMaterialSlot(0).getCount()==2&&ITotem.currentSouls(machine.getSoulSourceSlot().getStack())==997,"Full native cycle omitted a role or billed/produced twice");helper.succeed();});
    }
    @GameTest(template="igloo/top",templateNamespace="minecraft",timeoutTicks=45)
    public static void enchantCycleUsesRealPlayerLevelsAndOriginalEnchantFinish(GameTestHelper helper){
        var owner=new Owner(helper);owner.player.giveExperienceLevels(5);var machine=placeMatrix(helper);var fixture=ritual(helper,"enchant","enchant","magic",",\"enchantment\":\"minecraft:unbreaking\",\"xpLevelCost\":1");prepare(machine,DarkRitualStructureModules.Profile.MAGIC);machine.getBookSlot().setStack(new ItemStack(Items.WRITABLE_BOOK));machine.getActivationSlot().setStack(new ItemStack(Items.BOOK));machine.getMaterialSlot(0).setStack(new ItemStack(Items.STRING));start(helper,machine,owner,fixture);
        run(helper,owner,List.of(fixture),new AtomicReference<>(machine),30,()->{helper.assertTrue(owned(machine,Items.ENCHANTED_BOOK)==1&&machine.getActivationSlot().isEmpty()&&owner.player.experienceLevel==4&&ITotem.currentSouls(machine.getSoulSourceSlot().getStack())==997&&machine.getBookSlot().getCount()==1,"Enchant cycle skipped levels, lost its real book or generated a preview item instead of native enchantment");var result=machine.mekanismMagicPatternOutputs().stream().map(s->s.getStack()).filter(s->s.is(Items.ENCHANTED_BOOK)).findFirst().orElseGet(()->machine.getPendingOutputs().stream().filter(s->s.is(Items.ENCHANTED_BOOK)).findFirst().orElseThrow());helper.assertTrue(net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantmentsForCrafting(result).getLevel(helper.getLevel().registryAccess().holderOrThrow(Enchantments.UNBREAKING))==1,"Actual enchanting result lacks the requested native holder");helper.succeed();});
    }
    @GameTest(template="igloo/top",templateNamespace="minecraft",timeoutTicks=45)
    public static void summonProducesOneRealOwnedServantAndNoRecipePreviewItem(GameTestHelper helper){
        var owner=new Owner(helper);var machine=placeMatrix(helper);var fixture=ritual(helper,"summon","summon_tamed_no_variant","animation",",\"entity_to_summon\":\"goety:zombie_servant\"");prepare(machine,DarkRitualStructureModules.Profile.ANIMATION);machine.getActivationSlot().setStack(new ItemStack(Items.EMERALD));machine.getMaterialSlot(0).setStack(new ItemStack(Items.STRING));start(helper,machine,owner,fixture);
        run(helper,owner,List.of(fixture),new AtomicReference<>(machine),30,()->{var servants=helper.getLevel().getEntitiesOfClass(Mob.class,new AABB(machine.getBlockPos()).inflate(4),e->e instanceof IOwned owned&&owned.getTrueOwner()==owner.player);helper.assertTrue(servants.size()==1&&owned(machine,Items.DIAMOND)==0&&ITotem.currentSouls(machine.getSoulSourceSlot().getStack())==997,"Summon emitted a fake item, lost ownership or repeated the real entity");helper.succeed();});
    }
    @GameTest(template="igloo/top",templateNamespace="minecraft",timeoutTicks=45)
    public static void conversionTargetsTheActualLookBoundMobAndRetainsTamedResult(GameTestHelper helper){
        var owner=new Owner(helper);var machine=placeMatrix(helper);var fixture=ritual(helper,"convert","convert_complete_tamed","animation",",\"entity_to_convert\":{\"tag\":\"minecraft:skeletons\",\"display_name\":\"Skeleton\"},\"entity_to_convert_into\":\"goety:necromancer_servant\"");prepare(machine,DarkRitualStructureModules.Profile.ANIMATION);machine.getActivationSlot().setStack(new ItemStack(Items.EMERALD));machine.getMaterialSlot(0).setStack(new ItemStack(Items.STRING));var skeleton=EntityType.SKELETON.create(helper.getLevel());var pos=machine.getBlockPos();skeleton.setPos(pos.getX()+2.5,pos.getY()+1,pos.getZ()+.5);skeleton.setNoAi(true);helper.getLevel().addFreshEntity(skeleton);owner.player.lookAt(EntityAnchorArgument.Anchor.EYES,skeleton.getEyePosition());
        // The igloo's roof/walls otherwise occlude the eye ray. Clear only this small real fixture corridor.
        for(var clear:BlockPos.betweenClosed(pos.offset(0,1,0),pos.offset(3,4,3)))helper.getLevel().setBlockAndUpdate(clear,Blocks.AIR.defaultBlockState());
        owner.player.setNoGravity(true);skeleton.setNoGravity(true);owner.player.lookAt(EntityAnchorArgument.Anchor.EYES,skeleton.getEyePosition());
        helper.assertTrue(owner.player.hasLineOfSight(skeleton),"Real conversion fixture's igloo corridor still occludes the native eye ray");
        helper.assertTrue(machine.configure(owner.player,DarkRitualMatrixContainer.BIND),"Real gaze target was not bound");
        helper.assertTrue(machine.saveWithoutMetadata(helper.getLevel().registryAccess()).getCompound("goety_dark_ritual").getUUID("target").equals(skeleton.getUUID()),"Actual gaze binding chose another world mob instead of the real visible target");start(helper,machine,owner,fixture);
        run(helper,owner,List.of(fixture),new AtomicReference<>(machine),30,()->{var converted=helper.getLevel().getEntitiesOfClass(Mob.class,new AABB(machine.getBlockPos()).inflate(4),e->e instanceof IOwned owned&&owned.getTrueOwner()==owner.player);helper.assertTrue(skeleton.isRemoved()&&converted.size()==1&&owned(machine,Items.DIAMOND)==0,"Conversion left the original, minted a preview item or lost the real owner");helper.succeed();});
    }
    @GameTest(template="igloo/top",templateNamespace="minecraft",timeoutTicks=45)
    public static void teleportUsesActualSameDimensionWaystoneAndOnlyTheRealOperator(GameTestHelper helper){
        var owner=new Owner(helper);var machine=placeMatrix(helper);var fixture=ritual(helper,"teleport","teleport","animation","");prepare(machine,DarkRitualStructureModules.Profile.ANIMATION);var destination=helper.absolutePos(OTHER);var waystone=waystone(helper,destination,helper.getLevel().dimension());machine.getActivationSlot().setStack(waystone);machine.getMaterialSlot(0).setStack(new ItemStack(Items.STRING));
        // Native identify for teleport uses its actual Waystone activation ingredient.
        var definition=fixture.value();var ingredients=net.minecraft.core.NonNullList.<net.minecraft.world.item.crafting.Ingredient>create();ingredients.add(net.minecraft.world.item.crafting.Ingredient.of(Items.STRING));
        fixture=new RecipeHolder<>(fixture.id(),new com.Polarice3.Goety.common.crafting.RitualRecipe(fixture.id(),"","animation",net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("goety","teleport"),new ItemStack(Items.DIAMOND),null,null,net.minecraft.world.item.crafting.Ingredient.of(ModItems.WAYSTONE.get()),ingredients,1,-1,3,null,"",null,"",null,"",null,0,""));
        var selected=fixture;start(helper,machine,owner,selected);run(helper,owner,List.of(selected),new AtomicReference<>(machine),30,()->{helper.assertTrue(owner.player.getX()==destination.getX()&&owner.player.getZ()==destination.getZ()&&machine.getActivationSlot().isEmpty()&&owned(machine,Items.DIAMOND)==0&&ITotem.currentSouls(machine.getSoulSourceSlot().getStack())==997,"Teleport did not use one real Waystone/operator or produced a false item output");helper.succeed();});
    }
    @GameTest(template="igloo/top",templateNamespace="minecraft")
    public static void cancelledDamageAndLiveSyntheticDeathEventsCannotSatisfySacrifice(GameTestHelper helper){
        try(var owner=new Owner(helper)){var machine=placeMatrix(helper);var fixture=ritual(helper,"sacrifice","craft","animation",",\"entity_to_sacrifice\":{\"tag\":\"minecraft:skeletons\",\"display_name\":\"Skeleton\"}");prepare(machine,DarkRitualStructureModules.Profile.ANIMATION);machine.getActivationSlot().setStack(new ItemStack(Items.EMERALD));machine.getMaterialSlot(0).setStack(new ItemStack(Items.STRING));start(helper,machine,owner,fixture);
            var victim=EntityType.SKELETON.create(helper.getLevel());victim.setPos(machine.getBlockPos().getX()+.5,machine.getBlockPos().getY()+1,machine.getBlockPos().getZ()+.5);victim.setNoAi(true);helper.getLevel().addFreshEntity(victim);
            withRecipes(helper,List.of(fixture),()->{
                machine.handleGameEvent(helper.getLevel(),GameEvent.ENTITY_DIE,GameEvent.Context.of(victim),victim.position());helper.assertTrue(!machine.isSacrificeProvided(),"A living fake death event satisfied a real sacrifice");Consumer<LivingIncomingDamageEvent>cancel=event->{if(event.getEntity()==victim)event.setCanceled(true);};NeoForge.EVENT_BUS.addListener(cancel);try{victim.hurt(helper.getLevel().damageSources().genericKill(),1000);helper.assertTrue(victim.isAlive()&&!machine.isSacrificeProvided(),"Cancelled damage counted as a death");}finally{NeoForge.EVENT_BUS.unregister(cancel);}victim.hurt(helper.getLevel().damageSources().genericKill(),1000);helper.assertTrue(!victim.isAlive()&&machine.isSacrificeProvided(),"Actual GameEvent death did not reach the real machine block listener");
            });
        }helper.succeed();
    }
    @GameTest(template="igloo/top",templateNamespace="minecraft",timeoutTicks=45)
    public static void lastSoulCallbackSaveResumesDueMaterialsWithoutAnotherSoulSecond(GameTestHelper helper){
        var owner=new Owner(helper);var original=placeMatrix(helper);var fixture=ritual(helper,"saved_craft","craft","animation","");prepare(original,DarkRitualStructureModules.Profile.ANIMATION);original.getActivationSlot().setStack(new ItemStack(Items.EMERALD));original.getMaterialSlot(0).setStack(new ItemStack(Items.STRING,3));start(helper,original,owner,fixture);AtomicReference<DarkRitualMatrixBlockEntity>live=new AtomicReference<>(original);AtomicInteger captured=new AtomicInteger();
        for(int delay=0;delay<=30;delay++){int step=delay;Runnable action=()->{try{withRecipes(helper,List.of(fixture),()->{var machine=live.get();if(machine==original)withListener(machine.getSoulSourceSlot(),()->{if(machine.getProgress()>=1&&captured.compareAndSet(0,1))live.set(replaceSnapshot(helper,machine,GoetyRegistries.DARK_RITUAL_MATRIX_BLOCK.get(),DarkRitualMatrixBlockEntity.class,machine.saveWithoutMetadata(helper.getLevel().registryAccess())));},()->tick(machine));else tick(machine);});if(step==30){helper.assertTrue(captured.get()==1&&live.get()!=original&&owned(live.get(),Items.DIAMOND)==1&&live.get().getMaterialSlot(0).getCount()==2&&ITotem.currentSouls(live.get().getSoulSourceSlot().getStack())==997,"Last paid second or due materials were replayed/lost across actual host replacement: captures="+captured.get()+", old="+original.getBlockPos()+", live="+live.get().getBlockPos()+", owner="+owner.player.position()+", output="+owned(live.get(),Items.DIAMOND)+", material="+live.get().getMaterialSlot(0).getStack()+", souls="+ITotem.currentSouls(live.get().getSoulSourceSlot().getStack())+", status="+live.get().getStatusKey()+", journal="+live.get().saveWithoutMetadata(helper.getLevel().registryAccess()).getCompound("goety_dark_ritual"));helper.succeed();}}finally{if(step==30)owner.close();}};if(delay==0)action.run();else helper.runAfterDelay(delay,action);}
    }
    @GameTest(template="igloo/top",templateNamespace="minecraft",timeoutTicks=45)
    public static void realCancelledOwnerLossIsOneVoidRequestAndCannotReenterOrRetry(GameTestHelper helper){
        var owner=new Owner(helper);var machine=placeMatrix(helper);var fixture=ritual(helper,"owner_craft","craft","animation","");prepare(machine,DarkRitualStructureModules.Profile.ANIMATION);machine.getSoulSourceSlot().setStack(gem(owner.player.getUUID()));machine.getActivationSlot().setStack(new ItemStack(Items.EMERALD));machine.getMaterialSlot(0).setStack(new ItemStack(Items.STRING));start(helper,machine,owner,fixture);AtomicInteger requests=new AtomicInteger();Consumer<ChangeSoulEnergyEvent.Loss>cancel=event->{if(event.getEntity()==owner.player){requests.incrementAndGet();event.setCanceled(true);machine.onUpdateServer();}};NeoForge.EVENT_BUS.addListener(cancel);
        run(helper,owner,List.of(fixture),new AtomicReference<>(machine),30,()->{try{helper.assertTrue(requests.get()==1&&SEHelper.getSESouls(owner.player)==1000&&owned(machine,Items.DIAMOND)==1,"Void native Loss cancellation caused a balance-inferred retry or duplicate craft");helper.succeed();}finally{NeoForge.EVENT_BUS.unregister(cancel);}});
    }
    @GameTest(template="igloo/top",templateNamespace="minecraft",timeoutTicks=45)
    public static void actualCustomBlockLootKeepsPaidItemAndAllRealQualificationInventory(GameTestHelper helper){
        var owner=new Owner(helper);var machine=placeMatrix(helper);var fixture=ritual(helper,"portable_craft","craft","animation","");prepare(machine,DarkRitualStructureModules.Profile.ANIMATION);machine.getActivationSlot().setStack(new ItemStack(Items.EMERALD));machine.getMaterialSlot(0).setStack(new ItemStack(Items.STRING));machine.getIgniterSlot().setStack(new ItemStack(Items.FLINT_AND_STEEL));start(helper,machine,owner,fixture);
        run(helper,owner,List.of(fixture),new AtomicReference<>(machine),30,()->{var restored=portable(helper,machine,GoetyRegistries.DARK_RITUAL_MATRIX_BLOCK.get(),DarkRitualMatrixBlockEntity.class,OTHER);withRecipes(helper,List.of(fixture),()->tick(restored));helper.assertTrue(owned(restored,Items.DIAMOND)==1&&restored.getStructureModuleSlot().getCount()==1&&restored.getIgniterSlot().getCount()==1&&ITotem.currentSouls(restored.getSoulSourceSlot().getStack())==997,"Real custom BlockTile loot omitted or copied paid products, modules or sources");helper.succeed();});
    }
    @GameTest(template="igloo/top",templateNamespace="minecraft")
    public static void actualNativeLocatorRejectsAnEmptyStructureTagWithoutMintingAMap(GameTestHelper helper){
        try(var owner=new Owner(helper)){var machine=placeMatrix(helper);var fixture=ritual(helper,"empty_locate","locate","divination",",\"structure_to_locate\":{\"tag\":\"mekanism_magic:remaining_test/no_structure\",\"display_name\":\"Missing structure\"}");prepare(machine,DarkRitualStructureModules.Profile.DIVINATION);machine.getStructureModuleSlot().setStack(DarkRitualStructureModules.withLights(machine.getStructureModuleSlot().getStack(),15));machine.getActivationSlot().setStack(new ItemStack(Items.MAP));machine.getMaterialSlot(0).setStack(new ItemStack(Items.STRING));start(helper,machine,owner,fixture);long energy=machine.getNativeEnergyContainer().getEnergy();withRecipes(helper,List.of(fixture),()->tick(machine));
            helper.assertTrue(!machine.isBusy()&&owned(machine,Items.FILLED_MAP)==0&&owned(machine,Items.DIAMOND)==0&&machine.getActivationSlot().getCount()==1&&ITotem.currentSouls(machine.getSoulSourceSlot().getStack())==1000&&machine.getNativeEnergyContainer().getEnergy()==energy,"Unavailable real structure search produced a fake map or billed work before a successful native lookup");
        }helper.succeed();
    }
    @GameTest(template="igloo/top",templateNamespace="minecraft",timeoutTicks=1300)
    public static void actualLiveLocationRecipeUsesNativeStructureAvailabilityAndMapSavedData(GameTestHelper helper){
        var owner=new Owner(helper);var machine=placeMatrix(helper);var view=DarkRitualRecipeBridge.scan(helper.getLevel().getRecipeManager()).stream().filter(v->v.kind()==DarkRitualRecipeBridge.Kind.LOCATE&&v.recipe().getDuration()<=60&&v.recipe().getActivationItem().getItems().length>0).min(java.util.Comparator.comparingInt(v->v.recipe().getDuration())).orElseThrow();
        prepare(machine,DarkRitualStructureModules.Profile.DIVINATION);machine.getStructureModuleSlot().setStack(DarkRitualStructureModules.withLights(machine.getStructureModuleSlot().getStack(),15));machine.getActivationSlot().setStack(view.recipe().getActivationItem().getItems()[0].copyWithCount(1));var inputs=prototypes(view.recipe().getIngredients());for(int i=0;i<inputs.size();i++)machine.getMaterialSlot(i).setStack(inputs.get(i));
        helper.assertTrue(whileRunning(machine,()->machine.configure(owner.player,DarkRitualMatrixContainer.START)),"Actual live location recipe did not identify its native material set");tick(machine);var saved=machine.saveWithoutMetadata(helper.getLevel().registryAccess()).getCompound("goety_dark_ritual");boolean found=saved.contains("located_structure");int end=view.recipe().getDuration()*20+30;
        for(int delay=1;delay<=end;delay++){int step=delay;helper.runAfterDelay(delay,()->{try{tick(machine);if(step==end){int count=owned(machine,Items.FILLED_MAP);helper.assertTrue(found?count==1:count==0,"Location output ignored the real native structure lookup result");if(found){var map=machine.mekanismMagicPatternOutputs().stream().map(s->s.getStack()).filter(s->s.is(Items.FILLED_MAP)).findFirst().orElseGet(()->machine.getPendingOutputs().stream().filter(s->s.is(Items.FILLED_MAP)).findFirst().orElseThrow());helper.assertTrue(net.minecraft.world.item.MapItem.getSavedData(map,helper.getLevel())!=null,"Native locator result is not backed by actual map saved data");}else helper.assertTrue(ITotem.currentSouls(machine.getSoulSourceSlot().getStack())==1000,"Unavailable structure was still charged native soul seconds");helper.succeed();}}finally{if(step==end)owner.close();}});}
    }
    @GameTest(template="igloo/top",templateNamespace="minecraft",timeoutTicks=45)
    public static void unloadedWaystoneDestinationIsNeverForceLoadedOrRepeatedlyBilled(GameTestHelper helper){
        var owner=new Owner(helper);var machine=placeMatrix(helper);var destination=new BlockPos(20_000_000,64,20_000_000);var fixture=ritual(helper,"unloaded_teleport","teleport","animation",",\"activation_item\":{\"item\":\"goety:waystone\"}");prepare(machine,DarkRitualStructureModules.Profile.ANIMATION);machine.getActivationSlot().setStack(waystone(helper,destination,helper.getLevel().dimension()));machine.getMaterialSlot(0).setStack(new ItemStack(Items.STRING));start(helper,machine,owner,fixture);
        run(helper,owner,List.of(fixture),new AtomicReference<>(machine),30,()->{helper.assertTrue(!helper.getLevel().hasChunkAt(destination)&&owner.player.distanceToSqr(machine.getBlockPos().getCenter())<64&&machine.getActivationSlot().getCount()==1&&ITotem.currentSouls(machine.getSoulSourceSlot().getStack())==997&&owned(machine,Items.DIAMOND)==0,"Unloaded teleport target was force-loaded, bypassed, or charged additional completed soul seconds");helper.succeed();});
    }
    @GameTest(template="igloo/top",templateNamespace="minecraft")
    public static void offlineRealOperatorPreservesInventoryAndUnspentResources(GameTestHelper helper){
        var owner=new Owner(helper);var machine=placeMatrix(helper);var fixture=ritual(helper,"offline","craft","animation","");prepare(machine,DarkRitualStructureModules.Profile.ANIMATION);machine.getActivationSlot().setStack(new ItemStack(Items.EMERALD));machine.getMaterialSlot(0).setStack(new ItemStack(Items.STRING));start(helper,machine,owner,fixture);long energy=machine.getNativeEnergyContainer().getEnergy();owner.close();withRecipes(helper,List.of(fixture),()->{for(int i=0;i<10;i++)tick(machine);});
        helper.assertTrue(machine.isBusy()&&machine.getActivationSlot().getCount()==1&&machine.getMaterialSlot(0).getCount()==1&&ITotem.currentSouls(machine.getSoulSourceSlot().getStack())==1000&&machine.getNativeEnergyContainer().getEnergy()==energy&&owned(machine,Items.DIAMOND)==0,"Offline ritual used a fake actor, lost inputs or billed an unperformed action");helper.succeed();
    }
    private static ItemStack assertNativeCraftOracle(GameTestHelper helper,Owner owner,DarkRitualRecipeBridge.View view,ItemStack input){
        var before=input.copy();var expected=DarkRitualExecution.itemResult(helper.getLevel(),view,input.copy());
        // Native CraftItemRitual.finish calls ItemStack.onCraftedBy before insertion. DarkWand and SoulItem
        // initialize real player/condition components there; the machine's paid complete() does the same.
        expected.onCraftedBy(helper.getLevel(),owner.player,1);
        helper.setBlock(NATIVE,ModBlocks.DARK_ALTAR.get());DarkAltarBlockEntity original=helper.getBlockEntity(NATIVE);original.currentRitualRecipe=view.recipe();original.itemStackHandler.setStackInSlot(0,input.copy());
        view.recipe().getRitual().finish(helper.getLevel(),original.getBlockPos(),original,owner.player,original.itemStackHandler.getStackInSlot(0));var actual=original.itemStackHandler.getStackInSlot(0);
        helper.assertTrue(ItemStack.matches(expected,actual),"Native real altar oracle and inbuilt paid item finish diverged: recipe="+view.id()+", expected="+expected.save(helper.getLevel().registryAccess())+", actual="+actual.save(helper.getLevel().registryAccess()));
        helper.assertTrue(ItemStack.matches(before,input),"Pure native result planning mutated its original activation stack");return actual.copy();
    }
    private static DarkRitualMatrixBlockEntity placeMatrix(GameTestHelper helper){return place(helper,MACHINE,GoetyRegistries.DARK_RITUAL_MATRIX_BLOCK.get(),DarkRitualMatrixBlockEntity.class);}
    private static void prepare(DarkRitualMatrixBlockEntity machine,DarkRitualStructureModules.Profile profile){machine.getStructureModuleSlot().setStack(DarkRitualStructureModules.create(profile));machine.getSoulSourceSlot().setStack(totem(1000));if(profile==DarkRitualStructureModules.Profile.FORGE)machine.getWorkingMedium().insert(new FluidStack(Fluids.LAVA,1000),Action.EXECUTE,AutomationType.EXTERNAL);if(profile==DarkRitualStructureModules.Profile.DEEP)machine.getWorkingMedium().insert(new FluidStack(Fluids.WATER,1000),Action.EXECUTE,AutomationType.EXTERNAL);}
    private static void start(GameTestHelper helper,DarkRitualMatrixBlockEntity machine,Owner owner,RecipeHolder<?> fixture){withRecipes(helper,List.of(fixture),()->helper.assertTrue(whileRunning(machine,()->machine.configure(owner.player,DarkRitualMatrixContainer.START)),"Actual authorized native ritual did not start"));}
    private static void run(GameTestHelper helper,Owner owner,List<? extends RecipeHolder<?>>fixtures,AtomicReference<DarkRitualMatrixBlockEntity>live,int ticks,Runnable assertion){
        for(int delay=0;delay<=ticks;delay++){int step=delay;Runnable action=()->{try{withRecipes(helper,fixtures,()->tick(live.get()));if(step==ticks)assertion.run();}finally{if(step==ticks)owner.close();}};if(delay==0)action.run();else helper.runAfterDelay(delay,action);}
    }
    private static ItemStack waystone(GameTestHelper helper,BlockPos pos,net.minecraft.resources.ResourceKey<Level>dimension){var item=new ItemStack(ModItems.WAYSTONE.get());CustomData.update(DataComponents.CUSTOM_DATA,item,tag->{tag.put(WaystoneItem.TAG_POS,NbtUtils.writeBlockPos(pos));tag.put(WaystoneItem.TAG_DIMENSION,Level.RESOURCE_KEY_CODEC.encodeStart(NbtOps.INSTANCE,dimension).getOrThrow());});return item;}
}
