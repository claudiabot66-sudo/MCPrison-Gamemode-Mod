package com.mcprison.game;

import com.mcprison.schedule.PrisonSchedule;
import com.mcprison.schedule.SchedulePeriod;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import java.util.Arrays;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;

/** /prison: everyone can see the status and, once out, ask for a new prison. The rest is for operators. */
public final class PrisonCommands {
	private PrisonCommands() {
	}

	public static void init() {
		CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> dispatcher.register(Commands.literal("prison")
				.then(Commands.literal("status").executes(context -> run(context, game -> context.getSource().sendSuccess(() ->
						Component.translatable("commands.mcprison.status", game.day(), PrisonSchedule.clock(game.level().getDayTime()),
								game.period().displayName(), String.valueOf(game.isLockdown())), false))))
				.then(Commands.literal("new").executes(context -> run(context, game -> {
					if (context.getSource().hasPermission(2)) {
						game.newSentence();
					} else if (context.getSource().getPlayer() != null) {
						game.requestNewSentence(context.getSource().getPlayer());
					}
				})))
				.then(operator("restore").executes(context -> run(context, PrisonGame::restoreBlocks)))
				.then(operator("lockdown").executes(context -> run(context, PrisonGame::forceLockdown)))
				.then(operator("capture").executes(context -> {
					var player = context.getSource().getPlayerOrException();
					return run(context, game -> game.capture(player, null));
				}))
				.then(operator("period").then(Commands.argument("name", StringArgumentType.word())
						.suggests((context, builder) -> SharedSuggestionProvider.suggest(
								Arrays.stream(SchedulePeriod.values()).map(SchedulePeriod::id), builder))
						.executes(context -> run(context, game -> skipTo(game, StringArgumentType.getString(context, "name"))))))));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> operator(String name) {
		return Commands.literal(name).requires(source -> source.hasPermission(2));
	}

	private static int run(CommandContext<CommandSourceStack> context, Consumer<PrisonGame> action) {
		PrisonGame game = PrisonGame.get();
		if (game == null || game.layout() == null) {
			context.getSource().sendFailure(Component.translatable("commands.mcprison.no_prison"));
			return 0;
		}
		action.accept(game);
		return 1;
	}

	/** Moves the clock forward to the next time the period starts. */
	private static void skipTo(PrisonGame game, String id) {
		long now = game.level().getDayTime();
		long day = now - PrisonSchedule.timeOfDay(now);
		for (int ahead = 0; ahead <= 1; ahead++) {
			for (PrisonSchedule.Entry entry : PrisonSchedule.ENTRIES) {
				long start = day + (long) ahead * PrisonSchedule.DAY + entry.start();
				if (entry.period().id().equals(id) && start > now) {
					game.level().setDayTime(start);
					return;
				}
			}
		}
	}
}
