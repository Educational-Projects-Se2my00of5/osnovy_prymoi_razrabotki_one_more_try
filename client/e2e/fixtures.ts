import type { Buffer } from 'node:buffer';
import { expect, test as base } from '@playwright/test';
import type { APIRequestContext, APIResponse, Locator, Page } from '@playwright/test';

/** Пароль тестовых аккаунтов: только локальный контур, реальных секретов здесь нет. */
export const TEST_PASSWORD = 'E2e-password-1';

export type ProjectRole = 'TEAM_LEAD' | 'TESTER' | 'DEVELOPER';
export type TicketPriority = 'LOW' | 'MEDIUM' | 'HIGH';
export type TicketStatus = 'CREATED' | 'IN_PROGRESS' | 'RESOLVED' | 'REOPENED' | 'CLOSED';

export interface ApiUser {
  id: string;
  nickname: string;
  email: string;
}

export interface AuthSession {
  token: string;
  user: ApiUser;
}

export interface TestAccount extends AuthSession {
  password: string;
}

export interface TestProject {
  id: string;
  title: string;
  description: string;
  owner: TestAccount;
}

export interface TestMember {
  id: string;
  user: ApiUser;
  roles: ProjectRole[];
}

export interface TestTicket {
  id: string;
  number: number;
  title: string;
  status: TicketStatus;
}

let sequence = 0;

/** Уникальный суффикс: прогоны не конфликтуют и не зависят от порядка тестов. */
function uniqueSuffix(): string {
  sequence += 1;
  return `${Date.now()}-${sequence}-${Math.random().toString(36).slice(2, 8)}`;
}

function bearer(account: TestAccount): Record<string, string> {
  return { Authorization: `Bearer ${account.token}` };
}

/**
 * API-хелперы предусловий: пользователи, проект, участники и тикеты создаются
 * запросами, чтобы проверяемый сценарий проходил через UI. В teardown фикстуры
 * удаляются созданные проекты: сначала их тикеты, затем сам проект каскадом.
 */
export class ApiClient {
  private readonly createdProjects: { owner: TestAccount; projectId: string }[] = [];

  constructor(private readonly request: APIRequestContext) {}

  async register(prefix: string): Promise<TestAccount> {
    const suffix = uniqueSuffix();
    const email = `e2e-${prefix}-${suffix}@example.test`;
    const nickname = `e2e-${prefix}-${suffix}`;
    const response = await this.request.post('/api/auth/register', {
      data: { email, nickname, password: TEST_PASSWORD },
    });
    await this.expectStatus(response, 201, `регистрация ${email}`);
    return this.login(email);
  }

  /** POST /auth/register возвращает только пользователя — токен берём у /auth/login. */
  async login(email: string, password = TEST_PASSWORD): Promise<TestAccount> {
    const response = await this.request.post('/api/auth/login', { data: { email, password } });
    await this.expectStatus(response, 200, `вход ${email}`);
    const session = (await response.json()) as AuthSession;
    return { token: session.token, user: session.user, password };
  }

  async createProject(owner: TestAccount, title = `E2E проект ${uniqueSuffix()}`): Promise<TestProject> {
    const description = 'Проект, созданный для E2E-теста';
    const response = await this.request.post('/api/projects', {
      headers: bearer(owner),
      data: { title, description },
    });
    await this.expectStatus(response, 201, `создание проекта ${title}`);
    const project = (await response.json()) as { id: string };
    this.trackProject(owner, project.id);
    return { id: project.id, title, description, owner };
  }

  /** Регистрирует проект, созданный в UI, для автоматической очистки. */
  trackProject(owner: TestAccount, projectId: string): void {
    this.createdProjects.push({ owner, projectId });
  }

  async addMember(
    owner: TestAccount,
    project: TestProject,
    account: TestAccount,
    roles: ProjectRole[],
  ): Promise<TestMember> {
    const response = await this.request.post(`/api/projects/${project.id}/members`, {
      headers: bearer(owner),
      data: { email: account.user.email, roles },
    });
    await this.expectStatus(response, 201, `добавление участника ${account.user.email}`);
    return (await response.json()) as TestMember;
  }

  async updateMemberRoles(
    owner: TestAccount,
    project: TestProject,
    member: TestMember,
    roles: ProjectRole[],
  ): Promise<void> {
    const response = await this.request.put(`/api/projects/${project.id}/members/${member.id}/roles`, {
      headers: bearer(owner),
      data: { roles },
    });
    await this.expectStatus(response, 200, `изменение ролей ${member.user.email}`);
  }

  async createTicket(
    author: TestAccount,
    project: TestProject,
    fields: { title?: string; description?: string; priority?: TicketPriority } = {},
  ): Promise<TestTicket> {
    const title = fields.title ?? `E2E тикет ${uniqueSuffix()}`;
    const response = await this.request.post(`/api/projects/${project.id}/tickets`, {
      headers: bearer(author),
      data: {
        title,
        description: fields.description ?? 'Описание и шаги воспроизведения',
        priority: fields.priority ?? 'MEDIUM',
      },
    });
    await this.expectStatus(response, 201, `создание тикета ${title}`);
    const ticket = (await response.json()) as { id: string; number: number };
    return { id: ticket.id, number: ticket.number, title, status: 'CREATED' };
  }

