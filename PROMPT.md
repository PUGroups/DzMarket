# PROJECT: DZ MARKET INTELLIGENCE (v2)

Native Android E-commerce & Digital Products Intelligence Application

Act as a senior Android developer, Kotlin architect, data engineer, AI engineer, database designer, and UI/UX designer.

Build a complete, professional, native Android application called DZ Market Intelligence.

IMPORTANT:
This project MUST be a native Android application developed using Kotlin.

DO NOT build:

- HTML application.
- CSS application.
- JavaScript frontend.
- React application.
- Flutter application.
- WebView-based application.
- Website disguised as an Android application.

The entire Android user interface must be implemented natively using Kotlin and Jetpack Compose.

Only exception: a hidden, off-screen WebView may be used as a rendering engine for permitted data collection (section 12). It is never shown to the user and never used for any application screen.

---

## 0. CURRENT PROJECT STATE (read first, then continue; do NOT restart)

A real Android Studio project already exists (single Gradle module `app`, package `com.dz.market`). All 9 phases are built; what remains is testing on a real phone and a signed release:

- Clean Architecture packages: core/{database, network, designsystem, navigation}, domain, data, feature/*.
- Hilt, Room v1, Navigation Compose, WorkManager (HiltWorkerFactory), Material 3 dark/light theme.
- 16 navigation destinations (the 15 required screens + Source Monitor): bottom bar + modal drawer on phones, permanent drawer on wide screens. Arabic (RTL), French, English strings.
- Room entities: products, price_history (append-only), watchlists, notifications, plus the Source Monitor tables.
- Dashboard reads real counts from the database and shows source health.
- Source Monitor module (section 18) is integrated and scheduled every 12 hours. Each source can use fetch mode HTTP or RENDERED (hidden WebView, core/network/WebViewRenderer).
- Unit tests (PriceMath, ChangeDetector, Money, ProfitEstimate, PriceStats, PriceCsvParser, ProductFilter), one Compose UI test, GitHub Actions workflow (section 20).
- Phase 2 (DONE): physical and digital product screens (add, edit, archive, search, category filter, 5 sorts, image from URL), localized category names (ar/fr/en), digital license/offer fields (resale never assumed), extra Room tables (suppliers, digital_vendors, marketplaces, listings, offers, licenses) with DAOs but no UI yet.
- Phase 3: price-history screen with a native Canvas chart (no third-party chart library), ranges 24h/7d/30d/90d/6m/12m/custom, min/max/avg/change, anomaly detection (sudden jump, MAD outlier), manual price entry, CSV import. Products are archived, never deleted, so history is kept.
- Phase 4 (DONE): physical and digital profit calculators (`domain/calculator`, pure Kotlin + BigDecimal), every amount in its own currency (DZD/EUR/USD), exchange rates read from Awras (AwrasRates, RatesUpdater: credited with a link, jumps over 25% refused) or typed by the user, which stops the automatic update (append-only table, OFFICIAL = bank and PARALLEL = Square kept separate, no default rate; RatesCard on the dashboard and in the calculator shows EUR and USD side by side with one edit dialog), prefill from a product, saved calculations (open/delete). Products now have an editable currency.
- Phase 5 (first part): a marketplace catalog (28 sites from section 5) is seeded on first launch with a default policy (AUTO_PROBE / API_KEY_REQUIRED / MANUAL_ONLY). AUTO_PROBE sites get one polite home-page probe that records the real status (ACTIVE / REACHABLE / BLOCKED / DISALLOWED_BY_ROBOTS / ERROR). A generic extractor reads schema.org JSON-LD and microdata, or user-supplied selectors, into discovered_listings (with an append-only price table). The Discovery screen lists collected items and can turn one into a product. The change detector also flags a drop or a method change in extraction. Official API: Envato Market search (user token). Etsy and Udemy APIs are not built.
- Phase 5 (second part, DONE): standing user rule: ALWAYS verify that sources give real information. (1) The Algerian sites were opened and their robots.txt and terms read on 2026-12-24; results in docs/SITES.md and MarketplaceSeeder.reviews. Ouedkniss and Kloufi FORBID automatic extraction: never add a connector for them without written permission; listings enter through Android Share, manual entry or CSV. (2) Every check classifies each price (PriceSanity: fake, ambiguous, sudden jump) and never stores an untrusted one, opens 2 sample listing pages to match the price (DetailVerifier), and gives the source a verdict (CONFIRMED / UNPROVEN / STALE / SUSPECT / NO_DATA). (3) Goods-type monitoring (section 19) with a rule per source. (4) PriceCardExtractor finds items by price + currency, without CSS classes. The digital sites were reviewed too: only itch.io may be collected automatically. On 2026-12-25 the terms page of Dlaladz was found (it forbids automated tools), so its connector was removed; Fiverr and the 3 trend tools were reviewed and stay manual. Automatic collection: Websoog, itch.io and seven Algerian shops added on 2026-12-25 (docs/SITES.md), names, prices, links and the image URL shown from the shop itself; no images from sites in MarketplaceSeeder.FACTS_ONLY (Proxima, terms art. 12). Every source can be edited (SourceDialog, SourceInput): method AUTO, JSON (public JSON address, dot paths, Shopify and WooCommerce presets) or JS (hidden WebView), optional selectors for name, image, price and link ("img@data-src" reads an attribute), and a Try button that shows real results before saving. SourceFetcher applies terms and robots.txt to both the monitor and Try. Preferred order: public JSON, then JSON-LD / HTML, then JavaScript last. Review any new shop first with the "Review new sources" workflow. ReferencePrices gives the median price of a searched product across shops from observed prices only.
- Room is version 4 (MIGRATION_3_4 adds supplier_offers and watchlist_items; MIGRATION_1_2 also accepts both old shapes of version 1; MIGRATION_2_3 adds site reviews, listing quality, goods rules and observations). The exported schema is in `app/schemas`. Every later schema change needs a new version, a Migration, a test in MigrationTest and the exported schema committed (CI prints a warning if it is missing).
- A source with an unacknowledged CRITICAL event is paused: no scheduled checks and no saved listings until the user acknowledges it. "Check now" still works.
- Prices in different currencies are never compared, charted or averaged together.
- Phases 6-8 (DONE): comparison (up to 10), suppliers with offers ranked in DZD, competition analysis (TitleMatch + CompetitionAnalyzer; null level = no data), watchlists with target price, notifications (MarketAlerts writes to the table first), reports (PDF drawn natively, xlsx and CSV written without libraries), trends from the app's own listings (needs 2 weeks of history), AI analyst (Anthropic or any OpenAI-compatible service, user's key, the exact data sent is visible), keys encrypted with Android Keystore (SecretStore), settings in DataStore, backup/restore of the database file.
- Phase 9: launcher icon, scrollable drawer, content descriptions, CI also builds the minified release. Emulator test (.github/workflows/device-test.yml, Android 14, started manually): opens every screen in Arabic, in dark theme and in French with screenshots, fails on a control without a label, searches a live reference price, prints cold start time, checks Keystore encryption, the Arabic PDF and live extraction from the permitted sources. NOT done: a real phone, a manual TalkBack pass, performance on a real phone, AI analyst and Envato search with real keys. Wrap amounts, URLs and Latin names with MoneyFormat / Bidi so Arabic lines keep their order. Always push finished work to `main`. Monitor messages are stored as a code plus values (feature/sourcemonitor/domain/Finding.kt) and translated when shown: never store finished sentences.
- Room and Compose tests run on the JVM with Robolectric (typing inside an AlertDialog does not idle there: test dialogs through the ViewModel).

- Decision: collection is on-device only. There is no backend.

Rules for continuing:

- Always push finished work to the `main` branch (user rule).
- Always verify that every source gives real information before relying on it (user rule).
- Logo: price tag with rising bars, sources in docs/logo.svg and app/src/main/res/drawable/ic_l*.xml.
- Read the existing code before changing it. Extend it; do not rewrite working parts.
- Keep package structure, naming and the version catalog (`gradle/libs.versions.toml`).
- Every database change needs a Room Migration and an exported schema. Never use `fallbackToDestructiveMigration`.
- Deliver one phase at a time (section 21), compiling and tested, before starting the next.
- Never add fake buttons or fake data.

---

## 1. ANDROID TECHNOLOGY STACK

Use:

- Programming Language: Kotlin.
- UI Framework: Jetpack Compose.
- Design System: Material 3.
- Architecture: Clean Architecture + MVVM.
- Dependency Injection: Hilt.
- Navigation: Navigation Compose.
- Local Database: Room.
- Background Processing: WorkManager.
- Networking: Retrofit + OkHttp.
- Serialization: Kotlinx Serialization.
- Asynchronous Operations: Kotlin Coroutines + Flow.
- Image Loading: Coil.
- Charts: Native Compose-compatible chart library.
- Preferences: DataStore.
- HTML parsing (structure analysis only): Jsoup.
- Testing: JUnit, MockK, and Compose UI Testing.

Use Gradle Kotlin DSL and a version catalog.

Target modern Android devices while maintaining compatibility with older Android versions where practical (minSdk 24).

The application must work offline for previously saved products and cached research data.

---

## 2. APPLICATION PURPOSE

Build an intelligent commercial research application specialized in the Algerian market.

The application must analyze both:

A. Physical products.
B. Digital products.

It must discover commercial opportunities, monitor prices, compare suppliers, analyze competitors, calculate profit margins, preserve historical market data, and monitor the health of its own data sources.

---

## 3. PHYSICAL PRODUCT RESEARCH

Support:

- Smartphones.
- Computer hardware.
- Electronics.
- Gaming accessories.
- Home appliances.
- Furniture.
- Clothing.
- Automotive accessories.
- Spare parts.
- Tools.
- Baby products.
- Kitchen equipment.
- Beauty products.
- Sports equipment.
- Industrial products.
- Agricultural products.
- Other physical goods.

For each product store:

- Name.
- Images.
- Category.
- Brand.
- Model.
- Selling price.
- Supplier price.
- Shipping cost.
- Estimated profit.
- Profit margin.
- Competition level.
- Supplier information.
- Source URL.
- Availability.
- Historical prices.
- Last verification date.
- Data origin (verified / imported / manual / estimated).

Store money as integer minor units (centimes), never as floating point.

---

## 4. DIGITAL PRODUCT RESEARCH

Create a dedicated digital-products module.

Support:

- Software.
- Mobile applications.
- SaaS.
- WordPress themes and plugins.
- Shopify themes.
- Website templates.
- HTML templates.
- UI/UX assets.
- Graphic design resources.
- Fonts and icons.
- E-books.
- Online courses.
- Programming courses.
- 3D models.
- Game assets.
- Unity and Unreal Engine assets.
- Audio and video assets.
- AI tools.
- Hosting and domains.
- Digital marketing services.
- Other downloadable products.

Track:

- Official product price.
- Subscription fees.
- Renewal fees.
- License type.
- Commercial usage permissions.
- Reselling permissions.
- Affiliate opportunities.
- Vendor information.
- Historical prices.
- Market demand indicators.
- Competition.
- Geographic availability.

Never assume that a digital license permits resale or redistribution.

---

## 5. MARKETPLACE SOURCES

Create modular source connectors for:

Algerian marketplaces:

https://www.ouedkniss.com/
https://www.kloufi.com/
https://dlaladz.com/
https://www.bazaria.co/
https://www.facebook.com/marketplace/
https://www.jumia.dz/
https://batolis.com/
https://alger-bazar.com/
https://websoog.com/
https://www.homecenter.dz/

Digital marketplaces:

https://codecanyon.net/
https://themeforest.net/
https://elements.envato.com/
https://www.creativefabrica.com/
https://creativemarket.com/
https://gumroad.com/
https://www.etsy.com/
https://www.udemy.com/
https://www.skillshare.com/
https://www.fiverr.com/
https://www.producthunt.com/
https://www.appsumo.com/
https://itch.io/
https://assetstore.unity.com/
https://www.unrealengine.com/marketplace/

Trend sources:

https://trends.google.com/trends/explore?geo=DZ
https://www.facebook.com/ads/library/
https://ads.tiktok.com/business/creativecenter/

IMPORTANT:
Use official APIs or permitted data access methods.
Do not bypass website protections (captchas, bot challenges, rate limits, logins, paywalls, robots.txt).
Respect robots.txt and each site's terms. Use an honest, identifying User-Agent with a contact address. Never spoof a browser.
Provide manual URL entry and CSV import when automatic collection is unavailable.
Sites that load data through JavaScript may use the hidden-WebView renderer (section 12) when robots.txt and the terms allow it. Sites that require login (for example Facebook Marketplace) stay official-API, manual-entry or CSV only.
Never invent product prices or sales data.

Connectors run on the phone (section 12). Every connector implements one interface and reports its own status: ACTIVE, DEGRADED, BLOCKED, DISALLOWED_BY_ROBOTS, MANUAL_ONLY.

---

## 6. HISTORICAL PRICE TRACKING

Create a dedicated price-history system.

Never overwrite or delete historical prices. The price-history DAO exposes insert and read operations only.

Record:

- Product ID.
- Source ID.
- Price (integer minor units).
- Currency.
- Date and time.
- Seller.
- Product availability.
- Original URL.
- Previous price.
- Percentage change.
- Verification status.

Create interactive historical charts.

Support:

- 24 hours.
- 7 days.
- 30 days.
- 90 days.
- 6 months.
- 12 months.
- Custom date ranges.

Detect:

- Price increases.
- Price decreases.
- Lowest prices.
- Highest prices.
- Average prices.
- Unusual price movements.

---

## 7. PROFIT CALCULATOR

Physical product calculator:

- Purchase price.
- Selling price.
- Advertising.
- Shipping.
- Packaging.
- Payment fees.
- Returns.
- Refused deliveries.
- Other expenses.

Digital product calculator:

- Acquisition costs.
- Licenses.
- Subscriptions.
- Platform commissions.
- Payment fees.
- Marketing costs.
- Hosting.
- Refunds.
- Recurring revenue.

Calculate:

- Gross profit.
- Net profit.
- Profit margin.
- Break-even price.
- Maximum advertising cost.
- Monthly and annual recurring revenue.

Support DZD, EUR, and USD. Keep the calculation logic in pure Kotlin functions with unit tests for every formula.

---

## 8. COMPETITION ANALYSIS

Analyze:

- Number of competing listings.
- Number of sellers.
- Price distribution.
- Average price.
- Product availability.
- Advertising activity when measurable.
- Search interest.
- Historical price movements.
- Market saturation.

Competition levels:

- Very Low.
- Low.
- Medium.
- High.
- Very High.

Do not confuse listing counts with actual sales volumes.

---

## 9. AI MARKET ANALYST

Integrate an AI assistant capable of:

- Analyzing products.
- Comparing products.
- Identifying market opportunities.
- Evaluating competition.
- Calculating estimated profitability.
- Explaining historical price changes.
- Suggesting alternative products.
- Generating research reports.

Support Arabic, Algerian Darija, French, and English.

Clearly distinguish verified information from estimates.

The AI is called directly from the phone with the user's own API key, entered in Settings and stored encrypted on the device. No AI key inside the APK. Send only the data needed for the question, and label every estimate.

---

## 10. NATIVE ANDROID UI

Build all screens using Jetpack Compose.

Main navigation:

1. Dashboard.
2. Physical Products.
3. Digital Products.
4. Trending Products.
5. Product Discovery.
6. Price History.
7. Price Comparison.
8. Suppliers.
9. Competition Analysis.
10. Profit Calculator.
11. AI Analyst.
12. Watchlists.
13. Notifications.
14. Reports.
15. Settings.
16. Source Monitor (section 18).

Design requirements:

- Premium Material 3 interface.
- Professional dark theme.
- Light theme.
- Arabic RTL support.
- French localization.
- Optional English localization.
- Responsive layouts.
- Smooth animations.
- Native bottom navigation.
- Navigation drawer for expanded layouts.
- Interactive Compose charts.
- Product images and cards.
- Advanced search.
- Filtering and sorting.
- Category names localized in Arabic, French and English.

The application must feel like a professional financial intelligence application.

---

## 11. LOCAL DATABASE

Use Room Database.

Create entities for:

- Products.
- Categories.
- Marketplaces.
- Listings.
- Suppliers.
- Digital vendors.
- Offers.
- Licenses.
- Price history.
- Competitors.
- Trend observations.
- Exchange rates.
- Profit calculations.
- Watchlists and watchlist items.
- Notifications.
- Reports.
- Monitored sources, selector rules, source snapshots, source change events (section 18).
- Source category rules and category observations (section 19).

Implement:

- DAO interfaces.
- Repository pattern.
- Database migrations with exported schemas and migration tests.
- Flow-based reactive queries.
- Local caching.
- Offline-first architecture.
- Pruning of old source snapshots (keep the latest 30 per source); price history is never pruned.

---

## 12. ON-DEVICE COLLECTION (NO BACKEND)

DECISION: all data collection, analysis and storage run on the phone. Do NOT build FastAPI, PostgreSQL, Redis or any server component.

- Connectors run inside the app through WorkManager + OkHttp (+ Jsoup for permitted HTML) or Retrofit for official APIs.
- Constraints: network required; user option "Wi-Fi only"; skip when battery is low; per-source minimum interval and a daily request budget; exponential backoff; stop a source on 403/429/captcha.
- Respect Android background limits (Doze, minimum 15-minute periodic interval); never promise exact schedules.
- Official API keys are entered by the user in Settings and stored encrypted on the device (Android Keystore / EncryptedSharedPreferences). Never bundle a key in the APK, the repository or the CI.
- Sources that need JavaScript rendering may be fetched through a hidden off-screen WebView (class WebViewRenderer): JavaScript on, images blocked, no file access, http(s) only, honest User-Agent suffix, timeout, optional wait-for selector, destroyed after each page. It must never solve captchas, spoof a browser, reuse the user's logins or bypass any challenge: a challenge page is detected and reported as BLOCKED.
- Sources that require a login (for example Facebook Marketplace) stay manual-entry or CSV only.
- No cloud sync: provide full backup and restore (export/import of the database as a file) so data survives a phone change.
- The app already works offline-first; the network is only used by connectors.
- A backend may be reconsidered later only if the user asks for it.

---

## 13. PRODUCT COMPARISON

Allow comparison of up to 10 products.

Display:

- Product images.
- Selling prices.
- Supplier prices.
- Historical prices.
- Profit margins.
- Competition.
- Demand indicators.
- Availability.
- Data confidence.
- Licensing information.

Support physical and digital product comparisons.

---

## 14. AUTOMATIC ALERTS

Use WorkManager for scheduled synchronization and monitoring where appropriate.

Notify users about:

- Price changes.
- New products.
- Supplier offers.
- Competitor changes.
- Trending products.
- Availability changes.
- Subscription price changes.
- License changes.
- Source structure changes and blocked sources (section 18).
- Source content-type drift (section 19).

Respect Android background execution limitations. Request POST_NOTIFICATIONS at runtime on Android 13+.

---

## 15. EXPORT AND REPORTS

Generate:

- PDF reports.
- CSV files.
- Excel-compatible exports.

Reports must include price history, sources, competition, supplier comparisons, profit calculations, data confidence, and source health.

---

## 16. PROJECT STRUCTURE

Organize the Kotlin project into modular packages:

app/
core/
database/
network/
datastore/
common/
designsystem/
navigation/
domain/
data/
feature/
dashboard/
physicalproducts/
digitalproducts/
discovery/
trends/
pricehistory/
comparison/
suppliers/
competition/
calculator/
aiassistant/
watchlists/
notifications/
reports/
settings/
sourcemonitor/ (domain, data, worker, ui)

.github/workflows/android.yml

Use clean separation between UI, domain logic, and data sources.

---

## 17. DEVELOPMENT REQUIREMENTS

Build a real Android Studio project.

Deliver:

- Complete Kotlin source code.
- Gradle Kotlin DSL files.
- Android manifest.
- Room entities and DAOs.
- Repositories.
- ViewModels.
- Compose screens.
- Navigation.
- Networking layer.
- Background workers.
- Database migrations.
- Unit tests.
- UI tests.
- Build instructions.
- APK generation instructions.
- GitHub Actions workflow.

Do not produce pseudocode instead of implementation.

Do not use HTML or WebView for application screens.

Every button must work.
Every calculator must calculate correctly.
Every chart must use actual data.
Every database operation must persist correctly.

---

## 18. SOURCE CHANGE MONITOR

Purpose: tell the user when a source website changed in a way that may break data collection, before bad data enters the database.

Each monitored source has: URL, check interval (default 12 h), fetch mode (HTTP, or RENDERED through the hidden WebView with an optional wait-for selector), CSS selector rules (name, selector, optional attribute, expected value type: PRICE / TEXT / URL / IMAGE), and a health score from 0 to 100.

On each check, create a snapshot (fingerprint) and compare it with the previous one:

- HTTP status, final URL after redirects, response size.
- DOM skeleton: set of tag paths (depth-limited), hashed.
- Stable CSS class names (ignore auto-generated names such as css-xxxx, sc-xxxx, jss123).
- Selector health: match count and number of valid values per rule.
- Embedded data schema: key paths of JSON-LD, `__NEXT_DATA__` / `__NUXT_DATA__`, and API JSON responses.
- Script hosts, `meta generator`, robots.txt hash.

Findings and severities:

| Finding | Severity |
|---|---|
| Selector that returned valid values now returns none | CRITICAL |
| Blocked: HTTP 403/429/503, captcha, bot challenge | CRITICAL (report only) |
| robots.txt disallows the path | CRITICAL (do not fetch) |
| Selector valid results drop by more than 50% | MAJOR |
| DOM structure similarity below 70% | MAJOR |
| Stable class names similarity below 60% | MAJOR |
| Embedded JSON / JSON-LD / API fields disappeared | MAJOR |
| Page size drops by more than 60% (content now rendered by JavaScript) | MAJOR |
| Redirect to a different domain, HTTP 4xx/5xx | MAJOR |
| Minor structure drift, platform or script change, robots.txt changed | MINOR |

Rules:

- When a source is blocked or disallowed, only report it and suggest an official API, manual URL entry, or CSV import. Never try to evade the protection.
- When a source is CRITICAL, pause automatic data collection for that source until the user acknowledges the event or fixes the rules, so no bad prices are saved.
- Notify the user for MAJOR and CRITICAL findings. Keep a change-event log with an "acknowledged" state.
- UI: source list with health bar and "check now", add-source dialog, change-event log, dashboard health card.
- All comparison logic is pure Kotlin with unit tests (identical page, renamed class, captcha page, HTTP 403, generated class names ignored).

---

## 19. GOODS-TYPE (CATEGORY) MONITORING

Purpose: detect when a source stops showing the kind of goods we expect, even if the page structure did not change (for example a "Smartphones" section that now lists other items, or a removed or merged section).

Per source (and per monitored section URL) the user defines:

- Expected product kind and category (from the category enums).
- Include keywords and known brands/models (for example Samsung, iPhone, Redmi).
- Optional exclude keywords.

On each check, extract listing titles with the existing selector rules and compute:

- Match ratio: share of titles that match the expected category.
- Category distribution of the listings (share per category).
- Breadcrumb / section heading, compared with the previous snapshot.
- Number of listings on the page.

Alerts:

- Match ratio dropped sharply (for example from 85% to below 50%) → "section content changed".
- Breadcrumb or section heading changed, or the section disappeared.
- Category distribution drifted beyond a threshold, or a large share of unrelated or spam listings appeared.

Implementation notes:

- Local text matching only; no AI needed and no extra network calls.
- Normalize Arabic (diacritics, alef and taa-marbuta variants), French accents, and Latin text; support Arabic, French and Darija written in Latin letters.
- Store observations in Room so the user can see the drift over time.
- Findings use the same severity levels, change-event log, notifications and health score as section 18.
- Never treat listing counts as sales volume.

---

## 20. CI/CD: GITHUB ACTIONS

Provide `.github/workflows/android.yml`:

- Triggers: push (main/master), pull requests, version tags `v*`, manual dispatch.
- JDK 17, Gradle set up through `gradle/actions/setup-gradle` with an explicit Gradle version, so the build does not depend on a committed wrapper jar.
- Job 1: unit tests and lint, with reports uploaded as artifacts.
- Job 2: debug APK, only when asked for in the manual run.
- Job 3: signed release APK (artifact `dz-market-release`), versionCode = run number; tags `v*` also create a GitHub Release.
- Owner decision (2026-12-26): NO build on commits. Workflows run only manually or on a `v*` tag; the emulator test is manual only. The owner tests on a real phone and reports errors. Start one build when a batch of work is finished.
- Google Play: compileSdk/targetSdk 36 (required for new apps and updates since 2026-08-31), AGP 8.11.1 with Gradle 8.13. Every release run builds the APK and a signed AAB (`dz-market-play-N.aab`) and checks target level, 16 KB alignment and signature.
- Never start a build unless the owner asks: he runs it by publishing the tag; give him tag, title and description.
- Keep the APK small: no unused libraries, app languages only (en, ar, fr), image cache capped at 30 MB.
- Concurrency group that cancels outdated runs. Least-privilege permissions.
- Owner decision (2026-12-25): the release keystore and its password are embedded in `.github/workflows/android.yml` because the repository is private, so every release has the same signature and installs as an update. Never replace that key; CI fails if the certificate changes. Remove it (and its history) before ever making the repository public. API keys still never go into the APK, the repository or CI. `app/build.gradle.kts` reads signing values from environment variables.
- Document the steps in BUILD.md.

---

## 21. DELIVERY PHASES

Build incrementally. Finish, compile and test each phase before the next. After each phase, list what works, what is not built yet, and any assumptions.

- Phase 1 (DONE): architecture, Room v1, navigation, dashboard, Source Monitor (section 18), CI.
- Phase 2 (DONE): physical and digital product screens (add, edit, delete, search, filter, sort, images), localized category names, remaining Room entities (categories, marketplaces, listings, suppliers, vendors, offers, licenses) with migrations.
- Phase 3 (DONE): price history screen with real interactive charts, ranges, lowest/highest/average and anomaly detection; manual price entry and CSV import.
- Phase 4 (DONE): profit calculators (physical and digital, DZD/EUR/USD) with unit tests; exchange-rate table.
- Phase 5 (DONE): goods-type monitoring (section 19); on-device connector framework (WorkManager, per-source limits, status reporting) with manual URL entry and CSV import; first 3 to 5 sources chosen by the user.
- Phase 6 (DONE): price comparison (up to 10 products), suppliers, competition analysis, watchlists, notifications screen.
- Phase 7 (DONE): reports and exports (PDF, CSV, Excel-compatible).
- Phase 8 (DONE): encrypted storage for the user's API keys, AI analyst (user's own key), trends from permitted sources, database backup and restore.
- Phase 9 (PARTLY DONE, see section 0): polish, accessibility, performance, instrumented tests, release.

---

FINAL OBJECTIVE:

Create a powerful native Kotlin Android application that acts as a complete Algerian physical and digital product market intelligence system, with historical price tracking, supplier research, competitor analysis, product discovery, AI assistance, accurate profit calculations, and a built-in monitor that warns when a source website changes its structure or the type of goods it shows.
