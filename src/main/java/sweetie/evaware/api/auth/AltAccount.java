package sweetie.evaware.api.auth;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Optional;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AltAccount {
    private String username;
    private UUID uuid;
    private String accessToken;
    private String refreshToken;
    private AccountType type;
    private long addedAt;
    private long lastUsedAt;
    private boolean favorite;

    public static AltAccount offline(String username) {
        long now = System.currentTimeMillis();
        return new AltAccount(
                username,
                UUIDUtils.generateOfflinePlayerUuid(username),
                "0",
                null,
                AccountType.OFFLINE,
                now,
                now,
                false
        );
    }

    public static AltAccount microsoft(String username, UUID uuid, String accessToken, String refreshToken) {
        long now = System.currentTimeMillis();
        return new AltAccount(username, uuid, accessToken, refreshToken, AccountType.MICROSOFT, now, now, false);
    }

    public static AltAccount token(String username, UUID uuid, String accessToken) {
        long now = System.currentTimeMillis();
        return new AltAccount(username, uuid, accessToken, null, AccountType.TOKEN, now, now, false);
    }

    public net.minecraft.client.session.Session toMcSession() {
        UUID resolvedUuid = uuid != null ? uuid : UUIDUtils.generateOfflinePlayerUuid(username);
        String resolvedToken = accessToken != null && !accessToken.isEmpty() ? accessToken : "0";
        return new net.minecraft.client.session.Session(username, resolvedUuid, resolvedToken, Optional.empty(), Optional.empty());
    }

    public Session toAuthSession() {
        return new Session(username, uuid, accessToken, type != null ? type.getLabel() : AccountType.OFFLINE.getLabel());
    }

    public boolean isOnline() {
        return type == AccountType.MICROSOFT || type == AccountType.TOKEN;
    }

    public enum AccountType {
        OFFLINE("Offline"),
        MICROSOFT("Microsoft"),
        TOKEN("Token");

        private final String label;

        AccountType(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }
}
