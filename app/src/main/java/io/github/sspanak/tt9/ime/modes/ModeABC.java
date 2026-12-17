package io.github.sspanak.tt9.ime.modes;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;

import io.github.sspanak.tt9.hacks.InputType;
import io.github.sspanak.tt9.ime.modes.helpers.AutoSpace;
import io.github.sspanak.tt9.ime.modes.helpers.AutoTextCase;
import io.github.sspanak.tt9.ime.modes.helpers.Sequences;
import io.github.sspanak.tt9.languages.EmojiLanguage;
import io.github.sspanak.tt9.languages.Language;
import io.github.sspanak.tt9.languages.LanguageCollection;
import io.github.sspanak.tt9.languages.LanguageKind;
import io.github.sspanak.tt9.preferences.settings.SettingsStore;
import io.github.sspanak.tt9.util.Text;
import io.github.sspanak.tt9.util.chars.Characters;

class ModeABC extends InputMode {
	private final ArrayList<ArrayList<String>> KEY_CHARACTERS = new ArrayList<>();

	private boolean shouldSelectNextLetter = false;

	// KT9 fork: the selected ABC sub-mode (en/En/EN), stored as a text case. Drives both the status
	// label and the typing case. Defaults to en (all lowercase).
	private int labelCase = CASE_LOWER;

	// text analysis
	@NonNull private final AutoSpace autoSpace;
	@NonNull private final AutoTextCase autoTextCase;
	@Nullable private final InputType inputType;
	private final int textFieldTextCase;

	@Override public int getId() { return MODE_ABC; }
	@Override @NonNull public String toAccessibilityString(@NonNull Context c) { return language.getName() + ", " + language.getAbcString(); }


	protected ModeABC(@NonNull SettingsStore settings, @NonNull Language lang, @Nullable InputType inputType) {
		super(settings, inputType);
		autoSpace = new AutoSpace(settings);
		autoTextCase = new AutoTextCase(settings, new Sequences(), inputType);
		this.inputType = inputType;
		textFieldTextCase = inputType == null ? CASE_UNDEFINED : inputType.determineTextCase();

		setLanguage(lang);
		defaultTextCase();
	}


	/**
	 * KT9 fork: back in the emoji rows and the punctuation panel works as in T9 (the owner asked for
	 * T9's behaviour in en / En / EN, 17 Dec): from any emoji page back goes to the punctuation panel,
	 * and from the punctuation panel back closes it and returns to the text, and nothing is deleted.
	 *
	 * Before, back in either panel reset the mode and returned false, so TypingHandler took the usual
	 * backspace path: it closed the panel AND deleted the character before the cursor. Neither panel
	 * previews its item in the text, so that deletion always took a character the user had typed
	 * earlier. That was left as it was on 15 Dec, when the emoji row first came to ABC; T9 never did
	 * it, and now ABC does not either. Returning true makes TypingHandler reload the suggestions
	 * instead, as it does for T9, which shows the panel below or, when there is none, closes the strip.
	 *
	 * shouldSelectNextLetter is set in both cases, as showEmojiPanel() sets it, so that reloading does
	 * not first "accept" the highlighted emoji or punctuation mark and type it.
	 *
	 * This also covers the punctuation panel opened with key 1 or a single "*": back now closes it
	 * without deleting, as in T9, because it is the same panel. Back while a LETTER is being picked
	 * is unchanged: that letter is shown in the text, and back must still take it away.
	 */
	@Override
	public boolean onBackspace() {
		if (isEmojiPanelShown()) {
			reset();
			digitSequence = seq.CHARS_1_SEQUENCE;
			suggestions = new ArrayList<>(KEY_CHARACTERS.size() > Sequences.CHARS_1_KEY ? KEY_CHARACTERS.get(Sequences.CHARS_1_KEY) : settings.getOrderedKeyChars(language, Sequences.CHARS_1_KEY));
			autoAcceptTimeout = -1; // stays open, as when key 1 or "*" opens it (see onNumber)
			shouldSelectNextLetter = true;
			return true;
		}

		if (isPunctuationPanelShown()) {
			reset();
			shouldSelectNextLetter = true;
			return true;
		}

		if (!suggestions.isEmpty()) {
			reset();
		}

		return false;
	}


