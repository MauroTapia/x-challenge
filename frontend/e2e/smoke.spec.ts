import { expect, test } from '@playwright/test'

// Walking skeleton. The full auth flow is in auth.spec.ts.
test('an anonymous visitor landing on home is sent to the login page', async ({ page }) => {
  await page.goto('/')

  // ProtectedRoute keeps where the visitor wanted to go (001-auth, Q17)
  await expect(page).toHaveURL(/\/login\?next=%2F$/)
  await expect(page.getByRole('heading', { name: 'Iniciar sesión' })).toBeVisible()
})
