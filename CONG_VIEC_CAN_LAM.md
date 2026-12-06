# Công việc cần làm — Ambergris

**Cập nhật:** 06/12/2026. **Mục tiêu:** hoàn thành luồng demo chính trước 09/12; bảo vệ ngày 11/12/2026.

Tài liệu này đối chiếu [kế hoạch module](AMBERGRIS_MODULES.md), [kế hoạch giao diện Stitch](IMPLEMENTATION_PLAN.md), [tiến độ](IMPLEMENTATION_PROGRESS.md), [tích hợp backend](API_INTEGRATION.md) với controller, service, DTO và template hiện có. Dấu `[x]` nghĩa là đã thấy mã nguồn tương ứng; chưa thay cho nghiệm thu trên Oracle và trình duyệt.

## Hiện trạng đã có

| Module | Phần đã có | Phần còn thiếu chính |
|---|---|---|
| M00 | Sidebar, header, footer, CSS chung, trang lỗi, responsive cơ bản | Kiểm tra trực quan và điều hướng mọi trang theo Stitch |
| M01 | Danh sách/tìm kiếm, form thêm/sửa, kích hoạt/ngừng danh mục | Xác nhận tên trùng theo ràng buộc Oracle và nghiệm thu dữ liệu thật |
| M02 | Form thêm/sửa món, giá, đơn vị, trạng thái còn bán và kích hoạt | Danh sách JOIN tên danh mục, lọc danh mục/trạng thái, quy tắc xóa vật lý món thử nghiệm nếu thực sự cần |
| M03 | Spring Security, BCrypt, CSRF, đăng nhập/đăng xuất, vai trò | Chuẩn bị tài khoản demo có hash BCrypt; quy trình cấp tài khoản/đăng ký an toàn chưa có |
| M04 | Sơ đồ bàn và trạng thái suy ra từ dữ liệu Oracle | Thêm/sửa/ngừng bàn; ngăn mở phiên trùng phải kiểm tra cùng M08 |
| M05 | Danh sách, tìm kiếm, thêm/sửa/kích hoạt/ngừng khách; kiểm tra liên hệ trùng | Hiển thị điểm tích lũy nếu schema có dữ liệu; nghiệm thu chọn khách mới khi đặt bàn |
| M07 | Tạo/sửa/xác nhận/hủy đặt bàn, chọn nhiều bàn, kiểm tra sức chứa và trùng giờ trong transaction; nhận khách từ đặt bàn đã xác nhận | Lọc theo ngày/trạng thái; nghiệm thu trực quan và bằng tài khoản demo |
| M08 | Mở phiên vãng lai/đặt bàn, khóa và kiểm tra bàn, trang chi tiết, đóng phiên khi hóa đơn đã trả đủ | Nghiệm thu trực quan và toàn luồng người dùng với M09/M10 trên ứng dụng thật |
| M09 | POS theo phiên, tìm món/loại món, gửi nhiều đợt, snapshot giá Oracle, trạng thái món và hủy lượt | Nghiệm thu thao tác thật bằng tài khoản demo sau khi đặt lại BCrypt |
| M10 | Danh sách, lập hóa đơn, thu nhiều đợt, in, tự đóng phiên khi thu đủ | Nghiệm thu thao tác thật bằng tài khoản CASHIER/MANAGER |
| M11 | Dashboard, báo cáo Oracle và Chart.js | Đối chiếu SQL, quyền xem chỉ số và giao diện Stitch trong trình duyệt |
| M12 | Test MVC/bảo mật và một số test tích hợp Oracle có điều kiện | Test xuyên suốt phiên → order → payment; tài liệu/bằng chứng demo và backup |

## P0 — Làm theo đúng thứ tự phụ thuộc

### 1. Chuẩn bị dữ liệu và bảo mật cho demo

