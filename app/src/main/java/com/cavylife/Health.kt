package com.cavylife

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period

/** Read-only import from Health Connect: weight, workouts (with heart rate) and daily steps. Nothing is written back. */
object Health {
    private val WEIGHT = HealthPermission.getReadPermission(WeightRecord::class)
    private val EXERCISE = HealthPermission.getReadPermission(ExerciseSessionRecord::class)
    private val HEART = HealthPermission.getReadPermission(HeartRateRecord::class)
    private val STEPS = HealthPermission.getReadPermission(StepsRecord::class)
    private val SLEEP = HealthPermission.getReadPermission(androidx.health.connect.client.records.SleepSessionRecord::class)
    private val GLUCOSE = HealthPermission.getReadPermission(androidx.health.connect.client.records.BloodGlucoseRecord::class)
    private val RESTING = HealthPermission.getReadPermission(androidx.health.connect.client.records.RestingHeartRateRecord::class)
    private val HRV = HealthPermission.getReadPermission(androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord::class)
    // Body composition from a smart scale app (Renpho...): body fat, lean mass, BMR, bone, body water.
    private val FAT = HealthPermission.getReadPermission(androidx.health.connect.client.records.BodyFatRecord::class)
    private val LEAN = HealthPermission.getReadPermission(androidx.health.connect.client.records.LeanBodyMassRecord::class)
    private val BMR = HealthPermission.getReadPermission(androidx.health.connect.client.records.BasalMetabolicRateRecord::class)
    private val BONE = HealthPermission.getReadPermission(androidx.health.connect.client.records.BoneMassRecord::class)
    private val WATER = HealthPermission.getReadPermission(androidx.health.connect.client.records.BodyWaterMassRecord::class)
    private const val BACKGROUND = HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND
    val PERMS = setOf(WEIGHT, EXERCISE, HEART, STEPS, SLEEP, RESTING, HRV, FAT, LEAN, BMR, BONE, WATER, BACKGROUND)

    /** Every hour, also with the app closed (needs "read in the background"), so the heart card, weight and widgets stay current. */
    fun scheduleBackground(ctx: Context) {
        androidx.work.WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("hc-background", androidx.work.ExistingPeriodicWorkPolicy.KEEP,
            androidx.work.PeriodicWorkRequestBuilder<HealthWorker>(1, java.util.concurrent.TimeUnit.HOURS).build())
    }

    /** Background import: only when allowed (Health Connect refuses background reads otherwise). */
    suspend fun importInBackground(ctx: Context) {
        if (!App.store.state.value.settings.healthConnect || !available(ctx)) return
        if (BACKGROUND in HealthConnectClient.getOrCreate(ctx).permissionController.getGrantedPermissions()) importAll(ctx)
    }

    /** The newest heart rate in Health Connect (any app) and who wrote it: tells "the watch app stopped" from "CavyLife missed it". */
    suspend fun lastHeart(ctx: Context): Pair<Instant, String>? {
        if (!available(ctx)) return null
        val c = HealthConnectClient.getOrCreate(ctx)
        if (HEART !in c.permissionController.getGrantedPermissions()) return null
        val r = c.readRecords(ReadRecordsRequest(HeartRateRecord::class, TimeRangeFilter.after(Instant.now().minusSeconds(3 * 86_400L)), ascendingOrder = false, pageSize = 20))
        return r.records.maxByOrNull { it.endTime }?.let { rec -> (rec.samples.maxOfOrNull { it.time } ?: rec.endTime) to rec.metadata.dataOrigin.packageName }
    }

    /** Heart rate reading is allowed (the Home card only asks again when it really is not). */
    suspend fun heartAllowed(ctx: Context) = available(ctx) && HEART in HealthConnectClient.getOrCreate(ctx).permissionController.getGrantedPermissions()

    fun available(ctx: Context) = HealthConnectClient.getSdkStatus(ctx) == HealthConnectClient.SDK_AVAILABLE
    fun permissionContract() = PermissionController.createRequestPermissionResultContract()

