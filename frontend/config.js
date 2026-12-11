// Where the API lives.
// With docker compose, nginx serves this page and forwards /api/* to the backend,
// so the browser only talks to one origin (no CORS needed).
// If you serve the page some other way (e.g. VS Code Live Server on localhost:5500),
// change this to 'http://localhost:8080'. The API allows localhost origins via CORS.
window.API_BASE = '/api';
