import { Route, Routes } from 'react-router-dom'
import { ProtectedRoute } from './auth/ProtectedRoute'
import { Layout } from './components/Layout'
import { Placeholder } from './pages/Placeholder'

interface Props {
  isAuthenticated?: boolean
}

// TODO(auth lane): replace the isAuthenticated prop with the session from the auth context.
export function App({ isAuthenticated = false }: Props) {
  return (
    <Routes>
      <Route path="/login" element={<Placeholder title="Iniciar sesión" />} />
      <Route path="/register" element={<Placeholder title="Crear cuenta" />} />
      <Route
        path="/*"
        element={
          <ProtectedRoute isAuthenticated={isAuthenticated}>
            <Layout>
              <Routes>
                <Route index element={<Placeholder title="Inicio" />} />
                <Route path="search" element={<Placeholder title="Buscar" />} />
                <Route path="u/:username" element={<Placeholder title="Perfil" />} />
              </Routes>
            </Layout>
          </ProtectedRoute>
        }
      />
    </Routes>
  )
}
