package com.mcprison.entity.logic;

/** Horizontal field-of-view test. */
public final class ViewCone {
	/** Cosine of half of a 130 degree field of view. */
	private static final double HALF_FOV_COS = Math.cos(Math.toRadians(65.0));

	private ViewCone() {
	}

	/**
	 * @param yaw head yaw in Minecraft degrees, where 0 looks towards positive Z
	 * @param dx  target X minus viewer X
	 * @param dz  target Z minus viewer Z
	 */
	public static boolean contains(float yaw, double dx, double dz) {
		double length = Math.sqrt(dx * dx + dz * dz);
		if (length < 1.0E-4) {
			return true;
		}
		double radians = Math.toRadians(yaw);
		double dot = (-Math.sin(radians) * dx + Math.cos(radians) * dz) / length;
		return dot >= HALF_FOV_COS;
	}
}
