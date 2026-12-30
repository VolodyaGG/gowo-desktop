package io.github.volodyagg.gowotv;

import android.content.res.AssetManager;
import android.net.Uri;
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
import java.util.List;
import java.util.regex.Pattern;

final class AdFilter {
    private final List<Pattern> blocked = new ArrayList<>();
    private final String cosmeticScript;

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

    WebResourceResponse intercept(Uri url) {
        if (!blocks(url.toString())) return null;
        return new WebResourceResponse("text/plain", "UTF-8", 403, "Blocked",
                Collections.emptyMap(), new ByteArrayInputStream(new byte[0]));
    }

    String cosmeticScript() {
        return cosmeticScript;
    }
}
