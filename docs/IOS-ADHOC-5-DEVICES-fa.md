# توزیع آزمایشی iPhone برای حدود ۵ دستگاه (Ad Hoc)

این روش برای تعداد کم دستگاه مناسب است، اما **پروفایل پیکربندی (`.mobileconfig`) جای امضای برنامه را نمی‌گیرد**. نصب از Safari نیازمند IPA امضاشده با روش Ad Hoc و پروفایل‌های provisioning معتبر است. نسخهٔ unsigned که CI فعلی می‌سازد روی iPhone نصب نمی‌شود.

## موارد لازم از مالک Apple Developer

1. عضویت فعال Apple Developer Program و دسترسی به Certificates, Identifiers & Profiles.
2. ثبت UDID هر پنج iPhone در بخش Devices. UDID را فقط از صاحبان دستگاه و برای همین هدف بگیرید؛ در مخزن یا گزارش عمومی ذخیره نکنید.
3. App ID اصلی `ir.meelano.vpn` و App ID افزونه `ir.meelano.vpn.tunnel` با قابلیت **Network Extensions / Packet Tunnel** و App Group `group.ir.meelano.vpn`.
4. یک گواهی Apple Distribution و دو provisioning profile نوع **Ad Hoc**، جداگانه برای App ID اصلی و افزونه؛ هر دو باید همان پنج دستگاه، App Group و entitlementهای لازم را پوشش دهند.
5. فایل P12 گواهی و رمز آن، به‌علاوهٔ دو provisioning profile. فقط در GitHub Actions Secrets/Environment امن نگه‌داری شوند؛ هرگز در چت، فایل مخزن، artifact عمومی یا لاگ قرار نگیرند.

## ساخت IPA و نصب OTA

- در Xcode archive را با signing خودکار/دستیِ مناسب و پروفایل‌های Ad Hoc صادر کنید (Export method: `ad-hoc`). پروفایل هر دو target باید درست match شود؛ تنها امضای اپ اصلی کافی نیست، چون `MeelanoVPNTunnel.appex` نیز باید امضا شود.
- IPA امضاشده را روی HTTPS عمومیِ بدون ورود/کوکی میزبانی کنید. manifest نیز باید HTTPS و در دسترس Safari باشد. URL دانلود نباید منقضی یا نیازمند authorization header باشد.
- برای ساخت manifest:
  ```bash
  python3 tools/make-ios-ota-manifest.py \
    --ipa-url 'https://downloads.example.com/meelano.ipa' \
    --bundle-id 'ir.meelano.vpn' \
    --version '2.9.16' \
    --output public/manifest.plist
  ```
- صفحهٔ نصب باید لینک زیر را داشته باشد (مقادیر URL باید URL-encode شوند):
  ```html
  <a href="itms-services://?action=download-manifest&url=https%3A%2F%2Fdownloads.example.com%2Fmanifest.plist">نصب M•A VPN</a>
  ```
- لینک را با Safari روی همان پنج دستگاه باز کنید. کاربر ممکن است تأیید نصب را ببیند؛ نصب فقط روی دستگاه‌هایی که در پروفایل Ad Hoc ثبت شده‌اند معتبر است. با اضافه/حذف دستگاه، provisioning profile و IPA را دوباره صادر کنید.

## کنترل قبل از ارسال لینک

1. امضای هر دو target، entitlementهای Packet Tunnel و App Group، و UDIDهای مجاز را با `codesign`/`security cms` روی macOS تأیید کنید.
2. نصب و بازشدن برنامه و فعال‌شدن VPN را روی حداقل یک iPhone از فهرست آزمایش کنید؛ نصب موفق به‌تنهایی ثابت نمی‌کند تونل و دسترسی شبکه کار می‌کند.
3. URLهای IPA/manifest باید بدون احراز هویت از خارج CI قابل دریافت باشند. فایل نصب را checksum کنید و نسخه/build را در صفحهٔ نصب نشان دهید.
4. برای ۵ دستگاه کافی نیست که فقط فایل `embedded.mobileprovision` روی دستگاه نصب شود؛ خود اپ باید با همان پروفایل و گواهی امضا شده باشد.

## وضعیت این مخزن

Workflow کنونی iOS تست و IPA **unsigned** می‌سازد. هنوز workflow امضای Ad Hoc/OTA به Secrets اپل متصل نشده و این مخزن گواهی یا UDID ندارد؛ بنابراین در حال حاضر لینک نصب iPhone تولید نمی‌شود. پس از آماده‌شدن Apple Developer provisioning و قرارگرفتن secrets در GitHub، مرحلهٔ امضای macOS و انتشار فایل IPA/manifest باید جداگانه فعال و روی دستگاه واقعی آزموده شود. هیچ کلید یا گواهی‌ای را برای انجام این کار در گفتگو ارسال نکنید.
