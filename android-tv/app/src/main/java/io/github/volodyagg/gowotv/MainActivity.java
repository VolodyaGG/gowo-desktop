package io.github.volodyagg.gowotv;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.InputType;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.webkit.ConsoleMessage;
import android.webkit.CookieManager;
import android.webkit.ServiceWorkerClient;
import android.webkit.ServiceWorkerController;
import android.webkit.SslErrorHandler;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public final class MainActivity extends Activity {
    private static final String HOME = "https://gowo.io/";
    private static final String IMAGE_CHECK = """
            (() => {
              if (location.protocol !== "https:" ||
                  !/(^|[.])gowo[.](io|tv)$/i.test(location.hostname)) return null;
              const result = { loaded: 0, pending: 0, failed: 0, hosts: [] };
              for (const img of document.images) {
                const rect = img.getBoundingClientRect();
                if (rect.width <= 0 || rect.height <= 0 || rect.right <= 0 || rect.bottom <= 0 ||
                    rect.left >= innerWidth || rect.top >= innerHeight) continue;
                if (getComputedStyle(img).visibility !== "visible") continue;
                const source = img.currentSrc || img.getAttribute("src");
                if (!source) {
                  if (img.hasAttribute("srcset")) result.pending++;
                  continue;
                }
                let url;
                try { url = new URL(source, location.href); }
                catch { continue; }
                if (url.protocol !== "https:" && url.protocol !== "http:") continue;
                if (!img.complete) result.pending++;
                else if (img.naturalWidth > 0) result.loaded++;
                else {
                  result.failed++;
                  if (result.hosts.length < 4 && !result.hosts.includes(url.hostname)) {
                    result.hosts.push(url.hostname);
                  }
                }
              }
              return result;
            })()
            """;

    private FrameLayout root;
    private LinearLayout toolbar;
    private WebView web;
    private ImageButton homeButton;
    private Button cursorButton;
    private Cursor cursor;
    private View video;
    private WebChromeClient.CustomViewCallback videoCallback;
    private boolean pointerEnabled;
    private volatile boolean blockAds = true;
    private int consoleErrorCount;
    private final Map<String, String> loadIssues = new LinkedHashMap<>();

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
        addToolbar(layout, filter);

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

    private void addToolbar(LinearLayout layout, AdFilter filter) {
        toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(14), 0, dp(14), 0);
        toolbar.setBackgroundColor(0xff17131f);
        layout.addView(toolbar, new LinearLayout.LayoutParams(-1, dp(48)));

        homeButton = new ImageButton(this);
        homeButton.setContentDescription("Каталог Gowo");
        homeButton.setImageResource(R.drawable.tv_icon);
        homeButton.setScaleType(ImageView.ScaleType.FIT_CENTER);
        homeButton.setPadding(dp(5), dp(5), dp(5), dp(5));
        addToolbarAction(homeButton, dp(39), () -> web.loadUrl(HOME));

        Button sections = addToolbarButton("Разделы", R.drawable.ic_tv_sections, () -> openSections(filter));
        toolbar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));

        Button invite = addToolbarButton("Приглашение", R.drawable.ic_tv_invite, this::openInviteDialog);
        cursorButton = addToolbarButton("Курсор", R.drawable.ic_tv_cursor, () -> {
            setPointer(!pointerEnabled);
            if (pointerEnabled) {
                Toast.makeText(this, "Стрелки перемещают курсор, OK нажимает, Назад выключает",
                        Toast.LENGTH_LONG).show();
            } else {
                cursorButton.requestFocus();
            }
        });

        connectFocus(homeButton, sections);
        connectFocus(sections, invite);
        connectFocus(invite, cursorButton);

        View divider = new View(this);
        divider.setBackgroundColor(0xff30263c);
        layout.addView(divider, new LinearLayout.LayoutParams(-1, 1));
    }

    private Button addToolbarButton(String label, int icon, Runnable click) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(15);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setLetterSpacing(0);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setAllCaps(false);
        button.setGravity(Gravity.CENTER);
        button.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0);
        button.setCompoundDrawablePadding(dp(7));
        button.setTextColor(getColorStateList(R.color.tv_action_text));
        button.setCompoundDrawableTintList(getColorStateList(R.color.tv_action_text));
        button.setPadding(dp(12), 0, dp(12), 0);
        addToolbarAction(button, -2, click);
        return button;
    }

    private void addToolbarAction(View action, int width, Runnable click) {
        action.setId(View.generateViewId());
        action.setNextFocusDownId(R.id.web_view);
        action.setOnClickListener(view -> click.run());
        action.setStateListAnimator(null);
        action.setBackgroundResource(R.drawable.tv_button);
        LinearLayout.LayoutParams placement = new LinearLayout.LayoutParams(width, dp(38));
        placement.setMarginEnd(dp(4));
        toolbar.addView(action, placement);
    }

    private static void connectFocus(View left, View right) {
        left.setNextFocusRightId(right.getId());
        right.setNextFocusLeftId(left.getId());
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
                    return blockAds ? filter.intercept(request) : null;
                }
            });
        }
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return blockAds ? filter.intercept(request) : null;
            }

            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return request.isForMainFrame() && !allowedPage(request.getUrl());
            }

            @SuppressWarnings("deprecation")
            @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return !allowedPage(Uri.parse(url));
            }

            @Override public void onPageStarted(WebView view, String url, Bitmap favicon) {
                loadIssues.clear();
                filter.resetBlockedRequests();
                consoleErrorCount = 0;
            }

            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                recordLoadIssue(filter, request.getUrl(), "сеть " + error.getErrorCode());
            }

            @Override public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse error) {
                recordLoadIssue(filter, request.getUrl(), "HTTP " + error.getStatusCode());
            }

            @Override public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                recordLoadIssue(filter, Uri.parse(error.getUrl()), "TLS " + error.getPrimaryError());
                handler.cancel();
            }

            @Override public void onPageCommitVisible(WebView view, String url) {
                if (blockAds) view.evaluateJavascript(filter.cosmeticScript(), null);
            }

            @Override public void onPageFinished(WebView view, String url) {
                if (blockAds) view.evaluateJavascript(filter.cosmeticScript(), null);
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onConsoleMessage(ConsoleMessage message) {
                if (message.messageLevel() == ConsoleMessage.MessageLevel.ERROR) consoleErrorCount++;
                return true;
            }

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

    private void openSections(AdFilter filter) {
        String[] sections = {"Комнаты", "Мои комнаты", "YouTube", "VK Видео", "Rutube", "Проверка загрузки"};
        String[] paths = {"orooms", "my-rooms", "youtube", "vk", "rutube"};
        new AlertDialog.Builder(this)
                .setTitle("Разделы Gowo")
                .setItems(sections, (dialog, selection) -> {
                    if (selection < paths.length) {
                        web.loadUrl(HOME + paths[selection]);
                    } else {
                        showLoadIssues(filter);
                    }
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private void recordLoadIssue(AdFilter filter, Uri url, String status) {
        String host = url.getHost();
        if (host == null || (blockAds && filter.blocks(url.toString()))) return;
        if (loadIssues.size() < 8 || loadIssues.containsKey(host)) {
            loadIssues.put(host, status);
        }
    }

    private void showLoadIssues(AdFilter filter) {
        StringBuilder message = new StringBuilder("Блокировка рекламы: ")
                .append(blockAds ? "включена" : "выключена");
        if (Build.VERSION.SDK_INT >= 26) {
            android.content.pm.PackageInfo packageInfo = WebView.getCurrentWebViewPackage();
            if (packageInfo != null) message.append("\nWebView: ").append(packageInfo.versionName);
        }
        if (consoleErrorCount > 0) message.append("\nОшибок в консоли страницы: ").append(consoleErrorCount);
        if (loadIssues.isEmpty()) {
            message.append("\n\nWebView пока не сообщил об ошибках загрузки.");
        } else {
            message.append("\n\nОшибки на текущей странице:");
            for (Map.Entry<String, String> issue : loadIssues.entrySet()) {
                message.append("\n").append(issue.getKey()).append(" — ").append(issue.getValue());
            }
        }
        Map<String, Integer> blocked = filter.blockedRequests();
        if (!blocked.isEmpty()) {
            message.append("\n\nЗапросы, остановленные фильтром:");
            for (Map.Entry<String, Integer> entry : blocked.entrySet()) {
                message.append("\n").append(entry.getKey()).append(" — ").append(entry.getValue());
            }
        }
        AlertDialog diagnosticsDialog = new AlertDialog.Builder(this)
                .setTitle("Проверка загрузки")
                .setMessage(message.toString())
                .setPositiveButton("Обновить", (dialog, button) -> web.reload())
                .setNeutralButton(blockAds ? "Без блокировки" : "Включить блокировку", (dialog, button) -> {
                    blockAds = !blockAds;
                    web.reload();
                })
                .setNegativeButton("Закрыть", null)
                .show();
        web.evaluateJavascript(IMAGE_CHECK, value -> showImageIssues(diagnosticsDialog, message.toString(), value));
    }

    private static void showImageIssues(AlertDialog dialog, String message, String json) {
        if (!dialog.isShowing() || json == null || json.equals("null")) return;
        try {
            JSONObject result = new JSONObject(json);
            StringBuilder updated = new StringBuilder(message)
                    .append("\n\nКартинки в видимой области: ")
                    .append(result.getInt("loaded")).append(" загружено, ")
                    .append(result.getInt("pending")).append(" ожидает, ")
                    .append(result.getInt("failed")).append(" с ошибкой");
            JSONArray hosts = result.getJSONArray("hosts");
            for (int i = 0; i < hosts.length(); i++) updated.append("\n").append(hosts.getString(i));
            dialog.setMessage(updated.toString());
        } catch (JSONException ignored) {
            // The diagnostics dialog can still show the native loading results.
        }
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
        if (!pointerEnabled && down && key == KeyEvent.KEYCODE_DPAD_DOWN && toolbar.hasFocus()) {
            setPointer(true);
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
        cursorButton.setSelected(enabled);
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
