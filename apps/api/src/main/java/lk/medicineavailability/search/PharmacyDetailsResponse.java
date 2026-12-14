package lk.medicineavailability.search;

import java.util.UUID;

/** The public details of an approved pharmacy. */
public record PharmacyDetailsResponse(
        UUID id, String name, String address, String phone, String localityName, String districtName) {
}
