import { Buffer } from 'node:buffer';
import { expect, openTicket, signInAs, test, ticketSidebar } from './fixtures';

/** PNG 1×1: вложение к закрытому тикету для проверки режима «только чтение». */
const PIXEL_PNG = Buffer.from(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==',
  'base64',
);

test('сценарий 6: права и закрытый тикет', async ({ page, api }) => {
  const lead = await api.register('lead');
  const author = await api.register('author');
  const otherTester = await api.register('other-tester');
  const developer = await api.register('developer');
  const otherDeveloper = await api.register('developer-two');

  const project = await api.createProject(lead);
  await api.addMember(lead, project, author, ['TESTER']);
  await api.addMember(lead, project, otherTester, ['TESTER']);
  await api.addMember(lead, project, developer, ['DEVELOPER']);
  const otherDeveloperMember = await api.addMember(lead, project, otherDeveloper, ['DEVELOPER']);

  // Активный тикет для закрытия тимлидом.
  const activeToClose = await api.createTicket(author, project, { title: 'E2E активный тикет' });

  // Закрытый тикет с вложением: автор загружает файл до закрытия.
  const closedTicket = await api.createTicket(author, project, { title: 'E2E закрытый тикет' });
  const attachmentName = `closed-${Date.now()}.png`;
  await api.uploadAttachment(author, closedTicket, {
    name: attachmentName,
    mimeType: 'image/png',
    buffer: PIXEL_PNG,
  });
  await api.closeTicket(lead, closedTicket);

  // Активный тикет другого автора в статусе «Исправлен».
  const resolvedByOther = await api.createTicket(otherTester, project, { title: 'E2E чужой тикет' });
  await api.takeToWork(developer, resolvedByOther);
  await api.submitForReview(developer, resolvedByOther, 'v0.9.0', [
    'https://gitlab.com/e2e/bugtracker/-/merge_requests/9',
  ]);

  // Активный тикет, назначенный другому разработчику.
  const assignedToOther = await api.createTicket(author, project, { title: 'E2E тикет на другом разработчике' });
  await api.assignDeveloper(lead, assignedToOther, otherDeveloperMember.id);

  // 1. Тимлид закрывает активный тикет из статуса «Создан».
  await signInAs(page, lead);
  await openTicket(page, project, activeToClose);
  await expect(ticketSidebar(page).getByText('Создан', { exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'Закрыть', exact: true }).click();
  const closeDialog = page.getByRole('dialog', { name: `Закрытие тикета #${activeToClose.number}` });
  await closeDialog.getByRole('button', { name: 'Закрыть тикет' }).click();
  await expect(closeDialog).toBeHidden();
  await expect(ticketSidebar(page).getByText('Закрыт', { exact: true })).toBeVisible();

  // 2. Автор на закрытом тикете: вложения только для чтения, действий нет.
  await signInAs(page, author);
  await openTicket(page, project, closedTicket);
  await expect(ticketSidebar(page).getByText('Закрыт', { exact: true })).toBeVisible();
  await expect(page.getByRole('link', { name: new RegExp(attachmentName) })).toBeVisible();
  await expect(page.getByText('Прикрепить файлы', { exact: true })).toHaveCount(0);
  await expect(page.locator('input[type=file]')).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Редактировать' })).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Вернуть тикет' })).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Закрыть', exact: true })).toHaveCount(0);

  // 3. Разработчик на закрытом тикете не может взять его или передать на проверку.
  await signInAs(page, developer);
  await openTicket(page, project, closedTicket);
  await expect(page.getByRole('button', { name: 'Взять тикет в работу' })).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Передать на проверку' })).toHaveCount(0);

  // 4. Тестировщик на активном тикете другого автора: прав на действия нет.
  await signInAs(page, author);
  await openTicket(page, project, resolvedByOther);
  await expect(ticketSidebar(page).getByText('Исправлен', { exact: true })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Редактировать' })).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Вернуть тикет' })).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Закрыть', exact: true })).toHaveCount(0);

  // 5. Тикет на другом разработчике: взять может только назначенный.
  await signInAs(page, developer);
  await openTicket(page, project, assignedToOther);
  await expect(ticketSidebar(page).getByText(otherDeveloper.user.nickname, { exact: true })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Взять тикет в работу' })).toHaveCount(0);

  await signInAs(page, otherDeveloper);
  await openTicket(page, project, assignedToOther);
  await expect(page.getByRole('button', { name: 'Взять тикет в работу' })).toBeVisible();
});
