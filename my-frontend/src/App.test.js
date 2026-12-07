import { render, screen, fireEvent } from '@testing-library/react';
import { MemoryRouter, Routes, Route } from 'react-router-dom';
import axios from 'axios';
import App from './App';
import Login from './Components/Login';

jest.mock('axios');

beforeEach(() => {
  localStorage.clear();
  jest.clearAllMocks();
});

test('opens on the login page', () => {
  render(<App />);
  expect(screen.getByRole('heading', { name: /login/i })).toBeInTheDocument();
  expect(screen.getByLabelText(/email/i)).toBeInTheDocument();
  expect(screen.getByLabelText(/password/i)).toBeInTheDocument();
});

test('successful admin login saves the token and opens the admin dashboard', async () => {
  axios.post.mockResolvedValue({ data: { token: 'test-token', role: 'admin' } });

  render(
    <MemoryRouter initialEntries={['/']}>
      <Routes>
        <Route path="/" element={<Login />} />
        <Route path="/admin-dashboard" element={<p>Admin dashboard</p>} />
      </Routes>
    </MemoryRouter>
  );

  fireEvent.change(screen.getByLabelText(/email/i), { target: { value: 'admin@example.com' } });
  fireEvent.change(screen.getByLabelText(/password/i), { target: { value: 'secret' } });
  fireEvent.click(screen.getByRole('button', { name: /login/i }));

  expect(await screen.findByText('Admin dashboard')).toBeInTheDocument();
  expect(axios.post).toHaveBeenCalledWith('http://localhost:8080/api/auth/login', {
    email: 'admin@example.com',
    password: 'secret',
  });
  expect(localStorage.getItem('token')).toBe('test-token');
  expect(localStorage.getItem('role')).toBe('admin');
});

test('failed login shows an error and stays on the login page', async () => {
  axios.post.mockRejectedValue(new Error('401'));
  jest.spyOn(console, 'error').mockImplementation(() => {});

  render(
    <MemoryRouter>
      <Login />
    </MemoryRouter>
  );

  fireEvent.change(screen.getByLabelText(/email/i), { target: { value: 'admin@example.com' } });
  fireEvent.change(screen.getByLabelText(/password/i), { target: { value: 'wrong' } });
  fireEvent.click(screen.getByRole('button', { name: /login/i }));

  expect(await screen.findByText(/login failed/i)).toBeInTheDocument();
  expect(localStorage.getItem('token')).toBeNull();
});
