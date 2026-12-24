import { expect, openTicket, signInAs, test, ticketSidebar } from './fixtures';

test('сценарий 5: полный жизненный цикл тикета', async ({ page, api }) => {
  const lead = await api.register('lead');
  const tester = await api.register('tester');
  const developer = await api.register('developer');
  const project = await api.createProject(lead);
  await api.addMember(lead, project, tester, ['TESTER']);
  await api.addMember(lead, project, developer, ['DEVELOPER']);
  const ticket = await api.createTicket(tester, project, {
    title: 'E2E полный цикл бага',
    priority: 'HIGH',
  });

  const release1 = 'v1.0.0';
  const commitLink1 = 'https://gitlab.com/e2e/bugtracker/-/merge_requests/1';
  const release2 = 'v1.0.1';
  const commitLink2 = 'https://gitlab.com/e2e/bugtracker/-/merge_requests/2';

  // 1. Разработчик берёт тикет в работу — ответственный назначается автоматически.
  await signInAs(page, developer);
  await openTicket(page, project, ticket);
  await expect(ticketSidebar(page).getByText('Создан', { exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'Взять тикет в работу' }).click();
  await expect(ticketSidebar(page).getByText('В работе', { exact: true })).toBeVisible();
  await expect(ticketSidebar(page).getByText(developer.user.nickname, { exact: true })).toBeVisible();

  // 2. Передача на проверку: все поля необязательны (решение №17).
  await page.getByRole('button', { name: 'Передать на проверку' }).click();
  const submitDialog = page.getByRole('dialog', {
    name: `Передача на проверку тикета #${ticket.number}`,
  });
  await submitDialog.getByLabel('Релиз').fill(release1);
  await expect(submitDialog.getByLabel('Релиз')).toHaveAttribute('maxlength', '15');
  await submitDialog.getByPlaceholder('https://gitlab.com/project/mr/48').fill(commitLink1);
  await submitDialog.getByLabel('Комментарий').fill('Исправлено, проверьте форму');
  await submitDialog.getByRole('button', { name: 'Передать на проверку' }).click();
  await expect(submitDialog).toBeHidden();

  await expect(ticketSidebar(page).getByText('Исправлен', { exact: true })).toBeVisible();
  await expect(page.getByRole('article')).toHaveCount(1);
  const firstRecord = page.getByRole('article').filter({ hasText: 'Исправление № 1' });
  await expect(firstRecord.getByText('На проверке', { exact: true })).toBeVisible();
  await expect(firstRecord).toContainText(release1);
  await expect(firstRecord).toContainText('Исправлено, проверьте форму');
  await expect(firstRecord.getByRole('link', { name: commitLink1 })).toHaveAttribute('href', commitLink1);

  // 3. Тестировщик возвращает тикет без комментария — запись отклонена.
  await signInAs(page, tester);
  await openTicket(page, project, ticket);
  await page.getByRole('button', { name: 'Вернуть тикет' }).click();
  const reopenDialog = page.getByRole('dialog', {
    name: `Возврат на доработку тикета #${ticket.number}`,
  });
  await expect(reopenDialog.getByLabel('Комментарий (необязательно)')).toHaveValue('');
  await reopenDialog.getByRole('button', { name: 'Вернуть тикет' }).click();
  await expect(reopenDialog).toBeHidden();

  await expect(ticketSidebar(page).getByText('Возвращён', { exact: true })).toBeVisible();
  await expect(
    page.getByRole('article').filter({ hasText: 'Исправление № 1' }).getByText('Отклонено', { exact: true }),
  ).toBeVisible();

  // 4. Разработчик снова берёт тикет и передаёт исправление v1.0.1.
  await signInAs(page, developer);
  await openTicket(page, project, ticket);
  await page.getByRole('button', { name: 'Взять тикет в работу' }).click();
  await expect(ticketSidebar(page).getByText('В работе', { exact: true })).toBeVisible();

  await page.getByRole('button', { name: 'Передать на проверку' }).click();
  const submitDialog2 = page.getByRole('dialog', {
    name: `Передача на проверку тикета #${ticket.number}`,
  });
  await submitDialog2.getByLabel('Релиз').fill(release2);
  await submitDialog2.getByPlaceholder('https://gitlab.com/project/mr/48').fill(commitLink2);
  await submitDialog2.getByRole('button', { name: 'Передать на проверку' }).click();
  await expect(submitDialog2).toBeHidden();

  await expect(ticketSidebar(page).getByText('Исправлен', { exact: true })).toBeVisible();
  await expect(page.getByRole('article')).toHaveCount(2);
  const secondRecord = page.getByRole('article').filter({ hasText: 'Исправление № 2' });
  await expect(secondRecord.getByText('На проверке', { exact: true })).toBeVisible();
  await expect(secondRecord).toContainText(release2);
  await expect(secondRecord.getByRole('link', { name: commitLink2 })).toHaveAttribute('href', commitLink2);
  await expect(
    page.getByRole('article').filter({ hasText: 'Исправление № 1' }).getByText('Отклонено', { exact: true }),
  ).toBeVisible();

  // 5. Тестировщик закрывает тикет без комментария — вторая запись принята.
  await signInAs(page, tester);
  await openTicket(page, project, ticket);
  await page.getByRole('button', { name: 'Закрыть', exact: true }).click();
  const closeDialog = page.getByRole('dialog', { name: `Закрытие тикета #${ticket.number}` });
  await expect(closeDialog.getByLabel('Комментарий (необязательно)')).toHaveValue('');
  await closeDialog.getByRole('button', { name: 'Закрыть тикет' }).click();
  await expect(closeDialog).toBeHidden();

  await expect(ticketSidebar(page).getByText('Закрыт', { exact: true })).toBeVisible();
  await expect(
    page.getByRole('article').filter({ hasText: 'Исправление № 2' }).getByText('Принято', { exact: true }),
  ).toBeVisible();
  await expect(
    page.getByRole('article').filter({ hasText: 'Исправление № 1' }).getByText('Отклонено', { exact: true }),
  ).toBeVisible();

  // 6. Перезагрузка: статус и история сохранились, действий над закрытым тикетом нет.
  await page.reload();
  await expect(page.getByRole('heading', { name: ticket.title })).toBeVisible();
  await expect(ticketSidebar(page).getByText('Закрыт', { exact: true })).toBeVisible();
  await expect(page.getByRole('article')).toHaveCount(2);
  await expect(
    page.getByRole('article').filter({ hasText: 'Исправление № 2' }).getByText('Принято', { exact: true }),
  ).toBeVisible();
  await expect(page.getByRole('button', { name: 'Редактировать' })).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Взять тикет в работу' })).toHaveCount(0);
  await expect(page.getByText('Прикрепить файлы', { exact: true })).toHaveCount(0);
});
