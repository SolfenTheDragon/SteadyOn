package dev.steadyon.data

import androidx.room3.Room
import dev.steadyon.domain.Event
import dev.steadyon.domain.Goal
import dev.steadyon.domain.Habit
import dev.steadyon.domain.calculateStats
import dev.steadyon.protocol.DeviceContext
import dev.steadyon.protocol.EventMessage
import dev.steadyon.protocol.HelloMessage
import dev.steadyon.protocol.OutboxItem
import dev.steadyon.protocol.Snapshot
import dev.steadyon.protocol.WatchEngine
import dev.steadyon.protocol.WatchState
import dev.steadyon.protocol.WatchStorage
import dev.steadyon.protocol.WatchTransport
import dev.steadyon.protocol.decodeMessage
import dev.steadyon.protocol.decodeWatchState
import dev.steadyon.protocol.encodeMessage
import dev.steadyon.protocol.encodeWatchState
import dev.steadyon.protocol.view
import java.io.File
import java.util.UUID
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

const val ZONE = "America/New_York"

class TestClock(var now: Instant = Instant.parse("2026-01-10T15:00:00Z"))

class TestDevice(private val clock: TestClock, private val skew: Duration = Duration.ZERO) : DeviceContext {
    override fun now() = clock.now + skew
    override fun zoneId() = ZONE
    override fun newId() = UUID.randomUUID().toString()
}

fun testHabit(id: String = UUID.randomUUID().toString(), quit: String? = "2026-01-01") =
    Habit(id, "Smoking", "smoking", Goal.Stop, "cigarette", 10.0, 450_000, "USD", quit?.let(LocalDate::parse), "smoking")

/** The real repository on a real SQLite file, which can be closed and reopened like a restarted app. */
class TestPhone(private val clock: TestClock, private val file: File) : AutoCloseable {
    private var db = open()
    var repo = Repository(db, TestDevice(clock))
        private set
    val dao get() = db.dao()

    private fun open() = Room.databaseBuilder<SteadyOnDatabase>(file.path).buildSteadyOn(Dispatchers.IO)

    fun restart() {
        db.close()
        db = open()
        repo = Repository(db, TestDevice(clock))
    }

    suspend fun events(): List<Event> = repo.events.first()

    suspend fun stats() = calculateStats(checkNotNull(repo.habit.first()), events(), clock.now, TimeZone.of(ZONE))

    override fun close() = db.close()
}

/** Keeps the encoded text, as the real watch keeps a file. */
class TestStorage : WatchStorage {
    var saved: String? = null
    var failNextSave = false

    override fun load(): WatchState? = saved?.let { checkNotNull(decodeWatchState(it)) }

    override fun save(state: WatchState) {
        if (failNextSave) {
            failNextSave = false
            error("Storage full")
        }
        saved = encodeWatchState(state)
    }
}

class TestWatch(private val clock: TestClock, private val skew: Duration = Duration.ZERO) : WatchTransport {
    val storage = TestStorage()
    val toPhone = mutableListOf<String>()
    val toWatch = mutableListOf<String>()
    var connected = true
    var engine = newEngine()
        private set

    private fun newEngine() = WatchEngine(storage, this, TestDevice(clock, skew))

    fun restart() {
        engine = newEngine()
    }

    val outbox: List<OutboxItem> get() = engine.state.value.outbox

    fun view() = engine.state.value.view(clock.now.toLocalDateTime(TimeZone.of(ZONE)).date)

    override suspend fun sendEvent(message: EventMessage) {
        check(connected) { "Phone away" }
        toPhone += encodeMessage(message)
    }

    override suspend fun sendHello(message: HelloMessage) = check(connected) { "Phone away" }
}

suspend fun TestPhone.receive(text: String) = repo.receive(decodeMessage(text) as EventMessage)

suspend fun TestPhone.publishTo(vararg watches: TestWatch) {
    val text = encodeMessage(repo.snapshot())
    watches.forEach { it.toWatch += text }
}

suspend fun TestWatch.receive(text: String) = engine.onSnapshot(decodeMessage(text) as Snapshot)

/** A healthy exchange: everything queued arrives, then the newest snapshot. */
suspend fun settle(phone: TestPhone, vararg watches: TestWatch) {
    for (watch in watches) {
        watch.engine.resendAll()
        while (watch.toPhone.isNotEmpty()) phone.receive(watch.toPhone.removeAt(0))
    }
    phone.publishTo(*watches)
    for (watch in watches) while (watch.toWatch.isNotEmpty()) watch.receive(watch.toWatch.removeAt(0))
}
