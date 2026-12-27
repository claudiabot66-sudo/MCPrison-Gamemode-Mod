package com.mcprison.playtest;

import com.mcprison.client.EscapedScreen;
import com.mcprison.entity.GuardEntity;
import com.mcprison.entity.PrisonMob;
import com.mcprison.entity.PrisonerActivity;
import com.mcprison.entity.PrisonerEntity;
import com.mcprison.entity.logic.GuardBrain;
import com.mcprison.game.PrisonGame;
import com.mcprison.prison.PrisonCell;
import com.mcprison.prison.PrisonLayout;
import com.mcprison.prison.PrisonRoom;
import com.mcprison.prison.RoomType;
import com.mcprison.registry.ModBlocks;
import com.mcprison.registry.ModEntities;
import com.mcprison.registry.ModItems;
import com.mcprison.schedule.PrisonSchedule;
import com.mcprison.schedule.SchedulePeriod;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.itemgroup.v1.FabricCreativeInventoryScreen;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Plays the mod like a person would, checks what happens and takes a screenshot of everything worth looking at. */
public class Playtest implements ClientModInitializer {
	private static final Path SHOTS = Path.of("shots");
	private static final String SEED = "12345";

	private final Minecraft mc = Minecraft.getInstance();
	private volatile long ticks;
	private int shots;

	private interface Scene {
		void play() throws Exception;
	}

	@Override
	public void onInitializeClient() {
		ClientTickEvents.END_CLIENT_TICK.register(client -> this.ticks++);
		Thread thread = new Thread(this::run, "playtest");
		thread.setDaemon(true);
		thread.start();
	}

	private void run() {
		this.scene("start-up", this::startUp);
		this.scene("wake up", this::wakeUp);
		this.scene("tools", this::tools);
		this.scene("capture", this::capture);
		if (System.getenv("PLAYTEST_MANY") != null) {
			this.scene("many prisons", this::manyPrisons);
			this.finish();
			return;
		}
		if (Boolean.getBoolean("mcprison.playtest.quick")) {
			this.scene("escape", this::escape);
			this.finish();
			return;
		}
		this.scene("roll call missed", this::missRollCall);
		this.scene("roll call attended", this::attendRollCall);
		this.scene("schedule", this::schedule);
		this.scene("items", this::items);
		this.scene("blocks", this::blocks);
		this.scene("poses", this::poses);
		this.scene("tour 1", () -> this.tour("seed1"));
		this.scene("escape", this::escape);
		this.scene("tour 2", () -> this.tour("seed2"));
		this.scene("next prison", () -> {
			this.onServer(player -> {
				PrisonGame.get().newSentence();
				return null;
			});
			this.waitTicks(100);
		});
		this.scene("tour 3", () -> this.tour("seed3"));
		this.finish();
	}

	private void finish() {
		this.report("DONE");
		this.mc.execute(this.mc::stop);
	}

	// ---- Scenes ----

	private void startUp() throws Exception {
		this.waitFor("the first screen", 2400, () -> this.mc.screen != null && this.mc.getOverlay() == null);
		this.report("INFO first screen: " + this.mc.screen.getTitle().getString());
		if (this.hasButton("Continue")) {
			this.press("Continue");
		}
		this.waitFor("title screen", 1200, () -> this.mc.screen instanceof TitleScreen && this.mc.getOverlay() == null);
		this.waitTicks(40);
		this.shot("title");
		this.onClient(() -> {
			CreateWorldScreen.openFresh(this.mc, this.mc.screen);
			return null;
		});
		this.waitFor("create world screen", 1200, () -> this.mc.screen instanceof CreateWorldScreen);
		this.waitTicks(5);
		this.onClient(() -> {
			for (GuiEventListener child : this.mc.screen.children()) {
				if (child instanceof TabNavigationBar bar) {
					bar.selectTab(1, false);
					break;
				}
			}
			return null;
		});
		this.waitTicks(5);
		boolean found = this.onClient(() -> {
			for (GuiEventListener child : List.copyOf(this.mc.screen.children())) {
				if (child instanceof EditBox box) {
					box.setValue(SEED);
				}
				if (child instanceof CycleButton<?> button && button.getMessage().getString().contains("World Type")) {
					for (int i = 0; i < 20 && !button.getMessage().getString().contains("Prison Escape"); i++) {
						button.onPress();
					}
					return button.getMessage().getString().contains("Prison Escape");
				}
			}
			return false;
		});
		this.check("the world type can be picked on the create world screen", found);
		this.waitTicks(5);
		this.shot("create_world");
		this.press("Create New World");
		for (int i = 0; i < 3; i++) {
			this.waitFor("world or a question", 6000, () -> this.playing() || this.hasButton("Yes") || this.hasButton("Proceed") || this.hasButton("I know"));
			if (this.playing()) {
				break;
			}
			this.shot("create_world_question");
			this.check("no warning screen when creating the world", false);
			this.press(this.hasButton("Yes") ? "Yes" : this.hasButton("Proceed") ? "Proceed" : "I know");
			this.waitTicks(20);
		}
		this.waitFor("world", 6000, this::playing);
	}

