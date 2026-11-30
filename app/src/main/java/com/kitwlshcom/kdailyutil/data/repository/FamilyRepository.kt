package com.kitwlshcom.kdailyutil.data.repository

import android.content.Context
import android.util.Log
import com.kitwlshcom.kdailyutil.BuildConfig
import com.kitwlshcom.kdailyutil.R
import com.kitwlshcom.kdailyutil.data.ai.AiTrialConfig
import com.kitwlshcom.kdailyutil.data.model.FamilyApp
import com.kitwlshcom.kdailyutil.data.remote.GeminiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * K-시리즈 자매앱 **동적 레지스트리** 로더. (2026-07-29, 표준 = doc/KLOTTO_CONNECT_HANDOFF.md §8)
 *
 * 자매앱 목록을 앱에 하드코딩하지 않고 원격 `family.json`에서 받아 렌더하므로,
 * **신규 자매앱 추가 = JSON 한 줄 편집 → 전 앱 즉시 반영(재빌드·재배포 없음)**.
 *
 * 폴백 순서(§8-4): 신선한 캐시 → 원격 → last-good 캐시(오래돼도) → 번들 기본값(`res/raw/family.json`).
 * `korean_quiz_data`를 raw로 받는 [QuizRepository] 패턴과 동일하다.
 *
 * ⚠️ 유일한 컴파일타임 제약은 `<queries>`(§8-5): 매니페스트에 없는 패키지는 설치 감지·직접 실행이
 * 불가하므로 **스토어 이동만** 동작한다(기능적으로 충분). 예약 패키지를 미리 선언해 두는 것으로 완화.
 */
object FamilyRepository {

    private const val TAG = "FamilyRepository"

    /** 원격 레지스트리(§8-2). **자기 소유 레포만** 사용한다. */
    private const val REMOTE_URL =
        "https://raw.githubusercontent.com/kitwlsh/k-series-config/main/family.json"

    /** last-good 캐시 파일 */
    private const val CACHE_FILE = "family_config.json"

    /** 이 시간 안에는 캐시를 그대로 쓴다(앱 열 때마다 네트워크 때리지 않도록). */
    private const val REFRESH_INTERVAL_MS = 6L * 60 * 60 * 1000

    /** 레지스트리 오염/실수 대비 방어적 상한 */
    private const val MAX_APPS = 20

    /**
     * 응답 본문 상한. 이 JSON은 정상적으로 수 KB(현재 ~3.5KB)이므로 256KB면 충분히 넉넉하다.
     * 무제한으로 읽으면 잘못된 응답 하나(오류 페이지·프록시 간섭 등)로 메모리를 다 쓸 수 있다.
     * ⚠️ 상한은 **읽는 도중에** 적용해야 한다 — 다 읽은 뒤 크기를 검사하면 이미 메모리에 올라와 있다.
     */
    private const val MAX_BODY_BYTES = 256 * 1024

    /** 아는 스키마 버전. 더 높은 버전이 와도 아는 필드만 읽고 동작은 유지(전방 호환). */
    private const val SUPPORTED_SCHEMA_VERSION = 1

    private val PACKAGE_REGEX = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")
    private val STORE_URL_PREFIXES = listOf("https://play.google.com/", "market://")
    private val ICON_HOST_SUFFIXES = listOf("githubusercontent.com", "github.io")

    /**
     * 자기 자신을 제외한 자매앱 목록을 반환한다(비활성 항목 제외, `order` 정렬).
     * @param forceRefresh true면 캐시 신선도를 무시하고 원격을 먼저 시도(설정 화면 새로고침 버튼용).
     */
    suspend fun loadSisterApps(context: Context, forceRefresh: Boolean = false): List<FamilyApp> =
        withContext(Dispatchers.IO) {
            val cache = File(context.filesDir, CACHE_FILE)
            val cacheFresh = cache.exists() &&
                System.currentTimeMillis() - cache.lastModified() < REFRESH_INTERVAL_MS

            // 1) 신선한 캐시가 있으면 네트워크 없이 즉시 사용
            //    ⚠️ 로그 문구는 K-시리즈 3개 앱이 동일하게 유지한다(한 번에 진단하기 위함, §8-12).
            if (!forceRefresh && cacheFresh) {
                parseRegistry(readOrNull(cache))?.let {
                    Log.d(TAG, "🗄 신선한 캐시 사용(재조회 안 함): ${it.size}개")
                    return@withContext it
                }
            }

            // 2) 원격 로드 — 성공하면 last-good 캐시로 저장
            val remote = fetchRemote()
            if (remote != null) {
                parseRegistry(remote)?.let { apps ->
                    runCatching { cache.writeText(remote) }
                        .onFailure { Log.e(TAG, "캐시 저장 실패: ${it.message}") }
                    Log.d(TAG, "✅ 원격 레지스트리 로드: ${apps.size}개")
                    return@withContext apps
                }
            }

            // 3) 원격 실패 → last-good 캐시(오래돼도 무방)
            if (cache.exists()) {
                parseRegistry(readOrNull(cache))?.let {
                    Log.w(TAG, "⚠️ 원격 실패 — last-good 캐시 사용: ${it.size}개")
                    return@withContext it
                }
            }

            // 4) 캐시도 없음(첫 실행 오프라인 등) → 번들 기본값
            val bundled = parseRegistry(readBundled(context))
            Log.w(TAG, "⚠️ 원격·캐시 모두 불가 — 번들 기본값 사용: ${bundled?.size ?: 0}개")
            bundled ?: emptyList()
        }

