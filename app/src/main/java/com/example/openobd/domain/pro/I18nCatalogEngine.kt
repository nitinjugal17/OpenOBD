package com.example.openobd.domain.pro

import android.graphics.Typeface
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import java.util.Locale
import androidx.core.text.HtmlCompat

data class PoEntry(
    val msgId: String,
    val msgStr: String,
    val comment: String = "",
    val fuzzy: Boolean = false,
)

data class LanguageCatalog(
    val code: String,
    val nativeName: String,
    val englishName: String,
    val isRtl: Boolean = false,
    val entries: Map<String, PoEntry> = emptyMap(),
) {
    fun tr(key: String, vararg args: Any): String {
        val raw = entries[key]?.msgStr?.takeIf { it.isNotBlank() } ?: key
        return if (args.isEmpty()) raw else runCatching { String.format(Locale.US, raw, *args) }.getOrDefault(raw)
    }

    fun completionPct(totalKeys: Int): Int {
        if (totalKeys <= 0) return 100
        val filled = entries.values.count { it.msgStr.isNotBlank() && !it.fuzzy }
        return ((filled * 100.0) / totalKeys).toInt().coerceIn(0, 100)
    }
}

/**
 * Real gettext/polib-style `.po` parser + 15 built-in language catalogs + safe HTML-aware
 * AnnotatedString renderer for Compose.
 */
object I18nCatalogEngine {

    /**
     * Parses a standard gettext `.po` file content into a map of msgid -> PoEntry.
     * Handles multiline quoted strings, `#` translator comments, and `#, fuzzy` flags.
     */
    fun parsePoCatalog(poContent: String): Map<String, PoEntry> {
        val map = linkedMapOf<String, PoEntry>()
        var currentComment = StringBuilder()
        var isFuzzy = false
        var currentId: String? = null
        var currentStr: String? = null
        var mode: String? = null // "id" | "str"

        fun flush() {
            val id = currentId
            val str = currentStr
            if (!id.isNullOrEmpty() && str != null) {
                map[id] = PoEntry(
                    msgId = id,
                    msgStr = str,
                    comment = currentComment.toString().trim(),
                    fuzzy = isFuzzy,
                )
            }
            currentId = null
            currentStr = null
            currentComment = StringBuilder()
            isFuzzy = false
            mode = null
        }

        fun unescape(quoted: String): String {
            val inner = quoted.trim().removeSurrounding("\"")
            return inner
                .replace("\\n", "\n")
                .replace("\\\"", "\"")
                .replace("\\\\", "\\")
                .replace("\\t", "\t")
        }

        for (rawLine in poContent.lines()) {
            val line = rawLine.trim()
            when {
                line.isEmpty() -> flush()
                line.startsWith("#,") -> {
                    if (line.contains("fuzzy", ignoreCase = true)) isFuzzy = true
                }
                line.startsWith("#") -> currentComment.appendLine(line.removePrefix("#").trim())
                line.startsWith("msgid ") -> {
                    if (currentId != null && currentStr != null) flush()
                    currentId = unescape(line.removePrefix("msgid ").trim())
                    mode = "id"
                }
                line.startsWith("msgstr ") -> {
                    currentStr = unescape(line.removePrefix("msgstr ").trim())
                    mode = "str"
                }
                line.startsWith("\"") -> {
                    val piece = unescape(line)
                    if (mode == "id" && currentId != null) currentId += piece
                    else if (mode == "str" && currentStr != null) currentStr += piece
                }
            }
        }
        flush()
        return map
    }