	private void wakeUp() throws Exception {
		this.waitTicks(30);
		this.shot("welcome");
		this.waitRendered();
		this.waitTicks(80);
		this.shot("cell");
		this.check("the player is in survival", this.onServer(player -> player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL));
		this.check("the player starts in their own cell", this.onServer(this::inOwnCell));
		this.check("the prison has prisoners and guards",
				this.onServer(player -> !this.mobs(PrisonerEntity.class).isEmpty() && !this.mobs(GuardEntity.class).isEmpty()));
	}

	/** Holds the real attack button on a wall of the cell, first without and then with the tool. */
	private void tools() throws Exception {
		BlockPos wall = this.onServer(player -> {
			for (int height = 1; height >= 0; height--) {
				for (Direction side : Direction.Plane.HORIZONTAL) {
					for (int distance = 1; distance <= 4; distance++) {
						BlockPos pos = player.blockPosition().above(height).relative(side, distance);
						BlockState state = player.level().getBlockState(pos);
						if (state.is(ModBlocks.PRISON_WALL)) {
							return pos;
						}
						if (!state.isAir()) {
							break;
						}
					}
				}
			}
			return null;
		});
		this.check("there is a wall to reach from the spawn", wall != null);
		// A guard walking past would rightly take the tool away.
		this.freezeGuards(true);
		this.give(ItemStack.EMPTY);
		this.lookAt(Vec3.atCenterOf(wall));
		this.attack(true);
		this.waitTicks(60);
		this.shot("wall_bare_hand");
		this.check("bare hands do no damage at all", this.onClient(() -> this.mc.gameMode.getDestroyStage() < 0));
		this.waitTicks(140);
		this.attack(false);
		this.check("a prison wall survives bare hands", this.onServer(player -> player.level().getBlockState(wall).is(ModBlocks.PRISON_WALL)));

		this.give(new ItemStack(ModItems.SPOON));
		this.waitTicks(10);
		this.attack(true);
		this.waitTicks(200);
		this.attack(false);
		this.check("a prison wall survives the wrong tool", this.onServer(player -> player.level().getBlockState(wall).is(ModBlocks.PRISON_WALL)));

		this.give(new ItemStack(ModItems.MAKESHIFT_PICKAXE));
		this.waitTicks(10);
		this.attack(true);
		this.waitTicks(90);
		this.shot("wall_pickaxe");
		this.check("the right tool makes cracks", this.onClient(() -> this.mc.gameMode.getDestroyStage() > 0));
		this.waitTicks(85);
		this.attack(false);
		this.waitTicks(5);
		this.shot("wall_broken");
		this.check("the right tool breaks the wall", this.onServer(player -> player.level().getBlockState(wall).isAir()));
		this.brokenWall = wall;
		this.freezeGuards(false);
	}

	private BlockPos brokenWall;

	private void freezeGuards(boolean frozen) {
		this.onServer(player -> {
			this.mobs(GuardEntity.class).forEach(guard -> guard.setNoAi(frozen));
			return null;
		});
	}

