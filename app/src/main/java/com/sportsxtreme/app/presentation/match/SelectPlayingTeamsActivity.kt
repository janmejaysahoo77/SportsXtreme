package com.sportsxtreme.app.presentation.match

import com.sportsxtreme.app.R
import com.sportsxtreme.app.presentation.ui.theme.*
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
import android.widget.Toast
import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.sportsxtreme.app.domain.model.Match
import com.sportsxtreme.app.domain.usecase.MatchUseCases
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.sportsxtreme.app.common.Resource
import com.sportsxtreme.app.domain.model.TeamSide
import com.sportsxtreme.app.domain.model.CreatedMatchInvite
import com.sportsxtreme.app.domain.repository.TournamentRepository
import com.sportsxtreme.app.domain.model.Tournament
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import android.graphics.Bitmap

@AndroidEntryPoint
class SelectPlayingTeamsActivity : ComponentActivity() {
    @Inject lateinit var matchUseCases: MatchUseCases
    @Inject lateinit var tournamentRepository: TournamentRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = ContextCompat.getColor(this, R.color.splash_window_bg)
        window.navigationBarColor = ContextCompat.getColor(this, R.color.splash_window_bg)
        val isTournamentScheduleFlow = intent.getBooleanExtra(EXTRA_TOURNAMENT_SCHEDULE_FLOW, false)
        if (isTournamentScheduleFlow) {
            val tournamentId = intent.getStringExtra(EXTRA_TOURNAMENT_ID).orEmpty()
            val selectedStage = intent.getStringExtra(EXTRA_SELECTED_STAGE).orEmpty()
            val tournamentName = mutableStateOf<String?>(null)
            val matchId = intent.getStringExtra(EXTRA_MATCH_ID).orEmpty()
            if (selectedStage.isNotBlank() && tournamentId.isNotBlank()) {
                lifecycleScope.launch {
                    when (val result = tournamentRepository.getTournament(tournamentId)) {
                        is Resource.Success -> tournamentName.value = result.data?.name?.takeIf { it.isNotBlank() }
                        is Resource.Error, is Resource.Loading -> Unit
                    }
                }
            }
            var teamA by mutableStateOf(intent.toSelectedTeam(EXTRA_TEAM_A_ID, EXTRA_TEAM_A_NAME))
            var teamB by mutableStateOf(intent.toSelectedTeam(EXTRA_TEAM_B_ID, EXTRA_TEAM_B_NAME))
            val teamPickerLauncher = registerForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                if (result.resultCode != RESULT_OK) return@registerForActivityResult
                val data = result.data ?: return@registerForActivityResult
                val id = data.getStringExtra(EXTRA_SELECTED_TEAM_ID).orEmpty()
                val name = data.getStringExtra(EXTRA_SELECTED_TEAM_NAME).orEmpty()
                if (id.isBlank() || name.isBlank()) return@registerForActivityResult
                val slot = data.getStringExtra(EXTRA_TEAM_SLOT)
                val otherTeam = if (slot == "A") teamB else teamA
                if (otherTeam?.id == id) {
                    Toast.makeText(this, "Choose a different team for each side", Toast.LENGTH_SHORT).show()
                    return@registerForActivityResult
                }
                val selected = SelectedTeam(id, name)
                if (slot == "A") teamA = selected else teamB = selected
                val selectedA = if (slot == "A") selected else teamA
                val selectedB = if (slot == "B") selected else teamB
                if (selectedA != null && selectedB != null) {
                    lifecycleScope.launch {
                        if (matchId.isNotBlank()) {
                            when (val result = matchUseCases.updateMatchTeams(matchId, selectedA.id, selectedB.id)) {
                                is Resource.Error -> {
                                    Toast.makeText(
                                        this@SelectPlayingTeamsActivity,
                                        result.message ?: "Unable to save scheduled teams",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    return@launch
                                }
                                is Resource.Success -> Unit
                                is Resource.Loading -> return@launch
                            }
                        }
                        startActivity(
                            Intent(this@SelectPlayingTeamsActivity, ScheduleMatchActivity::class.java)
                                .putExtra(ScheduleMatchActivity.EXTRA_TOURNAMENT_ID, tournamentId)
                                .putExtra(ScheduleMatchActivity.EXTRA_MATCH_ID, matchId)
                                .putExtra(EXTRA_TEAM_A_ID, selectedA.id)
                                .putExtra(EXTRA_TEAM_A_NAME, selectedA.name)
                                .putExtra(EXTRA_TEAM_B_ID, selectedB.id)
                                .putExtra(EXTRA_TEAM_B_NAME, selectedB.name)
                        )
                        finish()
                    }
                }
            }
            setContent {
                SelectPlayingTeamsScreen(
                    match = null,
                    teamA = teamA,
                    teamB = teamB,
                    isTournamentScheduleFlow = true,
                    tournamentName = tournamentName.value,
                    selectedStage = selectedStage,
                    onBack = { finish() },
                    onOpenStartMatchPreview = { _, _ -> },
                    onSelectTeamA = { openRegisteredTeams(tournamentId, "A", teamA, teamB, teamPickerLauncher) },
                    onSelectTeamB = { openRegisteredTeams(tournamentId, "B", teamA, teamB, teamPickerLauncher) }
                )
            }
            return
        }
        val isTournamentMatchFlow = intent.getBooleanExtra(EXTRA_TOURNAMENT_MATCH_FLOW, false)
        val matchId = intent.getStringExtra(EXTRA_MATCH_ID).orEmpty()
        val tournamentId = intent.getStringExtra(EXTRA_TOURNAMENT_ID).orEmpty()
        val tournamentName = intent.getStringExtra(EXTRA_TOURNAMENT_NAME).orEmpty()
        val teamA = intent.toSelectedTeam(EXTRA_TEAM_A_ID, EXTRA_TEAM_A_NAME)
        val teamB = intent.toSelectedTeam(EXTRA_TEAM_B_ID, EXTRA_TEAM_B_NAME)
        val viewModel: TeamSelectionViewModel by viewModels {
            TeamSelectionViewModel.factory(matchId, matchUseCases, teamA, teamB)
        }
        val teamPickerLauncher = registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->
            if (result.resultCode != RESULT_OK) return@registerForActivityResult
            val data = result.data ?: return@registerForActivityResult
            val slot = data.getStringExtra(EXTRA_TEAM_SLOT)
            val selectedId = if (isTournamentMatchFlow) {
                data.getStringExtra(EXTRA_SELECTED_TEAM_ID).orEmpty()
            } else when (slot) {
                "A" -> data.getStringExtra(EXTRA_TEAM_A_ID).orEmpty()
                "B" -> data.getStringExtra(EXTRA_TEAM_B_ID).orEmpty()
                else -> ""
            }
            val selectedName = if (isTournamentMatchFlow) {
                data.getStringExtra(EXTRA_SELECTED_TEAM_NAME).orEmpty()
            } else when (slot) {
                "A" -> data.getStringExtra(EXTRA_TEAM_A_NAME).orEmpty()
                "B" -> data.getStringExtra(EXTRA_TEAM_B_NAME).orEmpty()
                else -> ""
            }
            if (selectedId.isBlank() || selectedName.isBlank()) return@registerForActivityResult
            val currentSelection = viewModel.uiState.value
            val otherTeam = if (slot == "A") currentSelection.selectedTeamB else currentSelection.selectedTeamA
            if (otherTeam?.id == selectedId) {
                Toast.makeText(this, "Choose a different team for each side", Toast.LENGTH_SHORT).show()
                return@registerForActivityResult
            }
            if (slot == "A") {
                viewModel.setSelectedTeamA(SelectedTeam(selectedId, selectedName))
            } else {
                viewModel.setSelectedTeamB(SelectedTeam(selectedId, selectedName))
            }
        }

        setContent {
            val uiState by viewModel.uiState.collectAsState()
            SelectPlayingTeamsScreen(
                match = uiState.match,
                teamA = uiState.selectedTeamA,
                teamB = uiState.selectedTeamB,
                isCreatingMatch = uiState.isCreatingMatch,
                isTournamentScheduleFlow = false,
                tournamentName = tournamentName.takeIf { isTournamentMatchFlow && it.isNotBlank() },
                onBack = { finish() },
                onOpenStartMatchPreview = { selectedTeamA, selectedTeamB ->
                    if (selectedTeamA.id == selectedTeamB.id) {
                        Toast.makeText(this, "Choose a different team for each side", Toast.LENGTH_SHORT).show()
                    } else {
                        viewModel.updateMatchTeams(
                            matchId = matchId,
                            teamAId = selectedTeamA.id,
                            teamBId = selectedTeamB.id,
                            onSuccess = {
                                startActivity(
                                    Intent(this, StartMatchPreviewActivity::class.java)
                                        .putExtra(EXTRA_MATCH_ID, matchId)
                                        .putExtra(EXTRA_TOURNAMENT_ID, tournamentId)
                                        .putExtra(EXTRA_TOURNAMENT_NAME, tournamentName)
                                        .putExtra(StartMatchPreviewActivity.EXTRA_SELECTED_STAGE, intent.getStringExtra(EXTRA_SELECTED_STAGE).orEmpty())
                                )
                            },
                            onError = { errorMsg ->
                                Toast.makeText(this, errorMsg, Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                },
                onSelectTeamA = {
                    if (isTournamentMatchFlow) openRegisteredTeams(tournamentId, "A", uiState.selectedTeamA, uiState.selectedTeamB, teamPickerLauncher)
                    else openInviteScreen("A", matchId, teamPickerLauncher)
                },
                onSelectTeamB = {
                    if (isTournamentMatchFlow) openRegisteredTeams(tournamentId, "B", uiState.selectedTeamA, uiState.selectedTeamB, teamPickerLauncher)
                    else openInviteScreen("B", matchId, teamPickerLauncher)
                }
            )
        }
    }

    private fun openInviteScreen(
        teamSlot: String,
        matchId: String,
        launcher: androidx.activity.result.ActivityResultLauncher<Intent>
    ) {
        launcher.launch(
            Intent(this, SelectTeamAorBActivity::class.java)
                .putExtra(SelectTeamAorBActivity.EXTRA_TEAM_SLOT, teamSlot)
                .putExtra(EXTRA_MATCH_ID, matchId)
                .putExtras(intent.copyTeamSelectionExtras())
        )
    }

    private fun openRegisteredTeams(
        tournamentId: String,
        slot: String,
        teamA: SelectedTeam?,
        teamB: SelectedTeam?,
        launcher: androidx.activity.result.ActivityResultLauncher<Intent>
    ) {
        if (tournamentId.isBlank()) {
            Toast.makeText(this, "Tournament details are unavailable. Reopen Schedule Match.", Toast.LENGTH_LONG).show()
            return
        }
        launcher.launch(Intent(this, RegisteredTeamsOfATournament::class.java)
            .putExtra(EXTRA_TOURNAMENT_ID, tournamentId)
            .putExtra(EXTRA_MATCH_ID, intent.getStringExtra(EXTRA_MATCH_ID))
            .putExtra(EXTRA_TEAM_SLOT, slot)
            .putExtra(EXTRA_OTHER_TEAM_ID, if (slot == "A") teamB?.id else teamA?.id)
            .putExtra(EXTRA_TEAM_A_ID, teamA?.id)
            .putExtra(EXTRA_TEAM_A_NAME, teamA?.name)
            .putExtra(EXTRA_TEAM_B_ID, teamB?.id)
            .putExtra(EXTRA_TEAM_B_NAME, teamB?.name))
    }

    companion object {
        const val EXTRA_MATCH_ID = "match_id"
        const val EXTRA_TEAM_SLOT = "team_slot"
        const val EXTRA_OTHER_TEAM_ID = "other_team_id"
        const val EXTRA_SELECTED_TEAM_ID = "selected_team_id"
        const val EXTRA_SELECTED_TEAM_NAME = "selected_team_name"
        const val EXTRA_TEAM_A_ID = "team_a_id"
        const val EXTRA_TEAM_A_NAME = "team_a_name"
        const val EXTRA_TEAM_B_ID = "team_b_id"
        const val EXTRA_TEAM_B_NAME = "team_b_name"
        const val EXTRA_TOURNAMENT_SCHEDULE_FLOW = "tournament_schedule_flow"
        const val EXTRA_TOURNAMENT_MATCH_FLOW = "tournament_match_flow"
        const val EXTRA_TOURNAMENT_ID = "tournament_id"
        const val EXTRA_TOURNAMENT_NAME = "tournament_name"
        const val EXTRA_SELECTED_STAGE = "selected_stage"
    }
}

private fun Intent.toSelectedTeam(idKey: String, nameKey: String): SelectedTeam? {
    val id = getStringExtra(idKey).orEmpty()
    val name = getStringExtra(nameKey).orEmpty()
    return if (id.isBlank() || name.isBlank()) null else SelectedTeam(id, name)
}

private fun Intent.copyTeamSelectionExtras(): Bundle = Bundle().apply {
    putString(SelectPlayingTeamsActivity.EXTRA_TEAM_A_ID, getStringExtra(SelectPlayingTeamsActivity.EXTRA_TEAM_A_ID))
    putString(SelectPlayingTeamsActivity.EXTRA_TEAM_A_NAME, getStringExtra(SelectPlayingTeamsActivity.EXTRA_TEAM_A_NAME))
    putString(SelectPlayingTeamsActivity.EXTRA_TEAM_B_ID, getStringExtra(SelectPlayingTeamsActivity.EXTRA_TEAM_B_ID))
    putString(SelectPlayingTeamsActivity.EXTRA_TEAM_B_NAME, getStringExtra(SelectPlayingTeamsActivity.EXTRA_TEAM_B_NAME))
}

private val TeamsAccent = XtremeLime
private val TeamsBg = Color(0xFF0A101C)
private val TeamsPanel = BlueCardBackGround
private val TeamsCard = BlueCardBackGround
private val TeamsStroke = Color(0xFF26394B)
private val TeamsBlue = Color(0xFF1D67FF)
private val TeamsMuted = XtremeMuted

@Composable
private fun SelectPlayingTeamsScreen(
    match: Match?,
    teamA: SelectedTeam?,
    teamB: SelectedTeam?,
    isCreatingMatch: Boolean = false,
    isTournamentScheduleFlow: Boolean,
    tournamentName: String? = null,
    selectedStage: String = "",
    onBack: () -> Unit,
    onOpenStartMatchPreview: (SelectedTeam, SelectedTeam) -> Unit,
    onSelectTeamA: () -> Unit,
    onSelectTeamB: () -> Unit
) {
    val claimedTeamA = match?.teamAClaim?.let {
        SelectedTeam(it.teamId.ifBlank { match.teamA.teamId }, it.teamName.ifBlank { it.displayName })
    }
    val claimedTeamB = match?.teamBClaim?.let {
        SelectedTeam(it.teamId.ifBlank { match.teamB.teamId }, it.teamName.ifBlank { it.displayName })
    }
    val displayedTeamA = claimedTeamA ?: teamA
    val displayedTeamB = claimedTeamB ?: teamB
    val onTeamAClick: () -> Unit = if (claimedTeamA == null) onSelectTeamA else ({})
    val onTeamBClick: () -> Unit = if (claimedTeamB == null) onSelectTeamB else ({})
    val bothTeamsSelected = displayedTeamA != null && displayedTeamB != null && displayedTeamA.id != displayedTeamB.id
    var showStartMatchFade by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(displayedTeamA?.id, displayedTeamB?.id) {
        showStartMatchFade = false
        if (bothTeamsSelected) {
            delay(250)
            showStartMatchFade = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TeamsBg)
            .drawBehind {
                repeat(14) { index ->
                    val y = size.height * (0.09f + index * 0.052f)
                    drawLine(
                        color = Color(0x0D9BB2BA),
                        start = Offset(0f, y),
                        end = Offset(size.width, y + size.width * 0.05f),
                        strokeWidth = 1.dp.toPx()
                    )
                }
                drawCircle(Color(0x101B5BFF), radius = size.width * 0.5f, center = Offset(size.width * 0.5f, size.height * 0.42f))
            }
    ) {
        TeamsTopBar(onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            TeamsInfoCard(match, isTournamentScheduleFlow, tournamentName, selectedStage)
            Spacer(Modifier.height(34.dp))
            AnimatedContent(
                targetState = bothTeamsSelected,
                transitionSpec = {
                    (fadeIn(tween(420)) + slideInVertically(tween(420)) { it / 4 }) togetherWith
                        fadeOut(tween(220))
                },
                label = "team-selection-layout"
            ) { showMatchup ->
                if (showMatchup && displayedTeamA != null && displayedTeamB != null) {
                    SelectedTeamsMatchup(teamA = displayedTeamA, teamB = displayedTeamB)
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        TeamSlot(team = displayedTeamA, emptyLabel = "TEAM A", onClick = onTeamAClick)
                        VersusBadge(Modifier.padding(vertical = 24.dp))
                        TeamSlot(team = displayedTeamB, emptyLabel = "TEAM B", onClick = onTeamBClick)
                    }
                }
            }
            if (!isTournamentScheduleFlow) {
                StartMatchFadeAnimationWillOpen(
                    visible = showStartMatchFade,
                    isCreatingMatch = isCreatingMatch,
                    onStartMatch = {
                        val selectedA = displayedTeamA
                        val selectedB = displayedTeamB
                        if (selectedA != null && selectedB != null) {
                            onOpenStartMatchPreview(selectedA, selectedB)
                        }
                    }
                )
            }
            MatchPreviewCard(teamA = displayedTeamA, teamB = displayedTeamB, modifier = Modifier.padding(top = 39.dp))
        }
    }
}

@Composable
private fun TeamsTopBar(onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(TeamsPanel)
            .statusBarsPadding()
            .height(45.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TeamsArrow(Modifier.size(23.dp).clickable(onClick = onBack), tint = Color.White)
        Text(
            "SELECT PLAYING TEAMS",
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(start = 14.dp).weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        TeamsHelp(Modifier.size(20.dp))
    }
}

@Composable
private fun TeamsInfoCard(match: Match?, isTournamentScheduleFlow: Boolean, tournamentName: String?, selectedStage: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(TeamsCard)
            .border(1.dp, Color(0xFF17243A), RoundedCornerShape(8.dp))
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(Color(0xFF073D94)),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.size(13.dp)) {
                drawCircle(TeamsBlue, radius = size.minDimension * 0.43f)
                drawCircle(Color.White, radius = size.minDimension * 0.08f)
            }
        }
        if (isTournamentScheduleFlow && selectedStage.isNotBlank()) {
            Column(Modifier.padding(start = 13.dp).weight(1f)) {
                Text(
                    tournamentName ?: "Loading tournament…",
                    color = Color(0xFFD3E0E6),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    selectedStage,
                    color = TeamsAccent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 3.dp),
                    maxLines = 1
                )
            }
        } else {
            Text(
                if (isTournamentScheduleFlow) "Schedule Match" else match?.let {
                    "${it.title} • ${it.status.name.replace('_', ' ')}\n${it.teamA.name} vs ${it.teamB.name}"
                } ?: "Loading match…",
                color = Color(0xFFD3E0E6),
                fontSize = 8.5.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 13.dp).weight(1f)
            )
        }
    }
}

