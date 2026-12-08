import { createSseParser } from './ticketStream';
import { addTicket } from './Components/Tickets';

function parseAll(chunks) {
  const events = [];
  const feed = createSseParser((e) => events.push(e));
  chunks.forEach(feed);
  return events;
}

describe('createSseParser', () => {
  test('parses named events with id and data', () => {
    const events = parseAll(['event:ticket-created\nid:4\ndata:{"ticketId":4}\n\n']);
    expect(events).toEqual([{ event: 'ticket-created', id: '4', data: '{"ticketId":4}' }]);
  });

  test('handles events split across network chunks', () => {
    const events = parseAll(['event:conn', 'ected\nda', 'ta:ok\n', '\nevent:ticket-created\ndata:{"a":1}\n\n']);
    expect(events.map((e) => e.event)).toEqual(['connected', 'ticket-created']);
    expect(events[1].data).toBe('{"a":1}');
  });

  test('ignores keep-alive comments and waits for the blank line', () => {
    const events = parseAll([':keep-alive\n\n', 'data:pending\n']);
    expect(events).toEqual([]);
  });

  test('accepts CRLF line endings, a space after the colon and multi-line data', () => {
    const events = parseAll(['event: note\r\ndata: line one\r\ndata: line two\r\n\r\n']);
    expect(events).toEqual([{ event: 'note', id: undefined, data: 'line one\nline two' }]);
  });

  test('defaults the event name to "message"', () => {
    expect(parseAll(['data:hi\n\n'])[0].event).toBe('message');
  });
});

describe('addTicket', () => {
  const existing = [{ id: 1, name: 'Old', description: 'x', date: '2030-01-01' }];
  const event = { ticketId: 2, name: 'New', description: 'y', date: '2030-02-02', createdBy: 'u', createdAt: 't' };

  test('puts a new ticket at the top using the grid row shape', () => {
    expect(addTicket(existing, event)).toEqual([
      { id: 2, name: 'New', description: 'y', date: '2030-02-02' },
      existing[0],
    ]);
  });

  test('ignores a ticket that is already listed', () => {
    const list = addTicket(existing, event);
    expect(addTicket(list, event)).toBe(list);
  });
});
