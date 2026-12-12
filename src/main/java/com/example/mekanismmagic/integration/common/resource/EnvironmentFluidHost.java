package com.example.mekanismmagic.integration.common.resource;

import mekanism.api.fluid.IExtendedFluidTank;

import java.util.List;

/** Declares the host's existing environment reserves; querying support must not inspect the world. */
public interface EnvironmentFluidHost {
    /** Live tank references, with no second balance or recipe-input substitution. */
    List<? extends IExtendedFluidTank> getEnvironmentFluidTanks();
}
