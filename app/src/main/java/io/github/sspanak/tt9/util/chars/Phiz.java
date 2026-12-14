package io.github.sspanak.tt9.util.chars;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;

/**
 * KT9 fork: "phiz", the text faces picked for the phone (Dec 2026).
 *
 * The second "*" (the first emoji press) opens ONE row: these faces first, in the order they were
 * sent, then every stock emoji, and the user scrolls along it with the D-pad (see Emoji.getEmoji).
 * Upstream instead shows one emoji group per press, and stepping through rows with "*" was tried
 * first and dropped on the TCL Flip 2: fixed rows either ran off the edge or left blank space,
 * rows packed to the screen width still put the stock emoji four presses away, and pressing "*"
 * again and again to browse felt wrong. A row that scrolls has neither problem.
 *
 * The faces are kept exactly as they were sent, so the shrug has no backslash on purpose. The two
 * faces with tilted eyes put a combining accent (U+0300 grave, U+0301 acute) on a bullet; those are
 * written as escapes, because an invisible combining mark in a literal is easy to lose or reorder
 * in an editor without anyone noticing.
 *
 * This lives in its own class, not in Emoji, so it can be unit-tested on the JVM. Loading Emoji
 * runs Punctuation's static setup, which creates a Paint, and Paint is only a stub there.
 */
final class Phiz {
	static final ArrayList<String> FACES = new ArrayList<>(Arrays.asList(
		"(○)>", "☻", "<3", "★",
		">ᴗ<", "¯_(ツ)_/¯", "(•̀ᴗ•́)", "⚞^. .^⚟",
		">))))(ᐷ", ",’: )", "(  •̀⤙•́  )", "ᓚᘏᗢ"
	));

	private Phiz() {}


	static boolean contains(String text) {
		return FACES.contains(text);
	}


	/**
	 * The one emoji row: every group flattened, in order, keeping only what the phone can draw.
	 * Faces are checked with canDraw(), stock emoji with the plain glyph check, as upstream does.
	 */
	@NonNull
	static ArrayList<String> drawableRow(@NonNull List<? extends List<String>> groups, @NonNull Predicate<String> hasGlyph) {
		ArrayList<String> row = new ArrayList<>();
		for (List<String> group : groups) {
			for (String emoji : group) {
				if (contains(emoji) ? canDraw(emoji, hasGlyph) : hasGlyph.test(emoji)) {
					row.add(emoji);
				}
			}
		}
		return row;
	}


	/**
	 * Whether the phone can draw the face, given the "has a glyph" check (Paint.hasGlyph on the
	 * phone).
	 *
	 * Upstream checks an emoji by calling hasGlyph() on the whole string. That cannot be used for a
	 * face. For a string of several characters, hasGlyph() is true only when the font draws the
	 * whole string as ONE glyph (a flag from two regional indicators, a ZWJ family), so it is false
	 * for every multi-character face, and every face would be filtered out. A face is kept instead
	 * when each of its characters has a glyph, which is what decides whether it shows as text or as
	 * tofu boxes.
	 *
	 * Spaces and combining marks are skipped: a space has nothing to draw, and a glyph check on a
	 * lone combining accent says little about whether it renders over its base, so a face is never
	 * dropped because of one.
	 */
	static boolean canDraw(@NonNull String face, @NonNull Predicate<String> hasGlyph) {
		for (int i = 0; i < face.length(); ) {
			final int codePoint = face.codePointAt(i);
			i += Character.charCount(codePoint);

			final int type = Character.getType(codePoint);
			if (
				Character.isWhitespace(codePoint)
				|| type == Character.NON_SPACING_MARK
				|| type == Character.COMBINING_SPACING_MARK
				|| type == Character.ENCLOSING_MARK
			) {
				continue;
			}

			if (!hasGlyph.test(new String(Character.toChars(codePoint)))) {
				return false;
			}
		}

		return true;
	}
}
