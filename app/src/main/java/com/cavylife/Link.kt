package com.cavylife

import android.Manifest
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Two phones for a couples workout: Google Nearby Connections (Bluetooth / Wi-Fi, no internet), paired by a QR code.
 * The host shows the QR and advertises under its code; the other phone scans it and connects. Both send the running
 * workout (the host's side, see [wireSide]) after every change. Lost: both keep going and find each other again.
 * shortcut: the link lives in the app's process; if Android closes the app in the background it is gone until paired again.
 */
object Link {
    enum class Status { OFF, WAITING, CONNECTED, LOST }
    private const val SERVICE = "com.cavylife.couples"
    private const val PREFIX = "cavylife-pair:"
    private val strategy = Strategy.P2P_POINT_TO_POINT

    val status = MutableStateFlow(Status.OFF)
    val peerName = MutableStateFlow("")
    val hostLeads = MutableStateFlow(false)
    /** The joining phone has its own workout running: it must finish it first. */
    val busy = MutableStateFlow(false)
    /** Why looking for the other phone does not start (Google's own text); null while it works. */
    val problem = MutableStateFlow<String?>(null)
    var host = false; private set
    var partnerId: Long? = null; private set
    private var code = ""
    private var endpoint: String? = null
    private var linkedId: Long? = null // this phone's id of the shared workout
    private var lastSent = "" // the shared part last sent or received, so a received change is not sent back
    private lateinit var app: Context
    private var watch: Job? = null
    private val main by lazy { Handler(Looper.getMainLooper()) }

    fun qrText() = PREFIX + code

    /** Permissions Nearby needs on this Android version. */
    fun permissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_ADVERTISE,
            Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.NEARBY_WIFI_DEVICES)
        Build.VERSION.SDK_INT >= 31 -> arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_ADVERTISE,
            Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION) // Android 12 ignores a request for the exact one alone
        else -> arrayOf(Manifest.permission.ACCESS_FINE_LOCATION) // Android 11: no Bluetooth runtime permissions yet
    }

    /** Something switched off that the search needs, as a text to show; null when all is on. */
    fun off(ctx: Context): Int? = when {
        ctx.getSystemService(android.bluetooth.BluetoothManager::class.java)?.adapter?.isEnabled == false -> R.string.tp_off_bt
        Build.VERSION.SDK_INT <= 32 && ctx.getSystemService(android.location.LocationManager::class.java)?.isLocationEnabled == false -> R.string.tp_off_loc
        else -> null
    }

    fun startHost(ctx: Context, leads: Boolean) {
        stop(); begin(ctx, true); hostLeads.value = leads
        code = UUID.randomUUID().toString().take(8)
        advertise()
    }

    /** Joins the host whose QR said [qr]; false when it is not a CavyLife QR. */
    fun join(ctx: Context, qr: String): Boolean {
        val c = qr.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX)?.takeIf { it.length == 8 } ?: return false
        stop(); begin(ctx, false); code = c
        discover()
        return true
    }

    /** "I lead" or "we both control", from the host's workout menu. */
    fun setLead(on: Boolean) { hostLeads.value = on; send(JSONObject().put("t", "lead").put("on", on)) }

    fun stop() {
        if (status.value == Status.OFF) return
        send(JSONObject().put("t", "bye"))
        runCatching { client().stopAllEndpoints(); client().stopAdvertising(); client().stopDiscovery() }
        watch?.cancel(); watch = null
        status.value = Status.OFF; endpoint = null; linkedId = null; partnerId = null; lastSent = ""; busy.value = false; peerName.value = ""; problem.value = null
    }

    /** The joining phone, when the host leads: only its own sets can be changed. */
    fun locked() = !host && hostLeads.value && status.value != Status.OFF && linkedId != null

    /** Linked to this running workout. */
    fun linked(w: Workout?) = w != null && status.value != Status.OFF && w.id == linkedId

    private fun begin(ctx: Context, asHost: Boolean) {
        app = ctx.applicationContext; host = asHost
        App.store.update { s -> if (s.settings.myUid.isNotEmpty()) s else s.copy(settings = s.settings.copy(myUid = UUID.randomUUID().toString())) }
        watch = CoroutineScope(Dispatchers.Main).launch { App.store.state.collect { onLocal(it) } }
    }

    private fun client() = Nearby.getConnectionsClient(app)

    /** Didn't start (Bluetooth just switched off, a permission...): say why and try again while the link is wanted. */
    private fun failed(e: Exception, again: () -> Unit) {
        problem.value = e.message ?: e.javaClass.simpleName
        main.postDelayed({ if (endpoint == null && status.value != Status.OFF && problem.value != null) again() }, 3000)
    }

    private fun advertise() {
        status.value = if (partnerId == null) Status.WAITING else Status.LOST
        client().startAdvertising(code, SERVICE, lifecycle, AdvertisingOptions.Builder().setStrategy(strategy).build())
            .addOnSuccessListener { problem.value = null }.addOnFailureListener { failed(it, ::advertise) }
    }

    private fun discover() {
        status.value = if (partnerId == null) Status.WAITING else Status.LOST
        client().startDiscovery(SERVICE, object : EndpointDiscoveryCallback() {
            override fun onEndpointFound(id: String, info: DiscoveredEndpointInfo) {
                if (info.endpointName != code) return
                client().stopDiscovery()
                client().requestConnection(code, id, lifecycle).addOnFailureListener { main.postDelayed({ if (endpoint == null && status.value != Status.OFF) discover() }, 3000) }
            }
            override fun onEndpointLost(id: String) {}
        }, DiscoveryOptions.Builder().setStrategy(strategy).build())
            .addOnSuccessListener { problem.value = null }.addOnFailureListener { failed(it, ::discover) }
    }

    private val lifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(id: String, info: ConnectionInfo) {
            // Only the phone that has this QR's code: the guest asks with the code as its name, the host advertises under it.
            if (info.endpointName != code || endpoint != null) { client().rejectConnection(id); return }
            client().acceptConnection(id, payloads)
        }
        override fun onConnectionResult(id: String, r: ConnectionResolution) {
            if (!r.status.isSuccess) { if (!host) main.postDelayed({ if (endpoint == null && status.value != Status.OFF) discover() }, 3000); return }
            endpoint = id; problem.value = null
            if (host) client().stopAdvertising()
            status.value = Status.CONNECTED
            sendHello()
        }
        override fun onDisconnected(id: String) {
            endpoint = null
            if (status.value == Status.OFF) return
            if (host) advertise() else discover()
        }
    }

    private val payloads = object : PayloadCallback() {
        override fun onPayloadReceived(id: String, p: Payload) {
            val b = p.asBytes() ?: return
            main.post { runCatching { receive(JSONObject(String(b))) } }
        }
        override fun onPayloadTransferUpdate(id: String, u: PayloadTransferUpdate) {}
    }

    private fun send(o: JSONObject) {
        val e = endpoint ?: return
        runCatching { client().sendPayload(e, Payload.fromBytes(o.toString().toByteArray())) }
    }

    private fun sendHello() {
        val s = App.store.state.value
        send(JSONObject().put("t", "hello").put("uid", s.settings.myUid).put("name", s.settings.myName)
            .put("fur", (s.profile?.fur ?: Fur.GINGER).name).put("exp", (s.profile?.experience ?: Experience.SOME).name)
            .put("kg", currentKg(s).takeIf { it > 0 } ?: JSONObject.NULL).put("lead", hostLeads.value))
    }

    /** The shared part of the running workout, as sent: the host's side and the rest timer. */
    private fun shared(s: AppState, w: Workout) = JSONObject()
        .put("w", workoutsJson(listOf(wireSide(w))).getJSONObject(0)).put("rest", s.restUntil)

    private fun signature(s: AppState, w: Workout) = wireSide(w).let { x -> "${stepsJson(x)}|${x.current}|${x.pTurn}|${x.name}|${s.restUntil}" }
    private fun stepsJson(w: Workout) = workoutsJson(listOf(w)).getJSONObject(0).getJSONArray("steps").toString()

    private fun pushState(rejoin: Boolean = false) {
        val s = App.store.state.value
        val w = s.activeWorkout?.takeIf { it.id == linkedId } ?: return
        lastSent = signature(s, w)
        send(shared(s, w).put("t", "state").put("rejoin", rejoin))
    }

    /** Every change here: sent to the other phone; finished or discarded here ends the link. */
    private fun onLocal(s: AppState) {
        val w = s.activeWorkout
        if (host && linkedId == null && partnerId != null && w != null && w.activity == Activity.WEIGHTS && w.partner == partnerId) linkedId = w.id
        val id = linkedId ?: return
        if (w?.id != id) {
            val done = s.workouts.firstOrNull { it.id == id }?.end
            if (done != null) send(JSONObject().put("t", "end").put("at", done))
            stop(); return
        }
        if (endpoint == null || signature(s, w) == lastSent) return
        pushState()
    }

    private fun receive(o: JSONObject) {
        val now = System.currentTimeMillis()
        when (o.getString("t")) {
            "hello" -> {
                val p = Partner(0, o.optString("name").ifBlank { "?" }, runCatching { Fur.valueOf(o.getString("fur")) }.getOrDefault(Fur.GINGER),
                    runCatching { Experience.valueOf(o.getString("exp")) }.getOrDefault(Experience.SOME),
                    if (o.isNull("kg")) null else o.optDouble("kg"), o.optString("uid").ifBlank { null })
                var id = 0L
                App.store.update { val (ns, i) = upsertPartner(it, p, now); id = i; ns }
                partnerId = id; peerName.value = p.name
                if (!host) { hostLeads.value = o.optBoolean("lead"); pushState(rejoin = true); return }
                // Host: a gym workout already running becomes the shared one; else the next one started with this partner.
                val w = App.store.state.value.activeWorkout
                if (w != null && w.activity == Activity.WEIGHTS && (linkedId == null || linkedId == w.id)) {
                    if (w.partner == null) App.store.update { joinPartner(it, id) } else if (w.partner != id) App.store.update { updateActive(it) { x -> x.copy(partner = id) } }
                    linkedId = w.id
                    pushState()
                } else pickPartner(id)
            }
            "state" -> {
                val wire = parseWorkouts(JSONArray().put(o.getJSONObject("w"))).first()
                val rest = o.optLong("rest")
                val cur = App.store.state.value.activeWorkout
                if (host) {
                    if (cur == null || cur.id != linkedId) return
                    val merged = if (o.optBoolean("rejoin")) mergeRejoin(wireSide(cur), wire) else wire
                    apply(merged, rest)
                    pushState() // the host's copy is the one both keep
                } else {
                    if (cur != null && cur.id != linkedId) { busy.value = true; return }
                    busy.value = false
                    val first = linkedId == null
                    apply(wire, rest)
                    if (first) openExercise()
                }
            }
            "lead" -> hostLeads.value = o.getBoolean("on")
            "end" -> {
                val id = linkedId
                if (id != null && App.store.state.value.activeWorkout?.id == id) {
                    App.store.update { finishWorkout(it, o.getLong("at")) }
                    finishedWorkout.value = id
                }
                stop()
            }
            "bye" -> { endpoint = null; stop() }
        }
    }

    private fun apply(wire: Workout, rest: Long) {
        val pid = partnerId ?: return
        App.store.update { applyLinked(it, wire, rest, !host, pid) }
        val s = App.store.state.value
        val w = s.activeWorkout ?: return
        linkedId = w.id
        lastSent = signature(s, w)
    }

    /** The pairing QR as a picture. */
    fun qrBitmap(size: Int = 600): Bitmap {
        val m = QRCodeWriter().encode(qrText(), BarcodeFormat.QR_CODE, size, size)
        val px = IntArray(size * size) { if (m[it % size, it / size]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
    }
}
