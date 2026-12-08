package sweetie.evaware.api.utils.media;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import sweetie.evaware.api.utils.render.pipeline.EvaTextures;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Live Windows Media (GSMTC) integration for Browsers (Chrome, Edge, Opera, Yandex),
 * Spotify, Yandex Music, and desktop players + synced/plain lyrics via lrclib.net.
 */
public final class MediaService {
    public record LyricLine(long timeMs, String text) {}
    public record LyricWindow(String prev, String current, String next, float lineProgress, boolean synced) {}

    private static final MediaService INSTANCE = new MediaService();
    private static final Identifier COVER_ID = Identifier.of(sweetie.evaware.api.system.backend.ClientInfo.MOD_ID, "dynamic/media_cover");
    private static final Pattern LRC_LINE = Pattern.compile("^((?:\\[\\d{1,3}:\\d{2}(?:[.:]\\d{1,3})?])+)(.*)$");
    private static final Pattern LRC_TAG = Pattern.compile("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?]");

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private volatile boolean started = false;

    // Live Windows GSMTC snapshot
    private volatile boolean winHasSession = false;
    private volatile boolean winPlaying = false;
    private volatile String winTitle = "";
    private volatile String winArtist = "";
    private volatile String winAppId = "";
    private volatile long winDurationMs = 0L;
    private volatile long winSyncedPosMs = 0L;
    private volatile long winSyncTimestampMs = 0L;

    // Album cover state
    private volatile String lastCoverKey = "";
    private volatile byte[] pendingCoverPng = null;
    private volatile boolean coverReady = false;
    private volatile int coverWidth = 0;
    private volatile int coverHeight = 0;
    private NativeImageBackedTexture coverTexture;

    // Lyrics state
    private volatile String currentLyricsKey = "";
    private volatile List<LyricLine> currentLyrics = List.of();
    private volatile boolean lyricsSynced = false;
    private volatile boolean lyricsLoading = false;

    private final float[] spectrum = new float[16];

    private MediaService() {}

    public static MediaService getInstance() {
        return INSTANCE;
    }

    public synchronized void start() {
        if (started) return;
        started = true;
        Thread worker = new Thread(this::runGsmtcBridge, "Catalyst-GSMTC");
        worker.setDaemon(true);
        worker.start();
    }

    public boolean hasMedia() {
        return winHasSession && !winTitle.isBlank();
    }

    public boolean isPlaying() {
        return winHasSession && winPlaying;
    }

    public String getTitle() {
        return winTitle.isBlank() ? "Nothing playing" : winTitle;
    }

    public String getArtist() {
        return winArtist.isBlank() ? formatSourceApp(winAppId) : winArtist;
    }

    public long getDurationMs() {
        return Math.max(0L, winDurationMs);
    }

    public long getPositionMs() {
        if (!winHasSession) return 0L;
        long pos = winSyncedPosMs;
        if (winPlaying && winSyncTimestampMs > 0L) {
            pos += Math.max(0L, System.currentTimeMillis() - winSyncTimestampMs);
        }
        return winDurationMs > 0L ? Math.min(pos, winDurationMs) : pos;
    }

    public float getProgress() {
        if (winDurationMs <= 0L) return 0f;
        return Math.max(0f, Math.min(1f, getPositionMs() / (float) winDurationMs));
    }

    public float getBeatPulse() {
        if (!isPlaying()) return 0f;
        double t = (System.currentTimeMillis() % 450L) / 450.0;
        return (float) Math.pow(1.0 - t, 2.2) * 0.65f;
    }

    public float[] getSpectrum() {
        long now = System.currentTimeMillis();
        for (int i = 0; i < spectrum.length; i++) {
            float target = isPlaying()
                    ? (float) (0.18 + 0.68 * Math.abs(Math.sin(now * 0.0052 + i * 0.65) * Math.cos(now * 0.0029 + i * 0.43)))
                    : 0.06f;
            spectrum[i] = spectrum[i] * 0.72f + target * 0.28f;
        }
        return spectrum;
    }

    public GpuTextureView getCoverTextureView() {
        byte[] png = pendingCoverPng;
        if (png != null) {
            pendingCoverPng = null;
            uploadCoverOnRenderThread(png);
        }
        if (!coverReady || coverTexture == null) return null;
        return EvaTextures.view(COVER_ID);
    }

