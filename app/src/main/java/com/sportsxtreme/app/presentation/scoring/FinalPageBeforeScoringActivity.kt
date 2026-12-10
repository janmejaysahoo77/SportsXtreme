package com.sportsxtreme.app.presentation.scoring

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
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.sportsxtreme.app.domain.model.Player
import com.sportsxtreme.app.domain.usecase.MatchUseCases
import com.sportsxtreme.app.domain.repository.TeamRepository
import com.sportsxtreme.app.presentation.match.OpeningPlayersViewModel
import com.sportsxtreme.app.presentation.match.OpeningPlayersUiState
import com.sportsxtreme.app.presentation.match.SelectPlayingTeamsActivity
import com.google.firebase.firestore.FirebaseFirestore
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class FinalPageBeforeScoringActivity : ComponentActivity() {
    @Inject lateinit var matchUseCases: MatchUseCases
    @Inject lateinit var teamRepository: TeamRepository
    @Inject lateinit var firestore: FirebaseFirestore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = ContextCompat.getColor(this, R.color.splash_window_bg)
        window.navigationBarColor = ContextCompat.getColor(this, R.color.splash_window_bg)

        val matchId = intent.getStringExtra(SelectPlayingTeamsActivity.EXTRA_MATCH_ID).orEmpty()
        val tournamentId = intent.getStringExtra(SelectPlayingTeamsActivity.EXTRA_TOURNAMENT_ID).orEmpty()
        val tournamentName = intent.getStringExtra(SelectPlayingTeamsActivity.EXTRA_TOURNAMENT_NAME).orEmpty()
        val viewModel: OpeningPlayersViewModel by viewModels {
            OpeningPlayersViewModel.factory(matchId, matchUseCases, teamRepository, firestore)
        }

        setContent {
            val uiState by viewModel.uiState.collectAsState()

            FinalPageBeforeScoringScreen(
                uiState = uiState,
                onBack = { finish() },
                onSelectStriker = { viewModel.selectStriker(it) },
                onSelectNonStriker = { viewModel.selectNonStriker(it) },
                onSelectBowler = { viewModel.selectBowler(it) },
                onStartScoring = {
                    viewModel.saveOpeningPlayers(
                        matchId = matchId,
                        onSuccess = {
                            startActivity(
                                Intent(this, MainScoringActivity::class.java)
                                    .putExtra(SelectPlayingTeamsActivity.EXTRA_MATCH_ID, matchId)
                                    .putExtra(SelectPlayingTeamsActivity.EXTRA_TOURNAMENT_ID, tournamentId)
                                    .putExtra(SelectPlayingTeamsActivity.EXTRA_TOURNAMENT_NAME, tournamentName)
                                    .putExtra(MainScoringActivity.EXTRA_INNINGS_ID, "${matchId}_innings_1")
                            )
                        },
                        onError = { msg ->
                            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            )
        }
    }
}

private val InningsAccent = Color(0xFFC1FF00)
private val InningsBg = Color(0xFF0A101C)
private val InningsPanel = Color(0xFF07111D)
private val InningsCard = Color(0xFF0A1725)
private val InningsStroke = Color(0xFF2B3950)
private val InningsMuted = Color(0xFFAAB6C4)
private val InningsGold = Color(0xFFFFD36A)

@Composable
private fun FinalPageBeforeScoringScreen(
    uiState: OpeningPlayersUiState,
    onBack: () -> Unit,
    onSelectStriker: (String) -> Unit,
    onSelectNonStriker: (String) -> Unit,
    onSelectBowler: (String) -> Unit,
    onStartScoring: () -> Unit
) {
    var showStrikerPicker by remember { mutableStateOf(false) }
    var showNonStrikerPicker by remember { mutableStateOf(false) }
    var showBowlerPicker by remember { mutableStateOf(false) }

    val battingPlayers = uiState.battingTeamPlayers
    val bowlingPlayers = uiState.bowlingTeamPlayers
    val selectedStriker = battingPlayers.firstOrNull { it.id == uiState.selectedStrikerId }
    val selectedNonStriker = battingPlayers.firstOrNull { it.id == uiState.selectedNonStrikerId }
    val selectedBowler = bowlingPlayers.firstOrNull { it.id == uiState.selectedBowlerId }
    val openingBatterUserIds = setOfNotNull(selectedStriker?.linkedUserId, selectedNonStriker?.linkedUserId)
    // A member may belong to both teams, but they cannot represent both in this match.
    val eligibleBowlingPlayers = bowlingPlayers.filter { it.linkedUserId !in openingBatterUserIds }
    val eligibleSelectedBowler = selectedBowler?.takeIf { it.linkedUserId !in openingBatterUserIds }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(InningsBg)
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(InningsAccent.copy(alpha = 0.15f), Color.Transparent),
                        center = Offset(size.width / 2f, -50f),
                        radius = size.height * 0.6f
                    )
                )
            }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            InningsTopBar(onBack)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 4.dp, vertical = 22.dp)
            ) {
                InningsSectionTitle("BATTING - ${uiState.battingTeamName.uppercase()}")
                Row(
                    modifier = Modifier.padding(top = 15.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    PlayerPickCard(
                        label = selectedStriker?.displayName ?: "SELECT STRIKER",
                        imageRes = R.drawable.nonstriker,
                        selected = selectedStriker != null,
                        modifier = Modifier.weight(1f),
                        onClick = { showStrikerPicker = true }
                    )
                    PlayerPickCard(
                        label = selectedNonStriker?.displayName ?: "SELECT NON-STRIKER",
                        imageRes = R.drawable.striker,
                        selected = selectedNonStriker != null,
                        modifier = Modifier.weight(1f),
                        onClick = { showNonStrikerPicker = true }
                    )
                }
                InningsSectionTitle("BOWLING - ${uiState.bowlingTeamName.uppercase()}", Modifier.padding(top = 33.dp))
                Row(modifier = Modifier.padding(top = 15.dp)) {
                    PlayerPickCard(
                        label = eligibleSelectedBowler?.displayName ?: "SELECT BOWLER",
                        imageRes = R.drawable.choosebowler,
                        selected = eligibleSelectedBowler != null,
                        modifier = Modifier.width(166.dp),
                        onClick = { showBowlerPicker = true }
                    )
                    Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(150.dp))
            }
        }
        if (showStrikerPicker) {
            Dialog(onDismissRequest = { showStrikerPicker = false }) {
                PlayerPickerList(
                    title = "SELECT STRIKER",
                    players = battingPlayers,
                    isLoading = uiState.isLoading || uiState.isLoadingBattingPlayers,
                    selectedPlayerId = uiState.selectedStrikerId,
                    disabledPlayerId = uiState.selectedNonStrikerId,
                    onSelect = { onSelectStriker(it); showStrikerPicker = false },
                    onDismiss = { showStrikerPicker = false }
                )
            }
        }
        if (showNonStrikerPicker) {
            Dialog(onDismissRequest = { showNonStrikerPicker = false }) {
                PlayerPickerList(
                    title = "SELECT NON-STRIKER",
                    players = battingPlayers,
                    isLoading = uiState.isLoading || uiState.isLoadingBattingPlayers,
                    selectedPlayerId = uiState.selectedNonStrikerId,
                    disabledPlayerId = uiState.selectedStrikerId,
                    onSelect = { onSelectNonStriker(it); showNonStrikerPicker = false },
                    onDismiss = { showNonStrikerPicker = false }
                )
            }
        }
        if (showBowlerPicker) {
            Dialog(onDismissRequest = { showBowlerPicker = false }) {
                PlayerPickerList(
                    title = "SELECT BOWLER",
                    players = eligibleBowlingPlayers,
                    isLoading = uiState.isLoading || uiState.isLoadingBowlingPlayers,
                    selectedPlayerId = uiState.selectedBowlerId,
                    disabledPlayerId = null,
                    onSelect = { onSelectBowler(it); showBowlerPicker = false },
                    onDismiss = { showBowlerPicker = false }
                )
            }
        }
        CameraBubble(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 91.dp)
        )
        BottomStartBar(
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
            onStartScoring = onStartScoring
        )
    }
}

