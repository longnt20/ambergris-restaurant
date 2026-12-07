# Ambergris — hệ thống quản lý nhà hàng hải sản

Ứng dụng nội bộ chạy trên Java 21, Spring Boot 4.0.10, Spring MVC, Thymeleaf, Spring JDBC và Oracle 26ai. Giao diện dùng tiếng Việt và tông màu thương hiệu Ambergris. Mã nguồn hiện nằm trong package com.ambergris.ambergris.

## Chạy dự án

1. Khởi động Oracle với schema NHHS_USER.
2. Cấu hình URL và username trong src/main/resources/application.properties. Thuộc tính password dùng biến môi trường DB_PASSWORD; không đưa mật khẩu vào tài liệu hoặc commit công khai.
3. Với schema tạo trước ngày 06/12/2026, chạy `.\scripts\apply-table-shape.ps1` một lần để thêm `RESTAURANT_TABLES.TABLE_SHAPE`. Script dùng `DB_PASSWORD`, chỉ thêm cột/constraint khi còn thiếu và kiểm tra kết quả. Nếu URL hoặc username khác mặc định, đặt thêm `DB_URL` và `DB_USER` trong môi trường.
4. Chạy `.\scripts\apply-reservation-turnover.ps1` để thêm `RESTAURANT_TABLES.TURNOVER_STATUS` và `SERVICE_SESSIONS.EXPECTED_END_TIME` cho schema cũ. Script dùng `DB_PASSWORD`, chỉ thêm phần còn thiếu và kiểm tra kết quả.
5. Chạy `.\scripts\apply-menu-item-image.ps1` để thêm `MENU_ITEMS.IMAGE_URL` nếu chưa có. Cột ảnh không bắt buộc nên dữ liệu món hiện tại giữ nguyên. Script có thể chạy lại và sẽ kiểm tra định nghĩa cột. Ảnh tải từ form được lưu ở `uploads/menu` (hoặc thư mục `AMBERGRIS_MENU_IMAGE_DIR`); sao lưu thư mục này cùng Oracle khi chuyển máy.
6. Trên Windows, chạy .\run-local.ps1. Script lấy DB_PASSWORD đã lưu ở phạm vi User, nạp vào tiến trình hiện tại rồi khởi động Spring Boot. Nếu chạy Maven trong terminal đã mở trước khi đặt biến, cần nạp biến này vào phiên terminal hoặc mở terminal mới.
7. Mở http://localhost:8080/login và dùng tài khoản APP_USERS có mật khẩu BCrypt, nhân viên liên kết đang hoạt động và vai trò hợp lệ.

Để liên kết mời/kích hoạt tài khoản còn hiệu lực sau khi khởi động lại ứng dụng, đặt `AMBERGRIS_INVITE_SECRET` trong biến môi trường thành chuỗi bí mật ổn định tối thiểu 32 byte. Không lưu giá trị này vào repository. Nếu không đặt, ứng dụng tự tạo khóa ngẫu nhiên khi khởi động; liên kết đã cấp sẽ hết hiệu lực sau lần khởi động lại.

## Đặt lại mật khẩu đăng nhập lần đầu

Audit ngày 06/12/2026 xác nhận `admin01`, `waiter01`, `cashier01` có hash BCrypt đúng dạng; `manager01` (và `waiter02` nếu dùng) cần đặt lại trước demo. Trên máy quản trị đã cấu hình DB_PASSWORD, chạy .\reset-account-password.ps1 cho từng tài khoản cần dùng. Nhập mật khẩu mới dài 12–128 ký tự hai lần theo lời nhắc. Mật khẩu được nhập ở chế độ ẩn và chỉ hash BCrypt được lưu vào APP_USERS. Sau khi lệnh hoàn tất, chạy .\run-local.ps1 rồi đăng nhập bằng tài khoản và mật khẩu mới.

Lệnh này chỉ cập nhật tài khoản được chọn khi người quản trị chủ động chạy script. Với tài khoản nhân viên đã cấp, ADMIN còn có thể dùng trang `/users` để tạo liên kết đặt lại mật khẩu một lần; liên kết cũ và phiên đăng nhập cũ sẽ mất hiệu lực. Các bài kiểm tra tích hợp dùng transaction rollback và không thay đổi mật khẩu tài khoản thật.

## Chức năng đã triển khai

