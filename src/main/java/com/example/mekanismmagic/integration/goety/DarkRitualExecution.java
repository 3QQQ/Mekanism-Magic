package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.api.entities.IOwned;
import com.Polarice3.Goety.api.items.magic.IWand;
import com.Polarice3.Goety.common.entities.ModEntityType;
import com.Polarice3.Goety.common.blocks.ModBlocks;
import com.Polarice3.Goety.common.entities.ally.BlackWolf;
import com.Polarice3.Goety.common.entities.ally.illager.raider.Prisoner;
import com.Polarice3.Goety.common.items.WaystoneItem;
import com.Polarice3.Goety.common.items.handler.SoulUsingItemHandler;
import com.Polarice3.Goety.common.research.ResearchList;
import com.Polarice3.Goety.common.ritual.EnchantItemRitual;
import com.Polarice3.Goety.common.ritual.RitualRequirements;
import com.Polarice3.Goety.common.ritual.Ritual;
import com.Polarice3.Goety.config.MainConfig;
import com.Polarice3.Goety.utils.MobUtil;
import com.Polarice3.Goety.utils.SEHelper;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.item.BookItem;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;

/** Version-specific execution methods with real player/entity arguments and no native BE stand-in. */
public final class DarkRitualExecution {
    private DarkRitualExecution() { }
    public static boolean research(ServerPlayer actor, DarkRitualRecipeBridge.View view) {
        String research = view.recipe().getResearch();
        if (research != null && research.contains(ResearchList.FORBIDDEN.getId()))
            return !MainConfig.LichScrollRequirement.get() || SEHelper.hasResearch(actor, ResearchList.FORBIDDEN);
        var entry = research == null ? null : ResearchList.getResearch(research);
        return entry == null || SEHelper.hasResearch(actor, entry);
    }
    public static boolean validActivation(ServerLevel level, ServerPlayer actor, DarkRitualRecipeBridge.View view, ItemStack activation) {
        if (activation.getCount() != 1 || !research(actor, view)) return false;
        return switch (view.kind()) {
            case ENCHANT -> {
                var ritual = (EnchantItemRitual)view.recipe().getRitual();
                Holder<Enchantment> enchant = view.recipe().getEnchantmentHolder();
                yield MainConfig.RitualEnchants.get() && enchant != null && ritual.compatibleEnchant(activation)
                        && (activation.supportsEnchantment(enchant) || activation.getItem() instanceof BookItem || activation.getItem() instanceof EnchantedBookItem);
            }
            case TELEPORT -> activation.getItem() instanceof WaystoneItem && WaystoneItem.getPosition(activation) != null && WaystoneItem.isSameDimension(actor, activation);
            case LOCATE -> view.recipe().getStructureTag() != null;
            default -> view.recipe().getActivationItem().test(activation);
        };
    }
    public static int levelCost(DarkRitualRecipeBridge.View view, ItemStack activation) {
        return view.kind() == DarkRitualRecipeBridge.Kind.ENCHANT ? ((EnchantItemRitual)view.recipe().getRitual()).getLevelCost(activation) : 0;
    }
    public static boolean validConversionTarget(DarkRitualRecipeBridge.View view, Mob mob) {
        var tag=view.recipe().getEntityToConvert();if(tag==null)return false;
        if(mob instanceof Prisoner prisoner&&(EntityType.WANDERING_TRADER.is(tag)||EntityType.VILLAGER.is(tag)))
            return prisoner.isTrader()?EntityType.WANDERING_TRADER.is(tag):EntityType.VILLAGER.is(tag);
        return mob.getType().is(tag);
    }
    public static boolean canCreateWorldTarget(ServerLevel level, ServerPlayer actor, DarkRitualRecipeBridge.View view) {
        return switch (view.kind()) {
            case SUMMON -> view.recipe().getEntityToSummon() != null && RitualRequirements.canSummon(level, actor, view.recipe().getEntityToSummon());
            case CONVERT -> view.recipe().getEntityToConvertInto() != null && RitualRequirements.canSummon(level, actor, view.recipe().getEntityToConvertInto());
            default -> true;
        };
    }
    /** Native apostle warning is an actual second deliberate start, never an implicit auto-confirm. */
    public static boolean acknowledgeApostle(ServerLevel level, ServerPlayer actor, DarkRitualRecipeBridge.View view) {
        if (level.dimension() == Level.NETHER && view.recipe().getEntityToSummon() == ModEntityType.SUMMON_APOSTLE.get()) {
            if (!SEHelper.apostleWarned(actor)) { SEHelper.setApostleWarned(actor, true); actor.displayClientMessage(Component.translatable("info.goety.ritual.apostleWarn"), true); return false; }
            SEHelper.setApostleWarned(actor, false);
        }
        return true;
    }
    public static ItemStack itemResult(ServerLevel level, DarkRitualRecipeBridge.View view, ItemStack activation) {
        if (view.kind() == DarkRitualRecipeBridge.Kind.CRAFT) {
            ItemStack result = view.recipe().getResultItem(level.registryAccess()).copy();
            if (activation.getItem() instanceof IWand && result.getItem() instanceof IWand)
                SoulUsingItemHandler.get(result).insertItem(SoulUsingItemHandler.get(activation.copy()).getStackInSlot(0).copy());
            if (MainConfig.RitualCraftEnchant.get() && activation.isEnchanted()) {
                var enchantments = activation.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
                for (var entry : enchantments.entrySet()) if (result.supportsEnchantment(entry.getKey()))
                    EnchantmentHelper.updateEnchantments(result, mutable -> mutable.set(entry.getKey(), entry.getIntValue()));
            }
            if (MainConfig.RitualCraftDamage.get() && result.isDamageableItem()) {
                float damageFraction = 1F - (float)(activation.getMaxDamage() - activation.getDamageValue()) / activation.getMaxDamage();
                result.setDamageValue((int)(result.getMaxDamage() * damageFraction));
            }
            return result;
        }
        if (view.kind() == DarkRitualRecipeBridge.Kind.ENCHANT) {
            var enchantment = view.recipe().getEnchantmentHolder(); if (enchantment == null) return ItemStack.EMPTY;
            if (activation.getItem() instanceof BookItem) return EnchantedBookItem.createForEnchantment(new EnchantmentInstance(enchantment, 1));
            ItemStack result = activation.copyWithCount(1); var enchants = EnchantmentHelper.getEnchantmentsForCrafting(result);
            if (enchants.getLevel(enchantment) > 0) EnchantmentHelper.updateEnchantments(result,
                    mutable -> mutable.set(enchantment, Math.min(enchantment.value().getMaxLevel(), enchants.getLevel(enchantment) + 1)));
            else result.enchant(enchantment, 1);
            return result;
        }
        return ItemStack.EMPTY;
    }
    public static ItemStack locationResult(ServerLevel level, DarkRitualRecipeBridge.View view, BlockPos structure) {
        ItemStack result = MapItem.create(level, structure.getX(), structure.getZ(), (byte)2, true, true);
        MapItem.renderBiomePreviewMap(level, result); MapItemSavedData.addTargetDecoration(result, structure, "+", MapDecorationTypes.TARGET_POINT);
        result.set(DataComponents.CUSTOM_NAME, Component.translatable(view.recipe().getStructureName() == null ? "filled_map.goety.magic" : view.recipe().getStructureName()));
        return result;
    }
    /** Once the owning machine has committed materials, execute one native-equivalent world outcome. */
    public static void worldResult(ServerLevel level, BlockPos pos, ServerPlayer actor, DarkRitualRecipeBridge.View view,
                                   ItemStack activation, Mob conversionTarget) {
        if (view.kind() == DarkRitualRecipeBridge.Kind.SUMMON) {
            Entity entity = view.recipe().getEntityToSummon().create(level);
            if (!view.noVariant() && entity instanceof IOwned owned) {
                var variant = owned.getVariant(actor, level, pos); if (variant != null) entity = variant.create(level);
            }
            if (entity == null) return;
            if (entity instanceof LivingEntity living) {
                if (living instanceof BlackWolf wolf) wolf.setRitualSummonedByPlayer(true);
                if (view.tame()) MobUtil.summonTame(living, actor);
                if (living instanceof Mob mob) {
                    mob.absMoveTo(pos.getX()+.5D, pos.getY()+1D, pos.getZ()+.5D, level.random.nextInt(360), 0);
                    mob.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.MOB_SUMMONED, null);
                } else living.setPos(pos.getX()+.5D, pos.getY()+1D, pos.getZ()+.5D);
            } else entity.absMoveTo(pos.getX()+.5D, pos.getY()+.5D, pos.getZ()+.5D, level.random.nextInt(360), 0);
            CriteriaTriggers.SUMMONED_ENTITY.trigger(actor, entity); level.addFreshEntity(entity);
        } else if (view.kind() == DarkRitualRecipeBridge.Kind.CONVERT && conversionTarget != null) {
            Entity entity = MobUtil.convertTo(conversionTarget, view.recipe().getEntityToConvertInto(), true, view.newEquipment(), view.tame() ? actor : null);
            if (entity == null) return;
            if (entity instanceof Mob mob) mob.spawnAnim();
            if (view.recipe().getCraftType().contains("storm")) visualLightning(level, entity.position());
            CriteriaTriggers.SUMMONED_ENTITY.trigger(actor, entity);
        } else if (view.kind() == DarkRitualRecipeBridge.Kind.TELEPORT) {
            var destination = WaystoneItem.getPosition(activation);
            if (destination != null && destination.dimension() == level.dimension() && level.hasChunkAt(destination.pos()))
                actor.teleportTo(destination.pos().getX(), destination.pos().getY()+1D, destination.pos().getZ());
        }
    }
    public static boolean finishEffects(ServerLevel level, BlockPos pos, ServerPlayer actor, DarkRitualRecipeBridge.View view,
                                        java.util.function.BooleanSupplier stillOwner) {
        if (view.profile() == DarkRitualStructureModules.Profile.NECROTURGY) {
            int range = Ritual.range();
            if (range < 0 || range > 32) return false;
            for (BlockPos target : BlockPos.betweenClosed(pos.offset(-range, -range, -range), pos.offset(range, range, range))) {
                if (!stillOwner.getAsBoolean()) return false;
                if (!level.hasChunkAt(target)) continue;
                var state = level.getBlockState(target);
                if (state.is(ModBlocks.GRAVE_SOIL.get()) && level.random.nextBoolean() && level.mayInteract(actor, target)
                        && !NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, target, state, actor)).isCanceled()
                        && stillOwner.getAsBoolean() && level.getBlockState(target).equals(state)) {
                    level.levelEvent(null, 2001, target, Block.getId(state));
                    level.setBlockAndUpdate(target, ModBlocks.DARK_DIRT.get().defaultBlockState());
                }
            }
        }
        if (!stillOwner.getAsBoolean()) return false;
        if (view.profile() == DarkRitualStructureModules.Profile.STORM) visualLightning(level, pos.getCenter());
        if (view.profile() == DarkRitualStructureModules.Profile.FORGE) level.playSound(null, pos, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 1F, level.random.nextFloat()*.4F+.8F);
        if (view.profile() == DarkRitualStructureModules.Profile.SABBATH && view.recipe().getEntityToSummon() == ModEntityType.SUMMON_APOSTLE.get())
            Warden.applyDarknessAround(level, pos.getCenter(), null, 32);
        // Native flame/candle extinction is represented by clearing the actual paid module's four lamp bits.
        // No unrelated player's nearby fires/candles are destroyed by an internalized lamp assembly.
        return stillOwner.getAsBoolean();
    }
    private static void visualLightning(ServerLevel level, Vec3 pos) {
        LightningBolt bolt = new LightningBolt(EntityType.LIGHTNING_BOLT, level); bolt.setVisualOnly(true); bolt.setPos(pos); level.addFreshEntity(bolt);
    }
}
