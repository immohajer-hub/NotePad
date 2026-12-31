package com.notepadclassic.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.print.PrintManager;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.Menu;
import android.view.MenuItem;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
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
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Notepad for Android 1.2: a home page with colored file cards (sort + search),
 * a classic Notepad editor (File / Edit / Format / View / Help menus), a bottom
 * toolbar, calm theme colors and optional ruled lines.
 * Files are opened and saved through Android's system file picker,
 * so a text file can be stored in any folder without special permissions.
 */
public class MainActivity extends Activity {

    private static final int REQ_OPEN = 1;
    private static final int REQ_SAVE_AS = 2;
    private static final int REQ_BACKUP_SAVE = 3;
    private static final int REQ_RESTORE = 4;
    private static final long MAX_FILE_BYTES = 8L * 1024 * 1024;

    // names starting with "asset:" are font files inside the app (assets/fonts)
    private static final String[] FAMILIES = {"monospace", "sans-serif", "serif",
            "sans-serif-light", "sans-serif-medium", "sans-serif-condensed", "serif-monospace",
            "casual", "cursive",
            "asset:Vazirmatn.ttf", "asset:Sahel.ttf", "asset:Shabnam.ttf", "asset:Samim.ttf"};
    private static final String[] FAMILY_NAMES = {"Monospace", "Sans Serif", "Serif",
            "Sans Light", "Sans Medium", "Condensed", "Serif Monospace",
            "Casual", "Cursive",
            "Vazirmatn (\u0648\u0632\u06CC\u0631)", "Sahel (\u0633\u0627\u062D\u0644)",
            "Shabnam (\u0634\u0628\u0646\u0645)", "Samim (\u0635\u0645\u06CC\u0645)"};
    private final HashMap<String, Typeface> fontCache = new HashMap<>();
    private static final int[] STYLES = {Typeface.NORMAL, Typeface.BOLD, Typeface.ITALIC, Typeface.BOLD_ITALIC};
    private static final int[] SIZES = {8, 9, 10, 11, 12, 14, 16, 18, 20, 24, 28, 36, 48, 72};

    private static final String[] ENC_NAMES = {"ANSI", "UTF-8", "UTF-8 with BOM",
            "Unicode (UTF-16 LE)", "Unicode big endian (UTF-16 BE)"};
    private static final String[] ENC_SHORT = {"ANSI", "UTF-8", "UTF-8 BOM", "UTF-16 LE", "UTF-16 BE"};
    // index = Doc.eol
    private static final String[] EOL_NAMES = {"Unix (LF)", "Windows (CRLF)", "Macintosh (CR)"};

    private static final String[] LANG_CODES = {"", "en", "fa", "ar", "tr", "de", "fr", "es", "ru"};
    private static final String[] LANG_NAMES = {null, "English", "Persian", "Arabic", "Türkçe",
            "Deutsch", "Français", "Español", "Русский"};

    /** One open tab. */
    static class Doc {
        Uri uri = null;
        String name = null;
        boolean modified = false;
        int eol = 0;
        Charset charset = StandardCharsets.UTF_8;
        boolean bom = false;
        String text = "";
        int selStart = 0;
        int selEnd = 0;
        final ArrayDeque<String> undo = new ArrayDeque<>();
        long lastPush = 0;
        int color = 0;
        long modTime = 0;
        String title = "";
        long delTime = 0;
    }

    private final List<Doc> docs = new ArrayList<>();
    private final List<Doc> trash = new ArrayList<>();
    private boolean ignoreTitle = false;
    private int cur = 0;
    private Doc pendingDoc = null;
    private Runnable afterSave = null;
    private boolean ignoreChange = false;

    private SharedPreferences prefs;

    // views
    private NotepadEditText editor;
    private View homeView;
    private View tasksView;
    private LinearLayout taskContainer;
    private TextView tasksEmpty;
    private View editorView;
    private View menuScroll;
    private LinearLayout headerCard;
    private LinearLayout listContainer;
    private LinearLayout bottomBar;
    private FrameLayout pageCard;
    private EditText listSearch;
    private TextView emptyText;
    private TextView titleView;
    private EditText titleEdit;
    private TextView modDot;
    private TextView badgeView;
    private TextView btnHome;
    private TextView btnColor;
    private View accentStrip;
    private LinearLayout findPanel;
    private LinearLayout replaceRow;
    private EditText findInput;
    private EditText replaceInput;
    private TextView findCount;
    private TextView tgCase;
    private TextView tgWord;
    private TextView tgWrap;
    private TextView stPos;
    private TextView stChars;
    private TextView stZoom;
    private TextView stEol;
    private TextView stEnc;
    private WebView printWebView;
    private ScaleGestureDetector scaleDetector;

    // settings
    private boolean wordWrap = true;
    private boolean statusBarOn = true;
    private boolean ruledOn = true;
    private int themeColor = 0;
    private int sortMode = 0; // 0 modified, 1 name, 2 color
    private int themeMode = 0; // 0 system, 1 light, 2 dark
    private int fontFamily = 0;
    private int fontStyle = 0;
    private int fontSize = 14;
    private int zoom = 100;
    private float zoomF = 100f;

    // find options
    private boolean fMatchCase = false;
    private boolean fWholeWord = false;
    private boolean fWrap = true;

    // screens
    private static final int MODE_HOME = 0;
    private static final int MODE_EDITOR = 1;
    private static final int MODE_TASKS = 2;
    private int mode = MODE_HOME;

    // note colors (index 0 = no color)
    private static final int[] NOTE_COLORS = {0xFFCFD8DC, 0xFFF48FB1, 0xFFFFB74D, 0xFFFFF176,
            0xFFA5D6A7, 0xFF90CAF9, 0xFFCE93D8, 0xFF78909C, 0xFFBDBDBD, 0xFFFFFFFF};
    private static final int[] COLOR_NAMES = {R.string.col_0, R.string.col_1, R.string.col_2,
            R.string.col_3, R.string.col_4, R.string.col_5, R.string.col_6, R.string.col_7,
            R.string.col_8, R.string.col_9};
    // app theme colors: blue, green, purple, pink, orange, gold, slate, grey
    private static final int[] THEME_ACCENTS = {0xFF1E6FD9, 0xFF2E8B57, 0xFF7E57C2, 0xFFD6477F,
            0xFFE67E22, 0xFFC49A00, 0xFF455A64, 0xFF757575};
    private static final int[] THEME_NAMES = {R.string.col_5, R.string.col_4, R.string.col_6,
            R.string.col_1, R.string.col_2, R.string.col_3, R.string.col_7, R.string.col_8};

    private interface IntCb {
        void run(int v);
    }

    // colors
    private int cBg = 0xFFEAF1FB;
    private int cCard = 0xFFFFFFFF;
    private int cRule = 0x331E6FD9;
    private int cChrome = 0xFFF3F3F3;
    private int cEditor = 0xFFFFFFFF;
    private int cText = 0xFF1B1B1B;
    private int cSub = 0xFF5C5C5C;
    private int cLine = 0xFFDDDDDD;
    private int cAccent = 0xFF0067C0;
    private int cTabActive = 0xFFFFFFFF;

    // ------------------------------------------------------------------
    // Language: apply the language chosen in Settings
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
        ruledOn = prefs.getBoolean("ruled", true);
        themeColor = Math.max(0, Math.min(prefs.getInt("themeColor", 0), THEME_ACCENTS.length - 1));
        sortMode = Math.max(0, Math.min(prefs.getInt("sort", 0), 2));
        themeMode = prefs.getInt("theme", 0);
        fontFamily = prefs.getInt("fontFamily", 0);
        fontStyle = prefs.getInt("fontStyle", 0);
        fontSize = prefs.getInt("fontSize", 14);
        zoom = prefs.getInt("zoom", 100);
        zoomF = zoom;
        fMatchCase = prefs.getBoolean("fCase", false);
        fWholeWord = prefs.getBoolean("fWord", false);
        fWrap = prefs.getBoolean("fWrap", true);

        editor = findViewById(R.id.editor);
        homeView = findViewById(R.id.home_view);
        editorView = findViewById(R.id.editor_view);
        menuScroll = findViewById(R.id.menu_scroll);
        headerCard = findViewById(R.id.header_card);
        listContainer = findViewById(R.id.list_container);
        bottomBar = findViewById(R.id.bottom_bar);
        pageCard = findViewById(R.id.page_card);
        listSearch = findViewById(R.id.list_search);
        emptyText = findViewById(R.id.empty_text);
        titleView = findViewById(R.id.title);
        titleEdit = findViewById(R.id.title_edit);
        modDot = findViewById(R.id.mod_dot);
        badgeView = findViewById(R.id.badge);
        tasksView = findViewById(R.id.tasks_view);
        taskContainer = findViewById(R.id.task_container);
        tasksEmpty = findViewById(R.id.tasks_empty);
        btnHome = findViewById(R.id.btn_home);
        btnColor = findViewById(R.id.btn_color);
        accentStrip = findViewById(R.id.accent_strip);
        findPanel = findViewById(R.id.find_panel);
        replaceRow = findViewById(R.id.replace_row);
        findInput = findViewById(R.id.find_input);
        replaceInput = findViewById(R.id.replace_input);
        findCount = findViewById(R.id.find_count);
        tgCase = findViewById(R.id.tg_case);
        tgWord = findViewById(R.id.tg_word);
        tgWrap = findViewById(R.id.tg_wrap);
        stPos = findViewById(R.id.st_pos);
        stChars = findViewById(R.id.st_chars);
        stZoom = findViewById(R.id.st_zoom);
        stEol = findViewById(R.id.st_eol);
        stEnc = findViewById(R.id.st_enc);

        LinearLayout.LayoutParams fp = (LinearLayout.LayoutParams) findPanel.getLayoutParams();
        fp.setMargins(dp(8), dp(2), dp(8), dp(4));
        findPanel.setLayoutParams(fp);
        if (getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) {
            btnHome.setText("\u203A");
        }

        if (Build.VERSION.SDK_INT >= 26) editor.setJustificationMode(android.text.Layout.JUSTIFICATION_MODE_NONE);
        if (Build.VERSION.SDK_INT >= 23) {
            editor.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
            editor.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        }
        setupListeners();

        if (prefs.getBoolean("force", false)) prefs.edit().remove("force").apply();
        restoreSession();
        prefs.edit().remove("reopen").apply();
        loadTasks();
        mode = MODE_HOME;

        applyTheme();
        applyFont();
        applyWrap();
        if (mode == MODE_EDITOR) loadCurrent();
        applyMode();
        updateStatus();