- [x] Đối chiếu DDL Oracle thực tế cho `SERVICE_SESSIONS`, `SESSION_TABLES`, `ORDERS`, `ORDER_ITEMS`, `BILLS`, `PAYMENTS`: cột bắt buộc, CHECK, FK, UNIQUE, identity, trạng thái và phương thức thanh toán. Kết quả ở [ORACLE_SCHEMA_AUDIT.md](ORACLE_SCHEMA_AUDIT.md); không sửa schema.
- [ ] Hoàn tất tài khoản demo: audit đọc lại 06/12 xác nhận `admin01`, `waiter01`, `cashier01` có hash đúng dạng BCrypt và nhân viên liên kết hoạt động; `manager01` (và `waiter02` nếu dùng) còn cần chạy `reset-account-password.ps1`. Sau đó thử đăng nhập thật; không ghi mật khẩu vào repository/chat.
- [x] Kiểm tra quyền server cho các route ghi dự kiến và CSRF cho POST. `/api/test-db` chỉ tồn tại khi bật Spring profile `demo`, vẫn giới hạn ADMIN/MANAGER; mặc định không có endpoint chẩn đoán. Các route `/api/**` khác bị từ chối.

### 2. M07 + M08 — Nhận khách và phiên phục vụ

**Cập nhật 06/12/2026:** Đã triển khai luồng nhận khách, mở phiên vãng lai, khóa/kiểm tra bàn, trang chi tiết và đóng phiên có kiểm tra hóa đơn cùng payment; test MVC, Oracle và hai yêu cầu đồng thời đã chạy thành công. Đã xem ảnh Thymeleaf trong Chrome: danh sách ở 1280/768/390 px, form và chi tiết ở 1280/390 px; phát hiện và sửa giá trị giờ bị trống cùng trạng thái rỗng hiển thị sai. Ảnh ở `target/visual-qa/`. Các ô vẫn để mở theo quy tắc nghiệm thu cuối tài liệu vì chưa thử đăng nhập và thao tác người dùng trên ứng dụng Oracle bằng tài khoản demo sau khi đặt lại BCrypt.

- [ ] Bổ sung thao tác tiếp nhận một đặt bàn ở trạng thái hợp lệ và chuyển sang phiên phục vụ.
- [ ] Tạo DTO, service, controller và view để mở phiên cho khách vãng lai; chọn bàn thực tế, số khách, nhân viên phụ trách.
- [ ] Khóa/kiểm tra bàn trong transaction để chặn hai phiên ACTIVE cùng sử dụng một bàn; kiểm tra sức chứa và bàn ngừng hoạt động.
- [ ] Trang chi tiết phiên hiển thị bàn, khách, order, hóa đơn, trạng thái và thao tác phù hợp vai trò.
- [ ] Chỉ cho đóng phiên sau khi hóa đơn đã được trả đủ; cập nhật trạng thái để bàn khả dụng trở lại.
- [ ] Test nhận khách, bàn bị chiếm, hai yêu cầu đồng thời, trạng thái sai và rollback.

### 3. M09 — Gọi món POS

**Cập nhật 06/12/2026:** Đã triển khai POS theo hai màn hình Stitch desktop/mobile. Bài kiểm tra Oracle đã ghi và dọn dữ liệu tạm, xác nhận giá snapshot, kg thập phân, nhiều lượt, trạng thái, hủy, món ngừng bán, phiên đóng/hóa đơn đã chốt và rollback. Ảnh Thymeleaf preview trong Chrome ở 1280/768/390 px cùng thao tác thêm món nằm trong `target/visual-qa/`. Chưa nghiệm thu đăng nhập và thao tác thật bằng các tài khoản demo.

- [x] Tạo trang POS theo phiên ở `/sessions/{id}/orders` bằng dữ liệu món còn bán từ Oracle; có tìm kiếm và chọn loại món.
- [x] Nhập số lượng theo suất hoặc kg thập phân, ghi chú và gọi thêm nhiều lần.
- [x] Trong một transaction, ghi `ORDERS` và `ORDER_ITEMS`; lấy tên/giá/đơn vị từ DB để lưu snapshot, không nhận giá từ trình duyệt.
- [x] Tính bằng `BigDecimal`; ngăn gọi món khi phiên đã đóng hoặc hóa đơn đã chốt.
- [x] Thực hiện trạng thái món/order theo CHECK của DB; chỉ cho hủy khi trạng thái cho phép.
- [x] Test giá snapshot khi giá thực đơn đổi, số lượng không hợp lệ, order bị lỗi chi tiết và rollback toàn bộ.
- [ ] Nghiệm thu thao tác POS trên ứng dụng chạy thật bằng tài khoản demo đã đặt lại BCrypt; kiểm tra vai trò WAITER/MANAGER/KITCHEN và responsive trong phiên thực.

### 4. M10 — Hóa đơn, thanh toán và đóng phiên

