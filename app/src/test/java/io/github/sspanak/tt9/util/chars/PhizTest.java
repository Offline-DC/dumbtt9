package io.github.sspanak.tt9.util.chars;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;

/**
 * KT9 fork: the phiz faces, the one emoji row they start, and their glyph check. Emoji itself
 * cannot be loaded here (Punctuation's static setup creates a Paint, which is only a stub on the
 * JVM), so the row is built from the same groups by hand.
 */
public class PhizTest {
	private static final List<String> FACES_AS_SENT = Arrays.asList(
		"(○)>", "☻", "<3", "★",
		">ᴗ<", "¯_(ツ)_/¯", "(•̀ᴗ•́)", "⚞^. .^⚟",
		">))))(ᐷ", ",’: )", "(  •̀⤙•́  )", "ᓚᘏᗢ"
	);

	private static final List<String> SOME_STOCK_EMOJI = Arrays.asList("🙂", "😀", "🤣");

	/** Like Paint.hasGlyph() with full fonts: any single character, but never a multi-character string. */
	private static final Predicate<String> SINGLE_CHARACTERS_ONLY = s -> s.codePointCount(0, s.length()) == 1;


	private static List<List<String>> facesThenStock() {
		List<List<String>> groups = new ArrayList<>();
		groups.add(Phiz.FACES);
		groups.add(SOME_STOCK_EMOJI);
		return groups;
	}


	@Test public void twelveFaces_inTheOrderSent() {
		assertEquals(FACES_AS_SENT, Phiz.FACES);
	}

	@Test public void theRowHasThePhizFirst_thenTheStockEmoji() {
		List<String> expected = new ArrayList<>(FACES_AS_SENT);
		expected.addAll(SOME_STOCK_EMOJI);
		assertEquals(expected, Phiz.drawableRow(facesThenStock(), SINGLE_CHARACTERS_ONLY));
	}

	@Test public void theRow_dropsOnlyWhatCannotBeDrawn() {
		Predicate<String> noArrowNoGrin = s -> SINGLE_CHARACTERS_ONLY.test(s) && !s.equals("⤙") && !s.equals("😀");
		ArrayList<String> row = Phiz.drawableRow(facesThenStock(), noArrowNoGrin);

		assertEquals(13, row.size());
		assertFalse(row.contains("(  •̀⤙•́  )"));
		assertFalse(row.contains("😀"));
		assertEquals("(○)>", row.get(0));
		assertEquals("🙂", row.get(11));
	}

	@Test public void everyFaceIsKept_whenEachOfItsCharactersHasAGlyph() {
		for (String face : FACES_AS_SENT) {
			assertTrue(face, Phiz.canDraw(face, SINGLE_CHARACTERS_ONLY));
		}
	}

	@Test public void wholeStringCheck_wouldHaveDroppedTheMultiCharacterFaces() {
		// The reason Phiz.canDraw exists: upstream's whole-string check rejects these.
		assertFalse(SINGLE_CHARACTERS_ONLY.test("(○)>"));
		assertFalse(SINGLE_CHARACTERS_ONLY.test("ᓚᘏᗢ"));
	}

	@Test public void spacesAndCombiningAccents_areNotChecked() {
		Predicate<String> noSpaceNoAccents = s -> SINGLE_CHARACTERS_ONLY.test(s)
			&& !s.equals(" ") && !s.equals("̀") && !s.equals("́");
		assertTrue(Phiz.canDraw("(•̀ᴗ•́)", noSpaceNoAccents));
		assertTrue(Phiz.canDraw("(  •̀⤙•́  )", noSpaceNoAccents));
		assertTrue(Phiz.canDraw("⚞^. .^⚟", noSpaceNoAccents));
	}

	@Test public void containsOnlyThePhizFaces() {
		assertTrue(Phiz.contains("<3"));
		assertTrue(Phiz.contains("¯_(ツ)_/¯"));
		assertFalse(Phiz.contains("🙂"));
		assertFalse(Phiz.contains(":)"));
		assertFalse(Phiz.contains("¯\\_(ツ)_/¯"));
	}
}
