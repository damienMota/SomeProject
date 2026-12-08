import React from 'react';
import { Button, Stack, Typography } from '@mui/material';
import { Link } from 'react-router-dom';
import LogoutButton from './LogoutButton';

const ClientDashboard = () => {
  return (
    <div>
      <Stack direction="row" spacing={2} alignItems="center" sx={{ p: 2 }}>
        <Typography variant="h5" sx={{ flexGrow: 1 }}>Client Dashboard</Typography>
        <LogoutButton />
      </Stack>
      <Stack direction="row" spacing={2} sx={{ px: 2 }}>
        <Button component={Link} to="/new-ticket" variant="contained" color="primary">
          Create Ticket
        </Button>
      </Stack>
    </div>
  );
};

export default ClientDashboard;
