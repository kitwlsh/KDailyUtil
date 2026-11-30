package com.kitwlshcom.kdailyutil.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.kitwlshcom.kdailyutil.data.model.ChartRange
import com.kitwlshcom.kdailyutil.data.model.CurrencyType
import com.kitwlshcom.kdailyutil.data.model.EarningsDisclosure
import com.kitwlshcom.kdailyutil.data.model.ExpectedEarnings
import com.kitwlshcom.kdailyutil.data.model.StockChartData
import com.kitwlshcom.kdailyutil.data.model.StockPriceItem
import com.kitwlshcom.kdailyutil.ui.components.MarkdownText
import com.kitwlshcom.kdailyutil.data.AiContentReport
import com.kitwlshcom.kdailyutil.ui.theme.DeepCharcoal
import com.kitwlshcom.kdailyutil.ui.theme.Gold24K
import com.kitwlshcom.kdailyutil.ui.viewmodel.StockViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

// ─────────────────────────────────────────────────────────────
// 📐 통화 포맷터: 심볼 타입에 따라 올바른 화폐 단위를 붙임
//  - CurrencyType.KRW   → ₩80,000 (한국 주식)
//  - CurrencyType.USD   → $234.56 (US 주식 / 비트코인 등)
//  - CurrencyType.INDEX → 18,234.12 pt (나스닥, 코스피 등 지수)
// ─────────────────────────────────────────────────────────────
fun formatStockPrice(price: Double, currencyType: CurrencyType): String = when (currencyType) {
    CurrencyType.KRW   -> "₩${String.format("%,.0f", price)}"
    CurrencyType.USD   -> "\$${String.format("%,.2f", price)}"
    CurrencyType.INDEX -> String.format("%,.2f", price)  // 단위 없이 숫자만 (소수 2자리)
}

fun formatChartPrice(price: Float, currencyType: CurrencyType): String = when (currencyType) {
    CurrencyType.KRW   -> "₩${String.format("%,.0f", price)}"
    CurrencyType.USD   -> "\$${String.format("%,.2f", price)}"
    CurrencyType.INDEX -> String.format("%,.2f", price)
}

