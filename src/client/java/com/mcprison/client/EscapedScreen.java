package com.mcprison.client;

import com.mcprison.network.ModNetworking;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Shown when the player gets away: how the escape went, and what to do next. */
public class EscapedScreen extends Screen {
	private static final int LINE_HEIGHT = 14;
	/** Stops a click meant for the game from dismissing the screen. */
	private static final int BUTTON_DELAY = 20;

	private final List<Component> lines;
	private Button newSentence;
	private Button explore;
	private int age;

	public EscapedScreen(ModNetworking.EscapedPayload result) {
		super(Component.translatable("screen.mcprison.escaped.title"));
		String time = String.format("%d:%02d", result.seconds() / 60, result.seconds() % 60);
		this.lines = List.of(
				Component.translatable("screen.mcprison.escaped.days", result.days()),
				Component.translatable("screen.mcprison.escaped.time", time),
				Component.translatable("screen.mcprison.escaped.caught", result.timesCaught()),
				Component.translatable("screen.mcprison.escaped.broken", result.blocksBroken()));
	}

	@Override
	protected void init() {
		int y = this.height / 2 + 50;
		this.newSentence = this.addRenderableWidget(Button.builder(Component.translatable("screen.mcprison.escaped.new_sentence"), button -> {
			ClientPlayNetworking.send(new ModNetworking.NewSentencePayload());
			this.onClose();
		}).bounds(this.width / 2 - 154, y, 150, 20).build());
		this.explore = this.addRenderableWidget(Button.builder(Component.translatable("screen.mcprison.escaped.explore"),
				button -> this.onClose()).bounds(this.width / 2 + 4, y, 150, 20).build());
		this.updateButtons();
	}

	@Override
	public void tick() {
		this.age++;
		this.updateButtons();
	}

	private void updateButtons() {
		this.newSentence.active = this.age >= BUTTON_DELAY;
		this.explore.active = this.age >= BUTTON_DELAY;
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		int centre = this.width / 2;
		int top = this.height / 2 - 80;
		graphics.pose().pushPose();
		graphics.pose().scale(2.0F, 2.0F, 1.0F);
		graphics.drawCenteredString(this.font, this.title.copy().withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), centre / 2, top / 2, 0xFFFFFF);
		graphics.pose().popPose();
		graphics.drawCenteredString(this.font, Component.translatable("screen.mcprison.escaped.subtitle"), centre, top + 26, 0xAAAAAA);
		for (int i = 0; i < this.lines.size(); i++) {
			graphics.drawCenteredString(this.font, this.lines.get(i), centre, top + 50 + i * LINE_HEIGHT, 0xFFFFFF);
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
