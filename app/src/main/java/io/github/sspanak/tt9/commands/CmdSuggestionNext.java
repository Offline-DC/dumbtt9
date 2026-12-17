package io.github.sspanak.tt9.commands;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import io.github.sspanak.tt9.R;
import io.github.sspanak.tt9.ime.TraditionalT9;
import io.github.sspanak.tt9.ime.modes.InputModeKind;
import io.github.sspanak.tt9.languages.LanguageKind;

public class CmdSuggestionNext implements Command {
	public static final String ID = "key_next_suggestion";

	public String getId() { return ID; }
	public int getIcon() { return R.drawable.ic_dpad_right; }
	public int getName() { return R.string.function_next_suggestion; }


	@Override
	public boolean isAvailable(@Nullable TraditionalT9 tt9) {
		return tt9 != null && !tt9.getSuggestionOps().isEmpty();
	}


	public boolean run(@Nullable TraditionalT9 tt9) {
		if (tt9 == null || tt9.getSuggestionOps().isEmpty()) {
			return false;
		}

		final boolean backward = LanguageKind.isRTL(tt9.getLanguage());
		scrollSuggestions(tt9, backward);

		if (tt9.getMainView() != null) {
			tt9.getMainView().renderDynamicKeys();
		}

		return true;
	}


	public static void scrollSuggestions(@NonNull TraditionalT9 tt9, boolean backward) {
		tt9.getSuggestionOps().cancelDelayedAccept();
		tt9.getSuggestionOps().scrollTo(backward ? -1 : 1);
		previewSelected(tt9);
	}


	/**
	 * KT9 fork: shows the newly highlighted suggestion in the text, as moving along the strip always
	 * has. Split out of scrollSuggestions() so d-pad up/down on an emoji page (HotkeyHandler) shows
	 * the highlighted emoji in the text exactly as left/right do, in T9; the punctuation panel and
	 * ABC's emoji pages show nothing, as below.
	 */
	public static void previewSelected(@NonNull TraditionalT9 tt9) {
		// KT9 fork: in the punctuation grid, navigating only highlights the character — it is NOT
		// previewed in the text field. It gets inserted only when the user presses Enter/OK.
		// The same goes for ABC's emoji row (see StarKey and SuggestionHandler.handleSuggestions).
		if (tt9.getInputMode().isPunctuationPanelShown() || tt9.getInputMode().isEmojiPanelShown()) {
			return;
		}

		tt9.getInputMode().setWordStem(tt9.getSuggestionOps().getCurrent(), true);
		if (InputModeKind.isRecomposing(tt9.getInputMode())) {
			tt9.getAppHacks().setComposingTextPartsWithHighlightedJoining(tt9.getInputMode().getWordStem() + tt9.getSuggestionOps().getCurrent(), tt9.getInputMode().getRecomposingSuffix());
		} else {
			tt9.getAppHacks().setComposingTextWithHighlightedStem(tt9.getSuggestionOps().getCurrent(), tt9.getInputMode().getWordStem(), tt9.getInputMode().isStemFilterFuzzy());
		}
	}
}
