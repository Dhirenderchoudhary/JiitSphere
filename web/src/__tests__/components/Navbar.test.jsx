import { render, screen, within } from '@testing-library/react';
import Navbar from '@/components/Navbar';

afterEach(() => localStorage.removeItem('jaypee_buddy_token'));

it('links to both student areas without showing sign out to visitors', () => {
  render(<Navbar />);
  const nav = within(screen.getByRole('navigation'));
  expect(nav.getByRole('link', { name: 'Student Portal' })).toHaveAttribute('href', '/portal');
  expect(nav.getByRole('link', { name: 'Study Material' })).toHaveAttribute(
    'href',
    '/study-material'
  );
  expect(nav.queryByRole('button', { name: 'Sign out' })).not.toBeInTheDocument();
});

it('shows sign out when a student has a portal token', () => {
  localStorage.setItem('jaypee_buddy_token', 'student-token');
  render(<Navbar />);
  expect(screen.getByRole('button', { name: 'Sign out' })).toBeInTheDocument();
});
