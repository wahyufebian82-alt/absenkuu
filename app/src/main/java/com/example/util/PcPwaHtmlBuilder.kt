package com.example.util

import java.nio.charset.StandardCharsets

data class PcPreConfig(
    val ownerUid: String = "",
    val serverCode: String = "",
    val schoolName: String = "AbsenKu Server PC",
    val adminEmail: String = "",
    val apiKey: String = "",
    val hostedWebUrl: String = PcPwaHtmlBuilder.DEFAULT_HOSTED_PWA_URL,
    val initialSnapshotJson: String = ""
)

object PcPwaHtmlBuilder {
    const val FIREBASE_PROJECT_ID = "gen-lang-client-0331698379"
    const val FIREBASE_AUTH_DOMAIN = "gen-lang-client-0331698379.firebaseapp.com"
    const val FIREBASE_WEB_API_KEY = "AIzaSyACQr-jLG2KIXlpzQ52YP22Kcxie8Pmh9I"
    const val FIREBASE_APP_ID = "1:20239921479:android:b3982c69301b40436b5c62"
    const val FIRESTORE_DATABASE_ID = "ai-studio-android-smartatt-04d9dee9-73b9-4e05-adf6-ba634c2a3e5d"
    const val DEFAULT_HOSTED_PWA_URL = "https://gen-lang-client-0331698379.web.app"

