# AMBERGRIS — Kế hoạch triển khai các module

> Hệ thống quản lý nhà hàng hải sản Long Diên Hương (Ambergris)
>
> Deadline bảo vệ Công nghệ Java: **11/12/2026**. Mục tiêu: hoàn thành luồng nghiệp vụ chính trước 09/12, dành 10/12 để kiểm thử và luyện bảo vệ.

## 1. Công nghệ và tiến độ hiện tại

- Java 21, Spring Boot, Maven, VS Code.
- Spring MVC, Thymeleaf, Bootstrap 5, JavaScript.
- Oracle 26ai, Docker, JDBC/JdbcTemplate, schema `NHHS_USER`, service `FREEPDB1`.
- Spring Security, BCrypt (cần bổ sung).
- [x] Khởi tạo project Ambergris.
- [x] Kết nối Oracle thành công.
- [x] API `/api/test-db` trả về dữ liệu.
- [ ] Hoàn thành các module nghiệp vụ bên dưới.

**Mức ưu tiên:** P0 = bắt buộc cho demo; P1 = nên có; P2 = mở rộng sau bảo vệ. Phiên bản Spring Boot thực tế cần đối chiếu `pom.xml`.

## 2. Danh sách module

### M00 — Layout chung (P0)
- [ ] Tạo Thymeleaf fragments: sidebar, header, footer.
- [ ] Tạo CSS dùng chung, thông báo thành công/thất bại, trang lỗi 403/404/500.
- [ ] Menu điều hướng và giao diện responsive cơ bản.
- [ ] Nhận diện Ambergris: xanh `#082B32`, vàng `#CBA76A`, trắng ngà `#F5F0E6`.
- Nghiệm thu: các trang dùng chung layout, không có liên kết hỏng trong phạm vi đã triển khai.

### M01 — Danh mục món ăn (P0)
- Bảng: `MENU_CATEGORIES`. Route đề xuất: `/categories`.
- [ ] Danh sách, tìm kiếm, thêm, sửa danh mục.
- [ ] Kiểm tra tên trùng, trường bắt buộc.
- [ ] Ngừng hoạt động danh mục; xử lý danh mục còn món đang bán.
- Nghiệm thu: dữ liệu thêm/sửa hiển thị đúng trên giao diện và Oracle.

### M02 — Quản lý thực đơn (P0)
- Bảng: `MENU_ITEMS`, `MENU_CATEGORIES`. Route: `/menu-items`.
- [ ] Danh sách JOIN danh mục, tìm kiếm, lọc danh mục/trạng thái.
- [ ] Thêm, sửa tên món, giá, đơn vị, mô tả, danh mục.
- [ ] Cập nhật tình trạng còn món/ngừng kinh doanh.
- [ ] Xóa vật lý món thử nghiệm chưa được tham chiếu; xóa mềm món có lịch sử.
- [ ] Validate giá, danh mục, đơn vị theo ràng buộc Oracle.
- [ ] Chụp ảnh SELECT, INSERT, UPDATE, DELETE và đối chiếu SQL cho chương 6 Oracle.
- Nghiệm thu: CRUD chạy thật; không phá khóa ngoại hoặc lịch sử hóa đơn.

### M03 — Đăng nhập và phân quyền (P0)
- Bảng: `APP_USERS`, `EMPLOYEES`. Route: `/login`, `/logout`.
- [ ] Bổ sung Spring Security; tạo UserDetailsService đọc tài khoản Oracle.
- [ ] Tạo mật khẩu BCrypt cho tài khoản demo (không dùng hash giả trong dữ liệu mẫu).
- [ ] Đăng nhập, đăng xuất, kiểm tra tài khoản hoạt động.
- [ ] Phân quyền ADMIN, MANAGER, WAITER, CASHIER ở phía server; giữ CSRF cho form POST.
- [ ] Ẩn menu không có quyền; xóa hoặc bảo vệ API test database.
- Nghiệm thu: sai mật khẩu bị từ chối, truy cập trái quyền trả 403, đăng xuất thành công.

### M04 — Quản lý bàn ăn (P0)
- Bảng: `RESTAURANT_TABLES`, `SERVICE_SESSIONS`, `SESSION_TABLES`. Route: `/tables`.
- [ ] Danh sách/sơ đồ bàn, sức chứa, khu vực, trạng thái vận hành.
- [ ] Thêm, sửa, ngừng sử dụng bàn; kiểm tra mã bàn trùng.
- [ ] Suy ra bàn đang phục vụ từ phiên hoạt động; phân biệt bàn đặt trước với bàn đang sử dụng.
- Nghiệm thu: bàn đang có phiên không thể mở thêm phiên trùng.

### M05 — Khách hàng (P0)
- Bảng: `CUSTOMERS`. Route: `/customers`.
- [ ] Danh sách, tìm theo tên/số điện thoại, thêm, sửa, ngừng hoạt động.
- [ ] Kiểm tra trùng số điện thoại/email theo ràng buộc DB.
- [ ] Chọn khách hàng khi đặt bàn; hiển thị điểm tích lũy hiện có.
- Nghiệm thu: khách mới có thể được chọn trong form đặt bàn.

