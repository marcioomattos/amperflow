package br.marcio.amperflow

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.wifi.WifiManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

class SignalWalkActivity : Activity() {

    private companion object {
        val BG = Color.parseColor("#0F1115")
        val CARD = Color.parseColor("#1A1D24")
        val TRACK = Color.parseColor("#2A2E38")
        val TEXT = Color.parseColor("#F2F4F8")
        val MUTED = Color.parseColor("#8B93A1")
        val GREEN = Color.parseColor("#34D399")
        val ORANGE = Color.parseColor("#FB923C")
        val RED = Color.parseColor("#F87171")
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        const val STEP_METERS = 2
        const val MIN_RSSI = -90
        const val MAX_RSSI = -30
        const val AUTO_INTERVAL_MS = 2000L
    }

    private lateinit var root: LinearLayout
    private lateinit var listContainer: LinearLayout
    private lateinit var tvLive: TextView
    private lateinit var swAuto: Switch
    private val points = mutableListOf<Pair<Int, Int>>() // (distânciaEstimadaMetros, rssiDbm)

    private var autoMode = false
    private var lastLoggedDistance: Int? = null
    private val autoHandler = Handler(Looper.getMainLooper())
    private val autoTicker = object : Runnable {
        override fun run() {
            autoCheck()
            autoHandler.postDelayed(this, AUTO_INTERVAL_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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

        root.addView(
            tv("Sinal por distância", 22f, TEXT, true),
            LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(dp(20), dp(8), dp(20), dp(4)) }
        )
        root.addView(
            tv(
                "A distância usa a estimativa já calculada a partir do sinal (RSSI), " +
                    "não é uma medição exata — sirva como referência.",
                13f, MUTED
            ),
            LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(dp(20), 0, dp(20), dp(10)) }
        )

        tvLive = tv("Agora: —", 16f, TEXT, true)
        root.addView(tvLive, LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(dp(20), 0, dp(20), dp(10)) })