  async takeToWork(account: TestAccount, ticket: TestTicket): Promise<void> {
    const response = await this.request.post(`/api/tickets/${ticket.id}/take`, {
      headers: bearer(account),
    });
    await this.expectStatus(response, 200, 'взятие тикета в работу');
  }

  async submitForReview(
    account: TestAccount,
    ticket: TestTicket,
    release: string | null,
    commitLinks: string[],
    developerComment?: string,
  ): Promise<void> {
    const response = await this.request.post(`/api/tickets/${ticket.id}/submit-review`, {
      headers: bearer(account),
      data: { release, commitLinks, developerComment: developerComment ?? null },
    });
    await this.expectStatus(response, 200, 'передача тикета на проверку');
  }

  async closeTicket(account: TestAccount, ticket: TestTicket, comment?: string): Promise<void> {
    const response = await this.request.post(`/api/tickets/${ticket.id}/close`, {
      headers: bearer(account),
      data: { testerComment: comment ?? null },
    });
    await this.expectStatus(response, 200, 'закрытие тикета');
  }

  async assignDeveloper(
    owner: TestAccount,
    ticket: TestTicket,
    memberId: string,
  ): Promise<void> {
    const response = await this.request.post(`/api/tickets/${ticket.id}/assign`, {
      headers: bearer(owner),
      data: { assignedId: memberId },
    });
    await this.expectStatus(response, 200, 'назначение ответственного');
  }

  async uploadAttachment(
    author: TestAccount,
    ticket: TestTicket,
    file: { name: string; mimeType: string; buffer: Buffer },
  ): Promise<void> {
    const response = await this.request.post(`/api/tickets/${ticket.id}/attachments`, {
      headers: bearer(author),
      multipart: { files: file },
    });
    await this.expectStatus(response, 201, `загрузка вложения ${file.name}`);
  }

  /**
   * Удаляет только данные, созданные этим тестом: сначала тикеты (тимлид),
   * затем проект — каскадом уходят участники, вложения и записи исправлений.
   * Чужие проекты не трогаем.
   */
  async cleanup(): Promise<void> {
    const projects = this.createdProjects.splice(0).reverse();
    const failures: string[] = [];
    for (const { owner, projectId } of projects) {
      const ticketsResponse = await this.request.get(`/api/projects/${projectId}/tickets`, {
        headers: bearer(owner),
      });
      if (ticketsResponse.ok()) {
        const tickets = (await ticketsResponse.json()) as { id: string }[];
        for (const ticket of tickets) {
          const response = await this.request.delete(`/api/tickets/${ticket.id}`, {
            headers: bearer(owner),
          });
          if (response.status() !== 204 && response.status() !== 404) {
            failures.push(`тикет ${ticket.id}: ${response.status()} ${await response.text()}`);
          }
        }
      }
      const response = await this.request.delete(`/api/projects/${projectId}`, {
        headers: bearer(owner),
      });
      if (response.status() !== 204) {
        failures.push(`проект ${projectId}: ${response.status()} ${await response.text()}`);
      }
    }
    if (failures.length > 0) {
      throw new Error(`Не удалось удалить тестовые данные: ${failures.join('; ')}`);
    }
  }

  private async expectStatus(response: APIResponse, expected: number, action: string): Promise<void> {
    if (response.status() !== expected) {
      throw new Error(
        `API «${action}»: ожидался статус ${expected}, получен ${response.status()}: ${await response.text()}`,
      );
    }
  }
}

/**
 * Вход через форму логина, чтобы шаг был виден в UI Mode. Перед входом чистим
 * прошлую сессию: при смене роли иначе сработает редирект с /login на главную.
 */
export async function signInAs(page: Page, account: TestAccount): Promise<void> {
  await page.goto('/');
  await page.evaluate(() => {
    localStorage.removeItem('bugtracker.token');
    localStorage.removeItem('bugtracker.user');
  });
  await page.goto('/login');
  await page.getByLabel('Email *').fill(account.user.email);
  await page.getByLabel('Пароль *').fill(account.password);
  await page.getByRole('button', { name: 'Войти' }).click();
  await expect(page.getByRole('heading', { name: 'Проекты' })).toBeVisible();
}

export async function openProjectSection(
  page: Page,
  project: TestProject,
  section: 'tickets' | 'members',
): Promise<void> {
  await page.goto(`/projects/${project.id}/${section}`);
}

export async function openTicket(
  page: Page,
  project: TestProject,
  ticket: TestTicket,
): Promise<void> {
  await page.goto(`/projects/${project.id}/tickets/${ticket.id}`);
  await expect(page.getByRole('heading', { name: ticket.title })).toBeVisible();
}

/** Боковая панель карточки тикета: статус, ответственный, срок, кнопки действий. */
export function ticketSidebar(page: Page): Locator {
  return page.getByRole('complementary');
}

export const test = base.extend<{ api: ApiClient }>({
  api: async ({ request }, use) => {
    const api = new ApiClient(request);
    try {
      await use(api);
    } finally {
      await api.cleanup();
    }
  },
});

export { expect };
