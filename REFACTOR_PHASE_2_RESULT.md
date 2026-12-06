# Giai đoạn 2 — CRUD và truy vấn đọc đã tách Repository

Ngày kiểm tra: 06/12/2026. Baseline ở `REFACTOR_PHASE_0_BASELINE.md`; kết quả giai đoạn 1 ở `REFACTOR_PHASE_1_RESULT.md`.

## Phạm vi

| Service | Repository | Trách nhiệm còn ở Service |
|---|---|---|
| `MenuItemService` | `MenuItemRepository` | Chuẩn hóa bộ lọc, phân trang, kiểm tra danh mục đang hoạt động, transaction, lỗi 404 |
| `CustomerService` | `CustomerRepository` | Chuẩn hóa liên hệ, kiểm tra trùng, transaction, lỗi 404 |
| `EmployeeService` | `EmployeeRepository` | Quyền đổi trạng thái ADMIN, tài khoản đang dùng, ADMIN cuối cùng, phiên đang hoạt động, transaction và thông báo lỗi |
| `ModuleReadService` | `ModuleReadRepository` | Danh sách module, chuẩn hóa tìm kiếm/khu vực, định dạng dữ liệu hiển thị và thông báo lỗi |
| `DashboardService` | `DashboardRepository` | Xác định các khoảng thời gian và trạng thái lỗi khi Oracle không đọc được |
| `ReportService` | `ReportRepository` | Kiểm tra khoảng ngày, tính trung bình hóa đơn và trạng thái lỗi |

SQL, tham số bind, thứ tự sắp xếp, giới hạn 25 dòng/trang, `FOR UPDATE`, các phép tổng hợp doanh thu và công thức báo cáo giữ nguyên. `ModuleReadRepository` chỉ nhận khóa module có trong danh sách cố định; tên bảng/cột truy vấn động được kiểm tra trước khi ghép vào SQL. Không thay đổi controller, route, template, role, CSRF hoặc schema Oracle.

## Kiểm tra

| Cổng kiểm tra | Kết quả |
|---|---|
| `.\mvnw.cmd -q -DskipTests compile` | Đạt |
| `.\mvnw.cmd -q test` | Đạt, exit code 0; 28 bài `AdminPagesTests` đạt |
| `OracleIntegrationTests`, `P1OracleIntegrationTests`, `P1OraclePageTests` với `-Dambergris.oracle.it=true` | Đạt; 9 + 2 + 1 bài. Kiểm tra CRUD món ăn/khách hàng/nhân viên, soft delete, mọi module đọc, dashboard, báo cáo và trang HTTP dùng Oracle thật |
| Bài mới `menuPaginationAndStatusFiltersKeepDatabaseOrder` | Đạt; xác nhận 26 món chia 25/1 dòng, thứ tự ID giảm dần, giới hạn trang và lọc ACTIVE/INACTIVE sau khi đổi trạng thái |
| Rà soát mã | Sáu service trong phạm vi không còn `JdbcTemplate` hoặc SQL; transaction ghi vẫn nằm ở service |

Các test Oracle dùng transaction rollback, không sửa schema. Giai đoạn này không đổi giao diện nên không chạy so sánh ảnh Chrome. Kiểm tra browser toàn hệ thống, các luồng giao dịch và exception chung nằm ở các giai đoạn tiếp theo của kế hoạch.
