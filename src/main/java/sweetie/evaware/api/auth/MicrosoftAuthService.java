package sweetie.evaware.api.auth;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.sun.net.httpserver.HttpServer;
import net.minecraft.util.Util;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

public class MicrosoftAuthService {
    private static final String CLIENT_ID = "54fd49e4-2103-4044-9603-2b028c814ec3";
    private static final String SCOPE = "XboxLive.signin offline_access";
    private static final String AUTH_URL = "https://login.microsoftonline.com/consumers/oauth2/v2.0/authorize";
    private static final String TOKEN_URL = "https://login.microsoftonline.com/consumers/oauth2/v2.0/token";
    private static final String XBL_URL = "https://user.auth.xboxlive.com/user/authenticate";
    private static final String XSTS_URL = "https://xsts.auth.xboxlive.com/xsts/authorize";
    private static final String MC_LOGIN_URL = "https://api.minecraftservices.com/authentication/login_with_xbox";
    private static final String MC_PROFILE_URL = "https://api.minecraftservices.com/minecraft/profile";

    private static final Gson GSON = new Gson();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private volatile HttpServer activeServer;
    private volatile CompletableFuture<String> activeCodeFuture;
    private final AtomicBoolean activeFlow = new AtomicBoolean(false);

    public boolean isAuthenticating() {
        return activeFlow.get();
    }

    public void cancel() {
        activeFlow.set(false);
        CompletableFuture<String> future = activeCodeFuture;
        if (future != null && !future.isDone()) {
            future.cancel(true);
        }
        stopServer();
    }

    public void authenticateWithBrowser(
            Consumer<String> onStatus,
            Consumer<AltAccount> onSuccess,
            Consumer<String> onError
    ) {
        if (!activeFlow.compareAndSet(false, true)) {
            onError.accept("Authentication already in progress");
            return;
        }

        CompletableFuture.runAsync(() -> {
            try {
                onStatus.accept("Starting local callback server...");
                HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
                activeServer = server;
                int port = server.getAddress().getPort();
                String redirectUri = "http://127.0.0.1:" + port + "/callback";

                CompletableFuture<String> codeFuture = new CompletableFuture<>();
                activeCodeFuture = codeFuture;

                server.createContext("/callback", exchange -> {
                    String query = exchange.getRequestURI().getRawQuery();
                    Map<String, String> params = parseQuery(query);
                    String body;
                    int statusCode = 200;

                    if (params.containsKey("code")) {
                        body = "<html><body style='background:#13111c;color:#e7d9ff;font-family:sans-serif;text-align:center;padding-top:60px'>"
                                + "<h2>Catalyst Authentication Complete</h2>"
                                + "<p>You can close this browser tab and return to Minecraft.</p></body></html>";
                        codeFuture.complete(params.get("code"));
                    } else {
                        String err = params.getOrDefault("error_description", params.getOrDefault("error", "Authorization cancelled"));
                        statusCode = 400;
                        body = "<html><body style='background:#13111c;color:#ff8080;font-family:sans-serif;text-align:center;padding-top:60px'>"
                                + "<h2>Authentication Failed</h2><p>" + escapeHtml(err) + "</p></body></html>";
                        codeFuture.completeExceptionally(new RuntimeException(err));
                    }

                    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().add("Content-Type", "text/html; charset=utf-8");
                    exchange.sendResponseHeaders(statusCode, bytes.length);
                    try (OutputStream os = exchange.getResponseBody()) {
                        os.write(bytes);
                    }
                });
                server.start();

                String authorizeUrl = AUTH_URL
                        + "?client_id=" + encode(CLIENT_ID)
                        + "&response_type=code"
                        + "&redirect_uri=" + encode(redirectUri)
                        + "&scope=" + encode(SCOPE)
                        + "&prompt=select_account";

                onStatus.accept("Complete login in browser...");
                Util.getOperatingSystem().open(authorizeUrl);

                String authCode = codeFuture.get();
                stopServer();

                if (!activeFlow.get()) {
                    onError.accept("Microsoft login cancelled");
                    return;
                }

                onStatus.accept("Exchanging Microsoft token...");
                JsonObject msTokens = exchangeAuthCode(authCode, redirectUri);
                String msAccessToken = msTokens.get("access_token").getAsString();
                String msRefreshToken = msTokens.has("refresh_token") ? msTokens.get("refresh_token").getAsString() : null;

                AltAccount account = completeMinecraftChain(msAccessToken, msRefreshToken, onStatus);
                onSuccess.accept(account);
            } catch (Exception e) {
                if (!activeFlow.get()) {
                    onError.accept("Microsoft login cancelled");
                } else {
                    String msg = e.getCause() != null ? e.getCause().getMessage() : e.getMessage();
                    onError.accept(msg != null && !msg.isBlank() ? msg : "Microsoft authentication failed");
                }
            } finally {
                stopServer();
                activeCodeFuture = null;
                activeFlow.set(false);
            }
        });
    }

