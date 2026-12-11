package it.airbagstudio.ticare.pages.drugsAdministration.scheduledDrugTherapies


import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ch.ticare.eclinic.library.entity.ScheduledDrugTherapy
import ch.ticare.eclinic.library.entity.ShiftsDrugAdministration
import ch.ticare.eclinic.library.repository.AgendaTaskRepository
import ch.ticare.eclinic.library.repository.UserDetailRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import io.sentry.Sentry
import it.airbagstudio.ticare.utils.SERVER_DATE_FORMAT
import it.airbagstudio.ticare.utils.SERVER_PARAMETER_DATE_TIME_FORMAT_ITA
import it.airbagstudio.ticare.utils.format
import it.airbagstudio.ticare.utils.toDate
import it.airbagstudio.ticare.utils.toDayOfWeek
import it.airbagstudio.ticare.utils.toQuantityDoubleOrNull
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject

@HiltViewModel
class ScheduledDrugTherapyViewModel @Inject constructor(
    private val agendaTaskRepository: AgendaTaskRepository,
    private val userDetailRepository: UserDetailRepository,
): ViewModel() {

    private val coroutineExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        throwable.printStackTrace()
        // Gli errori di rete attesi vengono scartati da ErrorReporting.filter.
        Sentry.captureException(throwable)
    }
    private  val _scheduledDrugTherapies = MutableStateFlow<List<ScheduledDrugTherapyItem>>(listOf())
    val scheduledDrugTherapies = _scheduledDrugTherapies
    val shifts = listOf(
    "Mattina",
    "Mezzogiorno",
    "Pomeriggio",
    "Sera",
    "Notte"
    )

    fun getScheduledDrugTherapies(code: String) {
        viewModelScope.launch(coroutineExceptionHandler) {
            val selectedDay =  userDetailRepository.getSelectedDate() ?: return@launch
            val toDay = LocalDate.parse(selectedDay, DateTimeFormatter.ofPattern(SERVER_DATE_FORMAT)).atStartOfDay()
            val todayIndex = toDay.dayOfWeek.value - 1
            val monday = toDay.plusDays(- todayIndex.toLong())
            val sunday = monday.plusDays(6)
            val startDate = monday.format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))
            val endDate = sunday.format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))
            val res = agendaTaskRepository.getScheduledDrugTherapies(
                start = startDate,
                end = endDate,
                code = code
            )

            val unparsableQuantities = mutableSetOf<String>()
            // AFAG-165: ogni terapia è mappata per conto suo, così un dato anomalo
            // su una sola terapia non lascia vuoto l'intero foglio.
            _scheduledDrugTherapies.value = res.results?.sortedBy { it.drug }?.map { item ->
                try {
                    mapTherapy(item, monday, unparsableQuantities)
                } catch (e: Exception) {
                    e.printStackTrace()
                    Sentry.captureException(e)
                    item.toItem(shiftsDrugAdministration = listOf(), hasUnreadableSchedule = true)
                }
            } ?: listOf()

            if (unparsableQuantities.isNotEmpty()) {
                Sentry.captureMessage(
                    "Foglio terapie: quantità non numeriche dal server: " +
                        unparsableQuantities.joinToString { "'$it'" }
                )
            }
        }
    }

    private fun mapTherapy(
        item: ScheduledDrugTherapy,
        monday: LocalDateTime,
        unparsableQuantities: MutableSet<String>,
    ): ScheduledDrugTherapyItem {
        val shiftsDrugAdministrations = mutableListOf<ScheduledDrugTherapyItem.ScheduledDrugTherapyItem>()
        val from = LocalDate.parse(item.from, DateTimeFormatter.ofPattern(SERVER_DATE_FORMAT)).atStartOfDay()
        val repetition = item.repetitionLabel.filter { it.isDigit() }.toIntOrNull() ?: 0

        shifts.forEachIndexed { index, _ ->
            val therapiesForShift = item.shiftsDrugAdministration.filter { it.shiftId == index }
            val shiftTotal = shiftTotal(therapiesForShift, unparsableQuantities)
            val quantities = mutableListOf<String?>()

            when (item.repetitionCode) {
                1 -> {
                    for (i in 0..6) {
                        quantities.add(shiftTotal)
                    }
                }

                7, 6 -> {
                    for (i in 0..6) {
                        val therapiesForDay = therapiesForShift.firstOrNull {
                            val dateTimeString = it.fullText.split(" - ")
                            val dateTime =
                                dateTimeString[0].toDate(SERVER_PARAMETER_DATE_TIME_FORMAT_ITA)
                            dateTime?.toDayOfWeek() == i
                        }
                        if (therapiesForDay != null) {
                            quantities.add(shiftTotal(listOf(therapiesForDay), unparsableQuantities))
                        } else {
                            quantities.add(null)
                        }
                    }
                }
                2 -> {
                    for (i in 0..6) {
                        val day = monday.plusDays(i.toLong())
                        if (day >= from && item.repetitionWeekDays.contains(i + 1)) {
                            quantities.add(shiftTotal)
                        } else {
                            quantities.add(null)
                        }
                    }
                }
                3 -> {
                    val monthlyDaysSomministration = try{
                        Regex("\\d+")
                            .findAll(item.repetitionLabel)
                            .map { it.value.toInt() }
                            .toList()
                    } catch (e: NumberFormatException){ listOf() }

                    for (i in 0..6) {
                        val day = monday.plusDays(i.toLong())
                        if (day.dayOfMonth >= from.dayOfMonth && monthlyDaysSomministration.contains(day.dayOfMonth)){
                            quantities.add(shiftTotal)
                        }else{
                            quantities.add(null)
                        }
                    }
                }
                4 -> {
                    for (i in 0..6) {
                        val day = monday.plusDays(i.toLong())
                        val diff = Duration.between(from,day)
                        if (repetition > 0 && diff.toDays() % repetition.toLong() == 0L){
                            quantities.add(shiftTotal)
                        }else{
                            quantities.add(null)
                        }
                    }
                }
                5 -> {
                    for (i in 0..6) {
                        val day = monday.plusDays(i.toLong())
                        if (repetition > 0 && day.dayOfMonth == from.dayOfMonth && (day.monthValue - from.monthValue) % repetition == 0){
                            quantities.add(shiftTotal)
                        }else{
                            quantities.add(null)
                        }
                    }
                }
            }
            shiftsDrugAdministrations.add(ScheduledDrugTherapyItem.ScheduledDrugTherapyItem(
                shiftId = index,
                quantities = quantities
            ))
        }
        return item.toItem(shiftsDrugAdministration = shiftsDrugAdministrations)
    }

    /**
     * Totale delle quantità di un turno, già formattato per la cella del foglio,
     * o `null` se non c'è nulla da somministrare.
     *
     * Se il server manda una quantità che non riusciamo a leggere, la cella
     * mostra il testo così com'è arrivato invece di nasconderlo o di
     * inventare un numero, e il valore viene segnalato a Sentry.
     */
    private fun shiftTotal(
        therapies: List<ShiftsDrugAdministration>,
        unparsableQuantities: MutableSet<String>,
    ): String? {
        val values = therapies.map { it.quantity.toQuantityDoubleOrNull() }
        if (values.any { it == null }) {
            therapies.filter { it.quantity.toQuantityDoubleOrNull() == null }
                .forEach { unparsableQuantities.add(it.quantity) }
            return therapies.joinToString(" + ") { it.quantity.trim() }.ifBlank { null }
        }
        val sum = values.sumOf { it ?: 0.0 }
        return if (sum > 0) sum.format(2, 2) else null
    }

    private fun ScheduledDrugTherapy.toItem(
        shiftsDrugAdministration: List<ScheduledDrugTherapyItem.ScheduledDrugTherapyItem>,
        hasUnreadableSchedule: Boolean = false,
    ) = ScheduledDrugTherapyItem(
        from = from,
        to = to,
        drug = drug,
        administeringMode = administeringMode,
        isSpecial = isSpecial,
        shiftsDrugAdministration = shiftsDrugAdministration,
        notes = notes,
        hasUnreadableSchedule = hasUnreadableSchedule,
    )

}
