package br.marcio.amperflow

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.wifi.WifiManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class NetworksActivity : Activity() {

    private companion object {
        val BG = Color.parseColor("#0F1115")
        val CARD = Color.parseColor("#1A1D24")
        val CARD_OWN = Color.parseColor("#1F2A22")
        val TEXT = Color.parseColor("#F2F4F8")
        val MUTED = Color.parseColor("#8B93A1")
        val GREEN = Color.parseColor("#34D399")
        val ORANGE = Color.parseColor("#FB923C")
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }

    private lateinit var root: LinearLayout
    private lateinit var listContainer: LinearLayout
    private val handler = Handler(Looper.getMainLooper())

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
            tv("Redes próximas", 22f, TEXT, true),
            LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(dp(20), dp(8), dp(20), dp(4)) }
        )
        root.addView(
            tv(
                "Redes destacadas em laranja estão no mesmo canal da sua e podem causar interferência.",
                13f, MUTED
            ),
            LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(dp(20), 0, dp(20), dp(12)) }
        )

        val btnRefresh = Button(this).apply {
            text = "Atualizar"
            setOnClickListener { refresh() }
        }
        root.addView(
            btnRefresh,
            LinearLayout.LayoutParams(WRAP, WRAP).apply { setMargins(dp(20), 0, dp(20), dp(12)) }
        )

        listContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(listContainer, LinearLayout.LayoutParams(MATCH, WRAP))

        refresh()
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

    private fun rounded(color: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(color)
        g.cornerRadius = dp(14).toFloat()
        return g
    }

    private fun showMessage(msg: String) {
        listContainer.removeAllViews()
        listContainer.addView(
            tv(msg, 14f, MUTED),
            LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(dp(20), dp(8), dp(20), 0) }
        )
    }

    private fun refresh() {
        val hasPerm = checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            showMessage("É necessário conceder a permissão de localização ao AmperFlow para ver redes vizinhas.")
            return
        }

        showMessage("Carregando…")
        try {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            @Suppress("DEPRECATION")
            wm.startScan()
            handler.postDelayed({ renderResults(wm) }, 1200)
        } catch (_: Exception) {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            renderResults(wm)
        }
    }

    private fun renderResults(wm: WifiManager) {
        try {
            @Suppress("DEPRECATION") val own = wm.connectionInfo
            @Suppress("DEPRECATION") val ownFreq = own.frequency
            @Suppress("DEPRECATION") val ownSsidRaw = own.ssid
            val ownSsid = ownSsidRaw?.trim('"')
            val ownChannel = frequencyToChannel(ownFreq)

            @Suppress("DEPRECATION")
            val results = wm.scanResults
            if (results.isNullOrEmpty()) {
                showMessage("Nenhuma rede encontrada.")
                return
            }

            listContainer.removeAllViews()
            val sorted = results.sortedByDescending {
                @Suppress("DEPRECATION")
                it.level
            }
            for (r in sorted) {
                @Suppress("DEPRECATION") val ssid = r.SSID
                @Suppress("DEPRECATION") val level = r.level
                val ch = frequencyToChannel(r.frequency)
                val band = frequencyToBand(r.frequency)
                val isOwn = ownSsid != null && ownSsid.isNotBlank() && ssid == ownSsid
                val interferes = !isOwn && ch > 0 && ch == ownChannel
                val ssidLabel = if (ssid.isNullOrBlank()) "(rede oculta)" else ssid

                val cardView = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(16), dp(12), dp(16), dp(12))
                    background = rounded(if (isOwn) CARD_OWN else CARD)
                }
                val nameColor = when {
                    isOwn -> GREEN
                    interferes -> ORANGE
                    else -> TEXT
                }
                val suffix = when {
                    isOwn -> "  (sua rede)"
                    interferes -> "  ⚠ mesmo canal"
                    else -> ""
                }
                cardView.addView(tv("$ssidLabel$suffix", 15f, nameColor, true))
                cardView.addView(
                    tv("Canal $ch • $band • $level dBm", 13f, MUTED).apply {
                        setPadding(0, dp(4), 0, 0)
                    }
                )
                listContainer.addView(
                    cardView,
                    LinearLayout.LayoutParams(MATCH, WRAP).apply { setMargins(dp(20), dp(6), dp(20), 0) }
                )
            }
        } catch (e: SecurityException) {
            showMessage("Permissão de localização necessária para listar as redes.")
        } catch (_: Exception) {
            showMessage("Não foi possível carregar as redes agora.")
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
}
