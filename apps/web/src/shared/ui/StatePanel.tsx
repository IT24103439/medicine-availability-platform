import type { ReactNode } from 'react';
import styles from './StatePanel.module.css';

interface LoadingPanelProps {
  isSlow: boolean;
  what: string;
}

/** Waiting state. After a few seconds it explains that the service may be starting up. */
export function LoadingPanel({ isSlow, what }: LoadingPanelProps) {
  return (
    <div className={styles.panel} role="status" aria-live="polite">
      <span className={styles.pulse} aria-hidden="true" />
      <div className={styles.body}>
        <p className={styles.title}>{isSlow ? 'The service is starting up' : `Loading ${what}`}</p>
        {isSlow && (
          <p className={styles.detail}>
            It sleeps when nobody has used it for a while and can take up to a minute to wake. Keep this page
            open; results will appear on their own.
          </p>
        )}
      </div>
    </div>
  );
}

interface MessagePanelProps {
  title: string;
  children?: ReactNode;
  onRetry?: () => void;
  tone?: 'neutral' | 'error';
}

export function MessagePanel({ title, children, onRetry, tone = 'neutral' }: MessagePanelProps) {
  return (
    <div className={`${styles.panel} ${tone === 'error' ? styles.error : ''}`} role={tone === 'error' ? 'alert' : undefined}>
      <div className={styles.body}>
        <p className={styles.title}>{title}</p>
        {children && <div className={styles.detail}>{children}</div>}
        {onRetry && (
          <button type="button" className={styles.retry} onClick={onRetry}>
            Try again
          </button>
        )}
      </div>
    </div>
  );
}