@Composable
private fun TeamSlot(team: SelectedTeam?, emptyLabel: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(104.dp)
                .clickable(onClick = onClick)
                .drawBehind {
                    drawCircle(Color(0x331E79FF), radius = size.minDimension * 0.48f, style = Stroke(width = 1.dp.toPx()))
                    drawCircle(Color(0x665A6B33), radius = size.minDimension * 0.42f, style = Stroke(width = 1.3.dp.toPx()))
                    drawCircle(Color(0xFF081119), radius = size.minDimension * 0.38f)
                },
            contentAlignment = Alignment.Center
        ) {
            if (team == null) {
                Box(
                    Modifier.fillMaxSize().clickable(onClick = onClick),
                    contentAlignment = Alignment.Center
                ) {
                    Text("+", color = TeamsAccent, fontSize = 38.sp, fontWeight = FontWeight.Light)
                }
            } else {
                TemporaryTeamLogo(team = team, modifier = Modifier.size(68.dp))
            }
        }
        Box(
            modifier = Modifier
                .padding(top = 13.dp)
                .height(32.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(TeamsAccent)
                .clickable(onClick = onClick)
                .padding(horizontal = 28.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(team?.name ?: emptyLabel, color = Color(0xFF111604), fontSize = 8.sp, fontWeight = FontWeight.Black, maxLines = 1)
        }
    }
}

