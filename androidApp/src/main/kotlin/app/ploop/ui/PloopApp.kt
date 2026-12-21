package app.ploop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ploop.PloopViewModel

internal enum class Tab { Today, Trends, Settings }
internal enum class Panel { Recovery, Sleep, Load }

@Composable
fun PloopApp(model: PloopViewModel) {
    val state by model.state.collectAsStateWithLifecycle()
    val band by model.band.collectAsStateWithLifecycle()
    PloopTheme(dark = state.profile.theme != "light") {
        var tabName by rememberSaveable { mutableStateOf(Tab.Today.name) }
        val tab = Tab.entries.firstOrNull { it.name == tabName } ?: Tab.Today
        var date by rememberSaveable { mutableStateOf<String?>(null) }
        var panelName by rememberSaveable { mutableStateOf<String?>(null) }
        val panel = panelName?.let { name -> Panel.entries.firstOrNull { it.name == name } }
        var showLog by rememberSaveable { mutableStateOf(false) }
        var showBand by rememberSaveable { mutableStateOf(false) }
        var sessionId by rememberSaveable { mutableStateOf<String?>(null) }
        var todayLayoutName by rememberSaveable { mutableStateOf(TodayLayout.TakeawayFirst.name) }
        val todayLayout = TodayLayout.entries.firstOrNull { it.name == todayLayoutName } ?: TodayLayout.TakeawayFirst
        LaunchedEffect(state.defaultDate, state.recordCount) {
            if (date == null || state.days.none { it.date == date }) date = state.defaultDate
        }
        val day = state.days.firstOrNull { it.date == date }
        val session = sessionId?.let { id -> day?.load?.workouts?.firstOrNull { it.id == id } }
        val showDetail = panel != null && day != null
        LaunchedEffect(sessionId, day?.date) {
            if (sessionId != null && session == null) sessionId = null
        }
        LaunchedEffect(showDetail, panel) {
            if (panel != null && day == null) panelName = null
        }
        val latest = date != null && date == state.defaultDate
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (!showBand && !showDetail && session == null) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.background)
                            .navigationBarsPadding()
                            .padding(top = 4.dp, bottom = 6.dp),
                    ) {
                        Tab.entries.forEach { item ->
                            val selected = tab == item
                            Column(
                                Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clickable { tabName = item.name }
                                    .semantics { this.selected = selected },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                            ) {
                                Box(
                                    Modifier
                                        .width(if (selected) 20.dp else 0.dp)
                                        .height(2.dp)
                                        .background(if (selected) MaterialTheme.colorScheme.onBackground else Color.Transparent),
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    item.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when {
                    showBand -> BandScreen(band, model) { showBand = false }
                    session != null && day != null -> SessionScreen(
                        day = day,
                        session = session,
                        usingSample = state.usingSample,
                        back = { sessionId = null },
                    )
                    showDetail -> DetailScreen(
                        panel = panel ?: return@Box,
                        day = day ?: return@Box,
                        days = state.days,
                        latest = latest,
                        usingSample = state.usingSample,
                        profile = state.profile,
                        model = model,
                        back = { panelName = null },
                        onSelectDate = { date = it },
                        onOpenSession = { sessionId = it },
                    )
                    tab == Tab.Today -> TodayScreen(
                        state = state,
                        day = day,
                        date = date,
                        latest = latest,
                        layout = todayLayout,
                        open = { panelName = it.name },
                        shift = { delta ->
                            val dates = state.days.map { it.date }
                            val index = dates.indexOf(date).takeIf { it >= 0 } ?: return@TodayScreen
                            dates.getOrNull(index + delta)?.let { date = it }
                        },
                        onToday = { date = state.defaultDate },
                        onSample = { model.useSample() },
                        onPair = { showBand = true },
                        onLog = { showLog = true },
                        onOpenSession = { sessionId = it },
                    )
                    tab == Tab.Trends -> TrendsScreen(state) { picked ->
                        date = picked
                        panelName = null
                        tabName = Tab.Today.name
                    }
                    tab == Tab.Settings -> SettingsScreen(
                        state = state,
                        model = model,
                        todayLayout = todayLayout,
                        onTodayLayout = { todayLayoutName = it.name },
                        openBand = { showBand = true },
                        onSample = { model.useSample { tabName = Tab.Today.name; panelName = null; showBand = false } },
                    )
                }
            }
        }
        if (showLog && day != null) LogDialog(day, model) { showLog = false }
    }
}
