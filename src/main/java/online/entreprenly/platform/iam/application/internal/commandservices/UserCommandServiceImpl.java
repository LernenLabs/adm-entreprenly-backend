package online.entreprenly.platform.iam.application.internal.commandservices;

import online.entreprenly.platform.iam.application.commandservices.UserCommandService;
import online.entreprenly.platform.iam.application.internal.outboundservices.hashing.HashingService;
import online.entreprenly.platform.iam.application.internal.outboundservices.tokens.TokenService;
import online.entreprenly.platform.iam.domain.model.aggregates.User;
import online.entreprenly.platform.iam.domain.model.commands.ChangePasswordCommand;
import online.entreprenly.platform.iam.domain.model.commands.SignInCommand;
import online.entreprenly.platform.iam.domain.model.commands.SignUpCommand;
import online.entreprenly.platform.iam.domain.model.commands.SignUpCustomerCommand;
import online.entreprenly.platform.iam.domain.model.events.UserSignedUpEvent;
import online.entreprenly.platform.iam.domain.model.valueobjects.Roles;
import online.entreprenly.platform.iam.domain.repositories.RoleRepository;
import online.entreprenly.platform.iam.domain.repositories.UserRepository;
import online.entreprenly.platform.shared.application.result.ApplicationError;
import online.entreprenly.platform.shared.application.result.Result;
import org.apache.commons.lang3.tuple.ImmutablePair;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

/**
 * User command service implementation.
 */
@Service
public class UserCommandServiceImpl implements UserCommandService {

    private final UserRepository userRepository;
    private final HashingService hashingService;
    private final TokenService tokenService;
    private final RoleRepository roleRepository;
    private final ApplicationEventPublisher eventPublisher;

    public UserCommandServiceImpl(
            UserRepository userRepository,
            HashingService hashingService,
            TokenService tokenService,
            RoleRepository roleRepository,
            ApplicationEventPublisher eventPublisher) {
        this.userRepository = userRepository;
        this.hashingService = hashingService;
        this.tokenService = tokenService;
        this.roleRepository = roleRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public Result<ImmutablePair<User, String>, ApplicationError> handle(SignInCommand command) {
        var user = userRepository.findByEmail(command.email());
        if (user.isEmpty()) {
            return Result.failure(ApplicationError.notFound("User", command.email()));
        }
        if (!hashingService.matches(command.password(), user.get().getPassword())) {
            return Result.failure(ApplicationError.validationError("credentials", "Invalid email or password"));
        }
        var token = tokenService.generateToken(user.get());
        return Result.success(ImmutablePair.of(user.get(), token));
    }

    @Override
    public Result<User, ApplicationError> handle(SignUpCommand command) {
        if (userRepository.existsByEmail(command.email())) {
            return Result.failure(ApplicationError.conflict("User", "Email already exists"));
        }

        var defaultRole = roleRepository.findByName(Roles.ROLE_USER);
        if (defaultRole.isEmpty()) {
            return Result.failure(ApplicationError.notFound("Role", Roles.ROLE_USER.name()));
        }

        var user = new User(command.email(), hashingService.encode(command.password()), java.util.List.of(defaultRole.get()));
        userRepository.save(user);
        return userRepository.findByEmail(command.email())
                .<Result<User, ApplicationError>>map(savedUser -> {
                    eventPublisher.publishEvent(new UserSignedUpEvent(savedUser.getId(), savedUser.getEmail(),
                            command.firstName(), command.lastName(), command.phone(), command.timezone()));
                    return Result.success(savedUser);
                })
                .orElseGet(() -> Result.failure(ApplicationError.unexpected("sign-up", "Created user could not be reloaded")));
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public Result<User, ApplicationError> handle(SignUpCustomerCommand command) {
        var email = command.email().strip().toLowerCase(java.util.Locale.ROOT);
        if (!SignUpCustomerCommand.CURRENT_TERMS_VERSION.equals(command.termsVersion())) {
            return Result.failure(ApplicationError.validationError("termsVersion", "Accept the current customer terms"));
        }
        if (command.password().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            return Result.failure(ApplicationError.validationError("password", "Password exceeds 72 bytes"));
        }
        if (userRepository.existsByEmail(email)) {
            return Result.failure(ApplicationError.conflict("User", "Email already exists"));
        }

        var phone = normalizePhone(command.phone());
        boolean hasContact = command.name() != null || command.lastName() != null || phone != null;
        if (hasContact && !validContact(command.name(), command.lastName(), phone)) {
            return Result.failure(ApplicationError.validationError("contact", "Enter a name, surname and valid phone"));
        }
        var customer = new User(email, hashingService.encode(command.password()));
        if (hasContact) {
            customer.setCustomerName(command.name().strip());
            customer.setCustomerLastName(command.lastName().strip());
            customer.setCustomerPhone(phone);
        }
        customer.setCustomerTermsVersion(command.termsVersion());
        customer.setCustomerTermsAcceptedAt(java.time.Instant.now());
        return Result.success(userRepository.save(customer));
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public Result<User, ApplicationError> updateCustomerProfile(String email, String name, String lastName, String phone) {
        if (!validName(name)) {
            return Result.failure(ApplicationError.validationError("name", "Enter a name of up to 80 characters"));
        }
        var normalizedPhone = normalizePhone(phone);
        boolean updatesContact = lastName != null || phone != null;
        if (updatesContact && !validContact(name, lastName, normalizedPhone)) {
            return Result.failure(ApplicationError.validationError("contact", "Enter a name, surname and valid phone"));
        }
        return userRepository.findByEmailForUpdate(email).filter(User::isCustomer)
                .<Result<User, ApplicationError>>map(user -> {
                    user.setCustomerName(name.strip());
                    if (updatesContact) {
                        user.setCustomerLastName(lastName.strip());
                        user.setCustomerPhone(normalizedPhone);
                    }
                    return Result.success(userRepository.save(user));
                })
                .orElseGet(() -> Result.failure(ApplicationError.notFound("Customer", email)));
    }

    private static boolean validName(String name) {
        return name != null && !name.isBlank() && name.strip().length() <= 80;
    }

    private static String normalizePhone(String phone) {
        return phone == null ? null : phone.replaceAll("[\\s().-]", "");
    }

    private static boolean validContact(String name, String lastName, String phone) {
        return validName(name) && validName(lastName)
                && phone != null && phone.matches("\\+?[0-9]{7,15}");
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public Result<User, ApplicationError> handle(ChangePasswordCommand command) {
        var user = userRepository.findByEmailForUpdate(command.email());
        if (user.isEmpty()) {
            return Result.failure(ApplicationError.notFound("User", command.email()));
        }
        if (command.currentPassword().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72
                || !hashingService.matches(command.currentPassword(), user.get().getPassword())) {
            return Result.failure(ApplicationError.validationError("currentPassword", "Current password is incorrect"));
        }
        var session = tokenService.activeSessionId(command.token(), user.get());
        if (session.isEmpty()) {
            return Result.failure(ApplicationError.validationError("session", "Sign in again to change the password"));
        }
        if (command.newPassword().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            return Result.failure(ApplicationError.validationError("newPassword", "Password exceeds 72 bytes"));
        }
        user.get().setPassword(hashingService.encode(command.newPassword()));
        user.get().setSessionVersion(user.get().getSessionVersion() + 1);
        user.get().setRetainedSessionId(session.get());
        return Result.success(userRepository.save(user.get()));
    }

}
