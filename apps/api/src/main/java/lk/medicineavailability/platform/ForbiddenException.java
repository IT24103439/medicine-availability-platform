package lk.medicineavailability.platform;

/** Thrown by a service when the signed-in person's role does not allow the operation. Becomes a 403. */
public class ForbiddenException extends RuntimeException {

    private final String code;

    public ForbiddenException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
