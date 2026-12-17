package io.github.sspanak.tt9.ui.tray;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.TextUtils;
import android.text.style.RelativeSizeSpan;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;
import java.util.function.Consumer;

import io.github.sspanak.tt9.util.chars.Characters;

public class SuggestionsAdapter extends RecyclerView.Adapter<SuggestionsAdapter.ViewHolder> {
	private final Consumer<Integer> onItemClick;
	private final Consumer<Integer> onItemLongClick;
	private final int layout;
	private final int textViewResourceId;
	private final LayoutInflater mInflater;
	private final List<String> mSuggestions;
	private float textSize;

	private int colorDefault;
	private int colorHighlight;
	private int backgroundHighlight;
	private int selectedIndex = 0;
	private boolean gridMode = false; // KT9 fork: punctuation grid vs. normal single row
	private int gridRowHeight = 0;    // KT9 fork: exact height of one grid row (half the grid)
	private int rowPaddingH = -1;     // KT9 fork: the style's horizontal padding, used for word row
	private boolean letterMode = false; // KT9 fork: single-letter suggestions -> fixed uniform cells
	private int letterCellWidth = 0;    // KT9 fork: fixed width of a letter cell
	private ViewHolder measuringHolder = null; // KT9 fork: off-screen cell for measureWordCellWidth()
	@Nullable private int[] cellWidths = null; // KT9 fork: see setCellWidths()
	private int pageRowHeight = 0; // KT9 fork: see setPageRowHeight()

	// KT9 fork: phiz faces are drawn smaller than words, with tighter padding, so more of them fit in
	// one emoji row. On the TCL Flip 2 (240 px) the last three faces, from (⸝⸝⸝O﹏O⸝⸝⸝) on, came out as
	// a row of two and a row of one at the words' size (0.9) and padding (8sp): together their text
	// alone was about 250 px (two measured on screen, 66 and 76 px; the third, with seven full-width
	// characters, estimated at about 110 px). The owner asked for the faces to be smaller so the three
	// share a row (17 Dec). At 0.75 with 3sp padding and no thin spaces they did on the Flip, but not
	// on the HIT (Android 8.1), whose fonts draw the full-width characters wider: the third face alone
	// came out about 115 px there. So 0.75 is now the most a face gets, and the strip lowers it on a
	// phone where the three still do not fit (SuggestionsBar.calibrateFaceSize, see setFaceTextScale),
	// down to no less than 0.55, below which a face is hard to make out on a 240 px screen. Rejected:
	// shrinking only the faces that do not fit, which would draw faces at two sizes; and trimming the
	// padding alone, which cannot help when the text by itself is wider than the strip. The thin
	// spaces words get are dropped for faces: they keep the heavy brand font's overhangs from being
	// clipped, and faces are drawn in the phone's font.
	public static final float MAX_FACE_TEXT_SCALE = 0.75f;
	public static final float MIN_FACE_TEXT_SCALE = 0.55f;
	private static final float FACE_PADDING_SP = 3f;
	private float faceTextScale = MAX_FACE_TEXT_SCALE;
	private int facePaddingH = -1;


	// KT9 fork: in the punctuation grid, each item fills its cell (width + exact row height) so the
	// glyph centers; in the normal single row, items stay compact (wrap their content).
	public void setGridMode(boolean yes, int rowHeight) {
		gridMode = yes;
		gridRowHeight = rowHeight;
	}


	// KT9 fork: fixed uniform cell width for single-letter suggestions, so nothing shifts or scrunches
	// when moving the highlight between letters.
	public void setLetterMode(boolean yes, int cellWidth) {
		letterMode = yes;
		letterCellWidth = cellWidth;
	}


	// KT9 fork: explicit per-cell widths for a row of emoji and phiz faces stretched to the strip's
	// full width (SuggestionsBar.justifiedEmojiCellWidths), or null for every other row.
	public void setCellWidths(@Nullable int[] widths) {
		cellWidths = widths;
	}


