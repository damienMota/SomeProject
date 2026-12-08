import React from 'react';
import { Button } from '@mui/material';
import { useNavigate } from 'react-router-dom';
import { clearSession } from '../auth';

const LogoutButton = () => {
  const navigate = useNavigate();

  const handleLogout = () => {
    clearSession();
    navigate('/', { replace: true });
  };

  return (
    <Button variant="outlined" color="inherit" onClick={handleLogout}>
      Log out
    </Button>
  );
};

export default LogoutButton;
