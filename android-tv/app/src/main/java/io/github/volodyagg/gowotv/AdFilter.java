package io.github.volodyagg.gowotv;

import android.content.res.AssetManager;
import android.net.Uri;
import android.text.TextUtils;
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
import java.util.List;
import java.util.Collections;
import java.util.regex.Pattern;

final class AdFilter {
    private final List<Pattern> blocked = new ArrayList<>();
    private final List<String> selectors = new ArrayList<>();

    AdFilter(AssetManager assets) throws IOException, JSONException {
        try (InputStream source = assets.open("gowo-blocklist.json");
             ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int length;
            while ((length = source.read(buffer)) != -1) {
                bytes.write(buffer, 0, length);
            }
            JSONArray rules = new JSONArray(new String(bytes.toByteArray(), StandardCharsets.UTF_8));
            for (int i = 0; i < rules.length(); i++) {
                JSONObject rule = rules.getJSONObject(i);
                JSONObject trigger = rule.getJSONObject("trigger");
                JSONObject action = rule.getJSONObject("action");
                String type = action.getString("type");
                if ("block".equals(type) && trigger.length() == 1) {
                    blocked.add(Pattern.compile(trigger.getString("url-filter"), Pattern.CASE_INSENSITIVE));
                } else if ("css-display-none".equals(type) && ".*".equals(trigger.getString("url-filter"))
                        && "[\"*gowo.io\"]".equals(trigger.getJSONArray("if-domain").toString())) {
                    selectors.add(action.getString("selector"));
                } else {
                    throw new JSONException("Unsupported shared filter rule: " + type);
                }
            }
        }
    }

    WebResourceResponse intercept(Uri url) {
        String address = url.toString();
        for (Pattern pattern : blocked) {
            if (pattern.matcher(address).find()) {
                return new WebResourceResponse("text/plain", "UTF-8", 403, "Blocked",
                        Collections.emptyMap(), new ByteArrayInputStream(new byte[0]));
            }
        }
        return null;
    }

    String cosmeticScript() {
        String css = TextUtils.join(", ", selectors) + "{display:none!important}";
        return "(()=>{const h=location.hostname;if(h==='gowo.io'||h.endsWith('.gowo.io')){"
                + "if(document.getElementById('gowo-tv-ad-filter'))return;"
                + "const s=document.createElement('style');s.id='gowo-tv-ad-filter';s.textContent="
                + JSONObject.quote(css) + ";(document.head||document.documentElement).append(s)}})()";
    }
}
