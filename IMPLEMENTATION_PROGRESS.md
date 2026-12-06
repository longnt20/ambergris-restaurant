# Ambergris implementation progress

| Area | State | Evidence / next work |
|---|---|
| Stitch audit | Complete | Project `9696739724736622267`, 22 HTML screens retrieved; per-screen screenshot fields are empty. HTML embeds some JPEG images. |
| Existing backend audit | Complete | Spring MVC routes and JdbcTemplate services inspected. Working tree contained pre-existing changes before this work. |
| Shared visual system | Partial | Stitch token stylesheet is loaded by admin and auth layouts. Reusable Thymeleaf fragments exist for page heading, empty state, feedback and pagination. Native dialog confirmation now serves existing destructive POST forms. Existing screens still need detailed visual comparison. |
| Login and register | Partial | Login works; Stitch's embedded dining photograph is extracted as a local JPEG. Register has no submission backend and remains visibly disabled. |
| Dashboard, categories, menu, tables, customers, reservations, reports | Partial | Existing Oracle-backed pages and CRUD retained; visual alignment and browser comparison pending. |
| M07/M08 admission and sessions | Implemented, live-user QA pending | Confirmed reservation check-in, walk-in open, locked table allocation, active/history cards, detail, and paid-bill close. Oracle integration and two-worker concurrency tests passed. Rendered Thymeleaf list/form/detail with sample data in headless Chrome; reviewed list at 1280/768/390 and form/detail at 1280/390. Captures are under `target/visual-qa/`. Login and interaction with the final demo accounts remain to be checked. |
| M09 POS | Implemented, live-user QA pending | Stitch desktop/mobile POS mapped to `/sessions/{id}/orders`; Oracle menu search/category filter, cart, multi-round submit, DB price snapshots, item status and cancellation implemented. Oracle integration covers rollback, invalid quantities, unavailable items and closed/issued-bill sessions. Thymeleaf preview inspected in Chrome at 1280/768/390 px and Add interaction checked. Live login/interaction with demo accounts still pending. |
| M10 billing | Missing backend operations | Bill issue, payment write and print flows remain to be implemented. Session close becomes available only for an issued, paid bill whose successful payments cover its total. |
| Employees/accounts | Read only | Write operations not yet present. |
| Public homepage | Deferred P2 | Stitch screen exists; `AMBERGRIS_MODULES.md` excludes the public booking site before defense. |
| Build verification | Passed | `mvnw.cmd test` and opt-in `OracleIntegrationTests,SessionConcurrencyOracleTests,OrderOracleIntegrationTests` passed on 06/12/2026. Oracle write tests use rollback or remove their own temporary records. |
| Auth visual verification | Partial | Rendered Stitch HTML and the running `/login` and `/register` routes at 1280×1024 in headless Edge. The dining photo, 5:7 split, card, register field grid, colors and typography now follow Stitch. Registration remains disabled until backend exists. A 390px Edge capture cropped a wider browser viewport, so true 390px layout remains unverified. Captures are under `target/visual-qa/`. |
| Other visual verification | Pending | Rendered Stitch dashboard HTML for reference. Authenticated application pages still need browser comparison; Stitch does not provide individual screenshot resources. |
