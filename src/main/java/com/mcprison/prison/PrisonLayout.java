package com.mcprison.prison;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Everything the game and the mobs need to know about a generated prison. Saved with the world.
 *
 * @param bounds        the whole prison, outer wall included. Leaving it sideways is what counts as getting out.
 * @param cells         the first {@link #PLAYER_CELLS} are kept for players, the rest house prisoner mobs
 * @param securityDoors lower halves of the keycard doors
 * @param patrols       guard routes, each a loop of reachable floor positions; one guard per route
 * @param alarms        alarm blocks, lit in a lockdown
 * @param searchlights  searchlight blocks, lit at night
 */
public record PrisonLayout(long seed, BlockPos origin, BoundingBox bounds, List<PrisonRoom> rooms, List<PrisonCell> cells,
		List<BlockPos> securityDoors, List<List<BlockPos>> patrols, List<BlockPos> alarms, List<BlockPos> searchlights) {
	public static final int PLAYER_CELLS = 2;

	public static final Codec<PrisonLayout> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.LONG.fieldOf("seed").forGetter(PrisonLayout::seed),
			BlockPos.CODEC.fieldOf("origin").forGetter(PrisonLayout::origin),
			BoundingBox.CODEC.fieldOf("bounds").forGetter(PrisonLayout::bounds),
			PrisonRoom.CODEC.listOf().fieldOf("rooms").forGetter(PrisonLayout::rooms),
			PrisonCell.CODEC.listOf().fieldOf("cells").forGetter(PrisonLayout::cells),
			BlockPos.CODEC.listOf().fieldOf("security_doors").forGetter(PrisonLayout::securityDoors),
			BlockPos.CODEC.listOf().listOf().fieldOf("patrols").forGetter(PrisonLayout::patrols),
			BlockPos.CODEC.listOf().fieldOf("alarms").forGetter(PrisonLayout::alarms),
			BlockPos.CODEC.listOf().fieldOf("searchlights").forGetter(PrisonLayout::searchlights)
	).apply(i, PrisonLayout::new));

	public List<PrisonRoom> rooms(RoomType type) {
		return this.rooms.stream().filter(room -> room.type() == type).toList();
	}

	/** The smallest room containing the position, or null. */
	public PrisonRoom roomAt(BlockPos pos) {
		PrisonRoom best = null;
		for (PrisonRoom room : this.rooms) {
			if (room.bounds().isInside(pos) && (best == null || volume(room.bounds()) < volume(best.bounds()))) {
				best = room;
			}
		}
		return best;
	}

	public PrisonCell cellAt(BlockPos pos) {
		for (PrisonCell cell : this.cells) {
			if (cell.bounds().isInside(pos)) {
				return cell;
			}
		}
		return null;
	}

	/** True inside the outer wall at any height, so tunnels under the prison count as inside. */
	public boolean inFootprint(BlockPos pos) {
		return pos.getX() >= this.bounds.minX() && pos.getX() <= this.bounds.maxX()
				&& pos.getZ() >= this.bounds.minZ() && pos.getZ() <= this.bounds.maxZ();
	}

	/** Horizontal distance to the outer wall, 0 inside it. */
	public int distanceOutside(BlockPos pos) {
		int dx = Math.max(0, Math.max(this.bounds.minX() - pos.getX(), pos.getX() - this.bounds.maxX()));
		int dz = Math.max(0, Math.max(this.bounds.minZ() - pos.getZ(), pos.getZ() - this.bounds.maxZ()));
		return Math.max(dx, dz);
	}

	private static long volume(BoundingBox box) {
		return (long) box.getXSpan() * box.getYSpan() * box.getZSpan();
	}
}
