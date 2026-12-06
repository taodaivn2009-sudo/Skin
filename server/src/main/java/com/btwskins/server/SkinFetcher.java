package com.btwskins.server;

import com.btwskins.common.PngValidator;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URI;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;

/**
 * Server-side HTTP/HTTPS skin proxy & validator.
 * Fetches skins from Mojang API, Ely.by, LittleSkin, or direct URLs,
 * follows 301/302/303/307/308 redirects safely with SSRF checks,
 * and validates every PNG (magic bytes, 64x32 or 64x64, <= maxPngBytes).
 */
public class SkinFetcher {

    private static final int MAX_JSON_BYTES = 128 * 1024;

    public FetchResult fetchByName(String skinName, ServerConfig config) {
        String lastError = "Khong tim thay skin cho tai khoan '" + skinName + "'.";
        for (String provider : config.providerOrder) {
            try {
                FetchResult result = null;
                if ("mojang".equalsIgnoreCase(provider)) {
                    result = fetchFromMojang(skinName, config);
                } else if ("elyby".equalsIgnoreCase(provider)) {
                    result = fetchFromElyBy(skinName, config);
                } else if ("littleskin".equalsIgnoreCase(provider)) {
                    result = fetchFromLittleSkin(skinName, config);
                }
                if (result != null && result.isSuccess()) {
                    return result;
                }
                if (result != null && result.errorMessage != null) {
                    lastError = result.errorMessage;
                }
            } catch (Exception e) {
                lastError = "Loi nguon " + provider + ": " + e.getMessage();
            }
        }
        return FetchResult.notFound(lastError);
    }

    public FetchResult fetchByDirectUrl(String urlString, ServerConfig config) {
        if (!config.allowUrlSkins) {
            return FetchResult.error("Tinh nang /skin url da bi tat trong config server.");
        }
        try {
            byte[] raw = httpGet(urlString, config, config.maxPngBytes, true);
            if (raw == null) {
                return FetchResult.notFound("Khong tai duoc anh tu URL da nhap (HTTP 404).");
            }
            PngValidator.ValidatedPng validated = PngValidator.validate(raw, config.maxPngBytes);
            return FetchResult.success("url", validated);
        } catch (IllegalArgumentException e) {
            return FetchResult.error(e.getMessage());
        } catch (Exception e) {
            return FetchResult.error("Khong the tai skin tu URL: " + e.getMessage());
        }
    }

    private FetchResult fetchFromMojang(String username, ServerConfig config) throws IOException {
        String encoded = URLEncoder.encode(username, "UTF-8");
        String profileUrl = config.mojangProfileUrl.replace("{username}", encoded);
        byte[] profileBytes = httpGet(profileUrl, config, MAX_JSON_BYTES, false);
        if (profileBytes == null || profileBytes.length == 0) {
            return FetchResult.notFound("Mojang: khong tim thay " + username);
        }

        // Gson 2.2.2 compatible parsing
        JsonElement profileRoot = new JsonParser().parse(new String(profileBytes, StandardCharsets.UTF_8));
        if (!profileRoot.isJsonObject()) {
            return FetchResult.notFound("Mojang: phan hoi profile khong hop le.");
        }
        JsonObject profileObj = profileRoot.getAsJsonObject();
        if (!profileObj.has("id") || profileObj.get("id").isJsonNull()) {
            return FetchResult.notFound("Mojang: khong co UUID cho " + username);
        }

        String uuid = profileObj.get("id").getAsString();
        String sessionUrl = config.mojangSessionUrl.replace("{uuid}", URLEncoder.encode(uuid, "UTF-8"));
        byte[] sessionBytes = httpGet(sessionUrl, config, MAX_JSON_BYTES, false);
        if (sessionBytes == null || sessionBytes.length == 0) {
            return FetchResult.notFound("Mojang: khong lay duoc session profile.");
        }

        JsonElement sessionRoot = new JsonParser().parse(new String(sessionBytes, StandardCharsets.UTF_8));
        if (!sessionRoot.isJsonObject()) {
            return FetchResult.notFound("Mojang: session JSON khong hop le.");
        }
        JsonObject sessionObj = sessionRoot.getAsJsonObject();
        if (!sessionObj.has("properties") || !sessionObj.get("properties").isJsonArray()) {
            return FetchResult.notFound("Mojang: khong co truong properties.");
        }

        String texturesB64 = null;
        JsonArray props = sessionObj.getAsJsonArray("properties");
        for (int i = 0; i < props.size(); i++) {
            JsonElement el = props.get(i);
            if (el.isJsonObject()) {
                JsonObject prop = el.getAsJsonObject();
                if (prop.has("name") && "textures".equals(prop.get("name").getAsString()) && prop.has("value")) {
                    texturesB64 = prop.get("value").getAsString();
                    break;
                }
            }
        }
        if (texturesB64 == null || texturesB64.isEmpty()) {
            return FetchResult.notFound("Mojang: nguoi choi chua co texture skin.");
        }

        String decodedJson = new String(Base64.getDecoder().decode(texturesB64), StandardCharsets.UTF_8);
        JsonObject texRoot = new JsonParser().parse(decodedJson).getAsJsonObject();
        if (!texRoot.has("textures") || !texRoot.get("textures").isJsonObject()) {
            return FetchResult.notFound("Mojang: khong co muc textures.");
        }
        JsonObject textures = texRoot.getAsJsonObject("textures");
        if (!textures.has("SKIN") || !textures.get("SKIN").isJsonObject()) {
            return FetchResult.notFound("Mojang: tai khoan dung skin mac dinh.");
        }
        JsonObject skinObj = textures.getAsJsonObject("SKIN");
        if (!skinObj.has("url")) {
            return FetchResult.notFound("Mojang: thieu URL skin.");
        }

        String skinUrl = skinObj.get("url").getAsString();
        byte[] pngBytes = httpGet(skinUrl, config, config.maxPngBytes, false);
        if (pngBytes == null) {
            return FetchResult.notFound("Mojang: khong tai duoc anh skin.");
        }
        PngValidator.ValidatedPng validated = PngValidator.validate(pngBytes, config.maxPngBytes);
        return FetchResult.success("mojang", validated);
    }

