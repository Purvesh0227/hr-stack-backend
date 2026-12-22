## What is HRStack
Roles: ADMIN,EMPLOYEE
HRStack is a multi-organization employee management web application.
Company administrators manage people, attendance, payroll, announcements, app releases, and support tickets.
Employees view their own profile, mark attendance, read announcements, access salary slips, and get support.
System administrators oversee organizations across the platform.
HRStack supports three roles: SYSTEM_ADMIN, ADMIN, and EMPLOYEE. Each role has its own dashboard, navigation, and permissions.
The backend is the final authority for access, eligibility, approvals, and salary math; the frontend hides or disables actions the user cannot perform.

## User Roles
Roles: ADMIN,EMPLOYEE
There are three roles: SYSTEM_ADMIN, ADMIN, and EMPLOYEE.
SYSTEM_ADMIN is the platform operator. It manages company accounts and onboarding approval. It can view all companies, approve, reject, suspend, or activate them, and manage organization documents and audit logs. It cannot submit or list company support tickets.
ADMIN is the company-level administrator. It manages employee records, invites employees and other admins, runs attendance (OTP and QR), manages salary structures and salary slips, announcements, app releases, support tickets, and organization settings.
EMPLOYEE is a company user. It accesses its own profile, marks attendance, reads announcements, views and downloads its own salary slips, uploads identity documents, and gets support.
Navigation and route guards hide or restrict role-specific screens; the backend remains the authority for access.
A role cannot perform actions outside its permissions even if the UI is bypassed.

## How to Self Register a Company
Path: /register-org
Roles: ADMIN,EMPLOYEE
Steps:
1. Open the /register-org page.
2. Enter company name, owner name, and owner email.
3. Verify the owner email with the six-digit OTP sent to that email.
4. Enter the Udyam document number and Shop Act document number.
5. Upload the Udyam and Shop Act document files (PDF, JPG, or PNG, up to 2 MB each).
6. Submit the form.
7. The owner sees an "Awaiting approval" message.
   Rules:
- Organization statuses are PENDING_APPROVAL, ACTIVE, SUSPENDED, and REJECTED.
- A rejected or suspended company shows a status screen with the reason to its users.
- When the company is approved, the owner can log in and use company features.
- Company approval is handled by a SYSTEM_ADMIN; owners cannot approve their own company.

## How to Invite an Employee
Path: /employees
Roles: ADMIN
Steps:
1. Log in as an ADMIN.
2. Open the Employees page from the sidebar (/employees).
3. In the Invite Employee section, enter the employee's name, email, and department.
4. Send the invitation.
5. The employee receives an email with a tokenized invitation link and registers at /register?token=...
6. After registration, the employee account stays PENDING until the admin activates it.
   Rules:
- Name, email, and organization are locked to the invitation.
- Resending an invitation invalidates the old link.
- Cancelling an invitation removes it from the pending list.
- Pending employee invitations are listed separately in the admin dashboard.
- Invitation links are short links and expire after a configured TTL.

## How to Invite an Admin
Path: /admins
Roles: ADMIN
Steps:
1. Log in as an ADMIN.
2. Open the Administrators page from the sidebar (/admins).
3. In the Invite Admin section, enter the new admin's name and email.
4. Send the invitation.
5. The invited admin sets their password at /set-password?token=...
6. After setting the password, the admin can log in.
   Rules:
- Resending an invitation invalidates the old link.
- Cancelling an invitation removes it from the pending list.
- Pending admin invitations are listed separately in the admin dashboard.
- Invitation links are short links and expire after a configured TTL.

## How to Log In and Use Two-Factor Authentication
Path: /settings
Roles: ADMIN,EMPLOYEE
Steps:
1. Open the login page and enter email and password.
2. If the backend requires MFA, enter the six-digit OTP sent to the masked email address.
3. If the OTP is wrong or expired, request a new OTP.
4. To enable or disable email OTP login MFA, open Settings → Password & Security → Two-Factor Authentication.
   Rules:
- The login OTP is 6 digits and is valid for a short time.
- Company users can enable or disable email OTP login MFA in Settings.
- System admin MFA is always on and read-only.
- Google login is available when configured.
- Login attempts are rate-limited to prevent abuse.

## How to Recover a Forgotten Password
Path: /forgot-password
Roles: ADMIN,EMPLOYEE
Steps:
1. Open the /forgot-password page.
2. Enter the account email and request the six-digit OTP.
3. Enter the OTP on the verification step.
4. After verification, enter the new password and confirm it.
5. Log in with the new password.
   Rules:
