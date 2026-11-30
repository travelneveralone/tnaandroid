# TNA Android

Kotlin + Jetpack Compose клиент Travel Never Alone. Это мобильный близнец `TNAiOS`: те же экраны, те же тексты, тот же Supabase (PostgREST и RPC, без Supabase SDK).

## Паритет с iOS

Любое изменение клиентской фичи делается **в обоих** приложениях в одном заходе:

- `TNAiOS/` - SwiftUI
- `TNAAndroid/` - этот репозиторий

Общие контракты не расходятся: доменные правила (роли, сезоны, фильтр каталога, Компас, бонусы, телефон, непрочитанные), имена аналитики, колонки PostgREST и RPC. Мок-каталог зеркалит `MockData.swift` и `seed.sql`.

Пуши: бэкенд сейчас принимает APNs (`platform=ios`). Экран уведомлений на Android есть; FCM-токен не отправляем, пока edge-функция `register-push-token` не примет `platform=android`.

## Сборка

Нужны JDK 17+ и Android SDK 35.

```
./gradlew :app:assembleBetaDebug
./gradlew :app:testBetaDebugUnitTest
```

Без Gradle и Android SDK (агент, голый JVM): `bash scripts/jvm-tests.sh` гоняет тесты чистой логики (список PURE/TESTS в скрипте) с заглушками из `scripts/jvm-harness/`. Полный прогон - всё равно Gradle.

Раздача APK и публикация в Play с нуля: `ДИСТРИБУЦИЯ.md`.

Флейворы, как схемы iOS:

- `beta` - `com.travelneveralone.android.beta`, тестовый Supabase
- `prod` - `com.travelneveralone.android`, prod Supabase

`AppConfig.useMock` переключает фикстуры и живой бэкенд (по умолчанию живой, как в iOS).

## Архитектура

MVVM, одна точка сборки зависимостей в `AppModel` (аналог `AppCoordinator` + `AppDependencies`). Экраны не ходят в сеть сами: каталог, чаты, паспорт, брони, роли - через `TnaRepository`. Чистая логика без Android лежит в `Models.kt` и `CatalogLogic.kt` и покрыта `DomainRulesTest`.

## UI = порт iOS, файл в файл

Вёрстка повторяет SwiftUI-экраны один в один (те же блоки, порядок, тексты, отступы, цвета). Меняешь экран в `TNAiOS/TNA/Features/...` - правь соответствующий файл здесь:

- `Theme.kt` ← `Core/DesignSystem` (палитра, `displayStyle`, `pressable` вместо `PressableStyle`, `shimmer`, `sfIcon` - SF Symbol из бэкенда → Material-иконка, `TourCover`, `Avatar`, `FireBadge`, `stampBorder`)
- `Screens.kt` ← `App/` (Root, Splash, TabBar, плашка «Офлайн/Нет связи») + `Onboarding`, `SheetHost`
- `CatalogScreen.kt` ← `Catalog/` (+ `TourCards`), `TourDetailScreen.kt` ← `TourDetail/`, `BookingSheet.kt` ← `Booking/`
- `PassportScreen.kt` ← `Passport/`, `ChatScreens.kt` + `ChatExtras.kt` ← `Chats/` (опросы, закрепы, голосовые, файлы), `ProfileScreen.kt` ← `Profile/ProfileView`
- `SocialScreens.kt` ← `Profile/MiniProfileSheet`, `Passport/YearRecapView` + `PassportShareCard`, `Trip/TripView`
- `ProfileEditor.kt` ← `Profile/EditProfileSheet`, `CitizenshipPicker`, `CompanionsView`, `AvatarCropSheet`
- `Countries.kt` ← `Countries/` (карта стран: фильтр-легенда, полный экран с зумом, компактный вид в мини-профиле); `WorldMap.kt` - только геометрия
- `Sheets.kt` ← остальные шторки (Auth, News, MyBookings, Info/*, Notifications, Compass, Schedule, Trip)
- `Media.kt` - полноэкранный просмотр фото
- `PhoneField.kt` ← `Core/DesignSystem/PhoneField` (чип страны + номер по маске, выбор страны); `PhoneInput.kt` ← `Core/Services/PhoneInput` + `PhoneCountry` (чистая логика, `PhoneInputTest`); `PhoneCountryData.kt` генерирует `TNAiOS/Scripts/gen-phone-countries.cjs` вместе со Swift-таблицей - руками не править. Страна по умолчанию: SIM → сеть → регион системы (на iOS только регион)

Правила: никаких эмодзи вместо иконок (только `sfIcon`), никаких моков в живом режиме (`Mock.*` только при `AppConfig.useMock`), состояние, которое видит UI, - только Compose state (`mutableStateOf`), иначе экран не перерисуется.

Версия приложения (TNA-114): `AppVersion.kt` ← `Core/Services/AppVersion.swift`, экраны - `AppUpdateScreens.kt` ← `Features/Update`. `Postgrest` шлёт `x-app-*` заголовки и на 426 дёргает `UpgradeSignal`; проверка - `AppModel.boot()` и `MainActivity.onStart`. Номер сборки для сервера - `BuildConfig.TNA_BUILD` (ГГММДД.ЧЧММ), поэтому `TNA_BUILD` в `scripts/build.sh` должен расти.

Видео на карточках карусели - `LoopingVideo.kt` (← `FeaturedVideoPolicy`, `LoopingVideo`, `TourVideoCache`): качаем только не по мобильной сети, играет одна видимая карточка и только когда каталог сверху.
