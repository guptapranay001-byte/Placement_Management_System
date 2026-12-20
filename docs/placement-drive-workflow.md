# Placement Drive & Application Workflow

This document summarizes the end-to-end Placement Drive and Student Application workflow implemented across Phases 5B and 5C.

## 1. Company Readiness
1. A company registers via `/company/register` (or is profiled by `SUPER_ADMIN`).
2. `SUPER_ADMIN` verifies the company (`CompanyVerificationStatus.VERIFIED`) and ensures its account is enabled (`User.enabled == true`).
3. Disabled companies cannot host new drives or transition drives to `OPEN`, even if `verificationStatus == VERIFIED`.

## 2. Drive Creation & Multi-Branch Configuration (`SUPER_ADMIN`)
1. `SUPER_ADMIN` creates or edits a drive in `/admin/drives` (`DriveFormModal`) selecting one or more of the 8 official JECRC Foundation branches (`CSE`, `IT`, `CSAI`, `ME`, `CE`, `EE`, `AIDS`, `ECE`).
2. `PlacementDriveMapper` normalizes and validates every branch code; `AI` and unknown values return `400 Bad Request`.
3. Drives start as `DRAFT` or `OPEN` and transition through `DRAFT`, `OPEN`, `CLOSED`, `COMPLETED`, or `CANCELLED`. `COMPLETED` and `CANCELLED` drives are immutable.

## 3. Automatic Drive Closure
- `PlacementDriveClosureScheduler` runs periodically (`app.drive.closure-check-interval-ms=60000`, toggleable via `app.drive.closure-scheduler-enabled=true`).
- Expired `OPEN` drives (`applicationClosingDate < now`) are atomically transitioned to `CLOSED` while preserving `DRAFT`, `COMPLETED`, `CANCELLED`, future `OPEN` drives, and all existing applications.

## 4. Branch Admin Read-Only Visibility (`BRANCH_ADMIN`)
- `BRANCH_ADMIN` accesses `/admin/drives` in read-only mode.
- `GET /api/v1/drives` and `GET /api/v1/drives/{driveId}` resolve `AdminScope` from the database and return only drives whose `eligibleBranches` include the admin's assigned branch.

## 5. Student Discovery, Eligibility & Application (`STUDENT`)
1. **Discovery**: `/student/drives` calls `GET /api/v1/drives/open` without a client-supplied branch override; the backend filters by the student's authoritative DB branch.
2. **Direct Details**: `/student/drives/:driveId` calls `GET /api/v1/drives/open/{driveId}` directly (`403` if closed, company disabled/unverified, or outside the student's branch; `404` if missing).
3. **Eligibility Check**: `GET /api/v1/drives/{driveId}/eligibility` evaluates `verificationPassed`, `placementStatusPassed`, `applicationWindowOpen`, `cgpaPassed`, `backlogsPassed`, `branchPassed`, `graduationYearPassed`, and `skillsPassed`.
4. **Application**: Eligible students submit via `POST /api/v1/applications` during an open window (with duplicate prevention) and track or withdraw (`APPLIED`, `UNDER_REVIEW`, `SHORTLISTED` -> `WITHDRAWN`) on `/student/applications`.