- The reset OTP is 6 digits and expires quickly.
- After verifying the OTP, the user receives a short-lived reset token held only in page memory.
- The new password must be 8 to 64 characters with uppercase, lowercase, a digit, and a special character.
- The reset token is not stored in localStorage; refreshing the page requires a new OTP.

## How to Generate an Attendance OTP
Path: /attendance
Roles: ADMIN
Steps:
1. Log in as an ADMIN and open the Attendance page (/attendance).
2. Click "Initiate Attendance".
3. On the OTP tab, choose a date (future dates and weekends are disabled) and a department.
4. Click "Generate OTP".
5. The six-digit OTP is sent to registered email; the modal shows the generated time, expiry time, and a countdown.
   Rules:
- The attendance OTP is valid for 5 minutes.
- There is a five-minute generation cooldown between OTPs.
- After expiry the admin must generate a new OTP.
- Each OTP can be used by multiple employees in the selected department while it is valid.

## How to Mark Attendance with an OTP
Path: /attendance
Roles: ADMIN,EMPLOYEE
Steps:
1. Open the Attendance page (/attendance).
2. Click "Mark Attendance".
3. Enter the current six-digit admin OTP.
4. Click "Verify & Mark".
   Rules:
- The OTP must be 6 digits.
- An employee cannot mark attendance twice for the same date.
- If the OTP is wrong or expired, the attendance is not marked and an error is shown.

## How to Start a QR Attendance Session
Path: /attendance
Roles: ADMIN
Steps:
1. Log in as an ADMIN and open the Attendance page (/attendance).
2. Click "Initiate Attendance".
3. Switch to the "QR Code" tab.
4. Choose the department.
5. Generate the QR session.
6. Optionally email the QR to all active employees (once per QR) or revoke it early.
7. The panel shows a countdown and live scan count.
   Rules:
- The QR attendance session is valid for 5 minutes.
- The QR can be emailed once to active employees and can be revoked early.
- The UI handles invalid, expired, revoked, already-marked, and ineligible QR cases.
- Only employees in the selected department can mark attendance with the QR.
- After the session expires or is revoked, the token cannot be used.

## How to Scan a QR to Mark Attendance
Path: /attendance/scan
Roles: ADMIN,EMPLOYEE
Steps:
1. Open /attendance/scan while signed in.
2. Review the confirmation screen.
3. Submit the scanned token.
   Rules:
- Only employees in the selected department are eligible.
- Invalid, expired, revoked, or already-marked tokens show an error.
- After the session expires or is revoked, the token cannot be used.

## How to View Attendance Records
Path: /attendance
Roles: ADMIN,EMPLOYEE
Steps:
1. Open the Attendance page (/attendance).
2. Employees see their own records by default.
3. Admins click "View Attendance" to see all company records, or "My Attendance" to see only their own.
4. Use the search box (admins only, by employee ID or name) and the month filter.
5. Use the page-size selector and pagination to browse.
   Rules:
- Visible attendance fields are employee ID, employee name, marked time, and status.
- Records can be filtered by month and paginated.
- Search is only meaningful for the admin "All" view.

## How to Create or Update a Salary Structure
Path: /finance
Roles: ADMIN
Steps:
1. Log in as an ADMIN and open the Finance page (/finance).
2. Click "Create Salary Structure".
3. Enter Employee ID, Basic Salary, HRA, and Allowances.
4. Tick "PF Applicable" if the provident fund applies.
5. Click "Save".
   Rules:
- A salary structure includes basic, HRA, allowances, and a provident-fund applicability flag.
- Basic salary must be greater than 0; HRA and allowances must be 0 or more.
- Creating the structure for an existing employee updates it.

## How to Generate a Salary Slip
Path: /finance
Roles: ADMIN
Steps:
1. Log in as an ADMIN and open the Finance page (/finance).
2. Click "Generate Salary Slip".
3. Enter Employee ID, select Month, and enter Year.
4. Click "Generate".
   Rules:
- The employee must already have a salary structure.
- Salary can only be generated for a completed month.
- A salary slip is generated per employee per month/year.

## How to View and Download a Salary Slip
Path: /finance
Roles: ADMIN,EMPLOYEE
Steps:
1. Open the Finance page (/finance).
2. Admins click "All Salary Slips" to see company slips, or "My Salary Slip" for their own.
3. Use the search box (admins only, by employee ID, name, or email) and the month/year filters.
4. Click "View" on a slip to open the details modal.
5. Click "Download" to download the slip as a PDF.
   Rules:
