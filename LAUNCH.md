# SoyMeksika launch checklist

What only the owner can do, in order. Code-side readiness is in the repo; each step says how to check it worked.

## 1. Upload key (once; keep it forever)

```bash
keytool -genkeypair -v -keystore ~/soymeksika-upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000
```

- Back up the `.jks` file and both passwords somewhere safe (password manager plus an offline copy). Losing them means asking Google to reset the upload key.
- Put the values in `~/.gradle/gradle.properties`, never in the repo:

```properties
soymeksika.keystore=/Users/<you>/soymeksika-upload.jks
soymeksika.keystorePassword=…
soymeksika.keyAlias=upload
soymeksika.keyPassword=…
soymeksika.admobAppId=ca-app-pub-XXXXXXXXXXXXXXXX~YYYYYYYYYY
soymeksika.admobRewardedId=ca-app-pub-XXXXXXXXXXXXXXXX/ZZZZZZZZZZ
```

- Print the SHA-1 and SHA-256 (needed in step 3): `keytool -list -v -keystore ~/soymeksika-upload.jks -alias upload`

## 2. AdMob

1. Create the app (Android, not yet published) and one **Rewarded** ad unit. Put both IDs in `gradle.properties` (above).
2. Blocking controls: max ad content rating **T** (the app also asks for this).
3. Send Claude your publisher ID (`pub-…`) so it can add `apps/web/public/app-ads.txt`.
4. After the Play listing is live: link the AdMob app to it.

## 3. Firebase / Google Cloud (project `soy-meksika`)

1. **Project settings → Android app `com.soymeksika.app`**:
   - Add the SHA-1 and SHA-256 of the **upload key** (step 1) and of the **Play App Signing key** (Play Console → Test and release → App integrity, after the first upload).
   - Download `google-services.json` again into `apps/android/app/`. Without this, Google sign-in fails in Play builds.
2. **Authentication → Sign-in method**: only **Google** enabled. Anonymous, Email and Phone stay off.
3. **Google Cloud → APIs & Services → OAuth consent screen**: publish it **In production** (name SoyMeksika, logo, support email). Remove the `http://localhost` redirect URI.
4. **Service account for the server**:
   - IAM → create `soymeksika-api` with the roles **Cloud Datastore User**, **Firebase Cloud Messaging API Admin** and **Firebase Authentication Admin**.
   - Create a JSON key, which goes into Vercel (step 4). Delete the local file afterwards.
5. **Firestore (database `soymeksika`)**:
   - Turn on point-in-time recovery and a daily backup schedule.
   - Add a **TTL policy** on collection group `rounds`, field `expireAt`.
6. **Billing → Budgets**: alerts at 50%, 90% and 100% of your monthly budget.
7. **APIs & Services → Credentials → Android API key**: restrict it to package `com.soymeksika.app` with the release SHA-1s, and to the Firebase APIs.

## 4. Vercel (website + game API at www.soymeksika.com)

1. **New Project → import the GitHub repo** `pedro-rivas/soymeksika`:
   - Root Directory `apps/web`, with "Include files outside the root directory" **on**.
   - Framework Next.js; Node.js **22.x**.
2. **Domains**: `www.soymeksika.com` primary, with `soymeksika.com` redirecting to it.
3. **Environment variables**: set these for **Production only**, marked Sensitive.

   | Name | Value |
   |---|---|
   | `FIREBASE_SERVICE_ACCOUNT` | the service-account JSON from step 3.4 (raw JSON, or base64 of it) |
   | `ADMIN_API_KEY` | output of `openssl rand -base64 32` (for POST/PATCH `/api/events` and `/api/notifications/send`) |

   Never set `FIRESTORE_EMULATOR_HOST`, `FIREBASE_AUTH_EMULATOR_HOST`, `OPENAI_API_KEY` or `NOTIFY_API_KEY`. The server refuses to start with the emulator variables.
4. Deploy (merging to `main` deploys).
5. **Check**: `curl -i -X POST https://www.soymeksika.com/api/rounds/start` returns **401** (not 404).

## 5. Privacy policy (`apps/web/src/app/privacidad/page.tsx`)

1. Fill in `[FECHA DE ÚLTIMA ACTUALIZACIÓN]`, `[RAZÓN SOCIAL]`, `[RFC]`, `[DOMICILIO]` and `[PLAZO, p. ej. 30 días]`. You can send them to Claude.
2. Have a lawyer review it (LFPDPPP). Then remove the "borrador" banner and `robots: { index: false }`.

## 6. Google Play Console

1. Create the app: name SoyMeksika, default language Spanish (Mexico), Game, Free.
2. **App content**:
   - **Privacy policy**: `https://soymeksika.com/privacidad`.
   - **Ads**: yes.
   - **Target audience**: 13+ (not designed for children).
   - **Content rating** questionnaire.
   - **Data safety**:
     - account info: email and user ID via Google sign-in;
     - app activity: game interactions and scores;
     - app info and performance: crash logs and diagnostics (Crashlytics);
     - device or other IDs: FCM token, Firebase installation ID, Advertising ID (AdMob);
     - data is encrypted in transit; users can request deletion.
   - **Advertising ID** declaration: yes (AdMob).
   - **Account deletion**:
     - in-app: Perfil → Eliminar mi cuenta;
     - web URL: `https://soymeksika.com/privacidad#eliminar-cuenta`.
3. **Store listing**:
   - icon 512×512, feature graphic 1024×500, at least 4 phone screenshots;
   - short description (80 characters) and full description, in es-MX.
4. Enrol in **Play App Signing**, then add its SHA-1/SHA-256 to Firebase (step 3.1).
5. **Build and upload** to **Internal testing** first:

   ```bash
   cd apps/android && ./gradlew :app:bundleRelease -Psoymeksika.versionCode=1 -Psoymeksika.versionName=1.0.0
   ```

   Upload `app/build/outputs/bundle/release/app-release.aab`. Each later upload needs a higher `versionCode`.
6. Test the internal build on a real phone: Google sign-in, play an official round, watch an ad, join an event, delete a throwaway account. Then promote to production.

## 7. Launch day (Claude can run these with your OK)

```bash
pnpm --filter my-app events unseed                                 # removes all test data (players, events, joins)
pnpm --filter my-app events list                                   # anything left over that is test data?
pnpm --filter my-app events delete --id <test-event> --confirm     # per leftover test event
pnpm --filter my-app events create --name "…" --starts "YYYY-MM-DD HH:mm" --ends "…" [--notify "título|cuerpo"]
```

- Delete your own test account (`dfdf`) from the app (Perfil → Eliminar mi cuenta) once the API is live, or in Firebase → Authentication.
- Moving an event to `final`: wait **at least 5 minutes after it ends** (late rounds may still arrive), then `events update --id X --status final`.

## Later

- **App Check (Play Integrity)**: register the app, watch metrics, then enforce for Firestore and Auth.
- **Phone sign-in**: needs SMS region policy (MX only), Play Integrity and the release SHA-256 first.
