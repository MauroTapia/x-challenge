import { expect, test } from '@playwright/test'

// Walking skeleton. The auth lane replaces/extends this with the full flow:
// register → login → protected route → logout (RFC: required E2E).
test('an anonymous visitor landing on home is sent to the login page', async ({ page }) => {
  await page.goto('/')

  // ProtectedRoute keeps where the visitor wanted to go (001-auth, Q17)
  await expect(page).toHaveURL(/\/login\?next=%2F$/)
  await expect(page.getByRole('heading', { name: 'Iniciar sesión' })).toBeVisible()
})
