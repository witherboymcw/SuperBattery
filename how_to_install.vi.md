🌐 **Tiếng Việt** | [English (US)](how_to_install.md) | [简体中文](how_to_install.zhcn.md)

# 🛠️ Hướng dẫn Cài đặt & Build

## Build di động (Portable builds) và cập nhật ứng dụng

Cả hai biến thể `debug` và `release` đều sử dụng chung cấu hình ký (signing configuration) và application ID
(`com.witherboymcw.superbattery`). Android có thể cập nhật ứng dụng đã cài đặt sẵn
mà không làm mất dữ liệu khi file APK mới có cùng chứng chỉ ký và
version code hợp lệ (thông thường lớn hơn hoặc bằng phiên bản đang cài đặt).

**Thiết lập ban đầu trên mỗi máy tính dùng để build:**

1. Cài đặt Android Studio, Android SDK (API 36) và JDK tương thích
   (Gradle wrapper được cấu hình để sử dụng Java 21).
2. Sao lưu riêng tư file keystore **hiện có** đã dùng để ký ứng dụng bạn
   muốn cập nhật. Không tạo khóa thay thế mới trên máy tính khác.
3. Sao chép file keystore đó vào thư mục `app/` và sao chép `signing.properties.example` thành
   `signing.properties` ở thư mục gốc của dự án. Điền tên file khóa hiện có,
   store password, alias và key password (nếu khác). Đường dẫn được tính tương đối theo
   `app/` trừ khi là đường dẫn tuyệt đối; sử dụng dấu gạch chéo xuôi (`/`) trên mọi hệ điều hành.
   Ngoài ra, bạn có thể thiết lập `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` và
   tùy chọn `KEY_PASSWORD` dưới dạng biến môi trường hoặc thuộc tính Gradle.
4. Mở dự án trong Android Studio để công cụ tự động cấu hình SDK cho máy tính này.
   Nếu build qua dòng lệnh (CLI), hãy đặt `ANDROID_HOME` trỏ tới SDK cục bộ và xóa hoặc sửa
   bất kỳ file `local.properties` cũ nào được sao chép từ máy tính khác.

File keystore và `signing.properties` được cố ý loại trừ khỏi Git.
Hãy sao chép riêng chúng một lần vào bản clone mới; các lần `git pull` sau đó sẽ giữ nguyên chúng.
Việc sao chép toàn bộ thư mục cũng bao gồm các file này, giúp danh tính ký được giữ nguyên
cùng với dự án. Hãy sao lưu chúng an toàn và không bao giờ commit chúng hoặc mật khẩu lên Git.
Quá trình build sẽ báo lỗi nếu thiếu thông tin ký thay vì âm thầm chọn
một khóa khác hoặc tạo ra bản release chưa được ký.

**Lựa chọn danh tính ký (signing identity):** các bản build debug cũ hơn sử dụng khóa debug
gắn với từng máy của Android Studio, trong khi các bản build release cũ hơn sử dụng `app/superbattery.jks`.
Đây là hai danh tính khác nhau. Để cập nhật bản cài đặt debug hiện có, hãy sử dụng
debug keystore gốc (alias `androiddebugkey`, thông tin đăng nhập debug tiêu chuẩn);
để cập nhật bản cài đặt release hiện có, hãy sử dụng release keystore gốc
và thông tin đăng nhập của nó. Hãy chọn một danh tính thống nhất cho tất cả các bản build về sau. Các file APK
được ký bằng khóa debug chỉ dùng cho thử nghiệm cá nhân, không dùng để phát hành công khai.
Bản cài đặt được ký bằng chứng chỉ khác sẽ không thể cập nhật bằng cấu hình này
nếu không thực hiện chuyển đổi khóa ký phù hợp.

**Lệnh build:**

```sh
# macOS / Linux (nếu cần, cấp lại quyền thực thi: chmod +x gradlew)
./gradlew :app:assembleDebug :app:assembleRelease :app:signingReport
```

```bat
:: Windows
gradlew.bat :app:assembleDebug :app:assembleRelease :app:signingReport
```

Xác nhận rằng cả hai biến thể đều báo cáo cùng một chứng chỉ ký SHA-256 trước khi
cài đặt. Giữ nguyên application ID và tránh hạ thấp version code.
