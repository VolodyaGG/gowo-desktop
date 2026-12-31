package io.github.volodyagg.gowotv;

import org.junit.BeforeClass;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class AdFilterTest {
    private static AdFilter filter;

    @BeforeClass
    public static void loadProductionAssets() throws Exception {
        filter = new AdFilter(
                asset("gowo.rules"),
                asset("gowo.cosmetics"));
    }

    @Test
    public void blocksKnownAdvertisingRequests() {
        assertBlocked(
                "https://s.adlook.tv/js/player.js",
                "https://yastatic.net/pcode/adfox/loader.js",
                "https://imasdk.googleapis.com/js/sdkloader/ima3.js",
                "https://securepubads.g.doubleclick.net/tag/js/gpt.js",
                "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js",
                "https://s.amazon-adsystem.com/aax2/apstag.js",
                "https://ads.pubmatic.com/AdServer/js/pwt.js",
                "https://u.openx.net/w/1.0/arj",
                "https://fastlane.rubiconproject.com/a/api/fastlane.json",
                "https://sync.rtbhouse.com/rtb-hash.js",
                "https://www.smartadserver.com/ac?siteid=123");
    }

    @Test
    public void preservesPlayerResourcesAndUnrelatedUrls() {
        assertAllowed(
                "https://gowo.io/api/rooms.json",
                "https://gowo.io/my-rooms",
                "https://gowo.io/youtube",
                "https://api.gowo.io/api/current",
                "https://api.gowo.io/api/auth/jwt",
                "https://storage.gowo.io/api/",
                "https://image.gowo.io/poster.png",
                "https://rutube.ru/api/play/options/fixture/",
                "https://graphicslab.io/sdk/v2/rendex-sdk.min.js",
                "https://river-3-329.kinescopecdn.net/680292810/embed-kp/301",
                "https://river-3-329.kinescopecdn.net/api/v1/ad-tags?domain=gowo.io",
                "https://river-3-329.kinescopecdn.net/api/v1/embed-kp/301",
                "https://r1.googlevideo.com/videoplayback?id=fixture",
                "https://cdn.example.test/videos/episode/playlist.m3u8",
                "https://cdn.example.test/videos/episode/segment.m4s",
                "https://yastatic.net/s3/home/main.js",
                "https://yastatic.net/pcodebackup/normal.js",
                "https://ads.pubmatic.com/static/unrelated.js",
                "https://www.smartadserver.com/account",
                "https://doubleclick.net.example.test/tag/js/gpt.js",
                "https://notadfox.ru/normal.js");
    }

    @Test
    public void composesCosmeticScriptWithSharedSelectors() {
        assertTrue(filter.cosmeticScript().contains("ins.adsbygoogle"));
        assertTrue(filter.cosmeticScript().contains("google_ads_iframe"));
        assertFalse(filter.cosmeticScript().contains("__GOWO_SELECTOR__"));
    }

    private static String asset(String property) throws Exception {
        return new String(Files.readAllBytes(Path.of(System.getProperty(property))), StandardCharsets.UTF_8);
    }

    private static void assertBlocked(String... urls) {
        for (String url : urls) assertTrue(url, filter.blocks(url));
    }

    private static void assertAllowed(String... urls) {
        for (String url : urls) assertFalse(url, filter.blocks(url));
    }
}
