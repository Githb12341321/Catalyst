package sweetie.evaware.client.features.modules.combat;

import lombok.Getter;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.network.packet.s2c.play.GameJoinS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerListS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerRemoveS2CPacket;
import sweetie.evaware.api.auth.UUIDUtils;
import sweetie.evaware.api.event.EventListener;
import sweetie.evaware.api.event.Listener;
import sweetie.evaware.api.event.events.client.PacketEvent;
import sweetie.evaware.api.event.events.player.other.UpdateEvent;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.module.ModuleRegister;
import sweetie.evaware.api.module.setting.BooleanSetting;
import sweetie.evaware.api.module.setting.ModeSetting;
import sweetie.evaware.api.utils.player.PlayerUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@ModuleRegister(name = "AntiBot", category = Category.COMBAT)
public class AntiBotModule extends Module {
    @Getter private static final AntiBotModule instance = new AntiBotModule();

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD,
            EquipmentSlot.CHEST,
            EquipmentSlot.LEGS,
            EquipmentSlot.FEET
    };
    private static final long SUSPECT_TTL_MS = 5000L;

    @Getter
    private final ModeSetting mode = new ModeSetting("Mode")
            .value("ReallyWorld")
            .values("ReallyWorld", "Default");

    private final BooleanSetting tabCheck = new BooleanSetting("Tab check").value(true);
    private final BooleanSetting offlineUuidCheck = new BooleanSetting("Offline UUID")
            .value(true)
            .setVisible(() -> mode.is("ReallyWorld"));
    private final BooleanSetting armorSpawnCheck = new BooleanSetting("Armor spawn")
            .value(true)
            .setVisible(() -> mode.is("ReallyWorld"));
    private final BooleanSetting duplicateCheck = new BooleanSetting("Duplicates")
            .value(true)
            .setVisible(() -> mode.is("ReallyWorld"));
    private final BooleanSetting removeBots = new BooleanSetting("Remove from world").value(false);

    private final Set<UUID> confirmedBots = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> suspectedAddTimes = new ConcurrentHashMap<>();
    private final Map<UUID, Long> spawnedNearTimes = new ConcurrentHashMap<>();

    public AntiBotModule() {
        addSettings(mode, tabCheck, offlineUuidCheck, armorSpawnCheck, duplicateCheck, removeBots);
    }

    @Override
    public void onDisable() {
        clearState();
    }

    @Override
    public void onEvent() {
        EventListener packetListener = PacketEvent.getInstance().subscribe(new Listener<>(data -> {
            if (data.isReceive()) {
                handleReceivePacket(data);
            }
        }));

        EventListener updateListener = UpdateEvent.getInstance().subscribe(new Listener<>(event -> {
            handleUpdate();
        }));

        addEvents(packetListener, updateListener);
    }

    public boolean isBot(PlayerEntity player) {
        if (!isEnabled() || player == null || player == mc.player) {
            return false;
        }

        UUID uuid = player.getUuid();
        if (confirmedBots.contains(uuid)) {
            return true;
        }

        String name = player.getGameProfile().name();
        if (name == null || !PlayerUtil.isValidName(name)) {
            return true;
        }

        if (tabCheck.getValue() && mc.getNetworkHandler() != null
                && mc.getNetworkHandler().getPlayerListEntry(uuid) == null) {
            return true;
        }

        return mode.is("ReallyWorld")
                && offlineUuidCheck.getValue()
                && isMismatchedOfflineUuid(uuid, name);
    }

    private void handleReceivePacket(PacketEvent.PacketEventData data) {
        if (data.packet() instanceof GameJoinS2CPacket) {
            clearState();
            return;
        }

        if (data.packet() instanceof PlayerRemoveS2CPacket removePacket) {
            for (UUID id : removePacket.profileIds()) {
                confirmedBots.remove(id);
                suspectedAddTimes.remove(id);
                spawnedNearTimes.remove(id);
            }
            return;
        }

        if (data.packet() instanceof EntitySpawnS2CPacket spawnPacket
                && spawnPacket.getEntityType() == EntityType.PLAYER
                && mc.player != null) {
            double dx = spawnPacket.getX() - mc.player.getX();
            double dy = spawnPacket.getY() - mc.player.getY();
            double dz = spawnPacket.getZ() - mc.player.getZ();
            if (dx * dx + dy * dy + dz * dz <= 18.0 * 18.0) {
                spawnedNearTimes.put(spawnPacket.getUuid(), System.currentTimeMillis());
            }
            return;
        }

        if (data.packet() instanceof PlayerListS2CPacket listPacket
                && listPacket.getActions().contains(PlayerListS2CPacket.Action.ADD_PLAYER)) {
            long now = System.currentTimeMillis();
            for (PlayerListS2CPacket.Entry entry : listPacket.getEntries()) {
                UUID id = entry.profileId();
                if (mc.player != null && id.equals(mc.player.getUuid())) {
                    continue;
                }

                String name = entry.profile() != null ? entry.profile().name() : "";
                if (!entry.listed() || name == null || !PlayerUtil.isValidName(name)) {
                    confirmedBots.add(id);
                    continue;
                }

                if (mode.is("ReallyWorld")) {
                    if (duplicateCheck.getValue()) {
                        flagDuplicateTabEntries(id, name);
                    }
                    if (offlineUuidCheck.getValue() && isMismatchedOfflineUuid(id, name)) {
                        confirmedBots.add(id);
                    }
                    suspectedAddTimes.put(id, now);
                }
            }
        }
    }

    private void handleUpdate() {
        if (mc.world == null || mc.player == null) {
            return;
        }

        long now = System.currentTimeMillis();
        suspectedAddTimes.entrySet().removeIf(e -> now - e.getValue() > SUSPECT_TTL_MS);
        spawnedNearTimes.entrySet().removeIf(e -> now - e.getValue() > SUSPECT_TTL_MS);

        List<PlayerEntity> players = new ArrayList<>(mc.world.getPlayers());
        Map<String, Integer> nameCounts = new HashMap<>();
        if (mode.is("ReallyWorld") && duplicateCheck.getValue()) {
            for (PlayerEntity p : players) {
                String n = p.getGameProfile().name();
                if (n != null) {
                    nameCounts.merge(n.toLowerCase(), 1, Integer::sum);
                }
            }
        }

        List<Integer> toDiscard = removeBots.getValue() ? new ArrayList<>() : null;

        for (PlayerEntity player : players) {
            if (player == mc.player) {
                continue;
            }
            UUID uuid = player.getUuid();
            String name = player.getGameProfile().name();

            if (mode.is("ReallyWorld")) {
                if (duplicateCheck.getValue() && name != null
                        && nameCounts.getOrDefault(name.toLowerCase(), 0) > 1
                        && !uuid.equals(UUIDUtils.generateOfflinePlayerUuid(name))) {
                    confirmedBots.add(uuid);
                }

                if (armorSpawnCheck.getValue()
                        && (suspectedAddTimes.containsKey(uuid) || spawnedNearTimes.containsKey(uuid))
                        && player.age <= 25
                        && mc.player.getEntityPos().distanceTo(player.getEntityPos()) <= 16.0
                        && hasFullArmor(player)) {
                    PlayerListEntry entry = mc.getNetworkHandler() != null
                            ? mc.getNetworkHandler().getPlayerListEntry(uuid)
                            : null;
                    if (entry == null || entry.getLatency() == 0 || isMismatchedOfflineUuid(uuid, name)) {
                        confirmedBots.add(uuid);
                    }
                }
            }

            if (toDiscard != null && isBot(player)) {
                toDiscard.add(player.getId());
            }
        }

        if (toDiscard != null) {
            for (int entityId : toDiscard) {
                mc.world.removeEntity(entityId, Entity.RemovalReason.DISCARDED);
            }
        }
    }

    private void flagDuplicateTabEntries(UUID addedUuid, String name) {
        if (mc.getNetworkHandler() == null) {
            return;
        }
        UUID expectedOffline = UUIDUtils.generateOfflinePlayerUuid(name);
        for (PlayerListEntry existing : mc.getNetworkHandler().getPlayerList()) {
            UUID existingId = existing.getProfile().id();
            String existingName = existing.getProfile().name();
            if (!existingId.equals(addedUuid) && existingName.equalsIgnoreCase(name)) {
                if (!addedUuid.equals(expectedOffline)) {
                    confirmedBots.add(addedUuid);
                }
                if (!existingId.equals(expectedOffline)) {
                    confirmedBots.add(existingId);
                }
            }
        }
    }

    private boolean isMismatchedOfflineUuid(UUID uuid, String name) {
        // Ignore Floodgate / Bedrock prefixed UUIDs (00000000-0000-0000-...)
        if (uuid.getMostSignificantBits() == 0L) {
            return false;
        }
        return !uuid.equals(UUIDUtils.generateOfflinePlayerUuid(name));
    }

    private boolean hasFullArmor(PlayerEntity player) {
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            if (player.getEquippedStack(slot).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private void clearState() {
        confirmedBots.clear();
        suspectedAddTimes.clear();
        spawnedNearTimes.clear();
    }
}
