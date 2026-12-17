package io.github.sspanak.tt9.util.chars;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

/**
 * KT9 fork: "phiz", the text faces picked for the phone (Dec 2026).
 *
 * Where they show: since 17 Dec the second "*" (the first emoji press) shows the stock emoji first,
 * and the faces follow, in the order they were sent, cut into rows that each fit the strip; every
 * further "*" steps to the next page of two rows (see EmojiRows). The owner asked for exactly that:
 * the stock emoji on top, the phiz after them, without scrolling, the way "*" always stepped
 * through the emoji. Before that, from 14 Dec, the faces came FIRST, in one long row scrolled with
 * the D-pad: rows packed to the screen width had put the stock emoji four presses away, and
 * pressing "*" again and again to browse had felt wrong then. With the stock emoji first, the
 * familiar ones are one press away again, and only the faces take further presses.
 *
 * The faces are kept exactly as they were sent. Three were revised on 15 Dec, after the first beta:
 * the duck's eye is now U+25E6 (white bullet), smaller than the U+25CB circle it first had; the
 * shrug is ¯\(ツ)/¯, both arms and no underscores, on purpose (the first version had lost its left
 * arm); and the last face became the snake hieroglyph U+13199, replacing ᓚᘏᗢ (Canadian
 * syllabics), which took far too long to recognise. The snake needs a font with Egyptian
 * hieroglyphs (Android ships Noto Sans Egyptian Hieroglyphs; the HIT has it); on a phone without
 * one, canDraw() drops it rather than showing an empty box.
 *
 * On 16 Dec, after beta4, the owner revised the list again: ☻, <3 and ★ were removed, nine faces
 * were added, and from those ,’: ), (｡•ᴗ•｡) and ヽ(o＾▽＾o)ノ were dropped again. The fifteen
 * left are in the new order the owner gave, which is why the duck no longer comes first.
 * The added faces are plain literals: every character is in the Basic Multilingual Plane and
 * none is a combining mark, so neither reason for an escape below applies. Several use scripts
 * the phone draws from fallback fonts (Yi, Bengali, Lao, Canadian syllabics, fullwidth forms);
 * if a phone lacks one of them, canDraw() leaves that face out of the row instead of showing
 * boxes.
 *
 * The snake is written as an escape: it lies outside the Basic Multilingual Plane, many editor
 * fonts have no glyph for it, and a literal then shows as an empty box that is easy to mistake for
 * damage. The two faces with tilted eyes put a combining accent (U+0300 grave, U+0301 acute) on a
 * bullet; those are escapes too, because an invisible combining mark in a literal is easy to lose
 * or reorder in an editor without anyone noticing.
 *
 * This lives in its own class, not in Emoji, so it can be unit-tested on the JVM. Loading Emoji
 * runs Punctuation's static setup, which creates a Paint, and Paint is only a stub there.
 */
final class Phiz {
	static final ArrayList<String> FACES = new ArrayList<>(Arrays.asList(
		"(•̀ᴗ•́)", "(  •̀⤙•́  )", ">ᴗ<",
		"¯\\(ツ)/¯", "ᕦ(ò_óˇ)ᕤ", "(◦)>",
		"ʕ•ᴥ•ʔ", ">))))(ᐷ", "⚞^. .^⚟",
		"\uD80C\uDD99" /* 𓆙, the snake */, "꒰ঌ(˶ˆᗜˆ˵)໒꒱", "(♡°▽°♡)",
		"(⸝⸝⸝O﹏O⸝⸝⸝)", "(づ｡◕‿‿◕｡)づ", "＼(＾∀＾)メ(＾∀＾)ノ"
	));

	/**
	 * The three faces the owner asked to see on ONE row (17 Dec), the last three of FACES. Two
	 * things keep them together: the rows break before them rather than split them (EmojiRows.pack),
	 * and the strip draws every face small enough for the three to fit its width on that phone
	 * (SuggestionsBar.calibrateFaceSize). Their text is wide, mostly full-width characters, and how
	 * wide differs by phone: on the HIT (Android 8.1) ＼(＾∀＾)メ(＾∀＾)ノ came out about 115 px at the
	 * size that drew it about 92 px on the TCL Flip 2, so one fixed size could not do it.
	 */
	static final List<String> ONE_ROW = Collections.unmodifiableList(Arrays.asList(
		"(⸝⸝⸝O﹏O⸝⸝⸝)", "(づ｡◕‿‿◕｡)づ", "＼(＾∀＾)メ(＾∀＾)ノ"
	));


	private Phiz() {}


	static boolean contains(String text) {
		return FACES.contains(text);
	}


	/**
	 * Every group flattened into one list, in order, keeping only what the phone can draw; the emoji
	 * rows are then cut from it (see EmojiRows). Faces are checked with canDraw(), stock emoji with
	 * the plain glyph check, as upstream does.
	 */
	@NonNull
	static ArrayList<String> drawableFlow(@NonNull List<? extends List<String>> groups, @NonNull Predicate<String> hasGlyph) {
		ArrayList<String> flow = new ArrayList<>();
		for (List<String> group : groups) {
			for (String emoji : group) {
				if (contains(emoji) ? canDraw(emoji, hasGlyph) : hasGlyph.test(emoji)) {
					flow.add(emoji);
				}
			}
		}
		return flow;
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
