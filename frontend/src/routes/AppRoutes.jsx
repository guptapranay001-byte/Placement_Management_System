import { lazy, Suspense } from 'react';
import { Navigate, Route, Routes } from 'react-router-dom';
import { ProtectedRoute } from '../components/common/ProtectedRoute';
import { PublicRoute } from '../components/common/PublicRoute';
import { DashboardLayout } from '../components/layout/DashboardLayout';
import { ADMIN_ROLES, SUPER_ADMIN_ROLE } from '../utils/roleRoutes';

const LandingPage = lazy(() => import('../pages/landing/LandingPage'));
const LoginPage = lazy(() => import('../pages/login/LoginPage'));
const RegisterPage = lazy(() => import('../pages/register/RegisterPage'));

const StudentLoginPage = lazy(() => import('../pages/auth/StudentLoginPage'));
const CompanyLoginPage = lazy(() => import('../pages/auth/CompanyLoginPage'));
const AdminLoginPage = lazy(() => import('../pages/auth/AdminLoginPage'));
const StudentRegisterPage = lazy(() => import('../pages/auth/StudentRegisterPage'));
const CompanyRegisterPage = lazy(() => import('../pages/auth/CompanyRegisterPage'));
const VerifyEmailPage = lazy(() => import('../pages/auth/VerifyEmailPage'));
const OAuthCallbackPage = lazy(() => import('../pages/auth/OAuthCallbackPage'));

const AdminDashboard = lazy(() => import('../pages/admin/Dashboard'));
const ManageBranchAdmins = lazy(() => import('../pages/admin/ManageBranchAdmins'));
const ManageStudents = lazy(() => import('../pages/admin/ManageStudents'));
const ManageCompanies = lazy(() => import('../pages/admin/ManageCompanies'));
const ManageDrives = lazy(() => import('../pages/admin/ManageDrives'));
const AdminApplications = lazy(() => import('../pages/admin/AdminApplications'));
const AdminInterviews = lazy(() => import('../pages/admin/AdminInterviews'));
const AdminOffers = lazy(() => import('../pages/admin/AdminOffers'));
const AdminAttendance = lazy(() => import('../pages/admin/AdminAttendance'));
const AdminAnnouncements = lazy(() => import('../pages/admin/AdminAnnouncements'));
const Reports = lazy(() => import('../pages/admin/Reports'));

const StudentDashboard = lazy(() => import('../pages/student/Dashboard'));
const PlacementDrives = lazy(() => import('../pages/student/PlacementDrives'));
const DriveDetails = lazy(() => import('../pages/student/DriveDetails'));
const StudentProfile = lazy(() => import('../pages/student/Profile'));
const MyApplications = lazy(() => import('../pages/student/MyApplications'));
const MyResume = lazy(() => import('../pages/student/MyResume'));
const MyInterviews = lazy(() => import('../pages/student/MyInterviews'));
const MyOffers = lazy(() => import('../pages/student/MyOffers'));
const MyAttendance = lazy(() => import('../pages/student/MyAttendance'));

const CompanyDashboard = lazy(() => import('../pages/company/Dashboard'));
const CompanyProfile = lazy(() => import('../pages/company/CompanyProfile'));
const Applicants = lazy(() => import('../pages/company/Applicants'));
const CompanyInterviews = lazy(() => import('../pages/company/Interviews'));
const CompanyOffers = lazy(() => import('../pages/company/Offers'));

const NotificationCenter = lazy(() => import('../pages/common/NotificationCenter'));

function RouteLoadingFallback() {
  return (
    <div
      role="status"
      aria-live="polite"
      className="flex min-h-screen items-center justify-center bg-slate-50 text-sm font-medium text-slate-600"
    >
      Loading workspace...
    </div>
  );
}

export function AppRoutes() {
  return (
    <Suspense fallback={<RouteLoadingFallback />}>
      <Routes>
        <Route path="/" element={<LandingPage />} />
        <Route path="/auth/oauth2/callback" element={<OAuthCallbackPage />} />

        <Route element={<PublicRoute />}>
          <Route path="/student/login" element={<StudentLoginPage />} />
          <Route path="/student/register" element={<StudentRegisterPage />} />
          <Route path="/student/verify-email" element={<VerifyEmailPage />} />
          <Route path="/company/login" element={<CompanyLoginPage />} />
          <Route path="/company/register" element={<CompanyRegisterPage />} />
          <Route path="/admin/login" element={<AdminLoginPage />} />
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />
        </Route>

        <Route element={<ProtectedRoute allowedRoles={ADMIN_ROLES} loginPath="/admin/login" />}>
          <Route path="/admin" element={<DashboardLayout />}>
            <Route index element={<Navigate to="/admin/dashboard" replace />} />
            <Route path="dashboard" element={<AdminDashboard />} />
            <Route path="students" element={<ManageStudents />} />
            <Route path="drives" element={<ManageDrives />} />
            <Route path="applications" element={<AdminApplications />} />
            <Route path="interviews" element={<AdminInterviews />} />
            <Route path="offers" element={<AdminOffers />} />
            <Route path="attendance" element={<AdminAttendance />} />
            <Route path="announcements" element={<AdminAnnouncements />} />
            <Route path="notifications" element={<NotificationCenter />} />
            <Route path="reports" element={<Reports />} />

            <Route element={<ProtectedRoute allowedRoles={[SUPER_ADMIN_ROLE]} loginPath="/admin/login" />}>
              <Route path="branch-admins" element={<ManageBranchAdmins />} />
              <Route path="companies" element={<ManageCompanies />} />
            </Route>
          </Route>
        </Route>

        <Route element={<ProtectedRoute allowedRoles={['STUDENT']} loginPath="/student/login" />}>
          <Route path="/student" element={<DashboardLayout />}>
            <Route index element={<Navigate to="/student/dashboard" replace />} />
            <Route path="dashboard" element={<StudentDashboard />} />
            <Route path="drives" element={<PlacementDrives />} />
            <Route path="drives/:driveId" element={<DriveDetails />} />
            <Route path="profile" element={<StudentProfile />} />
            <Route path="applications" element={<MyApplications />} />
            <Route path="resume" element={<MyResume />} />
            <Route path="interviews" element={<MyInterviews />} />
            <Route path="offers" element={<MyOffers />} />
            <Route path="attendance" element={<MyAttendance />} />
            <Route path="preparation" element={<Navigate to="/student/dashboard" replace />} />
            <Route path="notifications" element={<NotificationCenter />} />
          </Route>
        </Route>

        <Route element={<ProtectedRoute allowedRoles={['COMPANY']} loginPath="/company/login" />}>
          <Route path="/company" element={<DashboardLayout />}>
            <Route index element={<Navigate to="/company/dashboard" replace />} />
            <Route path="dashboard" element={<CompanyDashboard />} />
            <Route path="profile" element={<CompanyProfile />} />
            <Route path="applicants" element={<Applicants />} />
            <Route path="interviews" element={<CompanyInterviews />} />
            <Route path="offers" element={<CompanyOffers />} />
            <Route path="notifications" element={<NotificationCenter />} />
            <Route path="post-job" element={<Navigate to="/company/dashboard" replace />} />
          </Route>
        </Route>

        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </Suspense>
  );
}
