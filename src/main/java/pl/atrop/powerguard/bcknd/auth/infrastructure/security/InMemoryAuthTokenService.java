package pl.atrop.powerguard.bcknd.auth.infrastructure.security;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import pl.atrop.powerguard.bcknd.auth.domain.AuthTokenService;

@ApplicationScoped
public class InMemoryAuthTokenService implements AuthTokenService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private record Session(Long userId, boolean automatic) { }
    private final ConcurrentHashMap<String, Session> sessions = new ConcurrentHashMap<>();
    @Inject InstallationAutoLoginService autoLogin;

    @Override public String issue(Long userId) { return issue(userId, false); }
    @Override public String issueAutomatic(Long userId) { return issue(userId, true); }

    private String issue(Long userId, boolean automatic) {
        byte[] token = new byte[32];
        RANDOM.nextBytes(token);
        String encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(token);
        sessions.put(encoded, new Session(userId, automatic));
        return encoded;
    }

    @Override public Optional<Long> resolve(String token) {
        if (token == null || token.isBlank()) return Optional.empty();
        String key = token.trim();
        Session session = sessions.get(key);
        if (session == null) return Optional.empty();
        // Enforce the CURRENT installation policy even for tokens already issued.
        if (session.automatic() && autoLogin.configuredUserId().filter(session.userId()::equals).isEmpty()) {
            sessions.remove(key, session);
            return Optional.empty();
        }
        return Optional.of(session.userId());
    }

    @Override public void revokeAutomaticSessions() {
        sessions.entrySet().removeIf(entry -> entry.getValue().automatic());
    }

    @Override public void revoke(String token) {
        if (token != null) sessions.remove(token.trim());
    }
}
