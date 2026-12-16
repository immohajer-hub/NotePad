package com.notepadclassic.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.print.PrintManager;
import android.provider.OpenableColumns;
import android.text.TextUtils;
import android.view.ScaleGestureDetector;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A faithful copy of classic Windows Notepad for Android.
 * Files are opened and saved through Android's system file picker,
 * so a text file can be stored in any folder without special permissions.
 */
public class MainActivity extends Activity {

    private static final int REQ_OPEN = 1;
    private static final int REQ_SAVE_AS = 2;
    private static final long MAX_FILE_BYTES = 8L * 1024 * 1024;

    private static final String[] FAMILIES = {"monospace", "sans-serif", "serif"};
    private static final String[] FAMILY_NAMES = {"Monospace", "Sans Serif", "Serif"};
    private static final int[] STYLES = {Typeface.NORMAL, Typeface.BOLD, Typeface.ITALIC, Typeface.BOLD_ITALIC};
    private static final int[] SIZES = {8, 9, 10, 11, 12, 14, 16, 18, 20, 24, 28, 36, 48, 72};

    private static final String[] LANG_CODES = {"", "en", "fa", "ar", "tr", "de", "fr", "es", "ru"};
    private static final String[] LANG_NAMES = {null, "English", "فارسی", "العربية", "Türkçe",
            "Deutsch", "Français", "Español", "Русский"};

    private SharedPreferences prefs;
    private NotepadEditText editor;
    private TextView titleView;
    private TextView statusView;

    // current document
    private Uri currentUri = null;
    private String currentName = null;
    private boolean modified = false;
    private boolean crlf = false;
    private Charset charset = StandardCharsets.UTF_8;
    private boolean bom = false;

    // settings
    private boolean wordWrap = true;
    private boolean statusBarOn = true;
    private int fontFamily = 0;
    private int fontStyle = 0;
    private int fontSize = 14;

    // find state
    private String lastFind = "";
    private boolean lastMatchCase = false;
    private boolean lastUp = false;

    // undo
    private final ArrayDeque<String> undoStack = new ArrayDeque<>();
    private long lastPush = 0;
    private boolean ignoreChange = false;

    private Runnable afterSave = null;

    private boolean darkMode = false;
    private float fontSizeF = 14f;
    private ScaleGestureDetector scaleDetector;
    private WebView printWebView;
    private final int[] barViewIds = {R.id.m_file, R.id.m_edit, R.id.m_format, R.id.m_view, R.id.m_help};
    private static final String[] ENC_NAMES = {"ANSI", "UTF-8", "UTF-8 with BOM",
            "Unicode (UTF-16 LE)", "Unicode big endian (UTF-16 BE)"};

    // ------------------------------------------------------------------
    // Language handling: apply the language chosen in Help > Language
    // ------------------------------------------------------------------
    @Override
    protected void attachBaseContext(Context base) {
        String lang = base.getSharedPreferences("notepad", MODE_PRIVATE).getString("lang", "");
        if (lang != null && !lang.isEmpty()) {
            Locale locale = new Locale(lang);
            Locale.setDefault(locale);
            Configuration config = new Configuration(base.getResources().getConfiguration());
            config.setLocale(locale);
            base = base.createConfigurationContext(config);
        }
        super.attachBaseContext(base);
    }

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences("notepad", MODE_PRIVATE);
        wordWrap = prefs.getBoolean("wrap", true);
        statusBarOn = prefs.getBoolean("status", true);
        fontFamily = prefs.getInt("fontFamily", 0);
        fontStyle = prefs.getInt("fontStyle", 0);
        fontSize = prefs.getInt("fontSize", 14);
        fontSizeF = fontSize;
        darkMode = prefs.getBoolean("dark", false);

        editor = findViewById(R.id.editor);
        titleView = findViewById(R.id.title_view);
        statusView = findViewById(R.id.status_view);

