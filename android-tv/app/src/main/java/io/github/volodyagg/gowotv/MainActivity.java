package io.github.volodyagg.gowotv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.InputType;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.ServiceWorkerClient;
import android.webkit.ServiceWorkerController;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.util.Locale;

public final class MainActivity extends Activity {
    private static final String HOME = "https://gowo.io/";

    private FrameLayout root;
    private LinearLayout toolbar;
    private WebView web;
    private Button homeButton;
    private Cursor cursor;
    private View video;
    private WebChromeClient.CustomViewCallback videoCallback;
    private boolean pointerEnabled;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        final AdFilter filter;
        try {
            filter = new AdFilter(getAssets());
        } catch (Exception error) {
            android.util.Log.e("GowoTV", "Could not load advertising rules", error);
            new AlertDialog.Builder(this).setMessage("Не удалось загрузить правила блокировки.")
                    .setPositiveButton("Закрыть", (dialog, button) -> finish())
                    .setOnCancelListener(dialog -> finish()).show();
            return;
        }

        root = new FrameLayout(this);
        root.setBackgroundColor(0xff131521);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        toolbar = new LinearLayout(this);
        toolbar.setPadding(dp(20), dp(8), dp(20), dp(8));
        layout.addView(toolbar);
        homeButton = addButton("Каталог", () -> web.loadUrl(HOME));
        addButton("Приглашение", this::openInviteDialog);
        addButton("Курсор", () -> {
            setPointer(true);
            Toast.makeText(this, "Стрелки перемещают курсор, OK нажимает, Назад выключает",
                    Toast.LENGTH_LONG).show();
        });

        FrameLayout content = new FrameLayout(this);
        layout.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
        web = new WebView(this);
        web.setId(R.id.web_view);
        web.setFocusable(true);
        web.setNextFocusUpId(homeButton.getId());
        content.addView(web, new FrameLayout.LayoutParams(-1, -1));
        cursor = new Cursor();
        cursor.setVisibility(View.GONE);
        content.addView(cursor, new FrameLayout.LayoutParams(-1, -1));

        root.addView(layout, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        configureWebView(filter);
        if (state == null || web.restoreState(state) == null) {
            web.loadUrl(HOME);
        }
        homeButton.requestFocus();
    }

    private Button addButton(String text, Runnable click) {
        Button button = new Button(this);
        button.setId(View.generateViewId());
        button.setText(text);
        button.setTextSize(17);
        button.setAllCaps(false);
        button.setNextFocusDownId(R.id.web_view);
        button.setOnClickListener(view -> click.run());
        button.setBackgroundResource(R.drawable.tv_button);
        button.setTextColor(new ColorStateList(
                new int[][] {{android.R.attr.state_focused}, {}},
                new int[] {0xff171125, Color.WHITE}));
        button.setPadding(dp(16), 0, dp(16), 0);
        LinearLayout.LayoutParams placement = new LinearLayout.LayoutParams(-2, dp(44));
        placement.setMarginEnd(dp(10));
        toolbar.addView(button, placement);
        return button;
    }

