import React from 'react';
import { BrowserRouter as Router, Routes, Route, Navigate } from 'react-router-dom';
import Login from './Components/Login';
import AdminDashboard from './Components/AdminDashboard';
import ClientDashboard from './Components/ClientDashboard';
import NewTicket from './Components/NewTicket';
import Tickets from './Components/Tickets';
import ProtectedRoute from './Components/ProtectedRoute';

// Page access mirrors the backend rules in SecurityConfig:
// admins can see all tickets; both roles can create tickets.
const App = () => {
  return (
    <Router>
      <Routes>
        <Route path="/" element={<Login />} />
        <Route
          path="/admin-dashboard"
          element={<ProtectedRoute roles={['admin']}><AdminDashboard /></ProtectedRoute>}
        />
        <Route
          path="/client-dashboard"
          element={<ProtectedRoute roles={['user']}><ClientDashboard /></ProtectedRoute>}
        />
        <Route
          path="/new-ticket"
          element={<ProtectedRoute roles={['admin', 'user']}><NewTicket /></ProtectedRoute>}
        />
        <Route
          path="/tickets"
          element={<ProtectedRoute roles={['admin']}><Tickets /></ProtectedRoute>}
        />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </Router>
  );
};

export default App;
