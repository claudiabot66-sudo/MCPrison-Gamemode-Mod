package com.mcprison.registry;

import com.mcprison.MCPrison;
import com.mcprison.block.AlarmBlock;
import com.mcprison.block.CafeteriaTableBlock;
import com.mcprison.block.CellDoorBlock;
import com.mcprison.block.PrisonBarsBlock;
import com.mcprison.block.PrisonBedBlock;
import com.mcprison.block.PrisonFixtureBlock;
import com.mcprison.block.PrisonLockerBlock;
import com.mcprison.block.RazorWireBlock;
import com.mcprison.block.SearchlightBlock;
import com.mcprison.block.SecurityDoorBlock;
import com.mcprison.block.VentCoverBlock;
import java.util.function.Function;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.Shapes;

/** Break times and tools for these blocks live in {@link com.mcprison.game.BreakRules}, not in their hardness. */
public final class ModBlocks {
	public static final Block PRISON_WALL = register("prison_wall", Block::new, stone(MapColor.COLOR_LIGHT_GRAY));
	public static final Block CRACKED_PRISON_WALL = register("cracked_prison_wall", Block::new, stone(MapColor.COLOR_LIGHT_GRAY));
	public static final Block PRISON_FLOOR = register("prison_floor", Block::new, stone(MapColor.COLOR_GRAY));
	public static final Block REINFORCED_CONCRETE = register("reinforced_concrete", Block::new, stone(MapColor.STONE));
	public static final Block CELL_BARS = register("cell_bars", PrisonBarsBlock::new, metal().noOcclusion());
	public static final Block CELL_DOOR = register("cell_door", CellDoorBlock::new, door());
	public static final Block SECURITY_DOOR = register("security_door", SecurityDoorBlock::new, door());
	public static final Block VENT_COVER = register("vent_cover", VentCoverBlock::new, metal().noOcclusion());
	public static final Block PRISON_BED = register("prison_bed", PrisonBedBlock::new,
			metal().noOcclusion().pushReaction(PushReaction.BLOCK));
	public static final Block PRISON_TOILET = register("prison_toilet",
			p -> new PrisonFixtureBlock(p, PrisonFixtureBlock.TOILET_SHAPE, SoundEvents.BUCKET_EMPTY), metal().noOcclusion());
	public static final Block PRISON_SINK = register("prison_sink",
			p -> new PrisonFixtureBlock(p, PrisonFixtureBlock.SINK_SHAPE, SoundEvents.BUCKET_FILL), metal().noOcclusion());
	public static final Block CAFETERIA_TABLE = register("cafeteria_table", CafeteriaTableBlock::new, metal().noOcclusion());
	public static final Block WASHING_MACHINE = register("washing_machine",
			p -> new PrisonFixtureBlock(p, Shapes.block(), SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_INSIDE), metal());
	public static final Block PRISON_LOCKER = register("prison_locker", PrisonLockerBlock::new,
			metal().noOcclusion().pushReaction(PushReaction.BLOCK));
	public static final Block CHAIN_LINK_FENCE = register("chain_link_fence", PrisonBarsBlock::new,
			metal().sound(SoundType.CHAIN).noOcclusion());
	public static final Block RAZOR_WIRE = register("razor_wire", RazorWireBlock::new,
			metal().sound(SoundType.CHAIN).noOcclusion());
	public static final Block SEARCHLIGHT = register("searchlight", SearchlightBlock::new,
			metal().noOcclusion().lightLevel(s -> s.getValue(BlockStateProperties.LIT) ? 15 : 0));
	public static final Block ALARM = register("alarm", AlarmBlock::new,
			metal().noOcclusion().noCollission().lightLevel(s -> s.getValue(BlockStateProperties.LIT) ? 10 : 0));

	private ModBlocks() {
	}

	private static Properties stone(MapColor color) {
		return Properties.of().mapColor(color).strength(5.0F, 1200.0F).sound(SoundType.STONE).noLootTable();
	}

	private static Properties metal() {
		return Properties.of().mapColor(MapColor.METAL).strength(5.0F, 1200.0F).sound(SoundType.METAL).noLootTable();
	}

	private static Properties door() {
		return metal().noOcclusion().pushReaction(PushReaction.BLOCK);
	}

	private static <T extends Block> T register(String name, Function<Properties, T> factory, Properties properties) {
		return Registry.register(BuiltInRegistries.BLOCK, MCPrison.id(name), factory.apply(properties));
	}

	public static void init() {
	}
}
