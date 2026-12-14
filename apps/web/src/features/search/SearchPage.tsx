import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { useEffect, useRef } from 'react';
import { ApiError } from '../../shared/api/client';
import { useSlowStart } from '../../shared/api/useSlowStart';
import { LoadingPanel, MessagePanel } from '../../shared/ui/StatePanel';
import controls from '../../shared/ui/controls.module.css';
import { EmptyShelfIllustration } from './EmptyShelfIllustration';
import { PharmacyIllustration } from './PharmacyIllustration';
import { ResultList } from './ResultList';
import { SearchForm } from './SearchForm';
import { StatusGuide } from './StatusGuide';
import { searchAvailability } from './searchApi';
import type { SearchCriteria } from './searchApi';
import { searchText } from './text';
import { useSearchCriteria } from './useSearchCriteria';
import styles from './SearchPage.module.css';

export function SearchPage() {
  const { criteria, setCriteria } = useSearchCriteria();
  const hasSearch = criteria.medicine.length > 0;

  useEffect(() => {
    document.title = hasSearch
      ? `${criteria.medicine} | Medicine Availability Finder`
      : 'Medicine Availability Finder';
  }, [criteria.medicine, hasSearch]);

  return (
    <>
      <section className={`${styles.band} ${hasSearch ? styles.compact : ''}`} aria-labelledby="search-heading">
        <div className={styles.bandInner}>
          <div className={styles.intro}>
            <h1 id="search-heading" className={styles.heading}>
              {searchText.heading}
            </h1>
            <p className={styles.lede}>{searchText.intro}</p>
          </div>
          <SearchForm key={`${criteria.medicine}|${criteria.location}`} initial={criteria} onSearch={setCriteria} />
        </div>
      </section>
      <div className={styles.body}>
        {hasSearch ? (
          <>
            <SearchResults criteria={criteria} onPageChange={(page) => setCriteria({ ...criteria, page })} />
            <aside className={styles.aside}>
              <StatusGuide headingLevel="h2" />
            </aside>
          </>
        ) : (
          <div className={styles.start}>
            <StatusGuide />
            <section className={styles.scope} aria-labelledby="scope-heading">
              <div className={styles.startArt}>
                <PharmacyIllustration />
              </div>
              <h2 id="scope-heading" className={styles.scopeHeading}>
                What this service does
              </h2>
              <ul className={styles.scopeList}>
                <li>Shows which approved pharmacies say they have a medicine, and when they last said so.</li>
                <li>Searches by the name of a town, city or district, anywhere in Sri Lanka.</li>
                <li>Never shows stock quantities, prices or medical advice, and does not take orders.</li>
              </ul>
            </section>
          </div>
        )}
      </div>
    </>
  );
}

interface SearchResultsProps {
  criteria: SearchCriteria;
  onPageChange: (page: number) => void;
}

function SearchResults({ criteria, onPageChange }: SearchResultsProps) {
  const query = useQuery({
    queryKey: ['search', criteria],
    queryFn: ({ signal }) => searchAvailability(criteria, signal),
    placeholderData: keepPreviousData,
  });
  const isSlow = useSlowStart(query.isPending || (query.isFetching && query.isPlaceholderData));
  const headingRef = useRef<HTMLHeadingElement>(null);

  // Move focus to the results heading when a new result set arrives, for keyboard and screen reader users.
  useEffect(() => {
    if (query.isSuccess && !query.isPlaceholderData) {
      headingRef.current?.focus();
    }
  }, [query.isSuccess, query.isPlaceholderData, query.data]);

  if (query.isPending) {
    return (
      <section className={styles.results} aria-label="Search results">
        <LoadingPanel isSlow={isSlow} what={searchText.loadingWhat} />
      </section>
    );
  }

  if (query.isError) {
    const rateLimited = query.error instanceof ApiError && query.error.isRateLimited;
    return (
      <section className={styles.results} aria-label="Search results">
        <MessagePanel
          tone="error"
          title={rateLimited ? searchText.rateLimitedTitle : searchText.errorTitle}
          onRetry={() => void query.refetch()}
        >
          <p>{rateLimited ? searchText.rateLimitedDetail : searchText.errorDetail}</p>
        </MessagePanel>
      </section>
    );
  }

  const page = query.data;

  if (page.totalElements === 0) {
    return (
      <section className={styles.results} aria-label="Search results">
        <h2 ref={headingRef} tabIndex={-1} className="visually-hidden">
          No results
        </h2>
        <div className={styles.empty}>
          <MessagePanel title={searchText.emptyTitle(criteria.medicine, criteria.location)}>
            <p>{searchText.emptyDetail}</p>
          </MessagePanel>
          <div className={styles.emptyArt}>
            <EmptyShelfIllustration />
          </div>
        </div>
      </section>
    );
  }

  return (
    <section className={styles.results} aria-labelledby="results-heading" aria-busy={query.isFetching}>
      <header className={styles.resultsHeader}>
        <h2 id="results-heading" ref={headingRef} tabIndex={-1} className={styles.resultsHeading}>
          {searchText.resultsHeading(page.totalElements, criteria.medicine, criteria.location)}
        </h2>
        <p className={styles.sortNote}>{searchText.sortNote}</p>
      </header>
      {isSlow && <LoadingPanel isSlow what={searchText.loadingWhat} />}
      <div className={query.isPlaceholderData ? styles.stale : undefined}>
        <ResultList results={page.content} />
      </div>
      {page.totalPages > 1 && (
        <nav className={styles.pager} aria-label="Result pages">
          <button
            type="button"
            className={controls.secondary}
            disabled={page.page === 0 || query.isFetching}
            onClick={() => onPageChange(page.page - 1)}
          >
            {searchText.previous}
          </button>
          <span className={styles.pageOf}>{searchText.pageOf(page.page + 1, page.totalPages)}</span>
          <button
            type="button"
            className={controls.secondary}
            disabled={page.page + 1 >= page.totalPages || query.isFetching}
            onClick={() => onPageChange(page.page + 1)}
          >
            {searchText.next}
          </button>
        </nav>
      )}
    </section>
  );
}
