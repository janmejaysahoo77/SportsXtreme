package com.sportsxtreme.app.presentation.match

import com.sportsxtreme.app.R
import com.sportsxtreme.app.presentation.tournament.*
import com.sportsxtreme.app.presentation.components.*
import com.sportsxtreme.app.presentation.auth.*
import com.sportsxtreme.app.presentation.scoring.*
import com.sportsxtreme.app.presentation.match.*
import com.sportsxtreme.app.presentation.media.*
import com.sportsxtreme.app.presentation.home.*
import com.sportsxtreme.app.presentation.team.*
import com.sportsxtreme.app.presentation.profile.*
import com.sportsxtreme.app.presentation.store.*
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.sportsxtreme.app.domain.model.MatchType
import com.sportsxtreme.app.domain.model.MatchTeam
import com.sportsxtreme.app.domain.model.SportType
import com.sportsxtreme.app.domain.model.TeamSide
import com.sportsxtreme.app.domain.model.Tournament
import com.sportsxtreme.app.domain.repository.CreateMatchRequest
import com.sportsxtreme.app.domain.usecase.MatchUseCases
import com.sportsxtreme.app.domain.repository.TournamentRepository
import com.sportsxtreme.app.common.Resource
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

@AndroidEntryPoint
class StartMatchActivity : ComponentActivity() {
    private var isOpeningNextPage by mutableStateOf(false)
    @Inject lateinit var matchUseCases: MatchUseCases
    @Inject lateinit var tournamentRepository: TournamentRepository
    private val viewModel: StartMatchViewModel by viewModels {
        StartMatchViewModel.factory(matchUseCases)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = ContextCompat.getColor(this, R.color.splash_window_bg)
        window.navigationBarColor = ContextCompat.getColor(this, R.color.splash_window_bg)
        val isScheduleFlow = intent.getBooleanExtra(EXTRA_SCHEDULE_FLOW, false)
        val tournamentOnlyFlow = intent.getBooleanExtra(EXTRA_TOURNAMENT_ONLY_FLOW, false)
        val tournamentId = intent.getStringExtra("tournament_id").orEmpty()
        val tournamentName = androidx.compose.runtime.mutableStateOf<String?>(null)
        val hostTournaments = androidx.compose.runtime.mutableStateOf<List<Tournament>>(emptyList())
        if (!isScheduleFlow && !tournamentOnlyFlow) {
            FirebaseAuth.getInstance().currentUser?.uid?.takeIf { it.isNotBlank() }?.let { hostUid ->
                lifecycleScope.launch {
                    tournamentRepository.observeHostTournaments(hostUid).collect { result ->
                        if (result is Resource.Success) hostTournaments.value = result.data.orEmpty()
                    }
                }
            }
        }
        if ((isScheduleFlow || tournamentOnlyFlow) && tournamentId.isNotBlank()) {
            lifecycleScope.launch {
                when (val result = tournamentRepository.getTournament(tournamentId)) {
                    is Resource.Success -> {
                        val tournament = result.data
                        val currentUserId = FirebaseAuth.getInstance().currentUser?.uid
                        if (tournament == null || tournament.hostUid != currentUserId) {
                            Toast.makeText(this@StartMatchActivity, "Only the tournament organiser can start or schedule matches", Toast.LENGTH_LONG).show()
                            finish()
                            return@launch
                        }
                        tournamentName.value = tournament?.name?.takeIf { it.isNotBlank() }
                        if (tournamentOnlyFlow && tournament != null) {
                            hostTournaments.value = listOf(tournament)
                        }
                    }
                    is Resource.Error -> Unit
                    is Resource.Loading -> Unit
                }
            }
        }
        val restoredMatchId = savedInstanceState?.getString(EXTRA_SCHEDULE_MATCH_ID)
            ?: intent.getStringExtra(EXTRA_SCHEDULE_MATCH_ID)
        val scheduleMatchCreation: Deferred<Resource<com.sportsxtreme.app.domain.model.Match>>? =
            if (isScheduleFlow && tournamentId.isNotBlank() && restoredMatchId.isNullOrBlank()) {
                lifecycleScope.async {
                    val tournamentResult = tournamentRepository.getTournament(tournamentId)
                    val tournament = (tournamentResult as? Resource.Success)?.data
                    val currentUserId = FirebaseAuth.getInstance().currentUser?.uid
                    if (tournament == null || tournament.hostUid != currentUserId) {
                        return@async Resource.Error("Only the tournament organiser can schedule matches")
                    }
                    val now = System.currentTimeMillis()
                    val suffix = now.toString()
                    matchUseCases.createMatch(
                        CreateMatchRequest(
                            matchType = MatchType.TOURNAMENT,
                            sport = SportType.CRICKET,
                            organiserId = currentUserId.orEmpty(),
                            title = "Schedule Match",
                            teamA = MatchTeam("scheduled-team-a-$suffix", "Team A", "A", TeamSide.TEAM_A),
                            teamB = MatchTeam("scheduled-team-b-$suffix", "Team B", "B", TeamSide.TEAM_B),
                            tournamentId = tournamentId.takeIf { it.isNotBlank() },
                            createdAtEpochMs = now
                        )
                    )
                }
            } else null
        var isOpeningScheduleSetup = false
        var scheduleMatchId = restoredMatchId
        if (isScheduleFlow && tournamentId.isBlank()) {
            Toast.makeText(this, "Tournament details are unavailable", Toast.LENGTH_LONG).show()
            if (isScheduleFlow) finish()
        }
        if (isScheduleFlow && scheduleMatchCreation != null) {
            lifecycleScope.launch {
                when (val result = scheduleMatchCreation.await()) {
                    is Resource.Success -> {
                        scheduleMatchId = result.data?.id
                        scheduleMatchId?.let { intent.putExtra(EXTRA_SCHEDULE_MATCH_ID, it) }
                    }
                    is Resource.Error -> Toast.makeText(
                        this@StartMatchActivity,
                        result.message ?: "Unable to create scheduled match",
                        Toast.LENGTH_LONG
                    ).show().also { if (isScheduleFlow) finish() }
                    is Resource.Loading -> Unit
                }
            }
        }
        val resolvedInitialMatchId = scheduleMatchId
        setContent {
            val uiState by viewModel.uiState.collectAsState()
            LaunchedEffect(Unit) {
                viewModel.events.collect { event ->
                    when (event) {
                        StartMatchEvent.NavigateToFriendlySetup -> {
                            startActivity(
                                Intent(this@StartMatchActivity, FriendlyMatchSetupActivity::class.java)
                            )
                        }
                        is StartMatchEvent.ShowMessage -> {
                            Toast.makeText(this@StartMatchActivity, event.message, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            StartMatchScreen(
                onBack = { finish() },
                onContinue = { selectedType, selectedTournament ->
                    if (isScheduleFlow) {
                        if (!isOpeningScheduleSetup) {
                            isOpeningScheduleSetup = true
                            isOpeningNextPage = true
                            lifecycleScope.launch {
                                val matchId = resolvedInitialMatchId ?: when (val result = scheduleMatchCreation?.await()) {
                                    is Resource.Success -> result.data?.id
                                    is Resource.Error -> {
                                        Toast.makeText(this@StartMatchActivity, result.message ?: "Unable to create scheduled match", Toast.LENGTH_LONG).show()
                                        null
                                    }
                                    is Resource.Loading, null -> null
                                }
                                if (matchId.isNullOrBlank()) {
                                    isOpeningScheduleSetup = false
                                    isOpeningNextPage = false
                                    return@launch
                                }
                                startActivity(
                                    Intent(this@StartMatchActivity, LeagueMatchSetupActivity::class.java)
                                        .putExtra("tournament_id", tournamentId)
                                        .putExtra(EXTRA_SCHEDULE_MATCH_ID, matchId)
                                )
                            }
                        }
                    } else {
                        if (selectedType == MatchType.TOURNAMENT) {
                            val tournamentForMatch = if (tournamentOnlyFlow) {
                                hostTournaments.value.firstOrNull { it.id == tournamentId }
                            } else selectedTournament
                            if (tournamentForMatch == null || tournamentForMatch.id.isBlank()) {
                                Toast.makeText(this@StartMatchActivity, "Choose one of your tournaments to continue", Toast.LENGTH_SHORT).show()
                            } else {
                                isOpeningNextPage = true
                                lifecycleScope.launch {
                                    val tournamentResult = tournamentRepository.getTournament(tournamentForMatch.id)
                                    val currentUserId = FirebaseAuth.getInstance().currentUser?.uid
                                    val authoritativeTournament = (tournamentResult as? Resource.Success)?.data
                                    if (authoritativeTournament == null || authoritativeTournament.hostUid != currentUserId) {
                                        Toast.makeText(this@StartMatchActivity, "Only the tournament organiser can start matches", Toast.LENGTH_LONG).show()
                                        isOpeningNextPage = false
                                        return@launch
                                    }
                                    if (TournamentStartDatePolicy.hasNotReached(authoritativeTournament.startDate)) {
                                        Toast.makeText(
                                            this@StartMatchActivity,
                                            TournamentStartDatePolicy.NOT_STARTED_MESSAGE,
                                            Toast.LENGTH_LONG
                                        ).show()
                                        isOpeningNextPage = false
                                        return@launch
                                    }
                                    val now = System.currentTimeMillis()
                                    val suffix = now.toString()
                                    when (val result = matchUseCases.createMatch(
                                        CreateMatchRequest(
                                            matchType = MatchType.TOURNAMENT,
                                            sport = SportType.CRICKET,
                                            organiserId = currentUserId.orEmpty(),
                                            title = "${tournamentForMatch.name} Match",
                                            teamA = MatchTeam("tournament-team-a-$suffix", "Team A", "A", TeamSide.TEAM_A),
                                            teamB = MatchTeam("tournament-team-b-$suffix", "Team B", "B", TeamSide.TEAM_B),
                                            tournamentId = tournamentForMatch.id,
                                            createdAtEpochMs = now
                                        )
                                    )) {
                                        is Resource.Success -> {
                                            val matchId = result.data?.id
                                            if (matchId.isNullOrBlank()) {
                                                Toast.makeText(this@StartMatchActivity, "Unable to create tournament match", Toast.LENGTH_LONG).show()
                                                isOpeningNextPage = false
                                            } else {
                                                startActivity(
                                                    Intent(this@StartMatchActivity, LeagueMatchSetupActivity::class.java)
                                                        .putExtra("tournament_id", tournamentForMatch.id)
                                                        .putExtra(LeagueMatchSetupActivity.EXTRA_TOURNAMENT_MATCH_FLOW, true)
                                                        .putExtra(StartMatchActivity.EXTRA_SCHEDULE_MATCH_ID, matchId)
                                                )
                                            }
                                        }
                                        is Resource.Error -> {
                                            Toast.makeText(this@StartMatchActivity, result.message ?: "Unable to create tournament match", Toast.LENGTH_LONG).show()
                                            isOpeningNextPage = false
                                        }
                                        is Resource.Loading -> Unit
                                    }
                                }
                            }
                        } else {
                            isOpeningNextPage = true
                            viewModel.continueWith(selectedType)
                        }
                    }
                },
                isLoading = uiState.isLoading || isOpeningNextPage,
                onSeriesClick = {
                    Toast.makeText(this@StartMatchActivity, "Coming soon", Toast.LENGTH_SHORT).show()
                },
                isScheduleFlow = isScheduleFlow,
                tournamentOnlyFlow = isScheduleFlow || tournamentOnlyFlow,
                tournamentName = tournamentName.value,
                tournaments = hostTournaments.value
            )
        }
    }

    override fun onResume() {
        super.onResume()
        isOpeningNextPage = false
    }

    override fun onSaveInstanceState(outState: Bundle) {
        intent.getStringExtra(EXTRA_SCHEDULE_MATCH_ID)?.let { outState.putString(EXTRA_SCHEDULE_MATCH_ID, it) }
        super.onSaveInstanceState(outState)
    }

    companion object {
        const val EXTRA_SCHEDULE_FLOW = "schedule_flow"
        const val EXTRA_TOURNAMENT_ONLY_FLOW = "tournament_only_flow"
        const val EXTRA_SCHEDULE_MATCH_ID = "schedule_match_id"
    }
}

private val MatchAccent = Color(0xFFC1FF00)
private val MatchBg = Color(0xFF010509)
private val MatchPanel = Color(0xFF07101A)
private val MatchCard = Color(0xFF0B1320)
private val MatchStroke = Color(0xFF1F2A3C)
private val MatchMuted = Color(0xFF8E9C9A)
private val MatchBlue = Color(0xFF00D2FF)

@Composable
private fun StartMatchScreen(
    onBack: () -> Unit,
    onContinue: (MatchType, Tournament) -> Unit,
    isLoading: Boolean,
    onSeriesClick: () -> Unit,
    isScheduleFlow: Boolean,
    tournamentOnlyFlow: Boolean,
    tournamentName: String?,
    tournaments: List<Tournament>
) {
    var selectedType by remember { mutableIntStateOf(0) }
    var selectedTournament by remember { mutableIntStateOf(0) }
    var selectedStage by remember { mutableIntStateOf(0) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MatchBg)
            .drawBehind {
                drawCircle(Color(0x22184D76), radius = size.width * 0.62f, center = Offset(size.width * 0.95f, size.height * 0.08f))
                drawCircle(Color(0x1F496B12), radius = size.width * 0.58f, center = Offset(size.width * 0.08f, size.height * 0.62f))
                repeat(9) { i ->
                    val y = size.height * (0.12f + i * 0.067f)
                    drawLine(Color(0x0F9BB2BA), Offset(0f, y), Offset(size.width, y + size.width * 0.05f), strokeWidth = 1.dp.toPx())
                }
            }
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            StartMatchTopBar(onBack)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                MatchHeroCard()
                PremiumMetricRow()
                SectionTitle("MATCH FORMAT")
                MatchTypeCard("Tournament Match", "Part of a tournament or league competition.", MatchIcon.BAT, selectedType == 0 || isScheduleFlow || tournamentOnlyFlow) { selectedType = 0 }
                MatchTypeCard("Series Match", "Coming soon", MatchIcon.BAT, selected = false, enabled = false, comingSoon = true, onClick = onSeriesClick)
                MatchTypeCard("Friendly Match", "Casual, Practice & Quick Setup", MatchIcon.HANDSHAKE, selectedType == 2, enabled = !isScheduleFlow && !tournamentOnlyFlow) { selectedType = 2 }
                if (selectedType != 2) {
                    if (tournamentOnlyFlow) {
                        if (!tournamentName.isNullOrBlank()) {
                            SectionTitle("TOURNAMENT")
                            TournamentCard(
                                title = tournamentName,
                                subtitle = "SELECTED TOURNAMENT",
                                imageRes = null,
                                selected = true
                            ) { }
                        }
                    } else if (tournaments.isNotEmpty()) {
                        SectionTitle("SELECT TOURNAMENT", "SEE ALL")
                        tournaments.forEachIndexed { index, tournament ->
                            TournamentCard(
                                title = tournament.name.ifBlank { "Tournament" },
                                subtitle = tournament.type.uppercase(),
                                imageRes = if (index == 0) R.drawable.ground else null,
                                selected = selectedTournament == index
                            ) { selectedTournament = index }
                        }
                    } else {
                        SectionTitle("SELECT TOURNAMENT")
                        InfoNotice("Create a tournament first, then select it here to start a match.")
                    }
                    SectionTitle("SELECT TOURNAMENT STAGE")
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StageCard(
                            title = "ROUND ROBIN\nLEAGUE",
                            subtitle = "Every team plays every other team.",
                            icon = MatchIcon.REFRESH,
                            selected = selectedStage == 0,
                            modifier = Modifier.weight(1f)
                        ) { selectedStage = 0 }
                        StageCard(
                            title = "KNOCKOUT",
                            subtitle = "Lose once and the team is eliminated.",
                            icon = MatchIcon.TROPHY,
                            selected = selectedStage == 1,
                            modifier = Modifier.weight(1f)
                        ) { selectedStage = 1 }
                    }
                }
                SetupPreview()
                InfoNotice("Your selected format will unlock team setup, toss, and live scoring controls.")
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color(0x00010509), MatchBg, MatchBg)))
                .navigationBarsPadding()
                .padding(start = 14.dp, end = 14.dp, top = 22.dp, bottom = 14.dp)
        ) {
            ContinueButton(
                onClick = {
                    val tournament = tournaments.getOrNull(selectedTournament) ?: Tournament()
                    onContinue(if (selectedType == 2) MatchType.FRIENDLY else MatchType.TOURNAMENT, tournament)
                },
                enabled = !isLoading
            )
        }
    }
}

