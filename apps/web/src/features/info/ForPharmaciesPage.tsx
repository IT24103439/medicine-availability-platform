import { useEffect } from 'react';
import { Link } from 'react-router';
import { FRESHNESS_WINDOW_HOURS } from '../../shared/api/availability';
import controls from '../../shared/ui/controls.module.css';
import { CounterIllustration } from './CounterIllustration';
import styles from './InfoPage.module.css';

const STEPS = [
  {
    title: 'Register your pharmacy',
    text: 'Sign in and enter the pharmacy name, address, town and phone number. One staff account manages one pharmacy.',
  },
  {
    title: 'Wait for approval',
    text: 'An administrator checks the registration. Your pharmacy appears in search only after it is approved.',
  },
  {
    title: 'Choose your medicines',
    text: 'Pick the medicines you stock from the shared catalogue and mark each one available or not available.',
  },
  {
    title: 'Confirm regularly',
    text: `Confirm each status at least every ${FRESHNESS_WINDOW_HOURS} hours, even when nothing has changed. After that it shows as unknown.`,
  },
];

export function ForPharmaciesPage() {
  useEffect(() => {
    document.title = 'For pharmacies | Medicine Availability Finder';
  }, []);

  return (
    <>
      <section className={styles.band} aria-labelledby="pharmacies-heading">
        <div className={styles.bandInner}>
          <h1 id="pharmacies-heading" className={styles.heading}>
            Keep your pharmacy's stock visible to people nearby
          </h1>
          <p className={styles.lede}>
            Listing is free. You update your own availability by hand; no stock system is needed and quantities are never
            shown.
          </p>
        </div>
      </section>
      <div className={styles.body}>
        <section aria-labelledby="steps-heading" className={styles.section}>
          <h2 id="steps-heading" className={styles.sectionHeading}>
            How it works
          </h2>
          <ol className={styles.steps}>
            {STEPS.map((step, index) => (
              <li key={step.title} className={styles.step}>
                <span className={styles.stepNumber} aria-hidden="true">
                  {index + 1}
                </span>
                <div className={styles.stepBody}>
                  <h3 className={styles.stepTitle}>{step.title}</h3>
                  <p className={styles.stepText}>{step.text}</p>
                </div>
              </li>
            ))}
          </ol>
        </section>
        <div className={styles.aside}>
          <div className={styles.art}>
            <CounterIllustration />
          </div>
          <section aria-labelledby="signin-heading" className={styles.notice}>
            <h2 id="signin-heading" className={styles.sectionHeading}>
              Ready to list your pharmacy?
            </h2>
            <p>Register your pharmacy, or check where your registration stands.</p>
            <Link to="/my-pharmacy" className={controls.primary}>
              Register or check your pharmacy
            </Link>
          </section>
        </div>
      </div>
    </>
  );
}