	/** Lets a guard see the player with contraband and waits for the guard to do the rest. */
	private void capture() throws Exception {
		this.onServer(player -> {
			player.serverLevel().setDayTime(9000);
			return null;
		});
		this.waitTicks(200);
		int guards = this.onServer(player -> this.mobs(GuardEntity.class).size());
		boolean caught = false;
		for (int i = 0; i < guards && !caught; i++) {
			int index = i;
			boolean placed = this.onServer(player -> {
				Mob guard = this.mobs(GuardEntity.class).get(index);
				ServerLevel level = player.serverLevel();
				for (int radius = 5; radius >= 2; radius--) {
					Direction facing = guard.getDirection();
					for (Direction side : List.of(facing, facing.getClockWise(), facing.getCounterClockWise(), facing.getOpposite())) {
						BlockPos pos = guard.blockPosition().relative(side, radius);
						Vec3 feet = Vec3.atBottomCenterOf(pos);
						AABB box = player.getDimensions(player.getPose()).makeBoundingBox(feet);
						if (level.noCollision(box) && !level.getBlockState(pos.below()).isAir()) {
							player.teleportTo(level, feet.x, feet.y, feet.z, yaw(feet, guard.position()), 5);
							if (guard.hasLineOfSight(player)) {
								return true;
							}
						}
					}
				}
				return false;
			});
			if (!placed) {
				continue;
			}
			this.give(new ItemStack(ModItems.MAKESHIFT_PICKAXE));
			this.waitTicks(12);
			this.shot("guard_" + i);
			for (int wait = 0; wait < 20 && !caught; wait++) {
				this.waitTicks(20);
				if (wait == 1) {
					this.shot("guard_chase_" + i);
				}
				caught = this.onServer(this::inOwnCell);
			}
		}
		this.waitTicks(15);
		this.shot("caught");
		this.check("a guard who sees contraband returns the player to the cell", caught);
		this.check("being caught repairs the broken wall",
				this.brokenWall != null && this.onServer(player -> player.level().getBlockState(this.brokenWall).is(ModBlocks.PRISON_WALL)));
		this.check("being caught takes the tools", this.onServer(player -> player.getInventory().countItem(ModItems.MAKESHIFT_PICKAXE) == 0));
	}

	private void missRollCall() throws Exception {
		this.time(24000 + 990);
		this.waitTicks(40);
		this.shot("roll_call_bar");
		this.check("no lockdown during roll call", !this.onServer(player -> PrisonGame.get().isLockdown()));
		this.time(24000 + 2480);
		this.waitTicks(50);
		this.shot("lockdown_title");
		this.check("missing roll call starts a lockdown", this.onServer(player -> PrisonGame.get().isLockdown()));
		this.camera(true);
		PrisonLayout layout = this.layout();
		BlockPos alarm = layout.alarms().getFirst();
		this.view(Vec3.atCenterOf(this.openSpotNear(alarm)), Vec3.atCenterOf(alarm));
		this.shot("lockdown_alarm");
		this.cornerView(layout.cells().getFirst().bounds());
		this.shot("lockdown_cell");
		this.camera(false);
		this.onServer(player -> {
			PrisonGame.get().capture(player, null);
			return null;
		});
		this.waitTicks(100);
		this.check("a capture ends the lockdown", !this.onServer(player -> PrisonGame.get().isLockdown()));
	}

	private void attendRollCall() throws Exception {
		this.time(24000 + 10990);
		this.waitTicks(40);
		BlockPos spot = this.layout().rooms(RoomType.YARD).getFirst().spots().getFirst();
		this.onServer(player -> {
			player.teleportTo(player.serverLevel(), spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 0, 0);
			return null;
		});
		this.waitTicks(80);
		this.shot("roll_call_checked_in");
		this.time(24000 + 12480);
		this.waitTicks(50);
		this.check("attending roll call avoids a lockdown", !this.onServer(player -> PrisonGame.get().isLockdown()));
	}

	/** Watches where the prisoners go in each period. */
	private void schedule() throws Exception {
		this.camera(true);
		this.time(2 * 24000 + 100);
		this.waitTicks(200);
		record Stop(int time, SchedulePeriod period) {
		}
		for (Stop stop : List.of(new Stop(1000, SchedulePeriod.ROLL_CALL), new Stop(2500, SchedulePeriod.BREAKFAST),
				new Stop(4000, SchedulePeriod.WORK), new Stop(8500, SchedulePeriod.YARD_TIME), new Stop(14000, SchedulePeriod.SHOWERS),
				new Stop(15500, SchedulePeriod.LIGHTS_OUT))) {
			this.time(2 * 24000 + stop.time());
			RoomType type = stop.period().destination();
			PrisonLayout layout = this.layout();
			int waited = 0;
			List<String> late;
			do {
				this.waitTicks(100);
				waited += 100;
				late = this.late(type, layout);
				if (waited == 700 || waited == 1200) {
					this.report("INFO " + stop.period().id() + " after " + waited + " ticks, still on the way: " + late);
				}
			} while (!late.isEmpty() && waited < 1200);
			this.report("INFO " + stop.period().id() + ": checked after " + waited + " ticks, missing " + late.size());
			this.check("every prisoner follows " + stop.period().id(), late.isEmpty());
			this.waitTicks(60);
			this.cornerView(type == RoomType.CELL_BLOCK ? layout.cells().getLast().bounds() : layout.rooms(type).getFirst().bounds());
			this.shot("period_" + stop.period().id());
		}
		for (Class<? extends Mob> type : List.of(PrisonerEntity.class, GuardEntity.class)) {
			for (int i = 0; i < 2; i++) {
				int index = i;
				this.time(9000);
				this.waitTicks(20);
				Vec3[] view = this.onServer(player -> {
					Mob mob = this.mobs(type).get(index);
					mob.setNoAi(true);
					Vec3 eye = mob.getEyePosition();
					Vec3 camera = eye;
					for (int turn = 0; turn < 360; turn += 30) {
						double angle = Math.toRadians(mob.yBodyRot + (index == 0 ? 25 : 150) + turn);
						camera = eye.add(-Math.sin(angle) * 1.9, 0.1, Math.cos(angle) * 1.9);
						if (this.clearance(player, eye, camera) > 1.85) {
							break;
						}
					}
					return new Vec3[] {camera, eye.add(0, -0.6, 0)};
				});
				this.view(view[0], view[1]);
				this.shot("closeup_" + type.getSimpleName() + i);
				this.onServer(player -> {
					this.mobs(type).get(index).setNoAi(false);
					return null;
				});
			}
		}
		this.camera(false);
	}

