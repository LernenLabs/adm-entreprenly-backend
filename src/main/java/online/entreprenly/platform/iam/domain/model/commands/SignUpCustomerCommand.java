package online.entreprenly.platform.iam.domain.model.commands;

public record SignUpCustomerCommand(String email, String password, String termsVersion) {
    public static final String CURRENT_TERMS_VERSION = "1";
}