@Composable
private fun StartMatchTopBar(onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xEE07101A))
            .statusBarsPadding()
            .height(62.dp)
            .padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MatchArrow(Modifier.size(26.dp).clickable(onClick = onBack), right = false, tint = MatchAccent)
        Text(
            "Start a Match",
            color = Color.White,
            fontSize = 21.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(start = 15.dp).weight(1f),
            maxLines = 1
        )
        Spacer(Modifier.size(20.dp))
    }
}

@Composable
private fun MatchHeroCard() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 210.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF203A5B), Color(0xFF101E20), Color(0xFF12190C))))
            .border(1.2.dp, Color(0x553CE9FF), RoundedCornerShape(16.dp))
            .drawBehind {
                drawCircle(Color(0x3317D7FF), radius = size.width * 0.36f, center = Offset(size.width * 0.9f, size.height * 0.14f))
                drawCircle(Color(0x33C1FF00), radius = size.width * 0.3f, center = Offset(size.width * 0.84f, size.height * 0.88f))
                drawLine(Color(0x22FFFFFF), Offset(size.width * 0.08f, size.height * 0.78f), Offset(size.width * 0.74f, size.height * 0.18f), strokeWidth = 1.dp.toPx())
                drawLine(Color(0x18FFFFFF), Offset(size.width * 0.16f, size.height * 0.94f), Offset(size.width * 0.88f, size.height * 0.3f), strokeWidth = 1.dp.toPx())
            }
    ) {
        HeroBallImage(
            Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 8.dp)
                .size(126.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, top = 18.dp, end = 120.dp, bottom = 16.dp)
        ) {
            HeroPill("XTREME MATCH SETUP", MatchAccent)
            Text(
                "Build The Match",
                color = Color.White,
                fontSize = 32.sp,
                lineHeight = 34.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.padding(top = 15.dp)
            )
            Text(
                "Choose format, teams and toss in one smooth premium flow.",
                color = Color(0xFFC0CBC8),
                fontSize = 13.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 10.dp)
            )
            Row(modifier = Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniFeature("Fast", "Setup")
                MiniFeature("Live", "Scoring")
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 15.dp)
                .clip(RoundedCornerShape(50))
                .background(Color(0xCC07101A))
                .border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(50))
                .padding(horizontal = 11.dp, vertical = 6.dp)
        ) {
            Text("READY IN 3 STEPS", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
private fun HeroPill(text: String, color: Color) {
    Box(
        modifier = Modifier
            .height(22.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
            .padding(horizontal = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = color, fontSize = 9.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun MiniFeature(top: String, bottom: String) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(Color(0x55101925))
            .border(1.dp, Color(0x333CE9FF), RoundedCornerShape(9.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(top, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black)
        Text(bottom, color = MatchAccent, fontSize = 9.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun PremiumMetricRow() {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        PremiumMetric("01", "Format", MatchAccent, Modifier.weight(1f))
        PremiumMetric("02", "Teams", MatchBlue, Modifier.weight(1f))
        PremiumMetric("03", "Toss", Color(0xFFFFD166), Modifier.weight(1f))
    }
}

@Composable
private fun PremiumMetric(number: String, label: String, color: Color, modifier: Modifier) {
    Row(
        modifier = modifier
            .height(56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF09131F))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(number, color = color, fontSize = 17.sp, fontWeight = FontWeight.Black)
        Text(label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(start = 7.dp))
    }
}

@Composable
private fun MatchTypeCard(
    title: String,
    subtitle: String,
    icon: MatchIcon,
    selected: Boolean,
    enabled: Boolean = true,
    comingSoon: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(96.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (!enabled) Brush.horizontalGradient(listOf(Color(0xFF05080C), Color(0xFF070A0F))) else if (selected) Brush.horizontalGradient(listOf(Color(0xFF1D3510), Color(0xFF0B1623))) else Brush.horizontalGradient(listOf(Color(0xFF0B1420), Color(0xFF09111D))))
            .border(if (selected && enabled) 2.dp else 1.dp, if (selected && enabled) MatchAccent else Color(0xFF18202B), RoundedCornerShape(14.dp))
            .clickable(enabled = enabled || comingSoon, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconTile(icon, selected && enabled)
        Column(modifier = Modifier.padding(start = 13.dp).weight(1f)) {
            Text(title, color = if (!enabled) Color(0xFF48515C) else if (selected) MatchAccent else Color(0xFFE7EFEC), fontSize = 18.sp, fontWeight = FontWeight.Black, maxLines = 1)
            Text(subtitle, color = if (enabled) MatchMuted else Color(0xFF3E4650), fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        }
        SelectionDot(selected && enabled)
    }
}

@Composable
private fun SectionTitle(title: String, action: String? = null) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Color(0xFFD3DEDA), fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
        action?.let {
            Text(it, color = MatchAccent, fontSize = 10.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
private fun TournamentCard(title: String, subtitle: String, imageRes: Int?, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(94.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) Brush.horizontalGradient(listOf(Color(0xFF14260E), Color(0xFF0A1420))) else Brush.horizontalGradient(listOf(Color(0xFF0B1420), Color(0xFF09111D))))
            .border(if (selected) 2.dp else 1.dp, if (selected) MatchAccent else Color(0xFF23334A), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(62.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF1A2432)),
            contentAlignment = Alignment.Center
        ) {
            if (imageRes != null) {
                Image(
                    painter = painterResource(id = imageRes),
                    contentDescription = title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                MatchVectorIcon(MatchIcon.TROPHY, Modifier.size(18.dp), Color(0xFF697584))
            }
        }
        Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
            Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black, maxLines = 1)
            Text(subtitle, color = if (selected) MatchAccent else Color(0xFFB5C0BD), fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1, modifier = Modifier.padding(top = 6.dp))
        }
        SelectionDot(selected)
    }
}

@Composable
private fun StageCard(title: String, subtitle: String, icon: MatchIcon, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .height(168.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) Brush.verticalGradient(listOf(Color(0xFF152B10), Color(0xFF0B1420))) else Brush.verticalGradient(listOf(Color(0xFF0B1420), Color(0xFF09111D))))
            .border(if (selected) 2.dp else 1.dp, if (selected) MatchAccent else Color(0xFF23334A), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        MatchVectorIcon(icon, Modifier.size(34.dp), if (selected) MatchAccent else Color(0xFF536173))
        Text(
            title,
            color = Color.White,
            fontSize = 13.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 15.dp)
        )
        Text(
            subtitle,
            color = Color(0xFFB8C4C0),
            fontSize = 11.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp).weight(1f)
        )
        SelectionDot(selected)
    }
}

@Composable
private fun SetupPreview() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(96.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFF0A1624), Color(0xFF09131C))))
            .border(1.dp, Color(0xFF2D4360), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PreviewStep("1", "Format", true, Modifier.weight(1f))
        PreviewConnector()
        PreviewStep("2", "Teams", false, Modifier.weight(1f))
        PreviewConnector()
        PreviewStep("3", "Toss", false, Modifier.weight(1f))
    }
}