### M06 — Nhân viên (P1)
- Bảng: `EMPLOYEES`, `APP_USERS`. Route: `/employees`.
- [ ] Danh sách, tìm kiếm, thêm, sửa, ngừng hoạt động.
- [ ] Quản lý tài khoản, vai trò và đặt lại mật khẩu nếu đủ thời gian.
- Nghiệm thu: không xóa nhân viên làm mất lịch sử phục vụ; tài khoản bị vô hiệu hóa không đăng nhập được.
- Phương án rút gọn: sử dụng nhân viên và tài khoản demo đã chuẩn bị cho các module P0.

### M07 — Đặt bàn (P0)
- Bảng: `RESERVATIONS`, `RESERVATION_TABLES`, `CUSTOMERS`, `RESTAURANT_TABLES`. Route: `/reservations`.
- [ ] Danh sách theo ngày/trạng thái, tạo đặt bàn, chọn khách và một hoặc nhiều bàn.
- [ ] Kiểm tra giờ đến/giờ kết thúc, sức chứa, trùng khoảng thời gian với đặt bàn còn hiệu lực.
- [ ] Xác nhận, hủy, tiếp nhận khách theo trạng thái hợp lệ trong DB.
- [ ] Ghi đặt bàn và bảng liên kết trong cùng transaction.
- Nghiệm thu: đặt bàn thành công; đặt trùng bị từ chối; có thể chuyển sang phiên phục vụ.

### M08 — Phiên phục vụ (P0)
- Bảng: `SERVICE_SESSIONS`, `SESSION_TABLES`, `RESERVATIONS`, `RESTAURANT_TABLES`. Route: `/sessions`.
- [ ] Mở phiên từ đặt bàn hoặc khách đến trực tiếp.
- [ ] Chọn bàn thực tế, số khách, nhân viên phụ trách.
- [ ] Kiểm tra bàn còn khả dụng và chống mở phiên trùng (transaction, khóa bản ghi bàn khi cần).
- [ ] Xem chi tiết phiên, các order và hóa đơn liên quan.
- [ ] Đóng phiên sau khi thanh toán đầy đủ; giải phóng bàn.
- Nghiệm thu: mở phiên làm bàn hiển thị đang phục vụ; đóng phiên làm bàn khả dụng trở lại.

### M09 — Gọi món (P0)
- Bảng: `ORDERS`, `ORDER_ITEMS`, `MENU_ITEMS`, `SERVICE_SESSIONS`. Route: `/sessions/{id}/orders`.
- [ ] Chọn món còn bán, nhập số lượng (hỗ trợ kg thập phân), ghi chú.
- [ ] Tạo order và chi tiết order trong một transaction; cho phép gọi thêm nhiều lần.
- [ ] Lưu snapshot tên món, đơn giá, đơn vị từ DB tại thời điểm gọi.
- [ ] Cập nhật trạng thái chế biến/phục vụ/hủy theo ràng buộc DB.
- [ ] Tính tiền bằng BigDecimal; không tin giá gửi từ trình duyệt.
- [ ] Không cho gọi món vào phiên đã đóng hoặc hóa đơn đã chốt.
- Nghiệm thu: đổi giá thực đơn không làm đổi giá món đã gọi; lỗi chi tiết order rollback cả order.

### M10 — Hóa đơn và thanh toán (P0)
- Bảng: `BILLS`, `PAYMENTS`, `ORDERS`, `ORDER_ITEMS`, `SERVICE_SESSIONS`. Route: `/bills`.
- [ ] Lập tối đa một hóa đơn cho mỗi phiên; tổng hợp các món hợp lệ, loại món hủy.
- [ ] Tính tạm tính, giảm giá, thuế/phí (nếu áp dụng), tổng tiền bằng BigDecimal.
- [ ] Ghi nhận tiền mặt/chuyển khoản theo phương thức DB cho phép; hỗ trợ nhiều lần thanh toán nếu đủ thời gian.
- [ ] Kiểm tra số tiền dương, số tiền còn thiếu, ngăn thanh toán trùng/vượt mức.
- [ ] Transaction cập nhật payment, bill và đóng phiên khi đã trả đủ; khóa hóa đơn để tránh xử lý đồng thời.
- [ ] Hiển thị chi tiết hóa đơn và trang in cơ bản.
- Nghiệm thu: thanh toán thành công, trạng thái hóa đơn chính xác, bàn được giải phóng; lỗi giữa chừng rollback.

### M11 — Dashboard và thống kê (P1)
- Route: `/dashboard`, `/reports`.
- [ ] Tổng doanh thu từ thanh toán thành công theo ngày/khoảng thời gian.
- [ ] Số bàn đang phục vụ, số đặt bàn, số hóa đơn, số món đang bán.
- [ ] Biểu đồ doanh thu theo ngày (Chart.js), món bán chạy nếu còn thời gian.
- Nghiệm thu: số liệu đối chiếu được bằng SQL, không cộng trùng do JOIN nhiều bảng.