	// KT9 fork: the exact height of one row of an emoji page (two rows on screen, like the
	// punctuation grid; see SuggestionsBar.updateLayout), or 0 for every other list. Without it a
	// cell would fill the whole strip's height, as a cell in the single row does, and the page's
	// second row would be pushed out of sight.
	public void setPageRowHeight(int height) {
		pageRowHeight = height;
	}


	// KT9 fork: the size phiz faces are drawn at, relative to the text size: at most
	// MAX_FACE_TEXT_SCALE, lowered by the strip on a phone where Phiz.ONE_ROW would not fit one row
	// (SuggestionsBar.calibrateFaceSize). Measuring and drawing both read it, so they always agree.
	public void setFaceTextScale(float scale) {
		faceTextScale = Math.max(MIN_FACE_TEXT_SCALE, Math.min(MAX_FACE_TEXT_SCALE, scale));
	}


	public SuggestionsAdapter(Context context, @NonNull Consumer<Integer> onItemClick, @NonNull Consumer<Integer> onItemLongClick, int layout, int textViewResourceId, List<String> suggestions) {
		this.onItemClick = onItemClick;
		this.onItemLongClick = onItemLongClick;
		this.layout = layout;
		this.textViewResourceId = textViewResourceId;
		this.mInflater = LayoutInflater.from(context);
		this.mSuggestions = suggestions;
	}


