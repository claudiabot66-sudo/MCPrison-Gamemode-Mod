package com.mcprison.worldgen;

import com.mcprison.prison.PrisonCell;
import com.mcprison.prison.PrisonGenerator;
import com.mcprison.prison.PrisonLayout;
import com.mcprison.prison.PrisonRoom;
import com.mcprison.prison.RoomType;
import com.mcprison.registry.ModBlocks;
import com.mcprison.registry.ModItems;
import com.mcprison.worldgen.plan.BlockGrid;
import com.mcprison.worldgen.plan.Box;
import com.mcprison.worldgen.plan.Pos;
import com.mcprison.worldgen.plan.PrisonPlan;
import com.mcprison.worldgen.plan.PrisonPlanner;
import com.mcprison.worldgen.plan.RoomKind;
import com.mcprison.worldgen.plan.Tool;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Builds the prison that {@link PrisonPlanner} draws up for a seed. */
public class ProceduralPrisonGenerator implements PrisonGenerator {
	private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
	/** How far past the cleared land a tree that lost its trunk can still have leaves. */
	private static final int LEAF_REACH = 4;

	@Override
	public PrisonLayout generate(ServerLevel level, BlockPos origin, long seed) {
		PrisonPlan plan = PrisonPlanner.plan(seed);
		BlockPos corner = cornerFor(plan, origin);
		placeBlocks(level, plan.blocks(), corner);
		witherCutTrees(level, plan.blocks(), corner);
		hideTools(level, plan, corner);
		return describe(plan, origin, corner);
	}

	/** World position of the plan's 0,0,0, with the plan centred on the origin and its ground level with the grass. */
	private static BlockPos cornerFor(PrisonPlan plan, BlockPos origin) {
		return origin.offset(-plan.blocks().width / 2, -plan.surfaceY() - 1, -plan.blocks().depth / 2);
	}

	public static BlockState[] parsePalette(HolderLookup<Block> blocks, List<String> palette) {
		BlockState[] states = new BlockState[palette.size()];
		for (int i = 0; i < states.length; i++) {
			try {
				states[i] = BlockStateParser.parseForBlock(blocks, palette.get(i), false).blockState();
			} catch (CommandSyntaxException e) {
				throw new IllegalStateException("Prison plan uses an unknown block state: " + palette.get(i), e);
			}
		}
		return states;
	}

	private static void placeBlocks(ServerLevel level, BlockGrid grid, BlockPos corner) {
		BlockState[] states = parsePalette(level.holderLookup(Registries.BLOCK), grid.palette());
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		List<BlockPos> joined = new ArrayList<>();
		for (int x = 0; x < grid.width; x++) {
			for (int z = 0; z < grid.depth; z++) {
				clearAbove(level, corner.offset(x, grid.height, z));
				// Top down, so that nothing above a cleared block is left hanging for a moment.
				for (int y = grid.height - 1; y >= 0; y--) {
					BlockState state = states[grid.paletteIndex(x, y, z)];
					pos.setWithOffset(corner, x, y, z);
					if (level.getBlockState(pos) != state) {
						level.setBlock(pos, state, QUIET);
					}
					if (state.getBlock() instanceof CrossCollisionBlock || state.getBlock() instanceof WallBlock) {
						joined.add(pos.immutable());
					}
				}
			}
		}
		// Bars, fences and walls can only connect once their neighbours exist.
		for (BlockPos p : joined) {
			level.setBlock(p, Block.updateFromNeighbourShapes(level.getBlockState(p), level, p), QUIET);
		}
	}

