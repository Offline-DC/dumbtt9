package io.github.sspanak.tt9.ime.voice;

import android.content.ActivityNotFoundException;

/**
 * Starts an activity launch that may have no receiver on this device. Kept free of Context so the
 * "nobody answers" path can be unit-tested on the JVM (Offline-DC/dumbtt9#2).
 */
final class SafeIntentLaunch {
	private SafeIntentLaunch() {}

	/**
	 * Runs {@code launch}. Returns false, instead of throwing, when no installed app handles the
	 * intent (TCL flips have no speech recognizer). Any other exception still propagates.
	 */
	static boolean tryLaunch(Runnable launch) {
		try {
			launch.run();
			return true;
		} catch (ActivityNotFoundException e) {
			return false;
		}
	}
}
