package sweetie.evaware.api.utils.pve;

import com.google.gson.Gson;
import net.minecraft.util.WorldSavePath;
import sweetie.evaware.api.system.backend.ClientInfo;
import sweetie.evaware.api.system.interfaces.QuickImports;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public final class RouteStore implements QuickImports {
    private static final Gson GSON = new Gson();
    private RouteStore() {}
    public static String worldId() {
        if (mc.getServer() != null) return "local:" + mc.getServer().getSavePath(WorldSavePath.ROOT).toAbsolutePath().normalize();
        return mc.getCurrentServerEntry() == null ? "unknown" : "server:" + mc.getCurrentServerEntry().address;
    }
    public static String dimension() { return mc.world.getRegistryKey().getValue().toString(); }
    public static boolean matches(MovementRoute route) {
        return mc.world != null && route.world().equals(worldId()) && route.dimension().equals(dimension());
    }
    public static Path path(int slot) {
        if (slot < 1 || slot > 5) throw new IllegalArgumentException("Route slot must be 1..5");
        return Path.of(ClientInfo.GAME_PATH, "Catalyst", "routes", "route-" + slot + ".json");
    }
    public static synchronized MovementRoute load(int slot) throws IOException {
        Path path = path(slot);
        if (!Files.exists(path)) throw new IOException("Record route " + slot + " first");
        if (Files.size(path) > 25_000_000L) throw new IOException("Route file is too large");
        try {
            MovementRoute route = GSON.fromJson(Files.readString(path), MovementRoute.class);
            if (route == null || !route.valid()) throw new IOException("Invalid route; record it again");
            return route;
        } catch (RuntimeException error) { throw new IOException("Cannot read route: " + error.getMessage(), error); }
    }
    public static synchronized void save(int slot, MovementRoute route, boolean backup) throws IOException {
        if (!route.valid()) throw new IOException("Record at least 40 ticks without teleporting");
        Path path = path(slot);
        Files.createDirectories(path.getParent());
        if (backup && Files.exists(path)) Files.copy(path, path.resolveSibling(path.getFileName() + ".bak"), StandardCopyOption.REPLACE_EXISTING);
        Path temporary = path.resolveSibling(path.getFileName() + ".tmp");
        Files.writeString(temporary, GSON.toJson(route));
        Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
    }
    public static synchronized boolean saveTrained(int slot, MovementRoute trained) throws IOException {
        if (load(slot).revision() != trained.revision()) return false;
        save(slot, trained, false);
        return true;
    }
}
