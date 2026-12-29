package local.fluid;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;

public class MainActivity extends Activity {
    private final WebView[] web = new WebView[2];
    private int cur = 0;
    private Button btn;
    private SharedPreferences prefs;
    private ValueCallback<Uri[]> fileCb;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28)
            getWindow().getAttributes().layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        prefs = getSharedPreferences("p", MODE_PRIVATE);
        cur = prefs.getInt("cur", 0);
        FrameLayout root = new FrameLayout(this);
        for (int i = 0; i < 2; i++) {
            web[i] = makeWeb(i);
            root.addView(web[i]);
        }
        btn = new Button(this);
        btn.setAlpha(0.5f);
        int size = (int) (44 * getResources().getDisplayMetrics().density);
        root.addView(btn, new FrameLayout.LayoutParams(size, size, Gravity.TOP | Gravity.END));
        setupButton();
        setContentView(root);
        show(cur);
    }

    private WebView makeWeb(final int index) {
        WebView w = new WebView(this);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setUseWideViewPort(true);

        int scale = prefs.getInt("scale" + index, 100);
        applyScale(w, scale);

        w.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                applyScale(view, prefs.getInt("scale" + index, 100));
            }
        });
        w.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCb != null) fileCb.onReceiveValue(null);
                fileCb = cb;
                Intent in = new Intent(Intent.ACTION_GET_CONTENT);
                in.addCategory(Intent.CATEGORY_OPENABLE);
                in.setType("*/*");
                startActivityForResult(in, 1);
                return true;
            }
        });
        return w;
    }
    private void applyScale(WebView w, int scalePercent) {
        float z = scalePercent / 100f;
        String js = "(function(){" +
            "var m = document.querySelector('meta[name=viewport]');" +
            "if (!m) { m = document.createElement('meta'); m.name = 'viewport'; document.head.appendChild(m); }" +
            "m.content = 'width=device-width, initial-scale=' + " + z + " + ', minimum-scale=' + " + z + " + ', maximum-scale=' + " + z + " + ', user-scalable=no';" +
        "})();";
        w.evaluateJavascript(js, null);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (req == 1 && fileCb != null) {
            fileCb.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data));
            fileCb = null;
        }
    }

    // Tap: switch tab. Long press: menu. Drag: move the button.
    private void setupButton() {
        final GestureDetector g = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onSingleTapUp(MotionEvent e) { show(1 - cur); return true; }
            @Override public void onLongPress(MotionEvent e) { menu(); }
        });
        btn.setOnTouchListener(new View.OnTouchListener() {
            float dx, dy;
            @Override public boolean onTouch(View v, MotionEvent e) {
                g.onTouchEvent(e);
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    dx = v.getX() - e.getRawX();
                    dy = v.getY() - e.getRawY();
                } else if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    v.setX(e.getRawX() + dx);
                    v.setY(e.getRawY() + dy);
                }
                return true;
            }
        });
    }

    private void show(int i) {
        cur = i;
        prefs.edit().putInt("cur", i).apply();
        web[i].setVisibility(View.VISIBLE);
        web[1 - i].setVisibility(View.INVISIBLE);
        btn.setText(String.valueOf(i + 1));
        if (web[i].getUrl() == null) {
            String url = prefs.getString("url" + i, "");
            if (url.isEmpty()) askUrl(); else web[i].loadUrl(url);
        }
    }

    private void menu() {
        int currentScale = prefs.getInt("scale" + cur, 100);
        new AlertDialog.Builder(this)
            .setItems(new String[]{"Обновить", "Изменить адрес", "Масштаб (" + currentScale + "%)"}, (d, which) -> {
                if (which == 0) web[cur].reload();
                else if (which == 1) askUrl();
                else askScale();
            })
            .setOnDismissListener(d -> fullscreen())
            .show();
    }

    private void askScale() {
        final int tab = cur;
        final int initialScale = prefs.getInt("scale" + tab, 100);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad, pad, pad);

        final TextView label = new TextView(this);
        label.setText("Масштаб: " + initialScale + "%");
        label.setTextSize(18);
        label.setGravity(Gravity.CENTER_HORIZONTAL);
        layout.addView(label);

        final SeekBar seekBar = new SeekBar(this);
        // Диапазон от 50% до 150% с шагом 5% (0..20 -> 50..150)
        seekBar.setMax(20);
        seekBar.setProgress(Math.max(0, Math.min(20, (initialScale - 50) / 5)));
        seekBar.setPadding(0, pad, 0, 0);
        layout.addView(seekBar);

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                int scale = 50 + progress * 5;
                label.setText("Масштаб: " + scale + "%");
                applyScale(web[tab], scale);
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });

        new AlertDialog.Builder(this)
            .setTitle("Масштаб вкладки " + (tab + 1))
            .setView(layout)
            .setPositiveButton("OK", (d, which) -> {
                int scale = 50 + seekBar.getProgress() * 5;
                prefs.edit().putInt("scale" + tab, scale).apply();
                applyScale(web[tab], scale);
            })
            .setNeutralButton("100%", (d, which) -> {
                prefs.edit().putInt("scale" + tab, 100).apply();
                applyScale(web[tab], 100);
            })
            .setNegativeButton("Отмена", (d, which) -> applyScale(web[tab], initialScale))
            .setOnDismissListener(d -> fullscreen())
            .show();
    }

    private void askUrl() {
        final int tab = cur;
        final EditText input = new EditText(this);
        input.setSingleLine();
        input.setText(prefs.getString("url" + tab, "http://192.168."));
        new AlertDialog.Builder(this)
            .setTitle("Адрес для вкладки " + (tab + 1))
            .setView(input)
            .setPositiveButton("OK", (d, which) -> {
                String url = input.getText().toString().trim();
                if (url.isEmpty()) return;
                if (!url.contains("://")) url = "http://" + url;
                prefs.edit().putString("url" + tab, url).apply();
                web[tab].loadUrl(url);
            })
            .setOnDismissListener(d -> fullscreen())
            .show();
    }

    private void fullscreen() {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                c.hide(WindowInsets.Type.systemBars());
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN

                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    @Override protected void onResume() { super.onResume(); fullscreen(); }

    @Override public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has) fullscreen();
    }

    @Override public void onBackPressed() {
        if (web[cur].canGoBack()) web[cur].goBack(); else moveTaskToBack(true);
    }
}
