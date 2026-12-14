package lk.medicineavailability.platform;

/** Thrown by a service when the request conflicts with the current state of the data. Becomes a 409. */
public class ConflictException extends RuntimeException {

    private final String code;

    public ConflictException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
