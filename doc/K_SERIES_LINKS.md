# 📺 K-시리즈 블로그·유튜브 링크 표준 (5벌 동기화 문서)

> **무엇**: 각 앱의 «앱 정보» 화면에 **블로그·유튜브 링크**(이 앱의 시작하기 영상·글, 후기 글, 블로그·채널)를 같은 방식으로 넣는다.
> **사본 5벌**: KDailyUtil · KLotto645 · KJangbu · KDalin · KJuldaleum 의 `doc/K_SERIES_LINKS.md` — 내용이 같아야 한다.
> 고칠 때는 한 곳을 고치고 `K's works/tools/sync_docs.py --fix K_SERIES_LINKS.md --from <고친 사본>`으로 나머지를 맞춘다(복사만 한다 · 커밋은 각 저장소에서).
> 처음 구현: **K달인 2026-11-30**(1.2에 실림 · 실기기 확인). 이 문서의 코드 예시는 K달인 것이다.

---

## 1. 한 줄 요약

🔑 **링크는 앱 코드에 쓰지 않고 `family.json`(k-series-config)에 둔다.** 영상·글을 새로 올리면 JSON만 고친다 → **앱 재배포 없이** 모든 앱에 반영된다.
자매앱 카드·K달인 광고 스위치가 이미 같은 파일을 쓴다 — **추가 네트워크 요청이 없다.**

## 2. `family.json` 스키마

```json
{
  "links": {
    "blog":     "https://blog.naver.com/kitwlsh",
    "youtube":  "https://www.youtube.com/@kitwlsh",
    "feedback": "https://blog.naver.com/kitwlsh/224494363320"
  },
  "apps": [
    { "id": "com.kitwlshcom.kdalin", "...": "...",
      "guideUrl": "https://blog.naver.com/kitwlsh/224494380234",
      "videoUrl": "https://youtu.be/fTcCYMvIZL8" }
  ]
}
```

| 키 | 자리 | 뜻 | 화면 버튼 |
|---|---|---|---|
| `links.blog` | 최상위 · **모든 앱 공통** | 블로그 홈 | 🏠 K's works 블로그 |
| `links.youtube` | 최상위 · 공통 | 유튜브 채널 | 📺 Kseries 유튜브 채널 |
| `links.feedback` | 최상위 · 공통 | 「사용 후기·질문은 이 글에 댓글로」 글(댓글 게시판 역할) | 💬 후기 · 질문 남기기 |
| `apps[].guideUrl` | 앱별 | 이 앱의 **시작하기** 블로그 글 | 📝 ○○ 사용법 글 (블로그) |
| `apps[].videoUrl` | 앱별 | 이 앱의 **기본 영상**(약 3분) | ▶ ○○ 시작하기 영상 (YouTube) |

- 🔑 **없는 칸은 그 버튼만 숨긴다.** 다섯 칸이 다 없으면 구획 자체를 그리지 않는다.
- 🔑 쇼츠는 앱에 하나씩 걸지 않는다 — 채널 링크로 충분하다(쇼츠는 계속 늘어난다).
- 옛 버전 앱은 모르는 키를 무시한다(`JSONObject.opt*`) — 넣어도 안전하다.
- `_rules` ⑧에 같은 내용이 적혀 있다.

### 2-1. 지금 값 (2026-11-30)

| 앱 | `guideUrl` (시작하기 글) | `videoUrl` (기본 영상) |
|---|---|---|
| KDailyUtil | https://blog.naver.com/kitwlsh/224483289558 | https://youtu.be/0jJiQZblFsQ |
| KLotto645 | https://blog.naver.com/kitwlsh/224484580402 | https://youtu.be/wqrNLLKG-jg |
| K장부 | https://blog.naver.com/kitwlsh/224493549439 | https://youtu.be/q2auEgTfb1s |
| K달인 | https://blog.naver.com/kitwlsh/224494380234 | https://youtu.be/fTcCYMvIZL8 |
| K줄달음 | https://blog.naver.com/kitwlsh/224500951093 (2026-12-02 · v1.1.0) | https://www.youtube.com/watch?v=BjXhm29tHVY (2026-12-02) |

🔑 글·영상 주소의 정본은 블로그 운영 노트 `D:/10.Develop/77.MyDoc/Book/블로그/README_블로그운영.md` §4 발행 현황이다.
새 글·영상이 나오면 **그 표 → `family.json`** 순으로 옮긴다.

## 3. 🔴 규칙 — 어기면 안 되는 것

