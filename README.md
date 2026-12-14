# Stop Scrolling

[![Android CI](https://github.com/Andfeyn/StopScrolling/actions/workflows/android.yml/badge.svg)](https://github.com/Andfeyn/StopScrolling/actions/workflows/android.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)
[![No Internet permission](https://img.shields.io/badge/network-none-0B9F6E)](docs/PRIVACY.md)

Android-приложение, которое убирает TikTok и YouTube Shorts, не трогая обычный YouTube.
Минималистичный Material 3-интерфейс, тёмная и светлая темы, без root и без VPN.
Минимум Android 8.0 (API 26), targetSdk 37.

![Главный экран](Android/StopScrolling/docs/screenshots/main-dark.png)

## Что реализовано

- Большая круглая кнопка включения/выключения с плавной анимацией.
- Отдельные индикаторы TikTok и YouTube Shorts.
- Блокировка официального приложения TikTok по имени пакета.
- Блокировка TikTok в браузерах по адресу страницы.
- Полноэкранное объяснение при попытке открыть TikTok.
- Автоматический возврат из YouTube Shorts на обычную главную YouTube:
  - прямой ссылки `youtube.com/shorts/...`;
  - вкладки Shorts;
  - рекомендаций и запуска из истории;
  - мобильной веб-версии в браузере.
- Обычный YouTube, поиск, подписки и видео не блокируются.
- Сохранение состояния после перезагрузки.
- Проверка разрешений и понятная инструкция по включению.
- Тёмная/светлая тема, адаптивная вёрстка, работа на небольших экранах.
- Настройка «Сообщение при блокировке»: можно отключить объяснение и тосты,
  чтобы TikTok и Shorts закрывались сразу и молча.
- Вертикальный переключатель **FULL OPTIMIZER** рядом с главной кнопкой:
  полностью блокирует YouTube (приложение и сайт) и ленту рекомендаций Google
  Discover. При выключенном FULL OPTIMIZER YouTube снова работает, а Shorts
  продолжают блокироваться, если основная защита включена.
- Ноль сетевых разрешений: приложение вообще не имеет доступа в интернет.

## Что нового в 1.2

- Добавлен вертикальный переключатель **FULL OPTIMIZER** справа от кнопки
  запуска; кнопка немного сдвинута влево.
- FULL OPTIMIZER блокирует YouTube полностью — как TikTok — и отключает
  рекомендации Google Discover (свайп вправо на главном экране).
- При выключенном FULL OPTIMIZER YouTube снова доступен; Shorts блокируются,
  только если включена основная защита.
- FULL OPTIMIZER сбрасывается при выключении основной защиты, чтобы YouTube
  не остался заблокированным неожиданно.

## Что нового в 1.1

- Добавлен переключатель **«Сообщение при блокировке»**.
- Если он выключен, TikTok сразу закрывается без полноэкранного объяснения,
  а YouTube Shorts перенаправляются на обычный YouTube без тоста.
- Настройка сохраняется между запусками и перезагрузкой.

| Тёмная тема | Светлая тема |
|---|---|
| ![Тёмная тема](Android/StopScrolling/docs/screenshots/main-dark.png) | ![Светлая тема](Android/StopScrolling/docs/screenshots/main-light.png) |

| FULL OPTIMIZER | Настройки |
|---|---|
| ![FULL OPTIMIZER](Android/StopScrolling/docs/screenshots/full-optimizer.png) | ![Настройки](Android/StopScrolling/docs/screenshots/settings.png) |

| Частичная защита |
|---|
| ![Нет доступа к экрану](Android/StopScrolling/docs/screenshots/partial-access.png) |

## Важно: почему приложение не использует VPN

Android разрешает только **один** активный `VpnService`. Локальный DNS-фильтр занял бы
системный VPN-слот, отключил бы ваш VPN и сломал бы YouTube в регионах, где он без VPN
не работает.

В этой сборке VPN намеренно **нет**. Приложение не перехватывает трафик, не меняет
DNS и не конфликтует с вашим VPN. Защита построена на `AccessibilityService`.
Проверено на устройстве с активным сторонним VPN: YouTube загружается, а защита
TikTok/Shorts при этом работает.

Плата за это — нет блокировки TikTok на уровне DNS во всех приложениях. Официальное
приложение TikTok блокируется всегда; TikTok в браузере блокируется, пока браузер
показывает адрес страницы. Это честное ограничение, а не имитация защиты.

## Как это работает

### TikTok

1. Служба доступности получает событие смены окна.
2. Пакет сверяется со списком официальных пакетов TikTok
   (`com.zhiliaoapp.musically`, `com.ss.android.ugc.trill`, Lite/Douyin-варианты).
3. При совпадении приложение отправляет систему на главный экран и показывает
   полноэкранное объяснение. TikTok не остаётся на экране и не играет в фоне.
4. В браузере адресная строка проверяется на домены TikTok и его короткие ссылки
   (`vt.tiktok.com`, `vm.tiktok.com` и другие). При совпадении — то же объяснение.

### YouTube Shorts

Приложение не ищет слово «Shorts» (оно есть и на нормальной главной).
Оно распознаёт **плеер Shorts** по внутренним ID представлений YouTube:

- полноэкранный `reel_recycler` + плеерные контролы/координатор;
- `reel_next_reel_button`, `reel_play_pause_button`, `reel_a11y_controls`.

Маленькая горизонтальная полка Shorts на главной не считается плеером.
При обнаружении плеера YouTube:

1. Запускает обычную главную YouTube отдельной чистой задачей.
2. Не отправляет `HOME` первым — иначе играющий Short уходит в
   picture-in-picture и остаётся висеть поверх экрана.
3. Повторные срабатывания ограничены таймером, поэтому циклов нет.

### FULL OPTIMIZER

Вертикальный переключатель справа от главной кнопки — дополнительный,
более строгий режим. Он работает только при включённой основной защите.

- **Включён:** любое открытие YouTube (приложение или сайт в браузере) сразу
  закрывается, как TikTok. Свайп вправо на главном экране к ленте Google
  Discover возвращает на обычный главный экран.
- **Выключен:** YouTube снова работает. Shorts при этом продолжает
  блокироваться, если основная защита включена.
- Выключение основной защиты сбрасывает FULL OPTIMIZER.

Google Discover определяется по уникальному ID
`com.google.android.googlequicksearchbox:id/googleapp_discover_recycler_view`,
поэтому блокируется именно лента рекомендаций, а не приложение Google целиком.
Если встроенное сообщение выключено в настройках, FULL OPTIMIZER тоже
срабатывает молча.

### Браузеры

Поддерживаются Chrome, Firefox, Samsung Internet, Edge, Brave, Opera, DuckDuckGo,
Yandex Browser, Vivaldi, Chromium и ряд других. Адрес читается из узла адресной
строки (`url_bar`, `location_bar`, `EditText`), поэтому работает и мобильная, и
настольная версия сайта.

Ограничение: если браузер полностью скрывает адресную строку от службы
доступности, ссылку распознать нельзя. Обычно адрес доступен при загрузке
страницы и при переходах.

## Скачать

Готовый APK: [`dist/StopScrolling-1.2.apk`](dist/StopScrolling-1.2.apk)
(1,41 МБ, release-сборка, подпись debug-ключом для установки без Play Store).
Также доступен в [GitHub Releases](https://github.com/Andfeyn/StopScrolling/releases/latest).

SHA-256: `A717A358FA0153C62152309951D857092B950160B9EF82E8F23EE223A8219270`
(файл [`dist/SHA256SUMS.txt`](dist/SHA256SUMS.txt))

```bash
adb install -r dist/StopScrolling-1.2.apk
```

1. Откройте Stop Scrolling.
2. Нажмите большую кнопку.
3. Разрешите **Доступ к экрану**: «Настройки» → «Специальные возможности» →
   Stop Scrolling.
4. Вернитесь в приложение. Статус должен стать «Защита включена».
5. VPN и интернет-разрешения не нужны.

## Сборка

Требования: JDK 17+ (проверено на JDK 25), Android SDK 37, Gradle 9.6
(идёт в wrapper).

```bash
cd Android/StopScrolling

# macOS / Linux
cp local.properties.example local.properties
chmod +x gradlew
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease

# Windows (PowerShell)
Copy-Item local.properties.example local.properties
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:assembleRelease
```

Если `local.properties` уже создан Android Studio, этот шаг не нужен.
Перед сборкой укажите в нём `sdk.dir` — путь к Android SDK.
В CI Android SDK подхватывается через `ANDROID_HOME`.

- Debug APK: `app/build/outputs/apk/debug/app-debug.apk`
- Release APK: `app/build/outputs/apk/release/app-release.apk`
- GitHub Actions: `.github/workflows/android.yml` (тесты, lint и APK на каждый push)

Release подписан debug-ключом, чтобы APK можно было установить сразу.
Перед публикацией замените `signingConfig` в `app/build.gradle.kts` на свой
release-ключ. Пошаговая инструкция по GitHub и релизам:
[`docs/RELEASING.md`](docs/RELEASING.md).

## Разрешения

В финальном APK есть только автоматически созданное разрешение
`com.stopscrolling.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`.
Нет `INTERNET`, `ACCESS_NETWORK_STATE`, `FOREGROUND_SERVICE`, `VpnService` или
`POST_NOTIFICATIONS`.

Служба доступности объявляется через `BIND_ACCESSIBILITY_SERVICE` и требует
явного включения пользователем. Она:

- читает только структуру активного окна и адресную строку браузера;
- не записывает экран;
- не читает пароли;
- не отправляет данные в сеть (у приложения нет сетевого разрешения).

Настройки хранятся в локальных `SharedPreferences`. Резервное копирование
отключено.

## Результаты тестирования

Устройство: Samsung Galaxy A34 5G, Android 17 / API 37,
YouTube 21.49.127, TikTok 47.4.3, Chrome 158, активный сторонний VPN
(VLESS/Hysteria2).

| № | Сценарий | Результат |
|---|---|---|
| 1 | Включение и выключение | ✅ Кнопка, статус, индикаторы, сохранение состояния |
| 2 | Запуск официального TikTok | ✅ Возврат на главный экран + объяснение |
| 3 | TikTok в Chrome | ✅ Адрес распознан, показано объяснение |
| 4 | Прямая ссылка на Shorts в YouTube | ✅ Плеер закрыт, открыта главная YouTube |
| 5 | Вкладка Shorts в YouTube | ✅ Плеер распознан, выполнен возврат на главную |
| 6 | Shorts в Chrome | ✅ Переход на `m.youtube.com` |
| 7 | Обычное видео YouTube | ✅ Не блокируется |
| 8 | Поиск YouTube | ✅ Работает |
| 9 | Перезагрузка телефона | ✅ Состояние и служба восстановлены, TikTok блокируется |
| 10 | Фоновая работа | ✅ Событийная служба, 0 % CPU в простое, без wakelock |
| 11 | Память | ✅ ≈44 МБ PSS в простое после сворачивания |
| 12 | Сторонний VPN | ✅ YouTube работает, локальный VPN приложения отсутствует |
| 13 | Тихая блокировка | ✅ Проверено на устройстве: без сообщения и тоста |
| 14 | FULL OPTIMIZER и YouTube | ✅ Приложение и сайт полностью блокируются, как TikTok |
| 15 | FULL OPTIMIZER и Google Discover | ✅ Свайп вправо возвращает на главный экран |
| 16 | FULL OPTIMIZER выключен | ✅ YouTube работает, Shorts блокируются, Discover работает |
| 17 | Сброс FULL OPTIMIZER | ✅ Выключение основной защиты сбрасывает оптимизатор |

Подробные логи и методика: [`Android/StopScrolling/docs/TESTING.md`](Android/StopScrolling/docs/TESTING.md).

## Честные ограничения

- **Нет DNS/доменной блокировки.** Это следствие отказа от VPN. Официальное
  приложение TikTok блокируется службой доступности; в браузере — по URL.
- **Скрытая адресная строка.** Если браузер не отдаёт URL службе доступности,
  Shorts или TikTok-страница могут открыться. Это зависит от браузера и версии.
- **Внутренние ID YouTube.** Приложение использует публично наблюдаемые ID
  представлений, а не скрытые API. В будущих версиях YouTube они могут
  измениться; предусмотрен резервный набор ID и проверка полноэкранного плеера.
- **FULL OPTIMIZER и Discover.** Блокировка ленты Google Discover опирается на
  ID `googleapp_discover_recycler_view` и список известных лаунчеров. На
  нестандартной прошивке без Google Discover этот раздел не затрагивается.
  YouTube полностью блокируется только при включённой основной защите.
- **Вкладку Shorts нельзя удалить.** Android и YouTube не дают приложению менять
  интерфейс YouTube. Ближайший рабочий вариант — автоматический возврат на
  главную, он и реализован.
- **Службу доступности можно выключить.** Это не родительский контроль с защитой
  от взлома; пользователь всегда может отозвать разрешение.
- **Ограниченные настройки Android 13+.** Если APK установлен не из Play Store,
  система может заблокировать включение службы доступности. Тогда нужно открыть
  «О приложении» → «Разрешить ограниченные настройки». Это ограничение Android,
  а не приложения.
- **Встроенные WebView без адресной строки.** TikTok-ссылка внутри чужого
  WebView без доступного URL не распознаётся. Официальное приложение TikTok при
  этом всё равно блокируется.

## Структура проекта

```
.
├── README.md
├── LICENSE
├── CONTRIBUTING.md
├── SECURITY.md
├── CHANGELOG.md
├── THIRD_PARTY_NOTICES.md
├── .github/
│   └── workflows/
│       ├── android.yml
│       └── release.yml
├── dist/
│   ├── StopScrolling-1.0.0.apk
│   ├── StopScrolling-1.1.apk
│   ├── StopScrolling-1.2.apk
│   └── SHA256SUMS.txt
├── docs/
│   ├── PRIVACY.md
│   ├── RELEASING.md
│   ├── RELEASE_NOTES_1.0.0.md
│   ├── RELEASE_NOTES_1.1.md
│   ├── RELEASE_NOTES_1.2.md
│   ├── TESTING.md
│   └── screenshots/
└── Android/StopScrolling/
    ├── app/src/main/java/com/stopscrolling/
    │   ├── MainActivity.kt
    │   ├── core/
    │   │   ├── AppRules.kt
    │   │   ├── BlockRules.kt
    │   │   ├── ProtectionStatus.kt
    │   │   └── ProtectionStore.kt
    │   ├── service/ProtectionAccessibilityService.kt
    │   └── ui/
    │       ├── ProtectionButtonView.kt
    │       └── SettingsActivity.kt
    ├── app/src/main/res/
    └── app/src/test/java/com/stopscrolling/BlockRulesTest.kt
```

## Конфиденциальность

Приложение не имеет разрешения `INTERNET`, не содержит аналитики и рекламы.
Содержимое экрана не записывается и не передаётся. Настройки хранятся только
на устройстве. Подробнее: [`docs/PRIVACY.md`](docs/PRIVACY.md).

## Участие в разработке

См. [`CONTRIBUTING.md`](CONTRIBUTING.md). Для сообщений об уязвимостях —
[`SECURITY.md`](SECURITY.md), не создавайте публичный issue с sensitive data.

## Лицензия

Код распространяется по лицензии MIT, см. [`LICENSE`](LICENSE).
Сторонние библиотеки и товарные знаки перечислены в
[`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).

Stop Scrolling не связан с TikTok, ByteDance, YouTube или Google.
TikTok и YouTube являются товарными знаками соответствующих владельцев.

## Назначение

Проект создан как локальный инструмент концентрации. Перед публикацией в
магазине приложений проверьте политику Google Play для `AccessibilityService`
и замените debug-подпись на собственный release-ключ.