	private List<String> late(RoomType type, PrisonLayout layout) {
		return this.onServer(player -> this.mobs(PrisonerEntity.class).stream()
				.filter(mob -> type == RoomType.CELL_BLOCK ? layout.cellAt(mob.blockPosition()) == null
						: layout.rooms(type).stream().noneMatch(room -> room.bounds().inflatedBy(1).isInside(mob.blockPosition())))
				.map(mob -> {
					PrisonRoom room = layout.roomAt(mob.blockPosition());
					return mob.getIndex() + " at " + mob.position() + " in " + (room == null ? "no room" : room.type().getSerializedName())
							+ " on " + mob.level().getBlockState(mob.blockPosition().below()).getBlock() + (mob.isKnockedOut() ? " knocked out" : "")
							+ (mob.getNavigation().isDone() ? " without a path" : "");
				}).toList());
	}

	/** Runs a day at full speed in many prisons and reports every prisoner who does not get where they should. */
	private void manyPrisons() throws Exception {
		this.camera(true);
		for (int prison = 0; prison < 16; prison++) {
			PrisonLayout layout = this.layout();
			this.report("INFO prison " + prison + " seed " + layout.seed() + " with " + layout.cells().size() + " cells");
			long day = this.onServer(player -> player.serverLevel().getDayTime() / 24000 * 24000);
			for (PrisonSchedule.Entry entry : PrisonSchedule.ENTRIES) {
				this.time(day + entry.start());
				this.sprint(1000);
				List<String> late = this.late(entry.period().destination(), layout);
				if (!late.isEmpty()) {
					this.report("INFO late for " + entry.period().id() + ": " + late);
					this.sprint(400);
					late = this.late(entry.period().destination(), layout);
				}
				this.check("everyone follows " + entry.period().id() + " in prison " + prison + (late.isEmpty() ? "" : ", missing " + late), late.isEmpty());
			}
			this.onServer(player -> {
				PrisonGame.get().newSentence();
				return null;
			});
			this.waitTicks(20);
			this.camera(true);
		}
	}

	private void sprint(int count) throws InterruptedException {
		long until = this.onServer(player -> {
			player.getServer().tickRateManager().requestGameToSprint(count);
			return player.level().getGameTime() + count;
		});
		while (this.onServer(player -> player.level().getGameTime()) < until) {
			this.waitTicks(2);
		}
	}

