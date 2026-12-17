package io.github.sspanak.tt9.ime.helpers;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * What a tap on "*" opens. The arguments are, in order: the mode is ABC, "*" came from 123, the
 * punctuation panel is open, the ABC emoji row is open.
 */
public class StarKeyTest {
	@Test public void inAbc_theFirstStar_stillOpensThePunctuation() {
		assertFalse(StarKey.opensEmojiRow(true, false, false, false));
	}

	@Test public void inAbc_aSecondStar_opensTheEmojiRow() {
		assertTrue(StarKey.opensEmojiRow(true, false, true, false));
	}

	@Test public void inAbc_aThirdStar_isAnEmojiPressToo_whichStepsToTheNextRow() {
		// The step itself is ModeABC.showEmojiPanel()'s; this only checks "*" is sent there.
		assertTrue(StarKey.opensEmojiRow(true, false, false, true));
	}

	@Test public void from123_aSecondStar_stillStepsThroughThePunctuation() {
		assertFalse(StarKey.opensEmojiRow(true, true, true, false));
	}

	@Test public void inT9_starIsLeftToT9sOwnKeyOneHandling() {
		assertFalse(StarKey.opensEmojiRow(false, false, true, false));
		assertFalse(StarKey.opensEmojiRow(false, false, false, false));
	}
}