        val autoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(10))
            background = rounded(CARD)
        }
        autoRow.addView(
            tv("Marcação automática (a cada $STEP_METERS m de variação)", 13f, TEXT),
            LinearLayout.LayoutParams(0, WRAP, 1f)
        )
        swAuto = Switch(this)
        swAuto.setOnCheckedChangeListener { _, checked -> setAutoMode(checked) }
        autoRow.addView(swAuto)
        root.addView(
            autoRow,
            LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(dp(20), 0, dp(20), dp(10)) }
        )

        val buttonsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val btnMark = Button(this).apply {
            text = "Marcar ponto agora"
            setOnClickListener { markPoint(manual = true) }
        }
        val btnReset = Button(this).apply {
            text = "Reiniciar"
            setOnClickListener { resetPoints() }
        }
        buttonsRow.addView(btnMark, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = dp(8) })
        buttonsRow.addView(btnReset, LinearLayout.LayoutParams(WRAP, WRAP))
        root.addView(
            buttonsRow,
            LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(dp(20), 0, dp(20), dp(8)) }
        )

        val btnShare = Button(this).apply {
            text = "Compartilhar medição"
            setOnClickListener { shareReport() }
        }
        root.addView(
            btnShare,
            LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(dp(20), 0, dp(20), dp(12)) }
        )

        listContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(listContainer, LinearLayout.LayoutParams(MATCH, WRAP))

        renderList()
        updateLive()
    }

    override fun onResume() {
        super.onResume()
        // Mantém a leitura "Agora" atualizada mesmo fora do modo automático
        autoHandler.post(liveTicker)
    }

    override fun onPause() {
        super.onPause()
        autoHandler.removeCallbacks(liveTicker)
        autoHandler.removeCallbacks(autoTicker)
    }

    private val liveTicker = object : Runnable {
        override fun run() {
            updateLive()
            autoHandler.postDelayed(this, AUTO_INTERVAL_MS)
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun tv(s: String, size: Float, color: Int, bold: Boolean = false): TextView {
        val t = TextView(this)
        t.text = s
        t.textSize = size
        t.setTextColor(color)
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        return t
    }

    private fun rounded(color: Int, radiusDp: Int = 14): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(color)
        g.cornerRadius = dp(radiusDp).toFloat()
        return g
    }

    // Fórmula de perda de percurso no espaço livre (FSPL) — mesma usada no card
    // Wi-Fi da tela principal: estimativa aproximada, não é medição real.
    private fun estimateDistanceMeters(rssiDbm: Int, freqMhz: Int): Double {
        val exponent = (27.55 - (20 * log10(freqMhz.toDouble())) + abs(rssiDbm)) / 20.0
        return 10.0.pow(exponent)
    }

    private fun currentReading(): Pair<Int, Int>? {
        return try {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            @Suppress("DEPRECATION") val info = wm.connectionInfo
            @Suppress("DEPRECATION") val rssi = info.rssi
            @Suppress("DEPRECATION") val freq = info.frequency
            if (rssi != 0 && rssi > -127 && freq > 0) rssi to freq else null
        } catch (_: Exception) {
            null
        }
    }

    private fun updateLive() {
        val reading = currentReading()
        if (reading == null) {
            tvLive.text = "Agora: sem leitura de sinal Wi-Fi"
            return
        }
        val (rssi, freq) = reading
        val dist = estimateDistanceMeters(rssi, freq)
        tvLive.text = String.format("Agora: ~%.0f m • %d dBm", dist, rssi)
    }

    private fun setAutoMode(enabled: Boolean) {
        autoMode = enabled
        autoHandler.removeCallbacks(autoTicker)
        if (enabled) {
            lastLoggedDistance = null
            autoHandler.post(autoTicker)
        }
    }

    private fun autoCheck() {
        val reading = currentReading() ?: return
        val (rssi, freq) = reading
        val dist = estimateDistanceMeters(rssi, freq).roundToInt()
        if (lastLoggedDistance == null || abs(dist - lastLoggedDistance!!) >= STEP_METERS) {
            points.add(dist to rssi)
            lastLoggedDistance = dist
            renderList()
        }
    }

    private fun markPoint(manual: Boolean) {
        val reading = currentReading()
        if (reading == null) {
            if (manual) Toast.makeText(this, "Sem leitura de sinal Wi-Fi no momento", Toast.LENGTH_SHORT).show()
            return
        }
        val (rssi, freq) = reading
        val dist = estimateDistanceMeters(rssi, freq).roundToInt()
        points.add(dist to rssi)
        lastLoggedDistance = dist
        renderList()
    }

    private fun resetPoints() {
        points.clear()
        lastLoggedDistance = null
        renderList()
    }

    private fun qualityColor(rssi: Int): Int = when {
        rssi >= -60 -> GREEN
        rssi >= -75 -> ORANGE
        else -> RED
    }

    private fun renderList() {
        listContainer.removeAllViews()
        if (points.isEmpty()) {
            listContainer.addView(
                tv("Nenhum ponto medido ainda.", 14f, MUTED),
                LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(dp(20), dp(8), dp(20), 0) }
            )
            return
        }
        for ((distance, rssi) in points) {
            val pct = (((rssi - MIN_RSSI).toDouble() / (MAX_RSSI - MIN_RSSI)) * 100.0)
                .coerceIn(0.0, 100.0)
            val color = qualityColor(rssi)

            val cardView = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(12), dp(16), dp(12))
                background = rounded(CARD)
            }
            val headerRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            headerRow.addView(
                tv("~$distance m", 15f, TEXT, true),
                LinearLayout.LayoutParams(0, WRAP, 1f)
            )
            headerRow.addView(tv("$rssi dBm", 15f, color, true))
            cardView.addView(headerRow)

            val track = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                background = rounded(TRACK, 8)
            }
            val fillWidth = dp(2) * pct.toInt().coerceAtLeast(1)
            val fill = LinearLayout(this).apply { background = rounded(color, 8) }
            track.addView(fill, LinearLayout.LayoutParams(fillWidth.coerceAtLeast(dp(4)), dp(10)))
            cardView.addView(
                track,
                LinearLayout.LayoutParams(MATCH, dp(10)).apply { topMargin = dp(8) }
            )

            listContainer.addView(
                cardView,
                LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(dp(20), dp(6), dp(20), 0) }
            )
        }
    }

    private fun shareReport() {
        if (points.isEmpty()) {
            Toast.makeText(this, "Nenhum ponto medido ainda", Toast.LENGTH_SHORT).show()
            return
        }
        val sb = StringBuilder("Medição de sinal Wi-Fi por distância estimada (Meu Celular)\n\n")
        for ((distance, rssi) in points) {
            sb.append("~$distance m: $rssi dBm\n")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        try {
            startActivity(Intent.createChooser(intent, "Compartilhar medição"))
        } catch (_: Exception) {
        }
    }
}
