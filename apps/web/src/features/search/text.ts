export const searchText = {
  heading: 'Which pharmacy has your medicine?',
  intro: 'Search approved pharmacies across Sri Lanka. Each pharmacy confirms its own stock.',
  medicineLabel: 'Medicine',
  medicinePlaceholder: 'e.g. paracetamol',
  medicineTooShort: 'Enter at least 2 letters of the medicine name.',
  locationLabel: 'Town, city or district',
  locationPlaceholder: 'Anywhere in Sri Lanka',
  submit: 'Search',
  loadingWhat: 'pharmacies',
  errorTitle: 'Search is not working right now',
  errorDetail: 'Check your connection and try again. If it keeps failing, the service may be down for a short time.',
  rateLimitedTitle: 'Too many searches in a short time',
  rateLimitedDetail: 'Wait a minute, then try again.',
  emptyTitle: (medicine: string, location: string) =>
    location ? `No pharmacy in ${location} lists ${medicine}` : `No pharmacy lists ${medicine}`,
  emptyDetail:
    'Check the spelling, try the generic name instead of a brand, or search a wider area such as the district.',
  resultsHeading: (count: number, medicine: string, location: string) =>
    `${count} ${count === 1 ? 'pharmacy' : 'pharmacies'} for ${medicine}${location ? ` in ${location}` : ''}`,
  sortNote: 'Pharmacies with the medicine available come first, then the most recently confirmed.',
  previous: 'Previous page',
  next: 'Next page',
  pageOf: (page: number, total: number) => `Page ${page} of ${total}`,
};