### M12 — Kiểm thử, tài liệu và bàn giao (P0)
- [ ] Kiểm thử CRUD, phân quyền, dữ liệu không hợp lệ, đặt bàn trùng, gọi món và thanh toán.
- [ ] Kiểm thử rollback và bảo toàn giá lịch sử.
- [ ] Chuẩn bị tài khoản demo, dữ liệu demo, README hướng dẫn chạy và cấu hình DB_PASSWORD.
- [ ] Backup database; kiểm tra chạy lại ứng dụng từ đầu; commit GitHub.
- [ ] Hoàn thành chương 6 Oracle, báo cáo Java, slide và video demo dự phòng.
- [ ] Luyện giải thích MVC, DI, OOP, JdbcTemplate, PreparedStatement, BCrypt, Transaction, BigDecimal.

## 3. Kiến trúc và quy ước chung

```text
src/main/java/com/ambergris/
  config/       # Security, cấu hình
  controller/   # HTTP request, Model, redirect
  service/      # Nghiệp vụ, @Transactional
  repository/   # SQL tham số hóa, JdbcTemplate, RowMapper
  model/        # Đối tượng dữ liệu
  dto/          # Form, validation
  exception/    # Xử lý lỗi
src/main/resources/
  templates/    # Thymeleaf theo module
  static/       # CSS, JS, ảnh
```

Mỗi module thực hiện theo thứ tự: kiểm tra DDL → Model/DTO → Repository → Service → Controller → View → kiểm thử → commit.

- Không thay đổi schema tùy tiện; kiểm tra CHECK, FK, UNIQUE, kiểu dữ liệu và identity trước khi viết SQL.
- Không nối dữ liệu người dùng vào SQL; dùng tham số `?`.
- Không lưu mật khẩu, file dump hoặc thông tin bí mật lên GitHub.
- Dùng POST cho thao tác thay đổi dữ liệu; kiểm tra quyền và validate phía server.
- Trạng thái, route và quy tắc nghiệp vụ ở đây là kế hoạch đề xuất, cần đối chiếu DDL thực tế trước khi triển khai.

## 4. Lịch thực hiện 05–11/12/2026

| Ngày | Mục tiêu | Kết quả cần đạt |
|---|---|---|
| 05/12 | M00, M01, M02 | Layout và CRUD thực đơn; ảnh chương 6 Oracle |
| 06/12 | M03, M04, M05 | Đăng nhập, phân quyền, bàn, khách hàng |
| 07/12 | M07, M08 | Đặt bàn và mở phiên phục vụ |
| 08/12 | M09, M10 | Gọi món, lập hóa đơn, thanh toán, đóng phiên |
| 09/12 | M12; M06, M11 nếu đủ thời gian | Kiểm thử, báo cáo, dashboard cơ bản |
| 10/12 | M12 | Chốt code, slide, luyện demo, backup |
| 11/12 | Bảo vệ | Không thêm tính năng mới |

Nếu chậm tiến độ: bỏ biểu đồ nâng cao, quản lý tài khoản qua giao diện, CRUD nhân viên đầy đủ, xuất PDF và các tính năng P2. Ưu tiên luồng phục vụ và thanh toán chạy ổn định.

## 5. Kịch bản demo bảo vệ

- [ ] Đăng nhập quản lý, thêm/sửa một món và đối chiếu Oracle.
- [ ] Đăng nhập nhân viên phục vụ, tạo đặt bàn hoặc tiếp nhận khách trực tiếp.
- [ ] Mở phiên, gọi món theo kg và theo suất, gọi thêm món.
- [ ] Đăng nhập thu ngân, lập hóa đơn, ghi nhận thanh toán.
- [ ] Kiểm tra hóa đơn đã thanh toán, phiên đã đóng, bàn được giải phóng.
- [ ] Minh họa một lỗi validation hoặc phân quyền và một trường hợp rollback đã kiểm thử.

## 6. Ngoài phạm vi trước bảo vệ (P2)

Website đặt bàn công khai, quản lý kho/nhà cung cấp, tích hợp cổng thanh toán, triển khai cloud, xuất Excel/PDF nâng cao, loyalty tự động, thông báo realtime.

## 7. Definition of Done

Một module chỉ được đánh dấu hoàn thành khi biên dịch được, chạy với Oracle thật, kiểm tra trường hợp hợp lệ và không hợp lệ, không làm hỏng dữ liệu, có giao diện sử dụng được, có commit và ảnh minh họa nếu cần cho báo cáo.

**Bước tiếp theo:** M00 → M01 → M02. Kế hoạch chưa phải mã nguồn đã triển khai; chỉ ba mục khởi tạo/kết nối/API được đánh dấu hoàn thành theo xác nhận hiện tại.
