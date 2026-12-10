package com.sportsxtreme.app.presentation.team

import com.sportsxtreme.app.presentation.ui.theme.*

import android.os.Bundle
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

class ManagePlayersInsideTeamActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val teamName = intent.getStringExtra(EXTRA_TEAM_NAME).orEmpty().ifBlank { "Your Team" }
        val teamId = intent.getStringExtra(EXTRA_TEAM_ID).orEmpty()
        val returnToHomeAfterBack = intent.getBooleanExtra(EXTRA_RETURN_TO_HOME_AFTER_BACK, false)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = leaveManagePlayers(returnToHomeAfterBack)
        })
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.rgb(2, 10, 20)
        window.navigationBarColor = android.graphics.Color.rgb(2, 10, 20)
        setContent {
            ManagePlayersScreen(
                teamName = teamName,
                onBack = { leaveManagePlayers(returnToHomeAfterBack) },
                onProfile = { startActivity(Intent(this, TeamProfileActivity::class.java).putExtra(TeamProfileActivity.EXTRA_TEAM_ID, teamId)) },
                onAddPlayer = {
                    startActivity(
                        Intent(this, AddPlayerActivity::class.java)
                            .putExtra(EXTRA_TEAM_NAME, teamName)
                            .putExtra(EXTRA_TEAM_ID, teamId)
                    )
                }
            )
        }
    }

    private fun leaveManagePlayers(returnToHome: Boolean) {
        if (returnToHome) {
            Toast.makeText(this, "You can find your team at MyCricket", Toast.LENGTH_SHORT).show()
            startActivity(
                Intent(this, com.sportsxtreme.app.presentation.auth.MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }
        finish()
    }

    companion object {
        const val EXTRA_TEAM_NAME = "com.sportsxtreme.app.extra.TEAM_NAME"
        const val EXTRA_TEAM_ID = "com.sportsxtreme.app.extra.TEAM_ID"
        const val EXTRA_RETURN_TO_HOME_AFTER_BACK = "com.sportsxtreme.app.extra.RETURN_TO_HOME_AFTER_BACK"
    }

    private val ManageBackground = Color(0xFF0A101C)
    private val ManageCard = XtremeCardBlue
    private val ManageStroke = Color(0xFF253443)
    private val ManageAccent = Color(0xFFC1FF00)
    private val ManageMuted = Color(0xFFAAB5C0)

    @Composable
private fun ManagePlayersScreen(teamName: String, onBack: () -> Unit, onProfile: () -> Unit, onAddPlayer: () -> Unit) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ManageBackground)
                .drawBehind {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(ManageAccent.copy(alpha = 0.15f), Color.Transparent),
                            center = Offset(size.width / 2f, -50f),
                            radius = size.height * 0.6f
                        )
                    )
                }
        ) {
          Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 12.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(top = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "‹",
                    color = ManageAccent,
                    fontSize = 38.sp,
                    modifier = Modifier.clickable { onBack() }.padding(horizontal = 8.dp)
                )
                Column(Modifier.padding(start = 34.dp)) {
                    Text(
                        "MANAGE PLAYERS",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        "$teamName  ✎",
                        color = ManageAccent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            TeamSummary(teamName)
            Row(
                Modifier.fillMaxWidth().padding(top = 15.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.weight(1f).height(40.dp)
                        .background(ManageCard, RoundedCornerShape(9.dp))
                        .border(1.dp, ManageStroke, RoundedCornerShape(9.dp)),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        "⌕   Search player...",
                        color = ManageMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(start = 13.dp)
                    )
                }
                Box(
                    Modifier.padding(start = 9.dp).size(40.dp)
                        .border(1.dp, ManageStroke, RoundedCornerShape(9.dp)),
                    contentAlignment = Alignment.Center
                ) { Text("☷", color = ManageAccent, fontSize = 21.sp) }
            }
            LazyColumn(
                Modifier.weight(1f).padding(top = 14.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                item { EmptyPlayersMessage() }
            }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ActionButton(
                    "♙+  Profile",
                    Modifier.weight(1f),
                    filled = false,
                    onClick = onProfile
                )
            ActionButton("♙+  Add Player", Modifier.weight(1.1f), filled = true, onClick = onAddPlayer)
            }
          }
        }
    }

    @Composable
    private fun TeamSummary(teamName: String) {
        Row(
                Modifier.fillMaxWidth().padding(top = 18.dp).defaultMinSize(minHeight = 88.dp).padding(vertical = 8.dp)
                .border(1.dp, Color(0xFF7B9634), RoundedCornerShape(10.dp))
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(52.dp).border(2.dp, ManageAccent, RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center
            ) { Text("ϟ", color = ManageAccent, fontSize = 38.sp, fontWeight = FontWeight.Black) }
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text(teamName, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text("NEW TEAM", color = ManageAccent, fontSize = 14.sp, fontWeight = FontWeight.Black)
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Stat("0", "PLAYERS", Modifier.weight(1f))
                Stat("0", "ADMIN", Modifier.weight(1f))
                Stat("0", "CAPTAIN", Modifier.weight(1f))
            }
        }
    }

    @Composable
    private fun EmptyPlayersMessage() {
        Column(
            Modifier.fillMaxWidth().padding(top = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("No players added yet", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text("Use Add Player to build your squad.", color = ManageMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp))
        }
    }

    @Composable
    private fun Stat(number: String, label: String, modifier: Modifier = Modifier) = Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(number, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold); Text(
        label,
        color = ManageMuted,
        fontSize = 7.sp,
        maxLines = 1,
        softWrap = false
    )
    }

    @Composable

    private fun ActionButton(
        text: String,
        modifier: Modifier,
        filled: Boolean,
        onClick: () -> Unit = {}
    ) {
        Box(
            modifier.height(50.dp).background(
                if (filled) ManageAccent else Color.Transparent,
                RoundedCornerShape(8.dp)
            ).border(
                if (filled) 0.dp else 1.dp,
                if (filled) Color.Transparent else Color(0xFF718A31),
                RoundedCornerShape(8.dp)
            ).clickable { onClick() }, contentAlignment = Alignment.Center
        ) {
            Text(
                text,
                color = if (filled) Color(0xFF111709) else ManageAccent,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
        }
    }
}
