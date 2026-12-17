package io.github.sspanak.tt9.util.chars;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * KT9 fork: cutting the stock emoji, then the phiz faces, into rows that each fit the strip, in
 * order (see EmojiRows).
 */
public class EmojiRowsTest {
	/** The TCL Flip 2: a 240 px strip, and a stock emoji cell 37 px wide, as measured on 14 Dec. */
	private static final int FLIP_STRIP = 240;
	private static final int FLIP_EMOJI_WIDTH = 37;

	/** Stand-ins for the 36 stock emoji, all as wide as the Flip draws an emoji. */
	private static final List<String> STOCK = new ArrayList<>();
	static {
		for (int i = 0; i < 36; i++) {
			STOCK.add("emoji" + i);
		}
	}

	/**
	 * Faces are wider than emoji and differ from one another. These widths, 45 to 69 px, are made
	 * up: the faces are now drawn in the phone's font, and nobody has measured them in it. They are
	 * close to what the earlier faces measured in the brand font on 14 Dec (most 47 to 69 px).
	 */
	private static final ToIntFunction<String> WIDTHS = s -> {
		if (s.startsWith("emoji")) {
			return FLIP_EMOJI_WIDTH;
		}
		return 45 + (Math.abs(s.hashCode()) % 25);
	};


	private static List<String> stockThenFaces() {
		List<String> flow = new ArrayList<>(STOCK);
		flow.addAll(Phiz.FACES);
		return flow;
	}

	private static int width(List<String> row) {
		int w = 0;
		for (String s : row) {
			w += WIDTHS.applyAsInt(s);
		}
		return w;
	}


	@Test public void theRows_readInExactlyTheOrderGiven_stockEmojiThenFaces() {
		List<String> shown = new ArrayList<>();
		for (ArrayList<String> row : EmojiRows.pack(stockThenFaces(), FLIP_STRIP, WIDTHS)) {
			shown.addAll(row);
		}
		assertEquals(stockThenFaces(), shown);
	}

	@Test public void noRowIsWiderThanTheStrip() {
		for (ArrayList<String> row : EmojiRows.pack(stockThenFaces(), FLIP_STRIP, WIDTHS)) {
			assertTrue(row + " is " + width(row) + " px", width(row) <= FLIP_STRIP);
		}
	}

	@Test public void eachRowEnds_onlyWhenTheNextItemWouldNotFit() {
		ArrayList<ArrayList<String>> rows = EmojiRows.pack(stockThenFaces(), FLIP_STRIP, WIDTHS);
		for (int r = 0; r + 1 < rows.size(); r++) {
			String next = rows.get(r + 1).get(0);
			assertTrue(
				next + " would have fitted after " + rows.get(r),
				width(rows.get(r)) + WIDTHS.applyAsInt(next) > FLIP_STRIP
			);
		}
	}

	@Test public void onTheFlip_theStockEmojiTakeSixRowsOfSix_andTheFacesStartOnTheSeventh() {
		// 6 x 37 = 222 px fits the 240 px strip, a seventh emoji (259 px) does not; 36 emoji fill six
		// rows exactly, so the first face, which needs more than the 18 px left, starts a row.
		ArrayList<ArrayList<String>> rows = EmojiRows.pack(stockThenFaces(), FLIP_STRIP, WIDTHS);
		for (int r = 0; r < 6; r++) {
			assertEquals(STOCK.subList(r * 6, r * 6 + 6), rows.get(r));
		}
		assertEquals(Phiz.FACES.get(0), rows.get(6).get(0));
	}

	@Test public void facesStartInTheLastEmojiRow_whenThereIsRoomLeftInIt() {
		ToIntFunction<String> widths = s -> s.startsWith("e") ? 30 : 50;
		ArrayList<ArrayList<String>> rows = EmojiRows.pack(Arrays.asList("e1", "e2", "e3", "f1", "f2"), 120, widths);
		assertEquals(Arrays.asList(Arrays.asList("e1", "e2", "e3"), Arrays.asList("f1", "f2")), rows);

		rows = EmojiRows.pack(Arrays.asList("e1", "e2", "f1", "f2"), 120, widths);
		assertEquals(Arrays.asList(Arrays.asList("e1", "e2", "f1"), Arrays.asList("f2")), rows);
	}

	@Test public void theThreeFacesThatShareARow_areNeverSplit_whenTheyFitARowTogether() {
		// "a" leaves room for "x" alone, but not for x, y and z: the row breaks before x instead.
		ToIntFunction<String> widths = s -> s.equals("a") ? 50 : 30;
		List<String> together = Arrays.asList("x", "y", "z");
		ArrayList<ArrayList<String>> rows = EmojiRows.pack(Arrays.asList("a", "x", "y", "z"), 100, widths, together);
		assertEquals(Arrays.asList(Arrays.asList("a"), Arrays.asList("x", "y", "z")), rows);

		// without the rule, next-fit would have split them
		assertEquals(Arrays.asList(Arrays.asList("a", "x"), Arrays.asList("y", "z")), EmojiRows.pack(Arrays.asList("a", "x", "y", "z"), 100, widths));
	}

