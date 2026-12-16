import { expect, test } from '@playwright/test'

// 001-auth, Q10: a browser that drops the refresh cookie signs the user out on every reload. Registers through
// fetch because the form belongs to frontend-shell; lane 006-e2e-auth extends this with the full flow.
test('a signed-in user is still signed in after a reload', async ({ page }) => {
  const username = `e2e${Date.now().toString(36)}${Math.floor(Math.random() * 1296).toString(36)}`
  await page.goto('/register')
  const status = await page.evaluate(async (name) => {
    const response = await fetch('/api/v1/auth/register', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        email: `${name}@example.com`,
        password: 'correct horse',
        username: name,
        displayName: name,
      }),
    })
    return response.status
  }, username)
  expect(status).toBe(201)

  await page.goto('/')
  await expect(page.getByRole('heading', { name: 'Inicio' })).toBeVisible()
  await page.reload()

  await expect(page.getByRole('heading', { name: 'Inicio' })).toBeVisible()
})
