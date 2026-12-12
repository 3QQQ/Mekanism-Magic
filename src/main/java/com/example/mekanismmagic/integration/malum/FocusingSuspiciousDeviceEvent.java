package com.example.mekanismmagic.integration.malum;

import com.sammy.malum.common.block.curiosities.spirit_crucible.SpiritCrucibleCoreBlockEntity;
import com.sammy.malum.common.block.the_device.TheDevice;
import com.sammy.malum.common.worldevent.SuspiciousDeviceTriggerWorldEvent;
import com.sammy.malum.registry.common.MalumParticleEffectTypes;
import com.sammy.malum.registry.common.MalumSoundEvents;
import com.sammy.malum.registry.common.magic.MalumSpiritTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import team.lodestar.lodestone.handlers.WorldEventHandler;
import team.lodestar.lodestone.helpers.RandomHelper;

import java.util.List;

/** Genuine native delayed explosion/blight; its registered subtype also recognizes this real machine. */
public final class FocusingSuspiciousDeviceEvent extends SuspiciousDeviceTriggerWorldEvent {
    public FocusingSuspiciousDeviceEvent() { type = MalumRegistries.FOCUSING_SUSPICIOUS_DEVICE.get(); }
    @Override public void createBlight(ServerLevel level, int intensity) {
        if (level.getBlockEntity(position) instanceof SpiritFocusingCrucibleBlockEntity) {
            // Native crucible destruction drops its core and inventory. Mek's normal block drop
            // carries its inventory/pending transaction instead: do not dump and duplicate it.
            level.destroyBlock(position, true);
        }
        super.createBlight(level, intensity);
    }
    public static void arm(ServerLevel level, BlockPos pos) {
        int delay = 20;
        float pitch = RandomHelper.randomBetween(level.random, .8F, 1.2F);
        var sound = MalumSoundEvents.SUSPICIOUS_DEVICE_DETONATES.get();
        if (level.getBlockState(pos.below()).getBlock() instanceof TheDevice) {
            delay = 50; pitch = 1; sound = MalumSoundEvents.SWAG_MESSIAH.get();
        }
        WorldEventHandler.addWorldEvent(level, new FocusingSuspiciousDeviceEvent().setPosition(pos)
                .setData(List.of(1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 8), 1, delay));
        level.playSound(null, pos, sound, SoundSource.BLOCKS, 2.5F, pitch);
        MalumParticleEffectTypes.SUSPICIOUS_DEVICE_PRIMER.createEffect()
                .at(pos.getCenter().add(SpiritCrucibleCoreBlockEntity.CRUCIBLE_CORE_AUGMENT_OFFSET))
                .color(MalumSpiritTypes.ARCANE_SPIRIT, MalumSpiritTypes.ELDRITCH_SPIRIT).spawn(level);
    }
}
