# Role Permissions Matrix

PlaceTrack enforces role-based access control at three layers: React route/UI guards ([`roleRoutes.js`](../frontend/src/utils/roleRoutes.js)), Spring Security HTTP/method authorization (`@PreAuthorize`), and database-backed ownership/branch scoping (`AdminScopeResolver`, `BranchAccessService`).

## Official Branches
`CSE`, `IT`, `CSAI`, `ME`, `CE`, `EE`, `AIDS`, `ECE` (`AI` is rejected; `CSE` and `CSAI` are independent).

## Role Capabilities

| Capability | `SUPER_ADMIN` | `BRANCH_ADMIN` | `STUDENT` | `COMPANY` |
| :--- | :--- | :--- | :--- | :--- |
| **Login Portal** | `/admin/login` | `/admin/login` | `/student/login` | `/company/login` |
| **Manage Branch Admins** | Full CRUD | Denied (`403`) | Denied (`403`) | Denied (`403`) |
| **Manage Students** | All 8 branches + Delete | Assigned branch only; no Delete | Own profile only | Denied (`403`) |
| **View Student Resumes** | All 8 branches + Delete | Same-branch read/download only | Own resume CRUD | Denied (`403`) |
| **Manage Companies** | Full CRUD + Verify + Activate/Deactivate | Denied (`403`) | Denied (`403`) | Own profile & recruiter info |
| **Placement Drives (Admin)** | Create, Edit, Status, Delete, View (All branches) | Read-only View (Assigned branch only) | Denied (`403`) | Denied (`403`) |
| **Open Placement Drives (Student)** | Denied (`403`) | Denied (`403`) | View & check eligibility (Own authoritative branch) | Denied (`403`) |
| **Applications** | View all & update status | Assigned branch only; view & update status | Apply, view own, withdraw active | View & update status on own drives |
| **Interviews** | Full oversight, feedback & delete | Assigned branch only; view, schedule, reschedule, status & feedback (no delete) | View own interviews | Schedule interviews, status & feedback on own drives |
| **Offers** | Full CRUD, release, withdraw, letter & delete | Read-only (assigned branch only; no create/edit/release/withdraw/delete) | View own released offers; accept/reject; download letter | Create, edit, release, withdraw, delete draft & letter on own drives |
| **Attendance** | View, mark, update & delete | Assigned branch only; view, mark & update (no delete) | View own attendance | Denied (`403`) |
| **Analytics & Reports** | Global analytics (`/admin/reports`) | Assigned branch only (`/admin/reports`) | Denied (`403`) | Denied (`403`) |
| **Notifications & Announcements** | Own inbox + global announcements + system log | Own inbox + assigned-branch announcements (create/edit/delete; no system log) | Own inbox | Own inbox |
