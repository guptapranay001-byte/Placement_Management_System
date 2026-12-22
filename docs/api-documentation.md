# API Documentation

## Base URL & Interactive Swagger UI
- Base API prefix: `http://localhost:8080/api/v1`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs` (enabled in `dev` profile / disabled by default)
- Swagger UI: `http://localhost:8080/swagger-ui.html` (enabled in `dev` profile via `--spring.profiles.active=dev` or `SPRINGDOC_API_DOCS_ENABLED=true` and `SPRINGDOC_SWAGGER_UI_ENABLED=true`)
- Security scheme: `bearerAuth` (`HTTP Bearer` JWT). Public readiness (`GET /api/v1/health`) and public auth routes (`/register`, `/verify-email`, `/resend-otp`, `/login`, `/refresh`, `/logout`, `/oauth2/google/authorize`, `/oauth2/google/callback`, `/oauth2/exchange`) declare empty operation security (`"security": []`); all protected routes require `bearerAuth`.
- Paginated endpoints expand `page`, `size`, and `sort` query parameters (`@ParameterObject`), and PDF download endpoints declare `application/pdf` (`format: binary`) responses.

## Standard Response Envelopes
Success responses use `ApiResponse<T>`:
```json
{
  "success": true,
  "message": "...",
  "data": {},
  "timestamp": "2026-12-17T09:30:00Z"
}
```

Error responses use `ApiErrorResponse`:
```json
{
  "success": false,
  "status": 400,
  "error": "Bad Request",
  "message": "Validation failed",
  "path": "/api/v1/auth/register",
  "timestamp": "2026-12-17T09:30:00Z",
  "validationErrors": {}
}
```

---

## Phase 1: Authentication Endpoints (`/api/v1/auth`)

| Method | Endpoint | Access | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/health` | Public | Service readiness check |
| `POST` | `/api/v1/auth/register` | Public | Register `STUDENT` (`@jecrc.ac.in` only by default, deriving `institution` & canonical `branch`) or `COMPANY` account |
| `POST` | `/api/v1/auth/verify-email` | Public | Verify pending student email via 6-digit OTP and return `institution` and `branch` |
| `POST` | `/api/v1/auth/resend-otp` | Public | Resend verification OTP for a pending student account |
| `POST` | `/api/v1/auth/login` | Public | Authenticate with optional `expectedPortal` (`ADMIN`, `STUDENT`, `COMPANY`) / `expectedRole`, returning access + refresh tokens and `user.institution` / `user.branch` |
| `POST` | `/api/v1/auth/refresh` | Public | Rotate refresh token and issue new access token |
| `POST` | `/api/v1/auth/logout` | Public | Revoke a single refresh token |
| `POST` | `/api/v1/auth/logout-all` | Authenticated | Revoke all active refresh tokens for current user |
| `GET` | `/api/v1/auth/me` | Authenticated | Fetch current user summary including persisted `institution` and `branch` |
| `GET` | `/api/v1/auth/oauth2/google/authorize` | Public | Initiate Google OAuth 2.0 Authorization Code + PKCE (`S256`) login (`portal=STUDENT` default; `302` redirect or `403` when disabled) |
| `GET` | `/api/v1/auth/oauth2/google/callback` | Public | Validate `state`/PKCE/JWKS ID token, enforce institutional & account-linking rules, and redirect to frontend `#code=` or `#error=` fragment |
| `POST` | `/api/v1/auth/oauth2/exchange` | Public | Atomically consume single-use hashed handoff code (`{ "code": "..." }`) and return PlaceTrack `AuthResponse` (JWT + rotating refresh token) |

---

## Phase 2: Student Management Endpoints (`/api/v1/students`)

### Endpoint Summary