**Cập nhật 06/12/2026:** Đã triển khai theo hai màn hình Stitch hóa đơn desktop/mobile. Bài Oracle ghi dữ liệu tạm rồi dọn sạch, kiểm tra lập một hóa đơn, bỏ món hủy, số tiền nhập sai/trùng/vượt mức, thu một phần/đủ, hai yêu cầu thu đủ đồng thời và rollback khi đóng phiên đặt bàn thất bại. Đã xem ảnh Thymeleaf trong Chrome ở 1280/390 px tại `target/visual-qa/`. Thuế, phí và giảm giá nhập thành số tiền; không dùng tỷ lệ mẫu trong Stitch làm quy tắc nghiệp vụ.

- [x] Lập tối đa một hóa đơn cho mỗi phiên; tổng hợp order hợp lệ và bỏ món hủy. Kiểm tra discount, thuế/phí theo schema; nhập số tiền theo quyết định thu ngân vì chưa có chính sách tỷ lệ được xác nhận.
- [x] Tạo trang chi tiết/in hóa đơn; hiển thị tạm tính, giảm giá, tổng phải trả, đã thu và còn thiếu.
- [x] Ghi payment tiền mặt/chuyển khoản theo các giá trị DB cho phép; từ chối số tiền không dương, quá số còn lại và giao dịch lặp.
- [x] Khóa hóa đơn khi thu tiền; cập nhật payment, bill và đóng phiên trong transaction khi đã trả đủ.
- [x] Test thanh toán đủ/thiếu/trùng, hai yêu cầu đồng thời, lỗi giữa transaction, trạng thái hóa đơn và bàn được giải phóng.
- [ ] Nghiệm thu trình duyệt trên ứng dụng Oracle bằng tài khoản CASHIER/MANAGER; kiểm tra thao tác in thực tế và luồng người dùng đầy đủ.

### 5. Hoàn thiện các màn hình P0 đã có backend

  - [x] M01: kiểm tra phản hồi tên danh mục trùng, trường bắt buộc và trường hợp danh mục còn món đang bán trên Oracle thật.
  - [x] M02: thay danh sách cột chung bằng dữ liệu JOIN danh mục phù hợp màn hình Stitch; thêm lọc danh mục/trạng thái. Kiểm tra xóa mềm món có lịch sử; chỉ xét xóa vật lý món thử nghiệm khi FK cho phép. Giao diện dùng xóa mềm; lịch sử `ORDER_ITEMS` được giữ nguyên.
  - [x] M04: thêm/sửa/ngừng bàn, kiểm tra mã bàn trùng và không ngừng bàn đang có phiên theo quy tắc DB. Đồng thời chặn ngừng khi còn lịch đặt sắp tới. Sơ đồ bàn hiển thị đúng số ghế theo sức chứa, lọc khu vực và vẽ bàn tròn/chữ nhật theo `TABLE_SHAPE` trong Oracle.
  - [x] M05: xác nhận khách mới chọn được trong form đặt bàn; hiển thị điểm hiện có nếu schema hỗ trợ.
  - [x] M07: lọc lịch theo ngày/trạng thái và hiển thị xung đột rõ ràng trên form.

### 6. M00 + M12 — Nghiệm thu và bàn giao

