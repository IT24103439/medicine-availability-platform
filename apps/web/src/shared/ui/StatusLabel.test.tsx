import { render, screen } from '@testing-library/react';
import { StatusLabel } from './StatusLabel';

describe('StatusLabel', () => {
  it.each([
    ['AVAILABLE', 'Available'],
    ['UNAVAILABLE', 'Not available'],
    ['UNKNOWN', 'Unknown'],
  ] as const)('writes %s as a word, not only a colour', (status, text) => {
    render(<StatusLabel status={status} />);
    expect(screen.getByText(text)).toBeInTheDocument();
  });
});
