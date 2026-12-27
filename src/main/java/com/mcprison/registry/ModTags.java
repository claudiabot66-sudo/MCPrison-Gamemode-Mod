package com.mcprison.registry;

import com.mcprison.MCPrison;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

public final class ModTags {
	/** Blocks that follow the prison tool rules wherever they are placed. */
	public static final TagKey<Block> PRISON_BLOCKS = block("prison_blocks");
	public static final TagKey<Block> NEEDS_SPOON = block("needs_spoon");
	public static final TagKey<Block> NEEDS_MAKESHIFT_PICKAXE = block("needs_makeshift_pickaxe");
	public static final TagKey<Block> NEEDS_SCREWDRIVER = block("needs_screwdriver");
	public static final TagKey<Block> NEEDS_WIRE_CUTTERS = block("needs_wire_cutters");
	public static final TagKey<Block> NEEDS_FILE = block("needs_file");
	/** Waist-high furniture that prisoners and guards walk around instead of climbing over. */
	public static final TagKey<Block> NOT_CLIMBED = block("not_climbed");
	/** Items guards confiscate, and arrest a player for holding. */
	public static final TagKey<Item> CONTRABAND = TagKey.create(Registries.ITEM, MCPrison.id("contraband"));

	private ModTags() {
	}

	private static TagKey<Block> block(String name) {
		return TagKey.create(Registries.BLOCK, MCPrison.id(name));
	}
}
