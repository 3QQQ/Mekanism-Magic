package com.example.mekanismmagic.integration.universal;

import mekanism.common.upgrade.IUpgradeData;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/** Native energy, upgrades, and AE settings plus the logical lane state. */
record UniversalFactoryUpgradeData(IUpgradeData mekanismData, UniversalFactoryBlockEntity.FactoryState state,
                                   @Nullable Component customName)
        implements IUpgradeData { }