    /** Everything that was allowed; each kind is skipped quietly without its permission. */
    /** [full]: Reconnect in settings, reads the whole last year again (anything already here is kept, nothing doubles). */
    suspend fun importAll(ctx: Context, full: Boolean = false) {
        if (!App.store.state.value.settings.healthConnect || !available(ctx)) return
        if (full) App.store.update { it.copy(settings = it.settings.copy(lastHcImport = 0, lastHcWorkouts = 0)) }
        val c = HealthConnectClient.getOrCreate(ctx)
        val granted = c.permissionController.getGrantedPermissions()
        // Each kind on its own: one failing read (rate limit, a bad record) used to skip everything after it, heart rate last.
        if (HEART in granted && App.store.state.value.has(Module.HEART)) runCatching { importHeart(c, RESTING in granted, HRV in granted, full) }
        if (WEIGHT in granted) runCatching { importWeights(c) }
        if (granted.any { it in setOf(FAT, LEAN, BMR, BONE, WATER) }) runCatching { importComp(c, granted, if (full) 365 else 60) }
        if (EXERCISE in granted) runCatching { importWorkouts(c, HEART in granted, if (full) 365 else 90) }
        if (STEPS in granted) runCatching { importSteps(c, if (full) 120 else 30) }
        if (SLEEP in granted) runCatching { importSleep(c, if (full) 120 else 14) }
        if (GLUCOSE in granted) runCatching { importGlucose(c) }
    }

    /** Body fat, lean mass, BMR, bone and body water a scale app wrote; readings within 10 min are one weigh-in. */
    private suspend fun importComp(c: HealthConnectClient, granted: Set<String>, days: Int) {
        val range = TimeRangeFilter.after(Instant.now().minusSeconds(days * 86_400L))
        val vals = mutableListOf<Triple<Long, String, Double>>()
        suspend fun <T : androidx.health.connect.client.records.Record> read(perm: String, type: kotlin.reflect.KClass<T>, f: (T) -> Pair<Instant, Double>) {
            if (perm !in granted) return
            var page: String? = null
            do {
                val r = c.readRecords(ReadRecordsRequest(type, range, pageToken = page))
                for (rec in r.records) { val (t, v) = f(rec); vals += Triple(t.toEpochMilli(), perm, v) }
                page = r.pageToken
            } while (page != null)
        }
        read(FAT, androidx.health.connect.client.records.BodyFatRecord::class) { it.time to it.percentage.value }
        read(LEAN, androidx.health.connect.client.records.LeanBodyMassRecord::class) { it.time to it.mass.inKilograms }
        read(BMR, androidx.health.connect.client.records.BasalMetabolicRateRecord::class) { it.time to it.basalMetabolicRate.inKilocaloriesPerDay }
        read(BONE, androidx.health.connect.client.records.BoneMassRecord::class) { it.time to it.mass.inKilograms }
        read(WATER, androidx.health.connect.client.records.BodyWaterMassRecord::class) { it.time to it.mass.inKilograms }
        val key = mapOf(FAT to "fat", LEAN to "lean", BMR to "bmr", BONE to "bone", WATER to "waterKg")
        val found = groupComp(vals.map { Triple(it.first, key.getValue(it.second), it.third) })
        if (found.isNotEmpty()) App.store.update { s -> found.fold(s) { a, b -> addComp(a, b) } }
    }

    /**
     * Heart & stress module: heart rate as half-hour averages per day (from the day before the newest one kept, or
     * 30 days / 120 with Reconnect), plus the watch's resting heart rate and HRV when it writes them.
     */
    private suspend fun importHeart(c: HealthConnectClient, resting: Boolean, hrv: Boolean, full: Boolean) {
        val zone = java.time.ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val newest = App.store.state.value.heart.keys.maxOrNull()?.let { LocalDate.parse(it) }
        val from = (if (full || newest == null) today.minusDays(if (full) HEART_KEEP_DAYS else 30) else newest.minusDays(1)).atStartOfDay(zone).toInstant()
        val range = TimeRangeFilter.after(from)
        val samples = mutableListOf<Pair<Long, Int>>()
        var page: String? = null
        do {
            val r = c.readRecords(ReadRecordsRequest(HeartRateRecord::class, range, pageToken = page))
            for (rec in r.records) for (x in rec.samples) samples += x.time.toEpochMilli() to x.beatsPerMinute.toInt()
            page = r.pageToken
        } while (page != null)
        fun day(t: Instant) = t.atZone(zone).toLocalDate().toString()
        val rests = mutableMapOf<String, Int>()
        if (resting) { page = null; do {
            val r = c.readRecords(ReadRecordsRequest(androidx.health.connect.client.records.RestingHeartRateRecord::class, range, pageToken = page))
            for (rec in r.records) rests[day(rec.time)] = rec.beatsPerMinute.toInt()
            page = r.pageToken
        } while (page != null) }
        val hrvs = mutableMapOf<String, MutableList<Double>>()
        if (hrv) { page = null; do {
            val r = c.readRecords(ReadRecordsRequest(androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord::class, range, pageToken = page))
            for (rec in r.records) hrvs.getOrPut(day(rec.time)) { mutableListOf() } += rec.heartRateVariabilityMillis
            page = r.pageToken
        } while (page != null) }
        val found = heartBuckets(samples, zone).mapValues { (k, b) -> HeartDay(b, rests[k] ?: restFromBuckets(b), hrvs[k]?.average()) }
        if (found.isNotEmpty()) App.store.update { mergeHeart(it, found, today) }
    }

