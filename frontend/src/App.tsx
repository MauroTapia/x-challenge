import { Route, Routes, useParams } from 'react-router-dom'
import { GuestOnlyRoute } from './auth/GuestOnlyRoute'
import { ProtectedRoute } from './auth/ProtectedRoute'
import { SessionGate } from './auth/SessionGate'
import { Layout } from './components/Layout'
import { LoginPage } from './pages/LoginPage'
import { Placeholder } from './pages/Placeholder'
import { RegisterPage } from './pages/RegisterPage'

/** Routes. Who is signed in comes from <AuthProvider> (main.tsx), not from props. */
export function App() {
  return (
    <SessionGate>
      <Routes>
        <Route
          path="/login"
          element={
            <GuestOnlyRoute>
              <LoginPage />
            </GuestOnlyRoute>
          }
        />
        <Route
          path="/register"
          element={
            <GuestOnlyRoute>
              <RegisterPage />
            </GuestOnlyRoute>
          }
        />
        <Route
          path="/*"
          element={
            <ProtectedRoute>
              <Layout>
                <Routes>
                  <Route index element={<Placeholder title="Inicio" />} />
                  <Route path="search" element={<Placeholder title="Buscar" />} />
                  <Route path="u/:username" element={<ProfilePlaceholder />} />
                </Routes>
              </Layout>
            </ProtectedRoute>
          }
        />
      </Routes>
    </SessionGate>
  )
}

function ProfilePlaceholder() {
  const { username } = useParams()
  return <Placeholder title="Perfil" documentTitle={`@${username}`} />
}