    public float getCoverAspect() {
        return (coverWidth > 0 && coverHeight > 0) ? (coverWidth / (float) coverHeight) : 1f;
    }

    private void uploadCoverOnRenderThread(byte[] pngBytes) {
        try {
            NativeImage img = NativeImage.read(pngBytes);
            coverWidth = img.getWidth();
            coverHeight = img.getHeight();
            MinecraftClient mc = MinecraftClient.getInstance();
            if (coverTexture != null) {
                coverTexture.close();
            }
            coverTexture = new NativeImageBackedTexture(() -> "catalyst_media_cover", img);
            mc.getTextureManager().registerTexture(COVER_ID, coverTexture);
            coverReady = true;
        } catch (Throwable ignored) {
            coverReady = false;
        }
    }

    public void togglePlayback() {
        sendMediaAction("TryTogglePlayPauseAsync");
    }

    public void nextTrack() {
        sendMediaAction("TrySkipNextAsync");
    }

    public void previousTrack() {
        sendMediaAction("TrySkipPreviousAsync");
    }

    public LyricWindow getCurrentLyricWindow() {
        if (!hasMedia()) {
            return new LyricWindow("", "", "", 0f, false);
        }
        refreshLyricsIfNeeded();
        if (currentLyrics.isEmpty()) {
            return new LyricWindow("", "", "", 0f, false);
        }
        return resolveLyricWindow(currentLyrics, getPositionMs(), lyricsSynced);
    }

