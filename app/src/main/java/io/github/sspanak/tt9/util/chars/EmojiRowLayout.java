package io.github.sspanak.tt9.util.chars;

import androidx.annotation.NonNull;

/**
 * KT9 fork: how wide the suggestion strip is, and how wide it draws one emoji or face. The strip
 * (SuggestionsBar) installs one with Characters.setEmojiRowLayout(), so the emoji rows can be
 * packed to fill it (see EmojiRows).
 */
public interface EmojiRowLayout {
	/** The usable width of the strip in pixels, or 0 when it cannot be told yet. */
	int getRowWidth();

	/** The width in pixels of the cell the strip draws for this item, before any justification. */
	int measureItem(@NonNull String item);
}
