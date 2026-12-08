import { render, screen } from '@testing-library/react';
import { MemoryRouter, Routes, Route } from 'react-router-dom';
import ProtectedRoute from './ProtectedRoute';
import { isTokenExpired, getRole } from '../auth';

// Builds a token with the same shape as the backend's (header.payload.signature).
// The signature is fake: the frontend only reads the payload, the backend verifies it.
function makeToken({ role, expiresInSeconds }) {
  const encode = (obj) => btoa(JSON.stringify(obj)).replace(/=+$/, '').replace(/\+/g, '-').replace(/\//g, '_');
  const exp = Math.floor(Date.now() / 1000) + expiresInSeconds;
  return `${encode({ alg: 'HS384' })}.${encode({ sub: `${role}@example.com`, role, exp })}.signature`;
}

function renderAt(path) {
  render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/" element={<p>Login page</p>} />
        <Route path="/admin-dashboard" element={<ProtectedRoute roles={['admin']}><p>Admin area</p></ProtectedRoute>} />
        <Route path="/client-dashboard" element={<ProtectedRoute roles={['user']}><p>Client area</p></ProtectedRoute>} />
        <Route path="/new-ticket" element={<ProtectedRoute roles={['admin', 'user']}><p>New ticket form</p></ProtectedRoute>} />
      </Routes>
    </MemoryRouter>
  );
}

beforeEach(() => localStorage.clear());

test('sends visitors without a token to the login page', () => {
  renderAt('/admin-dashboard');
  expect(screen.getByText('Login page')).toBeInTheDocument();
});

test('sends users with an expired token to the login page and clears it', () => {
  localStorage.setItem('token', makeToken({ role: 'admin', expiresInSeconds: -60 }));
  renderAt('/admin-dashboard');
  expect(screen.getByText('Login page')).toBeInTheDocument();
  expect(localStorage.getItem('token')).toBeNull();
});

test('lets an admin into the admin dashboard', () => {
  localStorage.setItem('token', makeToken({ role: 'admin', expiresInSeconds: 3600 }));
  renderAt('/admin-dashboard');
  expect(screen.getByText('Admin area')).toBeInTheDocument();
});

test('redirects a regular user away from the admin dashboard to their own', () => {
  localStorage.setItem('token', makeToken({ role: 'user', expiresInSeconds: 3600 }));
  renderAt('/admin-dashboard');
  expect(screen.getByText('Client area')).toBeInTheDocument();
});

test('lets both roles open the new ticket form', () => {
  localStorage.setItem('token', makeToken({ role: 'user', expiresInSeconds: 3600 }));
  renderAt('/new-ticket');
  expect(screen.getByText('New ticket form')).toBeInTheDocument();
});

test('reads role and expiry from the token itself', () => {
  const token = makeToken({ role: 'admin', expiresInSeconds: 3600 });
  localStorage.setItem('token', token);
  expect(isTokenExpired(token)).toBe(false);
  expect(getRole()).toBe('admin');
  expect(isTokenExpired('not-a-token')).toBe(true);
});
