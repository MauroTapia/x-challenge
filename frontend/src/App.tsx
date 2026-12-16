import { Route, Routes } from 'react-router-dom'
import { ProtectedRoute } from './auth/ProtectedRoute'
import { SessionGate } from './auth/SessionGate'
import { Layout } from './components/Layout'
import { Placeholder } from './pages/Placeholder'

/** Routes. Who is signed in comes from <AuthProvider> (main.tsx), not from props. */
export function App() {
  return (
    <SessionGate>
      <Routes>
        <Route path="/login" element={<Placeholder title="Iniciar sesión" />} />
        <Route path="/register" element={<Placeholder title="Crear cuenta" />} />
        <Route
          path="/*"
          element={
            <ProtectedRoute>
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
    </SessionGate>
  )
}
