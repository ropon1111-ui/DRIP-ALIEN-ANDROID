# DRIP ALIEN 👽 — সম্পূর্ণ Source Project

এই ZIP-এ Android app source, Admin-only Email/Password authentication server এবং GitHub Actions cloud APK build workflow আছে।

## গুরুত্বপূর্ণ অবস্থা
- এটি **source project**, আগে থেকে তৈরি/পরীক্ষিত APK নয়।
- Server এখনো আপনার নামে host করা হয়নি; তাই নিজের HTTPS domain বসাতে হবে।
- Cloud build পেতে GitHub repository-তে project upload করে Actions চালাতে হবে।
- Free Fire-এর game file/process/memory পরিবর্তন, aim automation বা anti-cheat bypass নেই। এটি companion/guide app।

## ১) Android app সেটআপ
`android/app/build.gradle.kts` ফাইলে `AUTH_API_URL`-এ আপনার server-এর HTTPS URL দিন:
`https://YOUR-DOMAIN.example/api/auth/login`

Android Studio-তে `android` folder open করে Gradle Sync করুন, তারপর Build > Build APK(s)।

## ২) Server সেটআপ
Node.js 18+ দরকার:
1. `cd server`
2. `npm install`
3. `.env.example` কপি করে `.env` করুন।
4. `ADMIN_EMAIL`, `ADMIN_PASSWORD` (কমপক্ষে 14 অক্ষর), `SESSION_SECRET` (কমপক্ষে 32 random অক্ষর) সেট করুন।
5. `npm start`
6. Hosting provider-এ deploy করে HTTPS চালু করুন।
7. HTTPS domain-এ Admin Panel খুলে প্রথম user account তৈরি করুন।

Admin panel-এ user account create, password change এবং enable/disable করা যাবে। Public registration endpoint নেই। Password bcrypt hash হিসেবে রাখা হয়।

## ৩) শুধু মোবাইল দিয়ে Cloud APK Build
1. GitHub-এ নতুন private repository বানান।
2. এই ZIP extract করে ভেতরের সব ফাইল repository-তে upload করুন (root-এ `.github` folder-সহ)।
3. GitHub repository > Actions খুলুন।
4. `Build DRIP ALIEN Android APK` workflow Run করুন।
5. কাজ শেষ হলে workflow run-এর Artifacts থেকে `DRIP-ALIEN-debug-apk` ডাউনলোড করুন।
6. ZIP extract করে `app-debug.apk` ফোনে install করুন।

## ৪) নিরাপত্তা
- `.env` কখনো GitHub-এ upload করবেন না।
- Admin password/secret APK-তে রাখবেন না।
- শুধু HTTPS ব্যবহার করুন।
- Admin panel-এ শক্তিশালী unique password দিন; সম্ভব হলে hosting-এর IP/VPN restriction চালু করুন।
- Production ব্যবহারের আগে hosting, backups, monitoring এবং independent security review করুন।
- Android client login-এর পর session token encrypted SharedPreferences-এ রাখে; logout করলে server session revoke করে।

## ৫) আপনার ফোন
প্রকল্পটি সাধারণ Android layout ব্যবহার করে; vivo Y19s Pro (V2507), 6 GB RAM-এ চালানোর লক্ষ্য রাখা হয়েছে। Android version/SDK behavior বাস্তব ডিভাইসে পরীক্ষা করতে হবে।