	@Override
	public boolean onNumber(int number, boolean hold, int repeat, @NonNull String[] s) {
		return onNumber(number, hold, repeat);
	}


	private boolean onNumber(int number, boolean hold, int repeat) {
		if (hold) {
			reset();
			autoAcceptTimeout = 0;
			digitSequence = String.valueOf(number);
			shouldSelectNextLetter = false;

			ArrayList<String> newSuggestions = new ArrayList<>(1);
			newSuggestions.add(language.getKeyNumeral(number));
			suggestions = newSuggestions;
		} else if (number == Sequences.CHARS_1_KEY && repeat > 0 && (isPunctuationPanelShown() || isEmojiPanelShown()) && showEmojiPanel()) {
			// KT9 fork: a second key-1 press opens the emoji, and each further one steps to the next
			// emoji page, exactly as "*" does (see StarKey), so 1 1 and * * are the same in ABC as they
			// are in T9. The owner asked for it on 17 Dec; before, only "*" did it and key 1 kept
			// stepping through the punctuation. That stepping is still there with the d-pad. Falls
			// through to the usual multi-tap when there are no emoji to show (an email field, or emoji
			// switched off), so key 1 still steps through the punctuation there.
		} else if (repeat > 0 && !suggestions.isEmpty()) {
			// KT9 fork: classic multi-tap for letters — cycle to the next letter and (re)start the accept
			// timer, so the letter commits after the ABC timeout and a later tap starts a fresh letter
			// (e.g. tap A, wait, tap A -> "aa"). The "1" key opens the punctuation panel, which must stay
			// open until the user picks a character, so it never auto-commits.
			autoAcceptTimeout = number == 1 ? -1 : settings.getAutoAcceptTimeoutAbc();
			shouldSelectNextLetter = true;
		} else {
			reset();
			// KT9 fork: classic multi-tap — start the accept timer so the first letter commits after the
			// ABC timeout; tapping the same key again before then cycles to the next letter. The "1" key
			// opens the punctuation panel, which must stay open (no auto-commit) until the user picks.
			autoAcceptTimeout = number == 1 ? -1 : settings.getAutoAcceptTimeoutAbc();
			digitSequence = String.valueOf(number);
			shouldSelectNextLetter = false;

			// KT9 fork: show only the key's letters to pick from, not the digit. The number is still
			// available by holding the key.
			ArrayList<String> newSuggestions = new ArrayList<>(KEY_CHARACTERS.size() > number ? KEY_CHARACTERS.get(number) : settings.getOrderedKeyChars(language, number));
			suggestions = newSuggestions;
		}

		return true;
	}


	/******** EMOJI ROW ********/

	/**
	 * KT9 fork: the emoji and faces that a second "*" opens (see StarKey for why ABC has them).
	 * They are the same rows T9 shows, from the same place, under the same rules T9 uses to decide
	 * whether to show emoji at all: never in an email field, and not when emoji are switched off.
	 *
	 * It is kept as the "11" sequence, T9's own name for the emoji row, so nothing else in ABC can
	 * mistake it for a letter key: onNumber only ever stores one digit. Since 17 Dec the emoji come
	 * in pages of two rows that each fit the strip (see EmojiRows), and every further "*" steps to
	 * the next page, as every further key-1 press does in T9. The page is counted the way T9 counts
	 * it, one more "1" per page ("11" is the first, "111" the second), so the two modes cannot
	 * drift apart, and at the last page a further "*" keeps it, as T9 does
	 * (EmojiLanguage.validateEmojiSequence).
	 *
	 * shouldSelectNextLetter is set, as setLanguage() and setSequence() set it, so that loading the
	 * row does not first "accept" the punctuation mark that was highlighted. The punctuation panel
	 * never previews its mark in the text, so accepting it types nothing; but it does run the
	 * auto-space rules on a mark that was never typed, which can add or remove a space.
	 */
	@Override
	public boolean showEmojiPanel() {
		if (!isEmojiPanelShown()) {
			return loadEmojiRow(0);
		}

		final int next = getEmojiRow() + 1;
		return loadEmojiRow(next < Characters.getMaxEmojiLevel() ? next : getEmojiRow());
	}


