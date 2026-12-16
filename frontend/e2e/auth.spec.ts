import { expect, test, type Page } from '@playwright/test'

const PASSWORD = 'correct horse'

const uniqueName = () => `e2e${Date.now().toString(36)}${Math.floor(Math.random() * 1296).toString(36)}`

/** Through the form, as a person would. Ends on the home page, signed in. */
async function register(page: Page, username: string) {
  await page.goto('/register')
  await page.getByLabel('Email').fill(`${username}@example.com`)
  await page.getByLabel('Usuario').fill(username)
  await page.getByLabel('Nombre', { exact: true }).fill('Grace Hopper')
  await page.getByLabel('Contraseña', { exact: true }).fill(PASSWORD)
  await page.getByRole('button', { name: 'Crear cuenta' }).click()
  await expectSignedIn(page)
}

const expectSignedIn = (page: Page) => expect(page.getByRole('heading', { name: 'Inicio' })).toBeVisible()

async function clickLogout(page: Page) {
  await page.getByRole('button', { name: /Grace Hopper/ }).click()
  await page.getByRole('button', { name: 'Cerrar sesión' }).click()
}

/** The home page sends visitors to sign in, also after a reload, and the browser has no session left to renew. */
async function expectSignedOut(page: Page) {
  await expect(page).toHaveURL(/\/login\?next=%2F$/)
  await page.reload()
  await expect(page).toHaveURL(/\/login\?next=%2F$/)
  await expect(page.getByRole('heading', { name: 'Iniciar sesión' })).toBeVisible()
  expect((await page.context().cookies()).map(({ name }) => name)).not.toContain('refresh_token')
}

test('register, log out, be kept out of a protected page, and log in to get to it', async ({ page }) => {
  const username = uniqueName()
  await register(page, username)

  await clickLogout(page)
  await expect(page).toHaveURL(/\/login$/)

  await page.goto('/')
  await expectSignedOut(page)

  await page.getByLabel('Email').fill(`${username}@example.com`)
  await page.getByLabel('Contraseña', { exact: true }).fill(PASSWORD)
  await page.getByRole('button', { name: 'Iniciar sesión' }).click()
  await expectSignedIn(page)
  await page.reload()
  await expectSignedIn(page)
})

// The logout waits for its turn among the tabs, so leaving at once may be faster than its request (007, Q16).
test('a logout holds when the page is left at once', async ({ page }) => {
  await register(page, uniqueName())

  await clickLogout(page)
  await page.goto('/')

  await expectSignedOut(page)
})

test('a logout holds when the tab is closed at once', async ({ page, context }) => {
  await register(page, uniqueName())

  await clickLogout(page)
  await page.close()
  const another = await context.newPage()
  await another.goto('/')

  await expectSignedOut(another)
})
