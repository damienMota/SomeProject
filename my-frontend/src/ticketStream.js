// Live ticket updates from the backend's Server-Sent Events stream.
//
// The browser's built-in EventSource can't send an Authorization header, and putting the
// JWT in the URL would leak it into server logs and browser history. So this reads the
// stream with fetch() instead, which lets us send the usual "Bearer" header, and parses
// the SSE text format ourselves.

import { getToken, clearSession } from './auth';
import { API_BASE } from './api';

export const STREAM_URL = `${API_BASE}/api/tickets/stream`;

/**
 * Incremental parser for the SSE wire format. Feed it text chunks as they arrive (a chunk
 * can end in the middle of a line or event); it calls onEvent({ event, data, id }) for
 * each complete event. Events are separated by a blank line; lines starting with ":"
 * are comments (the server's keep-alives) and are ignored.
 */
export function createSseParser(onEvent) {
  let buffer = '';
  let event = { event: 'message', data: [], id: undefined };

  const dispatch = () => {
    if (event.data.length > 0) {
      onEvent({ event: event.event, data: event.data.join('\n'), id: event.id });
    }
    event = { event: 'message', data: [], id: undefined };
  };

  const handleLine = (line) => {
    if (line === '') return dispatch();
    if (line.startsWith(':')) return;
    const colon = line.indexOf(':');
    const field = colon === -1 ? line : line.slice(0, colon);
    let value = colon === -1 ? '' : line.slice(colon + 1);
    if (value.startsWith(' ')) value = value.slice(1);
    if (field === 'event') event.event = value;
    else if (field === 'data') event.data.push(value);
    else if (field === 'id') event.id = value;
  };

  return (chunk) => {
    buffer += chunk;
    const lines = buffer.split(/\r\n|\r|\n/);
    buffer = lines.pop(); // the last piece may be an unfinished line
    lines.forEach(handleLine);
  };
}

/**
 * Opens the live ticket stream and keeps it open, reconnecting with backoff if it drops.
 *   onTicket(ticket)  called for every newly created ticket
 *   onStatus(status)  'connecting' | 'live' | 'reconnecting'
 * Returns a function that closes the stream.
 */
export function subscribeToTickets(onTicket, onStatus = () => {}) {
  const controller = new AbortController();
  let attempt = 0;
  let retryTimer = null;

  const handleEvent = ({ event, data }) => {
    if (event === 'connected') {
      attempt = 0;
      onStatus('live');
    } else if (event === 'ticket-created') {
      try {
        onTicket(JSON.parse(data));
      } catch (e) {
        // Ignore a malformed event rather than dropping the whole stream
      }
    }
  };

  const connect = async () => {
    onStatus(attempt === 0 ? 'connecting' : 'reconnecting');
    try {
      const response = await fetch(STREAM_URL, {
        headers: { Authorization: `Bearer ${getToken()}`, Accept: 'text/event-stream' },
        signal: controller.signal,
      });
      if (response.status === 401) {
        // Token expired or invalid: same handling as the axios interceptor
        clearSession();
        window.location.assign('/');
        return;
      }
      if (!response.ok || !response.body) throw new Error(`Stream failed: ${response.status}`);

      const reader = response.body.getReader();
      const decoder = new TextDecoder();
      const parse = createSseParser(handleEvent);
      for (;;) {
        const { done, value } = await reader.read();
        if (done) break; // server closed the stream (e.g. its 30-minute timeout)
        parse(decoder.decode(value, { stream: true }));
      }
    } catch (e) {
      if (controller.signal.aborted) return; // we closed it on purpose
    }
    if (controller.signal.aborted) return;
    // Reconnect: 1s, 2s, 4s ... up to 30s
    const delay = Math.min(30000, 1000 * 2 ** attempt);
    attempt += 1;
    onStatus('reconnecting');
    retryTimer = setTimeout(connect, delay);
  };

  connect();

  return () => {
    controller.abort();
    clearTimeout(retryTimer);
  };
}
