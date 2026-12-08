import React, { useState } from 'react';
import axios from 'axios';
import { API_BASE } from '../api';
import { useNavigate } from 'react-router-dom';
import { Container, Grid, Typography, TextField, Button } from '@mui/material';
import { saveSession, homePathFor } from '../auth';

const Login = () => {
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const navigate = useNavigate();

  const handleSubmit = async (e) => {
    e.preventDefault();
    setLoading(true);
    setError('');

    try {
      const response = await axios.post(`${API_BASE}/api/auth/login`, {
        email,
        password,
      });
      // Keep the login token; index.js attaches it to every backend request
      const { token, role } = response.data;
      saveSession(token, role);
      navigate(homePathFor(role), { replace: true });
    } catch (err) {
      setError('Login failed. Please check your email and password.');
      console.error(err);
    } finally {
      setLoading(false);
    }
  };

  return (
    <Container maxWidth="sm">
      <Grid container spacing={4} direction="row" alignItems="center" justifyContent="center" sx={{ mt: 8 }}>
        <Grid item xs={12} sm={8} md={6}>
          <Typography variant="h4" component="h1" gutterBottom>
            Login
          </Typography>
          {error && <Typography variant="error" gutterBottom>{error}</Typography>}
          <form onSubmit={handleSubmit}>
            <TextField
              label="Email"
              variant="outlined"
              fullWidth
              margin="normal"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              required
            />
            <TextField
              label="Password"
              variant="outlined"
              fullWidth
              margin="normal"
              type="password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              required
            />
            <Button
              type="submit"
              variant="contained"
              color="primary"
              fullWidth
              disabled={loading}
            >
              {loading ? 'Logging in...' : 'Login'}
            </Button>
          </form>
        </Grid>
      </Grid>
    </Container>
  );
};

export default Login;
