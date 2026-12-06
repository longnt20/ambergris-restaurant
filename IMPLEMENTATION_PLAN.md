# Ambergris UI implementation plan

## Architecture and source of truth

- Keep Java 21, Spring Boot MVC, Thymeleaf, Bootstrap 5, vanilla JavaScript, JdbcTemplate, Oracle, Spring Security and CSRF.
- Stitch project `9696739724736622267` is the visual reference. Its exported HTML uses Tailwind CDN as a design artifact; do not add Tailwind to this application.
- Use `AMBERGRIS_MODULES.md` for business scope and the actual controllers/services for available behavior. Do not treat visual mock actions as working APIs.
- Retain existing working forms, read services, authorization checks and the current uncommitted workspace changes.

## Design tokens

The Stitch manifest specifies slate `#1C242B`, white `#FFFFFF`, coral `#FF8A72`, canvas `#F5FAFF`, border `#DCE3EA`, Be Vietnam Pro operational text and Cormorant Garamond brand/display text. Use a 260px desktop rail, 8px spacing rhythm, 8/12/16px radii and 44px minimum action targets. The Stitch prose contains conflicting older ocean/gold values; the machine readable token manifest is the chosen visual reference.

## Phases

1. Design system: apply Stitch tokens over existing CSS; establish reusable Thymeleaf fragments and CSS primitives for page heading, status, feedback, table, forms and cards. Keep the app's current Bootstrap behavior.
2. Authentication: align login and register visually. P1 added admin-issued, one-use invitation links and BCrypt password activation; final live-user QA remains.
3. Admin shell and existing pages: align sidebar, header, dashboard, tables, categories, menu, customers, reservations and reports. Preserve real Oracle data and existing POST forms.
4. Business flow: add backend services and pages for session admission, POS orders, bill/payment/print. Implement transactions, authorization and Oracle constraint checks before enabling actions.
5. Secondary modules: table/employee/account write flows are implemented; P1 adds invitation activation and report charts. Public home remains a P2 item after the main demo flow is stable.
6. Verification: compile and run tests per phase; check each route and responsive widths 1280, 768 and 390 in a browser when an authenticated Oracle-backed app is available. Compare with Stitch HTML and images. Record unverified screens.

**M12 update (06/12/2026):** Chrome completed the live Oracle flow and saved 66 screenshots at the three target widths. Direct SQL, Dashboard and Report totals matched for a paid transaction. Data Pump export and SQLFILE metadata read passed. Final demo account checks, printer test, human rehearsal and an isolated restore drill remain in `CONG_VIEC_CAN_LAM.md`; detailed evidence is in `M12_NGHIEM_THU_BAN_GIAO.md`.

## Integration rules

- Use MVC routes for forms and server-rendered data. `/api/test-db` is the only current JSON endpoint; do not invent REST integrations.
- Validate at DTO and service layers, preserve CSRF and role checks, and format currency/date in Vietnamese.
- No hardcoded operational records, credentials, prices or mock chart values.

Kế hoạch tách Spring JDBC Service/Repository và chuẩn hóa exception, với cổng kiểm tra theo từng module, nằm ở [REFACTOR_SERVICE_REPOSITORY_PLAN.md](REFACTOR_SERVICE_REPOSITORY_PLAN.md). Đây là công việc kiến trúc riêng; chưa thay đổi mã thực thi trong bước lập kế hoạch.