@Composable
private fun VersusBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(72.dp)
            .drawBehind {
                drawCircle(Color(0x33366DFF), radius = size.minDimension * 0.5f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF244FAD), Color(0xFF081326)),
                        radius = size.minDimension * 0.55f
                    ),
                    radius = size.minDimension * 0.43f
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Text("VS", color = TeamsAccent, fontSize = 23.sp, fontWeight = FontWeight.Black, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
    }
}

@Composable
private fun MatchPreviewCard(teamA: SelectedTeam?, teamB: SelectedTeam?, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 142.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF07101A))
            .border(1.dp, Color(0xFF3E4B2A), RoundedCornerShape(12.dp))
            .padding(top = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("MATCH PREVIEW", color = TeamsAccent, fontSize = 8.sp, fontWeight = FontWeight.Black)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 44.dp, vertical = 17.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            PreviewTeamIcon(teamA, "A")
            PreviewTeamIcon(teamB, "B")
        }
        Text(
            if (teamA != null && teamB != null) {
                "${teamA.name} vs ${teamB.name}"
            } else {
                "Select two teams to create the\nmatch"
            },
            color = TeamsAccent,
            fontSize = 9.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PreviewTeamIcon(team: SelectedTeam?, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .drawBehind {
                    drawCircle(Color(0x33366DFF), radius = size.minDimension * 0.48f)
                    drawCircle(Color(0xFF328AC0), radius = size.minDimension * 0.39f, style = Stroke(width = 1.dp.toPx()))
                    drawCircle(Color(0xFF111A29), radius = size.minDimension * 0.32f)
                },
            contentAlignment = Alignment.Center
        ) {
            if (team == null) Text(label, color = TeamsAccent, fontSize = 16.sp, fontWeight = FontWeight.Black)
            else TemporaryTeamLogo(team = team, modifier = Modifier.size(33.dp))
        }
        Text(label, color = TeamsAccent, fontSize = 9.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 3.dp))
    }
}

