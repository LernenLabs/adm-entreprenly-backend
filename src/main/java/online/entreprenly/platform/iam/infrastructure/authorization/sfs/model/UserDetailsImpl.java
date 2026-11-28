package online.entreprenly.platform.iam.infrastructure.authorization.sfs.model;

import online.entreprenly.platform.iam.domain.model.aggregates.User;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.stream.Collectors;

/**
 * This class is responsible for providing the user details to the Spring Security framework.
 * It implements the UserDetails interface.
 */
@Getter
@EqualsAndHashCode
public class UserDetailsImpl implements UserDetails {

    private final String username;
    private final String merchantOwnerEmail;
    @JsonIgnore
    private final String password;
    private final boolean accountNonExpired;
    private final boolean accountNonLocked;
    private final boolean credentialsNonExpired;
    private final boolean enabled;
    private final Collection<? extends GrantedAuthority> authorities;

    /**
     * This constructor initializes the UserDetailsImpl object.
     * @param username The username.
     * @param password The password.
     * @param authorities The authorities.
     */
    private UserDetailsImpl(String username, String merchantOwnerEmail, String password,
            Collection<? extends GrantedAuthority> authorities) {
        this.username = username;
        this.merchantOwnerEmail = merchantOwnerEmail;
        this.password = password;
        this.authorities = authorities;
        this.accountNonExpired = true;
        this.accountNonLocked = true;
        this.credentialsNonExpired = true;
        this.enabled = true;
    }

    public static String ownerEmail(UserDetails principal) {
        return principal instanceof UserDetailsImpl user ? user.merchantOwnerEmail : principal.getUsername();
    }

    public static UserDetailsImpl build(User user) {
        var authorities = user.isCustomer()
                ? java.util.List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER"))
                : user.getRoles().stream()
                        .map(role -> role.getName().name())
                        .map(SimpleGrantedAuthority::new)
                        .collect(Collectors.toList());
        return new UserDetailsImpl(
                user.getEmail(),
                user.ownerEmail(),
                user.getPassword(),
                authorities);
    }

}
