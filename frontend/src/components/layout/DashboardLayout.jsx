import { Suspense, useState } from 'react';
import { Outlet } from 'react-router-dom';
import { NotificationProvider } from '../../context/NotificationContext';
import { Navbar } from '../navbar/Navbar';
import { Sidebar } from '../sidebar/Sidebar';

function ContentLoadingFallback() {
  return (
    <div
      role="status"
      aria-live="polite"
      className="mx-auto max-w-7xl animate-pulse space-y-6"
    >
      <div className="h-28 rounded-xl border border-slate-200 bg-white" />
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {[1, 2, 3, 4].map((i) => (
          <div key={i} className="h-24 rounded-xl border border-slate-200 bg-white" />
        ))}
      </div>
      <div className="h-64 rounded-xl border border-slate-200 bg-white" />
    </div>
  );
}

export function DashboardLayout() {
  const [mobileSidebarOpen, setMobileSidebarOpen] = useState(false);

  return (
    <NotificationProvider>
      <div className="flex min-h-screen bg-slate-50">
        <Sidebar
          open={mobileSidebarOpen}
          onClose={() => setMobileSidebarOpen(false)}
        />
        <div className="flex min-w-0 flex-1 flex-col">
          <Navbar onMenuToggle={() => setMobileSidebarOpen((prev) => !prev)} />
          <main className="min-w-0 flex-1 p-4 sm:p-6">
            <Suspense fallback={<ContentLoadingFallback />}>
              <Outlet />
            </Suspense>
          </main>
        </div>
      </div>
    </NotificationProvider>
  );
}
