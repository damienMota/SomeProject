// Where the backend API lives.
//
// Local development (npm start / docker compose): the API runs separately on port 8080.
// Production build (Kubernetes): built with REACT_APP_API_URL set to an empty string, so
// calls go to "/api/..." on the same address that served the page, and nginx forwards
// them to the backend. Same origin means no CORS, and the browser never needs to know
// where the backend runs.
export const API_BASE = process.env.REACT_APP_API_URL ?? 'http://localhost:8080';
