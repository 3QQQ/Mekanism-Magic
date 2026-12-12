package com.example.mekanismmagic.integration.goety;

import com.Polarice3.Goety.common.effects.brew.BrewEffectInstance;
import com.Polarice3.Goety.common.items.ModItems;
import com.Polarice3.Goety.common.items.WaystoneItem;
import com.Polarice3.Goety.common.items.brew.ThrowableBrewItem;
import com.Polarice3.Goety.common.items.magic.TaglockKit;
import com.Polarice3.Goety.utils.BrewUtils;
import com.Polarice3.Goety.utils.ConstantPaths;
import com.Polarice3.Goety.utils.ItemHelper;
import com.Polarice3.Goety.utils.ModDamageSource;
import com.Polarice3.Goety.utils.ModPotionUtil;
import com.Polarice3.Goety.utils.SEHelper;
import mekanism.common.block.prefab.BlockTile;
import mekanism.common.content.blocktype.Machine;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Only the new vat has a physical open vessel; the existing shared machine block stays final and unchanged. */
public final class WitchBrewingVatBlock extends BlockTile<WitchBrewingVatBlockEntity, Machine<WitchBrewingVatBlockEntity>> {
    private static final VoxelShape SHAPE = Shapes.join(Shapes.block(), box(2, 4, 2, 14, 16, 14), BooleanOp.ONLY_FIRST);
    public WitchBrewingVatBlock(Machine<WitchBrewingVatBlockEntity> type, BlockBehaviour.Properties properties) { super(type, properties.noOcclusion()); }
    @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return SHAPE; }
    @Override public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) { }
    @Override public void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof WitchBrewingVatBlockEntity vat) {
            int water = vat.getWaterLevel();
            boolean touching = entity.getY() < pos.getY() + (6 + 3D * water) / 16D && entity.getBoundingBox().maxY > pos.getY() + .25D;
            if (water > 0 && touching && vat.isHeated() && entity instanceof LivingEntity && !entity.fireImmune()) {
                boolean hurt = entity.hurt(ModDamageSource.getDamageSource(level, ModDamageSource.BOILING), 1);
                if (hurt && water == 3 && !entity.isAlive()) vat.recordSacrifice(entity);
            }
            if (water == 3 && entity instanceof ItemEntity item && !item.getTags().contains(ConstantPaths.resultItem()))
                vat.feedWorldItem(item.getItem());
        }
        super.entityInside(state, level, pos, entity);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack clicked, BlockState state, Level level, BlockPos pos,
                                                       Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof WitchBrewingVatBlockEntity vat && recognized(vat, clicked)) {
            if (level.isClientSide) return ItemInteractionResult.SUCCESS;
            if (!vat.canUse(player)) return ItemInteractionResult.FAIL;
            vat.rememberOperator(player);
            if (clicked.is(ModItems.CAULDRON_LADLE.get())) { vat.stir(player); return ItemInteractionResult.SUCCESS; }
            if (vat.getMode() == WitchBrewingVatBatch.Mode.CRAFTED) { vat.takeHeld(player, player.getItemInHand(hand)); return ItemInteractionResult.SUCCESS; }
            if (vat.getMode() == WitchBrewingVatBatch.Mode.COMPLETED) {
                if (clicked.is(Items.GLASS_BOTTLE) || BrewUtils.brewableFood(clicked)) vat.takeHeld(player, player.getItemInHand(hand));
                else remote(vat, player, hand);
                return ItemInteractionResult.SUCCESS;
            }
            if (vat.getMode() == WitchBrewingVatBatch.Mode.IDLE || vat.getMode() == WitchBrewingVatBatch.Mode.FAILED) {
                ItemStack held = player.getItemInHand(hand);
                if (ItemHelper.isValidFluidContainerToDrain(held, Fluids.WATER) && vat.getWaterLevel() < 3) {
                    ItemStack returned = ItemHelper.drain(Fluids.WATER, held.copyWithCount(1));
                    vat.fillFullWater(); ItemHelper.addAndConsumeItem(player, hand, returned, false);
                } else if (ItemHelper.isValidFluidContainerToFill(held, Fluids.WATER) && vat.getWaterLevel() == 3) {
                    ItemStack returned = ItemHelper.fill(Fluids.WATER, held.copyWithCount(1));
                    vat.drainRawWater(); ItemHelper.addAndConsumeItem(player, hand, returned, false);
                } else if (held.is(Items.GLASS_BOTTLE) && vat.getWaterLevel() > 0) {
                    boolean failed = vat.getMode() == WitchBrewingVatBatch.Mode.FAILED;
                    vat.takeRawWaterLevel(); ItemHelper.addAndConsumeItem(player, hand, failed ? new ItemStack(ModItems.REFUSE_BOTTLE.get())
                            : ModPotionUtil.setPotion(new ItemStack(Items.POTION), Potions.WATER));
                } else if ((held.is(Items.POTION) || held.is(ModItems.BREW.get())) && ModPotionUtil.getPotion(held) == Potions.WATER && vat.getWaterLevel() < 3) {
                    vat.fillOneWaterLevel(); ItemHelper.addAndConsumeItem(player, hand, new ItemStack(Items.GLASS_BOTTLE));
                }
            }
            return ItemInteractionResult.SUCCESS;
        }
        return super.useItemOn(clicked, state, level, pos, player, hand, hit);
    }
    private static boolean recognized(WitchBrewingVatBlockEntity vat, ItemStack stack) {
        return stack.is(ModItems.CAULDRON_LADLE.get()) || stack.is(Items.GLASS_BOTTLE) || stack.is(Items.POTION)
                || ItemHelper.isValidFluidContainerToFill(stack, Fluids.WATER) || ItemHelper.isValidFluidContainerToDrain(stack, Fluids.WATER)
                || BrewUtils.brewableFood(stack) || stack.getItem() instanceof TaglockKit || stack.getItem() instanceof WaystoneItem
                || vat.getMode() == WitchBrewingVatBatch.Mode.CRAFTED && vat.acceptsTakeWith(stack);
    }
    private static void remote(WitchBrewingVatBlockEntity vat, Player player, InteractionHand hand) {
        if (vat.getWaterLevel() < 3) return;
        ItemStack tool = player.getItemInHand(hand);
        Vec3 center = vat.getBlockPos().getCenter(); int poles = vat.getPoleCount();
        if (tool.getItem() instanceof TaglockKit && TaglockKit.hasEntity(tool)) {
            LivingEntity target = TaglockKit.getEntity(tool);
            if (target == null || !TaglockKit.isSameDimension(player, tool) || !TaglockKit.isInRange(center, tool, poles)) return;
            var brew = vat.beginRemoteUse(player);
            if (brew.isEmpty()) return;
            try {
                for (var instance : ModPotionUtil.getMobEffects(brew)) {
                    var effect = instance.getEffect().value();
                    if (effect.isInstantenous()) effect.applyInstantenousEffect(player, player, target, instance.getAmplifier(), 1);
                    else { int duration = (int)(instance.getDuration() + .5D); if (duration > 20) target.addEffect(new net.minecraft.world.effect.MobEffectInstance(instance.getEffect(), duration,
                            instance.getAmplifier(), instance.isAmbient(), instance.isVisible()), player); }
                }
                for (BrewEffectInstance instance : BrewUtils.getBrewEffects(brew)) if (instance.getEffect().isInstantenous())
                    instance.getEffect().applyInstantenousEffect(player, player, target, instance.getAmplifier(), 1);
                ItemHelper.addAndConsumeItem(player, hand, new ItemStack(Items.GLASS_BOTTLE)); SEHelper.increaseBottling(player, 5);
            } finally { vat.endRemoteUse(); }
        } else if (tool.getItem() instanceof WaystoneItem && vat.getPreparedPortion().getItem() instanceof ThrowableBrewItem) {
            var destination = WaystoneItem.getPosition(tool);
            if (destination == null || destination.dimension() != player.level().dimension() || !WaystoneItem.isInRange(center, tool, poles)) return;
            var brew = vat.beginRemoteUse(player);
            if (brew.isEmpty()) return;
            try { BrewUtils.onHit(player, brew, null, destination.pos(), WaystoneItem.getDirection(brew)); SEHelper.increaseBottling(player, 5); }
            finally { vat.endRemoteUse(); }
        }
    }
}