    private LyricWindow resolveLyricWindow(List<LyricLine> lines, long posMs, boolean synced) {
        if (lines.isEmpty()) return new LyricWindow("", "", "", 0f, false);
        if (!synced) {
            long dur = winDurationMs > 1000L ? winDurationMs : (lines.size() * 3400L);
            long effectivePos = winDurationMs > 1000L ? posMs : (posMs > 0L ? posMs : System.currentTimeMillis());
            double normalized = Math.max(0.0, (effectivePos % Math.max(1L, dur)) / (double) dur);
            int idx = Math.max(0, Math.min(lines.size() - 1, (int) (normalized * lines.size())));
            float lineProg = (float) ((normalized * lines.size()) - idx);
            String prev = idx > 0 ? lines.get(idx - 1).text() : "";
            String cur = lines.get(idx).text();
            String next = idx + 1 < lines.size() ? lines.get(idx + 1).text() : "";
            return new LyricWindow(prev, cur, next, Math.max(0f, Math.min(1f, lineProg)), false);
        }

        int activeIdx = 0;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).timeMs() <= posMs + 120L) {
                activeIdx = i;
            } else {
                break;
            }
        }
        String prev = activeIdx > 0 ? lines.get(activeIdx - 1).text() : "";
        String cur = lines.get(activeIdx).text();
        String next = activeIdx + 1 < lines.size() ? lines.get(activeIdx + 1).text() : "";
        long start = lines.get(activeIdx).timeMs();
        long end = activeIdx + 1 < lines.size() ? lines.get(activeIdx + 1).timeMs() : Math.max(start + 3500L, winDurationMs);
        float progress = end > start ? Math.max(0f, Math.min(1f, (posMs - start) / (float) (end - start))) : 0f;
        return new LyricWindow(prev, cur, next, progress, true);
    }

    private void refreshLyricsIfNeeded() {
        if (!winHasSession || winTitle.isBlank()) return;
        String key = (winArtist + "|" + winTitle).trim();
        if (key.equals(currentLyricsKey)) return;
        currentLyricsKey = key;
        currentLyrics = List.of();
        lyricsSynced = false;
        lyricsLoading = true;

        String rawArtist = winArtist;
        String rawTitle = winTitle;
        long durSec = Math.max(0L, winDurationMs / 1000L);

        CompletableFuture.runAsync(() -> fetchLyricsAsync(key, rawArtist, rawTitle, durSec));
    }

    private void fetchLyricsAsync(String key, String rawArtist, String rawTitle, long durSec) {
        try {
            String[] parsed = parseArtistAndTrack(rawArtist, rawTitle);
            String artist = parsed[0];
            String title = parsed[1];

            JsonObject best = null;
            if (!artist.isBlank() && !title.isBlank()) {
                best = fetchGetApi(artist, title, durSec);
            }
            if (best == null && !title.isBlank()) {
                best = fetchSearchApi((artist + " " + title).trim(), artist, title);
            }
            if (best == null && !title.isBlank() && !artist.isBlank()) {
                best = fetchSearchApi(title, artist, title);
            }

            if (!key.equals(currentLyricsKey) || best == null) return;

            String syncedLrc = best.has("syncedLyrics") && !best.get("syncedLyrics").isJsonNull()
                    ? best.get("syncedLyrics").getAsString() : "";
            String plain = best.has("plainLyrics") && !best.get("plainLyrics").isJsonNull()
                    ? best.get("plainLyrics").getAsString() : "";

            if (!syncedLrc.isBlank()) {
                List<LyricLine> parsedLrc = parseLrc(syncedLrc);
                if (!parsedLrc.isEmpty()) {
                    currentLyrics = parsedLrc;
                    lyricsSynced = true;
                    return;
                }
            }
            if (!plain.isBlank()) {
                List<LyricLine> lines = new ArrayList<>();
                for (String line : plain.split("\\R")) {
                    String trimmed = line.trim();
                    if (!trimmed.isEmpty() && !trimmed.startsWith("[")) {
                        lines.add(new LyricLine(0L, trimmed));
                    }
                }
                if (!lines.isEmpty()) {
                    currentLyrics = lines;
                    lyricsSynced = false;
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (key.equals(currentLyricsKey)) {
                lyricsLoading = false;
            }
        }
    }

    private JsonObject fetchGetApi(String artist, String title, long durSec) {
        try {
            String url = "https://lrclib.net/api/get?artist_name=" + enc(artist) + "&track_name=" + enc(title)
                    + (durSec > 0 ? "&duration=" + durSec : "");
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .header("User-Agent", "Catalyst/1.21.11")
                    .timeout(Duration.ofSeconds(5))
                    .GET().build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() == 200) {
                JsonObject obj = JsonParser.parseString(resp.body()).getAsJsonObject();
                if (hasAnyLyrics(obj)) return obj;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private JsonObject fetchSearchApi(String query, String targetArtist, String targetTitle) {
        try {
            String searchUrl = "https://lrclib.net/api/search?q=" + enc(query);
            HttpRequest req = HttpRequest.newBuilder(URI.create(searchUrl))
                    .header("User-Agent", "Catalyst/1.21.11")
                    .timeout(Duration.ofSeconds(5))
                    .GET().build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() != 200) return null;

            JsonArray arr = JsonParser.parseString(resp.body()).getAsJsonArray();
            if (arr.isEmpty()) return null;

            String normArtist = targetArtist.toLowerCase(Locale.ROOT);
            String normTitle = targetTitle.toLowerCase(Locale.ROOT);

            JsonObject bestSynced = null;
            JsonObject bestPlain = null;
            int bestSyncedScore = -1;
            int bestPlainScore = -1;

            for (JsonElement el : arr) {
                if (!el.isJsonObject()) continue;
                JsonObject c = el.getAsJsonObject();
                boolean hasSynced = c.has("syncedLyrics") && !c.get("syncedLyrics").isJsonNull() && !c.get("syncedLyrics").getAsString().isBlank();
                boolean hasPlain = c.has("plainLyrics") && !c.get("plainLyrics").isJsonNull() && !c.get("plainLyrics").getAsString().isBlank();
                if (!hasSynced && !hasPlain) continue;

                String cTrack = c.has("trackName") && !c.get("trackName").isJsonNull() ? c.get("trackName").getAsString().toLowerCase(Locale.ROOT) : "";
                String cArtist = c.has("artistName") && !c.get("artistName").isJsonNull() ? c.get("artistName").getAsString().toLowerCase(Locale.ROOT) : "";

                int score = 0;
                if (!normTitle.isBlank() && cTrack.contains(normTitle)) score += 3;
                if (!normArtist.isBlank() && (cArtist.contains(normArtist) || normArtist.contains(cArtist))) score += 4;

                if (hasSynced && score > bestSyncedScore) {
                    bestSyncedScore = score;
                    bestSynced = c;
                }
                if (hasPlain && score > bestPlainScore) {
                    bestPlainScore = score;
                    bestPlain = c;
                }
            }
            return bestSynced != null ? bestSynced : bestPlain;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean hasAnyLyrics(JsonObject obj) {
        if (obj == null) return false;
        boolean s = obj.has("syncedLyrics") && !obj.get("syncedLyrics").isJsonNull() && !obj.get("syncedLyrics").getAsString().isBlank();
        boolean p = obj.has("plainLyrics") && !obj.get("plainLyrics").isJsonNull() && !obj.get("plainLyrics").getAsString().isBlank();
        return s || p;
    }

    private static String[] parseArtistAndTrack(String rawArtist, String rawTitle) {
        String artist = rawArtist == null ? "" : rawArtist.trim();
        String title = rawTitle == null ? "" : rawTitle.trim();

        // Clean browser channel suffixes like " - Topic" or browser names
        artist = artist.replaceAll("\\s*-\\s*Topic$", "")
                .replaceAll("(?i)^(YouTube|YouTube Music|Chrome|Microsoft Edge|Opera|Яндекс\\.Музыка|Яндекс Музыка|SoundCloud)$", "")
                .trim();

        // YouTube/Browser titles often look like "Artist - Track (Official Video)"
        String[] dashParts = title.split("\\s+[—–-]\\s+", 2);
        if (dashParts.length == 2 && (artist.isBlank() || dashParts[0].length() <= 40)) {
            if (artist.isBlank()) {
                artist = dashParts[0].trim();
                title = dashParts[1].trim();
            } else if (title.toLowerCase(Locale.ROOT).startsWith(artist.toLowerCase(Locale.ROOT))) {
                title = dashParts[1].trim();
            }
        }

        // Keep primary artist for better lrclib matching ("dabbackwood & volhey" -> "dabbackwood")
        artist = artist.split("\\s*(?:,|&|/|feat\\.|ft\\.|featuring|×|x)\\s*")[0].trim();

        title = title.replaceAll("\\s*\\((Official|Lyric|Audio|Video|Visualizer|Live|Slowed|Reverb|SpEd Up|Nightcore|Remix|Explicit|Clean|ft\\.|feat\\.).*?\\)", "")
                .replaceAll("\\s*\\[(Official|Lyric|Audio|Video|Visualizer|Live|Explicit).*?]", "")
                .replaceAll("\\s*[|//【].*$", "")
                .replaceAll("\\s*(?:feat\\.|ft\\.)\\s+.*$", "")
                .trim();

        return new String[]{artist, title};
    }

    private static List<LyricLine> parseLrc(String lrc) {
        List<LyricLine> out = new ArrayList<>();
        for (String raw : lrc.split("\\R")) {
            Matcher m = LRC_LINE.matcher(raw.trim());
            if (!m.matches()) continue;
            String tags = m.group(1);
            String lyricText = m.group(2).trim();
            if (lyricText.isEmpty()) continue;

            Matcher tagMatcher = LRC_TAG.matcher(tags);
            while (tagMatcher.find()) {
                long min = Long.parseLong(tagMatcher.group(1));
                long sec = Long.parseLong(tagMatcher.group(2));
                String frac = tagMatcher.group(3);
                long ms = 0L;
                if (frac != null) {
                    if (frac.length() == 1) ms = Long.parseLong(frac) * 100L;
                    else if (frac.length() == 2) ms = Long.parseLong(frac) * 10L;
                    else ms = Long.parseLong(frac.substring(0, 3));
                }
                out.add(new LyricLine(min * 60_000L + sec * 1000L + ms, lyricText));
            }
        }
        out.sort(Comparator.comparingLong(LyricLine::timeMs));
        return out;
    }

    private static String formatSourceApp(String appId) {
        if (appId == null || appId.isBlank()) return "Media";
        String low = appId.toLowerCase(Locale.ROOT);
        if (low.contains("spotify")) return "Spotify";
        if (low.contains("yandex") || low.contains("browser")) return "Browser";
        if (low.contains("chrome")) return "Chrome";
        if (low.contains("msedge") || low.contains("edge")) return "Edge";
        if (low.contains("firefox")) return "Firefox";
        if (low.contains("opera")) return "Opera";
        return "Media";
    }

    private static String enc(String s) {
        return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8);
    }

    private void sendMediaAction(String methodName) {
        CompletableFuture.runAsync(() -> {
            try {
                String cmd = String.join("; ",
                        "Add-Type -AssemblyName System.Runtime.WindowsRuntime",
                        "[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType=WindowsRuntime] | Out-Null",
                        "$asTaskGeneric = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]",
                        "$mgr = $asTaskGeneric.MakeGenericMethod([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]).Invoke($null, @([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync())).GetAwaiter().GetResult()",
                        "$sessions = @($mgr.GetSessions())",
                        "$sess = $sessions | Where-Object { $_.GetPlaybackInfo().PlaybackStatus -eq 'Playing' } | Select-Object -First 1",
                        "if (-not $sess) { $sess = $mgr.GetCurrentSession() }",
                        "if (-not $sess -and $sessions.Length -gt 0) { $sess = $sessions[0] }",
                        "if ($sess) { $null = $asTaskGeneric.MakeGenericMethod([bool]).Invoke($null, @($sess." + methodName + "())).GetAwaiter().GetResult() }"
                );
                new ProcessBuilder("powershell.exe", "-NoProfile", "-WindowStyle", "Hidden", "-Command", cmd).start();
            } catch (Throwable ignored) {}
        });
    }

    private void runGsmtcBridge() {
        try {
            File tempScript = Files.createTempFile("catalyst_media_", ".ps1").toFile();
            tempScript.deleteOnExit();
            Files.writeString(tempScript.toPath(), buildPowerShellScript(), StandardCharsets.UTF_8);

            ProcessBuilder pb = new ProcessBuilder(
                    "powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", tempScript.getAbsolutePath()
            );
            pb.redirectErrorStream(true);
            Process process = pb.start();

            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.startsWith("DATA|")) continue;
                    handleBridgeLine(line);
                }
            }
        } catch (Throwable ignored) {
            winHasSession = false;
        }
    }

    private void handleBridgeLine(String line) {
        String[] parts = line.split("\\|", -1);
        if (parts.length < 7) return;
        boolean has = "1".equals(parts[1]);
        if (!has) {
            winHasSession = false;
            winPlaying = false;
            winTitle = "";
            winArtist = "";
            winAppId = "";
            coverReady = false;
            currentLyricsKey = "";
            currentLyrics = List.of();
            return;
        }

        boolean playing = "1".equals(parts[2]);
        long pos = parseLongSafe(parts[3]);
        long dur = parseLongSafe(parts[4]);
        String title = decodeB64(parts[5]);
        String artist = decodeB64(parts[6]);
        String appId = parts.length > 7 ? decodeB64(parts[7]) : "";
        String coverB64 = parts.length > 8 ? parts[8] : "";

        winHasSession = true;
        winPlaying = playing;
        winSyncedPosMs = pos;
        winSyncTimestampMs = System.currentTimeMillis();
        winDurationMs = dur;
        winTitle = title;
        winArtist = artist;
        winAppId = appId;

        String key = artist + "|" + title;
        if (!key.equals(lastCoverKey)) {
            lastCoverKey = key;
            coverReady = false;
            coverWidth = 0;
            coverHeight = 0;
        }
        if (!coverB64.isEmpty()) {
            decodeCoverAsync(coverB64);
        }
    }

    private void decodeCoverAsync(String coverB64) {
        CompletableFuture.runAsync(() -> {
            try {
                byte[] raw = Base64.getDecoder().decode(coverB64);
                byte[] png = ensurePng(raw);
                if (png != null) {
                    pendingCoverPng = png;
                }
            } catch (Throwable ignored) {
                coverReady = false;
            }
        });
    }

    private static byte[] ensurePng(byte[] raw) {
        if (raw == null || raw.length < 8) return null;
        boolean isPng = (raw[0] == (byte) 0x89 && raw[1] == 0x50 && raw[2] == 0x4E && raw[3] == 0x47);
        if (isPng) return raw;
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(raw));
            if (img == null) return null;
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(img, "png", baos);
            return baos.toByteArray();
        } catch (Throwable e) {
            return null;
        }
    }

    private static String decodeB64(String s) {
        if (s == null || s.isEmpty()) return "";
        try {
            return new String(Base64.getDecoder().decode(s), StandardCharsets.UTF_8);
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static long parseLongSafe(String s) {
        try {
            return Long.parseLong(s.trim());
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    private static String buildPowerShellScript() {
        return String.join("\n",
                "[Console]::OutputEncoding = [System.Text.Encoding]::UTF8",
                "Add-Type -AssemblyName System.Runtime.WindowsRuntime",
                "[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType=WindowsRuntime] | Out-Null",
                "[Windows.Storage.Streams.DataReader, Windows.Storage.Streams, ContentType=WindowsRuntime] | Out-Null",
                "$asTaskGeneric = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]",
                "$mgr = $asTaskGeneric.MakeGenericMethod([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]).Invoke($null, @([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync())).GetAwaiter().GetResult()",
                "$lastThumbKey = ''",
                "while ($true) {",
                "  try {",
                "    $sessions = @($mgr.GetSessions())",
                "    $session = $sessions | Where-Object { $_.GetPlaybackInfo().PlaybackStatus -eq 'Playing' } | Select-Object -First 1",
                "    if ($null -eq $session) { $session = $mgr.GetCurrentSession() }",
                "    if ($null -eq $session -and $sessions.Length -gt 0) { $session = $sessions[0] }",
                "    if ($null -eq $session) {",
                "      [Console]::Out.WriteLine('DATA|0|0|0|0||||')",
                "      [Console]::Out.Flush()",
                "      Start-Sleep -Milliseconds 500",
                "      continue",
                "    }",
                "    $props = $asTaskGeneric.MakeGenericMethod([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties]).Invoke($null, @($session.TryGetMediaPropertiesAsync())).GetAwaiter().GetResult()",
                "    $pb = $session.GetPlaybackInfo()",
                "    $tl = $session.GetTimelineProperties()",
                "    $isPlaying = if ($pb -and $pb.PlaybackStatus -eq 'Playing') { '1' } else { '0' }",
                "    $posMs = 0",
                "    $durMs = 0",
                "    if ($tl) {",
                "      $posMs = [long]$tl.Position.TotalMilliseconds",
                "      $durMs = [long]$tl.EndTime.TotalMilliseconds",
                "      if ($isPlaying -eq '1' -and $tl.LastUpdatedTime -gt [DateTimeOffset]::MinValue) {",
                "        $elapsed = ([DateTimeOffset]::UtcNow - $tl.LastUpdatedTime).TotalMilliseconds",
                "        if ($elapsed -gt 0 -and $elapsed -lt 3600000) { $posMs = [long]($posMs + $elapsed) }",
                "      }",
                "      if ($durMs -gt 0 -and $posMs -gt $durMs) { $posMs = $durMs }",
                "    }",
                "    $title = if ($props -and $props.Title) { $props.Title } else { '' }",
                "    $artist = if ($props -and $props.Artist) { $props.Artist } else { '' }",
                "    $appId = if ($session.SourceAppUserModelId) { $session.SourceAppUserModelId } else { '' }",
                "    $tB64 = [Convert]::ToBase64String([System.Text.Encoding]::UTF8.GetBytes($title))",
                "    $aB64 = [Convert]::ToBase64String([System.Text.Encoding]::UTF8.GetBytes($artist))",
                "    $sB64 = [Convert]::ToBase64String([System.Text.Encoding]::UTF8.GetBytes($appId))",
                "    $thumbKey = $artist + '|' + $title",
                "    $thumbB64 = ''",
                "    if ($thumbKey -ne $lastThumbKey -and $props -and $props.Thumbnail) {",
                "      $lastThumbKey = $thumbKey",
                "      try {",
                "        $stream = $asTaskGeneric.MakeGenericMethod([Windows.Storage.Streams.IRandomAccessStreamWithContentType]).Invoke($null, @($props.Thumbnail.OpenReadAsync())).GetAwaiter().GetResult()",
                "        $size = [uint32]$stream.Size",
                "        if ($size -gt 0 -and $size -lt 4194304) {",
                "          $reader = [Windows.Storage.Streams.DataReader]::new($stream.GetInputStreamAt(0))",
                "          $null = $asTaskGeneric.MakeGenericMethod([uint32]).Invoke($null, @($reader.LoadAsync($size))).GetAwaiter().GetResult()",
                "          $bytes = New-Object byte[] $size",
                "          $reader.ReadBytes($bytes)",
                "          $thumbB64 = [Convert]::ToBase64String($bytes)",
                "          $reader.Dispose()",
                "        }",
                "        $stream.Dispose()",
                "      } catch {}",
                "    }",
                "    [Console]::Out.WriteLine(\"DATA|1|$isPlaying|$posMs|$durMs|$tB64|$aB64|$sB64|$thumbB64\")",
                "    [Console]::Out.Flush()",
                "  } catch {",
                "    [Console]::Out.WriteLine('DATA|0|0|0|0||||')",
                "    [Console]::Out.Flush()",
                "  }",
                "  Start-Sleep -Milliseconds 380",
                "}"
        );
    }
}
