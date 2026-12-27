package com.mcprison.entity;

import com.mcprison.entity.logic.SpotPicker;
import com.mcprison.prison.PrisonCell;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** An inmate who goes wherever the schedule says and does what the period calls for. */
public class PrisonerEntity extends PrisonMob {
	public static final int VARIANTS = 6;

	private static final EntityDataAccessor<Integer> ACTIVITY =
			SynchedEntityData.defineId(PrisonerEntity.class, EntityDataSerializers.INT);
	private static final double ARRIVE_DISTANCE = 0.45;

	private int periodId = Integer.MIN_VALUE;
	private int departureDelay;
	@Nullable
	private BlockPos destination;

	public PrisonerEntity(EntityType<? extends PrisonerEntity> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 20.0)
				.add(Attributes.MOVEMENT_SPEED, 0.25)
				.add(Attributes.FOLLOW_RANGE, PATH_RANGE);
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 6.0F));
		goalSelector.addGoal(2, new RandomLookAroundGoal(this));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(ACTIVITY, PrisonerActivity.IDLE.ordinal());
	}

	@Override
	protected int variantCount() {
		return VARIANTS;
	}

	public PrisonerActivity getActivity() {
		return PrisonerActivity.byId(entityData.get(ACTIVITY));
	}

	private void setActivity(PrisonerActivity activity) {
		entityData.set(ACTIVITY, activity.ordinal());
	}

	@Override
	void tickRoutine(ServerLevel level, PrisonView prison) {
		if (periodId != prison.periodId()) {
			boolean firstTick = periodId == Integer.MIN_VALUE;
			periodId = prison.periodId();
			List<BlockPos> spots = prison.prisonerSpots(getIndex());
			int choice = SpotPicker.pick(getIndex(), periodId, spots.size());
			destination = choice < 0 ? null : spots.get(choice);
			// Set off one after another instead of all on the same tick.
			departureDelay = firstTick || prison.isLockdown() ? 0 : getRandom().nextInt(60);
		}
		if (departureDelay > 0) {
			departureDelay--;
			return;
		}
		PrisonerActivity activity = prison.activity(getIndex());
		if (isSleeping()) {
			if (activity == PrisonerActivity.SLEEP) {
				return;
			}
			stopSleeping();
		}
		if (destination == null) {
			setActivity(PrisonerActivity.IDLE);
			mover.stop();
		} else if (mover.moveTo(destination, prison.isLockdown() ? 1.3 : 1.0, ARRIVE_DISTANCE, true)) {
			perform(activity, prison);
		} else {
			setActivity(PrisonerActivity.IDLE);
		}
	}

	private void perform(PrisonerActivity activity, PrisonView prison) {
		setActivity(activity);
		switch (activity) {
			case WORK -> {
				if ((tickCount + getIndex() * 5) % 24 == 0) {
					swing(InteractionHand.MAIN_HAND);
				}
			}
			// Everyone in line faces the same way.
			case ROLL_CALL -> getLookControl().setLookAt(getX(), getEyeY(), getZ() + 8.0);
			case SLEEP -> goToBed(prison);
			default -> {
			}
		}
	}

	private void goToBed(PrisonView prison) {
		PrisonCell cell = PrisonView.cellOf(prison.layout(), getIndex());
		if (cell == null) {
			return;
		}
		BlockState bed = level().getBlockState(cell.bed());
		if (bed.getBlock() instanceof BedBlock && !bed.getValue(BedBlock.OCCUPIED)) {
			startSleeping(cell.bed());
		}
	}

	@Override
	public void knockOut() {
		if (isSleeping()) {
			stopSleeping();
		}
		super.knockOut();
	}

	@Override
	protected boolean mayLookAround() {
		return super.mayLookAround() && getActivity() != PrisonerActivity.ROLL_CALL;
	}

	@Override
	protected void tickWithoutPrison() {
		super.tickWithoutPrison();
		setActivity(PrisonerActivity.IDLE);
	}
}