// 거래량을 만/억 단위로 축약 표기 (크로스헤어 표시용)
fun formatVolume(v: Long): String = when {
    v >= 100_000_000 -> String.format("%.1f억", v / 100_000_000.0)
    v >= 10_000      -> String.format("%.1f만", v / 10_000.0)
    else             -> String.format("%,d", v)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockDashboardScreen(
    navController: NavController,
    viewModel: StockViewModel = viewModel()
) {
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val tabs = listOf("시세 및 차트", "AI 실적 공시", "실적 뉴스·전망")

    // 알림/인앱 배너에서 특정 서브탭으로 이동 요청을 받으면 전환
    val requestedSubTab by viewModel.requestedStockSubTab.collectAsState()
    // 🔔 공시 알림 기록 창 — 상단 🔔 버튼, 또는 공시 알림을 탭해서 들어왔을 때 열린다
    var showAlertHistory by remember { mutableStateOf(false) }
    LaunchedEffect(requestedSubTab) {
        requestedSubTab?.let {
            if (it == com.kitwlshcom.kdailyutil.data.disclosure.DisclosureAlertWorker.SUBTAB_ALERT_HISTORY) {
                showAlertHistory = true
            } else {
                selectedTabIndex = it.coerceIn(0, tabs.lastIndex)
            }
            viewModel.consumeRequestedSubTab()
        }
    }
    if (showAlertHistory) {
        com.kitwlshcom.kdailyutil.ui.components.DisclosureAlertHistoryDialog(onDismiss = { showAlertHistory = false })
    }

    val isPricesLoading by viewModel.isPricesLoading.collectAsState()
    val isDisclosuresLoading by viewModel.isDisclosuresLoading.collectAsState()
    val isExpectedLoading by viewModel.isExpectedLoading.collectAsState()

    DisposableEffect(Unit) {
        viewModel.startPricePolling()
        onDispose {
            viewModel.stopPricePolling()
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text("📈 증시 대시보드 (DART AI)", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = Gold24K
                ),
                actions = {
                    IconButton(onClick = { showAlertHistory = true }) {
                        com.kitwlshcom.kdailyutil.ui.components.DisclosureAlertBellIcon(refreshKey = showAlertHistory)
                    }
                    IconButton(onClick = {
                        when (selectedTabIndex) {
                            0 -> viewModel.loadStockPrices(showLoading = true)
                            1 -> viewModel.loadDisclosures(forceRefresh = true)
                            2 -> viewModel.loadExpectedEarnings()
                        }
                    }) {
                        Icon(Icons.Default.Refresh, contentDescription = "새로고침", tint = Gold24K)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // 상단 서브 탭바 구성
            TabRow(
                selectedTabIndex = selectedTabIndex,
                containerColor = Color.Black.copy(alpha = 0.2f),
                contentColor = Gold24K,
                indicator = { tabPositions ->
                    TabRowDefaults.Indicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTabIndex]),
                        color = Gold24K
                    )
                }
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = {
                            Text(
                                text = title,
                                fontWeight = FontWeight.Bold,
                                color = if (selectedTabIndex == index) Gold24K else Color.White.copy(alpha = 0.6f)
                            )
                        }
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp)
            ) {
                when (selectedTabIndex) {
                    0 -> PricesTab(viewModel, isPricesLoading)
                    1 -> DisclosuresTab(viewModel, isDisclosuresLoading)
                    2 -> ExpectedCalendarTab(viewModel, isExpectedLoading)
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
// 빠른 종목 추가 칩 목록 (사전 정의)
// ─────────────────────────────────────────────────────────────
private val QUICK_ADD_PRESETS = listOf(
    "삼성전자", "SK하이닉스", "현대차", "카카오", "NAVER",
    "애플", "엔비디아", "구글", "마이크로소프트", "아마존",
    "테슬라", "코스피", "나스닥", "비트코인", "이더리움"
)

@Composable
fun PricesTab(viewModel: StockViewModel, isLoading: Boolean) {
    val stockPrices by viewModel.stockPrices.collectAsState()
    val selectedStock by viewModel.selectedStock.collectAsState()
    val chartData by viewModel.chartData.collectAsState()
    val chartRange by viewModel.chartRange.collectAsState()
    val isChartLoading by viewModel.isChartLoading.collectAsState()
    val portfolioAnalysis by viewModel.portfolioAnalysis.collectAsState()
    val portfolioLoading by viewModel.portfolioLoading.collectAsState()
    val portfolioAnalyzedAt by viewModel.portfolioAnalyzedAt.collectAsState()

    LaunchedEffect(Unit) { viewModel.loadCachedPortfolioAnalysis() }

    var isEditMode by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }

    // 차트 바텀시트
    if (selectedStock != null) {
        StockChartBottomSheet(
            item = selectedStock!!,
            chartData = chartData,
            chartRange = chartRange,
            isLoading = isChartLoading,
            onRangeSelected = { viewModel.setChartRange(it) },
            onDismiss = { viewModel.closeStockDetail() }
        )
    }

    // 종목 추가 다이얼로그
    if (showAddDialog) {
        StockAddDialog(
            onAdd = { name ->
                viewModel.addStockKeyword(name)
                showAddDialog = false
            },
            onDismiss = { showAddDialog = false }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // ── 종목 관리 툴바 ──────────────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "관심 종목  ${stockPrices.size}개",
                fontSize = 12.sp,
                color = Color.Gray
            )
            TextButton(
                onClick = { isEditMode = !isEditMode },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Icon(
                    imageVector = if (isEditMode) Icons.Default.Check else Icons.Default.Edit,
                    contentDescription = null,
                    tint = if (isEditMode) Color(0xFF2ECC71) else Gold24K,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (isEditMode) "완료" else "편집",
                    color = if (isEditMode) Color(0xFF2ECC71) else Gold24K,
                    fontSize = 12.sp
                )
            }
        }

        // ── 종목 목록 ─────────────────────────────────────────
        if (isLoading && stockPrices.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Gold24K)
            }
        } else if (stockPrices.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("등록된 관심 종목이 없습니다.", textAlign = TextAlign.Center, color = Color.Gray)
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { showAddDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Gold24K.copy(alpha = 0.15f))
                    ) {
                        Icon(Icons.Default.Add, null, tint = Gold24K)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("종목 추가", color = Gold24K)
                    }
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // 🤖 관심종목 포트폴리오 종합 분석
                item {
                    PortfolioAnalysisCard(
                        analysis = portfolioAnalysis,
                        loading = portfolioLoading,
                        analyzedAt = portfolioAnalyzedAt,
                        onAnalyze = { viewModel.generatePortfolioAnalysis(forceRefresh = false) },
                        onRefresh = { viewModel.generatePortfolioAnalysis(forceRefresh = true) }
                    )
                }
                items(stockPrices) { item ->
                    StockPriceCard(
                        item = item,
                        isEditMode = isEditMode,
                        onChartTap = { viewModel.openStockDetail(item) },
                        onDelete = { viewModel.removeStockKeyword(item.name) }
                    )
                }
                // 편집 모드 하단 추가 버튼
                if (isEditMode) {
                    item {
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = { showAddDialog = true },
                            modifier = Modifier.fillMaxWidth(),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Gold24K.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Add, null, tint = Gold24K)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("종목 추가", color = Gold24K)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
// 종목 추가 다이얼로그
// ─────────────────────────────────────────────────────────────
@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun StockAddDialog(
    onAdd: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    val keyboardController = LocalSoftwareKeyboardController.current

    Dialog(onDismissRequest = onDismiss) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1D27)),
            shape = RoundedCornerShape(16.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, Gold24K.copy(alpha = 0.3f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Text(
                    "📌 종목 추가",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = Gold24K
                )
                Spacer(modifier = Modifier.height(16.dp))

                // 검색 입력창
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    label = { Text("종목명 또는 심볼", color = Color.Gray, fontSize = 13.sp) },
                    placeholder = { Text("예: 삼성전자, AAPL, 비트코인", color = Color.DarkGray, fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Gold24K,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = Gold24K
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        keyboardController?.hide()
                        if (inputText.isNotBlank()) onAdd(inputText.trim())
                    })
                )

                Spacer(modifier = Modifier.height(14.dp))
                Text("빠른 선택", fontSize = 12.sp, color = Color.Gray)
                Spacer(modifier = Modifier.height(8.dp))

                // 빠른 선택 칩 그리드 (LazyRow × 2줄)
                val half = QUICK_ADD_PRESETS.size / 2
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        QUICK_ADD_PRESETS.take(half),
                        QUICK_ADD_PRESETS.drop(half)
                    ).forEach { row ->
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(row) { preset ->
                                FilterChip(
                                    selected = inputText == preset,
                                    onClick = { inputText = preset },
                                    label = { Text(preset, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Gold24K.copy(alpha = 0.25f),
                                        selectedLabelColor = Gold24K,
                                        containerColor = Color.White.copy(alpha = 0.05f),
                                        labelColor = Color.LightGray
                                    )
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("취소", color = Color.Gray)
                    }
                    Button(
                        onClick = {
                            if (inputText.isNotBlank()) onAdd(inputText.trim())
                        },
                        enabled = inputText.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Gold24K.copy(alpha = 0.15f),
                            disabledContainerColor = Color.Gray.copy(alpha = 0.1f)
                        ),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (inputText.isNotBlank()) Gold24K else Color.Gray.copy(alpha = 0.3f)
                        ),
                        elevation = ButtonDefaults.buttonElevation(0.dp)
                    ) {
                        Text("추가", color = if (inputText.isNotBlank()) Gold24K else Color.Gray)
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
// 종목 카드 (편집 모드 지원 + 차트 탭)
// ─────────────────────────────────────────────────────────────
@Composable
fun StockPriceCard(
    item: StockPriceItem,
    isEditMode: Boolean = false,
    onChartTap: () -> Unit = {},
    onDelete: () -> Unit = {}
) {
    val isPositive = item.change >= 0.0
    val trendColor = if (isPositive) Color(0xFFFF4D4D) else Color(0xFF4D94FF)

    // 카드 기간 선택 상태 (카드 자체 내 기간 버튼)
    var cardRange by remember { mutableStateOf(ChartRange.TODAY) }
    // 기간 버튼이 눌리면 onChartTap 으로 바텀시트를 열어 해당 기간으로 시작
    // (카드 미니 차트는 항상 당일 스파크라인 유지 — 기간 버튼 탭 시 바텀시트 전환)

    Box(modifier = Modifier.fillMaxWidth()) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp)),
            colors = CardDefaults.cardColors(containerColor = DeepCharcoal.copy(alpha = 0.85f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            border = androidx.compose.foundation.BorderStroke(0.5.dp, Gold24K.copy(alpha = 0.2f))
        ) {
            Column {
                // ── 상단 행: 이름, 가격, 차트, 등락률 ────────────
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 왼쪽: 이름, 심볼, 가격
                    Column(modifier = Modifier.weight(1.2f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                item.name,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            val isRealtime = item.delayInfo == "실시간급"
                            val bgColor = if (isRealtime) Color(0xFF2ECC71).copy(0.15f) else Color.White.copy(0.05f)
                            val fgColor = if (isRealtime) Color(0xFF2ECC71) else Color.LightGray.copy(0.6f)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(bgColor)
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            ) {
                                Text(item.delayInfo, fontSize = 8.sp, color = fgColor, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                        }
                        val timeSuffix = if (item.updateTime.isNotBlank()) " • ${item.updateTime}" else ""
                        Text("${item.symbol}$timeSuffix", fontSize = 10.sp, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(modifier = Modifier.height(4.dp))
                        val formattedPrice = formatStockPrice(item.price, item.currencyType)
                        Text(formattedPrice, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, color = Color.White)
                    }

                    // 가운데: 스파크라인 (탭하면 바텀시트)
                    Box(
                        modifier = Modifier
                            .weight(1.5f)
                            .fillMaxHeight()
                            .padding(horizontal = 6.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onChartTap() },
                        contentAlignment = Alignment.Center
                    ) {
                        if (item.sparkline.size > 1) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val w = size.width; val h = size.height
                                val minVal = item.sparkline.minOrNull() ?: 0f
                                val maxVal = item.sparkline.maxOrNull() ?: 100f
                                val valRange = (maxVal - minVal).coerceAtLeast(0.1f)
                                val count = item.sparkline.size
                                val path = Path(); val fillPath = Path()
                                item.sparkline.forEachIndexed { i, v ->
                                    val x = (i.toFloat() / (count - 1)) * w
                                    val y = h - ((v - minVal) / valRange) * (h - 10f) - 5f
                                    if (i == 0) { path.moveTo(x, y); fillPath.moveTo(x, h); fillPath.lineTo(x, y) }
                                    else { path.lineTo(x, y); fillPath.lineTo(x, y) }
                                    if (i == count - 1) { fillPath.lineTo(x, h); fillPath.close() }
                                }
                                drawPath(fillPath, Brush.verticalGradient(listOf(trendColor.copy(0.25f), Color.Transparent), 0f, h))
                                drawPath(path, trendColor, style = Stroke(2.dp.toPx()))
                            }
                            // "탭하면 확대" 힌트
                            Box(modifier = Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 2.dp)) {
                                Text("⤢", fontSize = 9.sp, color = Color.White.copy(0.3f))
                            }
                        } else {
                            Text("데이터 없음", fontSize = 10.sp, color = Color.DarkGray)
                        }
                    }

                    // 오른쪽: 등락률 (증감금액 + 증감율 세로 표시)
                    Box(
                        modifier = Modifier
                            .weight(0.8f) // 크기를 0.8f로 약간 넓혀 가독성 향상
                            .clip(RoundedCornerShape(8.dp))
                            .background(trendColor.copy(alpha = 0.15f))
                            .border(1.dp, trendColor.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                            .padding(vertical = 6.dp, horizontal = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val prefix = if (isPositive) "+" else ""
                        val formattedAmount = formatStockPrice(item.changeAmount, item.currencyType)
                        val finalAmountText = if (item.changeAmount > 0.0) "+$formattedAmount" else formattedAmount
                        
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = finalAmountText,
                                color = trendColor,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 9.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(1.dp))
                            Text(
                                text = "${prefix}${String.format("%.2f", item.change)}%",
                                color = trendColor,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                // ── 하단 기간 버튼 행 ─────────────────────────
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.2f))
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ChartRange.values().forEach { range ->
                        val isSelected = cardRange == range
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (isSelected) Gold24K.copy(0.2f) else Color.Transparent)
                                .border(0.5.dp, if (isSelected) Gold24K.copy(0.6f) else Color.White.copy(0.1f), RoundedCornerShape(4.dp))
                                .clickable {
                                    cardRange = range
                                    onChartTap()   // 바텀시트 열기 (range는 ViewModel에서 설정됨)
                                }
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(range.label, fontSize = 10.sp, color = if (isSelected) Gold24K else Color.Gray, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Text("차트 상세 ▸", fontSize = 9.sp, color = Color.Gray.copy(0.5f), modifier = Modifier.align(Alignment.CenterVertically))
                }
            }
        }

        // 편집 모드: 삭제 ❌ 버튼 (카드 우상단)
        AnimatedVisibility(
            visible = isEditMode,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(200)),
            modifier = Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-8).dp)
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFF4D4D))
                    .clickable { onDelete() },
                contentAlignment = Alignment.Center
            ) {
                Text("✕", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
// 차트 상세 바텀시트 (팬 + 핀치줌)
// ─────────────────────────────────────────────────────────────
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockChartBottomSheet(
    item: StockPriceItem,
    chartData: StockChartData?,
    chartRange: ChartRange,
    isLoading: Boolean,
    onRangeSelected: (ChartRange) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF12151F),
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            // ── 헤더 ─────────────────────────────────────────
            val isPositive = item.change >= 0.0
            val trendColor = if (isPositive) Color(0xFFFF4D4D) else Color(0xFF4D94FF)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(item.name, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Color.White)
                    Text(item.symbol, fontSize = 12.sp, color = Color.Gray)
                }
                Column(horizontalAlignment = Alignment.End) {
                    val formattedPrice = formatStockPrice(item.price, item.currencyType)
                    Text(formattedPrice, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = Color.White)
                    val prefix = if (isPositive) "+" else ""
                    val formattedAmount = formatStockPrice(item.changeAmount, item.currencyType)
                    val finalAmountText = if (item.changeAmount > 0.0) "+$formattedAmount" else formattedAmount
                    Text(
                        text = "$finalAmountText (${prefix}${String.format("%.2f", item.change)}%)",
                        color = trendColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val isRealtime = item.delayInfo == "실시간급"
                val fgColor = if (isRealtime) Color(0xFF2ECC71) else Color.LightGray.copy(0.6f)
                Box(modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(fgColor.copy(0.1f)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                    Text(item.delayInfo, fontSize = 10.sp, color = fgColor, fontWeight = FontWeight.Bold)
                }
                if (item.updateTime.isNotBlank()) {
                    Text("기준: ${item.updateTime}", fontSize = 10.sp, color = Color.Gray)
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = Color.White.copy(0.08f))

            // ── 기간 탭 ──────────────────────────────────────
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChartRange.values().forEach { range ->
                    val selected = chartRange == range
                    FilterChip(
                        selected = selected,
                        onClick = { onRangeSelected(range) },
                        label = { Text(range.label, fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Gold24K.copy(0.25f),
                            selectedLabelColor = Gold24K,
                            containerColor = Color.White.copy(0.05f),
                            labelColor = Color.Gray
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // ── 인터랙티브 캔버스 차트 ────────────────────────
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(0.3f)),
                contentAlignment = Alignment.Center
            ) {
                if (isLoading || chartData == null) {
                    CircularProgressIndicator(color = Gold24K, modifier = Modifier.size(36.dp))
                } else if (chartData.prices.isEmpty()) {
                    Text("차트 데이터 없음", color = Color.Gray)
                } else {
                    val isPos = item.change >= 0.0
                    val lineColor = if (isPos) Color(0xFFFF4D4D) else Color(0xFF4D94FF)
                    val prices = chartData.prices
                    val timestamps = chartData.timestamps
                    val volumes = chartData.volumes

                    // 제스처 상태: offsetX (팬), zoomX (줌)
                    var offsetX by remember { mutableStateOf(0f) }
                    var zoomX by remember { mutableStateOf(1f) }
                    // 크로스헤어 상태
                    var touchX by remember { mutableStateOf<Float?>(null) }

                    val transformableState = rememberTransformableState { zoomChange, panChange, _ ->
                        zoomX = (zoomX * zoomChange).coerceIn(0.5f, 5f)
                        offsetX = (offsetX + panChange.x).coerceIn(
                            -(prices.size * 4f * zoomX),
                            prices.size * 4f * zoomX
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .transformable(state = transformableState)
                            .pointerInput(prices) {
                                detectHorizontalDragGestures { change, dragAmount ->
                                    change.consume()
                                    touchX = change.position.x
                                    offsetX = (offsetX + dragAmount).coerceIn(
                                        -(prices.size * 8f),
                                        prices.size * 8f
                                    )
                                }
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val w = size.width
                            val h = size.height
                            val padding = 16f
                            val chartH = h - padding * 2

                            val count = prices.size
                            if (count < 2) return@Canvas

                            // 뷰포트 범위: zoomX에 따라 보이는 데이터 범위
                            val visibleCount = (count / zoomX).toInt().coerceIn(5, count)
                            val maxStartIdx = (count - visibleCount).coerceAtLeast(0)
                            val startIdxFloat = ((-offsetX / w) * count).coerceIn(0f, maxStartIdx.toFloat())
                            val startIdx = startIdxFloat.toInt()
                            val endIdx = (startIdx + visibleCount).coerceAtMost(count)

                            val visiblePrices = prices.subList(startIdx, endIdx)
                            val minVal = visiblePrices.minOrNull() ?: 0f
                            val maxVal = visiblePrices.maxOrNull() ?: 1f
                            val valRange = (maxVal - minVal).coerceAtLeast(0.1f)

                            val path = Path()
                            val fillPath = Path()

                            visiblePrices.forEachIndexed { i, v ->
                                val x = (i.toFloat() / (visiblePrices.size - 1)) * w
                                val y = padding + chartH - ((v - minVal) / valRange) * chartH
                                if (i == 0) { path.moveTo(x, y); fillPath.moveTo(x, h); fillPath.lineTo(x, y) }
                                else { path.lineTo(x, y); fillPath.lineTo(x, y) }
                                if (i == visiblePrices.size - 1) { fillPath.lineTo(x, h); fillPath.close() }
                            }

                            // 그라디언트 배경
                            drawPath(fillPath, Brush.verticalGradient(listOf(lineColor.copy(0.25f), Color.Transparent), padding, h))
                            // 가격 라인 (둥근 끝 처리)
                            drawPath(path, lineColor, style = Stroke(2.5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))

                            // ── Y축 수평 그리드 (4단계) ──────────────────
                            val gridSteps = 4
                            for (i in 0..gridSteps) {
                                val yPos = padding + (chartH / gridSteps) * i
                                drawLine(
                                    color = Color.White.copy(alpha = 0.07f),
                                    start = Offset(0f, yPos),
                                    end = Offset(w, yPos),
                                    strokeWidth = 0.5.dp.toPx()
                                )
                            }

                            // ── Y축 수평 그리드 (4단계) 레이블은 Canvas 외부 Compose에서 처리

                            // 크로스헤어
                            touchX?.let { tx ->
                                val clampedTx = tx.coerceIn(0f, w)
                                // 수직선
                                drawLine(Color.White.copy(0.35f), Offset(clampedTx, padding), Offset(clampedTx, h - padding), strokeWidth = 1.dp.toPx())
                                // 가격 계산
                                val idx = ((clampedTx / w) * (visiblePrices.size - 1)).toInt().coerceIn(0, visiblePrices.lastIndex)
                                val priceAtTouch = visiblePrices.getOrNull(idx)
                                val cy = if (priceAtTouch != null) padding + chartH - ((priceAtTouch - minVal) / valRange) * chartH else h / 2
                                // 가격 도트 (흰 테두리 + 라인 색 내부)
                                drawCircle(Color.White, radius = 5.5.dp.toPx(), center = Offset(clampedTx, cy))
                                drawCircle(lineColor, radius = 4.dp.toPx(), center = Offset(clampedTx, cy))
                                // 수평선 (점선 효과)
                                drawLine(lineColor.copy(0.5f), Offset(0f, cy), Offset(w, cy), strokeWidth = 0.5.dp.toPx())
                            }
                        }  // end Canvas

                        // ── Y축 가격 레이블 (Compose Text 오버레이) ──────────
                        BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(end = 2.dp)) {
                            val chartH2 = maxHeight
                            val padding2 = 4.dp
                            val visiblePricesSnap = run {
                                val count = prices.size
                                val vc = (count / zoomX).toInt().coerceIn(5, count)
                                val maxS = (count - vc).coerceAtLeast(0)
                                val si = ((-offsetX / 1f) * count / 1f).toFloat().coerceIn(0f, maxS.toFloat()).toInt()
                                val ei = (si + vc).coerceAtMost(count)
                                prices.subList(si, ei)
                            }
                            val minP = visiblePricesSnap.minOrNull() ?: 0f
                            val maxP = visiblePricesSnap.maxOrNull() ?: 1f
                            listOf(0, 1, 2).forEach { i ->
                                val fraction = i.toFloat() / 2f
                                val priceLabel = minP + (maxP - minP) * (1f - fraction)
                                val yOffset = (chartH2 * fraction)
                                Box(
                                    modifier = Modifier
                                        .wrapContentSize()
                                        .align(Alignment.TopEnd)
                                        .offset(y = yOffset - 8.dp)
                                ) {
                                    Text(
                                        text = formatChartPrice(priceLabel, item.currencyType),
                                        fontSize = 8.sp,
                                        color = Color.White.copy(0.45f),
                                        textAlign = TextAlign.End
                                    )
                                }
                            }
                        }

                        // 크로스헤어 가격 말풍선

                        touchX?.let { tx ->
                            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                val density = LocalDensity.current
                                val wPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)

                                // 캔버스와 동일하게 픽셀 폭 기준으로 보이는 구간/인덱스 계산
                                val count2 = prices.size
                                val visibleCount2 = (count2 / zoomX).toInt().coerceIn(5, count2)
                                val maxStart2 = (count2 - visibleCount2).coerceAtLeast(0)
                                val startIdx2 = ((-offsetX / wPx) * count2).coerceIn(0f, maxStart2.toFloat()).toInt()
                                val endIdx2 = (startIdx2 + visibleCount2).coerceAtMost(count2)
                                val visiblePrices2 = prices.subList(startIdx2, endIdx2)
                                val visibleTs = if (timestamps.size >= endIdx2) timestamps.subList(startIdx2, endIdx2) else emptyList()
                                val visibleVols = if (volumes.size >= endIdx2) volumes.subList(startIdx2, endIdx2) else emptyList()

                                // tx(픽셀) ÷ wPx(픽셀) → 0~1 비율 → 인덱스 (드래그 시 실시간 반영)
                                val idx = if (visiblePrices2.size > 1)
                                    ((tx / wPx) * (visiblePrices2.size - 1)).toInt().coerceIn(0, visiblePrices2.lastIndex)
                                else 0
                                val priceVal = visiblePrices2.getOrNull(idx)
                                val tsVal = visibleTs.getOrNull(idx)
                                val volVal = visibleVols.getOrNull(idx)

                                if (priceVal != null) {
                                    val formP = formatChartPrice(priceVal, item.currencyType)
                                    // 표시 구간 시작점 대비 등락률
                                    val baseP = visiblePrices2.firstOrNull() ?: priceVal
                                    val chgPct = if (baseP != 0f) (priceVal - baseP) / baseP * 100f else 0f
                                    val chgColor = if (chgPct >= 0f) Color(0xFFFF4D4D) else Color(0xFF4D94FF)
                                    val timeStr = if (tsVal != null && tsVal > 0L) {
                                        val pattern = when (chartRange) {
                                            ChartRange.TODAY -> "MM/dd HH:mm"
                                            ChartRange.WEEK -> "MM/dd HH:mm"
                                            else -> "yyyy/MM/dd"
                                        }
                                        SimpleDateFormat(pattern, Locale.KOREA).format(Date(tsVal * 1000L))
                                    } else ""

                                    val xDp = with(density) { tx.toDp() }
                                    val bubbleAlignEnd = tx > wPx * 0.6f

                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(start = if (bubbleAlignEnd) 0.dp else xDp.coerceIn(0.dp, maxWidth - 90.dp))
                                            .padding(end = if (bubbleAlignEnd) (maxWidth - xDp).coerceIn(0.dp, maxWidth - 90.dp) else 0.dp)
                                            .padding(top = 6.dp)
                                            .let { if (bubbleAlignEnd) it.wrapContentWidth(Alignment.End) else it }
                                    ) {
                                        Card(
                                            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E2235)),
                                            border = androidx.compose.foundation.BorderStroke(0.5.dp, Color.White.copy(0.2f)),
                                            shape = RoundedCornerShape(6.dp),
                                            elevation = CardDefaults.cardElevation(4.dp)
                                        ) {
                                            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                                                Text(formP, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                                Text(
                                                    text = "${if (chgPct >= 0f) "+" else ""}${String.format("%.2f", chgPct)}%",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = chgColor
                                                )
                                                if (volVal != null && volVal > 0L) {
                                                    Text("거래량 ${formatVolume(volVal)}", fontSize = 9.sp, color = Color.LightGray.copy(0.7f))
                                                }
                                                if (timeStr.isNotEmpty()) Text(timeStr, fontSize = 9.sp, color = Color.Gray)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 하단 힌트
                    Box(modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(bottom = 4.dp), contentAlignment = Alignment.Center) {
                        Text("← 드래그로 이동  |  핀치로 확대/축소", fontSize = 9.sp, color = Color.Gray.copy(0.5f))
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}



@Composable
private fun PortfolioAnalysisCard(
    analysis: String?,
    loading: Boolean,
    analyzedAt: String?,
    onAnalyze: () -> Unit,
    onRefresh: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Gold24K.copy(alpha = 0.08f)),
        border = androidx.compose.foundation.BorderStroke(0.6.dp, Gold24K.copy(0.35f)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("🤖 포트폴리오 종합 분석", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Gold24K)
                if (analysis != null && !loading) {
                    TextButton(onClick = onRefresh, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                        Icon(Icons.Default.Refresh, null, tint = Gold24K, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("다시 분석", color = Gold24K, fontSize = 12.sp)
                    }
                }
            }
            when {
                loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Gold24K)
                    Spacer(Modifier.width(8.dp))
                    Text("관심종목 실적을 모아 분석 중입니다…", fontSize = 12.sp, color = Color.White.copy(0.7f))
                }
                analysis == null -> {
                    Text(
                        "관심종목들의 최근 실적을 모아 전체 흐름·상대 우열·집중 리스크를 AI가 한 번에 정리해 드려요. (국내 상장사 실적 기준)",
                        fontSize = 12.sp, color = Color.White.copy(0.65f), lineHeight = 17.sp
                    )
                    Button(
                        onClick = onAnalyze,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Gold24K.copy(alpha = 0.18f))
                    ) {
                        Icon(Icons.Default.AutoAwesome, null, tint = Gold24K, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("종합 분석 실행", color = Gold24K)
                    }
                }
                else -> {
                    MarkdownText(analysis, color = Color.White.copy(0.9f), fontSize = 13.sp)
                    if (!analyzedAt.isNullOrBlank()) {
                        Text("분석 시각: $analyzedAt · 참고용", fontSize = 10.sp, color = Color.White.copy(0.4f))
                    }
                }
            }
        }
    }
}

@Composable
fun DisclosuresTab(viewModel: StockViewModel, isLoading: Boolean) {
    val disclosures by viewModel.disclosures.collectAsState()
    val isAiSummarizing by viewModel.isAiSummarizing.collectAsState()
    val activeDisclosure by viewModel.activeAiSummaryDisclosure.collectAsState()
    val selectedFilterDays by viewModel.selectedDateFilterDays.collectAsState()
    val showHidden by viewModel.showHidden.collectAsState()
    val hiddenIds by viewModel.hiddenIds.collectAsState()

    // 과거 실적 조회 + 회사 검색
    val financialHistory by viewModel.financialHistory.collectAsState()
    val historyTitle by viewModel.financialHistoryTitle.collectAsState()
    val historyLoading by viewModel.financialHistoryLoading.collectAsState()
    val trendComment by viewModel.financialTrendComment.collectAsState()
    val trendLoading by viewModel.financialTrendLoading.collectAsState()
    val corpResults by viewModel.corpSearchResults.collectAsState()
    val corpSearchLoading by viewModel.corpSearchLoading.collectAsState()
    var showHistoryDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    // 탭이 보이는 동안만 active=true → 백그라운드(다른 탭)에서 분석 완료 시 알림으로 안내
    DisposableEffect(Unit) {
        viewModel.setDisclosureTabActive(true)
        onDispose { viewModel.setDisclosureTabActive(false) }
    }

    if (showHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showHistoryDialog = false; viewModel.clearFinancialHistory() },
            title = { Text("📊 ${historyTitle} 과거 실적", fontWeight = FontWeight.Bold, color = Gold24K) },
            text = {
                when {
                    historyLoading -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = Gold24K, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp)); Text("과거 실적을 불러오는 중…", color = Color.White.copy(0.8f), fontSize = 13.sp)
                    }
                    financialHistory.isEmpty() -> Text("조회된 과거 실적이 없습니다. (DART에 재무 데이터가 없거나 비12월 결산일 수 있어요)", color = Color.White.copy(0.8f), fontSize = 13.sp)
                    else -> LazyColumn(modifier = Modifier.heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            Text(
                                "매출·영업이익·당기순이익 (분기·반기는 누적). 괄호는 전년 동기 대비.\n" +
                                "각 카드 우측 '연결'=연결재무제표(자회사 실적 포함), '개별'=별도재무제표. (표시용 라벨이며 누르는 버튼 아님)",
                                fontSize = 10.sp, color = Color.Gray
                            )
                        }
                        items(financialHistory) { p ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = DeepCharcoal.copy(0.85f)),
                                border = androidx.compose.foundation.BorderStroke(0.5.dp, Gold24K.copy(0.15f))
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Column {
                                            Text(p.reportLabel, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                                            Text("회계 기준 ${periodEndLabel(p.year, p.reprtCode)}", fontSize = 10.sp, color = Color.Gray)
                                        }
                                        Text(p.fsDiv, fontSize = 10.sp, color = Gold24K.copy(0.8f))
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    FinancialRow("매출액", p.revenue, p.revenuePrev)
                                    FinancialRow("영업이익", p.operatingProfit, p.operatingProfitPrev)
                                    FinancialRow("당기순이익", p.netIncome, p.netIncomePrev)
                                }
                            }
                        }
                        // 🤖 추세 종합 AI 코멘트 (다분기 흐름 1회 요약)
                        item {
                            when {
                                trendLoading -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                                    CircularProgressIndicator(color = Gold24K, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(8.dp)); Text("추세를 종합 분석하는 중…", color = Color.White.copy(0.8f), fontSize = 13.sp)
                                }
                                trendComment != null -> Card(
                                    colors = CardDefaults.cardColors(containerColor = Gold24K.copy(0.08f)),
                                    border = androidx.compose.foundation.BorderStroke(0.5.dp, Gold24K.copy(0.35f))
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                                        MarkdownText(trendComment ?: "", color = Color.White.copy(0.92f), fontSize = 13.sp)
                                        Spacer(Modifier.height(6.dp))
                                        TextButton(
                                            onClick = { viewModel.generateFinancialTrendComment(forceRefresh = true) },
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                        ) { Text("🔄 다시 분석", color = Gold24K, fontSize = 12.sp) }
                                    }
                                }
                                else -> OutlinedButton(
                                    onClick = { viewModel.generateFinancialTrendComment() },
                                    modifier = Modifier.fillMaxWidth(),
                                    border = androidx.compose.foundation.BorderStroke(0.5.dp, Gold24K.copy(0.5f))
                                ) { Text("🤖 추세 종합 AI 코멘트", color = Gold24K, fontSize = 13.sp) }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showHistoryDialog = false; viewModel.clearFinancialHistory() }) { Text("닫기", color = Gold24K) } }
        )
    }

    var showReportDialog by remember { mutableStateOf(false) }
    var reportContent by remember { mutableStateOf("") }
    var reportTitle by remember { mutableStateOf("") }
    val context = androidx.compose.ui.platform.LocalContext.current

    if (showReportDialog && activeDisclosure != null) {
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = {
                Text(
                    text = "📊 AI 실적 요약 - ${activeDisclosure?.corp_name}",
                    fontWeight = FontWeight.Bold,
                    color = Gold24K
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = activeDisclosure?.report_nm ?: "",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = Color.Gray,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    HorizontalDivider(modifier = Modifier.padding(bottom = 12.dp))
                    
                    // 간단한 커스텀 마크다운 렌더러 처리
                    val lines = reportContent.split("\n")
                    lines.forEach { line ->
                        when {
                            line.startsWith("###") -> {
                                Text(
                                    text = line.replace("###", "").trim(),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = Gold24K,
                                    modifier = Modifier.padding(vertical = 6.dp)
                                )
                            }
                            line.startsWith("*") || line.startsWith("-") -> {
                                Row(modifier = Modifier.padding(vertical = 3.dp)) {
                                    Text("• ", color = Gold24K, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = line.substring(1).trim(),
                                        fontSize = 13.sp,
                                        color = Color.White.copy(alpha = 0.9f)
                                    )
                                }
                            }
                            line.matches(Regex("^[0-9]+\\..*")) -> {
                                Row(modifier = Modifier.padding(vertical = 4.dp)) {
                                    val numPart = line.takeWhile { it != '.' } + "."
                                    val rest = line.dropWhile { it != '.' }.drop(1).trim()
                                    Text("$numPart ", color = Gold24K, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = rest,
                                        fontSize = 13.sp,
                                        color = Color.White.copy(alpha = 0.9f)
                                    )
                                }
                            }
                            line.isNotBlank() -> {
                                Text(
                                    text = line.trim(),
                                    fontSize = 13.sp,
                                    color = Color.White.copy(alpha = 0.8f),
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                            }
                        }
                    }
                    // 🔴 AI가 쓴 글 끝에 «이상하면 알려 달라»를 둔다(2026-09-23 · Play 정책 대응).
                    AiReportLink(what = "${activeDisclosure?.corp_name ?: ""} AI 실적 요약", content = reportContent)
                }
            },
            confirmButton = {
                Button(
                    onClick = { showReportDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = Gold24K, contentColor = Color.Black)
                ) {
                    Text("확인", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    activeDisclosure?.let { d ->
                        viewModel.summarizeDisclosure(d, forceRefresh = true) { success, result ->
                            if (success) reportContent = result
                        }
                    }
                }) {
                    Text("🔄 재분석", color = Gold24K, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (isAiSummarizing) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(1f)
                .background(Color.Black.copy(alpha = 0.6f)),
            contentAlignment = Alignment.Center
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = DeepCharcoal),
                border = androidx.compose.foundation.BorderStroke(1.dp, Gold24K.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = Gold24K)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Gemini AI가 실적 재무 수치를 분석하는 중입니다...", color = Color.White, fontSize = 13.sp)
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 검색·조회기간·숨김보기 헤더 — 회사 리스트와 함께 스크롤(위로 올리면 목록이 화면을 꽉 채움)
        item {
          Column {
        // 회사명으로 과거 실적 검색 (리스트에 없는 회사도 이름으로 조회)
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it; viewModel.searchCompany(it) },
            label = { Text("회사명으로 과거 실적 검색 (예: 삼성전자)") },
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Gold24K) },
            trailingIcon = {
                if (searchQuery.isNotBlank()) IconButton(onClick = { searchQuery = ""; viewModel.clearCorpSearch() }) {
                    Icon(Icons.Default.Close, contentDescription = "지우기")
                }
            },
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
        )
        if (corpSearchLoading) {
            LinearProgressIndicator(color = Gold24K, modifier = Modifier.fillMaxWidth().height(2.dp))
        }
        if (searchQuery.isNotBlank() && corpResults.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1D27)),
                border = androidx.compose.foundation.BorderStroke(0.5.dp, Gold24K.copy(0.2f)),
                modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).padding(bottom = 8.dp)
            ) {
                LazyColumn {
                    items(corpResults) { c ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    searchQuery = ""; viewModel.clearCorpSearch()
                                    viewModel.loadFinancialHistory(c.corpCode, c.corpName)
                                    showHistoryDialog = true
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(c.corpName, color = Color.White, fontSize = 13.sp)
                            Text(c.stockCode, color = Color.Gray, fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        // 기간 필터 로우
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("조회 기간:", fontSize = 12.sp, color = Color.Gray)
            
            val filterOptions = listOf(
                Pair(1, "1일"),
                Pair(3, "3일"),
                Pair(7, "1주일"),
                Pair(30, "1개월")
            )

            filterOptions.forEach { opt ->
                val selected = selectedFilterDays == opt.first
                InputChip(
                    selected = selected,
                    onClick = { viewModel.setDateFilter(opt.first) },
                    label = { Text(opt.second, fontSize = 11.sp) },
                    colors = InputChipDefaults.inputChipColors(
                        selectedContainerColor = Gold24K,
                        selectedLabelColor = Color.Black,
                        containerColor = DeepCharcoal,
                        labelColor = Color.White.copy(alpha = 0.6f)
                    ),
                    border = InputChipDefaults.inputChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = if (selected) Gold24K else Color.White.copy(alpha = 0.1f)
                    )
                )
            }
        }

        // 숨긴 항목 보기 토글
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val hiddenCount = hiddenIds.size
            FilterChip(
                selected = showHidden,
                onClick = { viewModel.toggleShowHidden() },
                label = {
                    Text(
                        if (showHidden) "숨김 항목 표시 중" else "숨김 보기${if (hiddenCount > 0) " ($hiddenCount)" else ""}",
                        fontSize = 11.sp
                    )
                },
                leadingIcon = {
                    Icon(
                        if (showHidden) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Gold24K.copy(0.25f),
                    selectedLabelColor = Gold24K,
                    selectedLeadingIconColor = Gold24K
                )
            )
        }
          }
        }

        if (isLoading && disclosures.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Gold24K)
                }
            }
        } else if (disclosures.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) {
                    Text("선택한 기간 동안 등록된 실적 공시가 없습니다.", color = Color.Gray)
                }
            }
        } else {
            items(disclosures) { item ->
                DisclosureCard(
                    item = item,
                    isHidden = item.rcept_no in hiddenIds,
                    onClick = {
                        viewModel.summarizeDisclosure(item) { success, result ->
                            if (success) {
                                reportContent = result
                                reportTitle = item.corp_name
                                showReportDialog = true
                            } else {
                                android.widget.Toast.makeText(context, result, android.widget.Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    onToggleFavorite = { viewModel.toggleFavorite(item) },
                    onToggleHidden = { viewModel.toggleHidden(item) },
                    onHistory = {
                        viewModel.loadFinancialHistory(item.corp_code, item.corp_name)
                        showHistoryDialog = true
                    }
                )
            }
        }
    }
}

// 정기보고서 코드 → 회계 기준월(회계기간 말). 실제 공시 접수일이 아니라 '어느 기간 실적인지' 표기용.
private fun periodEndLabel(year: String, reprtCode: String): String = when (reprtCode) {
    "11013" -> "$year.03"   // 1분기
    "11012" -> "$year.06"   // 반기
    "11014" -> "$year.09"   // 3분기
    "11011" -> "$year.12"   // 사업(연간)
    else -> year
}

@Composable
fun DisclosureCard(
    item: EarningsDisclosure,
    isHidden: Boolean = false,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit = {},
    onToggleHidden: () -> Unit = {},
    onHistory: () -> Unit = {}
) {
    // 레거시 숨김 항목 등 rcept_dt가 비었거나 형식이 짧을 수 있으므로 방어적으로 포맷.
    val dateText = if (item.rcept_dt.length >= 8)
        "${item.rcept_dt.take(4)}.${item.rcept_dt.substring(4, 6)}.${item.rcept_dt.substring(6)}"
    else item.rcept_dt

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            // 즐겨찾기도 '투명'이 아니라 불투명 골드 강조로(가독성 확보, 뒤 엠블럼이 비치지 않도록)
            // 숨김 항목(숨김 보기 모드에서만 보임)은 흐리게 처리해 일반 항목과 구분.
            containerColor = when {
                isHidden -> Color(0xFF15171C)
                item.isFavorite -> Color(0xFF2E2814)
                else -> DeepCharcoal.copy(alpha = 0.85f)
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = androidx.compose.foundation.BorderStroke(if (item.isFavorite) 1.dp else 0.5.dp, Gold24K.copy(alpha = if (item.isFavorite) 0.5f else 0.15f))
    ) {
        Column(modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(onClick = onToggleFavorite, modifier = Modifier.size(28.dp)) {
                        Icon(
                            if (item.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = "즐겨찾기",
                            tint = if (item.isFavorite) Gold24K else Color.Gray,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        item.corp_name.ifBlank { "(이전에 숨긴 공시)" },
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = if (isHidden) Color.White.copy(alpha = 0.55f) else Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isHidden) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            "숨김",
                            fontSize = 10.sp,
                            color = Color.Black,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .background(Gold24K.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(dateText, fontSize = 11.sp, color = Color.Gray)
                    IconButton(onClick = onToggleHidden, modifier = Modifier.size(28.dp)) {
                        Icon(
                            if (isHidden) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            contentDescription = if (isHidden) "숨김 해제" else "숨기기",
                            tint = if (isHidden) Gold24K else Color.Gray.copy(alpha = 0.7f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(4.dp))
            
            Text(
                item.report_nm,
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.8f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 뱃지 판별
                when {
                    item.isTurnaround -> {
                        BadgeView("흑자전환 🟢", Color(0xFF2ECC71))
                    }
                    item.isSurprise == true -> {
                        BadgeView("어닝 서프라이즈 🚀", Color(0xFFFF4D4D))
                    }
                    item.isSurprise == false -> {
                        BadgeView("어닝 쇼크 📉", Color(0xFF4D94FF))
                    }
                }

                if (item.aiSummary != null) {
                    BadgeView("AI 분석완료 📄", Gold24K)
                } else {
                    BadgeView("AI 미분석 🔍", Color.LightGray.copy(alpha = 0.5f))
                }

                // 과거 실적 보기 (이 회사의 corp_code로 최근 정기보고서 조회)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Gold24K.copy(alpha = 0.12f))
                        .border(0.5.dp, Gold24K.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
                        .clickable(onClick = onHistory)
                        .padding(vertical = 2.dp, horizontal = 6.dp)
                ) {
                    Text("📊 과거실적", color = Gold24K, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** 과거 실적 다이얼로그의 한 계정 줄 (현재값 + 전년 동기 대비 %). */
@Composable
fun FinancialRow(label: String, current: Long, previous: Long) {
    fun fmt(v: Long): String = when {
        kotlin.math.abs(v) >= 1_000_000_000_000L -> String.format("%.2f조", v / 1_000_000_000_000.0)
        kotlin.math.abs(v) >= 100_000_000L -> String.format("%,.0f억", v / 100_000_000.0)
        v == 0L -> "-"
        else -> String.format("%,d", v)
    }
    val yoy: String = if (previous != 0L) {
        val pct = (current - previous).toDouble() / kotlin.math.abs(previous.toDouble()) * 100.0
        String.format("%+.1f%%", pct)
    } else ""
    val yoyColor = when {
        previous == 0L -> Color.Gray
        current >= previous -> Color(0xFF2ECC71)
        else -> Color(0xFF4D94FF)
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White.copy(0.6f), fontSize = 12.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(fmt(current), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            if (yoy.isNotBlank()) {
                Spacer(Modifier.width(6.dp))
                Text("($yoy)", color = yoyColor, fontSize = 10.sp)
            }
        }
    }
}

@Composable
fun BadgeView(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(color.copy(alpha = 0.15f))
            .border(0.5.dp, color.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
            .padding(vertical = 2.dp, horizontal = 6.dp)
    ) {
        Text(text, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun ExpectedCalendarTab(viewModel: StockViewModel, isLoading: Boolean) {
    val expectedEarnings by viewModel.expectedEarnings.collectAsState()
    
    var showReportDialog by remember { mutableStateOf(false) }
    var reportContent by remember { mutableStateOf("") }
    var reportTitle by remember { mutableStateOf("") }
    var isGeneratingReport by remember { mutableStateOf(false) }
    var selectedExpected by remember { mutableStateOf<ExpectedEarnings?>(null) }

    // 실적 뉴스·전망: 종목별 '실적' 뉴스 다이얼로그
    val earningsNews by viewModel.earningsNews.collectAsState()
    val earningsNewsTitle by viewModel.earningsNewsTitle.collectAsState()
    val earningsNewsLoading by viewModel.earningsNewsLoading.collectAsState()
    var showNewsDialog by remember { mutableStateOf(false) }
    val newsCtx = androidx.compose.ui.platform.LocalContext.current

    if (showNewsDialog) {
        AlertDialog(
            onDismissRequest = { showNewsDialog = false; viewModel.clearEarningsNews() },
            title = { Text("📰 ${earningsNewsTitle} 실적 뉴스", fontWeight = FontWeight.Bold, color = Gold24K) },
            text = {
                when {
                    earningsNewsLoading -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = Gold24K, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("실적 관련 뉴스를 불러오는 중…", color = Color.White.copy(0.8f), fontSize = 13.sp)
                    }
                    earningsNews.isEmpty() -> Text("관련 뉴스를 찾지 못했어요. 잠시 후 다시 시도해 주세요.", color = Color.White.copy(0.8f), fontSize = 13.sp)
                    else -> LazyColumn(
                        modifier = Modifier.heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(earningsNews) { n ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val url = n.resolvedUrl.ifBlank { n.link }
                                        if (url.startsWith("http")) {
                                            try {
                                                newsCtx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                                            } catch (e: Exception) {
                                                android.widget.Toast.makeText(newsCtx, "브라우저를 열 수 없습니다.", android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                colors = CardDefaults.cardColors(containerColor = DeepCharcoal.copy(alpha = 0.85f)),
                                border = androidx.compose.foundation.BorderStroke(0.5.dp, Gold24K.copy(alpha = 0.15f))
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(n.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                                    Spacer(Modifier.height(2.dp))
                                    Text("${n.source} · ${n.pubDate}", color = Color.White.copy(0.5f), fontSize = 10.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNewsDialog = false; viewModel.clearEarningsNews() }) { Text("닫기", color = Gold24K) }
            }
        )
    }

    // 탭이 보이는 동안만 active=true → 백그라운드/다른 메뉴에서 완료 시 알림·배너로 안내
    DisposableEffect(Unit) {
        viewModel.setExpectedTabActive(true)
        onDispose { viewModel.setExpectedTabActive(false) }
    }

    if (isGeneratingReport) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(1f)
                .background(Color.Black.copy(alpha = 0.6f)),
            contentAlignment = Alignment.Center
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = DeepCharcoal),
                border = androidx.compose.foundation.BorderStroke(1.dp, Gold24K.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = Gold24K)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("AI가 실적 사전 전망 리포트를 작성하는 중입니다...", color = Color.White, fontSize = 13.sp)
                }
            }
        }
    }

    if (showReportDialog) {
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = {
                Text(
                    text = "🗓️ AI 사전 전망 - $reportTitle",
                    fontWeight = FontWeight.Bold,
                    color = Gold24K
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    val lines = reportContent.split("\n")
                    lines.forEach { line ->
                        when {
                            line.startsWith("###") -> {
                                Text(
                                    text = line.replace("###", "").trim(),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = Gold24K,
                                    modifier = Modifier.padding(vertical = 6.dp)
                                )
                            }
                            line.startsWith("*") || line.startsWith("-") -> {
                                Row(modifier = Modifier.padding(vertical = 3.dp)) {
                                    Text("• ", color = Gold24K, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = line.substring(1).trim(),
                                        fontSize = 13.sp,
                                        color = Color.White.copy(alpha = 0.9f)
                                    )
                                }
                            }
                            line.matches(Regex("^[0-9]+\\..*")) -> {
                                Row(modifier = Modifier.padding(vertical = 4.dp)) {
                                    val numPart = line.takeWhile { it != '.' } + "."
                                    val rest = line.dropWhile { it != '.' }.drop(1).trim()
                                    Text("$numPart ", color = Gold24K, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = rest,
                                        fontSize = 13.sp,
                                        color = Color.White.copy(alpha = 0.9f)
                                    )
                                }
                            }
                            line.isNotBlank() -> {
                                Text(
                                    text = line.trim(),
                                    fontSize = 13.sp,
                                    color = Color.White.copy(alpha = 0.8f),
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                            }
                        }
                    }
                    // 🔴 AI가 쓴 글 끝에 «이상하면 알려 달라»를 둔다(2026-09-23 · Play 정책 대응).
                    AiReportLink(what = "$reportTitle AI 사전 전망", content = reportContent)
                }
            },
            confirmButton = {
                Button(
                    onClick = { showReportDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = Gold24K, contentColor = Color.Black)
                ) {
                    Text("확인", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    selectedExpected?.let { exp ->
                        isGeneratingReport = true
                        viewModel.generatePreReport(exp, forceRefresh = true) { report ->
                            isGeneratingReport = false
                            reportContent = report
                        }
                    }
                }) {
                    Text("🔄 재분석", color = Gold24K, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (isLoading && expectedEarnings.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Gold24K)
        }
    } else if (expectedEarnings.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("발표 예정인 공시 일정이 없습니다.", color = Color.Gray)
        }
    } else {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Text(
                    text = "ℹ️ 아래 목록은 증시 대시보드 '관심종목' 중 한국 상장사(DART 등록)만 표시됩니다. 지수·해외·가상자산(예: 코스피·테슬라·비트코인)은 실적 공시가 없어 제외됩니다.\n" +
                        "· 종목 추가/삭제: '시세 및 차트' 탭의 관심종목(＋·편집), 또는 설정 > 증시 > ‘📈 증시 대시보드 관심종목’. (설정 > 증시의 ‘📰 뉴스탭 증시 키워드’와는 다른 목록입니다)\n" +
                        "· 카드를 누르면 AI 사전 전망, [📰 실적 뉴스]로 예상·전망 기사를 확인하세요. (표시된 날짜는 실제 발표일이 아니라 정기보고서 법정 제출기한 참고)",
                    fontSize = 11.sp,
                    color = Color.Gray,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }
            items(expectedEarnings) { item ->
                ExpectedEarningsCard(
                    item = item,
                    onNews = {
                        viewModel.loadEarningsNews(item.corp_name)
                        showNewsDialog = true
                    },
                    onReport = {
                        selectedExpected = item
                        isGeneratingReport = true
                        viewModel.generatePreReport(item) { report ->
                            isGeneratingReport = false
                            reportContent = report
                            reportTitle = item.corp_name
                            showReportDialog = true
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun ExpectedEarningsCard(item: ExpectedEarnings, onNews: () -> Unit, onReport: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onReport),
        colors = CardDefaults.cardColors(containerColor = DeepCharcoal.copy(alpha = 0.85f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = androidx.compose.foundation.BorderStroke(0.5.dp, Gold24K.copy(alpha = 0.15f))
    ) {
      Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 날짜 박스
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Gold24K.copy(alpha = 0.15f))
                    .border(1.dp, Gold24K.copy(alpha = 0.4f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("기한", fontSize = 9.sp, color = Gold24K, fontWeight = FontWeight.Bold)
                    Text(item.release_date, fontSize = 14.sp, color = Gold24K, fontWeight = FontWeight.ExtraBold)
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            // 내용
            Column(modifier = Modifier.weight(1f)) {
                Text(item.corp_name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Gold24K.copy(alpha = 0.12f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(item.consensus_revenue, fontSize = 11.sp, color = Gold24K, fontWeight = FontWeight.Bold)
                    }
                    Text(item.consensus_profit, fontSize = 11.sp, color = Color.Gray)
                }
            }

            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = "AI 사전 전망 보기",
                tint = Gold24K.copy(alpha = 0.7f)
            )
        }
        HorizontalDivider(color = Gold24K.copy(alpha = 0.12f))
        TextButton(
            onClick = onNews,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Text("📰 실적 뉴스 보기", color = Gold24K, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
      }
    }
}

/**
 * 「🚩 이 분석 신고」 — AI가 쓴 글 옆에 **앱을 나가지 않고** 알릴 길을 둔다 (2026-09-23).
 *
 * 🔴 **이 화면에는 그 길이 한 곳도 없었다.** 뉴스 브리핑·퀴즈에는 2024년부터 있었는데
 * 증시 AI 분석만 빠져 있었다(지문에 신고를 붙이다가 화면들을 훑어 확인했다).
 * 이쪽은 «사실을 말하는 글»이라 틀린 숫자가 나가면 지문보다 해가 크다.
 */
@Composable
private fun AiReportLink(what: String, content: String) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Text(
        "🚩 이 분석 신고",
        fontSize = 11.sp,
        color = Color.White.copy(alpha = 0.4f),
        modifier = Modifier
            .clickable {
                val intent = android.content.Intent(android.content.Intent.ACTION_SENDTO).apply {
                    data = android.net.Uri.parse("mailto:")
                    putExtra(android.content.Intent.EXTRA_EMAIL, arrayOf(AiContentReport.EMAIL))
                    putExtra(android.content.Intent.EXTRA_SUBJECT, AiContentReport.aiSubject(what))
                    putExtra(android.content.Intent.EXTRA_TEXT, AiContentReport.aiBody(what, content))
                }
                // 메일 앱이 없는 기기가 실제로 있다 — 잡지 않으면 신고하려다 앱이 죽는다.
                try {
                    ctx.startActivity(intent)
                } catch (e: Exception) {
                    android.widget.Toast.makeText(ctx, "이메일 앱을 찾을 수 없습니다.", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            .padding(top = 10.dp, bottom = 2.dp)
    )
}
