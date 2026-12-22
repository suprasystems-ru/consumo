# CONSUMO — личный учёт расходов и доходов

[English](#english) · [中文](#中文)

**CONSUMO** — минималистичный, быстрый и приватный офлайн-учёт личных финансов для Android в стиле тёмного индустриального UI. Без аккаунтов, без рекламы и без интернета для работы: все данные хранятся только на вашем устройстве.

## Возможности

- **Журнал операций.** Мгновенное добавление расхода или дохода: сумма, категория, дата и время, комментарий. Редактирование и удаление с отменой одним нажатием (снэкбар «Отменить»).
- **Иерархические категории и группы.** Неограниченная вложенность: группа → подгруппа → категория. Любую категорию можно сделать группой, переложить в другого родителя, отправить в архив.
- **Приватность.** Никаких серверов и аккаунтов. Всё хранится локально в SQLite (Room) внутри приложения.
- **Пиктограммы.** Полный набор Unicode-эмодзи (более 1800) с группами — каждая категория выглядит узнаваемо.
- **Аналитика.** Иерархическое дерево расходов и доходов: суммы и доли агрегируются снизу вверх по категориям, группам и подгруппам. Группы сворачиваются и разворачиваются, по умолчанию видны только группы верхнего уровня.
- **Гибкая фильтрация.** Один модальный фильтр: период (сегодня, неделя, месяц, произвольный диапазон, за всё время) и мультивыбор групп и категорий любого уровня с чекбоксами — отметка родителя автоматически отмечает всех потомков.
- **Резервные копии.** В меню «Резервное копирование» можно выбрать, что сохранить: только категории, только журнал или всё вместе. Экспорт в файл SQLite через системный файловый менеджер и импорт с проверкой целостности — данные можно перенести на другое устройство.
- **Сохранность данных.** При обновлении или переустановке APK пользовательские данные сохраняются.
- **Виджет на рабочий стол.** Быстрый ввод расхода или дохода без открытия приложения.
- **Три языка интерфейса.** Русский, английский, китайский — переключение в настройках (бургер-меню).
- **Проверка обновлений.** Кнопка в меню проверяет релизы на GitHub и предлагает скачать и установить новую версию.

## Преимущества

- **Быстро.** Запись добавляется в три касания; интерфейс работает целиком офлайн.
- **Легко.** Один APK, без зависимостей, без аккаунтов и лишних разрешений.
- **Прозрачно.** Открытый код (MIT), понятная структура данных SQLite, экспорт и импорт бэкапов без привязки к сервису.
- **Наглядно.** Иерархическая аналитика сразу показывает, куда уходят деньги — по группам и категориям любого уровня.
- **Бережно к данным.** Постоянный идентификатор приложения и постоянный файл базы: обновления не стирают историю.

## Установка

1. Скачайте последний `CONSUMO-prod-1.3.0.apk` из раздела [Releases](https://github.com/suprasystems-ru/consumo/releases).
2. Разрешите установку из неизвестных источников и установите APK.
3. Сборка из исходников: `gradlew.bat assembleRelease` (Android SDK 35, JDK 17).

## Технологии

Kotlin, Jetpack Compose, Material 3, Room (SQLite), Glance (виджет), coroutines/StateFlow, SAF для бэкапов.

## Поддержка

Не забудьте поставить звезду проекту на GitHub ⭐

---

## English

**CONSUMO** is a minimalist, fast and private offline personal-finance tracker for Android with a dark industrial UI. No accounts, no ads, no internet needed — all data stays on your device.

### Features

- **Ledger.** Add an expense or income in seconds: amount, category, date and time, comment. Edit and delete with one-tap undo (snackbar).
- **Hierarchical categories and groups.** Unlimited nesting: group → subgroup → category. Any category can become a group, be moved under another parent or archived.
- **Privacy.** No servers, no accounts. Everything is stored locally in SQLite (Room).
- **Icons.** A full Unicode emoji set (1800+) organized in groups.
- **Analytics.** A hierarchical tree of expenses and incomes: amounts and shares roll up through categories, groups and subgroups. Groups collapse and expand; only top-level groups are shown by default.
- **Flexible filtering.** A single modal filter: period (today, week, month, custom range, all time) plus multi-select of groups and categories at any depth with checkboxes — checking a parent checks all its descendants.
- **Backups.** In the «Backup» menu choose what to save: categories only, journal only, or both. Export to an SQLite file via the system file picker and import with integrity checks.
- **Data safety.** User data survives APK updates and reinstall.
- **Home-screen widget.** Quick-add an expense or income without opening the app.
- **Three languages.** Russian, English, Chinese — switchable in Settings (burger menu).
- **Update check.** The menu button checks GitHub releases and offers to download and install a new version.

### Why CONSUMO

- **Fast.** Add a record in three taps; the UI works fully offline.
- **Simple.** One APK, no dependencies, no accounts, no unnecessary permissions.
- **Transparent.** Open source (MIT), readable SQLite schema, backup export/import with no vendor lock-in.
- **Insightful.** Hierarchical analytics instantly shows where money goes, by groups and categories of any depth.
- **Data-safe.** Stable application id and database file: updates never wipe your history.

### Install

1. Download the latest `CONSUMO-prod-1.2.3.apk` from [Releases](https://github.com/suprasystems-ru/consumo/releases).
2. Allow installation from unknown sources and install the APK.
3. Building from source: `gradlew.bat assembleRelease` (Android SDK 35, JDK 17).

### Tech

Kotlin, Jetpack Compose, Material 3, Room (SQLite), Glance (widget), coroutines/StateFlow, Storage Access Framework for backups.

### Support

Please star the project on GitHub ⭐

---

## 中文

**CONSUMO** 是一款极简、快速、注重隐私的安卓离线个人记账应用，采用深色工业风界面。无需账号、无广告、无需联网 —— 所有数据仅保存在您的设备上。

### 功能

- **账本。** 三秒记一笔：金额、分类、日期时间、备注。可编辑、删除，并支持一键撤销（Snackbar）。
- **层级分类与分组。** 无限嵌套：分组 → 子分组 → 分类。任何分类都可转为分组、移动到其他父级或归档。
- **隐私。** 无服务器、无账号，所有数据本地存储在 SQLite (Room) 中。
- **图标。** 完整 Unicode 表情符号集（1800+），按组分类。
- **分析。** 收入与支出的层级树：金额和占比自下而上汇总到分类、分组和子分组。分组可折叠和展开，默认只显示顶级分组。
- **灵活筛选。** 单一筛选弹窗：周期（今天、本周、本月、自定义区间、全部时间）以及任意层级分组和分类的复选多选 —— 勾选父级会自动勾选所有子级。
- **备份。** 在「备份」菜单中选择要保存的内容：仅分类、仅日志或全部。通过系统文件选择器导出为 SQLite 文件，并可校验后导入。
- **数据安全。** 升级或重新安装 APK 后，用户数据保持不变。
- **桌面小组件。** 无需打开应用即可快速记账。
- **三种语言。** 俄语、英语、中文 —— 在设置（菜单）中切换。
- **检查更新。** 菜单按钮会检查 GitHub 发布页，并提示下载安装新版本。

### 优势

- **快速。** 三次点击完成记账，界面完全离线可用。
- **简洁。** 单个 APK，无额外依赖、无账号、无多余权限。
- **透明。** 开源（MIT 许可），SQLite 结构清晰，备份自由导出导入，不锁定用户。
- **直观。** 层级分析一眼看清钱花在哪里 —— 按任意深度分组与分类汇总。
- **数据无忧。** 稳定的应用标识与数据库文件，升级不会清空历史记录。

### 安装

1. 从 [Releases](https://github.com/suprasystems-ru/consumo/releases) 下载最新的 `CONSUMO-prod-1.2.3.apk`。
2. 允许从未知来源安装并安装 APK。
3. 从源码构建：`gradlew.bat assembleRelease`（Android SDK 35，JDK 17）。

### 技术

Kotlin、Jetpack Compose、Material 3、Room (SQLite)、Glance（小组件）、协程/StateFlow、存储访问框架（备份）。

### 支持

欢迎在 GitHub 上给项目加星 ⭐