| Method | Endpoint | Required Role | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/students/me` | `STUDENT` | Create own student profile |
| `GET` | `/api/v1/students/me` | `STUDENT` | Retrieve own full student profile |
| `PUT` | `/api/v1/students/me` | `STUDENT` | Update own profile (resets `VERIFIED` to `PENDING` if protected academic fields change) |
| `PATCH` | `/api/v1/students/me/skills` | `STUDENT` | Update skills list |
| `PATCH` | `/api/v1/students/me/certifications` | `STUDENT` | Update certifications list |
| `GET` | `/api/v1/students/me/completion` | `STUDENT` | Retrieve profile completion breakdown (`0–100%`) |
| `POST` | `/api/v1/students` | `SUPER_ADMIN`, `BRANCH_ADMIN` | Create student profile linked to an existing `STUDENT` user (branch-scoped for `BRANCH_ADMIN`) |
| `GET` | `/api/v1/students` | `SUPER_ADMIN`, `BRANCH_ADMIN` | List and filter students with pagination (branch-scoped for `BRANCH_ADMIN`) |
| `GET` | `/api/v1/students/unprofiled-users` | `SUPER_ADMIN`, `BRANCH_ADMIN` | List registered `STUDENT` users without a student profile (branch-scoped for `BRANCH_ADMIN`) |
| `GET` | `/api/v1/students/{studentId}` | `SUPER_ADMIN`, `BRANCH_ADMIN` | Retrieve full student profile by student ID (branch-scoped for `BRANCH_ADMIN`) |
| `PUT` | `/api/v1/students/{studentId}` | `SUPER_ADMIN`, `BRANCH_ADMIN` | Admin update of student profile (branch-scoped for `BRANCH_ADMIN`) |
| `PATCH` | `/api/v1/students/{studentId}/verification` | `SUPER_ADMIN`, `BRANCH_ADMIN` | Verify or reject student profile (`PENDING`, `VERIFIED`, `REJECTED`; branch-scoped for `BRANCH_ADMIN`) |
| `PATCH` | `/api/v1/students/{studentId}/placement-status` | `SUPER_ADMIN`, `BRANCH_ADMIN` | Update placement status (`UNPLACED`, `PLACED`, `OPTED_OUT`; branch-scoped for `BRANCH_ADMIN`) |
| `DELETE` | `/api/v1/students/{studentId}` | `SUPER_ADMIN` | Delete a student profile record (`SUPER_ADMIN` only) |

### Example Payloads

#### 1. Create / Update Student Profile (`POST /api/v1/students/me`, `PUT /api/v1/students/me`, `PUT /api/v1/students/{studentId}`)

> **Authoritative Institution & Branch Rule**: When the linked `User` has an institutional assignment (`institution`) or canonical department (`branch`: `CSE`, `IT`, `CSAI`, `ME`, `CE`, `EE`, `AIDS`, `ECE`), the backend silently overwrites `academicDetails.collegeName` and `academicDetails.branch` from the `User` record on both creation and updates. CSE AI specialisation students belong to `CSAI` (`.csaiYY@jecrc.ac.in`), while `AIDS` (`.aidsYY@jecrc.ac.in`) is a distinct branch and `.aiYY@jecrc.ac.in` is rejected. Client-submitted mismatches do not alter stored institution or branch values.

Request body:
```json
{
  "personalInfo": {
    "phone": "+91 9876543210",
    "alternatePhone": "+91 9123456789",
    "dateOfBirth": "2005-08-20",
    "gender": "FEMALE",
    "address": "Hostel Block B, Campus Road",
    "city": "Jaipur",
    "state": "Rajasthan",
    "pincode": "302022",
    "linkedinUrl": "https://linkedin.com/in/ishita-verma",
    "githubUrl": "https://github.com/ishita-verma",
    "portfolioUrl": "https://ishita.dev",
    "bio": "Final-year CSE student focused on Java backend and distributed systems."
  },
  "academicDetails": {
    "collegeName": "JECRC University",
    "course": "B.Tech",
    "branch": "CSE",
    "enrollmentNumber": "23BCON321",
    "currentSemester": 7,
    "graduationYear": 2027,
    "cgpa": 8.85,
    "activeBacklogs": 0,
    "totalBacklogs": 0
  },
  "educationDetails": {
    "tenthSchool": "St. Xavier School",
    "tenthBoard": "CBSE",
    "tenthPassingYear": 2021,
    "tenthPercentage": 95.0,
    "twelfthSchool": "St. Xavier School",
    "twelfthBoard": "CBSE",
    "twelfthPassingYear": 2023,
    "twelfthPercentage": 92.4,
    "totalCredits": 160.0,
    "gapYears": 0,
    "achievements": "Smart India Hackathon Finalist"
  },
  "skills": ["Java", "Spring Boot", "MySQL", "React"],
  "certifications": [
    {
      "title": "AWS Certified Cloud Practitioner",
      "issuingOrganization": "Amazon Web Services",
      "issueDate": "2025-01-15",
      "expiryDate": "2028-01-15",
      "credentialId": "AWS-CCP-12345",
      "credentialUrl": "https://aws.amazon.com/verification"
    }
  ]
}
```

Response (`201 Created` / `200 OK`):
```json
{
  "success": true,
  "message": "Student profile created successfully",
  "data": {
    "id": 1,
    "userId": 12,
    "fullName": "Ishita Verma",
    "email": "ishita.verma@college.edu",
    "personalInfo": {
      "phone": "+91 9876543210",
      "alternatePhone": "+91 9123456789",
      "dateOfBirth": "2005-08-20",
      "gender": "FEMALE",
      "address": "Hostel Block B, Campus Road",
      "city": "Jaipur",
      "state": "Rajasthan",
      "pincode": "302022",
      "linkedinUrl": "https://linkedin.com/in/ishita-verma",
      "githubUrl": "https://github.com/ishita-verma",
      "portfolioUrl": "https://ishita.dev",
      "bio": "Final-year CSE student focused on Java backend and distributed systems."
    },
    "academicDetails": {
      "collegeName": "JECRC University",
      "course": "B.Tech",
      "branch": "CSE",
      "enrollmentNumber": "23BCON321",
      "currentSemester": 7,
      "graduationYear": 2027,
      "cgpa": 8.85,
      "activeBacklogs": 0,
      "totalBacklogs": 0
    },
    "educationDetails": {
      "tenthSchool": "St. Xavier School",
      "tenthBoard": "CBSE",
      "tenthPassingYear": 2021,
      "tenthPercentage": 95.0,
      "twelfthSchool": "St. Xavier School",
      "twelfthBoard": "CBSE",
      "twelfthPassingYear": 2023,
      "twelfthPercentage": 92.4,
      "totalCredits": 160.0,
      "gapYears": 0,
      "achievements": "Smart India Hackathon Finalist"
    },
    "skills": ["Java", "Spring Boot", "MySQL", "React"],
    "certifications": [
      {
        "title": "AWS Certified Cloud Practitioner",
        "issuingOrganization": "Amazon Web Services",
        "issueDate": "2025-01-15",
        "expiryDate": "2028-01-15",
        "credentialId": "AWS-CCP-12345",
        "credentialUrl": "https://aws.amazon.com/verification"
      }
    ],
    "verificationStatus": "PENDING",
    "placementStatus": "UNPLACED",
    "verificationRemarks": null,
    "profileCompletion": {
      "completionPercentage": 100,
      "complete": true,
      "sections": {
        "personalInfoScore": 25,
        "personalInfoMax": 25,
        "academicDetailsScore": 30,
        "academicDetailsMax": 30,
        "educationDetailsScore": 25,
        "educationDetailsMax": 25,
        "skillsScore": 10,
        "skillsMax": 10,
        "certificationsScore": 10,
        "certificationsMax": 10
      },
      "missingSections": []
    },
    "createdAt": "2026-12-17T18:40:00",
    "updatedAt": "2026-12-17T18:40:00"
  },
  "timestamp": "2026-12-17T13:10:00Z"
}
```

#### 2. Update Skills (`PATCH /api/v1/students/me/skills`)
Request body:
```json
{
  "skills": ["Java", "Spring Boot", "MySQL", "Docker"]
}
```
Response (`200 OK`): Returns the updated `StudentProfileResponse` wrapped in `ApiResponse`.

#### 3. Update Certifications (`PATCH /api/v1/students/me/certifications`)
Request body:
```json
{
  "certifications": [
    {
      "title": "Oracle Certified Java Programmer",
      "issuingOrganization": "Oracle",
      "issueDate": "2025-03-10",
      "credentialId": "OCPJ-21-987",
      "credentialUrl": "https://education.oracle.com/verify"
    }
  ]
}
```
Response (`200 OK`): Returns the updated `StudentProfileResponse` wrapped in `ApiResponse`.

#### 4. Profile Completion (`GET /api/v1/students/me/completion`)
Response (`200 OK`):
```json
{
  "success": true,
  "message": "Profile completion calculated",
  "data": {
    "completionPercentage": 75,
    "complete": false,
    "sections": {
      "personalInfoScore": 20,
      "personalInfoMax": 25,
      "academicDetailsScore": 30,
      "academicDetailsMax": 30,
      "educationDetailsScore": 25,
      "educationDetailsMax": 25,
      "skillsScore": 0,
      "skillsMax": 10,
      "certificationsScore": 0,
      "certificationsMax": 10
    },
    "missingSections": ["PERSONAL_INFO", "SKILLS", "CERTIFICATIONS"]
  },
  "timestamp": "2026-12-17T13:10:00Z"
}
```

#### 5. Admin Create Student (`POST /api/v1/students`)
Request body: Same payload as `StudentProfileRequest` with top-level `"userId": 12` referencing an existing `STUDENT` user account.
Response (`201 Created`): Returns `ApiResponse<StudentProfileResponse>`.

#### 6. Admin List / Filter Students (`GET /api/v1/students`)
Query parameters (all optional): `branch`, `graduationYear`, `minCgpa`, `maxBacklogs`, `verificationStatus`, `placementStatus`, `search`, `page`, `size`, `sort`.
Response (`200 OK`):
```json
{
  "success": true,
  "message": "Students fetched successfully",
  "data": {
    "content": [
      {
        "id": 1,
        "userId": 12,
        "fullName": "Ishita Verma",
        "email": "ishita.verma@college.edu",
        "enrollmentNumber": "23BCON321",
        "collegeName": "JECRC University",
        "course": "B.Tech",
        "branch": "CSE",
        "currentSemester": 7,
        "graduationYear": 2027,
        "cgpa": 8.85,
        "activeBacklogs": 0,
        "verificationStatus": "PENDING",
        "placementStatus": "UNPLACED",
        "profileCompletionPercentage": 100,
        "updatedAt": "2026-12-17T18:40:00"
      }
    ],
    "page": 0,
    "size": 20,
    "totalElements": 1,
    "totalPages": 1,
    "last": true
  },
  "timestamp": "2026-12-17T13:10:00Z"
}
```

#### 6A. Admin List Unprofiled Student Users (`GET /api/v1/students/unprofiled-users`)
- **Required Role**: `SUPER_ADMIN` or `BRANCH_ADMIN`.
- **Branch Isolation**:
  - `SUPER_ADMIN` may query across all eight official JECRC Foundation branches (`CSE`, `IT`, `CSAI`, `ME`, `CE`, `EE`, `AIDS`, `ECE`) or filter by a specific `branch`.
  - `BRANCH_ADMIN` is restricted strictly to their assigned department branch; explicit requests for another branch return `403 Forbidden`.
- **Query Parameters (all optional)**:
  - `branch`: Official branch code (`CSE`, `IT`, `CSAI`, `ME`, `CE`, `EE`, `AIDS`, `ECE`).
  - `search`: Case-insensitive partial match against `fullName` or `email`.
  - `page`, `size` (default `20`), `sort` (default `createdAt,desc`; allowed sort fields: `id`, `fullName`, `email`, `institution`, `branch`, `createdAt` — invalid fields return `400 Bad Request`).
- **Behavior**: Returns only users with role `STUDENT` who do not yet have a record in `students` (`COMPANY` and admin accounts are excluded). Safe summary omits password hashes, JWTs, and refresh tokens.

Response (`200 OK`):
```json
{
  "success": true,
  "message": "Unprofiled student users fetched successfully",
  "data": {
    "content": [
      {
        "userId": 14,
        "fullName": "Rohan Mehta",
        "email": "rohan.mehta.it27@jecrc.ac.in",
        "institution": "JECRC_FOUNDATION",
        "branch": "IT",
        "createdAt": "2026-12-20T14:20:00"
      }
    ],
    "page": 0,
    "size": 20,
    "totalElements": 1,
    "totalPages": 1,
    "last": true
  },
  "timestamp": "2026-12-20T08:50:00Z"
}
```

#### 7. Admin Verify / Reject Student (`PATCH /api/v1/students/{studentId}/verification`)
Request body (`verificationRemarks` required when `REJECTED`):
```json
{
  "verificationStatus": "VERIFIED",
  "verificationRemarks": "10th, 12th, and current semester mark sheets verified."
}
```
Response (`200 OK`): Returns updated `ApiResponse<StudentProfileResponse>`.

#### 8. Admin Update Placement Status (`PATCH /api/v1/students/{studentId}/placement-status`)
Request body:
```json
{
  "placementStatus": "PLACED"
}
```
Response (`200 OK`): Returns updated `ApiResponse<StudentProfileResponse>`.

#### 9. Admin Delete Student (`DELETE /api/v1/students/{studentId}`)
Response (`200 OK`):
```json
{
  "success": true,
  "message": "Student profile deleted successfully",
  "timestamp": "2026-12-17T13:10:00Z"
}
```

---

## Phase 3: Company Management Endpoints (`/api/v1/companies`)

### Endpoint Summary

| Method | Endpoint | Required Role | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/companies/me` | `COMPANY` | Create own company profile |
| `GET` | `/api/v1/companies/me` | `COMPANY` | Retrieve own company profile |
| `PUT` | `/api/v1/companies/me` | `COMPANY` | Update own company profile (resets `VERIFIED` to `PENDING` if identity fields change) |
| `PATCH` | `/api/v1/companies/me/recruiter` | `COMPANY` | Update primary recruiter details |
| `POST` | `/api/v1/companies` | `SUPER_ADMIN` | Create company profile linked to an existing `COMPANY` user |
| `GET` | `/api/v1/companies` | `SUPER_ADMIN` | List and filter companies with pagination and safe sort allowlist |
| `GET` | `/api/v1/companies/unprofiled-users` | `SUPER_ADMIN` | List registered `COMPANY` users without an existing company profile |
| `GET` | `/api/v1/companies/{companyId}` | `SUPER_ADMIN` | Fetch full company profile by ID |
| `PUT` | `/api/v1/companies/{companyId}` | `SUPER_ADMIN` | Admin update of company profile |
| `PATCH` | `/api/v1/companies/{companyId}/verification` | `SUPER_ADMIN` | Verify or reject company (`PENDING`, `VERIFIED`, `REJECTED`) |
| `PATCH` | `/api/v1/companies/{companyId}/account-status` | `SUPER_ADMIN` | Enable or disable the associated `COMPANY` user account |
| `DELETE` | `/api/v1/companies/{companyId}` | `SUPER_ADMIN` | Delete company profile record (keeps `users` account) |

