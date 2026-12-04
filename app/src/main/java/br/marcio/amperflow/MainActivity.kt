package br.marcio.amperflow

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.RingtoneManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.provider.Settings
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.os.VibrationEffect
import android.os.Vibrator
import android.telephony.TelephonyManager
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Button
import android.widget.Switch
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow

class MainActivity : Activity() {

    private companion object {
        val BG = Color.parseColor("#0F1115")
        val CARD = Color.parseColor("#1A1D24")
        val TEXT = Color.parseColor("#F2F4F8")
        val MUTED = Color.parseColor("#8B93A1")
        val GREEN = Color.parseColor("#34D399")
        val ORANGE = Color.parseColor("#FB923C")
        val RED = Color.parseColor("#F87171")
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }

    private lateinit var bm: BatteryManager
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var root: LinearLayout

    // Alarme
    private lateinit var swAlarm: Switch

    // Hero
    private lateinit var tvCurrent: TextView
    private lateinit var tvState: TextView
    private lateinit var tvUnitHint: TextView

    // Carga
    private lateinit var vLevel: TextView
    private lateinit var vVoltage: TextView
    private lateinit var vPower: TextView
    private lateinit var vEta: TextView
    private lateinit var vSource: TextView

    // Sessão
    private lateinit var vMin: TextView
    private lateinit var vAvg: TextView
    private lateinit var vMax: TextView

    // Saúde
    private lateinit var vHealth: TextView
    private lateinit var vTemp: TextView
    private lateinit var vTech: TextView
    private lateinit var vCycles: TextView
    private lateinit var vSoh: TextView
    private lateinit var vFullCap: TextView
    private lateinit var vDesignCap: TextView
    private lateinit var vHealthPct: TextView

    // Memória RAM
    private lateinit var vRamTotal: TextView
    private lateinit var vRamUsed: TextView
    private lateinit var vRamFree: TextView

    // Armazenamento
    private lateinit var vStoTotal: TextView
    private lateinit var vStoUsed: TextView
    private lateinit var vStoFree: TextView

    // Dispositivo e rede
    private lateinit var vDevModel: TextView
    private lateinit var vDevAndroid: TextView
    private lateinit var vDevConn: TextView
    private lateinit var vDevOperator: TextView

    // Wi-Fi
    private lateinit var vWifiBand: TextView
    private lateinit var vWifiChannel: TextView
    private lateinit var vWifiSignal: TextView
    private lateinit var vWifiSpeed: TextView
    private lateinit var vWifiDistance: TextView
    private lateinit var vWifiCongestion: TextView
    private var hasLocationPermission = false
    private var wifiScanTick = 0

    // 0 = auto, 1 = valor em µA, 2 = valor em mA
    private var unitMode = 0

    private var sessionMin = Double.MAX_VALUE
    private var sessionMax = 0.0
    private var sessionSum = 0.0
    private var sessionCount = 0
    private var lastKey = -1

    private var tickCount = 0
    private var alarmEnabled = false
    private var alarmTriggered = false

    private val designCapacityMah: Double? by lazy { readDesignCapacity() }

    private val ticker = object : Runnable {
        override fun run() {
            update()
            handler.postDelayed(this, 1000)
        }
    }

    private val LOCATION_REQUEST_CODE = 1001

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager

