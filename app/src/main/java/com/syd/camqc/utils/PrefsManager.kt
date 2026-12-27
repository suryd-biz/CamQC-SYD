package com.syd.camqc.utils

import android.content.Context

enum class WatermarkPosition(val key: String, val label: String) {
    BOTTOM_LEFT("bottom_left", "Kiri Bawah"),
    BOTTOM_RIGHT("bottom_right", "Kanan Bawah"),
    TOP_LEFT("top_left", "Kiri Atas"),
    TOP_RIGHT("top_right", "Kanan Atas");

    companion object {
        fun fromKey(key: String?): WatermarkPosition =
            entries.find { it.key == key } ?: BOTTOM_LEFT
    }
}

enum class WatermarkLogoSource(val key: String, val label: String) {
    KOP_SURAT("kop_surat", "Sesuai Kop Surat"),
    MANUAL("manual", "Logo Manual");

    companion object {
        fun fromKey(key: String?): WatermarkLogoSource =
            entries.find { it.key == key } ?: KOP_SURAT
    }
}

object PrefsManager {
    private const val PREF_NAME = "camqc_prefs"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun isDarkMode(context: Context): Boolean = prefs(context).getBoolean("dark_mode", false)
    fun setDarkMode(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("dark_mode", enabled).apply()
    }

    fun getShowGps(context: Context): Boolean = prefs(context).getBoolean("wm_show_gps", true)
    fun setShowGps(context: Context, show: Boolean) {
        prefs(context).edit().putBoolean("wm_show_gps", show).apply()
    }

    fun getShowProject(context: Context): Boolean = prefs(context).getBoolean("wm_show_project", true)
    fun setShowProject(context: Context, show: Boolean) {
        prefs(context).edit().putBoolean("wm_show_project", show).apply()
    }

    fun getWatermarkPosition(context: Context): WatermarkPosition =
        WatermarkPosition.fromKey(prefs(context).getString("wm_position", WatermarkPosition.BOTTOM_LEFT.key))

    fun setWatermarkPosition(context: Context, pos: WatermarkPosition) {
        prefs(context).edit().putString("wm_position", pos.key).apply()
    }

    // Watermark Logo Settings (Manual / Kop Surat, Position, Margin)
    fun getShowWatermarkLogo(context: Context): Boolean = prefs(context).getBoolean("wm_show_logo", true)
    fun setShowWatermarkLogo(context: Context, show: Boolean) {
        prefs(context).edit().putBoolean("wm_show_logo", show).apply()
    }

    fun getWatermarkLogoSource(context: Context): WatermarkLogoSource =
        WatermarkLogoSource.fromKey(prefs(context).getString("wm_logo_source", WatermarkLogoSource.KOP_SURAT.key))

    fun setWatermarkLogoSource(context: Context, source: WatermarkLogoSource) {
        prefs(context).edit().putString("wm_logo_source", source.key).apply()
    }

    fun getLogoManualPath(context: Context): String? = prefs(context).getString("logo_manual_path", null)
    fun setLogoManualPath(context: Context, path: String?) {
        prefs(context).edit().putString("logo_manual_path", path).apply()
    }

    fun getWatermarkLogoPosition(context: Context): WatermarkPosition =
        WatermarkPosition.fromKey(prefs(context).getString("wm_logo_position", WatermarkPosition.TOP_RIGHT.key))

    fun setWatermarkLogoPosition(context: Context, pos: WatermarkPosition) {
        prefs(context).edit().putString("wm_logo_position", pos.key).apply()
    }

    fun getWatermarkLogoMarginPct(context: Context): Float =
        prefs(context).getFloat("wm_logo_margin_pct", 2.5f).coerceIn(1f, 12f)

    fun setWatermarkLogoMarginPct(context: Context, pct: Float) {
        prefs(context).edit().putFloat("wm_logo_margin_pct", pct.coerceIn(1f, 12f)).apply()
    }

    // 3 Logos for Kop Surat: Owner (Left), Konsultan MK (Center), Kontraktor (Right)
    fun getLogoOwnerPath(context: Context): String? = prefs(context).getString("logo_left_path", null)
    fun setLogoOwnerPath(context: Context, path: String?) {
        prefs(context).edit().putString("logo_left_path", path).apply()
    }

    fun getLogoConsultantPath(context: Context): String? = prefs(context).getString("logo_center_path", null)
    fun setLogoConsultantPath(context: Context, path: String?) {
        prefs(context).edit().putString("logo_center_path", path).apply()
    }

    fun getLogoContractorPath(context: Context): String? = prefs(context).getString("logo_right_path", null)
    fun setLogoContractorPath(context: Context, path: String?) {
        prefs(context).edit().putString("logo_right_path", path).apply()
    }

    // Report Optional Settings
    fun getIncludeSignature(context: Context): Boolean = prefs(context).getBoolean("report_include_signature", false)
    fun setIncludeSignature(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("report_include_signature", enabled).apply()
    }

    fun getIncludeFooterWatermark(context: Context): Boolean = prefs(context).getBoolean("report_include_footer_wm", false)
    fun setIncludeFooterWatermark(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("report_include_footer_wm", enabled).apply()
    }

    fun getCustomFooterText(context: Context): String =
        prefs(context).getString("report_custom_footer_text", "Dicetak otomatis via CamQC") ?: "Dicetak otomatis via CamQC"

    fun setCustomFooterText(context: Context, text: String) {
        prefs(context).edit().putString("report_custom_footer_text", text).apply()
    }

    fun getQcName(context: Context): String =
        prefs(context).getString("qc_name", "Quality Control") ?: "Quality Control"

    fun setQcName(context: Context, name: String) {
        prefs(context).edit().putString("qc_name", name).apply()
    }

    fun getMkName(context: Context): String =
        prefs(context).getString("mk_name", "Konsultan Pengawas / MK") ?: "Konsultan Pengawas / MK"

    fun setMkName(context: Context, name: String) {
        prefs(context).edit().putString("mk_name", name).apply()
    }
}
