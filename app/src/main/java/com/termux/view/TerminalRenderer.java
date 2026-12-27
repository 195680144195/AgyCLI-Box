package com.termux.view;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.os.Build;

import com.termux.terminal.TerminalBuffer;
import com.termux.terminal.TerminalEmulator;
import com.termux.terminal.TerminalRow;
import com.termux.terminal.TextStyle;
import com.termux.terminal.WcWidth;

/**
 * Renderer of a {@link TerminalEmulator} into a {@link Canvas}.
 * <p/>
 * Enhanced for AgyCLI Box:
 * 1. Never horizontally stretches text glyphs (CJK, Latin, symbols) wider than 1:1 natural aspect
 *    ratio; glyphs narrower than their grid cell are centered cleanly instead of distorted.
 * 2. Enforces a comfortable minimum line height ({@link #MIN_LINE_SPACING_RATIO}) with symmetric
 *    vertical padding so tight fonts never crush adjacent rows or collide underlines with CJK text.
 * 3. Preserves exact edge-to-edge cell scaling for box-drawing / block-element / Powerline glyphs.
 */
public final class TerminalRenderer {

    static final float MIN_LINE_SPACING_RATIO = 1.28f;

    final int mTextSize;
    final Typeface mTypeface;
    private final Paint mTextPaint = new Paint();

    /** The width of a single mono spaced character cell. */
    final float mFontWidth;
    /** Row height in pixels (at least {@link #MIN_LINE_SPACING_RATIO} * textSize). */
    final int mFontLineSpacing;
    /** Effective ascent (negative) including symmetric top leading padding. */
    private final int mFontAscent;
    /** The {@link #mFontLineSpacing} + {@link #mFontAscent} (distance from baseline to row bottom). */
    final int mFontLineSpacingAndAscent;

    private final float[] asciiMeasures = new float[127];

    public TerminalRenderer(int textSize, Typeface typeface) {
        mTextSize = textSize;
        mTypeface = typeface;

        mTextPaint.setTypeface(typeface);
        mTextPaint.setAntiAlias(true);
        mTextPaint.setTextSize(textSize);

        int[] vertical = computeVerticalMetrics(textSize, mTextPaint.getFontSpacing(), mTextPaint.ascent());
        mFontLineSpacing = vertical[0];
        mFontAscent = vertical[1];
        mFontLineSpacingAndAscent = vertical[2];

        float zeroWidth = mTextPaint.measureText("0");
        mFontWidth = zeroWidth > 0.f ? zeroWidth : mTextPaint.measureText("X");

        StringBuilder sb = new StringBuilder(" ");
        for (int i = 0; i < asciiMeasures.length; i++) {
            sb.setCharAt(0, (char) i);
            asciiMeasures[i] = mTextPaint.measureText(sb, 0, 1);
        }
    }

    /**
     * Computes `[lineSpacing, ascent, lineSpacingAndAscent]` ensuring every font has at least
     * `MIN_LINE_SPACING_RATIO * textSize` row height, splitting any extra leading symmetrically
     * above ascent and below descent.
     */
    public static int[] computeVerticalMetrics(int textSize, float rawFontSpacing, float rawAscent) {
        int baseLineSpacing = (int) Math.ceil(rawFontSpacing);
        int minLineSpacing = (int) Math.ceil(textSize * MIN_LINE_SPACING_RATIO);
        int lineSpacing = Math.max(baseLineSpacing, minLineSpacing);
        int extraLeading = Math.max(0, lineSpacing - baseLineSpacing);
        int topPadding = extraLeading / 2;
        int ascent = (int) Math.ceil(rawAscent) - topPadding;
        int lineSpacingAndAscent = lineSpacing + ascent;
        return new int[] { lineSpacing, ascent, lineSpacingAndAscent };
    }

    /**
     * Returns true for box-drawing, block-element, and Powerline glyphs that must connect
     * seamlessly edge-to-edge across adjacent cells.
     */
    public static boolean isBoxOrBlockGlyph(int codePoint) {
        return (codePoint >= 0x2500 && codePoint <= 0x259F)
            || (codePoint >= 0xE0B0 && codePoint <= 0xE0D7);
    }