> **Ownership & Access Rules**:
> - `COMPANY` users can create, view, and update **only their own** company profile and primary recruiter info via `/api/v1/companies/me` and `/api/v1/companies/me/recruiter` (resolved from the authenticated JWT principal). `COMPANY` users cannot access `/api/v1/companies` or another company's profile (`403 Forbidden`).
> - `BRANCH_ADMIN` has no company-management privileges and receives `403 Forbidden` on all `/api/v1/companies/**` endpoints.
> - `accountEnabled` (`true` = `Active`, `false` = `Disabled`) is exposed on both `CompanyProfileResponse` and `CompanySummaryResponse`.

### Example Payloads

#### 1. Create / Update Company Profile (`POST /api/v1/companies/me`, `PUT /api/v1/companies/me`, `PUT /api/v1/companies/{companyId}`)

Request body (`companySize`: `STARTUP_1_50`, `SMALL_51_200`, `MEDIUM_201_1000`, `LARGE_1001_5000`, `ENTERPRISE_5000_PLUS`):
```json
{
  "companyName": "Acme Cloud Labs",
  "industry": "Cloud Software",
  "website": "https://acme.com",
  "description": "Enterprise cloud infrastructure and developer tools platform.",
  "location": "Bengaluru, India",
  "companySize": "LARGE_1001_5000",
  "contactEmail": "careers@acme.com",
  "contactNumber": "+91 8012345678",
  "logoUrl": "https://acme.com/assets/logo.png",
  "recruiterInfo": {
    "name": "Meera Nair",
    "designation": "University Relations Lead",
    "email": "meera.nair@acme.com",
    "phone": "+91 9820011223",
    "linkedinUrl": "https://linkedin.com/in/meeranair"
  }
}
```

Response (`201 Created` / `200 OK`):
```json
{
  "success": true,
  "message": "Company profile created successfully",
  "data": {
    "id": 1,
    "userId": 21,
    "accountFullName": "Acme Talent Team",
    "accountEmail": "talent@acme.com",
    "accountEnabled": true,
    "companyName": "Acme Cloud Labs",
    "industry": "Cloud Software",
    "website": "https://acme.com",
    "description": "Enterprise cloud infrastructure and developer tools platform.",
    "location": "Bengaluru, India",
    "companySize": "LARGE_1001_5000",
    "contactEmail": "careers@acme.com",
    "contactNumber": "+91 8012345678",
    "logoUrl": "https://acme.com/assets/logo.png",
    "recruiterInfo": {
      "name": "Meera Nair",
      "designation": "University Relations Lead",
      "email": "meera.nair@acme.com",
      "phone": "+91 9820011223",
      "linkedinUrl": "https://linkedin.com/in/meeranair"
    },
    "verificationStatus": "PENDING",
    "verificationRemarks": null,
    "verifiedAt": null,
    "verifiedByUserId": null,
    "createdAt": "2026-12-17T20:55:00",
    "updatedAt": "2026-12-17T20:55:00"
  },
  "timestamp": "2026-12-17T15:25:00Z"
}
```

#### 2. Update Primary Recruiter (`PATCH /api/v1/companies/me/recruiter`)
Request body:
```json
{
  "recruiterInfo": {
    "name": "Siddharth Joshi",
    "designation": "Campus Recruitment Manager",
    "email": "siddharth@acme.com",
    "phone": "+91 9810098100",
    "linkedinUrl": "https://linkedin.com/in/siddharthjoshi"
  }
}
```

#### 3. Admin Create Company (`POST /api/v1/companies`)
Request body: Same payload as `CompanyProfileRequest` with top-level `"userId": 21` referencing an existing `COMPANY` user account.

#### 4. Admin List / Filter Companies (`GET /api/v1/companies`)
Query parameters (all optional): `industry`, `location`, `companySize`, `verificationStatus`, `search`, `page`, `size`, `sort` (allowed sort fields: `id`, `companyName`, `industry`, `location`, `companySize`, `verificationStatus`, `createdAt`, `updatedAt`, `user.fullName`, `user.email`; unsupported or sensitive sort fields such as `user.password` return `400 Bad Request`).

#### 4A. Admin List Unprofiled Company Users (`GET /api/v1/companies/unprofiled-users`)
- **Required Role**: `SUPER_ADMIN` only (`403 Forbidden` for `BRANCH_ADMIN`, `COMPANY`, `STUDENT`).
- **Query Parameters (all optional)**: `search` (case-insensitive match on `fullName` or `email`), `page`, `size` (default `20`), `sort` (default `createdAt,desc`; allowed fields: `id`, `fullName`, `email`, `enabled`, `createdAt`).
- **Behavior**: Returns only registered `COMPANY` users who do not yet have a record in `companies`. Excludes already-profiled companies, `STUDENT`, and admin accounts. Safe DTO omits password hashes, JWTs, and refresh tokens.

Response (`200 OK`):
```json
{
  "success": true,
  "message": "Unprofiled company users fetched successfully",
  "data": {
    "content": [
      {
        "userId": 24,
        "fullName": "Beta Recruiter",
        "email": "beta@beta.io",
        "enabled": true,
        "createdAt": "2026-12-20T18:10:00"
      }
    ],
    "page": 0,
    "size": 20,
    "totalElements": 1,
    "totalPages": 1,
    "last": true
  },
  "timestamp": "2026-12-20T12:40:00Z"
}
```

#### 5. Admin Verify / Reject Company (`PATCH /api/v1/companies/{companyId}/verification`)
Request body (`verificationRemarks` required when `REJECTED`):
```json
{
  "verificationStatus": "VERIFIED",
  "verificationRemarks": "Corporate domain and MCA registration verified."
}
```

#### 6. Admin Activate / Deactivate Company Account (`PATCH /api/v1/companies/{companyId}/account-status`)
- **Required Role**: `SUPER_ADMIN` only.
- **Behavior**: Updates `User.enabled` for the associated `COMPANY` user. When `enabled` is set to `false` (`Disabled`), all active refresh tokens for that user are immediately revoked and subsequent login/refresh attempts are rejected, while preserving the company profile and any linked placement drives.

Request body:
```json
{
  "enabled": false
}
```
Response (`200 OK`): Returns `ApiResponse<CompanyProfileResponse>` with updated `"accountEnabled": false`.

---

## Phase 4: Placement Drive Management Endpoints (`/api/v1/drives`)

All `/api/v1/drives/**` endpoints require Bearer JWT authentication (`401 Unauthorized` when missing or invalid).

### Endpoint Summary

