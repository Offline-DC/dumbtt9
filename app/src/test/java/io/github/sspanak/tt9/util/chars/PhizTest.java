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
 * KT9 fork: the phiz faces, their place after the stock emoji, and their glyph check. Emoji itself
 * cannot be loaded here (Punctuation's static setup creates a Paint, which is only a stub on the
 * JVM), so the flow is built from the same groups by hand. How the flow is cut into rows is
 * EmojiRowsTest's.
 */
public class PhizTest {
	/** 𓆙, U+13199: one character, but two Java chars (a surrogate pair). */
	private static final String SNAKE = "\uD80C\uDD99";

	private static final List<String> FACES_AS_SENT = Arrays.asList(
		"(•̀ᴗ•́)", "(  •̀⤙•́  )", ">ᴗ<",
		"¯\\(ツ)/¯", "ᕦ(ò_óˇ)ᕤ", "(◦)>",
		"ʕ•ᴥ•ʔ", ">))))(ᐷ", "⚞^. .^⚟",
		SNAKE, "꒰ঌ(˶ˆᗜˆ˵)໒꒱", "(♡°▽°♡)",
		"(⸝⸝⸝O﹏O⸝⸝⸝)", "(づ｡◕‿‿◕｡)づ", "＼(＾∀＾)メ(＾∀＾)ノ"
	);

	private static final List<String> SOME_STOCK_EMOJI = Arrays.asList("🙂", "😀", "🤣");

	/** Like Paint.hasGlyph() with full fonts: any single character, but never a multi-character string. */
	private static final Predicate<String> SINGLE_CHARACTERS_ONLY = s -> s.codePointCount(0, s.length()) == 1;


	private static List<List<String>> stockThenFaces() {
		List<List<String>> groups = new ArrayList<>();
		groups.add(SOME_STOCK_EMOJI);
		groups.add(Phiz.FACES);
		return groups;
	}


	@Test public void fifteenFaces_inTheOrderSent() {
		assertEquals(FACES_AS_SENT, Phiz.FACES);
	}

	@Test public void theFlowHasTheStockEmojiFirst_thenThePhiz_inTheOrderSent() {
		List<String> expected = new ArrayList<>(SOME_STOCK_EMOJI);
		expected.addAll(FACES_AS_SENT);
		assertEquals(expected, Phiz.drawableFlow(stockThenFaces(), SINGLE_CHARACTERS_ONLY));
	}

	@Test public void theFlow_dropsOnlyWhatCannotBeDrawn() {
		Predicate<String> noArrowNoGrin = s -> SINGLE_CHARACTERS_ONLY.test(s) && !s.equals("⤙") && !s.equals("😀");
		ArrayList<String> flow = Phiz.drawableFlow(stockThenFaces(), noArrowNoGrin);

		assertEquals(16, flow.size());
		assertFalse(flow.contains("(  •̀⤙•́  )"));
		assertFalse(flow.contains("😀"));
		assertEquals("🙂", flow.get(0));
		assertEquals("🤣", flow.get(1));
		assertEquals("(•̀ᴗ•́)", flow.get(2));
		assertEquals(">ᴗ<", flow.get(3));
	}

	@Test public void everyFaceIsKept_whenEachOfItsCharactersHasAGlyph() {
		for (String face : FACES_AS_SENT) {
			assertTrue(face, Phiz.canDraw(face, SINGLE_CHARACTERS_ONLY));
		}
	}

	@Test public void wholeStringCheck_wouldHaveDroppedTheMultiCharacterFaces() {
		// The reason Phiz.canDraw exists: upstream's whole-string check rejects these.
		assertFalse(SINGLE_CHARACTERS_ONLY.test("(◦)>"));
		assertFalse(SINGLE_CHARACTERS_ONLY.test("¯\\(ツ)/¯"));
	}

	@Test public void theSnake_isCheckedAsOneCharacter_notAsTwoHalves() {
		// Only the whole snake has a glyph; either half of its surrogate pair on its own does not.
		assertTrue(Phiz.canDraw(SNAKE, s -> s.equals(SNAKE)));
		assertFalse(Phiz.canDraw(SNAKE, s -> false));
	}

	@Test public void spacesAndCombiningAccents_areNotChecked() {
		Predicate<String> noSpaceNoAccents = s -> SINGLE_CHARACTERS_ONLY.test(s)
			&& !s.equals(" ") && !s.equals("̀") && !s.equals("́");
		assertTrue(Phiz.canDraw("(•̀ᴗ•́)", noSpaceNoAccents));
		assertTrue(Phiz.canDraw("(  •̀⤙•́  )", noSpaceNoAccents));
		assertTrue(Phiz.canDraw("⚞^. .^⚟", noSpaceNoAccents));
	}

	@Test public void containsOnlyThePhizFaces() {
		assertTrue(Phiz.contains(">))))(ᐷ"));
		assertTrue(Phiz.contains("¯\\(ツ)/¯"));
		assertTrue(Phiz.contains(SNAKE));
		assertFalse(Phiz.contains("🙂"));
		assertFalse(Phiz.contains(":)"));
		assertFalse(Phiz.contains("¯\\_(ツ)_/¯"));
		// the versions replaced on 15 Dec
		assertFalse(Phiz.contains("(○)>"));
		assertFalse(Phiz.contains("¯_(ツ)_/¯"));
		assertFalse(Phiz.contains("ᓚᘏᗢ"));
		// the three removed on 16 Dec
		assertFalse(Phiz.contains("☻"));
		assertFalse(Phiz.contains("<3"));
		assertFalse(Phiz.contains("★"));
		// added on 16 Dec, then dropped again the same day
		assertFalse(Phiz.contains(",’: )"));
		assertFalse(Phiz.contains("(｡•ᴗ•｡)"));
		assertFalse(Phiz.contains("ヽ(o＾▽＾o)ノ"));
	}
}
