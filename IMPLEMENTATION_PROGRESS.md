# Ambergris implementation progress

| Area | State | Evidence / next work |
|---|---|
| Stitch audit | Complete | Project `9696739724736622267`, 22 HTML screens retrieved; per-screen screenshot fields are empty. HTML embeds some JPEG images. |
| Existing backend audit | Complete | Spring MVC routes and JdbcTemplate services inspected. Working tree contained pre-existing changes before this work. |
| Shared visual system | Partial | Stitch token stylesheet is loaded by admin and auth layouts. Reusable Thymeleaf fragments exist for page heading, empty state, feedback and pagination. Native dialog confirmation now serves existing destructive POST forms. Existing screens still need detailed visual comparison. |
| Login and register | Partial | Login works; Stitch's embedded dining photograph is extracted as a local JPEG. Register has no submission backend and remains visibly disabled. |
| Dashboard, categories, menu, tables, customers, reservations, reports | Partial | Existing Oracle-backed pages and CRUD retained; visual alignment and browser comparison pending. |
| Sessions, POS, billing | Blocked by missing backend operations | Existing pages are read only. Add transactional business services and controllers before enabling action controls. |
| Employees/accounts | Read only | Write operations not yet present. |
| Public homepage | Deferred P2 | Stitch screen exists; `AMBERGRIS_MODULES.md` excludes the public booking site before defense. |
| Build verification | Passed | `mvnw.cmd test`: 17 tests, 0 failures, 0 errors, 4 Oracle integration tests skipped by configuration. |
| Auth visual verification | Partial | Rendered Stitch HTML and the running `/login` and `/register` routes at 1280×1024 in headless Edge. The dining photo, 5:7 split, card, register field grid, colors and typography now follow Stitch. Registration remains disabled until backend exists. A 390px Edge capture cropped a wider browser viewport, so true 390px layout remains unverified. Captures are under `target/visual-qa/`. |
| Other visual verification | Pending | Rendered Stitch dashboard HTML for reference. Authenticated application pages still need browser comparison; Stitch does not provide individual screenshot resources. |
