import { Route, Routes } from 'react-router-dom';
import { RequireAuth, RequireGuest } from './auth/guards';
import { Layout } from './components/Layout';
import { ProjectLayout } from './components/ProjectLayout';
import { AttachmentPage } from './pages/AttachmentPage';
import { LoginPage } from './pages/LoginPage';
import { MembersPage } from './pages/MembersPage';
import { NotFoundPage } from './pages/NotFoundPage';
import { ProjectHomePage } from './pages/ProjectHomePage';
import { ProjectsPage } from './pages/ProjectsPage';
import { RegisterPage } from './pages/RegisterPage';
import { TicketPage } from './pages/TicketPage';
import { TicketsPage } from './pages/TicketsPage';

/**
 * Маршруты по таблице IA (docs/diagrams/06_информационная-архитектура.md).
 * Формы — модалки поверх страниц.
 */
export default function App() {
  return (
    <Routes>
      <Route element={<Layout />}>
        <Route
          path="/login"
          element={
            <RequireGuest>
              <LoginPage />
            </RequireGuest>
          }
        />
        <Route
          path="/register"
          element={
            <RequireGuest>
              <RegisterPage />
            </RequireGuest>
          }
        />
        <Route
          path="/"
          element={
            <RequireAuth>
              <ProjectsPage />
            </RequireAuth>
          }
        />
        <Route
          path="/projects/:projectId"
          element={
            <RequireAuth>
              <ProjectLayout />
            </RequireAuth>
          }
        >
          <Route index element={<ProjectHomePage />} />
          <Route path="tickets" element={<TicketsPage />} />
          <Route path="tickets/:ticketId" element={<TicketPage />} />
          <Route path="members" element={<MembersPage />} />
        </Route>
        <Route path="*" element={<NotFoundPage />} />
      </Route>
      <Route
        path="/attachments/:ticketId/:attachmentId"
        element={
          <RequireAuth>
            <AttachmentPage />
          </RequireAuth>
        }
      />
    </Routes>
  );
}
