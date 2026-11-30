package gov.mib.aims.backend.controller.security.model;

import gov.mib.aims.backend.generated.model.SignInRequest;

public enum SecurityActor {
    OPERATOR("operator", "operator"),
    ANALYST("analyst", "analyst"),
    ADMIN("admin", "admin"),
    AGENT("agent", "agent"),
    STOREKEEPER("storekeeper", "storekeeper"),
    TENDER_MANAGER("tender_manager", "admin"),
    MANAGEMENT("management", "admin"),
    PRISON_GUARD("prison_guard", "admin"),
    CLEANER("cleaner", "cleaner"),
    ANONYMOUS(null, null);

    private final String login;
    private final String password;

    private SecurityActor(String login, String password) {
        this.login = login;
        this.password = password;
    }

    public SignInRequest credentials() {
        if (this == ANONYMOUS) {
            throw new IllegalStateException("Анонимный запрос не использует учётную запись");
        }
        return new SignInRequest(login, password);
    }
}
