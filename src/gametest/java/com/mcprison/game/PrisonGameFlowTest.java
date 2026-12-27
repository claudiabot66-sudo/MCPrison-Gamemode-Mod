package com.mcprison.game;

import com.mcprison.block.PrisonDoorBlock;
import com.mcprison.prison.PrisonCell;
import com.mcprison.prison.PrisonLayout;
import com.mcprison.prison.RoomType;
import com.mcprison.registry.ModBlocks;
import com.mcprison.registry.ModItems;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Plays one sentence from arrival to escape, then starts the next. */
public class PrisonGameFlowTest implements FabricGameTest {
	private ServerPlayer player;
	private Map<BlockPos, BlockState> pristine;

	@GameTest(template = EMPTY_STRUCTURE, batch = "flow", timeoutTicks = 400)
	public void oneSentence(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		PrisonGame game = PrisonGame.get();
		game.begin(new BlockPos(3000, 64, 3000));
		PrisonLayout first = game.layout();
		this.player = join(level);
		PrisonCell cell = game.cellOf(this.player);
		helper.assertTrue(cell.spawn().equals(this.player.blockPosition()), "player did not start in their cell");

		helper.startSequence()
				.thenExecute(() -> level.setDayTime(900)).thenIdle(3)
				.thenExecute(() -> {
					helper.assertTrue(level.getBlockState(cell.door()).getValue(PrisonDoorBlock.OPEN), "cell door shut by day");
					this.pristine = snapshot(level, first);
					level.setDayTime(1000);
				}).thenIdle(3)
				.thenExecute(() -> level.setDayTime(2490)).thenIdle(3)
				.thenExecute(() -> {
					helper.assertFalse(game.isLockdown(), "lockdown before roll call ended");
					level.setDayTime(2500);
				}).thenIdle(3)
				.thenExecute(() -> {
					helper.assertTrue(game.isLockdown(), "missing roll call did not start a lockdown");
					helper.assertFalse(level.getBlockState(cell.door()).getValue(PrisonDoorBlock.OPEN), "cell door open in lockdown");
					this.breakOut(helper, game, cell);
				}).thenIdle(3)
				.thenExecute(() -> {
					this.checkSaving(helper, level);
					helper.assertTrue(game.capture(this.player, null), "capture was refused");
					helper.assertFalse(game.capture(this.player, null), "a second capture counted");
					helper.assertFalse(game.isLockdown(), "lockdown outlived the capture");
					helper.assertTrue(cell.spawn().equals(this.player.blockPosition()), "capture did not return the player to the cell");
					helper.assertTrue(this.player.getInventory().countItem(ModItems.FILE) == 0, "contraband was not confiscated");
					this.checkRestored(helper, level, first);
				}).thenIdle(3)
				.thenExecute(() -> {
					this.checkRestored(helper, level, first);
					level.setDayTime(10990);
				}).thenIdle(3)
				.thenExecute(() -> {
					level.setDayTime(11000);
					BlockPos yard = first.rooms(RoomType.YARD).getFirst().spots().getFirst();
					this.player.teleportTo(yard.getX() + 0.5, yard.getY(), yard.getZ() + 0.5);
				}).thenIdle(60)
				.thenExecute(() -> level.setDayTime(12490)).thenIdle(3)
				.thenExecute(() -> level.setDayTime(12500)).thenIdle(3)
				.thenExecute(() -> {
					helper.assertFalse(game.isLockdown(), "lockdown although the player answered roll call");
					game.serveMeal(this.player);
					game.serveMeal(this.player);
					helper.assertTrue(this.player.getInventory().countItem(ModItems.PRISON_MEAL) == 1, "expected exactly one meal");
					helper.assertTrue(game.offence(this.player) == Offence.NONE, "wanted without a reason");
					this.player.teleportTo(first.bounds().maxX() + 5, 64, 3000);
				}).thenIdle(3)
				.thenExecute(() -> {
					helper.assertTrue(game.offence(this.player) == Offence.ESCAPING, "not wanted outside the wall");
					this.player.teleportTo(first.bounds().maxX() + PrisonGame.ESCAPE_DISTANCE + 1, 64, 3000);
				}).thenIdle(3)
				.thenExecute(() -> {
					helper.assertFalse(game.isPrisoner(this.player), "getting away did not count as an escape");
					game.requestNewSentence(this.player);
					helper.assertTrue(game.isPrisoner(this.player), "no new sentence");
					helper.assertFalse(game.layout().origin().equals(first.origin()), "the new prison is the old one");
					helper.assertTrue(game.cellOf(this.player).spawn().equals(this.player.blockPosition()), "not in the new cell");
					level.getServer().getPlayerList().remove(this.player);
				})
				.thenSucceed();
	}

