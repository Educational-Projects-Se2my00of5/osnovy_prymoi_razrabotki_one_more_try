import { expect, signInAs, test } from './fixtures';

test('сценарий 5: данные проекта обновляются без перезагрузки', async ({ page, api }) => {
  const lead = await api.register('lead');
  const tester = await api.register('tester');
  const project = await api.createProject(lead);

  // 1. Вкладки проекта перечитывают данные с сервера при переходе.
  await signInAs(page, lead);
  await page.goto(`/projects/${project.id}`);
  await expect(page.getByRole('heading', { name: project.title })).toBeVisible();

  const testerMember = await api.addMember(lead, project, tester, ['TESTER']);

  await page.getByRole('link', { name: /Участники/ }).click();
  await expect(page.getByRole('heading', { name: 'Состав команды (2)' })).toBeVisible();
  await expect(page.getByText(tester.user.nickname, { exact: true })).toBeVisible();

  // 2. Пользователь с изменённой ролью видит новые права после возврата в окно.
  await signInAs(page, tester);
  await page.goto(`/projects/${project.id}`);
  await expect(page.getByRole('heading', { name: project.title })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Удалить проект' })).toHaveCount(0);

  await api.updateMemberRoles(lead, project, testerMember, ['TEAM_LEAD']);
  await page.evaluate(() => window.dispatchEvent(new Event('focus')));
  await expect(page.getByRole('button', { name: 'Удалить проект' })).toBeVisible();
});
