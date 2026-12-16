import { expect, test, type Page } from '@playwright/test'

// 007, FR-019 and SC-008. The smallest phone; jsdom computes no layout, so only a browser can tell.
test.use({ viewport: { width: 320, height: 640 } })

/** Nothing sticks out of the side of the screen. */
async function expectNoSidewaysScroll(page: Page) {
  const content = await page.evaluate<number>('document.documentElement.scrollWidth')
  const inner = await page.evaluate<number>('window.innerWidth')
  expect(content).toBeLessThanOrEqual(inner)
  expect(content).toBeLessThanOrEqual(320) // a phone widens innerWidth to fit content that is too wide
}

test('a signed-in user has everything at hand on a 320 px phone', async ({ page }) => {
  const username = `e2e${Date.now().toString(36)}${Math.floor(Math.random() * 1296).toString(36)}`
  await page.goto('/register')
  await page.getByLabel('Email').fill(`${username}@example.com`)
  await page.getByLabel('Usuario').fill(username)
  await page.getByLabel('Nombre').fill('Wilhelmina Featherstonehaugh de la Torre y Quesada')
  await page.getByLabel('Contraseña', { exact: true }).fill('correct horse')
  await expectNoSidewaysScroll(page)
  await page.getByRole('button', { name: 'Crear cuenta' }).click()
  await expect(page.getByRole('heading', { name: 'Inicio' })).toBeVisible()

  await expect(page.getByRole('navigation', { name: 'Inferior' })).toBeVisible()
  await expect(page.getByRole('complementary', { includeHidden: true })).toBeHidden() // the sidebar
  await expectNoSidewaysScroll(page)

  await page.getByRole('banner').getByRole('button').click()
  await expect(page.getByRole('button', { name: 'Cerrar sesión' })).toBeInViewport({ ratio: 1 })
  await expectNoSidewaysScroll(page)
})

for (const path of ['/login', '/register']) {
  test(`${path} fits on a 320 px phone, with its errors`, async ({ page }) => {
    await page.goto(path)

    await page.locator('button[type=submit]').click()

    await expect(page.getByLabel('Email')).toBeFocused()
    await expectNoSidewaysScroll(page)
  })
}

for (const path of ['/search', '/u/ada', '/nowhere']) {
  test(`a visitor has the ways in at hand on a 320 px phone: ${path}`, async ({ page }) => {
    await page.goto(path)

    const top = page.getByRole('banner')
    await expect(top.getByRole('link', { name: 'Iniciar sesión' })).toBeInViewport({ ratio: 1 })
    await expect(top.getByRole('link', { name: 'Crear cuenta' })).toBeInViewport({ ratio: 1 })
    await expectNoSidewaysScroll(page)
  })
}
