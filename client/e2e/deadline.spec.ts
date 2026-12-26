import { expect, openTicket, signInAs, test, ticketSidebar } from './fixtures';

test('сценарий 7: срок тикета не раньше 2000 года', async ({ page, api }) => {
  const lead = await api.register('lead');
  const tester = await api.register('tester');
  const project = await api.createProject(lead);
  await api.addMember(lead, project, tester, ['TESTER']);
  const ticket = await api.createTicket(tester, project, { title: 'E2E срок тикета' });

  await signInAs(page, tester);
  await openTicket(page, project, ticket);
  await ticketSidebar(page).getByRole('button', { name: 'Календарь' }).click();
  const deadlineDialog = page.getByRole('dialog', { name: 'Назначить срок' });
  const dateInput = deadlineDialog.getByLabel('Срок');
  await expect(dateInput).toHaveAttribute('min', '2000-01-01');

  // Древний срок из бага «Древний срок у бага» не сохраняется
  await dateInput.fill('0965-03-22');
  await deadlineDialog.getByRole('button', { name: 'Сохранить' }).click();
  await expect(deadlineDialog.getByText('Срок должен быть не раньше 2000 года')).toBeVisible();
  await expect(deadlineDialog).toBeVisible();
  await expect(ticketSidebar(page).getByText('Не задан')).toBeVisible();

  // Корректный срок сохраняется и отображается в карточке
  await dateInput.fill('2026-12-31');
  await deadlineDialog.getByRole('button', { name: 'Сохранить' }).click();
  await expect(deadlineDialog).toBeHidden();
  await expect(ticketSidebar(page).getByText('31 декабря 2026')).toBeVisible();
});
