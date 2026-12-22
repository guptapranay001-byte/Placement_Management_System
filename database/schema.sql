-- College Placement Management System - Reference MySQL 8 Schema
-- Target database: placement_management
-- Safe idempotent reference script (does NOT drop existing databases or tables).

CREATE DATABASE IF NOT EXISTS placement_management
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

USE placement_management;

-- 1. Auth Module
CREATE TABLE IF NOT EXISTS users (
  id BIGINT NOT NULL AUTO_INCREMENT,
  full_name VARCHAR(255) NOT NULL,
  email VARCHAR(255) NOT NULL,
  google_subject_id VARCHAR(255) NULL,
  password VARCHAR(255) NOT NULL,
  role ENUM('SUPER_ADMIN', 'BRANCH_ADMIN', 'COMPANY', 'STUDENT') NOT NULL,
  institution ENUM('JECRC_FOUNDATION', 'JECRC_UNIVERSITY') NULL,
  branch ENUM('AIDS', 'CE', 'CSAI', 'CSE', 'ECE', 'EE', 'IT', 'ME') NULL,
  enabled BIT(1) NOT NULL DEFAULT b'1',
  email_verified BIT(1) NOT NULL DEFAULT b'1',
  email_verified_at DATETIME(6) NULL,
  created_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_users_email (email),
  UNIQUE KEY uk_users_google_subject (google_subject_id),
  KEY idx_users_role_branch (role, branch),
  KEY idx_users_role_enabled_created (role, enabled, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS email_verification_otps (
  id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  otp_hash VARCHAR(64) NULL,
  otp_salt VARCHAR(32) NULL,
  expires_at DATETIME(6) NULL,
  attempt_count INT NOT NULL DEFAULT 0,
  resend_count INT NOT NULL DEFAULT 0,
  resend_window_start DATETIME(6) NULL,
  last_sent_at DATETIME(6) NULL,
  verified_at DATETIME(6) NULL,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_email_verification_otps_user (user_id),
  CONSTRAINT fk_email_verification_otps_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS refresh_tokens (
  id BIGINT NOT NULL AUTO_INCREMENT,
  token_hash VARCHAR(64) NOT NULL,
  user_id BIGINT NOT NULL,
  expiry_date DATETIME(6) NOT NULL,
  revoked BIT(1) NOT NULL DEFAULT b'0',
  created_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY idx_refresh_tokens_token_hash (token_hash),
  KEY idx_refresh_tokens_user_id (user_id),
  KEY idx_refresh_tokens_expiry_date (expiry_date),
  CONSTRAINT fk_refresh_tokens_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS oauth_handoff_codes (
  id BIGINT NOT NULL AUTO_INCREMENT,
  code_hash VARCHAR(64) NOT NULL,
  user_id BIGINT NOT NULL,
  expected_portal VARCHAR(20) NOT NULL,
  expires_at DATETIME(6) NOT NULL,
  consumed_at DATETIME(6) NULL,
  created_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_oauth_handoff_code_hash (code_hash),
  KEY idx_oauth_handoff_user_id (user_id),
  KEY idx_oauth_handoff_expires_at (expires_at),
  CONSTRAINT fk_oauth_handoff_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 2. Student Module
-- PT-002 guarded deletion uses restrictive foreign keys; User accounts are disabled rather than hard-deleted.
CREATE TABLE IF NOT EXISTS students (
  id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  phone VARCHAR(20) NULL,
  alternate_phone VARCHAR(20) NULL,
  date_of_birth DATE NULL,
  gender ENUM('MALE', 'FEMALE', 'OTHER', 'PREFER_NOT_TO_SAY') NULL,
  address VARCHAR(255) NULL,
  city VARCHAR(100) NULL,
  state VARCHAR(100) NULL,
  pincode VARCHAR(15) NULL,
  linkedin_url VARCHAR(300) NULL,
  github_url VARCHAR(300) NULL,
  portfolio_url VARCHAR(300) NULL,
  bio VARCHAR(1000) NULL,
  college_name VARCHAR(200) NOT NULL,
  course VARCHAR(80) NOT NULL,
  branch VARCHAR(100) NOT NULL,
  enrollment_number VARCHAR(60) NOT NULL,
  current_semester INT NOT NULL,
  graduation_year INT NOT NULL,
  cgpa DECIMAL(4, 2) NOT NULL DEFAULT 0.00,
  active_backlogs INT NOT NULL DEFAULT 0,
  total_backlogs INT NOT NULL DEFAULT 0,
  verification_status ENUM('PENDING', 'VERIFIED', 'REJECTED') NOT NULL DEFAULT 'PENDING',
  placement_status ENUM('UNPLACED', 'PLACED', 'OPTED_OUT') NOT NULL DEFAULT 'UNPLACED',
  verification_remarks VARCHAR(500) NULL,
  profile_completion_percentage INT NOT NULL DEFAULT 0,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_students_user_id (user_id),
  UNIQUE KEY uk_students_enrollment_number (enrollment_number),
  KEY idx_students_branch_grad (branch, graduation_year),
  KEY idx_students_graduation_year (graduation_year),
  KEY idx_students_verification_status (verification_status),
  KEY idx_students_placement_status (placement_status),
  CONSTRAINT fk_students_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS academic_records (
  id BIGINT NOT NULL AUTO_INCREMENT,
  student_id BIGINT NOT NULL,
  tenth_school VARCHAR(200) NULL,
  tenth_board VARCHAR(100) NULL,
  tenth_passing_year INT NULL,
  tenth_percentage DECIMAL(5, 2) NULL,
  twelfth_school VARCHAR(200) NULL,
  twelfth_board VARCHAR(100) NULL,
  twelfth_passing_year INT NULL,
  twelfth_percentage DECIMAL(5, 2) NULL,
  diploma_institution VARCHAR(200) NULL,
  diploma_branch VARCHAR(100) NULL,
  diploma_passing_year INT NULL,
  diploma_percentage DECIMAL(5, 2) NULL,
  total_credits DECIMAL(6, 2) NULL,
  gap_years INT NOT NULL DEFAULT 0,
  achievements VARCHAR(1000) NULL,
  updated_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_academic_records_student_id (student_id),
  CONSTRAINT fk_academic_records_student FOREIGN KEY (student_id) REFERENCES students (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS student_skills (
  student_id BIGINT NOT NULL,
  skill_name VARCHAR(80) NOT NULL,
  PRIMARY KEY (student_id, skill_name),
  CONSTRAINT fk_student_skills_student FOREIGN KEY (student_id) REFERENCES students (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS student_certifications (
  student_id BIGINT NOT NULL,
  sort_order INT NOT NULL,
  title VARCHAR(150) NOT NULL,
  issuing_organization VARCHAR(150) NOT NULL,
  issue_date DATE NULL,
  expiry_date DATE NULL,
  credential_id VARCHAR(120) NULL,
  credential_url VARCHAR(500) NULL,
  PRIMARY KEY (student_id, sort_order),
  CONSTRAINT fk_student_certifications_student FOREIGN KEY (student_id) REFERENCES students (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 3. Company Module
CREATE TABLE IF NOT EXISTS companies (
  id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  company_name VARCHAR(200) NOT NULL,
  industry VARCHAR(120) NOT NULL,
  website VARCHAR(255) NULL,
  description VARCHAR(2000) NULL,
  location VARCHAR(150) NOT NULL,
  company_size ENUM('STARTUP_1_50', 'SMALL_51_200', 'MEDIUM_201_1000', 'LARGE_1001_5000', 'ENTERPRISE_5000_PLUS') NOT NULL,
  contact_email VARCHAR(255) NOT NULL,
  contact_number VARCHAR(20) NULL,
  logo_url VARCHAR(500) NULL,
  recruiter_name VARCHAR(150) NOT NULL,
  recruiter_designation VARCHAR(120) NULL,
  recruiter_email VARCHAR(255) NOT NULL,
  recruiter_phone VARCHAR(20) NULL,
  recruiter_linkedin_url VARCHAR(300) NULL,
  verification_status ENUM('PENDING', 'VERIFIED', 'REJECTED') NOT NULL DEFAULT 'PENDING',
  verification_remarks VARCHAR(500) NULL,
  verified_at DATETIME(6) NULL,
  verified_by_user_id BIGINT NULL,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_companies_user_id (user_id),
  UNIQUE KEY uk_companies_company_name (company_name),
  KEY idx_companies_verification_status (verification_status),
  KEY idx_companies_industry (industry),
  KEY idx_companies_location (location),
  CONSTRAINT fk_companies_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 4. Placement Module
CREATE TABLE IF NOT EXISTS placement_drives (
  id BIGINT NOT NULL AUTO_INCREMENT,
  company_id BIGINT NOT NULL,
  job_title VARCHAR(200) NOT NULL,
  job_description VARCHAR(4000) NOT NULL,
  job_location VARCHAR(150) NOT NULL,
  work_mode ENUM('ONSITE', 'REMOTE', 'HYBRID') NOT NULL,
  employment_type ENUM('FULL_TIME', 'INTERNSHIP', 'PPO', 'INTERNSHIP_PLUS_PPO', 'CONTRACT') NOT NULL,
  ctc_lpa DECIMAL(10, 2) NULL,
  stipend_monthly DECIMAL(10, 2) NULL,
  salary_details VARCHAR(500) NULL,
  min_cgpa DECIMAL(4, 2) NOT NULL DEFAULT 0.00,
  max_active_backlogs INT NOT NULL DEFAULT 0,
  vacancies INT NOT NULL,
  application_opening_date DATETIME(6) NOT NULL,
  application_closing_date DATETIME(6) NOT NULL,
  selection_process VARCHAR(1000) NULL,
  status ENUM('DRAFT', 'OPEN', 'CLOSED', 'COMPLETED', 'CANCELLED') NOT NULL DEFAULT 'DRAFT',
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_drives_company_id (company_id),
  KEY idx_drives_status_window (status, application_opening_date, application_closing_date),
  KEY idx_drives_status_closing (status, application_closing_date),
  KEY idx_drives_work_mode (work_mode),
  KEY idx_drives_employment_type (employment_type),
  CONSTRAINT fk_drives_company FOREIGN KEY (company_id) REFERENCES companies (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS placement_drive_eligible_branches (
  drive_id BIGINT NOT NULL,
  branch VARCHAR(100) NOT NULL,
  PRIMARY KEY (drive_id, branch),
  KEY idx_drive_branches_branch_drive (branch, drive_id),
  CONSTRAINT fk_drive_branches_drive FOREIGN KEY (drive_id) REFERENCES placement_drives (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS placement_drive_graduation_years (
  drive_id BIGINT NOT NULL,
  graduation_year INT NOT NULL,
  PRIMARY KEY (drive_id, graduation_year),
  KEY idx_drive_years_year_drive (graduation_year, drive_id),
  CONSTRAINT fk_drive_years_drive FOREIGN KEY (drive_id) REFERENCES placement_drives (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS placement_drive_required_skills (
  drive_id BIGINT NOT NULL,
  skill_name VARCHAR(80) NOT NULL,
  PRIMARY KEY (drive_id, skill_name),
  CONSTRAINT fk_drive_skills_drive FOREIGN KEY (drive_id) REFERENCES placement_drives (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 5. Resume Module
CREATE TABLE IF NOT EXISTS resumes (
  id BIGINT NOT NULL AUTO_INCREMENT,
  student_id BIGINT NOT NULL,
  original_filename VARCHAR(255) NOT NULL,
  storage_filename VARCHAR(120) NOT NULL,
  storage_key VARCHAR(255) NOT NULL,
  file_size BIGINT NOT NULL,
  content_type VARCHAR(100) NOT NULL,
  version_number INT NOT NULL,
  is_active BIT(1) NOT NULL DEFAULT b'1',
  uploaded_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_resumes_storage_key (storage_key),
  UNIQUE KEY uk_resumes_student_version (student_id, version_number),
  KEY idx_resumes_student_id (student_id),
  KEY idx_resumes_student_active (student_id, is_active),
  CONSTRAINT fk_resumes_student FOREIGN KEY (student_id) REFERENCES students (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 6. Application & Offers Module
CREATE TABLE IF NOT EXISTS applications (
  id BIGINT NOT NULL AUTO_INCREMENT,
  student_id BIGINT NOT NULL,
  drive_id BIGINT NOT NULL,
  resume_id BIGINT NULL,
  status ENUM('APPLIED', 'UNDER_REVIEW', 'SHORTLISTED', 'REJECTED', 'SELECTED', 'WITHDRAWN', 'CANCELLED') NOT NULL DEFAULT 'APPLIED',
  remarks VARCHAR(1000) NULL,
  rejection_reason VARCHAR(1000) NULL,
  applied_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  withdrawn_at DATETIME(6) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_applications_student_drive (student_id, drive_id),
  KEY idx_applications_student_id (student_id),
  KEY idx_applications_drive_id (drive_id),
  KEY idx_applications_resume_id (resume_id),
  KEY idx_applications_status (status),
  KEY idx_applications_applied_at (applied_at),
  KEY idx_applications_drive_status (drive_id, status),
  KEY idx_applications_student_applied_at (student_id, applied_at),
  CONSTRAINT fk_applications_student FOREIGN KEY (student_id) REFERENCES students (id),
  CONSTRAINT fk_applications_drive FOREIGN KEY (drive_id) REFERENCES placement_drives (id),
  CONSTRAINT fk_applications_resume FOREIGN KEY (resume_id) REFERENCES resumes (id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 6B. Offer Module
CREATE TABLE IF NOT EXISTS offers (
  id BIGINT NOT NULL AUTO_INCREMENT,
  application_id BIGINT NOT NULL,
  job_title VARCHAR(200) NOT NULL,
  employment_type ENUM('FULL_TIME', 'INTERNSHIP', 'PPO', 'INTERNSHIP_PLUS_PPO', 'CONTRACT') NOT NULL,
  work_location VARCHAR(150) NOT NULL,
  ctc_lpa DECIMAL(10, 2) NOT NULL,
  base_salary DECIMAL(12, 2) NULL,
  joining_bonus DECIMAL(12, 2) NULL,
  performance_bonus DECIMAL(12, 2) NULL,
  other_compensation_details VARCHAR(1000) NULL,
  offer_release_date DATETIME(6) NULL,
  offer_expiry_date DATETIME(6) NOT NULL,
  expected_joining_date DATE NOT NULL,
  status ENUM('DRAFT', 'PENDING', 'ACCEPTED', 'REJECTED', 'EXPIRED', 'WITHDRAWN') NOT NULL DEFAULT 'DRAFT',
  offer_letter_storage_filename VARCHAR(120) NULL,
  offer_letter_storage_key VARCHAR(255) NULL,
  offer_letter_original_filename VARCHAR(255) NULL,
  offer_letter_content_type VARCHAR(100) NULL,
  offer_letter_file_size BIGINT NULL,
  recruiter_remarks VARCHAR(1000) NULL,
  student_response_remarks VARCHAR(1000) NULL,
  responded_at DATETIME(6) NULL,
  withdrawn_at DATETIME(6) NULL,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_offers_application_id (application_id),
  UNIQUE KEY uk_offers_letter_storage_key (offer_letter_storage_key),
  KEY idx_offers_status (status),
  KEY idx_offers_status_responded_at (status, responded_at),
  KEY idx_offers_ctc_lpa (ctc_lpa),
  KEY idx_offers_release_date (offer_release_date),
  KEY idx_offers_expiry_date (offer_expiry_date),
  KEY idx_offers_status_expiry (status, offer_expiry_date),
  KEY idx_offers_employment_type (employment_type),
  CONSTRAINT fk_offers_application FOREIGN KEY (application_id) REFERENCES applications (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 7. Attendance Module (Phase 11)
CREATE TABLE IF NOT EXISTS attendance (
  id BIGINT NOT NULL AUTO_INCREMENT,
  application_id BIGINT NOT NULL,
  attendance_status ENUM('PRESENT', 'ABSENT') NOT NULL,
  remarks VARCHAR(500) NULL,
  marked_by_user_id BIGINT NOT NULL,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_attendance_application_id (application_id),
  KEY idx_attendance_status (attendance_status),
  KEY idx_attendance_marked_by (marked_by_user_id),
  KEY idx_attendance_created_at (created_at),
  CONSTRAINT fk_attendance_application FOREIGN KEY (application_id) REFERENCES applications (id),
  CONSTRAINT fk_attendance_marker FOREIGN KEY (marked_by_user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 8. Interview Module
CREATE TABLE IF NOT EXISTS interviews (
  id BIGINT NOT NULL AUTO_INCREMENT,
  application_id BIGINT NOT NULL,
  round_name VARCHAR(150) NOT NULL,
  round_number INT NOT NULL,
  interview_type ENUM('TECHNICAL', 'HR', 'MANAGERIAL', 'APTITUDE', 'GROUP_DISCUSSION', 'CODING', 'OTHER') NOT NULL,
  interview_mode ENUM('ONLINE', 'OFFLINE') NOT NULL,
  scheduled_at DATETIME(6) NOT NULL,
  duration_minutes INT NOT NULL,
  meeting_link VARCHAR(500) NULL,
  interview_location VARCHAR(300) NULL,
  interviewer_name VARCHAR(150) NOT NULL,
  interviewer_email VARCHAR(255) NOT NULL,
  status ENUM('SCHEDULED', 'RESCHEDULED', 'COMPLETED', 'CANCELLED', 'NO_SHOW') NOT NULL DEFAULT 'SCHEDULED',
  technical_rating INT NULL,
  communication_rating INT NULL,
  problem_solving_rating INT NULL,
  interview_score DECIMAL(5, 2) NULL,
  strengths VARCHAR(1000) NULL,
  areas_of_improvement VARCHAR(1000) NULL,
  interview_remarks VARCHAR(1000) NULL,
  recommendation ENUM('STRONG_HIRE', 'HIRE', 'HOLD', 'NO_HIRE') NULL,
  feedback_submitted_at DATETIME(6) NULL,
  feedback_submitted_by_user_id BIGINT NULL,
  internal_remarks VARCHAR(1000) NULL,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_interviews_application_id (application_id),
  KEY idx_interviews_status (status),
  KEY idx_interviews_scheduled_at (scheduled_at),
  KEY idx_interviews_type_mode (interview_type, interview_mode),
  KEY idx_interviews_app_round_status (application_id, round_number, status),
  KEY idx_interviews_status_scheduled_at (status, scheduled_at),
  CONSTRAINT fk_interviews_application FOREIGN KEY (application_id) REFERENCES applications (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 9. Notification Module (Phase 9)
CREATE TABLE IF NOT EXISTS notification_announcements (
  id BIGINT NOT NULL AUTO_INCREMENT,
  created_by_user_id BIGINT NOT NULL,
  title VARCHAR(200) NOT NULL,
  message TEXT NOT NULL,
  notification_type ENUM('APPLICATION_REJECTED','APPLICATION_SELECTED','APPLICATION_SHORTLISTED','APPLICATION_SUBMITTED','APPLICATION_UNDER_REVIEW','APPLICATION_WITHDRAWN','GENERAL_ANNOUNCEMENT','INTERVIEW_CANCELLED','INTERVIEW_COMPLETED','INTERVIEW_RESCHEDULED','INTERVIEW_SCHEDULED','OFFER_ACCEPTED','OFFER_EXPIRED','OFFER_REJECTED','OFFER_RELEASED','OFFER_WITHDRAWN','PLACEMENT_ANNOUNCEMENT','SYSTEM_NOTIFICATION') NOT NULL,
  target_roles VARCHAR(120) DEFAULT NULL,
  action_url VARCHAR(500) DEFAULT NULL,
  recipient_count INT NOT NULL,
  created_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_notif_announcements_created_by (created_by_user_id),
  KEY idx_notif_announcements_created_at (created_at),
  KEY idx_notif_announcements_type (notification_type),
  CONSTRAINT fk_notif_announcements_creator FOREIGN KEY (created_by_user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS notifications (
  id BIGINT NOT NULL AUTO_INCREMENT,
  recipient_user_id BIGINT NOT NULL,
  announcement_id BIGINT DEFAULT NULL,
  title VARCHAR(200) NOT NULL,
  message TEXT NOT NULL,
  notification_type ENUM('APPLICATION_REJECTED','APPLICATION_SELECTED','APPLICATION_SHORTLISTED','APPLICATION_SUBMITTED','APPLICATION_UNDER_REVIEW','APPLICATION_WITHDRAWN','GENERAL_ANNOUNCEMENT','INTERVIEW_CANCELLED','INTERVIEW_COMPLETED','INTERVIEW_RESCHEDULED','INTERVIEW_SCHEDULED','OFFER_ACCEPTED','OFFER_EXPIRED','OFFER_REJECTED','OFFER_RELEASED','OFFER_WITHDRAWN','PLACEMENT_ANNOUNCEMENT','SYSTEM_NOTIFICATION') NOT NULL,
  related_entity_type VARCHAR(60) DEFAULT NULL,
  related_entity_id BIGINT DEFAULT NULL,
  action_url VARCHAR(500) DEFAULT NULL,
  event_key VARCHAR(160) DEFAULT NULL,
  is_read BIT(1) NOT NULL DEFAULT b'0',
  read_at DATETIME(6) DEFAULT NULL,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_notifications_recipient_event_key (recipient_user_id, event_key),
  KEY idx_notifications_recipient_user (recipient_user_id),
  KEY idx_notifications_is_read (is_read),
  KEY idx_notifications_created_at (created_at),
  KEY idx_notifications_type (notification_type),
  KEY idx_notifications_recipient_read_created (recipient_user_id, is_read, created_at),
  KEY idx_notifications_announcement (announcement_id),
  CONSTRAINT fk_notifications_recipient_user FOREIGN KEY (recipient_user_id) REFERENCES users (id),
  CONSTRAINT fk_notifications_announcement FOREIGN KEY (announcement_id) REFERENCES notification_announcements (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Note: Unused draft preparation tables (preparation_resources, preparation_progress)
-- have no implementing JPA entities, repositories, or API endpoints and are omitted
-- so fresh setups remain synchronized with the active Hibernate domain model.
