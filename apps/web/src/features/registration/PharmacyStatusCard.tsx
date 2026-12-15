import { Link } from 'react-router';
import controls from '../../shared/ui/controls.module.css';
import type { MyPharmacy, PharmacyReviewStatus } from './registrationApi';
import styles from './MyPharmacyPage.module.css';

const SUMMARY: Record<PharmacyReviewStatus, { title: string; text: string }> = {
  PENDING: {
    title: 'Waiting for approval',
    text: 'An administrator is checking your registration. Your pharmacy does not appear in search until it is approved.',
  },
  APPROVED: {
    title: 'Approved and listed',
    text: 'Your pharmacy appears in search results.',
  },
  REJECTED: {
    title: 'Not approved',
    text: 'An administrator did not approve this registration.',
  },
  SUSPENDED: {
    title: 'Suspended',
    text: 'Your pharmacy is hidden from search for now. Contact the administrators to ask why.',
  },
};

/** What the person's registration looks like to them. The public never sees pending or rejected pharmacies. */
export function PharmacyStatusCard({ pharmacy, onEdit }: { pharmacy: MyPharmacy; onEdit: () => void }) {
  const summary = SUMMARY[pharmacy.status];
  return (
    <section className={styles.card} aria-labelledby="pharmacy-status-heading">
      <h2 id="pharmacy-status-heading" className={styles.cardTitle}>
        {summary.title}
      </h2>
      <p>{summary.text}</p>
      {pharmacy.status === 'REJECTED' && pharmacy.rejectionReason && (
        <p className={styles.reason}>
          <strong>Reason: </strong>
          {pharmacy.rejectionReason}
        </p>
      )}
      <div className={styles.details}>
        <p className={styles.detailName}>{pharmacy.name}</p>
        <p>{pharmacy.address}</p>
        {pharmacy.localityName && (
          <p>{pharmacy.districtName ? `${pharmacy.localityName}, ${pharmacy.districtName}` : pharmacy.localityName}</p>
        )}
        {pharmacy.phone && <p>{pharmacy.phone}</p>}
      </div>
      {pharmacy.status === 'APPROVED' && (
        <Link to="/my-pharmacy/medicines" className={styles.submit}>
          Manage my medicines
        </Link>
      )}
      {(pharmacy.status === 'PENDING' || pharmacy.status === 'REJECTED') && (
        <button type="button" className={`${controls.secondary} ${styles.submit}`} onClick={onEdit}>
          {pharmacy.status === 'REJECTED' ? 'Edit and resubmit' : 'Edit details'}
        </button>
      )}
    </section>
  );
}
