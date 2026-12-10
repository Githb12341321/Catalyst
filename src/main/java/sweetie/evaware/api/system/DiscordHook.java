package sweetie.evaware.api.system;

import eu.donyka.discord.RPCHandler;
import eu.donyka.discord.discord.RichPresence;
import lombok.SneakyThrows;
import lombok.experimental.UtilityClass;
import net.minecraft.client.network.ServerInfo;
import sweetie.evaware.api.system.backend.ClientInfo;
import sweetie.evaware.api.system.interfaces.QuickImports;

@UtilityClass
public class DiscordHook implements QuickImports {
    private volatile boolean rpcReady = false;
    private volatile boolean running = false;
    private volatile long startEpochSeconds = 0L;
    private volatile String cachedUser = "";
    private volatile String lastStatusKey = "";
    private Thread updaterThread;

    @SneakyThrows
    public void startRPC() {
        running = true;
        rpcReady = false;
        startEpochSeconds = System.currentTimeMillis() / 1000L;
        lastStatusKey = "";

        RPCHandler.setOnReady(user -> {
            cachedUser = user != null ? user.getUsername() : ClientInfo.NAME;
            rpcReady = true;
            pushPresence(true);
        });

        RPCHandler.setOnDisconnected(error -> {
            rpcReady = false;
            System.out.println("RPC Disconnected: " + error);
        });

        RPCHandler.setOnErrored(error -> {
            System.out.println("RPC Errored: " + error);
        });

        RPCHandler.startup("1579362345577087077", false);

        updaterThread = new Thread(() -> {
            while (running) {
                try {
                    Thread.sleep(3000L);
                    if (rpcReady && RPCHandler.isRunning()) {
                        pushPresence(false);
                    }
                } catch (InterruptedException ignored) {
                    break;
                } catch (Throwable ignored) {
                }
            }
        }, "Offline-Discord-RPC");
        updaterThread.setDaemon(true);
        updaterThread.start();
    }

    public void updateNow() {
        if (rpcReady && RPCHandler.isRunning()) {
            pushPresence(false);
        }
    }

    private void pushPresence(boolean force) {
        String versionName = ClientInfo.NAME + " v" + ClientInfo.VERSION + " • MC " + resolveMcVersion();
        String locationState = resolveLocationState();
        String key = versionName + "|" + locationState;

        if (!force && key.equals(lastStatusKey)) {
            return;
        }
        lastStatusKey = key;

        String largeText = cachedUser.isBlank()
                ? ClientInfo.NAME + " " + resolveMcVersion()
                : ClientInfo.NAME + " • " + cachedUser;

        RichPresence presence = RichPresence.builder()
                .details(versionName)
                .state(locationState)
                .largeImageKey("https://raw.githubusercontent.com/Githb12341321/Catalyst/main/src/main/resources/assets/catalyst/icon.png")
                .largeImageText(largeText)
                .startTimestamp(startEpochSeconds)
                .build();

        RPCHandler.updatePresence(presence);
    }

    private String resolveMcVersion() {
        try {
            if (mc != null && mc.getGameVersion() != null && !mc.getGameVersion().isBlank()) {
                return mc.getGameVersion();
            }
        } catch (Throwable ignored) {
        }
        return "1.21.11";
    }

    private String resolveLocationState() {
        try {
            if (mc == null || mc.world == null || mc.player == null) {
                return "In Main Menu";
            }
            if (mc.isInSingleplayer()) {
                return "Playing Singleplayer";
            }
            ServerInfo entry = mc.getCurrentServerEntry();
            if (entry != null && entry.address != null && !entry.address.isBlank()) {
                return "Server: " + entry.address;
            }
            return "Playing Multiplayer";
        } catch (Throwable ignored) {
            return "In Game";
        }
    }

    public void stopRPC() {
        running = false;
        rpcReady = false;
        if (updaterThread != null) {
            updaterThread.interrupt();
        }
        RPCHandler.shutdown();
    }
}
