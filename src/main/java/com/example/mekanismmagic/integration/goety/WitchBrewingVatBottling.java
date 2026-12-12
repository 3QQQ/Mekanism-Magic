package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.common.effects.GoetyEffects;
import com.Polarice3.Goety.common.items.ModItems;
import com.Polarice3.Goety.common.items.curios.WitchHatItem;
import com.Polarice3.Goety.utils.BrewUtils;
import com.Polarice3.Goety.utils.CuriosFinder;
import com.Polarice3.Goety.utils.SEHelper;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.CatVariant;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Called exactly once after output admission; never re-roll native free-serving checks while blocked. */
public final class WitchBrewingVatBottling {
    private WitchBrewingVatBottling() { }
    public static int completedTargetLevel(WitchBrewingVatBatch batch, int water, ItemStack takeWith, Player player) {
        if (!takeWith.is(Items.GLASS_BOTTLE) && !BrewUtils.brewableFood(takeWith)) return water;
        boolean hat = CuriosFinder.hasCurio(player, stack -> stack.getItem() instanceof WitchHatItem);
        boolean crone = CuriosFinder.hasCurio(player, ModItems.CRONE_HAT.get());
        boolean robe = CuriosFinder.hasWitchRobe(player);
        boolean cat = !player.level().getEntitiesOfClass(Cat.class, player.getBoundingBox().inflate(16, 8, 16),
                pet -> pet.getVariant().is(CatVariant.ALL_BLACK) && pet.getOwner() == player).isEmpty();
        float chance = 1; int times = 0;
        if (crone) { times += 2; chance -= .25F; } else if (hat) { times++; chance -= .25F; }
        if (robe) { times++; chance -= .25F; }
        if (cat) { times++; chance -= .25F; }
        int bottles = SEHelper.getBottleLevel(player);
        var effect = player.getEffect(GoetyEffects.BOTTLING);
        if (effect != null) bottles += effect.getAmplifier() + 1;
        times += bottles;
        if (batch.takeBrew < bottles) { batch.takeBrew++; return water; }
        if (!(player.level().random.nextFloat() <= chance) && batch.takeBrew < times) { batch.takeBrew++; return water; }
        return water - 1;
    }
}
