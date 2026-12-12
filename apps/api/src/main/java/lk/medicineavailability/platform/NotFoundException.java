package lk.medicineavailability.platform;

/**
 * Thrown by a service when a requested record does not exist or is not visible to the caller.
 * The global handler turns it into a 404 response carrying the given stable code.
 */
public class NotFoundException extends RuntimeException {

    private final String code;

    public NotFoundException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
