# PlayForge

Ứng dụng Android tự chơi Football Legacy bằng dịch vụ Trợ năng.

## Chạy

1. Mở thư mục bằng Android Studio, chờ Gradle đồng bộ.
2. Chạy trên máy thật (Android 11 trở lên để có nhận diện màn hình).
3. Cấp quyền Cửa sổ nổi và Trợ năng, mở game, bấm Bắt đầu.

## Bật đồng bộ Firebase (một lần)

1. Firebase Console > Authentication > Sign-in method: bật **Google**.
2. Lấy SHA-1 bằng `./gradlew signingReport`, thêm vào Project settings > Android app,
   tải lại `google-services.json` vào `app/`.
3. Deploy rules: `npx firebase-tools deploy --only firestore --project gen-lang-client-0694835485`
4. Nếu App Check đang bật chế độ Enforce: đăng ký debug token (xem Logcat) cho bản debug.
5. Trong app bấm **Đăng nhập**. Document được tạo tự động, không cần tạo tay.

## Database (Firestore)

| Đường dẫn | Nội dung |
| --- | --- |
| `users/{uid}` | `lastSyncAt` |
| `users/{uid}/profiles/football_legacy` | Cấu hình bot, chỉ số, cúp, căn chỉnh màn hình |

Chi tiết từng trường: `firebase-blueprint.json`.

## Test

```
./gradlew :app:testDebugUnitTest --tests 'com.example.BotSafetyGateTest'
npm i --no-save @firebase/rules-unit-testing firebase
npx firebase-tools emulators:exec --only firestore --project demo-no-project "node --test firestore.test.js"
```
