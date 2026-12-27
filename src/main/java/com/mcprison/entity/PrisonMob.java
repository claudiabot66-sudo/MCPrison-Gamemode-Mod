package com.mcprison.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Shared behaviour of the people living and working in the prison. */
public abstract class PrisonMob extends PathfinderMob {
	public static final int KNOCKOUT_TICKS = 600;
	/** Long enough to plan one path across the whole prison. */
	protected static final double PATH_RANGE = 192.0;

	private static final EntityDataAccessor<Integer> VARIANT =
			SynchedEntityData.defineId(PrisonMob.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> KNOCKED_OUT =
			SynchedEntityData.defineId(PrisonMob.class, EntityDataSerializers.BOOLEAN);

	protected final PathMover mover = new PathMover(this);
	private final DoorHandler doors = new DoorHandler(this);
	private int index;
	private int knockoutTicks;

	protected PrisonMob(EntityType<? extends PrisonMob> type, Level level) {
		super(type, level);
		setPersistenceRequired();
	}

	protected abstract int variantCount();

	/** Runs the mob's schedule for one tick. Not called while it is knocked out. */
	abstract void tickRoutine(ServerLevel level, PrisonView prison);

	/** Called when there is no prison here, for example after using a spawn egg in the overworld. */
	protected void tickWithoutPrison() {
		mover.stop();
	}

	/** Assigns the mob its place in the prison. Call before adding it to the level. */
	public void assign(int index) {
		this.index = index;
		setVariant(Math.floorMod(index, variantCount()));
	}

	public int getIndex() {
		return index;
	}

	public int getVariant() {
		return Math.floorMod(entityData.get(VARIANT), variantCount());
	}

	public void setVariant(int variant) {
		entityData.set(VARIANT, variant);
	}

	public boolean isKnockedOut() {
		return entityData.get(KNOCKED_OUT);
	}

	@Nullable
	PrisonView prison() {
		return level() instanceof ServerLevel level ? PrisonView.find(level, blockPosition()) : null;
	}

	boolean mayOpenDoor(BlockPos pos) {
		PrisonView prison = prison();
		return prison != null && prison.mayOpenDoor(this, pos);
	}

	/** Line of sight that, unlike the vanilla check, passes through bars and glass. */
	public boolean canSee(Entity target) {
		Vec3 from = getEyePosition();
		return sightClear(from, target.getEyePosition())
				|| sightClear(from, target.position().add(0.0, target.getBbHeight() * 0.4, 0.0));
	}

	private boolean sightClear(Vec3 from, Vec3 to) {
		return level().clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, this))
				.getType() == HitResult.Type.MISS;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(VARIANT, 0);
		builder.define(KNOCKED_OUT, false);
	}

	@Override
	protected PathNavigation createNavigation(Level level) {
		return new PrisonNavigation(this, level);
	}

	@Override
	protected void customServerAiStep() {
		super.customServerAiStep();
		if (knockoutTicks > 0) {
			mover.stop();
			if (--knockoutTicks == 0) {
				entityData.set(KNOCKED_OUT, false);
				onWakeUp();
			}
			return;
		}
		PrisonView prison = prison();
		if (prison == null) {
			tickWithoutPrison();
		} else {
			tickRoutine((ServerLevel) level(), prison);
		}
		doors.tick();
	}

	@Override
	public void aiStep() {
		updateSwingTime();
		super.aiStep();
	}

	/** Losing all health knocks the mob out for a while, so the prison never runs out of people. */
	@Override
	public boolean hurt(DamageSource source, float amount) {
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return super.hurt(source, amount);
		}
		if (level().isClientSide || isKnockedOut()) {
			return false;
		}
		if (amount >= getHealth()) {
			// A token hit, so that hurt sounds, knockback and the damage cooldown still apply.
			boolean hurt = super.hurt(source, Math.min(0.01F, getHealth() / 2.0F));
			if (hurt) {
				// Whoever knocked them out can take what they were carrying, such as a guard's keycard.
				dropFromLootTable(source, true);
				knockOut();
			}
			return hurt;
		}
		return super.hurt(source, amount);
	}

	public void knockOut() {
		knockoutTicks = KNOCKOUT_TICKS;
		entityData.set(KNOCKED_OUT, true);
		setHealth(getMaxHealth());
		mover.stop();
	}

	protected void onWakeUp() {
	}

	/** Whether the mob may glance around; false while it sleeps or stands to attention. */
	protected boolean mayLookAround() {
		return !isKnockedOut() && !isSleeping();
	}

	@Override
	protected void updateControlFlags() {
		super.updateControlFlags();
		goalSelector.setControlFlag(Goal.Flag.LOOK, mayLookAround());
	}

	/** Mobs slip past one another; otherwise two of them can block a doorway for good. */
	@Override
	protected void doPush(Entity entity) {
		if (!(entity instanceof PrisonMob)) {
			super.doPush(entity);
		}
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean requiresCustomPersistence() {
		return true;
	}

	@Override
	public boolean removeWhenFarAway(double distanceSqr) {
		return false;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.PLAYER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.PLAYER_DEATH;
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putInt("PrisonIndex", index);
		tag.putInt("Variant", getVariant());
		tag.putInt("KnockoutTicks", knockoutTicks);
		doors.save(tag);
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		index = tag.getInt("PrisonIndex");
		setVariant(tag.getInt("Variant"));
		knockoutTicks = tag.getInt("KnockoutTicks");
		entityData.set(KNOCKED_OUT, knockoutTicks > 0);
		doors.load(tag);
	}
}