    private fun readOrNull(file: File): String? =
        runCatching { file.readText() }.getOrNull()

    private fun readBundled(context: Context): String? = runCatching {
        context.resources.openRawResource(R.raw.family).bufferedReader().use { it.readText() }
    }.getOrNull()

    private fun fetchRemote(): String? = try {
        val conn = (URL(REMOTE_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 5000
        }
        try {
            if (conn.responseCode != 200) {
                Log.w(TAG, "원격 응답 코드 ${conn.responseCode}")
                null
            } else {
                // 상한을 넘으면 읽는 도중에 멈춘다(§8-7 방어적 상한).
                val out = StringBuilder()
                conn.inputStream.bufferedReader().use { reader ->
                    val buf = CharArray(8 * 1024)
                    while (true) {
                        val n = reader.read(buf)
                        if (n < 0) break
                        if (out.length + n > MAX_BODY_BYTES) {
                            Log.w(TAG, "원격 본문이 상한(${MAX_BODY_BYTES}B) 초과 — 폐기")
                            return null
                        }
                        out.appendRange(buf, 0, n)
                    }
                }
                out.toString()
            }
        } finally {
            conn.disconnect()
        }
    } catch (e: Exception) {
        Log.e(TAG, "원격 로드 실패: ${e.message}")
        null
    }

    /**
     * 레지스트리 JSON → 자매앱 목록. **못 쓸 JSON이면 null**(호출부가 다음 폴백으로 넘어가도록),
     * 정상 파싱이면 목록(자매앱이 하나도 없으면 빈 목록)을 반환한다.
     */
    private fun parseRegistry(text: String?): List<FamilyApp>? {
        if (text.isNullOrBlank()) return null
        return try {
            val root = JSONObject(text)
            val schema = root.optInt("version", 1)
            if (schema > SUPPORTED_SCHEMA_VERSION) {
                Log.w(TAG, "레지스트리 스키마 v$schema > 지원 v$SUPPORTED_SCHEMA_VERSION — 아는 필드만 읽음")
            }
            // 원격 AI 모델 지정 — 모델이 막혀도 앱 재배포 없이 갈아끼우는 안전장치.
            // 레지스트리를 읽는 모든 경로(신선캐시/원격/last-good/번들)에서 함께 반영된다.
            applyAiModel(root)
            applyAiTrial(root)

            val arr = root.optJSONArray("apps") ?: return null
            val apps = ArrayList<FamilyApp>(arr.length())
            for (i in 0 until arr.length()) {
                // 항목 1건이 깨져도 나머지는 살린다(퀴즈 파싱 내구성과 동일 원칙)
                try {
                    val obj = arr.optJSONObject(i) ?: continue
                    parseApp(obj)?.let { apps.add(it) }
                } catch (e: Exception) {
                    Log.e(TAG, "apps[$i] 파싱 skip: ${e.message}")
                }
            }
            apps.sortedBy { it.order }.take(MAX_APPS)
        } catch (e: Exception) {
            Log.e(TAG, "레지스트리 파싱 실패: ${e.message}")
            null
        }
    }

    /**
     * `aiModel`(문자열)을 [GeminiManager.preferredModel]에 반영한다.
     *
     * 배경: 모델을 버전으로 박아두면 그 버전이 신규 사용자에게 닫히는 순간 AI 기능이 전부 죽는다
     * (`gemini-2.5-flash`가 실제로 그렇게 막혔다). 앱에는 별칭 + 404 폴백이 있지만,
     * 그마저 안 통하는 상황이 오면 **JSON 한 줄로 전 사용자에게 새 모델을 지정**할 수 있어야 한다.
     *
     * 값이 없거나 형식이 수상하면 건드리지 않는다(앱 기본값 유지). 원격이 앱을 망가뜨리지 못하게.
     */
    private fun applyAiModel(root: JSONObject) {
        val raw = root.optString("aiModel").trim()
        if (raw.isEmpty()) return
        // 모델 이름 형식 화이트리스트: 영숫자·하이픈·점만, 64자 이내 (URL·경로 주입 차단)
        if (raw.length > 64 || !raw.matches(Regex("^[A-Za-z0-9.\\-]+$"))) {
            Log.w(TAG, "aiModel 형식 부적격 — 무시: $raw")
            return
        }
        if (GeminiManager.preferredModel != raw) {
            GeminiManager.preferredModel = raw
            Log.d(TAG, "🤖 원격 AI 모델 지정: $raw")
        }
    }

    /**
     * 🎁 AI 체험판 원격 레버. 기본값 = 켜짐(뉴스 7 · 배움터 7 · 증시 6).
     * [AiKeyProvider]가 체험을 줄지 정할 때마다 읽는다.
     */
    @Volatile
    var aiTrialConfig: AiTrialConfig = AiTrialConfig.DEFAULT
        private set

    /**
     * `aiTrialKDailyUtil`(객체)을 [aiTrialConfig]에 반영한다(2026-10-26).
     *
     * ```json
     * "aiTrialKDailyUtil": { "enabled": false }                       // 체험 즉시 중단(본인 키 사용자는 그대로)
     * "aiTrialKDailyUtil": { "news": 3, "learning": 3, "stock": 3 }   // 횟수만 조정
     * ```
     *
     * 🔴 **K장부의 `aiTrial`과 일부러 다른 키다.** 같은 키를 읽으면 `aiModel`처럼 **한 앱의 체험을 끄려다
     * 다른 앱 것까지 끈다**(두 앱은 체험 키도 다르다). 레지스트리 = doc/family_config/README.md §3-1.
     *
     * 체험 키가 털린 정황이 보이면 `enabled: false` 한 줄로 **앱 재배포 없이** 멈춘다.
     * 🔴 레버가 **없으면 켜짐으로 되돌린다** — 라이브에서 레버를 지우면 다음 읽기에 다시 켜진다.
     */
    private fun applyAiTrial(root: JSONObject) {
        val o = root.optJSONObject("aiTrialKDailyUtil")
        fun intOrNull(k: String) = if (o != null && o.has(k)) o.optInt(k, -1).takeIf { it >= 0 } else null
        val cfg = AiTrialConfig.fromRemote(
            present = o != null,
            enabled = if (o != null && o.has("enabled")) o.optBoolean("enabled", true) else null,
            news = intOrNull("news"),
            learning = intOrNull("learning"),
            stock = intOrNull("stock"),
        )
        if (cfg != aiTrialConfig) {
            aiTrialConfig = cfg
            Log.d(TAG, "🎁 AI 체험 원격 설정: $cfg")
        }
    }

    /** 유효성·화이트리스트 검사 후 [FamilyApp] 생성. 자기 자신·비활성·부적격 id는 null(제외). */
    private fun parseApp(o: JSONObject): FamilyApp? {
        val id = o.optString("id").trim()
        if (!PACKAGE_REGEX.matches(id)) {
            Log.w(TAG, "부적격 id skip: '$id'")
            return null
        }
        if (id == BuildConfig.APPLICATION_ID) return null       // 자기 자신 제외(§8-4)
        if (!o.optBoolean("active", true)) return null           // 노출 off(기획 단계 등)
        return FamilyApp(
            id = id,
            name = o.optString("name").trim().ifEmpty { id.substringAfterLast('.') },
            tagline = o.optString("tagline").trim(),
            iconUrl = sanitizeIconUrl(o.optString("iconUrl")),
            storeUrl = sanitizeStoreUrl(o.optString("storeUrl")),
            comingSoon = o.optBoolean("comingSoon", false),
            order = o.optInt("order", 0)
        )
    }

    /** 스토어 URL은 Play 도메인 / market 스킴만 허용(§8-7). 그 외는 버리고 id 기반 폴백을 쓴다. */
    private fun sanitizeStoreUrl(raw: String?): String? {
        val u = raw?.trim().orEmpty()
        if (u.isEmpty()) return null
        if (STORE_URL_PREFIXES.any { u.startsWith(it) }) return u
        Log.w(TAG, "허용되지 않은 storeUrl 무시: $u")
        return null
    }

    /** 아이콘은 https + 자기 소유 호스트(githubusercontent / github.io)만 허용(§8-7). */
    private fun sanitizeIconUrl(raw: String?): String? {
        val u = raw?.trim().orEmpty()
        if (u.isEmpty()) return null
        val host = runCatching { URL(u) }.getOrNull()
            ?.takeIf { it.protocol == "https" }?.host
        if (host != null && ICON_HOST_SUFFIXES.any { host == it || host.endsWith(".$it") }) return u
        Log.w(TAG, "허용되지 않은 iconUrl 무시: $u")
        return null
    }

    // ===================== 📺 블로그·유튜브 링크 (doc/K_SERIES_LINKS.md · 5벌 표준) =====================

    /**
     * 앱 정보 「📺 도움말 · 소식」 버튼에 쓸 링크. 없는 칸은 null → 그 버튼만 숨는다.
     * 🔴 https + 네이버 블로그·유튜브 호스트만 연다([LINK_HOSTS]). 그 밖은 버린다.
     */
    data class KSeriesLinks(
        val blog: String? = null,
        val youtube: String? = null,
        val feedback: String? = null,
        val guideUrl: String? = null,
        val videoUrl: String? = null,
    ) {
        val isEmpty: Boolean get() = listOf(blog, youtube, feedback, guideUrl, videoUrl).all { it == null }
    }

    private val LINK_HOSTS = setOf(
        "blog.naver.com", "m.blog.naver.com",
        "youtube.com", "www.youtube.com", "m.youtube.com", "youtu.be",
    )

    /** 호스트는 **정확히 일치**로 본다 — `contains`면 `blog.naver.com.evil.com`이 통과한다(표준 §3-1). */
    internal fun sanitizeLink(raw: String?): String? {
        val url = raw?.trim().orEmpty()
        if (!url.startsWith("https://")) return null
        val host = url.removePrefix("https://").substringBefore('/').substringBefore('?').lowercase()
        return if (host in LINK_HOSTS) url else null
    }

    /**
     * 링크를 읽는다 — 자매앱 목록과 **같은 캐시 파일**(추가 네트워크 없음 · 캐시는 [loadSisterApps]가 채운다).
     * 🔑 **칸마다** 캐시 → 번들 순: 원격에 아직 링크가 없거나 옛 캐시여도 번들 사본의 링크가 보인다.
     *
     * @param selfId «이 앱» 항목 id — 호출부가 `.debug`를 떼서 넘긴다(디버그 빌드에서도 영상·글이 보이게).
     */
    suspend fun loadLinks(context: Context, selfId: String): KSeriesLinks = withContext(Dispatchers.IO) {
        val cached = parseLinks(readOrNull(File(context.filesDir, CACHE_FILE)), selfId)
        val bundled = parseLinks(readBundled(context), selfId)
        KSeriesLinks(
            blog = cached.blog ?: bundled.blog,
            youtube = cached.youtube ?: bundled.youtube,
            feedback = cached.feedback ?: bundled.feedback,
            guideUrl = cached.guideUrl ?: bundled.guideUrl,
            videoUrl = cached.videoUrl ?: bundled.videoUrl,
        )
    }

    internal fun parseLinks(text: String?, selfId: String): KSeriesLinks {
        if (text.isNullOrBlank()) return KSeriesLinks()
        return try {
            val root = JSONObject(text)
            val common = root.optJSONObject("links")
            val apps = root.optJSONArray("apps")
            var me: JSONObject? = null
            if (apps != null) for (i in 0 until apps.length()) {
                val o = apps.optJSONObject(i) ?: continue
                if (o.optString("id") == selfId) { me = o; break }
            }
            KSeriesLinks(
                blog = sanitizeLink(common?.optString("blog")),
                youtube = sanitizeLink(common?.optString("youtube")),
                feedback = sanitizeLink(common?.optString("feedback")),
                guideUrl = sanitizeLink(me?.optString("guideUrl")),
                videoUrl = sanitizeLink(me?.optString("videoUrl")),
            )
        } catch (e: Exception) {
            Log.e(TAG, "links 파싱 실패: ${e.message}")
            KSeriesLinks()
        }
    }
}
