package com.mcprison.registry;

import com.mcprison.MCPrison;
import com.mcprison.item.PrisonToolItem;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BedItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.DoubleHighBlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.level.block.Block;

public final class ModItems {
	/** Everything the mod adds, in creative tab order. */
	public static final List<Item> ALL = new ArrayList<>();

	public static final Item SPOON = register("spoon", new PrisonToolItem(tool(96), "spoon"));
	public static final Item MAKESHIFT_PICKAXE = register("makeshift_pickaxe", new PrisonToolItem(tool(64), "makeshift_pickaxe"));
	public static final Item SCREWDRIVER = register("screwdriver", new PrisonToolItem(tool(32), "screwdriver"));
	public static final Item WIRE_CUTTERS = register("wire_cutters", new PrisonToolItem(tool(32), "wire_cutters"));
	public static final Item FILE = register("file", new PrisonToolItem(tool(24), "file"));
	public static final Item GUARD_BATON = register("guard_baton",
			new PrisonToolItem(tool(120).attributes(SwordItem.createAttributes(Tiers.STONE, 3, -2.4F)), "guard_baton"));
	public static final Item GUARD_KEYCARD = register("guard_keycard", new PrisonToolItem(tool(8), "guard_keycard"));
	public static final Item PRISON_MEAL = register("prison_meal", new Item(new Item.Properties().stacksTo(1)
			.food(new FoodProperties.Builder().nutrition(8).saturationModifier(0.6F).usingConvertsTo(SPOON).build())));
	public static final Item CONTRABAND_POUCH = register("contraband_pouch",
			new BundleItem(new Item.Properties().stacksTo(1).component(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY)));

	static {
		block("prison_wall", ModBlocks.PRISON_WALL);
		block("cracked_prison_wall", ModBlocks.CRACKED_PRISON_WALL);
		block("prison_floor", ModBlocks.PRISON_FLOOR);
		block("reinforced_concrete", ModBlocks.REINFORCED_CONCRETE);
		block("cell_bars", ModBlocks.CELL_BARS);
		register("cell_door", new DoubleHighBlockItem(ModBlocks.CELL_DOOR, new Item.Properties()));
		register("security_door", new DoubleHighBlockItem(ModBlocks.SECURITY_DOOR, new Item.Properties()));
		block("vent_cover", ModBlocks.VENT_COVER);
		register("prison_bed", new BedItem(ModBlocks.PRISON_BED, new Item.Properties().stacksTo(1)));
		block("prison_toilet", ModBlocks.PRISON_TOILET);
		block("prison_sink", ModBlocks.PRISON_SINK);
		block("cafeteria_table", ModBlocks.CAFETERIA_TABLE);
		block("washing_machine", ModBlocks.WASHING_MACHINE);
		register("prison_locker", new DoubleHighBlockItem(ModBlocks.PRISON_LOCKER, new Item.Properties()));
		block("chain_link_fence", ModBlocks.CHAIN_LINK_FENCE);
		block("razor_wire", ModBlocks.RAZOR_WIRE);
		block("searchlight", ModBlocks.SEARCHLIGHT);
		block("alarm", ModBlocks.ALARM);
	}

	private ModItems() {
	}

	private static Item.Properties tool(int uses) {
		return new Item.Properties().durability(uses);
	}

	private static void block(String name, Block block) {
		register(name, new BlockItem(block, new Item.Properties()));
	}

	private static Item register(String name, Item item) {
		if (item instanceof BlockItem blockItem) {
			blockItem.registerBlocks(Item.BY_BLOCK, item);
		}
		ALL.add(item);
		return Registry.register(BuiltInRegistries.ITEM, MCPrison.id(name), item);
	}

	public static void init() {
	}
}
