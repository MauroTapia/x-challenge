import { setupServer } from 'msw/node'
import { handlers } from './handlers'

/** MSW server shared by every test. Override per test with server.use(...). */
export const server = setupServer(...handlers)
