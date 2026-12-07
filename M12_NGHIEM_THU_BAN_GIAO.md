# M12 — Nghiệm thu và bàn giao Ambergris

Ngày kiểm tra: 06/12/2026. Phạm vi: các màn hình quản trị hiện có, luồng M07–M11, Spring Security và Oracle `NHHS_USER` trên `FREEPDB1`.

Cập nhật 07/12/2026: quy trình trả bàn đã đổi thành thanh toán đủ → nhân viên xác nhận khách rời → bàn `CLEANING` → xác nhận dọn xong → bàn `READY`. Các kết quả bên dưới ghi nhận luồng cũ tại ngày kiểm tra; xem README và kịch bản demo mới để vận hành theo luồng hiện tại.

## Kết quả có thể tái lập

| Nội dung | Kết quả | Bằng chứng / cách chạy |
|---|---|---|
| Khởi động ứng dụng mới | Đạt | `M12BrowserOracleTests` tạo Spring Boot/Tomcat trên cổng ngẫu nhiên và kết nối Oracle thật. |
| Luồng nhận khách → thanh toán | Đạt | Chrome đăng nhập tài khoản ADMIN tạm; tạo đặt bàn, xác nhận, mở phiên, gọi 1,800 kg và 2 suất, phục vụ món, lập hóa đơn, thu tiền, in view hóa đơn; Oracle xác nhận phiên `CLOSED`, đặt bàn `COMPLETED`, hóa đơn `PAID`, bàn không còn phiên `ACTIVE`. |
| Giá và doanh thu | Đạt | Tổng 6.090.000 đ; `M12WebFlowOracleTests` đối chiếu `ReportService` và `DashboardService` với `SELECT SUM(AMOUNT)` trực tiếp trong transaction, rồi rollback. Bằng chứng trong `target/acceptance/transaction-flow.md`. |
| CRUD Oracle | Đạt | `M12OracleEvidenceTests` kiểm tra INSERT → SELECT → UPDATE → DELETE trên một danh mục tạm; transaction rollback. SQL và số dòng trong `target/acceptance/oracle-sql-evidence.md`. |
| Ảnh trình duyệt | Đạt ở mức kiểm tra responsive | `M12BrowserOracleTests` lưu 66 ảnh Chrome tại `target/visual-qa/m12-browser/`; kích thước 1280, 768 và 390 px. Các trang danh sách chính không tràn ngang; đã xem ảnh bàn, POS, hóa đơn, dashboard và báo cáo. Thư mục `target/` không được commit. |
| Bản sao lưu schema | Đạt ở mức export/đọc dump | Data Pump export `NHHS_USER` gồm dữ liệu và metadata; `impdp SQLFILE` đọc được dump và sinh DDL. Bản lưu ngoài repo tại `F:\laragon\backups\ambergris\2026-12-06\ambergris_m12_20261206.dmp`. Chưa thử khôi phục vào một Oracle riêng. |
| Slide và video tóm tắt | Đạt | PowerPoint 8 slide và MP4 khoảng 24 giây dựng từ ảnh Chrome; bản bàn giao nằm ở `F:\laragon\backups\ambergris\2026-12-06\handover\`. Đây là video ảnh tĩnh, không thay bản quay thao tác trực tiếp. |

Dump M12 được tạo trước khi thêm `RESTAURANT_TABLES.TABLE_SHAPE`. Sau khi khôi phục dump này, chạy `scripts/apply-table-shape.ps1` trước khi khởi động mã ứng dụng hiện tại.

Lệnh kiểm tra trên Windows, sau khi đã cấu hình `DB_PASSWORD` ở môi trường User:

```powershell
$env:DB_PASSWORD = [Environment]::GetEnvironmentVariable('DB_PASSWORD', 'User')
.\mvnw.cmd test
.\mvnw.cmd '-Dtest=M12WebFlowOracleTests,M12OracleEvidenceTests' '-Dambergris.oracle.it=true' test
.\mvnw.cmd '-Dtest=M12BrowserOracleTests' '-Dambergris.browser.it=true' test
.\mvnw.cmd '-Dtest=OracleDemoAuditTest' '-Dambergris.oracle.audit=true' test
```

Các test Oracle opt-in ghi dữ liệu tạm và rollback hoặc xóa đúng bản ghi vừa tạo. Identity sequence có thể tăng. Browser test cần Chrome và Node.js; có thể chỉ định `AMBERGRIS_CHROME_PATH` nếu Chrome không ở đường dẫn mặc định.

Sau các lần chạy, SQL đọc trực tiếp xác nhận còn `0` tài khoản `m12_%` và `0` khách hàng/danh mục/nhân viên `IT M12 %`; fixture thử nghiệm đã được dọn.

## Tham chiếu Stitch và giới hạn đối chiếu

Project Stitch `9696739724736622267` có 22 màn hình, tất cả có HTML. `list_screens` ngày 06/12/2026 trả về `screenshot` rỗng cho cả 22 màn hình. Vì vậy có thể so HTML, token và bố cục tham chiếu với ảnh Chrome, nhưng không thể xác nhận sai khác từng pixel so với ảnh gốc do Stitch cung cấp. Trang chủ công khai desktop/mobile thuộc P2 và chưa có backend trong phạm vi này. Screen ID, route và trạng thái ở `STITCH_SCREEN_MAPPING.md`.

Các ảnh trình duyệt dùng dữ liệu Oracle thực; nội dung và số lượng bản ghi khác dữ liệu mẫu tĩnh của Stitch. Mọi thao tác ghi trên giao diện vẫn phụ thuộc quyền và endpoint server có thật. `LoadingSkeleton` chỉ là CSS vì các trang đang render đồng bộ trên server.

## Sao lưu và bảo quản

- File dump: `F:\laragon\backups\ambergris\2026-12-06\ambergris_m12_20261206.dmp` (1.384.448 byte).
- SHA-256: `CFA59EA016E50DDFA70458E6B1A8A71152EB76055842FDF9F6E2215A907516FE`.
- Cùng thư mục có `.log` của `expdp` và `_verify.sql` do `impdp SQLFILE` tạo. SQLFILE chỉ kiểm tra khả năng đọc metadata, chưa chứng minh khôi phục dữ liệu. Hãy thử import vào Oracle/PDB cô lập trước khi dùng làm kế hoạch phục hồi.
- Dump chứa dữ liệu nghiệp vụ và hash tài khoản. Giữ trong kho an toàn, không đưa vào Git hoặc chia sẻ công khai. Bản trong `target/backup/` là bản làm việc, có thể mất khi chạy Maven `clean`.
- Thư mục `handover/` cùng cấp chứa PPTX, MP4, 66 ảnh nghiệm thu và hai file bằng chứng SQL. File nguồn của slide/video cũng ở `target/acceptance/`; chạy `scripts/create-m12-handover-deck.ps1` rồi `node scripts/create-m12-summary-video.mjs` để tạo lại.

## Việc cần người vận hành xác nhận trước buổi demo

1. Audit gần nhất cho thấy `manager01` chưa có hash BCrypt hợp lệ; `waiter02` cũng chưa đạt nếu dùng. Dùng `reset-account-password.ps1` tương tác theo README; không ghi mật khẩu vào tài liệu/chat. `admin01`, `waiter01`, `cashier01` đã có hash đúng dạng, nhưng vẫn cần người giữ mật khẩu xác nhận đăng nhập thực tế.
2. Kiểm tra bản in giấy/PDF bằng máy in sẽ dùng tại buổi bảo vệ. Chrome test chỉ xác nhận view `/bills/{id}/print` mở được.
3. Diễn tập với người thuyết trình và các tài khoản demo sau khi hoàn tất mật khẩu; ghi hình demo nếu báo cáo yêu cầu. Kịch bản ở `M12_KICH_BAN_DEMO.md`.
4. Thử khôi phục dump vào môi trường riêng và lưu kết quả kiểm tra; không import đè vào `FREEPDB1` đang dùng.

`/api/test-db` chỉ có ở profile `demo` cho ADMIN/MANAGER; không bật profile này khi bàn giao.
