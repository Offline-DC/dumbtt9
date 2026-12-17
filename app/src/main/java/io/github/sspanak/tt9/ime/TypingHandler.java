package io.github.sspanak.tt9.ime;

import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.inputmethod.EditorInfo;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;

import io.github.sspanak.tt9.commands.CmdSuggestionNext;
import io.github.sspanak.tt9.db.words.DictionaryLoader;
import io.github.sspanak.tt9.hacks.InputType;
import io.github.sspanak.tt9.ime.helpers.CursorOps;
import io.github.sspanak.tt9.ime.helpers.InputConnectionAsync;
import io.github.sspanak.tt9.ime.helpers.InputModeValidator;
import io.github.sspanak.tt9.ime.helpers.Key;
import io.github.sspanak.tt9.ime.helpers.StarKey;
import io.github.sspanak.tt9.ime.helpers.SuggestionOps;
import io.github.sspanak.tt9.ime.helpers.TextField;
import io.github.sspanak.tt9.ime.helpers.TextSelection;
import io.github.sspanak.tt9.ime.mindreader.MindReader;
import io.github.sspanak.tt9.ime.modes.InputMode;
import io.github.sspanak.tt9.ime.modes.InputModeKind;
import io.github.sspanak.tt9.languages.Language;
import io.github.sspanak.tt9.languages.LanguageCollection;
import io.github.sspanak.tt9.languages.LanguageKind;
import io.github.sspanak.tt9.languages.NaturalLanguage;
import io.github.sspanak.tt9.preferences.settings.SettingsStore;
import io.github.sspanak.tt9.util.Text;
import io.github.sspanak.tt9.util.chars.Characters;

public abstract class TypingHandler extends KeyPadHandler {
	// internal settings/data
	@NonNull protected InputType inputType = new InputType(null, null);
	@NonNull protected TextField textField = new TextField(null, null, null);
	@NonNull protected TextSelection textSelection = new TextSelection(null, null);
	@NonNull protected SuggestionOps suggestionOps = new SuggestionOps(null, null, null, null, null, null, null, null, null, null);

	@NonNull protected CmdSuggestionNext cmdNextSuggestion = new CmdSuggestionNext();

	@Nullable private Handler shiftStateDebounceHandler;

	// input
	@NonNull protected ArrayList<Integer> allowedInputModes = new ArrayList<>();
	@NonNull protected InputMode mInputMode = InputMode.getInstance(null, null, null, null, InputMode.MODE_PASSTHROUGH);

	// KT9 fork: set when "*" temporarily left 123 mode to show the punctuation list; we switch back to
	// 123 once the punctuation panel closes (a character is picked, or it is backspaced away).
	private boolean returnToNumericAfterPunctuation = false;

	// KT9 fork: true when the last mode decision fell back to PASSTHROUGH only because the input
	// connection was not ready yet (a cold resume after the service was killed while idle). Used to
	// recover the real mode on the first keypress so it isn't leaked to the app as a raw digit.
	private boolean modeUnresolvedNoConnection = false;

	// KT9 fork: true immediately after the 0 key typed a plain space in a text mode. A second
	// consecutive 0 then produces the "Character for Double 0-Key Press" (getDoubleZeroChar) instead
	// of another space. Cleared by any other key (see onNumber/onText/onBackspace), so only a true
	// double-tap of 0 triggers it.
	private boolean pendingZeroSpace = false;

	// language
	protected ArrayList<Integer> mEnabledLanguages;
	protected Language mLanguage;

	// output: suggestions
	abstract protected void onAcceptSuggestionsDelayed(String s);
	abstract protected void getSuggestions(double loadingId, @Nullable String currentWord, @Nullable Runnable onComplete);

	// output: mind-reading
	@NonNull protected final MindReader mindReader = new MindReader();
	abstract protected void autoCompleteOnNumber(double loadingId, @NonNull String[] surroundingChars, @Nullable String lastWord, int number);
	abstract protected void guessNextWord(@NonNull String[] surroundingText, @Nullable String lastWord);
	abstract protected boolean shouldAcceptGuessesOnNumber(int key);

