package com.mcprison.gametest;

import com.mcprison.entity.GuardEntity;
import com.mcprison.entity.PrisonerEntity;
import com.mcprison.registry.ModEntities;
import com.mcprison.registry.ModItems;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;

public class PrisonMobTests implements FabricGameTest {
	private static final BlockPos SPOT = new BlockPos(3, 2, 3);

	@GameTest(template = EMPTY_STRUCTURE)
	public void mobsKeepTheirPlaceWhenSaved(GameTestHelper helper) {
		PrisonerEntity prisoner = helper.spawn(ModEntities.PRISONER, SPOT);
		prisoner.assign(4);
		CompoundTag saved = prisoner.saveWithoutId(new CompoundTag());
		PrisonerEntity loaded = ModEntities.PRISONER.create(helper.getLevel());
		loaded.load(saved);
		helper.assertTrue(loaded.getIndex() == 4, "prisoner forgot its cell");
		helper.assertTrue(loaded.getVariant() == prisoner.getVariant(), "prisoner changed its looks");
		helper.succeed();
	}

	@GameTest(template = EMPTY_STRUCTURE)
	public void guardIsKnockedOutInsteadOfDying(GameTestHelper helper) {
		GuardEntity guard = helper.spawn(ModEntities.GUARD, SPOT);
		helper.assertTrue(guard.getMainHandItem().is(ModItems.GUARD_BATON), "guard has no baton");
		guard.hurt(helper.getLevel().damageSources().generic(), 1000.0F);
		helper.assertTrue(guard.isAlive() && guard.isKnockedOut(), "guard was not knocked out");
		GuardEntity loaded = ModEntities.GUARD.create(helper.getLevel());
		loaded.load(guard.saveWithoutId(new CompoundTag()));
		helper.assertTrue(loaded.isKnockedOut(), "knockout was not saved");
		helper.succeed();
	}
}
