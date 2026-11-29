package online.entreprenly.platform.iam.application.commandservices;

import online.entreprenly.platform.iam.domain.model.aggregates.User;
import online.entreprenly.platform.iam.domain.model.commands.ChangePasswordCommand;
import online.entreprenly.platform.iam.domain.model.commands.SignInCommand;
import online.entreprenly.platform.iam.domain.model.commands.SignUpCommand;
import online.entreprenly.platform.iam.domain.model.commands.SignUpCustomerCommand;
import online.entreprenly.platform.shared.application.result.ApplicationError;
import online.entreprenly.platform.shared.application.result.Result;
import org.apache.commons.lang3.tuple.ImmutablePair;

/**
 * Application service contract for IAM user commands.
 */
public interface UserCommandService {
    Result<User, ApplicationError> handle(SignUpCustomerCommand command);

    Result<User, ApplicationError> updateCustomerProfile(String email, String name, String lastName, String phone);

    /**
     * Handles user sign-in.
     *
     * @param command sign-in command
     * @return authenticated user and token pair, or an application error
     */
    Result<ImmutablePair<User, String>, ApplicationError> handle(SignInCommand command);

    /**
     * Handles user sign-up.
     *
     * @param command sign-up command
     * @return created user aggregate, or an application error
     */
    Result<User, ApplicationError> handle(SignUpCommand command);

    /**
     * Handles a password change for an authenticated user.
     *
     * @param command change-password command
     * @return the updated user aggregate, or an application error
     */
    Result<User, ApplicationError> handle(ChangePasswordCommand command);

}
