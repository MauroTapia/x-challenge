import { Outlet, Route, Routes } from 'react-router-dom'
import { GuestOnlyRoute } from './auth/GuestOnlyRoute'
import { ProtectedRoute } from './auth/ProtectedRoute'
import { SessionGate } from './auth/SessionGate'
import { Layout } from './components/Layout'
import { HomePage } from './pages/HomePage'
import { LoginPage } from './pages/LoginPage'
import { NotFoundPage } from './pages/NotFoundPage'
import { Placeholder } from './pages/Placeholder'
import { ProfilePage } from './pages/ProfilePage'
import { RegisterPage } from './pages/RegisterPage'
import { SearchPage } from './pages/SearchPage'

/**
 * Routes (specs/007-frontend-shell/contracts/ui-session.md). Who is signed in comes from <AuthProvider> (main.tsx). Pages
 * are public unless they are inside ProtectedRoute.
 */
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
          element={
            <Layout>
              <Outlet />
            </Layout>
          }
        >
          <Route
            index
            element={
              <ProtectedRoute>
                <HomePage />
              </ProtectedRoute>
            }
          />
          <Route path="/search" element={<SearchPage />} />
          <Route path="/u/:username" element={<ProfilePage />} />
          <Route path="*" element={<NotFoundPage />} />
        </Route>
      </Routes>
    </SessionGate>
  )
}