        hasLocationPermission = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasLocationPermission) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), LOCATION_REQUEST_CODE)
        }

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = BG
        window.navigationBarColor = BG

        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(16), 0, dp(24))
        }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(BG)
            isFillViewport = true
            addView(root, ViewGroup.LayoutParams(MATCH, WRAP))
        }
        setContentView(scroll)

        buildAlarmToggle()
        buildHero()

        val carga = card("Carga")
        vLevel = row(carga, "Nível")
        vVoltage = row(carga, "Tensão")
        vPower = row(carga, "Potência")
        vEta = row(carga, "Tempo até 100% (estimado)")
        vSource = row(carga, "Fonte")

        val sessao = card("Sessão de carga")
        vMin = row(sessao, "Mínima")
        vAvg = row(sessao, "Média")
        vMax = row(sessao, "Máxima")

        val saude = card("Saúde da bateria")
        vHealth = row(saude, "Estado")
        vTemp = row(saude, "Temperatura")
        vTech = row(saude, "Tecnologia")
        vCycles = row(saude, "Ciclos de carga")
        vSoh = row(saude, "Saúde (informada pelo Android)")
        vFullCap = row(saude, "Capacidade atual (estimada)")
        vDesignCap = row(saude, "Capacidade de fábrica")
        vHealthPct = row(saude, "Saúde estimada")

        val ram = card("Memória RAM")
        vRamTotal = row(ram, "Total")
        vRamUsed = row(ram, "Em uso")
        vRamFree = row(ram, "Disponível")

        val armazenamento = card("Armazenamento")
        vStoTotal = row(armazenamento, "Total")
        vStoUsed = row(armazenamento, "Usado")
        vStoFree = row(armazenamento, "Livre")

        val dispositivo = card("Dispositivo e rede")
        vDevModel = row(dispositivo, "Aparelho")
        vDevAndroid = row(dispositivo, "Android")
        vDevConn = row(dispositivo, "Conexão")
        vDevOperator = row(dispositivo, "Operadora")

        val wifi = card("Wi-Fi")
        vWifiBand = row(wifi, "Banda")
        vWifiChannel = row(wifi, "Canal")
        vWifiSignal = row(wifi, "Sinal")
        vWifiSpeed = row(wifi, "Velocidade do link")
        vWifiDistance = row(wifi, "Distância estimada")
        vWifiCongestion = row(wifi, "Canal conflitante")

        val wifiButtons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(12), 0, 0)
        }
        val btnNetworks = Button(this).apply {
            text = "Ver redes próximas"
            textSize = 11f
            setOnClickListener {
                startActivity(Intent(this@MainActivity, NetworksActivity::class.java))
            }
        }
        val btnWifiSettings = Button(this).apply {
            text = "Configurações Wi-Fi"
            textSize = 11f
            setOnClickListener {
                try {
                    startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
                } catch (_: Exception) {
                }
            }
        }
        wifiButtons.addView(
            btnNetworks,
            LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = dp(8) }
        )
        wifiButtons.addView(btnWifiSettings, LinearLayout.LayoutParams(0, WRAP, 1f))
        wifi.addView(wifiButtons)

        val btnSignalWalk = Button(this).apply {
            text = "Medir sinal por distância"
            textSize = 11f
            setOnClickListener {
                startActivity(Intent(this@MainActivity, SignalWalkActivity::class.java))
            }
        }
        wifi.addView(
            btnSignalWalk,
            LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) }
        )

        val nota = tv(
            "A corrente depende do hardware do aparelho; alguns não informam. " +
                "Capacidade estimada fica mais precisa com a bateria acima de 20% e parada em carga.",
            12f, MUTED
        )
        root.addView(
            nota,
            LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(dp(20), dp(16), dp(20), 0) }
        )
    }

    override fun onResume() {
        super.onResume()
        handler.post(ticker)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(ticker)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == LOCATION_REQUEST_CODE) {
            hasLocationPermission = grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED
        }
    }

    // ---------- UI helpers ----------

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun tv(s: String, size: Float, color: Int, bold: Boolean = false): TextView {
        val t = TextView(this)
        t.text = s
        t.textSize = size
        t.setTextColor(color)
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        return t
    }

    private fun rounded(color: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(color)
        g.cornerRadius = dp(16).toFloat()
        return g
    }

    private fun buildAlarmToggle() {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = rounded(CARD)
        }
        val label = tv("Alarme ao chegar em 80%", 14f, TEXT)
        swAlarm = Switch(this)
        swAlarm.setOnCheckedChangeListener { _, checked ->
            alarmEnabled = checked
            if (!checked) alarmTriggered = false
        }
        row.addView(label, LinearLayout.LayoutParams(0, WRAP, 1f))
        row.addView(swAlarm, LinearLayout.LayoutParams(WRAP, WRAP))
        root.addView(
            row,
            LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(dp(16), dp(8), dp(16), 0) }
        )
    }

    private fun buildHero() {
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(28), dp(16), dp(24))
            background = rounded(CARD)
            isClickable = true
            setOnClickListener {
                unitMode = (unitMode + 1) % 3
                resetSession()
                update()
            }
        }
        tvCurrent = tv("— mA", 56f, GREEN, true).apply { gravity = Gravity.CENTER }
        tvState = tv("Aguardando leitura…", 16f, TEXT).apply { gravity = Gravity.CENTER }
        tvUnitHint = tv("", 11f, MUTED).apply { gravity = Gravity.CENTER }
        hero.addView(tvCurrent, LinearLayout.LayoutParams(MATCH, WRAP))
        hero.addView(tvState, LinearLayout.LayoutParams(MATCH, WRAP))
        hero.addView(
            tvUnitHint,
            LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(10) }
        )
        root.addView(
            hero,
            LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(dp(16), dp(8), dp(16), 0) }
        )
    }

    private fun card(title: String): LinearLayout {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = rounded(CARD)
        }
        c.addView(tv(title.uppercase(), 12f, MUTED, true))
        root.addView(
            c,
            LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(dp(16), dp(12), dp(16), 0) }
        )
        return c
    }

    private fun row(parent: LinearLayout, label: String): TextView {
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, 0)
        }
        val l = tv(label, 14f, MUTED)
        val v = tv("—", 14f, TEXT, true).apply { gravity = Gravity.END }
        r.addView(l, LinearLayout.LayoutParams(0, WRAP, 1.3f))
        r.addView(v, LinearLayout.LayoutParams(0, WRAP, 1f))
        parent.addView(r)
        return v
    }

    // ---------- Leitura ----------

    private fun resetSession() {
        sessionMin = Double.MAX_VALUE
        sessionMax = 0.0
        sessionSum = 0.0
        sessionCount = 0
    }

    private fun update() {
        tickCount++
        if (tickCount % 5 == 0) {
            updateMemoryAndStorage()
            updateDeviceAndNetwork()
            updateWifiDetails()
        }

        val i: Intent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return

        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val pct = if (level >= 0 && scale > 0) level * 100.0 / scale else -1.0
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)

        // Nova sessão quando liga/desliga da tomada
        val key = (if (charging) 1 else 0) * 100 + plugged
        if (key != lastKey) {
            lastKey = key
            resetSession()
        }

        // Corrente
        val raw = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val rawOk = raw != Int.MIN_VALUE
        val ma: Double = if (!rawOk) 0.0 else when (unitMode) {
            1 -> raw / 1000.0
            2 -> raw.toDouble()
            else -> if (abs(raw) >= 20000) raw / 1000.0 else raw.toDouble()
        }
        val maAbs = abs(ma)

        if (rawOk && charging && maAbs > 0) {
            if (maAbs < sessionMin) sessionMin = maAbs
            if (maAbs > sessionMax) sessionMax = maAbs
            sessionSum += maAbs
            sessionCount++
        }

        val voltMv = i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0).let { if (it in 1..99) it * 1000 else it }
        val tempC = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) / 10.0

        // Hero
        if (!rawOk) {
            tvCurrent.text = "indisponível"
            tvCurrent.textSize = 28f
            tvCurrent.setTextColor(MUTED)
            tvState.text = "Este aparelho não informa a corrente"
        } else {
            val shown = if (charging) maAbs else -maAbs
            tvCurrent.text = String.format("%+.0f mA", shown)
            tvCurrent.textSize = 56f
            tvCurrent.setTextColor(if (charging) GREEN else ORANGE)
            tvState.text = when (status) {
                BatteryManager.BATTERY_STATUS_CHARGING -> "Carregando"
                BatteryManager.BATTERY_STATUS_FULL -> "Bateria cheia"
                BatteryManager.BATTERY_STATUS_DISCHARGING -> "Descarregando"
                BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Na tomada, sem carregar"
                else -> "Estado desconhecido"
            }
        }
        tvUnitHint.text = "Toque para trocar a unidade lida: " + when (unitMode) {
            1 -> "µA (fixo)"
            2 -> "mA (fixo)"
            else -> "automático"
        }

        // Carga
        vLevel.text = if (pct >= 0) String.format("%.0f%%", pct) else "—"
        vVoltage.text = if (voltMv > 0) String.format("%.2f V", voltMv / 1000.0) else "—"
        vPower.text = if (rawOk && voltMv > 0) String.format("%.1f W", maAbs / 1000.0 * voltMv / 1000.0) else "—"
        vSource.text = when {
            (plugged and 4) != 0 -> "Sem fio"
            (plugged and 1) != 0 -> "Tomada (AC)"
            (plugged and 2) != 0 -> "USB"
            (plugged and 8) != 0 -> "Dock"
            else -> "Bateria"
        }

        // Capacidade estimada (contador de carga ÷ nível)
        val counterUah = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        var fullMah: Double? = null
        if (counterUah > 0 && counterUah != Long.MIN_VALUE && pct >= 10) {
            val est = counterUah / 1000.0 / (pct / 100.0)
            if (est in 500.0..20000.0) fullMah = est
        }

        vEta.text = if (charging && pct in 0.0..99.0 && fullMah != null && maAbs > 50) {
            val hours = fullMah * (100.0 - pct) / 100.0 / maAbs
            val totalMin = (hours * 60).toInt()
            if (totalMin >= 60) "${totalMin / 60} h ${totalMin % 60} min" else "$totalMin min"
        } else "—"

        // Sessão
        if (sessionCount > 0) {
            vMin.text = String.format("%.0f mA", sessionMin)
            vAvg.text = String.format("%.0f mA", sessionSum / sessionCount)
            vMax.text = String.format("%.0f mA", sessionMax)
        } else {
            vMin.text = "—"
            vAvg.text = "—"
            vMax.text = "—"
        }

        // Saúde
        val health = i.getIntExtra(BatteryManager.EXTRA_HEALTH, 1)
        vHealth.text = when (health) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Boa"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Superaquecida"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Ruim"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Sobretensão"
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "Falha"
            BatteryManager.BATTERY_HEALTH_COLD -> "Fria"
            else -> "Desconhecido"
        }
        vTemp.text = if (tempC > -100) String.format("%.1f °C", tempC) else "—"
        vTemp.setTextColor(if (tempC >= 45) RED else TEXT)
        vTech.text = i.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: "—"

        var cycles = -1
        var soh = -1
        if (Build.VERSION.SDK_INT >= 34) {
            cycles = i.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1)
            // BATTERY_PROPERTY_STATE_OF_HEALTH = 10 (API 35+), usar valor direto para compilar com SDK 34
            try {
                val s = bm.getIntProperty(10)
                if (s in 1..100) soh = s
            } catch (_: Exception) {}
        }
        vCycles.text = if (cycles >= 0) "$cycles" else "não informado"
        vSoh.text = if (soh > 0) "$soh%" else "não informado"

        vFullCap.text = fullMah?.let { String.format("%.0f mAh", it) } ?: "—"
        val design = designCapacityMah
        vDesignCap.text = design?.let { String.format("%.0f mAh", it) } ?: "não informada"
        vHealthPct.text = if (fullMah != null && design != null && design > 0) {
            String.format("%.0f%%", (fullMah / design * 100.0).coerceAtMost(100.0))
        } else "—"

        checkChargeAlarm(charging, pct)
    }

    // ---------- Memória RAM e Armazenamento ----------

    private fun updateMemoryAndStorage() {
        try {
            val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            val totalRam = mi.totalMem
            val availRam = mi.availMem
            val usedRam = totalRam - availRam
            vRamTotal.text = formatBytes(totalRam)
            vRamUsed.text = formatBytes(usedRam)
            vRamFree.text = formatBytes(availRam)
        } catch (_: Exception) {
        }

        try {
            val stat = StatFs(Environment.getExternalStorageDirectory().path)
            val totalSto = stat.totalBytes
            val freeSto = stat.availableBytes
            val usedSto = totalSto - freeSto
            vStoTotal.text = formatBytes(totalSto)
            vStoUsed.text = formatBytes(usedSto)
            vStoFree.text = formatBytes(freeSto)
        } catch (_: Exception) {
        }
    }

    private fun formatBytes(bytes: Long): String {
        val gb = bytes / 1024.0 / 1024.0 / 1024.0
        return String.format("%.1f GB", gb)
    }

    // ---------- Dispositivo e rede ----------

    private fun updateDeviceAndNetwork() {
        try {
            vDevModel.text = "${Build.MANUFACTURER} ${Build.MODEL}"
            vDevAndroid.text = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        } catch (_: Exception) {
        }

        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            vDevConn.text = when {
                caps == null -> "Sem conexão"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Dados móveis"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                else -> "Outra"
            }
        } catch (_: Exception) {
            vDevConn.text = "—"
        }

        try {
            val tm = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            val op = tm.networkOperatorName
            vDevOperator.text = if (!op.isNullOrBlank()) op else "não disponível"
        } catch (_: Exception) {
            vDevOperator.text = "não disponível"
        }
    }

    // ---------- Wi-Fi (banda, canal, sinal, velocidade) ----------

    private fun updateWifiDetails() {
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            val onWifi = caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            if (!onWifi) {
                vWifiBand.text = "Wi-Fi desconectado"
                vWifiChannel.text = "—"
                vWifiSignal.text = "—"
                vWifiSpeed.text = "—"
                vWifiDistance.text = "—"
                vWifiCongestion.text = "—"
                return
            }

            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            @Suppress("DEPRECATION")
            val info = wm.connectionInfo
            @Suppress("DEPRECATION")
            val freq = info.frequency

            vWifiBand.text = frequencyToBand(freq)
            val ch = frequencyToChannel(freq)
            vWifiChannel.text = if (ch > 0) "$ch" else "não informado"

            @Suppress("DEPRECATION")
            val rssi = info.rssi
            vWifiSignal.text = if (rssi != 0 && rssi > -127) {
                "$rssi dBm (${rssiQuality(rssi)})"
            } else "não informado"

            @Suppress("DEPRECATION")
            val linkSpeed = info.linkSpeed
            vWifiSpeed.text = if (linkSpeed > 0) "$linkSpeed Mbps" else "não informada"

            vWifiDistance.text = if (rssi != 0 && rssi > -127 && freq > 0) {
                String.format("~%.1f m (estimativa)", estimateDistanceMeters(rssi, freq))
            } else "—"

            updateChannelCongestion(wm, freq, ch)
        } catch (_: Exception) {
            vWifiBand.text = "—"
            vWifiChannel.text = "—"
            vWifiSignal.text = "—"
            vWifiSpeed.text = "—"
            vWifiDistance.text = "—"
            vWifiCongestion.text = "—"
        }
    }

    // Fórmula de perda de percurso no espaço livre (FSPL) — estimativa grosseira,
    // não considera paredes/obstáculos, serve só de referência aproximada.
    private fun estimateDistanceMeters(rssiDbm: Int, freqMhz: Int): Double {
        val exponent = (27.55 - (20 * log10(freqMhz.toDouble())) + abs(rssiDbm)) / 20.0
        return 10.0.pow(exponent)
    }

    private fun updateChannelCongestion(wm: WifiManager, ownFreq: Int, ownChannel: Int) {
        if (!hasLocationPermission) {
            vWifiCongestion.text = "requer permissão de localização"
            return
        }
        try {
            wifiScanTick++
            if (wifiScanTick % 12 == 1) {
                @Suppress("DEPRECATION")
                wm.startScan()
            }
            @Suppress("DEPRECATION")
            val results = wm.scanResults
            if (results.isNullOrEmpty()) {
                vWifiCongestion.text = "aguardando varredura…"
                return
            }
            var sameChannelOthers = 0
            var totalVisible = 0
            for (r in results) {
                totalVisible++
                val rCh = frequencyToChannel(r.frequency)
                if (rCh == ownChannel && r.frequency == ownFreq) {
                    // provável próprio AP ou mesh; não conta como conflito
                    continue
                }
                if (rCh == ownChannel) sameChannelOthers++
            }
            vWifiCongestion.text = when {
                totalVisible == 0 -> "nenhuma rede visível"
                sameChannelOthers == 0 -> "canal livre ($totalVisible redes por perto)"
                sameChannelOthers <= 2 -> "$sameChannelOthers rede(s) no mesmo canal (leve)"
                else -> "$sameChannelOthers redes no mesmo canal (congestionado)"
            }
        } catch (e: SecurityException) {
            vWifiCongestion.text = "requer permissão de localização"
        } catch (_: Exception) {
            vWifiCongestion.text = "não disponível"
        }
    }

    private fun frequencyToBand(freqMhz: Int): String = when {
        freqMhz in 2400..2500 -> "2.4 GHz"
        freqMhz in 4900..5900 -> "5 GHz"
        freqMhz in 5925..7125 -> "6 GHz"
        else -> "desconhecida"
    }

    private fun frequencyToChannel(freqMhz: Int): Int = when {
        freqMhz == 2484 -> 14
        freqMhz in 2412..2472 -> (freqMhz - 2412) / 5 + 1
        freqMhz in 5170..5825 -> (freqMhz - 5000) / 5
        freqMhz in 5925..7125 -> (freqMhz - 5950) / 5 + 1
        else -> -1
    }

    private fun rssiQuality(rssi: Int): String = when {
        rssi >= -50 -> "excelente"
        rssi >= -60 -> "boa"
        rssi >= -70 -> "razoável"
        else -> "fraca"
    }

    // ---------- Alarme de carga ----------

    private fun checkChargeAlarm(charging: Boolean, pct: Double) {
        if (!charging || pct < 80) {
            alarmTriggered = false
            return
        }
        if (alarmEnabled && !alarmTriggered) {
            alarmTriggered = true
            triggerAlarm()
        }
    }

    private fun triggerAlarm() {
        try {
            val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            vibrator.vibrate(VibrationEffect.createOneShot(600, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Exception) {
        }
        try {
            val uri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_NOTIFICATION)
            RingtoneManager.getRingtone(this, uri)?.play()
        } catch (_: Exception) {
        }
    }

    // Capacidade de fábrica via PowerProfile (API interna; pode ser bloqueada)
    private fun readDesignCapacity(): Double? {
        return try {
            val cls = Class.forName("com.android.internal.os.PowerProfile")
            val obj = cls.getConstructor(Context::class.java).newInstance(this)
            val v = cls.getMethod("getBatteryCapacity").invoke(obj) as Double
            if (v > 0) v else null
        } catch (e: Throwable) {
            null
        }
    }
}