    private FetchResult fetchFromElyBy(String username, ServerConfig config) throws IOException {
        String encoded = URLEncoder.encode(username, "UTF-8");
        String skinUrl = config.elyBySkinUrl.replace("{username}", encoded);
        byte[] pngBytes = httpGet(skinUrl, config, config.maxPngBytes, false);
        if (pngBytes == null) {
            return FetchResult.notFound("Ely.by: khong tim thay " + username);
        }
        PngValidator.ValidatedPng validated = PngValidator.validate(pngBytes, config.maxPngBytes);
        return FetchResult.success("elyby", validated);
    }

    private FetchResult fetchFromLittleSkin(String username, ServerConfig config) throws IOException {
        String encoded = URLEncoder.encode(username, "UTF-8");
        String profileUrl = config.littleSkinRootUrl + encoded + ".json";
        byte[] profileBytes = httpGet(profileUrl, config, MAX_JSON_BYTES, false);
        if (profileBytes == null || profileBytes.length == 0) {
            return FetchResult.notFound("LittleSkin: khong tim thay " + username);
        }

        JsonElement root = new JsonParser().parse(new String(profileBytes, StandardCharsets.UTF_8));
        if (!root.isJsonObject()) {
            return FetchResult.notFound("LittleSkin: JSON khong hop le.");
        }
        JsonObject obj = root.getAsJsonObject();
        if (!obj.has("skins") || !obj.get("skins").isJsonObject()) {
            return FetchResult.notFound("LittleSkin: khong co muc skins.");
        }
        JsonObject skins = obj.getAsJsonObject("skins");
        String textureHash = null;
        if (skins.has("default") && !skins.get("default").isJsonNull()) {
            textureHash = skins.get("default").getAsString();
        } else if (skins.has("slim") && !skins.get("slim").isJsonNull()) {
            textureHash = skins.get("slim").getAsString();
        }
        if (textureHash == null || textureHash.trim().isEmpty()) {
            return FetchResult.notFound("LittleSkin: tai khoan chua gan skin.");
        }

        String textureUrl = config.littleSkinRootUrl + "textures/" + URLEncoder.encode(textureHash.trim(), "UTF-8");
        byte[] pngBytes = httpGet(textureUrl, config, config.maxPngBytes, false);
        if (pngBytes == null) {
            return FetchResult.notFound("LittleSkin: khong tai duoc texture.");
        }
        PngValidator.ValidatedPng validated = PngValidator.validate(pngBytes, config.maxPngBytes);
        return FetchResult.success("littleskin", validated);
    }

