import { Buffer } from 'node:buffer';
import { mkdtemp, rm, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { basename, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { expect, openProjectSection, signInAs, test } from './fixtures';

/**
 * Настоящий PNG из макета: на 1×1 пикселе просмотрщик выглядел пустой белой
 * страницей, и глазами нельзя было убедиться, что вложение открылось.
 */
const SAMPLE_IMAGE_PATH = fileURLToPath(new URL('./fixtures/sample-image.png', import.meta.url));

test('сценарий 3: тикет и вложения', async ({ page, api }) => {
  const lead = await api.register('lead');
  const tester = await api.register('tester');
  const project = await api.createProject(lead);
  await api.addMember(lead, project, tester, ['TESTER']);

  const suffix = `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;
  const title = `E2E вложения ${suffix}`;

  // Временная папка: файлы для загрузки не попадают в репозиторий.
  const tempDir = await mkdtemp(join(tmpdir(), 'bugtracker-e2e-'));
  const pngName = basename(SAMPLE_IMAGE_PATH);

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
    await page.locator('input[type=file]').setInputFiles(SAMPLE_IMAGE_PATH);
    const chip = page.getByRole('link', { name: new RegExp(pngName) });
    await expect(chip).toBeVisible();
    await expect(chip).toContainText(/\(\d+ (Б|КБ|МБ)\)/);

    // 4. Обычный клик открывает в новой вкладке маршрут приложения /attachments/... —
    // тот же адрес, что и «Открыть ссылку» из контекстного меню (в адресной строке не blob:).
    const attachmentHref = await chip.getAttribute('href');
    expect(attachmentHref).toMatch(/^\/attachments\/[0-9a-f-]{36}\/[0-9a-f-]{36}$/);
    const [imagePage] = await Promise.all([
      page.context().waitForEvent('page'),
      chip.click(),
    ]);
    await expect.poll(() => new URL(imagePage.url()).pathname).toBe(attachmentHref);
    const viewerImage = imagePage.getByRole('img', { name: pngName });
    await expect(viewerImage).toBeVisible();
    // Видно именно картинку: у неё реальные размеры, а не 1×1 пиксель.
    await expect
      .poll(() => viewerImage.evaluate((node) => (node as HTMLImageElement).naturalWidth))
      .toBeGreaterThan(100);
    await expect(imagePage.getByRole('link', { name: 'Скачать' })).toBeVisible();
    await expect
      .poll(() =>
        imagePage
          .locator('.attachment-viewer-page')
          .evaluate((node) => getComputedStyle(node).backgroundColor),
      )
      .toBe('rgb(255, 255, 255)');
    await imagePage.close();

    // 4.1. Ссылка «открыть в новой вкладке/окне» ведёт на тот же маршрут приложения,
    // а не на защищённый /api/files/** (иначе контекстное меню даёт 401).
    const directPage = await page.context().newPage();
    await directPage.goto(new URL(attachmentHref!, page.url()).toString());
    await expect.poll(() => new URL(directPage.url()).pathname).toBe(attachmentHref);
    const directImage = directPage.getByRole('img', { name: pngName });
    await expect(directImage).toBeVisible();
    await expect
      .poll(() => directImage.evaluate((node) => (node as HTMLImageElement).naturalWidth))
      .toBeGreaterThan(100);
    await expect(directPage.getByRole('link', { name: 'Скачать' })).toBeVisible();
    await directPage.close();

    // 5. Битое изображение: вкладка показывает сообщение и ссылку на скачивание, а не чёрный экран.
    const brokenName = `broken-${suffix}.png`;
    const brokenPath = join(tempDir, brokenName);
    await writeFile(brokenPath, Buffer.from('not a png'));
    await page.locator('input[type=file]').setInputFiles(brokenPath);
    const brokenChip = page.getByRole('link', { name: new RegExp(brokenName) });
    await expect(brokenChip).toBeVisible();
    const [brokenPage] = await Promise.all([
      page.context().waitForEvent('page'),
      brokenChip.click(),
    ]);
    await expect(brokenPage.getByText('Не удалось показать изображение.')).toBeVisible();
    await expect(brokenPage.getByRole('link', { name: 'Скачать' })).toBeVisible();
    await brokenPage.close();

    // 6. Файл больше 5 МБ отклоняется клиентом: ошибка, файла в списке нет, тикет цел.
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