	@NonNull
	@Override
	public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
		ViewHolder holder = new ViewHolder(mInflater.inflate(layout, parent, false));
		// KT9 fork: capture the style's (wide) horizontal padding before we ever override it.
		if (rowPaddingH < 0) {
			rowPaddingH = holder.suggestionItem.getPaddingLeft();
		}
		if (facePaddingH < 0) {
			facePaddingH = Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, FACE_PADDING_SP, parent.getResources().getDisplayMetrics()));
		}
		return holder;
	}


	@Override
	public void onBindViewHolder(ViewHolder holder, int position) {
		// KT9 fork: fill the cell in grid mode (so the glyph centers), wrap content in the normal row.
		ViewGroup.LayoutParams itemLp = holder.itemView.getLayoutParams();
		if (itemLp != null) {
			// Width: grid cell fills its column; letter cell is a fixed uniform width; word wraps content.
			// KT9 fork: an emoji row stretched to the strip's width gives every cell its own width.
			int wantWidth = gridMode ? ViewGroup.LayoutParams.MATCH_PARENT
				: cellWidths != null && position < cellWidths.length ? cellWidths[position]
				: letterMode && letterCellWidth > 0 ? letterCellWidth
				: ViewGroup.LayoutParams.WRAP_CONTENT;
			// Grid: exact row height so glyphs center. Otherwise: fill the bar height (like stock).
			// KT9 fork: an emoji page's row: its exact height (see setPageRowHeight).
			int wantHeight = gridMode && gridRowHeight > 0 ? gridRowHeight
				: pageRowHeight > 0 ? pageRowHeight
				: ViewGroup.LayoutParams.MATCH_PARENT;
			// Only reassign when it actually changes (mode switch) — doing it on every rebind re-triggers
			// layout and makes the suggestions jump/squish while navigating.
			if (itemLp.width != wantWidth || itemLp.height != wantHeight) {
				itemLp.width = wantWidth;
				itemLp.height = wantHeight;
				holder.itemView.setLayoutParams(itemLp);
			}
		}

		String raw = mSuggestions.get(position);
		boolean wordMode = !gridMode && !letterMode;

		// KT9 fork: minimal horizontal padding for fixed-width cells (grid + letters) so glyphs aren't
		// squeezed; the wide style padding only for variable-width word cells, and a tighter one for
		// phiz faces (see MAX_FACE_TEXT_SCALE).
		if (rowPaddingH >= 0) {
			int gridPad = Math.round(holder.itemView.getResources().getDisplayMetrics().density); // ~1dp
			int wantPad = gridMode || letterMode ? gridPad : wordCellPadding(raw);
			if (holder.suggestionItem.getPaddingLeft() != wantPad) {
				holder.suggestionItem.setPadding(wantPad, holder.suggestionItem.getPaddingTop(), wantPad, holder.suggestionItem.getPaddingBottom());
			}
		}

		// KT9 fork: render the punctuation-grid return key ("\n") as ↵ and the space (" ") as ␣.
		String display = "\n".equals(raw) ? "↵" : " ".equals(raw) ? "␣" : raw;
		SpannableString scaledText = cellText(display, wordMode);
		// KT9 fork: a phiz face is drawn in the phone's own font, everything else in the brand font.
		// In Helvetica Now (the item style's font, a heavy weight) the shrug ¯\(ツ)/¯ lost its arms on
		// the TCL Flip 2: the macron sits on the very top of the backslash and the slash, so "¯\" and
		// "/¯" each read as one odd stroke. The same face in the message box, in the phone's font,
		// looked right, and that is also the text that gets sent, so the row now shows the faces the
		// way they will look once typed. Rejected: changing the face itself (the owner wants it
		// exactly as given), extra letter spacing (still Helvetica's macron, and every face gets
		// wider on a 240 px screen), and the phone's font for the whole row (words and punctuation
		// keep the brand look). The font is set before the text so a cell that wraps its content is
		// measured with the font it is drawn in; a reused cell switching between a face and a word
		// also changes text, so it is re-measured below.
		applyFont(holder.suggestionItem, raw, holder.brandFont);
		// KT9 fork: a reused cell must be measured again when its text changes. The text box fills its
		// cell (layout_width match_parent, see the item style), so TextView.setText() sees a fixed width
		// and redraws inside it WITHOUT asking for a new layout, and the RecyclerView keeps the cell's
		// old measurement. A cell reused from a wide suggestion then stayed wide: in the emoji row, an
		// emoji drawn in a cell left over from a phiz face got the face's width (37 px emoji in 51-69 px
		// cells, measured on the TCL Flip 2), spacing the row out and pushing emoji off the screen.
		// Only a CHANGED text asks for a layout. Moving the highlight rebinds the same text, and
		// re-laying the row on every move is what made the cells jump (see the layout params above).
		final boolean textChanged = !TextUtils.equals(holder.suggestionItem.getText(), scaledText);
		holder.suggestionItem.setText(scaledText);
		if (textChanged) {
			holder.suggestionItem.requestLayout();
		}

		holder.suggestionItem.setTag(position);
		holder.suggestionItem.setTextColor(selectedIndex == position ? colorHighlight : colorDefault);
		holder.suggestionItem.setBackgroundColor(selectedIndex == position ? backgroundHighlight : Color.TRANSPARENT);
		holder.suggestionItem.setOnClickListener(v -> onItemClick.accept((int) v.getTag()));
		holder.suggestionItem.setOnLongClickListener(v -> {
			onItemLongClick.accept((int) v.getTag());
			return true;
		});
	}


	/**
	 * KT9 fork: the text a cell shows, shared by onBindViewHolder() and measureWordCellWidth() so a
	 * measured cell is exactly the cell that gets drawn.
	 */
	@NonNull
	private SpannableString cellText(@NonNull String display, boolean wordMode) {
		if (wordMode && Characters.isPhiz(display)) {
			SpannableString face = new SpannableString(display);
			face.setSpan(new RelativeSizeSpan(textSize * faceTextScale), 0, face.length(), 0);
			return face;
		}

		// KT9 fork: pad words with a thin space each side so the heavy font's overhanging glyphs
		// (y tail, bold w) aren't clipped at the text box, and the word stays centered.
		if (wordMode) {
			display = " " + display + " ";
		}
		SpannableString scaledText = new SpannableString(display);
		// KT9 fork: shrink only multi-letter word suggestions (the heavy brand font makes them run off
		// the edge); single letters and the punctuation grid stay full size.
		float sizeScale = wordMode ? textSize * 0.9f : textSize;
		scaledText.setSpan(new RelativeSizeSpan(sizeScale), 0, scaledText.length(), 0);
		return scaledText;
	}


	/**
	 * KT9 fork: the horizontal padding of a word cell: the style's, or the tighter one a phiz face
	 * gets (see MAX_FACE_TEXT_SCALE). Shared with measureWordCellWidth(), so a measured cell is padded
	 * exactly as the drawn one.
	 */
	private int wordCellPadding(@NonNull String raw) {
		return Characters.isPhiz(raw) && facePaddingH >= 0 ? facePaddingH : rowPaddingH;
	}


	/**
	 * KT9 fork: a phiz face in the phone's own font, everything else in the brand font (see the
	 * comment in onBindViewHolder()). Shared with measureWordCellWidth(), so a face is measured in
	 * the font it is drawn in: in the brand font the faces measure wider or narrower than they show,
	 * and the packed rows would then overflow the strip or end in blank space.
	 */
	private static void applyFont(@NonNull TextView cell, @NonNull String raw, @Nullable Typeface brandFont) {
		cell.setTypeface(Characters.isPhiz(raw) ? Typeface.DEFAULT : brandFont);
	}


	/**
	 * KT9 fork: the width in pixels of a normal (word-mode) cell showing this text, so the emoji rows
	 * can be packed to fill the strip (see EmojiRows). It measures a real, off-screen cell, inflated
	 * from the same layout and given the same padding, font and text as onBindViewHolder() gives a
	 * word cell. Working the width out from the font and the padding by hand was the alternative, but
	 * it would drift from the drawn cell the first time the layout, the style or the text handling
	 * here changed. The cell is kept and reused, because the rows are packed one item at a time.
	 */
	public int measureWordCellWidth(@NonNull ViewGroup parent, @NonNull String text) {
		if (measuringHolder == null) {
			measuringHolder = onCreateViewHolder(parent, 0);
		}

		TextView cell = measuringHolder.suggestionItem;
		final int pad = wordCellPadding(text);
		if (rowPaddingH >= 0 && cell.getPaddingLeft() != pad) {
			cell.setPadding(pad, cell.getPaddingTop(), pad, cell.getPaddingBottom());
		}
		applyFont(cell, text, measuringHolder.brandFont);
		cell.setText(cellText(text, true));

		final int unspecified = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
		measuringHolder.itemView.measure(unspecified, unspecified);
		return measuringHolder.itemView.getMeasuredWidth();
	}


	@Override
	public int getItemCount() {
		return mSuggestions.size();
	}


	public void setSelection(int newIndex) {
		notifyItemChanged(selectedIndex);
		notifyItemChanged(selectedIndex = newIndex);
	}


	@SuppressLint("NotifyDataSetChanged")
	public void resetItems(int newIndex) {
		selectedIndex = newIndex;
		notifyDataSetChanged();
	}


	public void setTextSize(float size) {
		textSize = size;
	}


	public void setColorDefault(int colorDefault) {
		this.colorDefault = colorDefault;
	}


	public void setColorHighlight(int colorHighlight) {
		this.colorHighlight = colorHighlight;
	}


	public void setBackgroundHighlight(int backgroundHighlight) {
		this.backgroundHighlight = backgroundHighlight;
	}


	public class ViewHolder extends RecyclerView.ViewHolder {
		final TextView suggestionItem;
		/** KT9 fork: the item style's font, kept so a cell can switch back after showing a face. */
		final Typeface brandFont;

		ViewHolder(View itemView) {
			super(itemView);
			suggestionItem = itemView.findViewById(textViewResourceId);
			brandFont = suggestionItem.getTypeface();
		}
	}
}
