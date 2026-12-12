package com.example.mekanismmagic.integration.ae2.mohist;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Physical bearings are visible as construction markers until a controller fits its shell. */
final class MohistBearingBlock extends Block {
    static final BooleanProperty FITTED = BooleanProperty.create("fitted");
    private static final VoxelShape ARC = box(3, 4, 3, 13, 12, 13);
    private static final VoxelShape AXIS = box(2, 0, 2, 14, 16, 14);
    private static final MapCodec<MohistBearingBlock> ARC_CODEC = simpleCodec(properties -> new MohistBearingBlock(properties, false));
    private static final MapCodec<MohistBearingBlock> AXIS_CODEC = simpleCodec(properties -> new MohistBearingBlock(properties, true));
    private final boolean axis;

    MohistBearingBlock(Properties properties, boolean axis) {
        super(properties);
        this.axis = axis;
        registerDefaultState(defaultBlockState().setValue(FITTED, false));
    }

    @Override protected MapCodec<MohistBearingBlock> codec() { return axis ? AXIS_CODEC : ARC_CODEC; }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FITTED);
    }

    @Override protected RenderShape getRenderShape(BlockState state) {
        return state.getValue(FITTED) ? RenderShape.INVISIBLE : RenderShape.MODEL;
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return axis ? AXIS : ARC;
    }

    @Override protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(FITTED) ? Shapes.empty() : getShape(state, level, pos, context);
    }

    @Override protected void onPlace(BlockState state, net.minecraft.world.level.Level level, BlockPos pos, BlockState previous, boolean moving) {
        super.onPlace(state, level, pos, previous, moving);
        if (level instanceof ServerLevel server && !previous.is(this)) server.scheduleTick(pos, this, 2 + (pos.hashCode() & 15));
    }

    static int checkDelay(BlockPos pos) { return 200 + (pos.hashCode() & 63); }

    @Override protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        boolean attached = MohistStructure.hasFormedController(level, pos, axis ? MohistStructure.Part.AXIS : MohistStructure.Part.ARC, null);
        if (attached != state.getValue(FITTED)) {
            level.setBlock(pos, state.setValue(FITTED, attached), Block.UPDATE_CLIENTS);
        }
        if (attached) level.scheduleTick(pos, this, checkDelay(pos));
    }
}