    /** Diabetic mode with Health Connect glucose on: readings of the last 14 days a meter or sensor wrote there (manual entry works without). */
    private suspend fun importGlucose(c: HealthConnectClient) {
        val s = App.store.state.value
        if (!s.has(Module.DIABETES) || !s.settings.glucoseHc) return
        val found = mutableListOf<Glucose>()
        var page: String? = null
        do {
            val r = c.readRecords(ReadRecordsRequest(androidx.health.connect.client.records.BloodGlucoseRecord::class,
                TimeRangeFilter.after(Instant.now().minusSeconds(14 * 86_400L)), pageToken = page))
            found += r.records.map { Glucose(it.time.toEpochMilli(), it.time.toEpochMilli(), it.level.inMilligramsPerDeciliter.toInt(), source = "healthconnect") }
            page = r.pageToken
        } while (page != null)
        App.store.update { st -> st.copy(glucose = (st.glucose + found.filter { g -> st.glucose.none { it.at == g.at } }).sortedBy { it.at }) }
    }

    /** Sleep sessions of the last [days] days. */
    private suspend fun importSleep(c: HealthConnectClient, days: Int) {
        val now = System.currentTimeMillis()
        val found = mutableListOf<Sleep>()
        var page: String? = null
        do {
            val r = c.readRecords(ReadRecordsRequest(androidx.health.connect.client.records.SleepSessionRecord::class,
                TimeRangeFilter.after(Instant.ofEpochMilli(now - days * 86_400_000L)), pageToken = page))
            found += r.records.map { rec ->
                // Minutes per stage when the watch records them (light also takes plain "sleeping").
                val SR = androidx.health.connect.client.records.SleepSessionRecord
                fun min(vararg types: Int) = rec.stages.filter { it.stage in types }.sumOf { java.time.Duration.between(it.startTime, it.endTime).toMinutes() }.toInt()
                if (rec.stages.isEmpty()) Sleep(rec.startTime.toEpochMilli(), rec.endTime.toEpochMilli())
                else Sleep(rec.startTime.toEpochMilli(), rec.endTime.toEpochMilli(), min(SR.STAGE_TYPE_DEEP), min(SR.STAGE_TYPE_REM),
                    min(SR.STAGE_TYPE_LIGHT, SR.STAGE_TYPE_SLEEPING), min(SR.STAGE_TYPE_AWAKE, SR.STAGE_TYPE_AWAKE_IN_BED, SR.STAGE_TYPE_OUT_OF_BED))
            }
            page = r.pageToken
        } while (page != null)
        App.store.update { it.copy(sleeps = mergeSleeps(it.sleeps, found, now, now - days * 86_400_000L)) }
    }

    /** Only today's and recent steps: cheap, so it runs every minute while the app is open. */
    suspend fun refreshSteps(ctx: Context) {
        if (!App.store.state.value.settings.healthConnect || !available(ctx)) return
        val c = HealthConnectClient.getOrCreate(ctx)
        if (STEPS in c.permissionController.getGrantedPermissions()) importSteps(c, 2)
    }

    /** New weights since the last import (first time: the last year). */
    private suspend fun importWeights(c: HealthConnectClient) {
        val now = System.currentTimeMillis()
        val since = maxOf(App.store.state.value.settings.lastHcImport - 86_400_000L, now - 365 * 86_400_000L)
        val found = mutableListOf<Weight>()
        var page: String? = null
        do {
            val r = c.readRecords(ReadRecordsRequest(WeightRecord::class, TimeRangeFilter.after(Instant.ofEpochMilli(since)), pageToken = page))
            found += r.records.map { Weight(it.time.toEpochMilli(), it.weight.inKilograms, "healthconnect") }
            page = r.pageToken
        } while (page != null)
        App.store.update { mergeWeights(it, found, now) }
    }