	/**
	 * KT9 fork: shows one emoji row (see showEmojiPanel). False when there is none to show: an email
	 * field, emoji switched off, or nothing the phone can draw.
	 */
	private boolean loadEmojiRow(int row) {
		if (isEmailMode || !settings.areEmojisEnabled()) {
			return false;
		}

		ArrayList<String> emoji = new EmojiLanguage(seq).getKeyCharacters(Sequences.CHARS_1_KEY, row);
		if (emoji.isEmpty()) {
			return false;
		}

		reset();
		// not String.repeat(): it needs Android 13, and the TCL Flip 2 runs Android 11
		StringBuilder sequence = new StringBuilder(seq.EMOJI_SEQUENCE);
		for (int i = 0; i < row; i++) {
			sequence.append(Sequences.CHARS_1_KEY);
		}
		digitSequence = sequence.toString();
		suggestions = emoji;
		autoAcceptTimeout = -1; // like the punctuation panel: stays open until OK, a key or back
		shouldSelectNextLetter = true;
		return true;
	}


	@Override
	public boolean isEmojiPanelShown() {
		return seq.startsWithEmojiSequence(digitSequence);
	}


	/** KT9 fork: which emoji row is showing, 0 for the first (see showEmojiPanel). */
	private int getEmojiRow() {
		return Math.max(0, digitSequence.length() - seq.EMOJI_SEQUENCE.length());
	}


	/******** TEXT CASE ********/
	@Override
	protected String adjustSuggestionTextCase(String word, int newTextCase) {
		// KT9 fork: the emoji row is never re-cased. In EN every suggestion is upper-cased, and a
		// face is text: one that held a cased letter would come out changed, and would then no
		// longer match the face list that keeps it whole (Characters.isPhiz).
		if (isEmojiPanelShown()) {
			return word;
		}

		if (language.hasUpperCase()) {
			return newTextCase == CASE_LOWER ? word.toLowerCase(language.getLocale()) : word.toUpperCase(language.getLocale());
		} else {
			return word;
		}
	}


	@Override
	public void determineNextWordTextCase(@Nullable String beforeCursor, int nextDigit) {
		// KT9 fork: the case is driven entirely by which ABC sub-mode is selected (labelCase), so it
		// is consistent no matter how ABC was entered (via "#" or as the default mode):
		//   en (CASE_LOWER)      -> always lowercase
		//   EN (CASE_UPPER)      -> always uppercase
		//   En (CASE_CAPITALIZE) -> auto sentence-casing (capital at sentence start, lower otherwise)
		if (labelCase == CASE_LOWER) {
			textCase = CASE_LOWER;
		} else if (labelCase == CASE_UPPER) {
			textCase = CASE_UPPER;
		} else {
			textCase = autoTextCase.determineNextLetterTextCase(language, textFieldTextCase, beforeCursor);
		}
	}


	/**
	 * KT9 fork: force the ABC sub-mode (en/En/EN) used by the "#" cycle. The selected case is stored
	 * in labelCase, which both the status label and determineNextWordTextCase read from.
	 */
	@Override
	public void applyForcedTextCase(int newTextCase, boolean lock) {
		if (setTextCase(newTextCase)) {
			labelCase = newTextCase;
		}
	}


	@Override
	public int getSelectedTextCase() {
		return labelCase;
	}


	@Override
	public boolean nextTextCase(@Nullable String currentWord, int displayTextCase) {
		if (suggestions.isEmpty()) {
			return super.nextTextCase(currentWord, displayTextCase);
		}

		for (int newTextCase : allowedTextCases) {
			if (newTextCase != textCase && newTextCase != InputMode.CASE_CAPITALIZE) {
				textCase = newTextCase;
				return true;
			}
		}

		return false;
	}