    /**
     * Computes `[scaleX, centerOffsetColumns]` for a run spanning `runWidthColumns` columns whose
     * measured natural advance is `measuredColumns` (in cell-width units).
     * - Text glyphs NEVER stretch wider than 1.0x; narrower glyphs center at 1:1 aspect ratio.
     * - Overflowing glyphs shrink (`scaleX < 1.0`) so they never overlap neighboring columns.
     * - Seamless box-drawing / block / Powerline glyphs scale to fill the exact cell width.
     */
    public static float[] computeHorizontalFit(int runWidthColumns, float measuredColumns, boolean stretchToFillCell) {
        if (runWidthColumns <= 0 || measuredColumns <= 0.001f) {
            return new float[] { 1.0f, 0.0f };
        }
        if (Math.abs(measuredColumns - runWidthColumns) <= 0.01f) {
            return new float[] { 1.0f, 0.0f };
        }
        if (measuredColumns > runWidthColumns || stretchToFillCell) {
            return new float[] { runWidthColumns / measuredColumns, 0.0f };
        }
        return new float[] { 1.0f, (runWidthColumns - measuredColumns) * 0.5f };
    }

    /** Render the terminal to a canvas with at a specified row scroll, and an optional rectangular selection. */
    public final void render(TerminalEmulator mEmulator, Canvas canvas, int topRow,
                             int selectionY1, int selectionY2, int selectionX1, int selectionX2) {
        final boolean reverseVideo = mEmulator.isReverseVideo();
        final int endRow = topRow + mEmulator.mRows;
        final int columns = mEmulator.mColumns;
        final int cursorCol = mEmulator.getCursorCol();
        final int cursorRow = mEmulator.getCursorRow();
        final boolean cursorVisible = mEmulator.shouldCursorBeVisible();
        final TerminalBuffer screen = mEmulator.getScreen();
        final int[] palette = mEmulator.mColors.mCurrentColors;
        final int cursorShape = mEmulator.getCursorStyle();

        if (reverseVideo)
            canvas.drawColor(palette[TextStyle.COLOR_INDEX_FOREGROUND], PorterDuff.Mode.SRC);

        float heightOffset = mFontLineSpacingAndAscent;
        for (int row = topRow; row < endRow; row++) {
            heightOffset += mFontLineSpacing;

            final int cursorX = (row == cursorRow && cursorVisible) ? cursorCol : -1;
            int selx1 = -1, selx2 = -1;
            if (row >= selectionY1 && row <= selectionY2) {
                if (row == selectionY1) selx1 = selectionX1;
                selx2 = (row == selectionY2) ? selectionX2 : mEmulator.mColumns;
            }

            TerminalRow lineObject = screen.allocateFullLineIfNecessary(screen.externalToInternalRow(row));
            final char[] line = lineObject.mText;
            final int charsUsedInLine = lineObject.getSpaceUsed();

            long lastRunStyle = 0;
            boolean lastRunInsideCursor = false;
            boolean lastRunInsideSelection = false;
            int lastRunStartColumn = -1;
            int lastRunStartIndex = 0;
            boolean lastRunFontWidthMismatch = false;
            int currentCharIndex = 0;
            float measuredWidthForRun = 0.f;

            for (int column = 0; column < columns; ) {
                final char charAtIndex = line[currentCharIndex];
                final boolean charIsHighsurrogate = Character.isHighSurrogate(charAtIndex) && (currentCharIndex + 1 < line.length);
                final int charsForCodePoint = charIsHighsurrogate ? 2 : 1;
                final int codePoint = charIsHighsurrogate ? Character.toCodePoint(charAtIndex, line[currentCharIndex + 1]) : charAtIndex;
                final int codePointWcWidth = WcWidth.width(codePoint);
                final boolean insideCursor = (cursorX == column || (codePointWcWidth == 2 && cursorX == column + 1));
                final boolean insideSelection = column >= selx1 && column <= selx2;
                final long style = lineObject.getStyle(column);

                // Check if the measured text width for this code point is not the same as that expected by wcwidth().
                // This could happen for some fonts which are not truly monospace, or for more exotic characters such as
                // smileys which android font renders as wide.
                // If this is detected, we draw this code point scaled to match what wcwidth() expects.
                final float measuredCodePointWidth = (codePoint < asciiMeasures.length) ? asciiMeasures[codePoint] : mTextPaint.measureText(line,
                    currentCharIndex, charsForCodePoint);
                final boolean fontWidthMismatch = Math.abs(measuredCodePointWidth / mFontWidth - codePointWcWidth) > 0.01;

                if (style != lastRunStyle || insideCursor != lastRunInsideCursor || insideSelection != lastRunInsideSelection || fontWidthMismatch || lastRunFontWidthMismatch) {
                    if (column == 0) {
                        // Skip first column as there is nothing to draw, just record the current style.
                    } else {
                        final int columnWidthSinceLastRun = column - lastRunStartColumn;
                        final int charsSinceLastRun = currentCharIndex - lastRunStartIndex;
                        int cursorColor = lastRunInsideCursor ? mEmulator.mColors.mCurrentColors[TextStyle.COLOR_INDEX_CURSOR] : 0;
                        boolean invertCursorTextColor = false;
                        if (lastRunInsideCursor && cursorShape == TerminalEmulator.TERMINAL_CURSOR_STYLE_BLOCK) {
                            invertCursorTextColor = true;
                        }
                        drawTextRun(canvas, line, palette, heightOffset, lastRunStartColumn, columnWidthSinceLastRun,
                            lastRunStartIndex, charsSinceLastRun, measuredWidthForRun,
                            cursorColor, cursorShape, lastRunStyle, reverseVideo || invertCursorTextColor || lastRunInsideSelection);
                    }
                    measuredWidthForRun = 0.f;
                    lastRunStyle = style;
                    lastRunInsideCursor = insideCursor;
                    lastRunInsideSelection = insideSelection;
                    lastRunStartColumn = column;
                    lastRunStartIndex = currentCharIndex;
                    lastRunFontWidthMismatch = fontWidthMismatch;
                }
                measuredWidthForRun += measuredCodePointWidth;
                column += codePointWcWidth;
                currentCharIndex += charsForCodePoint;
                while (currentCharIndex < charsUsedInLine && WcWidth.width(line, currentCharIndex) <= 0) {
                    // Eat combining chars so that they are treated as part of the last non-combining code point,
                    // instead of e.g. being considered inside the cursor in the next run.
                    currentCharIndex += Character.isHighSurrogate(line[currentCharIndex]) ? 2 : 1;
                }
            }

            final int columnWidthSinceLastRun = columns - lastRunStartColumn;
            final int charsSinceLastRun = currentCharIndex - lastRunStartIndex;
            int cursorColor = lastRunInsideCursor ? mEmulator.mColors.mCurrentColors[TextStyle.COLOR_INDEX_CURSOR] : 0;
            boolean invertCursorTextColor = false;
            if (lastRunInsideCursor && cursorShape == TerminalEmulator.TERMINAL_CURSOR_STYLE_BLOCK) {
                invertCursorTextColor = true;
            }
            drawTextRun(canvas, line, palette, heightOffset, lastRunStartColumn, columnWidthSinceLastRun, lastRunStartIndex, charsSinceLastRun,
                measuredWidthForRun, cursorColor, cursorShape, lastRunStyle, reverseVideo || invertCursorTextColor || lastRunInsideSelection);
        }
    }