    private void configureWebView(AdFilter filter) {
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setSupportMultipleWindows(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);

        if (Build.VERSION.SDK_INT >= 24) {
            ServiceWorkerController workers = ServiceWorkerController.getInstance();
            workers.getServiceWorkerWebSettings().setAllowFileAccess(false);
            workers.getServiceWorkerWebSettings().setAllowContentAccess(false);
            workers.setServiceWorkerClient(new ServiceWorkerClient() {
                @Override public WebResourceResponse shouldInterceptRequest(WebResourceRequest request) {
                    return filter.intercept(request.getUrl());
                }
            });
        }
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return filter.intercept(request.getUrl());
            }

            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return request.isForMainFrame() && !allowedPage(request.getUrl());
            }

            @SuppressWarnings("deprecation")
            @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return !allowedPage(Uri.parse(url));
            }

            @Override public void onPageCommitVisible(WebView view, String url) {
                view.evaluateJavascript(filter.cosmeticScript(), null);
            }

            @Override public void onPageFinished(WebView view, String url) {
                view.evaluateJavascript(filter.cosmeticScript(), null);
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onShowCustomView(View view, CustomViewCallback callback) {
                if (video != null) {
                    callback.onCustomViewHidden();
                    return;
                }
                setPointer(false);
                video = view;
                videoCallback = callback;
                root.addView(video, new FrameLayout.LayoutParams(-1, -1));
                video.requestFocus();
                root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            }

            @Override public void onHideCustomView() {
                closeVideo();
            }
        });
    }

    private static boolean allowedPage(Uri url) {
        String host = url.getHost();
        return "https".equalsIgnoreCase(url.getScheme()) && host != null
                && !"accounts.google.com".equalsIgnoreCase(host);
    }

    private void openInviteDialog() {
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        field.setHint("https://gowo.io/…");
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Открыть приглашение")
                .setView(field)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Открыть", null)
                .create();
        dialog.setOnShowListener(ignored -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
                Uri invite = Uri.parse(field.getText().toString().trim());
                String host = invite.getHost() == null ? "" : invite.getHost().toLowerCase(Locale.ROOT);
                String path = invite.getPath();
                boolean gowo = host.equals("gowo.io") || host.equals("www.gowo.io")
                        || host.equals("gowo.tv") || host.equals("www.gowo.tv");
                if (!allowedPage(invite) || !gowo || invite.getEncodedUserInfo() != null
                        || !host.equalsIgnoreCase(invite.getEncodedAuthority())
                        || path == null || path.length() < 2) {
                    field.setError("Укажите HTTPS-ссылку на комнату Gowo");
                    field.requestFocus();
                    return;
                }
                web.loadUrl(invite.toString());
                dialog.dismiss();
                web.requestFocus();
            });
            field.requestFocus();
        });
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        dialog.show();
    }

    private void closeVideo() {
        if (video == null) {
            return;
        }
        root.removeView(video);
        video = null;
        root.setSystemUiVisibility(0);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        WebChromeClient.CustomViewCallback callback = videoCallback;
        videoCallback = null;
        callback.onCustomViewHidden();
        web.requestFocus();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (web == null || video != null) {
            return super.dispatchKeyEvent(event);
        }
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        int key = event.getKeyCode();
        if (key == KeyEvent.KEYCODE_MENU) {
            if (down) {
                setPointer(false);
                homeButton.requestFocus();
            }
            return true;
        }
        if (!pointerEnabled || keyboardVisible()) {
            return super.dispatchKeyEvent(event);
        }
        switch (key) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (down) {
                    cursor.move(key, event.getRepeatCount() > 0);
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_BUTTON_A:
                if (!down) {
                    cursor.tap();
                }
                return true;
            default:
                return super.dispatchKeyEvent(event);
        }
    }

    private boolean keyboardVisible() {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsets insets = root.getRootWindowInsets();
            return insets != null && insets.isVisible(WindowInsets.Type.ime());
        }
        Rect visible = new Rect();
        root.getWindowVisibleDisplayFrame(visible);
        return getWindow().getDecorView().getHeight() - visible.bottom > dp(100);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (video != null) {
            closeVideo();
        } else if (pointerEnabled) {
            setPointer(false);
            homeButton.requestFocus();
        } else if (web != null && web.canGoBack()) {
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }

    private void setPointer(boolean enabled) {
        pointerEnabled = enabled;
        cursor.setVisibility(enabled ? View.VISIBLE : View.GONE);
        if (enabled) {
            cursor.center();
            web.requestFocus();
        }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        if (web != null) {
            web.saveState(state);
        }
        super.onSaveInstanceState(state);
    }

    @Override protected void onPause() {
        if (web != null) {
            web.onPause();
        }
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        if (web != null) {
            web.onResume();
        }
    }

    @Override protected void onDestroy() {
        if (web != null) {
            closeVideo();
            ((FrameLayout) web.getParent()).removeView(web);
            web.destroy();
        }
        super.onDestroy();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private final class Cursor extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float x;
        private float y;

        Cursor() {
            super(MainActivity.this);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void center() {
            x = web.getWidth() / 2f;
            y = web.getHeight() / 2f;
            invalidate();
        }

        void move(int direction, boolean repeat) {
            int step = dp(repeat ? 40 : 18);
            int dx = direction == KeyEvent.KEYCODE_DPAD_LEFT ? -step
                    : direction == KeyEvent.KEYCODE_DPAD_RIGHT ? step : 0;
            int dy = direction == KeyEvent.KEYCODE_DPAD_UP ? -step
                    : direction == KeyEvent.KEYCODE_DPAD_DOWN ? step : 0;
            int edge = dp(12);
            float maxX = Math.max(edge, getWidth() - edge);
            float maxY = Math.max(edge, getHeight() - edge);
            float nextY = Math.max(edge, Math.min(maxY, y + dy));
            if (nextY == y && dy != 0) {
                web.scrollBy(0, dy * 2);
            }
            x = Math.max(edge, Math.min(maxX, x + dx));
            y = nextY;
            invalidate();
        }

        void tap() {
            long now = SystemClock.uptimeMillis();
            MotionEvent press = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0);
            MotionEvent release = MotionEvent.obtain(now, now, MotionEvent.ACTION_UP, x, y, 0);
            press.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            release.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            try {
                web.dispatchTouchEvent(press);
                web.dispatchTouchEvent(release);
            } finally {
                press.recycle();
                release.recycle();
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            paint.setColor(Color.BLACK);
            canvas.drawCircle(x, y, dp(9), paint);
            paint.setColor(Color.WHITE);
            canvas.drawCircle(x, y, dp(6), paint);
            paint.setColor(0xff652dd4);
            canvas.drawCircle(x, y, dp(3), paint);
        }
    }
}