	private void items() throws Exception {
		this.onServer(player -> {
			PrisonCell cell = PrisonGame.get().cellOf(player);
			player.setGameMode(GameType.CREATIVE);
			player.teleportTo(player.serverLevel(), cell.spawn().getX() + 0.5, cell.spawn().getY(), cell.spawn().getZ() + 0.5, cell.spawnYaw(), 0);
			for (int i = 0; i < ModItems.ALL.size() && i < 36; i++) {
				player.getInventory().setItem(i, new ItemStack(ModItems.ALL.get(i)));
			}
			return null;
		});
		this.waitTicks(20);
		for (int slot = 0; slot < 9; slot++) {
			int selected = slot;
			this.onClient(() -> this.mc.player.getInventory().selected = selected);
			this.waitTicks(20);
			this.shot("hand_" + BuiltInRegistries.ITEM.getKey(ModItems.ALL.get(slot)).getPath());
		}
		this.onServer(player -> player.setGameMode(GameType.SURVIVAL));
		this.waitTicks(5);
		this.onClient(() -> {
			this.mc.setScreen(new InventoryScreen(this.mc.player));
			return null;
		});
		this.waitTicks(20);
		this.shot("inventory");
		this.closeScreen();
		this.onServer(player -> player.setGameMode(GameType.CREATIVE));
		this.waitTicks(5);
		this.onClient(() -> {
			var screen = new CreativeModeInventoryScreen(this.mc.player, this.mc.player.connection.enabledFeatures(), false);
			this.mc.setScreen(screen);
			for (CreativeModeTab tab : BuiltInRegistries.CREATIVE_MODE_TAB) {
				if (tab.getDisplayName().getString().equals("MC Prison")) {
					FabricCreativeInventoryScreen pages = (FabricCreativeInventoryScreen) screen;
					pages.switchToPage(pages.getPage(tab));
					pages.setSelectedItemGroup(tab);
				}
			}
			return null;
		});
		this.waitTicks(20);
		this.shot("creative_tab");
		this.closeScreen();
		this.onServer(player -> {
			player.getInventory().clearContent();
			return null;
		});
	}

