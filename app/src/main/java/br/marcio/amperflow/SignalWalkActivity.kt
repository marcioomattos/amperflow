package br.marcio.amperflow

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.wifi.WifiManager
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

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
    }

    private lateinit var root: LinearLayout
    private lateinit var listContainer: LinearLayout
    private val points = mutableListOf<Pair<Int, Int>>() // (distânciaMetros, rssiDbm)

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
                "Ande $STEP_METERS metros e toque em \"Marcar ponto\" a cada parada, " +
                    "conectado à mesma rede Wi-Fi.",
                13f, MUTED
            ),
            LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(dp(20), 0, dp(20), dp(12)) }
        )

        val buttonsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val btnMark = Button(this).apply {
            text = "Marcar ponto (+$STEP_METERS m)"
            setOnClickListener { markPoint() }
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

    private fun currentRssi(): Int? {
        return try {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            @Suppress("DEPRECATION") val info = wm.connectionInfo
            @Suppress("DEPRECATION") val rssi = info.rssi
            if (rssi != 0 && rssi > -127) rssi else null
        } catch (_: Exception) {
            null
        }
    }

    private fun markPoint() {
        val rssi = currentRssi()
        if (rssi == null) {
            Toast.makeText(this, "Sem leitura de sinal Wi-Fi no momento", Toast.LENGTH_SHORT).show()
            return
        }
        val distance = (points.size + 1) * STEP_METERS
        points.add(distance to rssi)
        renderList()
    }

    private fun resetPoints() {
        points.clear()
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
                tv("$distance m", 15f, TEXT, true),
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
        val sb = StringBuilder("Medição de sinal Wi-Fi por distância (AmperFlow)\n\n")
        for ((distance, rssi) in points) {
            sb.append("$distance m: $rssi dBm\n")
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
