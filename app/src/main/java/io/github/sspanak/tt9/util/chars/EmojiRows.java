package io.github.sspanak.tt9.util.chars;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * KT9 fork: cuts the stock emoji and the phiz faces into rows that each fit the suggestion strip,
 * and the rows into pages of two, one page per emoji press.
 *
 * Upstream shows one fixed group per press, whatever its width: on the TCL Flip 2 (240 px) the
 * shorter groups left blank space at the end of the strip and the longer ones ran off its right
 * edge and had to be scrolled. From 14 to 16 Dec the faces and the emoji were instead one long row
 * that scrolled. On 17 Dec the owner asked for rows that do not scroll again, with the stock emoji
 * FIRST and the faces after them, both in their set order. So:
 *
 * 1. The items go in one flow, in order: the stock emoji, then the faces in the order the owner
 *    gave (see Phiz). Nothing is reordered. On 14 Dec the faces were packed by size, which filled
 *    the rows more tightly but moved faces out of the order sent; the order now matters more.
 * 2. Each row takes items from the flow until the next one would not fit, then a new row starts
 *    (next-fit). So the faces begin in whatever space the last emoji row has left, and only then
 *    fill rows of their own; on the Flip the emoji fill their last row, so the faces start a row.
 * 3. Whatever space a row still has left over (always less than the next item needs) is shared out
 *    between its cells by the strip (SuggestionsBar, with justify() below), so no row ends in blank
 *    space.
 *
 * Since 17 Dec the rows are shown two at a time, as a page laid out like the punctuation panel
 * (two rows on screen, up/down between them; see SuggestionsBar). The owner asked for it after
 * seeing the faces one row per press: one row of six emoji per press put the faces eight presses
 * away on the Flip, and two rows per press bring them to the fifth. Every further "*" (or key-1
 * press in T9) steps to the next page, as upstream steps through its groups; at the last page a
 * further press keeps it. A page is cut from the packed rows, so the strip can pack the page's
 * items again and get the same two rows back: next-fit from the start of a row is deterministic.
 *
 * The widths come from the strip itself (EmojiRowLayout), because cell padding, the brand font,
 * the phone font the faces are drawn in and the font-size setting all change them, and the
 * keyboard runs on phones with different screen widths. Fixed rows tuned on one phone would leave
 * gaps or cut-offs on the others.
 *
 * Pure Java, so it can be unit-tested on the JVM.
 */
final class EmojiRows {
	/** How many rows one emoji press shows (see the class comment). */
	static final int ROWS_PER_PAGE = 2;


	private EmojiRows() {}


	/** How many pages, of ROWS_PER_PAGE rows each, the given number of rows makes. */
	static int pageCount(int rows) {
		return (rows + ROWS_PER_PAGE - 1) / ROWS_PER_PAGE;
	}


	/**
	 * The items of one page, in reading order: its first row, then its second. Empty for a page
	 * that does not exist. The last page may hold a single row.
	 */
	@NonNull
	static ArrayList<String> page(@NonNull List<? extends List<String>> rows, int page) {
		ArrayList<String> items = new ArrayList<>();
		if (page < 0) {
			return items;
		}
		for (int r = page * ROWS_PER_PAGE; r < Math.min(rows.size(), (page + 1) * ROWS_PER_PAGE); r++) {
			items.addAll(rows.get(r));
		}
		return items;
	}


	/**
	 * The rows, in the flow's order (see the class comment). An item too wide for the strip on its
	 * own still gets a row of its own, rather than being dropped; that one row then scrolls.
	 *
	 * keepTogether is a run of items that should share one row (Phiz.ONE_ROW): when the run comes up
	 * in the flow, all of it, and it would not fit in what is left of the current row but does fit in
	 * an empty one, the row breaks before it instead of splitting it. Without that, next-fit put the
	 * first of the three faces at the end of a row whenever it alone still fitted there. Anything
	 * else packs as before, and a run that cannot fit even an empty row packs as before too.
	 */
	@NonNull
	static ArrayList<ArrayList<String>> pack(@NonNull List<String> flow, int maxWidth, @NonNull ToIntFunction<String> itemWidth, @NonNull List<String> keepTogether) {
		ArrayList<ArrayList<String>> rows = new ArrayList<>();
		ArrayList<String> row = new ArrayList<>();
		int used = 0;

		for (int i = 0; i < flow.size(); i++) {
			final String item = flow.get(i);
			final int w = itemWidth.applyAsInt(item);
			final int run = runStartingAt(flow, i, keepTogether);
			if (run > 0) {
				int runWidth = 0;
				for (int k = i; k < i + run; k++) {
					runWidth += itemWidth.applyAsInt(flow.get(k));
				}
				if (!row.isEmpty() && used + runWidth > maxWidth && runWidth <= maxWidth) {
					rows.add(row);
					row = new ArrayList<>();
					used = 0;
				}
			}
			if (!row.isEmpty() && used + w > maxWidth) {
				rows.add(row);
				row = new ArrayList<>();
				used = 0;
			}
			row.add(item);
			used += w;
		}

		if (!row.isEmpty()) {
			rows.add(row);
		}

		return rows;
	}


	@NonNull
	static ArrayList<ArrayList<String>> pack(@NonNull List<String> flow, int maxWidth, @NonNull ToIntFunction<String> itemWidth) {
		return pack(flow, maxWidth, itemWidth, new ArrayList<>());
	}


	/** The run's length when the whole of keepTogether starts at this place in the flow, else 0. */
	private static int runStartingAt(@NonNull List<String> flow, int start, @NonNull List<String> keepTogether) {
		if (keepTogether.size() < 2 || start + keepTogether.size() > flow.size()) {
			return 0;
		}
		for (int k = 0; k < keepTogether.size(); k++) {
			if (!keepTogether.get(k).equals(flow.get(start + k))) {
				return 0;
			}
		}
		return keepTogether.size();
	}


	/**
	 * How many pixels each cell of a row gets, so the row spans exactly maxWidth: each cell's own
	 * width plus an equal share of what is left over, the remainder going one pixel at a time to the
	 * first cells. Null when the row does not fit (it is then left to scroll, as upstream does).
	 */
	@Nullable
	static int[] justify(@NonNull int[] widths, int maxWidth) {
		if (widths.length == 0 || maxWidth <= 0) {
			return null;
		}

		int used = 0;
		for (int w : widths) {
			used += w;
		}
		if (used > maxWidth) {
			return null;
		}

		final int extra = maxWidth - used;
		final int share = extra / widths.length;
		int remainder = extra % widths.length;

		int[] justified = new int[widths.length];
		for (int i = 0; i < widths.length; i++) {
			justified[i] = widths[i] + share + (remainder-- > 0 ? 1 : 0);
		}
		return justified;
	}
}
