import { setupServer } from 'msw/node';

/**
 * Shared MSW server instance for Vitest suites.
 * Individual tests can add runtime handlers via `server.use(...)`.
 */
export const server = setupServer();
