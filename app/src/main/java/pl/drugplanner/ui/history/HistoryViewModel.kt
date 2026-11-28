package pl.drugplanner.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import pl.drugplanner.data.repo.IntakeRepository
import pl.drugplanner.data.repo.TimeProvider
import pl.drugplanner.domain.DayHistory
import pl.drugplanner.domain.DayMark
import pl.drugplanner.domain.HistoryCalculator
import pl.drugplanner.ui.common.ticker
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

data class HistoryUiState(
    val month: YearMonth,
    val today: LocalDate,
    val selected: LocalDate,
    val marks: Map<LocalDate, DayMark> = emptyMap(),
    val day: DayHistory? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HistoryViewModel
    @Inject
    constructor(
        private val intakes: IntakeRepository,
        private val time: TimeProvider,
    ) : ViewModel() {
        private val calculator = HistoryCalculator()
        private val month = MutableStateFlow(YearMonth.from(time.today()))
        private val selected = MutableStateFlow(time.today())
        private val clock = ticker(periodMillis = 60_000) { time.now() }

        val state: StateFlow<HistoryUiState> =
            month
                .flatMapLatest { m ->
                    combine(intakes.observeInput(m.atDay(1), m.atEndOfMonth()), selected, clock) { input, sel, now ->
                        val zone = time.zone()
                        val today = now.atZone(zone).toLocalDate()
                        val marks = calculator.month(m, input, now, zone)
                        val day = if (YearMonth.from(sel) == m) calculator.day(sel, input, now, zone) else null
                        HistoryUiState(m, today, sel, marks, day)
                    }
                }.stateIn(
                    viewModelScope,
                    SharingStarted.WhileSubscribed(5_000),
                    HistoryUiState(month.value, time.today(), selected.value),
                )

        fun showMonth(target: YearMonth) {
            month.value = target
            val today = time.today()
            selected.value = if (YearMonth.from(today) == target) today else target.atDay(1)
        }

        fun select(date: LocalDate) {
            if (YearMonth.from(date) != month.value) month.value = YearMonth.from(date)
            selected.value = date
        }
    }