@Composable
private fun PreviewStep(number: String, label: String, active: Boolean, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (active) MatchAccent else Color(0xFF1B2738)),
            contentAlignment = Alignment.Center
        ) {
            Text(number, color = if (active) Color(0xFF111604) else Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black)
        }
        Text(label, color = if (active) MatchAccent else MatchMuted, fontSize = 11.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun PreviewConnector() {
    Box(
        modifier = Modifier
            .width(24.dp)
            .height(1.dp)
            .background(Color(0xFF344056))
    )
}

@Composable
private fun InfoNotice(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(74.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF09131F))
            .border(1.dp, Color(0xFF26334A), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        InfoCircle(Modifier.size(20.dp))
        Text(text, color = Color(0xFFAAB8B4), fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 11.dp))
    }
}

@Composable
private fun ContinueButton(onClick: () -> Unit, enabled: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFFD8FF42), MatchAccent, Color(0xFF70EA29))))
            .clickable(enabled = enabled, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!enabled) {
            CircularProgressIndicator(Modifier.size(20.dp), color = Color(0xFF111604), strokeWidth = 2.dp)
            Text("PROCESSING...", color = Color(0xFF111604), fontSize = 14.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(start = 10.dp))
        } else {
            Text("CONTINUE TO TEAM SETUP", color = Color(0xFF111604), fontSize = 14.sp, fontWeight = FontWeight.Black)
            MatchArrow(Modifier.padding(start = 12.dp).size(17.dp), right = true, tint = Color(0xFF111604))
        }
    }
}

