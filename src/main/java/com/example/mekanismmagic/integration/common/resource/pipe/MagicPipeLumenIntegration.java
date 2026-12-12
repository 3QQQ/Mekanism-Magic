package com.example.mekanismmagic.integration.common.resource.pipe;

import com.example.mekanismmagic.integration.ModCompatibility;
import com.example.mekanismmagic.integration.common.network.MagicPipeResourceHooks;
import mekanism.common.util.text.TextUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/** Independent fourteen-type ledgers. Registration is retained even when Astral is temporarily absent. */
public final class MagicPipeLumenIntegration {
    private static boolean registered;
    private MagicPipeLumenIntegration() { }
    public static synchronized void register() {
        if (registered) return;
        MagicPipeResourceHooks.register("lumen", MagicPipeLumenTransmitter::new, MagicPipeLumenChannel::new);
        MagicPipeResourceHooks.registerTooltip((tier, tooltip) -> {
            if (!ModCompatibility.astralSorceryIntegrationEnabled()) return;
            tooltip.add(Component.translatable("tooltip.mekanism_magic.magic_source_pipe.lumen_capacity",
                    TextUtils.format(tier.capacity())).withStyle(ChatFormatting.AQUA));
            tooltip.add(Component.translatable("tooltip.mekanism_magic.magic_source_pipe.lumen_rate",
                    TextUtils.format(tier.pullRate())).withStyle(ChatFormatting.DARK_GRAY));
        });
        registered = true;
    }
}