@Composable
private fun PlayerPickerList(
    title: String,
    players: List<Player>,
    isLoading: Boolean,
    selectedPlayerId: String?,
    disabledPlayerId: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0D1926))
            .border(1.dp, InningsStroke, RoundedCornerShape(12.dp))
            .padding(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                title,
                color = InningsAccent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.sp,
                modifier = Modifier.weight(1f)
            )
            Text(
                "✕",
                color = InningsMuted,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable(onClick = onDismiss).padding(horizontal = 8.dp)
            )
        }
        if (isLoading) {
            repeat(4) { PlayerPickerSkeletonRow() }
        } else if (players.isEmpty()) {
            Text(
                "No eligible players are available for this team.",
                color = InningsMuted,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 18.dp)
            )
        } else {
            players.forEach { player ->
            val isSelected = player.id == selectedPlayerId
            val isDisabled = player.id == disabledPlayerId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (isSelected) Color(0xFF172513)
                        else if (isDisabled) Color(0xFF0A0E14)
                        else Color(0xFF111B2B)
                    )
                    .then(
                        if (!isDisabled) Modifier.clickable { onSelect(player.id) }
                        else Modifier
                    )
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) Brush.radialGradient(listOf(InningsAccent.copy(alpha = 0.7f), Color(0xFF172513)))
                            else Brush.radialGradient(listOf(Color(0xFF2A3B50), Color(0xFF111B2B)))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        player.displayName.take(2).uppercase(),
                        color = if (isSelected) Color(0xFF111604) else Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black
                    )
                }
                Text(
                    player.displayName,
                    color = if (isDisabled) InningsMuted.copy(alpha = 0.4f)
                            else if (isSelected) InningsAccent
                            else Color.White,
                    fontSize = 14.sp,
                    fontWeight = if (isSelected) FontWeight.Black else FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 12.dp).weight(1f)
                )
                if (isSelected) {
                    Text("✓", color = InningsAccent, fontSize = 16.sp, fontWeight = FontWeight.Black)
                }
                if (isDisabled) {
                    Text("(in use)", color = InningsMuted.copy(alpha = 0.4f), fontSize = 10.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun PlayerPickerSkeletonRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(Color(0xFF23364A)))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
            Box(Modifier.fillMaxWidth(0.62f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFF23364A)))
            Box(Modifier.fillMaxWidth(0.38f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF1A2B3C)))
        }
    }
}

