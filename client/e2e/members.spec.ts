import { expect, signInAs, test } from './fixtures';

test('сценарий 2: участники и роли', async ({ page, api }) => {
  const lead = await api.register('lead');
  const tester = await api.register('tester');
  const developer = await api.register('developer');
  const project = await api.createProject(lead);

  await signInAs(page, lead);
  await page.goto(`/projects/${project.id}/members`);
  await expect(page.getByRole('heading', { name: 'Состав команды (1)' })).toBeVisible();

  // 1–2. Добавление тестировщика по email с ролью.
  await page.getByRole('button', { name: 'Добавить участника' }).click();
  const addTesterDialog = page.getByRole('dialog', { name: 'Добавление участника' });
  await addTesterDialog.getByLabel('Email *').fill(tester.user.email);
  await addTesterDialog.getByRole('checkbox', { name: 'Тестировщик' }).check();
  await addTesterDialog.getByRole('button', { name: 'Добавить' }).click();
  await expect(addTesterDialog).toBeHidden();

  // 3. Участник в списке с бейджем «Тестировщик».
  const testerRow = page.getByRole('row').filter({ hasText: tester.user.nickname });
  await expect(testerRow.getByText('Тестировщик', { exact: true })).toBeVisible();

  // 4. То же для разработчика.
  await page.getByRole('button', { name: 'Добавить участника' }).click();
  const addDeveloperDialog = page.getByRole('dialog', { name: 'Добавление участника' });
  await addDeveloperDialog.getByLabel('Email *').fill(developer.user.email);
  await addDeveloperDialog.getByRole('checkbox', { name: 'Разработчик' }).check();
  await addDeveloperDialog.getByRole('button', { name: 'Добавить' }).click();
  await expect(addDeveloperDialog).toBeHidden();

  const developerRow = page.getByRole('row').filter({ hasText: developer.user.nickname });
  await expect(developerRow.getByText('Разработчик', { exact: true })).toBeVisible();

  // 5. Второй ролью тестировщика становится «Разработчик» — видны оба бейджа.
  await testerRow.getByRole('button', { name: 'Роли' }).click();
  const rolesDialog = page.getByRole('dialog', { name: 'Настройка ролей' });
  await rolesDialog.getByRole('checkbox', { name: 'Разработчик' }).check();
  await rolesDialog.getByRole('button', { name: 'Сохранить' }).click();
  await expect(rolesDialog).toBeHidden();
  await expect(testerRow.getByText('Тестировщик', { exact: true })).toBeVisible();
  await expect(testerRow.getByText('Разработчик', { exact: true })).toBeVisible();

  // 6. У единственного тимлида кнопки «Удалить» нет, у остальных — есть.
  const leadRow = page.getByRole('row').filter({ hasText: lead.user.nickname });
  await expect(leadRow.getByRole('button', { name: 'Удалить' })).toHaveCount(0);
  await expect(testerRow.getByRole('button', { name: 'Удалить' })).toBeVisible();
  await expect(developerRow.getByRole('button', { name: 'Удалить' })).toBeVisible();

  // 7. Тестировщику участники доступны только для просмотра.
  await signInAs(page, tester);
  await page.goto(`/projects/${project.id}/members`);
  await expect(page.getByRole('heading', { name: 'Состав команды (3)' })).toBeVisible();
  await expect(page.getByText(developer.user.nickname, { exact: true })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Добавить участника' })).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Роли' })).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Удалить' })).toHaveCount(0);
});
