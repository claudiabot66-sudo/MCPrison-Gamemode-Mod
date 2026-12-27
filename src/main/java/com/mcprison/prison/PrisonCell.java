package com.mcprison.prison;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * @param bounds   the inside of the cell, inclusive, without walls or the door block
 * @param bed      the head half of the bed
 * @param spawn    open floor position (feet level) where the occupant appears
 * @param spawnYaw the way the occupant faces there
 * @param door     the lower half of the cell door
 */
public record PrisonCell(int id, BoundingBox bounds, BlockPos bed, BlockPos spawn, float spawnYaw, BlockPos door) {
	public static final Codec<PrisonCell> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(PrisonCell::id),
			BoundingBox.CODEC.fieldOf("bounds").forGetter(PrisonCell::bounds),
			BlockPos.CODEC.fieldOf("bed").forGetter(PrisonCell::bed),
			BlockPos.CODEC.fieldOf("spawn").forGetter(PrisonCell::spawn),
			Codec.FLOAT.fieldOf("spawn_yaw").forGetter(PrisonCell::spawnYaw),
			BlockPos.CODEC.fieldOf("door").forGetter(PrisonCell::door)
	).apply(i, PrisonCell::new));
}
