package sweetie.evaware.client.ui.widget.overlay;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.scoreboard.Team;
import net.minecraft.world.GameMode;
import sweetie.evaware.api.system.configs.StaffManager;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.framelimiter.FrameLimiter;
import sweetie.evaware.api.utils.other.ReplaceUtil;
import sweetie.evaware.api.utils.player.PlayerUtil;
import sweetie.evaware.client.ui.widget.ContainerWidget;

import java.awt.*;
import java.util.*;
import java.util.List;

public class StaffsWidget extends ContainerWidget {
    private final FrameLimiter frameLimiter = new FrameLimiter(false);
    private List<Staff> cacheStaffs = new ArrayList<>();
    private final Map<String, Long> firstSeen = new HashMap<>();

    public record Staff(String name, Status status) {}

    @Getter
    @RequiredArgsConstructor
    public enum Status {
        ONLINE("Online"),
        NEAR("Near"),
        GM3("Gm3"),
        VANISH("Vanish");

        private final String label;
    }

    @Override
    public String getName() {
        return "Staffs";
    }

    public StaffsWidget() {
        super(598f, 67f);
        setDefaultAnchor(.875f, .175f);
        setEnabled(true);
    }

    @Override
    protected Map<String, ContainerElement.ColoredString> getCurrentData() {
        Map<String, ContainerElement.ColoredString> map = new LinkedHashMap<>();

        for (Staff staff : getStaffList()) {
            Color color = switch (staff.status()) {
                case ONLINE -> UIColors.positiveColor();
                case NEAR -> UIColors.middleColor();
                case GM3, VANISH -> UIColors.negativeColor();
            };

            long since = firstSeen.computeIfAbsent(staff.name(), name -> System.nanoTime());
            long seconds = Math.max(0L, (System.nanoTime() - since) / 1_000_000_000L);
            String label = String.format(java.util.Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);

            map.put(staff.name(), new ContainerElement.ColoredString(label, color));
        }
        firstSeen.keySet().retainAll(map.keySet());
        return map;
    }

    @Override
    protected void drawRowIcon(net.minecraft.client.util.math.MatrixStack matrices, ContainerElement element,
                               float x, float y, float size, int alpha) {
        if (mc.getNetworkHandler() != null) {
            for (PlayerListEntry entry : mc.getNetworkHandler().getPlayerList()) {
                String name = entry.getProfile().name();
                if (!element.getFirst().equals(name) && !element.getFirst().endsWith(" " + name)) continue;
                sweetie.evaware.api.utils.render.RenderUtil.TEXTURE_RECT.drawHead(matrices,
                        entry.getSkinTextures().body().texturePath(), x, y, size, size, 0f, size * .5f,
                        sweetie.evaware.api.utils.color.ColorUtil.setAlpha(Color.WHITE, alpha));
                return;
            }
        }
        super.drawRowIcon(matrices, element, x, y, size, alpha);
    }

    private List<Staff> getStaffList() {
        frameLimiter.execute(15, () -> {
            List<Staff> list = new ArrayList<>();
            if (!mc.isInSingleplayer()) {
                list.addAll(getOnlineStaff());
                list.addAll(getVanishedPlayers());
            }
            cacheStaffs = list;
        });

        return cacheStaffs;
    }

    private List<Staff> getOnlineStaff() {
        List<Staff> staff = new ArrayList<>();
        if (mc.player == null || mc.player.networkHandler == null || mc.world == null) return staff;

        for (PlayerListEntry player : mc.player.networkHandler.getPlayerList()) {
            Team team = player.getScoreboardTeam();
            if (team == null) continue;

            String name = player.getProfile().name();
            if (!PlayerUtil.isValidName(name)) continue;

            String prefix = ReplaceUtil.replaceSymbols(team.getPrefix().getString());

            if (StaffManager.getInstance().contains(name) || isStaffPrefix(prefix.toLowerCase())) {
                Status status = Status.ONLINE;

                if (player.getGameMode() == GameMode.SPECTATOR) {
                    status = Status.GM3;
                } else if (mc.world.getPlayers().stream().anyMatch(p -> p.getGameProfile().name().equals(name))) {
                    status = Status.NEAR;
                }

                staff.add(new Staff(prefix + " " + name, status));
            }
        }
        return staff;
    }

    private List<Staff> getVanishedPlayers() {
        List<Staff> vanished = new ArrayList<>();
        if (mc.world == null || mc.world.getScoreboard() == null || mc.getNetworkHandler() == null)
            return vanished;

        Set<String> onlineNames = new HashSet<>();
        for (PlayerListEntry entry : mc.getNetworkHandler().getPlayerList()) {
            onlineNames.add(entry.getProfile().name());
        }

        for (Team team : mc.world.getScoreboard().getTeams()) {
            for (String name : team.getPlayerList()) {
                if (!PlayerUtil.isValidName(name)) continue;
                if (!onlineNames.contains(name)) {
                    vanished.add(new Staff(name, Status.VANISH));
                }
            }
        }

        return vanished;
    }

    private boolean isStaffPrefix(String prefix) {
        return (
                        prefix.contains("helper") ||
                        prefix.contains("moder") ||
                        prefix.contains("admin") ||
                        prefix.contains("owner") ||
                        prefix.contains("developer") ||
                        prefix.contains("staff") ||
                        prefix.contains("curator") ||

                        prefix.contains("куратор") ||
                        prefix.contains("разраб") ||
                        prefix.contains("модер") ||
                        prefix.contains("админ") ||
                        prefix.contains("стажер") ||
                        prefix.contains("стажёр") ||
                        prefix.contains("хелпер")
                );
    }
}
