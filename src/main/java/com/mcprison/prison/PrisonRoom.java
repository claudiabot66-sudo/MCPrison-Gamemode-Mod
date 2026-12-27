package com.mcprison.prison;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * @param bounds the walkable inside of the room, inclusive, without its walls
 * @param spots  open floor positions (feet level) where mobs can stand, at least one
 */
public record PrisonRoom(RoomType type, BoundingBox bounds, List<BlockPos> spots) {
	public static final Codec<PrisonRoom> CODEC = RecordCodecBuilder.create(i -> i.group(
			RoomType.CODEC.fieldOf("type").forGetter(PrisonRoom::type),
			BoundingBox.CODEC.fieldOf("bounds").forGetter(PrisonRoom::bounds),
			BlockPos.CODEC.listOf().fieldOf("spots").forGetter(PrisonRoom::spots)
	).apply(i, PrisonRoom::new));
}