| Method | Endpoint | Required Role | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/drives` | `SUPER_ADMIN` | Create a placement drive for a `VERIFIED` and `enabled` company (`201 Created`) |
| `GET` | `/api/v1/drives` | `SUPER_ADMIN`, `BRANCH_ADMIN` | List drives with pagination, sorting, and filters (`companyId`, `status`, `workMode`, `employmentType`, `branch`, `graduationYear`, `minCtcLpa`, `search`). Branch-scoped for `BRANCH_ADMIN` |
| `GET` | `/api/v1/drives/{driveId}` | `SUPER_ADMIN`, `BRANCH_ADMIN` | Get full placement drive details (`PlacementDriveResponse`). `403` for `BRANCH_ADMIN` if drive does not include assigned branch |
| `PUT` | `/api/v1/drives/{driveId}` | `SUPER_ADMIN` | Update a placement drive (`COMPLETED`/`CANCELLED` drives locked) |
| `PATCH` | `/api/v1/drives/{driveId}/status` | `SUPER_ADMIN` | Change drive status (`DRAFT`, `OPEN`, `CLOSED`, `COMPLETED`, `CANCELLED`) |
| `DELETE` | `/api/v1/drives/{driveId}` | `SUPER_ADMIN` | Delete a placement drive |
| `GET` | `/api/v1/drives/open` | `STUDENT` | Browse currently `OPEN` drives eligible for the student's authoritative database branch (`workMode`, `employmentType`, `branch`, `graduationYear`, `search`) |
| `GET` | `/api/v1/drives/open/{driveId}` | `STUDENT` | Get full `PlacementDriveResponse` for an `OPEN` drive eligible for the student's authoritative branch |
| `GET` | `/api/v1/drives/{driveId}/eligibility` | `STUDENT` | Evaluate student eligibility (`DriveEligibilityResponse`) for an accessible drive in the student's branch |

### Role-Based Authorization

* **`SUPER_ADMIN`**: Full placement drive lifecycle management (`POST`, `PUT`, `PATCH`, `DELETE`, `GET`) across all eight official branches.
* **`BRANCH_ADMIN`**: Read-only access to `GET /api/v1/drives` and `GET /api/v1/drives/{driveId}` scoped to their database-assigned `User.branch`. If a `branch` query param is supplied for another branch, or if `GET /api/v1/drives/{driveId}` targets a drive without their assigned branch (or with empty `eligibleBranches`), the backend returns `403 Forbidden`. Cannot create, edit, delete, or change drive status (`403 Forbidden`).
* **`STUDENT`**: Can browse open drives (`GET /api/v1/drives/open`), view full open drive details (`GET /api/v1/drives/open/{driveId}`), evaluate eligibility (`GET /api/v1/drives/{driveId}/eligibility`), and apply via `POST /api/v1/applications`.
* **`COMPANY`**: No access to admin or student `/api/v1/drives/**` endpoints (`403 Forbidden`).

### Official Branch Rules

* Only the eight official JECRC Foundation branches are permitted: `CSE`, `IT`, `CSAI`, `ME`, `CE`, `EE`, `AIDS`, `ECE`.
* `CSE` and `CSAI` are independent branches and are never merged.
* `AI` is **not** an independent branch and is rejected with `400 Bad Request` on create/update.
* `BRANCH_ADMIN` scope is always resolved from authenticated database records (`AdminScopeResolver`).
* `STUDENT` branch is always resolved from authoritative database records (`User.branch` -> institutional email policy -> `Student.branch`). Passing a conflicting `branch` query parameter on `GET /api/v1/drives/open` returns `403 Forbidden`.
* Multi-branch drives are visible only to students and `BRANCH_ADMIN` users whose branch is included in `eligibleBranches`.

### Company Eligibility, Pagination & Sorting

* Creating a drive or keeping/transitioning a drive to `OPEN` requires `company.verificationStatus == VERIFIED` **and** `company.user.enabled == true`. Disabled verified companies are rejected (`400 Bad Request` / `403 Forbidden`).
* `GET /api/v1/drives` and `GET /api/v1/drives/open` expand `page`, `size`, and `sort` as individual query parameters.
* **Allowed sort properties** (`ALLOWED_ADMIN_SORT_PROPERTIES` / `ALLOWED_OPEN_SORT_PROPERTIES`): `id`, `jobTitle`, `jobLocation`, `workMode`, `employmentType`, `ctcLpa`, `stipendMonthly`, `minCgpa`, `maxActiveBacklogs`, `vacancies`, `applicationOpeningDate`, `applicationClosingDate`, `status`, `createdAt`, `updatedAt`, `company.companyName`. Unsupported sort properties return `400 Bad Request`.
* **HTTP status codes**: `200 OK`, `201 Created` (`POST`), `400 Bad Request` (validation, compensation, date, branch, or sort errors), `401 Unauthorized` (unauthenticated), `403 Forbidden` (role/branch/company-account/closed-drive access denied), `404 Not Found` (missing drive, company, or student profile).

### Eligibility & Application Integration

* `GET /api/v1/drives/{driveId}/eligibility` evaluates all rules without mutating state and returns `DriveEligibilityResponse`:
  * `eligible`: overall boolean decision (`true` only when every check passes).
  * `applicationWindowOpen`: drive is `OPEN` and `applicationOpeningDate <= now <= applicationClosingDate`.
  * `verificationPassed`: student `verificationStatus == VERIFIED`.
  * `placementStatusPassed`: student `placementStatus == UNPLACED`.
  * `cgpaPassed`: `student.cgpa >= drive.minCgpa`.
  * `backlogsPassed`: `student.activeBacklogs <= drive.maxActiveBacklogs`.
  * `branchPassed`: student's authoritative branch is in `drive.eligibleBranches`.
  * `graduationYearPassed`: `drive.eligibleGraduationYears` is empty or contains `student.graduationYear`.
  * `skillsPassed`, `matchedSkills`, `missingSkills`: case-insensitive comparison against `drive.requiredSkills`.
  * `reasons`: human-readable list of unmet requirements when `eligible == false`.
* Cross-branch drives and `DRAFT`/`CANCELLED` drives return `403 Forbidden` before eligibility details are disclosed.
* Submitting an application via `POST /api/v1/applications` re-evaluates eligibility, enforces open window and active resume policy (`app.application.require-active-resume`, default `false`), and prevents duplicate applications (`409 Conflict`).

### Automatic Placement Drive Closure

* `PlacementDriveClosureScheduler` periodically transitions expired `OPEN` drives (`applicationClosingDate < now`) to `CLOSED` via an atomic bulk update (`PlacementDriveRepository.closeExpiredOpenDrives`) and updates `updatedAt`.
* `DRAFT`, `COMPLETED`, `CANCELLED`, non-expired `OPEN` drives, and all existing student applications are preserved unchanged.
* Scheduler properties in `application.properties`:
  * `app.drive.closure-scheduler-enabled=${DRIVE_CLOSURE_SCHEDULER_ENABLED:true}` (enable/disable automatic closure).
  * `app.drive.closure-check-interval-ms=${DRIVE_CLOSURE_CHECK_INTERVAL_MS:60000}` (execution delay in milliseconds; default `60000` ms).

### Example Payloads

#### 1. Admin Create / Update Placement Drive (`POST /api/v1/drives`, `PUT /api/v1/drives/{driveId}`)

Request body:
```json
{
  "companyId": 1,
  "jobTitle": "Platform Software Engineer",
  "jobDescription": "Build scalable distributed backend services with Java 21, Spring Boot, and MySQL.",
  "jobLocation": "Bengaluru, India",
  "workMode": "HYBRID",
  "employmentType": "FULL_TIME",
  "ctcLpa": 15.0,
  "stipendMonthly": null,
  "salaryDetails": "13 LPA Base + 2 LPA Joining Bonus",
  "minCgpa": 7.5,
  "maxActiveBacklogs": 0,
  "eligibleBranches": ["CSE", "IT", "CSAI"],
  "eligibleGraduationYears": [2027],
  "requiredSkills": ["Java", "Spring Boot", "MySQL"],
  "vacancies": 10,
  "applicationOpeningDate": "2026-12-17T10:00:00",
  "applicationClosingDate": "2026-12-31T23:59:00",
  "selectionProcess": "Online Assessment -> Technical Round 1 -> Technical Round 2 -> HR",
  "status": "OPEN"
}
```

Response (`201 Created` / `200 OK` — `PlacementDriveResponse`, also returned by `GET /api/v1/drives/{driveId}` and `GET /api/v1/drives/open/{driveId}`):
```json
{
  "success": true,
  "message": "Placement drive created successfully",
  "data": {
    "id": 1,
    "companyId": 1,
    "companyName": "Acme Cloud Labs",
    "companyIndustry": "Cloud Software",
    "companyLogoUrl": "https://acme.com/assets/logo.png",
    "companyVerificationStatus": "VERIFIED",
    "jobTitle": "Platform Software Engineer",
    "jobDescription": "Build scalable distributed backend services with Java 21, Spring Boot, and MySQL.",
    "jobLocation": "Bengaluru, India",
    "workMode": "HYBRID",
    "employmentType": "FULL_TIME",
    "ctcLpa": 15.0,
    "stipendMonthly": null,
    "salaryDetails": "13 LPA Base + 2 LPA Joining Bonus",
    "minCgpa": 7.5,
    "maxActiveBacklogs": 0,
    "eligibleBranches": ["CSE", "IT", "CSAI"],
    "eligibleGraduationYears": [2027],
    "requiredSkills": ["Java", "Spring Boot", "MySQL"],
    "vacancies": 10,
    "applicationOpeningDate": "2026-12-17T10:00:00",
    "applicationClosingDate": "2026-12-31T23:59:00",
    "applicationWindowOpen": true,
    "selectionProcess": "Online Assessment -> Technical Round 1 -> Technical Round 2 -> HR",
    "status": "OPEN",
    "createdAt": "2026-12-17T21:05:00",
    "updatedAt": "2026-12-17T21:05:00"
  },
  "timestamp": "2026-12-17T15:35:00Z"
}
```

#### 2. Admin Change Drive Status (`PATCH /api/v1/drives/{driveId}/status`)
Request body:
```json
{
  "status": "CLOSED"
}
```

#### 3. Student Check Eligibility (`GET /api/v1/drives/{driveId}/eligibility`)
Response (`200 OK`):
```json
{
  "success": true,
  "message": "Drive eligibility evaluated",
  "data": {
    "driveId": 1,
    "jobTitle": "Platform Software Engineer",
    "companyName": "Acme Cloud Labs",
    "studentId": 1,
    "eligible": false,
    "applicationWindowOpen": true,
    "verificationPassed": true,
    "placementStatusPassed": true,
    "cgpaPassed": true,
    "backlogsPassed": true,
    "branchPassed": true,
    "graduationYearPassed": true,
    "skillsPassed": false,
    "matchedSkills": ["Java", "MySQL"],
    "missingSkills": ["Spring Boot"],
    "reasons": [
      "Missing required skills: [Spring Boot]"
    ]
  },
  "timestamp": "2026-12-17T15:36:00Z"
}
```

---

## Phase 5: Resume Management Endpoints (`/api/v1/resumes`)

### Endpoint Summary

| Method | Endpoint | Required Role | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/resumes/me` | `STUDENT` | Upload initial PDF resume (`multipart/form-data`, part name `file`) (`201 Created`) |
| `GET` | `/api/v1/resumes/me` | `STUDENT` | Get current active resume metadata |
| `GET` | `/api/v1/resumes/me/download` | `STUDENT` | Download current active resume PDF |
| `PUT` | `/api/v1/resumes/me` | `STUDENT` | Replace active resume with a new version (`multipart/form-data`, preserves older versions) |
| `GET` | `/api/v1/resumes/me/versions` | `STUDENT` | List resume version history |
| `GET` | `/api/v1/resumes/me/versions/{versionId}/download` | `STUDENT` | Download a previous or current resume version owned by the student |
| `DELETE` | `/api/v1/resumes/me` | `STUDENT` | Delete current active resume metadata and stored file |
| `GET` | `/api/v1/resumes/students/{studentId}` | `SUPER_ADMIN`, `BRANCH_ADMIN` | View a student's active resume metadata (same-branch only for `BRANCH_ADMIN`) |
| `GET` | `/api/v1/resumes/students/{studentId}/versions` | `SUPER_ADMIN`, `BRANCH_ADMIN` | View a student's resume version history (same-branch only for `BRANCH_ADMIN`) |
| `GET` | `/api/v1/resumes/students/{studentId}/download` | `SUPER_ADMIN`, `BRANCH_ADMIN` | Download a student's current active resume PDF (same-branch only for `BRANCH_ADMIN`) |
| `GET` | `/api/v1/resumes/students/{studentId}/versions/{versionId}/download` | `SUPER_ADMIN`, `BRANCH_ADMIN` | Download a specific resume version belonging to a student (same-branch only for `BRANCH_ADMIN`) |
| `DELETE` | `/api/v1/resumes/students/{studentId}` | `SUPER_ADMIN` | Delete all stored resumes and metadata for a student (`SUPER_ADMIN` only) |

> **Admin Resume Access & Branch Isolation Rules**:
> - `BRANCH_ADMIN` can read metadata, list version history, and download active or historical resume PDFs **only** for students belonging to their assigned department branch. Cross-branch requests are rejected with `403 Forbidden` before checking resume existence.
> - Versioned downloads (`GET /api/v1/resumes/students/{studentId}/versions/{versionId}/download`) verify that `versionId` belongs to the requested `studentId` (`404 Not Found` on mismatch).
> - `DELETE /api/v1/resumes/students/{studentId}` remains strictly `SUPER_ADMIN`-only (`403 Forbidden` for `BRANCH_ADMIN`).

### Example Payloads

#### 1. Upload / Replace Resume (`POST /api/v1/resumes/me`, `PUT /api/v1/resumes/me`)
Content-Type: `multipart/form-data` with part `file` (`.pdf`, `application/pdf`, valid `%PDF-` signature and `%%EOF` marker, default max 5 MB).

Response (`201 Created` / `200 OK`):
```json
{
  "success": true,
  "message": "Resume uploaded successfully",
  "data": {
    "id": 1,
    "studentId": 1,
    "originalFilename": "Ishita_Verma_Resume.pdf",
    "fileSize": 184320,
    "contentType": "application/pdf",
    "versionNumber": 1,
    "active": true,
    "uploadedAt": "2026-12-17T21:15:00"
  },
  "timestamp": "2026-12-17T15:45:00Z"
}
```

#### 2. Version History (`GET /api/v1/resumes/me/versions`, `GET /api/v1/resumes/students/{studentId}/versions`)
Response (`200 OK`):
```json
{
  "success": true,
  "message": "Resume version history fetched",
  "data": {
    "studentId": 1,
    "activeVersionNumber": 2,
    "totalVersions": 2,
    "versions": [
      {
        "id": 2,
        "studentId": 1,
        "originalFilename": "Ishita_Verma_Resume_v2.pdf",
        "fileSize": 192512,
        "contentType": "application/pdf",
        "versionNumber": 2,
        "active": true,
        "uploadedAt": "2026-12-17T21:20:00"
      },
      {
        "id": 1,
        "studentId": 1,
        "originalFilename": "Ishita_Verma_Resume.pdf",
        "fileSize": 184320,
        "contentType": "application/pdf",
        "versionNumber": 1,
        "active": false,
        "uploadedAt": "2026-12-17T21:15:00"
      }
    ]
  },
  "timestamp": "2026-12-17T15:50:00Z"
}
```

#### 3. Download Endpoints (`.../download`)
Response (`200 OK`):
- Headers: `Content-Type: application/pdf`, `Content-Disposition: attachment; filename="<sanitizedFilename>"`, `X-Content-Type-Options: nosniff`, `Cache-Control: no-store, must-revalidate`
- Body: Binary PDF file stream.

---

## Phase 6: Application Management Endpoints (`/api/v1/applications`)

### Endpoint Summary

| Method | Endpoint | Required Role | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/applications` | `STUDENT` | Submit an application to an open placement drive (`201 Created`) |
| `GET` | `/api/v1/applications/me` | `STUDENT` | Paginated list of own applications (optional `status`, `driveId` filters) |
| `GET` | `/api/v1/applications/{applicationId}` | `STUDENT` | View own application details (`403` on another student's application) |
| `PATCH` | `/api/v1/applications/{applicationId}/withdraw` | `STUDENT` | Withdraw an active application (`APPLIED`, `UNDER_REVIEW`, `SHORTLISTED` -> `WITHDRAWN`) |
| `GET` | `/api/v1/applications/admin` | `SUPER_ADMIN`, `BRANCH_ADMIN` | List applications with filters (`driveId`, `studentId`, `companyId`, `status`, `branch`, `graduationYear`, `appliedFrom`, `appliedTo`, `search`) and pagination (branch-scoped for `BRANCH_ADMIN`; cross-branch returns `403`) |
| `GET` | `/api/v1/applications/admin/{applicationId}` | `SUPER_ADMIN`, `BRANCH_ADMIN` | View full application details including internal reviewer remarks (same-branch only for `BRANCH_ADMIN`) |
| `PATCH` | `/api/v1/applications/admin/{applicationId}/status` | `SUPER_ADMIN`, `BRANCH_ADMIN` | Transition application review status with optional `remarks` and required `rejectionReason` for `REJECTED` (same-branch only for `BRANCH_ADMIN`) |
| `GET` | `/api/v1/applications/admin/drives/{driveId}` | `SUPER_ADMIN`, `BRANCH_ADMIN` | List paginated applicants for a specific placement drive (branch-scoped for `BRANCH_ADMIN`) |
| `GET` | `/api/v1/applications/company` | `COMPANY` | List paginated applications for the authenticated company's drives (verified ownership) |
| `GET` | `/api/v1/applications/company/drives/{driveId}` | `COMPANY` | List paginated applicants for an owned placement drive (`403` on other companies' drives) |
| `PATCH` | `/api/v1/applications/company/{applicationId}/status` | `COMPANY` | Update review status of an applicant on an owned drive (`403` on other companies' applications) |

### Allowed Status Transitions

- `APPLIED` -> `UNDER_REVIEW` (reviewer) or `WITHDRAWN` (student)
- `UNDER_REVIEW` -> `SHORTLISTED` / `REJECTED` (reviewer) or `WITHDRAWN` (student)
- `SHORTLISTED` -> `SELECTED` / `REJECTED` (reviewer) or `WITHDRAWN` (student)
- Terminal states: `REJECTED`, `SELECTED`, `WITHDRAWN`, `CANCELLED` (cannot be reopened, withdrawn, scheduled for interviews, or marked for attendance; `CANCELLED` is set automatically only when a placement drive is cancelled and skips `SELECTED` applications that already have an `ACCEPTED` offer)

### Example Payloads

#### 1. Apply to Drive (`POST /api/v1/applications`)
```json
{
  "driveId": 1
}
```

Response (`201 Created`):
```json
{
  "success": true,
  "message": "Application submitted successfully",
  "data": {
    "id": 1,
    "studentId": 1,
    "studentName": "Ishita Verma",
    "studentEmail": "ishita@college.edu",
    "enrollmentNumber": "23BCON001",
    "collegeName": "JECRC",
    "course": "B.Tech",
    "branch": "CSE",
    "currentSemester": 7,
    "graduationYear": 2027,
    "cgpa": 8.75,
    "activeBacklogs": 0,
    "driveId": 1,
    "companyId": 1,
    "companyName": "Acme Software",
    "jobTitle": "Backend Engineer",
    "jobLocation": "Bengaluru",
    "workMode": "HYBRID",
    "employmentType": "FULL_TIME",
    "driveStatus": "OPEN",
    "status": "APPLIED",
    "appliedAt": "2026-12-17T21:25:00",
    "updatedAt": "2026-12-17T21:25:00",
    "withdrawnAt": null,
    "resumeAvailable": true,
    "resumeId": 1,
    "resumeOriginalFilename": "Ishita_Verma_Resume.pdf",
    "resumeVersionNumber": 1,
    "remarks": null,
    "rejectionReason": null
  },
  "timestamp": "2026-12-17T15:55:00Z"
}
```

#### 2. Update Status (`PATCH /api/v1/applications/company/{applicationId}/status` or `/admin/{applicationId}/status`)
```json
{
  "status": "SHORTLISTED",
  "remarks": "Cleared coding round; scheduled for technical interview"
}
```

Rejection example:
```json
{
  "status": "REJECTED",
  "remarks": "Technical panel feedback recorded",
  "rejectionReason": "Did not meet system design round bar"
}
```

---

## Phase 7: Interview Management Endpoints (`/api/v1/interviews`)

### Endpoint Summary

| Method | Endpoint | Required Role | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/interviews` | `SUPER_ADMIN`, `BRANCH_ADMIN` | Schedule an interview round (`201 Created`; same-branch only for `BRANCH_ADMIN`) |
| `GET` | `/api/v1/interviews` | `SUPER_ADMIN`, `BRANCH_ADMIN` | List interviews with filters (`applicationId`, `studentId`, `driveId`, `companyId`, `status`, `interviewType`, `interviewMode`, `scheduledFrom`, `scheduledTo`, `search`, `branch`) and pagination (branch-scoped for `BRANCH_ADMIN`) |
| `GET` | `/api/v1/interviews/{interviewId}` | `SUPER_ADMIN`, `BRANCH_ADMIN` | View full interview details including confidential feedback and remarks (same-branch only for `BRANCH_ADMIN`) |
| `PUT` | `/api/v1/interviews/{interviewId}` | `SUPER_ADMIN`, `BRANCH_ADMIN` | Update or reschedule an interview round (same-branch only for `BRANCH_ADMIN`) |
| `PATCH` | `/api/v1/interviews/{interviewId}/status` | `SUPER_ADMIN`, `BRANCH_ADMIN` | Update interview status (`SCHEDULED`/`RESCHEDULED` -> `COMPLETED`/`CANCELLED`/`NO_SHOW`/`RESCHEDULED`; same-branch only for `BRANCH_ADMIN`) |
| `PATCH` | `/api/v1/interviews/{interviewId}/feedback` | `SUPER_ADMIN`, `BRANCH_ADMIN` | Submit or update structured evaluation feedback and score (same-branch only for `BRANCH_ADMIN`) |
| `DELETE` | `/api/v1/interviews/{interviewId}` | `SUPER_ADMIN` | Delete an interview record (`SUPER_ADMIN` only; `403` for `BRANCH_ADMIN`) |
| `POST` | `/api/v1/interviews/company` | `COMPANY` | Schedule an interview for an applicant belonging to an owned drive (`201 Created`) |
| `GET` | `/api/v1/interviews/company` | `COMPANY` | List interviews scoped to the authenticated company's drives with filters (`applicationId`, `driveId`, `status`, `interviewType`, `interviewMode`, `scheduledFrom`, `scheduledTo`, `search`) |
| `GET` | `/api/v1/interviews/company/{interviewId}` | `COMPANY` | View details of an owned interview (`403` for other companies) |
| `PUT` | `/api/v1/interviews/company/{interviewId}` | `COMPANY` | Reschedule or update an owned interview |
| `PATCH` | `/api/v1/interviews/company/{interviewId}/status` | `COMPANY` | Update status of an owned interview |
| `PATCH` | `/api/v1/interviews/company/{interviewId}/feedback` | `COMPANY` | Submit evaluation feedback for an owned interview |
| `GET` | `/api/v1/interviews/me` | `STUDENT` | List authenticated student's own scheduled interviews (optional `status`, `interviewType`, `interviewMode` filters) |
| `GET` | `/api/v1/interviews/me/{interviewId}` | `STUDENT` | View own interview details (`403` for another student; omits confidential feedback, score, remarks, and interviewer email) |

### Example Payloads

#### 1. Schedule Interview (`POST /api/v1/interviews` or `/api/v1/interviews/company`)
```json
{
  "applicationId": 1,
  "roundName": "Technical Round 1",
  "roundNumber": 1,
  "interviewType": "TECHNICAL",
  "interviewMode": "ONLINE",
  "scheduledAt": "2026-12-22T10:30:00",
  "durationMinutes": 60,
  "meetingLink": "https://meet.acme.com/round-1",
  "interviewerName": "Sonia Rao",
  "interviewerEmail": "sonia.rao@acme.com",
  "internalRemarks": "Focus on Java concurrency and REST API design"
}
```

#### 2. Submit Interview Feedback (`PATCH /api/v1/interviews/{interviewId}/feedback` or `/company/{interviewId}/feedback`)
```json
{
  "technicalRating": 9,
  "communicationRating": 8,
  "problemSolvingRating": 9,
  "overallScore": 88.50,
  "strengths": "Strong Core Java, SQL indexing, and clean modular decomposition",
  "areasOfImprovement": "Clarify edge-case rate limiting assumptions upfront",
  "interviewRemarks": "Strong candidate for backend role",
  "recommendation": "STRONG_HIRE"
}
```

---

## Phase 8: Offer Management Endpoints (`/api/v1/offers`)

### Endpoint Summary

| Method | Endpoint | Required Role | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/offers` | `SUPER_ADMIN` | Create a `DRAFT` offer for a `SELECTED` application (`201 Created`) |
| `GET` | `/api/v1/offers` | `SUPER_ADMIN`, `BRANCH_ADMIN` | Filter (`studentId`, `companyId`, `driveId`, `status`, `employmentType`, `minCtcLpa`, `maxCtcLpa`, `releaseFrom`, `releaseTo`, `expiryFrom`, `expiryTo`, `search`, `branch`) and paginate offers (read-only & branch-scoped for `BRANCH_ADMIN`) |
| `GET` | `/api/v1/offers/{offerId}` | `SUPER_ADMIN`, `BRANCH_ADMIN` | View offer details (read-only & same-branch only for `BRANCH_ADMIN`) |
| `PUT` | `/api/v1/offers/{offerId}` | `SUPER_ADMIN` | Update a `DRAFT` offer (`SUPER_ADMIN` only) |
| `PATCH` | `/api/v1/offers/{offerId}/release` | `SUPER_ADMIN` | Release a `DRAFT` offer (`PENDING`; `SUPER_ADMIN` only) |
| `PATCH` | `/api/v1/offers/{offerId}/withdraw` | `SUPER_ADMIN` | Withdraw a `DRAFT` or `PENDING` offer (`WITHDRAWN`; `SUPER_ADMIN` only) |
| `DELETE` | `/api/v1/offers/{offerId}` | `SUPER_ADMIN` | Delete a `DRAFT` offer and remove its stored PDF offer letter (`SUPER_ADMIN` only) |
| `POST` | `/api/v1/offers/{offerId}/letter` | `SUPER_ADMIN` | Upload/replace offer-letter PDF (`multipart/form-data`, part `file`; `SUPER_ADMIN` only) |
| `GET` | `/api/v1/offers/{offerId}/letter` | `SUPER_ADMIN`, `BRANCH_ADMIN` | Download offer-letter PDF (`application/pdf`; read-only & same-branch only for `BRANCH_ADMIN`) |
| `POST` | `/api/v1/offers/company` | `COMPANY` | Create a `DRAFT` offer for a `SELECTED` applicant on an owned drive (`201 Created`) |
| `GET` | `/api/v1/offers/company` | `COMPANY` | Filter (`driveId`, `status`, `employmentType`, `minCtcLpa`, `maxCtcLpa`, `releaseFrom`, `releaseTo`, `expiryFrom`, `expiryTo`, `search`) and paginate own company offers |
| `GET` | `/api/v1/offers/company/{offerId}` | `COMPANY` | View details of an owned offer (`403` for other companies) |
| `PUT` | `/api/v1/offers/company/{offerId}` | `COMPANY` | Update an owned `DRAFT` offer |
| `PATCH` | `/api/v1/offers/company/{offerId}/release` | `COMPANY` | Release an owned `DRAFT` offer (`PENDING`) |
| `PATCH` | `/api/v1/offers/company/{offerId}/withdraw` | `COMPANY` | Withdraw an owned `DRAFT` or `PENDING` offer |
| `DELETE` | `/api/v1/offers/company/{offerId}` | `COMPANY` | Delete an owned `DRAFT` offer and remove its stored PDF offer letter |
| `POST` | `/api/v1/offers/company/{offerId}/letter` | `COMPANY` | Upload/replace offer-letter PDF for an owned `DRAFT`/`PENDING` offer |
| `GET` | `/api/v1/offers/company/{offerId}/letter` | `COMPANY` | Download offer-letter PDF for an owned offer |
| `GET` | `/api/v1/offers/me` | `STUDENT` | View own released offers (`DRAFT` excluded) |
| `GET` | `/api/v1/offers/me/{offerId}` | `STUDENT` | View own released offer details |
| `PATCH` | `/api/v1/offers/me/{offerId}/accept` | `STUDENT` | Accept a `PENDING` offer before expiry; marks student `PLACED` |
| `PATCH` | `/api/v1/offers/me/{offerId}/reject` | `STUDENT` | Reject a `PENDING` offer before expiry |
| `GET` | `/api/v1/offers/me/{offerId}/letter` | `STUDENT` | Download offer-letter PDF for an owned released offer |

### Example Payloads

#### 1. Create Draft Offer (`POST /api/v1/offers` or `/api/v1/offers/company`)
```json
{
  "applicationId": 1,
  "jobTitle": "Backend Software Engineer",
  "employmentType": "FULL_TIME",
  "workLocation": "Bengaluru",
  "ctcLpa": 18.50,
  "baseSalary": 1500000.00,
  "joiningBonus": 200000.00,
  "performanceBonus": 150000.00,
  "otherCompensationDetails": "Health insurance and relocation support",
  "offerExpiryDate": "2026-12-30T23:59:59",
  "expectedJoiningDate": "2027-07-01",
  "recruiterRemarks": "Approved by VP Engineering"
}
```

#### 2. Student Accept / Reject (`PATCH /api/v1/offers/me/{offerId}/accept` or `/reject`)
```json
{
  "responseRemarks": "Thank you for the opportunity; delighted to join!"
}
```

### Expiry & Placement Consistency Behavior
- `PENDING` offers automatically transition to `EXPIRED` via a scheduled job (`app.offer.expiry-check-interval-ms`, default `60000` ms) once `now >= offerExpiryDate`.
- Reads and status filters evaluate `offer.effectiveStatus(now)` so overdue `PENDING` offers immediately report `EXPIRED` even before the scheduler runs, while `DRAFT`, `ACCEPTED`, `REJECTED`, and `WITHDRAWN` offers are never expired.
- Accepting an offer updates `Student.placementStatus` to `PLACED` under a pessimistic row lock; `PLACED` students remain able to view historical applications, interviews, and offers, while new applications, drive eligibility checks, interviews, and new offers are rejected (`400 Bad Request`).
- **Draft Offer Deletion (`DELETE /api/v1/offers/company/{offerId}`)**: Authenticated `COMPANY` users may hard-delete only their own `DRAFT` offers (`200 OK`); released, terminal, or expired offers return `400 Bad Request`, offers owned by another company return `403 Forbidden`, and any linked PDF offer letter is removed from disk after transaction commit.

---

## Phase 9: Notifications & Communication Endpoints (`/api/v1/notifications`)

### Endpoint Summary

| Method | Endpoint | Required Role | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/notifications` | `SUPER_ADMIN`, `BRANCH_ADMIN`, `STUDENT`, `COMPANY` | Paginated inbox with filters (`notificationType`, `isRead`, `dateFrom`, `dateTo`, `search`) |
| `GET` | `/api/v1/notifications/{notificationId}` | `SUPER_ADMIN`, `BRANCH_ADMIN`, `STUDENT`, `COMPANY` | View details of an owned notification (`403` for other users) |
| `GET` | `/api/v1/notifications/unread-count` | `SUPER_ADMIN`, `BRANCH_ADMIN`, `STUDENT`, `COMPANY` | Count unread notifications for the authenticated user |
| `PATCH` | `/api/v1/notifications/{notificationId}/read` | `SUPER_ADMIN`, `BRANCH_ADMIN`, `STUDENT`, `COMPANY` | Mark notification as read idempotently (`readAt` set only on first read) |
| `PATCH` | `/api/v1/notifications/read-all` | `SUPER_ADMIN`, `BRANCH_ADMIN`, `STUDENT`, `COMPANY` | Bulk mark all unread notifications for the authenticated user as read |
| `DELETE` | `/api/v1/notifications/{notificationId}` | `SUPER_ADMIN`, `BRANCH_ADMIN`, `STUDENT`, `COMPANY` | Delete an owned notification (`403` for other users) |
| `DELETE` | `/api/v1/notifications/read` | `SUPER_ADMIN`, `BRANCH_ADMIN`, `STUDENT`, `COMPANY` | Bulk delete all read notifications belonging to the authenticated user |
| `POST` | `/api/v1/notifications/admin/announcements` | `SUPER_ADMIN`, `BRANCH_ADMIN` | Broadcast an announcement (`201 Created`; `BRANCH_ADMIN` is restricted to `STUDENT` / `BRANCH_ADMIN` recipients within their assigned branch) |
| `PUT` | `/api/v1/notifications/admin/announcements/{announcementId}` | `SUPER_ADMIN`, `BRANCH_ADMIN` | Update an announcement (`BRANCH_ADMIN` limited to own assigned-branch announcements) |
| `DELETE` | `/api/v1/notifications/admin/announcements/{announcementId}` | `SUPER_ADMIN`, `BRANCH_ADMIN` | Delete an announcement (`BRANCH_ADMIN` limited to own assigned-branch announcements) |
| `GET` | `/api/v1/notifications/admin` | `SUPER_ADMIN` | System-wide notification audit view with filters (`recipientUserId`, `recipientRole`, `notificationType`, `isRead`, `dateFrom`, `dateTo`, `search`; `SUPER_ADMIN` only) |
| `GET` | `/api/v1/notifications/admin/announcements` | `SUPER_ADMIN`, `BRANCH_ADMIN` | Paginated history of sent announcements (scoped to own/branch announcements for `BRANCH_ADMIN`) |

### Notification Types (`NotificationType`) & Lifecycle Events (`PT-017`)
- Application events: `APPLICATION_SUBMITTED`, `APPLICATION_UNDER_REVIEW`, `APPLICATION_SHORTLISTED`, `APPLICATION_REJECTED`, `APPLICATION_SELECTED`, `APPLICATION_WITHDRAWN`, plus drive-cancellation `SYSTEM_NOTIFICATION` when active applications transition to `CANCELLED`
- Interview events: `INTERVIEW_SCHEDULED`, `INTERVIEW_RESCHEDULED`, `INTERVIEW_CANCELLED`, `INTERVIEW_COMPLETED`, plus `SYSTEM_NOTIFICATION` for `NO_SHOW` and evaluation outcome updates
- Offer events: `OFFER_RELEASED`, `OFFER_ACCEPTED`, `OFFER_REJECTED`, `OFFER_WITHDRAWN`, `OFFER_EXPIRED`
- Placement drive events: `PLACEMENT_ANNOUNCEMENT` (drive opened for eligible students, company & branch admins) and `SYSTEM_NOTIFICATION` (drive closed manually/automatically or cancelled)
- Announcements & system: `PLACEMENT_ANNOUNCEMENT`, `GENERAL_ANNOUNCEMENT`, `SYSTEM_NOTIFICATION`
- **Branch-Scoped Delivery**: Admin notifications for student/application/interview/offer/drive events target `SUPER_ADMIN` globally and `BRANCH_ADMIN` users whose assigned `User.branch` matches the affected student's branch or drive's `eligibleBranches`.

### Example Payloads

#### 1. Create Announcement (`POST /api/v1/notifications/admin/announcements`)
```json
{
  "title": "Pre-Placement Talk Schedule",
  "message": "Attendance is mandatory for all eligible final-year CSE/IT students.",
  "notificationType": "PLACEMENT_ANNOUNCEMENT",
  "recipientRoles": ["STUDENT", "COMPANY"],
  "recipientUserIds": [15],
  "actionUrl": "/student/drives"
}
```

### Event Integration, Email Configuration & Security Rules
- **Post-Commit Delivery**: `PlacementDriveService`, `ApplicationService`, `InterviewService`, and `OfferService` publish immutable `PlacementNotificationEvent` objects inside their transactional methods; `PlacementNotificationListener` uses `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` + `NotificationService.recordEventNotifications(...)` (`Propagation.REQUIRES_NEW`) so rolled-back business operations never generate notifications, duplicate retries with the same `eventKey` are suppressed, and notification/email errors never break core recruitment transactions.
- **Email Configuration**: Disabled by default (`app.notification.email.enabled=false`). Configure `NOTIFICATION_EMAIL_ENABLED=true`, `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `NOTIFICATION_EMAIL_FROM`, `NOTIFICATION_EMAIL_FROM_NAME`, and `NOTIFICATION_FRONTEND_BASE_URL` via environment variables. Emails are dispatched asynchronously on `notificationTaskExecutor` strictly after commit and skip safely if disabled or `spring.mail.host` is blank.
- **Security & Privacy**: All endpoints derive identity strictly from `@AuthenticationPrincipal UserPrincipal` and load live Admin scope (`SUPER_ADMIN` vs `BRANCH_ADMIN`) from MySQL; admin endpoints enforce role and branch access rules; normal user APIs validate `notification.recipientUser.id == principal.id`; `actionUrl` accepts only safe relative `/` paths or `http(s)://` URLs; confidential internal remarks/feedback are omitted from notification messages.

---

## Phase 10: Dashboard & Placement Analytics Endpoints

### Dashboard Endpoints (`/api/v1/dashboard`)

| Method | Endpoint | Required Role | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/dashboard/admin` | `SUPER_ADMIN` | System-wide student, company, drive, application, interview, offer, and placement KPIs |
| `GET` | `/api/v1/dashboard/branch-admin` | `BRANCH_ADMIN` | Database-scoped student, placement, and branch-eligible drive KPIs for the Branch Admin's assigned branch |
| `GET` | `/api/v1/dashboard/student` | `STUDENT` | Personal profile completion, own funnel stats, eligible open drive count, and top-5 safe recent lists |
| `GET` | `/api/v1/dashboard/company` | `COMPANY` | Own company info, owned drives, applicant funnel, upcoming/overdue/completed/no-show interviews, released vs draft offers, and hiring rates |

### Advanced Analytics Endpoints (`/api/v1/analytics` — `SUPER_ADMIN` global / `BRANCH_ADMIN` assigned-branch only)

All analytics endpoints validate and accept optional filters: `graduationYear`, `branch`, `companyId`, `driveId`, `dateFrom` (`ISO DATE_TIME`), `dateTo` (`ISO DATE_TIME`). For `BRANCH_ADMIN`, `branch` is forced to their database-assigned branch and explicit cross-branch requests return `403 Forbidden`.

| Method | Endpoint | Description |
| :--- | :--- | :--- |
| `GET` | `/api/v1/analytics/placement` | Overall placement rate, branch-wise breakdown, graduation-year breakdown, placed vs unplaced vs opted-out counts (scoped to placement activity/accepted offers when `companyId`, `driveId`, or `dateFrom`/`dateTo` are supplied) |
| `GET` | `/api/v1/analytics/companies` | Paginated per-company funnel (`applicationsReceived`, `shortlistedCandidates`, `selectedCandidates`, `offersIssued`, `offersAccepted`, `hiringConversionRate`) |
| `GET` | `/api/v1/analytics/packages` | Highest, lowest, average, median CTC (LPA) and CTC range distribution using unique-student accepted offers |
| `GET` | `/api/v1/analytics/recruitment-trends` | Chronological monthly counts (`applicationsReceived`, `interviewsConducted`, `offersIssued`, `offersAccepted`, `studentsPlaced` deduplicated by each student's earliest accepted offer month) |
| `GET` | `/api/v1/analytics/applications` | Application status totals with branch-wise and company-wise breakdowns |

### Business Formulas & Consistency Guarantees
- **Eligible Student Denominator**: `(verificationStatus = VERIFIED AND placementStatus != OPTED_OUT) OR placementStatus = PLACED`. Opted-out students are excluded from the placement denominator while unplaced/verified students remain included.
- **Placement Percentage**: `(placedStudents / eligibleStudents) * 100` rounded to 2 decimal places (`0.00` if `eligibleStudents == 0`). When unfiltered (or cohort-filtered by `branch`/`graduationYear`), derives from `Student.placementStatus = PLACED`; when filtered by `companyId`, `driveId`, or `dateFrom`/`dateTo`, scopes students to matching placement activity and credits placement only to accepted offers matching those filters (`offers.respondedAt` fallback `offers.updatedAt`).
- **Package Statistics (CTC LPA)**: Uses `Offer.status = ACCEPTED` with non-null `ctcLpa`, aggregated via `MAX(ctcLpa) GROUP BY student.id` so a student holding multiple accepted offers contributes once and null CTCs never skew averages.
- **Accepted-Offer Date Filtering**: Accepted offers filter consistently by `Offer.respondedAt` (fallback `Offer.updatedAt`) across `/api/v1/analytics/companies`, `/api/v1/analytics/packages`, and `/api/v1/analytics/recruitment-trends`. Issued offers exclude `DRAFT` and filter by `Offer.offerReleaseDate` (fallback `Offer.createdAt`).
- **Expired Offer Awareness**: Offers with `status = PENDING` and `offerExpiryDate <= now` are classified as `EXPIRED` immediately across dashboards before the scheduled batch expiry job runs.
- **Company Hiring Rates**:
  - `totalOffersIssued` in Company Dashboard reflects released offers (`status != DRAFT`), with `draft` and `totalOffers` exposed separately.
  - `offerAcceptanceRate = (acceptedOffers / totalOffersIssued) * 100`.
  - `hiringConversionRate` on `/api/v1/dashboard/company` and `/api/v1/analytics/companies` is computed within the matching application cohort so mismatched date-window cohorts cannot inflate conversion rates above `100.00%`.
- **Cancelled Drives**: Excluded from `openDrives` / `totalCurrentlyOpenDrives`; historical applications, interviews, and offers remain included in historical KPIs and analytics.
- **Security & Privacy**: All dashboard identities derive from `@AuthenticationPrincipal UserPrincipal`; student dashboard omits confidential `feedback`, `interviewScore`, `internalRemarks`, and `recruiterRemarks`.

---

## Phase 11: Placement Drive Attendance Management (`/api/v1/attendance`)

### Endpoint Summary

| Method | Endpoint | Required Role | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/attendance` | `SUPER_ADMIN`, `BRANCH_ADMIN` | Mark attendance (`PRESENT`/`ABSENT`) for one eligible application (`201 Created`, `409` on duplicate; same-branch only for `BRANCH_ADMIN`) |
| `POST` | `/api/v1/attendance/bulk` | `SUPER_ADMIN`, `BRANCH_ADMIN` | All-or-nothing transactional bulk marking for eligible applicants of a specified `driveId` (`201 Created`; same-branch only for `BRANCH_ADMIN`) |
| `GET` | `/api/v1/attendance` | `SUPER_ADMIN`, `BRANCH_ADMIN` | Paginated admin filter query (`driveId`, `applicationId`, `studentId`, `status`, `dateFrom`, `dateTo`; branch-scoped for `BRANCH_ADMIN`) |
| `GET` | `/api/v1/attendance/{attendanceId}` | `SUPER_ADMIN`, `BRANCH_ADMIN` | Retrieve a single attendance record (same-branch only for `BRANCH_ADMIN`) |
| `PUT` | `/api/v1/attendance/{attendanceId}` | `SUPER_ADMIN`, `BRANCH_ADMIN` | Correct attendance status and remarks (same-branch only for `BRANCH_ADMIN`) |
| `DELETE` | `/api/v1/attendance/{attendanceId}` | `SUPER_ADMIN` | Remove an attendance record without altering the underlying application (`SUPER_ADMIN` only; `403` for `BRANCH_ADMIN`) |
| `GET` | `/api/v1/attendance/drives/{driveId}` | `SUPER_ADMIN`, `BRANCH_ADMIN` | Paginated attendance roster for a drive (`status` optional filter; branch-scoped for `BRANCH_ADMIN`) |
| `GET` | `/api/v1/attendance/drives/{driveId}/summary` | `SUPER_ADMIN`, `BRANCH_ADMIN` | Aggregate drive attendance summary (`totalApplicants`, `totalMarked`, `totalPresent`, `totalAbsent`, `unmarkedCount`, percentages; branch-scoped for `BRANCH_ADMIN`) |
| `GET` | `/api/v1/attendance/me` | `STUDENT` | Paginated placement drive attendance history for the authenticated student (`remarks` omitted) |
| `GET` | `/api/v1/attendance/me/summary` | `STUDENT` | Aggregate appearance statistics for the authenticated student |

### Example Payloads

#### 1. Mark Individual Attendance (`POST /api/v1/attendance`)
```json
{
  "applicationId": 101,
  "status": "PRESENT",
  "remarks": "Student appeared for the drive"
}
```

#### 2. Bulk Drive Attendance (`POST /api/v1/attendance/bulk`)
```json
{
  "driveId": 10,
  "attendanceRecords": [
    { "applicationId": 101, "status": "PRESENT" },
    { "applicationId": 102, "status": "ABSENT" }
  ]
}
```

### Attendance Calculations, Security & Business Rules
- **Drive Attendance Summary Formulas**:
  - `attendanceCompletionPercentage = (totalMarked / totalApplicants) * 100` (`0.00` when `totalApplicants == 0`).
  - `appearancePercentage = (totalPresent / totalApplicants) * 100` (`0.00` when `totalApplicants == 0`).
  - Unmarked applicants remain `unmarkedCount = totalApplicants - totalMarked` and are never counted as `ABSENT`.
- **Student Attendance Summary Formula**:
  - `overallAppearancePercentage = (totalDrivesAppearedFor / totalDrivesWithAttendanceMarked) * 100` (`0.00` when `totalDrivesWithAttendanceMarked == 0`).
- **Domain Rules & Isolation**:
  - One attendance record per application (`uk_attendance_application_id`); `Student` and `PlacementDrive` derive strictly through `Application`.
  - Bulk operations reject duplicate `applicationId`s in the payload, mismatched `driveId`s, missing applications, or previously marked applications, rolling back atomically.
  - Recording/updating/deleting attendance never modifies `Application`, `Interview`, `Offer`, or `Student.placementStatus`, and works on historical/completed drives.
  - `COMPANY` users are forbidden from all attendance endpoints; `markedBy` is always derived from the authenticated Admin principal and student history never exposes admin remarks.

---

## Phase 2 (Stage 2B): Super Admin Management Endpoints (`/api/v1/admin/users`)

All endpoints require `SUPER_ADMIN` role at both controller (`@PreAuthorize("hasRole('SUPER_ADMIN')")`) and service (`BranchAccessService.requireSuperAdmin()`) layers. Self-registration for admin roles remains blocked (`403`).

| Method | Endpoint | Required Role | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/admin/users/branch-admins` | `SUPER_ADMIN` | Create a verified `BRANCH_ADMIN` assigned to one of the 8 JECRC Foundation branches (`CSE`, `IT`, `CSAI`, `ME`, `CE`, `EE`, `AIDS`, `ECE`); forces `institution = JECRC_FOUNDATION` |
| `GET` | `/api/v1/admin/users` | `SUPER_ADMIN` | List admin accounts (`SUPER_ADMIN`, `BRANCH_ADMIN`) with pagination and optional `role`, `branch`, `enabled`, `search` filters |
| `GET` | `/api/v1/admin/users/{userId}` | `SUPER_ADMIN` | Retrieve a single admin account (`404` for non-admin users; never exposes password hash) |
| `PUT` | `/api/v1/admin/users/{userId}` | `SUPER_ADMIN` | Update a `BRANCH_ADMIN`'s `fullName`, normalized `email`, `branch`, and optional `password`; revokes active refresh tokens if email, branch, or password changes |
| `PATCH` | `/api/v1/admin/users/{userId}/branch` | `SUPER_ADMIN` | Reassign a `BRANCH_ADMIN` department branch and revoke active refresh tokens |
| `PATCH` | `/api/v1/admin/users/{userId}/status` | `SUPER_ADMIN` | Enable or disable a `BRANCH_ADMIN` (prevents self-disable and disabling the last enabled `SUPER_ADMIN`; revokes refresh tokens when disabled) |

### Example Payloads

#### 1. Create Branch Admin (`POST /api/v1/admin/users/branch-admins`)
```json
{
  "fullName": "Dr. Meera Nair",
  "email": "meera.it.admin@jecrc.ac.in",
  "password": "BranchAdmin@123",
  "branch": "IT"
}
```

#### 2. Reassign Branch (`PATCH /api/v1/admin/users/{userId}/branch`)
```json
{
  "branch": "CSE"
}
```

#### 3. Update Status (`PATCH /api/v1/admin/users/{userId}/status`)
```json
{
  "enabled": false
}
```