        editor.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                if (ignoreChange) return;
                long now = SystemClock.uptimeMillis();
                if (undoStack.isEmpty() || now - lastPush > 1000) {
                    undoStack.push(s.toString());
                    while (undoStack.size() > 50) undoStack.removeLast();
                }
                lastPush = now;
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (ignoreChange) return;
                if (!modified) {
                    modified = true;
                    updateTitle();
                }
                updateStatus();
            }
        });
        editor.selectionListener = this::updateStatus;

        int[] barIds = {R.id.m_file, R.id.m_edit, R.id.m_format, R.id.m_view, R.id.m_help};
        int[] menuRes = {R.menu.menu_file, R.menu.menu_edit, R.menu.menu_format, R.menu.menu_view, R.menu.menu_help};
        for (int i = 0; i < barIds.length; i++) {
            final int res = menuRes[i];
            findViewById(barIds[i]).setOnClickListener(v -> showMenu(v, res));
        }

        applyTheme();
        applyFont();
        applyWrap();
        updateTitle();
        updateStatus();

        // pinch with two fingers to change the text size
        scaleDetector = new ScaleGestureDetector(this, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector d) {
                fontSizeF = Math.max(8f, Math.min(72f, fontSizeF * d.getScaleFactor()));
                editor.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeF);
                return true;
            }

            @Override
            public void onScaleEnd(ScaleGestureDetector d) {
                fontSize = Math.round(fontSizeF);
                prefs.edit().putInt("fontSize", fontSize).apply();
            }
        });
        editor.setOnTouchListener((v, ev) -> {
            scaleDetector.onTouchEvent(ev);
            return scaleDetector.isInProgress();
        });

        if (savedInstanceState == null) {
            if (!handleIntent(getIntent())) loadDraft();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("uri", currentUri == null ? null : currentUri.toString());
        out.putString("name", currentName);
        out.putBoolean("modified", modified);
        out.putBoolean("crlf", crlf);
        out.putString("charset", charset.name());
        out.putBoolean("bom", bom);
    }

    @Override
    protected void onRestoreInstanceState(Bundle in) {
        super.onRestoreInstanceState(in);
        String u = in.getString("uri");
        currentUri = u == null ? null : Uri.parse(u);
        currentName = in.getString("name");
        modified = in.getBoolean("modified", false);
        crlf = in.getBoolean("crlf", false);
        bom = in.getBoolean("bom", false);
        try {
            charset = Charset.forName(in.getString("charset", "UTF-8"));
        } catch (Exception e) {
            charset = StandardCharsets.UTF_8;
        }
        undoStack.clear();
        lastPush = 0;
        updateTitle();
        updateStatus();
    }

    @Override
    protected void onPause() {
        super.onPause();
        // keep a private copy of unsaved text so it is not lost if the system closes the app
        if (modified) saveDraft();
    }

    @Override
    public void onBackPressed() {
        doExit();
    }

    private boolean handleIntent(Intent intent) {
        boolean handled = false;
        if (intent == null) return false;
        String action = intent.getAction();
        if (Intent.ACTION_VIEW.equals(action) || Intent.ACTION_EDIT.equals(action)) {
            final Uri u = intent.getData();
            if (u != null) {
                handled = true;
                confirmDiscard(() -> loadUri(u));
            }
        } else if (Intent.ACTION_SEND.equals(action)) {
            final String text = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (text != null) {
                handled = true;
                confirmDiscard(() -> {
                    crlf = false;
                    charset = StandardCharsets.UTF_8;
                    bom = false;
                    setDocument(text, null, null);
                    modified = true;
                    updateTitle();
                });
            }
        }
        return handled;
    }

    // ------------------------------------------------------------------
    // Keyboard shortcuts (for phones with a hardware keyboard)
    // ------------------------------------------------------------------
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (e.isCtrlPressed()) {
                switch (e.getKeyCode()) {
                    case KeyEvent.KEYCODE_S:
                        if (e.isShiftPressed()) saveAs(null);
                        else doSave(null);
                        return true;
                    case KeyEvent.KEYCODE_O:
                        doOpen();
                        return true;
                    case KeyEvent.KEYCODE_N:
                        doNew();
                        return true;
                    case KeyEvent.KEYCODE_F:
                        showFind();
                        return true;
                    case KeyEvent.KEYCODE_H:
                        showReplace();
                        return true;
                    case KeyEvent.KEYCODE_G:
                        if (!wordWrap) showGoTo();
                        return true;
                    case KeyEvent.KEYCODE_Z:
                        doUndo();
                        return true;
                    default:
                        break;
                }
            } else if (e.getKeyCode() == KeyEvent.KEYCODE_F3) {
                findNext();
                return true;
            } else if (e.getKeyCode() == KeyEvent.KEYCODE_F5) {
                insertTimeDate();
                return true;
            }
        }
        return super.dispatchKeyEvent(e);
    }

    // ------------------------------------------------------------------
    // Menu bar
    // ------------------------------------------------------------------
    private void showMenu(View anchor, int menuRes) {
        PopupMenu pm = new PopupMenu(this, anchor);
        pm.getMenuInflater().inflate(menuRes, pm.getMenu());
        prepareMenu(pm.getMenu());
        pm.setOnMenuItemClickListener((MenuItem item) -> {
            onMenuAction(item.getItemId());
            return true;
        });
        pm.show();
    }

    private void setEnabled(Menu m, int id, boolean enabled) {
        MenuItem it = m.findItem(id);
        if (it != null) it.setEnabled(enabled);
    }

    private void prepareMenu(Menu m) {
        boolean hasSel = editor.getSelectionStart() != editor.getSelectionEnd();
        setEnabled(m, R.id.edit_undo, !undoStack.isEmpty());
        setEnabled(m, R.id.edit_cut, hasSel);
        setEnabled(m, R.id.edit_copy, hasSel);
        setEnabled(m, R.id.edit_delete, hasSel);
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        setEnabled(m, R.id.edit_paste, cm != null && cm.hasPrimaryClip());
        setEnabled(m, R.id.edit_find_next, !lastFind.isEmpty());
        setEnabled(m, R.id.edit_goto, !wordWrap);

        MenuItem wrap = m.findItem(R.id.fmt_word_wrap);
        if (wrap != null) wrap.setChecked(wordWrap);
        MenuItem dark = m.findItem(R.id.view_dark_mode);
        if (dark != null) dark.setChecked(darkMode);
        MenuItem sb = m.findItem(R.id.view_status_bar);
        if (sb != null) {
            sb.setChecked(statusBarOn && !wordWrap);
            sb.setEnabled(!wordWrap);
        }
    }

    private void onMenuAction(int id) {
        if (id == R.id.file_new) doNew();
        else if (id == R.id.file_open) doOpen();
        else if (id == R.id.file_save) doSave(null);
        else if (id == R.id.file_save_as) saveAs(null);
        else if (id == R.id.file_exit) doExit();
        else if (id == R.id.file_recent) showRecent();
        else if (id == R.id.file_encoding) showEncoding();
        else if (id == R.id.file_print) doPrint();
        else if (id == R.id.file_share) doShare();
        else if (id == R.id.edit_undo) doUndo();
        else if (id == R.id.edit_cut) doCut();
        else if (id == R.id.edit_copy) doCopy();
        else if (id == R.id.edit_paste) doPaste();
        else if (id == R.id.edit_delete) doDelete();
        else if (id == R.id.edit_find) showFind();
        else if (id == R.id.edit_find_next) findNext();
        else if (id == R.id.edit_replace) showReplace();
        else if (id == R.id.edit_goto) showGoTo();
        else if (id == R.id.edit_select_all) {
            editor.requestFocus();
            editor.selectAll();
        } else if (id == R.id.edit_time_date) insertTimeDate();
        else if (id == R.id.fmt_word_wrap) {
            wordWrap = !wordWrap;
            prefs.edit().putBoolean("wrap", wordWrap).apply();
            applyWrap();
        } else if (id == R.id.fmt_font) showFont();
        else if (id == R.id.view_status_bar) {
            statusBarOn = !statusBarOn;
            prefs.edit().putBoolean("status", statusBarOn).apply();
            applyWrap();
        } else if (id == R.id.view_dark_mode) {
            darkMode = !darkMode;
            prefs.edit().putBoolean("dark", darkMode).apply();
            applyTheme();
        } else if (id == R.id.help_language) showLanguage();
        else if (id == R.id.help_about) showAbout();
    }

    // ------------------------------------------------------------------
    // Look & feel
    // ------------------------------------------------------------------
    private void applyFont() {
        int fi = Math.max(0, Math.min(fontFamily, FAMILIES.length - 1));
        int si = Math.max(0, Math.min(fontStyle, STYLES.length - 1));
        editor.setTypeface(Typeface.create(FAMILIES[fi], STYLES[si]));
        editor.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSize);
    }

    private void applyWrap() {
        editor.setHorizontallyScrolling(!wordWrap);
        statusView.setVisibility(!wordWrap && statusBarOn ? View.VISIBLE : View.GONE);
        updateStatus();
    }

    private String displayName() {
        return currentName != null ? currentName : getString(R.string.untitled);
    }

    private void updateTitle() {
        titleView.setText((modified ? "*" : "") + displayName() + " - " + getString(R.string.app_name));
    }

    private void updateStatus() {
        if (statusView == null || editor == null) return;
        if (statusView.getVisibility() != View.VISIBLE) return;
        Editable t = editor.getText();
        int pos = Math.max(0, Math.min(editor.getSelectionStart(), t.length()));
        int line = 1;
        int lastNewline = -1;
        for (int i = 0; i < pos; i++) {
            if (t.charAt(i) == '\n') {
                line++;
                lastNewline = i;
            }
        }
        statusView.setText(getString(R.string.status_ln_col, line, pos - lastNewline));
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(20), dp(12), dp(20), dp(8));
        return l;
    }

    private TextView label(int resId) {
        TextView t = new TextView(this);
        t.setText(resId);
        t.setPadding(0, dp(8), 0, dp(2));
        return t;
    }

    // ------------------------------------------------------------------
    // File menu
    // ------------------------------------------------------------------
    private void confirmDiscard(final Runnable next) {
        if (!modified) {
            next.run();
            return;
        }
        new AlertDialog.Builder(this)
                .setMessage(getString(R.string.save_changes_msg, displayName()))
                .setPositiveButton(R.string.file_save, (d, w) -> doSave(next))
                .setNegativeButton(R.string.dont_save, (d, w) -> {
                    modified = false;
                    clearDraft();
                    next.run();
                })
                .setNeutralButton(R.string.cancel, null)
                .show();
    }

    private void setDocument(String text, Uri uri, String name) {
        ignoreChange = true;
        editor.setText(text);
        editor.setSelection(0);
        ignoreChange = false;
        undoStack.clear();
        lastPush = 0;
        clearDraft();
        currentUri = uri;
        currentName = name;
        modified = false;
        updateTitle();
        updateStatus();
    }

    private void doNew() {
        confirmDiscard(() -> {
            crlf = false;
            charset = StandardCharsets.UTF_8;
            bom = false;
            setDocument("", null, null);
        });
    }

    private void doExit() {
        confirmDiscard(this::finish);
    }

    private void doOpen() {
        confirmDiscard(() -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(i, REQ_OPEN);
        });
    }

    private void doSave(Runnable after) {
        if (currentUri == null) {
            saveAs(after);
            return;
        }
        if (writeTo(currentUri)) {
            markSaved();
            if (after != null) after.run();
        } else {
            Toast.makeText(this, R.string.error_save, Toast.LENGTH_LONG).show();
            saveAs(after);
        }
    }

    private void saveAs(Runnable after) {
        afterSave = after;
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TITLE, currentName != null ? currentName : getString(R.string.untitled) + ".txt");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(i, REQ_SAVE_AS);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_OPEN) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                Uri u = data.getData();
                persist(u, data.getFlags());
                loadUri(u);
            }
        } else if (requestCode == REQ_SAVE_AS) {
            Runnable after = afterSave;
            afterSave = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                Uri u = data.getData();
                persist(u, data.getFlags());
                if (writeTo(u)) {
                    currentUri = u;
                    currentName = queryName(u);
                    markSaved();
                    addRecent(u, currentName);
                    if (after != null) after.run();
                } else {
                    Toast.makeText(this, R.string.error_save, Toast.LENGTH_LONG).show();
                }
            }
        }
    }

    private void persist(Uri u, int flags) {
        try {
            int f = flags & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            getContentResolver().takePersistableUriPermission(u, f);
        } catch (Exception ignored) {
            // not every provider supports persistable permissions
        }
    }

    private String queryName(Uri u) {
        try (Cursor c = getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String n = c.getString(0);
                if (n != null && !n.isEmpty()) return n;
            }
        } catch (Exception ignored) {
        }
        String p = u.getLastPathSegment();
        if (p != null && !p.isEmpty()) {
            int slash = p.lastIndexOf('/');
            return slash >= 0 ? p.substring(slash + 1) : p;
        }
        return getString(R.string.untitled);
    }

    private String fallbackCharsetName() {
        String lang = Locale.getDefault().getLanguage();
        switch (lang) {
            case "fa":
            case "ar":
                return "windows-1256";
            case "tr":
                return "windows-1254";
            case "ru":
                return "windows-1251";
            default:
                return "windows-1252";
        }
    }

    private void loadUri(Uri u) {
        try (InputStream in = getContentResolver().openInputStream(u)) {
            if (in == null) throw new IllegalStateException("no stream");
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            long total = 0;
            while ((n = in.read(buf)) != -1) {
                total += n;
                if (total > MAX_FILE_BYTES) {
                    Toast.makeText(this, R.string.file_too_large, Toast.LENGTH_LONG).show();
                    return;
                }
                bos.write(buf, 0, n);
            }
            byte[] d = bos.toByteArray();

            int off = 0;
            Charset cs = StandardCharsets.UTF_8;
            boolean hasBom = false;
            if (d.length >= 3 && (d[0] & 0xFF) == 0xEF && (d[1] & 0xFF) == 0xBB && (d[2] & 0xFF) == 0xBF) {
                off = 3;
                hasBom = true;
            } else if (d.length >= 2 && (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xFE) {
                off = 2;
                cs = StandardCharsets.UTF_16LE;
                hasBom = true;
            } else if (d.length >= 2 && (d[0] & 0xFF) == 0xFE && (d[1] & 0xFF) == 0xFF) {
                off = 2;
                cs = StandardCharsets.UTF_16BE;
                hasBom = true;
            }

            String s;
            if (cs == StandardCharsets.UTF_8) {
                try {
                    s = StandardCharsets.UTF_8.newDecoder()
                            .onMalformedInput(CodingErrorAction.REPORT)
                            .onUnmappableCharacter(CodingErrorAction.REPORT)
                            .decode(ByteBuffer.wrap(d, off, d.length - off))
                            .toString();
                } catch (CharacterCodingException e) {
                    // Old "ANSI" file (for example saved by Windows Notepad)
                    cs = Charset.forName(fallbackCharsetName());
                    s = new String(d, off, d.length - off, cs);
                }
            } else {
                s = new String(d, off, d.length - off, cs);
            }

            boolean hasCrlf = s.contains("\r\n");
            s = s.replace("\r\n", "\n").replace('\r', '\n');

            crlf = hasCrlf;
            charset = cs;
            bom = hasBom;
            String nm = queryName(u);
            setDocument(s, u, nm);
            addRecent(u, nm);
        } catch (Exception e) {
            Toast.makeText(this, R.string.error_open, Toast.LENGTH_LONG).show();
            removeRecent(u);
        }
    }

    private boolean writeTo(Uri u) {
        try {
            String t = editor.getText().toString();
            if (crlf) t = t.replace("\n", "\r\n");
            if (!charset.newEncoder().canEncode(t)) {
                // the text now has characters the old encoding cannot hold
                charset = StandardCharsets.UTF_8;
                bom = false;
            }
            byte[] body = t.getBytes(charset);
            try (OutputStream out = getContentResolver().openOutputStream(u, "wt")) {
                if (out == null) return false;
                if (bom) {
                    if (charset == StandardCharsets.UTF_8) {
                        out.write(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});
                    } else if (charset == StandardCharsets.UTF_16LE) {
                        out.write(new byte[]{(byte) 0xFF, (byte) 0xFE});
                    } else if (charset == StandardCharsets.UTF_16BE) {
                        out.write(new byte[]{(byte) 0xFE, (byte) 0xFF});
                    }
                }
                out.write(body);
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // ------------------------------------------------------------------
    // Edit menu
    // ------------------------------------------------------------------
    private int selStart() {
        return Math.max(0, Math.min(editor.getSelectionStart(), editor.getSelectionEnd()));
    }

    private int selEnd() {
        return Math.max(0, Math.max(editor.getSelectionStart(), editor.getSelectionEnd()));
    }

    private String selectedText() {
        return editor.getText().subSequence(selStart(), selEnd()).toString();
    }

    private void replaceSelection(CharSequence text) {
        int s = selStart();
        int e = selEnd();
        editor.getText().replace(s, e, text);
        editor.setSelection(Math.min(s + text.length(), editor.getText().length()));
    }

    private void doUndo() {
        if (undoStack.isEmpty()) return;
        String prev = undoStack.pop();
        ignoreChange = true;
        editor.setText(prev);
        editor.setSelection(prev.length());
        ignoreChange = false;
        lastPush = 0;
        modified = true;
        updateTitle();
        updateStatus();
    }

    private void doCopy() {
        if (selStart() == selEnd()) return;
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("text", selectedText()));
    }

    private void doCut() {
        if (selStart() == selEnd()) return;
        doCopy();
        replaceSelection("");
    }

    private void doDelete() {
        if (selStart() == selEnd()) return;
        replaceSelection("");
    }

    private void doPaste() {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm == null || !cm.hasPrimaryClip()) return;
        ClipData clip = cm.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) return;
        CharSequence t = clip.getItemAt(0).coerceToText(this);
        if (t != null) replaceSelection(t);
    }

    private void insertTimeDate() {
        String s = new SimpleDateFormat("h:mm a M/d/yyyy", Locale.getDefault()).format(new Date());
        replaceSelection(s);
    }

    // ------------------------------------------------------------------
    // Find / Replace / Go To
    // ------------------------------------------------------------------
    private int search(String text, String q, int from, boolean matchCase, boolean up) {
        int qlen = q.length();
        if (qlen == 0) return -1;
        boolean ic = !matchCase;
        if (!up) {
            for (int i = Math.max(0, from); i <= text.length() - qlen; i++) {
                if (text.regionMatches(ic, i, q, 0, qlen)) return i;
            }
        } else {
            for (int i = Math.min(from, text.length() - qlen); i >= 0; i--) {
                if (text.regionMatches(ic, i, q, 0, qlen)) return i;
            }
        }
        return -1;
    }

    private boolean findNext() {
        if (lastFind.isEmpty()) {
            showFind();
            return false;
        }
        String text = editor.getText().toString();
        int from = lastUp ? selStart() - lastFind.length() : selEnd();
        int idx = search(text, lastFind, from, lastMatchCase, lastUp);
        if (idx < 0) {
            new AlertDialog.Builder(this)
                    .setMessage(getString(R.string.not_found, lastFind))
                    .setPositiveButton(R.string.ok, null)
                    .show();
            return false;
        }
        editor.requestFocus();
        editor.setSelection(idx, idx + lastFind.length());
        return true;
    }

    private String initialFindText() {
        if (selStart() != selEnd() && selEnd() - selStart() <= 100) {
            String s = selectedText();
            if (s.indexOf('\n') < 0) return s;
        }
        return lastFind;
    }

    private void showFind() {
        LinearLayout v = column();
        v.addView(label(R.string.find_what));
        final EditText in = new EditText(this);
        in.setSingleLine(true);
        in.setText(initialFindText());
        in.selectAll();
        v.addView(in);

        final CheckBox cb = new CheckBox(this);
        cb.setText(R.string.match_case);
        cb.setChecked(lastMatchCase);
        v.addView(cb);

        v.addView(label(R.string.direction));
        RadioGroup rg = new RadioGroup(this);
        rg.setOrientation(RadioGroup.HORIZONTAL);
        final RadioButton up = new RadioButton(this);
        up.setId(View.generateViewId());
        up.setText(R.string.up);
        final RadioButton down = new RadioButton(this);
        down.setId(View.generateViewId());
        down.setText(R.string.down);
        rg.addView(up);
        rg.addView(down);
        if (lastUp) up.setChecked(true);
        else down.setChecked(true);
        v.addView(rg);

        Button go = new Button(this);
        go.setText(R.string.edit_find_next);
        v.addView(go);

        final AlertDialog d = new AlertDialog.Builder(this)
                .setView(v)
                .setNegativeButton(R.string.cancel, null)
                .create();
        go.setOnClickListener(x -> {
            String q = in.getText().toString();
            if (q.isEmpty()) return;
            lastFind = q;
            lastMatchCase = cb.isChecked();
            lastUp = up.isChecked();
            if (findNext()) d.dismiss();
        });
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
    }

    private void showReplace() {
        LinearLayout v = column();
        v.addView(label(R.string.find_what));
        final EditText in = new EditText(this);
        in.setSingleLine(true);
        in.setText(initialFindText());
        in.selectAll();
        v.addView(in);

        v.addView(label(R.string.replace_with));
        final EditText rep = new EditText(this);
        rep.setSingleLine(true);
        v.addView(rep);

        final CheckBox cb = new CheckBox(this);
        cb.setText(R.string.match_case);
        cb.setChecked(lastMatchCase);
        v.addView(cb);

        Button bNext = new Button(this);
        bNext.setText(R.string.edit_find_next);
        Button bRep = new Button(this);
        bRep.setText(R.string.replace_btn);
        Button bAll = new Button(this);
        bAll.setText(R.string.replace_all);
        v.addView(bNext);
        v.addView(bRep);
        v.addView(bAll);

        final AlertDialog d = new AlertDialog.Builder(this)
                .setView(v)
                .setNegativeButton(R.string.cancel, null)
                .create();

        bNext.setOnClickListener(x -> {
            String q = in.getText().toString();
            if (q.isEmpty()) return;
            lastFind = q;
            lastMatchCase = cb.isChecked();
            lastUp = false;
            if (findNext()) d.dismiss();
        });

        bRep.setOnClickListener(x -> {
            String q = in.getText().toString();
            if (q.isEmpty()) return;
            lastFind = q;
            lastMatchCase = cb.isChecked();
            lastUp = false;
            if (selStart() != selEnd()) {
                String sel = selectedText();
                boolean same = lastMatchCase ? sel.equals(q) : sel.equalsIgnoreCase(q);
                if (same) replaceSelection(rep.getText().toString());
            }
            if (findNext()) d.dismiss();
        });

        bAll.setOnClickListener(x -> {
            String q = in.getText().toString();
            if (q.isEmpty()) return;
            lastFind = q;
            lastMatchCase = cb.isChecked();
            String r = rep.getText().toString();
            String text = editor.getText().toString();
            boolean ic = !lastMatchCase;
            StringBuilder sb = new StringBuilder();
            int i = 0;
            int count = 0;
            int qlen = q.length();
            while (i <= text.length() - qlen) {
                if (text.regionMatches(ic, i, q, 0, qlen)) {
                    sb.append(r);
                    i += qlen;
                    count++;
                } else {
                    sb.append(text.charAt(i));
                    i++;
                }
            }
            sb.append(text, i, text.length());
            if (count > 0) {
                lastPush = 0;
                editor.setText(sb.toString());
                editor.setSelection(0);
            }
            d.dismiss();
            Toast.makeText(this, getString(R.string.replaced_count, count), Toast.LENGTH_SHORT).show();
        });

        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
    }

    private void showGoTo() {
        LinearLayout v = column();
        v.addView(label(R.string.goto_line));
        final EditText in = new EditText(this);
        in.setInputType(InputType.TYPE_CLASS_NUMBER);
        in.setSingleLine(true);
        v.addView(in);

        final AlertDialog d = new AlertDialog.Builder(this)
                .setView(v)
                .setPositiveButton(R.string.goto_btn, null)
                .setNegativeButton(R.string.cancel, null)
                .create();
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(x -> {
            int line;
            try {
                line = Integer.parseInt(in.getText().toString().trim());
            } catch (NumberFormatException e) {
                return;
            }
            if (line < 1) return;
            String t = editor.getText().toString();
            int pos = 0;
            int cur = 1;
            while (cur < line) {
                int nl = t.indexOf('\n', pos);
                if (nl < 0) {
                    new AlertDialog.Builder(this)
                            .setMessage(R.string.line_beyond)
                            .setPositiveButton(R.string.ok, null)
                            .show();
                    return;
                }
                pos = nl + 1;
                cur++;
            }
            d.dismiss();
            editor.requestFocus();
            editor.setSelection(pos);
        });
    }

    // ------------------------------------------------------------------
    // Format / Help dialogs
    // ------------------------------------------------------------------
    private void showFont() {
        LinearLayout v = column();

        v.addView(label(R.string.font_family));
        final Spinner fam = new Spinner(this);
        fam.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, FAMILY_NAMES));
        fam.setSelection(Math.max(0, Math.min(fontFamily, FAMILY_NAMES.length - 1)));
        v.addView(fam);

        v.addView(label(R.string.font_style));
        final Spinner sty = new Spinner(this);
        String[] styleNames = {
                getString(R.string.style_regular), getString(R.string.style_bold),
                getString(R.string.style_italic), getString(R.string.style_bold_italic)};
        sty.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, styleNames));
        sty.setSelection(Math.max(0, Math.min(fontStyle, styleNames.length - 1)));
        v.addView(sty);

        v.addView(label(R.string.font_size));
        final Spinner siz = new Spinner(this);
        String[] sizeNames = new String[SIZES.length];
        int sel = 0;
        for (int i = 0; i < SIZES.length; i++) {
            sizeNames[i] = String.valueOf(SIZES[i]);
            if (Math.abs(SIZES[i] - fontSize) < Math.abs(SIZES[sel] - fontSize)) sel = i;
        }
        siz.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, sizeNames));
        siz.setSelection(sel);
        v.addView(siz);

        new AlertDialog.Builder(this)
                .setTitle(R.string.fmt_font)
                .setView(v)
                .setPositiveButton(R.string.ok, (d, w) -> {
                    fontFamily = fam.getSelectedItemPosition();
                    fontStyle = sty.getSelectedItemPosition();
                    fontSize = SIZES[siz.getSelectedItemPosition()];
                    fontSizeF = fontSize;
                    prefs.edit()
                            .putInt("fontFamily", fontFamily)
                            .putInt("fontStyle", fontStyle)
                            .putInt("fontSize", fontSize)
                            .apply();
                    applyFont();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showLanguage() {
        String[] names = LANG_NAMES.clone();
        names[0] = getString(R.string.system_default);
        new AlertDialog.Builder(this)
                .setTitle(R.string.language_title)
                .setItems(names, (d, which) -> {
                    prefs.edit().putString("lang", LANG_CODES[which]).apply();
                    recreate();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    // ------------------------------------------------------------------
    // Extras: dark mode, recent files, encoding, print, share, drafts
    // ------------------------------------------------------------------
    private void applyTheme() {
        int bg = darkMode ? 0xFF1E1E1E : 0xFFFFFFFF;
        int fg = darkMode ? 0xFFE6E6E6 : 0xFF000000;
        int bar = darkMode ? 0xFF2D2D2D : 0xFFF0F0F0;
        int title = darkMode ? 0xFF252526 : 0xFFDDE6F3;
        int line = darkMode ? 0xFF444444 : 0xFFC8C8C8;
        findViewById(R.id.root_view).setBackgroundColor(bg);
        titleView.setBackgroundColor(title);
        titleView.setTextColor(fg);
        findViewById(R.id.menu_bar).setBackgroundColor(bar);
        for (int id : barViewIds) {
            ((TextView) findViewById(id)).setTextColor(fg);
        }
        findViewById(R.id.divider).setBackgroundColor(line);
        editor.setBackgroundColor(bg);
        editor.setTextColor(fg);
        editor.setHighlightColor(darkMode ? 0x663399FF : 0x6633B5E5);
        statusView.setBackgroundColor(bar);
        statusView.setTextColor(darkMode ? 0xFFCCCCCC : 0xFF333333);
        getWindow().setStatusBarColor(title);
        View decor = getWindow().getDecorView();
        int flags = decor.getSystemUiVisibility();
        if (darkMode) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        else flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        decor.setSystemUiVisibility(flags);
    }

    private void markSaved() {
        modified = false;
        updateTitle();
        clearDraft();
    }

    // ---- recent files ----
    private List<String[]> loadRecent() {
        List<String[]> list = new ArrayList<>();
        String s = prefs.getString("recent", "");
        if (s != null) {
            for (String line : s.split("\n")) {
                if (line.isEmpty()) continue;
                String[] p = line.split("\t", 2);
                if (p.length == 2) list.add(p);
            }
        }
        return list;
    }

    private void storeRecent(List<String[]> list) {
        StringBuilder sb = new StringBuilder();
        for (String[] e : list) {
            sb.append(e[0]).append('\t').append(e[1]).append('\n');
        }
        prefs.edit().putString("recent", sb.toString()).apply();
    }

    private void addRecent(Uri u, String name) {
        List<String[]> list = loadRecent();
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i)[0].equals(u.toString())) list.remove(i);
        }
        String clean = (name == null ? "" : name).replace('\t', ' ').replace('\n', ' ');
        list.add(0, new String[]{u.toString(), clean});
        while (list.size() > 10) list.remove(list.size() - 1);
        storeRecent(list);
    }

    private void removeRecent(Uri u) {
        List<String[]> list = loadRecent();
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i)[0].equals(u.toString())) list.remove(i);
        }
        storeRecent(list);
    }

    private void showRecent() {
        final List<String[]> list = loadRecent();
        if (list.isEmpty()) {
            new AlertDialog.Builder(this)
                    .setMessage(R.string.no_recent)
                    .setPositiveButton(R.string.ok, null)
                    .show();
            return;
        }
        String[] names = new String[list.size()];
        for (int i = 0; i < names.length; i++) names[i] = list.get(i)[1];
        new AlertDialog.Builder(this)
                .setTitle(R.string.file_recent)
                .setItems(names, (d, which) -> {
                    final Uri u = Uri.parse(list.get(which)[0]);
                    confirmDiscard(() -> loadUri(u));
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    // ---- encoding used when saving ----
    private int encodingIndex() {
        if (charset == StandardCharsets.UTF_16LE) return 3;
        if (charset == StandardCharsets.UTF_16BE) return 4;
        if (charset == StandardCharsets.UTF_8) return bom ? 2 : 1;
        return 0;
    }

    private void showEncoding() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.encoding_title)
                .setSingleChoiceItems(ENC_NAMES, encodingIndex(), (d, which) -> {
                    applyEncoding(which);
                    d.dismiss();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void applyEncoding(int idx) {
        if (idx == encodingIndex()) return;
        switch (idx) {
            case 0:
                charset = Charset.forName(fallbackCharsetName());
                bom = false;
                break;
            case 1:
                charset = StandardCharsets.UTF_8;
                bom = false;
                break;
            case 2:
                charset = StandardCharsets.UTF_8;
                bom = true;
                break;
            case 3:
                charset = StandardCharsets.UTF_16LE;
                bom = true;
                break;
            default:
                charset = StandardCharsets.UTF_16BE;
                bom = true;
                break;
        }
        modified = true;
        updateTitle();
    }

    // ---- print and share ----
    private void doPrint() {
        final String name = displayName();
        String html = "<html><head><meta charset=\"utf-8\"></head><body>"
                + "<pre dir=\"auto\" style=\"white-space:pre-wrap;word-wrap:break-word;"
                + "font-family:monospace;font-size:12pt\">"
                + TextUtils.htmlEncode(editor.getText().toString())
                + "</pre></body></html>";
        printWebView = new WebView(this);
        printWebView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                PrintManager pm = (PrintManager) getSystemService(Context.PRINT_SERVICE);
                if (pm != null) {
                    pm.print(name, view.createPrintDocumentAdapter(name), null);
                }
            }
        });
        printWebView.loadDataWithBaseURL(null, html, "text/html", "utf-8", null);
    }

    private void doShare() {
        String t = editor.getText().toString();
        if (t.length() > 200000) {
            Toast.makeText(this, R.string.file_too_large, Toast.LENGTH_LONG).show();
            return;
        }
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, t);
        i.putExtra(Intent.EXTRA_SUBJECT, displayName());
        startActivity(Intent.createChooser(i, getString(R.string.file_share)));
    }

    // ---- unsaved-text draft (survives the system closing the app) ----
    private byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) != -1) {
            b.write(buf, 0, n);
        }
        return b.toByteArray();
    }

    private void saveDraft() {
        try (OutputStream o = openFileOutput("draft.txt", MODE_PRIVATE)) {
            o.write(editor.getText().toString().getBytes(StandardCharsets.UTF_8));
            prefs.edit()
                    .putString("draft_uri", currentUri == null ? "" : currentUri.toString())
                    .putString("draft_name", currentName == null ? "" : currentName)
                    .putBoolean("draft_crlf", crlf)
                    .putString("draft_cs", charset.name())
                    .putBoolean("draft_bom", bom)
                    .apply();
        } catch (Exception ignored) {
        }
    }

    private void clearDraft() {
        deleteFile("draft.txt");
        prefs.edit()
                .remove("draft_uri")
                .remove("draft_name")
                .remove("draft_crlf")
                .remove("draft_cs")
                .remove("draft_bom")
                .apply();
    }

    private boolean loadDraft() {
        try (InputStream in = openFileInput("draft.txt")) {
            String text = new String(readAll(in), StandardCharsets.UTF_8);
            String u = prefs.getString("draft_uri", "");
            String name = prefs.getString("draft_name", "");
            boolean cr = prefs.getBoolean("draft_crlf", false);
            boolean hasBom = prefs.getBoolean("draft_bom", false);
            Charset cs;
            try {
                cs = Charset.forName(prefs.getString("draft_cs", "UTF-8"));
            } catch (Exception e) {
                cs = StandardCharsets.UTF_8;
            }
            crlf = cr;
            charset = cs;
            bom = hasBom;
            setDocument(text, u.isEmpty() ? null : Uri.parse(u), name.isEmpty() ? null : name);
            modified = true;
            updateTitle();
            Toast.makeText(this, R.string.draft_restored, Toast.LENGTH_SHORT).show();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void showAbout() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.app_name)
                .setMessage(getString(R.string.about_text) + "\n\n" + getString(R.string.about_developer))
                .setPositiveButton(R.string.ok, null)
                .setNeutralButton(R.string.contact_dev, (d, w) -> contactDeveloper())
                .show();
    }

    private void contactDeveloper() {
        Intent i = new Intent(Intent.ACTION_SENDTO);
        i.setData(Uri.parse("mailto:immohajer@gmail.com?subject=" + Uri.encode("Notepad for Android")));
        try {
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, "immohajer@gmail.com", Toast.LENGTH_LONG).show();
        }
    }
}
