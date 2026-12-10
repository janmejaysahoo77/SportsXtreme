package com.sportsxtreme.app.presentation.home

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView
import com.sportsxtreme.app.common.NestedHorizontalScrollHelper
import com.sportsxtreme.app.domain.model.LiveMatch
import com.sportsxtreme.app.presentation.auth.MainActivity
import com.sportsxtreme.app.presentation.scoring.ViewAllScoreCardActivity
import kotlinx.coroutines.launch

/**
 * Replaces the old hardcoded scorecard section on the Home Screen.
 *
 * Renders the "🏏 LIVE MATCHES" header, a vertical [RecyclerView] of live
 * match cards, and the loading / empty / offline states. All data flows from
 * [LiveMatchViewModel] which combines the Firestore SnapshotListener (real-time)
 * with the Room cache (offline fallback).
 */
class LiveMatchesSectionView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private val primary = Color.rgb(193, 255, 0)
    private val muted = Color.rgb(130, 145, 142)
    private val emptyColor = Color.rgb(150, 165, 162)

    private lateinit var recyclerView: RecyclerView
    private lateinit var viewAllButton: TextView
    private lateinit var placeholderContainer: FrameLayout
    private lateinit var placeholderTitle: TextView
    private lateinit var placeholderSubtitle: TextView
    private lateinit var skeletonContainer: LinearLayout
    private lateinit var offlineNote: TextView

    private var adapter: LiveMatchAdapter? = null
    private var viewModel: LiveMatchViewModel? = null
    private var searchQuery: String = ""

    /** Filters the live scorecards by tournament or either team's name. */
    fun setSearchQuery(query: String) {
        searchQuery = query.trim()
        viewModel?.uiState?.value?.let(::render)
    }

    init {
        orientation = VERTICAL
        buildContent()
    }

    private fun buildContent() {
        // Header: 🏏 LIVE MATCHES
        addView(LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(context).apply {
                text = "🏏 LIVE MATCHES"
                setTextColor(Color.WHITE)
                text = "Matches Near You"
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                includeFontPadding = false
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(TextView(context).apply {
                viewAllButton = this
                text = "View All"
                setTextColor(primary)
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
                includeFontPadding = false
                setPadding(dp(10), dp(6), 0, dp(6))
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    context.startActivity(
                        android.content.Intent(context, ViewAllScoreCardActivity::class.java).putExtra(
                            ViewAllScoreCardActivity.EXTRA_CURRENT_LOCATION,
                            (context as? MainActivity)?.readHomeLocationLabel().orEmpty()
                        )
                    )
                }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(6)
        })

        // RecyclerView for the live match cards (vertical list).
        recyclerView = RecyclerView(context).apply {
            layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
            PagerSnapHelper().attachToRecyclerView(this)
            isNestedScrollingEnabled = false
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            setHasFixedSize(false)
            clipToPadding = false
            // Score updates should not animate a card beneath the user's finger.
            itemAnimator = null
            NestedHorizontalScrollHelper.installOnRecyclerView(this)
        }
        addView(
            recyclerView,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )

        // Skeleton shimmer container shown while loading.
        skeletonContainer = LinearLayout(context).apply {
            orientation = HORIZONTAL
            // Render the initial loading state immediately; the StateFlow collector
            // will replace it as soon as cached or remote data arrives.
            visibility = View.VISIBLE
            clipToPadding = false
            setPadding(0, 0, dp(12), 0)

            // Add 2 full-width skeleton cards for the swipeable scorecard pager.
            repeat(2) {
                val skeleton = SkeletonMatchCardView(context).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                }
                addView(skeleton)
            }
        }
        addView(
            skeletonContainer,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )

        // Placeholder container shown when there are no matches.
        placeholderContainer = FrameLayout(context).apply {
            visibility = View.GONE
            addView(LinearLayout(context).apply {
                orientation = VERTICAL
                gravity = Gravity.CENTER

                placeholderTitle = TextView(context).apply {
                    text = "No Live Matches Right Now"
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    textSize = 13f
                    typeface = Typeface.DEFAULT_BOLD
                    includeFontPadding = false
                }
                addView(placeholderTitle, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dp(10)
                })

                placeholderSubtitle = TextView(context).apply {
                    text = "Check Upcoming Matches"
                    gravity = Gravity.CENTER
                    setTextColor(emptyColor)
                    textSize = 10f
                    includeFontPadding = false
                }
                addView(placeholderSubtitle, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dp(4)
                })
            }, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.CENTER
            })
        }
        addView(
            placeholderContainer,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(176))
        )

        // Offline indicator.
        offlineNote = TextView(context).apply {
            text = "Showing last synced scores (offline)"
            gravity = Gravity.CENTER
            setTextColor(Color.argb(160, 255, 214, 64))
            textSize = 9f
            typeface = Typeface.DEFAULT_BOLD
            includeFontPadding = false
            visibility = View.GONE
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(Color.argb(24, 255, 214, 64))
            }
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }
        addView(offlineNote, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(6)
        })

    }

    /**
     * Attaches the [LiveMatchViewModel] and starts observing its StateFlow.
     *
     * The observation is scoped to the attached lifecycle so the Firestore
     * SnapshotListener lives only while the Home tab is visible.
     */
    fun bind(viewModel: LiveMatchViewModel) {
        if (this.viewModel === viewModel) return
        this.viewModel = viewModel

        adapter = LiveMatchAdapter { match -> onMatchClick(match) }
        recyclerView.adapter = adapter

        // The context is always MainActivity when the Home tab is shown.
        val lifecycleOwner = context as LifecycleOwner
        lifecycleOwner.lifecycleScope.launch {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state -> render(state) }
            }
        }
    }

    private fun render(state: LiveMatchesUiState) {
        val matches = state.matches.ifEmpty { state.recentMatches }
        val query = searchQuery
        val visibleMatches = if (query.isBlank()) matches else matches.filter { match ->
            sequenceOf(
                match.tournamentName,
                match.teamAName,
                match.teamBName,
                match.teamAShortName,
                match.teamBShortName
            ).any { it.contains(query, ignoreCase = true) }
        }
        val hasLiveMatches = state.matches.isNotEmpty()
        viewAllButton.visibility = if (hasLiveMatches && state.matches.size > 2) View.VISIBLE else View.GONE

        // Offline note: show only when we still have cached matches but Firestore failed.
        offlineNote.visibility = if (state.isOffline && (state.matches.isNotEmpty() || state.recentMatches.isNotEmpty())) View.VISIBLE else View.GONE

        when {
            // Loading: show skeleton shimmer cards when we have nothing cached yet.
            state.isLoading && state.matches.isEmpty() && state.recentMatches.isEmpty() -> {
                skeletonContainer.visibility = View.VISIBLE
                placeholderContainer.visibility = View.GONE
                recyclerView.visibility = View.GONE
            }

            // Empty state.
            visibleMatches.isEmpty() -> {
                skeletonContainer.visibility = View.GONE
                placeholderContainer.visibility = View.VISIBLE
                if (state.errorMessage != null && state.matches.isEmpty() && state.recentMatches.isEmpty()) {
                    placeholderTitle.text = "Unable to load matches"
                    placeholderSubtitle.text = "Check your connection and try again"
                } else if (state.matches.isEmpty() && state.recentMatches.isEmpty()) {
                    placeholderTitle.text = "No Live Matches Right Now"
                    placeholderSubtitle.text = "Check Upcoming Matches"
                } else {
                    placeholderTitle.text = "No Matching Matches"
                    placeholderSubtitle.text = "Try another tournament or team name"
                }
                recyclerView.visibility = View.GONE
            }

            // Live list.
            else -> {
                skeletonContainer.visibility = View.GONE
                placeholderContainer.visibility = View.GONE
                recyclerView.visibility = View.VISIBLE
                adapter?.submitList(visibleMatches)
            }
        }
    }

    private fun onMatchClick(match: LiveMatch) {
        context.startActivity(
            android.content.Intent(context, com.sportsxtreme.app.presentation.scoring.ScorecardActivity::class.java).apply {
                putExtra(com.sportsxtreme.app.presentation.scoring.ScorecardActivity.EXTRA_MATCH_ID, match.matchId)
            }
        )
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