    /** Sessions since the last import (first time: 90 days), with average/max heart rate when allowed. */
    private suspend fun importWorkouts(c: HealthConnectClient, heart: Boolean, firstDays: Int) {
        val now = System.currentTimeMillis()
        val since = maxOf(App.store.state.value.settings.lastHcWorkouts - 86_400_000L, now - firstDays * 86_400_000L)
        val found = readSessions(c, heart, since)
        App.store.update { mergeWorkouts(it, found).let { s -> s.copy(settings = s.settings.copy(lastHcWorkouts = now)) } }
    }

    /** Sessions the app skips (deleted here, or joined in 1.1 which did not keep the original): the last year. */
    suspend fun removedImports(ctx: Context): List<Workout> {
        if (!available(ctx)) return emptyList()
        val c = HealthConnectClient.getOrCreate(ctx)
        val s = App.store.state.value
        val have = (s.workouts + s.workouts.flatMap { it.parts }).mapNotNull { it.hcId }.toSet()
        return readSessions(c, HEART in c.permissionController.getGrantedPermissions(), System.currentTimeMillis() - 365 * 86_400_000L)
            .filter { it.hcId in s.hcGone && it.hcId !in have }.sortedByDescending { it.start }
    }

    private suspend fun readSessions(c: HealthConnectClient, heart: Boolean, since: Long): List<Workout> {
        val found = mutableListOf<Workout>()
        var page: String? = null
        do {
            val r = c.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class, TimeRangeFilter.after(Instant.ofEpochMilli(since)), pageToken = page))
            for (rec in r.records) {
                // Our own app never writes, so every session comes from a watch or another app.
                val (avg, max) = if (!heart) null to null else runCatching {
                    val a = c.aggregate(AggregateRequest(setOf(HeartRateRecord.BPM_AVG, HeartRateRecord.BPM_MAX), TimeRangeFilter.between(rec.startTime, rec.endTime)))
                    a[HeartRateRecord.BPM_AVG]?.toInt() to a[HeartRateRecord.BPM_MAX]?.toInt()
                }.getOrDefault(null to null)
                val act = activityOf(rec.exerciseType)
                found += Workout(rec.startTime.toEpochMilli(), rec.startTime.toEpochMilli(), rec.endTime.toEpochMilli(), act,
                    if (act == Activity.OTHER) rec.title.orEmpty() else "", source = "healthconnect", hcId = rec.metadata.id, avgHr = avg, maxHr = max)
            }
            page = r.pageToken
        } while (page != null)
        return found
    }

    /** Daily step totals for the last [days] days (Health Connect removes duplicates between sources). */
    private suspend fun importSteps(c: HealthConnectClient, days: Int) {
        val today = LocalDate.now()
        val r = c.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(setOf(StepsRecord.COUNT_TOTAL),
            TimeRangeFilter.between(today.minusDays(days - 1L).atStartOfDay(), LocalDateTime.now()), Period.ofDays(1)))
        val got = r.associate { it.startTime.toLocalDate().toString() to (it.result[StepsRecord.COUNT_TOTAL]?.toInt() ?: 0) }
        val keepFrom = today.minusDays(120).toString()
        App.store.update { s -> s.copy(stepCounts = (s.stepCounts + got).filterKeys { it >= keepFrom }) }
    }

    private fun activityOf(type: Int) = when (type) {
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> Activity.WALK
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> Activity.RUN
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING, ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> Activity.BIKE
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL, ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> Activity.SWIM
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> Activity.WEIGHTS
        ExerciseSessionRecord.EXERCISE_TYPE_YOGA, ExerciseSessionRecord.EXERCISE_TYPE_PILATES, ExerciseSessionRecord.EXERCISE_TYPE_STRETCHING -> Activity.YOGA
        ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING -> Activity.HIIT
        else -> Activity.OTHER
    }
}

class HealthWorker(ctx: Context, p: androidx.work.WorkerParameters) : androidx.work.CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result { runCatching { Health.importInBackground(applicationContext) }; App.store.flush(); return Result.success() }
}
