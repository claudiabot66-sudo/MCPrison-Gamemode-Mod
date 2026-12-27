package com.mcprison.block;

import com.mojang.serialization.MapCodec;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Toilet, sink and washing machine: plumbing that faces into the room and makes a noise when used. */
public class PrisonFixtureBlock extends HorizontalDirectionalBlock {
	/** Shapes are given for a block facing north. */
	public static final VoxelShape TOILET_SHAPE = Shapes.or(box(3, 0, 1, 13, 9, 13), box(3, 9, 12, 13, 16, 16));
	public static final VoxelShape SINK_SHAPE = box(2, 8, 4, 14, 16, 16);

	private final Map<Direction, VoxelShape> shapes;
	private final SoundEvent useSound;

	public PrisonFixtureBlock(Properties properties, VoxelShape northShape, SoundEvent useSound) {
		super(properties);
		this.shapes = rotations(northShape);
		this.useSound = useSound;
		this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
	}

	static Map<Direction, VoxelShape> rotations(VoxelShape north) {
		Map<Direction, VoxelShape> result = new EnumMap<>(Direction.class);
		VoxelShape shape = north;
		Direction direction = Direction.NORTH;
		for (int i = 0; i < 4; i++) {
			result.put(direction, shape);
			VoxelShape[] turned = {Shapes.empty()};
			shape.forAllBoxes((x1, y1, z1, x2, y2, z2) ->
					turned[0] = Shapes.or(turned[0], Shapes.box(1 - z2, y1, x1, 1 - z1, y2, x2)));
			shape = turned[0];
			direction = direction.getClockWise();
		}
		return result;
	}

	@Override
	protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
		return simpleCodec(p -> new PrisonFixtureBlock(p, this.shapes.get(Direction.NORTH), this.useSound));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return this.shapes.get(state.getValue(FACING));
	}

	/** Mobs walk around it instead of trying to walk through. */
	@Override
	protected boolean isPathfindable(BlockState state, PathComputationType type) {
		return false;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		level.playSound(player, pos, this.useSound, SoundSource.BLOCKS, 0.7F, 0.9F + level.random.nextFloat() * 0.2F);
		return InteractionResult.sidedSuccess(level.isClientSide);
	}
}
