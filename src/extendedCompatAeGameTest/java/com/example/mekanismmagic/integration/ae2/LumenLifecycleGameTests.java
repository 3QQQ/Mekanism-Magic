package com.example.mekanismmagic.integration.ae2;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import com.example.mekanismmagic.MekanismMagic;
import com.example.mekanismmagic.integration.ae2.storage.MagicResourceKeys;
import com.example.mekanismmagic.integration.ae2.storage.MagicStorageCells;
import com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedMachineBlockEntity;
import com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedMachineKind;
import com.example.mekanismmagic.integration.astralsorcery.AstralAdvancedRegistries;
import com.example.mekanismmagic.integration.common.network.MachineAeResourceHooks;
import com.example.mekanismmagic.integration.common.resource.LumenResourceHost;
import com.example.mekanismmagic.integration.common.resource.LumenResources;
import mekanism.api.Action;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Registration must not turn a feature/liveness query into another block-entity creation. */
@GameTestHolder(MekanismMagic.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LumenLifecycleGameTests {
    private static final BlockPos POSITION = new BlockPos(1, 1, 2);
    private static final String MARKER = "lumen_lifecycle_pending_marker";
    private static final int STORED_POINTS = 1_987;
    private LumenLifecycleGameTests() { }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft", timeoutTicks = 1_400)
    public static void allFourteenMachinesRegisterOnceWithMekEAndEmptyAltarsNeverWithdrawLumen(GameTestHelper helper) {
        requireRuntime(helper);
        var key = MagicResourceKeys.key(LumenResources.IDS.getFirst());
        helper.assertTrue(key != null, "Canonical lumen key is missing");
        ExtendedAeTestNetwork[] current = {null};
        var sequence = helper.startSequence();
        for (var kind : AstralAdvancedMachineKind.values()) {
            sequence.thenExecute(() -> {
                var old = current[0] == null ? null : (AstralAdvancedMachineBlockEntity) current[0].machine();
                helper.setBlock(ExtendedAeTestNetwork.MACHINE, Blocks.AIR);
                helper.setBlock(ExtendedAeTestNetwork.DRIVE, Blocks.AIR);
                helper.setBlock(ExtendedAeTestNetwork.ENERGY, Blocks.AIR);
                if (old != null) helper.assertTrue(old.isRemoved() && !old.live(),
                        "Replacing a workstation left its old instance live: " + old.kind());
                current[0] = ExtendedAeTestNetwork.place(helper, AstralAdvancedRegistries.block(kind).get(), true,
                        new ItemStack(MagicStorageCells.CELLS.get(1).get()));
                var machine = (AstralAdvancedMachineBlockEntity) current[0].machine();
                machine.setControlType(RedstoneControl.HIGH);
                machine.getNativeEnergyContainer().setEnergy(0);
                current[0].supplyOff();
                assertStaticSupport(helper, machine, kind);
                helper.assertTrue(machine.kind() == kind && machine.live(),
                        "Fresh world placement did not register the exact workstation: " + kind);
            }).thenWaitUntil(() -> current[0].ready(key)).thenExecute(() -> {
                var machine = (AstralAdvancedMachineBlockEntity) current[0].machine();
                current[0].assertSingleNode();
                if (kind.family == AstralAdvancedMachineKind.Family.ALTAR) {
                    helper.assertTrue((MachineAeResourceHooks.inputSupportMask(machine) & MachineAeResourceHooks.LUMEN) != 0,
                            "An empty altar lost its stable lumen input feature: " + kind);
                    helper.assertTrue(current[0].storage().insert(key, STORED_POINTS, Actionable.MODULATE,
                                    IActionSource.empty()) == STORED_POINTS,
                            "Physical magic disk rejected lumen fixture for " + kind);
                    helper.assertTrue(MachineAeResourceHooks.toggleSupply(machine), "Could not enable altar supply master");
                    if (!MachineAeResourceHooks.isInputEnabled(machine, MachineAeResourceHooks.LUMEN)) {
                        helper.assertTrue(MachineAeResourceHooks.toggleFunction(machine,
                                        MachineAeResourceHooks.buttonIdForInput(MachineAeResourceHooks.LUMEN)),
                                "Could not enable the altar's lumen child setting");
                    }
                    helper.assertTrue(MachineAeResourceHooks.isInputEnabled(machine, MachineAeResourceHooks.LUMEN),
                            "Stable lumen input preference remained unavailable for empty altar");
                    for (var id : LumenResources.IDS) helper.assertTrue(!machine.canInputLumen(id, null),
                            "Empty altar advertised actual acceptance without a recipe: " + id);
                }
            }).thenIdle(25).thenExecute(() -> {
                var machine = (AstralAdvancedMachineBlockEntity) current[0].machine();
                current[0].assertSingleNode();
                helper.assertTrue(machine.kind() == kind && machine.live(), "Placed machine changed identity: " + kind);
                if (kind.family == AstralAdvancedMachineKind.Family.ALTAR) {
                    helper.assertTrue(current[0].stored(key) == STORED_POINTS,
                            "Static lumen feature bypassed the empty altar's actual recipe acceptance: " + kind);
                    for (var id : LumenResources.IDS) helper.assertTrue(machine.getStoredLumen(id) == 0,
                            "Empty altar received a lumen bank without a matching recipe: " + id);
                }
            });
        }
        sequence.thenSucceed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void livenessNeverRegistersDetachedRemovedReplacedOrUnloadedInstances(GameTestHelper helper) {
        requireRuntime(helper);
        var level = helper.getLevel();
        BlockPos absolute = helper.absolutePos(POSITION);
        LevelChunk chunk = level.getChunkAt(absolute);
        int farChunkX = 1_700_000 + (absolute.getX() >> 4);
        int farChunkZ = -1_700_000 + (absolute.getZ() >> 4);
        BlockPos unloaded = new BlockPos(farChunkX << 4, absolute.getY(), farChunkZ << 4);
        helper.assertTrue(level.getChunkSource().getChunkNow(farChunkX, farChunkZ) == null,
                "Expected an actually unloaded distant chunk, without requesting it");
        for (var kind : AstralAdvancedMachineKind.values()) {
            helper.setBlock(POSITION, AstralAdvancedRegistries.block(kind).get());
            AstralAdvancedMachineBlockEntity registered = helper.getBlockEntity(POSITION);
            helper.assertTrue(registered.live() && chunk.getBlockEntities().get(absolute) == registered,
                    "Registered identity check rejected " + kind);

            var detached = new AstralAdvancedMachineBlockEntity(absolute, registered.getBlockState());
            detached.setLevel(level);
            helper.assertTrue(!detached.live() && chunk.getBlockEntities().get(absolute) == registered,
                    "Detached instance became live or replaced an existing instance: " + kind);
            // This is the real third-party lifecycle hook, before inserting this detached instance in the chunk.
            MachineAeResourceHooks.beforeExternalNodeCreate(detached, false);
            helper.assertTrue(chunk.getBlockEntities().get(absolute) == registered && !detached.live(),
                    "Pre-registration MekE feature query mutated the chunk's entity map: " + kind);
            assertStaticSupport(helper, detached, kind);
            detached.setRemoved();

            var far = new AstralAdvancedMachineBlockEntity(unloaded, registered.getBlockState());
            far.setLevel(level);
            helper.assertTrue(!far.live(), "Unloaded workstation incorrectly became live: " + kind);
            helper.assertTrue(level.getChunkSource().getChunkNow(farChunkX, farChunkZ) == null,
                    "A liveness check force-loaded an absent chunk: " + kind);
            far.setRemoved();

            var replacement = new AstralAdvancedMachineBlockEntity(absolute, registered.getBlockState());
            chunk.addAndRegisterBlockEntity(replacement);
            helper.assertTrue(registered.isRemoved() && !registered.live() && replacement.live()
                            && chunk.getBlockEntities().get(absolute) == replacement,
                    "Replacing the block entity did not retire its previous identity: " + kind);
            replacement.setRemoved();
            helper.assertTrue(!replacement.live(), "Removed workstation remained live: " + kind);
            helper.setBlock(POSITION, Blocks.AIR);
            helper.assertTrue(!chunk.getBlockEntities().containsKey(absolute),
                    "Normal block removal left an entity registered: " + kind);
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void livenessLeavesPendingSaveNbtUntouchedUntilExplicitNativeRestoration(GameTestHelper helper) {
        requireRuntime(helper);
        var level = helper.getLevel();
        BlockPos absolute = helper.absolutePos(POSITION);
        LevelChunk chunk = level.getChunkAt(absolute);
        for (var kind : AstralAdvancedMachineKind.values()) {
            if (kind.family != AstralAdvancedMachineKind.Family.ALTAR) continue;
            helper.setBlock(POSITION, AstralAdvancedRegistries.block(kind).get());
            AstralAdvancedMachineBlockEntity original = helper.getBlockEntity(POSITION);
            var process = original.process().copy();
            process.putString(MARKER, kind.id);
            original.state(process);
            var saved = original.saveWithFullMetadata(level.registryAccess());
            var expected = saved.copy();
            chunk.removeBlockEntity(absolute);
            chunk.setBlockEntityNbt(saved);
            helper.assertTrue(!chunk.getBlockEntities().containsKey(absolute)
                            && chunk.getBlockEntityNbt(absolute) == saved,
                    "Pending-NBT fixture was not kept separate from the live map");

            var detached = new AstralAdvancedMachineBlockEntity(absolute, original.getBlockState());
            detached.setLevel(level);
            for (int attempt = 0; attempt < 3; attempt++) {
                helper.assertTrue(!detached.live(), "Liveness promoted pending NBT into a live instance: " + kind);
                MachineAeResourceHooks.beforeExternalNodeCreate(detached, false);
                helper.assertTrue(chunk.getBlockEntityNbt(absolute) == saved
                                && expected.equals(chunk.getBlockEntityNbt(absolute))
                                && !chunk.getBlockEntities().containsKey(absolute),
                        "Read-only lifecycle query consumed, changed or promoted pending SAVE_NBT: " + kind);
            }
            detached.setRemoved();
            var restored = chunk.getBlockEntity(absolute, LevelChunk.EntityCreationType.IMMEDIATE);
            helper.assertTrue(restored instanceof AstralAdvancedMachineBlockEntity machine
                            && machine.kind() == kind && machine.live()
                            && kind.id.equals(machine.process().getString(MARKER))
                            && chunk.getBlockEntities().get(absolute) == machine
                            && chunk.getBlockEntityNbt(absolute) == null,
                    "Explicit native pending-NBT restoration did not restore the saved altar once: " + kind);
            helper.setBlock(POSITION, Blocks.AIR);
        }
        helper.succeed();
    }

    @GameTest(template = "igloo/top", templateNamespace = "minecraft")
    public static void lumenFeatureMasksReadOnlyStaticSupportAndDefaultToFalse(GameTestHelper helper) {
        requireRuntime(helper);
        var defaults = new FeatureProbe();
        helper.assertTrue(!defaults.supportsLumenInput() && !defaults.supportsLumenOutput(),
                "A host without explicit lumen feature declarations must default to false");
        helper.assertTrue(Ae2LumenNetworkAccess.INSTANCE.inputMask(defaults) == 0
                        && Ae2LumenNetworkAccess.INSTANCE.outputMask(defaults) == 0
                        && Ae2LumenNetworkAccess.INSTANCE.mask(defaults) == 0,
                "Default host advertised undeclared lumen features");
        for (boolean input : new boolean[]{false, true}) for (boolean output : new boolean[]{false, true}) {
            var declared = new FeatureProbe() {
                @Override public boolean supportsLumenInput() { return input; }
                @Override public boolean supportsLumenOutput() { return output; }
            };
            helper.assertTrue(Ae2LumenNetworkAccess.INSTANCE.inputMask(declared) == (input ? MachineAeResourceHooks.LUMEN : 0)
                            && Ae2LumenNetworkAccess.INSTANCE.outputMask(declared) == (output ? MachineAeResourceHooks.LUMEN : 0)
                            && Ae2LumenNetworkAccess.INSTANCE.mask(declared) == (input || output ? MachineAeResourceHooks.LUMEN : 0),
                    "Feature mask was not exactly the declared static input/output capability");
        }
        for (var kind : AstralAdvancedMachineKind.values()) {
            // No world, player, inventory contents, recipe or node exists for this feature query.
            var machine = new AstralAdvancedMachineBlockEntity(BlockPos.ZERO,
                    AstralAdvancedRegistries.block(kind).get().defaultBlockState());
            assertStaticSupport(helper, machine, kind);
            helper.assertTrue(machine.getLevel() == null, "Pure feature query attached an unregistered machine to a world");
        }
        helper.succeed();
    }

    private static void requireRuntime(GameTestHelper helper) {
        for (String mod : new String[]{"ae2", "mekenergistics", "astralsorcery"}) {
            helper.assertTrue(ModList.get().isLoaded(mod),
                    "Lumen lifecycle acceptance requires the actual third-party runtime, not only its compat mixin: " + mod);
        }
    }

    private static void assertStaticSupport(GameTestHelper helper, AstralAdvancedMachineBlockEntity machine,
                                            AstralAdvancedMachineKind kind) {
        boolean input = switch (kind.family) {
            case ALTAR, ALCHEMY, CRYSTALLIZATION, TREE -> true;
            default -> false;
        };
        boolean output = kind.family == AstralAdvancedMachineKind.Family.GENERATION
                || kind.family == AstralAdvancedMachineKind.Family.ALCHEMY;
        helper.assertTrue(machine.supportsLumenInput() == input && machine.supportsLumenOutput() == output,
                "Lumen static family support changed with lifecycle/inventory: " + kind);
        helper.assertTrue(Ae2LumenNetworkAccess.INSTANCE.inputMask(machine) == (input ? MachineAeResourceHooks.LUMEN : 0)
                        && Ae2LumenNetworkAccess.INSTANCE.outputMask(machine) == (output ? MachineAeResourceHooks.LUMEN : 0),
                "Lumen feature masks did not preserve stable family capability: " + kind);
    }

    /** Deliberately throwing dynamic methods prove feature probes cannot execute the transport/recipe path. */
    private static class FeatureProbe extends BlockEntity implements LumenResourceHost {
        FeatureProbe() { super(BlockEntityType.BARREL, BlockPos.ZERO, Blocks.BARREL.defaultBlockState()); }
        private AssertionError dynamic() { return new AssertionError("Static lumen feature query touched a dynamic transport method"); }
        @Override public long getStoredLumen(ResourceLocation id) { throw dynamic(); }
        @Override public long getLumenCapacity(ResourceLocation id) { throw dynamic(); }
        @Override public long insertLumen(ResourceLocation id, long amount, Action action) { throw dynamic(); }
        @Override public long extractLumen(ResourceLocation id, long amount, Action action) { throw dynamic(); }
        @Override public boolean canInputLumen(ResourceLocation id, Direction side) { throw dynamic(); }
        @Override public boolean canOutputLumen(ResourceLocation id, Direction side) { throw dynamic(); }
    }
}