@Composable
private fun HeroBallImage(modifier: Modifier) {
    Image(
        painter = painterResource(id = R.drawable.leatherball),
        contentDescription = "Leather cricket ball",
        modifier = modifier,
        contentScale = ContentScale.Fit
    )
}

@Composable
private fun IconTile(icon: MatchIcon, active: Boolean) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) Color(0xFF1D2B17) else Color(0xFF172030))
            .border(1.dp, Color(0xFF253448), RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center
    ) {
        MatchVectorIcon(icon, Modifier.size(22.dp), if (active) MatchAccent else Color(0xFF687586))
    }
}

@Composable
private fun SelectionDot(selected: Boolean) {
    Canvas(Modifier.size(17.dp)) {
        val stroke = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(if (selected) MatchAccent else Color.Transparent, radius = size.minDimension * 0.42f)
        drawCircle(if (selected) MatchAccent else Color(0xFF2F3B51), radius = size.minDimension * 0.42f, style = stroke)
        if (selected) {
            val path = Path().apply {
                moveTo(size.width * 0.31f, size.height * 0.5f)
                lineTo(size.width * 0.45f, size.height * 0.64f)
                lineTo(size.width * 0.71f, size.height * 0.36f)
            }
            drawPath(path, Color(0xFF111604), style = stroke)
        }
    }
}