- [x] Chụp các trang quản trị có backend bằng Chrome ở 1280, 768 và 390 px; kiểm tra không tràn ngang ở các trang danh sách chính. Ảnh ở `target/visual-qa/m12-browser/`.
- [ ] Đối chiếu thủ công từng ảnh với HTML Stitch tương ứng. Stitch MCP trả HTML cho 22 màn hình nhưng không trả screenshot riêng; chưa thể xác nhận sai lệch từng pixel. Trang chủ công khai thuộc P2.
- [ ] Kiểm tra hết mọi trạng thái loading, rỗng, lỗi, thông báo thành công/thất bại, form validation, bàn phím, focus và nút xác nhận. Chrome flow đã kiểm tra form bắt buộc, Tab tới control, các thông báo thành công và thao tác ghi chính; các trạng thái lỗi/empty hiếm vẫn cần diễn tập riêng. Không hiện thao tác ghi khi chưa có backend.
- [x] Chạy `mvnw.cmd test` sau từng giai đoạn; chạy bộ Oracle integration với cấu hình được README hướng dẫn. Các test Oracle có điều kiện được bỏ qua khi chạy test mặc định.
- [x] Chạy kịch bản end-to-end trong Chrome với Spring Boot và Oracle thật: đăng nhập → đặt/nhận khách → phiên → gọi món kg/suất → hóa đơn → thanh toán → bàn trống. `M12BrowserOracleTests` tạo và dọn dữ liệu tạm.
- [x] Đối chiếu doanh thu dashboard/báo cáo với SQL trực tiếp, gồm giao dịch thử 6.090.000 đ; lưu bằng chứng SELECT/INSERT/UPDATE/DELETE ở `target/acceptance/`.
- [x] Tạo Data Pump dump schema Oracle, chép ra `F:\laragon\backups\ambergris\2026-12-06`, so SHA-256 và đọc thử metadata bằng `impdp SQLFILE`. Chưa thử restore vào PDB riêng.
- [x] Thử khởi động server mới và truy cập qua Chrome; cập nhật README, báo cáo nghiệm thu và kịch bản demo. PowerPoint 8 slide và video tóm tắt MP4 được lưu ở `F:\laragon\backups\ambergris\2026-12-06\handover`.
- [ ] Hoàn tất tài khoản demo: `manager01` chưa có BCrypt hợp lệ; `waiter02` cũng cần reset nếu dùng. Người giữ mật khẩu chạy `reset-account-password.ps1` tương tác và thử đăng nhập các vai trò.
- [ ] Quay video thao tác thật và diễn tập với người thuyết trình; kiểm tra in trên máy in sẽ dùng. Video slide tóm tắt, nếu tạo, không thay cho video thao tác.
- [ ] Thử khôi phục dump trong Oracle/PDB cô lập để xác nhận khả năng phục hồi dữ liệu.

## P1 — Sau khi luồng P0 ổn định

**Cập nhật 06/12/2026:** Mã nguồn P1 đã có CRUD/ngừng nhân viên, quản lý tài khoản chỉ ADMIN, liên kết mời/kích hoạt/đặt lại mật khẩu một lần, báo cáo ngày/phương thức/khu vực và các fragment đang dùng. Test MVC/CSRF, `P1OracleIntegrationTests` và render dữ liệu Oracle thật bằng `P1OraclePageTests` đã đạt; ảnh Thymeleaf trong Chrome ở 1280/390 px nằm trong `target/visual-qa/`. Các ô dưới đây chờ nghiệm thu thao tác trực tiếp trên ứng dụng bằng tài khoản demo, kiểm tra liên kết mời qua kênh nội bộ và đối chiếu trực quan cuối với Stitch (Stitch không trả screenshot riêng cho từng màn hình). `LoadingSkeleton` giữ ở mức CSS vì các trang hiện render đồng bộ, chưa có màn hình dùng skeleton.

- [ ] M06: thêm/sửa/ngừng nhân viên; quản lý tài khoản, vai trò, khóa tài khoản và đặt lại mật khẩu qua quy trình an toàn.
- [ ] M03: thiết kế và triển khai quy trình mời/kích hoạt nhân viên trước khi bật nút gửi trên trang `/register`; hiện trang này chỉ là bản xem trước.
- [ ] M11: hoàn thiện báo cáo, bộ lọc và biểu đồ còn thiếu; đối chiếu số liệu với SQL và phân quyền xem doanh thu.
- [ ] Hoàn thiện thành phần Thymeleaf dùng chung còn đang chỉ có style hoặc fragment mẫu: filter bar, status badge, pagination, loading skeleton, error state, chart card và form controls. Chỉ thêm khi có màn hình dùng thực tế.

## P2 — Sau bảo vệ

- [ ] Trang chủ công khai desktop/mobile và biểu mẫu đặt chỗ trên Stitch; cần quy trình public booking backend trước khi cho gửi form.
- [ ] Kho/nhà cung cấp, cổng thanh toán, loyalty tự động, thông báo realtime, xuất Excel/PDF nâng cao và triển khai cloud.

## Quy tắc cập nhật checklist

Chỉ đánh dấu `[x]` khi chức năng chạy với Oracle thật, có kiểm tra dữ liệu hợp lệ và không hợp lệ, giữ đúng quyền/CSRF, không phá lịch sử, giao diện dùng được trên thiết bị mục tiêu và có test hoặc bằng chứng phù hợp. `AMBERGRIS_MODULES.md` là kế hoạch gốc nên các ô trống trong đó không phản ánh đầy đủ phần đã có; dùng file này để theo dõi công việc còn lại.
