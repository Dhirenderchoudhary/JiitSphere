import React from 'react';
import { act, fireEvent, render, screen } from '@testing-library/react';
import PortalShell from '@/app/portal/components/PortalShell';

describe('Dashboard (PortalShell)', () => {
  const sessionRequests = () => fetch.mock.calls.filter(([url]) => url.endsWith('/sdk/session'));
  const advanceMinutes = (minutes) => act(() => jest.advanceTimersByTimeAsync(minutes * 60_000));

  const setVisibility = async (state) => {
    jest.spyOn(document, 'visibilityState', 'get').mockReturnValue(state);
    await act(async () => {
      document.dispatchEvent(new Event('visibilitychange'));
    });
  };

  beforeEach(() => {
    jest.useFakeTimers();
    jest.spyOn(global, 'fetch').mockImplementation(async (url) => ({
      ok: true,
      headers: new Headers({ 'content-type': 'application/json' }),
      json: async () => ({ data: url.endsWith('/auth/me') ? { user: { name: 'Asha' } } : {} }),
    }));
  });

  afterEach(() => {
    jest.restoreAllMocks();
    jest.useRealTimers();
  });

  it('shows the signed-in student and lets them sign out', async () => {
    const onLogout = jest.fn();
    render(<PortalShell token="fixture" onLogout={onLogout} />);
    expect(screen.getByRole('button', { name: 'Syncing...' })).toBeDisabled();
    expect(await screen.findByText('Asha')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Sign out' }));
    expect(onLogout).toHaveBeenCalledTimes(1);
  });

  it('loads when mounted hidden and catches up once for multiple missed intervals', async () => {
    await setVisibility('hidden');
    render(<PortalShell token="fixture" />);
    expect(sessionRequests()).toHaveLength(1);
    await advanceMinutes(10);
    await advanceMinutes(10);
    expect(sessionRequests()).toHaveLength(1);

    await setVisibility('visible');
    expect(sessionRequests()).toHaveLength(2);
  });

  it('catches up on a short absence only if a refresh fell due', async () => {
    render(<PortalShell token="fixture" />);
    await advanceMinutes(9);
    await setVisibility('hidden');
    await advanceMinutes(2);
    expect(sessionRequests()).toHaveLength(1);
    await setVisibility('visible');
    expect(sessionRequests()).toHaveLength(2);

    await setVisibility('hidden');
    await advanceMinutes(2);
    await setVisibility('visible');
    expect(sessionRequests()).toHaveLength(2);

    await advanceMinutes(7);
    expect(sessionRequests()).toHaveLength(3);
  });

  it('signs out an expired session after five minutes away without a tick', async () => {
    const onLogout = jest.fn();
    render(<PortalShell token="fixture" onLogout={onLogout} />);
    await setVisibility('hidden');
    await advanceMinutes(5);
    fetch.mockResolvedValueOnce({ status: 401 });
    await setVisibility('visible');
    expect(sessionRequests()).toHaveLength(2);
    expect(onLogout).toHaveBeenCalledTimes(1);
  });

  it('keeps the visible refresh schedule after a manual sync', async () => {
    render(<PortalShell token="fixture" />);
    await advanceMinutes(1);
    fireEvent.click(screen.getByRole('button', { name: 'Sync' }));
    expect(sessionRequests()).toHaveLength(2);
    await advanceMinutes(9);
    expect(sessionRequests()).toHaveLength(3);
  });
});
