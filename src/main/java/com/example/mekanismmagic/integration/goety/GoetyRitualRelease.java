package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.api.entities.IOwned;
import com.Polarice3.Goety.common.entities.ally.BlackWolf;
import com.Polarice3.Goety.utils.MobUtil;
import com.example.mekanismmagic.item.RitualSpawnEggItem;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;

import java.util.Set;

/** Releases a paid, fixed Goety servant only through actual player use. */
public final class GoetyRitualRelease {
    private static final Set<ResourceLocation> FIXED_SERVANTS = Set.of(
            ResourceLocation.parse("goety:black_wolf"), ResourceLocation.parse("goety:winter_wolf"),
            ResourceLocation.parse("goety:stone_ministrosity"), ResourceLocation.parse("goety:redstone_ministrosity"));

    private GoetyRitualRelease() { }

    public static boolean supports(DarkRitualRecipeBridge.View view) {
        var recipe = view.recipe();
        return view.kind() == DarkRitualRecipeBridge.Kind.SUMMON && view.tame() && view.noVariant()
                && !recipe.requiresSacrifice() && recipe.getSummonLife() < 0 && recipe.getEntityToSummon() != null
                && FIXED_SERVANTS.contains(BuiltInRegistries.ENTITY_TYPE.getKey(recipe.getEntityToSummon()))
                && DarkRitualEnvironment.inventoryProfile(view.profile());
    }

    public static ItemStack imprint(DarkRitualRecipeBridge.View view) {
        ItemStack result = RitualSpawnEggItem.forOwnedEntity(view.recipe().getEntityToSummon(), null);
        CustomData.update(DataComponents.CUSTOM_DATA, result,
                data -> data.putString(RitualSpawnEggItem.GOETY_RITUAL, view.id().toString()));
        return result;
    }

    public static InteractionResult release(ServerLevel level, UseOnContext context, String imprint) {
        if (!(context.getPlayer() instanceof ServerPlayer player) || player.level() != level) return InteractionResult.FAIL;
        var view = DarkRitualRecipeBridge.byId(level.getRecipeManager(), imprint).orElse(null);
        if (view == null || !supports(view) || !DarkRitualExecution.research(player, view)
                || !DarkRitualExecution.canCreateWorldTarget(level, player, view)) return InteractionResult.FAIL;

        var type = view.recipe().getEntityToSummon();
        var stack = context.getItemInHand();
        if (!BuiltInRegistries.ENTITY_TYPE.getKey(type).equals(RitualSpawnEggItem.entityId(stack))) return InteractionResult.FAIL;
        var clicked = context.getClickedPos();
        var destination = clicked.relative(context.getClickedFace());
        if (!level.hasChunkAt(destination) || !level.getWorldBorder().isWithinBounds(destination)
                || !level.mayInteract(player, clicked) || !level.mayInteract(player, destination)) return InteractionResult.FAIL;
        if (!(type.create(level) instanceof Mob mob) || !(mob instanceof IOwned)) return InteractionResult.FAIL;

        mob.absMoveTo(destination.getX() + 0.5, destination.getY(), destination.getZ() + 0.5, player.getYRot(), 0);
        if (!level.noCollision(mob)) return InteractionResult.FAIL;
        if (mob instanceof BlackWolf wolf) wolf.setRitualSummonedByPlayer(true);
        MobUtil.summonTame(mob, player);
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(destination), MobSpawnType.MOB_SUMMONED, null);
        if (!level.noCollision(mob) || !level.addFreshEntity(mob)) return InteractionResult.FAIL;
        if (!player.getAbilities().instabuild) stack.shrink(1);
        CriteriaTriggers.SUMMONED_ENTITY.trigger(player, mob);
        return InteractionResult.CONSUME;
    }
}
