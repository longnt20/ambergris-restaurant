# Taste Skill trong dự án Ambergris

Đã cài [Taste Skill](https://github.com/Leonxlnx/taste-skill) phiên bản `2.5.1` (commit `952435f63acece7d2fcb4b4d3c1786c1c43603e0`) vào [`.agents/skills/design-taste-frontend/SKILL.md`](.agents/skills/design-taste-frontend/SKILL.md). Thư mục này chứa đầy đủ hướng dẫn, tài liệu tham chiếu, script và asset của upstream. Bản quyền MIT nằm cùng thư mục skill.

## Sử dụng

Mở **phiên Codex mới** tại thư mục gốc dự án để Codex nạp skill. Khi yêu cầu thiết kế hoặc làm lại trang giới thiệu nhà hàng, có thể nêu rõ: `Dùng skill design-taste-frontend để thiết kế trang giới thiệu Ambergris`.

Với trang giới thiệu nhà hàng, loại trang theo skill là `place`. Mã giao diện của ứng dụng này vẫn nằm trong `src/main/resources/templates` và `src/main/resources/static`; các asset được chọn khi thực hiện một trang sẽ được tích hợp vào các thư mục đó. Skill là công cụ cho agent thiết kế và kiểm tra giao diện, không phải dependency Maven hay chức năng chạy trong Spring Boot.

Script của skill cần Node.js 22+ và Chrome, Edge hoặc Chromium (đặt `CHROME_PATH` nếu trình duyệt nằm ngoài vị trí thông thường). Sau khi có trang chạy ở địa chỉ HTTP, có thể kiểm tra bằng:

```powershell
node .agents/skills/design-taste-frontend/scripts/consistency.mjs http://localhost:8080/ --page place
```

Lệnh trên chỉ có ý nghĩa khi URL đó đã phục vụ một trang giới thiệu phù hợp. Chưa có trang giới thiệu trong repo hiện tại nên việc cài skill không tự tạo hoặc thay đổi giao diện ứng dụng.
