import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { useEffect, useRef, useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router';
import { ApiError } from '../../shared/api/client';
import { formatMedicine } from '../../shared/api/availability';
import { useSlowStart } from '../../shared/api/useSlowStart';
import { Freshness } from '../../shared/ui/Freshness';
import { LoadingPanel, MessagePanel } from '../../shared/ui/StatePanel';
import { StatusLabel } from '../../shared/ui/StatusLabel';
import controls from '../../shared/ui/controls.module.css';
import { ReportForm } from '../report/ReportForm';
import type { ReportMedicine } from '../report/ReportForm';
import { getPharmacy, getPharmacyAvailability } from './pharmacyApi';
import type { PharmacyAvailability, PharmacyDetails } from './pharmacyApi';
import styles from './PharmacyPage.module.css';

export function PharmacyPage() {
  const { pharmacyId = '' } = useParams();
  const query = useQuery({
    queryKey: ['pharmacy', pharmacyId],
    queryFn: ({ signal }) => getPharmacy(pharmacyId, signal),
  });
  const isSlow = useSlowStart(query.isPending);

  useEffect(() => {
    if (query.data) {
      document.title = `${query.data.name} | Medicine Availability Finder`;
    }
  }, [query.data]);

  if (query.isPending) {
    return (
      <div className={styles.statePage}>
        <BackLink />
        <LoadingPanel isSlow={isSlow} what="pharmacy details" />
      </div>
    );
  }

  if (query.isError) {
    // The API answers 400 for an address that is not a valid id. Retrying cannot help, so it reads as not listed.
    const notFound = query.error instanceof ApiError && (query.error.status === 404 || query.error.status === 400);
    const rateLimited = query.error instanceof ApiError && query.error.isRateLimited;
    return (
      <div className={styles.statePage}>
        <BackLink />
        {notFound ? (
          <MessagePanel title="This pharmacy is not listed">
            <p>It may have been removed or is not approved yet. Search again to find another pharmacy.</p>
          </MessagePanel>
        ) : (
          <MessagePanel
            tone="error"
            title={rateLimited ? 'Too many requests in a short time' : 'The pharmacy details could not be loaded'}
            onRetry={() => void query.refetch()}
          >
            <p>{rateLimited ? 'Wait a minute, then try again.' : 'Check your connection and try again.'}</p>
          </MessagePanel>
        )}
      </div>
    );
  }

  return <PharmacyView pharmacy={query.data} />;
}

function BackLink() {
  const location = useLocation();
  const navigate = useNavigate();
  const cameFromSearch = (location.state as { fromSearch?: boolean } | null)?.fromSearch === true;

  if (cameFromSearch) {
    return (
      <button type="button" className={styles.back} onClick={() => void navigate(-1)}>
        <BackIcon />
        Back to results
      </button>
    );
  }
  return (
    <Link to="/" className={styles.back}>
      <BackIcon />
      Find a medicine
    </Link>
  );
}

function BackIcon() {
  return (
    <svg viewBox="0 0 20 20" aria-hidden="true" className={styles.backIcon}>
      <path d="M13 4l-6 6 6 6" />
    </svg>
  );
}

function PharmacyView({ pharmacy }: { pharmacy: PharmacyDetails }) {
  const [reportMedicine, setReportMedicine] = useState<ReportMedicine | null>(null);
  const reportRef = useRef<HTMLElement>(null);

  function reportAbout(item: PharmacyAvailability) {
    setReportMedicine({
      id: item.medicineId,
      label: formatMedicine(item.medicineName, item.strength, item.dosageForm),
    });
    reportRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' });
    reportRef.current?.querySelector<HTMLElement>('textarea')?.focus({ preventScroll: true });
  }

  return (
    <>
      <section className={styles.band} aria-labelledby="pharmacy-heading">
        <div className={styles.bandInner}>
          <BackLink />
          <div className={styles.identity}>
            <h1 id="pharmacy-heading" className={styles.name}>
              {pharmacy.name}
            </h1>
            <p className={styles.place}>
              {pharmacy.localityName}, {pharmacy.districtName} District
            </p>
          </div>
          <dl className={styles.facts}>
            <div className={styles.fact}>
              <dt>Address</dt>
              <dd>{pharmacy.address}</dd>
            </div>
            <div className={styles.fact}>
              <dt>Phone</dt>
              <dd>
                {pharmacy.phone ? (
                  <a className={`${controls.primary} ${controls.primaryOnBrand} ${styles.call}`} href={`tel:${pharmacy.phone.replace(/\s+/g, '')}`}>
                    <PhoneIcon />
                    Call {pharmacy.phone}
                  </a>
                ) : (
                  'Not listed'
                )}
              </dd>
            </div>
          </dl>
        </div>
      </section>
      <div className={styles.body}>
        <AvailabilitySection pharmacyId={pharmacy.id} onReport={reportAbout} />
        <section ref={reportRef} className={styles.report} aria-labelledby="report-heading">
          <h2 id="report-heading" className={styles.sectionHeading}>
            Report a mistake
          </h2>
          <ReportForm
            pharmacyId={pharmacy.id}
            medicine={reportMedicine}
            onClearMedicine={() => setReportMedicine(null)}
          />
        </section>
      </div>
    </>
  );
}

function PhoneIcon() {
  return (
    <svg viewBox="0 0 20 20" aria-hidden="true" className={styles.phoneIcon}>
      <path d="M5.5 2.5h3l1.5 4-2 1.25a9 9 0 0 0 4.25 4.25L13.5 10l4 1.5v3a2 2 0 0 1-2 2A13 13 0 0 1 3.5 4.5a2 2 0 0 1 2-2z" />
    </svg>
  );
}

interface AvailabilitySectionProps {
  pharmacyId: string;
  onReport: (item: PharmacyAvailability) => void;
}

function AvailabilitySection({ pharmacyId, onReport }: AvailabilitySectionProps) {
  const [page, setPage] = useState(0);
  const query = useQuery({
    queryKey: ['pharmacy-availability', pharmacyId, page],
    queryFn: ({ signal }) => getPharmacyAvailability(pharmacyId, page, signal),
    placeholderData: keepPreviousData,
  });
  const isSlow = useSlowStart(query.isPending);

  return (
    <section className={styles.availability} aria-labelledby="availability-heading">
      <div className={styles.sectionHeader}>
        <h2 id="availability-heading" className={styles.sectionHeading}>
          Medicines listed
        </h2>
        <p className={styles.sectionNote}>As confirmed by the pharmacy. Call to check before you travel.</p>
      </div>
      {query.isPending && <LoadingPanel isSlow={isSlow} what="medicines" />}
      {query.isError && (
        <MessagePanel tone="error" title="The medicine list could not be loaded" onRetry={() => void query.refetch()} />
      )}
      {query.isSuccess && query.data.totalElements === 0 && (
        <MessagePanel title="No medicines listed yet">
          <p>This pharmacy has not confirmed any medicines so far.</p>
        </MessagePanel>
      )}
      {query.isSuccess && query.data.totalElements > 0 && (
        <>
          <ul className={`${styles.medicines} ${query.isPlaceholderData ? styles.stale : ''}`}>
            {query.data.content.map((item) => {
              const label = formatMedicine(item.medicineName, item.strength, item.dosageForm);
              return (
                <li key={item.medicineId} className={styles.medicine}>
                  <p className={styles.medicineName}>{label}</p>
                  <div className={styles.medicineStatus}>
                    <StatusLabel status={item.status} />
                  </div>
                  <div className={styles.medicineFreshness}>
                    <Freshness status={item.status} lastConfirmedAt={item.lastConfirmedAt} />
                  </div>
                  <button type="button" className={styles.reportLink} onClick={() => onReport(item)}>
                    Wrong?<span className="visually-hidden"> Report a mistake about {label}</span>
                  </button>
                </li>
              );
            })}
          </ul>
          {query.data.totalPages > 1 && (
            <nav className={styles.pager} aria-label="Medicine list pages">
              <button
                type="button"
                className={controls.secondary}
                disabled={page === 0 || query.isFetching}
                onClick={() => setPage(page - 1)}
              >
                Previous page
              </button>
              <span className={styles.pageOf}>
                Page {page + 1} of {query.data.totalPages}
              </span>
              <button
                type="button"
                className={controls.secondary}
                disabled={page + 1 >= query.data.totalPages || query.isFetching}
                onClick={() => setPage(page + 1)}
              >
                Next page
              </button>
            </nav>
          )}
        </>
      )}
    </section>
  );
}
