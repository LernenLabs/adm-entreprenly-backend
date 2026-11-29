package online.entreprenly.platform.iam.interfaces.rest;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import online.entreprenly.platform.iam.application.commandservices.UserCommandService;
import online.entreprenly.platform.iam.application.queryservices.UserQueryService;
import online.entreprenly.platform.iam.domain.model.aggregates.User;
import online.entreprenly.platform.iam.domain.model.queries.GetUserByEmailQuery;
import online.entreprenly.platform.shared.interfaces.rest.transform.ResponseEntityAssembler;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/customers/me")
public class CustomerAccountController {
    private final UserCommandService commands;
    private final UserQueryService queries;

    public CustomerAccountController(UserCommandService commands, UserQueryService queries) {
        this.commands = commands;
        this.queries = queries;
    }

    @GetMapping
    public ResponseEntity<CustomerAccount> get(Authentication authentication) {
        return queries.handle(new GetUserByEmailQuery(authentication.getName()))
                .filter(User::isCustomer)
                .map(CustomerAccount::from)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PutMapping
    public ResponseEntity<?> update(Authentication authentication, @Valid @RequestBody UpdateProfile request) {
        return ResponseEntityAssembler.toResponseEntityFromResult(
                commands.updateCustomerProfile(authentication.getName(), request.name(), request.lastName(), request.phone()),
                CustomerAccount::from, HttpStatus.OK);
    }

    public record UpdateProfile(@NotBlank @Size(max = 80) String name,
                                @Size(max = 80) String lastName, @Size(max = 40) String phone) {}

    public record CustomerAccount(String email, String name, String lastName, String phone) {
        static CustomerAccount from(User user) {
            return new CustomerAccount(user.getEmail(), blankIfMissing(user.getCustomerName()),
                    blankIfMissing(user.getCustomerLastName()), blankIfMissing(user.getCustomerPhone()));
        }

        private static String blankIfMissing(String value) {
            return value == null ? "" : value;
        }
    }
}
