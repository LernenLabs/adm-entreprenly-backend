package online.entreprenly.platform.iam.infrastructure.persistence.jpa.assemblers;

import online.entreprenly.platform.iam.domain.model.aggregates.User;
import online.entreprenly.platform.iam.infrastructure.persistence.jpa.entities.UserPersistenceEntity;

import java.util.HashSet;

/**
 * Static assembler between IAM user domain and persistence representations.
 */
public final class UserPersistenceAssembler {

    private UserPersistenceAssembler() {
    }

    public static User toDomainFromPersistence(UserPersistenceEntity entity) {
        if (entity == null) return null;
        var domain = new User();
        domain.setId(entity.getId());
        domain.setEmail(entity.getEmail());
        domain.setMerchantOwnerEmail(entity.getMerchantOwnerEmail());
        domain.setEmailVerifiedAt(entity.getEmailVerifiedAt());
        domain.setCustomerTermsVersion(entity.getCustomerTermsVersion());
        domain.setCustomerTermsAcceptedAt(entity.getCustomerTermsAcceptedAt());
        domain.setCustomerName(entity.getCustomerName());
        domain.setCustomerLastName(entity.getCustomerLastName());
        domain.setCustomerPhone(entity.getCustomerPhone());
        domain.setPassword(entity.getPassword());
        domain.setSessionVersion(entity.getSessionVersion());
        domain.setRetainedSessionId(entity.getRetainedSessionId());
        domain.setRoles(entity.getRoles().stream()
                .map(RolePersistenceAssembler::toDomainFromPersistence)
                .collect(java.util.stream.Collectors.toSet()));
        return domain;
    }

    public static UserPersistenceEntity toPersistenceFromDomain(User user) {
        if (user == null) return null;
        var entity = new UserPersistenceEntity();
        // Only set ID if the user is being updated (has a non-null ID)
        // For new users, leave ID null to allow JPA to generate it
        if (user.getId() != null) {
            entity.setId(user.getId());
        }
        entity.setEmail(user.getEmail());
        entity.setMerchantOwnerEmail(user.getMerchantOwnerEmail());
        entity.setEmailVerifiedAt(user.getEmailVerifiedAt());
        entity.setCustomerTermsVersion(user.getCustomerTermsVersion());
        entity.setCustomerTermsAcceptedAt(user.getCustomerTermsAcceptedAt());
        entity.setCustomerName(user.getCustomerName());
        entity.setCustomerLastName(user.getCustomerLastName());
        entity.setCustomerPhone(user.getCustomerPhone());
        entity.setPassword(user.getPassword());
        entity.setSessionVersion(user.getSessionVersion());
        entity.setRetainedSessionId(user.getRetainedSessionId());
        entity.setRoles(user.getRoles() == null
                ? new HashSet<>()
                : user.getRoles().stream()
                .map(RolePersistenceAssembler::toPersistenceFromDomain)
                .collect(java.util.stream.Collectors.toSet()));
        return entity;
    }
}