    public AltAccount refreshMicrosoftAccount(AltAccount existing, Consumer<String> onStatus) throws Exception {
        if (existing.getRefreshToken() == null || existing.getRefreshToken().isBlank()) {
            throw new IllegalStateException("No refresh token stored for this account");
        }
        onStatus.accept("Refreshing Microsoft session...");
        String form = "client_id=" + encode(CLIENT_ID)
                + "&grant_type=refresh_token"
                + "&refresh_token=" + encode(existing.getRefreshToken())
                + "&scope=" + encode(SCOPE);
        JsonObject msTokens = postForm(TOKEN_URL, form);
        String msAccessToken = msTokens.get("access_token").getAsString();
        String newRefresh = msTokens.has("refresh_token") ? msTokens.get("refresh_token").getAsString() : existing.getRefreshToken();
        return completeMinecraftChain(msAccessToken, newRefresh, onStatus);
    }

    public AltAccount fetchProfileByToken(String minecraftAccessToken) throws Exception {
        String cleanToken = minecraftAccessToken == null ? "" : minecraftAccessToken.trim();
        if (cleanToken.isEmpty()) {
            throw new IllegalArgumentException("Token is empty");
        }
        JsonObject profile = getJson(MC_PROFILE_URL, "Bearer " + cleanToken);
        if (!profile.has("name") || !profile.has("id")) {
            String err = profile.has("errorMessage") ? profile.get("errorMessage").getAsString() : "Invalid Minecraft token";
            throw new IllegalStateException(err);
        }
        String username = profile.get("name").getAsString();
        UUID uuid = UUIDUtils.parseUuid(profile.get("id").getAsString());
        return AltAccount.token(username, uuid, cleanToken);
    }

