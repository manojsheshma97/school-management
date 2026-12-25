package dev.school;

import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.Optional;

/** Sign-in accounts: new ones, passwords, and locking after too many wrong tries. */
@Service
class Accounts implements UserDetailsService {
    private static final int TRIES = 5;
    private static final int LOCK_MINUTES = 5;
    private static final String LETTERS = "abcdefghjkmnpqrstuvwxyz23456789"; // none that look alike

    private final JdbcClient jdbc;
    private final PasswordEncoder encoder;
    private final SecureRandom random = new SecureRandom();

    Accounts(JdbcClient jdbc, PasswordEncoder encoder) {
        this.jdbc = jdbc;
        this.encoder = encoder;
    }

    /** @param password shown once, never stored */
    record NewAccount(long id, String username, String password, String name) {
    }

    record State(boolean active, boolean mustChange, int version) {
    }

    @Override
    public Me loadUserByUsername(String username) {
        return jdbc.sql("SELECT *, coalesce(locked_until > now(), FALSE) AS locked FROM users WHERE username = ?")
                .param(clean(username))
                .query((row, n) -> new Me(row.getLong("id"), row.getString("username"), row.getString("password_hash"),
                        row.getString("name"), Role.valueOf(row.getString("role")), row.getBoolean("active"),
                        row.getBoolean("locked"), row.getInt("version")))
                .optional().orElseThrow(() -> new UsernameNotFoundException("Not found"));
    }

    Optional<State> state(long id) {
        return jdbc.sql("SELECT active, must_change, version FROM users WHERE id = ?").param(id).query(State.class).optional();
    }

    @EventListener
    void wrongPassword(AuthenticationFailureBadCredentialsEvent event) {
        jdbc.sql("""
                UPDATE users SET
                    locked_until = CASE WHEN wrong_tries + 1 >= :tries THEN now() + make_interval(mins => :minutes) END,
                    wrong_tries = CASE WHEN wrong_tries + 1 >= :tries THEN 0 ELSE wrong_tries + 1 END
                WHERE username = :username""")
                .param("tries", TRIES).param("minutes", LOCK_MINUTES)
                .param("username", clean(event.getAuthentication().getName())).update();
    }

    @EventListener
    void signedIn(AuthenticationSuccessEvent event) {
        if (event.getAuthentication().getPrincipal() instanceof Me me) {
            jdbc.sql("UPDATE users SET wrong_tries = 0, locked_until = NULL WHERE id = ? AND wrong_tries > 0")
                    .param(me.id).update();
        }
    }

    @Transactional
    NewAccount create(Role role, String name, String phone) {
        String fullName = Text.required(name, "Name", 100);
        String username = role.name().substring(0, 1).toLowerCase(Locale.ROOT)
                + jdbc.sql("SELECT nextval('username_numbers')").query(Long.class).single();
        String password = randomPassword();
        long id = jdbc.sql("INSERT INTO users (username, password_hash, name, phone, role) VALUES (?, ?, ?, ?, ?) RETURNING id")
                .params(username, encoder.encode(password), fullName, phone, role.name()).query(Long.class).single();
        return new NewAccount(id, username, password, fullName);
    }

    /** Gives a new temporary password and ends every session of that person. */
    @Transactional
    NewAccount resetPassword(long id) {
        String password = randomPassword();
        return jdbc.sql("""
                UPDATE users SET password_hash = ?, must_change = TRUE, version = version + 1, wrong_tries = 0, locked_until = NULL
                WHERE id = ? AND role <> 'ADMIN' RETURNING username, name""")
                .params(encoder.encode(password), id)
                .query((row, n) -> new NewAccount(id, row.getString("username"), password, row.getString("name")))
                .optional().orElseThrow(NotFound::new);
    }

    @Transactional
    void setActive(long id, boolean active) {
        int changed = jdbc.sql("UPDATE users SET active = ?, version = version + 1 WHERE id = ? AND role <> 'ADMIN'")
                .params(active, id).update();
        if (changed == 0) throw new NotFound();
    }

    @Transactional
    void changePassword(long id, String current, String chosen) {
        String hash = jdbc.sql("SELECT password_hash FROM users WHERE id = ? FOR UPDATE").param(id).query(String.class).single();
        if (!encoder.matches(current, hash)) throw new Problem("Your current password is not right.");
        if (chosen.length() < 10) throw new Problem("Use at least 10 characters.");
        if (chosen.getBytes(StandardCharsets.UTF_8).length > 72) throw new Problem("That password is too long.");
        if (chosen.equals(current)) throw new Problem("Choose a password you have not used here.");
        jdbc.sql("UPDATE users SET password_hash = ?, must_change = FALSE, version = version + 1 WHERE id = ?")
                .params(encoder.encode(chosen), id).update();
    }

    private String randomPassword() {
        StringBuilder password = new StringBuilder();
        for (int i = 0; i < 12; i++) password.append(LETTERS.charAt(random.nextInt(LETTERS.length())));
        return password.toString();
    }

    private static String clean(String username) {
        return username == null ? "" : username.strip().toLowerCase(Locale.ROOT);
    }
}
