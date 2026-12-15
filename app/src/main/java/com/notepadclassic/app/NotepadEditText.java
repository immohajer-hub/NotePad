package com.notepadclassic.app;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.EditText;

/** EditText that tells the activity when the cursor moves (for the status bar). */
public class NotepadEditText extends EditText {

    public Runnable selectionListener;

    public NotepadEditText(Context context) {
        super(context);
    }

    public NotepadEditText(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    protected void onSelectionChanged(int selStart, int selEnd) {
        super.onSelectionChanged(selStart, selEnd);
        if (selectionListener != null) {
            selectionListener.run();
        }
    }
}
