package io.github.sspanak.tt9.util.chars;

import android.graphics.Paint;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.ToIntFunction;

class Emoji extends Punctuation {
	final private static ArrayList<String> TextEmoticons = new ArrayList<>(Arrays.asList(
		":)", ":D", ":P", ";)", "\\m/", ":-O", ":|", ":("
	));

	final private static ArrayList<ArrayList<String>> Emoji = new ArrayList<>(Arrays.asList(
		// positive
		new ArrayList<>(Arrays.asList(
			"🙂", "😀", "🤣", "🤓", "😎", "😛", "😉"
		)),
		// negative
		new ArrayList<>(Arrays.asList(
			"🙁", "😢", "😭", "😱", "😲", "😳", "😐", "😠"
		)),
		// hands
		new ArrayList<>(Arrays.asList(
			"👍", "👋", "✌️", "👏", "🖖", "🤘", "🤝", "💪", "👎"
		)),
		// emotions
		new ArrayList<>(Arrays.asList(
			"❤", "🤗", "😍", "😘", "😇", "😈", "🍺", "🎉", "🥱", "🤔", "🥶", "😬"
		))
	));

	// KT9 fork: the phiz faces go after the stock emoji (see Phiz). Appending here, instead of editing
	// the upstream list above, keeps that list byte-for-byte upstream's.
	static {
		Emoji.add(Phiz.FACES);
	}

	// KT9 fork: the strip's measurements, so the rows can be packed to fill it (see EmojiRows). Set
	// by SuggestionsBar; null until a strip exists. Volatile because it is set when the keyboard's
	// view is built, and read wherever the emoji are loaded.
	@Nullable private static volatile EmojiRowLayout emojiRowLayout = null;

	public static boolean isGraphic(char ch) {
		return !(ch < 256 || Character.isLetterOrDigit(ch) || Character.isAlphabetic(ch));
	}

	public static boolean isGraphic(int codePoint) {
		return !(codePoint < 256 || Character.isLetterOrDigit(codePoint) || Character.isAlphabetic(codePoint));
	}

	/**
	 * KT9 fork: the emoji page for this press (level 0 is the first emoji press): two of the rows
	 * that the stock emoji, then the phiz faces, are cut into, each fitting the strip (see
	 * EmojiRows). Each further press shows the next page, as upstream steps through its groups.
	 */
	public static ArrayList<String> getEmoji(int level) {
		ArrayList<ArrayList<String>> rows = emojiRows();
		if (rows.isEmpty()) {
			return level == 0 ? new ArrayList<>(TextEmoticons) : new ArrayList<>();
		}

		return EmojiRows.page(rows, level);
	}

	/**
	 * KT9 fork: how many emoji pages there are (see getEmoji). At the last one, a further press keeps
	 * it rather than stepping on (EmojiLanguage.validateEmojiSequence, ModeABC.showEmojiPanel).
	 */
	public static int getMaxEmojiLevel() {
		return Math.max(1, EmojiRows.pageCount(emojiRows().size()));
	}

	/**
	 * KT9 fork: the rows of one emoji page, for the strip to lay out (see EmojiRows: packing a
	 * page's items again gives back the rows it was cut from).
	 */
	@NonNull
	public static ArrayList<ArrayList<String>> packEmojiRows(@NonNull List<String> items, int rowWidth, @NonNull ToIntFunction<String> itemWidth) {
		return EmojiRows.pack(items, rowWidth, itemWidth, Phiz.ONE_ROW);
	}

	/**
	 * KT9 fork: the faces that must fit one row together (see Phiz.ONE_ROW), for the strip to size
	 * the faces by.
	 */
	@NonNull
	public static List<String> getPhizSharingOneRow() {
		return Phiz.ONE_ROW;
	}

	/**
	 * KT9 fork: the rows, packed afresh on every call, which costs little: the strip remembers each
	 * item's width, and there are about fifty items. Packing afresh means a change of font size or
	 * screen width needs no cache to be thrown away.
	 *
	 * Without a strip to measure (none built yet, or not laid out and no screen width known), each
	 * group is one row, as upstream has it, with the faces as the last group. That is never expected
	 * on a phone, where "*" itself first shows the strip, but it keeps the emoji usable if it happens.
	 */
	@NonNull
	private static ArrayList<ArrayList<String>> emojiRows() {
		final Paint paint = new Paint();
		final EmojiRowLayout layout = emojiRowLayout;
		final int width = layout == null ? 0 : layout.getRowWidth();

		if (width <= 0) {
			ArrayList<ArrayList<String>> rows = new ArrayList<>();
			for (ArrayList<String> group : Emoji) {
				ArrayList<ArrayList<String>> single = new ArrayList<>();
				single.add(group);
				ArrayList<String> row = Phiz.drawableFlow(single, paint::hasGlyph);
				if (!row.isEmpty()) {
					rows.add(row);
				}
			}
			return rows;
		}

		return EmojiRows.pack(Phiz.drawableFlow(Emoji, paint::hasGlyph), width, layout::measureItem, Phiz.ONE_ROW);
	}

	/**
	 * KT9 fork: installed by the suggestion strip, so the emoji rows fit it (see EmojiRows).
	 */
	public static void setEmojiRowLayout(@Nullable EmojiRowLayout layout) {
		emojiRowLayout = layout;
	}

	/**
	 * KT9 fork: the cell widths that stretch a packed emoji row to the strip's full width, or null
	 * when it does not fit (see EmojiRows.justify).
	 */
	@Nullable
	public static int[] justifyEmojiRow(@NonNull int[] widths, int rowWidth) {
		return EmojiRows.justify(widths, rowWidth);
	}

	public static boolean isBuiltInEmoji(String emoji) {
		for (ArrayList<String> group : Emoji) {
			if (group.contains(emoji)) {
				return true;
			}
		}

		return false;
	}

	/**
	 * KT9 fork: whether the text is one of the phiz faces (see Phiz).
	 */
	public static boolean isPhiz(String text) {
		return Phiz.contains(text);
	}
}