- Slip details include employee ID, salary period, working days, present days, absent days, gross salary, deductions, and net salary.
- Net salary is derived from gross salary and deductions.

## How to Replace a Salary Slip
Path: /finance
Roles: ADMIN
Steps:
1. Open the Finance page (/finance) as an ADMIN.
2. Find a slip where the Replace button is enabled (the backend marks a slip as replaceable).
3. Click "Replace" and choose a PDF file.
4. The slip is uploaded and replaced.
   Rules:
- Only PDF files are accepted for replacement.
- The Replace button only appears when the backend marks the slip as replaceable.

## How to Upload Employee Documents
Path: /settings
Roles: EMPLOYEE
Steps:
1. Log in as an EMPLOYEE.
2. If the account is pending verification, the dashboard shows a banner to upload required documents.
3. Upload one ID proof and one address proof.
4. Submit the documents.
5. The employee sees a waiting-for-verification state.
   Rules:
- ID proof: Aadhaar 12 digits or PAN format ABCDE1234F.
- Address proof: Aadhaar 12 digits or Light Bill number 6 to 15 digits.
- Each proof is a PDF, JPG, or PNG file up to 5 MB.
- Files upload directly to object storage using short-lived URLs from the backend.
- Admins can view documents and request resubmission.
- Verified documents show a verified status; rejected documents show the reason and can be re-uploaded.

## How to Create an Announcement
Path: /announcements
Roles: ADMIN
Steps:
1. Log in as an ADMIN and open the Announcements page (/announcements).
2. Click "New Announcement".
3. Enter a title and a message.
4. Choose an announcement type: GENERAL, HOLIDAY, POLICY, EVENT, MAINTENANCE, or URGENT.
5. Optionally attach up to five files (PDF, PNG, JPG, or WEBP, each up to 10 MB).
6. Save the announcement.
   Rules:
- Title is up to 150 characters; message is up to 5000 characters.
- Company admins can create, edit, and delete announcements.
- Admins and employees can view company announcements, filter by type, and page through results.
- Employees see announcements for their own company only.

## How to Edit or Delete an Announcement
Path: /announcements
Roles: ADMIN
Steps:
1. Log in as an ADMIN and open the Announcements page (/announcements).
2. On the announcement card, click the edit icon to change it, or the delete icon to remove it.
3. Confirm the deletion when prompted.
   Rules:
- Only company admins can edit or delete announcements.
- Deleting an announcement removes it from the list.

## How to View Announcements
Path: /announcements
Roles: ADMIN,EMPLOYEE
Steps:
1. Open the Announcements page (/announcements).
2. Use the type filter to narrow results.
3. Use pagination to browse.
4. Click an attachment chip to open the file.
   Rules:
- Announcement types are GENERAL, HOLIDAY, POLICY, EVENT, MAINTENANCE, and URGENT.
- New announcements may appear as a popup for employees.

## How to Add or Manage App Releases
Path: /app-releases
Roles: ADMIN
Steps:
1. Log in as an ADMIN and open the App Releases page (/app-releases).
2. Add a release with version, notes, date, platform (Android or Windows), and status.
3. Save the release.
4. Edit or delete a release from the list.
   Rules:
- Statuses are DRAFT, IN_REVIEW, or RELEASED.
- Platform selection cannot be changed after creation.
- Android downloads are APKs and Windows downloads are installers or EXEs.
- Employees only see RELEASED entries; admins see all statuses.
- Platform filters allow showing Android or Windows releases.

## How to Submit a Support Ticket
Path: /support
Roles: ADMIN,EMPLOYEE
Steps:
1. Open the /support page while signed in as a company admin or employee.
2. Enter the subject, message, and priority (LOW, MEDIUM, HIGH, or URGENT).
3. Optionally attach up to three files (PDF, DOCX, PNG, JPG, or MP4, each up to 5 MB).
4. Submit the ticket.
   Rules:
- System admins cannot submit or list company tickets but can use the contact details shown on the support page.
- Employees see their own tickets; admins see all tickets for the company.

## How to Manage Support Tickets
Path: /support-tickets
Roles: ADMIN
Steps:
1. Log in as an ADMIN and open the Support Tickets page (/support-tickets).
2. Filter tickets by status.
3. Open a ticket to read messages and attachments.
4. Update the ticket status.
   Rules:
