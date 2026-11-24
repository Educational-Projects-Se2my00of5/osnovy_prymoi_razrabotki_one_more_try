import { Buffer } from 'node:buffer';
import { mkdtemp, rm, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { expect, openProjectSection, signInAs, test } from './fixtures';

/** PNG 1×1 — минимальное изображение для проверки загрузки и просмотра. */
const PIXEL_PNG = Buffer.from(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==',
  'base64',
);

test('сценарий 3: тикет и вложения', async ({ page, api }) => {
  const lead = await api.register('lead');
  const tester = await api.register('tester');
  const project = await api.createProject(lead);
  await api.addMember(lead, project, tester, ['TESTER']);

  const suffix = `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;
  const title = `E2E вложения ${suffix}`;

  // Временная папка: файлы для загрузки не попадают в репозиторий.
  const tempDir = await mkdtemp(join(tmpdir(), 'bugtracker-e2e-'));
  const pngName = `pixel-${suffix}.png`;
  const pngPath = join(tempDir, pngName);
  await writeFile(pngPath, PIXEL_PNG);

  try {
    await signInAs(page, tester);
    await openProjectSection(page, project, 'tickets');
    await expect(page.getByRole('heading', { name: 'Реестр тикетов' })).toBeVisible();

    // 1. Создание тикета через UI: название, описание, приоритет «Высокий».
    await page.getByRole('button', { name: '+ Создать тикет' }).click();
    const createDialog = page.getByRole('dialog', { name: 'Новый тикет' });
    await createDialog.getByLabel('Название *').fill(title);
    await createDialog.getByLabel('Описание *').fill('Шаги: открыть экран, повторить действие');
    await createDialog.getByLabel('Приоритет').selectOption('HIGH');
    await createDialog.getByRole('button', { name: 'Создать тикет' }).click();

    // 2. Открылась карточка: статус «Создан», блок вложений и подсказка о лимите.
    await expect(page).toHaveURL(new RegExp(`/projects/${project.id}/tickets/[0-9a-f-]{36}$`));
    await expect(page.getByRole('heading', { name: title })).toBeVisible();
    const sidebar = page.getByRole('complementary');
    await expect(sidebar.getByText('Создан', { exact: true })).toBeVisible();
    await expect(page.getByRole('heading', { name: 'Вложения', exact: true })).toBeVisible();
    await expect(page.getByText('Прикрепить файлы', { exact: true })).toBeVisible();
    await expect(page.getByText('до 5 МБ на файл')).toBeVisible();

    // 3. Загрузка PNG через скрытый input внутри label.
    await page.locator('input[type=file]').setInputFiles(pngPath);
    const chip = page.getByRole('link', { name: new RegExp(pngName) });
    await expect(chip).toBeVisible();
    await expect(chip).toContainText(/\(\d+ (Б|КБ|МБ)\)/);

    // 4. Изображение открывается в новой вкладке с blob:-URL, а не скачивается.
    const [imagePage] = await Promise.all([
      page.context().waitForEvent('page'),
      chip.click(),
    ]);
    await expect.poll(() => imagePage.url()).toMatch(/^blob:/);
    await imagePage.close();

    // 5. Файл больше 5 МБ отклоняется клиентом: ошибка, файла в списке нет, тикет цел.
    const bigName = `too-big-${suffix}.png`;
    const bigPath = join(tempDir, bigName);
    await writeFile(bigPath, Buffer.alloc(6 * 1024 * 1024, 0x42));
    await page.locator('input[type=file]').setInputFiles(bigPath);
    await expect(page.getByText(`Файл «${bigName}» больше 5 МБ`)).toBeVisible();
    await expect(page.getByRole('link', { name: new RegExp(bigName) })).toHaveCount(0);
    await expect(chip).toBeVisible();
    await expect(page.getByRole('heading', { name: title })).toBeVisible();
  } finally {
    await rm(tempDir, { recursive: true, force: true });
  }
});
