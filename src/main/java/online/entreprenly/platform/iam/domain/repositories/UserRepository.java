package online.entreprenly.platform.iam.domain.repositories;

import online.entreprenly.platform.iam.domain.model.aggregates.User;

import java.util.List;
import java.util.Optional;

/**
 * IAM user repository port.
 */
public interface UserRepository {
    Optional<User> findById(Long id);

    Optional<User> findByEmail(String email);
    Optional<User> findByEmailForUpdate(String email);
    Optional<User> findByOwnerEmail(String email);

    List<User> findAll();
    List<User> findAllById(Iterable<Long> ids);

    User save(User user);

    boolean existsByEmail(String email);
}