        if (savedInstanceState == null) {
            handleIntent(getIntent());
        }
    }

    private void setupListeners() {
        editor.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                if (ignoreChange || !editing()) return;
                Doc d = doc();
                long now = SystemClock.uptimeMillis();
                if (d.undo.isEmpty() || now - d.lastPush > 1000) {
                    d.undo.push(s.toString());
                    while (d.undo.size() > 50) d.undo.removeLast();
                }
                d.lastPush = now;
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (ignoreChange || !editing()) return;
                Doc d = doc();
                d.modTime = System.currentTimeMillis();
                if (!d.modified) {
                    d.modified = true;
                    refreshUi();
                }
                updateStatus();
            }
        });
        editor.selectionListener = this::updateStatus;

        // pinch with two fingers to zoom the text
        scaleDetector = new ScaleGestureDetector(this, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector d) {
                zoomF = Math.max(25f, Math.min(500f, zoomF * d.getScaleFactor()));
                setZoom(Math.round(zoomF), false);
                return true;
            }

            @Override
            public void onScaleEnd(ScaleGestureDetector d) {
                prefs.edit().putInt("zoom", zoom).apply();
            }
        });
        editor.setOnTouchListener((view, ev) -> {
            scaleDetector.onTouchEvent(ev);
            return scaleDetector.isInProgress();
        });

        findViewById(R.id.m_file).setOnClickListener(view -> showMenu(view, R.menu.menu_file));
        findViewById(R.id.m_edit).setOnClickListener(view -> showMenu(view, R.menu.menu_edit));
        findViewById(R.id.m_format).setOnClickListener(view -> showMenu(view, R.menu.menu_format));
        findViewById(R.id.m_view).setOnClickListener(view -> showMenu(view, R.menu.menu_view));
        findViewById(R.id.m_help).setOnClickListener(view -> showMenu(view, R.menu.menu_help));
        btnHome.setOnClickListener(view -> showHome());
        btnColor.setOnClickListener(view -> {
            if (editing()) showColorPicker(doc());
        });
        titleEdit.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (ignoreTitle || !editing()) return;
                Doc d = doc();
                d.title = s.toString();
                d.modTime = System.currentTimeMillis();
            }
        });
        titleEdit.setOnEditorActionListener((tv, action, ev) -> {
            editor.requestFocus();
            return true;
        });
        listSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                refreshList();
            }
        });

        findViewById(R.id.btn_next).setOnClickListener(view -> findStep(true));
        findViewById(R.id.btn_prev).setOnClickListener(view -> findStep(false));
        findViewById(R.id.btn_close_find).setOnClickListener(view -> closeFind());
        findViewById(R.id.btn_replace).setOnClickListener(view -> replaceOne());
        findViewById(R.id.btn_replace_all).setOnClickListener(view -> replaceAll());
        tgCase.setOnClickListener(view -> {
            fMatchCase = !fMatchCase;
            prefs.edit().putBoolean("fCase", fMatchCase).apply();
            styleToggles();
            updateFindCount();
        });
        tgWord.setOnClickListener(view -> {
            fWholeWord = !fWholeWord;
            prefs.edit().putBoolean("fWord", fWholeWord).apply();
            styleToggles();
            updateFindCount();
        });
        tgWrap.setOnClickListener(view -> {
            fWrap = !fWrap;
            prefs.edit().putBoolean("fWrap", fWrap).apply();
            styleToggles();
        });
        findInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                updateFindCount();
            }
        });
        findInput.setOnEditorActionListener((tv, action, ev) -> {
            findStep(true);
            return true;
        });

        stEol.setOnClickListener(view -> showEol());
        stEnc.setOnClickListener(view -> showEncoding());
        stZoom.setOnClickListener(view -> setZoom(100, true));
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    @Override
    protected void onPause() {
        super.onPause();
        // keep every file card (including unsaved text) so nothing is lost
        saveSession();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (themeMode == 0) applyTheme();
    }

    @Override
    public void onBackPressed() {
        if (drawerOpen) {
            closeDrawer();
            return;
        }
        if (mode == MODE_TASKS) {
            showHome();
            return;
        }
        if (mode == MODE_EDITOR) {
            if (findPanel.getVisibility() == View.VISIBLE) {
                closeFind();
            } else {
                showHome();
            }
            return;
        }
        if (listSearch.getVisibility() == View.VISIBLE) {
            toggleListSearch();
            return;
        }
        doExit();
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (Intent.ACTION_VIEW.equals(action) || Intent.ACTION_EDIT.equals(action)) {
            Uri u = intent.getData();
            if (u != null) openUri(u, true);
        } else if (Intent.ACTION_SEND.equals(action)) {
            String text = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (text != null) {
                Doc d = new Doc();
                d.text = text;
                d.modified = true;
                addDoc(d);
            }
        }
    }

    // ------------------------------------------------------------------
    // Keyboard shortcuts (for phones with a hardware keyboard)
    // ------------------------------------------------------------------
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (e.isCtrlPressed()) {
                if (!editing()) {
                    int kc = e.getKeyCode();
                    if (kc == KeyEvent.KEYCODE_N) {
                        newTab();
                        return true;
                    }
                    if (kc == KeyEvent.KEYCODE_O) {
                        doOpen();
                        return true;
                    }
                    return super.dispatchKeyEvent(e);
                }
                switch (e.getKeyCode()) {
                    case KeyEvent.KEYCODE_S:
                        if (e.isShiftPressed()) saveDocAs(doc(), null);
                        else saveDoc(doc(), null);
                        return true;
                    case KeyEvent.KEYCODE_O:
                        doOpen();
                        return true;
                    case KeyEvent.KEYCODE_N:
                    case KeyEvent.KEYCODE_T:
                        newTab();
                        return true;
                    case KeyEvent.KEYCODE_W:
                        closeTab(cur);
                        return true;
                    case KeyEvent.KEYCODE_F:
                        openFind(false);
                        return true;
                    case KeyEvent.KEYCODE_H:
                        openFind(true);
                        return true;
                    case KeyEvent.KEYCODE_G:
                        showGoTo();
                        return true;
                    case KeyEvent.KEYCODE_Z:
                        doUndo();
                        return true;
                    case KeyEvent.KEYCODE_EQUALS:
                    case KeyEvent.KEYCODE_PLUS:
                        setZoom(zoom + 10, true);
                        return true;
                    case KeyEvent.KEYCODE_MINUS:
                        setZoom(zoom - 10, true);
                        return true;
                    case KeyEvent.KEYCODE_0:
                        setZoom(100, true);
                        return true;
                    default:
                        break;
                }
            } else if (editing() && e.getKeyCode() == KeyEvent.KEYCODE_F3) {
                findStep(!e.isShiftPressed());
                return true;
            } else if (editing() && e.getKeyCode() == KeyEvent.KEYCODE_F5) {
                insertTimeDate();
                return true;
            }
        }
        return super.dispatchKeyEvent(e);
    }

    // ------------------------------------------------------------------
    // Documents (tabs)
    // ------------------------------------------------------------------
    private Doc doc() {
        return docs.get(cur);
    }

    /** True when a file is open in the editor page. */
    private boolean editing() {
        return mode == MODE_EDITOR && !docs.isEmpty() && cur >= 0 && cur < docs.size();
    }

    private String textOf(Doc d) {
        return (editing() && d == docs.get(cur)) ? editor.getText().toString() : d.text;
    }

    private String displayName(Doc d) {
        if (d.title != null && !d.title.trim().isEmpty()) return d.title.trim();
        return d.name != null ? d.name : getString(R.string.untitled);
    }

    private void stashCurrent() {
        if (!editing()) return;
        Doc d = doc();
        d.text = editor.getText().toString();
        d.selStart = editor.getSelectionStart();
        d.selEnd = editor.getSelectionEnd();
    }

    private void loadCurrent() {
        if (docs.isEmpty() || cur < 0 || cur >= docs.size()) return;
        Doc d = doc();
        ignoreTitle = true;
        titleEdit.setText(d.title);
        titleEdit.setHint(d.name != null ? d.name : getString(R.string.title_hint));
        ignoreTitle = false;
        ignoreChange = true;
        editor.setText(d.text);
        int len = editor.getText().length();
        int s = Math.max(0, Math.min(d.selStart, len));
        int e = Math.max(0, Math.min(d.selEnd, len));
        editor.setSelection(s, e);
        ignoreChange = false;
    }

    /** Open the file with this index in the editor page. */
    private void showEditor(int idx) {
        if (idx < 0 || idx >= docs.size()) return;
        stashCurrent();
        cur = idx;
        mode = MODE_EDITOR;
        loadCurrent();
        applyMode();
        updateStatus();
        updateFindCount();
    }

    /** Go back to the home page (the list of file cards). */
    private void showHome() {
        if (editing()) {
            stashCurrent();
            Doc d = docs.get(cur);
            if (d.uri == null && !d.modified && d.text.isEmpty() && d.title.trim().isEmpty()) {
                docs.remove(cur); // an empty new file that was never used
            }
        }
        mode = MODE_HOME;
        cur = Math.max(0, Math.min(cur, docs.size() - 1));
        closeFind();
        hideKeyboard(editor);
        saveSession();
        applyMode();
    }

    private void addDoc(Doc d) {
        stashCurrent();
        if (d.modTime == 0) d.modTime = System.currentTimeMillis();
        docs.add(d);
        showEditor(docs.size() - 1);
    }

    private void newTab() {
        addDoc(new Doc());
        titleEdit.requestFocus();
        showKeyboard(titleEdit);
    }

    private void closeTab(int idx) {
        if (idx < 0 || idx >= docs.size()) return;
        removeFromList(docs.get(idx));
    }

    private void removeFromList(final Doc d) {
        new AlertDialog.Builder(this)
                .setMessage(getString(R.string.confirm_trash_msg, displayName(d)))
                .setPositiveButton(R.string.yes, (dlg, w) -> doRemove(d))
                .setNegativeButton(R.string.no, null)
                .show();
    }

    private void doRemove(Doc d) {
        int idx = docs.indexOf(d);
        if (idx < 0) return;
        boolean wasCurrent = mode == MODE_EDITOR && idx == cur;
        if (wasCurrent) stashCurrent();
        d.delTime = System.currentTimeMillis();
        trash.add(d);
        docs.remove(idx);
        Toast.makeText(this, R.string.moved_to_trash, Toast.LENGTH_SHORT).show();
        if (wasCurrent) {
            mode = MODE_HOME;
            closeFind();
            hideKeyboard(editor);
        } else if (idx < cur) {
            cur--;
        }
        cur = Math.max(0, Math.min(cur, docs.size() - 1));
        saveSession();
        applyMode();
    }

    private void confirmSave(final Doc d, final Runnable next) {
        new AlertDialog.Builder(this)
                .setMessage(getString(R.string.save_changes_msg, displayName(d)))
                .setPositiveButton(R.string.file_save, (dlg, w) -> saveDoc(d, next))
                .setNegativeButton(R.string.dont_save, (dlg, w) -> next.run())
                .setNeutralButton(R.string.cancel, null)
                .show();
    }

    private long lastBack = 0;

    private void doExit() {
        // every file card (and unsaved text) is kept automatically
        long now = SystemClock.elapsedRealtime();
        if (now - lastBack < 2500) {
            finish();
        } else {
            lastBack = now;
            Toast.makeText(this, R.string.exit_again, Toast.LENGTH_SHORT).show();
        }
    }

    // ---- screens ----
    private void applyMode() {
        boolean ed = mode == MODE_EDITOR;
        homeView.setVisibility(mode == MODE_HOME ? View.VISIBLE : View.GONE);
        tasksView.setVisibility(mode == MODE_TASKS ? View.VISIBLE : View.GONE);
        editorView.setVisibility(ed ? View.VISIBLE : View.GONE);
        menuScroll.setVisibility(View.GONE);
        btnHome.setVisibility(ed ? View.VISIBLE : View.GONE);
        btnColor.setVisibility(ed ? View.VISIBLE : View.GONE);
        badgeView.setVisibility(ed ? View.GONE : View.VISIBLE);
        titleView.setVisibility(ed ? View.GONE : View.VISIBLE);
        titleEdit.setVisibility(ed ? View.VISIBLE : View.GONE);
        refreshUi();
        buildBottomBar();
    }

    /** Refresh the title (editor) or the list of cards (home). */
    private void refreshUi() {
        if (titleView == null) return;
        if (editing()) {
            Doc d = doc();
            modDot.setVisibility(d.modified ? View.VISIBLE : View.GONE);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(NOTE_COLORS[Math.max(0, Math.min(d.color, NOTE_COLORS.length - 1))]);
            g.setStroke(dp(2), cAccent);
            btnColor.setBackground(g);
        } else {
            titleView.setText(mode == MODE_TASKS ? R.string.tasks_title : R.string.app_name);
            modDot.setVisibility(View.GONE);
        }
        if (mode == MODE_HOME) refreshList();
        if (mode == MODE_TASKS) refreshTasks();
    }

    // ---- bottom toolbar ----
    private void addBottomButton(String icon, int labelRes, final Runnable action) {
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setGravity(Gravity.CENTER);
        b.setPadding(0, dp(8), 0, dp(7));
        b.setClickable(true);
        TextView ic = new TextView(this);
        ic.setText(icon);
        ic.setGravity(Gravity.CENTER);
        ic.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        ic.setTextColor(cAccent);
        TextView lb = new TextView(this);
        lb.setText(labelRes);
        lb.setGravity(Gravity.CENTER);
        lb.setSingleLine(true);
        lb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        lb.setTextColor(cSub);
        b.addView(ic);
        b.addView(lb);
        b.setOnClickListener(view -> action.run());
        bottomBar.addView(b, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
    }

    private void buildBottomBar() {
        if (bottomBar == null) return;
        bottomBar.removeAllViews();
        if (mode == MODE_TASKS) {
            addBottomButton("+", R.string.task_new, () -> showTaskDialog(null));
            addBottomButton("\uD83D\uDCDD", R.string.tb_notes, this::showHome);
            addBottomButton("\uD83E\uDDF9", R.string.tb_clear_done, this::confirmClearDone);
            addBottomButton("\u2630", R.string.tb_menu, this::openDrawer);
            return;
        }
        addBottomButton("+", R.string.tb_new, this::newTab);
        addBottomButton("📂", R.string.tb_open, this::doOpen);
        if (mode == MODE_EDITOR) {
            addBottomButton("💾", R.string.tb_save, () -> {
                if (editing()) saveDoc(doc(), null);
            });
            addBottomButton("🔍", R.string.tb_search, () -> openFind(false));
        } else {
            addBottomButton("⇅", R.string.tb_sort, this::showSort);
            addBottomButton("🔍", R.string.tb_search, this::toggleListSearch);
            addBottomButton("\u2611", R.string.tasks_title, this::showTasks);
        }
        addBottomButton("☰", R.string.tb_menu, this::openDrawer);
    }

    // ---- home page: cards ----
    private void toggleListSearch() {
        boolean show = listSearch.getVisibility() != View.VISIBLE;
        if (show) {
            listSearch.setVisibility(View.VISIBLE);
            listSearch.requestFocus();
            showKeyboard(listSearch);
        } else {
            listSearch.setText("");
            listSearch.setVisibility(View.GONE);
            hideKeyboard(listSearch);
            refreshList();
        }
    }

    private void refreshList() {
        if (listContainer == null) return;
        listContainer.removeAllViews();
        String q = listSearch.getText().toString().trim().toLowerCase(Locale.getDefault());
        final List<Doc> shown = new ArrayList<>();
        for (Doc d : docs) {
            if (!q.isEmpty()) {
                String hay = (displayName(d) + "\n" + d.text).toLowerCase(Locale.getDefault());
                if (!hay.contains(q)) continue;
            }
            shown.add(d);
        }
        final int sm = sortMode;
        Collections.sort(shown, new Comparator<Doc>() {
            @Override
            public int compare(Doc a, Doc b) {
                if (sm == 1) {
                    return displayName(a).compareToIgnoreCase(displayName(b));
                }
                if (sm == 2 && a.color != b.color) {
                    return a.color < b.color ? -1 : 1;
                }
                return a.modTime == b.modTime ? 0 : (a.modTime > b.modTime ? -1 : 1);
            }
        });
        emptyText.setText(q.isEmpty() ? R.string.home_empty : R.string.no_results);
        emptyText.setVisibility(shown.isEmpty() ? View.VISIBLE : View.GONE);
        for (Doc d : shown) {
            listContainer.addView(makeCard(d));
        }
    }

    private View makeCard(final Doc d) {
        boolean dark = isDark();
        int ci = Math.max(0, Math.min(d.color, NOTE_COLORS.length - 1));
        int noteColor = NOTE_COLORS[ci];
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(ci == 0 ? cCard : mix(cCard, noteColor, dark ? 0.22f : 0.38f));
        bg.setStroke(dp(1), cLine);
        card.setBackground(bg);
        card.setClipToOutline(true);
        card.setElevation(dp(2));

        View strip = new View(this);
        strip.setBackgroundColor(ci == 0 ? mix(cCard, cAccent, 0.35f) : noteColor);
        card.addView(strip, new LinearLayout.LayoutParams(dp(8), LinearLayout.LayoutParams.MATCH_PARENT));

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(14), dp(11), dp(14), dp(10));

        TextView name = new TextView(this);
        name.setText((d.modified ? "● " : "") + displayName(d));
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setTextColor(cText);
        body.addView(name);

        String pv = d.text.length() > 160 ? d.text.substring(0, 160) : d.text;
        pv = pv.replace('\n', ' ').trim();
        if (!pv.isEmpty()) {
            TextView prev = new TextView(this);
            prev.setText(pv);
            prev.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            prev.setMaxLines(2);
            prev.setEllipsize(TextUtils.TruncateAt.END);
            prev.setTextColor(cSub);
            prev.setPadding(0, dp(3), 0, 0);
            body.addView(prev);
        }

        TextView meta = new TextView(this);
        String when = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM,
                java.text.DateFormat.SHORT, Locale.getDefault()).format(new Date(d.modTime));
        meta.setText(d.uri == null ? when + "  •  " + getString(R.string.card_not_saved) : when);
        meta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        meta.setTextColor(cSub);
        meta.setPadding(0, dp(5), 0, 0);
        body.addView(meta);

        card.addView(body, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        attachSwipe(card, d);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(2), dp(5), dp(2), dp(5));
        card.setLayoutParams(lp);
        return card;
    }

    /** Tap = open, long press = menu, drag sideways = move to trash. */
    private void attachSwipe(final View card, final Doc d) {
        final int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        final int lpTimeout = ViewConfiguration.getLongPressTimeout();
        final android.os.Handler h = new android.os.Handler();
        final float[] st = new float[2];
        final boolean[] drag = {false};
        final boolean[] longDone = {false};
        final Runnable lp = () -> {
            if (!drag[0]) {
                longDone[0] = true;
                showCardMenu(d);
            }
        };
        card.setOnTouchListener((v, ev) -> {
            int act = ev.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
                st[0] = ev.getRawX();
                st[1] = ev.getRawY();
                drag[0] = false;
                longDone[0] = false;
                h.postDelayed(lp, lpTimeout);
                return true;
            }
            if (act == MotionEvent.ACTION_MOVE) {
                float dx = ev.getRawX() - st[0];
                float dy = ev.getRawY() - st[1];
                if (!drag[0] && Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy)) {
                    drag[0] = true;
                    h.removeCallbacks(lp);
                    if (v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(true);
                } else if (!drag[0] && Math.abs(dy) > slop) {
                    h.removeCallbacks(lp);
                }
                if (drag[0]) {
                    v.setTranslationX(dx);
                    v.setAlpha(Math.max(0.25f, 1f - Math.abs(dx) / Math.max(1, v.getWidth())));
                }
                return true;
            }
            if (act == MotionEvent.ACTION_UP) {
                h.removeCallbacks(lp);
                float dx = ev.getRawX() - st[0];
                float dy = ev.getRawY() - st[1];
                if (drag[0]) {
                    if (Math.abs(dx) > v.getWidth() * 0.4f) {
                        v.animate().translationX(0).alpha(1f).setDuration(150).start();
                        removeFromList(d);
                    } else {
                        v.animate().translationX(0).alpha(1f).setDuration(150).start();
                    }
                } else if (!longDone[0] && Math.abs(dx) <= slop && Math.abs(dy) <= slop) {
                    showEditor(docs.indexOf(d));
                }
                return true;
            }
            if (act == MotionEvent.ACTION_CANCEL) {
                h.removeCallbacks(lp);
                v.animate().translationX(0).alpha(1f).setDuration(150).start();
                return true;
            }
            return true;
        });
    }

    private void showCardMenu(final Doc d) {
        String[] items = {getString(R.string.color_title), getString(R.string.list_remove)};
        new AlertDialog.Builder(this)
                .setTitle(displayName(d))
                .setItems(items, (dlg, which) -> {
                    if (which == 0) showColorPicker(d);
                    else removeFromList(d);
                })
                .show();
    }

    private void showSort() {
        String[] items = {getString(R.string.sort_modified), getString(R.string.sort_name),
                getString(R.string.sort_color)};
        new AlertDialog.Builder(this)
                .setTitle(R.string.sort_title)
                .setSingleChoiceItems(items, sortMode, (dlg, which) -> {
                    sortMode = which;
                    prefs.edit().putInt("sort", which).apply();
                    dlg.dismiss();
                    refreshList();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    // ---- color pickers (2 columns of swatches) ----
    private void showSwatches(int titleRes, final int[] colors, final int[] names, int selected,
                              final IntCb cb) {
        final AlertDialog[] holder = new AlertDialog[1];
        ScrollView sv = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(14), dp(8), dp(14), dp(4));
        for (int i = 0; i < colors.length; i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int j = i; j < i + 2; j++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                lp.setMargins(dp(5), dp(5), dp(5), dp(5));
                if (j >= colors.length) {
                    row.addView(new View(this), lp);
                    continue;
                }
                final int idx = j;
                TextView t = new TextView(this);
                t.setText((idx == selected ? "✓  " : "") + getString(names[idx]));
                t.setGravity(Gravity.CENTER_VERTICAL);
                t.setPadding(dp(14), dp(15), dp(14), dp(15));
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                GradientDrawable g = new GradientDrawable();
                g.setCornerRadius(dp(12));
                g.setColor(colors[idx]);
                g.setStroke(dp(1), 0x33000000);
                t.setBackground(g);
                int c = colors[idx];
                double lum = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0;
                t.setTextColor(lum > 0.6 ? 0xFF222222 : 0xFFFFFFFF);
                t.setOnClickListener(view -> {
                    holder[0].dismiss();
                    cb.run(idx);
                });
                row.addView(t, lp);
            }
            col.addView(row);
        }
        sv.addView(col);
        holder[0] = new AlertDialog.Builder(this)
                .setTitle(titleRes)
                .setView(sv)
                .setNegativeButton(R.string.cancel, null)
                .create();
        holder[0].show();
    }

    private void showColorPicker(final Doc d) {
        showSwatches(R.string.color_title, NOTE_COLORS, COLOR_NAMES, d.color, v -> {
            d.color = v;
            saveSession();
            refreshUi();
        });
    }

    private void showThemeColor() {
        showSwatches(R.string.theme_color, THEME_ACCENTS, THEME_NAMES, themeColor, v -> {
            themeColor = v;
            prefs.edit().putInt("themeColor", v).apply();
            applyTheme();
        });
    }

    private static int mix(int c1, int c2, float t) {
        int r = Math.round(Color.red(c1) * (1 - t) + Color.red(c2) * t);
        int g = Math.round(Color.green(c1) * (1 - t) + Color.green(c2) * t);
        int b = Math.round(Color.blue(c1) * (1 - t) + Color.blue(c2) * t);
        return Color.rgb(r, g, b);
    }

    private GradientDrawable roundBg(int color, int radiusDp, int strokeColor) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(radiusDp));
        g.setColor(color);
        g.setStroke(dp(1), strokeColor);
        return g;
    }

    // ------------------------------------------------------------------
    // Menus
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
        boolean anyModified = false;
        for (Doc d : docs) {
            if (d.modified) anyModified = true;
        }
        boolean hasFind = findInput.getText().length() > 0;
        setEnabled(m, R.id.edit_undo, editing() && !doc().undo.isEmpty());
        setEnabled(m, R.id.edit_cut, hasSel);
        setEnabled(m, R.id.edit_copy, hasSel);
        setEnabled(m, R.id.edit_delete, hasSel);
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        setEnabled(m, R.id.edit_paste, cm != null && cm.hasPrimaryClip());
        setEnabled(m, R.id.edit_find_next, hasFind);
        setEnabled(m, R.id.edit_find_prev, hasFind);
        setEnabled(m, R.id.file_save_all, anyModified);

        MenuItem wrap = m.findItem(R.id.fmt_word_wrap);
        if (wrap != null) wrap.setChecked(wordWrap);
        MenuItem sb = m.findItem(R.id.view_status_bar);
        if (sb != null) sb.setChecked(statusBarOn);
        MenuItem rl = m.findItem(R.id.view_ruled);
        if (rl != null) rl.setChecked(ruledOn);
    }

    private void onMenuAction(int id) {
        if (id == R.id.file_list) showHome();
        else if (id == R.id.file_trash) showTrash();
        else if (id == R.id.file_tasks) showTasks();
        else if (id == R.id.help_settings) showSettings();
        else if (id == R.id.file_backup) showBackup();
        else if (id == R.id.file_new) newTab();
        else if (id == R.id.file_open) doOpen();
        else if (id == R.id.file_recent) showRecent();
        else if (id == R.id.file_save) saveDoc(doc(), null);
        else if (id == R.id.file_save_as) saveDocAs(doc(), null);
        else if (id == R.id.file_save_all) saveNext(0, null);
        else if (id == R.id.file_encoding) showEncoding();
        else if (id == R.id.file_print) doPrint();
        else if (id == R.id.file_share) doShare();
        else if (id == R.id.file_close_tab) closeTab(cur);
        else if (id == R.id.file_exit) doExit();
        else if (id == R.id.edit_undo) doUndo();
        else if (id == R.id.edit_cut) doCut();
        else if (id == R.id.edit_copy) doCopy();
        else if (id == R.id.edit_paste) doPaste();
        else if (id == R.id.edit_delete) doDelete();
        else if (id == R.id.edit_find) openFind(false);
        else if (id == R.id.edit_find_next) findStep(true);
        else if (id == R.id.edit_find_prev) findStep(false);
        else if (id == R.id.edit_replace) openFind(true);
        else if (id == R.id.edit_goto) showGoTo();
        else if (id == R.id.edit_select_all) {
            editor.requestFocus();
            editor.selectAll();
        } else if (id == R.id.fmt_font) showFont();
        else if (id == R.id.edit_time_date) insertTimeDate();
        else if (id == R.id.view_zoom_in) setZoom(zoom + 10, true);
        else if (id == R.id.view_zoom_out) setZoom(zoom - 10, true);
        else if (id == R.id.view_zoom_reset) setZoom(100, true);
        else if (id == R.id.view_status_bar) {
            statusBarOn = !statusBarOn;
            prefs.edit().putBoolean("status", statusBarOn).apply();
            applyStatusVisibility();
        } else if (id == R.id.fmt_word_wrap) {
            wordWrap = !wordWrap;
            prefs.edit().putBoolean("wrap", wordWrap).apply();
            applyWrap();
        } else if (id == R.id.view_ruled) {
            ruledOn = !ruledOn;
            prefs.edit().putBoolean("ruled", ruledOn).apply();
            applyRuled();
        } else if (id == R.id.fmt_color) {
            if (editing()) showColorPicker(doc());
        } else if (id == R.id.help_language) showLanguage();
        else if (id == R.id.help_theme) showThemeColor();
        else if (id == R.id.help_about) showAbout();
    }

    // ------------------------------------------------------------------
    // Look & feel
    // ------------------------------------------------------------------
    private boolean isDark() {
        if (themeMode == 2) return true;
        if (themeMode == 1) return false;
        int ui = Resources.getSystem().getConfiguration().uiMode;
        return (ui & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    private void applyTheme() {
        boolean dark = isDark();
        int a = THEME_ACCENTS[Math.max(0, Math.min(themeColor, THEME_ACCENTS.length - 1))];
        cBg = mix(dark ? 0xFF121212 : 0xFFFFFFFF, a, dark ? 0.12f : 0.11f);
        cChrome = mix(dark ? 0xFF1E1E1E : 0xFFFFFFFF, a, dark ? 0.10f : 0.03f);
        cCard = cChrome;
        cEditor = mix(dark ? 0xFF1A1A1A : 0xFFFFFFFF, a, dark ? 0.05f : 0.015f);
        cText = dark ? 0xFFF2F2F2 : 0xFF1B1B1B;
        cSub = dark ? 0xFFB5B5B5 : 0xFF5C5C5C;
        cLine = mix(cChrome, a, dark ? 0.30f : 0.20f);
        cAccent = dark ? mix(a, 0xFFFFFFFF, 0.35f) : a;
        cTabActive = cEditor;
        cRule = (cAccent & 0x00FFFFFF) | ((dark ? 0x38 : 0x30) << 24);

        findViewById(R.id.root_view).setBackgroundColor(cBg);

        headerCard.setBackground(roundBg(cChrome, 16, cLine));
        headerCard.setClipToOutline(true);
        headerCard.setElevation(dp(5));
        GradientDrawable strip = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{cAccent, mix(cAccent, 0xFFFFFFFF, 0.55f)});
        accentStrip.setBackground(strip);
        GradientDrawable badge = new GradientDrawable();
        badge.setShape(GradientDrawable.OVAL);
        badge.setColor(cAccent);
        badgeView.setBackground(badge);
        titleView.setTextColor(cText);
        titleEdit.setTextColor(cText);
        titleEdit.setHintTextColor(cSub);
        modDot.setTextColor(cAccent);
        btnHome.setTextColor(cAccent);

        int[] barTexts = {R.id.m_file, R.id.m_edit, R.id.m_format, R.id.m_view, R.id.m_help,
                R.id.btn_next, R.id.btn_prev, R.id.btn_close_find, R.id.btn_replace, R.id.btn_replace_all};
        for (int id : barTexts) {
            ((TextView) findViewById(id)).setTextColor(cText);
        }

        findPanel.setBackground(roundBg(cChrome, 12, cLine));
        findCount.setTextColor(cSub);
        findInput.setTextColor(cText);
        findInput.setHintTextColor(cSub);
        replaceInput.setTextColor(cText);
        replaceInput.setHintTextColor(cSub);
        TextView[] st = {stPos, stChars, stZoom, stEol, stEnc};
        for (TextView t : st) t.setTextColor(cSub);
        styleToggles();

        pageCard.setBackground(roundBg(cEditor, 14, cLine));
        pageCard.setClipToOutline(true);
        pageCard.setElevation(dp(3));
        editor.setTextColor(cText);
        editor.setHighlightColor(dark ? 0x663399FF : 0x6633B5E5);
        applyRuled();

        listSearch.setBackground(roundBg(cChrome, 12, cLine));
        listSearch.setTextColor(cText);
        listSearch.setHintTextColor(cSub);
        emptyText.setTextColor(cSub);

        bottomBar.setBackground(roundBg(cChrome, 18, cLine));
        bottomBar.setElevation(dp(6));

        getWindow().setStatusBarColor(cBg);
        if (Build.VERSION.SDK_INT >= 21) getWindow().setNavigationBarColor(cBg);
        if (Build.VERSION.SDK_INT >= 23) {
            View decor = getWindow().getDecorView();
            int flags = decor.getSystemUiVisibility();
            if (dark) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            else flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) {
                if (dark) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                else flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            decor.setSystemUiVisibility(flags);
        }
        refreshUi();
        buildBottomBar();
    }

    private void applyRuled() {
        editor.setRuled(ruledOn, cRule);
    }

    private void styleToggle(TextView t, boolean on) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(6));
        g.setColor(on ? ((cAccent & 0x00FFFFFF) | (60 << 24)) : Color.TRANSPARENT);
        t.setBackground(g);
        t.setTextColor(on ? cAccent : cText);
    }

    private void styleToggles() {
        styleToggle(tgCase, fMatchCase);
        styleToggle(tgWord, fWholeWord);
        styleToggle(tgWrap, fWrap);
    }

    private Typeface makeTypeface(String family, int style) {
        if (family.startsWith("asset:")) {
            Typeface base = fontCache.get(family);
            if (base == null) {
                try {
                    base = Typeface.createFromAsset(getAssets(), "fonts/" + family.substring(6));
                } catch (Exception e) {
                    base = Typeface.DEFAULT;
                }
                fontCache.put(family, base);
            }
            return Typeface.create(base, style);
        }
        return Typeface.create(family, style);
    }

    private void applyFont() {
        int fi = Math.max(0, Math.min(fontFamily, FAMILIES.length - 1));
        int si = Math.max(0, Math.min(fontStyle, STYLES.length - 1));
        editor.setTypeface(makeTypeface(FAMILIES[fi], STYLES[si]));
        editor.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSize * zoom / 100f);
    }

    private void setZoom(int z, boolean save) {
        zoom = Math.max(25, Math.min(500, z));
        zoomF = zoom;
        if (save) prefs.edit().putInt("zoom", zoom).apply();
        applyFont();
        updateStatus();
    }

    private void applyWrap() {
        editor.setHorizontallyScrolling(!wordWrap);
        applyStatusVisibility();
    }

    private void applyStatusVisibility() {
        findViewById(R.id.status_scroll).setVisibility(statusBarOn ? View.VISIBLE : View.GONE);
        updateStatus();
    }

    private int encodingIndex(Doc d) {
        if (d.charset == StandardCharsets.UTF_16LE) return 3;
        if (d.charset == StandardCharsets.UTF_16BE) return 4;
        if (d.charset == StandardCharsets.UTF_8) return d.bom ? 2 : 1;
        return 0;
    }

    private void updateStatus() {
        if (stPos == null || !editing()) return;
        Doc d = doc();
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
        stPos.setText(getString(R.string.status_ln_col, line, pos - lastNewline));
        stChars.setText(getString(R.string.st_chars, t.length()));
        stZoom.setText(zoom + "%");
        stEol.setText(EOL_NAMES[Math.max(0, Math.min(d.eol, 2))]);
        stEnc.setText(ENC_SHORT[encodingIndex(d)]);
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
        t.setPadding(0, dp(10), 0, dp(2));
        return t;
    }

    // ------------------------------------------------------------------
    // Open / save
    // ------------------------------------------------------------------
    private void doOpen() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(i, REQ_OPEN);
    }

    private void saveDoc(final Doc d, Runnable after) {
        if (d.uri == null) {
            saveDocAs(d, after);
            return;
        }
        if (writeDoc(d, d.uri)) {
            d.modified = false;
            refreshUi();
            updateStatus();
            if (after != null) after.run();
        } else {
            Toast.makeText(this, R.string.error_save, Toast.LENGTH_LONG).show();
            saveDocAs(d, after);
        }
    }

    private void saveDocAs(Doc d, Runnable after) {
        pendingDoc = d;
        afterSave = after;
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("text/plain");
        String suggested = d.name != null ? d.name
                : (d.title != null && !d.title.trim().isEmpty()
                ? d.title.trim().replaceAll("[\\\\/:*?\"<>|]", "_") + ".txt"
                : getString(R.string.untitled) + ".txt");
        i.putExtra(Intent.EXTRA_TITLE, suggested);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(i, REQ_SAVE_AS);
    }

    private void saveNext(int from, final Runnable done) {
        int i = from;
        while (i < docs.size() && !docs.get(i).modified) i++;
        if (i >= docs.size()) {
            if (done != null) done.run();
            return;
        }
        final int next = i + 1;
        saveDoc(docs.get(i), () -> saveNext(next, done));
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_BACKUP_SAVE) {
            handleBackupSave(resultCode, data);
            return;
        }
        if (requestCode == REQ_RESTORE) {
            handleRestore(resultCode, data);
            return;
        }
        if (requestCode == REQ_OPEN) {
            if (resultCode != RESULT_OK || data == null) return;
            if (data.getClipData() != null) {
                for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                    Uri u = data.getClipData().getItemAt(i).getUri();
                    persist(u, data.getFlags());
                    openUri(u, false);
                }
                if (mode == MODE_EDITOR) showHome();
                else refreshUi();
            } else if (data.getData() != null) {
                Uri u = data.getData();
                persist(u, data.getFlags());
                openUri(u, true);
            }
        } else if (requestCode == REQ_SAVE_AS) {
            Doc d = pendingDoc;
            Runnable after = afterSave;
            pendingDoc = null;
            afterSave = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null
                    && d != null && docs.contains(d)) {
                Uri u = data.getData();
                persist(u, data.getFlags());
                if (writeDoc(d, u)) {
                    d.uri = u;
                    d.name = queryName(u);
                    d.modified = false;
                    addRecent(u, d.name);
                    refreshUi();
                    updateStatus();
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

    private byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) != -1) {
            b.write(buf, 0, n);
        }
        return b.toByteArray();
    }

    private void openUri(Uri u) {
        openUri(u, true);
    }

    private void openUri(Uri u, boolean show) {
        for (int i = 0; i < docs.size(); i++) {
            if (u.equals(docs.get(i).uri)) {
                if (show) showEditor(i);
                return;
            }
        }
        try {
            Doc d = readFile(u);
            if (d == null) return;
            d.modTime = System.currentTimeMillis();
            stashCurrent();
            docs.add(d);
            addRecent(u, d.name);
            if (show) showEditor(docs.size() - 1);
            else refreshUi();
        } catch (Exception e) {
            Toast.makeText(this, R.string.error_open, Toast.LENGTH_LONG).show();
            removeRecent(u);
        }
    }

    private Doc readFile(Uri u) throws IOException {
        try (InputStream in = getContentResolver().openInputStream(u)) {
            if (in == null) throw new IOException("no stream");
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            long total = 0;
            while ((n = in.read(buf)) != -1) {
                total += n;
                if (total > MAX_FILE_BYTES) {
                    Toast.makeText(this, R.string.file_too_large, Toast.LENGTH_LONG).show();
                    return null;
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
                    // old "ANSI" file (for example saved by Windows Notepad)
                    cs = Charset.forName(fallbackCharsetName());
                    s = new String(d, off, d.length - off, cs);
                }
            } else {
                s = new String(d, off, d.length - off, cs);
            }

            int eol = 0;
            boolean hasCrlf = s.contains("\r\n");
            s = s.replace("\r\n", "\n");
            if (hasCrlf) {
                eol = 1;
            } else if (s.indexOf('\r') >= 0 && s.indexOf('\n') < 0) {
                eol = 2;
            }
            s = s.replace('\r', '\n');

            Doc doc = new Doc();
            doc.uri = u;
            doc.name = queryName(u);
            doc.text = s;
            doc.eol = eol;
            doc.charset = cs;
            doc.bom = hasBom;
            return doc;
        }
    }

    private boolean writeDoc(Doc d, Uri u) {
        try {
            String t = textOf(d);
            if (d.eol == 1) t = t.replace("\n", "\r\n");
            else if (d.eol == 2) t = t.replace("\n", "\r");
            Charset cs = d.charset;
            if (!cs.newEncoder().canEncode(t)) {
                // the text now has characters the old encoding cannot hold
                cs = StandardCharsets.UTF_8;
                d.charset = cs;
                d.bom = false;
            }
            byte[] body = t.getBytes(cs);
            try (OutputStream out = getContentResolver().openOutputStream(u, "wt")) {
                if (out == null) return false;
                if (d.bom) {
                    if (cs == StandardCharsets.UTF_8) {
                        out.write(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});
                    } else if (cs == StandardCharsets.UTF_16LE) {
                        out.write(new byte[]{(byte) 0xFF, (byte) 0xFE});
                    } else if (cs == StandardCharsets.UTF_16BE) {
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
    // Session (all tabs are kept when the app closes)
    // ------------------------------------------------------------------
    private String clean(String s) {
        return s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ');
    }

    private int toInt(String s, int def) {
        try {
            return Integer.parseInt(s);
        } catch (Exception e) {
            return def;
        }
    }

    private void saveSession() {
        try {
            stashCurrent();
            writeList(docs, "tab", "session", "session_count", cur);
            writeList(trash, "trash", "trashdata", "trash_count", 0);
        } catch (Exception ignored) {
        }
    }

    private void writeList(List<Doc> list, String prefix, String keyData, String keyCount, int curIdx)
            throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append(list.size()).append('\t').append(curIdx).append('\n');
        for (int i = 0; i < list.size(); i++) {
            Doc d = list.get(i);
            try (OutputStream o = openFileOutput(prefix + "_" + i + ".txt", MODE_PRIVATE)) {
                o.write(d.text.getBytes(StandardCharsets.UTF_8));
            }
            sb.append(d.uri == null ? "" : d.uri.toString()).append('\t')
                    .append(d.name == null ? "" : clean(d.name)).append('\t')
                    .append(d.modified ? 1 : 0).append('\t')
                    .append(d.eol).append('\t')
                    .append(d.charset.name()).append('\t')
                    .append(d.bom ? 1 : 0).append('\t')
                    .append(d.selStart).append('\t')
                    .append(d.selEnd).append('\t')
                    .append(d.color).append('\t')
                    .append(d.modTime).append('\t')
                    .append(clean(d.title == null ? "" : d.title)).append('\t')
                    .append(d.delTime).append('\n');
        }
        int old = prefs.getInt(keyCount, 0);
        for (int j = list.size(); j < old; j++) {
            deleteFile(prefix + "_" + j + ".txt");
        }
        prefs.edit().putString(keyData, sb.toString()).putInt(keyCount, list.size()).apply();
    }

    private int readList(List<Doc> list, String prefix, String keyData) {
        list.clear();
        String s = prefs.getString(keyData, "");
        if (s == null || s.isEmpty()) return 0;
        String[] lines = s.split("\n");
        String[] head = lines[0].split("\t");
        if (head.length < 2) return 0;
        int count = toInt(head[0], 0);
        int c = toInt(head[1], 0);
        for (int i = 0; i < count && i + 1 < lines.length; i++) {
            String[] p = lines[i + 1].split("\t", -1);
            if (p.length < 8) continue;
            try (InputStream in = openFileInput(prefix + "_" + i + ".txt")) {
                Doc d = new Doc();
                d.text = new String(readAll(in), StandardCharsets.UTF_8);
                d.uri = p[0].isEmpty() ? null : Uri.parse(p[0]);
                d.name = p[1].isEmpty() ? null : p[1];
                d.modified = p[2].equals("1");
                d.eol = Math.max(0, Math.min(2, toInt(p[3], 0)));
                try {
                    d.charset = Charset.forName(p[4]);
                } catch (Exception e) {
                    d.charset = StandardCharsets.UTF_8;
                }
                d.bom = p[5].equals("1");
                d.selStart = toInt(p[6], 0);
                d.selEnd = toInt(p[7], 0);
                if (p.length >= 10) {
                    d.color = Math.max(0, Math.min(NOTE_COLORS.length - 1, toInt(p[8], 0)));
                    try {
                        d.modTime = Long.parseLong(p[9].trim());
                    } catch (Exception e) {
                        d.modTime = 0;
                    }
                }
                if (p.length >= 12) {
                    d.title = p[10];
                    try {
                        d.delTime = Long.parseLong(p[11].trim());
                    } catch (Exception e) {
                        d.delTime = 0;
                    }
                }
                if (d.modTime == 0) d.modTime = System.currentTimeMillis();
                list.add(d);
            } catch (Exception ignored) {
            }
        }
        return c;
    }

    private boolean restoreSession() {
        int c = readList(docs, "tab", "session");
        readList(trash, "trash", "trashdata");
        if (docs.isEmpty()) return false;
        cur = Math.max(0, Math.min(c, docs.size() - 1));
        return true;
    }

    // ------------------------------------------------------------------
    // Trash
    // ------------------------------------------------------------------
    private void showTrash() {
        if (trash.isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.file_trash)
                    .setMessage(R.string.trash_empty_msg)
                    .setPositiveButton(R.string.ok, null)
                    .show();
            return;
        }
        final List<Doc> items = new ArrayList<>(trash);
        Collections.reverse(items);
        java.text.DateFormat df = java.text.DateFormat.getDateTimeInstance(
                java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT, Locale.getDefault());
        ScrollView sv = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(12), dp(8), dp(12), dp(8));
        sv.addView(col);
        final AlertDialog[] holder = new AlertDialog[1];
        for (final Doc d : items) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(12), dp(10), dp(12), dp(6));
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(12));
            g.setColor(0x14808080);
            g.setStroke(dp(1), 0x66808080);
            card.setBackground(g);
            TextView name = new TextView(this);
            name.setText(displayName(d));
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            card.addView(name);
            String pv = d.text.length() > 120 ? d.text.substring(0, 120) : d.text;
            pv = pv.replace('\n', ' ').trim();
            if (!pv.isEmpty()) {
                TextView prev = new TextView(this);
                prev.setText(pv);
                prev.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                prev.setMaxLines(2);
                prev.setEllipsize(TextUtils.TruncateAt.END);
                prev.setAlpha(0.75f);
                prev.setPadding(0, dp(3), 0, 0);
                card.addView(prev);
            }
            TextView when = new TextView(this);
            when.setText(df.format(new Date(d.delTime)));
            when.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            when.setAlpha(0.6f);
            when.setPadding(0, dp(4), 0, 0);
            card.addView(when);
            LinearLayout btns = new LinearLayout(this);
            btns.setOrientation(LinearLayout.HORIZONTAL);
            TextView restore = new TextView(this);
            restore.setText(R.string.trash_restore);
            restore.setTextColor(cAccent);
            restore.setTypeface(Typeface.DEFAULT_BOLD);
            restore.setPadding(dp(4), dp(10), dp(18), dp(8));
            restore.setOnClickListener(x -> {
                trash.remove(d);
                d.delTime = 0;
                docs.add(d);
                saveSession();
                if (holder[0] != null) holder[0].dismiss();
                refreshUi();
                Toast.makeText(this, getString(R.string.trash_restore) + ": " + displayName(d),
                        Toast.LENGTH_SHORT).show();
                if (!trash.isEmpty()) showTrash();
            });
            TextView del = new TextView(this);
            del.setText(R.string.trash_delete);
            del.setTextColor(0xFFD32F2F);
            del.setTypeface(Typeface.DEFAULT_BOLD);
            del.setPadding(dp(4), dp(10), dp(4), dp(8));
            del.setOnClickListener(x -> {
                trash.remove(d);
                saveSession();
                if (holder[0] != null) holder[0].dismiss();
                if (!trash.isEmpty()) showTrash();
            });
            btns.addView(restore);
            btns.addView(del);
            card.addView(btns);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, dp(5), 0, dp(5));
            col.addView(card, lp);
        }
        holder[0] = new AlertDialog.Builder(this)
                .setTitle(R.string.file_trash)
                .setView(sv)
                .setNeutralButton(R.string.trash_empty_all, (dlg, w) -> confirmEmptyTrash())
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showTrashItem(final Doc d) {
        String[] a = {getString(R.string.trash_restore), getString(R.string.trash_delete)};
        new AlertDialog.Builder(this)
                .setTitle(displayName(d))
                .setItems(a, (dlg, w) -> {
                    if (w == 0) {
                        trash.remove(d);
                        d.delTime = 0;
                        docs.add(d);
                        saveSession();
                        refreshUi();
                        Toast.makeText(this, getString(R.string.trash_restore) + ": " + displayName(d),
                                Toast.LENGTH_SHORT).show();
                    } else {
                        trash.remove(d);
                        saveSession();
                        showTrash();
                    }
                })
                .show();
    }

    private void confirmEmptyTrash() {
        new AlertDialog.Builder(this)
                .setMessage(R.string.trash_confirm_empty)
                .setPositiveButton(R.string.trash_empty_all, (dlg, w) -> {
                    trash.clear();
                    saveSession();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    // ------------------------------------------------------------------
    // Backup by email / file, and restore
    // ------------------------------------------------------------------
    private String buildBackup() throws Exception {
        stashCurrent();
        JSONArray arr = new JSONArray();
        for (Doc d : docs) {
            JSONObject o = new JSONObject();
            o.put("title", d.title == null ? "" : d.title);
            o.put("name", d.name == null ? "" : d.name);
            o.put("color", d.color);
            o.put("mod", d.modTime);
            o.put("eol", d.eol);
            o.put("text", d.text);
            arr.put(o);
        }
        JSONObject root = new JSONObject();
        root.put("app", "NotepadBackup");
        root.put("v", 1);
        root.put("docs", arr);
        return root.toString();
    }

    private String backupName() {
        return "Notepad-backup-" + new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date()) + ".txt";
    }

    private void showBackup() {
        String[] items = {getString(R.string.backup_email), getString(R.string.backup_save),
                getString(R.string.backup_restore)};
        new AlertDialog.Builder(this)
                .setTitle(R.string.file_backup)
                .setItems(items, (dlg, which) -> {
                    if (which == 0) backupByEmail();
                    else if (which == 1) backupToFile();
                    else restoreFromFile();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void backupByEmail() {
        if (docs.isEmpty()) {
            Toast.makeText(this, R.string.backup_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            String json = buildBackup();
            File dir = new File(getCacheDir(), "backup");
            dir.mkdirs();
            File[] olds = dir.listFiles();
            if (olds != null) {
                for (File f : olds) f.delete();
            }
            String name = backupName();
            try (OutputStream o = new FileOutputStream(new File(dir, name))) {
                o.write(json.getBytes(StandardCharsets.UTF_8));
            }
            Uri u = Uri.parse("content://" + BackupProvider.AUTHORITY + "/" + Uri.encode(name));
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_STREAM, u);
            i.putExtra(Intent.EXTRA_SUBJECT, name);
            i.putExtra(Intent.EXTRA_TEXT, getString(R.string.backup_mail_body));
            i.setClipData(ClipData.newRawUri("", u));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, getString(R.string.backup_email)));
        } catch (Exception e) {
            Toast.makeText(this, R.string.error_save, Toast.LENGTH_LONG).show();
        }
    }

    private void backupToFile() {
        if (docs.isEmpty()) {
            Toast.makeText(this, R.string.backup_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TITLE, backupName());
        startActivityForResult(i, REQ_BACKUP_SAVE);
    }

    private void handleBackupSave(int resultCode, Intent data) {
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        try {
            byte[] body = buildBackup().getBytes(StandardCharsets.UTF_8);
            try (OutputStream out = getContentResolver().openOutputStream(data.getData(), "wt")) {
                if (out == null) throw new IOException("no stream");
                out.write(body);
            }
        } catch (Exception e) {
            Toast.makeText(this, R.string.error_save, Toast.LENGTH_LONG).show();
        }
    }

    private void restoreFromFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        startActivityForResult(i, REQ_RESTORE);
    }

    private void handleRestore(int resultCode, Intent data) {
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        try (InputStream in = getContentResolver().openInputStream(data.getData())) {
            if (in == null) throw new IOException("no stream");
            String json = new String(readAll(in), StandardCharsets.UTF_8);
            if (json.length() > 0 && json.charAt(0) == '\uFEFF') json = json.substring(1);
            JSONObject root = new JSONObject(json);
            if (!"NotepadBackup".equals(root.optString("app"))) {
                Toast.makeText(this, R.string.backup_bad, Toast.LENGTH_LONG).show();
                return;
            }
            stashCurrent();
            JSONArray arr = root.getJSONArray("docs");
            int added = 0;
            for (int k = 0; k < arr.length(); k++) {
                JSONObject o = arr.getJSONObject(k);
                String text = o.optString("text", "");
                String title = o.optString("title", "");
                String name = o.optString("name", "");
                if (title.isEmpty()) title = name;
                boolean dup = false;
                for (Doc e : docs) {
                    if (e.text.equals(text) && displayName(e).equals(title.isEmpty()
                            ? getString(R.string.untitled) : title)) {
                        dup = true;
                        break;
                    }
                }
                if (dup) continue;
                Doc d = new Doc();
                d.text = text;
                d.title = title;
                d.color = Math.max(0, Math.min(NOTE_COLORS.length - 1, o.optInt("color", 0)));
                d.modTime = o.optLong("mod", System.currentTimeMillis());
                d.eol = Math.max(0, Math.min(2, o.optInt("eol", 0)));
                d.modified = true;
                docs.add(d);
                added++;
            }
            saveSession();
            if (mode == MODE_EDITOR) showHome();
            else refreshUi();
            Toast.makeText(this, getString(R.string.restored_count, added), Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, R.string.backup_bad, Toast.LENGTH_LONG).show();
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
        Doc d = doc();
        if (d.undo.isEmpty()) return;
        String prev = d.undo.pop();
        ignoreChange = true;
        editor.setText(prev);
        editor.setSelection(prev.length());
        ignoreChange = false;
        d.lastPush = 0;
        if (!d.modified) {
            d.modified = true;
            refreshUi();
        }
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
    // Find bar (like Windows 11): find, replace, match case, whole word, wrap around
    // ------------------------------------------------------------------
    private void showKeyboard(View v) {
        InputMethodManager im = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (im != null) im.showSoftInput(v, InputMethodManager.SHOW_IMPLICIT);
    }

    private void hideKeyboard(View v) {
        InputMethodManager im = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (im != null) im.hideSoftInputFromWindow(v.getWindowToken(), 0);
    }

    private void openFind(boolean replace) {
        findPanel.setVisibility(View.VISIBLE);
        replaceRow.setVisibility(replace ? View.VISIBLE : View.GONE);
        if (selStart() != selEnd() && selEnd() - selStart() <= 100) {
            String s = selectedText();
            if (s.indexOf('\n') < 0) findInput.setText(s);
        }
        findInput.requestFocus();
        findInput.selectAll();
        findInput.post(() -> showKeyboard(findInput));
        updateFindCount();
    }

    private void closeFind() {
        hideKeyboard(findInput);
        findPanel.setVisibility(View.GONE);
        editor.requestFocus();
    }

    private boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    private boolean matchAt(String t, String q, int i) {
        if (!t.regionMatches(!fMatchCase, i, q, 0, q.length())) return false;
        if (fWholeWord) {
            if (i > 0 && isWordChar(t.charAt(i - 1))) return false;
            int e = i + q.length();
            if (e < t.length() && isWordChar(t.charAt(e))) return false;
        }
        return true;
    }

    private int findFrom(String t, String q, int from, boolean forward) {
        int n = t.length();
        int ql = q.length();
        if (ql == 0 || n < ql) return -1;
        if (forward) {
            for (int i = Math.max(0, from); i <= n - ql; i++) {
                if (matchAt(t, q, i)) return i;
            }
            if (fWrap) {
                for (int i = 0; i < from && i <= n - ql; i++) {
                    if (matchAt(t, q, i)) return i;
                }
            }
        } else {
            for (int i = Math.min(from, n - ql); i >= 0; i--) {
                if (matchAt(t, q, i)) return i;
            }
            if (fWrap) {
                for (int i = n - ql; i > from && i >= 0; i--) {
                    if (matchAt(t, q, i)) return i;
                }
            }
        }
        return -1;
    }

    private boolean findStep(boolean forward) {
        String q = findInput.getText().toString();
        if (q.isEmpty()) {
            openFind(false);
            return false;
        }
        String t = editor.getText().toString();
        int from = forward ? selEnd() : selStart() - 1;
        int idx = findFrom(t, q, from, forward);
        if (idx < 0) {
            findCount.setText(R.string.no_results);
            return false;
        }
        editor.requestFocus();
        editor.setSelection(idx, idx + q.length());
        updateFindCount();
        return true;
    }

    private void updateFindCount() {
        if (findPanel.getVisibility() != View.VISIBLE) return;
        String q = findInput.getText().toString();
        if (q.isEmpty()) {
            findCount.setText("");
            return;
        }
        String t = editor.getText().toString();
        if (t.length() > 2000000) {
            findCount.setText("");
            return;
        }
        int total = 0;
        int curIdx = 0;
        int ss = selStart();
        int ql = q.length();
        for (int i = 0; i <= t.length() - ql; i++) {
            if (matchAt(t, q, i)) {
                total++;
                if (i == ss) curIdx = total;
                i += ql - 1;
            }
        }
        if (total == 0) findCount.setText(R.string.no_results);
        else if (curIdx > 0) findCount.setText(getString(R.string.count_of, curIdx, total));
        else findCount.setText(String.valueOf(total));
    }

    private void replaceOne() {
        String q = findInput.getText().toString();
        if (q.isEmpty()) return;
        if (selStart() != selEnd()) {
            String sel = selectedText();
            boolean same = fMatchCase ? sel.equals(q) : sel.equalsIgnoreCase(q);
            if (same) replaceSelection(replaceInput.getText().toString());
        }
        findStep(true);
    }

    private void replaceAll() {
        String q = findInput.getText().toString();
        if (q.isEmpty()) return;
        String r = replaceInput.getText().toString();
        String t = editor.getText().toString();
        StringBuilder sb = new StringBuilder();
        int ql = q.length();
        int i = 0;
        int count = 0;
        while (i <= t.length() - ql) {
            if (matchAt(t, q, i)) {
                sb.append(r);
                i += ql;
                count++;
            } else {
                sb.append(t.charAt(i));
                i++;
            }
        }
        sb.append(t, i, t.length());
        if (count > 0) {
            doc().lastPush = 0;
            editor.setText(sb.toString());
            editor.setSelection(0);
        }
        updateFindCount();
        Toast.makeText(this, getString(R.string.replaced_count, count), Toast.LENGTH_SHORT).show();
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
            int curLine = 1;
            while (curLine < line) {
                int nl = t.indexOf('\n', pos);
                if (nl < 0) {
                    new AlertDialog.Builder(this)
                            .setMessage(R.string.line_beyond)
                            .setPositiveButton(R.string.ok, null)
                            .show();
                    return;
                }
                pos = nl + 1;
                curLine++;
            }
            d.dismiss();
            editor.requestFocus();
            editor.setSelection(pos);
        });
    }

    // ------------------------------------------------------------------
    // Encoding / line ending (status bar) and font
    // ------------------------------------------------------------------
    private void showEncoding() {
        final Doc d = doc();
        new AlertDialog.Builder(this)
                .setTitle(R.string.encoding_title)
                .setSingleChoiceItems(ENC_NAMES, encodingIndex(d), (dlg, which) -> {
                    applyEncoding(d, which);
                    dlg.dismiss();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void applyEncoding(Doc d, int idx) {
        if (idx == encodingIndex(d)) return;
        switch (idx) {
            case 0:
                d.charset = Charset.forName(fallbackCharsetName());
                d.bom = false;
                break;
            case 1:
                d.charset = StandardCharsets.UTF_8;
                d.bom = false;
                break;
            case 2:
                d.charset = StandardCharsets.UTF_8;
                d.bom = true;
                break;
            case 3:
                d.charset = StandardCharsets.UTF_16LE;
                d.bom = true;
                break;
            default:
                d.charset = StandardCharsets.UTF_16BE;
                d.bom = true;
                break;
        }
        d.modified = true;
        refreshUi();
        updateStatus();
    }

    private void showEol() {
        final Doc d = doc();
        new AlertDialog.Builder(this)
                .setSingleChoiceItems(EOL_NAMES, d.eol, (dlg, which) -> {
                    if (which != d.eol) {
                        d.eol = which;
                        d.modified = true;
                        refreshUi();
                        updateStatus();
                    }
                    dlg.dismiss();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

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
                .setPositiveButton(R.string.ok, (dlg, w) -> {
                    fontFamily = fam.getSelectedItemPosition();
                    fontStyle = sty.getSelectedItemPosition();
                    fontSize = SIZES[siz.getSelectedItemPosition()];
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

    // ------------------------------------------------------------------
    // Settings page
    // ------------------------------------------------------------------
    // ------------------------------------------------------------------
    // Side drawer menu (sliding panel with collapsible sections)
    // ------------------------------------------------------------------
    private FrameLayout drawerRoot;
    private View drawerPanel;
    private boolean drawerOpen = false;
    private int drawerW = 0;

    private boolean drawerAllowed(int id, boolean ed) {
        if (id == R.id.file_list) return ed;
        return ed || !(id == R.id.file_save || id == R.id.file_save_as || id == R.id.file_encoding
                || id == R.id.file_print || id == R.id.file_share || id == R.id.file_close_tab);
    }

    private boolean isRtl() {
        return getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
    }

    private void openDrawer() {
        if (drawerOpen) return;
        hideKeyboard(editor);
        final boolean ed = mode == MODE_EDITOR;
        final java.util.HashMap<Integer, MenuItem> items = new java.util.HashMap<>();
        int[] res = {R.menu.menu_file, R.menu.menu_edit, R.menu.menu_format, R.menu.menu_view, R.menu.menu_help};
        for (int r : res) {
            PopupMenu pm = new PopupMenu(this, bottomBar);
            pm.getMenuInflater().inflate(r, pm.getMenu());
            prepareMenu(pm.getMenu());
            for (int i = 0; i < pm.getMenu().size(); i++) {
                MenuItem mi = pm.getMenu().getItem(i);
                items.put(mi.getItemId(), mi);
            }
        }
        int[][] secIds = {
                {R.id.file_list, R.id.file_tasks, R.id.file_trash, R.id.file_backup},
                {R.id.file_new, R.id.file_open, R.id.file_recent, R.id.file_save, R.id.file_save_as,
                        R.id.file_save_all, R.id.file_encoding, R.id.file_print, R.id.file_share,
                        R.id.file_close_tab},
                {R.id.edit_undo, R.id.edit_cut, R.id.edit_copy, R.id.edit_paste, R.id.edit_delete,
                        R.id.edit_select_all, R.id.edit_find, R.id.edit_find_next, R.id.edit_find_prev,
                        R.id.edit_replace, R.id.edit_goto, R.id.edit_time_date},
                {R.id.fmt_word_wrap, R.id.fmt_font, R.id.fmt_color},
                {R.id.view_zoom_in, R.id.view_zoom_out, R.id.view_zoom_reset, R.id.view_status_bar,
                        R.id.view_ruled},
                {R.id.help_settings, R.id.help_language, R.id.help_theme, R.id.help_about}};
        int[] secTitles = {R.string.menu_library, R.string.menu_file, R.string.menu_edit,
                R.string.menu_format, R.string.menu_view, R.string.menu_settings};
        String[] icons = {"\uD83D\uDDC2", "\uD83D\uDCC4", "\u270F", "\uD83D\uDD24", "\uD83D\uDC41", "\u2699"};
        boolean[] edOnly = {false, false, true, true, true, false};

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(12), dp(16), dp(12), dp(16));

        TextView head = new TextView(this);
        head.setText(R.string.app_name);
        head.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        head.setTypeface(Typeface.DEFAULT_BOLD);
        head.setTextColor(cAccent);
        head.setPadding(dp(6), 0, dp(6), dp(12));
        col.addView(head);

        final List<View[]> sections = new ArrayList<>(); // {body, arrow}
        for (int sIdx = 0; sIdx < secIds.length; sIdx++) {
            if (edOnly[sIdx] && !ed) continue;
            final LinearLayout body = new LinearLayout(this);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setVisibility(View.GONE);
            int count = 0;
            for (int id : secIds[sIdx]) {
                final MenuItem mi = items.get(id);
                if (mi == null || !drawerAllowed(id, ed)) continue;
                final int fid = id;
                TextView row = new TextView(this);
                row.setText((mi.isChecked() ? "\u2713  " : "") + mi.getTitle());
                row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
                row.setTextColor(cText);
                row.setAlpha(mi.isEnabled() ? 1f : 0.4f);
                row.setPadding(dp(20), dp(12), dp(14), dp(12));
                row.setBackground(selectable());
                row.setOnClickListener(x -> {
                    if (!mi.isEnabled()) return;
                    closeDrawer();
                    onMenuAction(fid);
                });
                body.addView(row);
                count++;
            }
            if (count == 0) continue;
            LinearLayout header = new LinearLayout(this);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.setPadding(dp(14), dp(13), dp(14), dp(13));
            header.setBackground(roundBg(cCard, 12, cLine));
            TextView title = new TextView(this);
            title.setText(icons[sIdx] + "  " + getString(secTitles[sIdx]));
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            title.setTextColor(cText);
            header.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            TextView arrow = new TextView(this);
            arrow.setText("\u25BE");
            arrow.setTextColor(cAccent);
            arrow.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            header.addView(arrow);
            final View[] sec = {body, arrow};
            sections.add(sec);
            header.setOnClickListener(x -> {
                boolean open = body.getVisibility() != View.VISIBLE;
                for (View[] o : sections) {
                    o[0].setVisibility(View.GONE);
                    ((TextView) o[1]).setText("\u25BE");
                }
                if (open) {
                    body.setVisibility(View.VISIBLE);
                    ((TextView) sec[1]).setText("\u25B4");
                }
            });
            LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            hp.setMargins(0, dp(5), 0, 0);
            col.addView(header, hp);
            col.addView(body);
        }
        if (!sections.isEmpty()) {
            View[] first = sections.get(0);
            first[0].setVisibility(View.VISIBLE);
            ((TextView) first[1]).setText("\u25B4");
        }

        TextView exit = new TextView(this);
        exit.setText("\u23FB  " + getString(R.string.file_exit));
        exit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        exit.setTypeface(Typeface.DEFAULT_BOLD);
        exit.setTextColor(0xFFD32F2F);
        exit.setPadding(dp(14), dp(14), dp(14), dp(14));
        exit.setBackground(selectable());
        exit.setOnClickListener(x -> {
            closeDrawer();
            doExit();
        });
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ep.setMargins(0, dp(14), 0, 0);
        col.addView(exit, ep);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(cChrome);
        sv.setClickable(true);
        sv.addView(col);

        drawerW = Math.min(dp(320), (int) (getResources().getDisplayMetrics().widthPixels * 0.82f));
        drawerRoot = new FrameLayout(this);
        View scrim = new View(this);
        scrim.setBackgroundColor(0x77000000);
        scrim.setOnClickListener(x -> closeDrawer());
        drawerRoot.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        drawerRoot.addView(sv, new FrameLayout.LayoutParams(drawerW,
                ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START));
        drawerPanel = sv;
        sv.setElevation(dp(8));
        ViewGroup content = findViewById(android.R.id.content);
        content.addView(drawerRoot, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        drawerOpen = true;
        drawerRoot.setAlpha(0f);
        sv.setTranslationX(isRtl() ? drawerW : -drawerW);
        sv.animate().translationX(0).setDuration(220).start();
        drawerRoot.animate().alpha(1f).setDuration(220).start();
    }

    private void closeDrawer() {
        if (!drawerOpen) return;
        drawerOpen = false;
        final FrameLayout r = drawerRoot;
        drawerPanel.animate().translationX(isRtl() ? drawerW : -drawerW).setDuration(180).start();
        r.animate().alpha(0f).setDuration(180).withEndAction(() -> {
            ViewGroup p = (ViewGroup) r.getParent();
            if (p != null) p.removeView(r);
        }).start();
    }

    private android.graphics.drawable.Drawable selectable() {
        TypedValue tv = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        return getResources().getDrawable(tv.resourceId, getTheme());
    }

    // ------------------------------------------------------------------
    // Tasks (daily to-do list with colors and phone reminders)
    // ------------------------------------------------------------------
    private static class Task {
        long id;
        String text = "";
        int color;
        boolean done;
        long remind;
        long created;
    }

    private final List<Task> tasks = new ArrayList<>();

    private void loadTasks() {
        tasks.clear();
        try {
            JSONArray a = new JSONArray(prefs.getString("tasks", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Task t = new Task();
                t.id = o.getLong("id");
                t.text = o.optString("text");
                t.color = o.optInt("color");
                t.done = o.optBoolean("done");
                t.remind = o.optLong("remind");
                t.created = o.optLong("created");
                tasks.add(t);
            }
        } catch (Exception ignored) {
        }
    }

    private void saveTasks() {
        try {
            JSONArray a = new JSONArray();
            for (Task t : tasks) {
                JSONObject o = new JSONObject();
                o.put("id", t.id);
                o.put("text", t.text);
                o.put("color", t.color);
                o.put("done", t.done);
                o.put("remind", t.remind);
                o.put("created", t.created);
                a.put(o);
            }
            prefs.edit().putString("tasks", a.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private void showTasks() {
        if (editing()) stashCurrent();
        mode = MODE_TASKS;
        closeFind();
        hideKeyboard(editor);
        saveSession();
        applyMode();
    }

    private String fmtDateTime(long t) {
        return java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM,
                java.text.DateFormat.SHORT, Locale.getDefault()).format(new Date(t));
    }

    private void refreshTasks() {
        if (taskContainer == null) return;
        taskContainer.removeAllViews();
        tasksEmpty.setVisibility(tasks.isEmpty() ? View.VISIBLE : View.GONE);
        tasksEmpty.setTextColor(cSub);
        List<Task> sorted = new ArrayList<>(tasks);
        Collections.sort(sorted, (x, y) -> {
            if (x.done != y.done) return x.done ? 1 : -1;
            return Long.compare(y.created, x.created);
        });
        boolean dark = isDark();
        for (final Task t : sorted) {
            int ci = Math.max(0, Math.min(t.color, NOTE_COLORS.length - 1));
            int noteColor = NOTE_COLORS[ci];
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(14));
            bg.setColor(ci == 0 ? cCard : mix(cCard, noteColor, dark ? 0.22f : 0.38f));
            bg.setStroke(dp(1), cLine);
            card.setBackground(bg);
            card.setClipToOutline(true);
            card.setElevation(dp(2));

            View strip = new View(this);
            strip.setBackgroundColor(ci == 0 ? mix(cCard, cAccent, 0.35f) : noteColor);
            card.addView(strip, new LinearLayout.LayoutParams(dp(8), LinearLayout.LayoutParams.MATCH_PARENT));

            CheckBox cb = new CheckBox(this);
            cb.setChecked(t.done);
            cb.setButtonTintList(android.content.res.ColorStateList.valueOf(cAccent));
            cb.setPadding(dp(6), dp(6), dp(6), dp(6));
            cb.setOnClickListener(x -> toggleTask(t));
            card.addView(cb);

            LinearLayout body = new LinearLayout(this);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(dp(6), dp(12), dp(14), dp(12));
            TextView tv = new TextView(this);
            tv.setText(t.text);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            tv.setTextColor(t.done ? cSub : cText);
            if (t.done) tv.setPaintFlags(tv.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
            body.addView(tv);
            if (t.remind > 0) {
                TextView rm = new TextView(this);
                rm.setText("\u23F0 " + fmtDateTime(t.remind));
                rm.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                boolean overdue = !t.done && t.remind < System.currentTimeMillis();
                rm.setTextColor(overdue ? 0xFFD32F2F : cSub);
                rm.setPadding(0, dp(4), 0, 0);
                body.addView(rm);
            }
            card.addView(body, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            card.setAlpha(t.done ? 0.65f : 1f);
            card.setOnClickListener(x -> showTaskDialog(t));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(dp(2), dp(5), dp(2), dp(5));
            taskContainer.addView(card, lp);
        }
    }

    private void toggleTask(Task t) {
        t.done = !t.done;
        if (t.done) {
            TaskReceiver.cancel(this, t.id);
        } else if (t.remind > System.currentTimeMillis()) {
            TaskReceiver.schedule(this, t.id, t.text, t.remind);
        }
        saveTasks();
        refreshTasks();
    }

    private void ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 7);
        }
    }

    private void showTaskDialog(final Task existing) {
        final Task t = existing != null ? existing : new Task();
        final int[] color = {existing != null ? existing.color : (tasks.size() % 9) + 1};
        final long[] remind = {t.remind};
        LinearLayout col = column();

        final EditText in = new EditText(this);
        in.setHint(R.string.task_hint);
        in.setText(t.text);
        in.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        in.setMinLines(2);
        in.setGravity(Gravity.TOP | Gravity.START);
        col.addView(in);

        col.addView(label(R.string.color_title));
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        final LinearLayout row = new LinearLayout(this);
        hs.addView(row);
        col.addView(hs);
        final Runnable[] paint = new Runnable[1];
        paint[0] = () -> {
            row.removeAllViews();
            for (int i = 0; i < NOTE_COLORS.length; i++) {
                final int ci = i;
                View dot = new View(this);
                GradientDrawable g = new GradientDrawable();
                g.setShape(GradientDrawable.OVAL);
                g.setColor(NOTE_COLORS[i]);
                g.setStroke(color[0] == i ? dp(3) : dp(1), color[0] == i ? 0xFF000000 : 0x66808080);
                dot.setBackground(g);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(34), dp(34));
                lp.setMargins(dp(4), dp(4), dp(4), dp(4));
                dot.setOnClickListener(x -> {
                    color[0] = ci;
                    paint[0].run();
                });
                row.addView(dot, lp);
            }
        };
        paint[0].run();

        col.addView(label(R.string.task_reminder));
        final TextView rem = new TextView(this);
        rem.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        final Runnable upd = () -> rem.setText(remind[0] > 0
                ? "\u23F0 " + fmtDateTime(remind[0]) : getString(R.string.task_reminder_none));
        upd.run();
        col.addView(rem);
        LinearLayout rr = new LinearLayout(this);
        rr.setOrientation(LinearLayout.HORIZONTAL);
        Button bSet = new Button(this);
        bSet.setText(R.string.task_reminder_set);
        bSet.setOnClickListener(x -> pickReminder(remind, upd));
        Button bClr = new Button(this);
        bClr.setText(R.string.task_reminder_clear);
        bClr.setOnClickListener(x -> {
            remind[0] = 0;
            upd.run();
        });
        rr.addView(bSet);
        rr.addView(bClr);
        col.addView(rr);

        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(existing == null ? R.string.task_new : R.string.task_edit)
                .setView(sv)
                .setPositiveButton(R.string.ok, (dlg, w) -> {
                    String txt = in.getText().toString().trim();
                    if (txt.isEmpty()) {
                        Toast.makeText(this, R.string.task_empty_text, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    t.text = txt;
                    t.color = color[0];
                    t.remind = remind[0];
                    if (existing == null) {
                        t.id = System.currentTimeMillis();
                        t.created = t.id;
                        tasks.add(t);
                    }
                    if (t.remind > 0 && !t.done) {
                        ensureNotificationPermission();
                        TaskReceiver.schedule(this, t.id, t.text, t.remind);
                    } else {
                        TaskReceiver.cancel(this, t.id);
                    }
                    saveTasks();
                    refreshTasks();
                })
                .setNegativeButton(R.string.cancel, null);
        if (existing != null) b.setNeutralButton(R.string.trash_delete, (dlg, w) -> confirmDeleteTask(t));
        AlertDialog dlg = b.create();
        dlg.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        dlg.show();
        in.requestFocus();
    }

    private void pickReminder(final long[] remind, final Runnable upd) {
        final java.util.Calendar c = java.util.Calendar.getInstance();
        if (remind[0] > 0) c.setTimeInMillis(remind[0]);
        else c.add(java.util.Calendar.HOUR_OF_DAY, 1);
        new android.app.DatePickerDialog(this, (picker, y, mo, d) -> {
            new android.app.TimePickerDialog(this, (tp, h, mi) -> {
                java.util.Calendar r = java.util.Calendar.getInstance();
                r.set(y, mo, d, h, mi, 0);
                r.set(java.util.Calendar.MILLISECOND, 0);
                if (r.getTimeInMillis() <= System.currentTimeMillis()) {
                    Toast.makeText(this, R.string.task_reminder_past, Toast.LENGTH_SHORT).show();
                    return;
                }
                remind[0] = r.getTimeInMillis();
                upd.run();
            }, c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE),
                    android.text.format.DateFormat.is24HourFormat(this)).show();
        }, c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH),
                c.get(java.util.Calendar.DAY_OF_MONTH)).show();
    }

    private void confirmDeleteTask(final Task t) {
        new AlertDialog.Builder(this)
                .setMessage(R.string.task_delete_confirm)
                .setPositiveButton(R.string.yes, (dlg, w) -> {
                    TaskReceiver.cancel(this, t.id);
                    tasks.remove(t);
                    saveTasks();
                    refreshTasks();
                })
                .setNegativeButton(R.string.no, null)
                .show();
    }

    private void confirmClearDone() {
        boolean any = false;
        for (Task t : tasks) if (t.done) any = true;
        if (!any) return;
        new AlertDialog.Builder(this)
                .setMessage(R.string.task_clear_done_confirm)
                .setPositiveButton(R.string.yes, (dlg, w) -> {
                    List<Task> keep = new ArrayList<>();
                    for (Task t : tasks) {
                        if (t.done) TaskReceiver.cancel(this, t.id);
                        else keep.add(t);
                    }
                    tasks.clear();
                    tasks.addAll(keep);
                    saveTasks();
                    refreshTasks();
                })
                .setNegativeButton(R.string.no, null)
                .show();
    }


    private void showSettings() {
        LinearLayout v = column();
        ScrollView sv = new ScrollView(this);
        sv.addView(v);

        v.addView(label(R.string.settings_theme));
        final Spinner theme = new Spinner(this);
        String[] themeNames = {getString(R.string.theme_system), getString(R.string.theme_light),
                getString(R.string.theme_dark)};
        theme.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, themeNames));
        theme.setSelection(Math.max(0, Math.min(themeMode, 2)));
        v.addView(theme);

        Button bColor = new Button(this);
        bColor.setText(R.string.theme_color);
        bColor.setOnClickListener(x -> showThemeColor());
        v.addView(bColor);

        final CheckBox cbRuled = new CheckBox(this);
        cbRuled.setText(R.string.ruled_lines);
        cbRuled.setChecked(ruledOn);
        v.addView(cbRuled);

        final CheckBox cbWrap = new CheckBox(this);
        cbWrap.setText(R.string.fmt_word_wrap);
        cbWrap.setChecked(wordWrap);
        v.addView(cbWrap);

        Button bFont = new Button(this);
        bFont.setText(R.string.fmt_font);
        bFont.setOnClickListener(x -> showFont());
        v.addView(bFont);

        Button bTrash = new Button(this);
        bTrash.setText(R.string.file_trash);
        bTrash.setOnClickListener(x -> showTrash());
        v.addView(bTrash);

        Button bBackup = new Button(this);
        bBackup.setText(R.string.file_backup);
        bBackup.setOnClickListener(x -> showBackup());
        v.addView(bBackup);

        Button bLang = new Button(this);
        bLang.setText(R.string.help_language);
        bLang.setOnClickListener(x -> showLanguage());
        v.addView(bLang);

        Button bAbout = new Button(this);
        bAbout.setText(R.string.help_about);
        bAbout.setOnClickListener(x -> showAbout());
        v.addView(bAbout);

        new AlertDialog.Builder(this)
                .setTitle(R.string.menu_settings)
                .setView(sv)
                .setPositiveButton(R.string.ok, (dlg, w) -> {
                    themeMode = theme.getSelectedItemPosition();
                    wordWrap = cbWrap.isChecked();
                    ruledOn = cbRuled.isChecked();
                    prefs.edit()
                            .putInt("theme", themeMode)
                            .putBoolean("wrap", wordWrap)
                            .putBoolean("ruled", ruledOn)
                            .apply();
                    applyTheme();
                    applyWrap();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showLanguage() {
        String[] names = LANG_NAMES.clone();
        names[0] = getString(R.string.system_default);
        new AlertDialog.Builder(this)
                .setTitle(R.string.language_title)
                .setItems(names, (dlg, which) -> {
                    boolean wasEditing = mode == MODE_EDITOR;
                    saveSession();
                    prefs.edit()
                            .putString("lang", LANG_CODES[which])
                            .putBoolean("force", true)
                            .apply();
                    recreate();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showAbout() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.app_name)
                .setMessage(getString(R.string.about_text) + "\n\n" + getString(R.string.about_developer))
                .setPositiveButton(R.string.ok, null)
                .setNeutralButton(R.string.contact_dev, (dlg, w) -> contactDeveloper())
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

    // ------------------------------------------------------------------
    // Recent files, print, share
    // ------------------------------------------------------------------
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
        list.add(0, new String[]{u.toString(), clean(name == null ? "" : name)});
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
                .setItems(names, (dlg, which) -> openUri(Uri.parse(list.get(which)[0])))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void doPrint() {
        final String name = displayName(doc());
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
        i.putExtra(Intent.EXTRA_SUBJECT, displayName(doc()));
        startActivity(Intent.createChooser(i, getString(R.string.file_share)));
    }
}
