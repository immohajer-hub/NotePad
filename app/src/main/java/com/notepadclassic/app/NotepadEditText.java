package com.notepadclassic.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.widget.EditText;

/**
 * EditText that tells the activity when the cursor moves (for the status bar)
 * and can draw faint ruled lines like a paper notebook.
 */
public class NotepadEditText extends EditText {

    public Runnable selectionListener;
    private boolean ruled = false;
    private final Paint rulePaint = new Paint();

    public NotepadEditText(Context context) {
        super(context);
        init();
    }

    public NotepadEditText(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        rulePaint.setStrokeWidth(Math.max(1f, getResources().getDisplayMetrics().density));
    }

    /** Turn the faint ruled lines on or off. */
    public void setRuled(boolean on, int color) {
        ruled = on;
        rulePaint.setColor(color);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (ruled) {
            int lh = getLineHeight();
            if (lh > 0) {
                int baseline = getLineBounds(0, null);
                int y0 = baseline + Math.round(getResources().getDisplayMetrics().density * 4);
                int top = getScrollY();
                int bottom = top + getHeight();
                int k = (top - y0) / lh;
                if (k < 0) k = 0;
                float left = getScrollX();
                float right = left + getWidth();
                for (int y = y0 + k * lh; y <= bottom; y += lh) {
                    canvas.drawLine(left, y, right, y, rulePaint);
                }
            }
        }
        super.onDraw(canvas);
    }

    @Override
    protected void onSelectionChanged(int selStart, int selEnd) {
        super.onSelectionChanged(selStart, selEnd);
        if (selectionListener != null) {
            selectionListener.run();
        }
    }
}