- Each ticket keeps a status history showing who changed the status and when.
- Up to three attachments are allowed per ticket, each no larger than 5 MB.

## How to View Your Profile
Path: /settings
Roles: ADMIN,EMPLOYEE
Steps:
1. Open the Settings page from the sidebar (/settings).
2. The Profile section shows your name, email, mobile number, role, and profile photo.
3. To change any detail, see the "How to Update Your Profile and Profile Photo" section.
   Rules:
- All roles can view their own profile.
- System admin profile data is read-only in the UI.

## How to Update Your Profile and Profile Photo
Path: /settings
Roles: ADMIN,EMPLOYEE
Steps:
1. Open the Settings page from the sidebar (/settings).
2. In the Profile section, edit your first name, last name, and mobile.
3. To change your photo, click the profile photo / upload control and choose a JPG or PNG file up to 2 MB.
4. Save the changes.
   Rules:
- Accepted photo types: JPG or PNG, up to 2 MB.
- Company users can edit their own first and last name and mobile.
- Company admins can rename their organization from the Settings page.
- System admin profile data is read-only in the UI.

## How to Change Your Password
Path: /settings
Roles: ADMIN,EMPLOYEE
Steps:
1. Open the Settings page (/settings).
2. In the Password & Security section, open Change Password.
3. Enter the current password and the new password, then confirm.
4. Save.
   Rules:
- The new password must be 8 to 64 characters with uppercase, lowercase, a digit, and a special character.

## How to Enable or Disable Two-Factor Authentication
Path: /settings
Roles: ADMIN,EMPLOYEE
Steps:
1. Open the Settings page (/settings).
2. In the Password & Security section, open Two-Factor Authentication.
3. Toggle email OTP login MFA on or off.
4. Save.
   Rules:
- Company users can enable or disable email OTP login MFA.
- System admin MFA is always on and read-only.

## How to Enable Push Notifications
Path: /settings
Roles: ADMIN,EMPLOYEE
Steps:
1. Open the Settings page (/settings).
2. Open Notification settings.
3. Enable push notifications when the browser supports them and the VAPID public key is configured.
   Rules:
- Push notifications can be enabled per browser.
- Signed-in sessions poll notifications every 30 seconds when the browser tab is visible.

## How to Approve, Reject, Suspend, or Activate a Company
Path: /organizations
Roles: SYSTEM_ADMIN
Steps:
1. Log in as a SYSTEM_ADMIN.
2. Open the Companies directory (/organizations).
3. Open a company to view its detail screen.
4. Review the Udyam and Shop Act documents; verify or reject each with a reason.
5. Approve or reject a pending company.
6. Suspend an active company with a reason, or reactivate a suspended company.
   Rules:
- Organization statuses are PENDING_APPROVAL, ACTIVE, SUSPENDED, and REJECTED.
- Document verification is separate from company approval: a document can be verified or rejected individually before the company is approved.
- Regenerating the organization code affects future employee IDs, not existing IDs.
- When a company is pending, rejected, or suspended, its users see the organization status screen with the reason.
- Every organization action is recorded in the audit log with the actor and timestamp.

## How to Use Global Search
Path: /
Roles: ADMIN,EMPLOYEE
Steps:
1. Press Ctrl+K or Cmd+K to open global search.
2. Type a page name or keyword.
3. Company admins can also search employees and admins once at least two characters are typed.
   Rules:
- Global search searches page names and keywords for all roles.

## How to Use the Notification Center
Path: /
Roles: ADMIN,EMPLOYEE
Steps:
1. Open the notification center from the navbar bell.
2. Use the unread, read, or all filters.
3. Mark one notification as read, or mark all as read.
   Rules:
- Notifications are generated for invitations, document requests, approvals, and announcements.
- Signed-in sessions poll notifications every 30 seconds when the browser tab is visible.
- Push notifications can be enabled per browser.

## Chatbot Boundaries
Roles: ADMIN,EMPLOYEE
Never ask a user to send a password, OTP, reset or invitation token, identity-document number, private attachment, or bearer token.
Do not claim to know a person's live attendance, salary, profile, invitation, ticket, organization status, or documents.
Do not say an action was completed; explain which page or action the user can use.
The backend is authoritative for eligibility, access, account state, salary math, and approval decisions.
If the reference material does not contain the answer, respond that the question is irrelevant to HRStack.