    /** Exports a catalog map back to standard gettext `.po` format. */
    fun exportPoCatalog(catalog: LanguageCatalog): String = buildString {
        appendLine("# OpenOBD AI gettext catalog (${catalog.englishName})")
        appendLine("msgid \"\"")
        appendLine("msgstr \"Language: ${catalog.code}\\nContent-Type: text/plain; charset=UTF-8\\n\"")
        appendLine()
        catalog.entries.values.forEach { e ->
            if (e.comment.isNotBlank()) appendLine("# ${e.comment}")
            if (e.fuzzy) appendLine("#, fuzzy")
            appendLine("msgid \"${e.msgId.replace("\"", "\\\"")}\"")
            appendLine("msgstr \"${e.msgStr.replace("\"", "\\\"")}\"")
            appendLine()
        }
    }

    /**
     * Safely converts HTML-tagged translation strings (`<b>`, `<i>`, `<u>`, `<br>`, `<font color="...">`)
     * into a Compose AnnotatedString without WebView or script execution.
     */
    fun htmlToAnnotatedString(html: String): AnnotatedString {
        val spanned: Spanned = HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_COMPACT)
        return buildAnnotatedString {
            append(spanned.toString())
            spanned.getSpans(0, spanned.length, Any::class.java).forEach { span ->
                val start = spanned.getSpanStart(span)
                val end = spanned.getSpanEnd(span)
                when (span) {
                    is StyleSpan -> when (span.style) {
                        Typeface.BOLD -> addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, end)
                        Typeface.ITALIC -> addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, end)
                        Typeface.BOLD_ITALIC -> addStyle(
                            SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic),
                            start,
                            end,
                        )
                    }
                    is UnderlineSpan -> addStyle(SpanStyle(textDecoration = TextDecoration.Underline), start, end)
                    is ForegroundColorSpan -> addStyle(SpanStyle(color = Color(span.foregroundColor)), start, end)
                }
            }
        }
    }

    private fun po(vararg pairs: Pair<String, String>): Map<String, PoEntry> =
        pairs.associate { (k, v) -> k to PoEntry(k, v) }

    val SUPPORTED_KEYS = listOf(
        "suite_title",
        "tab_screens",
        "tab_networks",
        "tab_database",
        "tab_automation",
        "tab_i18n",
        "status_ready_html",
        "btn_scan_ecu",
        "btn_clear_dtc",
        "btn_start_capture",
        "btn_import_zip",
        "btn_run_script",
        "html_safety_note",
    )

    val builtInCatalogs: List<LanguageCatalog> = listOf(
        LanguageCatalog("en", "English", "English", entries = po(
            "suite_title" to "PRO ENGINEERING SUITE",
            "tab_screens" to "Screens",
            "tab_networks" to "Networks",
            "tab_database" to "Database",
            "tab_automation" to "Automation",
            "tab_i18n" to "Language",
            "status_ready_html" to "<b>System Ready</b> — Live <i>CAN / UDS / KWP2000</i> engine active",
            "btn_scan_ecu" to "Auto-Scan ECUs",
            "btn_clear_dtc" to "Clear DTCs",
            "btn_start_capture" to "Start CAN Capture",
            "btn_import_zip" to "Import ecu.zip / XML",
            "btn_run_script" to "Run Script",
            "html_safety_note" to "<b>Safety:</b> Always park securely before sending <font color=\"#FF5252\">write/routine</font> commands.",
        )),
        LanguageCatalog("es", "Español", "Spanish", entries = po(
            "suite_title" to "SUITE DE INGENIERÍA PRO",
            "tab_screens" to "Pantallas",
            "tab_networks" to "Redes",
            "tab_database" to "Base Datos",
            "tab_automation" to "Automatización",
            "tab_i18n" to "Idioma",
            "status_ready_html" to "<b>Sistema Listo</b> — Motor <i>CAN / UDS / KWP2000</i> activo",
            "btn_scan_ecu" to "Auto-Escanear ECUs",
            "btn_clear_dtc" to "Borrar DTCs",
            "btn_start_capture" to "Capturar CAN",
            "btn_import_zip" to "Importar ecu.zip / XML",
            "btn_run_script" to "Ejecutar Script",
            "html_safety_note" to "<b>Seguridad:</b> Estacione antes de enviar comandos de <font color=\"#FF5252\">escritura</font>.",
        )),
        LanguageCatalog("fr", "Français", "French", entries = po(
            "suite_title" to "SUITE D'INGÉNIERIE PRO",
            "tab_screens" to "Écrans",
            "tab_networks" to "Réseaux",
            "tab_database" to "Base ECU",
            "tab_automation" to "Scripts",
            "tab_i18n" to "Langue",
            "status_ready_html" to "<b>Système Prêt</b> — Moteur <i>CAN / UDS / KWP2000</i> actif",
            "btn_scan_ecu" to "Scan Auto ECU",
            "btn_clear_dtc" to "Effacer DTC",
            "btn_start_capture" to "Capture CAN",
            "btn_import_zip" to "Importer ecu.zip / XML",
            "btn_run_script" to "Exécuter",
            "html_safety_note" to "<b>Sécurité :</b> Stationnez avant tout envoi de <font color=\"#FF5252\">routine/écriture</font>.",
        )),
        LanguageCatalog("de", "Deutsch", "German", entries = po(
            "suite_title" to "PRO-DIAGNOSE-SUITE",
            "tab_screens" to "Ansichten",
            "tab_networks" to "Netzwerke",
            "tab_database" to "Datenbank",
            "tab_automation" to "Automatik",
            "tab_i18n" to "Sprache",
            "status_ready_html" to "<b>System Bereit</b> — <i>CAN / UDS / KWP2000</i> aktiv",
            "btn_scan_ecu" to "ECU Auto-Scan",
            "btn_clear_dtc" to "DTC löschen",
            "btn_start_capture" to "CAN-Mitschnitt",
            "btn_import_zip" to "ecu.zip / XML laden",
            "btn_run_script" to "Skript starten",
            "html_safety_note" to "<b>Sicherheit:</b> Vor <font color=\"#FF5252\">Schreibbefehlen</font> sicher parken.",
        )),
        LanguageCatalog("it", "Italiano", "Italian", entries = po(
            "suite_title" to "SUITE INGEGNERIA PRO",
            "tab_screens" to "Schermate",
            "tab_networks" to "Reti",
            "tab_database" to "Database",
            "tab_automation" to "Automazione",
            "tab_i18n" to "Lingua",
            "status_ready_html" to "<b>Sistema Pronto</b> — Motore <i>CAN / UDS / KWP2000</i> attivo",
            "btn_scan_ecu" to "Scansione ECU",
            "btn_clear_dtc" to "Cancella DTC",
            "btn_start_capture" to "Cattura CAN",
            "btn_import_zip" to "Importa ecu.zip / XML",
            "btn_run_script" to "Esegui Script",
            "html_safety_note" to "<b>Sicurezza:</b> Parcheggiare prima di comandi di <font color=\"#FF5252\">scrittura</font>.",
        )),
        LanguageCatalog("pt", "Português", "Portuguese", entries = po(
            "suite_title" to "SUITE ENGENHARIA PRO",
            "tab_screens" to "Telas",
            "tab_networks" to "Redes",
            "tab_database" to "Banco ECU",
            "tab_automation" to "Automação",
            "tab_i18n" to "Idioma",
            "status_ready_html" to "<b>Sistema Pronto</b> — Motor <i>CAN / UDS / KWP2000</i> ativo",
            "btn_scan_ecu" to "Auto-Scan ECUs",
            "btn_clear_dtc" to "Limpar DTCs",
            "btn_start_capture" to "Capturar CAN",
            "btn_import_zip" to "Importar ecu.zip / XML",
            "btn_run_script" to "Executar Script",
            "html_safety_note" to "<b>Segurança:</b> Estacione antes de comandos de <font color=\"#FF5252\">gravação</font>.",
        )),
        LanguageCatalog("ru", "Русский", "Russian", entries = po(
            "suite_title" to "ПРО-ИНЖЕНЕРНЫЙ КОМПЛЕКС",
            "tab_screens" to "Экраны",
            "tab_networks" to "Сети",
            "tab_database" to "База ECU",
            "tab_automation" to "Скрипты",
            "tab_i18n" to "Язык",
            "status_ready_html" to "<b>Система готова</b> — Модуль <i>CAN / UDS / KWP2000</i> активен",
            "btn_scan_ecu" to "Авто-скан ЭБУ",
            "btn_clear_dtc" to "Сбросить DTC",
            "btn_start_capture" to "Захват CAN",
            "btn_import_zip" to "Импорт ecu.zip / XML",
            "btn_run_script" to "Запустить скрипт",
            "html_safety_note" to "<b>Безопасность:</b> Остановитесь перед <font color=\"#FF5252\">командами записи</font>.",
        )),
        LanguageCatalog("pl", "Polski", "Polish", entries = po(
            "suite_title" to "PAKIET INŻYNIERYJNY PRO",
            "tab_screens" to "Ekrany",
            "tab_networks" to "Sieci",
            "tab_database" to "Baza ECU",
            "tab_automation" to "Automatyka",
            "tab_i18n" to "Język",
            "status_ready_html" to "<b>System Gotowy</b> — Silnik <i>CAN / UDS / KWP2000</i> aktywny",
            "btn_scan_ecu" to "Auto-skan ECU",
            "btn_clear_dtc" to "Usuń DTC",
            "btn_start_capture" to "Przechwytuj CAN",
            "btn_import_zip" to "Importuj ecu.zip / XML",
            "btn_run_script" to "Uruchom skrypt",
            "html_safety_note" to "<b>Bezpieczeństwo:</b> Zaparkuj przed poleceniami <font color=\"#FF5252\">zapisu</font>.",
        )),
        LanguageCatalog("ro", "Română", "Romanian", entries = po(
            "suite_title" to "SUITĂ INGINERIE PRO",
            "tab_screens" to "Ecrane",
            "tab_networks" to "Rețele",
            "tab_database" to "Bază ECU",
            "tab_automation" to "Automatizare",
            "tab_i18n" to "Limbă",
            "status_ready_html" to "<b>Sistem Pregătit</b> — Motor <i>CAN / UDS / KWP2000</i> activ",
            "btn_scan_ecu" to "Auto-Scan ECU",
            "btn_clear_dtc" to "Șterge DTC",
            "btn_start_capture" to "Captură CAN",
            "btn_import_zip" to "Import ecu.zip / XML",
            "btn_run_script" to "Rulează Script",
            "html_safety_note" to "<b>Siguranță:</b> Parcați înainte de comenzi de <font color=\"#FF5252\">scriere</font>.",
        )),
        LanguageCatalog("tr", "Türkçe", "Turkish", entries = po(
            "suite_title" to "PRO MÜHENDİSLİK PAKETİ",
            "tab_screens" to "Ekranlar",
            "tab_networks" to "Ağlar",
            "tab_database" to "Veritabanı",
            "tab_automation" to "Otomasyon",
            "tab_i18n" to "Dil",
            "status_ready_html" to "<b>Sistem Hazır</b> — <i>CAN / UDS / KWP2000</i> motoru etkin",
            "btn_scan_ecu" to "Otomatik ECU Tara",
            "btn_clear_dtc" to "DTC Sil",
            "btn_start_capture" to "CAN Yakala",
            "btn_import_zip" to "ecu.zip / XML İçe Aktar",
            "btn_run_script" to "Betiği Çalıştır",
            "html_safety_note" to "<b>Güvenlik:</b> <font color=\"#FF5252\">Yazma</font> komutlarından önce aracı park edin.",
        )),
        LanguageCatalog("ar", "العربية", "Arabic", isRtl = true, entries = po(
            "suite_title" to "مجموعة الهندسة الاحترافية",
            "tab_screens" to "الشاشات",
            "tab_networks" to "الشبكات",
            "tab_database" to "قاعدة البيانات",
            "tab_automation" to "الأتمتة",
            "tab_i18n" to "اللغة",
            "status_ready_html" to "<b>النظام جاهز</b> — محرك <i>CAN / UDS / KWP2000</i> نشط",
            "btn_scan_ecu" to "فحص تلقائي للوحدات",
            "btn_clear_dtc" to "مسح الأعطال",
            "btn_start_capture" to "التقاط CAN",
            "btn_import_zip" to "استيراد ecu.zip / XML",
            "btn_run_script" to "تشغيل السكربت",
            "html_safety_note" to "<b>الأمان:</b> أوقف السيارة قبل أوامر <font color=\"#FF5252\">الكتابة</font>.",
        )),
        LanguageCatalog("hi", "हिन्दी", "Hindi", entries = po(
            "suite_title" to "प्रो इंजीनियरिंग सूट",
            "tab_screens" to "स्क्रीन",
            "tab_networks" to "नेटवर्क",
            "tab_database" to "डेटाबेस",
            "tab_automation" to "ऑटोमेशन",
            "tab_i18n" to "भाषा",
            "status_ready_html" to "<b>सिस्टम तैयार</b> — <i>CAN / UDS / KWP2000</i> इंजन सक्रिय",
            "btn_scan_ecu" to "ऑटो ECU स्कैन",
            "btn_clear_dtc" to "DTC हटाएँ",
            "btn_start_capture" to "CAN कैप्चर शुरू",
            "btn_import_zip" to "ecu.zip / XML लाएँ",
            "btn_run_script" to "स्क्रिप्ट चलाएँ",
            "html_safety_note" to "<b>सुरक्षा:</b> <font color=\"#FF5252\">राइट कमांड</font> से पहले वाहन सुरक्षित पार्क करें।",
        )),
        LanguageCatalog("zh", "中文", "Chinese", entries = po(
            "suite_title" to "专业工程诊断套件",
            "tab_screens" to "自定义界面",
            "tab_networks" to "网络抓包",
            "tab_database" to "数据库",
            "tab_automation" to "自动化",
            "tab_i18n" to "语言",
            "status_ready_html" to "<b>系统就绪</b> — <i>CAN / UDS / KWP2000</i> 引擎运行中",
            "btn_scan_ecu" to "自动扫描 ECU",
            "btn_clear_dtc" to "清除故障码",
            "btn_start_capture" to "开始 CAN 抓包",
            "btn_import_zip" to "导入 ecu.zip / XML",
            "btn_run_script" to "运行脚本",
            "html_safety_note" to "<b>安全提示：</b>发送<font color=\"#FF5252\">写入/例程</font>指令前请安全驻车。",
        )),
        LanguageCatalog("ja", "日本語", "Japanese", entries = po(
            "suite_title" to "プロ診断エンジニアリング",
            "tab_screens" to "画面設計",
            "tab_networks" to "通信解析",
            "tab_database" to "DB管理",
            "tab_automation" to "自動化",
            "tab_i18n" to "言語",
            "status_ready_html" to "<b>準備完了</b> — <i>CAN / UDS / KWP2000</i> エンジン有効",
            "btn_scan_ecu" to "ECU 自動スキャン",
            "btn_clear_dtc" to "DTC 消去",
            "btn_start_capture" to "CAN キャプチャ",
            "btn_import_zip" to "ecu.zip / XML 読込",
            "btn_run_script" to "スクリプト実行",
            "html_safety_note" to "<b>安全:</b> <font color=\"#FF5252\">書込コマンド</font>実行前に停車してください。",
        )),
        LanguageCatalog("ko", "한국어", "Korean", entries = po(
            "suite_title" to "프로 엔지니어링 스위트",
            "tab_screens" to "커스텀 화면",
            "tab_networks" to "네트워크",
            "tab_database" to "데이터베이스",
            "tab_automation" to "자동화",
            "tab_i18n" to "언어",
            "status_ready_html" to "<b>시스템 준비 완료</b> — <i>CAN / UDS / KWP2000</i> 활성",
            "btn_scan_ecu" to "ECU 자동 스캔",
            "btn_clear_dtc" to "DTC 삭제",
            "btn_start_capture" to "CAN 캡처 시작",
            "btn_import_zip" to "ecu.zip / XML 가져오기",
            "btn_run_script" to "스크립트 실행",
            "html_safety_note" to "<b>안전:</b> <font color=\"#FF5252\">쓰기 명령</font> 전 차량을 안전하게 주차하세요.",
        )),
    )

    fun byCode(code: String): LanguageCatalog =
        builtInCatalogs.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: builtInCatalogs.first()
}