    /**
     * Executes an HTTP/HTTPS GET with explicit timeouts, User-Agent, bounded response streaming,
     * automatic 301/302/303/307/308 redirect following, and SSRF + domain whitelist/blacklist checks.
     */
    private byte[] httpGet(String initialUrl, ServerConfig config, int maxBytes, boolean enforceUrlPolicy)
            throws IOException {
        String currentUrl = initialUrl;
        for (int redirectCount = 0; redirectCount <= config.maxRedirects; redirectCount++) {
            URI uri;
            try {
                uri = URI.create(currentUrl.trim());
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("URL khong hop le: " + currentUrl);
            }

            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if (!"http".equals(scheme) && !"https".equals(scheme)) {
                throw new IllegalArgumentException("Chi ho tro giao thuc HTTP hoac HTTPS.");
            }

            String host = uri.getHost();
            if (host == null || host.isEmpty()) {
                throw new IllegalArgumentException("URL thieu ten mien hop le.");
            }

            if (enforceUrlPolicy) {
                if (!config.isHostAllowedForUrlCommand(host)) {
                    throw new IllegalArgumentException("Ten mien '" + host + "' khong duoc phep trong cau hinh server.");
                }
                assertPublicHost(host);
            }

            HttpURLConnection conn = (HttpURLConnection) new URL(currentUrl).openConnection();
            conn.setRequestMethod("GET");
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(config.httpConnectTimeoutMs);
            conn.setReadTimeout(config.httpReadTimeoutMs);
            conn.setRequestProperty("User-Agent", config.userAgent);
            conn.setRequestProperty("Accept", "image/png, application/json;q=0.9, */*;q=0.5");

            int status;
            try {
                status = conn.getResponseCode();
            } catch (IOException e) {
                conn.disconnect();
                throw e;
            }

            if (status == HttpURLConnection.HTTP_MOVED_PERM
                    || status == HttpURLConnection.HTTP_MOVED_TEMP
                    || status == HttpURLConnection.HTTP_SEE_OTHER
                    || status == 307
                    || status == 308) {
                String location = conn.getHeaderField("Location");
                conn.disconnect();
                if (location == null || location.trim().isEmpty()) {
                    throw new IOException("Redirect thieu header Location.");
                }
                currentUrl = uri.resolve(location.trim()).toString();
                continue;
            }

            if (status == HttpURLConnection.HTTP_NOT_FOUND || status == HttpURLConnection.HTTP_NO_CONTENT) {
                conn.disconnect();
                return null;
            }

            if (status < 200 || status >= 300) {
                conn.disconnect();
                throw new IOException("HTTP " + status);
            }

            int contentLength = conn.getContentLength();
            if (contentLength > maxBytes) {
                conn.disconnect();
                throw new IllegalArgumentException(
                        "Dung luong phan hoi vuot gioi han (" + contentLength + " > " + maxBytes + " bytes)."
                );
            }

            try (InputStream is = conn.getInputStream();
                 ByteArrayOutputStream baos = new ByteArrayOutputStream(Math.min(maxBytes, 8192))) {
                byte[] buffer = new byte[4096];
                int total = 0;
                int read;
                while ((read = is.read(buffer)) != -1) {
                    total += read;
                    if (total > maxBytes) {
                        throw new IllegalArgumentException(
                                "Dung luong anh vuot qua gioi han " + maxBytes + " bytes."
                        );
                    }
                    baos.write(buffer, 0, read);
                }
                return baos.toByteArray();
            } finally {
                conn.disconnect();
            }
        }
        throw new IOException("Qua nhieu lan chuyen huong (redirect > " + config.maxRedirects + ").");
    }

    /**
     * Prevents SSRF attacks via /skin url by blocking loopback, link-local, and private network IPs.
     */
    private static void assertPublicHost(String host) throws IOException {
        InetAddress[] addresses = InetAddress.getAllByName(host);
        for (InetAddress addr : addresses) {
            if (addr.isAnyLocalAddress()
                    || addr.isLoopbackAddress()
                    || addr.isLinkLocalAddress()
                    || addr.isSiteLocalAddress()
                    || addr.isMulticastAddress()) {
                throw new IllegalArgumentException("Khong duoc phep truy cap dia chi mang noi bo: " + host);
            }
        }
    }

    public static final class FetchResult {
        public final boolean success;
        public final boolean notFound;
        public final String source;
        public final PngValidator.ValidatedPng png;
        public final String errorMessage;

        private FetchResult(boolean success, boolean notFound, String source,
                            PngValidator.ValidatedPng png, String errorMessage) {
            this.success = success;
            this.notFound = notFound;
            this.source = source;
            this.png = png;
            this.errorMessage = errorMessage;
        }

        public static FetchResult success(String source, PngValidator.ValidatedPng png) {
            return new FetchResult(true, false, source, png, null);
        }

        public static FetchResult notFound(String message) {
            return new FetchResult(false, true, null, null, message);
        }

        public static FetchResult error(String message) {
            return new FetchResult(false, false, null, null, message);
        }

        public boolean isSuccess() {
            return success && png != null;
        }
    }
}
