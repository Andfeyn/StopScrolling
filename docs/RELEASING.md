# Публикация на GitHub

## 1. Создайте репозиторий

На GitHub: **New repository** → имя, например `stop-scrolling` → **Public** →
без README/license (они уже есть).

## 2. Инициализируйте Git

В корне этого проекта:

```bash
git init
git add .
git commit -m "Initial release: Stop Scrolling 1.0.0"
git branch -M main
git remote add origin git@github.com:Andfeyn/StopScrolling.git
git push -u origin main
```

Если Git ещё не установлен, поставьте его с <https://git-scm.com/downloads>.
Для HTTPS-пуша GitHub попросит Personal Access Token вместо пароля.

## 3. Проверьте, что не попало в коммит

```bash
git status
git ls-files | grep -E 'local\.properties|\.jks|\.keystore|build/|\.gradle/'
```

Команда не должна ничего найти. `local.properties` и ключи уже в `.gitignore`;
`dist/StopScrolling-1.0.0.apk` — намеренно включённый артефакт.

## 4. Создайте релиз

1. Откройте **Releases** → **Draft a new release**.
2. Tag: `v1.0.0`; title: `Stop Scrolling 1.0.0`.
3. Body: содержимое [`RELEASE_NOTES_1.0.0.md`](RELEASE_NOTES_1.0.0.md) без
   первой строки заголовка.
4. Прикрепите `dist/StopScrolling-1.0.0.apk` и `dist/SHA256SUMS.txt`.
5. Publish release.

Тег также запускает `.github/workflows/release.yml`, который соберёт APK в CI
и прикрепит его к релизу автоматически. Если workflow уже создал релиз,
не публикуйте второй вручную.

## 5. Настройки репозитория

- **About**: описание, ссылка на APK/Releases, topics:
  `android`, `kotlin`, `digital-wellbeing`, `youtube-shorts`, `tiktok`,
  `accessibility-service`, `material-design-3`.
- **Settings → Actions → General**: разрешить Actions.
- **Settings → Security**: включить Dependabot alerts.
- **Pages** не нужны: это Android-проект, а не сайт.

## 6. Проверка CI

После push откройте вкладку **Actions**. Job `build` должен:

1. установить JDK 25 и Android SDK;
2. выполнить `testDebugUnitTest`;
3. выполнить `lintDebug`;
4. собрать debug и release APK;
5. приложить APK как artifacts.

Если SDK 37 ещё не установлен на runner, workflow ставит
`platforms;android-37.0` и `build-tools;36.0.0` явно.

## 7. Обновление версии

Перед новым релизом:

1. Поднимите `versionCode` и `versionName` в
   `Android/StopScrolling/app/build.gradle.kts`.
2. Обновите `CHANGELOG.md` и `docs/RELEASE_NOTES_*.md`.
3. Пересоберите `dist/StopScrolling-<version>.apk`.
4. Обновите `dist/SHA256SUMS.txt`.
5. Поставьте тег `v<version>` и запушьте его:
   `git tag v1.0.1 && git push origin v1.0.1`.

## Важно о подписи

Текущий release использует debug-ключ. Для Google Play создайте собственный
keystore, добавьте его в GitHub Actions Secrets и настройте `signingConfig` по
переменным окружения. Никогда не коммитьте keystore и пароли.