	@Test public void theThreeFacesThatShareARow_packAsUsual_whenTheyCannotFitOneRowAnyway() {
		ToIntFunction<String> widths = s -> 40;
		List<String> together = Arrays.asList("x", "y", "z");
		ArrayList<ArrayList<String>> rows = EmojiRows.pack(Arrays.asList("a", "x", "y", "z"), 100, widths, together);
		assertEquals(Arrays.asList(Arrays.asList("a", "x"), Arrays.asList("y", "z")), rows);
	}

	@Test public void theFacesThatShareARow_areTheLastThree_andEndUpTogetherOnTheLastRow() {
		assertEquals(Phiz.FACES.subList(12, 15), Phiz.ONE_ROW);
		ArrayList<ArrayList<String>> rows = EmojiRows.pack(stockThenFaces(), FLIP_STRIP, WIDTHS, Phiz.ONE_ROW);
		ArrayList<String> last = rows.get(rows.size() - 1);
		assertTrue(String.valueOf(last), last.containsAll(Phiz.ONE_ROW));
	}

	@Test public void anItemTooWideForTheStrip_getsARowOfItsOwn() {
		ToIntFunction<String> widths = s -> s.length() * 10;
		ArrayList<ArrayList<String>> rows = EmojiRows.pack(Arrays.asList("bb", "aaaaaaaaaa", "c"), 50, widths);
		assertEquals(Arrays.asList(Arrays.asList("bb"), Arrays.asList("aaaaaaaaaa"), Arrays.asList("c")), rows);
	}

	@Test public void nothingToShow_noRows() {
		assertTrue(EmojiRows.pack(new ArrayList<>(), FLIP_STRIP, WIDTHS).isEmpty());
	}

	@Test public void onTheFlip_threeEmojiPages_thenTheFacesStartOnTheFourth_whichIsTheFifthStar() {
		ArrayList<ArrayList<String>> rows = EmojiRows.pack(stockThenFaces(), FLIP_STRIP, WIDTHS);
		assertEquals(STOCK.subList(0, 12), EmojiRows.page(rows, 0));
		assertEquals(STOCK.subList(12, 24), EmojiRows.page(rows, 1));
		assertEquals(STOCK.subList(24, 36), EmojiRows.page(rows, 2));
		assertEquals(Phiz.FACES.get(0), EmojiRows.page(rows, 3).get(0));
	}

	@Test public void thePages_holdEveryItemOnce_inOrder() {
		ArrayList<ArrayList<String>> rows = EmojiRows.pack(stockThenFaces(), FLIP_STRIP, WIDTHS);
		List<String> shown = new ArrayList<>();
		for (int p = 0; p < EmojiRows.pageCount(rows.size()); p++) {
			shown.addAll(EmojiRows.page(rows, p));
		}
		assertEquals(stockThenFaces(), shown);
	}

	@Test public void packingAPageAgain_givesBackTheRowsItWasCutFrom() {
		// The strip lays a page out by packing its items again (SuggestionsBar.layoutEmojiPage).
		ArrayList<ArrayList<String>> rows = EmojiRows.pack(stockThenFaces(), FLIP_STRIP, WIDTHS, Phiz.ONE_ROW);
		for (int p = 0; p < EmojiRows.pageCount(rows.size()); p++) {
			List<ArrayList<String>> expected = rows.subList(p * 2, Math.min(rows.size(), p * 2 + 2));
			assertEquals("page " + p, expected, EmojiRows.pack(EmojiRows.page(rows, p), FLIP_STRIP, WIDTHS, Phiz.ONE_ROW));
		}
	}

	@Test public void pageCount_roundsUp_soAnOddLastRowGetsAPageOfItsOwn() {
		assertEquals(0, EmojiRows.pageCount(0));
		assertEquals(1, EmojiRows.pageCount(1));
		assertEquals(1, EmojiRows.pageCount(2));
		assertEquals(2, EmojiRows.pageCount(3));
		assertEquals(Arrays.asList("c"), EmojiRows.page(Arrays.asList(Arrays.asList("a"), Arrays.asList("b"), Arrays.asList("c")), 1));
	}

	@Test public void aPageThatDoesNotExist_isEmpty() {
		List<List<String>> rows = Arrays.asList(Arrays.asList("a"), Arrays.asList("b"));
		assertTrue(EmojiRows.page(rows, 1).isEmpty());
		assertTrue(EmojiRows.page(rows, -1).isEmpty());
	}

	@Test public void justify_sharesTheLeftoverSpace_soTheRowSpansTheStrip() {
		assertArrayEquals(new int[] {35, 34, 34}, EmojiRows.justify(new int[] {30, 30, 30}, 103));
		assertArrayEquals(new int[] {40, 40}, EmojiRows.justify(new int[] {40, 40}, 80));
		assertArrayEquals(new int[] {40, 40, 40, 40, 40, 40}, EmojiRows.justify(new int[] {37, 37, 37, 37, 37, 37}, FLIP_STRIP));
	}

	@Test public void justify_leavesARowThatDoesNotFitAlone() {
		assertNull(EmojiRows.justify(new int[] {100, 100}, 150));
		assertNull(EmojiRows.justify(new int[] {}, 150));
		assertNull(EmojiRows.justify(new int[] {30}, 0));
	}
}