	private void breakOut(GameTestHelper helper, PrisonGame game, PrisonCell cell) {
		ServerLevel level = helper.getLevel();
		BlockPos wall = find(level, game.layout(), ModBlocks.CRACKED_PRISON_WALL);
		this.dig(wall, ModItems.SCREWDRIVER);
		helper.assertTrue(level.getBlockState(wall).is(ModBlocks.CRACKED_PRISON_WALL), "the wrong tool broke a wall");
		this.dig(wall, ModItems.SPOON);
		helper.assertTrue(level.getBlockState(wall).isAir(), "the spoon did not break a cracked wall");
		this.dig(find(level, game.layout(), ModBlocks.CELL_BARS), ModItems.FILE);
		this.dig(cell.door(), ModItems.FILE);
		helper.assertTrue(level.getBlockState(cell.door().above()).isAir(), "half a door was left behind");
		this.dig(cell.bed(), ModItems.SCREWDRIVER);
		helper.assertTrue(game.offence(this.player) == Offence.VANDALISM, "digging is not an offence");
	}

	private void dig(BlockPos pos, Item tool) {
		this.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(tool));
		this.player.gameMode.destroyBlock(pos);
	}

	private void checkSaving(GameTestHelper helper, ServerLevel level) {
		PrisonState state = PrisonState.of(level);
		helper.assertTrue(state.originals.size() >= 6, "changed blocks were not recorded");
		PrisonState loaded = PrisonState.load(state.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
		helper.assertTrue(loaded.layout != null && loaded.layout.equals(state.layout), "the layout did not survive saving");
		helper.assertTrue(loaded.originals.equals(state.originals), "the broken blocks did not survive saving");
		helper.assertTrue(loaded.lockdownTicks == state.lockdownTicks, "the lockdown did not survive saving");
		helper.assertTrue(loaded.prisoners.get(this.player.getUUID()).settled, "the player did not survive saving");
	}

	private void checkRestored(GameTestHelper helper, ServerLevel level, PrisonLayout layout) {
		snapshot(level, layout).forEach((pos, state) -> {
			BlockState before = this.pristine.get(pos);
			boolean same = state.getBlock() instanceof PrisonDoorBlock ? state.is(before.getBlock()) : state == before;
			helper.assertTrue(same, "not restored at " + pos + ": was " + before + ", is " + state);
		});
	}

	private static BlockPos find(ServerLevel level, PrisonLayout layout, Block block) {
		return snapshot(level, layout).entrySet().stream().filter(entry -> entry.getValue().is(block))
				.map(Map.Entry::getKey).min(java.util.Comparator.naturalOrder()).orElseThrow();
	}

	private static Map<BlockPos, BlockState> snapshot(ServerLevel level, PrisonLayout layout) {
		Map<BlockPos, BlockState> result = new HashMap<>();
		BlockPos.betweenClosedStream(layout.bounds()).forEach(pos -> result.put(pos.immutable(), level.getBlockState(pos)));
		// Lights follow the time of day, so they are not part of the comparison.
		layout.alarms().forEach(result::remove);
		layout.searchlights().forEach(result::remove);
		return result;
	}

	private static ServerPlayer join(ServerLevel level) {
		GameProfile profile = new GameProfile(UUID.randomUUID(), "test-prisoner");
		ServerPlayer player = new ServerPlayer(level.getServer(), level, profile, ClientInformation.createDefault());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		level.getServer().getPlayerList().placeNewPlayer(connection, player, CommonListenerCookie.createInitial(profile, false));
		player.setGameMode(GameType.SURVIVAL);
		return player;
	}
}
