package io.github.sspanak.tt9.ime.helpers;

/**
 * KT9 fork: what a tap on "*" opens in ABC (en / En / EN).
 *
 * In T9, "*" replays a key-1 press, and two key-1 presses ("11") are the emoji row, so "**" has
 * always opened the faces and emoji there. ABC never had that: key 1 is multi-tap there, so a second
 * "*" only stepped to the next punctuation mark, and the faces were T9-only. Danny asked for the T9
 * behaviour in every ABC case (15 Dec): one "*" is the punctuation panel, a second "*" is the emoji
 * row. Jack's worry was that some people step through punctuation with repeated "*"; Danny chose
 * the emoji row anyway. Stepping still works with the D-pad, and a single "*" is unchanged.
 *
 * Since 17 Dec the emoji come in rows that fit the strip, the stock emoji first and the faces
 * after them, two rows to a page (see EmojiRows), and every further "*" steps to the next page,
 * in ABC as in T9.
 *
 * At first only "*" changed, and a real key-1 press in ABC kept stepping through the punctuation,
 * because nobody had asked to change that key. On 17 Dec the owner asked for key 1 too: a second
 * key-1 press now opens the emoji and each further one turns the page, as "*" does
 * (ModeABC.onNumber). Stepping through the punctuation is left to the d-pad.
 *
 * 123 is left alone on purpose. "*" there borrows ABC for one punctuation pick and then drops back
 * to 123 once the panel closes. The emoji row is not the punctuation panel, so opening it would
 * drop straight back to 123 and close the row again; making 123 work too needs that return to wait
 * for the emoji row as well, and nobody has asked for it yet.
 *
 * Kept as a pure function so the rule can be unit tested without an Android Context, which
 * ModeABC and TypingHandler both need.
 */
public class StarKey {
	private StarKey() {}

	/**
	 * @param isAbc          the current mode is ABC (en / En / EN)
	 * @param fromNumeric    "*" came from 123 and ABC is only borrowed for one punctuation pick
	 * @param punctuationOpen the key-1 punctuation panel is showing
	 * @param emojiRowOpen   an ABC emoji row is already showing; another "*" steps to the next page, as
	 *                       another key-1 press does in T9 (see ModeABC.showEmojiPanel)
	 * @return true when this "*" should open the emoji row, false when it should do what it always
	 *         did (open the punctuation panel, or step through it)
	 */
	public static boolean opensEmojiRow(boolean isAbc, boolean fromNumeric, boolean punctuationOpen, boolean emojiRowOpen) {
		return isAbc && !fromNumeric && (punctuationOpen || emojiRowOpen);
	}
}
