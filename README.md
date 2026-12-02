# GitFlow for Android

Мобильный Git-клиент для Android на базе Jetpack Compose и JGit.

---

## Настройка OAuth (`oauth.properties`)

Приложение поддерживает пять провайдеров:

| Провайдер     | Тип авторизации | Требует `oauth.properties` |
|---------------|-----------------|----------------------------|
| GitHub        | OAuth Device Flow (без секрета) | Да, только client id |
| GitLab        | OAuth 2.0 + PKCE, публичное приложение (без секрета) | Да, только client id |
| Bitbucket     | OAuth 2.0 + PKCE | Да |
| Gitea/Forgejo | Personal Access Token | Нет |
| Azure DevOps  | Personal Access Token | Нет |

Для **Gitea** и **Azure DevOps** никакая конфигурация сборки не нужна — пользователь вводит URL и PAT прямо в приложении.

---

### Шаг 1 — Создать файл `oauth.properties`

Скопируйте пример и заполните нужные провайдеры:

```bash
cp app/src/main/assets/oauth.properties.example \
   app/src/main/assets/oauth.properties
```

> **Важно:** `oauth.properties` уже добавлен в `.gitignore`. Никогда не коммитьте этот файл.
> Для GitHub и GitLab в нём только client id — секрет в APK не спрятать, поэтому вход устроен без него.
> Секрет нужен только Bitbucket.

---

### Шаг 2 — Зарегистрировать OAuth-приложение

#### GitHub

1. Откройте **GitHub → Settings → Developer settings → OAuth Apps → New OAuth App**
2. Заполните поля:
   - **Application name:** GitFlow Android (любое)
   - **Homepage URL:** любой URL
   - **Authorization callback URL:** `gitflow://oauth/callback` (Device Flow его не использует, но GitHub требует поле)
3. Отметьте **Enable Device Flow** и нажмите **Register application**
4. Скопируйте **Client ID**. Client Secret не нужен

В приложении вход показывает код: пользователь вводит его на `github.com/login/device`, приложение ждёт подтверждения.

```properties
github.client.id=Ov23liXXXXXXXXXXXXXX
```

---

#### GitLab

1. Откройте **GitLab → Preferences → Applications** (или для группы: **Group → Settings → Applications**)
2. Заполните поля:
   - **Name:** GitFlow Android
   - **Redirect URI:** `gitflow://oauth/callback`
   - **Confidential:** снимите галочку — приложение публичное, токен выдаётся по PKCE без секрета
   - **Scopes:** отметьте `read_user`, `read_repository`, `write_repository` и `api` (`api` — для вкладки «Уведомления»: чтение To-Do и отметка выполненным)
3. Нажмите **Save application**
4. Скопируйте **Application ID**. Secret не нужен

```properties
gitlab.client.id=xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx
```

---

#### Bitbucket

1. Откройте **Bitbucket → Personal settings → OAuth consumers → Add consumer**
2. Заполните поля:
   - **Name:** GitFlow Android
   - **Callback URL:** `gitflow://oauth/callback`
   - **Permissions:** отметьте `Account: Read`, `Repositories: Read`, `Repositories: Write`
3. Нажмите **Save**
4. Раскройте созданный consumer — скопируйте **Key** (→ client.id) и **Secret** (→ client.secret)

```properties
bitbucket.client.id=XXXXXXXXXXXXXXXXXXXX
bitbucket.client.secret=XXXXXXXXXXXXXXXXXXXXXXXXXXXXxxxx
```

---

### Шаг 3 — Итоговый файл

Заполните только те провайдеры, которые нужны. Незаполненные провайдеры просто не будут доступны в приложении.

```properties
# app/src/main/assets/oauth.properties

github.client.id=Ov23liXXXXXXXXXXXXXX

gitlab.client.id=xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx

bitbucket.client.id=XXXXXXXXXXXXXXXXXXXX
bitbucket.client.secret=XXXXXXXXXXXXXXXXXXXXXXXXXXXXxxxx
```

---

### Gitea / Forgejo и Azure DevOps

Эти провайдеры **не требуют регистрации приложения** и не используют `oauth.properties`.

Пользователь подключает аккаунт прямо в приложении:
**Настройки → Управление аккаунтами → [провайдер] → Подключить**

**Gitea/Forgejo:**
- URL экземпляра: `https://gitea.example.com`
- Имя пользователя: логин аккаунта
- PAT: создаётся в **User Settings → Applications → Generate Token** на вашем экземпляре; для вкладки «Уведомления» токену нужны права `read:notification` и `write:notification`

**Azure DevOps:**
- URL организации: `https://dev.azure.com/myorg`
- PAT: создаётся в **User Settings → Personal access tokens → New Token** (права: `Code: Read`)

---

## Порядок загрузки `oauth.properties`

`OAuthConfig` ищет учётные данные в следующем порядке:

1. `app/src/main/assets/oauth.properties` — основной способ для разработчиков
2. Переменные окружения (`GITHUB_CLIENT_ID`, `GITLAB_CLIENT_ID` и т.д.) — для CI/CD
3. `context.filesDir/oauth.properties` — для production-сборок без встроенных секретов

Переменные окружения для CI:

```
GITHUB_CLIENT_ID
GITLAB_CLIENT_ID
BITBUCKET_CLIENT_ID
BITBUCKET_CLIENT_SECRET
```

---

## Сборка

Проект собирается через **Android Studio**. Скриптов `gradlew` в репозитории нет — есть только
`gradle/wrapper/gradle-wrapper.properties` (Gradle 9.6.0, AGP 9.5.1). Android Studio скачивает
этот Gradle при синхронизации.

Минимальные требования: Android 8.0 (API 26), compileSdk 36, targetSdk 35.

### Тесты из консоли

Юнит-тесты (Robolectric + реальный JGit во временных папках) запускаются Gradle'ом, который
скачала Studio, и JDK из её комплекта:

```bash
JAVA_HOME="<Android Studio>/jbr" "<GRADLE_USER_HOME>/wrapper/dists/gradle-9.6.0-bin/<hash>/gradle-9.6.0/bin/gradle" :app:testDebugUnitTest
```

Первый запуск Robolectric скачивает `android-all` для SDK 34.

### Разрешение «Доступ ко всем файлам»

JGit работает с обычными путями к файлам, поэтому на Android 11+ для репозиториев вне папки
приложения (своя папка хранения, добавление существующего репозитория) нужно разрешение
`MANAGE_EXTERNAL_STORAGE`. Оно выдаётся в «Настройки → Разрешения → Доступ к файлам».
Публикация в Google Play с этим разрешением требует декларации.
