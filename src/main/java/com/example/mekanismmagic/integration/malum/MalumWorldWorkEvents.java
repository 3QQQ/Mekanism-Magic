package com.example.mekanismmagic.integration.malum;

import com.sammy.malum.common.entity.activator.BlockRiteEffectActivatorEntity;
import com.sammy.malum.common.entity.activator.EntityRiteEffectActivatorEntity;
import mekanism.common.lib.security.BlockSecurityUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import team.lodestar.lodestone.helpers.NBTHelper;

/** Observes only real native effects emitted by these new machines; original totems remain untouched. */
public final class MalumWorldWorkEvents {
    private static final String SOURCE = "mekanism_magic_rite_source", OWNER = "mekanism_magic_rite_operator";
    private static final ThreadLocal<SpiritRiteEngineBlockEntity> SOURCE_SCOPE = new ThreadLocal<>();
    private MalumWorldWorkEvents() { }
    static void withSource(SpiritRiteEngineBlockEntity source, Runnable call) {
        var previous = SOURCE_SCOPE.get(); SOURCE_SCOPE.set(source);
        try { call.run(); } finally { if (previous == null) SOURCE_SCOPE.remove(); else SOURCE_SCOPE.set(previous); }
    }
    static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel server) || event.loadedFromDisk()) return;
        Entity entity = event.getEntity();
        if (entity.getClass() != BlockRiteEffectActivatorEntity.class && entity.getClass() != EntityRiteEffectActivatorEntity.class) return;
        SpiritRiteEngineBlockEntity machine = SOURCE_SCOPE.get();
        if (machine == null && entity instanceof BlockRiteEffectActivatorEntity spark) {
            // Native anchor duplication preserves sourcePosition but not NeoForge persistentData.
            CompoundTag data = new CompoundTag(); spark.addAdditionalSaveData(data);
            if (data.contains("sourcePosition")) {
                BlockPos source = NBTHelper.readBlockPos(data.getCompound("sourcePosition"));
                if (server.hasChunkAt(source) && server.getBlockEntity(source) instanceof SpiritRiteEngineBlockEntity origin) machine = origin;
            }
        }
        if (machine == null || machine.operatorId == null || !machine.host(server)) return;
        entity.getPersistentData().putLong(SOURCE, machine.getBlockPos().asLong());
        entity.getPersistentData().putUUID(OWNER, machine.operatorId);
    }
    static void onEntityTick(EntityTickEvent.Pre event) {
        Entity entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel server) || !entity.getPersistentData().contains(SOURCE)) return;
        BlockPos source = BlockPos.of(entity.getPersistentData().getLong(SOURCE));
        if (!server.hasChunkAt(source)) { entity.discard(); return; }
        if (!(server.getBlockEntity(source) instanceof SpiritRiteEngineBlockEntity machine)
                || !entity.getPersistentData().hasUUID(OWNER)
                || !entity.getPersistentData().getUUID(OWNER).equals(machine.operatorId)) { entity.discard(); return; }
        var owner = machine.operator(server);
        if (owner == null) { entity.discard(); return; }
        if (entity instanceof BlockRiteEffectActivatorEntity spark) {
            machine.receiveNativeSpark();
            CompoundTag state = new CompoundTag(); spark.addAdditionalSaveData(state);
            int directionIndex = state.getInt("movementDirection");
            if (directionIndex < 0 || directionIndex >= Direction.values().length) { entity.discard(); return; }
            Direction direction = Direction.values()[directionIndex]; var next = spark.position().add(spark.getDeltaMovement());
            BlockPos affected = new BlockPos(Mth.floor(next.x - direction.getStepX() * .5), Mth.floor(next.y), Mth.floor(next.z - direction.getStepZ() * .5)).below();
            // Native effects use the touched block, and Unchained specifically its above block.
            // Never force-load a target chunk or bypass Mekanism protection on a remote inventory.
            if (!machine.permitted(owner, affected) || !machine.permitted(owner, affected.above())) entity.discard();
        } else if (entity instanceof EntityRiteEffectActivatorEntity spark) {
            if (spark.getDestination() == null || spark.getDestination().getEntityCollector(server)
                    .filter(target -> machine.permitted(owner, target.blockPosition())).isEmpty()) entity.discard();
        }
    }
    static void afterEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Player player) || !(player.level() instanceof ServerLevel server)
                || !player.getPersistentData().contains(MiniatureWeepingWellBlockEntity.CONTACT_KEY)) return;
        BlockPos pos = BlockPos.of(player.getPersistentData().getLong(MiniatureWeepingWellBlockEntity.CONTACT_KEY));
        if (server.hasChunkAt(pos) && server.getBlockEntity(pos) instanceof MiniatureWeepingWellBlockEntity machine) machine.rewardActualRejection(player);
    }
}
