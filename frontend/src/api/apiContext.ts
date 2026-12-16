import { createContext, useContext } from 'react'
import { api, type Api } from './client'

/** The client the hooks of src/api use. The app uses the default; tests provide one with their own base URL. */
export const ApiContext = createContext<Api['client']>(api)

export const useApi = () => useContext(ApiContext)
