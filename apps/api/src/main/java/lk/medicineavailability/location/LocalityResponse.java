package lk.medicineavailability.location;

/** A town or city that a pharmacy can be registered in. */
public record LocalityResponse(Long id, String name, String districtName) {
}