	// implemented lower in the handler chain (CommandHandler); declared here so this class can switch
	// the input mode, e.g. leaving 123 mode for En when "*" opens the punctuation list.
	abstract public void setInputMode(int modeId, int forcedTextCase, boolean lockTextCase);


	protected void createSuggestionBar() {
		suggestionOps = new SuggestionOps(this, settings, mainView, appHacks, inputType, textField, statusBar, this::onAcceptSuggestionsDelayed, this::onOK, () -> onOK(KeyEvent.KEYCODE_UNKNOWN));
	}


	public boolean shouldBeOff() {
		return getCurrentInputConnection() == null || InputModeKind.isPassthrough(mInputMode);
	}


	/**
	 * KT9 fork: fixes the "first keypress after idle types a raw digit" bug (e.g. "2awesome").
	 *
	 * When Android kills the keyboard service while the phone is idle, it is recreated with the mode
	 * defaulting to PASSTHROUGH, and the first onStart can run before the input connection is ready -
	 * so the mode is (correctly, at the time) resolved to PASSTHROUGH. If the user types before the
	 * connection becomes live and the mode is re-resolved, that key leaks through to the app as a raw
	 * digit. Here, on such a keypress, if the connection is now live, we re-run onStart to resolve the
	 * real mode (e.g. predictive T9) before the key is handled, so nothing leaks. Genuine passthrough
	 * fields (dialer, TYPE_NULL) never set the flag, so they are unaffected.
	 */
	/** KT9 fork: true while the mode is PASSTHROUGH only because the connection was not live yet. */
	protected boolean isWaitingForConnection() {
		return modeUnresolvedNoConnection;
	}


	/**
	 * KT9 fork: the field the slide-out hooks below act on, read afresh at key time. With the slide
	 * out, a field starts in passthrough, and onStart() then calls onStop(), which clears inputType
	 * and textField (setInputField(null)). A later show request may fill them again
	 * (onEvaluateInputViewShown), but not always: in a WhatsApp chat opened with the slide already
	 * out they stayed empty, and OK sent nothing. So while the slide is out they cannot be trusted.
	 */
	@NonNull
	private InputType currentFieldWithSliderOpen() {
		return new InputType(this, getCurrentInputEditorInfo());
	}