- Trang đăng nhập bằng Spring Security, BCrypt, CSRF và kiểm tra vai trò từ APP_USERS cùng trạng thái EMPLOYEES. ADMIN cấp tài khoản cho nhân viên đang hoạt động trên `/users`, sao chép liên kết mời riêng; nhân viên mở `/register?invite=...` để đặt mật khẩu. Liên kết có chữ ký HMAC, hết hạn sau 24 giờ, dùng một lần; không có tự đăng ký công khai.
- API chẩn đoán `/api/test-db` mặc định tắt; chỉ bật khi chủ động chạy ứng dụng với Spring profile `demo` và đăng nhập bằng ADMIN/MANAGER. Không bật profile này khi bàn giao.
- Dashboard và các trang phân hệ đọc dữ liệu Oracle, tìm kiếm, phân trang. ADMIN và MANAGER xem lương nhân viên cùng báo cáo doanh thu; chỉ ADMIN xem tài khoản, vai trò và liên kết mời. CASHIER xem hóa đơn và số tiền nhà hàng đã thu trong ngày trên dashboard; báo cáo doanh thu đầy đủ vẫn chỉ dành cho ADMIN/MANAGER. WAITER xem công việc hôm nay; KITCHEN vào thẳng màn hình bếp từ /dashboard.
- Danh mục món, món ăn và khách hàng: thêm, sửa, kích hoạt, ngừng hoạt động với xác thực dữ liệu và ràng buộc quyền tại backend. Form món ăn nhận tệp JPG, PNG hoặc WebP tối đa 5 MB; tệp được lưu trong thư mục không đưa vào Git, đường dẫn nằm trong Oracle và ảnh chỉ được phục vụ cho người đã đăng nhập. Có thể thay hoặc xóa ảnh khi sửa món.
- Đặt bàn: thêm, sửa, xác nhận, hủy; chọn nhiều bàn, kiểm tra sức chứa và khoảng thời gian trùng trong transaction. Mặc định chừa 20 phút dọn bàn giữa hai lượt cùng bàn (`ambergris.reservation.turnover-minutes`). Phiên đang phục vụ chặn khung giờ dự kiến trùng nhưng vẫn cho đặt lịch tương lai sau khi dự kiến kết thúc và dọn xong. Giờ kết thúc là dự kiến; nếu khách ở lâu, nhân viên cần chuyển bàn cho lượt sau hoặc liên hệ khách.
- Sơ đồ bàn phân biệt bàn trống, đang phục vụ, đang dọn, có đặt chỗ hiện tại và bàn ngừng sử dụng theo dữ liệu Oracle. Khi bàn đang phục vụ và có lịch kế tiếp trong một giờ, sơ đồ cảnh báo nhân viên. Bàn tròn và bàn chữ nhật được vẽ theo `TABLE_SHAPE`, với đúng số ghế theo sức chứa; form thêm/sửa bàn cho chọn kiểu dáng. Lọc khu vực từ dữ liệu Oracle bằng select trên desktop và lựa chọn nhanh trên mobile, kết hợp tìm số bàn và phân trang. Có thể mở biểu mẫu đặt bàn từ thẻ bàn.
- Phiên phục vụ: nhận khách vãng lai hoặc từ đặt bàn đã xác nhận, khóa bàn để tránh chiếm trùng, xem chi tiết. Chỉ xác nhận khách rời sau khi hóa đơn đã thanh toán đủ; bàn chuyển sang `CLEANING` và chỉ đón khách mới sau khi nhân viên xác nhận đã dọn xong trên sơ đồ bàn.
- Gọi món POS theo phiên: lọc thực đơn còn bán, nhập số lượng theo suất hoặc kg, ghi chú và gửi nhiều đợt. Server lấy giá/tên/đơn vị trực tiếp từ Oracle, lưu snapshot trong transaction, kiểm soát trạng thái món và hủy lượt chưa chế biến.
- Màn hình bếp `/kitchen`: ADMIN/MANAGER/KITCHEN xem món theo ba cột Chờ chế biến, Đang chế biến, Sẵn sàng phục vụ; bắt đầu làm và báo hoàn thành theo đúng trạng thái Oracle. Bảng và lịch sử món trên POS tự cập nhật 15 giây một lần. POS hiển thị tên món, bàn, giờ gửi và số phút chờ trên từng món chưa phục vụ. Thời gian chờ tính từ `ORDERS.ORDER_TIME`; schema hiện chưa lưu thời điểm hoàn thành từng món nên không hiển thị thời lượng đã kết thúc.
- Hóa đơn: lập một hóa đơn cho phiên sau khi các món chưa hủy đã phục vụ, nhập số tiền giảm giá/thuế/phí, xem chi tiết và in. Thu ngân có thể ghi nhiều khoản tiền mặt hoặc chuyển khoản; thanh toán đủ không tự giải phóng bàn vì khách có thể còn ngồi. Không tự áp dụng tỷ lệ thuế/giảm giá từ mẫu thiết kế Stitch.
- Nhân viên: tìm kiếm/lọc/phân trang, thêm/sửa, ngừng và kích hoạt lại. Ngừng nhân viên sẽ khóa tài khoản liên kết; không thể ngừng nhân viên đang phụ trách phiên phục vụ hoặc quản trị viên duy nhất. Tài khoản: cấp mời, đổi vai trò, khóa và cấp lại liên kết đặt mật khẩu. Các thay đổi vai trò/trạng thái/mật khẩu làm mất hiệu lực phiên đang đăng nhập.
- Báo cáo theo khoảng ngày: doanh thu từ các khoản thanh toán SUCCESS, số hóa đơn duy nhất, số giao dịch, trung bình đã thu trên mỗi hóa đơn, món gọi theo giá trị trước giảm giá, biểu đồ theo ngày/phương thức và thống kê sử dụng bàn theo khu vực. Truy vấn doanh thu đã đối chiếu với SQL trực tiếp trên Oracle. Chart.js và Bootstrap 5 được lưu cục bộ cùng giấy phép.
- Giao diện responsive có sidebar, header, biểu mẫu, thông báo, trạng thái rỗng và trang lỗi. Bộ chọn ngày giờ đặt bàn/phiên phục vụ dùng Flatpickr 4.6.13 tiếng Việt với giờ 24h; giá trị gửi backend vẫn ở định dạng ISO. Flatpickr và Bootstrap Icons được lưu cục bộ cùng giấy phép. Hình trang đăng nhập là minh họa được tạo riêng cho dự án.
- Thông báo sau thao tác dùng Bootstrap Toast chung cho các trang vận hành: thành công tự ẩn sau 5,5 giây, lỗi giữ đến khi đóng. Lỗi nhập liệu vẫn xuất hiện cạnh biểu mẫu; liên kết mời tài khoản vẫn hiện cố định để sao chép an toàn. Không cần cài thêm thư viện.

