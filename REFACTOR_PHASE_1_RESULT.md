# Giai đoạn 1 — Danh mục và bàn đã tách Repository

Ngày kiểm tra: 06/12/2026. Baseline trước refactor nằm ở `REFACTOR_PHASE_0_BASELINE.md`.

## Phạm vi đã thực hiện

| Service | Repository mới | SQL đã chuyển | Quy tắc còn ở Service |
|---|---|---|---|
| `CategoryService` | `CategoryRepository` | Đọc, thêm, sửa, khóa `FOR UPDATE`, đếm món đang bán, đổi `IS_ACTIVE` | Trim dữ liệu, 404, chặn ngừng danh mục còn món, transaction và thông báo lỗi nghiệp vụ |
| `TableService` | `TableRepository` | Đọc/ghi bàn, kiểm tra số trùng, khóa `FOR UPDATE`, đếm phiên ACTIVE/đặt bàn tương lai, đổi trạng thái | 404, kiểm tra số trùng, chặn ngừng bàn còn khách/lịch, danh sách trạng thái hợp lệ và transaction |
| `TableStatusService` | `TableStatusRepository` | Truy vấn trạng thái vận hành, số phiên ACTIVE và đặt bàn tại thời điểm hiện tại | Ưu tiên trạng thái và nhãn/badge, trả map rỗng khi Oracle không đọc được |

Không sửa controller, route, Spring Security, template, schema Oracle hoặc hợp đồng public của ba service. `ModuleReadService` vẫn cung cấp danh sách, tìm kiếm, phân trang và lọc khu vực; phần đó thuộc giai đoạn 2. Exception chung thuộc giai đoạn 6, vì chuyển ngay sẽ làm thay đổi cách form bắt lỗi.

## Kết quả kiểm tra

| Cổng kiểm tra | Kết quả |
|---|---|
| Sau khi tách danh mục: `AdminPagesTests` | 28/28 đạt, bao gồm role, CSRF và lỗi form |
| Sau khi tách danh mục: `OracleIntegrationTests` | 7/7 đạt |
| Sau khi tách cả danh mục và bàn: `.\mvnw.cmd -q test` | Đạt, exit code 0 |
| Oracle opt-in gồm `OracleIntegrationTests`, `SessionConcurrencyOracleTests`, `OrderOracleIntegrationTests`, `BillOracleIntegrationTests`, `P1OracleIntegrationTests`, `P1OraclePageTests`, `TableMapOracleTests` | 17/17 đạt, exit code 0. Bài mới xác nhận 404 cho ID không tồn tại và lỗi trùng danh mục/bàn vẫn hiện trên form |
| `TableMapBrowserOracleTests` | Đạt, exit code 0; form, sơ đồ bàn tròn/chữ nhật, số ghế và lọc khu vực tại 1280/768/390 px. Ảnh ở `target/visual-qa/table-map/`; không tràn ngang |
| Rà service thuộc giai đoạn 1 | Không còn `JdbcTemplate` hoặc câu SQL trong ba service; `@Transactional` vẫn ở phương thức ghi của service; câu `FOR UPDATE` giữ nguyên trong repository |

Ảnh Chrome và report Surefire nằm trong `target/`, không được đưa vào Git. Các bài Oracle dùng fixture tạm theo test hiện có; không tạo bảng/cột mới trong giai đoạn này.

## Phần còn lại

Các service của giai đoạn 2–6 vẫn theo kiến trúc cũ. Đặc biệt, chưa chuyển SQL của `ModuleReadService`, các luồng đặt bàn/phiên/POS/thanh toán, tài khoản và chưa thêm `MvcExceptionHandler`. Không dùng kết quả của giai đoạn 1 để khẳng định các giai đoạn đó đã hoàn tất.
