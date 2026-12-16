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
 * Only "*" changes. A real key-1 press in ABC still steps through the punctuation, because nobody
 * asked to change that key, and it is how ABC has always cycled its characters.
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
	 * @param emojiRowOpen   the ABC emoji row is already showing; another "*" keeps it open, as T9 does
	 * @return true when this "*" should open the emoji row, false when it should do what it always
	 *         did (open the punctuation panel, or step through it)
	 */
	public static boolean opensEmojiRow(boolean isAbc, boolean fromNumeric, boolean punctuationOpen, boolean emojiRowOpen) {
		return isAbc && !fromNumeric && (punctuationOpen || emojiRowOpen);
	}
}
