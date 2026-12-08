import React from 'react';
import { Button, Stack, Typography } from '@mui/material';
import { Link } from 'react-router-dom';
import LogoutButton from './LogoutButton';

function AdminDashboard() {
  return (
    <div>
      <Stack direction="row" spacing={2} alignItems="center" sx={{ p: 2 }}>
        <Typography variant="h5" sx={{ flexGrow: 1 }}>Admin Dashboard</Typography>
        <LogoutButton />
      </Stack>
      <Stack direction="row" spacing={2} sx={{ px: 2 }}>
        <Button component={Link} to="/new-ticket" variant="contained" color="primary">
          Create Ticket
        </Button>
        <Button component={Link} to="/tickets" variant="contained" color="secondary">
          View Tickets
        </Button>
      </Stack>
    </div>
  );
}

export default AdminDashboard;