@Composable
private fun SelectedTeamsMatchup(teamA: SelectedTeam, teamB: SelectedTeam) {
    val floatingTransition = rememberInfiniteTransition(label = "team-logo-float")
    val logoOffset by floatingTransition.animateFloat(
        initialValue = -6f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(tween(950), RepeatMode.Reverse),
        label = "team-a-logo-offset"
    )

    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        MatchupTeam(team = teamA, verticalOffset = logoOffset, modifier = Modifier.weight(1f))
        VersusBadge(Modifier.size(62.dp))
        MatchupTeam(team = teamB, verticalOffset = -logoOffset, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun MatchupTeam(team: SelectedTeam, verticalOffset: Float, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        TemporaryTeamLogo(team = team, modifier = Modifier.size(86.dp).offset(y = verticalOffset.dp))
        Text(
            team.name,
            color = TeamsAccent,
            fontSize = 10.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 11.dp)
        )
    }
}

@Composable
private fun TemporaryTeamLogo(team: SelectedTeam, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .drawBehind {
                drawCircle(Color(0x334E9AFF), radius = size.minDimension * 0.5f)
                drawCircle(Color(0xFF111A21), radius = size.minDimension * 0.39f)
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            teamInitials(team.name),
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1
        )
    }
}

private fun teamInitials(teamName: String): String {
    val words = teamName.trim().split(Regex("\\s+")).filter(String::isNotBlank)
    return when {
        words.isEmpty() -> "?"
        words.size == 1 -> words.first().take(2).uppercase()
        else -> words.take(3).joinToString("") { it.take(1).uppercase() }
    }
}

