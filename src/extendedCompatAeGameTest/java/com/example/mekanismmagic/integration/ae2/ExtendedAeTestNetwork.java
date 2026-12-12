package com.example.mekanismmagic.integration.ae2;

import appeng.api.AECapabilities;
import appeng.api.config.Actionable;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IInWorldGridNodeHost;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.storage.MEStorage;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.core.definitions.AEBlocks;
import com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity;
import com.example.mekanismmagic.integration.common.network.MachineAeResourceHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/** Real three-node network shared by the isolated extended-integration AE acceptance tests. */
final class ExtendedAeTestNetwork {
    static final BlockPos MACHINE = new BlockPos(1, 1, 2);
    static final BlockPos ENERGY = new BlockPos(2, 1, 2);
    static final BlockPos DRIVE = new BlockPos(2, 2, 2);

    private final GameTestHelper helper;

    private ExtendedAeTestNetwork(GameTestHelper helper) {
        this.helper = helper;
    }

    static ExtendedAeTestNetwork place(GameTestHelper helper, Block block,
                                       boolean powered, ItemStack... cells) {
        helper.setBlock(MACHINE, block);
        if (powered) helper.setBlock(ENERGY, AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.setBlock(DRIVE, AEBlocks.DRIVE.block());
        ExtendedAeTestNetwork network = new ExtendedAeTestNetwork(helper);
        for (int slot = 0; slot < cells.length; slot++) {
            helper.assertTrue(network.drive().getInternalInventory()
                            .insertItem(slot, cells[slot], false).isEmpty(),
                    "Physical ME drive rejected a test cell");
        }
        return network;
    }

    NativeMagicMachineBlockEntity machine() {
        return helper.getBlockEntity(MACHINE);
    }

    DriveBlockEntity drive() {
        return helper.getBlockEntity(DRIVE);
    }

    MEStorage storage() {
        return drive().getMainNode().getGrid().getStorageService().getInventory();
    }

    long stored(AEKey key) {
        return storage().getAvailableStacks().get(key);
    }

    void ready(AEKey... keys) {
        IInWorldGridNodeHost host = helper.getLevel().getCapability(
                AECapabilities.IN_WORLD_GRID_NODE_HOST,
                helper.absolutePos(MACHINE), (Void) null);
        IGridNode node = host == null ? null : host.getGridNode(Direction.EAST);
        helper.assertTrue(node != null && node.isActive() && drive().isPowered()
                        && node.getGrid() == drive().getMainNode().getGrid(),
                "Waiting for the machine to join its directly connected powered ME drive");
        for (AEKey key : keys) {
            helper.assertTrue(key != null && storage().insert(key, 1,
                            Actionable.SIMULATE, IActionSource.empty()) == 1,
                    "Waiting for the installed ME cell to accept " + key);
        }
    }

    void assertSingleNode() {
        helper.assertTrue(drive().getMainNode().getGrid().size() == 3,
                "Expected exactly one machine node, one energy cell and one drive");
    }

    void supplyOff() {
        if (MachineAeResourceHooks.isEnabled(machine())) {
            helper.assertTrue(MachineAeResourceHooks.toggleSupply(machine()),
                    "Could not disable AE input supply");
        }
        helper.assertTrue(!MachineAeResourceHooks.isEnabled(machine()),
                "AE input supply did not remain disabled");
    }

    void setOutputEnabled(boolean enabled) {
        if (MachineAeResourceHooks.controls(machine()).outputMaster() != enabled) {
            helper.assertTrue(MachineAeResourceHooks.toggleFunction(machine(),
                            MachineAeResourceHooks.OUTPUT_MASTER_BUTTON_ID),
                    "Could not change the machine's AE output master switch");
        }
        helper.assertTrue(MachineAeResourceHooks.controls(machine()).outputMaster() == enabled,
                "AE output master switch did not retain its requested value");
    }

    void install(ItemStack cell) {
        helper.assertTrue(drive().getInternalInventory().insertItem(0, cell, false).isEmpty(),
                "Physical ME drive rejected its replacement cell");
    }

    ItemStack removeDisk() {
        ItemStack cell = drive().getInternalInventory().extractItem(0, 1, false);
        helper.assertTrue(!cell.isEmpty(), "Physical ME drive did not return its storage cell");
        return cell;
    }
}