	/**
	 * KT9 fork: the slide-out QWERTY is out (HIT only -- sliderKeyboard is never open anywhere else)
	 * and OK was pressed. In a WhatsApp chat, send the message the same way the OK key does with the
	 * phone closed (AppHacks.onEnter: an ENTER key event through the input connection, which WhatsApp
	 * treats as "send"). The raw D-pad centre that passthrough would hand over does not send. The
	 * slide-out keyboard's own Enter never comes here: it types a new line instead (see
	 * typeNewLineInChatWithSliderOpen). Everywhere else: false, and the key goes to the app untouched.
	 */
	@Override
	protected boolean sendChatMessageWithSliderOpen() {
		android.view.inputmethod.InputConnection connection = getCurrentInputConnection();
		if (connection == null || !currentFieldWithSliderOpen().isWhatsApp()) {
			return false;
		}
		// What TextField.sendDownUpKeyEvents does, on the live connection (textField may be cleared).
		return
			connection.sendKeyEvent(new KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER, 0, 0))
			&& connection.sendKeyEvent(new KeyEvent(0, 0, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER, 0, 0));
	}


	/**
	 * KT9 fork: the slide-out QWERTY is out (HIT only) and its Enter was pressed. In a WhatsApp box
	 * that asks for Enter to start a new line (the message box; see isWhatsAppNewLineField), type a
	 * line break, the way Enter works in the phone's other message boxes (Smart Txt, dumb txt).
	 * WhatsApp itself sends on the raw hardware key, so the key is kept from it. Everywhere else,
	 * WhatsApp's search box included: false, and the key goes to the app untouched.
	 */
	@Override
	protected boolean typeNewLineInChatWithSliderOpen() {
		android.view.inputmethod.InputConnection connection = getCurrentInputConnection();
		if (connection == null || !currentFieldWithSliderOpen().isWhatsAppNewLineField()) {
			return false;
		}
		connection.commitText("\n", 1);
		return true;
	}


	@Override
	protected boolean recoverModeIfConnectionWasNotReady() {
		if (!modeUnresolvedNoConnection || getCurrentInputConnection() == null) {
			return false;
		}

		EditorInfo field = getCurrentInputEditorInfo();
		if (field == null) {
			return false;
		}

		onStart(field, true);
		return true;
	}


	@Override
	protected void onInit() {
		super.onInit();
		mindReader.setSettings(settings);
	}


	protected void cleanUp() {
		InputConnectionAsync.destroy();
		mindReader.destroy();
	}


	@Override
	protected boolean onStart(EditorInfo field, boolean restarting) {
		// KT9 fork: seed the slide state. onConfigurationChanged only fires on a CHANGE, so without
		// this a service that started with the slide already out would never notice.
		sliderKeyboard.refresh(getResources().getConfiguration());

		boolean restart = restarting || textField.equals(getCurrentInputConnection(), field);

		setInputField(field);

		// 1. In case we are back from Settings screen, update the language list
		// 2. If the connected app hints it is in a language different than the current one,
		// we try to switch.
		boolean languageChanged = determineLanguage();

		// ignore multiple calls for the same field, caused by requestShowSelf() -> showWindow(),
		// or weirdly functioning apps, such as the Qin SMS app
		if (restart && !languageChanged && appHacks.isRestartForbidden() && mInputMode.getId() == determineInputModeId()) {
			return false;
		}
		settings.setDefaultChars(mLanguage, false);
		((NaturalLanguage) mLanguage).updateKeyCharacters(settings);
		resetKeyRepeat();
		mInputMode = determineInputMode();
		determineTextCase();
		suggestionOps.set(null);

		// don't use surroundingText cache on start up
		final String[] surroundingText = textField.getSurroundingStringForAutoAssistance(settings, mInputMode);
		updateShiftState(surroundingText[0], false, false);
		mindReader
			.setLanguage(mLanguage)
			.seed(getFinalContext(), mLanguage)
			.setContext(mInputMode, mLanguage, surroundingText, null);

		return true;
	}


	protected void setInputField(EditorInfo field) {
		if (textField.equals(getCurrentInputConnection(), field)) {
			return;
		}

		InputMethodService context = field != null ? this : null;
		inputType = new InputType(context, field);
		textField = new TextField(context, settings, field);
		textSelection = new TextSelection(context, inputType);

		// changing the TextField and notifying all interested classes is an atomic operation
		appHacks.setDependencies(inputType, textField, textSelection);
		suggestionOps.setDependencies(appHacks, inputType, textField, statusBar);
	}


	protected void validateLanguages() {
		mEnabledLanguages = InputModeValidator.validateEnabledLanguages(mEnabledLanguages);
		mLanguage = InputModeValidator.validateLanguage(mLanguage, mEnabledLanguages);
		settings.saveInputLanguage(mLanguage.getId());
		settings.saveEnabledLanguageIds(mEnabledLanguages);
	}


	protected void onFinishTyping(boolean willExitInput) {
		if (shiftStateDebounceHandler != null) {
			shiftStateDebounceHandler.removeCallbacksAndMessages(null);
			shiftStateDebounceHandler = null;
		}

		if (willExitInput) {
			mInputMode = InputMode.getInstance(null, null, null, null, InputMode.MODE_PASSTHROUGH);
			setInputField(null);
		} else {
			mInputMode.reset();
		}
	}


	@Override
	public boolean onBackspace(int repeat) {
		// Dialer fields seem to handle backspace on their own, and we must ignore it,
		// otherwise, a keyDown race condition occurs for all keys.
		if (InputModeKind.isPassthrough(mInputMode)) {
			return false;
		}

		// KT9 fork: a backspace ends any pending double-0 (the space it would have replaced is gone).
		pendingZeroSpace = false;

		mindReader.clearContext();

		if (appHacks.onBackspace(settings, mInputMode)) {
			mInputMode.reset();
			mainView.renderDynamicKeys();
			return false;
		}

		suggestionOps.cancelDelayedAccept();
		resetKeyRepeat();

		if (settings.getBackspaceAcceleration() && repeat > 0 && repeat % SettingsStore.BACKSPACE_ACCELERATION_REPEAT_DEBOUNCE != 0) {
			return true;
		}

		mInputMode.beforeDeleteText();

		// load new words only if there is no selected text, because it would be confusing
		if (repeat == 0 && mInputMode.onBackspace() && textSelection.isEmpty()) {
			final Runnable onLoad = InputModeKind.isRecomposing(mInputMode) ? null : () -> recompose(repeat, false);
			getSuggestions(0, null, onLoad);
		} else {
			suggestionOps.commitCurrent(false, true);
			mInputMode.reset();
			deleteText(settings.getBackspaceAcceleration() && repeat > 0);
			updateShiftStateDebounced(null, mInputMode.noSuggestions(), false); // backspace may change the text too much, so no beforeCursor cache for now
			recompose(repeat, !textSelection.isEmpty());
		}

		returnToNumericAfterPunctuationIfNeeded();
		return true;
	}


	/**
	 * onNumber
	 *
	 * @param key     Must be a number from 1 to 9, not a "KeyEvent.KEYCODE_X"
	 * @param hold    If "true" we are calling the handler, because the key is being held.
	 * @param repeat  If "true" we are calling the handler, because the key was pressed more than once
	 * @return boolean
	 */
	protected boolean onNumber(int key, boolean hold, int repeat) {
		suggestionOps.cancelDelayedAccept();

		hold = hold && settings.getHoldToType();

		// KT9 fork: remember whether the previous key was a 0-space, then clear the flag. Any key that
		// isn't the second half of a double-0 lands here and resets it; the 0-space path below re-sets it.
		boolean wasZeroSpace = pendingZeroSpace;
		pendingZeroSpace = false;

		// KT9 fork: the 0 key is a plain Space in text modes (accepting the current word first), instead
		// of TT9's 0-key special-character panel. In 123/numeric mode it keeps typing "0".
		//
		// A SECOND consecutive 0 restores the "Character for Double 0-Key Press" setting: delete the
		// space the first 0 just typed and emit getDoubleZeroChar() instead (default "."). When that
		// setting is "Space" it is stored as "", so we fall through and type a plain space as before —
		// i.e. double-0 stays two spaces for anyone who prefers that.
		if (key == 0 && !hold && !InputModeKind.isNumeric(mInputMode)) {
			String doubleZeroChar = settings.getDoubleZeroChar();
			if (wasZeroSpace && !doubleZeroChar.isEmpty()) {
				textField.deleteChars(mLanguage, 1);
				onText(doubleZeroChar, false);
				return true;
			}
			onText(Characters.getSpace(mLanguage), false);
			pendingZeroSpace = true;
			return true;
		}

		String[] surroundingChars = textField.getSurroundingStringForAutoAssistance(settings, mInputMode);
		String lastWord = null;

		// Automatically accept the previous word, when the next one is a space or punctuation,
		// instead of requiring "OK" before that.
		// First pass, analyze the incoming key press and decide whether it could be the start of
		// a new word. In case we do accept it, we preserve the suggestion list instead of clearing,
		// to prevent flashing while the next suggestions are being loaded.

		if (mInputMode.shouldAcceptPreviousSuggestion(suggestionOps.getCurrent(), key, hold) || shouldAcceptGuessesOnNumber(key)) {
			// WARNING! Ensure the code after "acceptIncompleteAndKeepList()" does not depend on
			// the suggestions in SuggestionOps, since we don't clear that list.
			lastWord = suggestionOps.acceptIncompleteAndKeepList();
			mInputMode.onAcceptSuggestion(lastWord);
			surroundingChars = autoCorrectSpace(lastWord, surroundingChars, false, key);
			mindReader.setContext(mInputMode, mLanguage, surroundingChars, lastWord);
		}

		// Auto-adjust the text case before each word/char, if the InputMode supports it.
		mInputMode.determineNextWordTextCase(surroundingChars[0], key);

		if (!mInputMode.onNumber(key, hold, repeat, surroundingChars)) {
			forceShowWindow();
			return false;
		}

		if (mInputMode.shouldSelectNextSuggestion() && !mInputMode.noSuggestions()) {
			cmdNextSuggestion.run(getFinalContext());
			suggestionOps.scheduleDelayedAccept(mInputMode.getAutoAcceptTimeout());
		} else {
			final double loadingId = Math.random();
			autoCompleteOnNumber(loadingId, surroundingChars, lastWord, key);
			getSuggestions(loadingId, null, null);
		}

		return true;
	}


	public boolean onText(String text, boolean validateOnly) {
		// KT9 fork: any real text output (punctuation, "*", the 0-space itself) ends a pending
		// double-0. The 0-space path re-sets the flag AFTER calling onText, so this doesn't undo it.
		if (!validateOnly) {
			pendingZeroSpace = false;
		}

		// KT9 fork: tapping "*" opens the punctuation list (like KT9) instead of typing a "*".
		// It reuses the key-1 special-character flow (row 1 = CHARS_1, row 2 = CHARS_GROUP_1).
		if ("*".equals(text)) {
			if (!validateOnly) {
				// In 123 mode, key-1 is just the digit "1", so the punctuation flow would type "1"
				// instead of opening the list. Switch to En (ABC) letter mode first, when the field
				// allows it, so "*" shows punctuation as it does in the other modes. We remember to
				// switch back to 123 once the punctuation panel closes.
				boolean cameFromNumeric = InputModeKind.is123(mInputMode) && allowedInputModes.contains(InputMode.MODE_ABC);
				if (cameFromNumeric) {
					setInputMode(InputMode.MODE_ABC, InputMode.CASE_CAPITALIZE, false);
				}

				// KT9 fork: in ABC, a second "*" opens the emoji and faces, and each further one steps to
				// the next page, as in T9 (see StarKey).
				boolean opensEmojiRow = StarKey.opensEmojiRow(
					InputModeKind.isABC(mInputMode),
					cameFromNumeric || returnToNumericAfterPunctuation,
					mInputMode.isPunctuationPanelShown(),
					mInputMode.isEmojiPanelShown()
				);
				if (opensEmojiRow) {
					showEmojiRow();
				} else {
					showPunctuation(cameFromNumeric);
				}
			}
			return true;
		}

		if (mInputMode.shouldIgnoreText(text)) {
			return false;
		}

		if (validateOnly) {
			return true;
		}

		suggestionOps.cancelDelayedAccept();

		String[] surroundingChars;

		// accept the previously typed word (if any)
		String lastWord = suggestionOps.acceptIncomplete();
		if (lastWord.isEmpty()) {
			surroundingChars = textField.getSurroundingStringForAutoAssistance(settings, mInputMode);
		} else {
			mInputMode.onAcceptSuggestion(lastWord);
			surroundingChars = autoCorrectSpace(
				lastWord,
				textField.getSurroundingStringForAutoAssistance(settings, mInputMode),
				false,
				-1
			);
		}

		mindReader.setContext(mInputMode, mLanguage, surroundingChars, text);

		// "type" and accept the new word
		mInputMode.onAcceptSuggestion(text);
		textField.setText(text);
		surroundingChars[0] += text;
		surroundingChars = autoCorrectSpace(text, surroundingChars, true, -1);

		if (surroundingChars[0].endsWith(Characters.getSpace(mLanguage))) {
			waitForSpaceTrimKey();
		}

		forceShowWindow();

		mInputMode.determineNextWordTextCase(surroundingChars[0], -1);
		updateShiftState(surroundingChars[0], false, false);

		return true;
	}


	/**
	 * KT9 fork: show the punctuation list (the layout maps key "1" to punctuation). We replay a key-1
	 * press, but DEFERRED to the next main-loop tick — running it synchronously here re-enters the key
	 * pipeline from inside the * key event and injects a stray space. Deferring makes it behave
	 * exactly like the user pressing "1" as a separate event.
	 */
	private void showPunctuation(boolean armReturnToNumeric) {
		final int keyCode1 = Key.numberToCode(settings, 1);
		new Handler(Looper.getMainLooper()).post(() -> {
			onKeyDown(keyCode1, new KeyEvent(KeyEvent.ACTION_DOWN, keyCode1));
			onKeyUp(keyCode1, new KeyEvent(KeyEvent.ACTION_UP, keyCode1));
			// Arm the "return to 123" flag only after the panel is actually open, so the key-1 press
			// that opens it can't trip an early revert.
			if (armReturnToNumeric) {
				returnToNumericAfterPunctuation = true;
			}
		});
	}


	/**
	 * KT9 fork: ABC's second "*", and every one after it, which steps to the next emoji page (see
	 * StarKey). It is posted, like showPunctuation(), so it runs after the "*" key event is fully
	 * handled rather than in the middle of it.
	 *
	 * It does not replay a key-1 press, as showPunctuation() does: the mode is asked for the page
	 * directly, and the usual loader shows it. (Since 17 Dec a real second key-1 press opens the
	 * emoji too; see ModeABC.onNumber.)
	 *
	 * If the mode says no (an email field, or emoji switched off), "*" does what it did before and
	 * steps through the punctuation, so it is never a dead key.
	 */
	private void showEmojiRow() {
		new Handler(Looper.getMainLooper()).post(() -> {
			suggestionOps.cancelDelayedAccept();
			if (mInputMode.showEmojiPanel()) {
				getSuggestions(0, null, null);
			} else {
				showPunctuation(false);
			}
		});
	}


	/**
	 * KT9 fork: when "*" temporarily switched us out of 123 mode to show the punctuation list, return
	 * to 123 once that panel has closed - i.e. after a punctuation character is picked or the panel is
	 * backspaced away. No-op in every other situation.
	 */
	protected void returnToNumericAfterPunctuationIfNeeded() {
		if (
			returnToNumericAfterPunctuation
			&& InputModeKind.isABC(mInputMode)
			&& !mInputMode.isPunctuationPanelShown()
		) {
			returnToNumericAfterPunctuation = false;
			if (allowedInputModes.contains(InputMode.MODE_123)) {
				setInputMode(InputMode.MODE_123, InputMode.CASE_UNDEFINED, false);
			}
		}
	}


	@NonNull
	protected String[] autoCorrectSpace(@Nullable String currentWord, @NonNull String[] surroundingChars, boolean isWordAcceptedManually, int nextKey) {
		if (currentWord == null || currentWord.isEmpty() || !settings.isAutoAssistanceOn(mInputMode)) {
			return surroundingChars;
		}

		String previousChars = surroundingChars[0];
		final String nextChars = surroundingChars[1];

		if (!inputType.isRustDesk() && mInputMode.shouldDeletePrecedingSpace(previousChars)) {
			textField.deletePrecedingSpace(currentWord);
			if (previousChars.endsWith(" " + currentWord) && previousChars.length() > currentWord.length()) {
				final int precedingSpace = previousChars.length() - currentWord.length() - 1;
				previousChars = previousChars.substring(0, precedingSpace) + currentWord;
			}
		}

		if (mInputMode.shouldAddPrecedingSpace(previousChars)) {
			textField.addPrecedingSpace(currentWord);
			if (previousChars.endsWith(currentWord)) {
				final int startOfWord = previousChars.length() - currentWord.length();
				previousChars = previousChars.substring(0, startOfWord) + " " + currentWord;
			}
		}

		if (mInputMode.shouldAddTrailingSpace(previousChars, nextChars, isWordAcceptedManually, nextKey)) {
			textField.setText(" ");
			previousChars += " ";
		}

		return new String[] { previousChars, nextChars };
	}


	private void deleteText(boolean deleteMany) {
		int charsToDelete = 1;

		if (!textSelection.isEmpty()) {
			charsToDelete = textSelection.length();
			textSelection.clear(false);
		} else if (deleteMany) {
			charsToDelete = textField.getComposingText().length();
			charsToDelete = charsToDelete > 0 ? charsToDelete : Math.max(textField.getPaddedWordBeforeCursorLength(), 1);
		}

		textField.deleteChars(mLanguage, charsToDelete);
	}


	/**
	 * determineLanguage
	 * Restore the last language or auto-select a more appropriate one, if the application hints so.
	 * In case the settings are not valid, we will fall back to the default language.
	 */
	private boolean determineLanguage() {
		mEnabledLanguages = settings.getEnabledLanguageIds();

		int oldLang = mLanguage != null ? mLanguage.getId() : -1;
		mLanguage = LanguageCollection.getLanguage(settings.getInputLanguage());
		validateLanguages();

		Language appLanguage = textField.getLanguage(mEnabledLanguages);
		if (appLanguage != null) {
			mLanguage = appLanguage;
		}

		return oldLang != mLanguage.getId();
	}


	/**
	 * determineTextCase
	 * Restore the last used text case or auto-select a new one based on the input field properties.
	 */
	protected void determineTextCase() {
		InputModeValidator.validateTextCase(mInputMode, settings.getTextCase());
	}


	/**
	 * determineInputModeId
	 * Return the last input mode ID or choose a more appropriate one.
	 * Some input fields support only numbers or are not suited for predictions (e.g. password fields).
	 * Others do not support text retrieval or composing text, or the AppHacks detected them as incompatible with us.
	 * We do not want to handle any of these, hence we pass through all input to the system.
	 */
	protected int determineInputModeId() {
		// KT9 fork: distinguish "no live connection yet" (transient, recoverable on cold resume) from a
		// genuinely limited/dialer field (permanent passthrough). Only the former is worth re-resolving
		// on the first keypress.
		if (!inputType.isValid()) {
			modeUnresolvedNoConnection = true;
			return InputMode.MODE_PASSTHROUGH;
		}
		modeUnresolvedNoConnection = false;

		// KT9 fork: the slide-out QWERTY is out -- hands off. The user has real letters, a real
		// number row, a real Enter and a real Backspace, and the platform's key character map
		// already types all of them. Passthrough makes shouldBeOff() true (so onKeyDown/onKeyUp
		// bail on their first line and nothing is intercepted) and shouldBeVisible() false (so the
		// keyboard window hides itself). Closing the slide re-resolves this and T9 returns, with
		// the dictionary, settings and learned words untouched. See SliderKeyboard.
		if (sliderKeyboard.isOpen()) {
			return InputMode.MODE_PASSTHROUGH;
		}

		if (inputType.isLimited() && !inputType.isTeamsInitial() && !inputType.isTermux()) {
			return InputMode.MODE_PASSTHROUGH;
		}

		allowedInputModes = new ArrayList<>(inputType.determineInputModes(getApplicationContext()));
		if (LanguageKind.isJapanese(mLanguage)) {
			determineJapaneseInputModes();
		}

		if (!mLanguage.hasABC()) {
			allowedInputModes.remove((Integer) InputMode.MODE_ABC);
		}

		if (!settings.getPredictiveMode()) {
			allowedInputModes.remove((Integer) InputMode.MODE_PREDICTIVE);
		}

		return InputModeValidator.validateMode(settings.getInputMode(), allowedInputModes);
	}


	/**
	 * In Japanese, Hiragana and Katakana modes are the equivalents of ABC mode in other languages.
	 * So when typing letters is possible (ABC mode allowed), we replace ABC with these two modes.
	 */
	private void determineJapaneseInputModes() {
		if (allowedInputModes.contains(InputMode.MODE_ABC)) {
			allowedInputModes.add(InputMode.MODE_HIRAGANA);
			allowedInputModes.add(InputMode.MODE_KATAKANA);
		}
	}


	/**
	 * determineInputMode
	 * Same as determineInputModeId(), but returns an actual InputMode.
	 */
	protected InputMode determineInputMode() {
		return InputMode.getInstance(settings, mLanguage, inputType, textField, determineInputModeId());
	}


	/**
	 * Try to recompose the current word after a backspace operation. If successful, load new
	 * suggestions. Otherwise, reset the InputMode.
	 */
	private void recompose(int backspaceRepeat, boolean isTextSelected) {
		if (!settings.getBackspaceRecomposing() || backspaceRepeat > 0 || isFnPanelVisible() || isTextSelected || !suggestionOps.isEmpty() || DictionaryLoader.isRunning()) {
			return;
		}

		final String previousWord = mInputMode.recompose();
		if (textField.recompose(previousWord)) {
			getSuggestions(0, previousWord, null);
		} else {
			mInputMode.reset();
		}
	}


	@Override
	public void onUpdateSelection(int oldSelStart, int oldSelEnd, int newSelStart, int newSelEnd, int candidatesStart, int candidatesEnd) {
//		Logger.d("onUpdateSelection", "old (" + oldSelStart + ", " + oldSelEnd + ") => new (" + newSelStart + ", " + newSelEnd + "); candidates = (" + candidatesStart + ", " + candidatesEnd + ")");

		super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd);
		textSelection.onSelectionUpdate(newSelStart, newSelEnd);

		// in case the app has modified the InputField and moved the cursor without notifying us...
		if (CursorOps.isInputReset(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)) {
			stopWaitingForSpaceTrimKey();
			mindReader.clearContext();
			if (!appHacks.acceptComposingTextOnCursorReset(mInputMode, suggestionOps, textField)) {
				suggestionOps.clear();
			}
			return;
		}

		// If the cursor moves while composing a word (usually, because the user has touched the screen outside the word), we must
		// end typing end accept the word. Otherwise, the cursor would jump back at the end of the word, after the next key press.
		// This is confusing from user perspective, so we want to avoid it.
		if (CursorOps.isMovedWhileTyping(newSelStart, newSelEnd, candidatesStart, candidatesEnd)) {
			stopWaitingForSpaceTrimKey();
			mInputMode.onCursorMove(suggestionOps.acceptIncomplete());
			mindReader.clearContext();
			return;
		}

		// Prevent deleting a space using the left arrow key, if the user has moved the cursor to another
		// location. This prevents undesired deletion of the space, in the middle of the text.
		if (CursorOps.isMovedFar(newSelStart, newSelEnd, oldSelStart, oldSelEnd)) {
			stopWaitingForSpaceTrimKey();
		}
	}


	protected void updateShiftStateDebounced(@Nullable String beforeCursor, boolean determineTextCase, boolean onlyWhenLetters) {
		if (shiftStateDebounceHandler == null) {
			shiftStateDebounceHandler = new Handler(Looper.getMainLooper());
		} else {
			shiftStateDebounceHandler.removeCallbacksAndMessages(null);
		}
		shiftStateDebounceHandler.postDelayed(() -> updateShiftState(beforeCursor, determineTextCase, onlyWhenLetters), SettingsStore.SHIFT_STATE_DEBOUNCE_TIME);
	}


	protected void updateShiftState(@Nullable String beforeCursor, boolean determineTextCase, boolean onlyWhenLetters) {
		if (onlyWhenLetters && !new Text(suggestionOps.getCurrent()).isAlphabetic()) {
			return;
		}

		if (determineTextCase) {
			beforeCursor = beforeCursor != null ? beforeCursor : textField.getStringBeforeCursor();
			mInputMode.determineNextWordTextCase(beforeCursor, -1);
		}

		getDisplayTextCase(mLanguage, mInputMode.getTextCase());
		setStatusIcon(mInputMode, mLanguage);
		mainView.renderDynamicKeys();
		if (!mainView.isTextEditingPaletteShown() && !mainView.isCommandPaletteShown()) {
			statusBar.setText(mInputMode);
		}
	}
}