    fun normalizeHostedBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isBlank()) return DEFAULT_HOSTED_PWA_URL
        val withScheme = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return withScheme.trimEnd('/')
    }

    fun buildOnlinePwaConfigUrl(
        baseUrl: String = DEFAULT_HOSTED_PWA_URL,
        preConfig: PcPreConfig = PcPreConfig()
    ): String {
        val cleanBase = normalizeHostedBaseUrl(baseUrl.ifBlank { preConfig.hostedWebUrl })
        val cleanSchool = preConfig.schoolName.trim().ifBlank { "AbsenKu Server PC" }
        val cfg = buildString {
            append('{')
            append("\"ownerUid\":").append(jsonString(preConfig.ownerUid.trim())).append(',')
            append("\"serverCode\":").append(jsonString(preConfig.serverCode.trim().uppercase())).append(',')
            append("\"schoolName\":").append(jsonString(cleanSchool)).append(',')
            append("\"adminEmail\":").append(jsonString(preConfig.adminEmail.trim())).append(',')
            append("\"apiKey\":").append(jsonString(preConfig.apiKey.trim())).append(',')
            append("\"hostedWebUrl\":").append(jsonString(cleanBase))
            append('}')
        }
        val b64 = encodeBase64Url(cfg.toByteArray(StandardCharsets.UTF_8))
        return "$cleanBase/#cfg=$b64"
    }

    fun buildPreConfigJson(preConfig: PcPreConfig, includeSnapshot: Boolean = true): String {
        val cleanHosted = normalizeHostedBaseUrl(preConfig.hostedWebUrl)
        val cleanSchool = preConfig.schoolName.trim().ifBlank { "AbsenKu Server PC" }
        val snapTrimmed = preConfig.initialSnapshotJson.trim()
        val hasValidSnap = includeSnapshot && snapTrimmed.startsWith("{") && snapTrimmed.endsWith("}")
        return buildString {
            append('{')
            append("\"ownerUid\":").append(jsonString(preConfig.ownerUid.trim())).append(',')
            append("\"serverCode\":").append(jsonString(preConfig.serverCode.trim().uppercase())).append(',')
            append("\"schoolName\":").append(jsonString(cleanSchool)).append(',')
            append("\"adminEmail\":").append(jsonString(preConfig.adminEmail.trim())).append(',')
            append("\"apiKey\":").append(jsonString(preConfig.apiKey.trim())).append(',')
            append("\"hostedWebUrl\":").append(jsonString(cleanHosted)).append(',')
            append("\"firebase\":{")
            append("\"apiKey\":").append(jsonString(FIREBASE_WEB_API_KEY)).append(',')
            append("\"authDomain\":").append(jsonString(FIREBASE_AUTH_DOMAIN)).append(',')
            append("\"projectId\":").append(jsonString(FIREBASE_PROJECT_ID)).append(',')
            append("\"appId\":").append(jsonString(FIREBASE_APP_ID)).append(',')
            append("\"databaseId\":").append(jsonString(FIRESTORE_DATABASE_ID))
            append('}')
            if (hasValidSnap) {
                val safeSnap = snapTrimmed.replace("</", "<\\/")
                append(",\"initialSnapshot\":").append(safeSnap)
            }
            append('}')
        }
    }

    fun buildPreConfigJs(preConfig: PcPreConfig = PcPreConfig()): String {
        val jsonText = buildPreConfigJson(preConfig, includeSnapshot = true)
            .replace("</script>", "<\\/script>", ignoreCase = true)
        return "window.__ABSENKU_PRECONFIG__ = $jsonText;\n"
    }

    private fun jsonString(raw: String): String {
        val sb = StringBuilder(raw.length + 2)
        sb.append('"')
        for (ch in raw) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '<' -> sb.append("\\u003C")
                '>' -> sb.append("\\u003E")
                else -> if (ch.code < 0x20) {
                    sb.append(String.format("\\u%04x", ch.code))
                } else {
                    sb.append(ch)
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }

    fun buildPcDashboardHtml(preConfig: PcPreConfig = PcPreConfig()): String {
        val inlineCfgJson = buildPreConfigJson(preConfig, includeSnapshot = true)
            .replace("</script>", "<\\/script>", ignoreCase = true)
        return """<!DOCTYPE html>
<html lang="id">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="theme-color" content="#006d5b">
<link rel="manifest" href="/manifest.webmanifest">
<link rel="icon" type="image/svg+xml" href="/icon.svg">
<title>AbsenKu Server PC</title>
<script>window.__ABSENKU_PRECONFIG__ = $inlineCfgJson;</script>
<script src="/absenku-config.js" onerror="window.__cfgLoadedFromFile=false"></script>
<style>
  :root {
    --brand:#006d5b; --brand-dark:#004d40; --brand-soft:#eaf4f0; --accent:#059669;
    --bg:#f8faf9; --surface:#ffffff; --border:#e2ece8; --text:#0f172a; --muted:#52606d;
    --shadow:0 1px 4px rgba(15,23,42,0.04), 0 4px 14px -8px rgba(0,77,64,0.08);
  }
  * { box-sizing:border-box; }
  body { font-family:'Inter', system-ui, -apple-system, 'Segoe UI', Roboto, sans-serif; background:var(--bg); color:var(--text); margin:0; padding:18px 16px 36px; line-height:1.45; }
  .wrap { max-width:1180px; margin:0 auto; }
  .top { background:linear-gradient(135deg,#005f4f 0%,#004438 100%); color:#fff; padding:18px 22px; border-radius:18px; display:flex; flex-wrap:wrap; justify-content:space-between; align-items:center; gap:14px; margin-bottom:14px; box-shadow:0 8px 24px -14px rgba(0,77,64,0.38); }
  .top h1 { margin:0; font-size:20px; font-weight:800; letter-spacing:-0.01em; }
  .top p { margin:3px 0 0; font-size:12.5px; color:rgba(255,255,255,0.86); }
  .hero-connect { display:grid; grid-template-columns:1fr auto; gap:14px; margin-bottom:14px; align-items:stretch; }
  @media (max-width:780px){ .hero-connect { grid-template-columns:1fr; } }
  .connect-stack { display:flex; flex-direction:column; gap:12px; min-width:0; }
  .cloud-bar { background:var(--surface); border:1px solid var(--border); border-radius:16px; padding:14px 18px; display:flex; flex-wrap:wrap; justify-content:space-between; align-items:center; gap:12px; box-shadow:var(--shadow); }
  .endpoint-bar { background:linear-gradient(135deg,#f4fbf8 0%,#ffffff 100%); border:1px solid #cceae0; border-radius:16px; padding:14px 18px; display:flex; flex-direction:column; justify-content:space-between; gap:10px; box-shadow:var(--shadow); flex:1; }
  .qr-card { background:var(--surface); border:1px solid var(--border); border-radius:16px; padding:14px; text-align:center; display:flex; flex-direction:column; align-items:center; justify-content:center; gap:8px; min-width:220px; box-shadow:var(--shadow); }
  .qr-box { width:172px; height:172px; display:flex; align-items:center; justify-content:center; cursor:pointer; background:#fff; border-radius:10px; padding:4px; border:1px solid #eef5f2; }
  .qr-box svg { width:164px; height:164px; display:block; }
  .qr-tabs { display:flex; gap:6px; width:100%; justify-content:center; }
  .qr-tab { flex:1; border:1px solid #cbd5e1; background:#f8fafc; color:#334155; border-radius:8px; padding:5px 8px; font-size:11px; font-weight:700; cursor:pointer; transition:all .12s ease; }
  .qr-tab.active { background:var(--brand); color:#fff; border-color:var(--brand); }
  .modal-bg { position:fixed; inset:0; background:rgba(15,23,42,0.62); backdrop-filter:blur(3px); display:none; align-items:center; justify-content:center; z-index:99; padding:16px; }
  .modal-card { background:#fff; border-radius:20px; padding:22px; max-width:410px; width:100%; text-align:center; box-shadow:0 20px 50px rgba(15,23,42,0.28); }
  .modal-card svg { width:280px; height:280px; display:block; margin:12px auto; }
  .pill { background:rgba(255,255,255,0.18); border:1px solid rgba(255,255,255,0.25); padding:5px 12px; border-radius:99px; font-size:12px; font-weight:700; }
  .badge { display:inline-flex; align-items:center; gap:5px; padding:4px 10px; border-radius:99px; font-size:11px; font-weight:700; background:#dcfce7; color:#166534; }
  .badge-warn { background:#fef3c7; color:#92400e; }
  .badge-err { background:#ffe4e6; color:#be123c; }
  .badge-info { background:#dbeafe; color:#1d4ed8; }
  .grid { display:grid; grid-template-columns:repeat(auto-fit,minmax(170px,1fr)); gap:12px; margin-bottom:14px; }
  .card { background:var(--surface); border:1px solid var(--border); border-radius:16px; padding:16px 18px; box-shadow:var(--shadow); }
  .kpi-card { cursor:pointer; position:relative; overflow:hidden; transition:transform .14s ease, box-shadow .14s ease, border-color .14s ease; padding-top:16px; }
  .kpi-card::before { content:''; position:absolute; top:0; left:0; right:0; height:3px; background:#006d5b; opacity:0.85; }
  .kpi-card.kpi-h::before { background:#059669; }
  .kpi-card.kpi-t::before { background:#d97706; }
  .kpi-card.kpi-si::before { background:#2563eb; }
  .kpi-card.kpi-a::before { background:#e11d48; }
  .kpi-card:hover { transform:translateY(-1px); box-shadow:0 8px 18px -10px rgba(0,109,91,0.18); }
  .kpi-card.active { border-color:var(--brand); box-shadow:0 0 0 2px rgba(0,109,91,0.18); background:#fafdfb; }
  .kpi-label { font-size:12px; font-weight:600; color:var(--muted); }
  .num { font-size:27px; font-weight:800; margin-top:4px; font-variant-numeric:tabular-nums; letter-spacing:-0.02em; }
  .btn { border:none; border-radius:10px; padding:8px 14px; font-weight:600; cursor:pointer; background:var(--brand); color:#fff; font-size:13px; text-decoration:none; display:inline-flex; align-items:center; justify-content:center; gap:6px; transition:background .12s ease, transform .08s ease; }
  .btn:hover { background:#005a4b; }
  .btn:active { transform:translateY(1px); }
  .btn-outline { background:#fff; color:var(--brand-dark); border:1px solid #c5ddd4; }
  .btn-outline:hover { background:#f2fbf8; border-color:var(--brand); }
  .btn-soft { background:var(--brand-soft); color:var(--brand-dark); }
  .btn-soft:hover { background:#d4ebe4; }
  .btn-xs { padding:5px 9px; font-size:11px; border-radius:7px; background:#e6f0ec; color:#004d40; }
  .btn-xs:hover { background:#d0e5dd; }
  .btn-d { background:#fee2e2; color:#b91c1c; }
  .btn-d:hover { background:#fecaca; }
  .studio-card { background:var(--surface); border:1px solid var(--border); border-radius:16px; padding:16px 18px; margin-bottom:14px; box-shadow:var(--shadow); }
  .studio-head { display:flex; flex-wrap:wrap; justify-content:space-between; align-items:center; gap:10px; padding-bottom:12px; margin-bottom:14px; border-bottom:1px solid #edf2f0; }
  .studio-tabs { display:flex; flex-wrap:wrap; gap:6px; }
  .studio-tab { border:1px solid #d5e2dd; background:#f8faf9; color:#334155; padding:8px 14px; border-radius:10px; font-size:13px; font-weight:700; cursor:pointer; transition:all .12s ease; }
  .studio-tab.active { background:var(--brand); color:#fff; border-color:var(--brand); box-shadow:0 3px 10px -3px rgba(0,109,91,0.4); }
  .submode-bar { display:inline-flex; gap:4px; background:#f1f5f9; padding:4px; border-radius:10px; border:1px solid #dbe4ea; margin-bottom:14px; }
  .submode-btn { border:none; background:transparent; color:#475569; padding:6px 13px; border-radius:7px; font-size:12px; font-weight:700; cursor:pointer; }
  .submode-btn.active { background:#fff; color:var(--brand-dark); box-shadow:0 1px 4px rgba(15,23,42,0.1); }
  .form-grid { display:grid; grid-template-columns:repeat(auto-fit,minmax(200px,1fr)); gap:12px; align-items:end; }
  .field { display:flex; flex-direction:column; gap:5px; }
  .field label { font-size:11.5px; font-weight:700; color:#475569; text-transform:uppercase; letter-spacing:0.03em; }
  .excel-drop { border:2px dashed #9ad5c3; background:#f6fcfa; border-radius:14px; padding:14px 16px; display:flex; flex-wrap:wrap; align-items:center; justify-content:space-between; gap:10px; margin-bottom:12px; }
  .excel-paste { width:100%; min-height:92px; padding:10px 12px; border:1px solid #cbd5e1; border-radius:10px; font-family:ui-monospace, Consolas, monospace; font-size:12px; resize:vertical; background:#fff; }
  .excel-preview-wrap { margin-top:12px; border:1px solid #dce7e3; border-radius:12px; overflow:hidden; background:#fff; }
  .excel-preview-head { background:#f0fdfa; padding:10px 14px; display:flex; flex-wrap:wrap; justify-content:space-between; align-items:center; gap:8px; border-bottom:1px solid #dce7e3; }
  .toolbar { display:flex; flex-wrap:wrap; gap:10px; align-items:center; justify-content:space-between; margin-bottom:12px; }
  .toolbar-group { display:flex; flex-wrap:wrap; gap:8px; align-items:center; }
  .bulk-class-bar { background:#f4fbf8; border:1px solid #cfe7de; border-radius:12px; padding:10px 14px; display:flex; flex-wrap:wrap; align-items:center; justify-content:space-between; gap:10px; margin-bottom:12px; }
  .danger-zone { margin-top:14px; border:1px solid #fecdd3; background:#fff5f6; border-radius:14px; padding:12px 16px; display:flex; flex-wrap:wrap; align-items:center; justify-content:space-between; gap:10px; }
  .qr-print-sheet { background:#fff; border-radius:20px; padding:20px; max-width:940px; width:100%; max-height:88vh; overflow-y:auto; text-align:left; box-shadow:0 20px 50px rgba(15,23,42,0.28); }
  .qr-id-grid { display:grid; grid-template-columns:repeat(auto-fill, minmax(235px, 1fr)); gap:12px; margin-top:12px; }
  .qr-id-card { border:1px dashed #94a3b8; border-radius:14px; overflow:hidden; background:#fff; display:flex; flex-direction:column; break-inside:avoid; page-break-inside:avoid; }
  .qr-id-top { background:linear-gradient(135deg,#005f4f 0%,#004438 100%); color:#fff; padding:9px 12px; display:flex; justify-content:space-between; align-items:center; gap:6px; border-bottom:3px solid #10b981; }
  .qr-id-body { padding:12px; display:flex; flex-direction:column; align-items:center; gap:7px; text-align:center; }
  .qr-id-svg { width:136px; height:136px; padding:5px; border:1px solid #d5e6df; border-radius:10px; background:#fff; display:flex; align-items:center; justify-content:center; }
  .qr-id-svg svg { width:124px; height:124px; display:block; margin:0; }
  .qr-id-cls { display:inline-block; background:#e8f4f0; color:#005a4b; font-size:10.5px; font-weight:700; padding:2px 9px; border-radius:99px; }
  .qr-id-name { font-size:13.5px; font-weight:800; color:#0f172a; line-height:1.28; white-space:normal; word-break:break-word; overflow-wrap:anywhere; max-width:100%; }
  .qr-id-meta { font-size:10.5px; color:#475569; line-height:1.4; width:100%; border-top:1px solid #eef2f6; padding-top:6px; }
  .qr-id-code { font-family:ui-monospace, Consolas, monospace; font-size:10px; font-weight:700; color:#004d40; background:#f3faf7; border-radius:6px; padding:3px 8px; }
  @media print {
    body { background:#fff !important; padding:0 !important; }
    body > *:not(#qrPrintModal) { display:none !important; }
    #qrPrintModal { position:static !important; display:block !important; background:#fff !important; padding:0 !important; }
    #qrPrintModal .qr-print-controls { display:none !important; }
    .qr-print-sheet { box-shadow:none !important; max-width:none !important; max-height:none !important; padding:0 !important; border-radius:0 !important; }
    .qr-id-grid { grid-template-columns:repeat(2, 1fr) !important; gap:10px !important; }
  }
  .mode-tabs { display:inline-flex; gap:4px; background:#f1f5f9; padding:4px; border-radius:12px; border:1px solid #d7e2df; }
  .mode-tab { border:none; background:transparent; color:#475569; padding:7px 14px; border-radius:9px; font-size:13px; font-weight:700; cursor:pointer; transition:all .12s ease; }
  .mode-tab.active { background:var(--brand); color:#fff; box-shadow:0 2px 6px rgba(0,109,91,0.24); }
  .sub-tabs { display:inline-flex; gap:6px; flex-wrap:wrap; }
  .sub-tab { border:1px solid #cbd5e1; background:#fff; color:#334155; padding:6px 12px; border-radius:99px; font-size:12px; font-weight:700; cursor:pointer; }
  .sub-tab.active { background:#e6f0ec; color:#004d40; border-color:var(--brand); }
  .period-banner { background:linear-gradient(135deg,#ecfdf5,#f0fdfa); border:1px solid #a7f3d0; border-radius:12px; padding:10px 14px; margin-bottom:12px; display:flex; flex-wrap:wrap; justify-content:space-between; align-items:center; gap:8px; font-size:13px; color:#064e3b; }
  .hol-banner { background:#fef3c7; border:1px solid #fcd34d; color:#92400e; padding:10px 14px; border-radius:10px; font-size:13px; font-weight:600; margin-bottom:12px; display:none; }
  .st-pill { display:inline-block; padding:3px 10px; border-radius:99px; font-size:11px; font-weight:700; }
  .st-HADIR { background:#dcfce7; color:#166534; }
  .st-TERLAMBAT { background:#fef3c7; color:#92400e; }
  .st-SAKIT, .st-IZIN { background:#dbeafe; color:#1d4ed8; }
  .st-ALFA { background:#ffe4e6; color:#be123c; }
  .st-LIBUR { background:#f1f5f9; color:#475569; }
  .mx-cell { display:inline-block; min-width:26px; text-align:center; padding:2px 5px; border-radius:6px; font-size:11px; font-weight:700; }
  .mx-H { background:#dcfce7; color:#166534; }
  .mx-T { background:#fef3c7; color:#92400E; }
  .mx-S, .mx-I { background:#dbeafe; color:#1d4ed8; }
  .mx-A { background:#ffe4e6; color:#be123c; }
  .mx-L { background:#f1f5f9; color:#475569; }
  .mx-N { background:#f8fafc; color:#94a3b8; }
  table { width:100%; border-collapse:collapse; background:#fff; border-radius:14px; overflow:hidden; border:1px solid #e2ece8; }
  th, td { text-align:left; padding:10px 12px; border-bottom:1px solid #f1f5f9; font-size:13px; vertical-align:middle; }
  th { background:#eff6f3; color:#004d40; font-weight:700; font-size:12px; letter-spacing:0.02em; }
  tbody tr:hover { background:#f8fcfb; }
  tr.clickable-row { cursor:pointer; }
  tr.clickable-row:hover { background:#ecfdf5; }
  input, select { padding:8px 11px; border:1px solid #cbd5e1; border-radius:9px; font-size:13px; background:#fff; color:var(--text); transition:border-color .12s ease, box-shadow .12s ease; }
  input:focus, select:focus, textarea:focus { outline:none; border-color:var(--brand); box-shadow:0 0 0 3px rgba(0,109,91,0.12); }
  code { background:#fff; border:1px solid #cbd5e1; padding:5px 10px; border-radius:8px; font-size:12px; word-break:break-all; display:inline-block; color:#0f172a; }
  .two { display:grid; grid-template-columns:repeat(auto-fit,minmax(330px,1fr)); gap:16px; margin-bottom:16px; }
  .scroll-tbl { max-height:280px; overflow-y:auto; border-radius:12px; }
  .toast { position:fixed; bottom:22px; right:22px; background:#004d40; color:#fff; padding:12px 18px; border-radius:12px; display:none; font-weight:600; z-index:100; max-width:460px; box-shadow:0 12px 28px rgba(0,0,0,0.22); }
  .av-thumb { width:34px; height:34px; border-radius:50%; object-fit:cover; border:1.5px solid #9ad5c3; flex-shrink:0; background:#e8f3f0; }
  .av-ph { width:34px; height:34px; border-radius:50%; background:#e6f0ec; color:#004d40; font-weight:800; font-size:13px; display:inline-flex; align-items:center; justify-content:center; flex-shrink:0; }
  .cam-stage { position:relative; width:100%; max-width:640px; min-height:270px; background:#0f172a; border-radius:16px; overflow:hidden; display:flex; align-items:center; justify-content:center; margin:0 auto; border:1px solid #1e293b; }
  .cam-stage img { width:100%; max-height:380px; object-fit:contain; display:none; }
  .cam-stage canvas { position:absolute; inset:0; width:100%; height:100%; pointer-events:none; }
  .verdict-box { margin-top:12px; padding:12px 16px; border-radius:12px; border:1px solid #dce7e3; background:#f8fbfa; display:flex; align-items:center; justify-content:space-between; gap:10px; flex-wrap:wrap; }
</style>
</head>
<body>
<div class="wrap">
  <div class="top">
    <div style="display:flex;align-items:center;gap:14px;">
      <img src="/icon.svg" alt="Logo" style="width:46px;height:46px;border-radius:13px;background:#f4f6f8;border:2px solid rgba(255,255,255,0.4);flex-shrink:0;" onerror="this.style.display='none'">
      <div>
        <h1 id="schoolTitle">AbsenKu Server PC</h1>
        <p id="syncMeta">Menyiapkan koneksi sekolah...</p>
      </div>
    </div>
    <div style="display:flex;gap:8px;align-items:center;flex-wrap:wrap;">
      <span class="pill" id="queuePill">Mode: Siap</span>
      <button class="btn" id="installAppBtn" style="background:#a7f3d0;color:#064e3b;" onclick="installDesktopApp()">Install App PC</button>
      <button class="btn" id="btnExportExcel" style="background:#fff;color:#004d40;" onclick="exportExcelFile()">Download Excel (.xls)</button>
      <button class="btn" id="btnExportCsv" style="background:rgba(255,255,255,0.18);color:#fff;border:1px solid rgba(255,255,255,0.28);" onclick="exportCsvFile()">CSV</button>
    </div>
  </div>

  <div class="hero-connect">
    <div class="connect-stack">
      <div class="cloud-bar">
        <div style="flex:1;min-width:220px;">
          <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;margin-bottom:4px;">
            <span class="badge" id="cloudBadge">Pre-Configured</span>
            <b style="font-size:13px;" id="schoolCodeText">Kode Sekolah: -</b>
          </div>
          <div style="font-size:12px;color:#475569;" id="cloudStatusText">Konfigurasi sekolah siap otomatis di PC ini.</div>
        </div>
        <div style="display:flex;gap:8px;flex-wrap:wrap;align-items:center;">
          <button class="btn" id="btnGoogleLogin" onclick="signInGoogleCloud()">Masuk Google Admin</button>
          <button class="btn btn-outline" id="btnOpenCloudUrl" style="display:none;" onclick="openAuthorizedCloudPwa()">Login Web Resmi (HTTPS)</button>
          <button class="btn btn-outline" id="btnSwitchAccount" style="display:none;" onclick="switchGoogleAccount()">Ganti Akun</button>
          <button class="btn btn-outline" id="btnGoogleLogout" style="display:none;" onclick="signOutGoogleCloud()">Keluar</button>
          <button class="btn btn-outline" onclick="copyAutoConfigUrl()">Salin Link PC</button>
        </div>
      </div>

      <div class="endpoint-bar">
        <div>
          <div style="display:flex;flex-wrap:wrap;justify-content:space-between;align-items:center;gap:8px;margin-bottom:4px;">
            <span style="font-size:13px;color:#065f46;font-weight:700;">Koneksi HP &amp; Server PC</span>
            <span style="font-size:11px;color:#047857;font-weight:600;">Scan QR untuk Pairing</span>
          </div>
          <div style="font-size:11px;color:#065f46;font-weight:700;margin-bottom:4px;" id="epModeHint">Kode / Endpoint Aktif:</div>
          <code id="endpointUrl">-</code>
        </div>
        <div style="display:flex;gap:8px;flex-wrap:wrap;">
          <button class="btn btn-soft" onclick="copyEndpoint()">Salin Endpoint</button>
          <button class="btn btn-outline" onclick="openQrModal()">Perbesar QR</button>
        </div>
      </div>
    </div>

    <div class="qr-card">
      <div id="pairingQr" class="qr-box" onclick="openQrModal()" title="Klik untuk memperbesar QR"></div>
      <div class="qr-tabs">
        <button type="button" id="tabQrAuto" class="qr-tab active" onclick="setQrMode('AUTO')">QR Otomatis</button>
        <button type="button" id="tabQrSchool" class="qr-tab" onclick="setQrMode('SCHOOL')">QR Sekolah</button>
      </div>
      <div style="font-size:11px;font-weight:700;color:#065f46;" id="qrPcLabel">Scan dari HP</div>
    </div>
  </div>

  <div class="grid">
    <div class="card kpi-card" id="kpiAll" onclick="setStatusFilter('')"><div class="kpi-label" id="lblKpiTotal">Total Siswa</div><div class="num" id="kTotal">0</div></div>
    <div class="card kpi-card kpi-h" id="kpiHadir" onclick="toggleStatusFilter('HADIR')"><div class="kpi-label" id="lblKpiHadir" style="color:#059669;">Hadir</div><div class="num" style="color:#059669;" id="kHadir">0</div></div>
    <div class="card kpi-card kpi-t" id="kpiTelat" onclick="toggleStatusFilter('TERLAMBAT')"><div class="kpi-label" id="lblKpiTelat" style="color:#d97706;">Terlambat</div><div class="num" style="color:#d97706;" id="kTelat">0</div></div>
    <div class="card kpi-card kpi-si" id="kpiSI" onclick="toggleStatusFilter('SAKIT_IZIN')"><div class="kpi-label" id="lblKpiSI" style="color:#2563eb;">Sakit/Izin</div><div class="num" style="color:#2563eb;" id="kSI">0</div></div>
    <div class="card kpi-card kpi-a" id="kpiAlfa" onclick="toggleStatusFilter('ALFA')"><div class="kpi-label" id="lblKpiAlfa" style="color:#e11d48;">Alfa</div><div class="num" style="color:#e11d48;" id="kAlfa">0</div></div>
  </div>

  <div class="studio-card">
    <div class="studio-head">
      <div>
        <h3 style="margin:0;font-size:15px;color:#0f172a;">Menu Kontrol Server PC</h3>
        <div style="font-size:12px;color:#52606d;">Kelola absensi, pantau Live Face ID HP, input foto wajah siswa, dan impor data Excel.</div>
      </div>
      <div class="studio-tabs" role="tablist">
        <button type="button" id="tabWorkScan" class="studio-tab active" onclick="setWorkspaceTab('SCAN')">Scan &amp; Libur</button>
        <button type="button" id="tabWorkLiveFace" class="studio-tab" onclick="setWorkspaceTab('LIVE_FACE')">Live Face ID</button>
        <button type="button" id="tabWorkStudents" class="studio-tab" onclick="setWorkspaceTab('STUDENTS')">Siswa &amp; Face ID</button>
        <button type="button" id="tabWorkSettings" class="studio-tab" onclick="setWorkspaceTab('SETTINGS')">Pengaturan</button>
      </div>
    </div>

    <div id="workPaneScan">
      <div class="two" style="margin-bottom:0;">
        <div style="background:#f8fbfa;border:1px solid #e2ece8;border-radius:14px;padding:14px;">
          <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;flex-wrap:wrap;margin-bottom:8px;">
            <div style="font-size:13px;font-weight:700;color:#004d40;">Scan USB QR (HC-P10, dsb) &amp; RFID dari PC</div>
            <span class="badge" id="pcUsbScannerBadge" style="background:#d1fae5;color:#065f46;">USB HID Auto Siap</span>
          </div>
          <div id="pcUsbDetectedInfo" style="font-size:11.5px;color:#334155;background:#eef6f3;border:1px solid #d1e7dd;border-radius:9px;padding:6px 10px;margin-bottom:9px;display:flex;justify-content:space-between;align-items:center;gap:8px;flex-wrap:wrap;">
            <span id="pcUsbDetectedText">Mendeteksi USB QR (HC-P10) / HID / COM di PC...</span>
            <button type="button" class="btn btn-xs btn-outline" onclick="this.blur();fetchHostUsbDevices(true)">Cek Device USB</button>
          </div>
          <form onsubmit="submitScan(event)" style="display:flex;gap:8px;flex-wrap:wrap;">
            <input id="scanCode" placeholder="Scan QR HC-P10 / Tap RFID / NIS / ABSENKU:..." required style="flex:1;min-width:170px;">
            <select id="scanMethod" onchange="this.blur()"><option value="AUTO" selected>Auto (QR / RFID)</option><option value="QR">QR Scanner</option><option value="RFID">RFID Reader</option></select>
            <select id="scanSession" onchange="this.blur()"><option value="MORNING">Masuk Pagi</option><option value="AFTER_BREAK">Setelah Istirahat</option></select>
            <button class="btn" type="submit">Kirim</button>
          </form>
          <div style="display:flex;flex-wrap:wrap;gap:8px;align-items:center;justify-content:space-between;margin-top:9px;padding-top:9px;border-top:1px dashed #cfe2dc;">
            <label style="display:inline-flex;align-items:center;gap:5px;font-size:11.5px;font-weight:600;color:#334155;cursor:pointer;">
              <input type="checkbox" id="chkUsbGlobalCapture" checked onchange="this.blur();toggleUsbGlobalCapture()">
              Auto-Tangkap USB HID (HC-P10) tanpa klik kolom
            </label>
            <div style="display:flex;gap:6px;align-items:center;flex-wrap:wrap;">
              <button type="button" class="btn btn-xs btn-outline" id="btnUsbHidConnect" onclick="this.blur();togglePcUsbHid()">Hubungkan USB HID</button>
              <select id="usbSerialBaud" onchange="this.blur()" style="font-size:11.5px;padding:4px 8px;">
                <option value="9600">9600 bps</option>
                <option value="115200">115200 bps</option>
              </select>
              <button type="button" class="btn btn-xs btn-outline" id="btnUsbSerialConnect" onclick="this.blur();togglePcUsbSerial()">Hubungkan USB-COM</button>
            </div>
          </div>
          <div id="scanPcResultBox" style="display:none;margin-top:8px;padding:8px 11px;border-radius:10px;font-size:12px;font-weight:600;"></div>
        </div>
        <div style="background:#f8fbfa;border:1px solid #e2ece8;border-radius:14px;padding:14px;">
          <div style="font-size:13px;font-weight:700;color:#004d40;margin-bottom:10px;">Tambah Hari Libur Khusus</div>
          <form onsubmit="submitHoliday(event)" style="display:flex;gap:8px;flex-wrap:wrap;">
            <input type="date" id="holDate" required>
            <input id="holTitle" placeholder="Keterangan libur (cth: Rapat Guru)" required style="flex:1;min-width:160px;">
            <button class="btn" type="submit">Simpan</button>
          </form>
        </div>
      </div>
    </div>

    <div id="workPaneLiveFace" style="display:none;">
      <div style="display:flex;flex-wrap:wrap;justify-content:space-between;align-items:center;gap:10px;margin-bottom:12px;">
        <div>
          <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;">
            <span style="font-size:14px;font-weight:700;color:#004d40;">Live Deteksi Face ID dari HP / USB</span>
            <span class="badge" id="livePwaCamStatusBadge" style="background:#e2e8f0;color:#475569;">Standby</span>
          </div>
          <div style="font-size:12px;color:#475569;margin-top:2px;" id="livePwaCamStatusMeta">Klik Muat Ulang atau buka menu Scan di aplikasi HP.</div>
        </div>
        <div style="display:flex;gap:8px;flex-wrap:wrap;align-items:center;">
          <input id="liveCamBaseUrlInput" placeholder="Opsional: http://192.168.x.x:8080" style="width:225px;font-size:12px;">
          <button type="button" class="btn btn-outline" onclick="saveLiveCamBaseUrl()">Pakai URL</button>
          <button type="button" class="btn" onclick="refreshPwaLiveCamera()">Muat Ulang</button>
        </div>
      </div>
      <div class="cam-stage">
        <img id="livePwaCamImg" alt="Live Kamera Face ID">
        <canvas id="livePwaCamCanvas"></canvas>
        <div id="livePwaCamPlaceholder" style="padding:36px 20px;text-align:center;color:#94a3b8;font-size:13px;">
          Menunggu tayangan langsung kamera HP...<br><small>Pastikan menu <b>Scan</b> terbuka di aplikasi AbsenKu HP atau PC terhubung ke LAN / Desktop Server.</small>
        </div>
      </div>
      <div id="livePwaCamVerdictBox" class="verdict-box">
        <div>
          <div style="font-size:11px;font-weight:700;color:#475569;text-transform:uppercase;">Hasil Verifikasi Face ID Terbaru</div>
          <div id="livePwaCamVerdictTitle" style="font-size:13px;font-weight:700;color:#0f172a;margin-top:2px;">Belum ada pemindaian wajah terbaru</div>
        </div>
        <span id="livePwaCamVerdictPill" class="badge" style="background:#e2e8f0;color:#475569;">MENUNGGU</span>
      </div>
    </div>

    <div id="workPaneStudents" style="display:none;">
      <div style="display:flex;flex-wrap:wrap;justify-content:space-between;align-items:center;gap:10px;margin-bottom:10px;">
        <div class="submode-bar" style="margin-bottom:0;">
          <button type="button" id="btnStuSubExcel" class="submode-btn active" onclick="setStudentSubMode('EXCEL')">Import Excel</button>
          <button type="button" id="btnStuSubSingle" class="submode-btn" onclick="setStudentSubMode('SINGLE')">Input 1 Siswa</button>
          <button type="button" id="btnStuSubFace" class="submode-btn" onclick="setStudentSubMode('FACE')">Foto Face ID Siswa</button>
        </div>
        <div style="display:flex;gap:8px;flex-wrap:wrap;">
          <button type="button" class="btn btn-outline" id="btnPrintQrCards" onclick="openPrintQrCardsWindow()">Cetak Kartu QR</button>
          <button type="button" class="btn btn-soft" onclick="downloadStudentTemplateXls()">Template Excel (.xls)</button>
          <button type="button" class="btn btn-outline" onclick="downloadStudentTemplateCsv()">Template CSV</button>
        </div>
      </div>

      <div id="stuPanelExcel">
        <div class="excel-drop">
          <div style="flex:1;min-width:220px;">
            <div style="font-size:13px;font-weight:700;color:#065f46;">Upload File Excel (.xlsx / .xls / .csv) atau Paste dari Excel</div>
            <div style="font-size:12px;color:#475569;margin-top:2px;">Kolom: <b>NIS</b>, <b>Nama Lengkap</b>, <b>Kelas</b>, <b>UID RFID</b>, <b>No WA Ortu</b>, <b>Wali Kelas</b>.</div>
          </div>
          <div style="display:flex;gap:8px;flex-wrap:wrap;align-items:center;">
            <input type="file" id="excelStudentFile" accept=".xlsx,.xls,.csv,.tsv,.txt" onchange="handleStudentExcelFile(event)" style="max-width:250px;background:#fff;">
            <input id="excelDefaultClass" placeholder="Kelas default (opsional)" style="width:165px;">
          </div>
        </div>
        <div class="field" style="margin-bottom:10px;">
          <label for="excelPasteInput">Atau Paste Baris Tabel dari Microsoft Excel / Google Sheets:</label>
          <textarea id="excelPasteInput" class="excel-paste" placeholder="2026101&#9;Andi Pratama&#9;X IPA 1&#9;04A1B2C3&#9;081234567890&#9;Ibu Sari" oninput="parseExcelPasteInput()"></textarea>
        </div>
        <div style="display:flex;flex-wrap:wrap;justify-content:space-between;align-items:center;gap:10px;">
          <label style="display:flex;align-items:center;gap:6px;font-size:12.5px;font-weight:600;color:#334155;cursor:pointer;">
            <input type="checkbox" id="excelAutoRfid" checked onchange="reprocessExcelPreview()"> Auto-generate UID RFID jika kosong
          </label>
          <div style="display:flex;gap:8px;flex-wrap:wrap;">
            <button type="button" class="btn btn-outline" onclick="clearExcelImport()">Bersihkan</button>
            <button type="button" class="btn" id="btnSubmitExcelImport" onclick="submitImportStudentsPc()" disabled>Simpan Semua ke Server/Cloud (0)</button>
          </div>
        </div>
        <div id="excelPreviewWrap" class="excel-preview-wrap" style="display:none;">
          <div class="excel-preview-head">
            <div id="excelPreviewStats" style="font-size:12.5px;font-weight:700;color:#065f46;">Preview 0 siswa</div>
            <div style="font-size:11.5px;color:#475569;" id="excelPreviewHint">Periksa data di bawah sebelum disimpan</div>
          </div>
          <div style="overflow-x:auto;max-height:240px;">
            <table>
              <thead><tr><th>No</th><th>NIS</th><th>Nama Lengkap</th><th>Kelas</th><th>UID RFID</th><th>No. WA</th><th>Wali Kelas</th><th>Status</th></tr></thead>
              <tbody id="excelPreviewBody"></tbody>
            </table>
          </div>
        </div>
      </div>

      <div id="stuPanelSingle" style="display:none;background:#f8fbfa;border:1px solid #e2ece8;border-radius:14px;padding:16px;">
        <form onsubmit="submitAddStudentPc(event)" class="form-grid">
          <div class="field"><label for="stuNisInput">NIS Siswa *</label><input id="stuNisInput" placeholder="Cth: 2026101" required></div>
          <div class="field"><label for="stuNameInput">Nama Lengkap *</label><input id="stuNameInput" placeholder="Nama lengkap siswa" required></div>
          <div class="field"><label for="stuClassSelect">Pilih Kelas Ada</label><select id="stuClassSelect" onchange="onStuClassSelectChange()"><option value="">-- Ketik Kelas Baru --</option></select></div>
          <div class="field"><label for="stuClassManual">Atau Ketik Kelas Baru *</label><input id="stuClassManual" placeholder="Cth: X IPA 1"></div>
          <div class="field"><label for="stuRfidInput">UID RFID (Opsional)</label><div style="display:flex;gap:6px;"><input id="stuRfidInput" placeholder="Tap / kosongkan" style="flex:1;min-width:90px;"><button type="button" class="btn btn-outline" onclick="generateAutoRfidPc()" style="white-space:nowrap;">Auto UID</button></div></div>
          <div class="field"><label for="stuPhoneInput">No. WA Orang Tua</label><input id="stuPhoneInput" placeholder="08xxxxxxxxxx"></div>
          <div class="field"><label for="stuTeacherInput">Wali Kelas (Kelas Baru)</label><input id="stuTeacherInput" placeholder="Nama wali kelas"></div>
          <div class="field">
            <label for="stuFaceFileInput">Foto Wajah Face ID (Opsional)</label>
            <div style="display:flex;align-items:center;gap:8px;">
              <input type="file" id="stuFaceFileInput" accept="image/*" onchange="onSingleStuFacePicked(this)" style="flex:1;padding:6px;font-size:12px;">
              <img id="stuFacePreviewThumb" alt="Foto" style="display:none;width:36px;height:36px;border-radius:50%;object-fit:cover;border:1.5px solid var(--brand);">
            </div>
          </div>
          <div class="field"><button class="btn" type="submit" style="height:37px;">Simpan 1 Siswa</button></div>
        </form>
      </div>

      <div id="stuPanelFace" style="display:none;background:#f8fbfa;border:1px solid #e2ece8;border-radius:14px;padding:16px;">
        <div style="display:flex;flex-wrap:wrap;justify-content:space-between;align-items:center;gap:10px;margin-bottom:10px;">
          <div style="font-size:12.5px;color:#475569;">Unggah foto atau ambil dari kamera PC. HP akan otomatis membuat template Face ID saat sinkron.</div>
          <input id="faceStuSearch" placeholder="Cari siswa untuk foto Face ID..." oninput="renderFaceManageList()" style="min-width:210px;">
        </div>
        <div style="overflow-x:auto;max-height:280px;">
          <table>
            <thead><tr><th>Siswa</th><th>Kelas</th><th>Status Face ID</th><th>Aksi</th></tr></thead>
            <tbody id="faceManageBody"></tbody>
          </table>
        </div>
      </div>

      <div class="danger-zone">
        <div>
          <div style="font-size:13px;font-weight:700;color:#9f1239;">Bersihkan / Format Data Siswa</div>
          <div style="font-size:12px;color:#881337;">Hapus seluruh data siswa di Cloud &amp; Server PC untuk memulai tahun ajaran atau impor ulang dari awal.</div>
        </div>
        <button type="button" class="btn btn-d" id="btnFormatStudentsPc" onclick="openFormatStudentsModal()">Format Data Siswa</button>
      </div>
    </div>

    <div id="workPaneSettings" style="display:none;">
      <form onsubmit="submitSettingsPc(event)" style="background:#f8fbfa;border:1px solid #e2ece8;border-radius:14px;padding:16px;display:flex;flex-direction:column;gap:12px;">
        <div style="display:flex;flex-wrap:wrap;justify-content:space-between;align-items:center;gap:12px;">
          <div>
            <div style="font-size:13px;font-weight:700;color:#004d40;margin-bottom:6px;">Hari Libur Mingguan Rutin</div>
            <div style="display:flex;flex-wrap:wrap;gap:16px;font-size:13px;font-weight:600;">
              <label style="display:flex;align-items:center;gap:6px;cursor:pointer;"><input type="checkbox" id="setFridayHoliday"> Jumat Libur</label>
              <label style="display:flex;align-items:center;gap:6px;cursor:pointer;"><input type="checkbox" id="setSaturdayHoliday" checked> Sabtu Libur</label>
              <label style="display:flex;align-items:center;gap:6px;cursor:pointer;"><input type="checkbox" id="setSundayHoliday" checked> Minggu Libur</label>
            </div>
          </div>
          <div>
            <div style="font-size:13px;font-weight:700;color:#004d40;margin-bottom:6px;">Sesi 2: Absen Setelah Istirahat</div>
            <label style="display:flex;align-items:center;gap:6px;font-size:13px;font-weight:600;cursor:pointer;">
              <input type="checkbox" id="setBreakEnabled" checked> Aktifkan Absen Setelah Istirahat
            </label>
          </div>
          <div>
            <div style="font-size:13px;font-weight:700;color:#004d40;margin-bottom:6px;">Verifikasi Wajah Face ID</div>
            <label style="display:flex;align-items:center;gap:6px;font-size:13px;font-weight:600;cursor:pointer;">
              <input type="checkbox" id="setFaceIdEnabled"> Wajib Face ID Saat Scan
            </label>
          </div>
        </div>
        <div style="display:flex;gap:10px;flex-wrap:wrap;align-items:center;font-size:13px;border-top:1px solid #e2ece8;padding-top:12px;">
          <b>Jam Istirahat:</b>
          <input type="number" id="setBreakHour" min="0" max="23" value="10" style="width:62px;"> :
          <input type="number" id="setBreakMin" min="0" max="59" value="15" style="width:62px;">
          <span>Toleransi (mnt):</span>
          <input type="number" id="setBreakTol" min="0" max="180" value="10" style="width:66px;">
          <span>Kemiripan Face ID (%):</span>
          <input type="number" id="setFaceMatchThreshold" min="30" max="95" value="30" style="width:66px;">
          <button class="btn" type="submit" style="margin-left:auto;">Simpan Pengaturan Sekolah</button>
        </div>
      </form>
    </div>
  </div>

  <div class="card" style="margin-bottom:16px;">
    <div class="toolbar">
      <div>
        <h3 style="margin:0;">Rekap &amp; Data Absensi (<span id="dKey">-</span>)</h3>
        <div style="font-size:12px;color:#475569;margin-top:2px;" id="recapSubMeta">Pilih mode Harian, Mingguan, atau Bulanan lalu ekspor ke Excel berformat rapi.</div>
      </div>
      <div class="mode-tabs" role="tablist">
        <button type="button" id="modeDaily" class="mode-tab active" onclick="setRecapMode('DAILY')">Harian</button>
        <button type="button" id="modeWeekly" class="mode-tab" onclick="setRecapMode('WEEKLY')">Mingguan</button>
        <button type="button" id="modeMonthly" class="mode-tab" onclick="setRecapMode('MONTHLY')">Bulanan</button>
      </div>
    </div>

    <div class="toolbar">
      <div class="toolbar-group" id="navDailyGroup">
        <button type="button" class="btn btn-outline" onclick="shiftDate(-1)">&larr; Kemarin</button>
        <input type="date" id="datePicker" onchange="onDatePickerChange()">
        <button type="button" class="btn btn-outline" id="btnNextDate" onclick="shiftDate(1)">Besok &rarr;</button>
        <button type="button" class="btn btn-xs" onclick="resetTodayDate()">Hari Ini</button>
      </div>
      <div class="toolbar-group" id="navWeeklyGroup" style="display:none;">
        <button type="button" class="btn btn-outline" onclick="shiftWeek(-7)">&larr; Minggu Lalu</button>
        <input type="date" id="weekAnchorPicker" onchange="onWeekPickerChange()">
        <button type="button" class="btn btn-outline" id="btnNextWeek" onclick="shiftWeek(7)">Minggu Depan &rarr;</button>
        <button type="button" class="btn btn-xs" onclick="resetCurrentWeek()">Minggu Ini</button>
      </div>
      <div class="toolbar-group" id="navMonthlyGroup" style="display:none;">
        <button type="button" class="btn btn-outline" onclick="shiftMonth(-1)">&larr; Bulan Lalu</button>
        <input type="month" id="monthPicker" onchange="onMonthPickerChange()">
        <button type="button" class="btn btn-outline" id="btnNextMonth" onclick="shiftMonth(1)">Bulan Depan &rarr;</button>
        <button type="button" class="btn btn-xs" onclick="resetCurrentMonth()">Bulan Ini</button>
      </div>
      <div class="toolbar-group">
        <button type="button" class="btn" onclick="exportExcelFile()" id="btnRecapExcel">Export Excel (.xls)</button>
        <button type="button" class="btn btn-outline" onclick="exportCsvFile()" id="btnRecapCsv">Export CSV</button>
      </div>
    </div>

    <div class="toolbar">
      <div class="toolbar-group" style="flex:1;">
        <input id="stuSearch" placeholder="Cari nama atau NIS siswa..." oninput="recomputeAndRender()" style="min-width:190px;flex:1;">
        <select id="classFilter" onchange="recomputeAndRender()"><option value="">Semua Kelas</option></select>
        <select id="statusFilter" onchange="recomputeAndRender()">
          <option value="">Semua Status</option>
          <option value="HADIR">Hadir</option>
          <option value="TERLAMBAT">Terlambat</option>
          <option value="SAKIT_IZIN">Sakit / Izin</option>
          <option value="ALFA">Alfa</option>
        </select>
        <select id="manualSession" title="Sesi untuk tombol Ubah Status">
          <option value="MORNING">Ubah Sesi: Pagi</option>
          <option value="AFTER_BREAK">Ubah Sesi: Istirahat</option>
        </select>
      </div>
      <div class="sub-tabs" id="subViewTabs">
        <button type="button" id="subTabSummary" class="sub-tab active" onclick="setPeriodSubView('SUMMARY')">Daftar Siswa</button>
        <button type="button" id="subTabMatrix" class="sub-tab" onclick="setPeriodSubView('MATRIX')" style="display:none;">Matriks Harian (H/T/S/I/A)</button>
        <button type="button" id="subTabClasses" class="sub-tab" onclick="setPeriodSubView('CLASSES')">Ringkasan Kelas</button>
      </div>
    </div>

    <div class="bulk-class-bar" id="bulkClassBar">
      <div class="toolbar-group">
        <b style="font-size:12.5px;color:#004d40;">Absen 1 Kelas:</b>
        <select id="bulkClassSelect"><option value="ALL">Semua Kelas</option></select>
        <select id="bulkClassSession">
          <option value="MORNING">Sesi Pagi</option>
          <option value="AFTER_BREAK">Stlh Istirahat</option>
        </select>
      </div>
      <div class="toolbar-group">
        <button type="button" class="btn btn-xs" id="btnBulkHadir" onclick="submitBulkClassStatus('HADIR')">Hadir Semua</button>
        <button type="button" class="btn btn-xs" id="btnBulkSakit" style="background:#dbeafe;color:#1d4ed8;" onclick="submitBulkClassStatus('SAKIT')">Sakit Semua</button>
        <button type="button" class="btn btn-xs" id="btnBulkIzin" style="background:#e0f2fe;color:#0369a1;" onclick="submitBulkClassStatus('IZIN')">Izin Semua</button>
        <button type="button" class="btn btn-xs btn-d" id="btnBulkAlfa" onclick="submitBulkClassStatus('ALFA')">Alfa Semua</button>
        <button type="button" class="btn btn-xs btn-outline" onclick="openPrintQrCardsWindow()">Cetak Kartu QR</button>
      </div>
    </div>

    <div id="periodBanner" class="period-banner" style="display:none;"></div>
    <div id="holidayBanner" class="hol-banner"></div>
    <div style="overflow-x:auto;">
      <table>
        <thead id="recapThead"><tr><th>NIS</th><th>Nama</th><th>Kelas</th><th>Status</th><th>Jam</th><th>Ubah Status</th></tr></thead>
        <tbody id="stuBody"></tbody>
      </table>
    </div>
  </div>

  <div class="two">
    <div class="card">
      <h3 style="margin-top:0;font-size:15px;">Arsip Rekap Harian Cloud <span style="font-size:11px;font-weight:400;color:#475569;">(Klik tanggal untuk lihat absen hari itu)</span></h3>
      <div class="scroll-tbl"><table><thead><tr><th>Tanggal</th><th>Hadir</th><th>Telat</th><th>Alfa</th><th>%</th></tr></thead><tbody id="dailyBody"></tbody></table></div>
    </div>
    <div class="card">
      <h3 style="margin-top:0;font-size:15px;">Arsip Rekap Bulanan Cloud <span style="font-size:11px;font-weight:400;color:#475569;">(Klik bulan untuk buka Rekap Bulanan)</span></h3>
      <div class="scroll-tbl"><table><thead><tr><th>Bulan</th><th>Efektif</th><th>Hadir</th><th>Telat</th><th>%</th></tr></thead><tbody id="monthlyBody"></tbody></table></div>
    </div>
  </div>
</div>

<div id="qrModal" class="modal-bg" onclick="closeQrModal(event)">
  <div class="modal-card" onclick="event.stopPropagation()">
    <h3 style="margin:0 0 6px;color:#004d40;" id="qrModalTitle">Scan QR Hubungkan HP &amp; Server</h3>
    <p style="margin:0;font-size:12px;color:#475569;">Buka Aplikasi AbsenKu di HP &rarr; Tab <b>Scan</b> atau <b>Pengaturan</b> &rarr; Scan QR.</p>
    <div id="pairingQrLarge"></div>
    <code id="qrEndpointLarge" style="font-size:11px;margin-bottom:12px;">-</code>
    <div><button class="btn" onclick="document.getElementById('qrModal').style.display='none'">Tutup</button></div>
  </div>
</div>

<div id="pwaFaceModal" class="modal-bg" onclick="if(event.target===this) closePwaFaceModal()">
  <div class="modal-card" style="max-width:440px;text-align:left;" onclick="event.stopPropagation()">
    <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:6px;">
      <h3 style="margin:0;color:#004d40;" id="pwaFaceModalTitle">Foto Face ID Siswa</h3>
      <button type="button" class="btn btn-xs btn-outline" onclick="closePwaFaceModal()">Tutup</button>
    </div>
    <p id="pwaFaceModalSub" style="margin:0 0 10px;font-size:12px;color:#475569;">Pilih foto wajah menghadap depan atau ambil langsung dari kamera PC.</p>
    <div style="text-align:center;background:#f1f5f9;border-radius:14px;padding:12px;margin-bottom:12px;">
      <video id="pwaCamVideo" autoplay playsinline style="display:none;width:100%;max-height:220px;border-radius:10px;background:#000;"></video>
      <img id="pwaFacePreview" alt="Preview Wajah" style="max-width:170px;max-height:170px;border-radius:12px;object-fit:cover;display:none;margin:0 auto;">
      <div id="pwaFaceEmpty" style="padding:26px;color:#64748b;font-size:12.5px;">Belum ada foto dipilih</div>
    </div>
    <div style="display:flex;gap:8px;flex-wrap:wrap;margin-bottom:12px;">
      <label class="btn btn-outline" style="flex:1;cursor:pointer;">
        Pilih File Foto
        <input type="file" id="pwaFaceFile" accept="image/*" style="display:none;" onchange="onPwaModalFaceFile(this)">
      </label>
      <button type="button" class="btn btn-outline" id="btnTogglePwaCam" onclick="togglePwaWebcam()">Kamera PC</button>
      <button type="button" class="btn" id="btnCapturePwaCam" style="display:none;" onclick="capturePwaWebcam()">Ambil Foto</button>
    </div>
    <div style="display:flex;gap:8px;justify-content:flex-end;">
      <button type="button" class="btn btn-d" onclick="clearPwaFacePhoto()">Hapus Wajah</button>
      <button type="button" class="btn" onclick="savePwaFacePhoto()">Simpan Face ID</button>
    </div>
  </div>
</div>

<div id="qrPrintModal" class="modal-bg" onclick="if(event.target===this) closePrintQrCardsModal()">
  <div class="qr-print-sheet" onclick="event.stopPropagation()">
    <div class="qr-print-controls" style="display:flex;flex-wrap:wrap;justify-content:space-between;align-items:center;gap:10px;padding-bottom:12px;border-bottom:1px solid #e2ece8;">
      <div>
        <h3 style="margin:0;color:#004d40;">Cetak Kartu QR Siswa</h3>
        <div style="font-size:12px;color:#475569;">Template kartu siap cetak dengan nama lengkap utuh tanpa terpotong.</div>
      </div>
      <div style="display:flex;gap:8px;flex-wrap:wrap;align-items:center;">
        <select id="qrPrintClassFilter" onchange="renderPrintQrCardsGrid()"><option value="ALL">Semua Kelas</option></select>
        <button type="button" class="btn" onclick="window.print()">Print / Simpan PDF</button>
        <button type="button" class="btn btn-outline" onclick="closePrintQrCardsModal()">Tutup</button>
      </div>
    </div>
    <div id="qrPrintGrid" class="qr-id-grid"></div>
  </div>
</div>

<div id="formatStudentsModal" class="modal-bg" onclick="if(event.target===this) closeFormatStudentsModal()">
  <div class="modal-card" style="max-width:440px;text-align:left;" onclick="event.stopPropagation()">
    <h3 style="margin:0 0 6px;color:#b91c1c;">Format / Bersihkan Data Siswa</h3>
    <p id="formatStudentsDesc" style="margin:0 0 12px;font-size:12.5px;color:#475569;">Semua data siswa aktif akan dihapus permanen dari Cloud &amp; Server PC.</p>
    <div style="display:flex;flex-direction:column;gap:8px;background:#fff5f6;border:1px solid #fecdd3;border-radius:12px;padding:12px;margin-bottom:14px;">
      <label style="display:flex;align-items:center;gap:8px;font-size:13px;font-weight:600;color:#881337;cursor:pointer;">
        <input type="checkbox" id="fmtClearAttendance" checked> Hapus juga seluruh riwayat absensi &amp; rekap
      </label>
      <label style="display:flex;align-items:center;gap:8px;font-size:13px;font-weight:600;color:#881337;cursor:pointer;">
        <input type="checkbox" id="fmtClearClasses"> Hapus juga daftar kelas
      </label>
    </div>
    <div style="display:flex;gap:8px;justify-content:flex-end;">
      <button type="button" class="btn btn-outline" onclick="closeFormatStudentsModal()">Batal</button>
      <button type="button" class="btn btn-d" id="btnConfirmFormatStudents" onclick="confirmFormatStudentsPc()">Ya, Format Data</button>
    </div>
  </div>
</div>

<div id="authDomainModal" class="modal-bg" onclick="if(event.target===this) closeAuthDomainModal()">
  <div class="modal-card" style="max-width:480px;text-align:left;" onclick="event.stopPropagation()">
    <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;margin-bottom:6px;">
      <h3 style="margin:0;color:#004d40;" id="authDomainModalTitle">Login Google Butuh Domain Terdaftar</h3>
      <button type="button" class="btn btn-xs btn-outline" onclick="closeAuthDomainModal()">Tutup</button>
    </div>
    <p id="authDomainModalDesc" style="margin:0 0 10px;font-size:12.5px;color:#475569;line-height:1.5;"></p>
    <div id="authDomainLocalNote" style="display:none;background:#ecfdf5;border:1px solid #a7f3d0;color:#065f46;border-radius:12px;padding:10px 12px;font-size:12px;line-height:1.5;margin-bottom:10px;">
      <b>Server PC Lokal Aktif &amp; Terhubung HP Admin:</b> Semua fitur absensi, Face ID, kelola siswa, dan export Excel tetap berjalan &amp; sinkron penuh lewat HP Admin tanpa perlu Login Google di browser ini.
    </div>
    <div style="display:flex;align-items:center;justify-content:space-between;gap:8px;background:#f8fafc;border:1px solid #cbd5e1;border-radius:10px;padding:8px 10px;margin-bottom:12px;">
      <div style="min-width:0;">
        <div style="font-size:10.5px;color:#64748b;font-weight:700;">DOMAIN SAAT INI</div>
        <code id="authDomainHostChip" style="font-size:12.5px;color:#0f172a;background:transparent;border:none;padding:0;word-break:break-all;">-</code>
      </div>
      <button type="button" class="btn btn-xs btn-outline" onclick="copyCurrentAuthDomain()">Salin Domain</button>
    </div>
    <div style="display:flex;flex-direction:column;gap:8px;">
      <button type="button" class="btn" id="btnAuthSwitchLocalhost" style="display:none;width:100%;" onclick="switchToLocalhostForLogin()">Buka Mode Localhost &amp; Login Google</button>
      <button type="button" class="btn btn-soft" id="btnAuthOpenOfficialWeb" style="display:none;width:100%;" onclick="closeAuthDomainModal(); openAuthorizedCloudPwa()">Buka Web Cloud Resmi (HTTPS)</button>
      <a class="btn btn-outline" id="btnAuthOpenFirebaseConsole" target="_blank" rel="noopener noreferrer" href="https://console.firebase.google.com/project/$FIREBASE_PROJECT_ID/authentication/settings" style="text-align:center;text-decoration:none;width:100%;box-sizing:border-box;">Tambah Domain di Firebase Console</a>
      <div style="display:flex;gap:8px;justify-content:flex-end;margin-top:4px;">
        <button type="button" class="btn btn-outline" id="btnAuthContinueLocal" onclick="closeAuthDomainModal()">Lanjut Tanpa Login</button>
        <button type="button" class="btn" id="btnAuthRetryLogin" onclick="closeAuthDomainModal(); signInGoogleCloud(false)">Coba Login Lagi</button>
      </div>
    </div>
  </div>
</div>

<div id="toast" class="toast"></div>
<script>
if('serviceWorker' in navigator && (location.protocol === 'http:' || location.protocol === 'https:')){
  navigator.serviceWorker.register('/sw.js').catch(function(){});
}
var deferredInstallPrompt = null;
window.addEventListener('beforeinstallprompt', function(e){
  e.preventDefault();
  deferredInstallPrompt = e;
});
function installDesktopApp(){
  if(deferredInstallPrompt){
    deferredInstallPrompt.prompt();
    deferredInstallPrompt.userChoice.then(function(){ deferredInstallPrompt = null; });
  } else {
    alert('Jika sudah terbuka di jendela aplikasi, AbsenKu Server PC siap dipakai di PC ini!\n\nAtau klik ikon Install (komputer+) di pojok kanan Address Bar Chrome/Edge untuk menyematkan sebagai Aplikasi Desktop.');
  }
}

/* Offline Pure-JS QR Code Encoder (ISO/IEC 18004, Byte Mode ECC-L, Versions 1..14) */
var QrMini = (function(){
  var TOTAL = [0,26,44,70,100,134,172,196,242,292,346,404,466,532,581];
  var EC_PER = [0,7,10,15,20,26,18,20,24,30,18,20,24,26,30];
  var BLOCKS = [0,1,1,1,1,1,2,2,2,2,4,4,4,4,4];
  var ALIGN = [null,[],[6,18],[6,22],[6,26],[6,30],[6,34],[6,22,38],[6,24,42],[6,26,46],[6,28,50],[6,30,54],[6,32,58],[6,34,62],[6,26,46,66]];

  function rsMul(x,y){
    var z=0;
    for(var i=7;i>=0;i--){ z=((z<<1)^((z>>7)*0x11D))^(((y>>i)&1)*x); }
    return z;
  }
  function rsDiv(deg){
    var res=new Array(deg);
    for(var i=0;i<deg;i++) res[i]=0;
    res[deg-1]=1;
    var root=1;
    for(var i=0;i<deg;i++){
      for(var j=0;j<deg;j++){
        res[j]=rsMul(res[j],root);
        if(j+1<deg) res[j]^=res[j+1];
      }
      root=rsMul(root,0x02);
    }
    return res;
  }
  function rsRem(data, div){
    var rem=new Array(div.length);
    for(var i=0;i<div.length;i++) rem[i]=0;
    for(var i=0;i<data.length;i++){
      var factor=data[i]^rem[0];
      rem.shift(); rem.push(0);
      for(var j=0;j<div.length;j++) rem[j]^=rsMul(div[j],factor);
    }
    return rem;
  }
  function encodeUtf8(s){
    var out=[];
    for(var i=0;i<s.length;i++){
      var c=s.charCodeAt(i);
      if(c<128) out.push(c);
      else if(c<2048){ out.push(192|(c>>6),128|(c&63)); }
      else { out.push(224|(c>>12),128|((c>>6)&63),128|(c&63)); }
    }
    return out;
  }
  function encode(text){
    var bytes=encodeUtf8(String(text||''));
    var ver=1;
    for(;ver<=14;ver++){
      var dataCw=TOTAL[ver]-EC_PER[ver]*BLOCKS[ver];
      var hdrBits=ver>=10?20:12;
      if(bytes.length*8+hdrBits<=dataCw*8) break;
    }
    if(ver>14) ver=14;
    var totalCw=TOTAL[ver], ecLen=EC_PER[ver], nBlk=BLOCKS[ver], dataCw=totalCw-ecLen*nBlk;
    var hdrBits=ver>=10?20:12;
    var maxBytes=Math.floor((dataCw*8-hdrBits)/8);
    var byteCount=Math.min(bytes.length, maxBytes);
    var bits=[];
    function pushBits(val,len){ for(var i=len-1;i>=0;i--) bits.push((val>>i)&1); }
    pushBits(4,4);
    pushBits(byteCount, ver>=10?16:8);
    for(var i=0;i<byteCount;i++) pushBits(bytes[i],8);
    var maxBits=dataCw*8;
    pushBits(0, Math.min(4, maxBits-bits.length));
    while(bits.length%8!==0) bits.push(0);
    var pads=[0xEC,0x11], pi=0;
    while(bits.length<maxBits){ pushBits(pads[pi%2],8); pi++; }
    var dataBytes=[];
    for(var i=0;i<bits.length;i+=8){
      var b=0; for(var j=0;j<8;j++) b=(b<<1)|bits[i+j];
      dataBytes.push(b);
    }
    var shortBlks=nBlk-(dataCw%nBlk), shortLen=Math.floor(dataCw/nBlk);
    var gen=rsDiv(ecLen), blocks=[], ecBlocks=[], offset=0;
    for(var i=0;i<nBlk;i++){
      var len=shortLen+(i<shortBlks?0:1);
      var blk=dataBytes.slice(offset, offset+len);
      offset+=len;
      blocks.push(blk);
      ecBlocks.push(rsRem(blk, gen));
    }
    var allCw=[];
    for(var c=0;c<shortLen+1;c++){
      for(var b=0;b<nBlk;b++) if(c<blocks[b].length) allCw.push(blocks[b][c]);
    }
    for(var c=0;c<ecLen;c++){
      for(var b=0;b<nBlk;b++) allCw.push(ecBlocks[b][c]);
    }

    var sz=ver*4+17;
    var m=[], fn=[];
    for(var r=0;r<sz;r++){
      m.push(new Array(sz)); fn.push(new Array(sz));
      for(var c=0;c<sz;c++){ m[r][c]=0; fn[r][c]=0; }
    }
    function setFn(r,c,v){ if(r>=0&&r<sz&&c>=0&&c<sz){ m[r][c]=v?1:0; fn[r][c]=1; } }
    function drawFinder(r,c){
      for(var dy=-1;dy<=7;dy++) for(var dx=-1;dx<=7;dx++){
        var dist=Math.max(Math.abs(dx-3),Math.abs(dy-3));
        setFn(r+dy,c+dx, dist!==2 && dx>=0 && dx<=6 && dy>=0 && dy<=6);
      }
    }
    drawFinder(0,0); drawFinder(0,sz-7); drawFinder(sz-7,0);
    for(var i=8;i<sz-8;i++){ setFn(6,i,i%2===0); setFn(i,6,i%2===0); }
    var ap=ALIGN[ver];
    for(var i=0;i<ap.length;i++) for(var j=0;j<ap.length;j++){
      if((i===0&&j===0)||(i===0&&j===ap.length-1)||(i===ap.length-1&&j===0)) continue;
      for(var dy=-2;dy<=2;dy++) for(var dx=-2;dx<=2;dx++) setFn(ap[i]+dy,ap[j]+dx, Math.max(Math.abs(dx),Math.abs(dy))!==1);
    }
    for(var i=0;i<9;i++){ if(i!==6){ setFn(8,i,0); setFn(i,8,0); } }
    for(var i=0;i<8;i++){ setFn(8,sz-1-i,0); if(i<7) setFn(sz-1-i,8,0); }
    setFn(sz-8,8,1);
    if(ver>=7){
      var vrem=ver; for(var i=0;i<12;i++) vrem=(vrem<<1)^((vrem>>11)*0x1F25);
      var vbits=(ver<<12)|vrem;
      for(var i=0;i<18;i++){
        var b=(vbits>>i)&1;
        setFn(sz-11+(i%3), Math.floor(i/3), b);
        setFn(Math.floor(i/3), sz-11+(i%3), b);
      }
    }
    var bitIdx=0, totalBits=allCw.length*8;
    for(var right=sz-1;right>=1;right-=2){
      if(right===6) right=5;
      for(var vert=0;vert<sz;vert++){
        for(var j=0;j<2;j++){
          var x=right-j, up=((right+1)&2)===0, y=up?(sz-1-vert):vert;
          if(!fn[y][x]){
            var bit=bitIdx<totalBits?((allCw[bitIdx>>3]>>(7-(bitIdx&7)))&1):0;
            m[y][x]=bit; bitIdx++;
          }
        }
      }
    }
    var bestMask=0, bestScore=1e9;
    for(var mask=0;mask<8;mask++){
      var g=[];
      for(var r=0;r<sz;r++){
        g.push(new Array(sz));
        for(var c=0;c<sz;c++){
          var inv=0;
          if(!fn[r][c]){
            if(mask===0) inv=(r+c)%2===0;
            else if(mask===1) inv=r%2===0;
            else if(mask===2) inv=c%3===0;
            else if(mask===3) inv=(r+c)%3===0;
            else if(mask===4) inv=(Math.floor(r/2)+Math.floor(c/3))%2===0;
            else if(mask===5) inv=(r*c)%2+(r*c)%3===0;
            else if(mask===6) inv=((r*c)%2+(r*c)%3)%2===0;
            else inv=((r+c)%2+(r*c)%3)%2===0;
          }
          g[r][c]=m[r][c]^(inv?1:0);
        }
      }
      var fdata=(1<<3)|mask, frem=fdata;
      for(var i=0;i<10;i++) frem=(frem<<1)^((frem>>9)*0x537);
      var fbits=((fdata<<10)|frem)^0x5412;
      for(var i=0;i<15;i++){
        var b=(fbits>>(14-i))&1;
        if(i<6) g[8][i]=b; else if(i<8) g[8][i+1]=b; else if(i===8) g[7][8]=b; else g[14-i][8]=b;
        if(i<7) g[sz-1-i][8]=b; else g[8][sz-15+i]=b;
      }
      var score=0, dark=0;
      for(var r=0;r<sz;r++){
        var runC=0, prevC=-1, runR=0, prevR=-1;
        for(var c=0;c<sz;c++){
          if(g[r][c]) dark++;
          if(g[r][c]===prevC) runC++; else { if(runC>=5) score+=runC-2; prevC=g[r][c]; runC=1; }
          if(g[c][r]===prevR) runR++; else { if(runR>=5) score+=runR-2; prevR=g[c][r]; runR=1; }
          if(r<sz-1&&c<sz-1&&g[r][c]===g[r][c+1]&&g[r][c]===g[r+1][c]&&g[r][c]===g[r+1][c+1]) score+=3;
        }
        if(runC>=5) score+=runC-2;
        if(runR>=5) score+=runR-2;
      }
      score+=Math.floor(Math.abs(dark*20/(sz*sz)-10))*10;
      if(score<bestScore){ bestScore=score; bestMask=mask; }
    }
    for(var r=0;r<sz;r++) for(var c=0;c<sz;c++){
      if(!fn[r][c]){
        var inv=0;
        if(bestMask===0) inv=(r+c)%2===0;
        else if(bestMask===1) inv=r%2===0;
        else if(bestMask===2) inv=c%3===0;
        else if(bestMask===3) inv=(r+c)%3===0;
        else if(bestMask===4) inv=(Math.floor(r/2)+Math.floor(c/3))%2===0;
        else if(bestMask===5) inv=(r*c)%2+(r*c)%3===0;
        else if(bestMask===6) inv=((r*c)%2+(r*c)%3)%2===0;
        else inv=((r+c)%2+(r*c)%3)%2===0;
        if(inv) m[r][c]^=1;
      }
    }
    var fdata=(1<<3)|bestMask, frem=fdata;
    for(var i=0;i<10;i++) frem=(frem<<1)^((frem>>9)*0x537);
    var fbits=((fdata<<10)|frem)^0x5412;
    for(var i=0;i<15;i++){
      var b=(fbits>>(14-i))&1;
      if(i<6) m[8][i]=b; else if(i<8) m[8][i+1]=b; else if(i===8) m[7][8]=b; else m[14-i][8]=b;
      if(i<7) m[sz-1-i][8]=b; else m[8][sz-15+i]=b;
    }
    return m;
  }

  function toSvg(text){
    var g=encode(text), sz=g.length, q=4, full=sz+q*2;
    var path='';
    for(var r=0;r<sz;r++){
      for(var c=0;c<sz;c++){
        if(g[r][c]) path+='M'+(c+q)+','+(r+q)+'h1v1h-1z';
      }
    }
    return '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 '+full+' '+full+'" shape-rendering="crispEdges"><rect width="'+full+'" height="'+full+'" fill="#fff"/><path d="'+path+'" fill="#000000"/></svg>';
  }
  return { toSvg: toSvg };
})();

function decodeBase64UrlJson(b64){
  try{
    var std = b64.replace(/-/g,'+').replace(/_/g,'/');
    while(std.length % 4) std += '=';
    var bin = atob(std);
    var bytes = new Uint8Array(bin.length);
    for(var i=0;i<bin.length;i++) bytes[i] = bin.charCodeAt(i);
    var txt = new TextDecoder().decode(bytes);
    return JSON.parse(txt);
  }catch(_){ return null; }
}
function encodeBase64UrlJson(obj){
  var jsonStr = JSON.stringify(obj);
  var bytes = new TextEncoder().encode(jsonStr);
  var bin = '';
  for(var i=0;i<bytes.length;i++) bin += String.fromCharCode(bytes[i]);
  return btoa(bin).replace(/\+/g,'-').replace(/\//g,'_').replace(/=+$/,'');
}

function todayLocalKey(){
  var d = new Date();
  var y = d.getFullYear();
  var m = String(d.getMonth() + 1).padStart(2, '0');
  var day = String(d.getDate()).padStart(2, '0');
  return y + '-' + m + '-' + day;
}
function todayMonthKey(){
  return todayLocalKey().slice(0, 7);
}
function shiftDateKey(dateKey, delta){
  var parts = String(dateKey || todayLocalKey()).split('-').map(Number);
  var dt = new Date(parts[0] || 2026, (parts[1] || 1) - 1, (parts[2] || 1) + delta);
  var y = dt.getFullYear();
  var m = String(dt.getMonth() + 1).padStart(2, '0');
  var day = String(dt.getDate()).padStart(2, '0');
  return y + '-' + m + '-' + day;
}
function shiftMonthKey(monthKey, delta){
  var parts = String(monthKey || todayMonthKey()).split('-').map(Number);
  var dt = new Date(parts[0] || 2026, ((parts[1] || 1) - 1) + delta, 1);
  return dt.getFullYear() + '-' + String(dt.getMonth() + 1).padStart(2, '0');
}
function getWeekDateKeys(anchorDateKey){
  var parts = String(anchorDateKey || todayLocalKey()).split('-').map(Number);
  var dt = new Date(parts[0] || 2026, (parts[1] || 1) - 1, parts[2] || 1);
  var dow = dt.getDay();
  var diffToMon = (dow === 0) ? -6 : (1 - dow);
  var mon = new Date(dt.getFullYear(), dt.getMonth(), dt.getDate() + diffToMon);
  var out = [];
  for(var i=0;i<7;i++){
    var cur = new Date(mon.getFullYear(), mon.getMonth(), mon.getDate() + i);
    out.push(cur.getFullYear() + '-' + String(cur.getMonth() + 1).padStart(2, '0') + '-' + String(cur.getDate()).padStart(2, '0'));
  }
  return out;
}
function getMonthDateKeys(monthKey){
  var parts = String(monthKey || todayMonthKey()).split('-').map(Number);
  var y = parts[0] || 2026;
  var m = (parts[1] || 1) - 1;
  var lastDay = new Date(y, m + 1, 0).getDate();
  var mm = String(m + 1).padStart(2, '0');
  var out = [];
  for(var d=1;d<=lastDay;d++){
    out.push(y + '-' + mm + '-' + String(d).padStart(2, '0'));
  }
  return out;
}
var ID_MONTHS = ['Januari','Februari','Maret','April','Mei','Juni','Juli','Agustus','September','Oktober','November','Desember'];
var ID_MONTHS_SHORT = ['Jan','Feb','Mar','Apr','Mei','Jun','Jul','Agu','Sep','Okt','Nov','Des'];
function formatShortDateId(dk){
  var p = String(dk || '').split('-').map(Number);
  if(p.length !== 3) return dk || '-';
  return String(p[2]).padStart(2,'0') + ' ' + (ID_MONTHS_SHORT[(p[1]||1)-1] || p[1]);
}
function formatLongDateId(dk){
  var p = String(dk || '').split('-').map(Number);
  if(p.length !== 3) return dk || '-';
  return String(p[2]).padStart(2,'0') + ' ' + (ID_MONTHS[(p[1]||1)-1] || p[1]) + ' ' + p[0];
}
function formatMonthYearId(mk){
  var p = String(mk || '').split('-').map(Number);
  if(p.length < 2) return mk || '-';
  return (ID_MONTHS[(p[1]||1)-1] || p[1]) + ' ' + p[0];
}
function findHolidayForDate(dateKey, holidays, settings){
  var list = holidays || [];
  for(var i=0;i<list.length;i++){
    if(list[i] && list[i].dateKey === dateKey) return list[i];
  }
  var parts = String(dateKey || '').split('-').map(Number);
  if(parts.length === 3){
    var dt = new Date(parts[0], parts[1] - 1, parts[2]);
    var dow = dt.getDay();
    var cfg = settings || {};
    if(dow === 5 && cfg.fridayHoliday === true){
      return { dateKey: dateKey, title: 'Libur Mingguan (Jumat)', category: 'SEKOLAH' };
    }
    if(dow === 6 && cfg.saturdayHoliday !== false){
      return { dateKey: dateKey, title: 'Libur Akhir Pekan (Sabtu)', category: 'SEKOLAH' };
    }
    if(dow === 0 && cfg.sundayHoliday !== false){
      return { dateKey: dateKey, title: 'Libur Akhir Pekan (Minggu)', category: 'SEKOLAH' };
    }
  }
  return null;
}

var CFG_STORAGE_KEY = 'absenku_cfg_v1';
var ACTIVE_CFG = (function(){
  var base = Object.assign({
    ownerUid:'', serverCode:'', schoolName:'AbsenKu Server PC', adminEmail:'', apiKey:'',
    hostedWebUrl:'$DEFAULT_HOSTED_PWA_URL',
    firebase:{ apiKey:'$FIREBASE_WEB_API_KEY', authDomain:'$FIREBASE_AUTH_DOMAIN', projectId:'$FIREBASE_PROJECT_ID', appId:'$FIREBASE_APP_ID', databaseId:'$FIRESTORE_DATABASE_ID' }
  }, window.__ABSENKU_PRECONFIG__ || {});
  if(!base.firebase || !base.firebase.apiKey){
    base.firebase = { apiKey:'$FIREBASE_WEB_API_KEY', authDomain:'$FIREBASE_AUTH_DOMAIN', projectId:'$FIREBASE_PROJECT_ID', appId:'$FIREBASE_APP_ID', databaseId:'$FIRESTORE_DATABASE_ID' };
  }
  try{
    var saved = JSON.parse(localStorage.getItem(CFG_STORAGE_KEY) || 'null');
    if(saved && saved.ownerUid && !base.ownerUid) base = Object.assign(base, saved);
  }catch(_){}
  try{
    var h = location.hash || '';
    var m = h.match(/cfg=([^&]+)/);
    if(m && m[1]){
      var hashCfg = decodeBase64UrlJson(decodeURIComponent(m[1]));
      if(hashCfg){
        base = Object.assign(base, hashCfg);
        localStorage.setItem(CFG_STORAGE_KEY, JSON.stringify({
          ownerUid: base.ownerUid, serverCode: base.serverCode, schoolName: base.schoolName,
          adminEmail: base.adminEmail, apiKey: base.apiKey, hostedWebUrl: base.hostedWebUrl
        }));
      }
    } else if(base.ownerUid){
      localStorage.setItem(CFG_STORAGE_KEY, JSON.stringify({
        ownerUid: base.ownerUid, serverCode: base.serverCode, schoolName: base.schoolName,
        adminEmail: base.adminEmail, apiKey: base.apiKey, hostedWebUrl: base.hostedWebUrl
      }));
    }
  }catch(_){}
  return base;
})();

var currentDate = todayLocalKey();
var currentWeekAnchor = currentDate;
var currentMonthKey = todayMonthKey();
var recapMode = 'DAILY';
var periodSubView = 'SUMMARY';
var ep = '';
var pairingPayload = '';
var lastRenderedPayload = '';
var lastPairingInfo = null;
var qrMode = 'AUTO';
var localServerOnline = false;
var cloudLive = false;
var cloudSdk = null;
var cloudUser = null;
var cloudInitPromise = null;
var cloudInitError = '';
var cloudPermError = '';
var activeWorkspaceTab = 'SCAN';
var lastPwaCamStatus = null;
var pendingSingleStuFaceB64 = '';
var activePwaFaceStudentId = '';
var modalPwaFaceB64 = '';
var pwaWebcamStream = null;
var liveCamCustomBase = '';
try { liveCamCustomBase = localStorage.getItem('absenku_cam_base_v1') || ''; } catch(_) {}
var liveData = (ACTIVE_CFG && ACTIVE_CFG.initialSnapshot) ? ACTIVE_CFG.initialSnapshot : {
  schoolName: ACTIVE_CFG.schoolName || 'AbsenKu Server PC',
  dateKey: currentDate,
  settings: { schoolName: ACTIVE_CFG.schoolName || 'AbsenKu Server PC', startHour: 7, startMinute: 0, lateToleranceMinutes: 15, fridayHoliday: false, saturdayHoliday: true, sundayHoliday: true, breakAttendanceEnabled: true, breakReturnHour: 10, breakReturnMinute: 15, breakToleranceMinutes: 10, faceIdEnabled: false, faceMatchThreshold: 30 },
  classes: [], students: [], attendanceRaw: [], holidays: [], dailyRecaps: [], monthlyRecaps: [], commands: [], lastSyncAt: null
};

function isLoopbackUrl(u){
  return /^https?:\/\/(localhost|127\.0\.0\.1|\[::1\])(?::\d+)?(\/|$)/i.test(String(u||''));
}
function isHttpContext(){
  return location.protocol === 'http:' || location.protocol === 'https:';
}
function isLanOrNonLocalhostIp(){
  var h = String(location.hostname || '').toLowerCase();
  if(!h) return false;
  if(h === ('loc' + 'alhost')) return false;
  return /^(\d{1,3}\.){3}\d{1,3}$/.test(h) || h === '[::1]' || h === '::1';
}
function isLocalHostDomain(){
  return String(location.hostname || '').toLowerCase() === ('loc' + 'alhost');
}
function isOfficialAuthorizedHost(){
  var h = String(location.hostname || '').toLowerCase();
  return h === ('loc' + 'alhost')
    || h === '$FIREBASE_PROJECT_ID.web.app'
    || h === '$FIREBASE_AUTH_DOMAIN';
}
function getLocalhostOrigin(forceHttpPort){
  if(forceHttpPort){
    return 'http:' + '//' + 'loc' + 'alhost:' + forceHttpPort;
  }
  var proto = isHttpContext() ? location.protocol : 'http:';
  var portPart = location.port ? (':' + location.port) : '';
  return proto + '//' + 'loc' + 'alhost' + portPart;
}
function buildAutoConfigLink(){
  var originBase = (!isLoopbackUrl(location.origin) && !isLanOrNonLocalhostIp() && isHttpContext())
    ? location.origin
    : (ACTIVE_CFG.hostedWebUrl || '$DEFAULT_HOSTED_PWA_URL');
  var payload = {
    ownerUid: ACTIVE_CFG.ownerUid || '',
    serverCode: ACTIVE_CFG.serverCode || '',
    schoolName: liveData.schoolName || ACTIVE_CFG.schoolName || 'AbsenKu Server PC',
    adminEmail: ACTIVE_CFG.adminEmail || '',
    apiKey: ACTIVE_CFG.apiKey || '',
    hostedWebUrl: originBase
  };
  return originBase.replace(/\/+$/,'') + '/#cfg=' + encodeBase64UrlJson(payload);
}
function buildAuthorizedCloudUrl(){
  var curHost = String(location.hostname || '').toLowerCase();
  var fallbackDefault = '$DEFAULT_HOSTED_PWA_URL';
  var altOfficial = 'https://' + '$FIREBASE_AUTH_DOMAIN';
  var configured = String((ACTIVE_CFG && ACTIVE_CFG.hostedWebUrl) || '').trim();
  var originBase = '';
  try{
    if(configured && /^https:\/\//i.test(configured)){
      var parsed = new URL(configured);
      var ch = String(parsed.hostname || '').toLowerCase();
      if(ch && ch !== curHost && !isLoopbackUrl(configured) && !/^(\d{1,3}\.){3}\d{1,3}$/.test(ch)){
        originBase = configured.replace(/\/+$/, '');
      }
    }
  }catch(_){}
  if(!originBase){
    try{
      var defHost = new URL(fallbackDefault).hostname.toLowerCase();
      originBase = (curHost === defHost) ? altOfficial : fallbackDefault;
    }catch(_){
      originBase = fallbackDefault;
    }
  }
  var payload = {
    ownerUid: ACTIVE_CFG.ownerUid || '',
    serverCode: ACTIVE_CFG.serverCode || '',
    schoolName: liveData.schoolName || ACTIVE_CFG.schoolName || 'AbsenKu Server PC',
    adminEmail: ACTIVE_CFG.adminEmail || '',
    apiKey: ACTIVE_CFG.apiKey || '',
    hostedWebUrl: originBase
  };
  return originBase.replace(/\/+$/,'') + '/#cfg=' + encodeBase64UrlJson(payload);
}
function openAuthorizedCloudPwa(){
  var url = buildAuthorizedCloudUrl();
  window.open(url, '_blank');
}
function copyAutoConfigUrl(){
  var link = buildAutoConfigLink();
  if(navigator.clipboard){ navigator.clipboard.writeText(link).catch(function(){}); }
  toast('Link Auto-Config Sekolah disalin! Buka di PC mana saja.');
}

function setQrMode(mode){
  qrMode = mode;
  document.getElementById('tabQrAuto').className = 'qr-tab' + (mode === 'AUTO' ? ' active' : '');
  document.getElementById('tabQrSchool').className = 'qr-tab' + (mode === 'SCHOOL' ? ' active' : '');
  lastRenderedPayload = '';
  updatePairingUi(lastPairingInfo);
}

function updatePairingUi(info){
  if(info && info.endpointUrl) lastPairingInfo = info;
  var src = info || lastPairingInfo;
  var lanEp = (src && src.endpointUrl && !isLoopbackUrl(src.endpointUrl)) ? src.endpointUrl : '';
  if(!lanEp && !isLoopbackUrl(window.location.origin) && localServerOnline){
    lanEp = window.location.origin + '/api/attendance';
  }
  var schoolQr = (ACTIVE_CFG && ACTIVE_CFG.serverCode) ? ('ABSENKU_SERVER:' + ACTIVE_CFG.serverCode) : '';
  var chosenPayload = '';
  var chosenDisplay = '';
  var hintText = '';

  if(qrMode === 'SCHOOL' && schoolQr){
    chosenPayload = schoolQr;
    chosenDisplay = 'Kode Sekolah: ' + ACTIVE_CFG.serverCode;
    hintText = 'QR Gabung Sekolah (Bisa discan HP Guru & Admin):';
  } else if(lanEp){
    chosenPayload = (src && src.qrPayload && !isLoopbackUrl(src.endpointUrl)) ? src.qrPayload : lanEp;
    chosenDisplay = lanEp;
    hintText = (src && src.modeLabel) ? (src.modeLabel + ':') : 'Endpoint LAN / Tunnel Server PC:';
  } else if(schoolQr){
    chosenPayload = schoolQr;
    chosenDisplay = 'Kode Sekolah: ' + ACTIVE_CFG.serverCode + (cloudLive ? ' (Cloud Online Live)' : '');
    hintText = 'QR Sekolah Terkoneksi Otomatis (Scan dari HP Guru/Admin):';
  } else {
    chosenPayload = buildAutoConfigLink();
    chosenDisplay = chosenPayload;
    hintText = 'Link Dashboard Online (Buka / Scan):';
  }

  ep = chosenDisplay;
  pairingPayload = chosenPayload;
  document.getElementById('endpointUrl').textContent = chosenDisplay || '-';
  document.getElementById('qrEndpointLarge').textContent = chosenDisplay || '-';
  document.getElementById('epModeHint').textContent = hintText;
  document.getElementById('qrPcLabel').textContent = lanEp && qrMode !== 'SCHOOL'
    ? ('PC: ' + ((src && src.pcName) || 'Server PC'))
    : (ACTIVE_CFG.serverCode ? ('Sekolah: ' + ACTIVE_CFG.serverCode) : 'Scan QR AbsenKu');

  if(pairingPayload && pairingPayload !== lastRenderedPayload){
    lastRenderedPayload = pairingPayload;
    var svg = QrMini.toSvg(pairingPayload);
    document.getElementById('pairingQr').innerHTML = svg;
    document.getElementById('pairingQrLarge').innerHTML = svg;
  }
}

function openQrModal(){
  updatePairingUi(lastPairingInfo);
  if(localServerOnline) fetchPairingInfo();
  document.getElementById('qrModal').style.display='flex';
}
function closeQrModal(e){
  if(!e || e.target.id==='qrModal') document.getElementById('qrModal').style.display='none';
}

function fetchPairingInfo(){
  if(!isHttpContext()) return;
  fetch('/api/pairing-info').then(function(r){
    if(!r.ok) throw new Error('no-local');
    return r.json();
  }).then(function(info){
    if(info && (info.pcName || info.endpointUrl !== undefined)){
      localServerOnline = true;
      updatePairingUi(info);
    }
  }).catch(function(){
    localServerOnline = false;
    updatePairingUi(null);
  });
}

function copyEndpoint(){
  if(!ep){ return; }
  if(navigator.clipboard){ navigator.clipboard.writeText(ep).catch(function(){}); }
  toast('Disalin: ' + ep);
}
function toast(m){ var t=document.getElementById('toast'); t.textContent=m; t.style.display='block'; setTimeout(function(){t.style.display='none';},4000); }
function escH(v){ return String(v==null?'':v).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;'); }
function escXml(v){ return String(v==null?'':v).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;'); }

function setRecapMode(mode){
  recapMode = mode || 'DAILY';
  if(recapMode === 'DAILY' && periodSubView === 'MATRIX') periodSubView = 'SUMMARY';
  document.getElementById('modeDaily').className = 'mode-tab' + (recapMode === 'DAILY' ? ' active' : '');
  document.getElementById('modeWeekly').className = 'mode-tab' + (recapMode === 'WEEKLY' ? ' active' : '');
  document.getElementById('modeMonthly').className = 'mode-tab' + (recapMode === 'MONTHLY' ? ' active' : '');
  document.getElementById('navDailyGroup').style.display = (recapMode === 'DAILY') ? 'flex' : 'none';
  document.getElementById('navWeeklyGroup').style.display = (recapMode === 'WEEKLY') ? 'flex' : 'none';
  document.getElementById('navMonthlyGroup').style.display = (recapMode === 'MONTHLY') ? 'flex' : 'none';
  document.getElementById('subTabMatrix').style.display = (recapMode === 'DAILY') ? 'none' : 'inline-block';
  recomputeAndRender();
}
function setPeriodSubView(sub){
  periodSubView = sub || 'SUMMARY';
  document.getElementById('subTabSummary').className = 'sub-tab' + (periodSubView === 'SUMMARY' ? ' active' : '');
  document.getElementById('subTabMatrix').className = 'sub-tab' + (periodSubView === 'MATRIX' ? ' active' : '');
  document.getElementById('subTabClasses').className = 'sub-tab' + (periodSubView === 'CLASSES' ? ' active' : '');
  recomputeAndRender();
}
function jumpToDate(dateKey){
  if(!dateKey) return;
  currentDate = dateKey;
  if(recapMode !== 'DAILY') setRecapMode('DAILY');
  var dp = document.getElementById('datePicker');
  if(dp) dp.value = currentDate;
  if(cloudLive || (liveData && liveData.attendanceRaw && liveData.attendanceRaw.length > 0)){
    mergeAttendanceIntoStudents();
    recomputeAndRender();
  }
  if(localServerOnline && !cloudLive){
    load();
  }
}
function jumpToMonth(monthKey){
  if(!monthKey) return;
  currentMonthKey = monthKey;
  setRecapMode('MONTHLY');
}
function shiftDate(delta){
  var next = shiftDateKey(currentDate, delta);
  var today = todayLocalKey();
  if(next > today) next = today;
  jumpToDate(next);
}
function shiftWeek(deltaDays){
  var next = shiftDateKey(currentWeekAnchor, deltaDays);
  var today = todayLocalKey();
  if(next > today) next = today;
  currentWeekAnchor = next;
  recomputeAndRender();
}
function shiftMonth(deltaMonths){
  var next = shiftMonthKey(currentMonthKey, deltaMonths);
  var maxM = todayMonthKey();
  if(next > maxM) next = maxM;
  currentMonthKey = next;
  recomputeAndRender();
}
function onDatePickerChange(){
  var val = document.getElementById('datePicker').value;
  if(val) jumpToDate(val);
}
function onWeekPickerChange(){
  var val = document.getElementById('weekAnchorPicker').value;
  if(val){ currentWeekAnchor = val; recomputeAndRender(); }
}
function onMonthPickerChange(){
  var val = document.getElementById('monthPicker').value;
  if(val){ currentMonthKey = val; recomputeAndRender(); }
}
function resetTodayDate(){
  jumpToDate(todayLocalKey());
}
function resetCurrentWeek(){
  currentWeekAnchor = todayLocalKey();
  recomputeAndRender();
}
function resetCurrentMonth(){
  currentMonthKey = todayMonthKey();
  recomputeAndRender();
}
function setStatusFilter(val){
  var sel = document.getElementById('statusFilter');
  if(sel) sel.value = val || '';
  recomputeAndRender();
}
function toggleStatusFilter(val){
  var sel = document.getElementById('statusFilter');
  if(!sel) return;
  sel.value = (sel.value === val) ? '' : val;
  recomputeAndRender();
}

function getEffectiveAttendanceMap(raw){
  var map = {};
  (raw || []).forEach(function(r){
    if(r && r.studentId && r.dateKey){
      map[r.studentId + '|' + r.dateKey] = r;
    }
  });
  return map;
}

function mergeAttendanceIntoStudents(){
  var d = liveData || {};
  var raw = d.attendanceRaw || [];
  var hol = findHolidayForDate(currentDate, d.holidays, d.settings);
  if(!cloudLive && d.dateKey === currentDate && raw.length === 0 && d.students && d.students.length > 0){
    (d.students || []).forEach(function(s){
      if(!s.status || s.status === 'BELUM_ABSEN'){
        s.status = hol ? 'LIBUR' : 'ALFA';
      }
    });
    return;
  }
  var map = {};
  raw.forEach(function(r){
    if(r && r.dateKey === currentDate) map[r.studentId] = r;
  });
  (d.students || []).forEach(function(s){
    var rec = map[s.id];
    s.status = rec ? (rec.status || 'HADIR') : (hol ? 'LIBUR' : 'ALFA');
    s.scanMethod = rec ? (rec.scanMethod || '-') : '-';
    s.checkInTime = rec ? (rec.checkInTime || '') : '';
    s.lateMinutes = rec ? (Number(rec.lateMinutes) || 0) : 0;
    s.notes = rec ? (rec.notes || '') : '';
    s.afterBreakCheckInTime = rec ? (rec.afterBreakCheckInTime || '') : '';
    s.afterBreakStatus = rec ? (rec.afterBreakStatus || '') : '';
    s.afterBreakLateMinutes = rec ? (Number(rec.afterBreakLateMinutes) || 0) : 0;
    s.afterBreakScanMethod = rec ? (rec.afterBreakScanMethod || '') : '';
  });
}

function computePeriodRecapData(mode, anchorDate, monthKey, studentsList, classesList, raw, holidays, settings){
  var today = todayLocalKey();
  var dateKeys = (mode === 'WEEKLY') ? getWeekDateKeys(anchorDate) : getMonthDateKeys(monthKey);
  var dateSet = {};
  dateKeys.forEach(function(dk){ dateSet[dk] = true; });
  var holMap = {};
  var holidayCount = 0;
  var effectiveDates = [];
  var effectiveSet = {};
  dateKeys.forEach(function(dk){
    var h = findHolidayForDate(dk, holidays, settings);
    if(h){ holMap[dk] = h; holidayCount++; }
    if(dk <= today && !h){
      effectiveDates.push(dk);
      effectiveSet[dk] = true;
    }
  });

  var recMap = {};
  var rawList = raw || [];
  if(rawList.length > 0){
    rawList.forEach(function(r){
      if(r && r.studentId && r.dateKey && dateSet[r.dateKey]){
        recMap[r.studentId + '|' + r.dateKey] = r;
      }
    });
  } else if(liveData && liveData.dateKey && dateSet[liveData.dateKey]){
    // Fallback if only today's snapshot was synced without attendanceRaw
    (studentsList || []).forEach(function(s){
      if(s && s.id && s.status && s.status !== 'BELUM_ABSEN' && s.status !== 'LIBUR'){
        recMap[s.id + '|' + liveData.dateKey] = {
          studentId: s.id, dateKey: liveData.dateKey, status: s.status,
          scanMethod: s.scanMethod || '-', checkInTime: s.checkInTime || '',
          lateMinutes: Number(s.lateMinutes) || 0, notes: s.notes || ''
        };
      }
    });
  }

  var sortedStudents = (studentsList || []).slice().sort(function(a,b){
    var ca = String(a.className || '').toLowerCase();
    var cb = String(b.className || '').toLowerCase();
    if(ca !== cb) return ca.localeCompare(cb);
    return String(a.fullName || '').toLowerCase().localeCompare(String(b.fullName || '').toLowerCase());
  });

  var sumH = 0, sumT = 0, sumS = 0, sumI = 0, sumA = 0, sumLateMins = 0, pctAcc = 0;
  var rows = sortedStudents.map(function(stu){
    var h = 0, t = 0, sk = 0, iz = 0, al = 0, lateMins = 0;
    effectiveDates.forEach(function(dk){
      var rec = recMap[stu.id + '|' + dk];
      var st = rec ? (rec.status || 'HADIR') : 'ALFA';
      if(st === 'HADIR') h++;
      else if(st === 'TERLAMBAT'){ t++; lateMins += Number(rec.lateMinutes) || 0; }
      else if(st === 'SAKIT') sk++;
      else if(st === 'IZIN') iz++;
      else al++;
    });
    // Include attendance logged on holiday overrides
    dateKeys.forEach(function(dk){
      if(effectiveSet[dk]) return;
      var rec = recMap[stu.id + '|' + dk];
      if(!rec) return;
      if(rec.status === 'HADIR') h++;
      else if(rec.status === 'TERLAMBAT'){ t++; lateMins += Number(rec.lateMinutes) || 0; }
    });
    var effCount = effectiveDates.length;
    var pct = effCount > 0 ? Math.min(100, Math.round(((h + t) * 100) / effCount)) : 0;
    sumH += h; sumT += t; sumS += sk; sumI += iz; sumA += al; sumLateMins += lateMins; pctAcc += pct;
    return {
      student: stu, hadir: h, terlambat: t, sakit: sk, izin: iz, alfa: al,
      totalLateMinutes: lateMins, effectiveDays: effCount, attendancePercentage: pct
    };
  });

  var avgPct = rows.length > 0 ? Math.round(pctAcc / rows.length) : 0;
  var periodLabel = (mode === 'WEEKLY')
    ? (formatShortDateId(dateKeys[0]) + ' - ' + formatLongDateId(dateKeys[dateKeys.length - 1]))
    : formatMonthYearId(monthKey);
  var filePeriodKey = (mode === 'WEEKLY')
    ? (dateKeys[0] + '_sd_' + dateKeys[dateKeys.length - 1])
    : monthKey;

  var teacherByClass = {};
  (classesList || []).forEach(function(c){
    if(c && c.name) teacherByClass[c.name] = c.homeroomTeacher || '-';
  });
  var byClass = {};
  rows.forEach(function(r){
    var cn = r.student.className || 'Tanpa Kelas';
    if(!byClass[cn]){
      byClass[cn] = {
        className: cn, homeroomTeacher: teacherByClass[cn] || '-',
        studentCount: 0, effectiveDays: effectiveDates.length,
        hadir: 0, terlambat: 0, sakit: 0, izin: 0, alfa: 0, pctSum: 0
      };
    }
    var b = byClass[cn];
    b.studentCount++;
    b.hadir += r.hadir; b.terlambat += r.terlambat; b.sakit += r.sakit; b.izin += r.izin; b.alfa += r.alfa;
    b.pctSum += r.attendancePercentage;
  });
  var classRows = Object.keys(byClass).sort().map(function(cn){
    var b = byClass[cn];
    b.attendanceRate = b.studentCount > 0 ? Math.round(b.pctSum / b.studentCount) : 0;
    return b;
  });

  return {
    mode: mode,
    periodTypeLabel: (mode === 'WEEKLY') ? 'Mingguan' : 'Bulanan',
    periodLabel: periodLabel,
    filePeriodKey: filePeriodKey,
    dateKeys: dateKeys,
    effectiveDates: effectiveDates,
    holMap: holMap,
    holidayCount: holidayCount,
    recMap: recMap,
    today: today,
    rows: rows,
    classRows: classRows,
    totals: {
      students: rows.length, hadir: sumH, terlambat: sumT,
      sakit: sumS, izin: sumI, alfa: sumA, lateMinutes: sumLateMins, avgPct: avgPct
    }
  };
}

function computeDailyClassRows(studentsList, classesList, hol){
  var teacherByClass = {};
  (classesList || []).forEach(function(c){
    if(c && c.name) teacherByClass[c.name] = c.homeroomTeacher || '-';
  });
  var byClass = {};
  (studentsList || []).forEach(function(s){
    var cn = s.className || 'Tanpa Kelas';
    if(!byClass[cn]){
      byClass[cn] = {
        className: cn, homeroomTeacher: teacherByClass[cn] || '-',
        studentCount: 0, hadir: 0, terlambat: 0, sakit: 0, izin: 0, alfa: 0
      };
    }
    var b = byClass[cn];
    b.studentCount++;
    var st = (s.status === 'BELUM_ABSEN' || !s.status) ? (hol ? 'LIBUR' : 'ALFA') : s.status;
    if(st === 'HADIR') b.hadir++;
    else if(st === 'TERLAMBAT') b.terlambat++;
    else if(st === 'SAKIT') b.sakit++;
    else if(st === 'IZIN') b.izin++;
    else if(st === 'ALFA') b.alfa++;
  });
  return Object.keys(byClass).sort().map(function(cn){
    var b = byClass[cn];
    b.attendanceRate = b.studentCount > 0 ? Math.round(((b.hadir + b.terlambat) * 100) / b.studentCount) : 0;
    return b;
  });
}

function populateClassFilter(students, classes){
  var sel = document.getElementById('classFilter');
  var stuSel = document.getElementById('stuClassSelect');
  var bulkSel = document.getElementById('bulkClassSelect');
  var qrSel = document.getElementById('qrPrintClassFilter');
  var names = {};
  (classes || []).forEach(function(c){ if(c && c.name) names[c.name] = true; });
  (students || []).forEach(function(s){ if(s && s.className) names[s.className] = true; });
  var sorted = Object.keys(names).sort();
  if(sel){
    var prev = sel.value;
    var opts = '<option value="">Semua Kelas</option>';
    sorted.forEach(function(n){
      opts += '<option value="'+escH(n)+'"'+(prev===n?' selected':'')+'>'+escH(n)+'</option>';
    });
    sel.innerHTML = opts;
    if(prev && !names[prev]) sel.value = '';
  }
  if(stuSel){
    var prevS = stuSel.value;
    var sOpts = '<option value="">-- Ketik Kelas Baru --</option>';
    sorted.forEach(function(n){
      sOpts += '<option value="'+escH(n)+'"'+(prevS===n?' selected':'')+'>'+escH(n)+'</option>';
    });
    stuSel.innerHTML = sOpts;
    if(prevS && names[prevS]) stuSel.value = prevS;
  }
  if(bulkSel){
    var prevB = bulkSel.value || 'ALL';
    var bOpts = '<option value="ALL">Semua Kelas (' + (students || []).length + ' siswa)</option>';
    sorted.forEach(function(n){
      bOpts += '<option value="'+escH(n)+'"'+(prevB===n?' selected':'')+'>'+escH(n)+'</option>';
    });
    bulkSel.innerHTML = bOpts;
    if(prevB !== 'ALL' && !names[prevB]) bulkSel.value = 'ALL';
  }
  if(qrSel){
    var prevQ = qrSel.value || 'ALL';
    var qOpts = '<option value="ALL">Semua Kelas</option>';
    sorted.forEach(function(n){
      qOpts += '<option value="'+escH(n)+'"'+(prevQ===n?' selected':'')+'>'+escH(n)+'</option>';
    });
    qrSel.innerHTML = qOpts;
    if(prevQ !== 'ALL' && !names[prevQ]) qrSel.value = 'ALL';
  }
}

function syncSettingsFormFromLive(cfg){
  var c = cfg || {};
  var fEl = document.getElementById('setFridayHoliday');
  if(fEl && document.activeElement !== fEl) fEl.checked = (c.fridayHoliday === true);
  var sEl = document.getElementById('setSaturdayHoliday');
  if(sEl && document.activeElement !== sEl) sEl.checked = (c.saturdayHoliday !== false);
  var mEl = document.getElementById('setSundayHoliday');
  if(mEl && document.activeElement !== mEl) mEl.checked = (c.sundayHoliday !== false);
  var bEl = document.getElementById('setBreakEnabled');
  if(bEl && document.activeElement !== bEl) bEl.checked = (c.breakAttendanceEnabled !== false);
  var bhEl = document.getElementById('setBreakHour');
  if(bhEl && document.activeElement !== bhEl) bhEl.value = (c.breakReturnHour != null ? c.breakReturnHour : 10);
  var bmEl = document.getElementById('setBreakMin');
  if(bmEl && document.activeElement !== bmEl) bmEl.value = (c.breakReturnMinute != null ? c.breakReturnMinute : 15);
  var btEl = document.getElementById('setBreakTol');
  if(btEl && document.activeElement !== btEl) btEl.value = (c.breakToleranceMinutes != null ? c.breakToleranceMinutes : 10);
  var fiEl = document.getElementById('setFaceIdEnabled');
  if(fiEl && document.activeElement !== fiEl) fiEl.checked = (c.faceIdEnabled === true);
  var ftEl = document.getElementById('setFaceMatchThreshold');
  if(ftEl && document.activeElement !== ftEl) ftEl.value = (c.faceMatchThreshold != null ? c.faceMatchThreshold : 30);
}

function getFilteredStudentsForUi(students, hol, qSearch, qClass, qStatus){
  return (students || []).filter(function(s){
    var st = (s.status === 'BELUM_ABSEN' || !s.status) ? (hol ? 'LIBUR' : 'ALFA') : s.status;
    if(qClass && s.className !== qClass) return false;
    if(qStatus === 'SAKIT_IZIN'){
      if(st !== 'SAKIT' && st !== 'IZIN') return false;
    } else if(qStatus && st !== qStatus){
      return false;
    }
    if(qSearch){
      var hay = (String(s.fullName||'') + ' ' + String(s.nis||'') + ' ' + String(s.className||'')).toLowerCase();
      if(hay.indexOf(qSearch) < 0) return false;
    }
    return true;
  });
}

function getFilteredPeriodRows(rows, qSearch, qClass, qStatus){
  return (rows || []).filter(function(r){
    var s = r.student || {};
    if(qClass && s.className !== qClass) return false;
    if(qStatus === 'HADIR' && r.hadir <= 0) return false;
    else if(qStatus === 'TERLAMBAT' && r.terlambat <= 0) return false;
    else if(qStatus === 'SAKIT_IZIN' && (r.sakit + r.izin) <= 0) return false;
    else if(qStatus === 'ALFA' && r.alfa <= 0) return false;
    if(qSearch){
      var hay = (String(s.fullName||'') + ' ' + String(s.nis||'') + ' ' + String(s.className||'')).toLowerCase();
      if(hay.indexOf(qSearch) < 0) return false;
    }
    return true;
  });
}

function recomputeAndRender(){
  var d = liveData || {};
  var today = todayLocalKey();
  var maxMonth = todayMonthKey();
  var dp = document.getElementById('datePicker');
  if(dp){ dp.max = today; dp.value = currentDate; }
  var wp = document.getElementById('weekAnchorPicker');
  if(wp){ wp.max = today; wp.value = currentWeekAnchor; }
  var mp = document.getElementById('monthPicker');
  if(mp){ mp.max = maxMonth; mp.value = currentMonthKey; }

  var btnNext = document.getElementById('btnNextDate');
  if(btnNext) btnNext.disabled = (currentDate >= today);
  var btnNextW = document.getElementById('btnNextWeek');
  if(btnNextW) btnNextW.disabled = (currentWeekAnchor >= today);
  var btnNextM = document.getElementById('btnNextMonth');
  if(btnNextM) btnNextM.disabled = (currentMonthKey >= maxMonth);

  var schoolTitle = (d.settings && d.settings.schoolName) || d.schoolName || ACTIVE_CFG.schoolName || 'AbsenKu Server PC';
  document.getElementById('schoolTitle').textContent = schoolTitle;
  document.getElementById('schoolCodeText').textContent = ACTIVE_CFG.serverCode
    ? ('Sekolah: ' + schoolTitle + ' (' + ACTIVE_CFG.serverCode + ')')
    : ('Sekolah: ' + schoolTitle);

  var students = d.students || [];
  populateClassFilter(students, d.classes || []);
  syncSettingsFormFromLive(d.settings || {});
  var qSearch = String((document.getElementById('stuSearch') || {}).value || '').trim().toLowerCase();
  var qClass = String((document.getElementById('classFilter') || {}).value || '');
  var qStatus = String((document.getElementById('statusFilter') || {}).value || '');

  ['kpiAll','kpiHadir','kpiTelat','kpiSI','kpiAlfa'].forEach(function(id){
    var el = document.getElementById(id);
    if(el) el.classList.remove('active');
  });
  if(qStatus === '') document.getElementById('kpiAll').classList.add('active');
  else if(qStatus === 'HADIR') document.getElementById('kpiHadir').classList.add('active');
  else if(qStatus === 'TERLAMBAT') document.getElementById('kpiTelat').classList.add('active');
  else if(qStatus === 'SAKIT_IZIN') document.getElementById('kpiSI').classList.add('active');
  else if(qStatus === 'ALFA') document.getElementById('kpiAlfa').classList.add('active');

  document.getElementById('syncMeta').textContent = cloudLive
    ? ('Cloud Online Live (' + (cloudUser ? cloudUser.email : '') + ')')
    : (localServerOnline ? ('Sync lokal terakhir: ' + (d.lastSyncAt || 'Aktif')) : ('Snapshot Pre-Configured Siap (' + students.length + ' siswa)'));

  if(cloudLive){
    document.getElementById('queuePill').textContent = 'Cloud Online: LIVE';
    document.getElementById('cloudBadge').textContent = 'Terhubung Cloud Live';
    document.getElementById('cloudBadge').className = 'badge';
    document.getElementById('cloudStatusText').textContent = 'Sinkron real-time sebagai ' + (cloudUser ? cloudUser.email : 'Admin') + ' dengan seluruh HP Guru & Admin.';
    document.getElementById('btnOpenCloudUrl').style.display = 'none';
  } else if(cloudPermError){
    document.getElementById('queuePill').textContent = 'Akses Ditolak';
    document.getElementById('cloudBadge').textContent = 'Akun Belum Diizinkan';
    document.getElementById('cloudBadge').className = 'badge badge-err';
    document.getElementById('cloudStatusText').textContent = cloudPermError;
  } else if(localServerOnline){
    document.getElementById('queuePill').textContent = 'Antrean Lokal: ' + (d.commands ? d.commands.length : 0);
    if(!isOfficialAuthorizedHost()){
      document.getElementById('cloudBadge').textContent = isLanOrNonLocalhostIp() ? 'Mode LAN Server PC' : 'Server PC Tersambung';
      document.getElementById('cloudBadge').className = 'badge badge-warn';
      document.getElementById('cloudStatusText').textContent = 'Tersambung ke Server PC lokal. Klik "Masuk Google Admin" (otomatis beralih ke mode aman) atau gunakan via HP Admin.';
      document.getElementById('btnOpenCloudUrl').style.display = 'inline-block';
    } else {
      document.getElementById('cloudBadge').textContent = 'Server PC Tersambung';
      document.getElementById('cloudBadge').className = 'badge';
      document.getElementById('cloudStatusText').textContent = 'Tersambung ke Server PC lokal. Klik "Masuk Google Admin" untuk sinkron Cloud langsung.';
      document.getElementById('btnOpenCloudUrl').style.display = 'none';
    }
  } else {
    document.getElementById('queuePill').textContent = ACTIVE_CFG.ownerUid ? 'Siap Cloud' : 'Mode Offline';
    document.getElementById('cloudBadge').textContent = ACTIVE_CFG.ownerUid ? 'Konfigurasi Sekolah Terpasang' : 'Mode Lokal';
    document.getElementById('cloudBadge').className = 'badge' + (ACTIVE_CFG.ownerUid ? '' : ' badge-warn');
    if(!isHttpContext() || !isOfficialAuthorizedHost()){
      document.getElementById('btnOpenCloudUrl').style.display = 'inline-block';
    } else {
      document.getElementById('btnOpenCloudUrl').style.display = 'none';
    }
  }

  var btnXlsTop = document.getElementById('btnExportExcel');
  var btnXlsRec = document.getElementById('btnRecapExcel');
  var periodBanner = document.getElementById('periodBanner');
  var holBanner = document.getElementById('holidayBanner');
  var thead = document.getElementById('recapThead');
  var tbody = document.getElementById('stuBody');

  if(recapMode === 'DAILY'){
    if(btnXlsTop) btnXlsTop.textContent = 'Excel Harian (.xls)';
    if(btnXlsRec) btnXlsRec.textContent = 'Export Excel Harian (.xls)';
    document.getElementById('dKey').textContent = 'Harian: ' + currentDate + (currentDate === today ? ' (Hari Ini)' : ' (Riwayat)');
    document.getElementById('recapSubMeta').textContent = 'Monitor absensi harian siswa, ubah status langsung, atau lihat ringkasan per kelas.';
    document.getElementById('lblKpiTotal').textContent = 'Total Siswa';
    document.getElementById('lblKpiHadir').textContent = 'Hadir';
    document.getElementById('lblKpiTelat').textContent = 'Terlambat';
    document.getElementById('lblKpiSI').textContent = 'Sakit/Izin';
    document.getElementById('lblKpiAlfa').textContent = 'Alfa';
    if(periodBanner) periodBanner.style.display = 'none';

    var hol = findHolidayForDate(currentDate, d.holidays, d.settings) || ((d.dateKey === currentDate) ? d.holiday : null);
    if(holBanner){
      if(hol){
        holBanner.style.display = 'block';
        holBanner.textContent = 'Hari Libur (' + (hol.title || 'Libur Sekolah') + ') — Siswa belum absen berstatus LIBUR.';
      } else {
        holBanner.style.display = 'none';
      }
    }

    var hadir = 0, telat = 0, sakitIzin = 0, alfa = 0;
    students.forEach(function(s){
      var st = s.status || (hol ? 'LIBUR' : 'ALFA');
      if(st === 'HADIR') hadir++;
      else if(st === 'TERLAMBAT') telat++;
      else if(st === 'SAKIT' || st === 'IZIN') sakitIzin++;
      else if(st === 'ALFA' || st === 'BELUM_ABSEN') alfa++;
    });
    var useSnapshotCounts = !cloudLive && d.dateKey === currentDate && (!d.attendanceRaw || d.attendanceRaw.length === 0) && d.totalStudents != null && !hol;
    document.getElementById('kTotal').textContent = useSnapshotCounts ? d.totalStudents : students.length;
    document.getElementById('kHadir').textContent = useSnapshotCounts && d.hadir != null ? d.hadir : hadir;
    document.getElementById('kTelat').textContent = useSnapshotCounts && d.terlambat != null ? d.terlambat : telat;
    document.getElementById('kSI').textContent = useSnapshotCounts && d.sakit != null ? (d.sakit + (d.izin || 0)) : sakitIzin;
    document.getElementById('kAlfa').textContent = useSnapshotCounts && d.alfa != null ? d.alfa : alfa;

    var filteredDaily = getFilteredStudentsForUi(students, hol, qSearch, qClass, qStatus);
    if(periodSubView === 'CLASSES'){
      thead.innerHTML = '<tr><th>No</th><th>Kelas</th><th>Wali Kelas</th><th>Total Siswa</th><th>Hadir</th><th>Telat</th><th>Sakit</th><th>Izin</th><th>Alfa</th><th>% Kehadiran</th></tr>';
      var classRowsD = computeDailyClassRows(filteredDaily, d.classes || [], hol);
      var cdh = '';
      classRowsD.forEach(function(c, idx){
        cdh += '<tr><td>'+(idx+1)+'</td><td><b>'+escH(c.className)+'</b></td><td>'+escH(c.homeroomTeacher)+'</td><td>'+c.studentCount+'</td><td style="color:#059669;font-weight:700;">'+c.hadir+'</td><td style="color:#d97706;font-weight:700;">'+c.terlambat+'</td><td>'+c.sakit+'</td><td>'+c.izin+'</td><td style="color:#e11d48;font-weight:700;">'+c.alfa+'</td><td><span class="st-pill '+(c.attendanceRate>=85?'st-HADIR':(c.attendanceRate>=65?'st-TERLAMBAT':'st-ALFA'))+'">'+c.attendanceRate+'%</span></td></tr>';
      });
      tbody.innerHTML = cdh || '<tr><td colspan="10">Belum ada data kelas/siswa pada tanggal ' + escH(currentDate) + '.</td></tr>';
    } else {
      thead.innerHTML = '<tr><th>NIS</th><th>Siswa</th><th>Kelas</th><th>Status</th><th>Jam Masuk / Istirahat</th><th>Aksi &amp; Face ID</th></tr>';
      var sh = '';
      var ms = (document.getElementById('manualSession') || {}).value || 'MORNING';
      filteredDaily.forEach(function(s){
        var st = (s.status === 'BELUM_ABSEN' || !s.status) ? (hol ? 'LIBUR' : 'ALFA') : s.status;
        var jamInfo = s.checkInTime ? ('Pagi: ' + s.checkInTime + (s.lateMinutes > 0 ? (' (+'+s.lateMinutes+'m)') : '')) : '-';
        if(s.afterBreakCheckInTime){
          var abSt = s.afterBreakStatus || 'HADIR';
          var abLate = Number(s.afterBreakLateMinutes) || 0;
          jamInfo += '<div style="font-size:11px;color:#047857;margin-top:2px;">Istirahat: <b>' + escH(s.afterBreakCheckInTime) + '</b> (' + escH(abSt) + (abLate > 0 ? (' +' + abLate + 'm') : '') + ')</div>';
        } else {
          jamInfo = escH(jamInfo);
        }
        sh += '<tr><td>'+escH(s.nis)+'</td><td><div style="display:flex;align-items:center;gap:8px;">'+pwaAvatarHtml(s)+'<div><b>'+escH(s.fullName)+'</b><div style="margin-top:2px;">'+pwaFaceStatusBadge(s)+'</div></div></div></td><td>'+escH(s.className)+'</td><td><span class="st-pill st-'+escH(st)+'">'+escH(st)+'</span></td><td>'+jamInfo+'</td><td>'+
          '<button class="btn btn-xs" onclick="sendCmd(\'MANUAL_STATUS\',{studentId:\''+escH(s.id)+'\',dateKey:\''+escH(currentDate)+'\',status:\'HADIR\',session:\''+escH(ms)+'\'})">Hadir</button> '+
          '<button class="btn btn-xs" onclick="sendCmd(\'MANUAL_STATUS\',{studentId:\''+escH(s.id)+'\',dateKey:\''+escH(currentDate)+'\',status:\'TERLAMBAT\',lateMinutes:10,session:\''+escH(ms)+'\'})">Telat</button> '+
          '<button class="btn btn-xs" onclick="sendCmd(\'MANUAL_STATUS\',{studentId:\''+escH(s.id)+'\',dateKey:\''+escH(currentDate)+'\',status:\'SAKIT\',session:\'MORNING\'})">Sakit</button> '+
          '<button class="btn btn-xs" onclick="sendCmd(\'MANUAL_STATUS\',{studentId:\''+escH(s.id)+'\',dateKey:\''+escH(currentDate)+'\',status:\'IZIN\',session:\'MORNING\'})">Izin</button> '+
          '<button class="btn btn-xs btn-d" onclick="sendCmd(\'MANUAL_STATUS\',{studentId:\''+escH(s.id)+'\',dateKey:\''+escH(currentDate)+'\',status:\'ALFA\',session:\'MORNING\'})">Alfa</button> '+
          '<button class="btn btn-xs btn-outline" onclick="openPwaFaceModal(\''+escH(s.id)+'\')">Foto</button>'+
        '</td></tr>';
      });
      tbody.innerHTML = sh || '<tr><td colspan="6">Tidak ada data siswa yang cocok pada tanggal ' + escH(currentDate) + '.</td></tr>';
    }
    renderFaceManageList();
    if(d.cameraLive) updatePwaCamStatusUi(d.cameraLive);
  } else {
    var recap = computePeriodRecapData(recapMode, currentWeekAnchor, currentMonthKey, students, d.classes || [], d.attendanceRaw || [], d.holidays || [], d.settings || {});
    if(btnXlsTop) btnXlsTop.textContent = 'Excel ' + recap.periodTypeLabel + ' (.xls)';
    if(btnXlsRec) btnXlsRec.textContent = 'Export Excel ' + recap.periodTypeLabel + ' (.xls)';
    document.getElementById('dKey').textContent = recap.periodTypeLabel + ': ' + recap.periodLabel;
    document.getElementById('recapSubMeta').textContent = 'Akumulasi akurat dari log kehadiran harian (' + recap.effectiveDates.length + ' hari efektif, ' + recap.holidayCount + ' hari libur).';
    if(holBanner) holBanner.style.display = 'none';
    if(periodBanner){
      periodBanner.style.display = 'flex';
      periodBanner.innerHTML = '<div><b>Periode ' + escH(recap.periodTypeLabel) + ':</b> ' + escH(recap.periodLabel) +
        ' &bull; <b>' + recap.effectiveDates.length + '</b> Hari Efektif &bull; <b>' + recap.holidayCount + '</b> Hari Libur</div>' +
        '<div>Rata-Rata Kehadiran: <span class="st-pill st-HADIR">' + recap.totals.avgPct + '%</span></div>';
    }

    document.getElementById('lblKpiTotal').textContent = 'Siswa (' + recap.effectiveDates.length + ' Hr Efektif)';
    document.getElementById('lblKpiHadir').textContent = 'Total Hadir';
    document.getElementById('lblKpiTelat').textContent = 'Total Terlambat';
    document.getElementById('lblKpiSI').textContent = 'Total Sakit/Izin';
    document.getElementById('lblKpiAlfa').textContent = 'Total Alfa';
    document.getElementById('kTotal').textContent = recap.totals.students;
    document.getElementById('kHadir').textContent = recap.totals.hadir;
    document.getElementById('kTelat').textContent = recap.totals.terlambat;
    document.getElementById('kSI').textContent = recap.totals.sakit + recap.totals.izin;
    document.getElementById('kAlfa').textContent = recap.totals.alfa;

    var filteredPeriod = getFilteredPeriodRows(recap.rows, qSearch, qClass, qStatus);
    if(periodSubView === 'CLASSES'){
      var filtClassRows = recap.classRows.filter(function(c){ return !qClass || c.className === qClass; });
      thead.innerHTML = '<tr><th>No</th><th>Kelas</th><th>Wali Kelas</th><th>Siswa</th><th>Efektif</th><th>Hadir</th><th>Telat</th><th>Sakit</th><th>Izin</th><th>Alfa</th><th>% Rata-rata</th></tr>';
      var cpHtml = '';
      filtClassRows.forEach(function(c, idx){
        cpHtml += '<tr><td>'+(idx+1)+'</td><td><b>'+escH(c.className)+'</b></td><td>'+escH(c.homeroomTeacher)+'</td><td>'+c.studentCount+'</td><td>'+c.effectiveDays+' hr</td><td style="color:#059669;font-weight:700;">'+c.hadir+'</td><td style="color:#d97706;font-weight:700;">'+c.terlambat+'</td><td>'+c.sakit+'</td><td>'+c.izin+'</td><td style="color:#e11d48;font-weight:700;">'+c.alfa+'</td><td><span class="st-pill '+(c.attendanceRate>=85?'st-HADIR':(c.attendanceRate>=65?'st-TERLAMBAT':'st-ALFA'))+'">'+c.attendanceRate+'%</span></td></tr>';
      });
      tbody.innerHTML = cpHtml || '<tr><td colspan="11">Belum ada data rekap kelas untuk periode ini.</td></tr>';
    } else if(periodSubView === 'MATRIX'){
      var thM = '<tr><th>No</th><th>NIS</th><th>Nama Siswa</th><th>Kelas</th>';
      recap.dateKeys.forEach(function(dk){
        var isHol = !!recap.holMap[dk];
        thM += '<th style="text-align:center;'+(isHol?'background:#fef3c7;color:#92400e;':'')+'" title="'+escH(dk)+'">'+escH(dk.slice(5))+'</th>';
      });
      thM += '</tr>';
      thead.innerHTML = thM;
      var mxHtml = '';
      filteredPeriod.forEach(function(r, idx){
        var s = r.student;
        mxHtml += '<tr><td>'+(idx+1)+'</td><td>'+escH(s.nis)+'</td><td><b>'+escH(s.fullName)+'</b></td><td>'+escH(s.className)+'</td>';
        recap.dateKeys.forEach(function(dk){
          var rec = recap.recMap[s.id + '|' + dk];
          var isHol = !!recap.holMap[dk];
          var code = '-';
          var cls = 'N';
          if(rec){
            if(rec.status === 'HADIR'){ code = 'H'; cls = 'H'; }
            else if(rec.status === 'TERLAMBAT'){ code = (rec.lateMinutes > 0 ? ('T' + rec.lateMinutes) : 'T'); cls = 'T'; }
            else if(rec.status === 'SAKIT'){ code = 'S'; cls = 'S'; }
            else if(rec.status === 'IZIN'){ code = 'I'; cls = 'I'; }
            else { code = isHol ? 'L' : 'A'; cls = isHol ? 'L' : 'A'; }
          } else if(isHol){
            code = 'L'; cls = 'L';
          } else if(dk <= recap.today){
            code = 'A'; cls = 'A';
          }
          mxHtml += '<td style="text-align:center;padding:6px 4px;"><span class="mx-cell mx-'+cls+'">'+escH(code)+'</span></td>';
        });
        mxHtml += '</tr>';
      });
      tbody.innerHTML = mxHtml || '<tr><td colspan="'+(4+recap.dateKeys.length)+'">Tidak ada siswa yang sesuai filter.</td></tr>';
    } else {
      thead.innerHTML = '<tr><th>No</th><th>NIS</th><th>Nama Siswa</th><th>Kelas</th><th>Hadir</th><th>Telat</th><th>Telat (Mnt)</th><th>Sakit</th><th>Izin</th><th>Alfa</th><th>Efektif</th><th>Kehadiran</th></tr>';
      var prHtml = '';
      filteredPeriod.forEach(function(r, idx){
        var s = r.student;
        prHtml += '<tr><td>'+(idx+1)+'</td><td>'+escH(s.nis)+'</td><td><b>'+escH(s.fullName)+'</b></td><td>'+escH(s.className)+'</td>'+
          '<td style="color:#059669;font-weight:700;">'+r.hadir+'</td>'+
          '<td style="color:#d97706;font-weight:700;">'+r.terlambat+'</td>'+
          '<td>'+r.totalLateMinutes+' mnt</td>'+
          '<td style="color:#2563eb;">'+r.sakit+'</td>'+
          '<td style="color:#0284c7;">'+r.izin+'</td>'+
          '<td style="color:#e11d48;font-weight:700;">'+r.alfa+'</td>'+
          '<td>'+r.effectiveDays+' hr</td>'+
          '<td><span class="st-pill '+(r.attendancePercentage>=85?'st-HADIR':(r.attendancePercentage>=65?'st-TERLAMBAT':'st-ALFA'))+'">'+r.attendancePercentage+'%</span></td>'+
        '</tr>';
      });
      tbody.innerHTML = prHtml || '<tr><td colspan="12">Tidak ada siswa yang cocok untuk periode ini.</td></tr>';
    }
  }

  var dh = '';
  (d.dailyRecaps || []).forEach(function(r){
    dh += '<tr class="clickable-row" onclick="jumpToDate(\''+escH(r.dateKey)+'\')"><td><b>'+escH(r.dateKey)+'</b></td><td>'+escH(r.hadirCount)+'</td><td>'+escH(r.terlambatCount)+'</td><td>'+escH(r.alfaCount)+'</td><td>'+escH(r.attendanceRate)+'%</td></tr>';
  });
  document.getElementById('dailyBody').innerHTML = dh || '<tr><td colspan="5">Kosong</td></tr>';
  var mh = '';
  (d.monthlyRecaps || []).forEach(function(m){
    mh += '<tr class="clickable-row" onclick="jumpToMonth(\''+escH(m.monthKey)+'\')"><td><b>'+escH(m.monthKey)+'</b></td><td>'+escH(m.effectiveDays)+'</td><td>'+escH(m.hadirCount)+'</td><td>'+escH(m.terlambatCount)+'</td><td>'+escH(m.attendanceRate)+'%</td></tr>';
  });
  document.getElementById('monthlyBody').innerHTML = mh || '<tr><td colspan="5">Kosong</td></tr>';
}

function buildExcelStylesXml(){
  return '<Styles>' +
    '<Style ss:ID="Default" ss:Name="Normal"><Alignment ss:Vertical="Center"/><Font ss:FontName="Calibri" ss:Size="10.5" ss:Color="#0F172A"/></Style>' +
    '<Style ss:ID="stBanner"><Alignment ss:Horizontal="Left" ss:Vertical="Center"/><Font ss:FontName="Calibri" ss:Size="14" ss:Bold="1" ss:Color="#FFFFFF"/><Interior ss:Color="#004D40" ss:Pattern="Solid"/></Style>' +
    '<Style ss:ID="stSubBanner"><Alignment ss:Horizontal="Left" ss:Vertical="Center"/><Font ss:FontName="Calibri" ss:Size="10" ss:Bold="1" ss:Color="#004D40"/><Interior ss:Color="#E6F0EC" ss:Pattern="Solid"/><Borders><Border ss:Position="Bottom" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#A7F3D0"/></Borders></Style>' +
    '<Style ss:ID="stKpi"><Alignment ss:Horizontal="Center" ss:Vertical="Center"/><Font ss:FontName="Calibri" ss:Size="10" ss:Bold="1" ss:Color="#065F46"/><Interior ss:Color="#F0FDF4" ss:Pattern="Solid"/><Borders><Border ss:Position="Bottom" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#CBD5E1"/><Border ss:Position="Left" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#CBD5E1"/><Border ss:Position="Right" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#CBD5E1"/><Border ss:Position="Top" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#CBD5E1"/></Borders></Style>' +
    '<Style ss:ID="stTh"><Alignment ss:Horizontal="Center" ss:Vertical="Center" ss:WrapText="1"/><Font ss:FontName="Calibri" ss:Size="10.5" ss:Bold="1" ss:Color="#FFFFFF"/><Interior ss:Color="#006D5B" ss:Pattern="Solid"/><Borders><Border ss:Position="Bottom" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#004D40"/><Border ss:Position="Left" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#047857"/><Border ss:Position="Right" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#047857"/><Border ss:Position="Top" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#004D40"/></Borders></Style>' +
    '<Style ss:ID="stThHol"><Alignment ss:Horizontal="Center" ss:Vertical="Center" ss:WrapText="1"/><Font ss:FontName="Calibri" ss:Size="10" ss:Bold="1" ss:Color="#92400E"/><Interior ss:Color="#FEF3C7" ss:Pattern="Solid"/><Borders><Border ss:Position="Bottom" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#F59E0B"/><Border ss:Position="Left" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#FCD34D"/><Border ss:Position="Right" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#FCD34D"/><Border ss:Position="Top" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#F59E0B"/></Borders></Style>' +
    '<Style ss:ID="stTd"><Alignment ss:Horizontal="Left" ss:Vertical="Center" ss:WrapText="1"/><Interior ss:Color="#FFFFFF" ss:Pattern="Solid"/><Borders><Border ss:Position="Bottom" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#E2E8F0"/><Border ss:Position="Left" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#E2E8F0"/><Border ss:Position="Right" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#E2E8F0"/></Borders></Style>' +
    '<Style ss:ID="stTdAlt"><Alignment ss:Horizontal="Left" ss:Vertical="Center" ss:WrapText="1"/><Interior ss:Color="#F8FAFC" ss:Pattern="Solid"/><Borders><Border ss:Position="Bottom" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#E2E8F0"/><Border ss:Position="Left" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#E2E8F0"/><Border ss:Position="Right" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#E2E8F0"/></Borders></Style>' +
    '<Style ss:ID="stNum"><Alignment ss:Horizontal="Center" ss:Vertical="Center"/><Interior ss:Color="#FFFFFF" ss:Pattern="Solid"/><Borders><Border ss:Position="Bottom" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#E2E8F0"/><Border ss:Position="Left" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#E2E8F0"/><Border ss:Position="Right" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#E2E8F0"/></Borders></Style>' +
    '<Style ss:ID="stNumAlt"><Alignment ss:Horizontal="Center" ss:Vertical="Center"/><Interior ss:Color="#F8FAFC" ss:Pattern="Solid"/><Borders><Border ss:Position="Bottom" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#E2E8F0"/><Border ss:Position="Left" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#E2E8F0"/><Border ss:Position="Right" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#E2E8F0"/></Borders></Style>' +
    '<Style ss:ID="stHADIR"><Alignment ss:Horizontal="Center" ss:Vertical="Center"/><Font ss:FontName="Calibri" ss:Size="10" ss:Bold="1" ss:Color="#166534"/><Interior ss:Color="#DCFCE7" ss:Pattern="Solid"/><Borders><Border ss:Position="Bottom" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#BBF7D0"/><Border ss:Position="Left" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#BBF7D0"/><Border ss:Position="Right" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#BBF7D0"/></Borders></Style>' +
    '<Style ss:ID="stTERLAMBAT"><Alignment ss:Horizontal="Center" ss:Vertical="Center"/><Font ss:FontName="Calibri" ss:Size="10" ss:Bold="1" ss:Color="#92400E"/><Interior ss:Color="#FEF3C7" ss:Pattern="Solid"/><Borders><Border ss:Position="Bottom" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#FDE68A"/><Border ss:Position="Left" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#FDE68A"/><Border ss:Position="Right" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#FDE68A"/></Borders></Style>' +
    '<Style ss:ID="stSAKIT"><Alignment ss:Horizontal="Center" ss:Vertical="Center"/><Font ss:FontName="Calibri" ss:Size="10" ss:Bold="1" ss:Color="#1D4ED8"/><Interior ss:Color="#DBEAFE" ss:Pattern="Solid"/><Borders><Border ss:Position="Bottom" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#BFDBFE"/><Border ss:Position="Left" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#BFDBFE"/><Border ss:Position="Right" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#BFDBFE"/></Borders></Style>' +
    '<Style ss:ID="stALFA"><Alignment ss:Horizontal="Center" ss:Vertical="Center"/><Font ss:FontName="Calibri" ss:Size="10" ss:Bold="1" ss:Color="#BE123C"/><Interior ss:Color="#FFE4E6" ss:Pattern="Solid"/><Borders><Border ss:Position="Bottom" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#FECDD3"/><Border ss:Position="Left" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#FECDD3"/><Border ss:Position="Right" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#FECDD3"/></Borders></Style>' +
    '<Style ss:ID="stLIBUR"><Alignment ss:Horizontal="Center" ss:Vertical="Center"/><Font ss:FontName="Calibri" ss:Size="10" ss:Bold="1" ss:Color="#475569"/><Interior ss:Color="#F1F5F9" ss:Pattern="Solid"/><Borders><Border ss:Position="Bottom" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#E2E8F0"/><Border ss:Position="Left" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#E2E8F0"/><Border ss:Position="Right" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#E2E8F0"/></Borders></Style>' +
    '<Style ss:ID="stFUTURE"><Alignment ss:Horizontal="Center" ss:Vertical="Center"/><Font ss:FontName="Calibri" ss:Size="10" ss:Color="#94A3B8"/><Interior ss:Color="#FFFFFF" ss:Pattern="Solid"/><Borders><Border ss:Position="Bottom" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#E2E8F0"/><Border ss:Position="Left" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#E2E8F0"/><Border ss:Position="Right" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#E2E8F0"/></Borders></Style>' +
    '<Style ss:ID="stTotal"><Alignment ss:Horizontal="Left" ss:Vertical="Center"/><Font ss:FontName="Calibri" ss:Size="10.5" ss:Bold="1" ss:Color="#004D40"/><Interior ss:Color="#E6F0EC" ss:Pattern="Solid"/><Borders><Border ss:Position="Top" ss:LineStyle="Continuous" ss:Weight="2" ss:Color="#006D5B"/><Border ss:Position="Bottom" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#006D5B"/><Border ss:Position="Left" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#CBD5E1"/><Border ss:Position="Right" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#CBD5E1"/></Borders></Style>' +
    '<Style ss:ID="stTotalNum"><Alignment ss:Horizontal="Center" ss:Vertical="Center"/><Font ss:FontName="Calibri" ss:Size="10.5" ss:Bold="1" ss:Color="#004D40"/><Interior ss:Color="#E6F0EC" ss:Pattern="Solid"/><Borders><Border ss:Position="Top" ss:LineStyle="Continuous" ss:Weight="2" ss:Color="#006D5B"/><Border ss:Position="Bottom" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#006D5B"/><Border ss:Position="Left" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#CBD5E1"/><Border ss:Position="Right" ss:LineStyle="Continuous" ss:Weight="1" ss:Color="#CBD5E1"/></Borders></Style>' +
  '</Styles>';
}
function xmlCell(val, styleId, type, mergeAcross){
  var attrs = (styleId ? (' ss:StyleID="' + styleId + '"') : '') + (mergeAcross ? (' ss:MergeAcross="' + mergeAcross + '"') : '');
  var tp = type || 'String';
  return '<Cell' + attrs + '><Data ss:Type="' + tp + '">' + escXml(val) + '</Data></Cell>';
}
function statusStyleId(st){
  if(st === 'HADIR' || st === 'H') return 'stHADIR';
  if(st === 'TERLAMBAT' || (st && String(st).charAt(0) === 'T')) return 'stTERLAMBAT';
  if(st === 'SAKIT' || st === 'IZIN' || st === 'S' || st === 'I') return 'stSAKIT';
  if(st === 'ALFA' || st === 'A') return 'stALFA';
  if(st === 'LIBUR' || st === 'L') return 'stLIBUR';
  if(st === '-') return 'stFUTURE';
  return 'stTd';
}
function pctStyleId(pct){
  if(pct >= 85) return 'stHADIR';
  if(pct >= 65) return 'stTERLAMBAT';
  return 'stALFA';
}
function buildClassSummarySheetXml(titleText, subtitleText, classRows, includeEffDays){
  var widths = includeEffDays
    ? [34, 110, 145, 76, 82, 68, 76, 66, 66, 66, 92]
    : [34, 110, 145, 82, 70, 80, 68, 68, 68, 92];
  var maxMerge = widths.length - 1;
  var cols = widths.map(function(w){ return '<Column ss:AutoFitWidth="0" ss:Width="'+w+'"/>'; }).join('');
  var rows = '';
  rows += '<Row ss:Height="28">' + xmlCell(titleText, 'stBanner', 'String', maxMerge) + '</Row>';
  rows += '<Row ss:Height="20">' + xmlCell(subtitleText, 'stSubBanner', 'String', maxMerge) + '</Row>';
  rows += '<Row ss:Height="8"/>';
  rows += '<Row ss:Height="24">' +
    xmlCell('No','stTh') + xmlCell('Kelas','stTh') + xmlCell('Wali Kelas','stTh') + xmlCell('Total Siswa','stTh') +
    (includeEffDays ? xmlCell('Hari Efektif','stTh') : '') +
    xmlCell('Hadir','stTh') + xmlCell('Terlambat','stTh') + xmlCell('Sakit','stTh') + xmlCell('Izin','stTh') + xmlCell('Alfa','stTh') + xmlCell('Kehadiran (%)','stTh') +
  '</Row>';
  var tStu=0, tH=0, tT=0, tS=0, tI=0, tA=0, pctSum=0;
  classRows.forEach(function(c, idx){
    var alt = (idx % 2 === 1);
    var tdS = alt ? 'stTdAlt' : 'stTd';
    var numS = alt ? 'stNumAlt' : 'stNum';
    tStu += c.studentCount; tH += c.hadir; tT += c.terlambat; tS += c.sakit; tI += c.izin; tA += c.alfa; pctSum += c.attendanceRate;
    rows += '<Row ss:Height="20">' +
      xmlCell(idx + 1, numS, 'Number') +
      xmlCell(c.className, tdS, 'String') +
      xmlCell(c.homeroomTeacher || '-', tdS, 'String') +
      xmlCell(c.studentCount, numS, 'Number') +
      (includeEffDays ? xmlCell(c.effectiveDays || 0, numS, 'Number') : '') +
      xmlCell(c.hadir, numS, 'Number') +
      xmlCell(c.terlambat, numS, 'Number') +
      xmlCell(c.sakit, numS, 'Number') +
      xmlCell(c.izin, numS, 'Number') +
      xmlCell(c.alfa, numS, 'Number') +
      xmlCell(c.attendanceRate + '%', pctStyleId(c.attendanceRate), 'String') +
    '</Row>';
  });
  var avgC = classRows.length > 0 ? Math.round(pctSum / classRows.length) : 0;
  rows += '<Row ss:Height="22">' +
    xmlCell('', 'stTotal') + xmlCell('TOTAL / RATA-RATA', 'stTotal') + xmlCell(classRows.length + ' Kelas', 'stTotal') +
    xmlCell(tStu, 'stTotalNum', 'Number') +
    (includeEffDays ? xmlCell('-', 'stTotalNum', 'String') : '') +
    xmlCell(tH, 'stTotalNum', 'Number') + xmlCell(tT, 'stTotalNum', 'Number') +
    xmlCell(tS, 'stTotalNum', 'Number') + xmlCell(tI, 'stTotalNum', 'Number') +
    xmlCell(tA, 'stTotalNum', 'Number') + xmlCell(avgC + '%', 'stTotalNum', 'String') +
  '</Row>';
  return '<Worksheet ss:Name="Ringkasan Kelas"><Table>' + cols + rows + '</Table></Worksheet>';
}

function buildStyledExcelWorkbook(d){
  var schoolName = (d.settings && d.settings.schoolName) || d.schoolName || ACTIVE_CFG.schoolName || 'AbsenKu Server PC';
  var qClass = String((document.getElementById('classFilter') || {}).value || '');
  var studentsAll = (d.students || []).slice().sort(function(a,b){
    var ca = String(a.className || '').toLowerCase();
    var cb = String(b.className || '').toLowerCase();
    if(ca !== cb) return ca.localeCompare(cb);
    return String(a.fullName || '').toLowerCase().localeCompare(String(b.fullName || '').toLowerCase());
  });
  var studentsScoped = qClass ? studentsAll.filter(function(s){ return s.className === qClass; }) : studentsAll;

  if(recapMode === 'DAILY'){
    var dk = currentDate || todayLocalKey();
    var hol = findHolidayForDate(dk, d.holidays, d.settings) || ((d.dateKey === dk) ? d.holiday : null);
    var cfg = d.settings || {};
    var schedInfo = hol
      ? ('Status Hari: LIBUR (' + (hol.title || 'Libur Sekolah') + ')')
      : ('Jam Masuk: ' + String(cfg.startHour||7).padStart(2,'0') + ':' + String(cfg.startMinute||0).padStart(2,'0') + ' (Toleransi ' + (cfg.lateToleranceMinutes||15) + ' menit)');
    var hadir=0, telat=0, sakit=0, izin=0, alfa=0, totalLate=0;
    var rows = '';
    studentsScoped.forEach(function(s, idx){
      var st = (s.status === 'BELUM_ABSEN' || !s.status) ? (hol ? 'LIBUR' : 'ALFA') : s.status;
      var late = Number(s.lateMinutes) || 0;
      if(st === 'HADIR') hadir++;
      else if(st === 'TERLAMBAT'){ telat++; totalLate += late; }
      else if(st === 'SAKIT') sakit++;
      else if(st === 'IZIN') izin++;
      else if(st === 'ALFA') alfa++;
      var alt = (idx % 2 === 1);
      var tdS = alt ? 'stTdAlt' : 'stTd';
      var numS = alt ? 'stNumAlt' : 'stNum';
      rows += '<Row ss:Height="20">' +
        xmlCell(idx + 1, numS, 'Number') +
        xmlCell(dk, numS, 'String') +
        xmlCell(s.nis || '-', numS, 'String') +
        xmlCell(s.fullName || '-', tdS, 'String') +
        xmlCell(s.className || '-', tdS, 'String') +
        xmlCell(st, statusStyleId(st), 'String') +
        xmlCell(s.scanMethod || '-', numS, 'String') +
        xmlCell(s.checkInTime || '-', numS, 'String') +
        xmlCell(late, numS, 'Number') +
        xmlCell(s.afterBreakCheckInTime || '-', numS, 'String') +
        xmlCell(s.afterBreakStatus || '-', s.afterBreakStatus ? statusStyleId(s.afterBreakStatus) : numS, 'String') +
        xmlCell(s.notes || '', tdS, 'String') +
      '</Row>';
    });
    var rate = studentsScoped.length > 0 ? Math.round(((hadir + telat) * 100) / studentsScoped.length) : 0;
    var widths = [34, 86, 86, 175, 96, 102, 78, 76, 98, 84, 96, 165];
    var cols = widths.map(function(w){ return '<Column ss:AutoFitWidth="0" ss:Width="'+w+'"/>'; }).join('');
    var topXml = '';
    topXml += '<Row ss:Height="28">' + xmlCell('REKAP ABSENSI HARIAN SISWA — ' + schoolName.toUpperCase(), 'stBanner', 'String', 11) + '</Row>';
    topXml += '<Row ss:Height="20">' + xmlCell('Tanggal: ' + formatLongDateId(dk) + '  |  ' + schedInfo + (qClass ? ('  |  Filter Kelas: ' + qClass) : ''), 'stSubBanner', 'String', 11) + '</Row>';
    topXml += '<Row ss:Height="21">' +
      xmlCell('Total Siswa: ' + studentsScoped.length, 'stKpi', 'String', 1) +
      xmlCell('Hadir: ' + hadir, 'stKpi', 'String', 1) +
      xmlCell('Terlambat: ' + telat, 'stKpi', 'String', 1) +
      xmlCell('Sakit/Izin: ' + (sakit + izin), 'stKpi', 'String', 1) +
      xmlCell((hol ? 'Status: LIBUR' : ('Alfa: ' + alfa + ' | Hadir: ' + rate + '%')), 'stKpi', 'String', 3) +
    '</Row>';
    topXml += '<Row ss:Height="8"/>';
    topXml += '<Row ss:Height="24">' +
      xmlCell('No','stTh') + xmlCell('Tanggal','stTh') + xmlCell('NIS','stTh') + xmlCell('Nama Siswa','stTh') + xmlCell('Kelas','stTh') +
      xmlCell('Status Kehadiran','stTh') + xmlCell('Metode','stTh') + xmlCell('Jam Masuk','stTh') + xmlCell('Terlambat (Mnt)','stTh') +
      xmlCell('Jam Istirahat','stTh') + xmlCell('Status Istirahat','stTh') + xmlCell('Catatan','stTh') +
    '</Row>';
    var footXml = '<Row ss:Height="22">' +
      xmlCell('','stTotal') + xmlCell('TOTAL','stTotal') + xmlCell(studentsScoped.length + ' Siswa','stTotalNum') +
      xmlCell('Hadir: '+hadir+' | Telat: '+telat+' | Sakit: '+sakit+' | Izin: '+izin+' | Alfa: '+alfa,'stTotal','String',3) +
      xmlCell(rate + '%','stTotalNum') + xmlCell(totalLate,'stTotalNum','Number') + xmlCell('','stTotal','String',2) +
    '</Row>';
    var sheet1 = '<Worksheet ss:Name="Rekap Harian"><Table>' + cols + topXml + rows + footXml + '</Table></Worksheet>';
    var classRowsD = computeDailyClassRows(studentsScoped, d.classes || [], hol);
    var sheet2 = buildClassSummarySheetXml('RINGKASAN KEHADIRAN PER KELAS — ' + schoolName.toUpperCase(), 'Tanggal: ' + formatLongDateId(dk), classRowsD, false);
    return {
      fileName: 'Rekap_Harian_AbsenKu_' + dk + (qClass ? ('_' + qClass.replace(/[^A-Za-z0-9_-]/g,'_')) : '') + '.xls',
      xml: '<?xml version="1.0" encoding="UTF-8"?><?mso-application progid="Excel.Sheet"?><Workbook xmlns="urn:schemas-microsoft-com:office:spreadsheet" xmlns:ss="urn:schemas-microsoft-com:office:spreadsheet">' + buildExcelStylesXml() + sheet1 + sheet2 + '</Workbook>'
    };
  }

  var recap = computePeriodRecapData(recapMode, currentWeekAnchor, currentMonthKey, studentsScoped, d.classes || [], d.attendanceRaw || [], d.holidays || [], d.settings || {});
  var pWidths = [34, 130, 86, 175, 96, 62, 74, 96, 60, 60, 60, 78, 92];
  var pCols = pWidths.map(function(w){ return '<Column ss:AutoFitWidth="0" ss:Width="'+w+'"/>'; }).join('');
  var pTop = '';
  pTop += '<Row ss:Height="28">' + xmlCell('REKAP ABSENSI ' + recap.periodTypeLabel.toUpperCase() + ' SISWA — ' + schoolName.toUpperCase(), 'stBanner', 'String', 12) + '</Row>';
  pTop += '<Row ss:Height="20">' + xmlCell('Periode: ' + recap.periodLabel + '  |  Hari Efektif: ' + recap.effectiveDates.length + ' hari  |  Hari Libur: ' + recap.holidayCount + ' hari' + (qClass ? ('  |  Filter Kelas: ' + qClass) : ''), 'stSubBanner', 'String', 12) + '</Row>';
  pTop += '<Row ss:Height="21">' +
    xmlCell('Siswa: ' + recap.totals.students, 'stKpi', 'String', 1) +
    xmlCell('Hadir: ' + recap.totals.hadir, 'stKpi', 'String', 1) +
    xmlCell('Terlambat: ' + recap.totals.terlambat + ' (' + recap.totals.lateMinutes + ' mnt)', 'stKpi', 'String', 2) +
    xmlCell('Sakit: ' + recap.totals.sakit + ' | Izin: ' + recap.totals.izin, 'stKpi', 'String', 2) +
    xmlCell('Alfa: ' + recap.totals.alfa, 'stKpi', 'String', 1) +
    xmlCell('Rata-Rata Kehadiran: ' + recap.totals.avgPct + '%', 'stKpi', 'String', 1) +
  '</Row>';
  pTop += '<Row ss:Height="8"/>';
  pTop += '<Row ss:Height="24">' +
    xmlCell('No','stTh') + xmlCell('Periode','stTh') + xmlCell('NIS','stTh') + xmlCell('Nama Siswa','stTh') + xmlCell('Kelas','stTh') +
    xmlCell('Hadir','stTh') + xmlCell('Terlambat','stTh') + xmlCell('Total Telat (Mnt)','stTh') + xmlCell('Sakit','stTh') + xmlCell('Izin','stTh') +
    xmlCell('Alfa','stTh') + xmlCell('Hari Efektif','stTh') + xmlCell('Kehadiran (%)','stTh') +
  '</Row>';
  var pRows = '';
  recap.rows.forEach(function(r, idx){
    var s = r.student;
    var alt = (idx % 2 === 1);
    var tdS = alt ? 'stTdAlt' : 'stTd';
    var numS = alt ? 'stNumAlt' : 'stNum';
    pRows += '<Row ss:Height="20">' +
      xmlCell(idx + 1, numS, 'Number') +
      xmlCell(recap.periodLabel, tdS, 'String') +
      xmlCell(s.nis || '-', numS, 'String') +
      xmlCell(s.fullName || '-', tdS, 'String') +
      xmlCell(s.className || '-', tdS, 'String') +
      xmlCell(r.hadir, numS, 'Number') +
      xmlCell(r.terlambat, numS, 'Number') +
      xmlCell(r.totalLateMinutes, numS, 'Number') +
      xmlCell(r.sakit, numS, 'Number') +
      xmlCell(r.izin, numS, 'Number') +
      xmlCell(r.alfa, numS, 'Number') +
      xmlCell(r.effectiveDays, numS, 'Number') +
      xmlCell(r.attendancePercentage + '%', pctStyleId(r.attendancePercentage), 'String') +
    '</Row>';
  });
  var pFoot = '<Row ss:Height="22">' +
    xmlCell('','stTotal') + xmlCell('TOTAL / RATA-RATA','stTotal','String',3) + xmlCell(recap.rows.length + ' Siswa','stTotalNum') +
    xmlCell(recap.totals.hadir,'stTotalNum','Number') + xmlCell(recap.totals.terlambat,'stTotalNum','Number') + xmlCell(recap.totals.lateMinutes,'stTotalNum','Number') +
    xmlCell(recap.totals.sakit,'stTotalNum','Number') + xmlCell(recap.totals.izin,'stTotalNum','Number') + xmlCell(recap.totals.alfa,'stTotalNum','Number') +
    xmlCell(recap.effectiveDates.length,'stTotalNum','Number') + xmlCell(recap.totals.avgPct + '%','stTotalNum') +
  '</Row>';
  var sheetSummary = '<Worksheet ss:Name="Rekap ' + recap.periodTypeLabel + '"><Table>' + pCols + pTop + pRows + pFoot + '</Table></Worksheet>';

  var mCols = '<Column ss:AutoFitWidth="0" ss:Width="34"/><Column ss:AutoFitWidth="0" ss:Width="86"/><Column ss:AutoFitWidth="0" ss:Width="175"/><Column ss:AutoFitWidth="0" ss:Width="96"/>';
  recap.dateKeys.forEach(function(){ mCols += '<Column ss:AutoFitWidth="0" ss:Width="44"/>'; });
  var mMerge = 3 + recap.dateKeys.length;
  var mTop = '';
  mTop += '<Row ss:Height="28">' + xmlCell('MATRIKS KEHADIRAN HARIAN (' + recap.periodTypeLabel.toUpperCase() + ': ' + recap.periodLabel + ') — ' + schoolName.toUpperCase(), 'stBanner', 'String', mMerge) + '</Row>';
  mTop += '<Row ss:Height="20">' + xmlCell('Keterangan Kode: H = Hadir  |  T = Terlambat  |  S = Sakit  |  I = Izin  |  A = Alfa  |  L = Libur  |  - = Belum Terlewati', 'stSubBanner', 'String', mMerge) + '</Row>';
  mTop += '<Row ss:Height="8"/>';
  var mHdr = '<Row ss:Height="24">' + xmlCell('No','stTh') + xmlCell('NIS','stTh') + xmlCell('Nama Siswa','stTh') + xmlCell('Kelas','stTh');
  recap.dateKeys.forEach(function(dk){
    mHdr += xmlCell(dk.slice(5), recap.holMap[dk] ? 'stThHol' : 'stTh');
  });
  mHdr += '</Row>';
  var mRows = '';
  recap.rows.forEach(function(r, idx){
    var s = r.student;
    var alt = (idx % 2 === 1);
    var tdS = alt ? 'stTdAlt' : 'stTd';
    var numS = alt ? 'stNumAlt' : 'stNum';
    mRows += '<Row ss:Height="20">' + xmlCell(idx + 1, numS, 'Number') + xmlCell(s.nis || '-', numS, 'String') + xmlCell(s.fullName || '-', tdS, 'String') + xmlCell(s.className || '-', tdS, 'String');
    recap.dateKeys.forEach(function(dk){
      var rec = recap.recMap[s.id + '|' + dk];
      var isHol = !!recap.holMap[dk];
      var code = '-';
      if(rec){
        if(rec.status === 'HADIR') code = 'H';
        else if(rec.status === 'TERLAMBAT') code = rec.lateMinutes > 0 ? ('T(' + rec.lateMinutes + 'm)') : 'T';
        else if(rec.status === 'SAKIT') code = 'S';
        else if(rec.status === 'IZIN') code = 'I';
        else code = isHol ? 'L' : 'A';
      } else if(isHol){
        code = 'L';
      } else if(dk <= recap.today){
        code = 'A';
      }
      mRows += xmlCell(code, statusStyleId(code), 'String');
    });
    mRows += '</Row>';
  });
  var sheetMatrix = '<Worksheet ss:Name="Matriks Harian"><Table>' + mCols + mTop + mHdr + mRows + '</Table></Worksheet>';
  var sheetClasses = buildClassSummarySheetXml('RINGKASAN PER KELAS (' + recap.periodTypeLabel.toUpperCase() + ') — ' + schoolName.toUpperCase(), 'Periode: ' + recap.periodLabel + '  |  Hari Efektif: ' + recap.effectiveDates.length + ' hari', recap.classRows, true);

  return {
    fileName: 'Rekap_' + recap.periodTypeLabel + '_AbsenKu_' + recap.filePeriodKey + (qClass ? ('_' + qClass.replace(/[^A-Za-z0-9_-]/g,'_')) : '') + '.xls',
    xml: '<?xml version="1.0" encoding="UTF-8"?><?mso-application progid="Excel.Sheet"?><Workbook xmlns="urn:schemas-microsoft-com:office:spreadsheet" xmlns:ss="urn:schemas-microsoft-com:office:spreadsheet">' + buildExcelStylesXml() + sheetSummary + sheetMatrix + sheetClasses + '</Workbook>'
  };
}

function downloadBlobFile(blob, fileName){
  var url = URL.createObjectURL(blob);
  var a = document.createElement('a');
  a.href = url;
  a.download = fileName;
  document.body.appendChild(a);
  a.click();
  setTimeout(function(){
    if(a.parentNode) a.parentNode.removeChild(a);
    URL.revokeObjectURL(url);
  }, 800);
}

function parseDownloadName(resp, fallbackName){
  try {
    var cd = resp.headers.get('content-disposition') || '';
    var m = /filename="?([^";\n]+)"?/i.exec(cd);
    if(m && m[1]) return m[1].trim();
  } catch(e) {}
  return fallbackName;
}

async function exportExcelFile(){
  var qClass = String((document.getElementById('classFilter') || {}).value || '');
  var wb = buildStyledExcelWorkbook(liveData || {});
  if(localServerOnline && !cloudLive){
    var mParam = recapMode === 'WEEKLY' ? 'weekly' : (recapMode === 'MONTHLY' ? 'monthly' : 'daily');
    var dParam = recapMode === 'WEEKLY' ? currentWeekAnchor : (currentDate || todayLocalKey());
    var url = '/api/export.xls?mode=' + encodeURIComponent(mParam) + '&date=' + encodeURIComponent(dParam) + '&month=' + encodeURIComponent(currentMonthKey || todayMonthKey()) + (qClass ? ('&class=' + encodeURIComponent(qClass)) : '');
    try {
      var r = await fetch(url);
      var ct = (r.headers.get('content-type') || '').toLowerCase();
      if(r.ok && ct.indexOf('html') < 0){
        var serverBlob = await r.blob();
        var serverName = parseDownloadName(r, wb.fileName);
        downloadBlobFile(serverBlob, serverName);
        toast('Berhasil mengunduh ' + serverName);
        return;
      }
    } catch(e) {}
  }
  var blob = new Blob([wb.xml], { type: 'application/vnd.ms-excel;charset=utf-8' });
  downloadBlobFile(blob, wb.fileName);
  toast('Berhasil mengunduh ' + wb.fileName);
}

async function exportCsvFile(){
  var qClass = String((document.getElementById('classFilter') || {}).value || '');
  var d = liveData || {};
  var students = (d.students || []);
  if(qClass) students = students.filter(function(s){ return s.className === qClass; });
  var csv = '\uFEFF';
  var fileName = 'absenku_pc.csv';
  if(recapMode === 'DAILY'){
    var dk = currentDate || todayLocalKey();
    csv += 'Tanggal,NIS,Nama Siswa,Kelas,Status,Metode,Jam Masuk,Terlambat (Menit),Jam Istirahat,Status Istirahat\n';
    students.forEach(function(s){
      csv += [dk, s.nis, '"'+(s.fullName||'')+'"', '"'+(s.className||'')+'"', s.status, s.scanMethod||'-', s.checkInTime||'-', s.lateMinutes||0, s.afterBreakCheckInTime||'-', s.afterBreakStatus||'-'].join(',') + '\n';
    });
    fileName = 'Rekap_Harian_AbsenKu_' + dk + '.csv';
  } else {
    var recap = computePeriodRecapData(recapMode, currentWeekAnchor, currentMonthKey, students, d.classes || [], d.attendanceRaw || [], d.holidays || [], d.settings || {});
    csv += 'Periode,NIS,Nama Siswa,Kelas,Hadir,Terlambat,Total Telat (Menit),Sakit,Izin,Alfa,Hari Efektif,Kehadiran (%)\n';
    recap.rows.forEach(function(r){
      var s = r.student;
      csv += ['"'+recap.periodLabel+'"', s.nis, '"'+(s.fullName||'')+'"', '"'+(s.className||'')+'"', r.hadir, r.terlambat, r.totalLateMinutes, r.sakit, r.izin, r.alfa, r.effectiveDays, r.attendancePercentage+'%'].join(',') + '\n';
    });
    fileName = 'Rekap_' + recap.periodTypeLabel + '_AbsenKu_' + recap.filePeriodKey + '.csv';
  }
  if(localServerOnline && !cloudLive){
    var mParam = recapMode === 'WEEKLY' ? 'weekly' : (recapMode === 'MONTHLY' ? 'monthly' : 'daily');
    var dParam = recapMode === 'WEEKLY' ? currentWeekAnchor : (currentDate || todayLocalKey());
    var url = '/api/export.csv?mode=' + encodeURIComponent(mParam) + '&date=' + encodeURIComponent(dParam) + '&month=' + encodeURIComponent(currentMonthKey || todayMonthKey()) + (qClass ? ('&class=' + encodeURIComponent(qClass)) : '');
    try {
      var r = await fetch(url);
      var ct = (r.headers.get('content-type') || '').toLowerCase();
      if(r.ok && ct.indexOf('html') < 0){
        var serverBlob = await r.blob();
        var serverName = parseDownloadName(r, fileName);
        downloadBlobFile(serverBlob, serverName);
        toast('Berhasil mengunduh ' + serverName);
        return;
      }
    } catch(e) {}
  }
  var blob = new Blob([csv], { type: 'text/csv;charset=utf-8' });
  downloadBlobFile(blob, fileName);
  toast('Berhasil mengunduh ' + fileName);
}

async function writeAttendanceToCloud(student, dateKey, status, scanMethod, lateMinutes, notes, session){
  if(!cloudSdk || !ACTIVE_CFG.ownerUid) return false;
  var fs = cloudSdk;
  var docId = dateKey + '_' + student.id;
  var ref = fs.doc(fs.db, 'users', ACTIVE_CFG.ownerUid, 'attendance', docId);
  var nowStr = (status === 'ALFA') ? '' : new Date().toTimeString().slice(0,8);
  var snap = await fs.getDoc(ref);
  var isBreak = (session === 'AFTER_BREAK');
  if(isBreak){
    var abStatus = (status === 'TERLAMBAT') ? 'TERLAMBAT' : 'HADIR';
    var abLate = Number(lateMinutes) || 0;
    if(snap.exists()){
      await fs.updateDoc(ref, {
        studentName: student.fullName,
        nis: student.nis,
        classId: student.classId || '',
        className: student.className || '',
        afterBreakCheckInTime: nowStr,
        afterBreakStatus: abStatus,
        afterBreakLateMinutes: abLate,
        afterBreakScanMethod: scanMethod,
        updatedAt: fs.serverTimestamp()
      });
    } else {
      await fs.setDoc(ref, {
        studentId: student.id,
        studentName: student.fullName,
        nis: student.nis,
        classId: student.classId || '',
        className: student.className || '',
        dateKey: dateKey,
        status: 'HADIR',
        scanMethod: scanMethod,
        checkInTime: nowStr,
        lateMinutes: 0,
        notes: notes || 'Absen setelah istirahat',
        afterBreakCheckInTime: nowStr,
        afterBreakStatus: abStatus,
        afterBreakLateMinutes: abLate,
        afterBreakScanMethod: scanMethod,
        createdAt: fs.serverTimestamp(),
        updatedAt: fs.serverTimestamp()
      });
    }
    return true;
  }
  if(snap.exists()){
    await fs.updateDoc(ref, {
      studentName: student.fullName,
      nis: student.nis,
      classId: student.classId || '',
      className: student.className || '',
      status: status,
      scanMethod: scanMethod,
      checkInTime: nowStr,
      lateMinutes: Number(lateMinutes) || 0,
      notes: notes || '',
      updatedAt: fs.serverTimestamp()
    });
  } else {
    await fs.setDoc(ref, {
      studentId: student.id,
      studentName: student.fullName,
      nis: student.nis,
      classId: student.classId || '',
      className: student.className || '',
      dateKey: dateKey,
      status: status,
      scanMethod: scanMethod,
      checkInTime: nowStr,
      lateMinutes: Number(lateMinutes) || 0,
      notes: notes || '',
      createdAt: fs.serverTimestamp(),
      updatedAt: fs.serverTimestamp()
    });
  }
  return true;
}

async function sendCmd(action, payload){
  if(cloudLive && cloudSdk && ACTIVE_CFG.ownerUid){
    try{
      if(action === 'MANUAL_STATUS'){
        var stu = (liveData.students || []).find(function(s){ return s.id === payload.studentId; });
        if(!stu){ toast('Siswa tidak ditemukan'); return; }
        var ses = (payload.session === 'AFTER_BREAK') ? 'AFTER_BREAK' : 'MORNING';
        await writeAttendanceToCloud(stu, payload.dateKey || currentDate, payload.status || 'HADIR', 'MANUAL', payload.lateMinutes || 0, 'Diubah dari Web PC', ses);
        toast('Status ' + stu.fullName + (ses === 'AFTER_BREAK' ? ' [Setelah Istirahat]' : '') + ' (' + (payload.dateKey || currentDate) + ') diperbarui ke Cloud!');
        return;
      }
      if(action === 'SCAN'){
        var rawScan = cleanUsbPayload(payload.code || '');
        if(!rawScan){
          showScanPcFeedback('Kode QR / RFID kosong.', false, { badgeText: 'KODE KOSONG' });
          playPcScanTone(false);
          return;
        }
        var stuMatch = findPcStudentByScan(liveData.students || [], rawScan);
        if(!stuMatch){
          var notFoundMsg = 'Kartu / QR "' + rawScan + '" tidak terdaftar di daftar siswa.';
          showScanPcFeedback(notFoundMsg, false, { notFound: true, badgeText: 'TIDAK TERDAFTAR' });
          playPcScanTone(false);
          toast(notFoundMsg);
          return;
        }
        var scanDate = todayLocalKey();
        var scanSes = (payload.session === 'AFTER_BREAK') ? 'AFTER_BREAK' : 'MORNING';
        var methodStr = String(payload.method || 'QR').toUpperCase();
        var existingRec = (liveData.attendanceRaw || []).find(function(r){ return r && r.dateKey === scanDate && r.studentId === stuMatch.id; });
        if(scanSes === 'AFTER_BREAK' && existingRec && existingRec.afterBreakCheckInTime){
          var brSt = existingRec.afterBreakStatus || 'HADIR';
          var brLate = Number(existingRec.afterBreakLateMinutes) || 0;
          var brMsg = 'SUDAH ABSEN ISTIRAHAT: ' + stuMatch.fullName + ' (' + brSt + ' pukul ' + existingRec.afterBreakCheckInTime + ')';
          showScanPcFeedback(brMsg, true, {
            alreadyCheckedIn: true, studentName: stuMatch.fullName, nis: stuMatch.nis, className: stuMatch.className || '',
            status: brSt, checkInTime: existingRec.afterBreakCheckInTime, lateMinutes: brLate, method: methodStr,
            sessionLabel: 'Setelah Istirahat', badgeText: 'SUDAH ABSEN ISTIRAHAT'
          });
          playPcScanTone(true);
          toast(brMsg);
          return;
        }
        if(scanSes !== 'AFTER_BREAK' && existingRec && existingRec.status && String(existingRec.status).toUpperCase() !== 'ALFA'){
          var exSt = String(existingRec.status).toUpperCase();
          var exTime = existingRec.checkInTime || '-';
          var exLate = Number(existingRec.lateMinutes) || 0;
          var exMsg = 'SUDAH ABSEN HARI INI: ' + stuMatch.fullName + ' (' + exSt + (existingRec.checkInTime ? (' pukul ' + existingRec.checkInTime) : '') + ')';
          showScanPcFeedback(exMsg, true, {
            alreadyCheckedIn: true, studentName: stuMatch.fullName, nis: stuMatch.nis, className: stuMatch.className || '',
            status: exSt, checkInTime: exTime, lateMinutes: exLate, method: methodStr,
            sessionLabel: 'Masuk Pagi', badgeText: 'SUDAH ABSEN'
          });
          playPcScanTone(true);
          toast(exMsg);
          return;
        }
        var cfg = liveData.settings || {};
        var now = new Date();
        var curMin = now.getHours() * 60 + now.getMinutes();
        var startMin = scanSes === 'AFTER_BREAK'
          ? ((Number(cfg.breakReturnHour != null ? cfg.breakReturnHour : 10)) * 60 + (Number(cfg.breakReturnMinute != null ? cfg.breakReturnMinute : 15)))
          : ((Number(cfg.startHour != null ? cfg.startHour : 7)) * 60 + (Number(cfg.startMinute != null ? cfg.startMinute : 0)));
        var tol = scanSes === 'AFTER_BREAK'
          ? (Number(cfg.breakToleranceMinutes != null ? cfg.breakToleranceMinutes : 10))
          : (Number(cfg.lateToleranceMinutes != null ? cfg.lateToleranceMinutes : 15));
        var st = curMin > (startMin + tol) ? 'TERLAMBAT' : 'HADIR';
        var late = st === 'TERLAMBAT' ? Math.max(1, curMin - startMin) : 0;
        var nowTimeStr = now.toTimeString().slice(0,8);
        await writeAttendanceToCloud(stuMatch, scanDate, st, methodStr, late, scanSes === 'AFTER_BREAK' ? 'Scan istirahat via Web PC' : 'Scan via Web PC', scanSes);
        if(!Array.isArray(liveData.attendanceRaw)) liveData.attendanceRaw = [];
        var optRec = liveData.attendanceRaw.find(function(r){ return r && r.dateKey === scanDate && r.studentId === stuMatch.id; });
        if(!optRec){
          optRec = { id: scanDate + '_' + stuMatch.id, studentId: stuMatch.id, studentName: stuMatch.fullName, nis: stuMatch.nis, classId: stuMatch.classId || '', className: stuMatch.className || '', dateKey: scanDate, status: st, scanMethod: methodStr, checkInTime: nowTimeStr, lateMinutes: late };
          liveData.attendanceRaw.unshift(optRec);
        }
        if(scanSes === 'AFTER_BREAK'){
          optRec.afterBreakCheckInTime = nowTimeStr;
          optRec.afterBreakStatus = st;
          optRec.afterBreakLateMinutes = late;
          optRec.afterBreakScanMethod = methodStr;
        } else {
          optRec.status = st;
          optRec.scanMethod = methodStr;
          optRec.checkInTime = nowTimeStr;
          optRec.lateMinutes = late;
        }
        mergeAttendanceIntoStudents();
        recomputeAndRender();
        var stLabel = (st === 'TERLAMBAT' && late > 0) ? ('TERLAMBAT +' + late + ' mnt') : st;
        var okMsg = 'Berhasil' + (scanSes === 'AFTER_BREAK' ? ' (Setelah Istirahat)' : '') + ': ' + stuMatch.fullName + ' [' + methodStr + '] (' + stLabel + ')';
        showScanPcFeedback(okMsg, true, {
          alreadyCheckedIn: false, studentName: stuMatch.fullName, nis: stuMatch.nis, className: stuMatch.className || '',
          status: st, checkInTime: nowTimeStr, lateMinutes: late, method: methodStr,
          sessionLabel: scanSes === 'AFTER_BREAK' ? 'Setelah Istirahat' : 'Masuk Pagi',
          badgeText: stLabel
        });
        playPcScanTone(true);
        toast(okMsg);
        return;
      }
      if(action === 'ADD_HOLIDAY'){
        var fs = cloudSdk;
        var hRef = fs.doc(fs.db, 'users', ACTIVE_CFG.ownerUid, 'holidays', payload.dateKey + '_' + Date.now());
        await fs.setDoc(hRef, {
          dateKey: payload.dateKey, title: payload.title, category: payload.category || 'SEKOLAH',
          createdAt: fs.serverTimestamp(), updatedAt: fs.serverTimestamp()
        });
        toast('Hari libur disimpan ke Cloud!');
        return;
      }
      if(action === 'ADD_STUDENT'){
        var fs = cloudSdk;
        var nisClean = String(payload.nis || '').trim();
        var nameClean = String(payload.fullName || '').trim();
        var clsClean = String(payload.className || '').trim();
        if(!nisClean || !nameClean || !clsClean){ toast('NIS, Nama, dan Kelas wajib diisi'); return; }
        var dupStu = (liveData.students || []).find(function(s){ return String(s.nis || '').trim().toLowerCase() === nisClean.toLowerCase(); });
        if(dupStu){ toast('NIS ' + nisClean + ' sudah terdaftar (' + dupStu.fullName + ')'); return; }
        var clsObj = (liveData.classes || []).find(function(c){ return String(c.name || '').trim().toLowerCase() === clsClean.toLowerCase(); });
        var classId = clsObj ? clsObj.id : '';
        var classNameExact = clsObj ? clsObj.name : clsClean;
        if(!classId){
          var newClsRef = fs.doc(fs.collection(fs.db, 'users', ACTIVE_CFG.ownerUid, 'classes'));
          var gradePart = clsClean.split(/\s+/)[0] || 'UMUM';
          var teacherClean = String(payload.homeroomTeacher || '').trim() || 'Wali Kelas';
          await fs.setDoc(newClsRef, {
            name: classNameExact.slice(0, 40),
            gradeLevel: gradePart.slice(0, 20),
            homeroomTeacher: teacherClean.slice(0, 80),
            homeroomWhatsapp: '',
            createdAt: fs.serverTimestamp(),
            updatedAt: fs.serverTimestamp()
          });
          classId = newClsRef.id;
        }
        var rfidClean = String(payload.rfidUid || '').trim().toUpperCase();
        var phoneClean = String(payload.parentPhone || '').trim();
        var facePhotoClean = String(payload.facePhotoBase64 || '').trim().slice(0, 24000);
        var newStuRef = fs.doc(fs.collection(fs.db, 'users', ACTIVE_CFG.ownerUid, 'students'));
        var newStuDoc = {
          nis: nisClean.slice(0, 30),
          fullName: nameClean.slice(0, 80),
          classId: classId,
          className: classNameExact.slice(0, 40),
          rfidUid: rfidClean.slice(0, 64),
          qrCode: ('ABSENKU:' + nisClean).slice(0, 128),
          parentPhone: phoneClean.slice(0, 20),
          active: true,
          createdAt: fs.serverTimestamp(),
          updatedAt: fs.serverTimestamp()
        };
        if(facePhotoClean){
          newStuDoc.facePhotoBase64 = facePhotoClean;
          newStuDoc.faceTemplate = '';
          newStuDoc.faceEnrolledAt = 'PENDING_ANDROID';
        }
        await fs.setDoc(newStuRef, newStuDoc);
        toast('Siswa ' + nameClean + ' (' + classNameExact + ') disimpan ke Cloud!');
        return;
      }
      if(action === 'UPDATE_STUDENT_FACE'){
        var fs = cloudSdk;
        var sidF = String(payload.studentId || '').trim();
        if(!sidF){ toast('Siswa tidak ditemukan'); return; }
        var b64F = String(payload.facePhotoBase64 || '').trim().slice(0, 24000);
        var stuRefF = fs.doc(fs.db, 'users', ACTIVE_CFG.ownerUid, 'students', sidF);
        await fs.updateDoc(stuRefF, {
          facePhotoBase64: b64F,
          faceTemplate: '',
          faceEnrolledAt: b64F ? 'PENDING_ANDROID' : '',
          updatedAt: fs.serverTimestamp()
        });
        toast(b64F ? 'Foto Face ID disimpan! HP akan memproses otomatis.' : 'Data Face ID siswa dihapus.');
        return;
      }
      if(action === 'IMPORT_STUDENTS'){
        var fs = cloudSdk;
        var inRows = Array.isArray(payload.rows) ? payload.rows : [];
        var autoRfid = payload.autoGenerateRfid !== false;
        var existingNis = {};
        var usedUids = {};
        (liveData.students || []).forEach(function(s){
          if(s && s.nis) existingNis[String(s.nis).trim().toLowerCase()] = true;
          if(s && s.rfidUid) usedUids[String(s.rfidUid).trim().toUpperCase()] = true;
        });
        var classMap = {};
        (liveData.classes || []).forEach(function(c){
          if(c && c.name) classMap[String(c.name).trim().toLowerCase()] = { id: c.id, name: c.name };
        });
        var seenBatch = {};
        var ready = [];
        var dupCount = 0;
        for(var idx=0; idx<inRows.length; idx++){
          var item = inRows[idx] || {};
          var nStr = String(item.nis || '').trim().slice(0, 30);
          var fStr = String(item.fullName || '').trim().slice(0, 80);
          var cStr = String(item.className || 'Umum').trim().slice(0, 40) || 'Umum';
          if(!nStr || !fStr) continue;
          var nKey = nStr.toLowerCase();
          if(existingNis[nKey] || seenBatch[nKey]){ dupCount++; continue; }
          seenBatch[nKey] = true;
          var rStr = String(item.rfidUid || '').trim().toUpperCase().replace(/[:\s-]/g, '').slice(0, 64);
          if(!rStr && autoRfid){
            for(var t=0;t<40;t++){
              var hx = '04';
              for(var k=0;k<6;k++) hx += '0123456789ABCDEF'.charAt(Math.floor(Math.random()*16));
              if(!usedUids[hx]){ rStr = hx; usedUids[hx] = true; break; }
            }
          } else if(rStr){
            usedUids[rStr] = true;
          }
          ready.push({
            nis: nStr, fullName: fStr, className: cStr,
            rfidUid: rStr,
            qrCode: String(item.qrCode || ('ABSENKU:' + nStr)).trim().slice(0, 128),
            parentPhone: String(item.parentPhone || '').trim().slice(0, 20),
            homeroomTeacher: String(item.homeroomTeacher || '').trim().slice(0, 80)
          });
        }
        if(ready.length === 0){
          toast(dupCount > 0 ? ('Semua (' + dupCount + ') NIS sudah terdaftar.') : 'Tidak ada baris siswa valid untuk diimpor.');
          return;
        }
        for(var i=0; i<ready.length; i++){
          var rowC = ready[i];
          var cKey = rowC.className.toLowerCase();
          if(!classMap[cKey]){
            var cRef = fs.doc(fs.collection(fs.db, 'users', ACTIVE_CFG.ownerUid, 'classes'));
            var grPart = rowC.className.split(/\s+/)[0] || '-';
            var tName = rowC.homeroomTeacher || ('Wali Kelas ' + rowC.className);
            await fs.setDoc(cRef, {
              name: rowC.className.slice(0, 40),
              gradeLevel: grPart.slice(0, 20),
              homeroomTeacher: tName.slice(0, 80),
              homeroomWhatsapp: '',
              createdAt: fs.serverTimestamp(),
              updatedAt: fs.serverTimestamp()
            });
            classMap[cKey] = { id: cRef.id, name: rowC.className };
          }
        }
        for(var offset=0; offset<ready.length; offset+=350){
          var chunk = ready.slice(offset, offset + 350);
          var wb = fs.writeBatch(fs.db);
          chunk.forEach(function(rw){
            var clsMeta = classMap[rw.className.toLowerCase()];
            var sRef = fs.doc(fs.collection(fs.db, 'users', ACTIVE_CFG.ownerUid, 'students'));
            wb.set(sRef, {
              nis: rw.nis,
              fullName: rw.fullName,
              classId: clsMeta.id,
              className: clsMeta.name,
              rfidUid: rw.rfidUid,
              qrCode: rw.qrCode || ('ABSENKU:' + rw.nis),
              parentPhone: rw.parentPhone,
              active: true,
              createdAt: fs.serverTimestamp(),
              updatedAt: fs.serverTimestamp()
            });
          });
          await wb.commit();
        }
        toast(ready.length + ' siswa baru berhasil diimpor dari Excel ke Cloud!' + (dupCount > 0 ? (' (' + dupCount + ' duplikat NIS dilewati)') : ''));
        return;
      }
      if(action === 'SAVE_SETTINGS'){
        var fs = cloudSdk;
        var sRef = fs.doc(fs.db, 'users', ACTIVE_CFG.ownerUid, 'settings', 'school_config');
        var cur = liveData.settings || {};
        var snapSet = await fs.getDoc(sRef);
        var baseFields = {
          schoolName: String(payload.schoolName || cur.schoolName || ACTIVE_CFG.schoolName || 'AbsenKu Sekolah').slice(0, 80),
          startHour: Math.max(0, Math.min(23, Number(payload.startHour != null ? payload.startHour : (cur.startHour != null ? cur.startHour : 7)))),
          startMinute: Math.max(0, Math.min(59, Number(payload.startMinute != null ? payload.startMinute : (cur.startMinute != null ? cur.startMinute : 0)))),
          lateToleranceMinutes: Math.max(0, Math.min(180, Number(payload.lateToleranceMinutes != null ? payload.lateToleranceMinutes : (cur.lateToleranceMinutes != null ? cur.lateToleranceMinutes : 15)))),
          fridayHoliday: !!payload.fridayHoliday,
          saturdayHoliday: !!payload.saturdayHoliday,
          sundayHoliday: !!payload.sundayHoliday,
          breakAttendanceEnabled: !!payload.breakAttendanceEnabled,
          breakReturnHour: Math.max(0, Math.min(23, Number(payload.breakReturnHour != null ? payload.breakReturnHour : 10))),
          breakReturnMinute: Math.max(0, Math.min(59, Number(payload.breakReturnMinute != null ? payload.breakReturnMinute : 15))),
          breakToleranceMinutes: Math.max(0, Math.min(180, Number(payload.breakToleranceMinutes != null ? payload.breakToleranceMinutes : 10))),
          faceIdEnabled: !!payload.faceIdEnabled,
          faceMatchThreshold: Math.max(30, Math.min(95, Number(payload.faceMatchThreshold != null ? payload.faceMatchThreshold : 30))),
          updatedAt: fs.serverTimestamp()
        };
        if(snapSet.exists()){
          await fs.updateDoc(sRef, baseFields);
        } else {
          baseFields.createdAt = fs.serverTimestamp();
          await fs.setDoc(sRef, baseFields);
        }
        toast('Pengaturan sekolah disimpan ke Cloud!');
        return;
      }
      if(action === 'BULK_CLASS_STATUS'){
        var fs = cloudSdk;
        var dkBulk = payload.dateKey || currentDate || todayLocalKey();
        var clsTarget = String(payload.className || payload.classId || 'ALL').trim();
        var isAllBulk = !clsTarget || clsTarget.toUpperCase() === 'ALL';
        var targets = (liveData.students || []).filter(function(s){
          if(!s) return false;
          if(isAllBulk) return true;
          return String(s.classId || '') === clsTarget || String(s.className || '').toLowerCase() === clsTarget.toLowerCase();
        });
        if(targets.length === 0){ toast('Tidak ada siswa di kelas yang dipilih.'); return; }
        var statusBulk = String(payload.status || 'HADIR').toUpperCase();
        var sesBulk = (payload.session === 'AFTER_BREAK' && (statusBulk === 'HADIR' || statusBulk === 'TERLAMBAT')) ? 'AFTER_BREAK' : 'MORNING';
        var nowB = new Date();
        var nowStrB = String(nowB.getHours()).padStart(2,'0') + ':' + String(nowB.getMinutes()).padStart(2,'0') + ':' + String(nowB.getSeconds()).padStart(2,'0');
        var existingByStu = {};
        (liveData.attendanceRaw || []).forEach(function(r){
          if(r && r.dateKey === dkBulk && r.studentId) existingByStu[r.studentId] = true;
        });
        for(var bo=0; bo<targets.length; bo+=350){
          var bChunk = targets.slice(bo, bo + 350);
          var wbBulk = fs.writeBatch(fs.db);
          bChunk.forEach(function(stu){
            var docId = dkBulk + '_' + stu.id;
            var aRef = fs.doc(fs.db, 'users', ACTIVE_CFG.ownerUid, 'attendance', docId);
            if(sesBulk === 'AFTER_BREAK'){
              if(existingByStu[stu.id]){
                wbBulk.update(aRef, {
                  studentName: stu.fullName || '', nis: stu.nis || '',
                  classId: stu.classId || '', className: stu.className || '',
                  afterBreakCheckInTime: nowStrB, afterBreakStatus: statusBulk,
                  afterBreakLateMinutes: 0, afterBreakScanMethod: 'MANUAL',
                  updatedAt: fs.serverTimestamp()
                });
              } else {
                wbBulk.set(aRef, {
                  studentId: stu.id, studentName: stu.fullName || '', nis: stu.nis || '',
                  classId: stu.classId || '', className: stu.className || '', dateKey: dkBulk,
                  status: 'HADIR', scanMethod: 'MANUAL', checkInTime: nowStrB, lateMinutes: 0,
                  notes: 'Absen 1 kelas setelah istirahat',
                  afterBreakCheckInTime: nowStrB, afterBreakStatus: statusBulk,
                  afterBreakLateMinutes: 0, afterBreakScanMethod: 'MANUAL',
                  createdAt: fs.serverTimestamp(), updatedAt: fs.serverTimestamp()
                });
              }
            } else {
              var mObj = {
                studentId: stu.id, studentName: stu.fullName || '', nis: stu.nis || '',
                classId: stu.classId || '', className: stu.className || '', dateKey: dkBulk,
                status: statusBulk, scanMethod: 'MANUAL',
                checkInTime: (statusBulk === 'ALFA') ? '' : nowStrB,
                lateMinutes: 0, notes: 'Absen 1 kelas dari Web PC',
                updatedAt: fs.serverTimestamp()
              };
              if(!existingByStu[stu.id]) mObj.createdAt = fs.serverTimestamp();
              wbBulk.set(aRef, mObj, { merge: true });
            }
          });
          await wbBulk.commit();
        }
        toast(targets.length + ' siswa (' + (isAllBulk ? 'Semua Kelas' : clsTarget) + ') ditandai ' + statusBulk + '!');
        return;
      }
      if(action === 'FORMAT_STUDENTS'){
        var fs = cloudSdk;
        var refsToDelete = [];
        var stuSnap = await fs.getDocs(fs.collection(fs.db, 'users', ACTIVE_CFG.ownerUid, 'students'));
        stuSnap.forEach(function(dSnap){ refsToDelete.push(dSnap.ref); });
        if(payload.clearAttendanceToo !== false){
          var attSnap = await fs.getDocs(fs.collection(fs.db, 'users', ACTIVE_CFG.ownerUid, 'attendance'));
          attSnap.forEach(function(dSnap){ refsToDelete.push(dSnap.ref); });
          var drSnap = await fs.getDocs(fs.collection(fs.db, 'users', ACTIVE_CFG.ownerUid, 'daily_recaps'));
          drSnap.forEach(function(dSnap){ refsToDelete.push(dSnap.ref); });
          var mrSnap = await fs.getDocs(fs.collection(fs.db, 'users', ACTIVE_CFG.ownerUid, 'monthly_recaps'));
          mrSnap.forEach(function(dSnap){ refsToDelete.push(dSnap.ref); });
        }
        if(payload.clearClassesToo === true){
          var clsSnap = await fs.getDocs(fs.collection(fs.db, 'users', ACTIVE_CFG.ownerUid, 'classes'));
          clsSnap.forEach(function(dSnap){ refsToDelete.push(dSnap.ref); });
        }
        for(var fo=0; fo<refsToDelete.length; fo+=350){
          var fChunk = refsToDelete.slice(fo, fo + 350);
          var wbFmt = fs.writeBatch(fs.db);
          fChunk.forEach(function(r){ wbFmt.delete(r); });
          await wbFmt.commit();
        }
        toast('Format data selesai! ' + refsToDelete.length + ' dokumen dihapus dari Cloud.');
        return;
      }
    }catch(err){
      toast('Gagal kirim ke Cloud: ' + (err.message || err));
      return;
    }
  }
  if(!localServerOnline){
    if(action === 'SCAN' && liveData && Array.isArray(liveData.students) && liveData.students.length){
      var offRaw = cleanUsbPayload(payload.code || '');
      var offStu = findPcStudentByScan(liveData.students, offRaw);
      if(!offStu){
        var nfOff = 'Kartu / QR "' + offRaw + '" tidak terdaftar.';
        showScanPcFeedback(nfOff, false, { notFound: true, badgeText: 'TIDAK TERDAFTAR' });
        playPcScanTone(false);
        toast(nfOff);
        return;
      }
      var dkOff = todayLocalKey();
      var exOff = (liveData.attendanceRaw || []).find(function(r){ return r && r.dateKey === dkOff && r.studentId === offStu.id; });
      var offSt = (exOff && exOff.status) ? String(exOff.status).toUpperCase() : 'BELUM ABSEN';
      var offTime = (exOff && exOff.checkInTime) ? exOff.checkInTime : '-';
      showScanPcFeedback('Snapshot Offline — Klik "Masuk Google Admin" atau hubungkan Server PC untuk menyimpan absen.', true, {
        alreadyCheckedIn: !!(exOff && offSt !== 'ALFA' && offSt !== 'BELUM ABSEN'),
        studentName: offStu.fullName, nis: offStu.nis, className: offStu.className || '',
        status: offSt, checkInTime: offTime, lateMinutes: (exOff && exOff.lateMinutes) || 0,
        method: payload.method || 'QR', sessionLabel: 'Mode Snapshot Offline',
        badgeText: offSt === 'BELUM ABSEN' ? 'TERBACA (OFFLINE)' : offSt
      });
      playPcScanTone(true);
      return;
    }
    toast('Klik "Masuk Google Admin" di atas untuk mengedit langsung online.');
    return;
  }
  fetch('/api/pc-command',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({action:action,payload:payload})})
    .then(function(r){return r.json();}).then(function(d){
      var msg = d.message || 'Terkirim';
      if(action === 'SCAN'){
        var stUpper = String(d.status || '').toUpperCase();
        var badgeTxt = d.ok === false
          ? (d.notFound ? 'TIDAK TERDAFTAR' : 'GAGAL')
          : (d.alreadyCheckedIn ? 'SUDAH ABSEN' : (stUpper === 'TERLAMBAT' && d.lateMinutes > 0 ? ('TERLAMBAT +' + d.lateMinutes + ' mnt') : (stUpper || 'BERHASIL')));
        showScanPcFeedback(msg, d.ok !== false, {
          studentName: d.studentName, nis: d.nis, className: d.className,
          status: d.status, checkInTime: d.checkInTime, lateMinutes: d.lateMinutes,
          method: d.method || payload.method, alreadyCheckedIn: !!d.alreadyCheckedIn,
          notFound: !!d.notFound, badgeText: badgeTxt,
          sessionLabel: payload.session === 'AFTER_BREAK' ? 'Setelah Istirahat' : 'Masuk Pagi'
        });
        playPcScanTone(d.ok !== false);
      }
      toast(msg);
      load();
    }).catch(function(err){
      var errTxt = 'Gagal terhubung ke Server PC: ' + (err && err.message ? err.message : err);
      if(action === 'SCAN'){
        showScanPcFeedback(errTxt, false, { badgeText: 'KONEKSI GAGAL' });
        playPcScanTone(false);
      }
      toast(errTxt);
    });
}
function setWorkspaceTab(tab){
  var t = tab || 'SCAN';
  activeWorkspaceTab = t;
  document.getElementById('tabWorkScan').className = 'studio-tab' + (t === 'SCAN' ? ' active' : '');
  document.getElementById('tabWorkLiveFace').className = 'studio-tab' + (t === 'LIVE_FACE' ? ' active' : '');
  document.getElementById('tabWorkStudents').className = 'studio-tab' + (t === 'STUDENTS' ? ' active' : '');
  document.getElementById('tabWorkSettings').className = 'studio-tab' + (t === 'SETTINGS' ? ' active' : '');
  document.getElementById('workPaneScan').style.display = (t === 'SCAN') ? 'block' : 'none';
  document.getElementById('workPaneLiveFace').style.display = (t === 'LIVE_FACE') ? 'block' : 'none';
  document.getElementById('workPaneStudents').style.display = (t === 'STUDENTS') ? 'block' : 'none';
  document.getElementById('workPaneSettings').style.display = (t === 'SETTINGS') ? 'block' : 'none';
  if(t === 'LIVE_FACE'){
    var inp = document.getElementById('liveCamBaseUrlInput');
    if(inp && !inp.value) inp.value = resolveLiveCamBaseUrl();
    refreshPwaLiveCamera();
  }
  if(t === 'STUDENTS') renderFaceManageList();
}
function setStudentSubMode(mode){
  var m = mode || 'EXCEL';
  document.getElementById('btnStuSubExcel').className = 'submode-btn' + (m === 'EXCEL' ? ' active' : '');
  document.getElementById('btnStuSubSingle').className = 'submode-btn' + (m === 'SINGLE' ? ' active' : '');
  document.getElementById('btnStuSubFace').className = 'submode-btn' + (m === 'FACE' ? ' active' : '');
  document.getElementById('stuPanelExcel').style.display = (m === 'EXCEL') ? 'block' : 'none';
  document.getElementById('stuPanelSingle').style.display = (m === 'SINGLE') ? 'block' : 'none';
  document.getElementById('stuPanelFace').style.display = (m === 'FACE') ? 'block' : 'none';
  if(m === 'FACE') renderFaceManageList();
}

var pendingExcelRawTable = [];
var pendingExcelRows = [];

function downloadStudentTemplateCsv(){
  var csv = '\uFEFF' +
    'NIS,Nama Lengkap,Kelas,UID RFID,Kode QR,No HP Orang Tua,Wali Kelas\n' +
    '2026101,Andi Pratama,X IPA 1,04A1B2C311,ABSENKU:2026101,081234567801,Ibu Siti Aminah\n' +
    '2026102,Siti Nurhaliza,X IPA 1,04A1B2C312,ABSENKU:2026102,081234567802,Ibu Siti Aminah\n' +
    '2026103,Budi Setiawan,XI RPL 2,,ABSENKU:2026103,081234567803,Pak Rahmat\n';
  downloadBlobFile(new Blob([csv], { type:'text/csv;charset=utf-8' }), 'Template_Siswa_AbsenKu.csv');
  toast('Template CSV siswa berhasil diunduh!');
}
function downloadStudentTemplateXls(){
  var xml = '<?xml version="1.0" encoding="UTF-8"?><?mso-application progid="Excel.Sheet"?>' +
    '<Workbook xmlns="urn:schemas-microsoft-com:office:spreadsheet" xmlns:ss="urn:schemas-microsoft-com:office:spreadsheet">' +
    buildExcelStylesXml() +
    '<Worksheet ss:Name="Data Siswa"><Table>' +
    '<Column ss:AutoFitWidth="0" ss:Width="90"/><Column ss:AutoFitWidth="0" ss:Width="170"/><Column ss:AutoFitWidth="0" ss:Width="100"/><Column ss:AutoFitWidth="0" ss:Width="105"/><Column ss:AutoFitWidth="0" ss:Width="125"/><Column ss:AutoFitWidth="0" ss:Width="120"/><Column ss:AutoFitWidth="0" ss:Width="145"/>' +
    '<Row ss:Height="26">' + xmlCell('TEMPLATE IMPORT DATA SISWA ABSENKU', 'stBanner', 'String', 6) + '</Row>' +
    '<Row ss:Height="20">' + xmlCell('Isi data mulai baris ke-4. Kolom UID RFID boleh dikosongkan (otomatis dibuat). Save sebagai .xlsx / .xls (XML) / .csv atau Copy-Paste langsung.', 'stSubBanner', 'String', 6) + '</Row>' +
    '<Row ss:Height="24">' + xmlCell('NIS','stTh') + xmlCell('Nama Lengkap','stTh') + xmlCell('Kelas','stTh') + xmlCell('UID RFID','stTh') + xmlCell('Kode QR','stTh') + xmlCell('No HP Orang Tua','stTh') + xmlCell('Wali Kelas','stTh') + '</Row>' +
    '<Row ss:Height="20">' + xmlCell('2026101','stTd') + xmlCell('Andi Pratama','stTd') + xmlCell('X IPA 1','stTd') + xmlCell('04A1B2C311','stTd') + xmlCell('ABSENKU:2026101','stTd') + xmlCell('081234567801','stTd') + xmlCell('Ibu Siti Aminah','stTd') + '</Row>' +
    '<Row ss:Height="20">' + xmlCell('2026102','stTdAlt') + xmlCell('Siti Nurhaliza','stTdAlt') + xmlCell('X IPA 1','stTdAlt') + xmlCell('04A1B2C312','stTdAlt') + xmlCell('ABSENKU:2026102','stTdAlt') + xmlCell('081234567802','stTdAlt') + xmlCell('Ibu Siti Aminah','stTdAlt') + '</Row>' +
    '<Row ss:Height="20">' + xmlCell('2026103','stTd') + xmlCell('Budi Setiawan','stTd') + xmlCell('XI RPL 2','stTd') + xmlCell('','stTd') + xmlCell('ABSENKU:2026103','stTd') + xmlCell('081234567803','stTd') + xmlCell('Pak Rahmat','stTd') + '</Row>' +
    '</Table></Worksheet></Workbook>';
  downloadBlobFile(new Blob([xml], { type:'application/vnd.ms-excel;charset=utf-8' }), 'Template_Siswa_AbsenKu.xls');
  toast('Template Excel (.xls) siswa berhasil diunduh!');
}

function splitDelimitedLine(line, delim){
  var out = [], cur = '', inQ = false;
  for(var i=0;i<line.length;i++){
    var ch = line.charAt(i);
    if(ch === '"'){
      if(inQ && i+1<line.length && line.charAt(i+1) === '"'){ cur += '"'; i++; }
      else { inQ = !inQ; }
    } else if(ch === delim && !inQ){
      out.push(cur.trim()); cur = '';
    } else {
      cur += ch;
    }
  }
  out.push(cur.trim());
  return out;
}
function parseSpreadsheetText(text){
  var trimmed = String(text || '').replace(/^\uFEFF/, '').trim();
  if(!trimmed) return [];
  if(trimmed.indexOf('<Workbook') >= 0 || trimmed.indexOf('<Worksheet') >= 0 || trimmed.indexOf('<ss:Row') >= 0 || trimmed.indexOf('<Row') >= 0){
    try{
      var doc = new DOMParser().parseFromString(trimmed, 'text/xml');
      var rowsEl = doc.getElementsByTagName('Row');
      var tbl = [];
      for(var r=0; r<rowsEl.length; r++){
        var rowArr = [], cells = rowsEl[r].getElementsByTagName('Cell'), colCursor = 0;
        for(var c=0; c<cells.length; c++){
          var idxAttr = cells[c].getAttribute('ss:Index') || cells[c].getAttribute('Index');
          if(idxAttr){
            var idxNum = parseInt(idxAttr, 10) - 1;
            if(!isNaN(idxNum) && idxNum > colCursor){
              while(colCursor < idxNum){ rowArr.push(''); colCursor++; }
            }
          }
          var dEl = cells[c].getElementsByTagName('Data')[0];
          var val = dEl ? (dEl.textContent || '').trim() : (cells[c].textContent || '').trim();
          rowArr.push(val);
          colCursor++;
        }
        if(rowArr.some(function(x){ return x !== ''; })) tbl.push(rowArr);
      }
      if(tbl.length > 0) return tbl;
    }catch(_){}
  }
  if(/<table[\s>]/i.test(trimmed) && /<tr[\s>]/i.test(trimmed)){
    try{
      var hdoc = new DOMParser().parseFromString(trimmed, 'text/html');
      var trs = hdoc.querySelectorAll('tr');
      var htbl = [];
      trs.forEach(function(tr){
        var rArr = [];
        tr.querySelectorAll('th,td').forEach(function(td){ rArr.push((td.textContent || '').trim()); });
        if(rArr.some(function(x){ return x !== ''; })) htbl.push(rArr);
      });
      if(htbl.length > 0) return htbl;
    }catch(_){}
  }
  var lines = trimmed.split(/\r?\n/).filter(function(l){ return l.trim() !== ''; });
  if(lines.length === 0) return [];
  var sample = lines[0];
  var delim = sample.indexOf('\t') >= 0 ? '\t' : ((sample.split(';').length > sample.split(',').length) ? ';' : ',');
  return lines.map(function(l){ return splitDelimitedLine(l, delim); });
}
function colLettersToIndex(ref){
  var col = 0;
  for(var i=0;i<ref.length;i++){
    var ch = ref.charCodeAt(i);
    if(ch >= 65 && ch <= 90) col = col * 26 + (ch - 64);
    else if(ch >= 97 && ch <= 122) col = col * 26 + (ch - 96);
    else break;
  }
  return Math.max(0, col - 1);
}
async function readZipEntries(buf){
  var u8 = new Uint8Array(buf);
  var dv = new DataView(buf);
  var eocd = -1;
  for(var i=u8.length - 22; i>=Math.max(0, u8.length - 65558); i--){
    if(dv.getUint32(i, true) === 0x06054b50){ eocd = i; break; }
  }
  if(eocd < 0) throw new Error('Struktur ZIP .xlsx tidak valid');
  var cdOffset = dv.getUint32(eocd + 16, true);
  var cdEntries = dv.getUint16(eocd + 10, true);
  var td = new TextDecoder('utf-8');
  var files = {};
  var pos = cdOffset;
  for(var e=0; e<cdEntries && pos + 46 <= u8.length; e++){
    if(dv.getUint32(pos, true) !== 0x02014b50) break;
    var method = dv.getUint16(pos + 10, true);
    var compSize = dv.getUint32(pos + 20, true);
    var nameLen = dv.getUint16(pos + 28, true);
    var extraLen = dv.getUint16(pos + 30, true);
    var commentLen = dv.getUint16(pos + 32, true);
    var localOff = dv.getUint32(pos + 42, true);
    var name = td.decode(u8.subarray(pos + 46, pos + 46 + nameLen));
    pos += 46 + nameLen + extraLen + commentLen;
    if(name.endsWith('/')) continue;
    if(localOff + 30 > u8.length || dv.getUint32(localOff, true) !== 0x04034b50) continue;
    var lNameLen = dv.getUint16(localOff + 26, true);
    var lExtraLen = dv.getUint16(localOff + 28, true);
    var dataStart = localOff + 30 + lNameLen + lExtraLen;
    var rawSlice = u8.subarray(dataStart, dataStart + compSize);
    if(method === 0){
      files[name] = td.decode(rawSlice);
    } else if(method === 8 && typeof DecompressionStream !== 'undefined'){
      var ds = new DecompressionStream('deflate-raw');
      var decompBuf = await new Response(new Blob([rawSlice]).stream().pipeThrough(ds)).arrayBuffer();
      files[name] = td.decode(new Uint8Array(decompBuf));
    }
  }
  return files;
}
async function parseXlsxArrayBuffer(buf){
  var files = await readZipEntries(buf);
  var dp = new DOMParser();
  var shared = [];
  if(files['xl/sharedStrings.xml']){
    var sDoc = dp.parseFromString(files['xl/sharedStrings.xml'], 'text/xml');
    var sis = sDoc.getElementsByTagName('si');
    for(var i=0;i<sis.length;i++){
      var ts = sis[i].getElementsByTagName('t'), txt = '';
      for(var j=0;j<ts.length;j++) txt += (ts[j].textContent || '');
      shared.push(txt);
    }
  }
  var sheetKey = files['xl/worksheets/sheet1.xml'] ? 'xl/worksheets/sheet1.xml' : Object.keys(files).sort().find(function(k){ return /^xl\/worksheets\/sheet\d+\.xml$/i.test(k); });
  if(!sheetKey || !files[sheetKey]) throw new Error('Worksheet tidak ditemukan di dalam .xlsx');
  var wDoc = dp.parseFromString(files[sheetKey], 'text/xml');
  var rowNodes = wDoc.getElementsByTagName('row');
  var table = [];
  for(var r=0; r<rowNodes.length; r++){
    var cNodes = rowNodes[r].getElementsByTagName('c');
    var rowArr = [];
    for(var c=0; c<cNodes.length; c++){
      var cel = cNodes[c];
      var ref = cel.getAttribute('r') || '';
      var idx = ref ? colLettersToIndex(ref) : rowArr.length;
      while(rowArr.length < idx) rowArr.push('');
      var tAttr = cel.getAttribute('t') || '';
      var val = '';
      if(tAttr === 'inlineStr'){
        var tEls = cel.getElementsByTagName('t');
        for(var k=0;k<tEls.length;k++) val += (tEls[k].textContent || '');
      } else {
        var vEl = cel.getElementsByTagName('v')[0];
        var rawV = vEl ? (vEl.textContent || '') : '';
        if(tAttr === 's'){
          var si = parseInt(rawV, 10);
          val = (!isNaN(si) && shared[si] != null) ? shared[si] : rawV;
        } else {
          val = rawV;
        }
      }
      rowArr[idx] = String(val).trim();
    }
    if(rowArr.some(function(x){ return x !== ''; })) table.push(rowArr);
  }
  return table;
}
function mapTableToStudentsJs(table){
  if(!table || table.length === 0) return [];
  var headerIdx = -1;
  for(var r=0; r<Math.min(6, table.length); r++){
    var lower = table[r].map(function(c){ return String(c || '').trim().toLowerCase(); });
    var hasNis = lower.some(function(c){ return c.indexOf('nis') >= 0; });
    var hasName = lower.some(function(c){ return c.indexOf('nama') >= 0 || c.indexOf('name') >= 0; });
    if(hasNis && hasName){ headerIdx = r; break; }
  }
  var nisCol = 0, nameCol = 1, classCol = 2, rfidCol = 3, qrCol = -1, phoneCol = 4, teacherCol = 5, startRow = 0;
  if(headerIdx >= 0){
    startRow = headerIdx + 1;
    var hdr = table[headerIdx].map(function(c){ return String(c || '').trim().toLowerCase(); });
    var findC = function(preds, fb){
      for(var i=0;i<hdr.length;i++){ if(preds(hdr[i])) return i; }
      return fb;
    };
    nisCol = findC(function(h){ return h.indexOf('nis') >= 0; }, 0);
    nameCol = findC(function(h){ return h.indexOf('nama') >= 0 || h.indexOf('name') >= 0; }, 1);
    classCol = findC(function(h){ return h.indexOf('kelas') >= 0 || h.indexOf('class') >= 0; }, 2);
    rfidCol = findC(function(h){ return h.indexOf('rfid') >= 0 || h.indexOf('uid') >= 0 || h.indexOf('nfc') >= 0; }, 3);
    qrCol = findC(function(h){ return h.indexOf('qr') >= 0; }, -1);
    phoneCol = findC(function(h){ return h.indexOf('hp') >= 0 || h.indexOf('telp') >= 0 || h.indexOf('wa') >= 0 || h.indexOf('phone') >= 0 || h.indexOf('ortu') >= 0; }, qrCol >= 0 ? 5 : 4);
    teacherCol = findC(function(h){ return h.indexOf('wali') >= 0 || h.indexOf('guru') >= 0 || h.indexOf('teacher') >= 0; }, qrCol >= 0 ? 6 : 5);
  }
  var defClass = String((document.getElementById('excelDefaultClass') || {}).value || '').trim();
  var out = [];
  for(var i=startRow; i<table.length; i++){
    var row = table[i] || [];
    var nis = String(row[nisCol] || '').trim();
    var fullName = String(row[nameCol] || '').trim();
    if(!nis || !fullName) continue;
    var lowN = nis.toLowerCase();
    if(lowN === 'nis' || lowN.indexOf('isi data') >= 0 || lowN.indexOf('template') >= 0) continue;
    var cls = String(row[classCol] || '').trim() || defClass || 'Umum';
    var rfid = String(row[rfidCol] || '').trim().toUpperCase().replace(/[:\s-]/g, '');
    var maybeQrOrPhone = (qrCol >= 0) ? String(row[qrCol] || '').trim() : '';
    var phoneVal = String(row[phoneCol] || '').trim();
    if(qrCol < 0 && /^ABSENKU:/i.test(phoneVal)){
      maybeQrOrPhone = phoneVal;
      phoneVal = String(row[phoneCol + 1] || '').trim();
      teacherCol = phoneCol + 2;
    }
    var teacherVal = String(row[teacherCol] || '').trim();
    out.push({
      nis: nis, fullName: fullName, className: cls,
      rfidUid: rfid, qrCode: maybeQrOrPhone || ('ABSENKU:' + nis),
      parentPhone: phoneVal, homeroomTeacher: teacherVal
    });
  }
  return out;
}
function reprocessExcelPreview(){
  pendingExcelRows = mapTableToStudentsJs(pendingExcelRawTable);
  renderExcelImportPreview();
}
function renderExcelImportPreview(){
  var wrap = document.getElementById('excelPreviewWrap');
  var body = document.getElementById('excelPreviewBody');
  var stats = document.getElementById('excelPreviewStats');
  var btn = document.getElementById('btnSubmitExcelImport');
  if(!wrap || !body || !btn) return;
  if(!pendingExcelRows || pendingExcelRows.length === 0){
    wrap.style.display = 'none';
    body.innerHTML = '';
    btn.disabled = true;
    btn.textContent = 'Simpan Semua ke Server/Cloud (0)';
    return;
  }
  var existingNis = {};
  ((liveData && liveData.students) || []).forEach(function(s){
    if(s && s.nis) existingNis[String(s.nis).trim().toLowerCase()] = true;
  });
  var existingCls = {};
  ((liveData && liveData.classes) || []).forEach(function(c){
    if(c && c.name) existingCls[String(c.name).trim().toLowerCase()] = true;
  });
  var autoRfid = !!(document.getElementById('excelAutoRfid') && document.getElementById('excelAutoRfid').checked);
  var seen = {}, readyCount = 0, dupCount = 0, newClasses = {};
  var html = '';
  pendingExcelRows.forEach(function(r, idx){
    var nKey = r.nis.toLowerCase();
    var isDup = !!(existingNis[nKey] || seen[nKey]);
    seen[nKey] = true;
    if(isDup) dupCount++; else {
      readyCount++;
      if(!existingCls[r.className.toLowerCase()]) newClasses[r.className] = true;
    }
    var rfidLabel = r.rfidUid ? escH(r.rfidUid) : (autoRfid ? '<span style="color:#059669;font-weight:600;">Auto UID</span>' : '-');
    var clsBadge = !existingCls[r.className.toLowerCase()] ? (' <span class="badge badge-info">Kelas Baru</span>') : '';
    var stBadge = isDup ? '<span class="badge badge-warn">Duplikat NIS</span>' : '<span class="badge">Siap Impor</span>';
    html += '<tr><td>'+(idx+1)+'</td><td>'+escH(r.nis)+'</td><td><b>'+escH(r.fullName)+'</b></td><td>'+escH(r.className)+clsBadge+'</td><td>'+rfidLabel+'</td><td>'+escH(r.parentPhone||'-')+'</td><td>'+escH(r.homeroomTeacher||'-')+'</td><td>'+stBadge+'</td></tr>';
  });
  body.innerHTML = html;
  var newClsCount = Object.keys(newClasses).length;
  stats.textContent = readyCount + ' siswa siap disimpan' + (newClsCount > 0 ? (' • ' + newClsCount + ' kelas baru') : '') + (dupCount > 0 ? (' • ' + dupCount + ' duplikat NIS') : '');
  wrap.style.display = 'block';
  btn.disabled = (readyCount === 0);
  btn.textContent = 'Simpan Semua ke Server/Cloud (' + readyCount + ')';
}
function parseExcelPasteInput(){
  var txt = (document.getElementById('excelPasteInput') || {}).value || '';
  pendingExcelRawTable = parseSpreadsheetText(txt);
  reprocessExcelPreview();
}
async function handleStudentExcelFile(e){
  var file = e && e.target && e.target.files && e.target.files[0];
  if(!file) return;
  try{
    var buf = await file.arrayBuffer();
    var u8 = new Uint8Array(buf);
    if(u8.length >= 4 && u8[0] === 0x50 && u8[1] === 0x4B){
      pendingExcelRawTable = await parseXlsxArrayBuffer(buf);
      reprocessExcelPreview();
      toast('Membaca file Excel .xlsx (' + pendingExcelRows.length + ' siswa terdeteksi).');
      return;
    }
    if(u8.length >= 4 && u8[0] === 0xD0 && u8[1] === 0xCF && u8[2] === 0x11 && u8[3] === 0xE0){
      toast('Format .xls biner lama terdeteksi. Simpan ulang sebagai .xlsx / .csv di Excel atau Copy-Paste langsung datanya ke kotak di bawah!');
      return;
    }
    var txt = new TextDecoder('utf-8').decode(u8);
    pendingExcelRawTable = parseSpreadsheetText(txt);
    reprocessExcelPreview();
    toast('Membaca file "' + file.name + '" (' + pendingExcelRows.length + ' siswa terdeteksi).');
  }catch(err){
    toast('Gagal membaca file Excel: ' + ((err && err.message) || err) + '. Anda juga dapat Copy-Paste langsung dari Excel.');
  }
}
function clearExcelImport(){
  pendingExcelRawTable = [];
  pendingExcelRows = [];
  var f = document.getElementById('excelStudentFile'); if(f) f.value = '';
  var p = document.getElementById('excelPasteInput'); if(p) p.value = '';
  renderExcelImportPreview();
}
function submitImportStudentsPc(){
  reprocessExcelPreview();
  if(!pendingExcelRows || pendingExcelRows.length === 0){
    toast('Pilih file Excel (.xlsx/.xls/.csv) atau paste data siswa terlebih dahulu.');
    return;
  }
  var autoRfid = !!(document.getElementById('excelAutoRfid') && document.getElementById('excelAutoRfid').checked);
  sendCmd('IMPORT_STUDENTS', { rows: pendingExcelRows, autoGenerateRfid: autoRfid });
  clearExcelImport();
}

var pcLastUsbCode = '';
var pcLastUsbAt = 0;
var pcUsbWedgeBuf = '';
var pcUsbWedgeCount = 0;
var pcUsbWedgeStartAt = 0;
var pcUsbWedgeLastAt = 0;
var pcUsbSuppressButtonUntil = 0;
var pcUsbIdleTimer = null;
var pcScanInpIdleTimer = null;
var pcScanInpLastAt = 0;
var pcScanInpFastCount = 0;
var pcSerialPort = null;
var pcSerialReader = null;
var pcSerialActive = false;
var pcHidDevice = null;
var pcHidActive = false;
var pcHidCarry = '';
var pcHidTimer = null;
var pcHidPrevKeys = {};
var pcHostUsbSummary = '';

function playPcScanTone(isOk){
  try{
    var AC = window.AudioContext || window.webkitAudioContext;
    if(!AC) return;
    var ctx = new AC();
    var osc = ctx.createOscillator();
    var gain = ctx.createGain();
    osc.type = isOk ? 'sine' : 'square';
    osc.frequency.value = isOk ? 920 : 320;
    gain.gain.setValueAtTime(0.08, ctx.currentTime);
    gain.gain.exponentialRampToValueAtTime(0.001, ctx.currentTime + (isOk ? 0.14 : 0.24));
    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.start();
    osc.stop(ctx.currentTime + (isOk ? 0.15 : 0.25));
  }catch(_){}
}
function cleanUsbPayload(raw){
  var s = String(raw || '').replace(/[\u0000\u0002\u0003\r\n\t]+/g, '').trim();
  s = s.replace(/^](?:Q\d|C\d|E\d|A\d|d\d|[A-Za-z]\d)(?=.{3,})/, '');
  if(/^absenku;/i.test(s)) s = 'ABSENKU:' + s.slice(8);
  else if(/^absenku_server;/i.test(s)) s = 'ABSENKU_SERVER:' + s.slice(15);
  return s;
}
function findPcStudentByScan(students, rawCode){
  var clean = cleanUsbPayload(rawCode);
  var q = clean.toLowerCase();
  var qRfid = clean.toUpperCase().replace(/[:\s-]/g, '');
  return (students || []).find(function(s){
    if(!s) return false;
    var sRfid = String(s.rfidUid || '').trim().toUpperCase().replace(/[:\s-]/g, '');
    var sNis = String(s.nis || '').trim().toLowerCase();
    var sQr = String(s.qrCode || '').trim().toLowerCase();
    return (sRfid && sRfid === qRfid) || sQr === q || sNis === q || (sNis && ('absenku:' + sNis) === q);
  }) || null;
}
function isPcTextFocusEl(el){
  if(!el) return false;
  if(el.isContentEditable) return true;
  var tag = el.tagName ? el.tagName.toUpperCase() : '';
  if(tag === 'TEXTAREA') return true;
  if(tag !== 'INPUT') return false;
  var t = String(el.type || 'text').toLowerCase();
  return t === '' || t === 'text' || t === 'search' || t === 'password' || t === 'email' || t === 'url' || t === 'tel' || t === 'number' || t === 'date' || t === 'file';
}
function showScanPcFeedback(msg, isOk, detail){
  var box = document.getElementById('scanPcResultBox');
  if(!box) return;
  box.style.display = 'block';
  var isWarn = !!(detail && (detail.alreadyCheckedIn || String(detail.status || '').toUpperCase() === 'TERLAMBAT'));
  if(!isOk){
    box.style.background = '#fee2e2';
    box.style.color = '#991b1b';
    box.style.border = '1px solid #fecaca';
  } else if(isWarn){
    box.style.background = '#fef3c7';
    box.style.color = '#92400e';
    box.style.border = '1px solid #fde68a';
  } else {
    box.style.background = '#d1fae5';
    box.style.color = '#065f46';
    box.style.border = '1px solid #a7f3d0';
  }
  if(detail && detail.studentName){
    var pillBg = !isOk ? '#dc2626' : (isWarn ? '#d97706' : '#059669');
    var badge = escH(detail.badgeText || detail.status || 'TERCATAT');
    var meta = [detail.className, detail.nis ? ('NIS ' + detail.nis) : '', detail.method, detail.checkInTime ? ('Jam ' + detail.checkInTime) : ''].filter(Boolean).join(' • ');
    box.innerHTML = '<div style="display:flex;justify-content:space-between;align-items:center;gap:8px;flex-wrap:wrap;">' +
      '<div><div style="font-size:13.5px;font-weight:800;">' + escH(detail.studentName) + '</div>' +
      '<div style="font-size:11.5px;opacity:.9;margin-top:2px;">' + escH(meta) + '</div>' +
      '<div style="font-size:11.5px;margin-top:3px;">' + escH(msg) + '</div></div>' +
      '<span style="background:' + pillBg + ';color:#fff;padding:4px 10px;border-radius:999px;font-size:11px;font-weight:800;white-space:nowrap;">' + badge + '</span>' +
      '</div>';
  } else {
    box.innerHTML = '<div>' + escH(msg) + '</div>';
  }
}
function detectPcScanMethod(code, selectedMethod){
  if(selectedMethod === 'QR' || selectedMethod === 'RFID') return selectedMethod;
  var clean = cleanUsbPayload(code);
  var lower = clean.toLowerCase();
  if(/^absenku[:;]/i.test(lower) || /^absenku_pc\|/i.test(lower) || /^absenku_server[:;]/i.test(lower) || /^srv-/i.test(lower) || /^https?:\/\//i.test(lower) || clean.charAt(0) === '{'){
    return 'QR';
  }
  var hexCand = clean.replace(/[:\s-]/g, '');
  var isHexRfid = /^[0-9A-Fa-f]{6,20}$/.test(hexCand) && (hexCand.length % 2 === 0) && !/[_\/|.]/.test(clean);
  var isDecRfid = /^[0-9]{6,16}$/.test(clean);
  if(!(isHexRfid || isDecRfid)) return 'QR';
  var stu = findPcStudentByScan(liveData && liveData.students ? liveData.students : [], clean);
  if(stu){
    var sR = String(stu.rfidUid || '').trim().toUpperCase().replace(/[:\s-]/g, '');
    if(sR && sR === hexCand.toUpperCase()) return 'RFID';
    return 'QR';
  }
  return 'RFID';
}
function processUsbScannedCode(rawCode, sourceLabel){
  if(pcUsbIdleTimer){ clearTimeout(pcUsbIdleTimer); pcUsbIdleTimer = null; }
  if(pcScanInpIdleTimer){ clearTimeout(pcScanInpIdleTimer); pcScanInpIdleTimer = null; }
  pcScanInpFastCount = 0;
  var clean = cleanUsbPayload(rawCode);
  if(clean.length < 3) return;
  var now = Date.now();
  if(clean === pcLastUsbCode && (now - pcLastUsbAt) < 1100) return;
  pcLastUsbCode = clean;
  pcLastUsbAt = now;
  var selMethod = (document.getElementById('scanMethod') || {}).value || 'AUTO';
  var resolvedMethod = detectPcScanMethod(clean, selMethod);
  var ses = (document.getElementById('scanSession') || {}).value || 'MORNING';
  var inp = document.getElementById('scanCode');
  if(inp) inp.value = clean;
  showScanPcFeedback('Memproses ' + (sourceLabel || 'USB') + ' [' + resolvedMethod + ']: ' + clean + '...', true);
  sendCmd('SCAN',{code:clean,method:resolvedMethod,session:ses,allowOnHoliday:false});
  if(inp) inp.value = '';
}
function toggleUsbGlobalCapture(){
  var chk = document.getElementById('chkUsbGlobalCapture');
  var badge = document.getElementById('pcUsbScannerBadge');
  if(!badge || pcSerialActive || pcHidActive) return;
  if(chk && chk.checked){
    badge.textContent = pcHostUsbSummary ? ('USB HID Siap • ' + pcHostUsbSummary) : 'USB HID Auto Siap';
    badge.style.background = '#d1fae5';
    badge.style.color = '#065f46';
  } else {
    badge.textContent = 'USB Manual Kolom';
    badge.style.background = '#e2e8f0';
    badge.style.color = '#475569';
  }
}
function fetchHostUsbDevices(notify){
  var txtEl = document.getElementById('pcUsbDetectedText');
  if(!isHttpContext() || (!localServerOnline && !isLoopbackUrl(location.origin) && !isLanOrNonLocalhostIp())){
    if(txtEl) txtEl.textContent = 'USB HID Auto aktif (colok HC-P10 & scan; atau klik Hubungkan USB HID / USB-COM di Chrome/Edge).';
    if(notify) toast('Colokkan HC-P10 ke PC lalu langsung scan QR, atau klik Hubungkan USB HID / USB-COM.');
    return;
  }
  fetch('/api/usb-devices').then(function(r){ return r.json(); }).then(function(d){
    if(d && d.summary){
      pcHostUsbSummary = d.connected ? String(d.summary) : '';
      if(txtEl) txtEl.textContent = String(d.summary);
      toggleUsbGlobalCapture();
      if(notify) toast(String(d.summary));
    }
  }).catch(function(){
    if(txtEl) txtEl.textContent = 'Siap menangkap USB QR (HC-P10) / HID / Serial dari PC.';
  });
}
function isPcButtonLikeEl(el){
  if(!el || !el.tagName) return false;
  var tag = el.tagName.toUpperCase();
  if(tag === 'BUTTON' || tag === 'SUMMARY') return true;
  if(tag === 'A' && el.hasAttribute('href')) return true;
  if(tag === 'INPUT'){
    var t = String(el.type || '').toLowerCase();
    return t === 'button' || t === 'submit' || t === 'reset' || t === 'checkbox' || t === 'radio';
  }
  return false;
}
function resolvePcUsbKeyChar(e){
  if(e && e.key && e.key.length === 1) return e.key;
  var code = e && e.code ? String(e.code) : '';
  if(!code) return '';
  var shift = !!(e && e.shiftKey);
  if(/^Digit[0-9]$/.test(code)){
    var d = code.slice(5);
    if(!shift) return d;
    return { '1':'!', '2':'@', '3':'#', '4':'$', '5':'%', '6':'^', '7':'&', '8':'*', '9':'(', '0':')' }[d] || d;
  }
  if(/^Numpad[0-9]$/.test(code)) return code.slice(6);
  if(/^Key[A-Z]$/.test(code)){
    var ch = code.slice(3);
    return shift ? ch : ch.toLowerCase();
  }
  var map = {
    Minus: shift ? '_' : '-',
    Equal: shift ? '+' : '=',
    BracketLeft: shift ? '{' : '[',
    BracketRight: shift ? '}' : ']',
    Backslash: shift ? '|' : '\\',
    Semicolon: shift ? ':' : ';',
    Quote: shift ? '"' : "'",
    Comma: shift ? '<' : ',',
    Period: shift ? '>' : '.',
    Slash: shift ? '?' : '/',
    Space: ' ',
    NumpadDivide: '/',
    NumpadMultiply: '*',
    NumpadSubtract: '-',
    NumpadAdd: '+',
    NumpadDecimal: '.'
  };
  return map[code] || '';
}
function pcHidUsageToChar(usageId, shift){
  if(usageId >= 0x04 && usageId <= 0x1D){
    var ch = String.fromCharCode(97 + (usageId - 0x04));
    return shift ? ch.toUpperCase() : ch;
  }
  if(usageId >= 0x1E && usageId <= 0x26){
    if(shift) return ['!','@','#','$','%','^','&','*','('][usageId - 0x1E];
    return String(1 + (usageId - 0x1E));
  }
  if(usageId === 0x27) return shift ? ')' : '0';
  if(usageId === 0x28 || usageId === 0x58 || usageId === 0x2B) return '\n';
  if(usageId === 0x2C) return ' ';
  var sym = {
    0x2D: shift ? '_' : '-', 0x2E: shift ? '+' : '=',
    0x2F: shift ? '{' : '[', 0x30: shift ? '}' : ']',
    0x31: shift ? '|' : '\\', 0x33: shift ? ':' : ';',
    0x34: shift ? '"' : "'", 0x36: shift ? '<' : ',',
    0x37: shift ? '>' : '.', 0x38: shift ? '?' : '/',
    0x62: '0'
  };
  if(sym[usageId]) return sym[usageId];
  if(usageId >= 0x59 && usageId <= 0x61) return String(1 + (usageId - 0x59));
  return '';
}
function extractPcHidPosText(dataView){
  if(!dataView || dataView.byteLength === 0) return '';
  var bytes = new Uint8Array(dataView.buffer, dataView.byteOffset, dataView.byteLength);
  var isBootKbd = bytes.length >= 3 && bytes.length <= 8 && (bytes[1] & 0xFF) === 0;
  if(isBootKbd){
    for(var bi=2; bi<bytes.length; bi++){
      var u = bytes[bi] & 0xFF;
      if(u !== 0 && (u < 0x04 || u > 0x65)){ isBootKbd = false; break; }
    }
  }
  if(isBootKbd){
    var mod = bytes[0] & 0xFF;
    var shift = (mod & 0x22) !== 0;
    var curKeys = {};
    var kbdOut = '';
    for(var ki=2; ki<bytes.length; ki++){
      var usage = bytes[ki] & 0xFF;
      if(usage !== 0){
        curKeys[usage] = true;
        if(!pcHidPrevKeys[usage]){
          kbdOut += pcHidUsageToChar(usage, shift);
        }
      }
    }
    pcHidPrevKeys = curKeys;
    return kbdOut;
  }
  var utfDecoder = (typeof TextDecoder !== 'undefined') ? new TextDecoder('utf-8') : null;
  if(bytes.length >= 3){
    var b0 = bytes[0] & 0xFF;
    var b1 = bytes[1] & 0xFF;
    if(b1 > 0 && b1 <= bytes.length - 2){
      var trailZero = true;
      for(var tz=2+b1; tz<bytes.length; tz++){
        if((bytes[tz] & 0xFF) !== 0){ trailZero = false; break; }
      }
      var nonPrintableId = (b0 < 0x20 || b0 > 0x7E);
      if(nonPrintableId || (bytes.length >= 8 && trailZero)){
        var end1 = 2 + b1;
        while(end1 > 2 && (bytes[end1 - 1] & 0xFF) === 0) end1--;
        if(end1 > 2){
          var sl1 = bytes.subarray(2, end1);
          if(utfDecoder) return utfDecoder.decode(sl1);
          var s1 = '';
          for(var j=0;j<sl1.length;j++){ s1 += String.fromCharCode(sl1[j] & 0xFF); }
          return s1;
        }
      }
    }
    if(b0 > 0 && b0 <= bytes.length - 1 && (b0 >= 3 || (bytes[1] >= 0x20 && bytes[1] <= 0x7E))){
      var ok0 = true;
      for(var i=1;i<=b0;i++){
        var ch = bytes[i] & 0xFF;
        if(!(ch === 10 || ch === 13 || ch === 9 || (ch >= 32 && ch <= 126))){ ok0 = false; break; }
      }
      if(ok0){
        var sl0 = bytes.subarray(1, 1 + b0);
        if(utfDecoder) return utfDecoder.decode(sl0);
        var s0 = '';
        for(var m=0;m<sl0.length;m++){ s0 += String.fromCharCode(sl0[m] & 0xFF); }
        return s0;
      }
    }
  }
  var cleanBytes = [];
  for(var k=0;k<bytes.length;k++){
    var c = bytes[k] & 0xFF;
    if(c !== 0) cleanBytes.push(c);
  }
  if(!cleanBytes.length) return '';
  if(utfDecoder) return utfDecoder.decode(new Uint8Array(cleanBytes));
  var raw = '';
  for(var r=0;r<cleanBytes.length;r++){
    var rc = cleanBytes[r];
    if(rc === 10 || rc === 13 || rc === 9 || (rc >= 32 && rc <= 126)) raw += String.fromCharCode(rc);
  }
  return raw;
}
function handlePcHidReport(ev){
  var txt = extractPcHidPosText(ev && ev.data);
  if(!txt) return;
  if(pcHidTimer){ clearTimeout(pcHidTimer); pcHidTimer = null; }
  pcHidCarry += txt;
  var lines = pcHidCarry.split(/[\r\n\t\u0003]+/);
  pcHidCarry = lines.pop() || '';
  for(var i=0;i<lines.length;i++){
    var ln = cleanUsbPayload(lines[i]);
    if(ln.length >= 3) processUsbScannedCode(ln, 'USB HID Direct');
  }
  if(cleanUsbPayload(pcHidCarry).length >= 3){
    pcHidTimer = setTimeout(function(){
      var rem = cleanUsbPayload(pcHidCarry);
      pcHidCarry = '';
      if(rem.length >= 3) processUsbScannedCode(rem, 'USB HID Direct');
    }, 180);
  }
}
function hasReadablePcHidCollection(dev){
  if(!dev || !dev.collections || !dev.collections.length) return true;
  for(var i=0;i<dev.collections.length;i++){
    var c = dev.collections[i];
    if(!c) continue;
    var isProtectedBoot = (c.usagePage === 1 && (c.usage === 2 || c.usage === 6 || c.usage === 7));
    if(!isProtectedBoot && ((c.inputReports && c.inputReports.length > 0) || c.usagePage >= 0x80)){
      return true;
    }
  }
  return false;
}
async function openPcHidDevice(dev, silent){
  if(!dev) return false;
  var btn = document.getElementById('btnUsbHidConnect');
  var badge = document.getElementById('pcUsbScannerBadge');
  if(pcHidDevice && pcHidDevice !== dev){
    try{ pcHidDevice.removeEventListener('inputreport', handlePcHidReport); }catch(_){}
    try{ if(pcHidDevice.opened) await pcHidDevice.close(); }catch(_){}
  }
  pcHidDevice = dev;
  pcHidPrevKeys = {};
  if(!pcHidDevice.opened) await pcHidDevice.open();
  pcHidDevice.removeEventListener('inputreport', handlePcHidReport);
  pcHidDevice.addEventListener('inputreport', handlePcHidReport);
  pcHidActive = true;
  if(btn){ btn.textContent = 'Putuskan USB HID'; btn.blur(); }
  var readableHidPos = hasReadablePcHidCollection(pcHidDevice);
  var nameLabel = pcHidDevice.productName || 'Scanner USB';
  if(badge){
    badge.textContent = readableHidPos ? ('WebHID: ' + nameLabel) : ('USB HID Keyboard: ' + nameLabel);
    badge.style.background = readableHidPos ? '#dbeafe' : '#d1fae5';
    badge.style.color = readableHidPos ? '#1e40af' : '#065f46';
  }
  if(!silent){
    if(readableHidPos){
      toast('USB HID terhubung otomatis: ' + nameLabel + '. Langsung tempel QR ke reader!');
    } else {
      toast('Mode USB HID Keyboard terdeteksi (' + nameLabel + '). Langsung tempel QR tanpa perlu klik Hubungkan lagi!');
    }
  }
  return true;
}
async function autoReconnectPcUsbHid(){
  if(!navigator || !('hid' in navigator)) return;
  try{
    var devs = await navigator.hid.getDevices();
    if(devs && devs.length && !pcHidActive){
      await openPcHidDevice(devs[0], true);
    }
  }catch(_){}
}
async function autoReconnectPcUsbSerial(){
  if(!navigator || !('serial' in navigator) || pcSerialActive) return;
  try{
    var ports = await navigator.serial.getPorts();
    if(ports && ports.length){
      var baud = parseInt((document.getElementById('usbSerialBaud') || {}).value || '9600', 10) || 9600;
      await startPcSerialPortLoop(ports[0], baud, true);
    }
  }catch(_){}
}
if(typeof navigator !== 'undefined' && 'hid' in navigator && navigator.hid && navigator.hid.addEventListener){
  navigator.hid.addEventListener('connect', function(ev){
    if(ev && ev.device && !pcHidActive){
      openPcHidDevice(ev.device, false).catch(function(){});
    }
  });
  navigator.hid.addEventListener('disconnect', function(ev){
    if(ev && pcHidDevice && ev.device === pcHidDevice){
      pcHidActive = false;
      pcHidDevice = null;
      pcHidCarry = '';
      var btn = document.getElementById('btnUsbHidConnect');
      if(btn) btn.textContent = 'Hubungkan USB HID';
      toggleUsbGlobalCapture();
    }
  });
}
async function togglePcUsbHid(){
  var btn = document.getElementById('btnUsbHidConnect');
  if(btn) btn.blur();
  if(pcHidActive){
    pcHidActive = false;
    if(pcHidTimer){ clearTimeout(pcHidTimer); pcHidTimer = null; }
    pcHidCarry = '';
    pcHidPrevKeys = {};
    try{ if(pcHidDevice){ pcHidDevice.removeEventListener('inputreport', handlePcHidReport); await pcHidDevice.close(); } }catch(_){}
    pcHidDevice = null;
    if(btn) btn.textContent = 'Hubungkan USB HID';
    toggleUsbGlobalCapture();
    toast('Koneksi WebHID diputuskan.');
    return;
  }
  if(!navigator || !('hid' in navigator)){
    toast('Browser ini langsung membaca scanner sebagai USB HID Keyboard. Tempel QR langsung ke HC-P10!');
    return;
  }
  try{
    var granted = await navigator.hid.getDevices();
    if(granted && granted.length){
      await openPcHidDevice(granted[0], false);
      return;
    }
    var devs = await navigator.hid.requestDevice({ filters: [] });
    if(!devs || !devs.length) return;
    await openPcHidDevice(devs[0], false);
  }catch(err){
    pcHidActive = false;
    if(btn) btn.textContent = 'Hubungkan USB HID';
    toggleUsbGlobalCapture();
    if(err && err.name !== 'NotFoundError'){
      toast('Gagal membuka USB HID: ' + (err.message || err));
    }
  }
}
async function startPcSerialPortLoop(port, baud, silent){
  var btn = document.getElementById('btnUsbSerialConnect');
  var badge = document.getElementById('pcUsbScannerBadge');
  pcSerialPort = port;
  if(!pcSerialPort.readable) await pcSerialPort.open({ baudRate: baud });
  pcSerialActive = true;
  if(btn){ btn.textContent = 'Putuskan USB-COM'; btn.blur(); }
  if(badge){
    badge.textContent = 'USB-COM (' + baud + ' bps)';
    badge.style.background = '#dbeafe';
    badge.style.color = '#1e40af';
  }
  if(!silent) toast('USB QR/RFID Serial terhubung (' + baud + ' bps)! Silakan scan QR/kartu.');
  var decoder = new TextDecoder();
  var carry = '';
  var carryTimer = null;
  while(pcSerialActive && pcSerialPort && pcSerialPort.readable){
    pcSerialReader = pcSerialPort.readable.getReader();
    try{
      while(pcSerialActive){
        var res = await pcSerialReader.read();
        if(res.done) break;
        if(res.value){
          if(carryTimer){ clearTimeout(carryTimer); carryTimer = null; }
          carry += decoder.decode(res.value, { stream: true });
          var lines = carry.split(/[\r\n\t\u0003]+/);
          carry = lines.pop() || '';
          for(var i=0;i<lines.length;i++){
            var line = cleanUsbPayload(lines[i]);
            if(line.length >= 3) processUsbScannedCode(line, 'USB-COM');
          }
          if(cleanUsbPayload(carry).length >= 3){
            carryTimer = setTimeout(function(){
              var rem = cleanUsbPayload(carry);
              carry = '';
              if(rem.length >= 3) processUsbScannedCode(rem, 'USB-COM');
            }, 160);
          }
        }
      }
    } finally {
      if(carryTimer){ clearTimeout(carryTimer); carryTimer = null; }
      try{ pcSerialReader.releaseLock(); }catch(_){}
    }
  }
}
async function togglePcUsbSerial(){
  var btn = document.getElementById('btnUsbSerialConnect');
  if(btn) btn.blur();
  if(pcSerialActive){
    pcSerialActive = false;
    try{ if(pcSerialReader) await pcSerialReader.cancel(); }catch(_){}
    try{ if(pcSerialPort) await pcSerialPort.close(); }catch(_){}
    pcSerialReader = null;
    pcSerialPort = null;
    if(btn) btn.textContent = 'Hubungkan USB-COM';
    toggleUsbGlobalCapture();
    toast('Koneksi USB-COM Serial diputuskan.');
    return;
  }
  if(!navigator || !('serial' in navigator)){
    toast('Mode USB-COM Serial hanya tersedia di Chrome/Edge (HTTPS/localhost). Untuk browser ini, langsung scan saja via mode USB HID Auto!');
    return;
  }
  try{
    var baud = parseInt((document.getElementById('usbSerialBaud') || {}).value || '9600', 10) || 9600;
    var port = await navigator.serial.requestPort();
    await startPcSerialPortLoop(port, baud, false);
  }catch(err){
    pcSerialActive = false;
    if(btn) btn.textContent = 'Hubungkan USB-COM';
    toggleUsbGlobalCapture();
    if(err && err.name !== 'NotFoundError'){
      toast('Gagal membuka USB-COM Serial: ' + (err.message || err));
    }
  }
}
(function bindPcScanInput(){
  var inp = document.getElementById('scanCode');
  if(!inp) return;
  inp.addEventListener('input', function(){
    var val = String(inp.value || '');
    if(val.indexOf('\n') >= 0 || val.indexOf('\r') >= 0 || val.indexOf('\t') >= 0){
      processUsbScannedCode(val, 'USB Scanner');
      return;
    }
    var now = Date.now();
    var dt = now - pcScanInpLastAt;
    pcScanInpLastAt = now;
    if(dt > 0 && dt <= 95) pcScanInpFastCount++;
    else if(dt > 320) pcScanInpFastCount = 0;
    if(pcScanInpIdleTimer){ clearTimeout(pcScanInpIdleTimer); pcScanInpIdleTimer = null; }
    var clean = cleanUsbPayload(val);
    if(clean.length >= 4 && (pcScanInpFastCount >= 2 || (/^absenku[:;_]/i.test(clean) && clean.length >= 10))){
      pcScanInpIdleTimer = setTimeout(function(){
        var cur = cleanUsbPayload(inp.value);
        if(cur.length >= 4) processUsbScannedCode(cur, 'USB Scanner');
      }, 180);
    }
  });
})();
document.addEventListener('keydown', function(e){
  var active = document.activeElement;
  var scanInp = document.getElementById('scanCode');
  var chk = document.getElementById('chkUsbGlobalCapture');
  var now = Date.now();
  var isCtrlTerminator = e.ctrlKey && !e.altKey && !e.metaKey && (e.key === 'j' || e.key === 'J' || e.key === 'm' || e.key === 'M');
  if(isCtrlTerminator){
    if(active === scanInp && scanInp && cleanUsbPayload(scanInp.value).length >= 3){
      e.preventDefault();
      e.stopPropagation();
      processUsbScannedCode(scanInp.value, 'USB Scanner');
      return;
    }
    if(chk && chk.checked && !isPcTextFocusEl(active) && pcUsbWedgeBuf.length > 0){
      var candCtrl = cleanUsbPayload(pcUsbWedgeBuf);
      var okCtrl = candCtrl.length >= 3 && (pcUsbWedgeCount >= 1 || candCtrl.length >= 4);
      pcUsbWedgeBuf = '';
      pcUsbWedgeCount = 0;
      if(pcUsbIdleTimer){ clearTimeout(pcUsbIdleTimer); pcUsbIdleTimer = null; }
      if(okCtrl){
        e.preventDefault();
        e.stopPropagation();
        processUsbScannedCode(candCtrl, 'USB HID');
      }
      return;
    }
  }
  if(e.ctrlKey || e.altKey || e.metaKey) return;
  if(e.key === 'Shift' || e.key === 'CapsLock' || e.key === 'NumLock' || e.key === 'ScrollLock' || e.key === 'Control' || e.key === 'Alt' || e.key === 'Meta') return;
  if(active === scanInp && (e.key === 'Tab' || e.key === 'Enter') && scanInp && cleanUsbPayload(scanInp.value).length >= 3){
    e.preventDefault();
    processUsbScannedCode(scanInp.value, 'USB Scanner');
    return;
  }
  if(!chk || !chk.checked) return;
  if(isPcTextFocusEl(active)) return;

  var delta = now - pcUsbWedgeLastAt;
  if(active && active.tagName && active.tagName.toUpperCase() === 'SELECT' && e.key && e.key.length === 1 && (pcUsbWedgeCount >= 1 || delta <= 420)){
    e.preventDefault();
    if(active.blur) active.blur();
  }
  if(delta > 420){
    pcUsbWedgeBuf = '';
    pcUsbWedgeCount = 0;
    pcUsbWedgeStartAt = now;
  } else if(!pcUsbWedgeBuf){
    pcUsbWedgeStartAt = now;
  }
  pcUsbWedgeLastAt = now;
  if(pcUsbIdleTimer){ clearTimeout(pcUsbIdleTimer); pcUsbIdleTimer = null; }

  if(e.key === 'Enter' || e.key === 'Tab'){
    var cand = cleanUsbPayload(pcUsbWedgeBuf);
    var elapsed = now - pcUsbWedgeStartAt;
    var okBurst = cand.length >= 3 && (pcUsbWedgeCount >= 1 || /^absenku[:;_]/i.test(cand) || /^srv-/i.test(cand) || (cand.length >= 4 && elapsed <= 2200));
    pcUsbWedgeBuf = '';
    pcUsbWedgeCount = 0;
    if(okBurst){
      e.preventDefault();
      e.stopPropagation();
      pcUsbSuppressButtonUntil = now + 700;
      if(isPcButtonLikeEl(active) && active.blur) active.blur();
      processUsbScannedCode(cand, 'USB HID');
      return;
    }
    if(now < pcUsbSuppressButtonUntil && isPcButtonLikeEl(active)){
      e.preventDefault();
      e.stopPropagation();
    }
    return;
  }
  if((e.key === ' ' || e.code === 'Space') && isPcButtonLikeEl(active) && (pcUsbWedgeBuf.length > 0 || now < pcUsbSuppressButtonUntil)){
    e.preventDefault();
    e.stopPropagation();
  }
  var keyCh = resolvePcUsbKeyChar(e);
  if(keyCh){
    if(delta <= 420 || !pcUsbWedgeBuf){
      if(pcUsbWedgeBuf.length > 0) pcUsbWedgeCount++;
      if(pcUsbWedgeBuf.length < 512) pcUsbWedgeBuf += keyCh;
      pcUsbSuppressButtonUntil = now + 700;
      if(isPcButtonLikeEl(active) && active.blur && (pcUsbWedgeCount >= 1 || pcUsbWedgeBuf.length >= 2)){
        active.blur();
      }
      var curCand = cleanUsbPayload(pcUsbWedgeBuf);
      if(curCand.length >= 3 && (pcUsbWedgeCount >= 1 || /^absenku[:;_]/i.test(curCand))){
        pcUsbIdleTimer = setTimeout(function(){
          var finalCand = cleanUsbPayload(pcUsbWedgeBuf);
          var count = pcUsbWedgeCount;
          pcUsbWedgeBuf = '';
          pcUsbWedgeCount = 0;
          if(finalCand.length >= 3 && (count >= 1 || /^absenku[:;_]/i.test(finalCand) || finalCand.length >= 4)){
            processUsbScannedCode(finalCand, 'USB HID');
          }
        }, 200);
      }
    }
  }
}, true);
document.addEventListener('keyup', function(e){
  var active = document.activeElement;
  if(Date.now() < pcUsbSuppressButtonUntil && isPcButtonLikeEl(active) && (e.key === 'Enter' || e.key === ' ')){
    e.preventDefault();
    e.stopPropagation();
    if(active.blur) active.blur();
  }
}, true);
function submitScan(e){
  e.preventDefault();
  var code = document.getElementById('scanCode').value.trim();
  if(!code) return;
  processUsbScannedCode(code, 'Input PC');
}
function submitHoliday(e){
  e.preventDefault();
  sendCmd('ADD_HOLIDAY',{dateKey:document.getElementById('holDate').value,title:document.getElementById('holTitle').value,category:'SEKOLAH'});
  document.getElementById('holTitle').value='';
}
function onStuClassSelectChange(){
  var selVal = (document.getElementById('stuClassSelect') || {}).value || '';
  var man = document.getElementById('stuClassManual');
  if(man && selVal) man.value = selVal;
}
function generateAutoRfidPc(){
  var used = {};
  ((liveData && liveData.students) || []).forEach(function(s){
    if(s && s.rfidUid) used[String(s.rfidUid).toUpperCase()] = true;
  });
  var uid = '';
  for(var i=0;i<30;i++){
    var hex = '04';
    for(var j=0;j<6;j++) hex += '0123456789ABCDEF'.charAt(Math.floor(Math.random()*16));
    if(!used[hex]){ uid = hex; break; }
  }
  document.getElementById('stuRfidInput').value = uid || '04A1B2C3';
}
function submitAddStudentPc(e){
  e.preventDefault();
  var nis = document.getElementById('stuNisInput').value.trim();
  var fullName = document.getElementById('stuNameInput').value.trim();
  var clsManual = (document.getElementById('stuClassManual') || {}).value.trim();
  var clsSel = (document.getElementById('stuClassSelect') || {}).value.trim();
  var className = clsManual || clsSel;
  if(!nis || !fullName || !className){ toast('NIS, Nama Siswa, dan Nama Kelas wajib diisi!'); return; }
  var rfidUid = (document.getElementById('stuRfidInput') || {}).value.trim();
  var parentPhone = (document.getElementById('stuPhoneInput') || {}).value.trim();
  var homeroomTeacher = (document.getElementById('stuTeacherInput') || {}).value.trim();
  sendCmd('ADD_STUDENT', {
    nis: nis, fullName: fullName, className: className,
    rfidUid: rfidUid, parentPhone: parentPhone, homeroomTeacher: homeroomTeacher,
    facePhotoBase64: pendingSingleStuFaceB64 || ''
  });
  document.getElementById('stuNisInput').value = '';
  document.getElementById('stuNameInput').value = '';
  document.getElementById('stuRfidInput').value = '';
  document.getElementById('stuPhoneInput').value = '';
  pendingSingleStuFaceB64 = '';
  var sfInp = document.getElementById('stuFaceFileInput'); if(sfInp) sfInp.value = '';
  var sfThumb = document.getElementById('stuFacePreviewThumb'); if(sfThumb) sfThumb.style.display = 'none';
}
function submitSettingsPc(e){
  e.preventDefault();
  var cur = (liveData && liveData.settings) || {};
  var bhVal = parseInt(document.getElementById('setBreakHour').value, 10);
  var bmVal = parseInt(document.getElementById('setBreakMin').value, 10);
  var btVal = parseInt(document.getElementById('setBreakTol').value, 10);
  var ftVal = parseInt((document.getElementById('setFaceMatchThreshold') || {}).value, 10);
  sendCmd('SAVE_SETTINGS', {
    schoolName: cur.schoolName || ACTIVE_CFG.schoolName || 'AbsenKu Sekolah',
    startHour: cur.startHour != null ? cur.startHour : 7,
    startMinute: cur.startMinute != null ? cur.startMinute : 0,
    lateToleranceMinutes: cur.lateToleranceMinutes != null ? cur.lateToleranceMinutes : 15,
    fridayHoliday: !!document.getElementById('setFridayHoliday').checked,
    saturdayHoliday: !!document.getElementById('setSaturdayHoliday').checked,
    sundayHoliday: !!document.getElementById('setSundayHoliday').checked,
    breakAttendanceEnabled: !!document.getElementById('setBreakEnabled').checked,
    breakReturnHour: isNaN(bhVal) ? 10 : Math.max(0, Math.min(23, bhVal)),
    breakReturnMinute: isNaN(bmVal) ? 15 : Math.max(0, Math.min(59, bmVal)),
    breakToleranceMinutes: isNaN(btVal) ? 10 : Math.max(0, Math.min(180, btVal)),
    faceIdEnabled: !!(document.getElementById('setFaceIdEnabled') && document.getElementById('setFaceIdEnabled').checked),
    faceMatchThreshold: isNaN(ftVal) ? 30 : Math.max(30, Math.min(95, ftVal))
  });
}

function pwaAvatarHtml(s){
  if(s && s.facePhotoBase64){
    return '<img class="av-thumb" src="data:image/jpeg;base64,' + escH(s.facePhotoBase64) + '" alt="Foto">';
  }
  var init = ((s && s.fullName) || 'S').trim().charAt(0).toUpperCase();
  return '<span class="av-ph">' + escH(init) + '</span>';
}
function pwaFaceStatusBadge(s){
  if(s && (s.faceEnrolled || (s.faceTemplate && s.faceTemplate.length > 0))){
    return '<span class="badge" style="font-size:10px;padding:2px 7px;">Face ID Siap</span>';
  }
  if(s && s.facePhotoBase64 && s.faceEnrolledAt === 'NO_FACE_DETECTED'){
    return '<span class="badge badge-err" style="font-size:10px;padding:2px 7px;">Wajah Tdk Jelas</span>';
  }
  if(s && s.facePhotoBase64){
    return '<span class="badge badge-warn" style="font-size:10px;padding:2px 7px;">Diproses HP</span>';
  }
  return '<span class="badge" style="font-size:10px;padding:2px 7px;background:#f1f5f9;color:#64748b;">Belum Ada</span>';
}
function compressPwaImageSourceToB64(sourceImg, maxDim, callback){
  var w = sourceImg.naturalWidth || sourceImg.videoWidth || 180;
  var h = sourceImg.naturalHeight || sourceImg.videoHeight || 180;
  if(!w || !h){ callback(''); return; }
  var scale = Math.min(1, maxDim / Math.max(w, h));
  var dw = Math.max(60, Math.round(w * scale));
  var dh = Math.max(60, Math.round(h * scale));
  var cvs = document.createElement('canvas');
  cvs.width = dw; cvs.height = dh;
  var ctx = cvs.getContext('2d');
  ctx.drawImage(sourceImg, 0, 0, dw, dh);
  var qualities = [0.78, 0.62, 0.48, 0.35];
  var best = '';
  for(var i=0;i<qualities.length;i++){
    var dataUrl = cvs.toDataURL('image/jpeg', qualities[i]);
    var raw = dataUrl.indexOf(',') >= 0 ? dataUrl.split(',')[1] : dataUrl;
    best = raw;
    if(raw.length <= 16000) break;
  }
  callback(best);
}
function compressPwaFileToB64(file, callback){
  if(!file){ callback(''); return; }
  var reader = new FileReader();
  reader.onload = function(ev){
    var img = new Image();
    img.onload = function(){ compressPwaImageSourceToB64(img, 180, callback); };
    img.onerror = function(){ callback(''); };
    img.src = ev.target.result;
  };
  reader.readAsDataURL(file);
}
function onSingleStuFacePicked(input){
  var file = input && input.files && input.files[0];
  var thumb = document.getElementById('stuFacePreviewThumb');
  if(!file){ pendingSingleStuFaceB64 = ''; if(thumb) thumb.style.display = 'none'; return; }
  compressPwaFileToB64(file, function(b64){
    pendingSingleStuFaceB64 = b64;
    if(thumb && b64){ thumb.src = 'data:image/jpeg;base64,' + b64; thumb.style.display = 'inline-block'; }
  });
}
function renderFaceManageList(){
  var body = document.getElementById('faceManageBody');
  if(!body) return;
  var q = String((document.getElementById('faceStuSearch') || {}).value || '').trim().toLowerCase();
  var list = ((liveData && liveData.students) || []).filter(function(s){
    if(!q) return true;
    var hay = (String(s.fullName||'') + ' ' + String(s.nis||'') + ' ' + String(s.className||'')).toLowerCase();
    return hay.indexOf(q) >= 0;
  });
  var html = '';
  list.forEach(function(s){
    html += '<tr><td><div style="display:flex;align-items:center;gap:8px;">'+pwaAvatarHtml(s)+'<div><b>'+escH(s.fullName)+'</b><br><small style="color:#64748b;">NIS '+escH(s.nis)+'</small></div></div></td>'+
      '<td>'+escH(s.className||'-')+'</td>'+
      '<td>'+pwaFaceStatusBadge(s)+'</td>'+
      '<td><button type="button" class="btn btn-xs" onclick="openPwaFaceModal(\''+escH(s.id)+'\')">Input / Ubah Foto</button></td></tr>';
  });
  body.innerHTML = html || '<tr><td colspan="4" style="text-align:center;color:#64748b;">Belum ada siswa yang cocok.</td></tr>';
}
function openPwaFaceModal(studentId){
  var stu = ((liveData && liveData.students) || []).find(function(s){ return s.id === studentId; });
  if(!stu) return;
  activePwaFaceStudentId = stu.id;
  modalPwaFaceB64 = stu.facePhotoBase64 || '';
  document.getElementById('pwaFaceModalTitle').textContent = 'Face ID: ' + stu.fullName;
  document.getElementById('pwaFaceModalSub').textContent = 'NIS ' + stu.nis + ' • ' + (stu.className || '');
  var fInp = document.getElementById('pwaFaceFile'); if(fInp) fInp.value = '';
  stopPwaWebcam();
  updatePwaFaceModalPreview();
  document.getElementById('pwaFaceModal').style.display = 'flex';
}
function closePwaFaceModal(){
  stopPwaWebcam();
  document.getElementById('pwaFaceModal').style.display = 'none';
}
function updatePwaFaceModalPreview(){
  var img = document.getElementById('pwaFacePreview');
  var empty = document.getElementById('pwaFaceEmpty');
  if(modalPwaFaceB64){
    img.src = 'data:image/jpeg;base64,' + modalPwaFaceB64;
    img.style.display = 'block';
    empty.style.display = 'none';
  } else {
    img.style.display = 'none';
    empty.style.display = 'block';
  }
}
function onPwaModalFaceFile(input){
  var file = input && input.files && input.files[0];
  if(!file) return;
  stopPwaWebcam();
  compressPwaFileToB64(file, function(b64){
    modalPwaFaceB64 = b64;
    updatePwaFaceModalPreview();
  });
}
function togglePwaWebcam(){
  if(pwaWebcamStream){ stopPwaWebcam(); return; }
  if(!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia){
    toast('Browser tidak mendukung akses kamera PC.');
    return;
  }
  navigator.mediaDevices.getUserMedia({ video:{ facingMode:'user', width:480, height:360 } })
    .then(function(stream){
      pwaWebcamStream = stream;
      var v = document.getElementById('pwaCamVideo');
      v.srcObject = stream;
      v.style.display = 'block';
      document.getElementById('pwaFacePreview').style.display = 'none';
      document.getElementById('pwaFaceEmpty').style.display = 'none';
      document.getElementById('btnCapturePwaCam').style.display = 'inline-flex';
      document.getElementById('btnTogglePwaCam').textContent = 'Matikan Kamera';
    })
    .catch(function(err){ toast('Kamera PC gagal dibuka: ' + (err.message || err)); });
}
function stopPwaWebcam(){
  if(pwaWebcamStream){
    pwaWebcamStream.getTracks().forEach(function(t){ t.stop(); });
    pwaWebcamStream = null;
  }
  var v = document.getElementById('pwaCamVideo');
  if(v){ v.srcObject = null; v.style.display = 'none'; }
  var capBtn = document.getElementById('btnCapturePwaCam');
  if(capBtn) capBtn.style.display = 'none';
  var togBtn = document.getElementById('btnTogglePwaCam');
  if(togBtn) togBtn.textContent = 'Kamera PC';
}
function capturePwaWebcam(){
  var v = document.getElementById('pwaCamVideo');
  if(!v || !pwaWebcamStream) return;
  compressPwaImageSourceToB64(v, 180, function(b64){
    modalPwaFaceB64 = b64;
    stopPwaWebcam();
    updatePwaFaceModalPreview();
  });
}
async function savePwaFacePhoto(){
  if(!activePwaFaceStudentId) return;
  if(!modalPwaFaceB64){ toast('Pilih foto atau ambil foto dari kamera terlebih dahulu.'); return; }
  await sendCmd('UPDATE_STUDENT_FACE', { studentId: activePwaFaceStudentId, facePhotoBase64: modalPwaFaceB64 });
  closePwaFaceModal();
}
async function clearPwaFacePhoto(){
  if(!activePwaFaceStudentId) return;
  await sendCmd('UPDATE_STUDENT_FACE', { studentId: activePwaFaceStudentId, facePhotoBase64: '' });
  closePwaFaceModal();
}
function submitBulkClassStatus(status){
  var selCls = document.getElementById('bulkClassSelect');
  var selSes = document.getElementById('bulkClassSession');
  var clsVal = selCls ? selCls.value : 'ALL';
  var sesVal = selSes ? selSes.value : 'MORNING';
  var st = String(status || 'HADIR').toUpperCase();
  if(st !== 'HADIR' && st !== 'TERLAMBAT') sesVal = 'MORNING';
  sendCmd('BULK_CLASS_STATUS', {
    classId: clsVal,
    className: clsVal,
    dateKey: currentDate || todayLocalKey(),
    status: st,
    session: sesVal
  });
}
function openFormatStudentsModal(){
  var cnt = ((liveData && liveData.students) || []).length;
  var cCnt = ((liveData && liveData.classes) || []).length;
  var desc = document.getElementById('formatStudentsDesc');
  if(desc) desc.textContent = 'Semua data siswa aktif (' + cnt + ' siswa, ' + cCnt + ' kelas) akan dihapus permanen dari Cloud & Server PC.';
  document.getElementById('formatStudentsModal').style.display = 'flex';
}
function closeFormatStudentsModal(){
  document.getElementById('formatStudentsModal').style.display = 'none';
}
async function confirmFormatStudentsPc(){
  var clearAtt = !!(document.getElementById('fmtClearAttendance') || {}).checked;
  var clearCls = !!(document.getElementById('fmtClearClasses') || {}).checked;
  closeFormatStudentsModal();
  await sendCmd('FORMAT_STUDENTS', { clearAttendanceToo: clearAtt, clearClassesToo: clearCls });
}
function openPrintQrCardsWindow(){
  var qrSel = document.getElementById('qrPrintClassFilter');
  var curClass = (document.getElementById('classFilter') || {}).value || 'ALL';
  if(qrSel && curClass) qrSel.value = curClass;
  renderPrintQrCardsGrid();
  document.getElementById('qrPrintModal').style.display = 'flex';
}
function closePrintQrCardsModal(){
  document.getElementById('qrPrintModal').style.display = 'none';
}
function renderPrintQrCardsGrid(){
  var grid = document.getElementById('qrPrintGrid');
  if(!grid) return;
  var qrCls = (document.getElementById('qrPrintClassFilter') || {}).value || 'ALL';
  var school = (liveData && liveData.settings && liveData.settings.schoolName) || (liveData && liveData.schoolName) || ACTIVE_CFG.schoolName || 'AbsenKu Sekolah';
  var list = ((liveData && liveData.students) || []).filter(function(s){
    return s && (qrCls === 'ALL' || s.className === qrCls || s.classId === qrCls);
  }).slice().sort(function(a,b){
    var cCmp = String(a.className||'').localeCompare(String(b.className||''));
    return cCmp !== 0 ? cCmp : String(a.fullName||'').localeCompare(String(b.fullName||''));
  });
  if(list.length === 0){
    grid.innerHTML = '<div style="padding:24px;color:#64748b;text-align:center;grid-column:1/-1;">Belum ada data siswa untuk dicetak kartunya.</div>';
    return;
  }
  var html = '';
  list.forEach(function(s){
    var qrPayload = String(s.qrCode || '').trim() || ('ABSENKU:' + String(s.nis || '').trim());
    var svg = QrMini.toSvg(qrPayload);
    html += '<div class="qr-id-card">' +
      '<div class="qr-id-top"><b style="font-size:11px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">' + escH(school) + '</b><span style="background:rgba(255,255,255,0.2);padding:2px 6px;border-radius:6px;font-size:9px;font-weight:800;white-space:nowrap;">KARTU ABSENSI</span></div>' +
      '<div class="qr-id-body">' +
        '<div class="qr-id-svg">' + svg + '</div>' +
        '<span class="qr-id-cls">' + escH(s.className || 'Tanpa Kelas') + '</span>' +
        '<div class="qr-id-name">' + escH(s.fullName || '-') + '</div>' +
        '<div class="qr-id-meta">NIS: <b>' + escH(s.nis || '-') + '</b>' + (s.rfidUid ? (' &bull; RFID: ' + escH(s.rfidUid)) : '') + '</div>' +
        '<div class="qr-id-code">' + escH(qrPayload) + '</div>' +
      '</div>' +
    '</div>';
  });
  grid.innerHTML = html;
}

function resolveLiveCamBaseUrl(){
  if(liveCamCustomBase) return liveCamCustomBase.replace(/\/+$/,'');
  if(lastPairingInfo && lastPairingInfo.endpointUrl && !isLoopbackUrl(lastPairingInfo.endpointUrl)){
    return String(lastPairingInfo.endpointUrl).replace(/\/api\/attendance.*$/i, '');
  }
  if(localServerOnline && isHttpContext()) return '';
  return '';
}
function saveLiveCamBaseUrl(){
  var inp = document.getElementById('liveCamBaseUrlInput');
  var val = String((inp && inp.value) || '').trim().replace(/\/api\/attendance.*$/i, '').replace(/\/+$/,'');
  liveCamCustomBase = val;
  try { localStorage.setItem('absenku_cam_base_v1', val); } catch(_) {}
  refreshPwaLiveCamera();
}
function drawPwaCamOverlay(){
  var img = document.getElementById('livePwaCamImg');
  var cvs = document.getElementById('livePwaCamCanvas');
  if(!img || !cvs) return;
  var rect = img.parentElement.getBoundingClientRect();
  cvs.width = rect.width || 640;
  cvs.height = rect.height || 360;
  var ctx = cvs.getContext('2d');
  ctx.clearRect(0, 0, cvs.width, cvs.height);
  var cam = lastPwaCamStatus;
  if(!cam || !cam.hasFrame || img.style.display === 'none' || !img.naturalWidth || !img.naturalHeight) return;
  if(cam.boxLeft == null || cam.boxLeft < 0 || cam.boxRight <= cam.boxLeft) return;
  var scale = Math.min(cvs.width / img.naturalWidth, cvs.height / img.naturalHeight);
  var drawW = img.naturalWidth * scale;
  var drawH = img.naturalHeight * scale;
  var offX = (cvs.width - drawW) / 2;
  var offY = (cvs.height - drawH) / 2;
  var x = offX + cam.boxLeft * drawW;
  var y = offY + cam.boxTop * drawH;
  var w = (cam.boxRight - cam.boxLeft) * drawW;
  var h = (cam.boxBottom - cam.boxTop) * drawH;
  ctx.strokeStyle = cam.faceDetected ? '#10b981' : '#f59e0b';
  ctx.lineWidth = 3;
  ctx.strokeRect(x, y, w, h);
  var label = (cam.faceDetected ? 'Face ID ' : 'Scan ') + (cam.confidence > 0 ? cam.confidence + '%' : '');
  if(cam.lastMatchPassed && cam.lastMatchName && cam.lastMatchAtMs && (Date.now() - cam.lastMatchAtMs) < 8000){
    label = cam.lastMatchName + ' (' + cam.lastMatchScore + '%)';
  }
  ctx.font = 'bold 13px system-ui,sans-serif';
  var tw = ctx.measureText(label).width + 14;
  ctx.fillStyle = cam.faceDetected ? '#10b981' : '#f59e0b';
  ctx.fillRect(x, Math.max(0, y - 24), tw, 22);
  ctx.fillStyle = '#ffffff';
  ctx.fillText(label, x + 7, Math.max(15, y - 8));
}
function updatePwaCamStatusUi(cam){
  lastPwaCamStatus = cam || null;
  var meta = document.getElementById('livePwaCamStatusMeta');
  var badge = document.getElementById('livePwaCamStatusBadge');
  var vTitle = document.getElementById('livePwaCamVerdictTitle');
  var vPill = document.getElementById('livePwaCamVerdictPill');
  var vBox = document.getElementById('livePwaCamVerdictBox');
  if(!meta || !badge) return;
  if(cam && cam.hasFrame){
    var confStr = cam.confidence > 0 ? (' • Deteksi ' + cam.confidence + '%') : '';
    meta.textContent = (cam.statusText || 'Kamera HP aktif') + confStr;
    badge.textContent = cam.faceDetected ? 'Wajah Terdeteksi' : 'Mencari Wajah';
    badge.style.background = cam.faceDetected ? '#d1fae5' : '#fef3c7';
    badge.style.color = cam.faceDetected ? '#065f46' : '#92400e';
  } else {
    meta.textContent = (cam && cam.statusText) ? cam.statusText : 'Menunggu kamera HP / USB...';
    badge.textContent = 'Standby';
    badge.style.background = '#e2e8f0';
    badge.style.color = '#475569';
  }
  if(cam && cam.lastMatchName && vTitle && vPill && vBox){
    var sTxt = cam.lastMatchScore >= 0 ? (' • Kemiripan ' + cam.lastMatchScore + '%') : '';
    vTitle.textContent = cam.lastMatchName + sTxt + (cam.lastMatchMessage ? (' — ' + cam.lastMatchMessage) : '');
    if(cam.lastMatchPassed === true){
      vPill.textContent = 'COCOK';
      vPill.style.background = '#d1fae5'; vPill.style.color = '#065f46';
      vBox.style.background = '#f0fdf4';
    } else if(cam.lastMatchPassed === false){
      vPill.textContent = 'DITOLAK';
      vPill.style.background = '#ffe4e6'; vPill.style.color = '#be123c';
      vBox.style.background = '#fff1f2';
    }
  }
  drawPwaCamOverlay();
}
function refreshPwaLiveCamera(){
  if(activeWorkspaceTab !== 'LIVE_FACE') return;
  var img = document.getElementById('livePwaCamImg');
  var ph = document.getElementById('livePwaCamPlaceholder');
  if(!img || !ph) return;
  var base = resolveLiveCamBaseUrl();
  if(!base && !localServerOnline && !isHttpContext()) return;
  var frameUrl = base + '/api/camera/frame.jpg?t=' + Date.now();
  var statusUrl = base + '/api/camera/status';
  var probe = new Image();
  probe.crossOrigin = 'anonymous';
  probe.onload = function(){
    img.src = probe.src;
    img.style.display = 'block';
    ph.style.display = 'none';
    drawPwaCamOverlay();
  };
  probe.onerror = function(){
    img.style.display = 'none';
    ph.style.display = 'block';
    drawPwaCamOverlay();
  };
  probe.src = frameUrl;
  fetch(statusUrl).then(function(r){ return r.json(); }).then(function(c){ updatePwaCamStatusUi(c); }).catch(function(){});
}

function load(){
  if(!isHttpContext()) return;
  var qs = currentDate ? ('?date=' + encodeURIComponent(currentDate)) : '';
  fetch('/api/attendance' + qs).then(function(r){
    if(!r.ok) throw new Error('no-local');
    return r.json();
  }).then(function(d){
    if(d && d.ok){
      localServerOnline = true;
      if(!cloudLive){
        liveData = d;
        mergeAttendanceIntoStudents();
        recomputeAndRender();
      }
    }
  }).catch(function(){ localServerOnline = false; });
}

var unsubCloud = [];
function clearCloudListeners(){
  unsubCloud.forEach(function(fn){ try{ fn(); }catch(_){} });
  unsubCloud = [];
}

function ensureCloudSdk(){
  if(cloudSdk) return Promise.resolve(cloudSdk);
  if(!isHttpContext()) return Promise.reject(new Error('Buka via HTTPS atau Server PC terlebih dahulu'));
  if(!ACTIVE_CFG || !ACTIVE_CFG.firebase || !ACTIVE_CFG.firebase.apiKey) return Promise.reject(new Error('Konfigurasi Firebase tidak lengkap'));
  if(cloudInitPromise) return cloudInitPromise;
  cloudInitPromise = (async function(){
    cloudInitError = '';
    var appMod = await import('https://www.gstatic.com/firebasejs/10.14.1/firebase-app.js');
    var authMod = await import('https://www.gstatic.com/firebasejs/10.14.1/firebase-auth.js');
    var fsMod = await import('https://www.gstatic.com/firebasejs/10.14.1/firebase-firestore.js');
    var app = appMod.getApps && appMod.getApps().length ? appMod.getApps()[0] : appMod.initializeApp(ACTIVE_CFG.firebase);
    var auth = authMod.getAuth(app);
    await authMod.setPersistence(auth, authMod.browserLocalPersistence).catch(function(){});
    var db = fsMod.getFirestore(app, ACTIVE_CFG.firebase.databaseId || '$FIRESTORE_DATABASE_ID');
    cloudSdk = {
      app:app, auth:auth, db:db, authMod:authMod,
      doc:fsMod.doc, collection:fsMod.collection, getDoc:fsMod.getDoc, getDocs:fsMod.getDocs,
      setDoc:fsMod.setDoc, updateDoc:fsMod.updateDoc, deleteDoc:fsMod.deleteDoc, writeBatch:fsMod.writeBatch,
      onSnapshot:fsMod.onSnapshot, serverTimestamp:fsMod.serverTimestamp
    };
    try{
      await authMod.getRedirectResult(auth);
    }catch(re){
      if(re && re.code === 'auth/unauthorized-domain'){
        handleUnauthorizedDomainError(false);
      } else if(re && re.code){
        cloudPermError = 'Login Google gagal: ' + (re.message || re.code);
        toast(cloudPermError);
      }
    }
    authMod.onAuthStateChanged(auth, async function(user){
      cloudUser = user;
      cloudPermError = '';
      clearCloudListeners();
      document.getElementById('btnGoogleLogin').style.display = user ? 'none' : 'inline-block';
      document.getElementById('btnGoogleLogout').style.display = user ? 'inline-block' : 'none';
      document.getElementById('btnSwitchAccount').style.display = user ? 'inline-block' : 'none';
      if(user){
        await resolveWorkspaceAndListen(user);
      } else {
        cloudLive = false;
        recomputeAndRender();
      }
    });
    return cloudSdk;
  })().catch(function(e){
    cloudInitPromise = null;
    cloudInitError = (e && e.message) ? e.message : String(e);
    console.warn('Cloud SDK init error:', e);
    throw e;
  });
  return cloudInitPromise;
}

async function resolveWorkspaceUidForUser(user){
  var fs = cloudSdk;
  var email = String((user && user.email) || '').trim().toLowerCase();
  var resolvedUid = String((ACTIVE_CFG && ACTIVE_CFG.ownerUid) || '').trim();
  if(!resolvedUid && email){
    try{
      var tSnap = await fs.getDoc(fs.doc(fs.db, 'teacher_links', email));
      if(tSnap.exists() && tSnap.data() && tSnap.data().active !== false && tSnap.data().ownerUid){
        resolvedUid = tSnap.data().ownerUid;
        ACTIVE_CFG.ownerUid = resolvedUid;
        if(tSnap.data().serverCode) ACTIVE_CFG.serverCode = tSnap.data().serverCode;
        if(tSnap.data().schoolName) ACTIVE_CFG.schoolName = tSnap.data().schoolName;
      }
    }catch(_){}
  }
  if(!resolvedUid && ACTIVE_CFG && ACTIVE_CFG.serverCode){
    try{
      var sSnap = await fs.getDoc(fs.doc(fs.db, 'server_directory', String(ACTIVE_CFG.serverCode).trim().toUpperCase()));
      if(sSnap.exists() && sSnap.data() && sSnap.data().ownerUid){
        resolvedUid = sSnap.data().ownerUid;
        ACTIVE_CFG.ownerUid = resolvedUid;
        if(sSnap.data().schoolName) ACTIVE_CFG.schoolName = sSnap.data().schoolName;
      }
    }catch(_){}
  }
  if(!resolvedUid && user && user.uid){
    resolvedUid = user.uid;
    ACTIVE_CFG.ownerUid = resolvedUid;
  }
  return resolvedUid;
}

async function resolveWorkspaceAndListen(user){
  var uid = await resolveWorkspaceUidForUser(user);
  if(!uid) return;
  startCloudListeners(uid);
}

function handleCloudListenError(err){
  var code = (err && err.code) || '';
  if(code === 'permission-denied'){
    var email = cloudUser ? cloudUser.email : '-';
    var expected = (ACTIVE_CFG && ACTIVE_CFG.adminEmail) ? (' (' + ACTIVE_CFG.adminEmail + ')') : '';
    cloudLive = false;
    cloudPermError = 'Akun Google ' + email + ' belum terdaftar di sekolah ini. Klik "Ganti Akun" untuk masuk memakai email Server Utama' + expected + ', atau daftarkan email ini di HP pada menu Pengaturan -> Daftar Guru.';
    recomputeAndRender();
  }
}

function startCloudListeners(targetUid){
  if(!cloudSdk) return;
  var fs = cloudSdk;
  var uid = targetUid || ACTIVE_CFG.ownerUid;
  if(!uid) return;
  clearCloudListeners();
  cloudPermError = '';
  cloudLive = true;
  unsubCloud.push(fs.onSnapshot(fs.doc(fs.db, 'users', uid, 'settings', 'school_config'), function(snap){
    if(snap.exists()){ liveData.settings = snap.data(); liveData.schoolName = snap.data().schoolName || liveData.schoolName; }
    cloudLive = true;
    cloudPermError = '';
    recomputeAndRender();
  }, handleCloudListenError));
  unsubCloud.push(fs.onSnapshot(fs.collection(fs.db, 'users', uid, 'classes'), function(snap){
    liveData.classes = snap.docs.map(function(d){ return Object.assign({id:d.id}, d.data()); });
    recomputeAndRender();
  }, function(){}));
  unsubCloud.push(fs.onSnapshot(fs.collection(fs.db, 'users', uid, 'students'), function(snap){
    liveData.students = snap.docs.map(function(d){ return Object.assign({id:d.id}, d.data()); }).filter(function(s){ return s.active !== false; });
    mergeAttendanceIntoStudents();
    recomputeAndRender();
  }, handleCloudListenError));
  unsubCloud.push(fs.onSnapshot(fs.collection(fs.db, 'users', uid, 'attendance'), function(snap){
    liveData.attendanceRaw = snap.docs.map(function(d){ return Object.assign({id:d.id}, d.data()); });
    mergeAttendanceIntoStudents();
    recomputeAndRender();
  }, function(){}));
  unsubCloud.push(fs.onSnapshot(fs.collection(fs.db, 'users', uid, 'holidays'), function(snap){
    liveData.holidays = snap.docs.map(function(d){ return Object.assign({id:d.id}, d.data()); });
    mergeAttendanceIntoStudents();
    recomputeAndRender();
  }, function(){}));
  unsubCloud.push(fs.onSnapshot(fs.collection(fs.db, 'users', uid, 'daily_recaps'), function(snap){
    liveData.dailyRecaps = snap.docs.map(function(d){ return d.data(); }).sort(function(a,b){ return String(b.dateKey||'').localeCompare(String(a.dateKey||'')); });
    recomputeAndRender();
  }, function(){}));
  unsubCloud.push(fs.onSnapshot(fs.collection(fs.db, 'users', uid, 'monthly_recaps'), function(snap){
    liveData.monthlyRecaps = snap.docs.map(function(d){ return d.data(); }).sort(function(a,b){ return String(b.monthKey||'').localeCompare(String(a.monthKey||'')); });
    recomputeAndRender();
  }, function(){}));
  recomputeAndRender();
  updatePairingUi(null);
}

function closeAuthDomainModal(){
  var m = document.getElementById('authDomainModal');
  if(m) m.style.display = 'none';
}
function copyCurrentAuthDomain(){
  var host = String(location.hostname || location.origin || '').trim();
  if(navigator.clipboard && host){ navigator.clipboard.writeText(host).catch(function(){}); }
  toast('Domain "' + host + '" disalin! Tempel di Firebase Console -> Authorized domains.');
}
async function probeLocalhostServerUrl(){
  var candidates = [];
  if(isHttpContext() && location.protocol === 'http:'){
    candidates.push(getLocalhostOrigin());
  }
  var knownPort = (lastPairingInfo && lastPairingInfo.port) ? String(lastPairingInfo.port) : (location.port || '8080');
  var httpCandidate = getLocalhostOrigin(knownPort);
  if(candidates.indexOf(httpCandidate) === -1) candidates.push(httpCandidate);
  var port8080 = getLocalhostOrigin('8080');
  if(candidates.indexOf(port8080) === -1) candidates.push(port8080);
  for(var i=0;i<candidates.length;i++){
    var base = candidates[i];
    try{
      var ctrl = (typeof AbortController !== 'undefined') ? new AbortController() : null;
      var timer = ctrl ? setTimeout(function(){ try{ ctrl.abort(); }catch(_){} }, 1400) : null;
      var resp = await fetch(base + '/api/pairing-info', ctrl ? { method:'GET', signal: ctrl.signal } : { method:'GET' });
      if(timer) clearTimeout(timer);
      if(resp && resp.ok) return base;
    }catch(_){}
  }
  return '';
}
async function switchToLocalhostForLogin(){
  toast('Memeriksa server lokal di PC ini...');
  var loOrigin = await probeLocalhostServerUrl();
  if(loOrigin){
    toast('Membuka mode ' + ('loc' + 'alhost') + ' untuk Login Google...');
    window.location.href = loOrigin + '/?login=google' + (location.hash || '');
    return;
  }
  toast('Server PC lokal tidak terdeteksi di komputer ini. Gunakan Web Cloud Resmi (HTTPS) atau tambah domain di Firebase Console.');
}
function handleUnauthorizedDomainError(isIpOrigin){
  cloudPermError = '';
  var btnOpen = document.getElementById('btnOpenCloudUrl');
  if(btnOpen) btnOpen.style.display = isOfficialAuthorizedHost() ? 'none' : 'inline-block';
  recomputeAndRender();

  var host = String(location.hostname || location.origin || '-');
  var chip = document.getElementById('authDomainHostChip');
  if(chip) chip.textContent = host;

  var desc = document.getElementById('authDomainModalDesc');
  if(desc){
    if(isIpOrigin){
      desc.textContent = 'Alamat IP (' + host + ') tidak diizinkan Google untuk pop-up login langsung. Pindah ke mode localhost (di PC server) atau tambahkan/gunakan domain resmi.';
    } else {
      desc.textContent = 'Domain "' + host + '" belum terdaftar di daftar Authorized Domains proyek Firebase ini. Pilih salah satu cara cepat di bawah untuk melanjutkan.';
    }
  }
  var localNote = document.getElementById('authDomainLocalNote');
  if(localNote) localNote.style.display = localServerOnline ? 'block' : 'none';

  var btnSwitchLo = document.getElementById('btnAuthSwitchLocalhost');
  if(btnSwitchLo) btnSwitchLo.style.display = (!isLocalHostDomain() && (localServerOnline || isLanOrNonLocalhostIp())) ? 'block' : 'none';

  var btnOfficial = document.getElementById('btnAuthOpenOfficialWeb');
  if(btnOfficial){
    var targetUrl = buildAuthorizedCloudUrl();
    var showOfficial = false;
    try{ showOfficial = new URL(targetUrl).origin !== location.origin; }catch(_){ showOfficial = true; }
    btnOfficial.style.display = showOfficial ? 'block' : 'none';
  }
  var btnContinue = document.getElementById('btnAuthContinueLocal');
  if(btnContinue) btnContinue.textContent = localServerOnline ? 'Lanjut Pakai Server PC' : 'Tutup';

  var modal = document.getElementById('authDomainModal');
  if(modal) modal.style.display = 'flex';
}
async function signInGoogleCloud(forceSwitch){
  if(!isHttpContext()){
    var fileLo = await probeLocalhostServerUrl();
    if(fileLo){
      toast('Mengalihkan ke mode ' + ('loc' + 'alhost') + ' agar Login Google diizinkan browser...');
      window.location.href = fileLo + '/?login=google' + (location.hash || '');
      return;
    }
    toast('Membuka Dashboard Online (HTTPS) agar login Google diizinkan browser...');
    openAuthorizedCloudPwa();
    return;
  }
  if(!isOfficialAuthorizedHost()){
    if(localServerOnline || isLanOrNonLocalhostIp()){
      var loOrigin = await probeLocalhostServerUrl();
      if(loOrigin){
        toast('Mengalihkan ke mode ' + ('loc' + 'alhost') + ' agar Login Google diizinkan...');
        window.location.href = loOrigin + '/?login=google' + (location.hash || '');
        return;
      }
    }
    if(isLanOrNonLocalhostIp()){
      handleUnauthorizedDomainError(true);
      return;
    }
  }
  try{
    toast('Menyiapkan jendela Login Google...');
    await ensureCloudSdk();
  }catch(initErr){
    toast('Gagal memuat layanan Google: ' + ((initErr && initErr.message) || initErr) + '. Periksa koneksi internet.');
    return;
  }
  var provider = new cloudSdk.authMod.GoogleAuthProvider();
  provider.setCustomParameters({ prompt: forceSwitch ? 'select_account' : 'select_account' });
  try{
    await cloudSdk.authMod.signInWithPopup(cloudSdk.auth, provider);
    toast('Berhasil terhubung Cloud Live Sekolah!');
  }catch(e){
    var code = (e && e.code) || '';
    if(code === 'auth/popup-blocked' || code === 'auth/cancelled-popup-request' || code === 'auth/operation-not-supported-in-this-environment'){
      toast('Popup diblokir browser, mengalihkan ke halaman Login Google...');
      try{
        await cloudSdk.authMod.signInWithRedirect(cloudSdk.auth, provider);
        return;
      }catch(re){
        e = re;
        code = (re && re.code) || code;
      }
    }
    if(code === 'auth/unauthorized-domain'){
      handleUnauthorizedDomainError(isLanOrNonLocalhostIp());
      return;
    }
    if(code === 'auth/popup-closed-by-user'){
      toast('Jendela login Google ditutup sebelum selesai.');
      return;
    }
    toast('Login Google gagal: ' + ((e && e.message) || code || e));
  }
}
async function switchGoogleAccount(){
  if(cloudSdk && cloudSdk.auth && cloudUser){
    await cloudSdk.authMod.signOut(cloudSdk.auth).catch(function(){});
  }
  await signInGoogleCloud(true);
}
async function signOutGoogleCloud(){
  cloudPermError = '';
  if(cloudSdk){ await cloudSdk.authMod.signOut(cloudSdk.auth); toast('Keluar dari sesi Google'); }
}

document.getElementById('holDate').value = currentDate;
document.getElementById('datePicker').value = currentDate;
document.getElementById('datePicker').max = currentDate;
document.getElementById('weekAnchorPicker').value = currentWeekAnchor;
document.getElementById('weekAnchorPicker').max = currentDate;
document.getElementById('monthPicker').value = currentMonthKey;
document.getElementById('monthPicker').max = todayMonthKey();
mergeAttendanceIntoStudents();
recomputeAndRender();
updatePairingUi(null);
fetchPairingInfo();
load();
ensureCloudSdk().then(function(){
  try{
    var params = new URLSearchParams(location.search || '');
    if(params.get('login') === 'google'){
      params.delete('login');
      var cleanUrl = location.pathname + (params.toString() ? ('?' + params.toString()) : '') + (location.hash || '');
      history.replaceState(null, '', cleanUrl);
      if(!cloudUser) signInGoogleCloud(false);
    }
  }catch(_){}
}).catch(function(){});
setInterval(function(){ if(!cloudLive) load(); }, 4000);
setInterval(fetchPairingInfo, 8000);
setInterval(function(){ if(activeWorkspaceTab === 'SCAN') fetchHostUsbDevices(false); }, 7000);
setInterval(function(){ if(activeWorkspaceTab === 'LIVE_FACE') refreshPwaLiveCamera(); }, 900);
fetchHostUsbDevices(false);
autoReconnectPcUsbHid();
autoReconnectPcUsbSerial();
window.addEventListener('resize', drawPwaCamOverlay);
</script>
</body>
</html>""".trimIndent()
    }

    private fun encodeBase64Url(bytes: ByteArray): String {
        val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
        val out = StringBuilder((bytes.size + 2) / 3 * 4)
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i].toInt() and 0xFF
            val hasB1 = i + 1 < bytes.size
            val hasB2 = i + 2 < bytes.size
            val b1 = if (hasB1) bytes[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) bytes[i + 2].toInt() and 0xFF else 0

            out.append(chars[b0 ushr 2])
            out.append(chars[((b0 and 0x03) shl 4) or (b1 ushr 4)])
            if (hasB1) out.append(chars[((b1 and 0x0F) shl 2) or (b2 ushr 6)])
            if (hasB2) out.append(chars[b2 and 0x3F])
            i += 3
        }
        return out.toString()
    }
}