	private static void clearAbove(ServerLevel level, BlockPos from) {
		int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, from.getX(), from.getZ());
		for (int y = top - 1; y >= from.getY(); y--) {
			level.setBlock(from.atY(y), Blocks.AIR.defaultBlockState(), QUIET);
		}
	}

	/** Leaves around the cleared land look for their trunk again and decay if it is gone. */
	private static void witherCutTrees(ServerLevel level, BlockGrid grid, BlockPos corner) {
		int maxX = corner.getX() + grid.width - 1;
		int maxZ = corner.getZ() + grid.depth - 1;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = corner.getX() - LEAF_REACH; x <= maxX + LEAF_REACH; x++) {
			for (int z = corner.getZ() - LEAF_REACH; z <= maxZ + LEAF_REACH; z++) {
				if (x >= corner.getX() && x <= maxX && z >= corner.getZ() && z <= maxZ) {
					continue;
				}
				int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
				for (int y = corner.getY(); y < top; y++) {
					BlockState state = level.getBlockState(pos.set(x, y, z));
					if (state.is(BlockTags.LEAVES)) {
						level.scheduleTick(pos.immutable(), state.getBlock(), 1);
					}
				}
			}
		}
	}

	private static void hideTools(ServerLevel level, PrisonPlan plan, BlockPos corner) {
		for (PrisonPlan.ToolSpot spot : plan.toolSpots()) {
			if (level.getBlockEntity(at(corner, spot.container())) instanceof Container container) {
				int slot = Math.floorMod(plan.seed() + spot.tool().ordinal(), container.getContainerSize());
				container.setItem(slot, new ItemStack(item(spot.tool())));
			}
		}
	}

	private static Item item(Tool tool) {
		return switch (tool) {
			case SPOON -> ModItems.SPOON;
			case MAKESHIFT_PICKAXE -> ModItems.MAKESHIFT_PICKAXE;
			case SCREWDRIVER -> ModItems.SCREWDRIVER;
			case WIRE_CUTTERS -> ModItems.WIRE_CUTTERS;
			case FILE -> ModItems.FILE;
			case GUARD_KEYCARD -> ModItems.GUARD_KEYCARD;
		};
	}

	// ---- The layout the rest of the mod works from ----

	private static PrisonLayout describe(PrisonPlan plan, BlockPos origin, BlockPos corner) {
		List<PrisonRoom> rooms = new ArrayList<>();
		for (PrisonPlan.Room room : plan.rooms()) {
			// Cells are listed on their own, and nobody can walk up to a tower cabin.
			if (room.kind() != RoomKind.CELL && room.kind() != RoomKind.TOWER) {
				rooms.add(new PrisonRoom(type(room.kind()), box(corner, room.interior()), positions(corner, room.spots())));
			}
		}
		List<PrisonCell> cells = new ArrayList<>();
		for (PrisonPlan.Cell cell : plan.cells()) {
			cells.add(new PrisonCell(cells.size(), box(corner, plan.rooms().get(cell.room()).interior()),
					at(corner, cell.bed()), at(corner, cell.spawn()), yaw(cell), at(corner, cell.door())));
		}
		List<BlockPos> securityDoors = plan.doors().stream()
				.filter(door -> door.type() == PrisonPlan.Door.Type.SECURITY).map(door -> at(corner, door.pos())).toList();
		List<List<BlockPos>> patrols = plan.patrols().stream().map(patrol -> positions(corner, patrol.points())).toList();
		return new PrisonLayout(plan.seed(), origin, box(corner, plan.walls()), List.copyOf(rooms), List.copyOf(cells),
				securityDoors, patrols, find(plan.blocks(), corner, "mcprison:alarm"),
				find(plan.blocks(), corner, "mcprison:searchlight"));
	}

	private static RoomType type(RoomKind kind) {
		return switch (kind) {
			case CORRIDOR -> RoomType.CORRIDOR;
			case CELL_BLOCK, CELL -> RoomType.CELL_BLOCK;
			case CAFETERIA -> RoomType.CAFETERIA;
			case KITCHEN -> RoomType.KITCHEN;
			case YARD -> RoomType.YARD;
			case SHOWERS -> RoomType.SHOWERS;
			case WORKSHOP -> RoomType.WORKSHOP;
			case LAUNDRY -> RoomType.STORAGE;
			case LIBRARY -> RoomType.LIBRARY;
			case INFIRMARY -> RoomType.INFIRMARY;
			case GUARD_ROOM -> RoomType.GUARD_ROOM;
			case WARDEN_OFFICE, TOWER -> RoomType.SECURITY;
			case RECEPTION -> RoomType.GATE;
			case VENT -> RoomType.VENT;
			case GROUNDS -> RoomType.PERIMETER;
		};
	}

	private static float yaw(PrisonPlan.Cell cell) {
		return switch (cell.toDoor()) {
			case SOUTH -> 0.0F;
			case WEST -> 90.0F;
			case NORTH -> 180.0F;
			case EAST -> -90.0F;
		};
	}

	private static List<BlockPos> find(BlockGrid grid, BlockPos corner, String id) {
		List<BlockPos> found = new ArrayList<>();
		for (int y = 0; y < grid.height; y++) {
			for (int z = 0; z < grid.depth; z++) {
				for (int x = 0; x < grid.width; x++) {
					if (grid.get(x, y, z).startsWith(id)) {
						found.add(corner.offset(x, y, z));
					}
				}
			}
		}
		return List.copyOf(found);
	}

	private static List<BlockPos> positions(BlockPos corner, List<Pos> positions) {
		return positions.stream().map(p -> at(corner, p)).toList();
	}

	private static BlockPos at(BlockPos corner, Pos p) {
		return corner.offset(p.x(), p.y(), p.z());
	}

	private static BoundingBox box(BlockPos corner, Box b) {
		return new BoundingBox(corner.getX() + b.x0(), corner.getY() + b.y0(), corner.getZ() + b.z0(),
				corner.getX() + b.x1(), corner.getY() + b.y1(), corner.getZ() + b.z1());
	}
}
