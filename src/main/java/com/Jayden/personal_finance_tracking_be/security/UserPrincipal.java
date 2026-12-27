package com.Jayden.personal_finance_tracking_be.security;

import com.Jayden.personal_finance_tracking_be.user.entity.User;
import com.Jayden.personal_finance_tracking_be.user.entity.UserRole;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

@Getter
public class UserPrincipal implements UserDetails {

    private static final List<GrantedAuthority> USER_AUTHORITIES =
            List.of(new SimpleGrantedAuthority("ROLE_USER"));
    private static final List<GrantedAuthority> SUPERADMIN_AUTHORITIES = List.of(
            new SimpleGrantedAuthority("ROLE_SUPERADMIN"),
            new SimpleGrantedAuthority("ROLE_USER")
    );

    private final UUID id;
    private final String email;
    private final String passwordHash;
    private final String displayName;
    private final UserRole role;
    private final boolean active;

    public UserPrincipal(UUID id, String email, String passwordHash, String displayName) {
        this(id, email, passwordHash, displayName, UserRole.USER, true);
    }

    public UserPrincipal(
            UUID id,
            String email,
            String passwordHash,
            String displayName,
            UserRole role,
            boolean active
    ) {
        this.id = id;
        this.email = email;
        this.passwordHash = passwordHash;
        this.displayName = displayName;
        this.role = role != null ? role : UserRole.USER;
        this.active = active;
    }

    public static UserPrincipal from(User user) {
        return new UserPrincipal(
                user.getId(),
                user.getEmail(),
                user.getPasswordHash(),
                user.getDisplayName(),
                user.getRole(),
                user.isActive()
        );
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return role == UserRole.SUPERADMIN ? SUPERADMIN_AUTHORITIES : USER_AUTHORITIES;
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isEnabled() {
        return active;
    }
}