## Nghiệm thu M00 + M12

Chrome đã chạy trọn luồng đăng nhập → đặt bàn → nhận khách → phiên → gọi món kg/suất → hóa đơn → thanh toán → bàn trống trên Spring Boot mới khởi động và Oracle thật. Ảnh 1280/768/390 px ở `target/visual-qa/m12-browser/`; SQL/CRUD tại `target/acceptance/`. Đọc [M12_NGHIEM_THU_BAN_GIAO.md](M12_NGHIEM_THU_BAN_GIAO.md) để xem kết quả, giới hạn kiểm tra và vị trí backup; [M12_KICH_BAN_DEMO.md](M12_KICH_BAN_DEMO.md) để trình bày. Các file trong `target/` không commit.

Quy trình trả bàn đã được cập nhật ngày 07/12/2026: thanh toán → xác nhận khách rời → dọn bàn → xác nhận sẵn sàng. Kết quả Chrome nêu trên là bằng chứng của luồng trước cập nhật; kịch bản browser hiện kiểm tra thêm hai thao tác xác nhận. Lịch tương lai vẫn cần nhân viên theo dõi và xử lý thủ công nếu khách ở quá giờ dự kiến.

Kết nối JDBC cần `DB_PASSWORD` trong process. Nếu gặp ORA-01017 ở IDE hoặc terminal cũ, nạp biến môi trường và khởi động lại. Backend chỉ chấp nhận BCrypt; audit ngày 06/12/2026 cho thấy `manager01` chưa đạt, `waiter02` cũng cần reset nếu dùng. Hãy chạy `reset-account-password.ps1` tương tác rồi thử đăng nhập thực tế; không ghi mật khẩu vào chat/repository. Thay đổi schema cho kiểu dáng bàn nằm trong `database/2026-12-06-table-shape.sql`; các bản sao schema cũ cần áp dụng migration trước khi chạy mã mới. Việc gửi liên kết mời hiện do ADMIN sao chép qua kênh nội bộ; chưa có cổng email.

## Kiểm tra

Chạy .\mvnw.cmd test cho bộ kiểm tra không phụ thuộc Oracle. Bộ kiểm tra gồm render trang, phân quyền, CSRF và cấu hình xác thực.

Để chạy tích hợp Oracle trong terminal hiện tại, trước hết nạp biến User bằng $env:DB_PASSWORD = [Environment]::GetEnvironmentVariable('DB_PASSWORD', 'User'), sau đó chạy .\mvnw.cmd '-Dtest=OracleIntegrationTests,SessionConcurrencyOracleTests,OrderOracleIntegrationTests,BillOracleIntegrationTests,P1OracleIntegrationTests,P1OraclePageTests' '-Dambergris.oracle.it=true' test. Các bài kiểm tra ghi trong `OracleIntegrationTests` và `P1OracleIntegrationTests` chạy trong transaction và được rollback; `P1OraclePageTests` render các trang P1 bằng dữ liệu thật. Bài kiểm tra đồng thời, POS và thanh toán tạo dữ liệu tạm rồi xóa đúng các bản ghi đó. Oracle vẫn có thể tăng bộ đếm identity. Bài kiểm tra đăng nhập dùng hash BCrypt tạm và được rollback.

Riêng nghiệm thu M12, chạy `M12WebFlowOracleTests,M12OracleEvidenceTests` với `-Dambergris.oracle.it=true`; chạy `M12BrowserOracleTests` với `-Dambergris.browser.it=true` khi có Chrome và Node.js. Browser test tạo tài khoản ADMIN và dữ liệu riêng rồi dọn chúng sau khi kiểm tra. Dùng `OracleDemoAuditTest` với `-Dambergris.oracle.audit=true` để xem tình trạng tài khoản trong `target/oracle-demo-audit.md`. Lệnh đầy đủ ở tài liệu nghiệm thu M12.

Chi tiết phân hệ và các yêu cầu còn lại nằm trong AMBERGRIS_MODULES.md và TASTE_SKILL.md.