    private void drawTextRun(Canvas canvas, char[] text, int[] palette, float y, int startColumn, int runWidthColumns,
                             int startCharIndex, int runWidthChars, float mes, int cursor, int cursorStyle,
                             long textStyle, boolean reverseVideo) {
        int foreColor = TextStyle.decodeForeColor(textStyle);
        final int effect = TextStyle.decodeEffect(textStyle);
        int backColor = TextStyle.decodeBackColor(textStyle);
        final boolean bold = (effect & (TextStyle.CHARACTER_ATTRIBUTE_BOLD | TextStyle.CHARACTER_ATTRIBUTE_BLINK)) != 0;
        final boolean underline = (effect & TextStyle.CHARACTER_ATTRIBUTE_UNDERLINE) != 0;
        final boolean italic = (effect & TextStyle.CHARACTER_ATTRIBUTE_ITALIC) != 0;
        final boolean strikeThrough = (effect & TextStyle.CHARACTER_ATTRIBUTE_STRIKETHROUGH) != 0;
        final boolean dim = (effect & TextStyle.CHARACTER_ATTRIBUTE_DIM) != 0;

        if ((foreColor & 0xff000000) != 0xff000000) {
            // Let bold have bright colors if applicable (one of the first 8):
            if (bold && foreColor >= 0 && foreColor < 8) foreColor += 8;
            foreColor = palette[foreColor];
        }

        if ((backColor & 0xff000000) != 0xff000000) {
            backColor = palette[backColor];
        }

        // Reverse video here if _one and only one_ of the reverse flags are set:
        final boolean reverseVideoHere = reverseVideo ^ (effect & (TextStyle.CHARACTER_ATTRIBUTE_INVERSE)) != 0;
        if (reverseVideoHere) {
            int tmp = foreColor;
            foreColor = backColor;
            backColor = tmp;
        }

        float left = startColumn * mFontWidth;
        float right = left + runWidthColumns * mFontWidth;

        mes = mes / mFontWidth;
        boolean stretchToFillCell = false;
        if (runWidthChars > 0) {
            int firstCp = Character.codePointAt(text, startCharIndex);
            stretchToFillCell = isBoxOrBlockGlyph(firstCp);
        }
        float[] fit = computeHorizontalFit(runWidthColumns, mes, stretchToFillCell);
        float scaleX = fit[0];
        float centerOffsetPx = fit[1] * mFontWidth;

        boolean savedMatrix = false;
        if (Math.abs(scaleX - 1.0f) > 0.001f) {
            canvas.save();
            canvas.scale(scaleX, 1.f);
            left /= scaleX;
            right /= scaleX;
            savedMatrix = true;
        }

        if (backColor != palette[TextStyle.COLOR_INDEX_BACKGROUND]) {
            // Only draw non-default background across the entire cell.
            mTextPaint.setColor(backColor);
            canvas.drawRect(left, y - mFontLineSpacingAndAscent + mFontAscent, right, y, mTextPaint);
        }

        if (cursor != 0) {
            mTextPaint.setColor(cursor);
            float cursorHeight = mFontLineSpacingAndAscent - mFontAscent;
            float cursorRight = right;
            if (cursorStyle == TerminalEmulator.TERMINAL_CURSOR_STYLE_UNDERLINE) cursorHeight /= 4.f;
            else if (cursorStyle == TerminalEmulator.TERMINAL_CURSOR_STYLE_BAR) cursorRight -= ((right - left) * 3.f) / 4.f;
            canvas.drawRect(left, y - cursorHeight, cursorRight, y, mTextPaint);
        }

        if ((effect & TextStyle.CHARACTER_ATTRIBUTE_INVISIBLE) == 0) {
            if (dim) {
                int red = (0xFF & (foreColor >> 16));
                int green = (0xFF & (foreColor >> 8));
                int blue = (0xFF & foreColor);
                // Dim color handling used by libvte which in turn took it from xterm
                // (https://bug735245.bugzilla-attachments.gnome.org/attachment.cgi?id=284267):
                red = red * 2 / 3;
                green = green * 2 / 3;
                blue = blue * 2 / 3;
                foreColor = 0xFF000000 + (red << 16) + (green << 8) + blue;
            }

            boolean manualCellDecorations = centerOffsetPx > 0.01f && (underline || strikeThrough);
            mTextPaint.setFakeBoldText(bold);
            mTextPaint.setUnderlineText(underline && !manualCellDecorations);
            mTextPaint.setTextSkewX(italic ? -0.35f : 0.f);
            mTextPaint.setStrikeThruText(strikeThrough && !manualCellDecorations);
            mTextPaint.setColor(foreColor);

            float baselineY = y - mFontLineSpacingAndAscent;
            float textLeft = left + centerOffsetPx;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                canvas.drawTextRun(text, startCharIndex, runWidthChars, startCharIndex, runWidthChars, textLeft, baselineY, false, mTextPaint);
            } else {
                canvas.drawText(text, startCharIndex, runWidthChars, textLeft, baselineY, mTextPaint);
            }

            if (manualCellDecorations) {
                float stroke = Math.max(1.5f, mTextSize * 0.06f);
                mTextPaint.setStrokeWidth(stroke);
                if (underline) {
                    float underlineY = baselineY + Math.max(2.f, mTextSize * 0.12f);
                    canvas.drawLine(left, underlineY, right, underlineY, mTextPaint);
                }
                if (strikeThrough) {
                    float strikeY = baselineY - mTextSize * 0.28f;
                    canvas.drawLine(left, strikeY, right, strikeY, mTextPaint);
                }
            }
        }

        if (savedMatrix) canvas.restore();
    }

    public float getFontWidth() {
        return mFontWidth;
    }

    public int getFontLineSpacing() {
        return mFontLineSpacing;
    }
}
