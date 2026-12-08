import React, { useEffect, useState } from "react";
import { DataGrid } from '@mui/x-data-grid';
import Paper from '@mui/material/Paper';
import Chip from '@mui/material/Chip';
import Stack from '@mui/material/Stack';
import Typography from '@mui/material/Typography';
import axios from "axios";
import { API_BASE } from "../api";
import { subscribeToTickets } from "../ticketStream";


// Matches the fields the backend returns for each ticket
const columns = [
  { field: 'id', headerName: 'ID', width: 70 },
  { field: 'name', headerName: 'Name', width: 180 },
  { field: 'description', headerName: 'Description', flex: 1, minWidth: 200 },
  { field: 'date', headerName: 'Date', width: 120 },
];

const STATUS_CHIP = {
  connecting: { label: 'Connecting...', color: 'default' },
  live: { label: 'Live', color: 'success' },
  reconnecting: { label: 'Reconnecting...', color: 'warning' },
};

/** Adds a ticket from the live stream unless it's already in the list (newest first). */
export function addTicket(tickets, event) {
  if (tickets.some((t) => t.id === event.ticketId)) return tickets;
  const ticket = { id: event.ticketId, name: event.name, description: event.description, date: event.date };
  return [ticket, ...tickets];
}

const Tickets = () => {

    const [tickets, setTickets] = useState([]);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState("")
    const [streamStatus, setStreamStatus] = useState('connecting');

    useEffect(() => {
    const fetchTickets = async () => {
      try {
        const response = await axios.get(`${API_BASE}/api/get-tickets`);
        setTickets(response.data);
      } catch (err) {
        setError("Failed to fetch tickets");
      } finally {
        setLoading(false);
      }
    };

    fetchTickets();
   }, []);

  // After the first load, new tickets arrive live: ticket saved -> Kafka -> SSE -> here
  useEffect(() => {
    if (loading || error) return undefined;
    let connectedBefore = false;
    return subscribeToTickets(
      (event) => setTickets((current) => addTicket(current, event)),
      (status) => {
        setStreamStatus(status);
        if (status !== 'live') return;
        // A reconnect (e.g. the backend pod was replaced) may have missed events while
        // the stream was down, so reload the list to fill the gap.
        if (connectedBefore) {
          axios.get(`${API_BASE}/api/get-tickets`)
            .then((response) => setTickets(response.data))
            .catch(() => { /* keep the current list; the next reconnect retries */ });
        }
        connectedBefore = true;
      }
    );
  }, [loading, error]);

  if (loading) return <p>Loading...</p>;
  if (error) return <p>{error}</p>;

  return (
    <Paper sx={{ width: '100%', p: 1 }}>
      <Stack direction="row" spacing={1} alignItems="center" sx={{ mb: 1 }}>
        <Typography variant="h6">Tickets</Typography>
        <Chip size="small" {...STATUS_CHIP[streamStatus]} />
      </Stack>
      <DataGrid
        rows={tickets}
        columns={columns}
        initialState={{ pagination: { paginationModel: { page: 0, pageSize: 10 } } }}
        pageSizeOptions={[5, 10]}
        checkboxSelection
        sx={{ border: 0, height: 400 }}
      />
    </Paper>
  );
};

export default Tickets;
