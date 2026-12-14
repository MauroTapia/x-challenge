import { expect, test } from '@playwright/test'

// Walking skeleton. The auth lane replaces/extends this with the full flow:
// register → login → protected route → logout (RFC: required E2E).
test('an anonymous visitor landing on home is sent to the login page', async ({ page }) => {
  await page.goto('/')

  await expect(page).toHaveURL(/\/login$/)
  await expect(page.getByRole('heading', { name: 'Iniciar sesión' })).toBeVisible()
})
