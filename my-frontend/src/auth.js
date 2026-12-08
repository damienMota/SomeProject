// Helpers for the login session stored in the browser.
//
// The backend's JWT already contains the user's role and expiry time, so the frontend
// reads them from the token instead of trusting separately stored values. This check is
// only for a smooth user experience (hiding pages, redirecting early). The backend still
// enforces every rule on every request.

const TOKEN_KEY = 'token';
const ROLE_KEY = 'role';

/** Decodes the middle (payload) part of a JWT. Returns null if it isn't a readable token. */
export function decodeToken(token) {
  try {
    const payload = token.split('.')[1];
    const json = atob(payload.replace(/-/g, '+').replace(/_/g, '/'));
    return JSON.parse(json);
  } catch (e) {
    return null;
  }
}

export function getToken() {
  return localStorage.getItem(TOKEN_KEY);
}

/** True if there is no token, it can't be read, or its expiry time has passed. */
export function isTokenExpired(token = getToken()) {
  if (!token) return true;
  const payload = decodeToken(token);
  if (!payload || typeof payload.exp !== 'number') return true;
  return payload.exp * 1000 <= Date.now(); // exp is in seconds
}

/** The current user's role ("admin" or "user"), or null when not logged in. */
export function getRole() {
  const token = getToken();
  if (isTokenExpired(token)) return null;
  return decodeToken(token).role || null;
}

export function isLoggedIn() {
  return !isTokenExpired();
}

export function saveSession(token, role) {
  localStorage.setItem(TOKEN_KEY, token);
  localStorage.setItem(ROLE_KEY, role);
}

export function clearSession() {
  localStorage.removeItem(TOKEN_KEY);
  localStorage.removeItem(ROLE_KEY);
}

/** Where each role lands after logging in. */
export function homePathFor(role) {
  return role === 'admin' ? '/admin-dashboard' : '/client-dashboard';
}
