# NativeShade Android 0.2 — prototype chưa build/test

Ứng dụng độc lập thử nghiệm post-processing không root qua Android MediaProjection. Không phải bản port ReShade, không dùng mã nguồn ReShade/vkBasalt, không hook/inject Vulkan và không can thiệp APK game. Android 14 QPR2+ (ưu tiên S24 Ultra), GLES 3 dùng để xử lý hình GPU; game nguồn có thể dùng Vulkan hoặc GLES. Không bảo đảm mọi game hoạt động.

## Build
Android Studio, SDK 35, JDK 17, Gradle 8.9, AGP 8.7.3. Mở thư mục chứa settings.gradle, đồng bộ Gradle và chọn Build > Build APK(s). Nếu dùng Gradle cài riêng: `gradle :app:assembleDebug`. APK đầu ra: app/build/outputs/apk/debug/app-debug.apk. Không có Gradle wrapper; có thể tạo bằng `gradle wrapper --gradle-version 8.9`. Có workflow GitHub Actions tự build và xuất APK debug; chưa chạy workflow. Không có SDK/Gradle trong môi trường tạo mã, nên chỉ kiểm tra cấu trúc tĩnh.

## Thử nghiệm trên điện thoại
1. Thử bằng một ứng dụng offline không có dữ liệu cá nhân trước. Không thử game có anti-cheat cho đến khi biết quy định của game.
2. Cài APK do bạn tự build, mở NativeShade, cấp quyền overlay và thông báo.
3. Chọn capture 50%, độ phủ 50-65%, sharpness nhẹ. Chọn game và bắt đầu. Android phải cung cấp tùy chọn **chia sẻ một ứng dụng**; chọn game. **Không chọn toàn màn hình** vì có thể capture lại overlay tạo vòng lặp. Ứng dụng không có API tin cậy để xác nhận người dùng chọn chế độ này.
4. Kiểm tra màu sắc, cảm ứng, độ khớp khung hình. Dùng thông báo NativeShade để bật/tắt hoặc Dừng; nếu không thấy thông báo, dừng chia sẻ bằng chip MediaProjection của Android.
5. Zoom, xoay hoặc chuyển ứng dụng có thể lệch hình. Tắt ngay nếu ảnh lặp/nhòe/touch không hoạt động. Nếu game không cho capture/overlay, dừng; không tìm cách vượt chặn.
6. So sánh FPS của game và nhiệt khi bật/tắt. Không có đo FPS nội bộ trong V0.2.

## Đã triển khai trong mã nguồn
- MediaProjection foreground service, xin quyền theo phiên, giải phóng tài nguyên khi dừng.
- SurfaceTexture external OES -> GLES shader một pass -> overlay không nhận touch. Không đọc frame về CPU, không lưu/ghi/gửi hình ảnh; không yêu cầu INTERNET.
- Sharpen đơn giản (không phải CAS), saturation, contrast, exposure; tuỳ chọn tỷ lệ capture và độ phủ <=75%. Điều chỉnh trước khi bắt đầu, bật/tắt bằng thông báo.
- Hỗ trợ resize capture và ẩn overlay khi Android báo nội dung bị che. Tùy hệ điều hành, overlay có thể che một phần hình hoặc bị hệ thống/game chặn.

## DOF 2D thử nghiệm
- Để DOF blur = 0 mặc định. Bắt đầu 25–40, bán kính vùng nét 35, độ chuyển 45.
- Lấy tâm màn hình làm điểm lấy nét, làm mờ dần vùng ngoài, dùng tối đa 9 mẫu blur cộng với pass màu/độ nét hiện có. Không có dữ liệu khoảng cách vật thể; HUD cũng có thể mờ. So sánh với DOF=0 và dừng khi nhiệt hoặc độ trễ tăng.
- Thay đổi thông số trước khi bắt đầu phiên mới.

## Giới hạn
Overlay bán trong suốt để giảm nguy cơ Android chặn touch; hình gốc và hình xử lý trễ có thể tạo bóng kép. Capture làm tăng tải GPU, pin và độ trễ; giảm độ phân giải capture không giảm render resolution của game. Không truy cập depth/motion vectors, không hỗ trợ ReShade .fx/.ini, MXAO, RTGI, framegen, bloom, LUT hay Vulkan backend. Chưa có kết quả xác thực trên thiết bị. Không sử dụng screen capture của nội dung bảo mật.

## Roadmap
0.2 tiếp theo: kiểm chứng overlay, căn chỉnh landscape, đo thời gian frame/gpu và giảm ghosting; LUT, FXAA.
0.3: thử backend Vulkan với AHardwareBuffer nếu thiết bị hỗ trợ (NDK); đo so với GLES.
0.4: tích hợp compiler FX cho tập shader chỉ dùng màu; hỗ trợ preset subset. Native Vulkan layer chỉ cho ứng dụng hợp tác/cho phép layer. Không cam kết injection universal trên máy không root.

Nguồn API:
- https://developer.android.com/media/grow/media-projection
- https://developer.android.com/about/versions/14/features/app-screen-sharing
- https://developer.android.com/reference/android/view/WindowManager.LayoutParams
- https://source.android.com/docs/core/graphics/implement-vulkan
