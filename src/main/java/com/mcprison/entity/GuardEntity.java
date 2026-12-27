package com.mcprison.entity;

import com.mcprison.entity.logic.GuardBrain;
import com.mcprison.entity.logic.GuardBrain.Mode;
import com.mcprison.entity.logic.ViewCone;
import com.mcprison.game.Offence;
import com.mcprison.registry.ModItems;
import com.mcprison.registry.ModSounds;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

/** Patrols the prison, chases players who are breaking out and brings them back to their cell. */
public class GuardEntity extends PrisonMob {
	public static final int VARIANTS = 3;

	private static final EntityDataAccessor<Integer> MODE =
			SynchedEntityData.defineId(GuardEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> RIOT_GEAR =
			SynchedEntityData.defineId(GuardEntity.class, EntityDataSerializers.BOOLEAN);

	private static final double PATROL_SPEED = 0.67;
	private static final double SWEEP_SPEED = 0.88;
	private static final double INVESTIGATE_SPEED = 0.8;
	private static final double CHASE_SPEED = 1.0;
	private static final double LOCKDOWN_CHASE_SPEED = 1.05;
	private static final double CATCH_REACH = 0.45;
	private static final double HEARING_RANGE_SQR = 24.0 * 24.0;
	private static final int PATROL_PAUSE_TICKS = 30;
	private static final int POST_HOLD_TICKS = 100;

	private final GuardBrain brain = new GuardBrain();
	@Nullable
	private UUID suspectId;
	@Nullable
	private BlockPos lastKnown;
	private int patrolStep = -1;
	private int lockdownStep = -1;
	private int pauseTicks;
	private long lastHeard;
	private boolean arrived;

	public GuardEntity(EntityType<? extends GuardEntity> type, Level level) {
		super(type, level);
		setItemSlot(EquipmentSlot.MAINHAND, baton());
		setDropChance(EquipmentSlot.MAINHAND, 0.0F);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 40.0)
				.add(Attributes.MOVEMENT_SPEED, 0.34)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.5)
				.add(Attributes.STEP_HEIGHT, 1.0)
				.add(Attributes.FOLLOW_RANGE, PATH_RANGE);
	}

	private static ItemStack baton() {
		return new ItemStack(ModItems.GUARD_BATON);
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(1, new RandomLookAroundGoal(this));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(MODE, Mode.PATROL.ordinal());
		builder.define(RIOT_GEAR, false);
	}

	@Override
	protected int variantCount() {
		return VARIANTS;
	}

	public Mode getMode() {
		return Mode.byId(entityData.get(MODE));
	}

	/** True for the whole lockdown, including while this guard is chasing someone. */
	public boolean hasRiotGear() {
		return entityData.get(RIOT_GEAR);
	}

	@Override
	void tickRoutine(ServerLevel level, PrisonView prison) {
		boolean lockdown = prison.isLockdown();
		entityData.set(RIOT_GEAR, lockdown);

		ServerPlayer suspect = findSuspect(level, prison, lockdown);
		boolean visible = suspect != null && perceives(suspect, lockdown);
		boolean offending = visible && prison.game().offence(suspect) != Offence.NONE;
		Mode before = brain.mode();
		boolean engaged = before == Mode.CHASE || before == Mode.SEARCH;
		if (visible && (offending || engaged)) {
			lastKnown = suspect.blockPosition();
		}
		boolean noise = !engaged && hearsCrime(level, prison);

		Mode mode = brain.tick(new GuardBrain.Senses(visible,
				suspect == null ? Double.MAX_VALUE : distanceTo(suspect),
				offending, suspect != null && suspect.isCrouching(), lockdown, noise, arrived));
		if (mode != before) {
			onModeChanged(level, mode, suspect);
		}
		if (mode == Mode.CHASE && suspect == null) {
			standDown(lockdown);
			mode = brain.mode();
		}
		entityData.set(MODE, mode.ordinal());

		switch (mode) {
			case PATROL -> patrol(prison);
			case LOCKDOWN -> sweep(prison);
			case INVESTIGATE, SEARCH -> arrived = lastKnown == null
					|| mover.moveTo(lastKnown, mode == Mode.SEARCH ? CHASE_SPEED : INVESTIGATE_SPEED, 1.5, false);
			case CHASE -> chase(prison, suspect, visible, lockdown);
		}
	}

	/** The player being chased or, when there is none, the nearest player who is up to something. */
	@Nullable
	private ServerPlayer findSuspect(ServerLevel level, PrisonView prison, boolean lockdown) {
		if (suspectId != null) {
			if (level.getPlayerByUUID(suspectId) instanceof ServerPlayer player && prison.game().isPrisoner(player)
					&& !(prison.game().offence(player) == Offence.NONE && prison.isBackInCell(player))) {
				return player;
			}
			suspectId = null;
		}
		double range = GuardBrain.sightRange(lockdown);
		ServerPlayer nearest = null;
		double nearestDistance = range * range;
		for (ServerPlayer player : level.players()) {
			double distance = distanceToSqr(player);
			if (distance < nearestDistance && prison.game().offence(player) != Offence.NONE) {
				nearest = player;
				nearestDistance = distance;
			}
		}
		return nearest;
	}

	private boolean perceives(ServerPlayer player, boolean lockdown) {
		double range = GuardBrain.sightRange(lockdown);
		if (distanceToSqr(player) > range * range) {
			return false;
		}
		boolean close = distanceTo(player) <= GuardBrain.POINT_BLANK && !player.isCrouching();
		boolean facing = close || brain.mode() == Mode.CHASE
				|| ViewCone.contains(getYHeadRot(), player.getX() - getX(), player.getZ() - getZ());
		return facing && canSee(player);
	}

	private boolean hearsCrime(ServerLevel level, PrisonView prison) {
		BlockPos crime = lastHeard == 0 ? null : prison.crimeSince(lastHeard);
		lastHeard = level.getGameTime();
		if (crime == null || crime.distToCenterSqr(position()) > HEARING_RANGE_SQR) {
			return false;
		}
		lastKnown = crime;
		return true;
	}

	private void onModeChanged(ServerLevel level, Mode mode, @Nullable ServerPlayer suspect) {
		arrived = false;
		pauseTicks = 0;
		if (mode == Mode.CHASE && suspect != null) {
			suspectId = suspect.getUUID();
			level.sendParticles(ParticleTypes.ANGRY_VILLAGER, getX(), getEyeY() + 0.6, getZ(), 1, 0, 0, 0, 0);
			playWhistle();
		} else if (mode == Mode.PATROL || mode == Mode.LOCKDOWN) {
			suspectId = null;
			lastKnown = null;
		}
	}

	private void playWhistle() {
		playSound(ModSounds.GUARD_WHISTLE, 1.0F, 0.95F + getRandom().nextFloat() * 0.1F);
	}

	private void patrol(PrisonView prison) {
		List<BlockPos> route = prison.patrolRoute(getIndex());
		if (route.isEmpty()) {
			mover.stop();
			return;
		}
		if (patrolStep < 0) {
			patrolStep = 0;
		}
		patrolStep %= route.size();
		if (visit(route.get(patrolStep), PATROL_SPEED, PATROL_PAUSE_TICKS)) {
			patrolStep++;
		}
	}

	/**
	 * Lockdown: every other guard runs to a post, starting with the exits, and holds it. The rest
	 * sweep from post to post at a run.
	 */
	private void sweep(PrisonView prison) {
		List<BlockPos> posts = prison.lockdownPosts();
		if (posts.isEmpty()) {
			patrol(prison);
			return;
		}
		boolean holdsPost = getIndex() % 2 == 0;
		if (holdsPost) {
			mover.moveTo(posts.get(getIndex() / 2 % posts.size()), CHASE_SPEED, 1.0, true);
			return;
		}
		if (lockdownStep < 0) {
			lockdownStep = getIndex();
		}
		lockdownStep %= posts.size();
		if (visit(posts.get(lockdownStep), SWEEP_SPEED, POST_HOLD_TICKS)) {
			lockdownStep++;
		}
	}

	/** Walks to a place and waits there; true once the wait is over. */
	private boolean visit(BlockPos pos, double speed, int waitTicks) {
		if (pauseTicks > 0) {
			return --pauseTicks == 0;
		}
		if (mover.moveTo(pos, speed, 1.0, true)) {
			pauseTicks = waitTicks;
		}
		return false;
	}

	private void chase(PrisonView prison, ServerPlayer suspect, boolean visible, boolean lockdown) {
		if (visible) {
			getLookControl().setLookAt(suspect, 30.0F, 30.0F);
		}
		if (canCatch(suspect)) {
			swing(InteractionHand.MAIN_HAND);
			mover.stop();
			prison.game().capture(suspect, this);
			// The capture also ends any lockdown.
			standDownNearby(suspect, prison.isLockdown());
			return;
		}
		BlockPos target = visible || lastKnown == null ? suspect.blockPosition() : lastKnown;
		mover.moveTo(target, lockdown ? LOCKDOWN_CHASE_SPEED : CHASE_SPEED, 0.3, false);
	}

	/** Within arm's reach with nothing solid between; bars and closed doors protect the player. */
	private boolean canCatch(ServerPlayer player) {
		return getBoundingBox().inflate(CATCH_REACH, 0.2, CATCH_REACH).intersects(player.getBoundingBox())
				&& level().clip(new ClipContext(getEyePosition(), player.getEyePosition(),
						ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
	}

	private void standDownNearby(ServerPlayer caught, boolean lockdown) {
		for (GuardEntity guard : level().getEntitiesOfClass(GuardEntity.class, getBoundingBox().inflate(96.0))) {
			if (guard == this || caught.getUUID().equals(guard.suspectId)) {
				guard.standDown(lockdown);
			}
		}
	}

	/** Drops the current suspect and goes back to patrol, or to lockdown duty. */
	public void standDown(boolean lockdown) {
		brain.calm(lockdown);
		suspectId = null;
		lastKnown = null;
		arrived = false;
		pauseTicks = 0;
		lastHeard = level().getGameTime();
		entityData.set(MODE, brain.mode().ordinal());
		mover.stop();
	}

	@Override
	public boolean hurt(DamageSource source, float amount) {
		boolean hurt = super.hurt(source, amount);
		PrisonView prison = prison();
		if (hurt && !isKnockedOut() && source.getEntity() instanceof ServerPlayer player && prison != null
				&& prison.game().isPrisoner(player)) {
			suspectId = player.getUUID();
			lastKnown = player.blockPosition();
			brain.provoke();
		}
		return hurt;
	}

	@Override
	public void knockOut() {
		super.knockOut();
		standDown(false);
	}

	@Override
	protected void tickWithoutPrison() {
		super.tickWithoutPrison();
		if (brain.mode() != Mode.PATROL) {
			standDown(false);
		}
		entityData.set(RIOT_GEAR, false);
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putInt("PatrolStep", patrolStep);
		tag.putInt("LockdownStep", lockdownStep);
		tag.putLong("LastHeard", lastHeard);
		if (suspectId != null && brain.mode() == Mode.CHASE) {
			tag.putUUID("Suspect", suspectId);
		}
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		patrolStep = tag.contains("PatrolStep") ? tag.getInt("PatrolStep") : -1;
		lockdownStep = tag.contains("LockdownStep") ? tag.getInt("LockdownStep") : -1;
		lastHeard = tag.getLong("LastHeard");
		if (tag.hasUUID("Suspect")) {
			suspectId = tag.getUUID("Suspect");
			brain.provoke();
		}
		if (getMainHandItem().isEmpty()) {
			setItemSlot(EquipmentSlot.MAINHAND, baton());
		}
	}
}