@Composable
private fun InningsTopBar(onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(66.dp)
            .background(
                Brush.horizontalGradient(
                    listOf(Color(0xFF06111D), Color(0xFF0B1A28), Color(0xFF07101A))
                )
            )
            .padding(horizontal = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        InningsArrow(Modifier.size(24.dp).clickable(onClick = onBack), Color.White)
        Text(
            "START INNINGS",
            color = Color.White,
            fontSize = 20.sp,
            fontStyle = FontStyle.Italic,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(start = 24.dp).weight(1f)
        )
        Image(
            painter = painterResource(R.drawable.appicon2),
            contentDescription = "SportsXtreme app icon",
            modifier = Modifier.padding(end = 15.dp).fillMaxWidth(0.18f).aspectRatio(2.28f),
            contentScale = ContentScale.Fit
        )
    }
}

@Composable
private fun InningsSectionTitle(text: String, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(18.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(InningsAccent)
        )
        Text(text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black, letterSpacing = 1.6.sp, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun PlayerPickCard(label: String, imageRes: Int, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 1.055f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
        label = "pick-card-pop"
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (pressed || selected) 0.48f else 0.18f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 260f),
        label = "pick-card-glow"
    )

    Column(
        modifier = modifier
            .height(194.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(if (pressed || selected) 18.dp else 9.dp, RoundedCornerShape(8.dp), clip = false)
            .clip(RoundedCornerShape(8.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF13283A), InningsCard, Color(0xFF050D17))
                )
            )
            .border(if (selected) 1.6.dp else 1.dp, if (selected) InningsAccent else InningsStroke, RoundedCornerShape(8.dp))
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(132.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF071827))
                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(8.dp))
                .drawBehind {
                    drawCircle(InningsAccent.copy(alpha = glowAlpha), radius = size.width * 0.62f, center = Offset(size.width * 0.5f, size.height * 0.52f))
                    drawCircle(InningsGold.copy(alpha = 0.15f), radius = size.width * 0.34f, center = Offset(size.width * 0.28f, size.height * 0.2f))
                },
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(imageRes),
                contentDescription = label,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(7.dp)
                    .clip(RoundedCornerShape(7.dp)),
                contentScale = ContentScale.Crop
            )
        }
        Text(
            label,
            color = if (selected) InningsAccent else Color(0xFFF6FAFF),
            fontSize = 11.sp,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center,
            letterSpacing = 1.2.sp,
            modifier = Modifier.padding(top = 16.dp, start = 6.dp, end = 6.dp)
        )
    }
}

@Composable
private fun CameraBubble(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(Color(0xFF252B3A))
            .border(1.dp, Color(0xFF596273), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        InningCameraIcon(Modifier.size(26.dp), Color.White)
    }
}