	@Override
	public void skipNextTextCaseDetection() {
		autoTextCase.skipNext();
	}


	/******** AUTO-SPACE ********/
	@Override
	public boolean shouldAddTrailingSpace(@NonNull String previousChars, @NonNull String nextChars, boolean isWordAcceptedManually, int nextKey) {
		return autoSpace.shouldAddTrailingSpace(inputType, this, previousChars, nextChars, isWordAcceptedManually, nextKey);
	}


	@Override
	public boolean shouldAddPrecedingSpace(@NonNull String previousChars) {
		return autoSpace.shouldAddBeforePunctuation(inputType, previousChars);
	}


	@Override
	public boolean shouldDeletePrecedingSpace(@NonNull String previousChars) {
		return autoSpace.shouldDeletePrecedingSpace(inputType, previousChars);
	}


	private void refreshSuggestions() {
		if (digitSequence.isEmpty()) {
			suggestions = new ArrayList<>();
		} else if (isEmojiPanelShown() && loadEmojiRow(getEmojiRow())) {
			// KT9 fork: a language change while the emoji row is open keeps the same row. The branch
			// below would read "11" as key 1 and swap the row for the punctuation panel.
			return;
		} else {
			onNumber(digitSequence.charAt(0) - '0', false, 0);
		}
	}


	@Override
	public boolean setLanguage(@Nullable Language newLanguage) {
		if (newLanguage != null && !newLanguage.hasABC()) {
			return false;
		}

		super.setLanguage(newLanguage);

		autoSpace.setLanguage(newLanguage);

		allowedTextCases.clear();
		allowedTextCases.add(CASE_LOWER);
		if (language.hasUpperCase()) {
			if (settings.getAutoTextCaseAbc() && inputType != null && !inputType.isSpecialized()) {
				allowedTextCases.add(CASE_CAPITALIZE);
			}
			allowedTextCases.add(CASE_UPPER);
		}

		KEY_CHARACTERS.clear();
		if (isEmailMode) {
			// Asian punctuation can not be used in email addresses, so we need to use the English locale.
			Language lang = LanguageKind.isCJK(language) ? LanguageCollection.getByLocale("en") : language;
			KEY_CHARACTERS.add(Characters.orderByList(Characters.Email, settings.getOrderedKeyChars(lang, 0), true));
			KEY_CHARACTERS.add(Characters.orderByList(Characters.Email, settings.getOrderedKeyChars(lang, 1), true));
		}

		refreshSuggestions();
		shouldSelectNextLetter = true; // do not accept any previous suggestions after loading the new ones

		return true;
	}


	@Override
	public void setSequence(@NonNull String sequence) {
		super.setSequence(sequence);
		refreshSuggestions();
		shouldSelectNextLetter = true;
	}


	@Override public void onAcceptSuggestion(@NonNull String w) {
		reset();
	}


	@Override
	public boolean shouldAcceptPreviousSuggestion(String word) {
		return
			!shouldSelectNextLetter
			&& word != null && !word.isEmpty()
			&& !Characters.PLACEHOLDER.equals(word);
	}


	/**
	 * KT9 fork: never on an emoji page. shouldSelectNextLetter is set there to keep the highlighted
	 * item from being accepted when the page loads (see showEmojiPanel), but a key-1 press that opens
	 * or turns a page (see onNumber) must then load that page, not move the highlight along the list
	 * that was showing before, which is what selecting the next suggestion does.
	 */
	@Override
	public boolean shouldSelectNextSuggestion() {
		return shouldSelectNextLetter && !isEmojiPanelShown();
	}


	@Override
	public void reset() {
		super.reset();
		digitSequence = "";
		shouldSelectNextLetter = false;
	}


	@NonNull
	@Override
	public String toString() {
		// KT9 fork: show the language code in the "#"-selected case, e.g. en / En / EN.
		return new Text(language, language.getCode()).toTextCase(labelCase);
	}
}