    private AltAccount completeMinecraftChain(String msAccessToken, String msRefreshToken, Consumer<String> onStatus) throws Exception {
        onStatus.accept("Authenticating with Xbox Live...");
        JsonObject xblProps = new JsonObject();
        xblProps.addProperty("AuthMethod", "RPS");
        xblProps.addProperty("SiteName", "user.auth.xboxlive.com");
        xblProps.addProperty("RpsTicket", "d=" + msAccessToken);

        JsonObject xblBody = new JsonObject();
        xblBody.add("Properties", xblProps);
        xblBody.addProperty("RelyingParty", "http://auth.xboxlive.com");
        xblBody.addProperty("TokenType", "JWT");

        JsonObject xblRes = postJson(XBL_URL, xblBody);
        String xblToken = xblRes.get("Token").getAsString();
        String userHash = xblRes.getAsJsonObject("DisplayClaims")
                .getAsJsonArray("xui").get(0).getAsJsonObject()
                .get("uhs").getAsString();

        onStatus.accept("Authorizing XSTS...");
        JsonArray userTokens = new JsonArray();
        userTokens.add(xblToken);

        JsonObject xstsProps = new JsonObject();
        xstsProps.addProperty("SandboxId", "RETAIL");
        xstsProps.add("UserTokens", userTokens);

        JsonObject xstsBody = new JsonObject();
        xstsBody.add("Properties", xstsProps);
        xstsBody.addProperty("RelyingParty", "rp://api.minecraftservices.com/");
        xstsBody.addProperty("TokenType", "JWT");

        JsonObject xstsRes = postJson(XSTS_URL, xstsBody);
        if (xstsRes.has("XErr")) {
            long xErr = xstsRes.get("XErr").getAsLong();
            if (xErr == 2148916233L) throw new IllegalStateException("This Microsoft account has no Xbox profile");
            if (xErr == 2148916238L) throw new IllegalStateException("Child account requires family consent");
            throw new IllegalStateException("Xbox Live error: " + xErr);
        }
        String xstsToken = xstsRes.get("Token").getAsString();

        onStatus.accept("Logging in to Minecraft...");
        JsonObject mcBody = new JsonObject();
        mcBody.addProperty("identityToken", "XBL3.x=" + userHash + ";" + xstsToken);

        JsonObject mcRes = postJson(MC_LOGIN_URL, mcBody);
        if (!mcRes.has("access_token")) {
            String err = mcRes.has("errorMessage") ? mcRes.get("errorMessage").getAsString() : "Minecraft login failed";
            throw new IllegalStateException(err);
        }
        String mcToken = mcRes.get("access_token").getAsString();

        onStatus.accept("Fetching Minecraft profile...");
        JsonObject profile = getJson(MC_PROFILE_URL, "Bearer " + mcToken);
        if (!profile.has("name") || !profile.has("id")) {
            throw new IllegalStateException("Account does not own Minecraft Java Edition");
        }

        String username = profile.get("name").getAsString();
        UUID uuid = UUIDUtils.parseUuid(profile.get("id").getAsString());
        return AltAccount.microsoft(username, uuid, mcToken, msRefreshToken);
    }

    private JsonObject exchangeAuthCode(String code, String redirectUri) throws Exception {
        String form = "client_id=" + encode(CLIENT_ID)
                + "&grant_type=authorization_code"
                + "&code=" + encode(code)
                + "&redirect_uri=" + encode(redirectUri)
                + "&scope=" + encode(SCOPE);
        return postForm(TOKEN_URL, form);
    }

    private JsonObject postForm(String url, String formBody) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(formBody))
                .build();
        return sendAndParse(request);
    }

    private JsonObject postJson(String url, JsonObject payload) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(payload)))
                .build();
        return sendAndParse(request);
    }

    private JsonObject getJson(String url, String authorization) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", authorization)
                .header("Accept", "application/json")
                .GET()
                .build();
        return sendAndParse(request);
    }

    private JsonObject sendAndParse(HttpRequest request) throws IOException, InterruptedException {
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        String body = response.body() == null ? "" : response.body();
        JsonObject parsed = null;
        try {
            parsed = GSON.fromJson(body, JsonObject.class);
        } catch (Exception ignored) {
        }
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            if (parsed != null && parsed.has("XErr")) {
                return parsed;
            }
            String errMsg = parsed != null && parsed.has("error_description")
                    ? parsed.get("error_description").getAsString()
                    : (parsed != null && parsed.has("errorMessage")
                    ? parsed.get("errorMessage").getAsString()
                    : "HTTP " + response.statusCode());
            throw new IllegalStateException(errMsg);
        }
        return parsed != null ? parsed : new JsonObject();
    }

    private void stopServer() {
        HttpServer server = activeServer;
        activeServer = null;
        if (server != null) {
            try {
                server.stop(0);
            } catch (Exception ignored) {
            }
        }
    }

    private static Map<String, String> parseQuery(String query) {
        Map<String, String> result = new HashMap<>();
        if (query == null || query.isEmpty()) return result;
        for (String pair : query.split("&")) {
            int idx = pair.indexOf('=');
            if (idx > 0) {
                String k = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
                String v = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
                result.put(k, v);
            }
        }
        return result;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String escapeHtml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