@Composable
private fun BottomStartBar(modifier: Modifier = Modifier, onStartScoring: () -> Unit) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(82.dp)
            .background(
                Brush.horizontalGradient(
                    listOf(Color(0xFF07111D), Color(0xFF0E1C2B), Color(0xFF07111D))
                )
            )
            .border(1.dp, Color(0xFF111E33))
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("MATCH RULES", color = InningsMuted, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp, modifier = Modifier.weight(1f))
        Box(
            modifier = Modifier
                .widthIn(min = 150.dp, max = 194.dp)
                .height(50.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(Brush.horizontalGradient(listOf(InningsAccent, InningsGold)))
                .clickable(onClick = onStartScoring),
            contentAlignment = Alignment.Center
        ) {
            Text("START SCORING", color = Color(0xFF111604), fontSize = 15.sp, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
private fun InningsArrow(modifier: Modifier, tint: Color) {
    Canvas(modifier) {
        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        val path = Path().apply {
            moveTo(size.width * 0.66f, size.height * 0.24f)
            lineTo(size.width * 0.34f, size.height * 0.5f)
            lineTo(size.width * 0.66f, size.height * 0.76f)
        }
        drawPath(path, tint, style = stroke)
    }
}

@Composable
private fun InningCameraIcon(modifier: Modifier, tint: Color) {
    Canvas(modifier) {
        val stroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
        drawRoundRect(tint, topLeft = Offset(size.width * 0.16f, size.height * 0.3f), size = Size(size.width * 0.68f, size.height * 0.5f), cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()), style = stroke)
        drawLine(tint, Offset(size.width * 0.36f, size.height * 0.3f), Offset(size.width * 0.43f, size.height * 0.18f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.43f, size.height * 0.18f), Offset(size.width * 0.6f, size.height * 0.18f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.6f, size.height * 0.18f), Offset(size.width * 0.67f, size.height * 0.3f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawCircle(tint, radius = size.minDimension * 0.12f, center = Offset(size.width * 0.5f, size.height * 0.55f), style = stroke)
    }
}

@Composable
private fun BatterIcon(modifier: Modifier, tint: Color) {
    Canvas(modifier) {
        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        drawRect(Color(0xFF071627), topLeft = Offset.Zero, size = size)
        drawCircle(tint, radius = size.minDimension * 0.43f, center = Offset(size.width * 0.5f, size.height * 0.5f), style = stroke)
        drawCircle(tint, radius = size.minDimension * 0.06f, center = Offset(size.width * 0.5f, size.height * 0.28f), style = stroke)
        drawLine(tint, Offset(size.width * 0.48f, size.height * 0.36f), Offset(size.width * 0.4f, size.height * 0.58f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.4f, size.height * 0.58f), Offset(size.width * 0.29f, size.height * 0.75f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.41f, size.height * 0.58f), Offset(size.width * 0.62f, size.height * 0.72f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.48f, size.height * 0.42f), Offset(size.width * 0.67f, size.height * 0.53f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.62f, size.height * 0.28f), Offset(size.width * 0.8f, size.height * 0.48f), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
    }
}

@Composable
private fun NonStrikerIcon(modifier: Modifier, tint: Color) {
    Canvas(modifier) {
        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        drawRect(Color(0xFF071627), topLeft = Offset.Zero, size = size)
        drawCircle(tint, radius = size.minDimension * 0.05f, center = Offset(size.width * 0.56f, size.height * 0.28f), style = stroke)
        drawLine(tint, Offset(size.width * 0.53f, size.height * 0.35f), Offset(size.width * 0.43f, size.height * 0.58f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.43f, size.height * 0.58f), Offset(size.width * 0.28f, size.height * 0.72f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.44f, size.height * 0.58f), Offset(size.width * 0.64f, size.height * 0.72f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.51f, size.height * 0.43f), Offset(size.width * 0.73f, size.height * 0.52f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.72f, size.height * 0.25f), Offset(size.width * 0.82f, size.height * 0.52f), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(tint, radius = size.minDimension * 0.025f, center = Offset(size.width * 0.34f, size.height * 0.75f))
        drawCircle(tint, radius = size.minDimension * 0.025f, center = Offset(size.width * 0.66f, size.height * 0.75f))
    }
}

@Composable
private fun BowlerIcon(modifier: Modifier, tint: Color) {
    Canvas(modifier) {
        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        drawRect(Color(0xFFF6FFF2), topLeft = Offset(size.width * 0.1f, size.height * 0.1f), size = Size(size.width * 0.8f, size.height * 0.8f))
        drawRoundRect(Color(0xFF071627), topLeft = Offset(size.width * 0.22f, size.height * 0.22f), size = Size(size.width * 0.56f, size.height * 0.56f), cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()))
        drawCircle(tint, radius = size.minDimension * 0.05f, center = Offset(size.width * 0.58f, size.height * 0.3f), style = stroke)
        drawLine(tint, Offset(size.width * 0.55f, size.height * 0.38f), Offset(size.width * 0.43f, size.height * 0.6f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.43f, size.height * 0.6f), Offset(size.width * 0.31f, size.height * 0.75f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.43f, size.height * 0.6f), Offset(size.width * 0.62f, size.height * 0.73f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawLine(tint, Offset(size.width * 0.55f, size.height * 0.42f), Offset(size.width * 0.73f, size.height * 0.26f), strokeWidth = stroke.width, cap = StrokeCap.Round)
    }
}