@Composable
private fun StartMatchFadeAnimationWillOpen(
    visible: Boolean,
    isCreatingMatch: Boolean,
    onStartMatch: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(600)) + scaleIn(initialScale = 0.92f, animationSpec = tween(600))
    ) {
        Box(
            modifier = Modifier
                .padding(top = 24.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(if (isCreatingMatch) Color(0xFFB6D96A) else TeamsAccent)
                .clickable(enabled = !isCreatingMatch, onClick = onStartMatch)
                .padding(horizontal = 22.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            if (isCreatingMatch) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = Color(0xFF111604),
                        strokeWidth = 2.dp
                    )
                    Text("CREATING MATCH...", color = Color(0xFF111604), fontSize = 12.sp, fontWeight = FontWeight.Black)
                }
            } else {
                Text("START MATCH", color = Color(0xFF111604), fontSize = 12.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}

@Composable
private fun TeamsArrow(modifier: Modifier, tint: Color) {
    Canvas(modifier) {
        val stroke = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round)
        val path = Path().apply {
            moveTo(size.width * 0.65f, size.height * 0.25f)
            lineTo(size.width * 0.36f, size.height * 0.5f)
            lineTo(size.width * 0.65f, size.height * 0.75f)
        }
        drawPath(path, tint, style = stroke)
    }
}

@Composable
private fun TeamsHelp(modifier: Modifier) {
    Canvas(modifier) {
        val stroke = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(Color(0xFFAAB7B4), radius = size.minDimension * 0.38f, style = stroke)
        drawArc(Color(0xFFAAB7B4), 210f, 215f, false, style = stroke)
        drawCircle(Color(0xFFAAB7B4), radius = size.minDimension * 0.035f, center = Offset(size.width * 0.5f, size.height * 0.68f))
    }
}
