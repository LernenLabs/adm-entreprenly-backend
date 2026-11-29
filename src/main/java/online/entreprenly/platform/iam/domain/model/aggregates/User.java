package online.entreprenly.platform.iam.domain.model.aggregates;

import online.entreprenly.platform.iam.domain.model.entities.Role;
import online.entreprenly.platform.shared.domain.model.aggregates.AbstractDomainAggregateRoot;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * User aggregate root.
 */
@Getter
public class User extends AbstractDomainAggregateRoot<User> {

    @Setter
    private Long id;
    @Setter
    private String email;
    @Setter
    private String merchantOwnerEmail;
    @Setter
    private Instant emailVerifiedAt;
    @Setter
    private String customerTermsVersion;
    @Setter
    private Instant customerTermsAcceptedAt;
    @Setter
    private String customerName;
    @Setter
    private String customerLastName;
    @Setter
    private String customerPhone;
    @Setter
    private String password;
    @Setter
    private long sessionVersion;
    @Setter
    private String retainedSessionId;
    @Setter
    private Set<Role> roles;

    public User() {
        this.roles = new HashSet<>();
    }

    public User(String email, String password) {
        this.email = email;
        this.password = password;
        this.roles = new HashSet<>();
    }

    public User(String email, String password, List<Role> roles) {
        this(email, password);
        addRoles(roles);
    }

    /**
     * Add a role to the user.
     *
     * @param role the role to add
     * @return the user with the added role
     */
    public User addRole(Role role) {
        this.roles.add(role);
        return this;
    }

    /**
     * Add a list of roles to the user.
     *
     * @param roles the list of roles to add
     * @return the user with the added roles
     */
    public User addRoles(List<Role> roles) {
        var validatedRoleSet = Role.validateRoleSet(roles);
        this.roles.addAll(validatedRoleSet);
        return this;
    }

    public boolean isCustomer() {
        return customerTermsAcceptedAt != null;
    }

    public String ownerEmail() {
        return merchantOwnerEmail == null ? email : merchantOwnerEmail;
    }
}