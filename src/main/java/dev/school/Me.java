package dev.school;

import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

/** The person signed in. */
public class Me implements UserDetails, CredentialsContainer {
    final long id;
    final int version;
    private final String username;
    private final String name;
    private final Role role;
    private final boolean active;
    private final boolean locked;
    private String passwordHash;

    Me(long id, String username, String passwordHash, String name, Role role, boolean active, boolean locked, int version) {
        this.id = id;
        this.username = username;
        this.passwordHash = passwordHash;
        this.name = name;
        this.role = role;
        this.active = active;
        this.locked = locked;
        this.version = version;
    }

    public String getName() {
        return name;
    }

    public String getRole() {
        return role.name();
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public boolean isAccountNonLocked() {
        return !locked;
    }

    @Override
    public boolean isEnabled() {
        return active;
    }

    @Override
    public void eraseCredentials() {
        passwordHash = null;
    }
}
