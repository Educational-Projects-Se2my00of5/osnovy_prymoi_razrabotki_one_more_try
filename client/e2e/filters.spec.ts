import type { Page } from '@playwright/test';
import { expect, openProjectSection, signInAs, test } from './fixtures';

/** Заголовки тикетов в текущем порядке реестра. */
async function ticketTitles(page: Page): Promise<string[]> {
  const rows = page.getByRole('link').filter({ hasText: 'Статус -' });
  return rows.evaluateAll((links) =>
    links.map((link) => link.querySelector('.ticket-row-title')?.textContent?.trim() ?? ''),
  );
}

test('сценарий 4: фильтры и сортировка реестра', async ({ page, api }) => {
  const lead = await api.register('lead');
  const tester = await api.register('tester');
  const developer = await api.register('developer');
  const project = await api.createProject(lead);
  await api.addMember(lead, project, tester, ['TESTER']);
  const developerMember = await api.addMember(lead, project, developer, ['DEVELOPER']);

  // Предусловие: три тикета с разными приоритетами; последний — «В работе».
  const oldTicket = await api.createTicket(tester, project, { title: 'Баг в оплате', priority: 'MEDIUM' });
  const middleTicket = await api.createTicket(tester, project, { title: 'Проблема со входом', priority: 'LOW' });
  const newTicket = await api.createTicket(tester, project, { title: 'Ошибка в корзине', priority: 'HIGH' });
  await api.takeToWork(developer, newTicket);

  await signInAs(page, tester);
  await openProjectSection(page, project, 'tickets');
  await expect(page.getByRole('heading', { name: 'Реестр тикетов' })).toBeVisible();

  const sortSelect = page.getByRole('combobox', { name: 'Сортировка' });
  const directionSelect = page.getByRole('combobox', { name: 'Направление' });
  const statusFilter = page.getByRole('button', { name: /^Статус:/ });
  const priorityFilter = page.getByRole('button', { name: /^Приоритет:/ });
  const assignedFilter = page.getByRole('button', { name: /^Ответственный:/ });
  const searchInput = page.getByPlaceholder('Поиск по тикетам');

  // 1. По умолчанию — дата создания, «От меньшего»: старый тикет выше нового.
  await expect(sortSelect).toHaveValue('createdAt');
  await expect(directionSelect).toHaveValue('asc');
  await expect.poll(() => ticketTitles(page)).toEqual([
    oldTicket.title,
    middleTicket.title,
    newTicket.title,
  ]);

  // 2. Приоритет, «От большего»: Высокий → Средний → Низкий.
  await sortSelect.selectOption('priority');
  await directionSelect.selectOption('desc');
  await page.getByRole('button', { name: 'Применить' }).click();
  await expect.poll(() => ticketTitles(page)).toEqual([
    newTicket.title,
    oldTicket.title,
    middleTicket.title,
  ]);

  // Ещё два тикета для проверки исключения «Исправлен» и «Закрыт».
  const resolvedTicket = await api.createTicket(tester, project, {
    title: 'Баг в профиле',
    priority: 'HIGH',
  });
  await api.assignDeveloper(lead, resolvedTicket, developerMember.id);
  await api.takeToWork(developer, resolvedTicket);
  await api.submitForReview(developer, resolvedTicket, null, []);
  const closedTicket = await api.createTicket(tester, project, {
    title: 'Баг в старой версии',
    priority: 'LOW',
  });
  await api.closeTicket(lead, closedTicket);

  // 3. «Сбросить» возвращает все тикеты и умолчания сортировки.
  await page.getByRole('button', { name: 'Сбросить' }).click();
  await expect(sortSelect).toHaveValue('createdAt');
  await expect(directionSelect).toHaveValue('asc');
  await expect.poll(() => ticketTitles(page)).toEqual([
    oldTicket.title,
    middleTicket.title,
    newTicket.title,
    resolvedTicket.title,
    closedTicket.title,
  ]);

  // 4. Мультивыбор статусов «для разработчика»: Создан + В работе + Возвращён.
  await statusFilter.click();
  await page.getByRole('checkbox', { name: 'Создан' }).check();
  await page.getByRole('checkbox', { name: 'В работе' }).check();
  await page.getByRole('checkbox', { name: 'Возвращён' }).check();
  await expect(statusFilter).toHaveText(/Статус: 3 выбрано/);
  await page.keyboard.press('Escape');
  await page.getByRole('button', { name: 'Применить' }).click();
  await expect.poll(() => ticketTitles(page)).toEqual([
    oldTicket.title,
    middleTicket.title,
    newTicket.title,
  ]);
  await expect(page.getByText(resolvedTicket.title)).toHaveCount(0);
  await expect(page.getByText(closedTicket.title)).toHaveCount(0);

  // 5. Мультивыбор приоритетов: Низкий + Средний.
  await page.getByRole('button', { name: 'Сбросить' }).click();
  await priorityFilter.click();
  await page.getByRole('checkbox', { name: 'Низкий' }).check();
  await page.getByRole('checkbox', { name: 'Средний' }).check();
  await expect(priorityFilter).toHaveText(/Приоритет: 2 выбрано/);
  await page.keyboard.press('Escape');
  await page.getByRole('button', { name: 'Применить' }).click();
  await expect.poll(() => ticketTitles(page)).toEqual([
    oldTicket.title,
    middleTicket.title,
    closedTicket.title,
  ]);

  // 6. «Для тестировщика»: оставить только «Исправлен».
  await page.getByRole('button', { name: 'Сбросить' }).click();
  await statusFilter.click();
  await page.getByRole('checkbox', { name: 'Исправлен' }).check();
  await expect(statusFilter).toHaveText(/Статус: Исправлен/);
  await page.keyboard.press('Escape');
  await page.getByRole('button', { name: 'Применить' }).click();
  await expect.poll(() => ticketTitles(page)).toEqual([resolvedTicket.title]);

  // 7. Поиск по части названия оставляет один тикет.
  await page.getByRole('button', { name: 'Сбросить' }).click();
  await searchInput.fill('оплате');
  await page.getByRole('button', { name: 'Применить' }).click();
  await expect.poll(() => ticketTitles(page)).toEqual([oldTicket.title]);

  // 8. Финальный сброс: пустые мультифильтры и все тикеты на месте.
  await page.getByRole('button', { name: 'Сбросить' }).click();
  await expect(searchInput).toHaveValue('');
  await expect(statusFilter).toHaveText(/Статус: Все/);
  await expect(priorityFilter).toHaveText(/Приоритет: Все/);
  await expect(assignedFilter).toHaveText(/Ответственный: Все/);
  await expect(sortSelect).toHaveValue('createdAt');
  await expect(directionSelect).toHaveValue('asc');
  await expect.poll(() => ticketTitles(page)).toEqual([
    oldTicket.title,
    middleTicket.title,
    newTicket.title,
    resolvedTicket.title,
    closedTicket.title,
  ]);
});