@Composable
private fun HelpIcon(modifier: Modifier) {
    Canvas(modifier) {
        val stroke = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(Color(0xFFA7B5B1), radius = size.minDimension * 0.38f, style = stroke)
        drawLine(Color(0xFFA7B5B1), Offset(size.width * 0.5f, size.height * 0.62f), Offset(size.width * 0.5f, size.height * 0.63f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawArc(Color(0xFFA7B5B1), 205f, 235f, false, style = stroke)
    }
}

@Composable
private fun InfoCircle(modifier: Modifier) {
    Canvas(modifier) {
        val stroke = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(Color(0xFF5FA8FF), radius = size.minDimension * 0.42f, style = stroke)
        drawLine(Color(0xFF5FA8FF), Offset(size.width * 0.5f, size.height * 0.46f), Offset(size.width * 0.5f, size.height * 0.72f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawCircle(Color(0xFF5FA8FF), radius = size.minDimension * 0.04f, center = Offset(size.width * 0.5f, size.height * 0.3f))
    }
}

@Composable
private fun MatchArrow(modifier: Modifier, right: Boolean, tint: Color) {
    Canvas(modifier) {
        val stroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
        val path = Path().apply {
            if (right) {
                moveTo(size.width * 0.36f, size.height * 0.26f)
                lineTo(size.width * 0.64f, size.height * 0.5f)
                lineTo(size.width * 0.36f, size.height * 0.74f)
            } else {
                moveTo(size.width * 0.64f, size.height * 0.26f)
                lineTo(size.width * 0.36f, size.height * 0.5f)
                lineTo(size.width * 0.64f, size.height * 0.74f)
            }
        }
        drawPath(path, tint, style = stroke)
    }
}

@Composable
private fun MatchVectorIcon(icon: MatchIcon, modifier: Modifier, tint: Color) {
    Canvas(modifier) {
        val stroke = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round)
        when (icon) {
            MatchIcon.BAT -> {
                drawLine(tint, Offset(size.width * 0.26f, size.height * 0.76f), Offset(size.width * 0.7f, size.height * 0.32f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawOval(tint, topLeft = Offset(size.width * 0.56f, size.height * 0.14f), size = androidx.compose.ui.geometry.Size(size.width * 0.28f, size.height * 0.31f), style = stroke)
                drawCircle(tint, radius = size.minDimension * 0.08f, center = Offset(size.width * 0.25f, size.height * 0.76f), style = stroke)
            }
            MatchIcon.HANDSHAKE -> {
                drawLine(tint, Offset(size.width * 0.18f, size.height * 0.45f), Offset(size.width * 0.43f, size.height * 0.62f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(tint, Offset(size.width * 0.82f, size.height * 0.45f), Offset(size.width * 0.57f, size.height * 0.62f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(tint, Offset(size.width * 0.38f, size.height * 0.5f), Offset(size.width * 0.62f, size.height * 0.5f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(tint, Offset(size.width * 0.43f, size.height * 0.62f), Offset(size.width * 0.5f, size.height * 0.7f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(tint, Offset(size.width * 0.57f, size.height * 0.62f), Offset(size.width * 0.5f, size.height * 0.7f), strokeWidth = stroke.width, cap = StrokeCap.Round)
            }
            MatchIcon.TROPHY -> {
                drawRoundRect(tint, topLeft = Offset(size.width * 0.28f, size.height * 0.18f), size = androidx.compose.ui.geometry.Size(size.width * 0.44f, size.height * 0.34f), style = stroke)
                drawLine(tint, Offset(size.width * 0.5f, size.height * 0.52f), Offset(size.width * 0.5f, size.height * 0.74f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(tint, Offset(size.width * 0.36f, size.height * 0.74f), Offset(size.width * 0.64f, size.height * 0.74f), strokeWidth = stroke.width, cap = StrokeCap.Round)
            }
            MatchIcon.REFRESH -> {
                drawArc(tint, 35f, 245f, false, style = stroke)
                drawArc(tint, 215f, 245f, false, style = stroke)
                val top = Path().apply {
                    moveTo(size.width * 0.66f, size.height * 0.2f)
                    lineTo(size.width * 0.8f, size.height * 0.2f)
                    lineTo(size.width * 0.78f, size.height * 0.35f)
                }
                val bottom = Path().apply {
                    moveTo(size.width * 0.34f, size.height * 0.8f)
                    lineTo(size.width * 0.2f, size.height * 0.8f)
                    lineTo(size.width * 0.22f, size.height * 0.65f)
                }
                drawPath(top, tint, style = stroke)
                drawPath(bottom, tint, style = stroke)
            }
        }
    }
}

private enum class MatchIcon {
    BAT,
    HANDSHAKE,
    TROPHY,
    REFRESH
}
