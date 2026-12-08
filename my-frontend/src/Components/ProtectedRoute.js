import React from 'react';
import { Navigate } from 'react-router-dom';
import { getRole, homePathFor, isLoggedIn, clearSession } from '../auth';

/**
 * Wraps a page that requires login.
 *  - Not logged in, or the token has expired: go to the login page.
 *  - Logged in but the wrong role: go to that user's own dashboard.
 *  - Otherwise: show the page.
 *
 * Usage: <ProtectedRoute roles={['admin']}><AdminDashboard /></ProtectedRoute>
 */
const ProtectedRoute = ({ roles, children }) => {
  if (!isLoggedIn()) {
    clearSession();
    return <Navigate to="/" replace />;
  }

  const role = getRole();
  if (role !== 'admin' && role !== 'user') {
    // Unknown role: there is no dashboard to send them to, so end the session
    clearSession();
    return <Navigate to="/" replace />;
  }
  if (roles && !roles.includes(role)) {
    return <Navigate to={homePathFor(role)} replace />;
  }

  return children;
};

export default ProtectedRoute;
