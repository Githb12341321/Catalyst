package sweetie.evaware.api.auth;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService;
import lombok.Getter;
import net.minecraft.client.session.ProfileKeys;
import net.minecraft.util.Util;
import sweetie.evaware.api.system.backend.ClientInfo;
import sweetie.evaware.api.system.interfaces.QuickImports;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public class AltManager implements QuickImports {
    @Getter private static final AltManager instance = new AltManager();

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String[] NAME_PREFIXES = {
            "Dark", "Sky", "Neon", "Frost", "Shadow", "Hyper", "Lunar", "Swift",
            "Pixel", "Nova", "Storm", "Crystal", "Blaze", "Ghost", "Echo", "Vortex"
    };
    private static final String[] NAME_SUFFIXES = {
            "Fox", "Wolf", "Blade", "PvP", "Lite", "Core", "Zero", "Craft",
            "Wave", "Spark", "Dash", "Knight", "Vibe", "Shift", "Star", "Edge"
    };

    private final List<AltAccount> accounts = new ArrayList<>();
    private final MicrosoftAuthService microsoftAuth = new MicrosoftAuthService();
    private final Random random = new Random();

    @Getter private volatile String statusMessage = "";
    @Getter private volatile StatusKind statusKind = StatusKind.INFO;

    private AltManager() {
    }

    private Path getStoragePath() {
        return Path.of(ClientInfo.CONFIG_PATH_OTHER, "alts.json");
    }

    public synchronized void load() {
        try {
            Files.createDirectories(Path.of(ClientInfo.CONFIG_PATH_OTHER));
            Path path = getStoragePath();
            if (!Files.exists(path)) {
                save();
                return;
            }
            String json = Files.readString(path);
            Type listType = new TypeToken<ArrayList<AltAccount>>() {}.getType();
            List<AltAccount> loaded = GSON.fromJson(json, listType);
            accounts.clear();
            if (loaded != null) {
                for (AltAccount account : loaded) {
                    if (account != null && account.getUsername() != null && !account.getUsername().isBlank()) {
                        if (account.getType() == null) account.setType(AltAccount.AccountType.OFFLINE);
                        if (account.getUuid() == null) {
                            account.setUuid(UUIDUtils.generateOfflinePlayerUuid(account.getUsername()));
                        }
                        accounts.add(account);
                    }
                }
            }
        } catch (Exception e) {
            accounts.clear();
        }
    }

    public synchronized void save() {
        try {
            Files.createDirectories(Path.of(ClientInfo.CONFIG_PATH_OTHER));
            Files.writeString(getStoragePath(), GSON.toJson(accounts));
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public synchronized List<AltAccount> getAccounts() {
        List<AltAccount> copy = new ArrayList<>(accounts);
        copy.sort(Comparator
                .comparing(AltAccount::isFavorite).reversed()
                .thenComparingLong(AltAccount::getLastUsedAt).reversed());
        return copy;
    }

    public synchronized void addOrUpdate(AltAccount account) {
        if (account == null || account.getUsername() == null || account.getUsername().isBlank()) return;
        accounts.removeIf(existing -> existing.getUsername().equalsIgnoreCase(account.getUsername())
                && existing.getType() == account.getType());
        accounts.add(account);
        save();
    }

    public synchronized void remove(AltAccount account) {
        if (account == null) return;
        accounts.remove(account);
        save();
    }

    public synchronized void toggleFavorite(AltAccount account) {
        if (account == null) return;
        account.setFavorite(!account.isFavorite());
        save();
    }

    public synchronized void clearStatus() {
        statusMessage = "";
        statusKind = StatusKind.INFO;
    }

    public boolean isAuthenticating() {
        return microsoftAuth.isAuthenticating();
    }

    public void cancelMicrosoftLogin() {
        if (microsoftAuth.isAuthenticating()) {
            microsoftAuth.cancel();
            setStatus("Microsoft login cancelled", StatusKind.INFO);
        }
    }

    public void loginOffline(String rawUsername, boolean saveAccount) {
        String username = sanitizeUsername(rawUsername);
        if (username.isEmpty()) {
            setStatus("Enter a valid nickname (3-16 chars)", StatusKind.ERROR);
            return;
        }
        AltAccount account = AltAccount.offline(username);
        if (saveAccount) {
            addOrUpdate(account);
        }
        applySession(account);
        setStatus("Switched to offline account: " + username, StatusKind.SUCCESS);
    }

    public String generateRandomUsername() {
        String prefix = NAME_PREFIXES[random.nextInt(NAME_PREFIXES.length)];
        String suffix = NAME_SUFFIXES[random.nextInt(NAME_SUFFIXES.length)];
        String digits = String.valueOf(10 + random.nextInt(990));
        String combined = prefix + suffix + digits;
        return combined.length() > 16 ? combined.substring(0, 16) : combined;
    }

    public void loginRandomOffline() {
        String name = generateRandomUsername();
        loginOffline(name, true);
    }

    public void loginWithToken(String accessToken) {
        String trimmed = accessToken == null ? "" : accessToken.trim();
        if (trimmed.isEmpty()) {
            setStatus("Paste a Minecraft access token first", StatusKind.ERROR);
            return;
        }
        setStatus("Validating access token...", StatusKind.INFO);
        CompletableFuture.runAsync(() -> {
            try {
                AltAccount account = microsoftAuth.fetchProfileByToken(trimmed);
                addOrUpdate(account);
                applySession(account);
                setStatus("Logged in via token: " + account.getUsername(), StatusKind.SUCCESS);
            } catch (Exception e) {
                setStatus("Token error: " + safeMessage(e), StatusKind.ERROR);
            }
        });
    }

    public void startMicrosoftLogin() {
        if (microsoftAuth.isAuthenticating()) {
            cancelMicrosoftLogin();
            return;
        }
        microsoftAuth.authenticateWithBrowser(
                status -> setStatus(status, StatusKind.INFO),
                account -> {
                    addOrUpdate(account);
                    applySession(account);
                    setStatus("Logged in as " + account.getUsername(), StatusKind.SUCCESS);
                },
                error -> setStatus(error, StatusKind.ERROR)
        );
    }

    public void login(AltAccount account) {
        if (account == null) return;
        account.setLastUsedAt(System.currentTimeMillis());

        if (account.getType() == AltAccount.AccountType.MICROSOFT
                && account.getRefreshToken() != null
                && !account.getRefreshToken().isBlank()) {
            applySession(account);
            save();
            setStatus("Switched to " + account.getUsername() + " (refreshing token...)", StatusKind.INFO);
            CompletableFuture.runAsync(() -> {
                try {
                    AltAccount refreshed = microsoftAuth.refreshMicrosoftAccount(account, status -> {});
                    refreshed.setFavorite(account.isFavorite());
                    refreshed.setAddedAt(account.getAddedAt());
                    synchronized (this) {
                        int idx = accounts.indexOf(account);
                        if (idx >= 0) {
                            accounts.set(idx, refreshed);
                        } else {
                            addOrUpdate(refreshed);
                        }
                        save();
                    }
                    applySession(refreshed);
                    setStatus("Active Microsoft session: " + refreshed.getUsername(), StatusKind.SUCCESS);
                } catch (Exception e) {
                    setStatus("Switched with cached token (" + safeMessage(e) + ")", StatusKind.INFO);
                }
            });
            return;
        }

        save();
        applySession(account);
        setStatus("Switched to " + account.getUsername(), StatusKind.SUCCESS);
    }

    public boolean isActive(AltAccount account) {
        if (account == null || mc.getSession() == null) return false;
        if (!account.getUsername().equals(mc.getSession().getUsername())) return false;
        UUID currentUuid = mc.getSession().getUuidOrNull();
        return account.getUuid() == null || currentUuid == null || account.getUuid().equals(currentUuid);
    }

    public AltAccount.AccountType getCurrentSessionType() {
        if (mc.getSession() == null) return AltAccount.AccountType.OFFLINE;
        String currentName = mc.getSession().getUsername();
        UUID currentUuid = mc.getSession().getUuidOrNull();
        synchronized (this) {
            for (AltAccount account : accounts) {
                if (account.getUsername().equals(currentName)
                        && (account.getUuid() == null || currentUuid == null || account.getUuid().equals(currentUuid))) {
                    return account.getType();
                }
            }
        }
        String token = mc.getSession().getAccessToken();
        return token != null && token.length() > 20 ? AltAccount.AccountType.MICROSOFT : AltAccount.AccountType.OFFLINE;
    }

    private void applySession(AltAccount account) {
        mc.execute(() -> {
            net.minecraft.client.session.Session newSession = account.toMcSession();
            mc.session = newSession;

            if (account.isOnline()) {
                try {
                    YggdrasilAuthenticationService authService = new YggdrasilAuthenticationService(mc.getNetworkProxy());
                    UserApiService apiService = authService.createUserApiService(newSession.getAccessToken());
                    mc.userApiService = apiService;
                    mc.userPropertiesFuture = CompletableFuture.supplyAsync(() -> {
                        try {
                            return apiService.fetchProperties();
                        } catch (Exception ignored) {
                            return UserApiService.OFFLINE_PROPERTIES;
                        }
                    }, Util.getDownloadWorkerExecutor());
                    mc.profileKeys = ProfileKeys.create(apiService, newSession, mc.runDirectory.toPath());
                    mc.gameProfileFuture = CompletableFuture.supplyAsync(
                            () -> mc.getApiServices().sessionService().fetchProfile(newSession.getUuidOrNull(), true),
                            Util.getDownloadWorkerExecutor()
                    );
                } catch (Exception ignored) {
                    applyOfflineServices();
                }
            } else {
                applyOfflineServices();
            }
        });
    }

    private void applyOfflineServices() {
        mc.gameProfileFuture = CompletableFuture.completedFuture(null);
        mc.userApiService = UserApiService.OFFLINE;
        mc.userPropertiesFuture = CompletableFuture.completedFuture(UserApiService.OFFLINE_PROPERTIES);
        mc.profileKeys = ProfileKeys.MISSING;
    }

    private void setStatus(String message, StatusKind kind) {
        this.statusMessage = message;
        this.statusKind = kind;
    }

    private static String sanitizeUsername(String raw) {
        if (raw == null) return "";
        String cleaned = raw.trim().replaceAll("[^A-Za-z0-9_]", "");
        if (cleaned.length() > 16) cleaned = cleaned.substring(0, 16);
        return cleaned.length() >= 3 ? cleaned : "";
    }

    private static String safeMessage(Throwable t) {
        Throwable cur = t.getCause() != null ? t.getCause() : t;
        return cur.getMessage() != null && !cur.getMessage().isBlank() ? cur.getMessage() : cur.getClass().getSimpleName();
    }

    public enum StatusKind {
        INFO, SUCCESS, ERROR
    }
}
