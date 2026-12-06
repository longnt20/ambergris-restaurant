# Giai đoạn 0 — Baseline trước khi tách Repository

Ngày kiểm tra: 06/12/2026. Mã ứng dụng tại commit `15db923` (`main`); bản kế hoạch refactor được lưu riêng trong `REFACTOR_SERVICE_REPOSITORY_PLAN.md`. Giai đoạn này chỉ đọc mã, chạy test và ghi nhận hành vi; không thay đổi schema Oracle hay mã thực thi.

## Hợp đồng MVC và quyền cần giữ

| Module | Route và view | Quyền/CSRF | Kết quả và lỗi đang quan sát |
|---|---|---|---|
| Danh mục | `GET /categories` → `module/list`; `GET /categories/new`, `GET /categories/{id}/edit` → `categories/form`; `POST /categories`, `POST /categories/{id}`, `POST /categories/{id}/activate`, `POST /categories/{id}/deactivate` | Danh sách cần đăng nhập; form và mọi POST chỉ ADMIN/MANAGER; POST cần CSRF | Tạo/sửa redirect `/categories` với `successMessage`; trùng tên hoặc dữ liệu không hợp lệ hiển thị lỗi cạnh `categoryName`; ngừng khi còn món đang bán dùng flash `errorMessage`; ID không tồn tại trả 404 |
| Bàn | `GET /tables` → `tables/index`; `GET /tables/new`, `GET /tables/{id}/edit` → `tables/form`; `POST /tables`, `POST /tables/{id}`, `POST /tables/{id}/activate`, `POST /tables/{id}/deactivate` | Danh sách cần đăng nhập; form và mọi POST chỉ ADMIN/MANAGER; POST cần CSRF | Tạo/sửa redirect `/tables` với `successMessage`; trùng số bàn hiển thị lỗi cạnh `tableNumber`; không cho ngừng bàn có phiên ACTIVE hoặc đặt bàn tương lai, dùng flash `errorMessage`; ID không tồn tại trả 404 |

`AdminPageController` vẫn cung cấp danh sách từ `ModuleReadService`: tìm kiếm và phân trang cho cả hai module, thêm lọc `area` cho bàn. Không chuyển phần này trong giai đoạn 1 vì thuộc giai đoạn 2 của kế hoạch. View bàn hiển thị `TABLE_SHAPE` (`ROUND`/`RECTANGULAR`) và số ghế theo `CAPACITY`; `TableStatusService` suy ra trạng thái từ `OPERATIONAL_STATUS`, phiên ACTIVE và đặt bàn hiện tại.

## Bất biến SQL và transaction

- Danh mục: `CATEGORY_NAME` được trim; mô tả rỗng thành NULL. Oracle giữ unique tên. `setActive` khóa danh mục bằng `SELECT ... FOR UPDATE`, kiểm tra món `IS_ACTIVE=1` trước khi ngừng, rồi cập nhật trong `@Transactional` của service.
- Bàn: `TABLE_NUMBER` unique; `CAPACITY`, `AREA`, `TABLE_SHAPE` được giữ nguyên khi đọc/ghi. `update` và `setStatus` khóa bàn bằng `FOR UPDATE`; `create` kiểm tra số bàn trước khi insert. Không cho ngừng khi bàn còn phiên ACTIVE hoặc đặt bàn `PENDING/CONFIRMED` chưa hết giờ. Service chỉ chấp nhận `ACTIVE` và `DISABLED` khi đổi trạng thái.
- `TableStatusService.current()` ưu tiên: bàn không ACTIVE → `Ngừng sử dụng`; có phiên ACTIVE → `Đang phục vụ`; có đặt bàn hiện tại → `Đã đặt trước`; còn lại → `Còn trống`. Khi đọc Oracle lỗi, phương thức hiện trả map rỗng.
- Các câu SQL hiện dùng tham số bind; việc di chuyển sang repository phải giữ nguyên predicate, khóa, thời điểm Oracle (`SYSTIMESTAMP`/`LOCALTIMESTAMP`) và thứ tự thao tác.

## Kết quả baseline

| Kiểm tra | Kết quả trước refactor |
|---|---|
| `.\mvnw.cmd -q test` | Đạt, exit code 0; `AdminPagesTests` có 28/28 bài đạt, gồm role, CSRF và lỗi form |
| Oracle opt-in trong mục 7 của kế hoạch (7 lớp test) | Đạt, exit code 0; 16/16 bài, không có failure/error/skip. Có CRUD danh mục/bàn, status bàn, luồng phiên, POS, thanh toán và test đồng thời |
| Ảnh Chrome sẵn có | `target/visual-qa/m12-browser/` có 66 ảnh; `target/visual-qa/table-map/` có 8 ảnh. Đây là mốc trực quan hiện có, chưa chụp lại trong giai đoạn 0 |

Các test Oracle dùng fixture tạm, rollback hoặc xóa bản ghi theo cách từng test đã định. Chỉ tiếp tục giai đoạn 1 sau khi baseline xanh; nếu một hành vi thay đổi, so với các hợp đồng trên trước khi chấp nhận refactor.
