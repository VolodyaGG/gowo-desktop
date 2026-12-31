package io.github.volodyagg.gowotv;

import android.content.res.AssetManager;
import android.net.Uri;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

final class AdFilter {
    private final List<Pattern> blocked = new ArrayList<>();
    private final String cosmeticScript;
    private final Map<String, Integer> blockedRequests = new LinkedHashMap<>();

    AdFilter(AssetManager assets) throws IOException, JSONException {
        this(readAsset(assets, "gowo-blocklist.json"), readAsset(assets, "gowo-tv-cosmetic.js"));
    }

    AdFilter(String ruleJson, String scriptTemplate) throws JSONException {
        StringBuilder selectors = new StringBuilder();
        JSONArray rules = new JSONArray(ruleJson);
        for (int i = 0; i < rules.length(); i++) {
            JSONObject rule = rules.getJSONObject(i);
            JSONObject trigger = rule.getJSONObject("trigger");
            JSONObject action = rule.getJSONObject("action");
            String type = action.getString("type");
            if ("block".equals(type) && trigger.length() == 1) {
                blocked.add(Pattern.compile(trigger.getString("url-filter"), Pattern.CASE_INSENSITIVE));
            } else if ("css-display-none".equals(type) && ".*".equals(trigger.getString("url-filter"))
                    && "[\"*gowo.io\"]".equals(trigger.getJSONArray("if-domain").toString())) {
                if (selectors.length() != 0) selectors.append(", ");
                selectors.append(action.getString("selector"));
            } else {
                throw new JSONException("Unsupported shared filter rule: " + type);
            }
        }
        cosmeticScript = scriptTemplate.replace("__GOWO_SELECTOR__", JSONObject.quote(selectors.toString()));
    }

    private static String readAsset(AssetManager assets, String name) throws IOException {
        try (InputStream source = assets.open(name); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int length;
            while ((length = source.read(buffer)) != -1) {
                bytes.write(buffer, 0, length);
            }
            return new String(bytes.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    boolean blocks(String url) {
        for (Pattern pattern : blocked) {
            if (pattern.matcher(url).find()) return true;
        }
        return false;
    }

    WebResourceResponse intercept(WebResourceRequest request) {
        if (!blocks(request.getUrl().toString())) return null;
        recordBlockedRequest(request);
        return new WebResourceResponse("text/plain", "UTF-8", 403, "Blocked",
                Collections.emptyMap(), new ByteArrayInputStream(new byte[0]));
    }

    private synchronized void recordBlockedRequest(WebResourceRequest request) {
        Uri url = request.getUrl();
        String host = url.getHost();
        if (host == null) return;

        Map<String, String> headers = request.getRequestHeaders();
        String target = header(headers, "Sec-Fetch-Dest");
        String path = url.getPath() == null ? "" : url.getPath().toLowerCase(Locale.ROOT);
        String kind = "запрос";
        if ("video".equals(target) || path.endsWith(".mp4") || path.endsWith(".webm")
                || path.endsWith(".m4s") || path.endsWith(".m3u8") || path.endsWith(".mpd")) {
            kind = "видео";
        } else if ("script".equals(target) || path.endsWith(".js")) {
            kind = "скрипт";
        } else if (path.endsWith(".xml")) {
            kind = "XML";
        }

        String referer = header(headers, "Referer");
        String originHost = referer == null ? null : Uri.parse(referer).getHost();
        String label = host + " · " + kind + (originHost == null ? "" : " ← " + originHost);
        Integer count = blockedRequests.get(label);
        if (count != null || blockedRequests.size() < 8) {
            blockedRequests.put(label, count == null ? 1 : count + 1);
        }
    }

    private static String header(Map<String, String> headers, String name) {
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (name.equalsIgnoreCase(entry.getKey())) return entry.getValue();
        }
        return null;
    }

    synchronized Map<String, Integer> blockedRequests() {
        return new LinkedHashMap<>(blockedRequests);
    }

    synchronized void resetBlockedRequests() {
        blockedRequests.clear();
    }

    String cosmeticScript() {
        return cosmeticScript;
    }
}