| # | 규칙 | 왜 |
|:--:|---|---|
| 1 | **https + 허용 호스트만 연다**: `blog.naver.com` · `m.blog.naver.com` · `youtube.com` · `www.youtube.com` · `m.youtube.com` · `youtu.be`. 그 밖은 버린다(버튼이 숨는다) | 원격 JSON은 내 저장소지만 파싱은 방어적으로 한다(자매앱 레지스트리 §8-7과 같은 원칙). 호스트는 **정확히 일치**로 비교한다 — `blog.naver.com.evil.com`을 `contains`로 보면 통과한다 |
| 2 | **칸마다 «캐시 → 번들» 순으로 채운다** | 원격 `family.json`에 아직 링크가 없거나 캐시가 옛것이어도 번들 사본의 링크가 보여야 한다 |
| 3 | **«이 앱» 항목은 applicationId에서 `.debug`를 떼고 찾는다** | 디버그 빌드(`…kdalin.debug`)에서도 시작하기 영상·글이 보여야 실기기로 확인할 수 있다 |
| 4 | **번들 사본(`res/raw/family.json`)은 정본 사본으로 맞춘다** | 🔴 덮어쓰기 전에 정본 최상위 키를 확인한다(`_rules` ⑦ — `aiModel`·`aiTrial`·`fscApi`·`ads`). 확인 없이 덮으면 껐던 기능이 되살아난다 |
| 5 | **링크를 여는 데 권한·SDK를 더하지 않는다** — `Intent.ACTION_VIEW` 하나 | YouTube 앱이 있으면 그쪽이, 없으면 브라우저가 연다. 열 앱이 없으면(`ActivityNotFoundException`) 조용히 넘어간다 |
| 6 | **개인정보 처리방침·데이터 안전 신고는 고치지 않는다** | 외부 링크를 «여는» 것뿐이고 앱이 보내는 데이터가 없다(방침 링크와 같은 방식) |

## 4. 화면 — 「📺 도움말 · 소식」

- **자리**: 앱 정보(설정) 화면의 **앱 소개 바로 아래**, 브랜드·법적 고지보다 위.
- **설명 한 줄**: 「사용법은 영상과 블로그 글로 볼 수 있어요. 궁금한 점·후기는 블로그 글에 댓글로 남겨 주세요.」
- **버튼 순서**(이 앱 것 먼저 → 공통): ▶ 시작하기 영상 → 📝 사용법 글 → 💬 후기·질문 → 📺 유튜브 채널 → 🏠 블로그
- 버튼 글자의 «○○»는 **스토어에서 검색되는 앱 이름**으로 쓴다(블로그 노트 §5-1: K로또645처럼 한글 이름이 검색 안 되던 일이 있었다).
- View 기반 앱(KLotto645)은 같은 순서·문구로 `TextView`/`MaterialButton`을 쓴다.

## 5. 코드 (K달인 기준 — Compose)

**① 레지스트리** (`data/remote/FamilyRegistry.kt`) — 자매앱 목록과 같은 캐시 파일을 읽는다.

```kotlin
data class KSeriesLinks(
    val blog: String? = null, val youtube: String? = null, val feedback: String? = null,
    val guideUrl: String? = null, val videoUrl: String? = null,
) { val isEmpty get() = listOf(blog, youtube, feedback, guideUrl, videoUrl).all { it == null } }

private val LINK_HOSTS = setOf("blog.naver.com", "m.blog.naver.com",
    "youtube.com", "www.youtube.com", "m.youtube.com", "youtu.be")

internal fun sanitizeLink(raw: String?): String? {
    val url = raw?.trim().orEmpty()
    if (!url.startsWith("https://")) return null
    val host = url.removePrefix("https://").substringBefore('/').substringBefore('?').lowercase()
    return if (host in LINK_HOSTS) url else null
}

suspend fun loadLinks(context: Context, selfId: String): KSeriesLinks = withContext(Dispatchers.IO) {
    val cached = parseLinks(readOrNull(File(context.filesDir, CACHE_FILE)), selfId)
    val bundled = parseLinks(readBundled(context), selfId)
    KSeriesLinks(cached.blog ?: bundled.blog, cached.youtube ?: bundled.youtube,
        cached.feedback ?: bundled.feedback, cached.guideUrl ?: bundled.guideUrl,
        cached.videoUrl ?: bundled.videoUrl)
}
// parseLinks: root.optJSONObject("links") + apps[]에서 id == selfId 항목의 guideUrl·videoUrl,
//             전부 sanitizeLink를 거친다. 예외는 잡아서 빈 KSeriesLinks.
```

**② 화면** (`feature/about/AboutScreen.kt`)

