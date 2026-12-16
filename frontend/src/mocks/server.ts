import { setupServer } from 'msw/node';
import { defaultMockHandlers } from '@/mocks/handlers';

/**
 * Shared MSW server instance for Node/JSDOM Vitest runs.
 */
export const mockServer = setupServer(...defaultMockHandlers);
