package io.github.sspanak.tt9.ime.voice;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.ActivityNotFoundException;

import org.junit.Test;

/** Offline-DC/dumbtt9#2: the voice key must not crash the keyboard when no speech app is installed. */
public class SafeIntentLaunchTest {
	@Test public void noSpeechApp_returnsFalseInsteadOfCrashing() {
		assertFalse(SafeIntentLaunch.tryLaunch(() -> {
			throw new ActivityNotFoundException("No Activity found to handle Intent { act=android.speech.action.RECOGNIZE_SPEECH }");
		}));
	}

	@Test public void speechAppPresent_launchesAndReturnsTrue() {
		final int[] launched = {0};
		assertTrue(SafeIntentLaunch.tryLaunch(() -> launched[0]++));
		assertEquals(1, launched[0]);
	}

	@Test(expected = IllegalStateException.class)
	public void unrelatedFailure_stillPropagates() {
		SafeIntentLaunch.tryLaunch(() -> { throw new IllegalStateException("not a missing-app error"); });
	}
}
