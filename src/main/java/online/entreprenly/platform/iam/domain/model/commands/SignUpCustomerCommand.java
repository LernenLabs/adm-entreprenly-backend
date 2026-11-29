package online.entreprenly.platform.iam.domain.model.commands;

public record SignUpCustomerCommand(String email, String password, String termsVersion,
                                    String name, String lastName, String phone) {
    public static final String CURRENT_TERMS_VERSION = "1";
}
