package com.kitwlshcom.kdailyutil

import android.os.Bundle
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kitwlshcom.kdailyutil.audio.AudioCaptureService
import com.kitwlshcom.kdailyutil.ui.MainScreen
import com.kitwlshcom.kdailyutil.ui.components.UpdateReadyBanner
import com.kitwlshcom.kdailyutil.update.InAppUpdateController
import com.kitwlshcom.kdailyutil.ui.screens.SplashScreen
import com.kitwlshcom.kdailyutil.ui.theme.KDailyUtilTheme
import com.kitwlshcom.kdailyutil.ui.viewmodel.AudioCaptureViewModel
import com.kitwlshcom.kdailyutil.ui.viewmodel.StockViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen

class MainActivity : ComponentActivity() {
    private lateinit var audioViewModel: AudioCaptureViewModel

    /**
     * 「새 버전이 있어요」 — 유연 인앱 업데이트(2026-10-08).
     * 🔴 Play 설치본에서만 동작하고 개발용 빌드에서는 **조용히 아무 일도 하지 않는다**
     * → [InAppUpdateController]의 머리말 참고.
     */
    private val inAppUpdate by lazy { InAppUpdateController(this) }
    private var startAutoBriefing by mutableStateOf(false)
    private var showSplash by mutableStateOf(true)
    // 알림 탭으로 요청된 증시 서브탭 (null = 요청 없음)
    private var navigateToStockSubTab by mutableStateOf<Int?>(null)

    /**
     * 앱 시작 시 원격 레지스트리(`family.json`)를 한 번 읽어 **AI 모델 원격 지정**을 반영한다.
     *
     * 자매앱 카드는 '브랜드 & 자매앱' 화면에서만 필요하지만, **AI 모델 지정은 그 화면과 무관하게
     * 필요하다** — 모델이 막히면 AI 기능 전부가 죽고, 그때 사용자가 설정 화면에 들어가 줄 거라고
     * 기대할 수 없다. 그래서 시작 시 한 번 읽는다.
     *
     * 비용은 거의 없다: 6시간 신선도 캐시가 있어 **대부분의 실행에서 네트워크를 타지 않고**,
     * 타더라도 14KB 남짓이다. 실패해도 앱 기본값(별칭 + 404 폴백)으로 그냥 동작한다.
     */
    private fun primeRemoteConfig() {
        lifecycleScope.launch {
            runCatching {
                com.kitwlshcom.kdailyutil.data.repository.FamilyRepository
                    .loadSisterApps(applicationContext)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        
        checkAndRequestPermissions()
        primeRemoteConfig()
        // 🔔 공시 알림이 켜져 있으면 주기 작업이 살아 있는지 확인한다(이미 있으면 그대로 둔다 · KEEP)
        lifecycleScope.launch {
            runCatching {
                com.kitwlshcom.kdailyutil.data.disclosure.DisclosureAlertWorker.ensureScheduled(applicationContext)
            }
        }
        // 🔴 **setContent보다 먼저** 등록해야 한다 — ActivityResult 등록은 STARTED 전에만 된다.
        inAppUpdate.register()
        // 확인(checkForUpdate)은 여기서 부르지 않는다 — 앱을 켜면 곧바로 ON_RESUME이 오고 거기서 부른다.
        // 두 곳에서 다 부르면 한 번 실행에 확인이 두 번 돈다(2026-11-30 실기기 로그 «두 줄»의 원인 · 12-03 정리).
        startAutoBriefing = intent.getBooleanExtra("START_AUTO_BRIEFING", false)
        navigateToStockSubTab = if (intent.getStringExtra("NAVIGATE_TO") == "stock")
            intent.getIntExtra("STOCK_SUBTAB", 1) else null
        
        enableEdgeToEdge()
        setContent {
            audioViewModel = viewModel()
            KDailyUtilTheme {
                val context = androidx.compose.ui.platform.LocalContext.current
                val settingsRepository = remember { com.kitwlshcom.kdailyutil.data.repository.SettingsRepository(context) }
                val splashTheme by settingsRepository.splashThemeFlow.collectAsState(initial = "shimmer")

                // Surface를 사용하여 테마 배경색(DeepCharcoal)을 전체 화면에 적용
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (showSplash) {
                        SplashScreen(theme = splashTheme, onFinished = { showSplash = false })
                    } else {
                        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
                            MainScreen(
                                audioViewModel = audioViewModel,
                                startAutoBriefing = startAutoBriefing,
                                onAutoBriefingHandled = { startAutoBriefing = false },
                                navigateToStockSubTab = navigateToStockSubTab,
                                onStockNavHandled = { navigateToStockSubTab = null }
                            )
                            // 🔴 다 받았을 때만 뜬다. 화면을 막지 않고 **위에 얹는다**.
                            val updateReady by inAppUpdate.readyToInstall.collectAsState()
                            if (updateReady) {
                                UpdateReadyBanner(
                                    onRestart = { inAppUpdate.completeUpdate() },
                                    onLater = { inAppUpdate.dismissReady() },
                                    modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
                                        .padding(bottom = 96.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        lifecycle.addObserver(LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    if (::audioViewModel.isInitialized) audioViewModel.loadRecordings()
                    // 새 버전 확인은 **여기 한 곳**에서 한다 — 앱을 처음 켤 때도 ON_RESUME이 오고,
                    // 앱이 꺼져 있는 동안 내려받기가 끝났을 수 있으니 돌아올 때마다 다시 본다.
                    inAppUpdate.checkForUpdate()
                    startService(Intent(this, AudioCaptureService::class.java).apply {
                        action = AudioCaptureService.ACTION_HIDE_FLOATING
                    })
                    // 포그라운드 진입 → 인앱 배너로 안내 (시스템 알림 대신)
                    runCatching { stockViewModelRef().setAppForeground(true) }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    startService(Intent(this, AudioCaptureService::class.java).apply {
                        action = AudioCaptureService.ACTION_SHOW_FLOATING
                    })
                    // 백그라운드 이탈 → 시스템 알림으로 안내
                    runCatching { stockViewModelRef().setAppForeground(false) }
                }
                else -> {}
            }
        })
    }

    // MainScreen이 viewModel()로 얻는 것과 동일한(Activity 스코프) StockViewModel 인스턴스
    private fun stockViewModelRef(): StockViewModel =
        ViewModelProvider(this)[StockViewModel::class.java]

    override fun onDestroy() {
        inAppUpdate.unregister()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        startAutoBriefing = intent.getBooleanExtra("START_AUTO_BRIEFING", false)
        navigateToStockSubTab = if (intent.getStringExtra("NAVIGATE_TO") == "stock")
            intent.getIntExtra("STOCK_SUBTAB", 1) else null
    }

    private fun checkAndRequestPermissions() {
        val permissions = mutableListOf(android.Manifest.permission.RECORD_AUDIO)
        if (android.os.Build.VERSION.SDK_INT <= android.os.Build.VERSION_CODES.Q) {
            permissions.add(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
            permissions.add(android.Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            permissions.add(android.Manifest.permission.POST_NOTIFICATIONS)
            // READ_MEDIA_* 권한 제거: 이미지=Photo Picker, 오디오/파일=문서 피커로 권한 없이 접근.
        }
        val needed = permissions.filter {
            androidx.core.content.ContextCompat.checkSelfPermission(this, it) != android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        if (needed.isNotEmpty()) {
            androidx.core.app.ActivityCompat.requestPermissions(this, needed.toTypedArray(), 100)
        }
    }
}