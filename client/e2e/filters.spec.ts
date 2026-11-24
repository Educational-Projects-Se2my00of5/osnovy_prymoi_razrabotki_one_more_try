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
  await api.addMember(lead, project, developer, ['DEVELOPER']);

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
  const statusSelect = page.getByRole('combobox', { name: 'Статус' });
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

  // 3. Фильтр по статусу «Создан»: тикет «В работе» исчезает.
  await statusSelect.selectOption('CREATED');
  await page.getByRole('button', { name: 'Применить' }).click();
  await expect.poll(() => ticketTitles(page)).toEqual([oldTicket.title, middleTicket.title]);
  await expect(page.getByText(newTicket.title)).toHaveCount(0);

  // 4. Поиск по части названия оставляет один тикет.
  await searchInput.fill('оплате');
  await page.getByRole('button', { name: 'Применить' }).click();
  await expect.poll(() => ticketTitles(page)).toEqual([oldTicket.title]);

  // 5. «Сбросить» возвращает все тикеты и умолчания.
  await page.getByRole('button', { name: 'Сбросить' }).click();
  await expect(searchInput).toHaveValue('');
  await expect(statusSelect).toHaveValue('');
  await expect(sortSelect).toHaveValue('createdAt');
  await expect(directionSelect).toHaveValue('asc');
  await expect.poll(() => ticketTitles(page)).toEqual([
    oldTicket.title,
    middleTicket.title,
    newTicket.title,
  ]);
});