```kotlin
private val SELF_PACKAGE_ID = BuildConfig.APPLICATION_ID.removeSuffix(".debug")

@Composable
private fun HelpLinksSection() {
    val context = LocalContext.current
    var links by remember { mutableStateOf(FamilyRegistry.KSeriesLinks()) }
    LaunchedEffect(Unit) { links = FamilyRegistry.loadLinks(context, SELF_PACKAGE_ID) }
    if (links.isEmpty) return
    // 제목 「📺 도움말 · 소식」 + 설명 한 줄 + 버튼 다섯(§4 순서). 없는 칸은 건너뛴다.
}
```

**③ 단위 테스트**(K달인 `FamilyRegistryTest` 4건): 공통+이 앱 링크 읽기 · 다른 앱 링크는 안 가져옴/없는 칸 null ·
https·허용 호스트만(`http://`·`evil.com/blog.naver.com`·`blog.naver.com.evil.com`·`intent://` 거부) · `links` 없음/깨진 JSON = 빈 값.

## 6. 앱마다 할 일 (각 앱 세션이 자기 저장소에서)

1. 이 문서를 읽는다(자기 저장소 사본 `doc/K_SERIES_LINKS.md`).
2. 레지스트리 파일에 §5 ①을 옮긴다 — 앱마다 이름이 다르다:
   KDailyUtil `data/repository/FamilyRepository.kt` · KLotto645 `util/FamilyRegistry.kt` · K장부 `data/remote/FamilyRegistry.kt` · K줄달음 `family/FamilyRegistry.kt`
3. 앱 정보 화면에 §4 구획을 넣는다.
4. `res/raw/family.json`을 정본 사본으로 맞춘다(§3-4 — 최상위 키 확인 먼저).
5. 단위 테스트 4건 + **실기기에서 영상·글 버튼을 눌러 열리는지** 확인한다(디버그 빌드에서도 보여야 한다 — §3-3).
6. 아래 §7 표의 자기 줄을 ✅로 바꾸고 `sync_docs.py --fix`로 다섯 사본을 맞춘다.
7. 🔑 다음 출시에 싣는다 — 링크 «내용»은 JSON이지만 «버튼»은 앱 코드라 한 번은 배포해야 한다.

## 7. 현황

| 앱 | 구현 | 비고 |
|---|:--:|---|
| KDailyUtil | ✅ 2026-11-30 (코드) | 1.7.5에 실림(미출시) · `FamilyRepository.loadLinks` · 설정 › 앱정보 «앱 소개» 아래. 단위 테스트 5건(번들 사본에 이 앱 링크 다섯 칸 확인 포함) · 🔴 `org.json` 테스트 의존성 필요(스텁이면 파싱 테스트가 전부 null) · 🟡 실기기 확인 전 · 같이 고친 것 = `<queries>`에 K줄달음 |
| KLotto645 | ✅ 2026-11-30 | View 기반(`AboutActivity.renderHelpLinks()` + `MaterialButton`) · 다음 출시(vc16)에 실린다 · 에뮬레이터에서 영상 → YouTube 앱, 글 → Chrome 확인 · 단위 +5(번들 링크 다섯 칸 검사 포함) |
| K장부 | ✅ 2026-11-30 | 1.0.6(vc7)에 실림(미출시) · 테스트 4건 · 릴리스 빌드 통과. 🔑 덤으로 `<queries>`에 K줄달음이 빠져 있던 것을 넣었다(없으면 깔려 있어도 «설치» 배지) — **다른 앱도 확인할 것** |
| K달인 | ✅ 2026-11-30 | 1.2에 실림(미출시) · 실기기에서 영상 → YouTube 앱, 글 → 브라우저 확인 |
| K줄달음 | ✅ 2026-11-30 | 1.1.0에 실림(2026-12-02 출시) · 테스트 5건(+번들 사본 검사) · `<queries>` 자매앱 4개 이미 있음. 12-02 시작하기 글 → `guideUrl` 넣음, 같은 날 기본 영상 → `videoUrl` 넣음(앱 재배포 없음 · `www.youtube.com`도 허용 목록에 있음) · 🔑 링크는 자매앱 로드(원격→캐시)가 끝난 뒤 다시 읽는다 — 1.1부터 시작 때도 `family.json`을 받는다 |

## 8. 앱 밖에서 함께 할 것 (선택)

- **Play 스토어 등록정보 「동영상」 칸**에 기본 영상 주소를 넣으면 스토어 페이지 맨 위에 영상이 나온다(앱 업데이트 불필요 · Play Console에서 바로).
- 새 앱이 생기면: 블로그 노트의 `00_새앱추가_정리_따라하기.txt` 순서대로 글·영상을 만든 뒤 → `family.json`에 그 앱의 `guideUrl`·`videoUrl`.
