import { expect, openTicket, signInAs, test, ticketSidebar } from './fixtures';

test('сценарий 4: потеря роли меняет ответственного и статус тикета', async ({ page, api }) => {
  const lead = await api.register('lead');
  const tester = await api.register('tester');
  const developer = await api.register('developer');
  const project = await api.createProject(lead);
  await api.addMember(lead, project, tester, ['TESTER']);
  await api.addMember(lead, project, developer, ['DEVELOPER']);

  const ticket = await api.createTicket(tester, project, { title: 'E2E тикет при смене роли' });
  await api.takeToWork(developer, ticket);

  // 1. Тимлид снимает роль разработчика: тикет теряет ответственного, «В работе» → «Создан».
  await signInAs(page, lead);
  await page.goto(`/projects/${project.id}/members`);
  const developerRow = page.getByRole('row').filter({ hasText: developer.user.nickname });
  await developerRow.getByRole('button', { name: 'Роли' }).click();
  const rolesDialog = page.getByRole('dialog', { name: 'Настройка ролей' });
  await rolesDialog.getByRole('checkbox', { name: 'Тестировщик' }).check();
  await rolesDialog.getByRole('checkbox', { name: 'Разработчик' }).uncheck();
  await rolesDialog.getByRole('button', { name: 'Сохранить' }).click();
  await expect(rolesDialog).toBeHidden();
  await expect(developerRow.getByText('Тестировщик', { exact: true })).toBeVisible();
  await expect(developerRow.getByText('Разработчик', { exact: true })).toHaveCount(0);

  await openTicket(page, project, ticket);
  await expect(ticketSidebar(page).getByText('Создан', { exact: true })).toBeVisible();
  await expect(ticketSidebar(page).getByText('—', { exact: true })).toBeVisible();

  // 2. Пока у автора есть незакрытый тикет, снять роль тестировщика нельзя — ошибка видна в форме.
  await page.goto(`/projects/${project.id}/members`);
  const testerRow = page.getByRole('row').filter({ hasText: tester.user.nickname });
  await testerRow.getByRole('button', { name: 'Роли' }).click();
  const testerRolesDialog = page.getByRole('dialog', { name: 'Настройка ролей' });
  await testerRolesDialog.getByRole('checkbox', { name: 'Разработчик' }).check();
  await testerRolesDialog.getByRole('checkbox', { name: 'Тестировщик' }).uncheck();
  await testerRolesDialog.getByRole('button', { name: 'Сохранить' }).click();
  await expect(
    testerRolesDialog.getByText('Нельзя снять роль тестировщика: у участника есть незакрытые тикеты'),
  ).toBeVisible();
  await expect(testerRolesDialog).toBeVisible();
});