	/** Every block next to each other on a platform in the sky. */
	private void blocks() throws Exception {
		BlockPos corner = this.layout().origin().offset(0, 120, -80);
		this.onServer(player -> {
			ServerLevel level = player.serverLevel();
			for (int x = -4; x <= 60; x++) {
				for (int z = -8; z <= 8; z++) {
					level.setBlockAndUpdate(corner.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState());
				}
			}
			int x = 0;
			for (Item item : ModItems.ALL) {
				Block block = Block.byItem(item);
				if (block == Blocks.AIR) {
					continue;
				}
				for (int copy = 0; copy < 2; copy++) {
					BlockPos pos = corner.offset(x + (copy == 0 ? 0 : 1), 0, copy == 0 ? 0 : 3);
					BlockState state = block.defaultBlockState();
					if (copy == 1 && state.hasProperty(BlockStateProperties.LIT)) {
						state = state.setValue(BlockStateProperties.LIT, true);
					}
					if (copy == 1 && state.hasProperty(BlockStateProperties.OPEN)) {
						state = state.setValue(BlockStateProperties.OPEN, true);
					}
					if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
						level.setBlockAndUpdate(pos.south(), Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState());
					}
					level.setBlockAndUpdate(pos, state);
					block.setPlacedBy(level, pos, state, player, new ItemStack(item));
				}
				if (block == ModBlocks.CELL_BARS || block == ModBlocks.CHAIN_LINK_FENCE || block == ModBlocks.RAZOR_WIRE) {
					BlockPos pos = corner.offset(x, 0, 0);
					for (BlockPos more : List.of(pos.east(), pos.above(), pos.east().above(), pos.south())) {
						level.setBlock(more, block.defaultBlockState(), Block.UPDATE_ALL);
					}
					for (BlockPos each : List.of(pos, pos.east(), pos.above(), pos.east().above(), pos.south())) {
						level.setBlockAndUpdate(each, Block.updateFromNeighbourShapes(level.getBlockState(each), level, each));
					}
				}
				x += 3;
			}
			return null;
		});
		this.camera(true);
		this.time(6000);
		for (int i = 0; i < 7; i++) {
			Vec3 middle = Vec3.atBottomCenterOf(corner.offset(i * 9 + 3, 1, 1));
			this.view(middle.add(-2.5, 2.2, -5.5), middle);
			this.shot("blocks_front_" + i);
			this.view(middle.add(3.5, 2.6, 8), middle);
			this.shot("blocks_back_" + i);
		}
		this.camera(false);
	}

	/** Every pose and outfit of both mobs, on the platform the blocks stand on. */
	private void poses() throws Exception {
		BlockPos row = this.layout().origin().offset(0, 120, -87);
		this.onServer(player -> {
			ServerLevel level = player.serverLevel();
			int x = 0;
			for (PrisonerActivity activity : PrisonerActivity.values()) {
				PrisonerEntity prisoner = this.pose(ModEntities.PRISONER.create(level), row.east(x), x / 2);
				if (activity == PrisonerActivity.SLEEP) {
					BlockPos head = row.offset(x, 0, 1);
					BlockState bed = ModBlocks.PRISON_BED.defaultBlockState();
					level.setBlockAndUpdate(head.north(), bed);
					bed.getBlock().setPlacedBy(level, head.north(), bed, player, ItemStack.EMPTY);
					prisoner.startSleeping(head.north().relative(bed.getValue(BlockStateProperties.HORIZONTAL_FACING)));
				}
				this.setData(PrisonerEntity.class, "ACTIVITY", prisoner, activity.ordinal());
				x += 2;
			}
			this.pose(ModEntities.PRISONER.create(level), row.east(x), 1).knockOut();
			x += 4;
			for (GuardBrain.Mode mode : GuardBrain.Mode.values()) {
				GuardEntity guard = this.pose(ModEntities.GUARD.create(level), row.east(x), x / 2);
				this.setData(GuardEntity.class, "MODE", guard, mode.ordinal());
				this.setData(GuardEntity.class, "RIOT_GEAR", guard, mode == GuardBrain.Mode.LOCKDOWN);
				x += 2;
			}
			this.pose(ModEntities.GUARD.create(level), row.east(x), 1).knockOut();
			return null;
		});
		this.camera(true);
		this.time(6000);
		for (int i = 0; i < 8; i++) {
			Vec3 middle = Vec3.atBottomCenterOf(row.offset(i * 4 + 1, 1, 0));
			this.view(middle.add(0.4, 1.0, -3.2), middle);
			this.shot("poses_front_" + i);
		}
		for (int i = 0; i < 4; i++) {
			Vec3 middle = Vec3.atBottomCenterOf(row.offset(i * 8 + 3, 1, 0));
			this.view(middle.add(2.5, 1.6, 4.5), middle);
			this.shot("poses_back_" + i);
		}
		this.camera(false);
	}

	private <T extends PrisonMob> T pose(T mob, BlockPos pos, int index) {
		mob.assign(index);
		mob.setNoAi(true);
		mob.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 180, 0);
		mob.setYBodyRot(180);
		mob.setYHeadRot(180);
		mob.level().addFreshEntity(mob);
		return mob;
	}

	@SuppressWarnings("unchecked")
	private <T> void setData(Class<?> owner, String field, Entity entity, T value) {
		try {
			var accessor = owner.getDeclaredField(field);
			accessor.setAccessible(true);
			entity.getEntityData().set((EntityDataAccessor<T>) accessor.get(null), value);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private void tour(String name) throws Exception {
		PrisonLayout layout = this.layout();
		this.camera(true);
		this.time(6000);
		BoundingBox bounds = layout.bounds();
		Vec3 centre = Vec3.atCenterOf(bounds.getCenter());
		this.view(new Vec3(bounds.minX() - 12, bounds.minY() + 45, bounds.minZ() - 12), centre);
		this.shot(name + "_air_a");
		this.view(new Vec3(bounds.maxX() + 12, bounds.minY() + 30, bounds.maxZ() + 12), centre);
		this.shot(name + "_air_b");
		Set<RoomType> seen = new HashSet<>();
		for (PrisonRoom room : layout.rooms()) {
			if (seen.add(room.type())) {
				if (room.type() == RoomType.PERIMETER && !room.spots().isEmpty()) {
					Vec3 eye = Vec3.atBottomCenterOf(room.spots().getFirst()).add(0, 2.6, 0);
					this.view(eye, new Vec3(centre.x, eye.y, centre.z));
				} else {
					this.cornerView(room.bounds());
				}
				this.shot(name + "_" + room.type().getSerializedName());
			}
		}
		this.cornerView(layout.cells().getFirst().bounds());
		this.shot(name + "_cell");
		this.time(18000);
		this.view(new Vec3(bounds.minX() - 8, bounds.minY() + 22, bounds.minZ() - 8), centre);
		this.shot(name + "_night");
		this.camera(false);
	}

	private void escape() throws Exception {
		BlockPos before = this.layout().origin();
		this.time(6000);
		this.waitTicks(20);
		this.onServer(player -> {
			BoundingBox bounds = PrisonGame.get().layout().bounds();
			player.teleportTo(player.serverLevel(), bounds.minX() - 12.5, 64, bounds.minZ() + 20, 90, 0);
			return null;
		});
		this.waitTicks(20);
		// Walk the rest.
		this.onClient(() -> {
			this.mc.options.keyUp.setDown(true);
			this.mc.options.keyJump.setDown(true);
			return null;
		});
		try {
			this.waitFor("the escape screen", 400, () -> this.mc.screen instanceof EscapedScreen);
		} finally {
			this.onClient(() -> {
				this.mc.options.keyUp.setDown(false);
				this.mc.options.keyJump.setDown(false);
				return null;
			});
			this.waitTicks(30);
			this.shot("escaped");
		}
		this.press("New Prison");
		this.waitTicks(100);
		this.shot("new_prison");
		this.check("New Prison builds another one", !this.layout().origin().equals(before) && this.onServer(this::inOwnCell));
	}

	// ---- Tools for the scenes ----

	private void scene(String name, Scene scene) {
		try {
			scene.play();
			this.report("SCENE " + name);
		} catch (Throwable e) {
			this.report("FAIL " + name + ": " + e);
			e.printStackTrace();
			try {
				this.shot("failed_" + name.replace(' ', '_'));
			} catch (Throwable ignored) {
				// The report already says what went wrong.
			}
		}
	}

	private void check(String what, boolean ok) {
		this.report((ok ? "PASS " : "FAIL ") + what);
	}

	private void report(String line) {
		System.out.println("[playtest] " + line);
		try {
			Files.createDirectories(SHOTS);
			Files.writeString(SHOTS.resolve("results.txt"), line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}

	private <T> T onClient(Supplier<T> action) {
		return this.mc.submit(action).join();
	}

	private <T> T onServer(Function<ServerPlayer, T> action) {
		var server = this.mc.getSingleplayerServer();
		return server.submit(() -> action.apply(server.getPlayerList().getPlayers().getFirst())).join();
	}

	private void waitTicks(int count) throws InterruptedException {
		long until = this.ticks + count;
		long deadline = System.currentTimeMillis() + count * 50L + 60_000;
		while (this.ticks < until) {
			if (System.currentTimeMillis() > deadline) {
				throw new IllegalStateException("The client stopped ticking");
			}
			Thread.sleep(5);
		}
	}

	private void waitFor(String what, int maxTicks, BooleanSupplier condition) throws InterruptedException {
		for (int waited = 0; waited < maxTicks; waited += 2) {
			// The game is still being built when the thread starts.
			if (this.mc.isRunning() && this.onClient(condition::getAsBoolean)) {
				return;
			}
			Thread.sleep(100);
		}
		throw new IllegalStateException("Waited too long for " + what + ", on screen " + this.mc.screen + ", overlay " + this.mc.getOverlay()
				+ (this.mc.screen == null ? "" : ", title " + this.mc.screen.getTitle().getString()));
	}

	private boolean playing() {
		return this.mc.level != null && this.mc.player != null && this.mc.screen == null && this.mc.getOverlay() == null;
	}

	private void waitRendered() throws InterruptedException {
		this.waitTicks(15);
		for (int i = 0; i < 100 && !this.onClient(this.mc.levelRenderer::hasRenderedAllSections); i++) {
			this.waitTicks(2);
		}
		this.waitTicks(3);
	}

	private void shot(String name) {
		String file = String.format("%03d_%s.png", this.shots++, name);
		this.onClient(() -> {
			try (var image = Screenshot.takeScreenshot(this.mc.getMainRenderTarget())) {
				Files.createDirectories(SHOTS);
				image.writeToFile(SHOTS.resolve(file));
			} catch (java.io.IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
			return null;
		});
	}

	private boolean hasButton(String text) {
		return this.button(text) != null;
	}

	private AbstractButton button(String text) {
		if (this.mc.screen != null) {
			for (GuiEventListener child : this.mc.screen.children()) {
				if (child instanceof AbstractButton button && button.getMessage().getString().contains(text)) {
					return button;
				}
			}
		}
		return null;
	}

	private void press(String text) {
		this.onClient(() -> {
			AbstractButton button = this.button(text);
			if (button == null || !button.active) {
				throw new IllegalStateException("Cannot press " + text);
			}
			button.onPress();
			return null;
		});
	}

	private void closeScreen() throws InterruptedException {
		this.onClient(() -> {
			this.mc.player.closeContainer();
			return null;
		});
		this.waitTicks(5);
	}

	private void attack(boolean down) {
		this.onClient(() -> {
			this.mc.setWindowActive(true);
			this.mc.mouseHandler.grabMouse();
			this.mc.options.keyAttack.setDown(down);
			if (down) {
				KeyMapping.click(this.mc.options.keyAttack.getDefaultKey());
			}
			return null;
		});
	}

	private void give(ItemStack stack) {
		this.onClient(() -> this.mc.player.getInventory().selected = 0);
		this.onServer(player -> {
			player.getInventory().selected = 0;
			player.getInventory().setItem(0, stack);
			return null;
		});
	}

	private void time(long time) {
		this.onServer(player -> {
			player.serverLevel().setDayTime(time);
			return null;
		});
	}

	private PrisonLayout layout() {
		return this.onServer(player -> PrisonGame.get().layout());
	}

	private boolean inOwnCell(ServerPlayer player) {
		PrisonCell cell = PrisonGame.get().cellOf(player);
		return cell != null && cell.bounds().isInside(player.blockPosition());
	}

	private <T extends Mob> List<T> mobs(Class<T> type) {
		BoundingBox bounds = PrisonGame.get().layout().bounds();
		return PrisonGame.get().level().getEntitiesOfClass(type, AABB.of(bounds)).stream()
				.sorted(java.util.Comparator.comparingInt(Entity::getId)).toList();
	}

	private void camera(boolean on) throws InterruptedException {
		this.onServer(player -> player.setGameMode(on ? GameType.SPECTATOR : GameType.SURVIVAL));
		if (!on) {
			this.onServer(player -> {
				BlockPos spawn = PrisonGame.get().cellOf(player).spawn();
				player.teleportTo(player.serverLevel(), spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, 0, 0);
				return null;
			});
		}
		this.onClient(() -> this.mc.options.hideGui = on);
		this.waitTicks(5);
	}

	private void lookAt(Vec3 target) throws InterruptedException {
		this.onClient(() -> {
			Vec3 eye = this.mc.player.getEyePosition();
			this.mc.player.setYRot(yaw(eye, target));
			this.mc.player.setXRot(pitch(eye, target));
			return null;
		});
		this.waitTicks(3);
	}

	private void view(Vec3 eye, Vec3 target) throws InterruptedException {
		this.onServer(player -> {
			player.teleportTo(player.serverLevel(), eye.x, eye.y - player.getEyeHeight(), eye.z, yaw(eye, target), pitch(eye, target));
			return null;
		});
		this.waitRendered();
	}

	/** From the upper corner of the room with the clearest view across to the opposite floor. */
	private void cornerView(BoundingBox box) throws InterruptedException {
		double y = Math.min(box.maxY() + 0.6, box.minY() + 3.2);
		Vec3[] best = this.onServer(player -> {
			Vec3[] views = null;
			double clearest = -1;
			for (int corner = 0; corner < 4; corner++) {
				boolean east = (corner & 1) != 0;
				boolean south = (corner & 2) != 0;
				Vec3 eye = new Vec3(east ? box.maxX() + 0.7 : box.minX() + 0.3, y, south ? box.maxZ() + 0.7 : box.minZ() + 0.3);
				Vec3 target = new Vec3(east ? box.minX() : box.maxX() + 1, box.minY() + 0.5, south ? box.minZ() : box.maxZ() + 1);
				double clear = this.clearance(player, eye, target) / eye.distanceTo(target);
				if (clear > clearest) {
					clearest = clear;
					views = new Vec3[] {eye, target};
				}
			}
			return views;
		});
		this.view(best[0], best[1]);
	}

	/** How far one can see from one point towards another. */
	private double clearance(ServerPlayer player, Vec3 from, Vec3 to) {
		return player.level().clip(new net.minecraft.world.level.ClipContext(from, to, net.minecraft.world.level.ClipContext.Block.OUTLINE,
				net.minecraft.world.level.ClipContext.Fluid.NONE, player)).getLocation().distanceTo(from);
	}

	private BlockPos openSpotNear(BlockPos pos) {
		return this.onServer(player -> {
			BlockPos best = null;
			for (BlockPos near : BlockPos.betweenClosed(pos.offset(-4, -2, -4), pos.offset(4, 0, 4))) {
				boolean clear = player.level().getBlockState(near).isAir()
						&& player.level().clip(new net.minecraft.world.level.ClipContext(Vec3.atCenterOf(near), Vec3.atCenterOf(pos),
								net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, player))
								.getBlockPos().closerThan(pos, 1.5);
				if (clear && (best == null || near.distSqr(pos) > best.distSqr(pos))) {
					best = near.immutable();
				}
			}
			return best == null ? pos : best;
		});
	}

	private static float yaw(Vec3 from, Vec3 to) {
		return (float) (Mth.atan2(to.z - from.z, to.x - from.x) * Mth.RAD_TO_DEG) - 90.0F;
	}

	private static float pitch(Vec3 from, Vec3 to) {
		double flat = Math.sqrt((to.x - from.x) * (to.x - from.x) + (to.z - from.z) * (to.z - from.z));
		return (float) -(Mth.atan2(to.y - from.y, flat) * Mth.RAD_TO_DEG);
	}
}
