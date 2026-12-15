package lk.medicineavailability.pharmacy;

import static lk.medicineavailability.pharmacy.PharmacyStatus.APPROVED;
import static lk.medicineavailability.pharmacy.PharmacyStatus.PENDING;
import static lk.medicineavailability.pharmacy.PharmacyStatus.REJECTED;
import static lk.medicineavailability.pharmacy.PharmacyStatus.SUSPENDED;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Test;

class PharmacyStatusTest {

    @Test
    void aPendingPharmacyCanBeApprovedOrRejectedOnly() {
        assertThat(PENDING.canMoveTo(APPROVED)).isTrue();
        assertThat(PENDING.canMoveTo(REJECTED)).isTrue();
        assertThat(PENDING.canMoveTo(SUSPENDED)).isFalse();
        assertThat(PENDING.canMoveTo(PENDING)).isFalse();
    }

    @Test
    void anApprovedPharmacyCanOnlyBeSuspended() {
        assertThat(APPROVED.canMoveTo(SUSPENDED)).isTrue();
        assertThat(Set.of(PENDING, APPROVED, REJECTED)).noneMatch(APPROVED::canMoveTo);
    }

    @Test
    void aSuspendedPharmacyCanOnlyBeReinstated() {
        assertThat(SUSPENDED.canMoveTo(APPROVED)).isTrue();
        assertThat(Set.of(PENDING, REJECTED, SUSPENDED)).noneMatch(SUSPENDED::canMoveTo);
    }

    @Test
    void aRejectedPharmacyCanBeApprovedOnAppealButNothingElse() {
        assertThat(REJECTED.canMoveTo(APPROVED)).isTrue();
        assertThat(Set.of(PENDING, REJECTED, SUSPENDED)).noneMatch(REJECTED::canMoveTo);
    }

    @Test
    void theOwnerMayEditOnlyWhilePendingOrAfterARejection() {
        assertThat(PENDING.ownerMayEdit()).isTrue();
        assertThat(REJECTED.ownerMayEdit()).isTrue();
        assertThat(APPROVED.ownerMayEdit()).isFalse();
        assertThat(SUSPENDED.ownerMayEdit()).isFalse();
    }
}
