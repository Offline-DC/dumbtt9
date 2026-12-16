package io.github.sspanak.tt9.util.chars;

import android.graphics.Paint;

import java.util.ArrayList;
import java.util.Arrays;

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

	// KT9 fork: the phiz faces go in front of the stock emoji (see Phiz). Prepending here, instead of
	// editing the upstream list above, keeps that list byte-for-byte upstream's.
	static {
		Emoji.add(0, Phiz.FACES);
	}

	public static boolean isGraphic(char ch) {
		return !(ch < 256 || Character.isLetterOrDigit(ch) || Character.isAlphabetic(ch));
	}

	public static boolean isGraphic(int codePoint) {
		return !(codePoint < 256 || Character.isLetterOrDigit(codePoint) || Character.isAlphabetic(codePoint));
	}

	/**
	 * KT9 fork: there is one emoji row, level 0: the phiz faces, then every stock emoji, scrolled
	 * with the D-pad (see Phiz for why it is not one group per press, as upstream has it).
	 */
	public static ArrayList<String> getEmoji(int level) {
		if (level != 0) {
			return new ArrayList<>();
		}

		Paint paint = new Paint();
		ArrayList<String> availableEmoji = Phiz.drawableRow(Emoji, paint::hasGlyph);
		return availableEmoji.isEmpty() ? new ArrayList<>(TextEmoticons) : availableEmoji;
	}

	/**
	 * KT9 fork: one row (see getEmoji), so a further "*" leaves it open instead of stepping on.
	 */
	public static int getMaxEmojiLevel() {
		return 1;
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
