import { TEST_PASSWORD, expect, test } from './fixtures';

test('сценарий 1: регистрация, создание проекта, выход и повторный вход', async ({ page, api }) => {
  const suffix = `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;
  const email = `e2e-ui-${suffix}@example.test`;
  const nickname = `e2e-ui-${suffix}`;
  const projectTitle = `E2E проект ${suffix}`;
  const projectDescription = 'Описание проекта из сценария регистрации';

  // 1. Регистрация через UI — единственный сценарий, где это проверяется вручную.
  await page.goto('/register');
  await page.getByLabel('Email *').fill(email);
  await page.getByLabel('Никнейм *').fill(nickname);
  await page.getByLabel('Пароль *').fill(TEST_PASSWORD);
  await page.getByRole('button', { name: 'Зарегистрироваться' }).click();

  // 2. После регистрации открывается список проектов, в шапке — никнейм.
  await expect(page).toHaveURL('/');
  await expect(page.getByRole('heading', { name: 'Проекты' })).toBeVisible();
  await expect(page.getByRole('banner')).toContainText(nickname);

  // 3. Создание проекта из модалки.
  await page.getByRole('button', { name: 'Создать проект' }).click();
  const dialog = page.getByRole('dialog', { name: 'Создание проекта' });
  await dialog.getByLabel('Название проекта *').fill(projectTitle);
  await dialog.getByLabel('Описание проекта').fill(projectDescription);
  await dialog.getByRole('button', { name: 'Создать проект' }).click();

  await expect(page).toHaveURL(/\/projects\/[0-9a-f-]{36}$/);
  const projectId = new URL(page.url()).pathname.split('/').pop() ?? '';
  // Аккаунт и проект созданы через UI — регистрируем проект для очистки после теста.
  const owner = await api.login(email, TEST_PASSWORD);
  api.trackProject(owner, projectId);

  // 4. Главная проекта: название, описание и счётчики во вкладках.
  await expect(page.getByRole('heading', { name: projectTitle })).toBeVisible();
  await expect(page.getByText(projectDescription)).toBeVisible();
  await expect(page.getByRole('link', { name: 'Тикеты (0)' })).toBeVisible();
  await expect(page.getByRole('link', { name: 'Участники (1)' })).toBeVisible();

  // 5. Участники: единственный тимлид без кнопки «Удалить».
  await page.getByRole('link', { name: 'Участники (1)' }).click();
  await expect(page.getByRole('heading', { name: 'Состав команды (1)' })).toBeVisible();
  const leadRow = page.getByRole('row').filter({ hasText: nickname });
  await expect(leadRow.getByText('Тимлид', { exact: true })).toBeVisible();
  await expect(leadRow.getByRole('button', { name: 'Удалить' })).toHaveCount(0);

  // 6. Выход и повторный вход тем же email/паролем.
  await page.getByRole('banner').getByRole('button', { name: 'Выход' }).click();
  await expect(page).toHaveURL(/\/login$/);
  await page.getByLabel('Email *').fill(email);
  await page.getByLabel('Пароль *').fill(TEST_PASSWORD);
  await page.getByRole('button', { name: 'Войти' }).click();

  await expect(page).toHaveURL('/');
  await expect(page.getByRole('banner')).toContainText(nickname);
  await expect(page.getByRole('link', { name: projectTitle })).toBeVisible();
});
