package com.example.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates ready-to-run Desktop Application bundles & PWA assets for the PC Server:
 * 1. Native Windows Desktop Application (`AbsenKuServerPC.exe` compiled automatically in <1s
 *    via built-in Windows .NET Framework 4.x `csc.exe` — ZERO Node.js or external runtime needed!).
 *    Includes native WinForms GUI window, System Tray background icon, 1-click Edge/Chrome
 *    App Window launcher, Clipboard Endpoint Copy, Auto Cloudflare Tunnel downloader, and Excel export.
 * 2. Ready-to-extract Desktop App Package (`AbsenKu-Server-PC-Desktop.zip`) containing
 *    `AbsenKu-Server-PC.bat` (1-click launch + Desktop shortcut), `AbsenKuServer.cs`,
 *    `dashboard.html`, `absenku-pc-server.js` (optional fallback), and `Cara-Pakai.txt`.
 * 3. Self-contained 1-file Windows Installer (`AbsenKu-Server-PC-Setup.bat`) ideal for sending
 *    directly via WhatsApp / Drive.
 * 4. macOS / Linux zero-friction App Installer (`AbsenKu-Server-PC-MacLinux.sh`) supporting
 *    Node.js or built-in Python 3.
 */
object PcServerBundleGenerator {

    fun buildPwaIconSvg(): String = """
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512">
  <rect width="512" height="512" rx="112" fill="#f4f6f8"/>
  <g fill="#143759">
    <polygon points="256,50 264,72 287,72 269,85 276,107 256,94 236,107 243,85 225,72 248,72"/>
    <rect x="253" y="108" width="6" height="16" rx="3"/>
    <path d="M256 120 c-28 16 -40 38 -36 58 h72 c4 -20 -8 -42 -36 -58 z"/>
    <rect x="204" y="178" width="104" height="11" rx="5"/>
    <path d="M214 189 h84 v38 h-26 v-16 c0 -10 -7 -16 -16 -16 s-16 6 -16 16 v16 h-26 z"/>
  </g>
  <g fill="none" stroke="#143759" stroke-width="16" stroke-linecap="round" stroke-linejoin="round">
    <path d="M108 214 l134 28 v112 c-44 -18 -90 -24 -134 -22 z"/>
    <path d="M404 214 l-134 28 v112 c44 -18 90 -24 134 -22 z"/>
    <path d="M138 308 v-68 l38 22 l38 -16 v72"/>
    <path d="M374 246 l-74 12 v26 l74 10 v28 l-74 10"/>
    <path d="M96 348 c64 0 116 14 160 44 c44 -30 96 -44 160 -44"/>
  </g>
  <text x="256" y="438" text-anchor="middle" font-family="system-ui,-apple-system,Segoe UI,Roboto,sans-serif" font-size="44" font-weight="800" letter-spacing="2" fill="#143759">MTS AL AZIZ</text>
  <text x="256" y="468" text-anchor="middle" font-family="system-ui,-apple-system,Segoe UI,Roboto,sans-serif" font-size="18" font-weight="700" letter-spacing="4" fill="#143759">PENDIDIKAN ISLAM</text>
</svg>
    """.trimIndent()

    fun buildPwaManifestJson(schoolName: String = "AbsenKu Server PC"): String {
        val safeName = schoolName.replace("\\", "\\\\").replace("\"", "\\\"").ifBlank { "AbsenKu Server PC" }
        return """
{
  "name": "AbsenKu Server PC - $safeName",
  "short_name": "AbsenKu PC",
  "description": "Aplikasi Kontrol Server Absensi RFID, QR & Rekap Cloud AbsenKu di PC",
  "start_url": "/",
  "scope": "/",
  "display": "standalone",
  "background_color": "#f3f9f7",
  "theme_color": "#006d5b",
  "icons": [
    {
      "src": "/icon.svg",
      "sizes": "any",
      "type": "image/svg+xml",
      "purpose": "any maskable"
    }
  ]
}
        """.trimIndent()
    }

    fun buildPwaServiceWorkerJs(): String = """
const CACHE_NAME = 'absenku-pc-v2';
self.addEventListener('install', function(event) {
  self.skipWaiting();
});
self.addEventListener('activate', function(event) {
  event.waitUntil(self.clients.claim());
});
self.addEventListener('fetch', function(event) {
  event.respondWith(
    fetch(event.request).catch(function() {
      return caches.match(event.request);
    })
  );
});
    """.trimIndent()

    fun buildPcDashboardHtml(preConfig: PcPreConfig = PcPreConfig()): String =
        PcPwaHtmlBuilder.buildPcDashboardHtml(preConfig)

    fun buildWebHostingZipBytes(preConfig: PcPreConfig = PcPreConfig()): ByteArray {
        val cleanCfg = preConfig.copy(
            schoolName = preConfig.schoolName.ifBlank { "AbsenKu Server PC" },
            hostedWebUrl = PcPwaHtmlBuilder.normalizeHostedBaseUrl(preConfig.hostedWebUrl)
        )
        val onlineDirectUrl = PcPwaHtmlBuilder.buildOnlinePwaConfigUrl(cleanCfg.hostedWebUrl, cleanCfg)
        val hostingFirebaseJson = """
{
  "hosting": {
    "public": ".",
    "ignore": [
      "firebase.json",
      "**/.*",
      "**/node_modules/**"
    ],
    "rewrites": [
      {
        "source": "**",
        "destination": "/index.html"
      }
    ]
  }
}
        """.trimIndent()

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun addTextEntry(name: String, content: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            addTextEntry("index.html", PcPwaHtmlBuilder.buildPcDashboardHtml(cleanCfg))
            addTextEntry("absenku-config.js", PcPwaHtmlBuilder.buildPreConfigJs(cleanCfg))
            addTextEntry("manifest.webmanifest", buildPwaManifestJson(cleanCfg.schoolName))
            addTextEntry("sw.js", buildPwaServiceWorkerJs())
            addTextEntry("icon.svg", buildPwaIconSvg())
            addTextEntry("firebase.json", hostingFirebaseJson)
            addTextEntry(
                "Cara-Hosting-Online.txt",
                """ABSENKU WEB DASHBOARD ONLINE (PWA INSTALLABLE) - ${cleanCfg.schoolName}
========================================================================

File ZIP ini SUDAH TERKONFIGURASI OTOMATIS untuk sekolah Anda!
Kode Sekolah : ${cleanCfg.serverCode.ifBlank { "-" }}
Admin Email  : ${cleanCfg.adminEmail.ifBlank { "-" }}

CARA 1 — Paling Cepat (Tanpa Upload):
Buka link berikut di Chrome / Edge pada PC manapun:
$onlineDirectUrl

Lalu klik tombol "Install Aplikasi PC (PWA)" atau ikon Install (+) di address bar browser.
Semua data & akun sekolah langsung terhubung otomatis!

CARA 2 — Hosting Sendiri Online (Firebase Hosting / Netlify Drop / Vercel / Cloudflare Pages):
1. Ekstrak ZIP ini ke satu folder.
2. Upload folder hasil ekstrak ke Netlify Drop (app.netlify.com/drop), Vercel, Cloudflare Pages,
   atau jalankan `firebase deploy --only hosting`.
3. Karena file `absenku-config.js` & `index.html` di dalam ZIP ini sudah berisi konfigurasi
   sekolah Anda, siapa pun yang membuka website hasil hosting Anda langsung melihat QR Sekolah
   dan bisa klik "Masuk Google Admin (Live Cloud)" + "Install Aplikasi PC (PWA)"!
""".trimIndent()
            )
        }
        return baos.toByteArray()
    }

    /**
     * Standalone C# 5 WinForms + TcpListener Windows Desktop App (`AbsenKuServerPC.exe`).
     * Uses TcpListener (0.0.0.0:8080) instead of HttpListener so LAN Wi-Fi works immediately
     * without Windows URLACL/UAC Admin rights, and embeds an offline QR Code generator so
     * phones connect in 1 scan!
     */
    fun buildWindowsCSharpAppSource(
        defaultApiKey: String = "",
        preConfig: PcPreConfig = PcPreConfig()
    ): String {
        val resolvedApiKey = defaultApiKey.ifBlank { preConfig.apiKey }
        val escapedKey = resolvedApiKey
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\r", "")
            .replace("\n", "")
        val escapedServerCode = preConfig.serverCode.trim().uppercase()
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
        val escapedSchoolName = preConfig.schoolName.trim().ifBlank { "AbsenKu Server PC" }
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\r", "")
            .replace("\n", " ")
        val hostedCfgUrl = PcPwaHtmlBuilder.buildOnlinePwaConfigUrl(
            baseUrl = preConfig.hostedWebUrl,
            preConfig = preConfig.copy(apiKey = resolvedApiKey)
        ).replace("\\", "\\\\").replace("\"", "\\\"")
        val configJsB64 = encodeBase64(
            PcPwaHtmlBuilder.buildPreConfigJs(preConfig.copy(apiKey = resolvedApiKey))
                .toByteArray(Charsets.UTF_8)
        )
        val initialStateB64 = if (preConfig.initialSnapshotJson.isNotBlank()) {
            encodeBase64(preConfig.initialSnapshotJson.toByteArray(Charsets.UTF_8))
        } else {
            ""
        }
        val iconSvgEscaped = buildPwaIconSvg()
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\r", "")
            .replace("\n", " ")
        val swJsEscaped = buildPwaServiceWorkerJs()
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\r", "")
            .replace("\n", "\\n")

        return """// AbsenKu Server PC - Native Windows Desktop Application (.NET Framework 4.x / C# 5)
using System;
using System.Collections;
using System.Collections.Generic;
using System.Diagnostics;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Globalization;
using System.IO;
using System.IO.Compression;
using System.IO.Ports;
using System.Media;
using System.Net;
using System.Net.NetworkInformation;
using System.Net.Sockets;
using System.Runtime.InteropServices;
using System.Security;
using System.Text;
using System.Text.RegularExpressions;
using System.Threading;
using System.Web.Script.Serialization;
using System.Windows.Forms;
using Microsoft.Win32;

namespace AbsenKuServerApp
{
    static class Program
    {
        [STAThread]
        static void Main(string[] args)
        {
            bool startMinimized = false;
            if (args != null)
            {
                foreach (string a in args)
                {
                    if (string.Equals(a, "--minimized", StringComparison.OrdinalIgnoreCase) ||
                        string.Equals(a, "/minimized", StringComparison.OrdinalIgnoreCase))
                    {
                        startMinimized = true;
                    }
                }
            }

            bool createdNew = false;
            using (Mutex mutex = new Mutex(true, "Local\\AbsenKuServerPC_SingleInstance_8080", out createdNew))
            {
                if (!createdNew)
                {
                    if (!startMinimized)
                    {
                        string url = MainForm.BuildLocalBrowserBaseUrl(8080);
                        try { Process.Start(url); } catch { }
                    }
                    return;
                }
                Application.EnableVisualStyles();
                Application.SetCompatibleTextRenderingDefault(false);
                Application.Run(new MainForm(startMinimized));
            }
        }
    }

    public static class QrEncoder
    {
        private static readonly int[] TotalCw = new int[] { 0, 26, 44, 70, 100, 134, 172, 196, 242, 292, 346, 404, 466, 532, 581 };
        private static readonly int[] EcPerBlock = new int[] { 0, 7, 10, 15, 20, 26, 18, 20, 24, 30, 18, 20, 24, 26, 30 };
        private static readonly int[] NumBlocks = new int[] { 0, 1, 1, 1, 1, 1, 2, 2, 2, 2, 4, 4, 4, 4, 4 };
        private static readonly int[][] AlignPos = new int[][] {
            new int[0], new int[0],
            new int[] { 6, 18 }, new int[] { 6, 22 }, new int[] { 6, 26 }, new int[] { 6, 30 }, new int[] { 6, 34 },
            new int[] { 6, 22, 38 }, new int[] { 6, 24, 42 }, new int[] { 6, 26, 46 }, new int[] { 6, 28, 50 },
            new int[] { 6, 30, 54 }, new int[] { 6, 32, 58 }, new int[] { 6, 34, 62 }, new int[] { 6, 26, 46, 66 }
        };

        private static int RsMul(int x, int y)
        {
            int z = 0;
            for (int i = 7; i >= 0; i--)
            {
                z = (z << 1) ^ ((z >> 7) * 0x11D);
                z ^= ((y >> i) & 1) * x;
            }
            return z;
        }

        private static int[] RsDiv(int deg)
        {
            int[] res = new int[deg];
            res[deg - 1] = 1;
            int root = 1;
            for (int i = 0; i < deg; i++)
            {
                for (int j = 0; j < deg; j++)
                {
                    res[j] = RsMul(res[j], root);
                    if (j + 1 < deg) res[j] ^= res[j + 1];
                }
                root = RsMul(root, 0x02);
            }
            return res;
        }

        private static int[] RsRem(int[] data, int[] div)
        {
            int[] rem = new int[div.Length];
            for (int i = 0; i < data.Length; i++)
            {
                int factor = data[i] ^ rem[0];
                Array.Copy(rem, 1, rem, 0, div.Length - 1);
                rem[div.Length - 1] = 0;
                for (int j = 0; j < div.Length; j++)
                {
                    rem[j] ^= RsMul(div[j], factor);
                }
            }
            return rem;
        }

        private static void PushBits(List<int> bits, int val, int len)
        {
            for (int i = len - 1; i >= 0; i--) bits.Add((val >> i) & 1);
        }

        public static bool[,] Encode(string text)
        {
            byte[] bytes = Encoding.UTF8.GetBytes(text ?? "");
            int ver = 1;
            for (; ver <= 14; ver++)
            {
                int dc = TotalCw[ver] - EcPerBlock[ver] * NumBlocks[ver];
                int hdrBits = ver >= 10 ? 20 : 12;
                if (bytes.Length * 8 + hdrBits <= dc * 8) break;
            }
            if (ver > 14) ver = 14;

            int totalCw = TotalCw[ver];
            int ecLen = EcPerBlock[ver];
            int nBlk = NumBlocks[ver];
            int dataCw = totalCw - ecLen * nBlk;

            List<int> bits = new List<int>();
            PushBits(bits, 4, 4);
            int maxBytes = (dataCw * 8 - (ver >= 10 ? 20 : 12)) / 8;
            int byteCount = Math.Min(bytes.Length, maxBytes);
            PushBits(bits, byteCount, ver >= 10 ? 16 : 8);
            for (int i = 0; i < byteCount; i++) PushBits(bits, bytes[i], 8);
            int maxBits = dataCw * 8;
            PushBits(bits, 0, Math.Min(4, maxBits - bits.Count));
            while (bits.Count % 8 != 0) bits.Add(0);
            int pi = 0;
            while (bits.Count < maxBits)
            {
                PushBits(bits, (pi % 2 == 0) ? 0xEC : 0x11, 8);
                pi++;
            }

            int[] dataBytes = new int[dataCw];
            for (int i = 0; i < dataCw; i++)
            {
                int b = 0;
                for (int j = 0; j < 8; j++) b = (b << 1) | bits[i * 8 + j];
                dataBytes[i] = b;
            }

            int shortBlks = nBlk - (dataCw % nBlk);
            int shortLen = dataCw / nBlk;
            int[] gen = RsDiv(ecLen);
            int[][] blocks = new int[nBlk][];
            int[][] ecBlocks = new int[nBlk][];
            int offset = 0;
            for (int i = 0; i < nBlk; i++)
            {
                int len = shortLen + (i < shortBlks ? 0 : 1);
                blocks[i] = new int[len];
                Array.Copy(dataBytes, offset, blocks[i], 0, len);
                offset += len;
                ecBlocks[i] = RsRem(blocks[i], gen);
            }

            List<int> allCw = new List<int>(totalCw);
            for (int c = 0; c < shortLen + 1; c++)
                for (int b = 0; b < nBlk; b++)
                    if (c < blocks[b].Length) allCw.Add(blocks[b][c]);
            for (int c = 0; c < ecLen; c++)
                for (int b = 0; b < nBlk; b++)
                    allCw.Add(ecBlocks[b][c]);

            int sz = ver * 4 + 17;
            int[,] m = new int[sz, sz];
            bool[,] fn = new bool[sz, sz];

            DrawFinder(m, fn, sz, 0, 0);
            DrawFinder(m, fn, sz, 0, sz - 7);
            DrawFinder(m, fn, sz, sz - 7, 0);
            for (int i = 8; i < sz - 8; i++)
            {
                SetFn(m, fn, sz, 6, i, (i % 2 == 0) ? 1 : 0);
                SetFn(m, fn, sz, i, 6, (i % 2 == 0) ? 1 : 0);
            }
            int[] ap = AlignPos[ver];
            for (int i = 0; i < ap.Length; i++)
            {
                for (int j = 0; j < ap.Length; j++)
                {
                    if ((i == 0 && j == 0) || (i == 0 && j == ap.Length - 1) || (i == ap.Length - 1 && j == 0)) continue;
                    for (int dy = -2; dy <= 2; dy++)
                        for (int dx = -2; dx <= 2; dx++)
                            SetFn(m, fn, sz, ap[i] + dy, ap[j] + dx, (Math.Max(Math.Abs(dx), Math.Abs(dy)) != 1) ? 1 : 0);
                }
            }
            for (int i = 0; i < 9; i++)
            {
                if (i != 6) { SetFn(m, fn, sz, 8, i, 0); SetFn(m, fn, sz, i, 8, 0); }
            }
            for (int i = 0; i < 8; i++)
            {
                SetFn(m, fn, sz, 8, sz - 1 - i, 0);
                if (i < 7) SetFn(m, fn, sz, sz - 1 - i, 8, 0);
            }
            SetFn(m, fn, sz, sz - 8, 8, 1);
            if (ver >= 7)
            {
                int vrem = ver;
                for (int i = 0; i < 12; i++) vrem = (vrem << 1) ^ ((vrem >> 11) * 0x1F25);
                int vbits = (ver << 12) | vrem;
                for (int i = 0; i < 18; i++)
                {
                    int bit = (vbits >> i) & 1;
                    SetFn(m, fn, sz, sz - 11 + (i % 3), i / 3, bit);
                    SetFn(m, fn, sz, i / 3, sz - 11 + (i % 3), bit);
                }
            }

            int bitIdx = 0;
            int totalBits = allCw.Count * 8;
            for (int right = sz - 1; right >= 1; right -= 2)
            {
                if (right == 6) right = 5;
                for (int vert = 0; vert < sz; vert++)
                {
                    for (int j = 0; j < 2; j++)
                    {
                        int x = right - j;
                        bool up = ((right + 1) & 2) == 0;
                        int y = up ? (sz - 1 - vert) : vert;
                        if (!fn[y, x])
                        {
                            int bit = bitIdx < totalBits ? ((allCw[bitIdx >> 3] >> (7 - (bitIdx & 7))) & 1) : 0;
                            m[y, x] = bit;
                            bitIdx++;
                        }
                    }
                }
            }

            int bestMask = 0;
            int bestScore = int.MaxValue;
            for (int mask = 0; mask < 8; mask++)
            {
                int[,] g = new int[sz, sz];
                for (int r = 0; r < sz; r++)
                    for (int c = 0; c < sz; c++)
                        g[r, c] = m[r, c] ^ ((!fn[r, c] && IsMasked(mask, r, c)) ? 1 : 0);
                ApplyFormatBits(g, sz, mask);
                int sc = PenaltyScore(g, sz);
                if (sc < bestScore) { bestScore = sc; bestMask = mask; }
            }

            for (int r = 0; r < sz; r++)
                for (int c = 0; c < sz; c++)
                    if (!fn[r, c] && IsMasked(bestMask, r, c)) m[r, c] ^= 1;
            ApplyFormatBits(m, sz, bestMask);

            bool[,] outGrid = new bool[sz, sz];
            for (int r = 0; r < sz; r++)
                for (int c = 0; c < sz; c++)
                    outGrid[r, c] = (m[r, c] != 0);
            return outGrid;
        }

        private static void SetFn(int[,] m, bool[,] fn, int sz, int r, int c, int v)
        {
            if (r >= 0 && r < sz && c >= 0 && c < sz) { m[r, c] = v; fn[r, c] = true; }
        }

        private static void DrawFinder(int[,] m, bool[,] fn, int sz, int r, int c)
        {
            for (int dy = -1; dy <= 7; dy++)
                for (int dx = -1; dx <= 7; dx++)
                {
                    int dist = Math.Max(Math.Abs(dx - 3), Math.Abs(dy - 3));
                    int dark = (dist != 2 && dx >= 0 && dx <= 6 && dy >= 0 && dy <= 6) ? 1 : 0;
                    SetFn(m, fn, sz, r + dy, c + dx, dark);
                }
        }

        private static bool IsMasked(int mask, int r, int c)
        {
            switch (mask)
            {
                case 0: return ((r + c) % 2) == 0;
                case 1: return (r % 2) == 0;
                case 2: return (c % 3) == 0;
                case 3: return ((r + c) % 3) == 0;
                case 4: return (((r / 2) + (c / 3)) % 2) == 0;
                case 5: return ((r * c) % 2 + (r * c) % 3) == 0;
                case 6: return (((r * c) % 2 + (r * c) % 3) % 2) == 0;
                default: return (((r + c) % 2 + (r * c) % 3) % 2) == 0;
            }
        }

        private static void ApplyFormatBits(int[,] g, int sz, int mask)
        {
            int fdata = (1 << 3) | mask;
            int frem = fdata;
            for (int i = 0; i < 10; i++) frem = (frem << 1) ^ ((frem >> 9) * 0x537);
            int fbits = ((fdata << 10) | frem) ^ 0x5412;
            for (int i = 0; i < 15; i++)
            {
                int b = (fbits >> (14 - i)) & 1;
                if (i < 6) g[8, i] = b; else if (i < 8) g[8, i + 1] = b; else if (i == 8) g[7, 8] = b; else g[14 - i, 8] = b;
                if (i < 7) g[sz - 1 - i, 8] = b; else g[8, sz - 15 + i] = b;
            }
        }

        private static int PenaltyScore(int[,] g, int sz)
        {
            int score = 0;
            int dark = 0;
            for (int r = 0; r < sz; r++)
            {
                int runC = 0, prevC = -1, runR = 0, prevR = -1;
                for (int c = 0; c < sz; c++)
                {
                    if (g[r, c] != 0) dark++;
                    if (g[r, c] == prevC) runC++; else { if (runC >= 5) score += runC - 2; prevC = g[r, c]; runC = 1; }
                    if (g[c, r] == prevR) runR++; else { if (runR >= 5) score += runR - 2; prevR = g[c, r]; runR = 1; }
                    if (r < sz - 1 && c < sz - 1 && g[r, c] == g[r, c + 1] && g[r, c] == g[r + 1, c] && g[r, c] == g[r + 1, c + 1]) score += 3;
                }
                if (runC >= 5) score += runC - 2;
                if (runR >= 5) score += runR - 2;
            }
            score += (Math.Abs(dark * 20 / (sz * sz) - 10)) * 10;
            return score;
        }

        public static Bitmap RenderBitmap(string text, int sizePx)
        {
            bool[,] grid = Encode(text);
            int modules = grid.GetLength(0);
            int quiet = 4;
            int total = modules + quiet * 2;
            int scale = Math.Max(3, sizePx / total);
            int rawPx = total * scale;
            Bitmap raw = new Bitmap(rawPx, rawPx);
            using (Graphics g = Graphics.FromImage(raw))
            {
                g.Clear(Color.White);
                using (SolidBrush br = new SolidBrush(Color.Black))
                {
                    for (int r = 0; r < modules; r++)
                    {
                        for (int c = 0; c < modules; c++)
                        {
                            if (grid[r, c]) g.FillRectangle(br, (c + quiet) * scale, (r + quiet) * scale, scale, scale);
                        }
                    }
                }
            }
            if (rawPx == sizePx) return raw;
            Bitmap resized = new Bitmap(sizePx, sizePx);
            using (Graphics g2 = Graphics.FromImage(resized))
            {
                g2.InterpolationMode = InterpolationMode.NearestNeighbor;
                g2.PixelOffsetMode = PixelOffsetMode.Half;
                g2.Clear(Color.White);
                g2.DrawImage(raw, 0, 0, sizePx, sizePx);
            }
            raw.Dispose();
            return resized;
        }

        public static string RenderSvg(string text)
        {
            bool[,] grid = Encode(text);
            int modules = grid.GetLength(0);
            int quiet = 4;
            int full = modules + quiet * 2;
            StringBuilder sb = new StringBuilder();
            sb.Append("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 ").Append(full).Append(" ").Append(full).Append("\" shape-rendering=\"crispEdges\">");
            sb.Append("<rect width=\"").Append(full).Append("\" height=\"").Append(full).Append("\" fill=\"#ffffff\"/><path d=\"");
            for (int r = 0; r < modules; r++)
            {
                for (int c = 0; c < modules; c++)
                {
                    if (grid[r, c]) sb.Append("M").Append(c + quiet).Append(",").Append(r + quiet).Append("h1v1h-1z");
                }
            }
            sb.Append("\" fill=\"#000000\"/></svg>");
            return sb.ToString();
        }
    }

    public class MainForm : Form
    {
        private const string API_KEY = "$escapedKey";
        private const string SERVER_CODE = "$escapedServerCode";
        private const string PRE_SCHOOL_NAME = "$escapedSchoolName";
        private const string HOSTED_CFG_URL = "$hostedCfgUrl";
        private const string CONFIG_JS_B64 = "$configJsB64";
        private const string INITIAL_STATE_B64 = "$initialStateB64";
        private const string ICON_SVG = "$iconSvgEscaped";
        private const string SW_JS = "$swJsEscaped";

        private const string AUTOSTART_REG_PATH = @"Software\Microsoft\Windows\CurrentVersion\Run";
        private const string AUTOSTART_VAL_NAME = "AbsenKuServerPC";

        private readonly string baseDir;
        private readonly string stateFile;
        private readonly string prefsFile;
        private readonly string dashboardFile;
        private readonly string configJsFile;
        private readonly object stateLock = new object();
        private readonly object camLock = new object();
        private readonly JavaScriptSerializer json = new JavaScriptSerializer();

        private byte[] latestCamBytes = null;
        private long latestCamAtMs = 0;
        private bool latestCamFaceDetected = false;
        private int latestCamConfidence = 0;
        private string latestCamStatusText = "Buka menu Scan di HP / hubungkan kamera USB";
        private double latestCamBoxL = -1.0;
        private double latestCamBoxT = -1.0;
        private double latestCamBoxR = -1.0;
        private double latestCamBoxB = -1.0;
        private string latestVerdictName = "";
        private int latestVerdictScore = -1;
        private string latestVerdictPassed = "";
        private string latestVerdictMsg = "";
        private long latestVerdictAtMs = 0;

        private Dictionary<string, object> state;
        private TcpListener tcpListener;
        private Thread serverThread;
        private volatile bool shuttingDown = false;
        private int activePort = 8080;
        private bool allowExit = false;
        private bool startMinimized = false;
        private bool prefAutoStart = true;
        private bool prefAutoTunnel = false;
        private bool lanEnabled = false;
        private string tunnelUrl = "";
        private Process tunnelProc = null;
        private string lastQrPayload = "";
        private string lastKnownEndpoint = "";
        private string qrMode = "AUTO";

        private NotifyIcon trayIcon;
        private ToolStripMenuItem trayAutoStartItem;
        private Label lblServerStatus;
        private Label lblStats;
        private Label lblSync;
        private DateTimePicker dtpStatsDate;
        private ComboBox cboRecapPeriod;
        private Button btnStatsToday;
        private string selectedDateKey = DateTime.Now.ToString("yyyy-MM-dd");
        private string selectedRecapMode = "DAILY";
        private TextBox txtEndpoint;
        private Button btnTunnel;
        private Label lblTunnelStatus;
        private CheckBox chkAutoStart;
        private PictureBox picQr;
        private Button btnQrMode;
        private System.Windows.Forms.Timer ipRefreshTimer;
        private Label lblUsbSummary;
        private Label lblUsbLastScan;
        private ComboBox cboUsbPort;
        private ComboBox cboUsbBaud;
        private Button btnUsbRefresh;
        private Button btnUsbComToggle;
        private CheckBox chkUsbHidDesktop;
        private TextBox txtUsbManualScan;
        private SerialPort activeSerialPort = null;
        private readonly object serialLock = new object();
        private StringBuilder serialCarry = new StringBuilder();
        private System.Windows.Forms.Timer serialFlushTimer;
        private StringBuilder hidBurstBuf = new StringBuilder();
        private long lastHidKeyTicks = 0;
        private long hidBurstStartTicks = 0;
        private int hidRapidCount = 0;
        private long hidSuppressButtonUntilTicks = 0;
        private System.Windows.Forms.Timer hidFlushTimer;
        private StringBuilder rawHidBuf = new StringBuilder();
        private long lastRawHidTicks = 0;
        private long rawHidStartTicks = 0;
        private int rawHidRapidCount = 0;
        private bool rawHidShiftDown = false;
        private System.Windows.Forms.Timer rawHidFlushTimer;
        private bool rawInputRegistered = false;
        private System.Windows.Forms.Timer manualInpTimer;
        private long manualInpLastTicks = 0;
        private int manualInpFastCount = 0;
        private Dictionary<string, object> lastUsbSnapshotCache = null;
        private long lastUsbScanTicks = 0;
        private readonly object usbScanLock = new object();
        private string lastDesktopScanCode = "";
        private long lastDesktopScanTicks = 0;

        private const int WM_INPUT_MSG = 0x00FF;
        private const int RIM_TYPEKEYBOARD_CONST = 1;
        private const int RIM_TYPEHID_CONST = 2;
        private const uint RIDEV_INPUTSINK_FLAG = 0x00000100;
        private const uint RID_INPUT_CMD = 0x10000003;
        private const uint RIDI_DEVICENAME_CMD = 0x20000007;

        [StructLayout(LayoutKind.Sequential)]
        private struct RAWINPUTDEVICELIST
        {
            public IntPtr hDevice;
            public uint dwType;
        }

        [StructLayout(LayoutKind.Sequential)]
        private struct RAWINPUTDEVICE
        {
            public ushort usUsagePage;
            public ushort usUsage;
            public uint dwFlags;
            public IntPtr hwndTarget;
        }

        [StructLayout(LayoutKind.Sequential)]
        private struct RAWINPUTHEADER
        {
            public uint dwType;
            public uint dwSize;
            public IntPtr hDevice;
            public IntPtr wParam;
        }

        [StructLayout(LayoutKind.Sequential)]
        private struct RAWKEYBOARD
        {
            public ushort MakeCode;
            public ushort Flags;
            public ushort Reserved;
            public ushort VKey;
            public uint Message;
            public uint ExtraInformation;
        }

        [DllImport("user32.dll", SetLastError = true)]
        private static extern uint GetRawInputDeviceList(IntPtr pRawInputDeviceList, ref uint puiNumDevices, uint cbSize);

        [DllImport("user32.dll", SetLastError = true)]
        private static extern bool RegisterRawInputDevices([In] RAWINPUTDEVICE[] pRawInputDevices, uint uiNumDevices, uint cbSize);

        [DllImport("user32.dll", SetLastError = true)]
        private static extern uint GetRawInputData(IntPtr hRawInput, uint uiCommand, IntPtr pData, ref uint pcbSize, uint cbSizeHeader);

        [DllImport("user32.dll", CharSet = CharSet.Unicode, SetLastError = true)]
        private static extern uint GetRawInputDeviceInfo(IntPtr hDevice, uint uiCommand, IntPtr pData, ref uint pcbSize);

        [DllImport("user32.dll")]
        private static extern short GetKeyState(int nVirtKey);

        [DllImport("user32.dll")]
        private static extern short GetAsyncKeyState(int vKey);

        public MainForm() : this(false) { }

        public MainForm(bool minimized)
        {
            this.startMinimized = minimized;
            json.MaxJsonLength = 16 * 1024 * 1024;
            baseDir = AppDomain.CurrentDomain.BaseDirectory;
            stateFile = Path.Combine(baseDir, "absenku_pc_state.json");
            prefsFile = Path.Combine(baseDir, "absenku_pc_prefs.json");
            dashboardFile = Path.Combine(baseDir, "dashboard.html");
            configJsFile = Path.Combine(baseDir, "absenku-config.js");

            InitPrefsAndAutoStart();
            InitState();
            InitUi();
            StartServer();
            UpdateUiFromState();

            if (this.startMinimized)
            {
                this.WindowState = FormWindowState.Minimized;
                this.ShowInTaskbar = false;
                this.Shown += delegate {
                    if (this.startMinimized)
                    {
                        this.Hide();
                        this.startMinimized = false;
                    }
                };
            }

            if (this.prefAutoTunnel)
            {
                System.Windows.Forms.Timer tInit = new System.Windows.Forms.Timer();
                tInit.Interval = 1200;
                tInit.Tick += delegate {
                    tInit.Stop();
                    tInit.Dispose();
                    if (!shuttingDown && (tunnelProc == null || tunnelProc.HasExited))
                    {
                        ToggleOrStartTunnel();
                    }
                };
                tInit.Start();
            }

            ipRefreshTimer = new System.Windows.Forms.Timer();
            ipRefreshTimer.Interval = 3500;
            ipRefreshTimer.Tick += delegate {
                string cur = GetBestEndpointUrl();
                if (cur != lastKnownEndpoint) UpdateUiFromState();
                RefreshUsbDevicesUi(false);
            };
            ipRefreshTimer.Start();
        }

        private void InitPrefsAndAutoStart()
        {
            if (File.Exists(prefsFile))
            {
                try
                {
                    string raw = File.ReadAllText(prefsFile, Encoding.UTF8);
                    Dictionary<string, object> p = json.Deserialize<Dictionary<string, object>>(raw);
                    if (p != null)
                    {
                        prefAutoStart = GetBool(p, "autoStart", true);
                        prefAutoTunnel = GetBool(p, "autoTunnel", false);
                    }
                }
                catch { }
                SetAutoStart(prefAutoStart);
            }
            else
            {
                prefAutoStart = true;
                prefAutoTunnel = false;
                SetAutoStart(true);
                SavePrefs();
            }
        }

        private void SavePrefs()
        {
            try
            {
                Dictionary<string, object> p = new Dictionary<string, object>();
                p["autoStart"] = prefAutoStart;
                p["autoTunnel"] = prefAutoTunnel;
                File.WriteAllText(prefsFile, json.Serialize(p), new UTF8Encoding(false));
            }
            catch { }
        }

        private bool IsAutoStartEnabled()
        {
            try
            {
                using (RegistryKey key = Registry.CurrentUser.OpenSubKey(AUTOSTART_REG_PATH, false))
                {
                    if (key == null) return false;
                    object val = key.GetValue(AUTOSTART_VAL_NAME);
                    return val != null && !string.IsNullOrEmpty(val.ToString());
                }
            }
            catch { return false; }
        }

        private void SetAutoStart(bool enable)
        {
            try
            {
                using (RegistryKey key = Registry.CurrentUser.CreateSubKey(AUTOSTART_REG_PATH))
                {
                    if (key == null) return;
                    if (enable)
                    {
                        key.SetValue(AUTOSTART_VAL_NAME, "\"" + Application.ExecutablePath + "\" --minimized");
                    }
                    else
                    {
                        key.DeleteValue(AUTOSTART_VAL_NAME, false);
                    }
                }
            }
            catch { }
        }

        private void ToggleAutoStart(bool enable)
        {
            prefAutoStart = enable;
            SetAutoStart(enable);
            SavePrefs();
            if (trayAutoStartItem != null && trayAutoStartItem.Checked != enable)
            {
                trayAutoStartItem.Checked = enable;
            }
            if (chkAutoStart != null && chkAutoStart.Checked != enable)
            {
                chkAutoStart.Checked = enable;
            }
        }

        private static string DecodeB64(string b64)
        {
            if (string.IsNullOrEmpty(b64)) return "";
            try { return Encoding.UTF8.GetString(Convert.FromBase64String(b64)); }
            catch { return ""; }
        }

        private void InitState()
        {
            state = CreateDefaultState();
            if (!File.Exists(stateFile) && !string.IsNullOrEmpty(INITIAL_STATE_B64))
            {
                try
                {
                    string initJson = DecodeB64(INITIAL_STATE_B64);
                    if (!string.IsNullOrEmpty(initJson))
                    {
                        Dictionary<string, object> seeded = json.Deserialize<Dictionary<string, object>>(initJson);
                        if (seeded != null)
                        {
                            foreach (KeyValuePair<string, object> kv in seeded) state[kv.Key] = kv.Value;
                            state["lastSyncAt"] = DateTime.Now.ToString("HH:mm:ss") + " (Pre-Config)";
                            SaveStateLocked();
                        }
                    }
                }
                catch { }
            }
            try
            {
                if (File.Exists(stateFile))
                {
                    string raw = File.ReadAllText(stateFile, Encoding.UTF8);
                    Dictionary<string, object> loaded = json.Deserialize<Dictionary<string, object>>(raw);
                    if (loaded != null)
                    {
                        foreach (KeyValuePair<string, object> kv in loaded)
                        {
                            state[kv.Key] = kv.Value;
                        }
                    }
                }
            }
            catch { }
        }

        private Dictionary<string, object> CreateDefaultState()
        {
            Dictionary<string, object> s = new Dictionary<string, object>();
            s["schoolName"] = PRE_SCHOOL_NAME;
            s["dateKey"] = DateTime.Now.ToString("yyyy-MM-dd");
            s["holiday"] = null;
            s["totalStudents"] = 0;
            s["hadir"] = 0;
            s["terlambat"] = 0;
            s["sakit"] = 0;
            s["izin"] = 0;
            s["alfa"] = 0;
            Dictionary<string, object> cfg = new Dictionary<string, object>();
            cfg["schoolName"] = PRE_SCHOOL_NAME;
            cfg["startHour"] = 7;
            cfg["startMinute"] = 0;
            cfg["lateToleranceMinutes"] = 15;
            cfg["fridayHoliday"] = false;
            cfg["saturdayHoliday"] = true;
            cfg["sundayHoliday"] = true;
            cfg["breakAttendanceEnabled"] = true;
            cfg["breakReturnHour"] = 10;
            cfg["breakReturnMinute"] = 15;
            cfg["breakToleranceMinutes"] = 10;
            s["settings"] = cfg;
            s["classes"] = new ArrayList();
            s["students"] = new ArrayList();
            s["attendanceRaw"] = new ArrayList();
            s["holidays"] = new ArrayList();
            s["dailyRecaps"] = new ArrayList();
            s["monthlyRecaps"] = new ArrayList();
            s["commands"] = new ArrayList();
            s["lastSyncAt"] = null;
            return s;
        }

        private void SaveStateLocked()
        {
            try
            {
                File.WriteAllText(stateFile, json.Serialize(state), new UTF8Encoding(false));
            }
            catch { }
        }

        private void InitUi()
        {
            this.Text = "AbsenKu Server PC - Aplikasi Desktop";
            this.Size = new Size(790, 728);
            this.MinimumSize = new Size(740, 690);
            this.StartPosition = FormStartPosition.CenterScreen;
            this.BackColor = Color.FromArgb(244, 247, 246);
            this.Font = new Font("Segoe UI", 9.5f);
            this.KeyPreview = true;

            string icoPath = Path.Combine(baseDir, "absenku.ico");
            if (File.Exists(icoPath))
            {
                try { this.Icon = new Icon(icoPath); } catch { }
            }

            Panel header = new Panel();
            header.Dock = DockStyle.Top;
            header.Height = 76;
            header.BackColor = Color.FromArgb(0, 95, 79);
            header.Padding = new Padding(20, 12, 20, 10);

            Label lblTitle = new Label();
            lblTitle.Text = "AbsenKu Server PC";
            lblTitle.ForeColor = Color.White;
            lblTitle.Font = new Font("Segoe UI", 15.5f, FontStyle.Bold);
            lblTitle.AutoSize = true;
            lblTitle.Location = new Point(20, 12);
            header.Controls.Add(lblTitle);

            lblServerStatus = new Label();
            lblServerStatus.Text = "Menyiapkan server lokal port 8080...";
            lblServerStatus.ForeColor = Color.FromArgb(209, 250, 229);
            lblServerStatus.Font = new Font("Segoe UI", 9.2f);
            lblServerStatus.AutoSize = true;
            lblServerStatus.Location = new Point(22, 43);
            header.Controls.Add(lblServerStatus);

            Panel headerAccent = new Panel();
            headerAccent.Dock = DockStyle.Bottom;
            headerAccent.Height = 3;
            headerAccent.BackColor = Color.FromArgb(16, 185, 129);
            header.Controls.Add(headerAccent);
            this.Controls.Add(header);

            Panel cardStats = new Panel();
            cardStats.BackColor = Color.White;
            cardStats.BorderStyle = BorderStyle.FixedSingle;
            cardStats.Location = new Point(20, 92);
            cardStats.Size = new Size(734, 82);
            cardStats.Anchor = AnchorStyles.Top | AnchorStyles.Left | AnchorStyles.Right;

            Panel statsAccent = new Panel();
            statsAccent.BackColor = Color.FromArgb(0, 109, 91);
            statsAccent.Dock = DockStyle.Left;
            statsAccent.Width = 5;
            cardStats.Controls.Add(statsAccent);

            lblStats = new Label();
            lblStats.Text = "Total: 0  |  Hadir: 0  |  Terlambat: 0  |  Sakit/Izin: 0  |  Alfa: 0";
            lblStats.Font = new Font("Segoe UI", 10f, FontStyle.Bold);
            lblStats.ForeColor = Color.FromArgb(15, 23, 42);
            lblStats.Location = new Point(16, 12);
            lblStats.Size = new Size(392, 26);
            cardStats.Controls.Add(lblStats);

            cboRecapPeriod = new ComboBox();
            cboRecapPeriod.DropDownStyle = ComboBoxStyle.DropDownList;
            cboRecapPeriod.Items.AddRange(new object[] { "Harian", "Mingguan", "Bulanan" });
            cboRecapPeriod.SelectedIndex = 0;
            cboRecapPeriod.Font = new Font("Segoe UI", 8.5f, FontStyle.Bold);
            cboRecapPeriod.Location = new Point(416, 11);
            cboRecapPeriod.Size = new Size(96, 25);
            cboRecapPeriod.Anchor = AnchorStyles.Top | AnchorStyles.Right;
            cboRecapPeriod.SelectedIndexChanged += delegate {
                int idx = cboRecapPeriod.SelectedIndex;
                selectedRecapMode = (idx == 1) ? "WEEKLY" : ((idx == 2) ? "MONTHLY" : "DAILY");
                UpdateUiFromState();
            };
            cardStats.Controls.Add(cboRecapPeriod);

            dtpStatsDate = new DateTimePicker();
            dtpStatsDate.Format = DateTimePickerFormat.Short;
            dtpStatsDate.MaxDate = DateTime.Today;
            dtpStatsDate.Value = DateTime.Today;
            dtpStatsDate.Location = new Point(518, 11);
            dtpStatsDate.Size = new Size(118, 25);
            dtpStatsDate.Anchor = AnchorStyles.Top | AnchorStyles.Right;
            dtpStatsDate.ValueChanged += delegate {
                selectedDateKey = dtpStatsDate.Value.ToString("yyyy-MM-dd");
                UpdateUiFromState();
            };
            cardStats.Controls.Add(dtpStatsDate);

            btnStatsToday = new Button();
            btnStatsToday.Text = "Hari Ini";
            btnStatsToday.BackColor = Color.FromArgb(230, 240, 236);
            btnStatsToday.ForeColor = Color.FromArgb(0, 77, 64);
            btnStatsToday.FlatStyle = FlatStyle.Flat;
            btnStatsToday.FlatAppearance.BorderColor = Color.FromArgb(180, 214, 202);
            btnStatsToday.Font = new Font("Segoe UI", 8.2f, FontStyle.Bold);
            btnStatsToday.Location = new Point(642, 10);
            btnStatsToday.Size = new Size(78, 26);
            btnStatsToday.Anchor = AnchorStyles.Top | AnchorStyles.Right;
            btnStatsToday.Click += delegate {
                dtpStatsDate.Value = DateTime.Today;
                selectedDateKey = DateTime.Today.ToString("yyyy-MM-dd");
                UpdateUiFromState();
            };
            cardStats.Controls.Add(btnStatsToday);

            lblSync = new Label();
            lblSync.Text = "Menunggu sinkronisasi dari HP Server Utama / Admin...";
            lblSync.ForeColor = Color.FromArgb(71, 85, 105);
            lblSync.Location = new Point(16, 45);
            lblSync.Size = new Size(702, 22);
            cardStats.Controls.Add(lblSync);
            this.Controls.Add(cardStats);

            Panel cardEndpoint = new Panel();
            cardEndpoint.BackColor = Color.White;
            cardEndpoint.BorderStyle = BorderStyle.FixedSingle;
            cardEndpoint.Location = new Point(20, 186);
            cardEndpoint.Size = new Size(482, 232);
            cardEndpoint.Anchor = AnchorStyles.Top | AnchorStyles.Left | AnchorStyles.Right;

            Label lblEpTitle = new Label();
            lblEpTitle.Text = "Hubungkan HP 1-Langkah (Scan QR di Kanan)";
            lblEpTitle.ForeColor = Color.FromArgb(0, 77, 64);
            lblEpTitle.Font = new Font("Segoe UI", 10.5f, FontStyle.Bold);
            lblEpTitle.Location = new Point(14, 12);
            lblEpTitle.Size = new Size(452, 22);
            cardEndpoint.Controls.Add(lblEpTitle);

            Label lblEpHint = new Label();
            lblEpHint.Text = "QR selalu tampil & tersimpan PERMANEN. Bisa dipasang di BANYAK PC sekaligus\n(Nama PC ini: " + (Environment.MachineName ?? "Server PC") + "). Klik Refresh IP jika Wi-Fi berubah.";
            lblEpHint.ForeColor = Color.FromArgb(71, 85, 105);
            lblEpHint.Font = new Font("Segoe UI", 8.5f);
            lblEpHint.Location = new Point(14, 38);
            lblEpHint.Size = new Size(452, 36);
            cardEndpoint.Controls.Add(lblEpHint);

            txtEndpoint = new TextBox();
            txtEndpoint.ReadOnly = true;
            txtEndpoint.BackColor = Color.FromArgb(248, 250, 252);
            txtEndpoint.Font = new Font("Consolas", 9f);
            txtEndpoint.Location = new Point(14, 82);
            txtEndpoint.Size = new Size(260, 26);
            txtEndpoint.Anchor = AnchorStyles.Top | AnchorStyles.Left | AnchorStyles.Right;
            cardEndpoint.Controls.Add(txtEndpoint);

            Button btnCopy = new Button();
            btnCopy.Text = "Salin URL";
            btnCopy.BackColor = Color.FromArgb(0, 109, 91);
            btnCopy.ForeColor = Color.White;
            btnCopy.FlatStyle = FlatStyle.Flat;
            btnCopy.FlatAppearance.BorderSize = 0;
            btnCopy.Font = new Font("Segoe UI", 8.5f, FontStyle.Bold);
            btnCopy.Location = new Point(280, 81);
            btnCopy.Size = new Size(92, 28);
            btnCopy.Anchor = AnchorStyles.Top | AnchorStyles.Right;
            btnCopy.Click += delegate {
                string ep = GetBestEndpointUrl();
                if (string.IsNullOrEmpty(ep))
                {
                    MessageBox.Show("IP Wi-Fi / Tunnel PC belum aktif. Hubungkan Wi-Fi/Hotspot PC atau aktifkan Tunnel HTTPS di bawah.", "AbsenKu Server PC", MessageBoxButtons.OK, MessageBoxIcon.Warning);
                    return;
                }
                try
                {
                    Clipboard.SetText(ep);
                    MessageBox.Show("Endpoint disalin ke Clipboard:\n" + ep, "AbsenKu Server PC", MessageBoxButtons.OK, MessageBoxIcon.Information);
                }
                catch { }
            };
            cardEndpoint.Controls.Add(btnCopy);

            Button btnRefreshIp = new Button();
            btnRefreshIp.Text = "Refresh IP";
            btnRefreshIp.BackColor = Color.White;
            btnRefreshIp.ForeColor = Color.FromArgb(0, 77, 64);
            btnRefreshIp.FlatStyle = FlatStyle.Flat;
            btnRefreshIp.FlatAppearance.BorderColor = Color.FromArgb(180, 214, 202);
            btnRefreshIp.Font = new Font("Segoe UI", 8.5f, FontStyle.Bold);
            btnRefreshIp.Location = new Point(378, 81);
            btnRefreshIp.Size = new Size(90, 28);
            btnRefreshIp.Anchor = AnchorStyles.Top | AnchorStyles.Right;
            btnRefreshIp.Click += delegate {
                lastQrPayload = "";
                UpdateUiFromState();
            };
            cardEndpoint.Controls.Add(btnRefreshIp);

            btnTunnel = new Button();
            btnTunnel.Text = "Aktifkan Link Beda Wi-Fi (Tunnel HTTPS)";
            btnTunnel.BackColor = Color.FromArgb(209, 250, 229);
            btnTunnel.ForeColor = Color.FromArgb(0, 77, 64);
            btnTunnel.FlatStyle = FlatStyle.Flat;
            btnTunnel.FlatAppearance.BorderColor = Color.FromArgb(110, 231, 183);
            btnTunnel.Font = new Font("Segoe UI", 9f, FontStyle.Bold);
            btnTunnel.Location = new Point(14, 122);
            btnTunnel.Size = new Size(454, 36);
            btnTunnel.Anchor = AnchorStyles.Top | AnchorStyles.Left | AnchorStyles.Right;
            btnTunnel.Click += delegate { ToggleOrStartTunnel(); };
            cardEndpoint.Controls.Add(btnTunnel);

            lblTunnelStatus = new Label();
            lblTunnelStatus.Text = "1 Wi-Fi langsung siap scan QR tanpa Admin. Jika beda Wi-Fi/4G klik Tunnel di atas.";
            lblTunnelStatus.ForeColor = Color.FromArgb(5, 150, 105);
            lblTunnelStatus.Font = new Font("Segoe UI", 8.2f);
            lblTunnelStatus.Location = new Point(14, 168);
            lblTunnelStatus.Size = new Size(452, 48);
            cardEndpoint.Controls.Add(lblTunnelStatus);
            this.Controls.Add(cardEndpoint);

            Panel cardQr = new Panel();
            cardQr.BackColor = Color.White;
            cardQr.BorderStyle = BorderStyle.FixedSingle;
            cardQr.Location = new Point(516, 186);
            cardQr.Size = new Size(238, 232);
            cardQr.Anchor = AnchorStyles.Top | AnchorStyles.Right;

            picQr = new PictureBox();
            picQr.BackColor = Color.White;
            picQr.Location = new Point(30, 8);
            picQr.Size = new Size(178, 156);
            picQr.SizeMode = PictureBoxSizeMode.Zoom;
            picQr.Cursor = Cursors.Hand;
            picQr.Click += delegate { ShowZoomedQrDialog(); };
            cardQr.Controls.Add(picQr);

            btnQrMode = new Button();
            btnQrMode.Text = "Mode: Otomatis";
            btnQrMode.BackColor = Color.FromArgb(241, 245, 249);
            btnQrMode.ForeColor = Color.FromArgb(15, 23, 42);
            btnQrMode.FlatStyle = FlatStyle.Flat;
            btnQrMode.FlatAppearance.BorderColor = Color.FromArgb(203, 213, 225);
            btnQrMode.Font = new Font("Segoe UI", 8f, FontStyle.Bold);
            btnQrMode.Location = new Point(16, 168);
            btnQrMode.Size = new Size(206, 25);
            btnQrMode.Click += delegate {
                qrMode = (qrMode == "AUTO" && !string.IsNullOrEmpty(SERVER_CODE)) ? "SCHOOL" : "AUTO";
                btnQrMode.Text = qrMode == "SCHOOL" ? "Mode: QR Sekolah" : "Mode: Otomatis";
                lastQrPayload = "";
                UpdateUiFromState();
            };
            cardQr.Controls.Add(btnQrMode);

            Button btnZoomQr = new Button();
            btnZoomQr.Text = "Perbesar QR";
            btnZoomQr.BackColor = Color.FromArgb(230, 240, 236);
            btnZoomQr.ForeColor = Color.FromArgb(0, 77, 64);
            btnZoomQr.FlatStyle = FlatStyle.Flat;
            btnZoomQr.FlatAppearance.BorderColor = Color.FromArgb(180, 214, 202);
            btnZoomQr.Font = new Font("Segoe UI", 8.5f, FontStyle.Bold);
            btnZoomQr.Location = new Point(16, 197);
            btnZoomQr.Size = new Size(206, 26);
            btnZoomQr.Click += delegate { ShowZoomedQrDialog(); };
            cardQr.Controls.Add(btnZoomQr);
            this.Controls.Add(cardQr);

            Panel cardAutoStart = new Panel();
            cardAutoStart.BackColor = Color.FromArgb(236, 253, 245);
            cardAutoStart.BorderStyle = BorderStyle.FixedSingle;
            cardAutoStart.Location = new Point(20, 428);
            cardAutoStart.Size = new Size(734, 34);
            cardAutoStart.Anchor = AnchorStyles.Top | AnchorStyles.Left | AnchorStyles.Right;

            chkAutoStart = new CheckBox();
            chkAutoStart.Text = "Auto-Start di latar belakang setelah PC dimatikan / restart (Multi-PC & Tray Aktif)";
            chkAutoStart.Checked = prefAutoStart || IsAutoStartEnabled();
            chkAutoStart.ForeColor = Color.FromArgb(6, 95, 70);
            chkAutoStart.Font = new Font("Segoe UI", 8.8f, FontStyle.Bold);
            chkAutoStart.Location = new Point(12, 5);
            chkAutoStart.Size = new Size(710, 24);
            chkAutoStart.CheckedChanged += delegate {
                ToggleAutoStart(chkAutoStart.Checked);
            };
            cardAutoStart.Controls.Add(chkAutoStart);
            this.Controls.Add(cardAutoStart);

            Panel cardUsb = new Panel();
            cardUsb.BackColor = Color.White;
            cardUsb.BorderStyle = BorderStyle.FixedSingle;
            cardUsb.Location = new Point(20, 470);
            cardUsb.Size = new Size(734, 112);
            cardUsb.Anchor = AnchorStyles.Top | AnchorStyles.Left | AnchorStyles.Right;

            Panel usbAccent = new Panel();
            usbAccent.BackColor = Color.FromArgb(16, 185, 129);
            usbAccent.Dock = DockStyle.Left;
            usbAccent.Width = 5;
            cardUsb.Controls.Add(usbAccent);

            Label lblUsbTitle = new Label();
            lblUsbTitle.Text = "USB QR Reader (CashCow HC-P10, dsb) & RFID Langsung di PC";
            lblUsbTitle.Font = new Font("Segoe UI", 9.2f, FontStyle.Bold);
            lblUsbTitle.ForeColor = Color.FromArgb(0, 77, 64);
            lblUsbTitle.Location = new Point(14, 7);
            lblUsbTitle.Size = new Size(555, 19);
            cardUsb.Controls.Add(lblUsbTitle);

            btnUsbRefresh = new Button();
            btnUsbRefresh.Text = "Scan Device USB";
            btnUsbRefresh.BackColor = Color.FromArgb(230, 240, 236);
            btnUsbRefresh.ForeColor = Color.FromArgb(0, 77, 64);
            btnUsbRefresh.FlatStyle = FlatStyle.Flat;
            btnUsbRefresh.FlatAppearance.BorderColor = Color.FromArgb(180, 214, 202);
            btnUsbRefresh.Font = new Font("Segoe UI", 8.2f, FontStyle.Bold);
            btnUsbRefresh.Location = new Point(584, 6);
            btnUsbRefresh.Size = new Size(136, 25);
            btnUsbRefresh.Anchor = AnchorStyles.Top | AnchorStyles.Right;
            btnUsbRefresh.Click += delegate {
                RefreshUsbDevicesUi(true);
                this.ActiveControl = null;
            };
            cardUsb.Controls.Add(btnUsbRefresh);

            lblUsbSummary = new Label();
            lblUsbSummary.Text = "Memindai perangkat USB QR / HID / COM...";
            lblUsbSummary.Font = new Font("Segoe UI", 8.5f);
            lblUsbSummary.ForeColor = Color.FromArgb(51, 65, 85);
            lblUsbSummary.Location = new Point(14, 28);
            lblUsbSummary.Size = new Size(706, 18);
            lblUsbSummary.Anchor = AnchorStyles.Top | AnchorStyles.Left | AnchorStyles.Right;
            cardUsb.Controls.Add(lblUsbSummary);

            chkUsbHidDesktop = new CheckBox();
            chkUsbHidDesktop.Text = "Auto-Tangkap USB HID (HC-P10)";
            chkUsbHidDesktop.Checked = true;
            chkUsbHidDesktop.ForeColor = Color.FromArgb(15, 23, 42);
            chkUsbHidDesktop.Font = new Font("Segoe UI", 8.5f, FontStyle.Bold);
            chkUsbHidDesktop.Location = new Point(14, 51);
            chkUsbHidDesktop.Size = new Size(222, 22);
            chkUsbHidDesktop.CheckedChanged += delegate { this.ActiveControl = null; };
            cardUsb.Controls.Add(chkUsbHidDesktop);

            cboUsbPort = new ComboBox();
            cboUsbPort.DropDownStyle = ComboBoxStyle.DropDownList;
            cboUsbPort.Font = new Font("Segoe UI", 8.5f);
            cboUsbPort.Location = new Point(242, 49);
            cboUsbPort.Size = new Size(102, 24);
            cardUsb.Controls.Add(cboUsbPort);

            cboUsbBaud = new ComboBox();
            cboUsbBaud.DropDownStyle = ComboBoxStyle.DropDownList;
            cboUsbBaud.Font = new Font("Segoe UI", 8.5f);
            cboUsbBaud.Items.AddRange(new object[] { "9600", "115200", "57600", "38400", "19200" });
            cboUsbBaud.SelectedIndex = 0;
            cboUsbBaud.Location = new Point(350, 49);
            cboUsbBaud.Size = new Size(80, 24);
            cardUsb.Controls.Add(cboUsbBaud);

            btnUsbComToggle = new Button();
            btnUsbComToggle.Text = "Hubungkan COM";
            btnUsbComToggle.BackColor = Color.FromArgb(219, 234, 254);
            btnUsbComToggle.ForeColor = Color.FromArgb(30, 64, 175);
            btnUsbComToggle.FlatStyle = FlatStyle.Flat;
            btnUsbComToggle.FlatAppearance.BorderColor = Color.FromArgb(147, 197, 253);
            btnUsbComToggle.Font = new Font("Segoe UI", 8.2f, FontStyle.Bold);
            btnUsbComToggle.Location = new Point(436, 48);
            btnUsbComToggle.Size = new Size(134, 25);
            btnUsbComToggle.Click += delegate {
                ToggleDesktopSerialPort();
                this.ActiveControl = null;
            };
            cardUsb.Controls.Add(btnUsbComToggle);

            txtUsbManualScan = new TextBox();
            txtUsbManualScan.Font = new Font("Segoe UI", 9f);
            txtUsbManualScan.Location = new Point(14, 80);
            txtUsbManualScan.Size = new Size(202, 23);
            txtUsbManualScan.TextChanged += delegate {
                string t = txtUsbManualScan.Text ?? "";
                if (t.IndexOf('\n') >= 0 || t.IndexOf('\r') >= 0 || t.IndexOf('\t') >= 0)
                {
                    txtUsbManualScan.Text = "";
                    ExecuteDesktopScan(t, "USB Scanner");
                    return;
                }
                long nowT = DateTime.UtcNow.Ticks / TimeSpan.TicksPerMillisecond;
                long dt = nowT - manualInpLastTicks;
                manualInpLastTicks = nowT;
                if (dt > 0 && dt <= 95) manualInpFastCount++;
                else if (dt > 320) manualInpFastCount = 0;
                if (manualInpTimer != null) manualInpTimer.Stop();
                string cleaned = CleanScanCode(t);
                if (cleaned.Length >= 4 && (manualInpFastCount >= 2 || cleaned.StartsWith("ABSENKU:", StringComparison.OrdinalIgnoreCase)))
                {
                    if (manualInpTimer != null) manualInpTimer.Start();
                }
            };
            cardUsb.Controls.Add(txtUsbManualScan);

            Button btnUsbManualSubmit = new Button();
            btnUsbManualSubmit.Text = "Absen";
            btnUsbManualSubmit.BackColor = Color.FromArgb(0, 109, 91);
            btnUsbManualSubmit.ForeColor = Color.White;
            btnUsbManualSubmit.FlatStyle = FlatStyle.Flat;
            btnUsbManualSubmit.FlatAppearance.BorderSize = 0;
            btnUsbManualSubmit.Font = new Font("Segoe UI", 8.2f, FontStyle.Bold);
            btnUsbManualSubmit.Location = new Point(222, 79);
            btnUsbManualSubmit.Size = new Size(64, 25);
            btnUsbManualSubmit.Click += delegate {
                string rawVal = txtUsbManualScan.Text ?? "";
                txtUsbManualScan.Text = "";
                ExecuteDesktopScan(rawVal, "Input PC");
                this.ActiveControl = null;
            };
            cardUsb.Controls.Add(btnUsbManualSubmit);

            lblUsbLastScan = new Label();
            lblUsbLastScan.Text = "Siap menerima scan USB HID (HC-P10 / C-P10) otomatis (foreground & background/tray).";
            lblUsbLastScan.Font = new Font("Segoe UI", 8.4f, FontStyle.Bold);
            lblUsbLastScan.ForeColor = Color.FromArgb(6, 95, 70);
            lblUsbLastScan.Location = new Point(294, 82);
            lblUsbLastScan.Size = new Size(426, 20);
            lblUsbLastScan.Anchor = AnchorStyles.Top | AnchorStyles.Left | AnchorStyles.Right;
            cardUsb.Controls.Add(lblUsbLastScan);

            this.Controls.Add(cardUsb);

            hidFlushTimer = new System.Windows.Forms.Timer();
            hidFlushTimer.Interval = 200;
            hidFlushTimer.Tick += delegate {
                hidFlushTimer.Stop();
                string cand = CleanScanCode(hidBurstBuf.ToString());
                int cnt = hidRapidCount;
                hidBurstBuf.Length = 0;
                hidRapidCount = 0;
                if (cand.Length >= 3 && (cnt >= 1 || cand.StartsWith("ABSENKU:", StringComparison.OrdinalIgnoreCase) || cand.Length >= 4))
                {
                    ExecuteDesktopScan(cand, "USB HID");
                }
            };

            rawHidFlushTimer = new System.Windows.Forms.Timer();
            rawHidFlushTimer.Interval = 210;
            rawHidFlushTimer.Tick += delegate {
                rawHidFlushTimer.Stop();
                string cand = CleanScanCode(rawHidBuf.ToString());
                int cnt = rawHidRapidCount;
                rawHidBuf.Length = 0;
                rawHidRapidCount = 0;
                if (cand.Length >= 4 && (cnt >= 2 || cand.StartsWith("ABSENKU:", StringComparison.OrdinalIgnoreCase)))
                {
                    ExecuteDesktopScan(cand, "USB HID Background");
                }
            };

            manualInpTimer = new System.Windows.Forms.Timer();
            manualInpTimer.Interval = 175;
            manualInpTimer.Tick += delegate {
                manualInpTimer.Stop();
                string cur = txtUsbManualScan != null ? (txtUsbManualScan.Text ?? "") : "";
                string cleaned = CleanScanCode(cur);
                if (cleaned.Length >= 4)
                {
                    txtUsbManualScan.Text = "";
                    manualInpFastCount = 0;
                    ExecuteDesktopScan(cleaned, "USB Scanner");
                }
            };

            serialFlushTimer = new System.Windows.Forms.Timer();
            serialFlushTimer.Interval = 165;
            serialFlushTimer.Tick += delegate {
                serialFlushTimer.Stop();
                string rem = "";
                lock (serialLock)
                {
                    rem = serialCarry.ToString();
                    serialCarry.Length = 0;
                }
                string cleaned = CleanScanCode(rem);
                if (cleaned.Length >= 3)
                {
                    ExecuteDesktopScan(cleaned, "USB-COM");
                }
            };

            RefreshUsbDevicesUi(true);

            Button btnOpenApp = new Button();
            btnOpenApp.Text = "Dashboard Lengkap";
            btnOpenApp.BackColor = Color.FromArgb(0, 109, 91);
            btnOpenApp.ForeColor = Color.White;
            btnOpenApp.FlatStyle = FlatStyle.Flat;
            btnOpenApp.FlatAppearance.BorderSize = 0;
            btnOpenApp.Font = new Font("Segoe UI", 9f, FontStyle.Bold);
            btnOpenApp.Location = new Point(20, 594);
            btnOpenApp.Size = new Size(148, 46);
            btnOpenApp.Click += delegate { OpenDashboardAppWindow(); };
            this.Controls.Add(btnOpenApp);

            Button btnAddStudent = new Button();
            btnAddStudent.Text = "Siswa / Excel";
            btnAddStudent.BackColor = Color.FromArgb(209, 250, 229);
            btnAddStudent.ForeColor = Color.FromArgb(0, 77, 64);
            btnAddStudent.FlatStyle = FlatStyle.Flat;
            btnAddStudent.FlatAppearance.BorderColor = Color.FromArgb(110, 231, 183);
            btnAddStudent.Font = new Font("Segoe UI", 9f, FontStyle.Bold);
            btnAddStudent.Location = new Point(176, 594);
            btnAddStudent.Size = new Size(140, 46);
            btnAddStudent.Click += delegate { ShowAddStudentDialog(); };
            this.Controls.Add(btnAddStudent);

            Button btnOnlineWeb = new Button();
            btnOnlineWeb.Text = "Web Online (PWA)";
            btnOnlineWeb.BackColor = Color.FromArgb(230, 240, 236);
            btnOnlineWeb.ForeColor = Color.FromArgb(0, 77, 64);
            btnOnlineWeb.FlatStyle = FlatStyle.Flat;
            btnOnlineWeb.FlatAppearance.BorderColor = Color.FromArgb(180, 214, 202);
            btnOnlineWeb.Font = new Font("Segoe UI", 9f, FontStyle.Bold);
            btnOnlineWeb.Location = new Point(324, 594);
            btnOnlineWeb.Size = new Size(144, 46);
            btnOnlineWeb.Click += delegate { OpenOnlinePwaWindow(); };
            this.Controls.Add(btnOnlineWeb);

            Button btnExcel = new Button();
            btnExcel.Text = "Export Excel (.xls)";
            btnExcel.BackColor = Color.White;
            btnExcel.ForeColor = Color.FromArgb(0, 77, 64);
            btnExcel.FlatStyle = FlatStyle.Flat;
            btnExcel.FlatAppearance.BorderColor = Color.FromArgb(180, 214, 202);
            btnExcel.Font = new Font("Segoe UI", 9f, FontStyle.Bold);
            btnExcel.Location = new Point(476, 594);
            btnExcel.Size = new Size(148, 46);
            btnExcel.Click += delegate {
                string baseUrl = BuildLocalBrowserBaseUrl(activePort);
                string dk = string.IsNullOrEmpty(selectedDateKey) ? DateTime.Today.ToString("yyyy-MM-dd") : selectedDateKey;
                string mParam = selectedRecapMode == "WEEKLY" ? "weekly" : (selectedRecapMode == "MONTHLY" ? "monthly" : "daily");
                string mk = dk.Length >= 7 ? dk.Substring(0, 7) : DateTime.Today.ToString("yyyy-MM");
                try { Process.Start(baseUrl + "/api/export.xls?mode=" + mParam + "&date=" + Uri.EscapeDataString(dk) + "&month=" + Uri.EscapeDataString(mk)); } catch { }
            };
            this.Controls.Add(btnExcel);

            Button btnHideTray = new Button();
            btnHideTray.Text = "Ke Tray";
            btnHideTray.BackColor = Color.White;
            btnHideTray.ForeColor = Color.FromArgb(51, 65, 85);
            btnHideTray.FlatStyle = FlatStyle.Flat;
            btnHideTray.FlatAppearance.BorderColor = Color.FromArgb(203, 213, 225);
            btnHideTray.Font = new Font("Segoe UI", 9f, FontStyle.Bold);
            btnHideTray.Location = new Point(632, 594);
            btnHideTray.Size = new Size(122, 46);
            btnHideTray.Anchor = AnchorStyles.Top | AnchorStyles.Left | AnchorStyles.Right;
            btnHideTray.Click += delegate { MinimizeToTray(); };
            this.Controls.Add(btnHideTray);

            ContextMenuStrip trayMenu = new ContextMenuStrip();
            trayMenu.Items.Add("Buka Jendela Server", null, delegate { RestoreFromTray(); });
            trayMenu.Items.Add("Tampilkan QR Hubungkan HP", null, delegate { ShowZoomedQrDialog(); });
            trayMenu.Items.Add("Kelola / Import Siswa Excel", null, delegate { RestoreFromTray(); ShowAddStudentDialog(); });
            trayMenu.Items.Add("Buka Dashboard Lengkap", null, delegate { OpenDashboardAppWindow(); });
            trayMenu.Items.Add("Buka Web Online (PWA)", null, delegate { OpenOnlinePwaWindow(); });
            trayAutoStartItem = new ToolStripMenuItem("Auto-Start saat PC Nyala");
            trayAutoStartItem.CheckOnClick = true;
            trayAutoStartItem.Checked = chkAutoStart.Checked;
            trayAutoStartItem.Click += delegate { ToggleAutoStart(trayAutoStartItem.Checked); };
            trayMenu.Items.Add(trayAutoStartItem);
            trayMenu.Items.Add("-");
            trayMenu.Items.Add("Keluar Server AbsenKu", null, delegate {
                allowExit = true;
                CleanupAndExit();
            });

            trayIcon = new NotifyIcon();
            trayIcon.Text = "AbsenKu Server PC (Aktif)";
            trayIcon.Icon = this.Icon != null ? this.Icon : SystemIcons.Application;
            trayIcon.ContextMenuStrip = trayMenu;
            trayIcon.Visible = true;
            trayIcon.DoubleClick += delegate { RestoreFromTray(); };

            this.FormClosing += delegate(object s, FormClosingEventArgs e) {
                if (!allowExit && e.CloseReason == CloseReason.UserClosing)
                {
                    e.Cancel = true;
                    MinimizeToTray();
                }
                else
                {
                    StopBackgroundProcesses();
                }
            };
        }

        private void ShowZoomedQrDialog()
        {
            string ep = GetBestEndpointUrl();
            string payload = GetQrPayload();
            Form dlg = new Form();
            dlg.Text = "QR Hubungkan HP ke Server PC";
            dlg.Size = new Size(460, 520);
            dlg.StartPosition = FormStartPosition.CenterParent;
            dlg.FormBorderStyle = FormBorderStyle.FixedDialog;
            dlg.MaximizeBox = false;
            dlg.MinimizeBox = false;
            dlg.BackColor = Color.White;

            Label lblTop = new Label();
            lblTop.Text = "Scan QR ini dari HP Admin / Guru (Tab Scan / Pengaturan)";
            lblTop.Font = new Font("Segoe UI", 10f, FontStyle.Bold);
            lblTop.ForeColor = Color.FromArgb(0, 77, 64);
            lblTop.TextAlign = ContentAlignment.MiddleCenter;
            lblTop.Location = new Point(18, 14);
            lblTop.Size = new Size(410, 36);
            dlg.Controls.Add(lblTop);

            PictureBox pb = new PictureBox();
            pb.BackColor = Color.White;
            pb.Location = new Point(52, 54);
            pb.Size = new Size(340, 340);
            pb.SizeMode = PictureBoxSizeMode.Zoom;
            pb.Image = QrEncoder.RenderBitmap(payload, 360);
            dlg.Controls.Add(pb);

            Label lblEp = new Label();
            lblEp.Text = !string.IsNullOrEmpty(ep) && qrMode != "SCHOOL"
                ? ep
                : (!string.IsNullOrEmpty(SERVER_CODE) ? ("Kode Sekolah: " + SERVER_CODE + " (Online / Siap Scan)") : payload);
            lblEp.Font = new Font("Consolas", 8.5f);
            lblEp.ForeColor = Color.FromArgb(71, 85, 105);
            lblEp.TextAlign = ContentAlignment.MiddleCenter;
            lblEp.Location = new Point(18, 402);
            lblEp.Size = new Size(410, 32);
            dlg.Controls.Add(lblEp);

            Button btnClose = new Button();
            btnClose.Text = "Tutup";
            btnClose.BackColor = Color.FromArgb(0, 109, 91);
            btnClose.ForeColor = Color.White;
            btnClose.FlatStyle = FlatStyle.Flat;
            btnClose.Location = new Point(160, 438);
            btnClose.Size = new Size(124, 34);
            btnClose.Click += delegate { dlg.Close(); };
            dlg.Controls.Add(btnClose);

            dlg.ShowDialog(this);
        }

        private static string UnescapeXmlSimple(string s)
        {
            if (string.IsNullOrEmpty(s)) return "";
            return s.Replace("&amp;", "&")
                .Replace("&lt;", "<")
                .Replace("&gt;", ">")
                .Replace("&quot;", "\"")
                .Replace("&apos;", "'")
                .Replace("&#10;", "\n")
                .Replace("&#13;", "\r")
                .Replace("&#9;", "\t");
        }

        private static int ColLettersToIndex(string cellRef)
        {
            if (string.IsNullOrEmpty(cellRef)) return 0;
            int col = 0;
            for (int i = 0; i < cellRef.Length; i++)
            {
                char ch = cellRef[i];
                if (ch >= 'A' && ch <= 'Z') col = col * 26 + (ch - 'A' + 1);
                else if (ch >= 'a' && ch <= 'z') col = col * 26 + (ch - 'a' + 1);
                else break;
            }
            return col > 0 ? col - 1 : 0;
        }

        private static Dictionary<string, string> ReadXlsxXmlEntries(byte[] bytes)
        {
            Dictionary<string, string> files = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);
            if (bytes == null || bytes.Length < 22) return files;
            int eocd = -1;
            int minScan = Math.Max(0, bytes.Length - 65558);
            for (int i = bytes.Length - 22; i >= minScan; i--)
            {
                if (bytes[i] == 0x50 && bytes[i + 1] == 0x4B && bytes[i + 2] == 0x05 && bytes[i + 3] == 0x06)
                {
                    eocd = i;
                    break;
                }
            }
            if (eocd < 0) return files;
            int cdEntries = BitConverter.ToUInt16(bytes, eocd + 10);
            int cdOffset = BitConverter.ToInt32(bytes, eocd + 16);
            int pos = cdOffset;
            for (int e = 0; e < cdEntries && pos + 46 <= bytes.Length; e++)
            {
                if (bytes[pos] != 0x50 || bytes[pos + 1] != 0x4B || bytes[pos + 2] != 0x01 || bytes[pos + 3] != 0x02) break;
                int method = BitConverter.ToUInt16(bytes, pos + 10);
                int compSize = BitConverter.ToInt32(bytes, pos + 20);
                int nameLen = BitConverter.ToUInt16(bytes, pos + 28);
                int extraLen = BitConverter.ToUInt16(bytes, pos + 30);
                int commentLen = BitConverter.ToUInt16(bytes, pos + 32);
                int localOff = BitConverter.ToInt32(bytes, pos + 42);
                string entryName = Encoding.UTF8.GetString(bytes, pos + 46, nameLen);
                pos += 46 + nameLen + extraLen + commentLen;
                if (!entryName.EndsWith(".xml", StringComparison.OrdinalIgnoreCase)) continue;
                if (localOff < 0 || localOff + 30 > bytes.Length) continue;
                if (bytes[localOff] != 0x50 || bytes[localOff + 1] != 0x4B || bytes[localOff + 2] != 0x03 || bytes[localOff + 3] != 0x04) continue;
                int lNameLen = BitConverter.ToUInt16(bytes, localOff + 26);
                int lExtraLen = BitConverter.ToUInt16(bytes, localOff + 28);
                int dataStart = localOff + 30 + lNameLen + lExtraLen;
                if (dataStart < 0 || compSize < 0 || dataStart + compSize > bytes.Length) continue;

                if (method == 0)
                {
                    files[entryName] = Encoding.UTF8.GetString(bytes, dataStart, compSize);
                }
                else if (method == 8)
                {
                    try
                    {
                        using (MemoryStream ms = new MemoryStream(bytes, dataStart, compSize))
                        using (DeflateStream ds = new DeflateStream(ms, CompressionMode.Decompress))
                        using (StreamReader sr = new StreamReader(ds, Encoding.UTF8))
                        {
                            files[entryName] = sr.ReadToEnd();
                        }
                    }
                    catch { }
                }
            }
            return files;
        }

        private static List<string[]> ParseXlsxStudentBytes(byte[] bytes)
        {
            List<string[]> table = new List<string[]>();
            Dictionary<string, string> files = ReadXlsxXmlEntries(bytes);
            List<string> shared = new List<string>();
            if (files.ContainsKey("xl/sharedStrings.xml"))
            {
                string ssXml = files["xl/sharedStrings.xml"];
                MatchCollection sis = Regex.Matches(ssXml, @"<si\b[^>]*>(.*?)</si>", RegexOptions.Singleline | RegexOptions.IgnoreCase);
                foreach (Match sm in sis)
                {
                    StringBuilder sb = new StringBuilder();
                    MatchCollection ts = Regex.Matches(sm.Groups[1].Value, @"<t\b[^>]*>(.*?)</t>", RegexOptions.Singleline | RegexOptions.IgnoreCase);
                    foreach (Match tm in ts)
                    {
                        sb.Append(UnescapeXmlSimple(tm.Groups[1].Value));
                    }
                    shared.Add(sb.ToString());
                }
            }

            string sheetXml = files.ContainsKey("xl/worksheets/sheet1.xml") ? files["xl/worksheets/sheet1.xml"] : null;
            if (sheetXml == null)
            {
                foreach (KeyValuePair<string, string> kv in files)
                {
                    if (kv.Key.StartsWith("xl/worksheets/sheet", StringComparison.OrdinalIgnoreCase))
                    {
                        sheetXml = kv.Value;
                        break;
                    }
                }
            }
            if (string.IsNullOrEmpty(sheetXml)) return table;

            MatchCollection rowMatches = Regex.Matches(sheetXml, @"<row\b[^>]*>(.*?)</row>", RegexOptions.Singleline | RegexOptions.IgnoreCase);
            foreach (Match rm in rowMatches)
            {
                List<string> rowList = new List<string>();
                MatchCollection cellMatches = Regex.Matches(rm.Groups[1].Value, @"<c\b([^>]*)>(.*?)</c>", RegexOptions.Singleline | RegexOptions.IgnoreCase);
                foreach (Match cm in cellMatches)
                {
                    string attrs = cm.Groups[1].Value;
                    string inner = cm.Groups[2].Value;
                    Match refM = Regex.Match(attrs, "\\br=\"([A-Za-z]+\\d+)\"");
                    int idx = refM.Success ? ColLettersToIndex(refM.Groups[1].Value) : rowList.Count;
                    while (rowList.Count <= idx) rowList.Add("");

                    Match tM = Regex.Match(attrs, "\\bt=\"([^\"]+)\"");
                    string tAttr = tM.Success ? tM.Groups[1].Value : "";
                    string val = "";
                    if (tAttr == "inlineStr")
                    {
                        MatchCollection its = Regex.Matches(inner, @"<t\b[^>]*>(.*?)</t>", RegexOptions.Singleline | RegexOptions.IgnoreCase);
                        StringBuilder isb = new StringBuilder();
                        foreach (Match itm in its) isb.Append(UnescapeXmlSimple(itm.Groups[1].Value));
                        val = isb.ToString();
                    }
                    else
                    {
                        Match vM = Regex.Match(inner, @"<v\b[^>]*>(.*?)</v>", RegexOptions.Singleline | RegexOptions.IgnoreCase);
                        string rawV = vM.Success ? UnescapeXmlSimple(vM.Groups[1].Value) : "";
                        if (tAttr == "s")
                        {
                            int si = 0;
                            if (int.TryParse(rawV, out si) && si >= 0 && si < shared.Count) val = shared[si];
                            else val = rawV;
                        }
                        else
                        {
                            val = rawV;
                        }
                    }
                    rowList[idx] = (val ?? "").Trim();
                }
                bool any = false;
                foreach (string cellV in rowList) { if (!string.IsNullOrEmpty(cellV)) { any = true; break; } }
                if (any) table.Add(rowList.ToArray());
            }
            return table;
        }

        private static List<string> SplitDelimitedLineCs(string line, char delim)
        {
            List<string> outList = new List<string>();
            StringBuilder cur = new StringBuilder();
            bool inQ = false;
            for (int i = 0; i < line.Length; i++)
            {
                char ch = line[i];
                if (ch == '"')
                {
                    if (inQ && i + 1 < line.Length && line[i + 1] == '"') { cur.Append('"'); i++; }
                    else inQ = !inQ;
                }
                else if (ch == delim && !inQ)
                {
                    outList.Add(cur.ToString().Trim());
                    cur.Length = 0;
                }
                else
                {
                    cur.Append(ch);
                }
            }
            outList.Add(cur.ToString().Trim());
            return outList;
        }

        private static List<string[]> ParseSpreadsheetTextCs(string text)
        {
            List<string[]> table = new List<string[]>();
            if (string.IsNullOrEmpty(text)) return table;
            string clean = text.TrimStart('\uFEFF').Trim();
            if (string.IsNullOrEmpty(clean)) return table;

            if (clean.IndexOf("<Workbook", StringComparison.OrdinalIgnoreCase) >= 0 || clean.IndexOf("<Row", StringComparison.OrdinalIgnoreCase) >= 0)
            {
                MatchCollection rMatches = Regex.Matches(clean, @"<(?:ss:)?Row\b[^>]*>(.*?)</(?:ss:)?Row>", RegexOptions.Singleline | RegexOptions.IgnoreCase);
                foreach (Match rm in rMatches)
                {
                    List<string> rArr = new List<string>();
                    MatchCollection cMatches = Regex.Matches(rm.Groups[1].Value, @"<(?:ss:)?Cell\b([^>]*)>(.*?)</(?:ss:)?Cell>", RegexOptions.Singleline | RegexOptions.IgnoreCase);
                    int cursor = 0;
                    foreach (Match cm in cMatches)
                    {
                        Match idxM = Regex.Match(cm.Groups[1].Value, "(?:ss:)?Index=\"(\\d+)\"");
                        if (idxM.Success)
                        {
                            int targetIdx = 0;
                            if (int.TryParse(idxM.Groups[1].Value, out targetIdx) && targetIdx - 1 > cursor)
                            {
                                while (cursor < targetIdx - 1) { rArr.Add(""); cursor++; }
                            }
                        }
                        Match dM = Regex.Match(cm.Groups[2].Value, @"<(?:ss:)?Data\b[^>]*>(.*?)</(?:ss:)?Data>", RegexOptions.Singleline | RegexOptions.IgnoreCase);
                        string val = dM.Success ? UnescapeXmlSimple(dM.Groups[1].Value) : UnescapeXmlSimple(Regex.Replace(cm.Groups[2].Value, @"<[^>]+>", ""));
                        rArr.Add((val ?? "").Trim());
                        cursor++;
                    }
                    bool any = false;
                    foreach (string s in rArr) { if (!string.IsNullOrEmpty(s)) { any = true; break; } }
                    if (any) table.Add(rArr.ToArray());
                }
                if (table.Count > 0) return table;
            }

            if (clean.IndexOf("<table", StringComparison.OrdinalIgnoreCase) >= 0 && clean.IndexOf("<tr", StringComparison.OrdinalIgnoreCase) >= 0)
            {
                MatchCollection trs = Regex.Matches(clean, @"<tr\b[^>]*>(.*?)</tr>", RegexOptions.Singleline | RegexOptions.IgnoreCase);
                foreach (Match tr in trs)
                {
                    List<string> rArr = new List<string>();
                    MatchCollection tds = Regex.Matches(tr.Groups[1].Value, @"<(?:td|th)\b[^>]*>(.*?)</(?:td|th)>", RegexOptions.Singleline | RegexOptions.IgnoreCase);
                    foreach (Match td in tds)
                    {
                        string val = UnescapeXmlSimple(Regex.Replace(td.Groups[1].Value, @"<[^>]+>", "")).Trim();
                        rArr.Add(val);
                    }
                    bool any = false;
                    foreach (string s in rArr) { if (!string.IsNullOrEmpty(s)) { any = true; break; } }
                    if (any) table.Add(rArr.ToArray());
                }
                if (table.Count > 0) return table;
            }

            string[] lines = clean.Split(new char[] { '\r', '\n' }, StringSplitOptions.RemoveEmptyEntries);
            if (lines.Length == 0) return table;
            char delim = ',';
            if (lines[0].IndexOf('\t') >= 0) delim = '\t';
            else if (lines[0].Split(';').Length > lines[0].Split(',').Length) delim = ';';
            foreach (string line in lines)
            {
                if (string.IsNullOrEmpty(line.Trim())) continue;
                table.Add(SplitDelimitedLineCs(line, delim).ToArray());
            }
            return table;
        }

        private static List<Dictionary<string, object>> MapSpreadsheetRowsCs(List<string[]> table, string defaultClass)
        {
            List<Dictionary<string, object>> outRows = new List<Dictionary<string, object>>();
            if (table == null || table.Count == 0) return outRows;

            int headerIdx = -1;
            int maxScan = Math.Min(6, table.Count);
            for (int r = 0; r < maxScan; r++)
            {
                bool hasNis = false;
                bool hasName = false;
                foreach (string c in table[r])
                {
                    string low = (c ?? "").Trim().ToLowerInvariant();
                    if (low.Contains("nis")) hasNis = true;
                    if (low.Contains("nama") || low.Contains("name")) hasName = true;
                }
                if (hasNis && hasName) { headerIdx = r; break; }
            }

            int nisCol = 0, nameCol = 1, classCol = 2, rfidCol = 3, qrCol = -1, phoneCol = 4, teacherCol = 5, startRow = 0;
            if (headerIdx >= 0)
            {
                startRow = headerIdx + 1;
                string[] hdr = table[headerIdx];
                for (int i = 0; i < hdr.Length; i++)
                {
                    string h = (hdr[i] ?? "").Trim().ToLowerInvariant();
                    if (h.Contains("nis")) nisCol = i;
                    else if (h.Contains("nama") || h.Contains("name")) nameCol = i;
                    else if (h.Contains("kelas") || h.Contains("class")) classCol = i;
                    else if (h.Contains("rfid") || h.Contains("uid") || h.Contains("nfc")) rfidCol = i;
                    else if (h.Contains("qr")) qrCol = i;
                    else if (h.Contains("hp") || h.Contains("telp") || h.Contains("wa") || h.Contains("phone") || h.Contains("ortu")) phoneCol = i;
                    else if (h.Contains("wali") || h.Contains("guru") || h.Contains("teacher")) teacherCol = i;
                }
                if (qrCol >= 0 && phoneCol == 4 && qrCol == 4) { phoneCol = 5; teacherCol = 6; }
            }

            for (int i = startRow; i < table.Count; i++)
            {
                string[] row = table[i];
                string nis = (nisCol < row.Length ? (row[nisCol] ?? "") : "").Trim();
                string fullName = (nameCol < row.Length ? (row[nameCol] ?? "") : "").Trim();
                if (string.IsNullOrEmpty(nis) || string.IsNullOrEmpty(fullName)) continue;
                string lowNis = nis.ToLowerInvariant();
                if (lowNis == "nis" || lowNis.Contains("isi data") || lowNis.Contains("template")) continue;

                string cls = (classCol < row.Length ? (row[classCol] ?? "") : "").Trim();
                if (string.IsNullOrEmpty(cls)) cls = string.IsNullOrEmpty(defaultClass) ? "Umum" : defaultClass.Trim();

                string rfid = (rfidCol < row.Length ? (row[rfidCol] ?? "") : "").Trim().ToUpperInvariant().Replace(":", "").Replace(" ", "").Replace("-", "");
                string qrCode = (qrCol >= 0 && qrCol < row.Length ? (row[qrCol] ?? "") : "").Trim();
                string phone = (phoneCol < row.Length ? (row[phoneCol] ?? "") : "").Trim();
                int effTeacherCol = teacherCol;
                if (qrCol < 0 && phone.StartsWith("ABSENKU:", StringComparison.OrdinalIgnoreCase))
                {
                    qrCode = phone;
                    phone = (phoneCol + 1 < row.Length ? (row[phoneCol + 1] ?? "") : "").Trim();
                    effTeacherCol = phoneCol + 2;
                }
                string teacher = (effTeacherCol >= 0 && effTeacherCol < row.Length ? (row[effTeacherCol] ?? "") : "").Trim();

                Dictionary<string, object> item = new Dictionary<string, object>();
                item["nis"] = nis;
                item["fullName"] = fullName;
                item["className"] = cls;
                item["rfidUid"] = rfid;
                item["qrCode"] = string.IsNullOrEmpty(qrCode) ? ("ABSENKU:" + nis) : qrCode;
                item["parentPhone"] = phone;
                item["homeroomTeacher"] = teacher;
                outRows.Add(item);
            }
            return outRows;
        }

        private void ShowAddStudentDialog()
        {
            Form dlg = new Form();
            dlg.Text = "Kelola Data Siswa & Import Excel - Server PC";
            dlg.Size = new Size(680, 520);
            dlg.MinimumSize = new Size(640, 480);
            dlg.StartPosition = FormStartPosition.CenterParent;
            dlg.FormBorderStyle = FormBorderStyle.FixedDialog;
            dlg.MaximizeBox = false;
            dlg.MinimizeBox = false;
            dlg.BackColor = Color.FromArgb(244, 247, 246);

            Panel topBar = new Panel();
            topBar.Dock = DockStyle.Top;
            topBar.Height = 52;
            topBar.BackColor = Color.FromArgb(0, 95, 79);
            Label lblDlgHdr = new Label();
            lblDlgHdr.Text = "Input & Import Data Siswa (Langsung Sinkron HP/Cloud)";
            lblDlgHdr.ForeColor = Color.White;
            lblDlgHdr.Font = new Font("Segoe UI", 11f, FontStyle.Bold);
            lblDlgHdr.Location = new Point(16, 15);
            lblDlgHdr.AutoSize = true;
            topBar.Controls.Add(lblDlgHdr);
            dlg.Controls.Add(topBar);

            TabControl tabs = new TabControl();
            tabs.Location = new Point(14, 64);
            tabs.Size = new Size(636, 404);
            tabs.Font = new Font("Segoe UI", 9.5f, FontStyle.Bold);

            TabPage tabExcel = new TabPage("Import Excel / CSV / Paste");
            tabExcel.BackColor = Color.White;
            tabExcel.Padding = new Padding(12);

            Label lblExHint = new Label();
            lblExHint.Text = "Unduh Template Excel (.xls), isi atau copy-paste tabel siswa dari Excel, lalu klik Simpan Semua:";
            lblExHint.Font = new Font("Segoe UI", 8.8f);
            lblExHint.ForeColor = Color.FromArgb(51, 65, 85);
            lblExHint.Location = new Point(14, 12);
            lblExHint.Size = new Size(600, 20);
            tabExcel.Controls.Add(lblExHint);

            Button btnDlTpl = new Button();
            btnDlTpl.Text = "Download Template Excel (.xls)";
            btnDlTpl.BackColor = Color.FromArgb(230, 240, 236);
            btnDlTpl.ForeColor = Color.FromArgb(0, 77, 64);
            btnDlTpl.FlatStyle = FlatStyle.Flat;
            btnDlTpl.Font = new Font("Segoe UI", 8.5f, FontStyle.Bold);
            btnDlTpl.Location = new Point(14, 38);
            btnDlTpl.Size = new Size(210, 30);
            btnDlTpl.Click += delegate {
                SaveFileDialog sfd = new SaveFileDialog();
                sfd.Filter = "Excel XML (*.xls)|*.xls|CSV (*.csv)|*.csv";
                sfd.FileName = "Template_Siswa_AbsenKu.xls";
                if (sfd.ShowDialog(dlg) == DialogResult.OK)
                {
                    try
                    {
                        if (sfd.FileName.EndsWith(".csv", StringComparison.OrdinalIgnoreCase))
                        {
                            string csv = "\uFEFFNIS,Nama Lengkap,Kelas,UID RFID,Kode QR,No HP Orang Tua,Wali Kelas\r\n" +
                                "2026101,Andi Pratama,X IPA 1,04A1B2C311,ABSENKU:2026101,081234567801,Ibu Siti Aminah\r\n" +
                                "2026102,Siti Nurhaliza,X IPA 1,04A1B2C312,ABSENKU:2026102,081234567802,Ibu Siti Aminah\r\n" +
                                "2026103,Budi Setiawan,XI RPL 2,,ABSENKU:2026103,081234567803,Pak Rahmat\r\n";
                            File.WriteAllText(sfd.FileName, csv, new UTF8Encoding(true));
                        }
                        else
                        {
                            string xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><?mso-application progid=\"Excel.Sheet\"?>" +
                                "<Workbook xmlns=\"urn:schemas-microsoft-com:office:spreadsheet\" xmlns:ss=\"urn:schemas-microsoft-com:office:spreadsheet\">" +
                                "<Styles><Style ss:ID=\"th\"><Font ss:Bold=\"1\" ss:Color=\"#FFFFFF\"/><Interior ss:Color=\"#006D5B\" ss:Pattern=\"Solid\"/></Style></Styles>" +
                                "<Worksheet ss:Name=\"Data Siswa\"><Table>" +
                                "<Row><Cell ss:StyleID=\"th\"><Data ss:Type=\"String\">NIS</Data></Cell><Cell ss:StyleID=\"th\"><Data ss:Type=\"String\">Nama Lengkap</Data></Cell><Cell ss:StyleID=\"th\"><Data ss:Type=\"String\">Kelas</Data></Cell><Cell ss:StyleID=\"th\"><Data ss:Type=\"String\">UID RFID</Data></Cell><Cell ss:StyleID=\"th\"><Data ss:Type=\"String\">Kode QR</Data></Cell><Cell ss:StyleID=\"th\"><Data ss:Type=\"String\">No HP Orang Tua</Data></Cell><Cell ss:StyleID=\"th\"><Data ss:Type=\"String\">Wali Kelas</Data></Cell></Row>" +
                                "<Row><Cell><Data ss:Type=\"String\">2026101</Data></Cell><Cell><Data ss:Type=\"String\">Andi Pratama</Data></Cell><Cell><Data ss:Type=\"String\">X IPA 1</Data></Cell><Cell><Data ss:Type=\"String\">04A1B2C311</Data></Cell><Cell><Data ss:Type=\"String\">ABSENKU:2026101</Data></Cell><Cell><Data ss:Type=\"String\">081234567801</Data></Cell><Cell><Data ss:Type=\"String\">Ibu Siti Aminah</Data></Cell></Row>" +
                                "<Row><Cell><Data ss:Type=\"String\">2026102</Data></Cell><Cell><Data ss:Type=\"String\">Siti Nurhaliza</Data></Cell><Cell><Data ss:Type=\"String\">X IPA 1</Data></Cell><Cell><Data ss:Type=\"String\">04A1B2C312</Data></Cell><Cell><Data ss:Type=\"String\">ABSENKU:2026102</Data></Cell><Cell><Data ss:Type=\"String\">081234567802</Data></Cell><Cell><Data ss:Type=\"String\">Ibu Siti Aminah</Data></Cell></Row>" +
                                "<Row><Cell><Data ss:Type=\"String\">2026103</Data></Cell><Cell><Data ss:Type=\"String\">Budi Setiawan</Data></Cell><Cell><Data ss:Type=\"String\">XI RPL 2</Data></Cell><Cell><Data ss:Type=\"String\"></Data></Cell><Cell><Data ss:Type=\"String\">ABSENKU:2026103</Data></Cell><Cell><Data ss:Type=\"String\">081234567803</Data></Cell><Cell><Data ss:Type=\"String\">Pak Rahmat</Data></Cell></Row>" +
                                "</Table></Worksheet></Workbook>";
                            File.WriteAllText(sfd.FileName, xml, new UTF8Encoding(false));
                        }
                        MessageBox.Show("Template berhasil disimpan:\n" + sfd.FileName, "AbsenKu Server PC", MessageBoxButtons.OK, MessageBoxIcon.Information);
                    }
                    catch (Exception ex) { MessageBox.Show("Gagal simpan template: " + ex.Message, "AbsenKu Server PC", MessageBoxButtons.OK, MessageBoxIcon.Error); }
                }
            };
            tabExcel.Controls.Add(btnDlTpl);

            List<string[]> currentImportTable = new List<string[]>();
            List<Dictionary<string, object>> currentParsedRows = new List<Dictionary<string, object>>();

            Label lblDefCls = new Label();
            lblDefCls.Text = "Kelas Default:";
            lblDefCls.Font = new Font("Segoe UI", 8.5f);
            lblDefCls.Location = new Point(416, 44);
            lblDefCls.Size = new Size(86, 20);
            tabExcel.Controls.Add(lblDefCls);

            TextBox txtDefClass = new TextBox();
            txtDefClass.Location = new Point(504, 41);
            txtDefClass.Size = new Size(108, 24);
            txtDefClass.Font = new Font("Segoe UI", 8.8f);
            tabExcel.Controls.Add(txtDefClass);

            TextBox txtPaste = new TextBox();
            txtPaste.Multiline = true;
            txtPaste.ScrollBars = ScrollBars.Both;
            txtPaste.WordWrap = false;
            txtPaste.Font = new Font("Consolas", 8.8f);
            txtPaste.Location = new Point(14, 78);
            txtPaste.Size = new Size(598, 130);
            tabExcel.Controls.Add(txtPaste);

            ListBox lstPreview = new ListBox();
            lstPreview.Font = new Font("Consolas", 8.5f);
            lstPreview.Location = new Point(14, 242);
            lstPreview.Size = new Size(598, 72);
            tabExcel.Controls.Add(lstPreview);

            Label lblPreviewInfo = new Label();
            lblPreviewInfo.Text = "Pilih file .xlsx/.xls/.csv atau paste baris tabel dari Excel di kotak atas.";
            lblPreviewInfo.Font = new Font("Segoe UI", 8.5f, FontStyle.Bold);
            lblPreviewInfo.ForeColor = Color.FromArgb(6, 95, 70);
            lblPreviewInfo.Location = new Point(14, 218);
            lblPreviewInfo.Size = new Size(598, 20);
            tabExcel.Controls.Add(lblPreviewInfo);

            CheckBox chkAutoUidBatch = new CheckBox();
            chkAutoUidBatch.Text = "Auto-generate UID RFID jika kosong";
            chkAutoUidBatch.Checked = true;
            chkAutoUidBatch.Font = new Font("Segoe UI", 8.5f);
            chkAutoUidBatch.Location = new Point(14, 326);
            chkAutoUidBatch.Size = new Size(270, 24);
            tabExcel.Controls.Add(chkAutoUidBatch);

            Button btnImportSave = new Button();
            btnImportSave.Text = "Import & Simpan Siswa (0)";
            btnImportSave.BackColor = Color.FromArgb(0, 109, 91);
            btnImportSave.ForeColor = Color.White;
            btnImportSave.FlatStyle = FlatStyle.Flat;
            btnImportSave.Font = new Font("Segoe UI", 9.2f, FontStyle.Bold);
            btnImportSave.Location = new Point(366, 320);
            btnImportSave.Size = new Size(246, 36);
            btnImportSave.Enabled = false;
            tabExcel.Controls.Add(btnImportSave);

            Action refreshImportPreview = delegate {
                currentParsedRows = MapSpreadsheetRowsCs(currentImportTable, txtDefClass.Text);
                lstPreview.Items.Clear();
                foreach (Dictionary<string, object> r in currentParsedRows)
                {
                    string uidShow = GetStr(r, "rfidUid", "");
                    if (string.IsNullOrEmpty(uidShow)) uidShow = chkAutoUidBatch.Checked ? "AUTO" : "-";
                    lstPreview.Items.Add(GetStr(r, "nis", "") + "  |  " + GetStr(r, "fullName", "") + "  |  " + GetStr(r, "className", "") + "  |  UID:" + uidShow);
                }
                lblPreviewInfo.Text = currentParsedRows.Count > 0
                    ? ("Siap impor " + currentParsedRows.Count + " siswa (cek daftar di bawah lalu klik Import):")
                    : "Belum ada baris siswa valid. Gunakan header/urutan: NIS, Nama Lengkap, Kelas, UID RFID, No WA, Wali Kelas.";
                btnImportSave.Text = "Import & Simpan Siswa (" + currentParsedRows.Count + ")";
                btnImportSave.Enabled = currentParsedRows.Count > 0;
            };

            txtPaste.TextChanged += delegate {
                currentImportTable = ParseSpreadsheetTextCs(txtPaste.Text);
                refreshImportPreview();
            };
            txtDefClass.TextChanged += delegate { refreshImportPreview(); };
            chkAutoUidBatch.CheckedChanged += delegate { refreshImportPreview(); };

            Button btnPickFile = new Button();
            btnPickFile.Text = "Pilih File (.xlsx / .xls / .csv)";
            btnPickFile.BackColor = Color.FromArgb(209, 250, 229);
            btnPickFile.ForeColor = Color.FromArgb(0, 77, 64);
            btnPickFile.FlatStyle = FlatStyle.Flat;
            btnPickFile.Font = new Font("Segoe UI", 8.5f, FontStyle.Bold);
            btnPickFile.Location = new Point(230, 38);
            btnPickFile.Size = new Size(180, 30);
            btnPickFile.Click += delegate {
                OpenFileDialog ofd = new OpenFileDialog();
                ofd.Filter = "File Excel & CSV (*.xlsx;*.xls;*.csv;*.txt)|*.xlsx;*.xls;*.csv;*.txt";
                if (ofd.ShowDialog(dlg) == DialogResult.OK)
                {
                    try
                    {
                        byte[] fileBytes = File.ReadAllBytes(ofd.FileName);
                        if (fileBytes.Length >= 4 && fileBytes[0] == 0x50 && fileBytes[1] == 0x4B)
                        {
                            currentImportTable = ParseXlsxStudentBytes(fileBytes);
                            StringBuilder previewText = new StringBuilder();
                            foreach (string[] rr in currentImportTable) previewText.AppendLine(string.Join("\t", rr));
                            txtPaste.Text = previewText.ToString();
                        }
                        else if (fileBytes.Length >= 4 && fileBytes[0] == 0xD0 && fileBytes[1] == 0xCF && fileBytes[2] == 0x11 && fileBytes[3] == 0xE0)
                        {
                            MessageBox.Show("Format .xls biner lama terdeteksi. Simpan ulang di Excel sebagai .xlsx / .csv atau Copy-Paste langsung dari Excel ke kotak ini!", "AbsenKu Server PC", MessageBoxButtons.OK, MessageBoxIcon.Warning);
                        }
                        else
                        {
                            txtPaste.Text = Encoding.UTF8.GetString(fileBytes);
                        }
                    }
                    catch (Exception ex)
                    {
                        MessageBox.Show("Gagal membaca file: " + ex.Message, "AbsenKu Server PC", MessageBoxButtons.OK, MessageBoxIcon.Error);
                    }
                }
            };
            tabExcel.Controls.Add(btnPickFile);

            btnImportSave.Click += delegate {
                if (currentParsedRows == null || currentParsedRows.Count == 0) return;
                ArrayList rowsArr = new ArrayList();
                foreach (Dictionary<string, object> rowDict in currentParsedRows) rowsArr.Add(rowDict);
                Dictionary<string, object> p = new Dictionary<string, object>();
                p["rows"] = rowsArr;
                p["autoGenerateRfid"] = chkAutoUidBatch.Checked;
                Dictionary<string, object> cmd = new Dictionary<string, object>();
                cmd["id"] = "cmd_" + DateTime.UtcNow.Ticks;
                cmd["action"] = "IMPORT_STUDENTS";
                cmd["payload"] = p;
                cmd["createdAt"] = DateTime.UtcNow.ToString("o");
                lock (stateLock)
                {
                    ArrayList cmds = state["commands"] as ArrayList;
                    if (cmds == null) { cmds = new ArrayList(); state["commands"] = cmds; }
                    cmds.Add(cmd);
                    while (cmds.Count > 200) cmds.RemoveAt(0);
                    ApplyCommandOptimisticallyLocked("IMPORT_STUDENTS", p);
                    SaveStateLocked();
                }
                UpdateUiFromState();
                MessageBox.Show(currentParsedRows.Count + " data siswa diproses & masuk antrean sinkronisasi HP/Cloud.", "AbsenKu Server PC", MessageBoxButtons.OK, MessageBoxIcon.Information);
                dlg.Close();
            };

            TabPage tabSingle = new TabPage("Input 1 Siswa & Kelas Manual");
            tabSingle.BackColor = Color.White;
            tabSingle.Padding = new Padding(14);

            Label lblNis = new Label(); lblNis.Text = "NIS Siswa:"; lblNis.Font = new Font("Segoe UI", 9.2f); lblNis.Location = new Point(24, 24); lblNis.Size = new Size(140, 22); tabSingle.Controls.Add(lblNis);
            TextBox txtNis = new TextBox(); txtNis.Location = new Point(170, 22); txtNis.Size = new Size(420, 26); tabSingle.Controls.Add(txtNis);

            Label lblName = new Label(); lblName.Text = "Nama Lengkap:"; lblName.Font = new Font("Segoe UI", 9.2f); lblName.Location = new Point(24, 62); lblName.Size = new Size(140, 22); tabSingle.Controls.Add(lblName);
            TextBox txtName = new TextBox(); txtName.Location = new Point(170, 60); txtName.Size = new Size(420, 26); tabSingle.Controls.Add(txtName);

            Label lblCls = new Label(); lblCls.Text = "Kelas (Pilih/Ketik):"; lblCls.Font = new Font("Segoe UI", 9.2f); lblCls.Location = new Point(24, 100); lblCls.Size = new Size(140, 22); tabSingle.Controls.Add(lblCls);
            ComboBox cboCls = new ComboBox(); cboCls.DropDownStyle = ComboBoxStyle.DropDown; cboCls.Location = new Point(170, 98); cboCls.Size = new Size(420, 26);
            lock (stateLock)
            {
                HashSet<string> clsNames = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
                ArrayList cList = state.ContainsKey("classes") ? (state["classes"] as ArrayList) : null;
                if (cList != null) { foreach (object co in cList) { Dictionary<string, object> cd = co as Dictionary<string, object>; string n = cd != null ? GetStr(cd, "name", "") : ""; if (!string.IsNullOrEmpty(n)) clsNames.Add(n); } }
                ArrayList sList = state.ContainsKey("students") ? (state["students"] as ArrayList) : null;
                if (sList != null) { foreach (object so in sList) { Dictionary<string, object> sd = so as Dictionary<string, object>; string n = sd != null ? GetStr(sd, "className", "") : ""; if (!string.IsNullOrEmpty(n)) clsNames.Add(n); } }
                foreach (string cn in clsNames) cboCls.Items.Add(cn);
            }
            tabSingle.Controls.Add(cboCls);

            Label lblRfid = new Label(); lblRfid.Text = "UID RFID:"; lblRfid.Font = new Font("Segoe UI", 9.2f); lblRfid.Location = new Point(24, 138); lblRfid.Size = new Size(140, 22); tabSingle.Controls.Add(lblRfid);
            TextBox txtRfid = new TextBox(); txtRfid.Location = new Point(170, 136); txtRfid.Size = new Size(310, 26); tabSingle.Controls.Add(txtRfid);
            Button btnAutoUid = new Button(); btnAutoUid.Text = "Auto UID"; btnAutoUid.BackColor = Color.FromArgb(230, 240, 236); btnAutoUid.ForeColor = Color.FromArgb(0, 77, 64); btnAutoUid.FlatStyle = FlatStyle.Flat; btnAutoUid.Location = new Point(488, 135); btnAutoUid.Size = new Size(102, 27);
            btnAutoUid.Click += delegate {
                Random rng = new Random();
                txtRfid.Text = "04" + rng.Next(0x100000, 0xFFFFFF).ToString("X6");
            };
            tabSingle.Controls.Add(btnAutoUid);

            Label lblPhone = new Label(); lblPhone.Text = "No. WA Ortu:"; lblPhone.Font = new Font("Segoe UI", 9.2f); lblPhone.Location = new Point(24, 176); lblPhone.Size = new Size(140, 22); tabSingle.Controls.Add(lblPhone);
            TextBox txtPhone = new TextBox(); txtPhone.Location = new Point(170, 174); txtPhone.Size = new Size(420, 26); tabSingle.Controls.Add(txtPhone);

            Label lblTeacher = new Label(); lblTeacher.Text = "Wali Kelas (Baru):"; lblTeacher.Font = new Font("Segoe UI", 9.2f); lblTeacher.Location = new Point(24, 214); lblTeacher.Size = new Size(140, 22); tabSingle.Controls.Add(lblTeacher);
            TextBox txtTeacher = new TextBox(); txtTeacher.Location = new Point(170, 212); txtTeacher.Size = new Size(420, 26); tabSingle.Controls.Add(txtTeacher);

            Button btnSave = new Button();
            btnSave.Text = "Simpan 1 Siswa";
            btnSave.BackColor = Color.FromArgb(0, 109, 91);
            btnSave.ForeColor = Color.White;
            btnSave.FlatStyle = FlatStyle.Flat;
            btnSave.Font = new Font("Segoe UI", 9.5f, FontStyle.Bold);
            btnSave.Location = new Point(170, 268);
            btnSave.Size = new Size(180, 38);
            btnSave.Click += delegate {
                string nis = txtNis.Text.Trim();
                string fullName = txtName.Text.Trim();
                string clsName = cboCls.Text.Trim();
                if (string.IsNullOrEmpty(nis) || string.IsNullOrEmpty(fullName) || string.IsNullOrEmpty(clsName))
                {
                    MessageBox.Show("NIS, Nama Lengkap, dan Kelas wajib diisi.", "AbsenKu Server PC", MessageBoxButtons.OK, MessageBoxIcon.Warning);
                    return;
                }
                Dictionary<string, object> p = new Dictionary<string, object>();
                p["nis"] = nis;
                p["fullName"] = fullName;
                p["className"] = clsName;
                p["rfidUid"] = txtRfid.Text.Trim().ToUpperInvariant();
                p["parentPhone"] = txtPhone.Text.Trim();
                p["homeroomTeacher"] = txtTeacher.Text.Trim();
                Dictionary<string, object> cmd = new Dictionary<string, object>();
                cmd["id"] = "cmd_" + DateTime.UtcNow.Ticks;
                cmd["action"] = "ADD_STUDENT";
                cmd["payload"] = p;
                cmd["createdAt"] = DateTime.UtcNow.ToString("o");
                lock (stateLock)
                {
                    ArrayList cmds = state["commands"] as ArrayList;
                    if (cmds == null) { cmds = new ArrayList(); state["commands"] = cmds; }
                    cmds.Add(cmd);
                    while (cmds.Count > 200) cmds.RemoveAt(0);
                    ApplyCommandOptimisticallyLocked("ADD_STUDENT", p);
                    SaveStateLocked();
                }
                UpdateUiFromState();
                MessageBox.Show("Siswa '" + fullName + "' berhasil ditambahkan & masuk antrean sinkronisasi HP/Cloud.", "AbsenKu Server PC", MessageBoxButtons.OK, MessageBoxIcon.Information);
                dlg.Close();
            };
            tabSingle.Controls.Add(btnSave);

            Button btnCancel = new Button();
            btnCancel.Text = "Batal";
            btnCancel.Location = new Point(362, 268);
            btnCancel.Size = new Size(120, 38);
            btnCancel.Click += delegate { dlg.Close(); };
            tabSingle.Controls.Add(btnCancel);

            tabs.TabPages.Add(tabExcel);
            tabs.TabPages.Add(tabSingle);
            dlg.Controls.Add(tabs);

            dlg.ShowDialog(this);
        }

        private void MinimizeToTray()
        {
            this.Hide();
            if (trayIcon != null)
            {
                trayIcon.ShowBalloonTip(2000, "AbsenKu Server PC", "Server tetap aktif di latar belakang. Klik 2x ikon tray untuk membuka.", ToolTipIcon.Info);
            }
        }

        private void RestoreFromTray()
        {
            this.ShowInTaskbar = true;
            this.Show();
            this.WindowState = FormWindowState.Normal;
            this.Activate();
        }

        private void CleanupAndExit()
        {
            StopBackgroundProcesses();
            if (trayIcon != null) trayIcon.Visible = false;
            Application.Exit();
        }

        private void StopBackgroundProcesses()
        {
            shuttingDown = true;
            try { if (ipRefreshTimer != null) ipRefreshTimer.Stop(); } catch { }
            try { if (hidFlushTimer != null) hidFlushTimer.Stop(); } catch { }
            try { if (manualInpTimer != null) manualInpTimer.Stop(); } catch { }
            try { if (serialFlushTimer != null) serialFlushTimer.Stop(); } catch { }
            CloseDesktopSerialPort();
            try { if (tcpListener != null) tcpListener.Stop(); } catch { }
            try
            {
                if (tunnelProc != null && !tunnelProc.HasExited) tunnelProc.Kill();
            }
            catch { }
        }

        private static string CleanScanCode(string raw)
        {
            if (string.IsNullOrEmpty(raw)) return "";
            string s = raw.Replace("\r", "").Replace("\n", "").Replace("\t", "").Replace("\0", "").Replace("\u0002", "").Replace("\u0003", "").Trim();
            if (s.Length >= 6 && s[0] == ']')
            {
                s = Regex.Replace(s, @"^\](?:Q\d|C\d|E\d|A\d|d\d|[A-Za-z]\d)(?=.{3,})", "");
            }
            if (s.StartsWith("absenku;", StringComparison.OrdinalIgnoreCase))
            {
                s = "ABSENKU:" + s.Substring(8);
            }
            else if (s.StartsWith("absenku_server;", StringComparison.OrdinalIgnoreCase))
            {
                s = "ABSENKU_SERVER:" + s.Substring(15);
            }
            return s;
        }

        private static string CleanInfDesc(string raw)
        {
            string s = (raw ?? "").Trim();
            int semi = s.LastIndexOf(';');
            if (semi >= 0 && semi + 1 < s.Length) s = s.Substring(semi + 1).Trim();
            return s;
        }

        private static bool IsScannerLikeUsbEntry(string label, string instId)
        {
            string combined = ((label ?? "") + " " + (instId ?? "")).ToLowerInvariant();
            if (combined.Contains("mouse") || combined.Contains("pointing") || combined.Contains("touchpad") ||
                combined.Contains("trackpad") || combined.Contains("audio") || combined.Contains("headset") ||
                combined.Contains("camera") || combined.Contains("webcam") || combined.Contains("usbvideo") ||
                combined.Contains("root_hub") || combined.Contains("bth") || combined.Contains("bluetooth"))
            {
                return false;
            }
            string[] cues = new string[] {
                "hc-p10", "hcp10", "c-p10", "cp10", "cashcow", "cascow", "barcode", "scanner", "2d", "qr",
                "rfid", "nfc", "acr122", "ch340", "ch341", "ch343", "cp210", "ftdi", "pl2303",
                "usb serial", "usb-serial", "cdc", "vcp", "com",
                "vid_0483", "vid_28e9", "vid_2dd6", "vid_1eab", "vid_05e0", "vid_0c2e",
                "vid_05f9", "vid_13ba", "vid_040b", "vid_23d0", "vid_080c", "vid_1d57",
                "vid_26f1", "vid_04d9", "vid_1c4f", "vid_0416", "vid_248a", "vid_30fa",
                "vid_04b4", "vid_1a86", "vid_10c4", "vid_0403", "vid_067b", "vid_072f", "vid_ffff"
            };
            foreach (string c in cues)
            {
                if (combined.Contains(c)) return true;
            }
            return false;
        }

        private void CollectActiveServiceUsbEntries(string serviceName, string modeTag, ArrayList outList, HashSet<string> seenIds, bool allowAnyUsbHid)
        {
            try
            {
                using (RegistryKey enumKey = Registry.LocalMachine.OpenSubKey(@"SYSTEM\CurrentControlSet\Services\" + serviceName + @"\Enum", false))
                {
                    if (enumKey == null) return;
                    object cntObj = enumKey.GetValue("Count");
                    int cnt = 0;
                    if (cntObj != null) int.TryParse(cntObj.ToString(), out cnt);
                    for (int i = 0; i < cnt && i < 48; i++)
                    {
                        object instObj = enumKey.GetValue(i.ToString());
                        string inst = instObj != null ? instObj.ToString().Trim() : "";
                        if (string.IsNullOrEmpty(inst)) continue;
                        string normInst = inst.ToUpperInvariant();
                        if (normInst.Contains("ROOT_HUB") || normInst.StartsWith("ACPI\\") || normInst.StartsWith("ROOT\\")) continue;
                        if (seenIds.Contains(normInst)) continue;

                        string friendly = "";
                        string desc = "";
                        string mfg = "";
                        try
                        {
                            using (RegistryKey devKey = Registry.LocalMachine.OpenSubKey(@"SYSTEM\CurrentControlSet\Enum\" + inst, false))
                            {
                                if (devKey != null)
                                {
                                    object oF = devKey.GetValue("FriendlyName");
                                    object oD = devKey.GetValue("DeviceDesc");
                                    object oM = devKey.GetValue("Mfg");
                                    friendly = CleanInfDesc(oF != null ? oF.ToString() : "");
                                    desc = CleanInfDesc(oD != null ? oD.ToString() : "");
                                    mfg = CleanInfDesc(oM != null ? oM.ToString() : "");
                                }
                            }
                        }
                        catch { }

                        string label = !string.IsNullOrEmpty(friendly) ? friendly : (!string.IsNullOrEmpty(desc) ? desc : inst);
                        if (!string.IsNullOrEmpty(mfg) && !mfg.StartsWith("(") && !label.ToLowerInvariant().Contains(mfg.ToLowerInvariant()))
                        {
                            label = label + " - " + mfg;
                        }
                        string lowCheck = (label + " " + inst).ToLowerInvariant();
                        if (lowCheck.Contains("mouse") || lowCheck.Contains("pointing") || lowCheck.Contains("touchpad") ||
                            lowCheck.Contains("trackpad") || lowCheck.Contains("audio") || lowCheck.Contains("headset") ||
                            lowCheck.Contains("camera") || lowCheck.Contains("webcam") || lowCheck.Contains("usbvideo") ||
                            lowCheck.Contains("bluetooth") || lowCheck.Contains("bth"))
                        {
                            continue;
                        }
                        bool scannerMatch = IsScannerLikeUsbEntry(label, inst);
                        bool isUsbVidDevice = normInst.Contains("VID_");
                        if (!scannerMatch && !(allowAnyUsbHid && isUsbVidDevice)) continue;

                        seenIds.Add(normInst);
                        Dictionary<string, object> item = new Dictionary<string, object>();
                        item["name"] = label;
                        item["id"] = inst;
                        item["mode"] = scannerMatch ? modeTag : (modeTag + " (Keyboard/HID)");
                        item["priority"] = scannerMatch ? 1 : 0;
                        outList.Add(item);
                    }
                }
            }
            catch { }
        }

        private Dictionary<string, object> ScanUsbDevicesPayload(bool forceRefresh)
        {
            long nowMs = DateTime.UtcNow.Ticks / TimeSpan.TicksPerMillisecond;
            lock (usbScanLock)
            {
                if (!forceRefresh && lastUsbSnapshotCache != null && (nowMs - lastUsbScanTicks) <= 2500)
                {
                    return lastUsbSnapshotCache;
                }

                ArrayList ports = new ArrayList();
                HashSet<string> portSeen = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
                try
                {
                    foreach (string sp in SerialPort.GetPortNames())
                    {
                        string cleanSp = (sp ?? "").Trim();
                        if (!string.IsNullOrEmpty(cleanSp) && !portSeen.Contains(cleanSp))
                        {
                            portSeen.Add(cleanSp);
                            ports.Add(cleanSp);
                        }
                    }
                }
                catch { }
                try
                {
                    using (RegistryKey comKey = Registry.LocalMachine.OpenSubKey(@"HARDWARE\DEVICEMAP\SERIALCOMM", false))
                    {
                        if (comKey != null)
                        {
                            foreach (string valName in comKey.GetValueNames())
                            {
                                object v = comKey.GetValue(valName);
                                string pName = v != null ? v.ToString().Trim() : "";
                                if (!string.IsNullOrEmpty(pName) && !portSeen.Contains(pName))
                                {
                                    portSeen.Add(pName);
                                    ports.Add(pName);
                                }
                            }
                        }
                    }
                }
                catch { }

                ArrayList rawDevices = new ArrayList();
                HashSet<string> seenIds = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
                string[] serialServices = new string[] { "usbser", "CH341SER", "CH343SER", "silabser", "FTSER2K", "Ser2pl" };
                foreach (string s in serialServices) CollectActiveServiceUsbEntries(s, "USB-COM", rawDevices, seenIds, true);
                CollectActiveServiceUsbEntries("HidUsb", "USB HID", rawDevices, seenIds, true);
                CollectActiveServiceUsbEntries("usbccgp", "USB Composite", rawDevices, seenIds, false);
                CollectActiveServiceUsbEntries("WinUSB", "USB Direct", rawDevices, seenIds, true);
                CollectActiveServiceUsbEntries("kbdhid", "USB HID Keyboard", rawDevices, seenIds, true);
                CollectRawInputUsbDevices(rawDevices, seenIds);

                ArrayList prioritized = new ArrayList();
                foreach (object o in rawDevices)
                {
                    Dictionary<string, object> d = o as Dictionary<string, object>;
                    if (d != null && GetInt(d, "priority") == 1) prioritized.Add(d);
                }
                foreach (object o in rawDevices)
                {
                    Dictionary<string, object> d = o as Dictionary<string, object>;
                    if (d != null && GetInt(d, "priority") == 0) prioritized.Add(d);
                }

                bool hasComActive = false;
                string activeComName = "";
                lock (serialLock)
                {
                    hasComActive = activeSerialPort != null && activeSerialPort.IsOpen;
                    activeComName = hasComActive ? activeSerialPort.PortName : "";
                }

                bool hasScannerOrCom = ports.Count > 0 || prioritized.Count > 0 || hasComActive;
                string summary;
                if (hasComActive)
                {
                    summary = "USB-COM Aktif (" + activeComName + ") • " + prioritized.Count + " perangkat USB terdeteksi";
                }
                else if (prioritized.Count > 0)
                {
                    Dictionary<string, object> first = prioritized[0] as Dictionary<string, object>;
                    string firstName = GetStr(first, "name", "USB Scanner");
                    summary = "Terdeteksi: " + firstName + (ports.Count > 0 ? (" (" + ports[0] + ")") : "") +
                        (prioritized.Count > 1 ? (" +" + (prioritized.Count - 1) + " lainnya") : "");
                }
                else if (ports.Count > 0)
                {
                    summary = "Port Serial USB tersedia (" + string.Join(", ", (string[])ports.ToArray(typeof(string))) + ") • Klik Hubungkan COM jika mode VCP";
                }
                else
                {
                    summary = "Siap USB HID Keyboard (colok HC-P10 & scan; belum ada scanner/COM khusus terdeteksi)";
                }

                Dictionary<string, object> snap = new Dictionary<string, object>();
                snap["ok"] = true;
                snap["host"] = "WINDOWS_PC";
                snap["connected"] = hasScannerOrCom;
                snap["comConnected"] = hasComActive;
                snap["comPort"] = activeComName;
                snap["count"] = prioritized.Count + ports.Count;
                snap["summary"] = summary;
                snap["devices"] = prioritized;
                snap["ports"] = ports;

                lastUsbSnapshotCache = snap;
                lastUsbScanTicks = nowMs;
                return snap;
            }
        }

        private void RefreshUsbDevicesUi(bool forceRefresh)
        {
            Dictionary<string, object> snap = ScanUsbDevicesPayload(forceRefresh);
            SafeUi(delegate {
                if (lblUsbSummary != null)
                {
                    lblUsbSummary.Text = GetStr(snap, "summary", "USB Siap");
                    bool conn = GetBool(snap, "connected", false);
                    lblUsbSummary.ForeColor = conn ? Color.FromArgb(6, 95, 70) : Color.FromArgb(71, 85, 105);
                }
                if (cboUsbPort != null)
                {
                    ArrayList ports = snap.ContainsKey("ports") ? (snap["ports"] as ArrayList) : null;
                    string prevSel = cboUsbPort.SelectedItem != null ? cboUsbPort.SelectedItem.ToString() : "";
                    List<string> items = new List<string>();
                    if (ports != null && ports.Count > 0)
                    {
                        foreach (object p in ports)
                        {
                            if (p != null) items.Add(p.ToString());
                        }
                    }
                    else
                    {
                        items.Add("(Tidak ada COM)");
                    }
                    bool same = (cboUsbPort.Items.Count == items.Count);
                    if (same)
                    {
                        for (int i = 0; i < items.Count; i++)
                        {
                            if (!string.Equals(cboUsbPort.Items[i].ToString(), items[i], StringComparison.OrdinalIgnoreCase))
                            {
                                same = false;
                                break;
                            }
                        }
                    }
                    if (!same)
                    {
                        cboUsbPort.Items.Clear();
                        foreach (string it in items) cboUsbPort.Items.Add(it);
                        int restoreIdx = !string.IsNullOrEmpty(prevSel) ? cboUsbPort.Items.IndexOf(prevSel) : -1;
                        cboUsbPort.SelectedIndex = restoreIdx >= 0 ? restoreIdx : 0;
                    }
                }
            });
        }

        private void CloseDesktopSerialPort()
        {
            SerialPort toClose = null;
            lock (serialLock)
            {
                toClose = activeSerialPort;
                activeSerialPort = null;
                serialCarry.Length = 0;
            }
            if (toClose != null)
            {
                try { if (toClose.IsOpen) toClose.Close(); } catch { }
                try { toClose.Dispose(); } catch { }
            }
        }

        private void ToggleDesktopSerialPort()
        {
            bool wasOpen = false;
            lock (serialLock)
            {
                wasOpen = activeSerialPort != null && activeSerialPort.IsOpen;
            }
            if (wasOpen)
            {
                CloseDesktopSerialPort();
                if (btnUsbComToggle != null)
                {
                    btnUsbComToggle.Text = "Hubungkan COM";
                    btnUsbComToggle.BackColor = Color.FromArgb(219, 234, 254);
                    btnUsbComToggle.ForeColor = Color.FromArgb(30, 64, 175);
                }
                if (lblUsbLastScan != null)
                {
                    lblUsbLastScan.Text = "Koneksi USB-COM ditutup.";
                    lblUsbLastScan.ForeColor = Color.FromArgb(71, 85, 105);
                }
                RefreshUsbDevicesUi(true);
                return;
            }
            RefreshUsbDevicesUi(true);
            string portName = (cboUsbPort != null && cboUsbPort.SelectedItem != null) ? cboUsbPort.SelectedItem.ToString().Trim() : "";
            if (string.IsNullOrEmpty(portName) || portName.StartsWith("("))
            {
                MessageBox.Show("Tidak ada port USB-COM yang terdeteksi.\n\nJika CashCow HC-P10 menggunakan mode USB HID Keyboard, langsung scan saja (tanpa perlu Hubungkan COM). Jika ingin memakai USB-COM/VCP, scan barcode pengaturan Virtual COM di buku manual HC-P10 lalu klik Scan Device USB.", "USB-COM Tidak Tersedia", MessageBoxButtons.OK, MessageBoxIcon.Information);
                return;
            }
            int baud = 9600;
            if (cboUsbBaud != null && cboUsbBaud.SelectedItem != null) int.TryParse(cboUsbBaud.SelectedItem.ToString(), out baud);
            if (baud <= 0) baud = 9600;
            try
            {
                SerialPort sp = new SerialPort(portName, baud, Parity.None, 8, StopBits.One);
                sp.Encoding = Encoding.UTF8;
                sp.DtrEnable = true;
                sp.RtsEnable = true;
                sp.ReadTimeout = 500;
                sp.DataReceived += delegate(object sender, SerialDataReceivedEventArgs ev)
                {
                    try
                    {
                        string chunk = sp.ReadExisting();
                        if (string.IsNullOrEmpty(chunk)) return;
                        List<string> ready = new List<string>();
                        bool hasCarry = false;
                        lock (serialLock)
                        {
                            serialCarry.Append(chunk);
                            string buf = serialCarry.ToString();
                            int lastEnd = -1;
                            for (int i = 0; i < buf.Length; i++)
                            {
                                char c = buf[i];
                                if (c == '\r' || c == '\n' || c == '\t' || c == '\u0003')
                                {
                                    string part = buf.Substring(lastEnd + 1, i - (lastEnd + 1));
                                    string cleaned = CleanScanCode(part);
                                    if (cleaned.Length >= 3) ready.Add(cleaned);
                                    lastEnd = i;
                                }
                            }
                            if (lastEnd >= 0)
                            {
                                string rem = (lastEnd + 1 < buf.Length) ? buf.Substring(lastEnd + 1) : "";
                                serialCarry.Length = 0;
                                serialCarry.Append(rem);
                            }
                            hasCarry = CleanScanCode(serialCarry.ToString()).Length >= 3;
                        }
                        foreach (string line in ready)
                        {
                            string captured = line;
                            SafeUi(delegate {
                                if (serialFlushTimer != null) serialFlushTimer.Stop();
                                ExecuteDesktopScan(captured, "USB-COM " + portName);
                            });
                        }
                        if (hasCarry)
                        {
                            SafeUi(delegate {
                                if (serialFlushTimer != null)
                                {
                                    serialFlushTimer.Stop();
                                    serialFlushTimer.Start();
                                }
                            });
                        }
                    }
                    catch { }
                };
                sp.Open();
                lock (serialLock)
                {
                    activeSerialPort = sp;
                    serialCarry.Length = 0;
                }
                if (btnUsbComToggle != null)
                {
                    btnUsbComToggle.Text = "Putuskan " + portName;
                    btnUsbComToggle.BackColor = Color.FromArgb(254, 226, 226);
                    btnUsbComToggle.ForeColor = Color.FromArgb(153, 27, 27);
                }
                if (lblUsbLastScan != null)
                {
                    lblUsbLastScan.Text = "USB-COM terhubung ke " + portName + " (" + baud + " bps). Silakan scan QR/kartu.";
                    lblUsbLastScan.ForeColor = Color.FromArgb(30, 64, 175);
                }
                RefreshUsbDevicesUi(true);
            }
            catch (Exception ex)
            {
                CloseDesktopSerialPort();
                MessageBox.Show("Gagal membuka " + portName + ": " + ex.Message, "Gagal USB-COM", MessageBoxButtons.OK, MessageBoxIcon.Warning);
            }
        }

        private string DetectDesktopScanMethod(string code)
        {
            string clean = CleanScanCode(code);
            string lower = clean.ToLowerInvariant();
            if (lower.StartsWith("absenku:") || lower.StartsWith("absenku_pc|") || lower.StartsWith("absenku_server:") ||
                lower.StartsWith("http://") || lower.StartsWith("https://") || clean.StartsWith("{"))
            {
                return "QR";
            }
            string hex = clean.Replace(":", "").Replace("-", "").Replace(" ", "");
            bool isHex = Regex.IsMatch(hex, @"^[0-9A-Fa-f]{6,20}\z") && (hex.Length % 2 == 0) && !clean.Contains("_") && !clean.Contains("/");
            bool isDec = Regex.IsMatch(clean, @"^[0-9]{6,16}\z");
            if (!isHex && !isDec) return "QR";
            lock (stateLock)
            {
                ArrayList list = state.ContainsKey("students") ? (state["students"] as ArrayList) : null;
                if (list != null)
                {
                    foreach (object o in list)
                    {
                        Dictionary<string, object> s = o as Dictionary<string, object>;
                        if (s == null) continue;
                        string sR = GetStr(s, "rfidUid", "").Trim().ToUpperInvariant().Replace(":", "").Replace("-", "").Replace(" ", "");
                        if (sR.Length > 0 && sR == hex.ToUpperInvariant()) return "RFID";
                        string sN = GetStr(s, "nis", "").Trim().ToLowerInvariant();
                        string sQ = GetStr(s, "qrCode", "").Trim().ToLowerInvariant();
                        if (sN == lower || sQ == lower) return "QR";
                    }
                }
            }
            return "RFID";
        }

        private void ExecuteDesktopScan(string rawCode, string source)
        {
            string clean = CleanScanCode(rawCode);
            if (clean.Length < 3) return;
            long nowMs = DateTime.UtcNow.Ticks / TimeSpan.TicksPerMillisecond;
            if (clean == lastDesktopScanCode && (nowMs - lastDesktopScanTicks) < 1100) return;
            lastDesktopScanCode = clean;
            lastDesktopScanTicks = nowMs;

            string method = DetectDesktopScanMethod(clean);
            Dictionary<string, object> payload = new Dictionary<string, object>();
            payload["code"] = clean;
            payload["method"] = method;
            payload["session"] = "MORNING";
            Dictionary<string, object> resp;
            lock (stateLock)
            {
                resp = ProcessPcScanCommandLocked(payload);
            }
            UpdateUiFromState();

            bool ok = GetBool(resp, "ok", false);
            bool already = GetBool(resp, "alreadyCheckedIn", false);
            string msg = GetStr(resp, "message", "Selesai");
            try
            {
                if (ok) SystemSounds.Asterisk.Play();
                else SystemSounds.Hand.Play();
            }
            catch { }

            SafeUi(delegate {
                if (lblUsbLastScan != null)
                {
                    lblUsbLastScan.Text = "[" + source + "] " + msg;
                    lblUsbLastScan.ForeColor = !ok
                        ? Color.FromArgb(185, 28, 28)
                        : (already ? Color.FromArgb(180, 83, 9) : Color.FromArgb(6, 95, 70));
                }
            });
        }

        private void CollectRawInputUsbDevices(ArrayList outList, HashSet<string> seenIds)
        {
            try
            {
                uint numDevices = 0;
                uint entrySize = (uint)Marshal.SizeOf(typeof(RAWINPUTDEVICELIST));
                if (GetRawInputDeviceList(IntPtr.Zero, ref numDevices, entrySize) != 0 || numDevices == 0 || numDevices > 128) return;
                IntPtr pList = Marshal.AllocHGlobal((int)(numDevices * entrySize));
                try
                {
                    uint fetched = GetRawInputDeviceList(pList, ref numDevices, entrySize);
                    if (fetched == unchecked((uint)-1)) return;
                    for (uint i = 0; i < fetched; i++)
                    {
                        IntPtr curPtr = new IntPtr(pList.ToInt64() + (long)(i * entrySize));
                        RAWINPUTDEVICELIST item = (RAWINPUTDEVICELIST)Marshal.PtrToStructure(curPtr, typeof(RAWINPUTDEVICELIST));
                        if (item.dwType != RIM_TYPEKEYBOARD_CONST && item.dwType != RIM_TYPEHID_CONST) continue;
                        string rawPath = GetRawDevicePath(item.hDevice);
                        if (string.IsNullOrEmpty(rawPath)) continue;
                        string upPath = rawPath.ToUpperInvariant();
                        if (upPath.Contains("ROOT\\") || upPath.Contains("ACPI") || !upPath.Contains("VID_")) continue;
                        if (upPath.Contains("MOUSE") || upPath.Contains("MOUHID") || upPath.Contains("AUDIO") || upPath.Contains("BTH") || upPath.Contains("CAMERA")) continue;

                        string instPart = rawPath;
                        if (instPart.StartsWith(@"\\?\")) instPart = instPart.Substring(4);
                        int hashIdx = instPart.LastIndexOf("#{");
                        if (hashIdx > 0) instPart = instPart.Substring(0, hashIdx);
                        instPart = instPart.Replace('#', '\\');
                        string normInst = instPart.ToUpperInvariant();
                        if (seenIds.Contains(normInst)) continue;

                        string friendly = "";
                        string desc = "";
                        try
                        {
                            using (RegistryKey devKey = Registry.LocalMachine.OpenSubKey(@"SYSTEM\CurrentControlSet\Enum\" + instPart, false))
                            {
                                if (devKey != null)
                                {
                                    object oF = devKey.GetValue("FriendlyName");
                                    object oD = devKey.GetValue("DeviceDesc");
                                    friendly = CleanInfDesc(oF != null ? oF.ToString() : "");
                                    desc = CleanInfDesc(oD != null ? oD.ToString() : "");
                                }
                            }
                        }
                        catch { }

                        Match vm = Regex.Match(upPath, @"VID_([0-9A-F]{4})&PID_([0-9A-F]{4})");
                        string vidPidTag = vm.Success ? ("VID_" + vm.Groups[1].Value + ":PID_" + vm.Groups[2].Value) : "";
                        string label = !string.IsNullOrEmpty(friendly) ? friendly : (!string.IsNullOrEmpty(desc) ? desc : "USB HID Scanner");
                        if (!string.IsNullOrEmpty(vidPidTag) && !label.ToUpperInvariant().Contains(vm.Groups[1].Value))
                        {
                            label = label + " (" + vidPidTag + ")";
                        }
                        string lowCheck = (label + " " + upPath).ToLowerInvariant();
                        if (lowCheck.Contains("mouse") || lowCheck.Contains("pointing") || lowCheck.Contains("touchpad") ||
                            lowCheck.Contains("trackpad") || lowCheck.Contains("audio") || lowCheck.Contains("headset") ||
                            lowCheck.Contains("camera") || lowCheck.Contains("webcam") || lowCheck.Contains("bluetooth"))
                        {
                            continue;
                        }
                        bool scannerMatch = IsScannerLikeUsbEntry(label, instPart);
                        seenIds.Add(normInst);
                        Dictionary<string, object> devDict = new Dictionary<string, object>();
                        devDict["name"] = label;
                        devDict["id"] = instPart;
                        devDict["mode"] = item.dwType == RIM_TYPEKEYBOARD_CONST ? "USB HID Keyboard" : "USB HID-POS";
                        devDict["priority"] = scannerMatch ? 1 : 0;
                        outList.Add(devDict);
                    }
                }
                finally
                {
                    Marshal.FreeHGlobal(pList);
                }
            }
            catch { }
        }

        protected override void OnHandleCreated(EventArgs e)
        {
            base.OnHandleCreated(e);
            if (!rawInputRegistered)
            {
                try
                {
                    RAWINPUTDEVICE[] rid = new RAWINPUTDEVICE[1];
                    rid[0].usUsagePage = 0x01;
                    rid[0].usUsage = 0x06;
                    rid[0].dwFlags = RIDEV_INPUTSINK_FLAG;
                    rid[0].hwndTarget = this.Handle;
                    rawInputRegistered = RegisterRawInputDevices(rid, 1, (uint)Marshal.SizeOf(typeof(RAWINPUTDEVICE)));
                }
                catch { }
            }
        }

        private string GetRawDevicePath(IntPtr hDevice)
        {
            if (hDevice == IntPtr.Zero) return "";
            try
            {
                uint charCount = 0;
                GetRawInputDeviceInfo(hDevice, RIDI_DEVICENAME_CMD, IntPtr.Zero, ref charCount);
                if (charCount == 0 || charCount > 1024) return "";
                IntPtr ptr = Marshal.AllocHGlobal((int)(charCount * 2));
                try
                {
                    uint read = GetRawInputDeviceInfo(hDevice, RIDI_DEVICENAME_CMD, ptr, ref charCount);
                    if (read == unchecked((uint)-1)) return "";
                    return (Marshal.PtrToStringUni(ptr) ?? "").Trim();
                }
                finally
                {
                    Marshal.FreeHGlobal(ptr);
                }
            }
            catch
            {
                return "";
            }
        }

        private static char MapRawVKeyToChar(ushort vkey, bool shift)
        {
            if (vkey >= 0x41 && vkey <= 0x5A)
            {
                char ch = (char)('a' + (vkey - 0x41));
                return shift ? char.ToUpperInvariant(ch) : ch;
            }
            if (vkey >= 0x30 && vkey <= 0x39)
            {
                if (!shift) return (char)('0' + (vkey - 0x30));
                string shiftedDigits = ")!@#$%^&*(";
                return shiftedDigits[vkey - 0x30];
            }
            if (vkey >= 0x60 && vkey <= 0x69) return (char)('0' + (vkey - 0x60));
            switch (vkey)
            {
                case 0x20: return ' ';
                case 0xBA: return shift ? ':' : ';';
                case 0xBB: return shift ? '+' : '=';
                case 0xBC: return shift ? '<' : ',';
                case 0xBD: return shift ? '_' : '-';
                case 0xBE: return shift ? '>' : '.';
                case 0xBF: return shift ? '?' : '/';
                case 0xDB: return shift ? '{' : '[';
                case 0xDC: return shift ? '|' : '\\';
                case 0xDD: return shift ? '}' : ']';
                case 0xDE: return shift ? '"' : '\'';
                case 0x6A: return '*';
                case 0x6B: return '+';
                case 0x6D: return '-';
                case 0x6E: return '.';
                case 0x6F: return '/';
            }
            return '\0';
        }

        private void ProcessRawInputMessage(ref Message m)
        {
            if (chkUsbHidDesktop == null || !chkUsbHidDesktop.Checked) return;
            // When MainForm is focused, ProcessCmdKey/OnKeyPress handles input cleanly without double-processing
            if (this.ContainsFocus) return;

            uint dwSize = 0;
            uint hdrSize = (uint)Marshal.SizeOf(typeof(RAWINPUTHEADER));
            GetRawInputData(m.LParam, RID_INPUT_CMD, IntPtr.Zero, ref dwSize, hdrSize);
            if (dwSize < hdrSize || dwSize > 4096) return;

            byte[] buf = new byte[dwSize];
            GCHandle pin = GCHandle.Alloc(buf, GCHandleType.Pinned);
            try
            {
                IntPtr ptr = pin.AddrOfPinnedObject();
                if (GetRawInputData(m.LParam, RID_INPUT_CMD, ptr, ref dwSize, hdrSize) != dwSize) return;
                RAWINPUTHEADER header = (RAWINPUTHEADER)Marshal.PtrToStructure(ptr, typeof(RAWINPUTHEADER));
                if (header.dwType != RIM_TYPEKEYBOARD_CONST) return;

                IntPtr kbdPtr = new IntPtr(ptr.ToInt64() + hdrSize);
                RAWKEYBOARD kbd = (RAWKEYBOARD)Marshal.PtrToStructure(kbdPtr, typeof(RAWKEYBOARD));
                bool isBreak = (kbd.Flags & 0x0001) != 0;
                ushort vk = kbd.VKey;

                if (vk == 0x10 || vk == 0xA0 || vk == 0xA1)
                {
                    rawHidShiftDown = !isBreak;
                    return;
                }
                if (isBreak) return;

                string devPath = GetRawDevicePath(header.hDevice).ToUpperInvariant();
                if (devPath.Contains("ACPI") || devPath.Contains("ROOT\\")) return;

                long nowMs = DateTime.UtcNow.Ticks / TimeSpan.TicksPerMillisecond;
                long delta = nowMs - lastRawHidTicks;
                if (delta > 380)
                {
                    if (rawHidFlushTimer != null) rawHidFlushTimer.Stop();
                    rawHidBuf.Length = 0;
                    rawHidRapidCount = 0;
                    rawHidStartTicks = nowMs;
                }
                else if (rawHidBuf.Length == 0)
                {
                    rawHidStartTicks = nowMs;
                }
                lastRawHidTicks = nowMs;

                if (vk == 0x0D || vk == 0x09)
                {
                    if (rawHidFlushTimer != null) rawHidFlushTimer.Stop();
                    string cand = CleanScanCode(rawHidBuf.ToString());
                    int cnt = rawHidRapidCount;
                    long elapsed = nowMs - rawHidStartTicks;
                    rawHidBuf.Length = 0;
                    rawHidRapidCount = 0;
                    bool usbSource = devPath.Contains("VID_") || devPath.Contains("HID#") || devPath.Contains("USB#") || devPath.Contains("HID\\");
                    if (usbSource && cand.Length >= 3 && (cnt >= 1 || cand.StartsWith("ABSENKU:", StringComparison.OrdinalIgnoreCase) || cand.Length >= 4) && elapsed <= 3200)
                    {
                        ExecuteDesktopScan(cand, "USB HID Background");
                    }
                    return;
                }

                bool shift = rawHidShiftDown || ((GetAsyncKeyState(0x10) & 0x8000) != 0) || ((GetKeyState(0x10) & 0x8000) != 0);
                char ch = MapRawVKeyToChar(vk, shift);
                if (ch != '\0')
                {
                    if (rawHidBuf.Length > 0) rawHidRapidCount++;
                    if (rawHidBuf.Length < 512) rawHidBuf.Append(ch);
                    if (rawHidFlushTimer != null)
                    {
                        rawHidFlushTimer.Stop();
                        string cur = CleanScanCode(rawHidBuf.ToString());
                        if (cur.Length >= 3 && (rawHidRapidCount >= 1 || cur.StartsWith("ABSENKU:", StringComparison.OrdinalIgnoreCase)))
                        {
                            rawHidFlushTimer.Start();
                        }
                    }
                }
            }
            catch { }
            finally
            {
                pin.Free();
            }
        }

        protected override void WndProc(ref Message m)
        {
            if (m.Msg == WM_INPUT_MSG)
            {
                ProcessRawInputMessage(ref m);
            }
            base.WndProc(ref m);
        }

        protected override bool ProcessCmdKey(ref Message msg, Keys keyData)
        {
            if (chkUsbHidDesktop != null && chkUsbHidDesktop.Checked)
            {
                long nowMs = DateTime.UtcNow.Ticks / TimeSpan.TicksPerMillisecond;
                bool isTerm = (keyData == Keys.Return) || (keyData == Keys.Tab) ||
                    (keyData == (Keys.Control | Keys.J)) || (keyData == (Keys.Control | Keys.M));
                if (isTerm)
                {
                    if (txtUsbManualScan != null && txtUsbManualScan.Focused && CleanScanCode(txtUsbManualScan.Text).Length >= 3)
                    {
                        string val = txtUsbManualScan.Text;
                        txtUsbManualScan.Text = "";
                        manualInpFastCount = 0;
                        if (manualInpTimer != null) manualInpTimer.Stop();
                        ExecuteDesktopScan(val, "USB Scanner");
                        return true;
                    }
                    long elapsed = nowMs - hidBurstStartTicks;
                    string cand = CleanScanCode(hidBurstBuf.ToString());
                    if (cand.Length >= 3 && (hidRapidCount >= 1 || cand.StartsWith("ABSENKU:", StringComparison.OrdinalIgnoreCase) || (cand.Length >= 4 && elapsed <= 2200)))
                    {
                        hidBurstBuf.Length = 0;
                        hidRapidCount = 0;
                        hidSuppressButtonUntilTicks = nowMs + 700;
                        if (hidFlushTimer != null) hidFlushTimer.Stop();
                        if (this.ActiveControl is Button || this.ActiveControl is CheckBox) this.ActiveControl = null;
                        ExecuteDesktopScan(cand, "USB HID");
                        return true;
                    }
                    hidBurstBuf.Length = 0;
                    hidRapidCount = 0;
                    if (hidFlushTimer != null) hidFlushTimer.Stop();
                    if (nowMs < hidSuppressButtonUntilTicks)
                    {
                        return true;
                    }
                }
                if (keyData == Keys.Space && nowMs < hidSuppressButtonUntilTicks && (this.ActiveControl is Button || this.ActiveControl is CheckBox))
                {
                    return true;
                }
            }
            return base.ProcessCmdKey(ref msg, keyData);
        }

        protected override void OnKeyPress(KeyPressEventArgs e)
        {
            if (chkUsbHidDesktop != null && chkUsbHidDesktop.Checked)
            {
                bool inEditableText = (this.ActiveControl is TextBoxBase) && !((TextBoxBase)this.ActiveControl).ReadOnly;
                if (!inEditableText)
                {
                    char ch = e.KeyChar;
                    if (ch == '\r' || ch == '\n' || ch == '\t')
                    {
                        string cand = CleanScanCode(hidBurstBuf.ToString());
                        long nowMs = DateTime.UtcNow.Ticks / TimeSpan.TicksPerMillisecond;
                        long elapsed = nowMs - hidBurstStartTicks;
                        bool okBurst = cand.Length >= 3 && (hidRapidCount >= 1 || cand.StartsWith("ABSENKU:", StringComparison.OrdinalIgnoreCase) || (cand.Length >= 4 && elapsed <= 2200));
                        hidBurstBuf.Length = 0;
                        hidRapidCount = 0;
                        if (hidFlushTimer != null) hidFlushTimer.Stop();
                        if (okBurst)
                        {
                            e.Handled = true;
                            hidSuppressButtonUntilTicks = nowMs + 700;
                            if (this.ActiveControl is Button || this.ActiveControl is CheckBox) this.ActiveControl = null;
                            ExecuteDesktopScan(cand, "USB HID");
                            return;
                        }
                    }
                    else if (ch >= 32 && ch != 127)
                    {
                        long nowMs = DateTime.UtcNow.Ticks / TimeSpan.TicksPerMillisecond;
                        long delta = nowMs - lastHidKeyTicks;
                        if (delta > 420)
                        {
                            hidBurstBuf.Length = 0;
                            hidRapidCount = 0;
                            hidBurstStartTicks = nowMs;
                        }
                        else if (hidBurstBuf.Length == 0)
                        {
                            hidBurstStartTicks = nowMs;
                        }
                        lastHidKeyTicks = nowMs;
                        if (hidBurstBuf.Length > 0) hidRapidCount++;
                        if (hidBurstBuf.Length < 512) hidBurstBuf.Append(ch);
                        hidSuppressButtonUntilTicks = nowMs + 700;
                        if (hidRapidCount >= 1 && (this.ActiveControl is Button || this.ActiveControl is CheckBox))
                        {
                            this.ActiveControl = null;
                        }
                        if (hidFlushTimer != null)
                        {
                            hidFlushTimer.Stop();
                            string cur = CleanScanCode(hidBurstBuf.ToString());
                            if (cur.Length >= 3 && (hidRapidCount >= 1 || cur.StartsWith("ABSENKU:", StringComparison.OrdinalIgnoreCase)))
                            {
                                hidFlushTimer.Start();
                            }
                        }
                        if (hidRapidCount >= 1) e.Handled = true;
                    }
                }
            }
            base.OnKeyPress(e);
        }

        private string GetBestEndpointUrl()
        {
            if (!string.IsNullOrEmpty(tunnelUrl)) return tunnelUrl + "/api/attendance";
            if (lanEnabled)
            {
                string ip = GetLocalIpv4();
                if (!string.IsNullOrEmpty(ip)) return "http://" + ip + ":" + activePort + "/api/attendance";
            }
            return "";
        }

        private string GetQrPayload()
        {
            if (qrMode == "SCHOOL" && !string.IsNullOrEmpty(SERVER_CODE))
            {
                return "ABSENKU_SERVER:" + SERVER_CODE;
            }
            string ep = GetBestEndpointUrl();
            if (!string.IsNullOrEmpty(ep))
            {
                string pcName = (Environment.MachineName ?? "Server PC").Replace("|", " ").Trim();
                string cleanKey = (API_KEY ?? "").Replace("|", "").Trim();
                return "ABSENKU_PC|" + ep + "|" + cleanKey + "|" + pcName;
            }
            if (!string.IsNullOrEmpty(SERVER_CODE))
            {
                return "ABSENKU_SERVER:" + SERVER_CODE;
            }
            return HOSTED_CFG_URL;
        }

        private string GetLocalIpv4()
        {
            return ResolveLanIpStatic();
        }

        public static string ResolveLanIpStatic()
        {
            // 1. Outbound UDP socket route probe (detects active Wi-Fi/LAN/Hotspot gateway IP immediately)
            string[] probes = new string[] { "8.8.8.8", "1.1.1.1" };
            foreach (string target in probes)
            {
                try
                {
                    using (Socket sock = new Socket(AddressFamily.InterNetwork, SocketType.Dgram, ProtocolType.Udp))
                    {
                        sock.Connect(target, 65530);
                        IPEndPoint ep = sock.LocalEndPoint as IPEndPoint;
                        if (ep != null && !IPAddress.IsLoopback(ep.Address))
                        {
                            string s = ep.Address.ToString();
                            if (!s.StartsWith("169.254.") && !s.StartsWith("127.")) return s;
                        }
                    }
                }
                catch { }
            }

            // 2. Enumerate active physical & hotspot/Tailscale adapters (even if no internet gateway yet)
            string lan192 = "";
            string lan10 = "";
            string lan172 = "";
            string tailscale100 = "";
            string anyOther = "";
            try
            {
                NetworkInterface[] nics = NetworkInterface.GetAllNetworkInterfaces();
                foreach (NetworkInterface ni in nics)
                {
                    if (ni.OperationalStatus != OperationalStatus.Up) continue;
                    if (ni.NetworkInterfaceType == NetworkInterfaceType.Loopback) continue;
                    string desc = ((ni.Name ?? "") + " " + (ni.Description ?? "")).ToLowerInvariant();
                    bool isVirtual = desc.Contains("virtual") || desc.Contains("vmware") || desc.Contains("vbox") || desc.Contains("hyper-v") || desc.Contains("wsl") || desc.Contains("vethernet") || desc.Contains("loopback");

                    IPInterfaceProperties props = ni.GetIPProperties();
                    foreach (UnicastIPAddressInformation ua in props.UnicastAddresses)
                    {
                        if (ua.Address.AddressFamily != AddressFamily.InterNetwork || IPAddress.IsLoopback(ua.Address)) continue;
                        string ip = ua.Address.ToString();
                        if (ip.StartsWith("169.254.") || ip.StartsWith("127.")) continue;
                        if (isVirtual && !ip.StartsWith("100.")) continue;

                        if (ip.StartsWith("192.168.") && string.IsNullOrEmpty(lan192)) lan192 = ip;
                        else if (ip.StartsWith("10.") && string.IsNullOrEmpty(lan10)) lan10 = ip;
                        else if (IsPrivate172(ip) && string.IsNullOrEmpty(lan172)) lan172 = ip;
                        else if (ip.StartsWith("100.") && string.IsNullOrEmpty(tailscale100)) tailscale100 = ip;
                        else if (string.IsNullOrEmpty(anyOther)) anyOther = ip;
                    }
                }
            }
            catch { }
            if (!string.IsNullOrEmpty(lan192)) return lan192;
            if (!string.IsNullOrEmpty(lan10)) return lan10;
            if (!string.IsNullOrEmpty(lan172)) return lan172;
            if (!string.IsNullOrEmpty(tailscale100)) return tailscale100;
            if (!string.IsNullOrEmpty(anyOther)) return anyOther;

            // 3. Fallback DNS host entry IPv4 list
            try
            {
                IPHostEntry host = Dns.GetHostEntry(Dns.GetHostName());
                foreach (IPAddress ip in host.AddressList)
                {
                    if (ip.AddressFamily == AddressFamily.InterNetwork && !IPAddress.IsLoopback(ip))
                    {
                        string s = ip.ToString();
                        if (!s.StartsWith("169.254.") && !s.StartsWith("127.")) return s;
                    }
                }
            }
            catch { }
            return "";
        }

        private static bool IsPrivate172(string ip)
        {
            if (!ip.StartsWith("172.")) return false;
            string[] parts = ip.Split('.');
            int second;
            return parts.Length >= 2 && int.TryParse(parts[1], out second) && second >= 16 && second <= 31;
        }

        public static string BuildLocalBrowserBaseUrl(int port)
        {
            string h = "loc" + "alhost";
            return "http://" + h + ":" + port;
        }

        private void OpenDashboardAppWindow()
        {
            string url = BuildLocalBrowserBaseUrl(activePort);
            LaunchBrowserApp(url);
        }

        private void OpenOnlinePwaWindow()
        {
            LaunchBrowserApp(HOSTED_CFG_URL);
        }

        private void LaunchBrowserApp(string url)
        {
            string profileDir = Path.Combine(baseDir, "AppProfile");
            string[] candidates = new string[] {
                Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ProgramFilesX86), "Microsoft\\Edge\\Application\\msedge.exe"),
                Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ProgramFiles), "Microsoft\\Edge\\Application\\msedge.exe"),
                Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ProgramFiles), "Google\\Chrome\\Application\\chrome.exe"),
                Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "Google\\Chrome\\Application\\chrome.exe")
            };
            foreach (string exe in candidates)
            {
                if (File.Exists(exe))
                {
                    try
                    {
                        Process.Start(exe, "--app=" + url + " --user-data-dir=\"" + profileDir + "\"");
                        return;
                    }
                    catch { }
                }
            }
            try { Process.Start(url); } catch { }
        }

        private void ToggleOrStartTunnel()
        {
            if (tunnelProc != null && !tunnelProc.HasExited)
            {
                try { tunnelProc.Kill(); } catch { }
                tunnelProc = null;
                tunnelUrl = "";
                prefAutoTunnel = false;
                SavePrefs();
                btnTunnel.Text = "Aktifkan Link Beda Wi-Fi (Tunnel HTTPS)";
                lblTunnelStatus.Text = "Tunnel dimatikan. Scan QR memakai Wi-Fi LAN lokal.";
                UpdateUiFromState();
                return;
            }

            prefAutoTunnel = true;
            SavePrefs();
            btnTunnel.Enabled = false;
            lblTunnelStatus.Text = "Memeriksa cloudflared untuk link HTTPS lintas Wi-Fi...";
            Thread t = new Thread(delegate()
            {
                try
                {
                    string exePath = FindOrDownloadCloudflared();
                    if (string.IsNullOrEmpty(exePath))
                    {
                        SafeUi(delegate {
                            btnTunnel.Enabled = true;
                            lblTunnelStatus.Text = "Gagal mengunduh cloudflared. Pastikan koneksi internet aktif.";
                        });
                        return;
                    }
                    SafeUi(delegate { lblTunnelStatus.Text = "Membuat link HTTPS lintas jaringan..."; });
                    ProcessStartInfo psi = new ProcessStartInfo();
                    psi.FileName = exePath;
                    psi.Arguments = "tunnel --url http://127.0.0.1:" + activePort + " --no-autoupdate";
                    psi.UseShellExecute = false;
                    psi.RedirectStandardOutput = true;
                    psi.RedirectStandardError = true;
                    psi.CreateNoWindow = true;

                    Process p = new Process();
                    p.StartInfo = psi;
                    DataReceivedEventHandler handler = delegate(object s, DataReceivedEventArgs ev)
                    {
                        if (string.IsNullOrEmpty(ev.Data)) return;
                        Match m = Regex.Match(ev.Data, @"https://[a-zA-Z0-9\-]+\.trycloudflare\.com");
                        if (m.Success)
                        {
                            tunnelUrl = m.Value;
                            SafeUi(delegate {
                                btnTunnel.Enabled = true;
                                btnTunnel.Text = "Matikan Link Tunnel";
                                lblTunnelStatus.Text = "Tunnel Aktif! Scan QR di kanan dari HP untuk akses beda Wi-Fi/4G.";
                                UpdateUiFromState();
                            });
                        }
                    };
                    p.OutputDataReceived += handler;
                    p.ErrorDataReceived += handler;
                    p.Start();
                    p.BeginOutputReadLine();
                    p.BeginErrorReadLine();
                    tunnelProc = p;
                    SafeUi(delegate {
                        btnTunnel.Enabled = true;
                        btnTunnel.Text = "Matikan Link Tunnel";
                    });
                }
                catch (Exception ex)
                {
                    SafeUi(delegate {
                        btnTunnel.Enabled = true;
                        lblTunnelStatus.Text = "Error Tunnel: " + ex.Message;
                    });
                }
            });
            t.IsBackground = true;
            t.Start();
        }

        private string FindOrDownloadCloudflared()
        {
            string localExe = Path.Combine(baseDir, "cloudflared.exe");
            if (File.Exists(localExe)) return localExe;
            string pathEnv = Environment.GetEnvironmentVariable("PATH") ?? "";
            foreach (string dir in pathEnv.Split(';'))
            {
                try
                {
                    string cand = Path.Combine(dir.Trim(), "cloudflared.exe");
                    if (File.Exists(cand)) return cand;
                }
                catch { }
            }
            SafeUi(delegate { lblTunnelStatus.Text = "Mengunduh modul tunnel otomatis (1 kali saja)..."; });
            try
            {
                ServicePointManager.SecurityProtocol = (SecurityProtocolType)3072 | SecurityProtocolType.Tls;
                using (WebClient wc = new WebClient())
                {
                    wc.DownloadFile("https://github.com/cloudflare/cloudflared/releases/latest/download/cloudflared-windows-amd64.exe", localExe);
                }
                return File.Exists(localExe) ? localExe : null;
            }
            catch
            {
                return null;
            }
        }

        private void SafeUi(Action act)
        {
            try
            {
                if (!this.IsDisposed && this.IsHandleCreated) this.BeginInvoke((MethodInvoker)delegate { act(); });
            }
            catch { }
        }

        private Dictionary<string, object> FindHolidayForDateLocked(string dateKey)
        {
            ArrayList hols = state.ContainsKey("holidays") ? (state["holidays"] as ArrayList) : null;
            if (hols != null)
            {
                foreach (object item in hols)
                {
                    Dictionary<string, object> h = item as Dictionary<string, object>;
                    if (h != null && GetStr(h, "dateKey", "") == dateKey) return h;
                }
            }
            DateTime dt;
            if (DateTime.TryParseExact(dateKey, "yyyy-MM-dd", CultureInfo.InvariantCulture, DateTimeStyles.None, out dt))
            {
                Dictionary<string, object> cfg = state.ContainsKey("settings") ? (state["settings"] as Dictionary<string, object>) : null;
                bool friHol = GetBool(cfg, "fridayHoliday", false);
                bool satHol = GetBool(cfg, "saturdayHoliday", true);
                bool sunHol = GetBool(cfg, "sundayHoliday", true);
                if (dt.DayOfWeek == DayOfWeek.Friday && friHol)
                {
                    Dictionary<string, object> fh = new Dictionary<string, object>();
                    fh["dateKey"] = dateKey;
                    fh["title"] = "Libur Mingguan (Jumat)";
                    fh["category"] = "SEKOLAH";
                    return fh;
                }
                if (dt.DayOfWeek == DayOfWeek.Saturday && satHol)
                {
                    Dictionary<string, object> wh = new Dictionary<string, object>();
                    wh["dateKey"] = dateKey;
                    wh["title"] = "Libur Akhir Pekan (Sabtu)";
                    wh["category"] = "SEKOLAH";
                    return wh;
                }
                if (dt.DayOfWeek == DayOfWeek.Sunday && sunHol)
                {
                    Dictionary<string, object> wh = new Dictionary<string, object>();
                    wh["dateKey"] = dateKey;
                    wh["title"] = "Libur Akhir Pekan (Minggu)";
                    wh["category"] = "SEKOLAH";
                    return wh;
                }
            }
            return null;
        }

        private Dictionary<string, object> BuildStateForDateLocked(string reqDate)
        {
            string targetDate = string.IsNullOrEmpty(reqDate) ? GetStr(state, "dateKey", DateTime.Now.ToString("yyyy-MM-dd")) : reqDate;
            Dictionary<string, object> outState = new Dictionary<string, object>(state);
            ArrayList raw = state.ContainsKey("attendanceRaw") ? (state["attendanceRaw"] as ArrayList) : null;
            ArrayList srcStudents = state.ContainsKey("students") ? (state["students"] as ArrayList) : new ArrayList();
            string stateDate = GetStr(state, "dateKey", "");
            Dictionary<string, object> hol = FindHolidayForDateLocked(targetDate);
            if (hol == null && targetDate == stateDate && state.ContainsKey("holiday"))
            {
                hol = state["holiday"] as Dictionary<string, object>;
            }

            if ((raw == null || raw.Count == 0) && targetDate == stateDate)
            {
                ArrayList normStudents = new ArrayList();
                int hadir = 0, terlambat = 0, sakit = 0, izin = 0, alfa = 0;
                if (srcStudents != null)
                {
                    foreach (object o in srcStudents)
                    {
                        Dictionary<string, object> s = o as Dictionary<string, object>;
                        if (s == null) continue;
                        Dictionary<string, object> copy = new Dictionary<string, object>(s);
                        string st = GetStr(copy, "status", "");
                        if (string.IsNullOrEmpty(st) || st == "BELUM_ABSEN")
                        {
                            st = (hol != null) ? "LIBUR" : "ALFA";
                            copy["status"] = st;
                        }
                        if (st == "HADIR") hadir++;
                        else if (st == "TERLAMBAT") terlambat++;
                        else if (st == "SAKIT") sakit++;
                        else if (st == "IZIN") izin++;
                        else if (st == "ALFA") alfa++;
                        normStudents.Add(copy);
                    }
                }
                outState["dateKey"] = targetDate;
                outState["holiday"] = hol;
                outState["students"] = normStudents;
                outState["totalStudents"] = normStudents.Count;
                outState["hadir"] = hadir;
                outState["terlambat"] = terlambat;
                outState["sakit"] = sakit;
                outState["izin"] = izin;
                outState["alfa"] = alfa;
                return outState;
            }

            Dictionary<string, Dictionary<string, object>> recByStudent = new Dictionary<string, Dictionary<string, object>>();
            if (raw != null)
            {
                foreach (object rObj in raw)
                {
                    Dictionary<string, object> rec = rObj as Dictionary<string, object>;
                    if (rec == null) continue;
                    if (GetStr(rec, "dateKey", "") == targetDate)
                    {
                        string sid = GetStr(rec, "studentId", "");
                        if (!string.IsNullOrEmpty(sid)) recByStudent[sid] = rec;
                    }
                }
            }

            ArrayList computedStudents = new ArrayList();
            int cHadir = 0, cTelat = 0, cSakit = 0, cIzin = 0, cAlfa = 0;
            if (srcStudents != null)
            {
                foreach (object o in srcStudents)
                {
                    Dictionary<string, object> s = o as Dictionary<string, object>;
                    if (s == null) continue;
                    Dictionary<string, object> copy = new Dictionary<string, object>(s);
                    string sid = GetStr(copy, "id", "");
                    Dictionary<string, object> rec = null;
                    if (!string.IsNullOrEmpty(sid)) recByStudent.TryGetValue(sid, out rec);

                    string status = (rec != null) ? GetStr(rec, "status", "HADIR") : ((hol != null) ? "LIBUR" : "ALFA");
                    copy["status"] = status;
                    copy["scanMethod"] = (rec != null) ? GetStr(rec, "scanMethod", "-") : "-";
                    copy["checkInTime"] = (rec != null) ? GetStr(rec, "checkInTime", "") : "";
                    copy["lateMinutes"] = (rec != null) ? GetInt(rec, "lateMinutes") : 0;
                    copy["notes"] = (rec != null) ? GetStr(rec, "notes", "") : "";
                    copy["afterBreakCheckInTime"] = (rec != null) ? GetStr(rec, "afterBreakCheckInTime", "") : "";
                    copy["afterBreakStatus"] = (rec != null) ? GetStr(rec, "afterBreakStatus", "") : "";
                    copy["afterBreakLateMinutes"] = (rec != null) ? GetInt(rec, "afterBreakLateMinutes") : 0;
                    copy["afterBreakScanMethod"] = (rec != null) ? GetStr(rec, "afterBreakScanMethod", "") : "";

                    if (status == "HADIR") cHadir++;
                    else if (status == "TERLAMBAT") cTelat++;
                    else if (status == "SAKIT") cSakit++;
                    else if (status == "IZIN") cIzin++;
                    else if (status == "ALFA") cAlfa++;

                    computedStudents.Add(copy);
                }
            }

            outState["dateKey"] = targetDate;
            outState["holiday"] = hol;
            outState["students"] = computedStudents;
            outState["totalStudents"] = computedStudents.Count;
            outState["hadir"] = cHadir;
            outState["terlambat"] = cTelat;
            outState["sakit"] = cSakit;
            outState["izin"] = cIzin;
            outState["alfa"] = cAlfa;
            return outState;
        }

        private void UpdateUiFromState()
        {
            SafeUi(delegate {
                lock (stateLock)
                {
                    string reqDate = string.IsNullOrEmpty(selectedDateKey) ? DateTime.Now.ToString("yyyy-MM-dd") : selectedDateKey;
                    string school = GetStr(state, "schoolName", PRE_SCHOOL_NAME);
                    string syncAt = GetStr(state, "lastSyncAt", "Siap / Menunggu HP");

                    if (selectedRecapMode == "WEEKLY" || selectedRecapMode == "MONTHLY")
                    {
                        string mParam = selectedRecapMode == "WEEKLY" ? "weekly" : "monthly";
                        string mk = reqDate.Length >= 7 ? reqDate.Substring(0, 7) : DateTime.Today.ToString("yyyy-MM");
                        Dictionary<string, object> pSummary = ComputePeriodSummaryLocked(mParam, reqDate, mk, "");
                        int pTotal = GetInt(pSummary, "totalStudents");
                        int pHadir = GetInt(pSummary, "hadir");
                        int pTelat = GetInt(pSummary, "terlambat");
                        int pSI = GetInt(pSummary, "sakit") + GetInt(pSummary, "izin");
                        int pAlfa = GetInt(pSummary, "alfa");
                        int pEff = GetInt(pSummary, "effectiveDays");
                        string pLbl = GetStr(pSummary, "periodLabel", reqDate);
                        lblStats.Text = string.Format("Total: {0}  |  Hadir: {1}  |  Telat: {2}  |  S/I: {3}  |  Alfa: {4}", pTotal, pHadir, pTelat, pSI, pAlfa);
                        lblSync.Text = "Sync: " + syncAt + "  |  Rekap " + (mParam == "weekly" ? "Mingguan" : "Bulanan") + ": " + pLbl + " (" + pEff + " hr efektif)";
                    }
                    else
                    {
                        Dictionary<string, object> view = BuildStateForDateLocked(reqDate);
                        school = GetStr(view, "schoolName", PRE_SCHOOL_NAME);
                        int total = GetInt(view, "totalStudents");
                        int hadir = GetInt(view, "hadir");
                        int telat = GetInt(view, "terlambat");
                        int sakit = GetInt(view, "sakit") + GetInt(view, "izin");
                        int alfa = GetInt(view, "alfa");
                        syncAt = GetStr(view, "lastSyncAt", "Siap / Menunggu HP");
                        lblStats.Text = string.Format("Total: {0}  |  Hadir: {1}  |  Telat: {2}  |  Sakit/Izin: {3}  |  Alfa: {4}", total, hadir, telat, sakit, alfa);
                        lblSync.Text = "Sync terakhir: " + syncAt + "  •  Menampilkan Tanggal: " + GetStr(view, "dateKey", reqDate);
                    }

                    string ep = GetBestEndpointUrl();
                    lastKnownEndpoint = ep;

                    string pcHost = (Environment.MachineName ?? "PC").Trim();
                    this.Text = school + " - Server PC (" + pcHost + ")";
                    lblServerStatus.Text = !string.IsNullOrEmpty(ep)
                        ? "Server Aktif (" + pcHost + " • Port " + activePort + " • Auto-Start & QR Siap)"
                        : (!string.IsNullOrEmpty(SERVER_CODE)
                            ? "Server Siap (" + pcHost + " • Kode " + SERVER_CODE + " • QR Aktif)"
                            : "Server Aktif (" + pcHost + " • Port " + activePort + ")");
                    txtEndpoint.Text = !string.IsNullOrEmpty(ep)
                        ? ep
                        : (!string.IsNullOrEmpty(SERVER_CODE)
                            ? ("Kode Sekolah: " + SERVER_CODE + " (Hubungkan Wi-Fi PC untuk Endpoint LAN)")
                            : HOSTED_CFG_URL);

                    string payload = GetQrPayload();
                    if (payload != lastQrPayload || picQr.Image == null)
                    {
                        lastQrPayload = payload;
                        Image old = picQr.Image;
                        picQr.Image = QrEncoder.RenderBitmap(payload, 220);
                        if (old != null) old.Dispose();
                    }
                }
            });
        }

        private void StartServer()
        {
            int[] ports = new int[] { 8080, 8081, 8082, 8085, 8090, 8888, 9080 };
            foreach (int candPort in ports)
            {
                try
                {
                    TcpListener listener = new TcpListener(IPAddress.Any, candPort);
                    listener.Start();
                    tcpListener = listener;
                    activePort = candPort;
                    lanEnabled = true;
                    break;
                }
                catch { }
            }
            if (!lanEnabled)
            {
                try
                {
                    tcpListener = new TcpListener(IPAddress.Loopback, 8080);
                    tcpListener.Start();
                    activePort = 8080;
                    lanEnabled = false;
                }
                catch { }
            }

            serverThread = new Thread(delegate()
            {
                while (!shuttingDown && tcpListener != null)
                {
                    try
                    {
                        TcpClient client = tcpListener.AcceptTcpClient();
                        ThreadPool.QueueUserWorkItem(delegate { HandleTcpClient(client); });
                    }
                    catch
                    {
                        if (shuttingDown) break;
                        Thread.Sleep(250);
                    }
                }
            });
            serverThread.IsBackground = true;
            serverThread.Start();
        }

        private static bool CheckAuth(Dictionary<string, string> headers)
        {
            if (string.IsNullOrEmpty(API_KEY)) return true;
            string auth;
            if (!headers.TryGetValue("authorization", out auth)) auth = "";
            return auth == ("Bearer " + API_KEY) || auth == API_KEY;
        }

        private static int FindHeaderEnd(byte[] buf, int len)
        {
            for (int i = 0; i <= len - 4; i++)
            {
                if (buf[i] == 13 && buf[i + 1] == 10 && buf[i + 2] == 13 && buf[i + 3] == 10) return i;
            }
            return -1;
        }

        private void HandleTcpClient(TcpClient client)
        {
            NetworkStream stream = null;
            try
            {
                client.ReceiveTimeout = 10000;
                client.SendTimeout = 10000;
                stream = client.GetStream();

                byte[] buffer = new byte[8192];
                MemoryStream headerMem = new MemoryStream();
                int headerEnd = -1;
                while (headerEnd < 0 && headerMem.Length < 65536)
                {
                    int n = stream.Read(buffer, 0, buffer.Length);
                    if (n <= 0) return;
                    headerMem.Write(buffer, 0, n);
                    byte[] arr = headerMem.GetBuffer();
                    headerEnd = FindHeaderEnd(arr, (int)headerMem.Length);
                }
                if (headerEnd < 0) { SendHttp(stream, 400, "Bad Request", "text/plain; charset=utf-8", "Bad Request", null); return; }

                byte[] allHdr = headerMem.ToArray();
                string headerText = Encoding.ASCII.GetString(allHdr, 0, headerEnd);
                string[] lines = headerText.Split(new string[] { "\r\n" }, StringSplitOptions.None);
                if (lines.Length == 0) return;

                string[] reqParts = lines[0].Split(' ');
                if (reqParts.Length < 2) return;
                string method = reqParts[0].ToUpperInvariant();
                string rawTarget = reqParts[1];
                int qIdx = rawTarget.IndexOf('?');
                string path = qIdx >= 0 ? rawTarget.Substring(0, qIdx) : rawTarget;

                Dictionary<string, string> headers = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);
                for (int i = 1; i < lines.Length; i++)
                {
                    int col = lines[i].IndexOf(':');
                    if (col > 0)
                    {
                        string k = lines[i].Substring(0, col).Trim();
                        string v = lines[i].Substring(col + 1).Trim();
                        headers[k] = v;
                    }
                }

                int contentLength = 0;
                string clStr;
                if (headers.TryGetValue("content-length", out clStr))
                {
                    int.TryParse(clStr, NumberStyles.Integer, CultureInfo.InvariantCulture, out contentLength);
                }
                if (contentLength < 0) contentLength = 0;
                if (contentLength > 16 * 1024 * 1024) contentLength = 16 * 1024 * 1024;

                int bodyStart = headerEnd + 4;
                int alreadyRead = allHdr.Length - bodyStart;
                MemoryStream bodyMem = new MemoryStream();
                if (alreadyRead > 0)
                {
                    int take = Math.Min(alreadyRead, contentLength);
                    bodyMem.Write(allHdr, bodyStart, take);
                }
                while ((int)bodyMem.Length < contentLength)
                {
                    int remain = contentLength - (int)bodyMem.Length;
                    int n = stream.Read(buffer, 0, Math.Min(buffer.Length, remain));
                    if (n <= 0) break;
                    bodyMem.Write(buffer, 0, n);
                }
                string body = Encoding.UTF8.GetString(bodyMem.ToArray());

                if (method == "OPTIONS")
                {
                    SendHttp(stream, 204, "No Content", "text/plain; charset=utf-8", "", null);
                    return;
                }

                if (path == "/absenku-config.js")
                {
                    string cfgJs = File.Exists(configJsFile)
                        ? File.ReadAllText(configJsFile, Encoding.UTF8)
                        : DecodeB64(CONFIG_JS_B64);
                    SendHttp(stream, 200, "OK", "application/javascript; charset=utf-8", cfgJs, null);
                    return;
                }
                if (path == "/icon.svg")
                {
                    SendHttp(stream, 200, "OK", "image/svg+xml; charset=utf-8", ICON_SVG, null);
                    return;
                }
                if (path == "/sw.js")
                {
                    SendHttp(stream, 200, "OK", "application/javascript; charset=utf-8", SW_JS, null);
                    return;
                }
                if (path == "/manifest.webmanifest")
                {
                    Dictionary<string, object> man = new Dictionary<string, object>();
                    lock (stateLock) { man["name"] = "AbsenKu Server PC - " + GetStr(state, "schoolName", PRE_SCHOOL_NAME); }
                    man["short_name"] = "AbsenKu PC";
                    man["start_url"] = "/";
                    man["scope"] = "/";
                    man["display"] = "standalone";
                    man["background_color"] = "#f3f9f7";
                    man["theme_color"] = "#006d5b";
                    ArrayList icons = new ArrayList();
                    Dictionary<string, object> ic = new Dictionary<string, object>();
                    ic["src"] = "/icon.svg";
                    ic["sizes"] = "any";
                    ic["type"] = "image/svg+xml";
                    ic["purpose"] = "any maskable";
                    icons.Add(ic);
                    man["icons"] = icons;
                    SendHttp(stream, 200, "OK", "application/manifest+json; charset=utf-8", json.Serialize(man), null);
                    return;
                }

                if (path == "/api/pairing-info" && method == "GET")
                {
                    string ep = GetBestEndpointUrl();
                    string qr = GetQrPayload();
                    Dictionary<string, object> info = new Dictionary<string, object>();
                    info["ok"] = !string.IsNullOrEmpty(qr);
                    info["endpointUrl"] = ep;
                    info["qrPayload"] = qr;
                    info["serverCode"] = SERVER_CODE;
                    info["pcName"] = Environment.MachineName ?? "Server PC";
                    info["modeLabel"] = !string.IsNullOrEmpty(tunnelUrl)
                        ? "Link Tunnel Aktif (Bisa Beda Wi-Fi / 4G)"
                        : (!string.IsNullOrEmpty(ep)
                            ? "Endpoint LAN Wi-Fi Aktif (Siap Scan QR)"
                            : (!string.IsNullOrEmpty(SERVER_CODE) ? "QR Sekolah Terkonfigurasi (Siap Scan HP)" : "QR Link Dashboard Online"));
                    SendHttp(stream, 200, "OK", "application/json; charset=utf-8", json.Serialize(info), null);
                    return;
                }

                if (path == "/api/pairing-qr.svg" && method == "GET")
                {
                    string qr = GetQrPayload();
                    SendHttp(stream, 200, "OK", "image/svg+xml; charset=utf-8", QrEncoder.RenderSvg(qr), null);
                    return;
                }

                if (path == "/api/camera/frame.jpg" && method == "GET")
                {
                    byte[] jpg = null;
                    bool fresh = false;
                    long nowMs = DateTime.UtcNow.Ticks / TimeSpan.TicksPerMillisecond;
                    lock (camLock)
                    {
                        if (latestCamBytes != null && latestCamBytes.Length > 0 && (nowMs - latestCamAtMs) <= 25000)
                        {
                            jpg = latestCamBytes;
                            fresh = true;
                        }
                    }
                    if (!fresh || jpg == null)
                    {
                        WriteJson(stream, 404, false, "Belum ada frame kamera dari HP");
                        return;
                    }
                    SendBinaryHttp(stream, 200, "OK", "image/jpeg", jpg, null);
                    return;
                }

                if (path == "/api/usb-devices" && method == "GET")
                {
                    Dictionary<string, object> usbObj = ScanUsbDevicesPayload(true);
                    SendHttp(stream, 200, "OK", "application/json; charset=utf-8", json.Serialize(usbObj), null);
                    return;
                }

                if (path == "/api/camera/status" && method == "GET")
                {
                    Dictionary<string, object> camObj = BuildCameraStatusDict();
                    SendHttp(stream, 200, "OK", "application/json; charset=utf-8", json.Serialize(camObj), null);
                    return;
                }

                if (path == "/api/attendance" && method == "GET")
                {
                    if (!CheckAuth(headers)) { WriteJson(stream, 401, false, "API Key salah"); return; }
                    string reqDate = ExtractQueryParam(rawTarget, "date");
                    string payload;
                    Dictionary<string, object> camStatus = BuildCameraStatusDict();
                    lock (stateLock)
                    {
                        Dictionary<string, object> resp = BuildStateForDateLocked(reqDate);
                        resp["ok"] = true;
                        resp["cameraLive"] = camStatus;
                        payload = json.Serialize(resp);
                    }
                    SendHttp(stream, 200, "OK", "application/json; charset=utf-8", payload, null);
                    return;
                }

                if (path == "/api/attendance" && method == "POST")
                {
                    if (!CheckAuth(headers)) { WriteJson(stream, 401, false, "API Key salah"); return; }
                    Dictionary<string, object> data = json.Deserialize<Dictionary<string, object>>(string.IsNullOrEmpty(body) ? "{}" : body);
                    string ev = GetStr(data, "event", "");
                    if (ev == "camera_frame")
                    {
                        string b64 = GetStr(data, "frameBase64", "");
                        if (!string.IsNullOrEmpty(b64))
                        {
                            try
                            {
                                byte[] decoded = Convert.FromBase64String(b64);
                                long nowMs = DateTime.UtcNow.Ticks / TimeSpan.TicksPerMillisecond;
                                lock (camLock)
                                {
                                    latestCamBytes = decoded;
                                    latestCamAtMs = nowMs;
                                    latestCamFaceDetected = GetBool(data, "faceDetected", false);
                                    latestCamConfidence = GetInt(data, "faceConfidence");
                                    string stTxt = GetStr(data, "statusText", "Kamera HP aktif");
                                    latestCamStatusText = string.IsNullOrEmpty(stTxt) ? "Kamera HP aktif" : stTxt;
                                    latestCamBoxL = GetDouble(data, "boxLeft", -1.0);
                                    latestCamBoxT = GetDouble(data, "boxTop", -1.0);
                                    latestCamBoxR = GetDouble(data, "boxRight", -1.0);
                                    latestCamBoxB = GetDouble(data, "boxBottom", -1.0);
                                    string lmName = GetStr(data, "lastMatchName", "");
                                    if (!string.IsNullOrEmpty(lmName))
                                    {
                                        latestVerdictName = lmName;
                                        latestVerdictScore = GetInt(data, "lastMatchScore");
                                        if (data.ContainsKey("lastMatchPassed") && data["lastMatchPassed"] != null)
                                        {
                                            latestVerdictPassed = GetBool(data, "lastMatchPassed", false) ? "true" : "false";
                                        }
                                        latestVerdictMsg = GetStr(data, "lastMatchMessage", "");
                                        long lmTs = GetLong(data, "lastMatchAtMs", 0);
                                        latestVerdictAtMs = lmTs > 0 ? lmTs : nowMs;
                                    }
                                }
                            }
                            catch { }
                        }
                        WriteJson(stream, 200, true, "Frame diterima");
                        return;
                    }
                    lock (stateLock)
                    {
                        if (ev == "full_snapshot")
                        {
                            string[] keys = new string[] { "schoolName", "dateKey", "holiday", "totalStudents", "hadir", "terlambat", "sakit", "izin", "alfa", "settings", "classes", "students", "attendanceRaw", "holidays", "dailyRecaps", "monthlyRecaps" };
                            foreach (string k in keys)
                            {
                                if (data.ContainsKey(k)) state[k] = data[k];
                            }
                            if (data.ContainsKey("ackCommandIds") && data["ackCommandIds"] is ArrayList)
                            {
                                RemoveCommands((ArrayList)data["ackCommandIds"]);
                            }
                            state["lastSyncAt"] = DateTime.Now.ToString("HH:mm:ss");
                            SaveStateLocked();
                        }
                        else if (ev == "ack_commands")
                        {
                            if (data.ContainsKey("commandIds") && data["commandIds"] is ArrayList)
                            {
                                RemoveCommands((ArrayList)data["commandIds"]);
                            }
                            SaveStateLocked();
                        }
                        else if (ev == "attendance_scan")
                        {
                            state["lastSyncAt"] = DateTime.Now.ToString("HH:mm:ss");
                            string sid = GetStr(data, "studentId", "");
                            string dkScan = GetStr(data, "dateKey", DateTime.Now.ToString("yyyy-MM-dd"));
                            ArrayList list = state["students"] as ArrayList;
                            if (list != null)
                            {
                                foreach (object item in list)
                                {
                                    Dictionary<string, object> st = item as Dictionary<string, object>;
                                    if (st != null && GetStr(st, "id", "") == sid)
                                    {
                                        st["status"] = GetStr(data, "status", "HADIR");
                                        st["scanMethod"] = GetStr(data, "scanMethod", "RFID");
                                        st["checkInTime"] = GetStr(data, "checkInTime", "");
                                        st["lateMinutes"] = data.ContainsKey("lateMinutes") ? data["lateMinutes"] : 0;
                                        st["notes"] = GetStr(data, "notes", "");
                                        st["afterBreakCheckInTime"] = GetStr(data, "afterBreakCheckInTime", "");
                                        st["afterBreakStatus"] = GetStr(data, "afterBreakStatus", "");
                                        st["afterBreakLateMinutes"] = data.ContainsKey("afterBreakLateMinutes") ? data["afterBreakLateMinutes"] : 0;
                                        st["afterBreakScanMethod"] = GetStr(data, "afterBreakScanMethod", "");
                                    }
                                }
                            }
                            ArrayList raw = state.ContainsKey("attendanceRaw") ? (state["attendanceRaw"] as ArrayList) : null;
                            if (raw == null) { raw = new ArrayList(); state["attendanceRaw"] = raw; }
                            Dictionary<string, object> newRec = new Dictionary<string, object>();
                            newRec["id"] = dkScan + "_" + sid;
                            newRec["studentId"] = sid;
                            newRec["studentName"] = GetStr(data, "studentName", "");
                            newRec["nis"] = GetStr(data, "nis", "");
                            newRec["classId"] = GetStr(data, "classId", "");
                            newRec["className"] = GetStr(data, "className", "");
                            newRec["dateKey"] = dkScan;
                            newRec["status"] = GetStr(data, "status", "HADIR");
                            newRec["scanMethod"] = GetStr(data, "scanMethod", "RFID");
                            newRec["checkInTime"] = GetStr(data, "checkInTime", "");
                            newRec["lateMinutes"] = data.ContainsKey("lateMinutes") ? data["lateMinutes"] : 0;
                            newRec["notes"] = GetStr(data, "notes", "");
                            newRec["afterBreakCheckInTime"] = GetStr(data, "afterBreakCheckInTime", "");
                            newRec["afterBreakStatus"] = GetStr(data, "afterBreakStatus", "");
                            newRec["afterBreakLateMinutes"] = data.ContainsKey("afterBreakLateMinutes") ? data["afterBreakLateMinutes"] : 0;
                            newRec["afterBreakScanMethod"] = GetStr(data, "afterBreakScanMethod", "");
                            bool replaced = false;
                            for (int idx = 0; idx < raw.Count; idx++)
                            {
                                Dictionary<string, object> existingRec = raw[idx] as Dictionary<string, object>;
                                if (existingRec != null && GetStr(existingRec, "dateKey", "") == dkScan && GetStr(existingRec, "studentId", "") == sid)
                                {
                                    raw[idx] = newRec;
                                    replaced = true;
                                    break;
                                }
                            }
                            if (!replaced) raw.Insert(0, newRec);
                            SaveStateLocked();
                        }
                    }
                    UpdateUiFromState();
                    WriteJson(stream, 200, true, "Snapshot diterima Desktop Server PC");
                    return;
                }

                if (path == "/api/pc-command" && method == "POST")
                {
                    Dictionary<string, object> data = json.Deserialize<Dictionary<string, object>>(string.IsNullOrEmpty(body) ? "{}" : body);
                    string action = GetStr(data, "action", "").ToUpperInvariant();
                    if (string.IsNullOrEmpty(action)) { WriteJson(stream, 400, false, "Action kosong"); return; }
                    Dictionary<string, object> payloadObj = data.ContainsKey("payload") ? (data["payload"] as Dictionary<string, object>) : null;
                    if (payloadObj == null) payloadObj = new Dictionary<string, object>();
                    Dictionary<string, object> scanResp = null;
                    if (action == "SCAN")
                    {
                        lock (stateLock)
                        {
                            scanResp = ProcessPcScanCommandLocked(payloadObj);
                        }
                        UpdateUiFromState();
                        SendHttp(stream, 200, "OK", "application/json; charset=utf-8", json.Serialize(scanResp), null);
                        return;
                    }
                    Dictionary<string, object> cmd = new Dictionary<string, object>();
                    cmd["id"] = "cmd_" + DateTime.UtcNow.Ticks;
                    cmd["action"] = action;
                    cmd["payload"] = payloadObj;
                    cmd["createdAt"] = DateTime.UtcNow.ToString("o");
                    lock (stateLock)
                    {
                        ArrayList cmds = state["commands"] as ArrayList;
                        if (cmds == null) { cmds = new ArrayList(); state["commands"] = cmds; }
                        cmds.Add(cmd);
                        while (cmds.Count > 200) cmds.RemoveAt(0);
                        ApplyCommandOptimisticallyLocked(action, payloadObj);
                        SaveStateLocked();
                    }
                    UpdateUiFromState();
                    WriteJson(stream, 200, true, "Perintah masuk antrean & disinkronkan ke HP/Cloud");
                    return;
                }

                if (path == "/api/export.xls")
                {
                    string mode = (ExtractQueryParam(rawTarget, "mode") ?? "daily").ToLowerInvariant();
                    string reqDate = ExtractQueryParam(rawTarget, "date");
                    string reqMonth = ExtractQueryParam(rawTarget, "month");
                    string classFilter = ExtractQueryParam(rawTarget, "class");
                    string fileName = "Rekap_AbsenKu.xls";
                    string xml;
                    lock (stateLock)
                    {
                        if (mode == "weekly" || mode == "monthly")
                        {
                            xml = BuildPeriodExportExcelXmlLocked(mode, reqDate, reqMonth, classFilter, out fileName);
                        }
                        else
                        {
                            xml = BuildDailyExportExcelXmlLocked(reqDate, classFilter, out fileName);
                        }
                    }
                    Dictionary<string, string> hdr = new Dictionary<string, string>();
                    hdr["Content-Disposition"] = "attachment; filename=\"" + fileName + "\"";
                    SendHttp(stream, 200, "OK", "application/vnd.ms-excel; charset=utf-8", xml, hdr);
                    return;
                }

                if (path == "/api/export.csv")
                {
                    string mode = (ExtractQueryParam(rawTarget, "mode") ?? "daily").ToLowerInvariant();
                    string reqDate = ExtractQueryParam(rawTarget, "date");
                    string reqMonth = ExtractQueryParam(rawTarget, "month");
                    string classFilter = ExtractQueryParam(rawTarget, "class");
                    StringBuilder csv = new StringBuilder();
                    string fileName = "absenku_pc.csv";
                    lock (stateLock)
                    {
                        if (mode == "weekly" || mode == "monthly")
                        {
                            Dictionary<string, object> pSummary = ComputePeriodSummaryLocked(mode, reqDate, reqMonth, classFilter);
                            string pLabel = GetStr(pSummary, "periodLabel", "");
                            string fKey = GetStr(pSummary, "filePeriodKey", "periode");
                            int effDays = GetInt(pSummary, "effectiveDays");
                            ArrayList pRows = pSummary["rows"] as ArrayList;
                            csv.Append("\uFEFFPeriode,NIS,Nama Siswa,Kelas,Hadir,Terlambat,Total Telat (Menit),Sakit,Izin,Alfa,Hari Efektif,Kehadiran (%)\n");
                            if (pRows != null)
                            {
                                foreach (object o in pRows)
                                {
                                    Dictionary<string, object> r = o as Dictionary<string, object>;
                                    if (r == null) continue;
                                    csv.Append("\"").Append(pLabel.Replace("\"", "'")).Append("\",")
                                       .Append(GetStr(r, "nis", "")).Append(",")
                                       .Append("\"").Append(GetStr(r, "fullName", "").Replace("\"", "'")).Append("\",")
                                       .Append("\"").Append(GetStr(r, "className", "").Replace("\"", "'")).Append("\",")
                                       .Append(GetInt(r, "hadir")).Append(",")
                                       .Append(GetInt(r, "terlambat")).Append(",")
                                       .Append(GetInt(r, "lateMinutes")).Append(",")
                                       .Append(GetInt(r, "sakit")).Append(",")
                                       .Append(GetInt(r, "izin")).Append(",")
                                       .Append(GetInt(r, "alfa")).Append(",")
                                       .Append(effDays).Append(",")
                                       .Append(GetInt(r, "pct")).Append("%\n");
                                }
                            }
                            fileName = "Rekap_" + (mode == "weekly" ? "Mingguan" : "Bulanan") + "_AbsenKu_" + fKey + ".csv";
                        }
                        else
                        {
                            csv.Append("\uFEFFTanggal,NIS,Nama Siswa,Kelas,Status,Metode,Jam Masuk,Terlambat (Menit),Jam Istirahat,Status Istirahat\n");
                            Dictionary<string, object> view = BuildStateForDateLocked(reqDate);
                            string dk = GetStr(view, "dateKey", DateTime.Now.ToString("yyyy-MM-dd"));
                            ArrayList students = view["students"] as ArrayList;
                            if (students != null)
                            {
                                foreach (object obj in students)
                                {
                                    Dictionary<string, object> st = obj as Dictionary<string, object>;
                                    if (st == null) continue;
                                    string cName = GetStr(st, "className", "");
                                    if (!string.IsNullOrEmpty(classFilter) && cName != classFilter) continue;
                                    csv.Append(dk).Append(",")
                                       .Append(GetStr(st, "nis", "")).Append(",")
                                       .Append("\"").Append(GetStr(st, "fullName", "").Replace("\"", "'")).Append("\",")
                                       .Append("\"").Append(cName.Replace("\"", "'")).Append("\",")
                                       .Append(GetStr(st, "status", "")).Append(",")
                                       .Append(GetStr(st, "scanMethod", "-")).Append(",")
                                       .Append(GetStr(st, "checkInTime", "-")).Append(",")
                                       .Append(GetInt(st, "lateMinutes")).Append(",")
                                       .Append(GetStr(st, "afterBreakCheckInTime", "-")).Append(",")
                                       .Append(GetStr(st, "afterBreakStatus", "-")).Append("\n");
                                }
                            }
                            fileName = "Rekap_Harian_AbsenKu_" + dk + ".csv";
                        }
                    }
                    Dictionary<string, string> hdr = new Dictionary<string, string>();
                    hdr["Content-Disposition"] = "attachment; filename=\"" + fileName + "\"";
                    SendHttp(stream, 200, "OK", "text/csv; charset=utf-8", csv.ToString(), hdr);
                    return;
                }

                string html = File.Exists(dashboardFile)
                    ? File.ReadAllText(dashboardFile, Encoding.UTF8)
                    : "<html><body><h2>AbsenKu Server PC Aktif</h2><p>Gunakan aplikasi desktop untuk mengontrol.</p></body></html>";
                SendHttp(stream, 200, "OK", "text/html; charset=utf-8", html, null);
            }
            catch
            {
                try { if (stream != null) WriteJson(stream, 400, false, "Permintaan tidak valid"); } catch { }
            }
            finally
            {
                try { if (stream != null) stream.Close(); } catch { }
                try { client.Close(); } catch { }
            }
        }

        private void RemoveCommands(ArrayList ackIds)
        {
            HashSet<string> ack = new HashSet<string>();
            foreach (object o in ackIds)
            {
                if (o != null) ack.Add(o.ToString());
            }
            ArrayList cmds = state["commands"] as ArrayList;
            if (cmds == null) return;
            ArrayList kept = new ArrayList();
            foreach (object c in cmds)
            {
                Dictionary<string, object> d = c as Dictionary<string, object>;
                if (d == null || !ack.Contains(GetStr(d, "id", ""))) kept.Add(c);
            }
            state["commands"] = kept;
        }

        private void ApplyCommandOptimisticallyLocked(string action, Dictionary<string, object> p)
        {
            if (p == null) return;
            try
            {
                if (action == "ADD_STUDENT")
                {
                    string nis = GetStr(p, "nis", "").Trim();
                    string fullName = GetStr(p, "fullName", "").Trim();
                    string className = GetStr(p, "className", "").Trim();
                    if (string.IsNullOrEmpty(nis) || string.IsNullOrEmpty(fullName) || string.IsNullOrEmpty(className)) return;

                    ArrayList clsList = state.ContainsKey("classes") ? (state["classes"] as ArrayList) : null;
                    if (clsList == null) { clsList = new ArrayList(); state["classes"] = clsList; }
                    string classId = "";
                    string exactClassName = className;
                    foreach (object co in clsList)
                    {
                        Dictionary<string, object> cd = co as Dictionary<string, object>;
                        if (cd != null && string.Equals(GetStr(cd, "name", "").Trim(), className, StringComparison.OrdinalIgnoreCase))
                        {
                            classId = GetStr(cd, "id", "");
                            exactClassName = GetStr(cd, "name", className);
                            break;
                        }
                    }
                    if (string.IsNullOrEmpty(classId))
                    {
                        classId = "local_cls_" + DateTime.UtcNow.Ticks;
                        Dictionary<string, object> newCls = new Dictionary<string, object>();
                        newCls["id"] = classId;
                        newCls["name"] = exactClassName;
                        string teacher = GetStr(p, "homeroomTeacher", "").Trim();
                        newCls["homeroomTeacher"] = string.IsNullOrEmpty(teacher) ? "Wali Kelas" : teacher;
                        clsList.Add(newCls);
                    }

                    ArrayList stuList = state.ContainsKey("students") ? (state["students"] as ArrayList) : null;
                    if (stuList == null) { stuList = new ArrayList(); state["students"] = stuList; }
                    foreach (object so in stuList)
                    {
                        Dictionary<string, object> sd = so as Dictionary<string, object>;
                        if (sd != null && string.Equals(GetStr(sd, "nis", "").Trim(), nis, StringComparison.OrdinalIgnoreCase)) return;
                    }
                    Dictionary<string, object> stu = new Dictionary<string, object>();
                    stu["id"] = "local_stu_" + DateTime.UtcNow.Ticks;
                    stu["nis"] = nis;
                    stu["fullName"] = fullName;
                    stu["classId"] = classId;
                    stu["className"] = exactClassName;
                    stu["rfidUid"] = GetStr(p, "rfidUid", "").Trim().ToUpperInvariant();
                    stu["qrCode"] = "ABSENKU:" + nis;
                    stu["parentPhone"] = GetStr(p, "parentPhone", "").Trim();
                    string faceB64Add = GetStr(p, "facePhotoBase64", "").Trim();
                    stu["facePhotoBase64"] = faceB64Add;
                    stu["faceEnrolled"] = false;
                    stu["faceEnrolledAt"] = string.IsNullOrEmpty(faceB64Add) ? "" : "PENDING_ANDROID";
                    stu["status"] = "ALFA";
                    stu["scanMethod"] = "-";
                    stu["checkInTime"] = "";
                    stu["lateMinutes"] = 0;
                    stu["afterBreakCheckInTime"] = "";
                    stu["afterBreakStatus"] = "";
                    stu["afterBreakLateMinutes"] = 0;
                    stu["afterBreakScanMethod"] = "";
                    stuList.Add(stu);
                }
                else if (action == "UPDATE_STUDENT_FACE")
                {
                    string sidFace = GetStr(p, "studentId", "").Trim();
                    string b64Face = GetStr(p, "facePhotoBase64", "").Trim();
                    ArrayList stuList = state.ContainsKey("students") ? (state["students"] as ArrayList) : null;
                    if (!string.IsNullOrEmpty(sidFace) && stuList != null)
                    {
                        foreach (object so in stuList)
                        {
                            Dictionary<string, object> sd = so as Dictionary<string, object>;
                            if (sd != null && GetStr(sd, "id", "") == sidFace)
                            {
                                sd["facePhotoBase64"] = b64Face;
                                sd["faceEnrolled"] = false;
                                sd["faceEnrolledAt"] = string.IsNullOrEmpty(b64Face) ? "" : "PENDING_ANDROID";
                                break;
                            }
                        }
                    }
                }
                else if (action == "IMPORT_STUDENTS")
                {
                    ArrayList inRows = p.ContainsKey("rows") ? (p["rows"] as ArrayList) : null;
                    if (inRows == null || inRows.Count == 0) return;
                    bool autoRfid = GetBool(p, "autoGenerateRfid", true);
                    ArrayList clsList = state.ContainsKey("classes") ? (state["classes"] as ArrayList) : null;
                    if (clsList == null) { clsList = new ArrayList(); state["classes"] = clsList; }
                    ArrayList stuList = state.ContainsKey("students") ? (state["students"] as ArrayList) : null;
                    if (stuList == null) { stuList = new ArrayList(); state["students"] = stuList; }

                    Dictionary<string, Dictionary<string, object>> clsMap = new Dictionary<string, Dictionary<string, object>>(StringComparer.OrdinalIgnoreCase);
                    foreach (object co in clsList)
                    {
                        Dictionary<string, object> cd = co as Dictionary<string, object>;
                        string cn = cd != null ? GetStr(cd, "name", "").Trim() : "";
                        if (!string.IsNullOrEmpty(cn)) clsMap[cn] = cd;
                    }
                    HashSet<string> existingNis = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
                    HashSet<string> usedUids = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
                    foreach (object so in stuList)
                    {
                        Dictionary<string, object> sd = so as Dictionary<string, object>;
                        if (sd == null) continue;
                        string n = GetStr(sd, "nis", "").Trim();
                        if (!string.IsNullOrEmpty(n)) existingNis.Add(n);
                        string u = GetStr(sd, "rfidUid", "").Trim().ToUpperInvariant();
                        if (!string.IsNullOrEmpty(u)) usedUids.Add(u);
                    }
                    Random rng = new Random();
                    int idxTick = 0;
                    foreach (object ro in inRows)
                    {
                        Dictionary<string, object> rd = ro as Dictionary<string, object>;
                        if (rd == null) continue;
                        string nis = GetStr(rd, "nis", "").Trim();
                        string fullName = GetStr(rd, "fullName", "").Trim();
                        string className = GetStr(rd, "className", "").Trim();
                        if (string.IsNullOrEmpty(className)) className = "Umum";
                        if (string.IsNullOrEmpty(nis) || string.IsNullOrEmpty(fullName) || existingNis.Contains(nis)) continue;
                        existingNis.Add(nis);

                        Dictionary<string, object> clsObj = null;
                        if (!clsMap.TryGetValue(className, out clsObj))
                        {
                            clsObj = new Dictionary<string, object>();
                            clsObj["id"] = "local_cls_" + DateTime.UtcNow.Ticks + "_" + idxTick;
                            clsObj["name"] = className;
                            string tchr = GetStr(rd, "homeroomTeacher", "").Trim();
                            clsObj["homeroomTeacher"] = string.IsNullOrEmpty(tchr) ? ("Wali Kelas " + className) : tchr;
                            clsList.Add(clsObj);
                            clsMap[className] = clsObj;
                        }
                        string rfid = GetStr(rd, "rfidUid", "").Trim().ToUpperInvariant().Replace(":", "").Replace(" ", "");
                        if (string.IsNullOrEmpty(rfid) && autoRfid)
                        {
                            for (int t = 0; t < 40; t++)
                            {
                                string cand = "04" + rng.Next(0x100000, 0xFFFFFF).ToString("X6");
                                if (!usedUids.Contains(cand)) { rfid = cand; break; }
                            }
                        }
                        if (!string.IsNullOrEmpty(rfid)) usedUids.Add(rfid);

                        Dictionary<string, object> stu = new Dictionary<string, object>();
                        stu["id"] = "local_stu_" + DateTime.UtcNow.Ticks + "_" + idxTick;
                        stu["nis"] = nis;
                        stu["fullName"] = fullName;
                        stu["classId"] = GetStr(clsObj, "id", "");
                        stu["className"] = GetStr(clsObj, "name", className);
                        stu["rfidUid"] = rfid;
                        stu["qrCode"] = "ABSENKU:" + nis;
                        stu["parentPhone"] = GetStr(rd, "parentPhone", "").Trim();
                        stu["status"] = "ALFA";
                        stu["scanMethod"] = "-";
                        stu["checkInTime"] = "";
                        stu["lateMinutes"] = 0;
                        stu["afterBreakCheckInTime"] = "";
                        stu["afterBreakStatus"] = "";
                        stu["afterBreakLateMinutes"] = 0;
                        stu["afterBreakScanMethod"] = "";
                        stuList.Add(stu);
                        idxTick++;
                    }
                }
                else if (action == "SAVE_SETTINGS")
                {
                    Dictionary<string, object> cfg = state.ContainsKey("settings") ? (state["settings"] as Dictionary<string, object>) : null;
                    if (cfg == null) { cfg = new Dictionary<string, object>(); state["settings"] = cfg; }
                    foreach (KeyValuePair<string, object> kv in p) cfg[kv.Key] = kv.Value;
                    string sn = GetStr(cfg, "schoolName", "");
                    if (!string.IsNullOrEmpty(sn)) state["schoolName"] = sn;
                }
                else if (action == "ADD_HOLIDAY")
                {
                    string dkHol = GetStr(p, "dateKey", "");
                    string titleHol = GetStr(p, "title", "");
                    if (string.IsNullOrEmpty(dkHol) || string.IsNullOrEmpty(titleHol)) return;
                    ArrayList hList = state.ContainsKey("holidays") ? (state["holidays"] as ArrayList) : null;
                    if (hList == null) { hList = new ArrayList(); state["holidays"] = hList; }
                    Dictionary<string, object> h = new Dictionary<string, object>();
                    h["id"] = dkHol + "_" + DateTime.UtcNow.Ticks;
                    h["dateKey"] = dkHol;
                    h["title"] = titleHol;
                    h["category"] = GetStr(p, "category", "SEKOLAH");
                    hList.Add(h);
                }
                else if (action == "MANUAL_STATUS" || action == "SCAN")
                {
                    ArrayList stuList = state.ContainsKey("students") ? (state["students"] as ArrayList) : null;
                    if (stuList == null) return;
                    Dictionary<string, object> target = null;
                    if (action == "MANUAL_STATUS")
                    {
                        string sid = GetStr(p, "studentId", "");
                        foreach (object o in stuList)
                        {
                            Dictionary<string, object> sd = o as Dictionary<string, object>;
                            if (sd != null && GetStr(sd, "id", "") == sid) { target = sd; break; }
                        }
                    }
                    else
                    {
                        string qRaw = CleanScanCode(GetStr(p, "code", ""));
                        string q = qRaw.ToLowerInvariant();
                        string qRfid = q.Replace(":", "").Replace("-", "").Replace(" ", "");
                        foreach (object o in stuList)
                        {
                            Dictionary<string, object> sd = o as Dictionary<string, object>;
                            if (sd == null) continue;
                            string sRfid = GetStr(sd, "rfidUid", "").Trim().ToLowerInvariant().Replace(":", "").Replace("-", "").Replace(" ", "");
                            string sNis = GetStr(sd, "nis", "").Trim().ToLowerInvariant();
                            string sQr = GetStr(sd, "qrCode", "").Trim().ToLowerInvariant();
                            if ((sRfid.Length > 0 && sRfid == qRfid) || sQr == q || sNis == q || (sNis.Length > 0 && ("absenku:" + sNis) == q))
                            {
                                target = sd;
                                break;
                            }
                        }
                    }
                    if (target == null) return;
                    string sidFinal = GetStr(target, "id", "");
                    string dkTarget = action == "MANUAL_STATUS" ? GetStr(p, "dateKey", DateTime.Now.ToString("yyyy-MM-dd")) : DateTime.Now.ToString("yyyy-MM-dd");
                    string ses = GetStr(p, "session", "MORNING").ToUpperInvariant();
                    string methodStr = action == "MANUAL_STATUS" ? "MANUAL" : GetStr(p, "method", "RFID");
                    string nowTime = DateTime.Now.ToString("HH:mm:ss");
                    string statusVal = GetStr(p, "status", "HADIR");
                    int lateVal = GetInt(p, "lateMinutes");
                    if (action == "SCAN")
                    {
                        Dictionary<string, object> cfg = state.ContainsKey("settings") ? (state["settings"] as Dictionary<string, object>) : null;
                        int curMin = DateTime.Now.Hour * 60 + DateTime.Now.Minute;
                        int startMin = (ses == "AFTER_BREAK")
                            ? (((cfg != null && cfg.ContainsKey("breakReturnHour")) ? GetInt(cfg, "breakReturnHour") : 10) * 60 + ((cfg != null && cfg.ContainsKey("breakReturnMinute")) ? GetInt(cfg, "breakReturnMinute") : 15))
                            : (((cfg != null && cfg.ContainsKey("startHour")) ? GetInt(cfg, "startHour") : 7) * 60 + ((cfg != null && cfg.ContainsKey("startMinute")) ? GetInt(cfg, "startMinute") : 0));
                        int tol = (ses == "AFTER_BREAK")
                            ? ((cfg != null && cfg.ContainsKey("breakToleranceMinutes")) ? GetInt(cfg, "breakToleranceMinutes") : 10)
                            : ((cfg != null && cfg.ContainsKey("lateToleranceMinutes")) ? GetInt(cfg, "lateToleranceMinutes") : 15);
                        if (curMin > startMin + tol) { statusVal = "TERLAMBAT"; lateVal = Math.Max(1, curMin - startMin); }
                        else { statusVal = "HADIR"; lateVal = 0; }
                    }

                    ArrayList raw = state.ContainsKey("attendanceRaw") ? (state["attendanceRaw"] as ArrayList) : null;
                    if (raw == null) { raw = new ArrayList(); state["attendanceRaw"] = raw; }
                    Dictionary<string, object> existingRec = null;
                    foreach (object rObj in raw)
                    {
                        Dictionary<string, object> rd = rObj as Dictionary<string, object>;
                        if (rd != null && GetStr(rd, "dateKey", "") == dkTarget && GetStr(rd, "studentId", "") == sidFinal)
                        {
                            existingRec = rd;
                            break;
                        }
                    }
                    if (existingRec == null)
                    {
                        existingRec = new Dictionary<string, object>();
                        existingRec["id"] = dkTarget + "_" + sidFinal;
                        existingRec["studentId"] = sidFinal;
                        existingRec["studentName"] = GetStr(target, "fullName", "");
                        existingRec["nis"] = GetStr(target, "nis", "");
                        existingRec["classId"] = GetStr(target, "classId", "");
                        existingRec["className"] = GetStr(target, "className", "");
                        existingRec["dateKey"] = dkTarget;
                        existingRec["status"] = "HADIR";
                        existingRec["scanMethod"] = methodStr;
                        existingRec["checkInTime"] = nowTime;
                        existingRec["lateMinutes"] = 0;
                        existingRec["notes"] = "";
                        raw.Insert(0, existingRec);
                    }
                    if (ses == "AFTER_BREAK")
                    {
                        string abStatus = (statusVal == "TERLAMBAT") ? "TERLAMBAT" : "HADIR";
                        existingRec["afterBreakCheckInTime"] = nowTime;
                        existingRec["afterBreakStatus"] = abStatus;
                        existingRec["afterBreakLateMinutes"] = lateVal;
                        existingRec["afterBreakScanMethod"] = methodStr;
                    }
                    else
                    {
                        existingRec["status"] = statusVal;
                        existingRec["scanMethod"] = methodStr;
                        existingRec["checkInTime"] = (statusVal == "ALFA") ? "" : nowTime;
                        existingRec["lateMinutes"] = lateVal;
                    }
                }
                else if (action == "BULK_CLASS_STATUS")
                {
                    ArrayList bulkStuList = state.ContainsKey("students") ? (state["students"] as ArrayList) : null;
                    if (bulkStuList == null) return;
                    string clsTarget = GetStr(p, "className", GetStr(p, "classId", "ALL")).Trim();
                    bool isAllBulk = string.IsNullOrEmpty(clsTarget) || clsTarget.Equals("ALL", StringComparison.OrdinalIgnoreCase);
                    string dkBulk = GetStr(p, "dateKey", DateTime.Now.ToString("yyyy-MM-dd"));
                    string statusBulk = GetStr(p, "status", "HADIR").ToUpperInvariant();
                    string sesBulk = GetStr(p, "session", "MORNING").ToUpperInvariant();
                    if (statusBulk != "HADIR" && statusBulk != "TERLAMBAT") sesBulk = "MORNING";
                    string nowTimeBulk = DateTime.Now.ToString("HH:mm:ss");
                    ArrayList rawBulk = state.ContainsKey("attendanceRaw") ? (state["attendanceRaw"] as ArrayList) : null;
                    if (rawBulk == null) { rawBulk = new ArrayList(); state["attendanceRaw"] = rawBulk; }
                    foreach (object so in bulkStuList)
                    {
                        Dictionary<string, object> sd = so as Dictionary<string, object>;
                        if (sd == null) continue;
                        string cId = GetStr(sd, "classId", "");
                        string cName = GetStr(sd, "className", "");
                        if (!isAllBulk && !cId.Equals(clsTarget, StringComparison.OrdinalIgnoreCase) && !cName.Equals(clsTarget, StringComparison.OrdinalIgnoreCase)) continue;
                        string sidB = GetStr(sd, "id", "");
                        if (string.IsNullOrEmpty(sidB)) continue;
                        Dictionary<string, object> exRec = null;
                        foreach (object rObj in rawBulk)
                        {
                            Dictionary<string, object> rd = rObj as Dictionary<string, object>;
                            if (rd != null && GetStr(rd, "dateKey", "") == dkBulk && GetStr(rd, "studentId", "") == sidB) { exRec = rd; break; }
                        }
                        if (exRec == null)
                        {
                            exRec = new Dictionary<string, object>();
                            exRec["id"] = dkBulk + "_" + sidB;
                            exRec["studentId"] = sidB;
                            exRec["studentName"] = GetStr(sd, "fullName", "");
                            exRec["nis"] = GetStr(sd, "nis", "");
                            exRec["classId"] = cId;
                            exRec["className"] = cName;
                            exRec["dateKey"] = dkBulk;
                            exRec["status"] = "HADIR";
                            exRec["scanMethod"] = "MANUAL";
                            exRec["checkInTime"] = nowTimeBulk;
                            exRec["lateMinutes"] = 0;
                            exRec["notes"] = "Absen 1 kelas PC";
                            rawBulk.Insert(0, exRec);
                        }
                        if (sesBulk == "AFTER_BREAK")
                        {
                            exRec["afterBreakCheckInTime"] = nowTimeBulk;
                            exRec["afterBreakStatus"] = statusBulk;
                            exRec["afterBreakLateMinutes"] = 0;
                            exRec["afterBreakScanMethod"] = "MANUAL";
                        }
                        else
                        {
                            exRec["status"] = statusBulk;
                            exRec["scanMethod"] = "MANUAL";
                            exRec["checkInTime"] = (statusBulk == "ALFA") ? "" : nowTimeBulk;
                            exRec["lateMinutes"] = 0;
                        }
                    }
                }
                else if (action == "FORMAT_STUDENTS")
                {
                    state["students"] = new ArrayList();
                    state["totalStudents"] = 0;
                    if (GetBool(p, "clearAttendanceToo", true))
                    {
                        state["attendanceRaw"] = new ArrayList();
                        state["dailyRecaps"] = new ArrayList();
                        state["monthlyRecaps"] = new ArrayList();
                        state["hadir"] = 0;
                        state["terlambat"] = 0;
                        state["sakit"] = 0;
                        state["izin"] = 0;
                        state["alfa"] = 0;
                    }
                    if (GetBool(p, "clearClassesToo", false))
                    {
                        state["classes"] = new ArrayList();
                    }
                }
            }
            catch { }
        }

        private Dictionary<string, object> ProcessPcScanCommandLocked(Dictionary<string, object> p)
        {
            Dictionary<string, object> resp = new Dictionary<string, object>();
            string rawCode = CleanScanCode(GetStr(p, "code", ""));
            if (rawCode.Length == 0)
            {
                resp["ok"] = false;
                resp["message"] = "Kode QR / RFID kosong.";
                return resp;
            }
            string q = rawCode.ToLowerInvariant();
            string qRfid = q.Replace(":", "").Replace("-", "").Replace(" ", "");
            ArrayList stuList = state.ContainsKey("students") ? (state["students"] as ArrayList) : null;
            Dictionary<string, object> target = null;
            if (stuList != null)
            {
                foreach (object o in stuList)
                {
                    Dictionary<string, object> sd = o as Dictionary<string, object>;
                    if (sd == null) continue;
                    string sRfid = GetStr(sd, "rfidUid", "").Trim().ToLowerInvariant().Replace(":", "").Replace("-", "").Replace(" ", "");
                    string sNis = GetStr(sd, "nis", "").Trim().ToLowerInvariant();
                    string sQr = GetStr(sd, "qrCode", "").Trim().ToLowerInvariant();
                    if ((sRfid.Length > 0 && sRfid == qRfid) || sQr == q || sNis == q || (sNis.Length > 0 && ("absenku:" + sNis) == q))
                    {
                        target = sd;
                        break;
                    }
                }
            }
            if (target == null)
            {
                resp["ok"] = false;
                resp["notFound"] = true;
                resp["message"] = "Kartu / QR \"" + rawCode + "\" tidak terdaftar.";
                return resp;
            }
            string sidFinal = GetStr(target, "id", "");
            string stuName = GetStr(target, "fullName", "Siswa");
            string stuNis = GetStr(target, "nis", "");
            string stuClass = GetStr(target, "className", "");
            string dkTarget = DateTime.Now.ToString("yyyy-MM-dd");
            string ses = GetStr(p, "session", "MORNING").ToUpperInvariant();
            string methodStr = GetStr(p, "method", "QR").ToUpperInvariant();
            string nowTime = DateTime.Now.ToString("HH:mm:ss");

            ArrayList raw = state.ContainsKey("attendanceRaw") ? (state["attendanceRaw"] as ArrayList) : null;
            if (raw == null) { raw = new ArrayList(); state["attendanceRaw"] = raw; }
            Dictionary<string, object> existingRec = null;
            foreach (object rObj in raw)
            {
                Dictionary<string, object> rd = rObj as Dictionary<string, object>;
                if (rd != null && GetStr(rd, "dateKey", "") == dkTarget && GetStr(rd, "studentId", "") == sidFinal)
                {
                    existingRec = rd;
                    break;
                }
            }

            if (ses == "AFTER_BREAK")
            {
                string exAbTime = existingRec != null ? GetStr(existingRec, "afterBreakCheckInTime", "") : "";
                if (exAbTime.Length > 0)
                {
                    string exAbSt = GetStr(existingRec, "afterBreakStatus", "HADIR");
                    int exAbLate = GetInt(existingRec, "afterBreakLateMinutes");
                    resp["ok"] = true;
                    resp["alreadyCheckedIn"] = true;
                    resp["studentName"] = stuName;
                    resp["nis"] = stuNis;
                    resp["className"] = stuClass;
                    resp["status"] = exAbSt;
                    resp["checkInTime"] = exAbTime;
                    resp["lateMinutes"] = exAbLate;
                    resp["method"] = methodStr;
                    resp["message"] = "SUDAH ABSEN ISTIRAHAT: " + stuName + " (" + exAbSt + " pukul " + exAbTime + ")";
                    return resp;
                }
            }
            else if (existingRec != null)
            {
                string exSt = GetStr(existingRec, "status", "").ToUpperInvariant();
                if (exSt.Length > 0 && exSt != "ALFA")
                {
                    string exTime = GetStr(existingRec, "checkInTime", "");
                    int exLate = GetInt(existingRec, "lateMinutes");
                    resp["ok"] = true;
                    resp["alreadyCheckedIn"] = true;
                    resp["studentName"] = stuName;
                    resp["nis"] = stuNis;
                    resp["className"] = stuClass;
                    resp["status"] = exSt;
                    resp["checkInTime"] = exTime.Length > 0 ? exTime : "-";
                    resp["lateMinutes"] = exLate;
                    resp["method"] = methodStr;
                    resp["message"] = "SUDAH ABSEN: " + stuName + " (" + exSt + (exTime.Length > 0 ? (" pukul " + exTime) : "") + ")";
                    return resp;
                }
            }

            Dictionary<string, object> cfg = state.ContainsKey("settings") ? (state["settings"] as Dictionary<string, object>) : null;
            int curMin = DateTime.Now.Hour * 60 + DateTime.Now.Minute;
            int startMin = (ses == "AFTER_BREAK")
                ? (((cfg != null && cfg.ContainsKey("breakReturnHour")) ? GetInt(cfg, "breakReturnHour") : 10) * 60 + ((cfg != null && cfg.ContainsKey("breakReturnMinute")) ? GetInt(cfg, "breakReturnMinute") : 15))
                : (((cfg != null && cfg.ContainsKey("startHour")) ? GetInt(cfg, "startHour") : 7) * 60 + ((cfg != null && cfg.ContainsKey("startMinute")) ? GetInt(cfg, "startMinute") : 0));
            int tol = (ses == "AFTER_BREAK")
                ? ((cfg != null && cfg.ContainsKey("breakToleranceMinutes")) ? GetInt(cfg, "breakToleranceMinutes") : 10)
                : ((cfg != null && cfg.ContainsKey("lateToleranceMinutes")) ? GetInt(cfg, "lateToleranceMinutes") : 15);
            string statusVal = (curMin > startMin + tol) ? "TERLAMBAT" : "HADIR";
            int lateVal = (statusVal == "TERLAMBAT") ? Math.Max(1, curMin - startMin) : 0;

            if (existingRec == null)
            {
                existingRec = new Dictionary<string, object>();
                existingRec["id"] = dkTarget + "_" + sidFinal;
                existingRec["studentId"] = sidFinal;
                existingRec["studentName"] = stuName;
                existingRec["nis"] = stuNis;
                existingRec["classId"] = GetStr(target, "classId", "");
                existingRec["className"] = stuClass;
                existingRec["dateKey"] = dkTarget;
                existingRec["status"] = "HADIR";
                existingRec["scanMethod"] = methodStr;
                existingRec["checkInTime"] = nowTime;
                existingRec["lateMinutes"] = 0;
                existingRec["notes"] = "Scan via Desktop Server PC";
                raw.Insert(0, existingRec);
            }
            if (ses == "AFTER_BREAK")
            {
                existingRec["afterBreakCheckInTime"] = nowTime;
                existingRec["afterBreakStatus"] = statusVal;
                existingRec["afterBreakLateMinutes"] = lateVal;
                existingRec["afterBreakScanMethod"] = methodStr;
            }
            else
            {
                existingRec["status"] = statusVal;
                existingRec["scanMethod"] = methodStr;
                existingRec["checkInTime"] = nowTime;
                existingRec["lateMinutes"] = lateVal;
            }

            Dictionary<string, object> cmdPayload = new Dictionary<string, object>();
            foreach (KeyValuePair<string, object> kv in p) cmdPayload[kv.Key] = kv.Value;
            cmdPayload["code"] = rawCode;
            Dictionary<string, object> cmd = new Dictionary<string, object>();
            string cmdId = "cmd_" + DateTime.UtcNow.Ticks;
            cmd["id"] = cmdId;
            cmd["action"] = "SCAN";
            cmd["payload"] = cmdPayload;
            cmd["createdAt"] = DateTime.UtcNow.ToString("o");
            ArrayList cmds = state["commands"] as ArrayList;
            if (cmds == null) { cmds = new ArrayList(); state["commands"] = cmds; }
            cmds.Add(cmd);
            while (cmds.Count > 200) cmds.RemoveAt(0);
            SaveStateLocked();

            string statusDesc = (statusVal == "TERLAMBAT" && lateVal > 0) ? ("TERLAMBAT +" + lateVal + " mnt") : statusVal;
            resp["ok"] = true;
            resp["alreadyCheckedIn"] = false;
            resp["commandId"] = cmdId;
            resp["studentName"] = stuName;
            resp["nis"] = stuNis;
            resp["className"] = stuClass;
            resp["status"] = statusVal;
            resp["checkInTime"] = nowTime;
            resp["lateMinutes"] = lateVal;
            resp["method"] = methodStr;
            resp["message"] = "BERHASIL: " + stuName + " [" + methodStr + "] - " + statusDesc + " (Jam " + nowTime + ")";
            return resp;
        }

        private void WriteJson(NetworkStream stream, int status, bool ok, string message)
        {
            Dictionary<string, object> obj = new Dictionary<string, object>();
            obj["ok"] = ok;
            obj["message"] = message;
            string statusText = status == 200 ? "OK" : (status == 401 ? "Unauthorized" : "Bad Request");
            SendHttp(stream, status, statusText, "application/json; charset=utf-8", json.Serialize(obj), null);
        }

        private Dictionary<string, object> BuildCameraStatusDict()
        {
            Dictionary<string, object> obj = new Dictionary<string, object>();
            long nowMs = DateTime.UtcNow.Ticks / TimeSpan.TicksPerMillisecond;
            lock (camLock)
            {
                bool hasFresh = latestCamBytes != null && latestCamBytes.Length > 0 && (nowMs - latestCamAtMs) <= 25000;
                obj["hasFrame"] = hasFresh;
                obj["faceDetected"] = hasFresh && latestCamFaceDetected;
                obj["confidence"] = hasFresh ? latestCamConfidence : 0;
                obj["updatedAtMs"] = latestCamAtMs;
                obj["boxLeft"] = hasFresh ? latestCamBoxL : -1.0;
                obj["boxTop"] = hasFresh ? latestCamBoxT : -1.0;
                obj["boxRight"] = hasFresh ? latestCamBoxR : -1.0;
                obj["boxBottom"] = hasFresh ? latestCamBoxB : -1.0;
                obj["lastMatchName"] = latestVerdictName ?? "";
                obj["lastMatchScore"] = latestVerdictScore;
                if (latestVerdictPassed == "true") obj["lastMatchPassed"] = true;
                else if (latestVerdictPassed == "false") obj["lastMatchPassed"] = false;
                obj["lastMatchMessage"] = latestVerdictMsg ?? "";
                obj["lastMatchAtMs"] = latestVerdictAtMs;
                obj["statusText"] = hasFresh ? latestCamStatusText : "Buka menu Scan di HP / hubungkan kamera USB";
            }
            return obj;
        }

        private static void SendHttp(NetworkStream stream, int status, string statusText, string contentType, string content, Dictionary<string, string> extraHeaders)
        {
            byte[] bodyBytes = string.IsNullOrEmpty(content) ? new byte[0] : Encoding.UTF8.GetBytes(content);
            SendBinaryHttp(stream, status, statusText, contentType, bodyBytes, extraHeaders);
        }

        private static void SendBinaryHttp(NetworkStream stream, int status, string statusText, string contentType, byte[] bodyBytes, Dictionary<string, string> extraHeaders)
        {
            byte[] safeBytes = bodyBytes ?? new byte[0];
            StringBuilder sb = new StringBuilder();
            sb.Append("HTTP/1.1 ").Append(status).Append(" ").Append(statusText).Append("\r\n");
            sb.Append("Content-Type: ").Append(contentType).Append("\r\n");
            sb.Append("Content-Length: ").Append(safeBytes.Length).Append("\r\n");
            sb.Append("Access-Control-Allow-Origin: *\r\n");
            sb.Append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n");
            sb.Append("Access-Control-Allow-Headers: Content-Type, Authorization\r\n");
            sb.Append("Access-Control-Allow-Private-Network: true\r\n");
            sb.Append("Cache-Control: no-store\r\n");
            sb.Append("Connection: close\r\n");
            if (extraHeaders != null)
            {
                foreach (KeyValuePair<string, string> kv in extraHeaders)
                {
                    sb.Append(kv.Key).Append(": ").Append(kv.Value).Append("\r\n");
                }
            }
            sb.Append("\r\n");
            byte[] hdrBytes = Encoding.ASCII.GetBytes(sb.ToString());
            stream.Write(hdrBytes, 0, hdrBytes.Length);
            if (safeBytes.Length > 0) stream.Write(safeBytes, 0, safeBytes.Length);
            stream.Flush();
        }

        private static string ExtractQueryParam(string rawTarget, string key)
        {
            if (string.IsNullOrEmpty(rawTarget)) return "";
            int q = rawTarget.IndexOf('?');
            if (q < 0 || q + 1 >= rawTarget.Length) return "";
            string qs = rawTarget.Substring(q + 1);
            foreach (string part in qs.Split('&'))
            {
                int eq = part.IndexOf('=');
                if (eq > 0 && string.Equals(part.Substring(0, eq), key, StringComparison.OrdinalIgnoreCase))
                {
                    return Uri.UnescapeDataString(part.Substring(eq + 1).Replace('+', ' '));
                }
            }
            return "";
        }

        private static bool GetBool(Dictionary<string, object> d, string key, bool fallback)
        {
            if (d == null || !d.ContainsKey(key) || d[key] == null) return fallback;
            bool val;
            return bool.TryParse(d[key].ToString(), out val) ? val : fallback;
        }

        private static string GetStr(Dictionary<string, object> d, string key, string fallback)
        {
            if (d == null || !d.ContainsKey(key) || d[key] == null) return fallback;
            return d[key].ToString();
        }

        private static int GetInt(Dictionary<string, object> d, string key)
        {
            if (d == null || !d.ContainsKey(key) || d[key] == null) return 0;
            int val;
            return int.TryParse(d[key].ToString(), out val) ? val : 0;
        }

        private static long GetLong(Dictionary<string, object> d, string key, long fallback)
        {
            if (d == null || !d.ContainsKey(key) || d[key] == null) return fallback;
            long val;
            return long.TryParse(d[key].ToString(), out val) ? val : fallback;
        }

        private static double GetDouble(Dictionary<string, object> d, string key, double fallback)
        {
            if (d == null || !d.ContainsKey(key) || d[key] == null) return fallback;
            double val;
            return double.TryParse(d[key].ToString(), NumberStyles.Float, CultureInfo.InvariantCulture, out val) ? val : fallback;
        }

        private static string EscXml(string s)
        {
            return SecurityElement.Escape(s ?? "") ?? "";
        }

        private static string BuildExcelStylesXml()
        {
            return "<Styles>" +
                "<Style ss:ID=\"Default\" ss:Name=\"Normal\"><Alignment ss:Vertical=\"Center\"/><Font ss:FontName=\"Calibri\" ss:Size=\"10.5\" ss:Color=\"#0F172A\"/></Style>" +
                "<Style ss:ID=\"stBanner\"><Alignment ss:Horizontal=\"Left\" ss:Vertical=\"Center\"/><Font ss:FontName=\"Calibri\" ss:Size=\"14\" ss:Bold=\"1\" ss:Color=\"#FFFFFF\"/><Interior ss:Color=\"#004D40\" ss:Pattern=\"Solid\"/></Style>" +
                "<Style ss:ID=\"stSubBanner\"><Alignment ss:Horizontal=\"Left\" ss:Vertical=\"Center\"/><Font ss:FontName=\"Calibri\" ss:Size=\"10\" ss:Bold=\"1\" ss:Color=\"#004D40\"/><Interior ss:Color=\"#E6F0EC\" ss:Pattern=\"Solid\"/><Borders><Border ss:Position=\"Bottom\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#A7F3D0\"/></Borders></Style>" +
                "<Style ss:ID=\"stKpi\"><Alignment ss:Horizontal=\"Center\" ss:Vertical=\"Center\"/><Font ss:FontName=\"Calibri\" ss:Size=\"10\" ss:Bold=\"1\" ss:Color=\"#065F46\"/><Interior ss:Color=\"#F0FDF4\" ss:Pattern=\"Solid\"/><Borders><Border ss:Position=\"Bottom\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#CBD5E1\"/><Border ss:Position=\"Left\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#CBD5E1\"/><Border ss:Position=\"Right\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#CBD5E1\"/><Border ss:Position=\"Top\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#CBD5E1\"/></Borders></Style>" +
                "<Style ss:ID=\"stTh\"><Alignment ss:Horizontal=\"Center\" ss:Vertical=\"Center\" ss:WrapText=\"1\"/><Font ss:FontName=\"Calibri\" ss:Size=\"10.5\" ss:Bold=\"1\" ss:Color=\"#FFFFFF\"/><Interior ss:Color=\"#006D5B\" ss:Pattern=\"Solid\"/><Borders><Border ss:Position=\"Bottom\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#004D40\"/><Border ss:Position=\"Left\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#047857\"/><Border ss:Position=\"Right\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#047857\"/><Border ss:Position=\"Top\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#004D40\"/></Borders></Style>" +
                "<Style ss:ID=\"stThHol\"><Alignment ss:Horizontal=\"Center\" ss:Vertical=\"Center\" ss:WrapText=\"1\"/><Font ss:FontName=\"Calibri\" ss:Size=\"10\" ss:Bold=\"1\" ss:Color=\"#92400E\"/><Interior ss:Color=\"#FEF3C7\" ss:Pattern=\"Solid\"/><Borders><Border ss:Position=\"Bottom\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#F59E0B\"/><Border ss:Position=\"Left\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#FCD34D\"/><Border ss:Position=\"Right\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#FCD34D\"/><Border ss:Position=\"Top\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#F59E0B\"/></Borders></Style>" +
                "<Style ss:ID=\"stTd\"><Alignment ss:Horizontal=\"Left\" ss:Vertical=\"Center\" ss:WrapText=\"1\"/><Interior ss:Color=\"#FFFFFF\" ss:Pattern=\"Solid\"/><Borders><Border ss:Position=\"Bottom\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#E2E8F0\"/><Border ss:Position=\"Left\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#E2E8F0\"/><Border ss:Position=\"Right\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#E2E8F0\"/></Borders></Style>" +
                "<Style ss:ID=\"stTdAlt\"><Alignment ss:Horizontal=\"Left\" ss:Vertical=\"Center\" ss:WrapText=\"1\"/><Interior ss:Color=\"#F8FAFC\" ss:Pattern=\"Solid\"/><Borders><Border ss:Position=\"Bottom\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#E2E8F0\"/><Border ss:Position=\"Left\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#E2E8F0\"/><Border ss:Position=\"Right\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#E2E8F0\"/></Borders></Style>" +
                "<Style ss:ID=\"stNum\"><Alignment ss:Horizontal=\"Center\" ss:Vertical=\"Center\"/><Interior ss:Color=\"#FFFFFF\" ss:Pattern=\"Solid\"/><Borders><Border ss:Position=\"Bottom\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#E2E8F0\"/><Border ss:Position=\"Left\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#E2E8F0\"/><Border ss:Position=\"Right\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#E2E8F0\"/></Borders></Style>" +
                "<Style ss:ID=\"stNumAlt\"><Alignment ss:Horizontal=\"Center\" ss:Vertical=\"Center\"/><Interior ss:Color=\"#F8FAFC\" ss:Pattern=\"Solid\"/><Borders><Border ss:Position=\"Bottom\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#E2E8F0\"/><Border ss:Position=\"Left\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#E2E8F0\"/><Border ss:Position=\"Right\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#E2E8F0\"/></Borders></Style>" +
                "<Style ss:ID=\"stHADIR\"><Alignment ss:Horizontal=\"Center\" ss:Vertical=\"Center\"/><Font ss:FontName=\"Calibri\" ss:Size=\"10\" ss:Bold=\"1\" ss:Color=\"#166534\"/><Interior ss:Color=\"#DCFCE7\" ss:Pattern=\"Solid\"/><Borders><Border ss:Position=\"Bottom\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#BBF7D0\"/><Border ss:Position=\"Left\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#BBF7D0\"/><Border ss:Position=\"Right\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#BBF7D0\"/></Borders></Style>" +
                "<Style ss:ID=\"stTERLAMBAT\"><Alignment ss:Horizontal=\"Center\" ss:Vertical=\"Center\"/><Font ss:FontName=\"Calibri\" ss:Size=\"10\" ss:Bold=\"1\" ss:Color=\"#92400E\"/><Interior ss:Color=\"#FEF3C7\" ss:Pattern=\"Solid\"/><Borders><Border ss:Position=\"Bottom\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#FDE68A\"/><Border ss:Position=\"Left\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#FDE68A\"/><Border ss:Position=\"Right\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#FDE68A\"/></Borders></Style>" +
                "<Style ss:ID=\"stSAKIT\"><Alignment ss:Horizontal=\"Center\" ss:Vertical=\"Center\"/><Font ss:FontName=\"Calibri\" ss:Size=\"10\" ss:Bold=\"1\" ss:Color=\"#1D4ED8\"/><Interior ss:Color=\"#DBEAFE\" ss:Pattern=\"Solid\"/><Borders><Border ss:Position=\"Bottom\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#BFDBFE\"/><Border ss:Position=\"Left\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#BFDBFE\"/><Border ss:Position=\"Right\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#BFDBFE\"/></Borders></Style>" +
                "<Style ss:ID=\"stALFA\"><Alignment ss:Horizontal=\"Center\" ss:Vertical=\"Center\"/><Font ss:FontName=\"Calibri\" ss:Size=\"10\" ss:Bold=\"1\" ss:Color=\"#BE123C\"/><Interior ss:Color=\"#FFE4E6\" ss:Pattern=\"Solid\"/><Borders><Border ss:Position=\"Bottom\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#FECDD3\"/><Border ss:Position=\"Left\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#FECDD3\"/><Border ss:Position=\"Right\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#FECDD3\"/></Borders></Style>" +
                "<Style ss:ID=\"stLIBUR\"><Alignment ss:Horizontal=\"Center\" ss:Vertical=\"Center\"/><Font ss:FontName=\"Calibri\" ss:Size=\"10\" ss:Bold=\"1\" ss:Color=\"#475569\"/><Interior ss:Color=\"#F1F5F9\" ss:Pattern=\"Solid\"/><Borders><Border ss:Position=\"Bottom\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#E2E8F0\"/><Border ss:Position=\"Left\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#E2E8F0\"/><Border ss:Position=\"Right\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#E2E8F0\"/></Borders></Style>" +
                "<Style ss:ID=\"stFUTURE\"><Alignment ss:Horizontal=\"Center\" ss:Vertical=\"Center\"/><Font ss:FontName=\"Calibri\" ss:Size=\"10\" ss:Color=\"#94A3B8\"/><Interior ss:Color=\"#FFFFFF\" ss:Pattern=\"Solid\"/><Borders><Border ss:Position=\"Bottom\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#E2E8F0\"/><Border ss:Position=\"Left\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#E2E8F0\"/><Border ss:Position=\"Right\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#E2E8F0\"/></Borders></Style>" +
                "<Style ss:ID=\"stTotal\"><Alignment ss:Horizontal=\"Left\" ss:Vertical=\"Center\"/><Font ss:FontName=\"Calibri\" ss:Size=\"10.5\" ss:Bold=\"1\" ss:Color=\"#004D40\"/><Interior ss:Color=\"#E6F0EC\" ss:Pattern=\"Solid\"/><Borders><Border ss:Position=\"Top\" ss:LineStyle=\"Continuous\" ss:Weight=\"2\" ss:Color=\"#006D5B\"/><Border ss:Position=\"Bottom\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#006D5B\"/><Border ss:Position=\"Left\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#CBD5E1\"/><Border ss:Position=\"Right\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#CBD5E1\"/></Borders></Style>" +
                "<Style ss:ID=\"stTotalNum\"><Alignment ss:Horizontal=\"Center\" ss:Vertical=\"Center\"/><Font ss:FontName=\"Calibri\" ss:Size=\"10.5\" ss:Bold=\"1\" ss:Color=\"#004D40\"/><Interior ss:Color=\"#E6F0EC\" ss:Pattern=\"Solid\"/><Borders><Border ss:Position=\"Top\" ss:LineStyle=\"Continuous\" ss:Weight=\"2\" ss:Color=\"#006D5B\"/><Border ss:Position=\"Bottom\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#006D5B\"/><Border ss:Position=\"Left\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#CBD5E1\"/><Border ss:Position=\"Right\" ss:LineStyle=\"Continuous\" ss:Weight=\"1\" ss:Color=\"#CBD5E1\"/></Borders></Style>" +
            "</Styles>";
        }

        private static string XmlCell(string val, string styleId, string dataType, int mergeAcross)
        {
            StringBuilder sb = new StringBuilder();
            sb.Append("<Cell");
            if (!string.IsNullOrEmpty(styleId)) sb.Append(" ss:StyleID=\"").Append(styleId).Append("\"");
            if (mergeAcross > 0) sb.Append(" ss:MergeAcross=\"").Append(mergeAcross).Append("\"");
            sb.Append("><Data ss:Type=\"").Append(string.IsNullOrEmpty(dataType) ? "String" : dataType).Append("\">");
            sb.Append(EscXml(val));
            sb.Append("</Data></Cell>");
            return sb.ToString();
        }

        private static string StatusStyleId(string st)
        {
            if (st == "HADIR" || st == "H") return "stHADIR";
            if (st == "TERLAMBAT" || (!string.IsNullOrEmpty(st) && st[0] == 'T')) return "stTERLAMBAT";
            if (st == "SAKIT" || st == "IZIN" || st == "S" || st == "I") return "stSAKIT";
            if (st == "ALFA" || st == "A") return "stALFA";
            if (st == "LIBUR" || st == "L") return "stLIBUR";
            if (st == "-") return "stFUTURE";
            return "stTd";
        }

        private static string PctStyleId(int pct)
        {
            if (pct >= 85) return "stHADIR";
            if (pct >= 65) return "stTERLAMBAT";
            return "stALFA";
        }

        private static List<string> WeekDateKeys(string anchorDateKey)
        {
            DateTime dt;
            if (!DateTime.TryParseExact(anchorDateKey, "yyyy-MM-dd", CultureInfo.InvariantCulture, DateTimeStyles.None, out dt))
            {
                dt = DateTime.Today;
            }
            int dow = (int)dt.DayOfWeek;
            int diffToMon = (dow == 0) ? -6 : (1 - dow);
            DateTime mon = dt.AddDays(diffToMon);
            List<string> outKeys = new List<string>(7);
            for (int i = 0; i < 7; i++) outKeys.Add(mon.AddDays(i).ToString("yyyy-MM-dd"));
            return outKeys;
        }

        private static List<string> MonthDateKeys(string monthKey)
        {
            int y = DateTime.Today.Year;
            int m = DateTime.Today.Month;
            if (!string.IsNullOrEmpty(monthKey) && monthKey.Length >= 7)
            {
                string[] parts = monthKey.Split('-');
                int py;
                int pm;
                if (parts.Length >= 2 && int.TryParse(parts[0], out py) && int.TryParse(parts[1], out pm) && pm >= 1 && pm <= 12)
                {
                    y = py;
                    m = pm;
                }
            }
            int days = DateTime.DaysInMonth(y, m);
            List<string> outKeys = new List<string>(days);
            for (int d = 1; d <= days; d++)
            {
                outKeys.Add(string.Format(CultureInfo.InvariantCulture, "{0:0000}-{1:00}-{2:00}", y, m, d));
            }
            return outKeys;
        }

        private Dictionary<string, object> ComputePeriodSummaryLocked(string mode, string reqDate, string reqMonth, string classFilter)
        {
            string anchor = string.IsNullOrEmpty(reqDate) ? DateTime.Today.ToString("yyyy-MM-dd") : reqDate;
            string mk = !string.IsNullOrEmpty(reqMonth) ? reqMonth : (anchor.Length >= 7 ? anchor.Substring(0, 7) : DateTime.Today.ToString("yyyy-MM"));
            List<string> dateKeys = (mode == "weekly") ? WeekDateKeys(anchor) : MonthDateKeys(mk);
            string today = DateTime.Today.ToString("yyyy-MM-dd");

            HashSet<string> dateSet = new HashSet<string>(dateKeys);
            Dictionary<string, bool> holMap = new Dictionary<string, bool>();
            List<string> effectiveDates = new List<string>();
            HashSet<string> effectiveSet = new HashSet<string>();
            int holidayCount = 0;
            foreach (string dk in dateKeys)
            {
                bool isHol = FindHolidayForDateLocked(dk) != null;
                holMap[dk] = isHol;
                if (isHol) holidayCount++;
                if (string.CompareOrdinal(dk, today) <= 0 && !isHol)
                {
                    effectiveDates.Add(dk);
                    effectiveSet.Add(dk);
                }
            }

            Dictionary<string, Dictionary<string, object>> recMap = new Dictionary<string, Dictionary<string, object>>();
            ArrayList raw = state.ContainsKey("attendanceRaw") ? (state["attendanceRaw"] as ArrayList) : null;
            if (raw != null)
            {
                foreach (object rObj in raw)
                {
                    Dictionary<string, object> r = rObj as Dictionary<string, object>;
                    if (r == null) continue;
                    string dk = GetStr(r, "dateKey", "");
                    string sid = GetStr(r, "studentId", "");
                    if (!string.IsNullOrEmpty(sid) && dateSet.Contains(dk)) recMap[sid + "|" + dk] = r;
                }
            }

            ArrayList srcStudents = state.ContainsKey("students") ? (state["students"] as ArrayList) : new ArrayList();
            List<Dictionary<string, object>> filteredStudents = new List<Dictionary<string, object>>();
            if (srcStudents != null)
            {
                foreach (object o in srcStudents)
                {
                    Dictionary<string, object> s = o as Dictionary<string, object>;
                    if (s == null) continue;
                    if (!string.IsNullOrEmpty(classFilter) && GetStr(s, "className", "") != classFilter) continue;
                    filteredStudents.Add(s);
                }
            }
            filteredStudents.Sort(delegate(Dictionary<string, object> a, Dictionary<string, object> b) {
                int cmp = string.Compare(GetStr(a, "className", ""), GetStr(b, "className", ""), StringComparison.OrdinalIgnoreCase);
                if (cmp != 0) return cmp;
                return string.Compare(GetStr(a, "fullName", ""), GetStr(b, "fullName", ""), StringComparison.OrdinalIgnoreCase);
            });

            Dictionary<string, string> teacherMap = new Dictionary<string, string>();
            ArrayList clsList = state.ContainsKey("classes") ? (state["classes"] as ArrayList) : null;
            if (clsList != null)
            {
                foreach (object cObj in clsList)
                {
                    Dictionary<string, object> c = cObj as Dictionary<string, object>;
                    if (c == null) continue;
                    string cn = GetStr(c, "name", "");
                    if (!string.IsNullOrEmpty(cn)) teacherMap[cn] = GetStr(c, "homeroomTeacher", "-");
                }
            }

            ArrayList rows = new ArrayList();
            Dictionary<string, Dictionary<string, object>> byClass = new Dictionary<string, Dictionary<string, object>>();
            int sumH = 0, sumT = 0, sumS = 0, sumI = 0, sumA = 0, sumLate = 0, pctAcc = 0;

            foreach (Dictionary<string, object> stu in filteredStudents)
            {
                string sid = GetStr(stu, "id", "");
                int h = 0, t = 0, sk = 0, iz = 0, al = 0, lateMins = 0;
                foreach (string dk in effectiveDates)
                {
                    Dictionary<string, object> rec = null;
                    recMap.TryGetValue(sid + "|" + dk, out rec);
                    string st = (rec != null) ? GetStr(rec, "status", "HADIR") : "ALFA";
                    if (st == "HADIR") h++;
                    else if (st == "TERLAMBAT") { t++; lateMins += GetInt(rec, "lateMinutes"); }
                    else if (st == "SAKIT") sk++;
                    else if (st == "IZIN") iz++;
                    else al++;
                }
                foreach (string dk in dateKeys)
                {
                    if (effectiveSet.Contains(dk)) continue;
                    Dictionary<string, object> rec = null;
                    recMap.TryGetValue(sid + "|" + dk, out rec);
                    if (rec == null) continue;
                    string st = GetStr(rec, "status", "");
                    if (st == "HADIR") h++;
                    else if (st == "TERLAMBAT") { t++; lateMins += GetInt(rec, "lateMinutes"); }
                }
                int pct = effectiveDates.Count > 0 ? Math.Min(100, (int)Math.Round(((h + t) * 100.0) / effectiveDates.Count)) : 0;
                sumH += h; sumT += t; sumS += sk; sumI += iz; sumA += al; sumLate += lateMins; pctAcc += pct;

                Dictionary<string, object> row = new Dictionary<string, object>();
                row["id"] = sid;
                row["nis"] = GetStr(stu, "nis", "-");
                row["fullName"] = GetStr(stu, "fullName", "-");
                string cn = GetStr(stu, "className", "Tanpa Kelas");
                row["className"] = cn;
                row["hadir"] = h; row["terlambat"] = t; row["sakit"] = sk; row["izin"] = iz; row["alfa"] = al;
                row["lateMinutes"] = lateMins; row["pct"] = pct;
                rows.Add(row);

                Dictionary<string, object> cb;
                if (!byClass.TryGetValue(cn, out cb))
                {
                    cb = new Dictionary<string, object>();
                    cb["className"] = cn;
                    string tch;
                    cb["homeroomTeacher"] = teacherMap.TryGetValue(cn, out tch) ? tch : "-";
                    cb["studentCount"] = 0;
                    cb["hadir"] = 0; cb["terlambat"] = 0; cb["sakit"] = 0; cb["izin"] = 0; cb["alfa"] = 0;
                    cb["pctSum"] = 0;
                    byClass[cn] = cb;
                }
                cb["studentCount"] = GetInt(cb, "studentCount") + 1;
                cb["hadir"] = GetInt(cb, "hadir") + h;
                cb["terlambat"] = GetInt(cb, "terlambat") + t;
                cb["sakit"] = GetInt(cb, "sakit") + sk;
                cb["izin"] = GetInt(cb, "izin") + iz;
                cb["alfa"] = GetInt(cb, "alfa") + al;
                cb["pctSum"] = GetInt(cb, "pctSum") + pct;
            }

            List<string> classNames = new List<string>(byClass.Keys);
            classNames.Sort(StringComparer.OrdinalIgnoreCase);
            ArrayList classRows = new ArrayList();
            foreach (string cn in classNames)
            {
                Dictionary<string, object> cb = byClass[cn];
                int sc = GetInt(cb, "studentCount");
                cb["pct"] = sc > 0 ? (int)Math.Round((double)GetInt(cb, "pctSum") / sc) : 0;
                classRows.Add(cb);
            }

            string periodLabel = (mode == "weekly")
                ? (dateKeys[0] + " s/d " + dateKeys[dateKeys.Count - 1])
                : mk;
            string filePeriodKey = (mode == "weekly")
                ? (dateKeys[0] + "_sd_" + dateKeys[dateKeys.Count - 1])
                : mk;

            Dictionary<string, object> outObj = new Dictionary<string, object>();
            outObj["mode"] = mode;
            outObj["periodTypeLabel"] = (mode == "weekly") ? "Mingguan" : "Bulanan";
            outObj["periodLabel"] = periodLabel;
            outObj["filePeriodKey"] = filePeriodKey;
            outObj["dateKeys"] = dateKeys;
            outObj["holMap"] = holMap;
            outObj["recMap"] = recMap;
            outObj["today"] = today;
            outObj["effectiveDays"] = effectiveDates.Count;
            outObj["holidayCount"] = holidayCount;
            outObj["totalStudents"] = rows.Count;
            outObj["hadir"] = sumH;
            outObj["terlambat"] = sumT;
            outObj["sakit"] = sumS;
            outObj["izin"] = sumI;
            outObj["alfa"] = sumA;
            outObj["lateMinutes"] = sumLate;
            outObj["avgPct"] = rows.Count > 0 ? (int)Math.Round((double)pctAcc / rows.Count) : 0;
            outObj["rows"] = rows;
            outObj["classRows"] = classRows;
            return outObj;
        }

        private string BuildClassSummaryWorksheetXml(string titleText, string subtitleText, ArrayList classRows, bool includeEffDays, int effectiveDaysVal)
        {
            int[] widths = includeEffDays
                ? new int[] { 34, 110, 145, 76, 82, 68, 76, 66, 66, 66, 92 }
                : new int[] { 34, 110, 145, 82, 70, 80, 68, 68, 68, 92 };
            int maxMerge = widths.Length - 1;
            StringBuilder sb = new StringBuilder();
            sb.Append("<Worksheet ss:Name=\"Ringkasan Kelas\"><Table>");
            foreach (int w in widths) sb.Append("<Column ss:AutoFitWidth=\"0\" ss:Width=\"").Append(w).Append("\"/>");
            sb.Append("<Row ss:Height=\"28\">").Append(XmlCell(titleText, "stBanner", "String", maxMerge)).Append("</Row>");
            sb.Append("<Row ss:Height=\"20\">").Append(XmlCell(subtitleText, "stSubBanner", "String", maxMerge)).Append("</Row>");
            sb.Append("<Row ss:Height=\"8\"/>");
            sb.Append("<Row ss:Height=\"24\">")
              .Append(XmlCell("No", "stTh", "String", 0)).Append(XmlCell("Kelas", "stTh", "String", 0))
              .Append(XmlCell("Wali Kelas", "stTh", "String", 0)).Append(XmlCell("Total Siswa", "stTh", "String", 0));
            if (includeEffDays) sb.Append(XmlCell("Hari Efektif", "stTh", "String", 0));
            sb.Append(XmlCell("Hadir", "stTh", "String", 0)).Append(XmlCell("Terlambat", "stTh", "String", 0))
              .Append(XmlCell("Sakit", "stTh", "String", 0)).Append(XmlCell("Izin", "stTh", "String", 0))
              .Append(XmlCell("Alfa", "stTh", "String", 0)).Append(XmlCell("Kehadiran (%)", "stTh", "String", 0))
              .Append("</Row>");

            int tStu = 0, tH = 0, tT = 0, tS = 0, tI = 0, tA = 0, pctSum = 0;
            for (int idx = 0; idx < classRows.Count; idx++)
            {
                Dictionary<string, object> c = classRows[idx] as Dictionary<string, object>;
                if (c == null) continue;
                bool alt = (idx % 2 == 1);
                string tdS = alt ? "stTdAlt" : "stTd";
                string numS = alt ? "stNumAlt" : "stNum";
                int sc = GetInt(c, "studentCount");
                int h = GetInt(c, "hadir");
                int t = GetInt(c, "terlambat");
                int s = GetInt(c, "sakit");
                int iz = GetInt(c, "izin");
                int a = GetInt(c, "alfa");
                int pct = GetInt(c, "pct");
                tStu += sc; tH += h; tT += t; tS += s; tI += iz; tA += a; pctSum += pct;

                sb.Append("<Row ss:Height=\"20\">")
                  .Append(XmlCell((idx + 1).ToString(), numS, "Number", 0))
                  .Append(XmlCell(GetStr(c, "className", "-"), tdS, "String", 0))
                  .Append(XmlCell(GetStr(c, "homeroomTeacher", "-"), tdS, "String", 0))
                  .Append(XmlCell(sc.ToString(), numS, "Number", 0));
                if (includeEffDays) sb.Append(XmlCell(effectiveDaysVal.ToString(), numS, "Number", 0));
                sb.Append(XmlCell(h.ToString(), numS, "Number", 0))
                  .Append(XmlCell(t.ToString(), numS, "Number", 0))
                  .Append(XmlCell(s.ToString(), numS, "Number", 0))
                  .Append(XmlCell(iz.ToString(), numS, "Number", 0))
                  .Append(XmlCell(a.ToString(), numS, "Number", 0))
                  .Append(XmlCell(pct + "%", PctStyleId(pct), "String", 0))
                  .Append("</Row>");
            }
            int avgPct = classRows.Count > 0 ? (int)Math.Round((double)pctSum / classRows.Count) : 0;
            sb.Append("<Row ss:Height=\"22\">")
              .Append(XmlCell("", "stTotal", "String", 0)).Append(XmlCell("TOTAL / RATA-RATA", "stTotal", "String", 0))
              .Append(XmlCell(classRows.Count + " Kelas", "stTotal", "String", 0)).Append(XmlCell(tStu.ToString(), "stTotalNum", "Number", 0));
            if (includeEffDays) sb.Append(XmlCell(effectiveDaysVal.ToString(), "stTotalNum", "Number", 0));
            sb.Append(XmlCell(tH.ToString(), "stTotalNum", "Number", 0)).Append(XmlCell(tT.ToString(), "stTotalNum", "Number", 0))
              .Append(XmlCell(tS.ToString(), "stTotalNum", "Number", 0)).Append(XmlCell(tI.ToString(), "stTotalNum", "Number", 0))
              .Append(XmlCell(tA.ToString(), "stTotalNum", "Number", 0)).Append(XmlCell(avgPct + "%", "stTotalNum", "String", 0))
              .Append("</Row></Table></Worksheet>");
            return sb.ToString();
        }

        private string BuildDailyExportExcelXmlLocked(string reqDate, string classFilter, out string fileName)
        {
            Dictionary<string, object> view = BuildStateForDateLocked(reqDate);
            string dk = GetStr(view, "dateKey", DateTime.Now.ToString("yyyy-MM-dd"));
            string schoolName = GetStr(view, "schoolName", PRE_SCHOOL_NAME);
            Dictionary<string, object> hol = view.ContainsKey("holiday") ? (view["holiday"] as Dictionary<string, object>) : null;
            ArrayList allStudents = view["students"] as ArrayList;

            List<Dictionary<string, object>> list = new List<Dictionary<string, object>>();
            if (allStudents != null)
            {
                foreach (object o in allStudents)
                {
                    Dictionary<string, object> st = o as Dictionary<string, object>;
                    if (st == null) continue;
                    if (!string.IsNullOrEmpty(classFilter) && GetStr(st, "className", "") != classFilter) continue;
                    list.Add(st);
                }
            }
            list.Sort(delegate(Dictionary<string, object> a, Dictionary<string, object> b) {
                int cmp = string.Compare(GetStr(a, "className", ""), GetStr(b, "className", ""), StringComparison.OrdinalIgnoreCase);
                if (cmp != 0) return cmp;
                return string.Compare(GetStr(a, "fullName", ""), GetStr(b, "fullName", ""), StringComparison.OrdinalIgnoreCase);
            });

            Dictionary<string, string> teacherMap = new Dictionary<string, string>();
            ArrayList clsList = state.ContainsKey("classes") ? (state["classes"] as ArrayList) : null;
            if (clsList != null)
            {
                foreach (object cObj in clsList)
                {
                    Dictionary<string, object> c = cObj as Dictionary<string, object>;
                    if (c == null) continue;
                    string cn = GetStr(c, "name", "");
                    if (!string.IsNullOrEmpty(cn)) teacherMap[cn] = GetStr(c, "homeroomTeacher", "-");
                }
            }

            Dictionary<string, Dictionary<string, object>> byClass = new Dictionary<string, Dictionary<string, object>>();
            int hadir = 0, telat = 0, sakit = 0, izin = 0, alfa = 0, totalLate = 0;
            StringBuilder rows = new StringBuilder();
            for (int i = 0; i < list.Count; i++)
            {
                Dictionary<string, object> st = list[i];
                string status = GetStr(st, "status", "ALFA");
                int late = GetInt(st, "lateMinutes");
                if (status == "HADIR") hadir++;
                else if (status == "TERLAMBAT") { telat++; totalLate += late; }
                else if (status == "SAKIT") sakit++;
                else if (status == "IZIN") izin++;
                else if (status == "ALFA") alfa++;

                bool alt = (i % 2 == 1);
                string tdS = alt ? "stTdAlt" : "stTd";
                string numS = alt ? "stNumAlt" : "stNum";
                string cName = GetStr(st, "className", "Tanpa Kelas");

                string abStatus = GetStr(st, "afterBreakStatus", "");
                rows.Append("<Row ss:Height=\"20\">")
                    .Append(XmlCell((i + 1).ToString(), numS, "Number", 0))
                    .Append(XmlCell(dk, numS, "String", 0))
                    .Append(XmlCell(GetStr(st, "nis", "-"), numS, "String", 0))
                    .Append(XmlCell(GetStr(st, "fullName", "-"), tdS, "String", 0))
                    .Append(XmlCell(cName, tdS, "String", 0))
                    .Append(XmlCell(status, StatusStyleId(status), "String", 0))
                    .Append(XmlCell(GetStr(st, "scanMethod", "-"), numS, "String", 0))
                    .Append(XmlCell(GetStr(st, "checkInTime", "-"), numS, "String", 0))
                    .Append(XmlCell(late.ToString(), numS, "Number", 0))
                    .Append(XmlCell(GetStr(st, "afterBreakCheckInTime", "-"), numS, "String", 0))
                    .Append(XmlCell(string.IsNullOrEmpty(abStatus) ? "-" : abStatus, string.IsNullOrEmpty(abStatus) ? numS : StatusStyleId(abStatus), "String", 0))
                    .Append(XmlCell(GetStr(st, "notes", ""), tdS, "String", 0))
                    .Append("</Row>");

                Dictionary<string, object> cb;
                if (!byClass.TryGetValue(cName, out cb))
                {
                    cb = new Dictionary<string, object>();
                    cb["className"] = cName;
                    string tch;
                    cb["homeroomTeacher"] = teacherMap.TryGetValue(cName, out tch) ? tch : "-";
                    cb["studentCount"] = 0; cb["hadir"] = 0; cb["terlambat"] = 0; cb["sakit"] = 0; cb["izin"] = 0; cb["alfa"] = 0;
                    byClass[cName] = cb;
                }
                cb["studentCount"] = GetInt(cb, "studentCount") + 1;
                if (status == "HADIR") cb["hadir"] = GetInt(cb, "hadir") + 1;
                else if (status == "TERLAMBAT") cb["terlambat"] = GetInt(cb, "terlambat") + 1;
                else if (status == "SAKIT") cb["sakit"] = GetInt(cb, "sakit") + 1;
                else if (status == "IZIN") cb["izin"] = GetInt(cb, "izin") + 1;
                else if (status == "ALFA") cb["alfa"] = GetInt(cb, "alfa") + 1;
            }

            List<string> classNames = new List<string>(byClass.Keys);
            classNames.Sort(StringComparer.OrdinalIgnoreCase);
            ArrayList classRows = new ArrayList();
            foreach (string cn in classNames)
            {
                Dictionary<string, object> cb = byClass[cn];
                int sc = GetInt(cb, "studentCount");
                int okCnt = GetInt(cb, "hadir") + GetInt(cb, "terlambat");
                cb["pct"] = sc > 0 ? (int)Math.Round((okCnt * 100.0) / sc) : 0;
                classRows.Add(cb);
            }

            int rate = list.Count > 0 ? (int)Math.Round(((hadir + telat) * 100.0) / list.Count) : 0;
            int[] widths = new int[] { 34, 86, 86, 175, 96, 102, 78, 76, 98, 84, 96, 165 };
            StringBuilder s1 = new StringBuilder();
            s1.Append("<Worksheet ss:Name=\"Rekap Harian\"><Table>");
            foreach (int w in widths) s1.Append("<Column ss:AutoFitWidth=\"0\" ss:Width=\"").Append(w).Append("\"/>");
            s1.Append("<Row ss:Height=\"28\">").Append(XmlCell("REKAP ABSENSI HARIAN SISWA — " + schoolName.ToUpperInvariant(), "stBanner", "String", 11)).Append("</Row>");
            s1.Append("<Row ss:Height=\"20\">").Append(XmlCell("Tanggal: " + dk + (hol != null ? ("  |  LIBUR (" + GetStr(hol, "title", "Libur Sekolah") + ")") : ""), "stSubBanner", "String", 11)).Append("</Row>");
            s1.Append("<Row ss:Height=\"21\">")
              .Append(XmlCell("Total Siswa: " + list.Count, "stKpi", "String", 1))
              .Append(XmlCell("Hadir: " + hadir, "stKpi", "String", 1))
              .Append(XmlCell("Terlambat: " + telat, "stKpi", "String", 1))
              .Append(XmlCell("Sakit/Izin: " + (sakit + izin), "stKpi", "String", 1))
              .Append(XmlCell(hol != null ? "Status: LIBUR" : ("Alfa: " + alfa + " | Hadir: " + rate + "%"), "stKpi", "String", 3))
              .Append("</Row><Row ss:Height=\"8\"/>");
            s1.Append("<Row ss:Height=\"24\">")
              .Append(XmlCell("No", "stTh", "String", 0)).Append(XmlCell("Tanggal", "stTh", "String", 0))
              .Append(XmlCell("NIS", "stTh", "String", 0)).Append(XmlCell("Nama Siswa", "stTh", "String", 0))
              .Append(XmlCell("Kelas", "stTh", "String", 0)).Append(XmlCell("Status Kehadiran", "stTh", "String", 0))
              .Append(XmlCell("Metode", "stTh", "String", 0)).Append(XmlCell("Jam Masuk", "stTh", "String", 0))
              .Append(XmlCell("Terlambat (Mnt)", "stTh", "String", 0))
              .Append(XmlCell("Jam Istirahat", "stTh", "String", 0)).Append(XmlCell("Status Istirahat", "stTh", "String", 0))
              .Append(XmlCell("Catatan", "stTh", "String", 0))
              .Append("</Row>");
            s1.Append(rows.ToString());
            s1.Append("<Row ss:Height=\"22\">")
              .Append(XmlCell("", "stTotal", "String", 0)).Append(XmlCell("TOTAL", "stTotal", "String", 0))
              .Append(XmlCell(list.Count + " Siswa", "stTotalNum", "String", 0))
              .Append(XmlCell("Hadir: " + hadir + " | Telat: " + telat + " | Sakit: " + sakit + " | Izin: " + izin + " | Alfa: " + alfa, "stTotal", "String", 3))
              .Append(XmlCell(rate + "%", "stTotalNum", "String", 0))
              .Append(XmlCell(totalLate.ToString(), "stTotalNum", "Number", 0))
              .Append(XmlCell("", "stTotal", "String", 2))
              .Append("</Row></Table></Worksheet>");

            string s2 = BuildClassSummaryWorksheetXml("RINGKASAN KEHADIRAN PER KELAS — " + schoolName.ToUpperInvariant(), "Tanggal: " + dk, classRows, false, 0);
            fileName = "Rekap_Harian_AbsenKu_" + dk + ".xls";
            return "<?xml version=\"1.0\" encoding=\"UTF-8\"?><?mso-application progid=\"Excel.Sheet\"?><Workbook xmlns=\"urn:schemas-microsoft-com:office:spreadsheet\" xmlns:ss=\"urn:schemas-microsoft-com:office:spreadsheet\">" + BuildExcelStylesXml() + s1.ToString() + s2 + "</Workbook>";
        }

        private string BuildPeriodExportExcelXmlLocked(string mode, string reqDate, string reqMonth, string classFilter, out string fileName)
        {
            string schoolName = GetStr(state, "schoolName", PRE_SCHOOL_NAME);
            Dictionary<string, object> p = ComputePeriodSummaryLocked(mode, reqDate, reqMonth, classFilter);
            string pType = GetStr(p, "periodTypeLabel", "Mingguan");
            string pLabel = GetStr(p, "periodLabel", "");
            string fKey = GetStr(p, "filePeriodKey", "periode");
            int effDays = GetInt(p, "effectiveDays");
            int holCount = GetInt(p, "holidayCount");
            int tStudents = GetInt(p, "totalStudents");
            int tH = GetInt(p, "hadir");
            int tT = GetInt(p, "terlambat");
            int tS = GetInt(p, "sakit");
            int tI = GetInt(p, "izin");
            int tA = GetInt(p, "alfa");
            int tLate = GetInt(p, "lateMinutes");
            int avgPct = GetInt(p, "avgPct");
            string today = GetStr(p, "today", DateTime.Today.ToString("yyyy-MM-dd"));

            List<string> dateKeys = p["dateKeys"] as List<string>;
            Dictionary<string, bool> holMap = p["holMap"] as Dictionary<string, bool>;
            Dictionary<string, Dictionary<string, object>> recMap = p["recMap"] as Dictionary<string, Dictionary<string, object>>;
            ArrayList rows = p["rows"] as ArrayList;
            ArrayList classRows = p["classRows"] as ArrayList;

            int[] widths = new int[] { 34, 130, 86, 175, 96, 62, 74, 96, 60, 60, 60, 78, 92 };
            StringBuilder s1 = new StringBuilder();
            s1.Append("<Worksheet ss:Name=\"Rekap ").Append(pType).Append("\"><Table>");
            foreach (int w in widths) s1.Append("<Column ss:AutoFitWidth=\"0\" ss:Width=\"").Append(w).Append("\"/>");
            s1.Append("<Row ss:Height=\"28\">").Append(XmlCell("REKAP ABSENSI " + pType.ToUpperInvariant() + " SISWA — " + schoolName.ToUpperInvariant(), "stBanner", "String", 12)).Append("</Row>");
            s1.Append("<Row ss:Height=\"20\">").Append(XmlCell("Periode: " + pLabel + "  |  Hari Efektif: " + effDays + " hari  |  Hari Libur: " + holCount + " hari", "stSubBanner", "String", 12)).Append("</Row>");
            s1.Append("<Row ss:Height=\"21\">")
              .Append(XmlCell("Siswa: " + tStudents, "stKpi", "String", 1))
              .Append(XmlCell("Hadir: " + tH, "stKpi", "String", 1))
              .Append(XmlCell("Terlambat: " + tT + " (" + tLate + " mnt)", "stKpi", "String", 2))
              .Append(XmlCell("Sakit: " + tS + " | Izin: " + tI, "stKpi", "String", 2))
              .Append(XmlCell("Alfa: " + tA, "stKpi", "String", 1))
              .Append(XmlCell("Rata-Rata: " + avgPct + "%", "stKpi", "String", 1))
              .Append("</Row><Row ss:Height=\"8\"/>");
            s1.Append("<Row ss:Height=\"24\">")
              .Append(XmlCell("No", "stTh", "String", 0)).Append(XmlCell("Periode", "stTh", "String", 0))
              .Append(XmlCell("NIS", "stTh", "String", 0)).Append(XmlCell("Nama Siswa", "stTh", "String", 0))
              .Append(XmlCell("Kelas", "stTh", "String", 0)).Append(XmlCell("Hadir", "stTh", "String", 0))
              .Append(XmlCell("Terlambat", "stTh", "String", 0)).Append(XmlCell("Total Telat (Mnt)", "stTh", "String", 0))
              .Append(XmlCell("Sakit", "stTh", "String", 0)).Append(XmlCell("Izin", "stTh", "String", 0))
              .Append(XmlCell("Alfa", "stTh", "String", 0)).Append(XmlCell("Hari Efektif", "stTh", "String", 0))
              .Append(XmlCell("Kehadiran (%)", "stTh", "String", 0)).Append("</Row>");

            for (int i = 0; i < rows.Count; i++)
            {
                Dictionary<string, object> r = rows[i] as Dictionary<string, object>;
                if (r == null) continue;
                bool alt = (i % 2 == 1);
                string tdS = alt ? "stTdAlt" : "stTd";
                string numS = alt ? "stNumAlt" : "stNum";
                int pct = GetInt(r, "pct");
                s1.Append("<Row ss:Height=\"20\">")
                  .Append(XmlCell((i + 1).ToString(), numS, "Number", 0))
                  .Append(XmlCell(pLabel, tdS, "String", 0))
                  .Append(XmlCell(GetStr(r, "nis", "-"), numS, "String", 0))
                  .Append(XmlCell(GetStr(r, "fullName", "-"), tdS, "String", 0))
                  .Append(XmlCell(GetStr(r, "className", "-"), tdS, "String", 0))
                  .Append(XmlCell(GetInt(r, "hadir").ToString(), numS, "Number", 0))
                  .Append(XmlCell(GetInt(r, "terlambat").ToString(), numS, "Number", 0))
                  .Append(XmlCell(GetInt(r, "lateMinutes").ToString(), numS, "Number", 0))
                  .Append(XmlCell(GetInt(r, "sakit").ToString(), numS, "Number", 0))
                  .Append(XmlCell(GetInt(r, "izin").ToString(), numS, "Number", 0))
                  .Append(XmlCell(GetInt(r, "alfa").ToString(), numS, "Number", 0))
                  .Append(XmlCell(effDays.ToString(), numS, "Number", 0))
                  .Append(XmlCell(pct + "%", PctStyleId(pct), "String", 0))
                  .Append("</Row>");
            }
            s1.Append("<Row ss:Height=\"22\">")
              .Append(XmlCell("", "stTotal", "String", 0)).Append(XmlCell("TOTAL / RATA-RATA", "stTotal", "String", 3))
              .Append(XmlCell(tStudents + " Siswa", "stTotalNum", "String", 0))
              .Append(XmlCell(tH.ToString(), "stTotalNum", "Number", 0)).Append(XmlCell(tT.ToString(), "stTotalNum", "Number", 0))
              .Append(XmlCell(tLate.ToString(), "stTotalNum", "Number", 0)).Append(XmlCell(tS.ToString(), "stTotalNum", "Number", 0))
              .Append(XmlCell(tI.ToString(), "stTotalNum", "Number", 0)).Append(XmlCell(tA.ToString(), "stTotalNum", "Number", 0))
              .Append(XmlCell(effDays.ToString(), "stTotalNum", "Number", 0)).Append(XmlCell(avgPct + "%", "stTotalNum", "String", 0))
              .Append("</Row></Table></Worksheet>");

            StringBuilder s2 = new StringBuilder();
            int mMerge = 3 + dateKeys.Count;
            s2.Append("<Worksheet ss:Name=\"Matriks Harian\"><Table>");
            s2.Append("<Column ss:AutoFitWidth=\"0\" ss:Width=\"34\"/><Column ss:AutoFitWidth=\"0\" ss:Width=\"86\"/><Column ss:AutoFitWidth=\"0\" ss:Width=\"175\"/><Column ss:AutoFitWidth=\"0\" ss:Width=\"96\"/>");
            for (int k = 0; k < dateKeys.Count; k++) s2.Append("<Column ss:AutoFitWidth=\"0\" ss:Width=\"44\"/>");
            s2.Append("<Row ss:Height=\"28\">").Append(XmlCell("MATRIKS KEHADIRAN HARIAN (" + pType.ToUpperInvariant() + ": " + pLabel + ") — " + schoolName.ToUpperInvariant(), "stBanner", "String", mMerge)).Append("</Row>");
            s2.Append("<Row ss:Height=\"20\">").Append(XmlCell("Keterangan: H = Hadir | T = Terlambat | S = Sakit | I = Izin | A = Alfa | L = Libur | - = Belum Terlewati", "stSubBanner", "String", mMerge)).Append("</Row>");
            s2.Append("<Row ss:Height=\"8\"/>");
            s2.Append("<Row ss:Height=\"24\">").Append(XmlCell("No", "stTh", "String", 0)).Append(XmlCell("NIS", "stTh", "String", 0)).Append(XmlCell("Nama Siswa", "stTh", "String", 0)).Append(XmlCell("Kelas", "stTh", "String", 0));
            foreach (string dk in dateKeys)
            {
                bool isHol = false;
                holMap.TryGetValue(dk, out isHol);
                string md = dk.Length >= 10 ? dk.Substring(5) : dk;
                s2.Append(XmlCell(md, isHol ? "stThHol" : "stTh", "String", 0));
            }
            s2.Append("</Row>");
            for (int i = 0; i < rows.Count; i++)
            {
                Dictionary<string, object> r = rows[i] as Dictionary<string, object>;
                if (r == null) continue;
                string sid = GetStr(r, "id", "");
                bool alt = (i % 2 == 1);
                string tdS = alt ? "stTdAlt" : "stTd";
                string numS = alt ? "stNumAlt" : "stNum";
                s2.Append("<Row ss:Height=\"20\">").Append(XmlCell((i + 1).ToString(), numS, "Number", 0)).Append(XmlCell(GetStr(r, "nis", "-"), numS, "String", 0)).Append(XmlCell(GetStr(r, "fullName", "-"), tdS, "String", 0)).Append(XmlCell(GetStr(r, "className", "-"), tdS, "String", 0));
                foreach (string dk in dateKeys)
                {
                    bool isHol = false;
                    holMap.TryGetValue(dk, out isHol);
                    Dictionary<string, object> rec = null;
                    recMap.TryGetValue(sid + "|" + dk, out rec);
                    string code = "-";
                    if (rec != null)
                    {
                        string st = GetStr(rec, "status", "");
                        int lm = GetInt(rec, "lateMinutes");
                        if (st == "HADIR") code = "H";
                        else if (st == "TERLAMBAT") code = (lm > 0) ? ("T(" + lm + "m)") : "T";
                        else if (st == "SAKIT") code = "S";
                        else if (st == "IZIN") code = "I";
                        else code = isHol ? "L" : "A";
                    }
                    else if (isHol)
                    {
                        code = "L";
                    }
                    else if (string.CompareOrdinal(dk, today) <= 0)
                    {
                        code = "A";
                    }
                    s2.Append(XmlCell(code, StatusStyleId(code), "String", 0));
                }
                s2.Append("</Row>");
            }
            s2.Append("</Table></Worksheet>");

            string s3 = BuildClassSummaryWorksheetXml("RINGKASAN PER KELAS (" + pType.ToUpperInvariant() + ") — " + schoolName.ToUpperInvariant(), "Periode: " + pLabel + "  |  Hari Efektif: " + effDays + " hari", classRows, true, effDays);
            fileName = "Rekap_" + pType + "_AbsenKu_" + fKey + ".xls";
            return "<?xml version=\"1.0\" encoding=\"UTF-8\"?><?mso-application progid=\"Excel.Sheet\"?><Workbook xmlns=\"urn:schemas-microsoft-com:office:spreadsheet\" xmlns:ss=\"urn:schemas-microsoft-com:office:spreadsheet\">" + BuildExcelStylesXml() + s1.ToString() + s2.ToString() + s3 + "</Workbook>";
        }
    }
}
""".trimIndent()
    }

    fun buildNodePcServerScript(
        defaultApiKey: String = "",
        preConfig: PcPreConfig = PcPreConfig()
    ): String {
        val resolvedKey = defaultApiKey.ifBlank { preConfig.apiKey }
        val cleanCfg = preConfig.copy(apiKey = resolvedKey)
        val escapedKey = resolvedKey.replace("\\", "\\\\").replace("'", "\\'")
        val escapedServerCode = cleanCfg.serverCode.trim().uppercase().replace("\\", "\\\\").replace("'", "\\'")
        val escapedSchool = cleanCfg.schoolName.trim().ifBlank { "AbsenKu Server PC" }.replace("\\", "\\\\").replace("'", "\\'")
        val configJsB64 = encodeBase64(PcPwaHtmlBuilder.buildPreConfigJs(cleanCfg).toByteArray(Charsets.UTF_8))
        val initialStateB64 = if (cleanCfg.initialSnapshotJson.isNotBlank()) {
            encodeBase64(cleanCfg.initialSnapshotJson.toByteArray(Charsets.UTF_8))
        } else ""
        val iconSvg = buildPwaIconSvg().replace("`", "\\`")
        val swJs = buildPwaServiceWorkerJs().replace("`", "\\`")
        val dashboardHtml = buildPcDashboardHtml(cleanCfg)
            .replace("\\", "\\\\")
            .replace("`", "\\`")
            .replace("\${", "\\\${")
        return """// AbsenKu PC Control Server & Desktop Web App (Zero-Dependency Node.js Fallback)
const http = require('http');
const fs = require('fs');
const os = require('os');
const path = require('path');
const { execSync } = require('child_process');

const PORT = parseInt(process.env.PORT || '8080', 10);
const API_KEY = process.env.ABSENKU_API_KEY || '$escapedKey';
const SERVER_CODE = '$escapedServerCode';
const PRE_SCHOOL = '$escapedSchool';
const DATA_FILE = path.join(__dirname, 'absenku_pc_state.json');
const CONFIG_FILE = path.join(__dirname, 'absenku-config.js');
const CONFIG_JS_FALLBACK = Buffer.from('$configJsB64', 'base64').toString('utf8');
const INITIAL_STATE_B64 = '$initialStateB64';

function getLanIp() {
  const ifs = os.networkInterfaces();
  let bestIp = '';
  let bestScore = -1;
  for (const name of Object.keys(ifs)) {
    const lower = name.toLowerCase();
    if (
      lower.includes('virtual') || lower.includes('vmware') || lower.includes('vbox') ||
      lower.includes('loopback') || lower.includes('vethernet') || lower.includes('wsl') ||
      lower.includes('docker') || lower.includes('hyper-v') || lower.includes('teredo') ||
      lower.includes('isatap')
    ) continue;
    const bonus = (lower.includes('wi-fi') || lower.includes('wifi') || lower.includes('wlan') || lower.includes('ethernet') || lower === 'en0' || lower === 'en1') ? 20 : 0;
    for (const net of ifs[name] || []) {
      if (net.family === 'IPv4' && !net.internal && !net.address.startsWith('169.254.') && !net.address.startsWith('127.')) {
        let score = bonus;
        if (net.address.startsWith('192.168.')) score += 100;
        else if (net.address.startsWith('10.')) score += 90;
        else if (/^172\.(1[6-9]|2\d|3[0-1])\./.test(net.address)) score += 80;
        else if (net.address.startsWith('100.')) score += 70;
        else score += 30;
        if (score > bestScore) {
          bestScore = score;
          bestIp = net.address;
        }
      }
    }
  }
  return bestIp;
}

function getLocalTodayKey() {
  const n = new Date();
  return n.getFullYear() + '-' + String(n.getMonth() + 1).padStart(2, '0') + '-' + String(n.getDate()).padStart(2, '0');
}

const ICON_SVG = `$iconSvg`;
const SW_JS = `$swJs`;
const DASHBOARD_HTML = `$dashboardHtml`;

let state = {
  schoolName: PRE_SCHOOL || 'AbsenKu Server PC',
  dateKey: getLocalTodayKey(),
  holiday: null,
  totalStudents: 0,
  hadir: 0,
  terlambat: 0,
  sakit: 0,
  izin: 0,
  alfa: 0,
  settings: {
    schoolName: PRE_SCHOOL || 'AbsenKu Sekolah',
    startHour: 7,
    startMinute: 0,
    lateToleranceMinutes: 15,
    fridayHoliday: false,
    saturdayHoliday: true,
    sundayHoliday: true,
    breakAttendanceEnabled: true,
    breakReturnHour: 10,
    breakReturnMinute: 15,
    breakToleranceMinutes: 10
  },
  classes: [],
  students: [],
  attendanceRaw: [],
  holidays: [],
  dailyRecaps: [],
  monthlyRecaps: [],
  commands: [],
  lastSyncAt: null
};

let latestCam = {
  jpegBuf: null,
  updatedAtMs: 0,
  faceDetected: false,
  confidence: 0,
  statusText: 'Buka menu Scan di HP / hubungkan kamera USB',
  boxLeft: -1, boxTop: -1, boxRight: -1, boxBottom: -1,
  lastMatchName: '',
  lastMatchScore: -1,
  lastMatchPassed: null,
  lastMatchMessage: '',
  lastMatchAtMs: 0
};

function buildCameraStatus() {
  const hasFrame = Boolean(latestCam.jpegBuf && latestCam.jpegBuf.length > 0 && (Date.now() - latestCam.updatedAtMs) <= 25000);
  return {
    hasFrame: hasFrame,
    faceDetected: hasFrame ? Boolean(latestCam.faceDetected) : false,
    confidence: hasFrame ? (Number(latestCam.confidence) || 0) : 0,
    updatedAtMs: latestCam.updatedAtMs || 0,
    boxLeft: hasFrame ? latestCam.boxLeft : -1,
    boxTop: hasFrame ? latestCam.boxTop : -1,
    boxRight: hasFrame ? latestCam.boxRight : -1,
    boxBottom: hasFrame ? latestCam.boxBottom : -1,
    lastMatchName: latestCam.lastMatchName || '',
    lastMatchScore: latestCam.lastMatchScore != null ? latestCam.lastMatchScore : -1,
    lastMatchPassed: latestCam.lastMatchPassed,
    lastMatchMessage: latestCam.lastMatchMessage || '',
    lastMatchAtMs: latestCam.lastMatchAtMs || 0,
    statusText: hasFrame ? (latestCam.statusText || 'Kamera HP aktif') : 'Buka menu Scan di HP / hubungkan kamera USB'
  };
}

function findHolidayForDate(dateKey, holidays, settings) {
  const list = holidays || [];
  const found = list.find(h => h && h.dateKey === dateKey);
  if (found) return found;
  const parts = String(dateKey || '').split('-').map(Number);
  if (parts.length === 3) {
    const dt = new Date(parts[0], parts[1] - 1, parts[2]);
    const dow = dt.getDay();
    const cfg = settings || {};
    if (dow === 5 && cfg.fridayHoliday === true) return { dateKey, title: 'Libur Mingguan (Jumat)', category: 'SEKOLAH' };
    if (dow === 6 && cfg.saturdayHoliday !== false) return { dateKey, title: 'Libur Akhir Pekan (Sabtu)', category: 'SEKOLAH' };
    if (dow === 0 && cfg.sundayHoliday !== false) return { dateKey, title: 'Libur Akhir Pekan (Minggu)', category: 'SEKOLAH' };
  }
  return null;
}

function buildStateForDate(reqDate) {
  const dk = reqDate || state.dateKey || getLocalTodayKey();
  const hol = findHolidayForDate(dk, state.holidays, state.settings) || (dk === state.dateKey ? state.holiday : null);
  const raw = Array.isArray(state.attendanceRaw) ? state.attendanceRaw : [];
  if (raw.length === 0 && dk === state.dateKey) {
    let hadir = 0, terlambat = 0, sakit = 0, izin = 0, alfa = 0;
    const norm = (state.students || []).map(s => {
      let st = s.status;
      if (!st || st === 'BELUM_ABSEN') st = hol ? 'LIBUR' : 'ALFA';
      if (st === 'HADIR') hadir++;
      else if (st === 'TERLAMBAT') terlambat++;
      else if (st === 'SAKIT') sakit++;
      else if (st === 'IZIN') izin++;
      else if (st === 'ALFA') alfa++;
      return Object.assign({}, s, { status: st });
    });
    return Object.assign({}, state, {
      dateKey: dk, holiday: hol, students: norm, totalStudents: norm.length,
      hadir, terlambat, sakit, izin, alfa
    });
  }
  const map = {};
  for (const r of raw) {
    if (r && r.dateKey === dk) map[r.studentId] = r;
  }
  let cH = 0, cT = 0, cS = 0, cI = 0, cA = 0;
  const students = (state.students || []).map(s => {
    const rec = map[s.id];
    const st = rec ? (rec.status || 'HADIR') : (hol ? 'LIBUR' : 'ALFA');
    if (st === 'HADIR') cH++;
    else if (st === 'TERLAMBAT') cT++;
    else if (st === 'SAKIT') cS++;
    else if (st === 'IZIN') cI++;
    else if (st === 'ALFA') cA++;
    return Object.assign({}, s, {
      status: st,
      scanMethod: rec ? (rec.scanMethod || '-') : '-',
      checkInTime: rec ? (rec.checkInTime || '') : '',
      lateMinutes: rec ? (rec.lateMinutes || 0) : 0,
      notes: rec ? (rec.notes || '') : '',
      afterBreakCheckInTime: rec ? (rec.afterBreakCheckInTime || '') : '',
      afterBreakStatus: rec ? (rec.afterBreakStatus || '') : '',
      afterBreakLateMinutes: rec ? (rec.afterBreakLateMinutes || 0) : 0,
      afterBreakScanMethod: rec ? (rec.afterBreakScanMethod || '') : ''
    });
  });
  return Object.assign({}, state, {
    dateKey: dk, holiday: hol, students, totalStudents: students.length,
    hadir: cH, terlambat: cT, sakit: cS, izin: cI, alfa: cA
  });
}

try {
  if (!fs.existsSync(DATA_FILE) && INITIAL_STATE_B64) {
    const seeded = JSON.parse(Buffer.from(INITIAL_STATE_B64, 'base64').toString('utf8'));
    state = Object.assign(state, seeded);
    state.lastSyncAt = new Date().toLocaleTimeString('id-ID') + ' (Pre-Config)';
    fs.writeFileSync(DATA_FILE, JSON.stringify(state, null, 2), 'utf8');
  } else if (fs.existsSync(DATA_FILE)) {
    const loaded = JSON.parse(fs.readFileSync(DATA_FILE, 'utf8'));
    state = Object.assign(state, loaded);
  }
} catch (err) {
  console.warn('Info: membuat state baru');
}

function saveState() {
  try {
    fs.writeFileSync(DATA_FILE, JSON.stringify(state, null, 2), 'utf8');
  } catch (err) {
    console.error('Gagal menyimpan state:', err.message);
  }
}

function checkAuth(req) {
  if (!API_KEY) return true;
  const auth = req.headers['authorization'] || '';
  return auth === ('Bearer ' + API_KEY) || auth === API_KEY;
}

function sendJson(res, code, obj) {
  const body = JSON.stringify(obj);
  res.writeHead(code, {
    'Content-Type': 'application/json; charset=utf-8',
    'Access-Control-Allow-Origin': '*',
    'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
    'Access-Control-Allow-Headers': 'Content-Type, Authorization',
    'Access-Control-Allow-Private-Network': 'true'
  });
  res.end(body);
}

function enqueueCommand(action, payload) {
  const cmd = {
    id: 'cmd_' + Date.now() + '_' + Math.random().toString(36).slice(2, 8),
    action: action,
    payload: payload || {},
    createdAt: new Date().toISOString()
  };
  state.commands.push(cmd);
  if (state.commands.length > 200) {
    state.commands = state.commands.slice(-200);
  }
  saveState();
  return cmd;
}

let usbDeviceCache = { at: 0, payload: null };
function listUsbDevices() {
  const now = Date.now();
  if (usbDeviceCache.payload && (now - usbDeviceCache.at) <= 2500) return usbDeviceCache.payload;
  const devices = [];
  const ports = [];
  try {
    if (process.platform === 'win32') {
      try {
        const regCom = execSync('reg query "HKLM\\HARDWARE\\DEVICEMAP\\SERIALCOMM"', { encoding: 'utf8', timeout: 1500 });
        regCom.split(/\r?\n/).forEach(line => {
          const m = line.match(/REG_SZ\s+(COM\d+)/i);
          if (m && ports.indexOf(m[1]) < 0) ports.push(m[1]);
        });
      } catch (_) {}
      try {
        const psCmd = 'powershell -NoProfile -Command "Get-PnpDevice -Class Ports,HIDClass,Keyboard,USB -PresentOnly | Select-Object -First 40 FriendlyName,InstanceId | ConvertTo-Csv -NoTypeInformation"';
        const out = execSync(psCmd, { encoding: 'utf8', timeout: 2200 });
        out.split(/\r?\n/).map(s => s.trim()).filter(s => s && !s.startsWith('"FriendlyName"')).forEach(row => {
          const mCsv = row.match(/^"([^"]*)","([^"]*)"/);
          const name = (mCsv ? mCsv[1] : row).replace(/^"|"$/g, '').trim();
          const inst = (mCsv ? mCsv[2] : '').trim();
          const low = (name + ' ' + inst).toLowerCase();
          if (!name || /mouse|pointing|touchpad|trackpad|root hub|root_hub|host controller|composite|audio|headset|camera|webcam|bluetooth|acpi\\/i.test(low)) return;
          if (/hc-?p10|c-?p10|cashcow|cascow|barcode|scanner|qr|rfid|nfc|ch340|cp210|ftdi|serial|hid keyboard|usb input device|com\d+/i.test(low) || /vid_[0-9a-f]{4}/i.test(low)) {
            devices.push({ name: name, mode: /com\d+|serial|ch340|cp210|ftdi/i.test(low) ? 'USB-COM' : 'USB HID' });
          }
        });
      } catch (_) {}
    } else if (process.platform === 'darwin') {
      try {
        fs.readdirSync('/dev').filter(f => /^cu\.(usb|SLAB|wch)/i.test(f)).forEach(f => ports.push('/dev/' + f));
      } catch (_) {}
    } else {
      try {
        fs.readdirSync('/dev').filter(f => /^(ttyUSB|ttyACM)\d+/.test(f)).forEach(f => ports.push('/dev/' + f));
      } catch (_) {}
      try {
        fs.readdirSync('/sys/bus/usb/devices').forEach(d => {
          try {
            const p = fs.readFileSync('/sys/bus/usb/devices/' + d + '/product', 'utf8').trim();
            if (p && !/hub|host controller|mouse/i.test(p)) devices.push({ name: p, mode: 'USB' });
          } catch (_) {}
        });
      } catch (_) {}
    }
  } catch (_) {}
  const connected = devices.length > 0 || ports.length > 0;
  const summary = devices.length > 0
    ? ('Terdeteksi: ' + devices[0].name + (ports.length ? (' (' + ports[0] + ')') : ''))
    : (ports.length > 0 ? ('Port USB Serial tersedia (' + ports.join(', ') + ')') : 'Siap USB HID Keyboard (colok HC-P10 & scan)');
  const payload = { ok: true, host: 'NODE_PC', connected: connected, count: devices.length + ports.length, summary: summary, devices: devices, ports: ports };
  usbDeviceCache = { at: now, payload: payload };
  return payload;
}

const server = http.createServer((req, res) => {
  if (req.method === 'OPTIONS') {
    res.writeHead(204, {
      'Access-Control-Allow-Origin': '*',
      'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
      'Access-Control-Allow-Headers': 'Content-Type, Authorization',
      'Access-Control-Allow-Private-Network': 'true'
    });
    return res.end();
  }

  const parsedUrl = new URL(req.url, 'http://' + (req.headers.host || 'localhost'));
  const pathname = parsedUrl.pathname;

  if (pathname === '/absenku-config.js') {
    const js = fs.existsSync(CONFIG_FILE) ? fs.readFileSync(CONFIG_FILE, 'utf8') : CONFIG_JS_FALLBACK;
    res.writeHead(200, { 'Content-Type': 'application/javascript; charset=utf-8' });
    return res.end(js);
  }

  if (pathname === '/icon.svg') {
    res.writeHead(200, { 'Content-Type': 'image/svg+xml; charset=utf-8' });
    return res.end(ICON_SVG);
  }

  if (pathname === '/manifest.webmanifest') {
    const manifest = {
      name: 'AbsenKu Server PC - ' + (state.schoolName || 'Sekolah'),
      short_name: 'AbsenKu PC',
      description: 'Aplikasi Server PC Absensi RFID, QR & Cloud Sync',
      start_url: '/',
      scope: '/',
      display: 'standalone',
      background_color: '#f3f9f7',
      theme_color: '#006d5b',
      icons: [{ src: '/icon.svg', sizes: 'any', type: 'image/svg+xml', purpose: 'any maskable' }]
    };
    res.writeHead(200, { 'Content-Type': 'application/manifest+json; charset=utf-8' });
    return res.end(JSON.stringify(manifest));
  }

  if (pathname === '/sw.js') {
    res.writeHead(200, { 'Content-Type': 'application/javascript; charset=utf-8' });
    return res.end(SW_JS);
  }

  if (pathname === '/api/pairing-info' && req.method === 'GET') {
    const ip = getLanIp();
    const endpointUrl = ip ? ('http://' + ip + ':' + PORT + '/api/attendance') : '';
    const pcName = (os.hostname() || 'Server PC').replace(/\|/g, ' ').trim();
    const cleanKey = (API_KEY || '').replace(/\|/g, '').trim();
    const fallbackQr = SERVER_CODE ? ('ABSENKU_SERVER:' + SERVER_CODE) : '';
    const qrPayload = endpointUrl ? ('ABSENKU_PC|' + endpointUrl + '|' + cleanKey + '|' + pcName) : fallbackQr;
    return sendJson(res, 200, {
      ok: Boolean(qrPayload),
      endpointUrl: endpointUrl,
      pcName: pcName,
      serverCode: SERVER_CODE,
      qrPayload: qrPayload,
      modeLabel: ip ? 'Endpoint LAN Wi-Fi Aktif (Siap Scan QR)' : (SERVER_CODE ? 'QR Sekolah Terkonfigurasi (Siap Scan HP)' : 'Menunggu Wi-Fi / Tunnel PC')
    });
  }

  if (pathname === '/api/camera/frame.jpg' && req.method === 'GET') {
    const hasFrame = Boolean(latestCam.jpegBuf && latestCam.jpegBuf.length > 0 && (Date.now() - latestCam.updatedAtMs) <= 25000);
    if (!hasFrame) return sendJson(res, 404, { ok: false, message: 'Belum ada frame kamera dari HP' });
    res.writeHead(200, {
      'Content-Type': 'image/jpeg',
      'Content-Length': latestCam.jpegBuf.length,
      'Access-Control-Allow-Origin': '*',
      'Cache-Control': 'no-store'
    });
    return res.end(latestCam.jpegBuf);
  }

  if (pathname === '/api/usb-devices' && req.method === 'GET') {
    return sendJson(res, 200, listUsbDevices());
  }

  if (pathname === '/api/camera/status' && req.method === 'GET') {
    return sendJson(res, 200, buildCameraStatus());
  }

  if (pathname === '/api/attendance' && req.method === 'GET') {
    if (!checkAuth(req)) return sendJson(res, 401, { ok: false, message: 'API Key salah' });
    const reqDate = parsedUrl.searchParams.get('date') || '';
    const view = buildStateForDate(reqDate);
    return sendJson(res, 200, {
      ok: true,
      commands: state.commands,
      schoolName: view.schoolName,
      dateKey: view.dateKey,
      holiday: view.holiday,
      totalStudents: view.totalStudents,
      hadir: view.hadir,
      terlambat: view.terlambat,
      sakit: view.sakit,
      izin: view.izin,
      alfa: view.alfa,
      settings: view.settings,
      classes: view.classes,
      students: view.students,
      attendanceRaw: state.attendanceRaw || [],
      holidays: view.holidays,
      dailyRecaps: view.dailyRecaps,
      monthlyRecaps: view.monthlyRecaps,
      cameraLive: buildCameraStatus(),
      lastSyncAt: view.lastSyncAt
    });
  }

  if (pathname === '/api/attendance' && req.method === 'POST') {
    if (!checkAuth(req)) return sendJson(res, 401, { ok: false, message: 'API Key salah' });
    let body = '';
    req.on('data', chunk => {
      body += chunk;
      if (body.length > 5 * 1024 * 1024) req.destroy();
    });
    req.on('end', () => {
      try {
        const data = JSON.parse(body || '{}');
        if (data.event === 'full_snapshot') {
          state.schoolName = data.schoolName || state.schoolName;
          state.dateKey = data.dateKey || state.dateKey;
          state.holiday = data.holiday || null;
          state.totalStudents = data.totalStudents || 0;
          state.hadir = data.hadir || 0;
          state.terlambat = data.terlambat || 0;
          state.sakit = data.sakit || 0;
          state.izin = data.izin || 0;
          state.alfa = data.alfa || 0;
          if (data.settings) state.settings = data.settings;
          if (Array.isArray(data.classes)) state.classes = data.classes;
          if (Array.isArray(data.students)) state.students = data.students;
          if (Array.isArray(data.attendanceRaw)) state.attendanceRaw = data.attendanceRaw;
          if (Array.isArray(data.holidays)) state.holidays = data.holidays;
          if (Array.isArray(data.dailyRecaps)) state.dailyRecaps = data.dailyRecaps;
          if (Array.isArray(data.monthlyRecaps)) state.monthlyRecaps = data.monthlyRecaps;
          if (Array.isArray(data.ackCommandIds) && data.ackCommandIds.length > 0) {
            const ackSet = new Set(data.ackCommandIds);
            state.commands = state.commands.filter(c => !ackSet.has(c.id));
          }
          state.lastSyncAt = new Date().toLocaleTimeString('id-ID');
          saveState();
          return sendJson(res, 200, { ok: true, message: 'Snapshot diterima PC Server' });
        } else if (data.event === 'ack_commands') {
          const ackSet = new Set(Array.isArray(data.commandIds) ? data.commandIds : []);
          state.commands = state.commands.filter(c => !ackSet.has(c.id));
          saveState();
          return sendJson(res, 200, { ok: true, message: 'Ack OK' });
        } else if (data.event === 'attendance_scan') {
          state.lastSyncAt = new Date().toLocaleTimeString('id-ID');
          const idx = state.students.findIndex(s => s.id === data.studentId);
          if (idx >= 0) {
            state.students[idx].status = data.status;
            state.students[idx].scanMethod = data.scanMethod;
            state.students[idx].checkInTime = data.checkInTime;
            state.students[idx].lateMinutes = data.lateMinutes || 0;
            state.students[idx].notes = data.notes || '';
            state.students[idx].afterBreakCheckInTime = data.afterBreakCheckInTime || '';
            state.students[idx].afterBreakStatus = data.afterBreakStatus || '';
            state.students[idx].afterBreakLateMinutes = data.afterBreakLateMinutes || 0;
            state.students[idx].afterBreakScanMethod = data.afterBreakScanMethod || '';
          }
          if (!Array.isArray(state.attendanceRaw)) state.attendanceRaw = [];
          const dkScan = data.dateKey || state.dateKey;
          const rawIdx = state.attendanceRaw.findIndex(r => r && r.dateKey === dkScan && r.studentId === data.studentId);
          const recObj = {
            id: dkScan + '_' + data.studentId,
            studentId: data.studentId,
            studentName: data.studentName || '',
            nis: data.nis || '',
            classId: data.classId || '',
            className: data.className || '',
            dateKey: dkScan,
            status: data.status,
            scanMethod: data.scanMethod,
            checkInTime: data.checkInTime,
            lateMinutes: data.lateMinutes || 0,
            notes: data.notes || '',
            afterBreakCheckInTime: data.afterBreakCheckInTime || '',
            afterBreakStatus: data.afterBreakStatus || '',
            afterBreakLateMinutes: data.afterBreakLateMinutes || 0,
            afterBreakScanMethod: data.afterBreakScanMethod || ''
          };
          if (rawIdx >= 0) state.attendanceRaw[rawIdx] = recObj;
          else state.attendanceRaw.unshift(recObj);
          saveState();
          return sendJson(res, 200, { ok: true, message: 'Scan diterima PC Server' });
        } else if (data.event === 'camera_frame') {
          if (data.frameBase64) {
            try {
              latestCam.jpegBuf = Buffer.from(String(data.frameBase64), 'base64');
              latestCam.updatedAtMs = Date.now();
              latestCam.faceDetected = Boolean(data.faceDetected);
              latestCam.confidence = Number(data.faceConfidence) || 0;
              latestCam.statusText = data.statusText || 'Kamera HP aktif';
              latestCam.boxLeft = (data.boxLeft != null) ? Number(data.boxLeft) : -1;
              latestCam.boxTop = (data.boxTop != null) ? Number(data.boxTop) : -1;
              latestCam.boxRight = (data.boxRight != null) ? Number(data.boxRight) : -1;
              latestCam.boxBottom = (data.boxBottom != null) ? Number(data.boxBottom) : -1;
              if (data.lastMatchName) {
                latestCam.lastMatchName = String(data.lastMatchName);
                latestCam.lastMatchScore = (data.lastMatchScore != null) ? Number(data.lastMatchScore) : -1;
                if (typeof data.lastMatchPassed === 'boolean') latestCam.lastMatchPassed = data.lastMatchPassed;
                latestCam.lastMatchMessage = data.lastMatchMessage || '';
                latestCam.lastMatchAtMs = Number(data.lastMatchAtMs) || Date.now();
              }
            } catch (_) {}
          }
          return sendJson(res, 200, { ok: true, message: 'Frame diterima' });
        }
        return sendJson(res, 200, { ok: true, message: 'Event diterima' });
      } catch (err) {
        return sendJson(res, 400, { ok: false, message: 'JSON tidak valid' });
      }
    });
    return;
  }

  if (pathname === '/api/pc-command' && req.method === 'POST') {
    let body = '';
    req.on('data', chunk => {
      body += chunk;
      if (body.length > 5 * 1024 * 1024) req.destroy();
    });
    req.on('end', () => {
      try {
        const data = JSON.parse(body || '{}');
        if (!data.action) return sendJson(res, 400, { ok: false, message: 'Action kosong' });
        const act = String(data.action).toUpperCase();
        const p = data.payload || {};
        try {
          if (act === 'ADD_STUDENT') {
            const nis = String(p.nis || '').trim();
            const fullName = String(p.fullName || '').trim();
            const className = String(p.className || '').trim();
            if (nis && fullName && className) {
              if (!Array.isArray(state.classes)) state.classes = [];
              if (!Array.isArray(state.students)) state.students = [];
              let clsObj = state.classes.find(c => c && String(c.name || '').trim().toLowerCase() === className.toLowerCase());
              if (!clsObj) {
                clsObj = { id: 'local_cls_' + Date.now(), name: className, homeroomTeacher: String(p.homeroomTeacher || '').trim() || 'Wali Kelas' };
                state.classes.push(clsObj);
              }
              const exists = state.students.some(s => s && String(s.nis || '').trim().toLowerCase() === nis.toLowerCase());
              if (!exists) {
                const faceB64 = String(p.facePhotoBase64 || '').trim();
                state.students.push({
                  id: 'local_stu_' + Date.now(), nis: nis, fullName: fullName,
                  classId: clsObj.id, className: clsObj.name,
                  rfidUid: String(p.rfidUid || '').trim().toUpperCase(),
                  qrCode: 'ABSENKU:' + nis,
                  parentPhone: String(p.parentPhone || '').trim(),
                  facePhotoBase64: faceB64,
                  faceEnrolled: false,
                  faceEnrolledAt: faceB64 ? 'PENDING_ANDROID' : '',
                  status: 'ALFA', scanMethod: '-', checkInTime: '', lateMinutes: 0,
                  afterBreakCheckInTime: '', afterBreakStatus: '', afterBreakLateMinutes: 0, afterBreakScanMethod: ''
                });
              }
            }
          } else if (act === 'UPDATE_STUDENT_FACE') {
            const sidFace = String(p.studentId || '').trim();
            const faceB64 = String(p.facePhotoBase64 || '').trim();
            if (sidFace && Array.isArray(state.students)) {
              const target = state.students.find(s => s && s.id === sidFace);
              if (target) {
                target.facePhotoBase64 = faceB64;
                target.faceEnrolled = false;
                target.faceEnrolledAt = faceB64 ? 'PENDING_ANDROID' : '';
              }
            }
          } else if (act === 'IMPORT_STUDENTS') {
            const rows = Array.isArray(p.rows) ? p.rows : [];
            const autoRfid = p.autoGenerateRfid !== false;
            if (!Array.isArray(state.classes)) state.classes = [];
            if (!Array.isArray(state.students)) state.students = [];
            const usedUids = new Set(state.students.map(s => String(s && s.rfidUid || '').trim().toUpperCase()).filter(Boolean));
            const usedNis = new Set(state.students.map(s => String(s && s.nis || '').trim().toLowerCase()).filter(Boolean));
            rows.forEach((rw, idx) => {
              const nis = String(rw && rw.nis || '').trim();
              const fullName = String(rw && rw.fullName || '').trim();
              const className = String(rw && rw.className || 'Umum').trim() || 'Umum';
              if (!nis || !fullName || usedNis.has(nis.toLowerCase())) return;
              usedNis.add(nis.toLowerCase());
              let clsObj = state.classes.find(c => c && String(c.name || '').trim().toLowerCase() === className.toLowerCase());
              if (!clsObj) {
                clsObj = { id: 'local_cls_' + Date.now() + '_' + idx, name: className, homeroomTeacher: String(rw.homeroomTeacher || '').trim() || ('Wali Kelas ' + className) };
                state.classes.push(clsObj);
              }
              let rfidUid = String(rw.rfidUid || '').trim().toUpperCase().replace(/[:\s-]/g, '');
              if (!rfidUid && autoRfid) {
                for (let t = 0; t < 30; t++) {
                  let hx = '04';
                  for (let k = 0; k < 6; k++) hx += '0123456789ABCDEF'.charAt(Math.floor(Math.random() * 16));
                  if (!usedUids.has(hx)) { rfidUid = hx; break; }
                }
              }
              if (rfidUid) usedUids.add(rfidUid);
              state.students.push({
                id: 'local_stu_' + Date.now() + '_' + idx, nis: nis, fullName: fullName,
                classId: clsObj.id, className: clsObj.name, rfidUid: rfidUid,
                qrCode: String(rw.qrCode || ('ABSENKU:' + nis)).trim(),
                parentPhone: String(rw.parentPhone || '').trim(),
                status: 'ALFA', scanMethod: '-', checkInTime: '', lateMinutes: 0,
                afterBreakCheckInTime: '', afterBreakStatus: '', afterBreakLateMinutes: 0, afterBreakScanMethod: ''
              });
            });
          } else if (act === 'SAVE_SETTINGS') {
            state.settings = Object.assign({}, state.settings || {}, p);
            if (state.settings.schoolName) state.schoolName = state.settings.schoolName;
          } else if (act === 'ADD_HOLIDAY' && p.dateKey && p.title) {
            if (!Array.isArray(state.holidays)) state.holidays = [];
            state.holidays.push({ id: p.dateKey + '_' + Date.now(), dateKey: p.dateKey, title: p.title, category: p.category || 'SEKOLAH' });
          } else if (act === 'SCAN') {
            let rawCode = String(p.code || '').replace(/[\r\n\t\u0000\u0002\u0003]+/g, '').trim();
            rawCode = rawCode.replace(/^](?:Q\d|C\d|E\d|A\d|d\d|[A-Za-z]\d)(?=.{3,})/, '');
            if (!rawCode) return sendJson(res, 200, { ok: false, message: 'Kode QR / RFID kosong.' });
            if (/^absenku;/i.test(rawCode)) rawCode = 'ABSENKU:' + rawCode.slice(8);
            const q = rawCode.toLowerCase();
            const qRfid = q.replace(/[:\s-]/g, '');
            const stu = (state.students || []).find(s => {
              if (!s) return false;
              const sRfid = String(s.rfidUid || '').trim().toLowerCase().replace(/[:\s-]/g, '');
              const sNis = String(s.nis || '').trim().toLowerCase();
              const sQr = String(s.qrCode || '').trim().toLowerCase();
              return (sRfid && sRfid === qRfid) || sQr === q || sNis === q || (sNis && ('absenku:' + sNis) === q);
            });
            if (!stu) {
              return sendJson(res, 200, { ok: false, notFound: true, message: 'Kartu / QR "' + rawCode + '" tidak terdaftar.' });
            }
            const dkTarget = getLocalTodayKey();
            const ses = String(p.session || 'MORNING').toUpperCase();
            const methodStr = String(p.method || 'QR').toUpperCase();
            const nowTime = new Date().toTimeString().slice(0, 8);
            if (!Array.isArray(state.attendanceRaw)) state.attendanceRaw = [];
            let rec = state.attendanceRaw.find(r => r && r.dateKey === dkTarget && r.studentId === stu.id);
            if (ses === 'AFTER_BREAK' && rec && rec.afterBreakCheckInTime) {
              const exAbSt = rec.afterBreakStatus || 'HADIR';
              return sendJson(res, 200, {
                ok: true, alreadyCheckedIn: true, studentName: stu.fullName, nis: stu.nis, className: stu.className || '',
                status: exAbSt, checkInTime: rec.afterBreakCheckInTime, lateMinutes: rec.afterBreakLateMinutes || 0, method: methodStr,
                message: 'SUDAH ABSEN ISTIRAHAT: ' + stu.fullName + ' (' + exAbSt + ' pukul ' + rec.afterBreakCheckInTime + ')'
              });
            }
            if (ses !== 'AFTER_BREAK' && rec && rec.status && String(rec.status).toUpperCase() !== 'ALFA') {
              const exSt = String(rec.status).toUpperCase();
              const exTime = rec.checkInTime || '-';
              return sendJson(res, 200, {
                ok: true, alreadyCheckedIn: true, studentName: stu.fullName, nis: stu.nis, className: stu.className || '',
                status: exSt, checkInTime: exTime, lateMinutes: rec.lateMinutes || 0, method: methodStr,
                message: 'SUDAH ABSEN: ' + stu.fullName + ' (' + exSt + (rec.checkInTime ? (' pukul ' + rec.checkInTime) : '') + ')'
              });
            }
            const cfg = state.settings || {};
            const curMin = new Date().getHours() * 60 + new Date().getMinutes();
            const startMin = ses === 'AFTER_BREAK'
              ? ((Number(cfg.breakReturnHour != null ? cfg.breakReturnHour : 10)) * 60 + Number(cfg.breakReturnMinute != null ? cfg.breakReturnMinute : 15))
              : ((Number(cfg.startHour != null ? cfg.startHour : 7)) * 60 + Number(cfg.startMinute != null ? cfg.startMinute : 0));
            const tol = ses === 'AFTER_BREAK'
              ? Number(cfg.breakToleranceMinutes != null ? cfg.breakToleranceMinutes : 10)
              : Number(cfg.lateToleranceMinutes != null ? cfg.lateToleranceMinutes : 15);
            const statusVal = (curMin > startMin + tol) ? 'TERLAMBAT' : 'HADIR';
            const lateVal = statusVal === 'TERLAMBAT' ? Math.max(1, curMin - startMin) : 0;
            if (!rec) {
              rec = { id: dkTarget + '_' + stu.id, studentId: stu.id, studentName: stu.fullName, nis: stu.nis, classId: stu.classId || '', className: stu.className || '', dateKey: dkTarget, status: 'HADIR', scanMethod: methodStr, checkInTime: nowTime, lateMinutes: 0, notes: 'Scan via Desktop Server PC' };
              state.attendanceRaw.unshift(rec);
            }
            if (ses === 'AFTER_BREAK') {
              rec.afterBreakCheckInTime = nowTime;
              rec.afterBreakStatus = statusVal;
              rec.afterBreakLateMinutes = lateVal;
              rec.afterBreakScanMethod = methodStr;
            } else {
              rec.status = statusVal;
              rec.scanMethod = methodStr;
              rec.checkInTime = nowTime;
              rec.lateMinutes = lateVal;
            }
            p.code = rawCode;
            const cmd = enqueueCommand(act, p);
            const statusDesc = (statusVal === 'TERLAMBAT' && lateVal > 0) ? ('TERLAMBAT +' + lateVal + ' mnt') : statusVal;
            return sendJson(res, 200, {
              ok: true, alreadyCheckedIn: false, commandId: cmd.id, studentName: stu.fullName, nis: stu.nis, className: stu.className || '',
              status: statusVal, checkInTime: nowTime, lateMinutes: lateVal, method: methodStr,
              message: 'BERHASIL: ' + stu.fullName + ' [' + methodStr + '] - ' + statusDesc + ' (Jam ' + nowTime + ')'
            });
          } else if (act === 'MANUAL_STATUS') {
            const stu = (state.students || []).find(s => s && s.id === p.studentId);
            if (stu) {
              const dkTarget = p.dateKey || getLocalTodayKey();
              const ses = String(p.session || 'MORNING').toUpperCase();
              const nowTime = new Date().toTimeString().slice(0, 8);
              const statusVal = p.status || 'HADIR';
              const lateVal = Number(p.lateMinutes) || 0;
              if (!Array.isArray(state.attendanceRaw)) state.attendanceRaw = [];
              let rec = state.attendanceRaw.find(r => r && r.dateKey === dkTarget && r.studentId === stu.id);
              if (!rec) {
                rec = { id: dkTarget + '_' + stu.id, studentId: stu.id, studentName: stu.fullName, nis: stu.nis, classId: stu.classId || '', className: stu.className || '', dateKey: dkTarget, status: 'HADIR', scanMethod: 'MANUAL', checkInTime: nowTime, lateMinutes: 0, notes: '' };
                state.attendanceRaw.unshift(rec);
              }
              if (ses === 'AFTER_BREAK') {
                rec.afterBreakCheckInTime = nowTime;
                rec.afterBreakStatus = statusVal === 'TERLAMBAT' ? 'TERLAMBAT' : 'HADIR';
                rec.afterBreakLateMinutes = lateVal;
                rec.afterBreakScanMethod = 'MANUAL';
              } else {
                rec.status = statusVal;
                rec.scanMethod = 'MANUAL';
                rec.checkInTime = statusVal === 'ALFA' ? '' : nowTime;
                rec.lateMinutes = lateVal;
              }
            }
          } else if (act === 'BULK_CLASS_STATUS') {
            const clsTarget = String(p.className || p.classId || 'ALL').trim();
            const isAllBulk = !clsTarget || clsTarget.toUpperCase() === 'ALL';
            const dkBulk = p.dateKey || getLocalTodayKey();
            const statusBulk = String(p.status || 'HADIR').toUpperCase();
            const sesBulk = (String(p.session || 'MORNING').toUpperCase() === 'AFTER_BREAK' && (statusBulk === 'HADIR' || statusBulk === 'TERLAMBAT')) ? 'AFTER_BREAK' : 'MORNING';
            const nowTimeBulk = new Date().toTimeString().slice(0, 8);
            if (!Array.isArray(state.attendanceRaw)) state.attendanceRaw = [];
            (state.students || []).forEach(stu => {
              if (!stu) return;
              const matchCls = isAllBulk || String(stu.classId || '').toLowerCase() === clsTarget.toLowerCase() || String(stu.className || '').toLowerCase() === clsTarget.toLowerCase();
              if (!matchCls) return;
              let rec = state.attendanceRaw.find(r => r && r.dateKey === dkBulk && r.studentId === stu.id);
              if (!rec) {
                rec = { id: dkBulk + '_' + stu.id, studentId: stu.id, studentName: stu.fullName, nis: stu.nis, classId: stu.classId || '', className: stu.className || '', dateKey: dkBulk, status: 'HADIR', scanMethod: 'MANUAL', checkInTime: nowTimeBulk, lateMinutes: 0, notes: 'Absen 1 kelas PC' };
                state.attendanceRaw.unshift(rec);
              }
              if (sesBulk === 'AFTER_BREAK') {
                rec.afterBreakCheckInTime = nowTimeBulk;
                rec.afterBreakStatus = statusBulk;
                rec.afterBreakLateMinutes = 0;
                rec.afterBreakScanMethod = 'MANUAL';
              } else {
                rec.status = statusBulk;
                rec.scanMethod = 'MANUAL';
                rec.checkInTime = statusBulk === 'ALFA' ? '' : nowTimeBulk;
                rec.lateMinutes = 0;
              }
            });
          } else if (act === 'FORMAT_STUDENTS') {
            state.students = [];
            state.totalStudents = 0;
            if (p.clearAttendanceToo !== false) {
              state.attendanceRaw = [];
              state.dailyRecaps = [];
              state.monthlyRecaps = [];
              state.hadir = 0; state.terlambat = 0; state.sakit = 0; state.izin = 0; state.alfa = 0;
            }
            if (p.clearClassesToo === true) {
              state.classes = [];
            }
          }
        } catch (_) {}
        const cmd = enqueueCommand(act, p);
        return sendJson(res, 200, {
          ok: true,
          commandId: cmd.id,
          message: 'Perintah masuk antrean & akan disinkronkan ke HP/Cloud (<= 10 detik)'
        });
      } catch (err) {
        return sendJson(res, 400, { ok: false, message: 'JSON tidak valid' });
      }
    });
    return;
  }

  if (pathname === '/api/export.xls' || pathname === '/api/export.csv') {
    const mode = String(parsedUrl.searchParams.get('mode') || 'daily').toLowerCase();
    const reqDate = parsedUrl.searchParams.get('date') || '';
    const reqMonth = parsedUrl.searchParams.get('month') || '';
    const classFilter = parsedUrl.searchParams.get('class') || '';
    const escX = (v) => String(v == null ? '' : v).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;');
    const localToday = (() => {
      const dt = new Date();
      return dt.getFullYear() + '-' + String(dt.getMonth() + 1).padStart(2, '0') + '-' + String(dt.getDate()).padStart(2, '0');
    })();
    const getWeekKeys = (anchor) => {
      const p = String(anchor || localToday).split('-').map(Number);
      const dt = new Date(p[0] || 2026, (p[1] || 1) - 1, p[2] || 1);
      const dow = dt.getDay();
      const mon = new Date(dt.getFullYear(), dt.getMonth(), dt.getDate() + (dow === 0 ? -6 : (1 - dow)));
      const out = [];
      for (let i = 0; i < 7; i++) {
        const cur = new Date(mon.getFullYear(), mon.getMonth(), mon.getDate() + i);
        out.push(cur.getFullYear() + '-' + String(cur.getMonth() + 1).padStart(2, '0') + '-' + String(cur.getDate()).padStart(2, '0'));
      }
      return out;
    };
    const getMonthKeys = (mk) => {
      const p = String(mk || localToday.slice(0, 7)).split('-').map(Number);
      const y = p[0] || 2026, m = (p[1] || 1) - 1;
      const maxD = new Date(y, m + 1, 0).getDate();
      const mm = String(m + 1).padStart(2, '0');
      const out = [];
      for (let d = 1; d <= maxD; d++) out.push(y + '-' + mm + '-' + String(d).padStart(2, '0'));
      return out;
    };
    const computePeriod = () => {
      const anchor = reqDate || state.dateKey || localToday;
      const mk = reqMonth || anchor.slice(0, 7);
      const dateKeys = (mode === 'weekly') ? getWeekKeys(anchor) : getMonthKeys(mk);
      const dateSet = new Set(dateKeys);
      const holMap = {};
      const effectiveDates = [];
      const effectiveSet = new Set();
      let holidayCount = 0;
      for (const dk of dateKeys) {
        const isHol = Boolean(findHolidayForDate(dk, state.holidays, state.settings));
        holMap[dk] = isHol;
        if (isHol) holidayCount++;
        if (dk <= localToday && !isHol) { effectiveDates.push(dk); effectiveSet.add(dk); }
      }
      const recMap = {};
      for (const r of (state.attendanceRaw || [])) {
        if (r && r.studentId && dateSet.has(r.dateKey)) recMap[r.studentId + '|' + r.dateKey] = r;
      }
      const filteredStudents = (state.students || []).filter(s => !classFilter || s.className === classFilter).slice().sort((a,b) => {
        const cCmp = String(a.className || '').localeCompare(String(b.className || ''));
        return cCmp !== 0 ? cCmp : String(a.fullName || '').localeCompare(String(b.fullName || ''));
      });
      const tMap = {};
      for (const c of (state.classes || [])) if (c && c.name) tMap[c.name] = c.homeroomTeacher || '-';
      const byClass = {};
      let sumH = 0, sumT = 0, sumS = 0, sumI = 0, sumA = 0, sumLate = 0, pctAcc = 0;
      const rows = filteredStudents.map(stu => {
        let h = 0, t = 0, sk = 0, iz = 0, al = 0, lm = 0;
        for (const dk of effectiveDates) {
          const rec = recMap[stu.id + '|' + dk];
          const st = rec ? (rec.status || 'HADIR') : 'ALFA';
          if (st === 'HADIR') h++;
          else if (st === 'TERLAMBAT') { t++; lm += Number(rec.lateMinutes) || 0; }
          else if (st === 'SAKIT') sk++;
          else if (st === 'IZIN') iz++;
          else al++;
        }
        for (const dk of dateKeys) {
          if (effectiveSet.has(dk)) continue;
          const rec = recMap[stu.id + '|' + dk];
          if (!rec) continue;
          if (rec.status === 'HADIR') h++;
          else if (rec.status === 'TERLAMBAT') { t++; lm += Number(rec.lateMinutes) || 0; }
        }
        const pct = effectiveDates.length > 0 ? Math.min(100, Math.round(((h + t) * 100) / effectiveDates.length)) : 0;
        sumH += h; sumT += t; sumS += sk; sumI += iz; sumA += al; sumLate += lm; pctAcc += pct;
        const cn = stu.className || 'Tanpa Kelas';
        if (!byClass[cn]) byClass[cn] = { className: cn, homeroomTeacher: tMap[cn] || '-', studentCount: 0, effectiveDays: effectiveDates.length, hadir: 0, terlambat: 0, sakit: 0, izin: 0, alfa: 0, pctSum: 0 };
        const cb = byClass[cn];
        cb.studentCount++; cb.hadir += h; cb.terlambat += t; cb.sakit += sk; cb.izin += iz; cb.alfa += al; cb.pctSum += pct;
        return { student: stu, hadir: h, terlambat: t, sakit: sk, izin: iz, alfa: al, lateMinutes: lm, effectiveDays: effectiveDates.length, pct };
      });
      const classRows = Object.keys(byClass).sort().map(cn => {
        const cb = byClass[cn];
        cb.pct = cb.studentCount > 0 ? Math.round(cb.pctSum / cb.studentCount) : 0;
        return cb;
      });
      return {
        periodTypeLabel: mode === 'weekly' ? 'Mingguan' : 'Bulanan',
        periodLabel: mode === 'weekly' ? (dateKeys[0] + ' s/d ' + dateKeys[dateKeys.length - 1]) : mk,
        filePeriodKey: mode === 'weekly' ? (dateKeys[0] + '_sd_' + dateKeys[dateKeys.length - 1]) : mk,
        dateKeys, effectiveDates, holMap, holidayCount, recMap, rows, classRows,
        totals: { students: rows.length, hadir: sumH, terlambat: sumT, sakit: sumS, izin: sumI, alfa: sumA, lateMinutes: sumLate, avgPct: rows.length > 0 ? Math.round(pctAcc / rows.length) : 0 }
      };
    };

    if (pathname === '/api/export.csv') {
      let csv = '\uFEFF';
      let fileName = 'absenku_pc.csv';
      if (mode === 'weekly' || mode === 'monthly') {
        const p = computePeriod();
        csv += 'Periode,NIS,Nama Siswa,Kelas,Hadir,Terlambat,Total Telat (Menit),Sakit,Izin,Alfa,Hari Efektif,Kehadiran (%)\n';
        for (const r of p.rows) {
          const s = r.student;
          csv += ['"' + p.periodLabel + '"', s.nis, '"' + (s.fullName || '') + '"', '"' + (s.className || '') + '"', r.hadir, r.terlambat, r.lateMinutes, r.sakit, r.izin, r.alfa, r.effectiveDays, r.pct + '%'].join(',') + '\n';
        }
        fileName = 'Rekap_' + p.periodTypeLabel + '_AbsenKu_' + p.filePeriodKey + '.csv';
      } else {
        const view = buildStateForDate(reqDate);
        csv += 'Tanggal,NIS,Nama Siswa,Kelas,Status,Metode,Jam Masuk,Terlambat (Menit),Jam Istirahat,Status Istirahat\n';
        for (const s of view.students) {
          if (classFilter && s.className !== classFilter) continue;
          csv += [view.dateKey, s.nis, '"' + (s.fullName || '') + '"', '"' + (s.className || '') + '"', s.status, s.scanMethod || '-', s.checkInTime || '-', s.lateMinutes || 0, s.afterBreakCheckInTime || '-', s.afterBreakStatus || '-'].join(',') + '\n';
        }
        fileName = 'Rekap_Harian_AbsenKu_' + view.dateKey + '.csv';
      }
      res.writeHead(200, { 'Content-Type': 'text/csv; charset=utf-8', 'Content-Disposition': 'attachment; filename="' + fileName + '"' });
      return res.end(csv);
    }

    const stylesXml = '<Styles>' +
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
    const xCell = (val, st, tp, merge) => '<Cell' + (st ? (' ss:StyleID="' + st + '"') : '') + (merge ? (' ss:MergeAcross="' + merge + '"') : '') + '><Data ss:Type="' + (tp || 'String') + '">' + escX(val) + '</Data></Cell>';
    const stStyle = (st) => st === 'HADIR' || st === 'H' ? 'stHADIR' : (st === 'TERLAMBAT' || (st && String(st)[0] === 'T') ? 'stTERLAMBAT' : (st === 'SAKIT' || st === 'IZIN' || st === 'S' || st === 'I' ? 'stSAKIT' : (st === 'ALFA' || st === 'A' ? 'stALFA' : (st === 'LIBUR' || st === 'L' ? 'stLIBUR' : (st === '-' ? 'stFUTURE' : 'stTd')))));
    const pctSt = (v) => v >= 85 ? 'stHADIR' : (v >= 65 ? 'stTERLAMBAT' : 'stALFA');
    const buildClsSheet = (title, sub, classRows, incEff) => {
      const ws = incEff ? [34, 110, 145, 76, 82, 68, 76, 66, 66, 66, 92] : [34, 110, 145, 82, 70, 80, 68, 68, 68, 92];
      let out = '<Worksheet ss:Name="Ringkasan Kelas"><Table>' + ws.map(w => '<Column ss:AutoFitWidth="0" ss:Width="' + w + '"/>').join('');
      out += '<Row ss:Height="28">' + xCell(title, 'stBanner', 'String', ws.length - 1) + '</Row>';
      out += '<Row ss:Height="20">' + xCell(sub, 'stSubBanner', 'String', ws.length - 1) + '</Row><Row ss:Height="8"/>';
      out += '<Row ss:Height="24">' + xCell('No','stTh') + xCell('Kelas','stTh') + xCell('Wali Kelas','stTh') + xCell('Total Siswa','stTh') + (incEff ? xCell('Hari Efektif','stTh') : '') + xCell('Hadir','stTh') + xCell('Terlambat','stTh') + xCell('Sakit','stTh') + xCell('Izin','stTh') + xCell('Alfa','stTh') + xCell('Kehadiran (%)','stTh') + '</Row>';
      classRows.forEach((c, idx) => {
        const tdS = idx % 2 === 1 ? 'stTdAlt' : 'stTd', numS = idx % 2 === 1 ? 'stNumAlt' : 'stNum';
        const pct = c.pct != null ? c.pct : (c.studentCount > 0 ? Math.round(((c.hadir + c.terlambat) * 100) / c.studentCount) : 0);
        out += '<Row ss:Height="20">' + xCell(idx + 1, numS, 'Number') + xCell(c.className, tdS) + xCell(c.homeroomTeacher || '-', tdS) + xCell(c.studentCount, numS, 'Number') + (incEff ? xCell(c.effectiveDays || 0, numS, 'Number') : '') + xCell(c.hadir, numS, 'Number') + xCell(c.terlambat, numS, 'Number') + xCell(c.sakit, numS, 'Number') + xCell(c.izin, numS, 'Number') + xCell(c.alfa, numS, 'Number') + xCell(pct + '%', pctSt(pct)) + '</Row>';
      });
      return out + '</Table></Worksheet>';
    };

    let xmlBody = '';
    let fileName = 'Rekap_AbsenKu.xls';
    const schoolTitle = (state.settings && state.settings.schoolName) || state.schoolName || 'AbsenKu Server PC';
    if (mode === 'weekly' || mode === 'monthly') {
      const p = computePeriod();
      const ws1 = [34, 130, 86, 175, 96, 62, 74, 96, 60, 60, 60, 78, 92];
      let s1 = '<Worksheet ss:Name="Rekap ' + p.periodTypeLabel + '"><Table>' + ws1.map(w => '<Column ss:AutoFitWidth="0" ss:Width="' + w + '"/>').join('');
      s1 += '<Row ss:Height="28">' + xCell('REKAP ABSENSI ' + p.periodTypeLabel.toUpperCase() + ' SISWA — ' + schoolTitle.toUpperCase(), 'stBanner', 'String', 12) + '</Row>';
      s1 += '<Row ss:Height="20">' + xCell('Periode: ' + p.periodLabel + '  |  Hari Efektif: ' + p.effectiveDates.length + ' hari  |  Libur: ' + p.holidayCount + ' hari', 'stSubBanner', 'String', 12) + '</Row>';
      s1 += '<Row ss:Height="21">' + xCell('Siswa: ' + p.totals.students, 'stKpi', 'String', 1) + xCell('Hadir: ' + p.totals.hadir, 'stKpi', 'String', 1) + xCell('Telat: ' + p.totals.terlambat, 'stKpi', 'String', 2) + xCell('Sakit/Izin: ' + (p.totals.sakit + p.totals.izin), 'stKpi', 'String', 2) + xCell('Alfa: ' + p.totals.alfa, 'stKpi', 'String', 1) + xCell('Rata-rata: ' + p.totals.avgPct + '%', 'stKpi', 'String', 1) + '</Row><Row ss:Height="8"/>';
      s1 += '<Row ss:Height="24">' + xCell('No','stTh') + xCell('Periode','stTh') + xCell('NIS','stTh') + xCell('Nama Siswa','stTh') + xCell('Kelas','stTh') + xCell('Hadir','stTh') + xCell('Terlambat','stTh') + xCell('Total Telat (Mnt)','stTh') + xCell('Sakit','stTh') + xCell('Izin','stTh') + xCell('Alfa','stTh') + xCell('Hari Efektif','stTh') + xCell('Kehadiran (%)','stTh') + '</Row>';
      p.rows.forEach((r, idx) => {
        const s = r.student, tdS = idx % 2 === 1 ? 'stTdAlt' : 'stTd', numS = idx % 2 === 1 ? 'stNumAlt' : 'stNum';
        s1 += '<Row ss:Height="20">' + xCell(idx + 1, numS, 'Number') + xCell(p.periodLabel, tdS) + xCell(s.nis || '-', numS) + xCell(s.fullName || '-', tdS) + xCell(s.className || '-', tdS) + xCell(r.hadir, numS, 'Number') + xCell(r.terlambat, numS, 'Number') + xCell(r.lateMinutes, numS, 'Number') + xCell(r.sakit, numS, 'Number') + xCell(r.izin, numS, 'Number') + xCell(r.alfa, numS, 'Number') + xCell(r.effectiveDays, numS, 'Number') + xCell(r.pct + '%', pctSt(r.pct)) + '</Row>';
      });
      s1 += '</Table></Worksheet>';
      let s2 = '<Worksheet ss:Name="Matriks Harian"><Table><Column ss:AutoFitWidth="0" ss:Width="34"/><Column ss:AutoFitWidth="0" ss:Width="86"/><Column ss:AutoFitWidth="0" ss:Width="175"/><Column ss:AutoFitWidth="0" ss:Width="96"/>' + p.dateKeys.map(() => '<Column ss:AutoFitWidth="0" ss:Width="44"/>').join('');
      s2 += '<Row ss:Height="28">' + xCell('MATRIKS KEHADIRAN HARIAN (' + p.periodTypeLabel.toUpperCase() + ': ' + p.periodLabel + ')', 'stBanner', 'String', 3 + p.dateKeys.length) + '</Row>';
      s2 += '<Row ss:Height="20">' + xCell('Keterangan: H = Hadir | T = Terlambat | S = Sakit | I = Izin | A = Alfa | L = Libur | - = Belum Terlewati', 'stSubBanner', 'String', 3 + p.dateKeys.length) + '</Row><Row ss:Height="8"/>';
      s2 += '<Row ss:Height="24">' + xCell('No','stTh') + xCell('NIS','stTh') + xCell('Nama Siswa','stTh') + xCell('Kelas','stTh') + p.dateKeys.map(dk => xCell(dk.slice(5), p.holMap[dk] ? 'stThHol' : 'stTh')).join('') + '</Row>';
      p.rows.forEach((r, idx) => {
        const s = r.student, tdS = idx % 2 === 1 ? 'stTdAlt' : 'stTd', numS = idx % 2 === 1 ? 'stNumAlt' : 'stNum';
        s2 += '<Row ss:Height="20">' + xCell(idx + 1, numS, 'Number') + xCell(s.nis || '-', numS) + xCell(s.fullName || '-', tdS) + xCell(s.className || '-', tdS);
        for (const dk of p.dateKeys) {
          const rec = p.recMap[s.id + '|' + dk], isHol = p.holMap[dk];
          let code = '-';
          if (rec) code = rec.status === 'HADIR' ? 'H' : (rec.status === 'TERLAMBAT' ? (rec.lateMinutes > 0 ? ('T(' + rec.lateMinutes + 'm)') : 'T') : (rec.status === 'SAKIT' ? 'S' : (rec.status === 'IZIN' ? 'I' : (isHol ? 'L' : 'A'))));
          else if (isHol) code = 'L';
          else if (dk <= localToday) code = 'A';
          s2 += xCell(code, stStyle(code));
        }
        s2 += '</Row>';
      });
      s2 += '</Table></Worksheet>';
      const s3 = buildClsSheet('RINGKASAN PER KELAS (' + p.periodTypeLabel.toUpperCase() + ')', 'Periode: ' + p.periodLabel, p.classRows, true);
      xmlBody = s1 + s2 + s3;
      fileName = 'Rekap_' + p.periodTypeLabel + '_AbsenKu_' + p.filePeriodKey + '.xls';
    } else {
      const view = buildStateForDate(reqDate);
      const list = (view.students || []).filter(s => !classFilter || s.className === classFilter).slice().sort((a,b) => {
        const cCmp = String(a.className || '').localeCompare(String(b.className || ''));
        return cCmp !== 0 ? cCmp : String(a.fullName || '').localeCompare(String(b.fullName || ''));
      });
      const ws = [34, 86, 86, 175, 96, 102, 78, 76, 98, 84, 96, 165];
      let hadir = 0, telat = 0, sakit = 0, izin = 0, alfa = 0;
      const byC = {};
      const tMap = {};
      for (const c of (state.classes || [])) if (c && c.name) tMap[c.name] = c.homeroomTeacher || '-';
      let rowsXml = '';
      list.forEach((s, idx) => {
        const st = s.status || 'ALFA';
        if (st === 'HADIR') hadir++; else if (st === 'TERLAMBAT') telat++; else if (st === 'SAKIT') sakit++; else if (st === 'IZIN') izin++; else if (st === 'ALFA') alfa++;
        const tdS = idx % 2 === 1 ? 'stTdAlt' : 'stTd', numS = idx % 2 === 1 ? 'stNumAlt' : 'stNum';
        rowsXml += '<Row ss:Height="20">' + xCell(idx + 1, numS, 'Number') + xCell(view.dateKey, numS) + xCell(s.nis || '-', numS) + xCell(s.fullName || '-', tdS) + xCell(s.className || '-', tdS) + xCell(st, stStyle(st)) + xCell(s.scanMethod || '-', numS) + xCell(s.checkInTime || '-', numS) + xCell(Number(s.lateMinutes) || 0, numS, 'Number') + xCell(s.afterBreakCheckInTime || '-', numS) + xCell(s.afterBreakStatus || '-', s.afterBreakStatus ? stStyle(s.afterBreakStatus) : numS) + xCell(s.notes || '', tdS) + '</Row>';
        const cn = s.className || 'Tanpa Kelas';
        if (!byC[cn]) byC[cn] = { className: cn, homeroomTeacher: tMap[cn] || '-', studentCount: 0, hadir: 0, terlambat: 0, sakit: 0, izin: 0, alfa: 0 };
        byC[cn].studentCount++;
        if (st === 'HADIR') byC[cn].hadir++; else if (st === 'TERLAMBAT') byC[cn].terlambat++; else if (st === 'SAKIT') byC[cn].sakit++; else if (st === 'IZIN') byC[cn].izin++; else if (st === 'ALFA') byC[cn].alfa++;
      });
      const rate = list.length > 0 ? Math.round(((hadir + telat) * 100) / list.length) : 0;
      let s1 = '<Worksheet ss:Name="Rekap Harian"><Table>' + ws.map(w => '<Column ss:AutoFitWidth="0" ss:Width="' + w + '"/>').join('');
      s1 += '<Row ss:Height="28">' + xCell('REKAP ABSENSI HARIAN SISWA — ' + schoolTitle.toUpperCase(), 'stBanner', 'String', 11) + '</Row>';
      s1 += '<Row ss:Height="20">' + xCell('Tanggal: ' + view.dateKey, 'stSubBanner', 'String', 11) + '</Row>';
      s1 += '<Row ss:Height="21">' + xCell('Siswa: ' + list.length, 'stKpi', 'String', 1) + xCell('Hadir: ' + hadir, 'stKpi', 'String', 1) + xCell('Telat: ' + telat, 'stKpi', 'String', 1) + xCell('Sakit/Izin: ' + (sakit + izin), 'stKpi', 'String', 1) + xCell('Alfa: ' + alfa + ' | ' + rate + '%', 'stKpi', 'String', 3) + '</Row><Row ss:Height="8"/>';
      s1 += '<Row ss:Height="24">' + xCell('No','stTh') + xCell('Tanggal','stTh') + xCell('NIS','stTh') + xCell('Nama Siswa','stTh') + xCell('Kelas','stTh') + xCell('Status Kehadiran','stTh') + xCell('Metode','stTh') + xCell('Jam Masuk','stTh') + xCell('Terlambat (Mnt)','stTh') + xCell('Jam Istirahat','stTh') + xCell('Status Istirahat','stTh') + xCell('Catatan','stTh') + '</Row>';
      s1 += rowsXml + '</Table></Worksheet>';
      const s2 = buildClsSheet('RINGKASAN PER KELAS', 'Tanggal: ' + view.dateKey, Object.keys(byC).sort().map(k => byC[k]), false);
      xmlBody = s1 + s2;
      fileName = 'Rekap_Harian_AbsenKu_' + view.dateKey + '.xls';
    }
    const xml = '<?xml version="1.0" encoding="UTF-8"?><?mso-application progid="Excel.Sheet"?><Workbook xmlns="urn:schemas-microsoft-com:office:spreadsheet" xmlns:ss="urn:schemas-microsoft-com:office:spreadsheet">' + stylesXml + xmlBody + '</Workbook>';
    res.writeHead(200, { 'Content-Type': 'application/vnd.ms-excel; charset=utf-8', 'Content-Disposition': 'attachment; filename="' + fileName + '"' });
    return res.end(xml);
  }

  res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' });
  res.end(DASHBOARD_HTML);
});

process.on('uncaughtException', (err) => {
  console.error('AbsenKu server error (tetap berjalan):', err && err.message ? err.message : err);
});
process.on('unhandledRejection', (err) => {
  console.error('AbsenKu promise warning:', err && err.message ? err.message : err);
});
server.on('error', (err) => {
  if (err && err.code === 'EADDRINUSE') {
    console.log('Port ' + PORT + ' sudah aktif dipakai AbsenKu Server lain di PC ini.');
    process.exit(0);
  }
  console.error('Server socket warning:', err && err.message ? err.message : err);
});

server.listen(PORT, '0.0.0.0', () => {
  const lanIp = getLanIp();
  const hostName = os.hostname() || 'Server PC';
  if (lanIp) {
    console.log('AbsenKu Server PC (' + hostName + ') aktif di http://' + lanIp + ':' + PORT);
    console.log('Endpoint sinkronisasi HP <-> PC: http://' + lanIp + ':' + PORT + '/api/attendance');
  } else {
    console.log('AbsenKu Server PC (' + hostName + ') berjalan di port ' + PORT + ' (Hubungkan Wi-Fi / Hotspot / Tunnel)');
  }
});
""".trimIndent()
    }

    /**
     * Generates a ready-to-use Desktop Application ZIP package (`AbsenKu-Server-PC-Desktop.zip`).
     * Users simply extract and double-click `Jalankan-AbsenKu-Desktop.bat`:
     * compiles & launches native `AbsenKuServerPC.exe` via Windows built-in .NET Framework
     * (ZERO Node.js or external installs needed!), embeds full school pre-configuration & initial data,
     * creates a Desktop shortcut, and opens the GUI with always-visible QR!
     */
    fun buildWindowsDesktopAppZipBytes(
        defaultApiKey: String = "",
        schoolName: String = "AbsenKu Server PC",
        preConfig: PcPreConfig = PcPreConfig()
    ): ByteArray {
        val resolvedKey = defaultApiKey.ifBlank { preConfig.apiKey }
        val resolvedSchool = preConfig.schoolName.ifBlank { schoolName }.ifBlank { "AbsenKu Server PC" }
        val cleanCfg = preConfig.copy(
            apiKey = resolvedKey,
            schoolName = resolvedSchool,
            hostedWebUrl = PcPwaHtmlBuilder.normalizeHostedBaseUrl(preConfig.hostedWebUrl)
        )
        val onlineUrl = PcPwaHtmlBuilder.buildOnlinePwaConfigUrl(cleanCfg.hostedWebUrl, cleanCfg)
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun addTextEntry(name: String, content: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            addTextEntry("Jalankan-AbsenKu-Desktop.bat", buildZipFolderLauncherBat())
            addTextEntry("Uninstall-AbsenKu-App.bat", buildWindowsUninstallBat(useSelfDir = true))
            addTextEntry("AbsenKuServer.cs", buildWindowsCSharpAppSource(resolvedKey, cleanCfg))
            addTextEntry("dashboard.html", buildPcDashboardHtml(cleanCfg))
            addTextEntry("absenku-config.js", PcPwaHtmlBuilder.buildPreConfigJs(cleanCfg))
            addTextEntry("absenku-pc-server.js", buildNodePcServerScript(resolvedKey, cleanCfg))
            addTextEntry("Buka-Web-Online-PWA.url", "[InternetShortcut]\r\nURL=$onlineUrl\r\n")
            if (cleanCfg.initialSnapshotJson.isNotBlank()) {
                addTextEntry("absenku_pc_state.json", cleanCfg.initialSnapshotJson)
            }
            addTextEntry(
                "Cara-Pakai.txt",
                """ABSENKU SERVER PC - APLIKASI DESKTOP SIAP PAKAI ($resolvedSchool)
====================================================================

SUDAH TERKONFIGURASI OTOMATIS UNTUK SEKOLAH ANDA!
Kode Sekolah : ${cleanCfg.serverCode.ifBlank { "-" }}

1. Ekstrak seluruh isi ZIP ini ke folder permanen (misal: D:\AbsenKuServer atau C:\AbsenKuServer).
2. Klik 2x file: Jalankan-AbsenKu-Desktop.bat
3. Aplikasi Desktop "AbsenKuServerPC.exe" otomatis terbuat & langsung terbuka,
   lengkap dengan data siswa & KODE QR yang selalu langsung tampil!
4. TETAP HIDUP SETELAH PC DIMATIKAN / RESTART (AUTO-START):
   Aplikasi otomatis terdaftar di Startup Windows (--minimized), sehingga begitu komputer
   dimatikan lalu dinyalakan kembali, server langsung berjalan otomatis di System Tray.
   Selama komputer dalam keadaan mati total, Web Online (PWA) & Cloud tetap online 24 jam!
5. BISA DIPASANG DI BANYAK KOMPUTER SEKALIGUS (MULTI-PC):
   Ekstrak & jalankan ZIP atau buka "Buka-Web-Online-PWA.url" di beberapa PC sekaligus
   (misal PC Ruang TU, Pos Gerbang, Ruang Guru, & Laptop Piket). Scan QR masing-masing PC
   dari HP Admin -> Pengaturan -> Server PC Kontrol; semua PC tersinkronisasi serentak!
""".trimIndent()
            )
        }
        return baos.toByteArray()
    }

    private fun buildWindowsUninstallBat(useSelfDir: Boolean = false): String = buildString {
        append("@echo off\r\n")
        append("taskkill /F /IM AbsenKuServerPC.exe 2>nul\r\n")
        append("taskkill /F /IM cloudflared.exe 2>nul\r\n")
        append("reg delete \"HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run\" /v AbsenKuServerPC /f >nul 2>&1\r\n")
        append("del /q \"%USERPROFILE%\\Desktop\\AbsenKu Server PC.lnk\" 2>nul\r\n")
        append("del /q \"%APPDATA%\\Microsoft\\Windows\\Start Menu\\Programs\\AbsenKu Server PC.lnk\" 2>nul\r\n")
        if (!useSelfDir) {
            append("rmdir /S /Q \"%LOCALAPPDATA%\\AbsenKuServer\"\r\n")
        }
        append("echo Auto-Start dan Aplikasi AbsenKu Server PC berhasil dihapus.\r\n")
        append("pause\r\n")
    }

    private fun buildZipFolderLauncherBat(): String = buildString {
        append("@echo off\r\n")
        append("title AbsenKu Server PC - Aplikasi Desktop\r\n")
        append("color 0A\r\n")
        append("set \"APP_DIR=%~dp0\"\r\n")
        append("if \"%APP_DIR:~-1%\"==\"\\\" set \"APP_DIR=%APP_DIR:~0,-1%\"\r\n")
        append("if not exist \"%APP_DIR%\\AbsenKuServerPC.exe\" goto BUILD_SERVER_EXE\r\n")
        append("powershell -NoProfile -ExecutionPolicy Bypass -Command \"if ((Get-Item '%APP_DIR%\\AbsenKuServer.cs').LastWriteTimeUtc -le (Get-Item '%APP_DIR%\\AbsenKuServerPC.exe').LastWriteTimeUtc) { exit 0 } else { exit 1 }\" >nul 2>&1\r\n")
        append("if %errorlevel% equ 0 goto REGISTER_AND_LAUNCH\r\n")
        append(":BUILD_SERVER_EXE\r\n")
        append("taskkill /F /IM AbsenKuServerPC.exe >nul 2>&1\r\n")
        append("echo Menyiapkan Aplikasi Desktop AbsenKu Server PC (tanpa Node.js)...\r\n")
        append("powershell -NoProfile -ExecutionPolicy Bypass -Command \"")
        append(buildWindowsIcoPowerShellCommand("%APP_DIR%\\absenku.ico"))
        append("\"\r\n")
        append("set \"CSC_EXE=\"\r\n")
        append("if exist \"%SystemRoot%\\Microsoft.NET\\Framework64\\v4.0.30319\\csc.exe\" set \"CSC_EXE=%SystemRoot%\\Microsoft.NET\\Framework64\\v4.0.30319\\csc.exe\"\r\n")
        append("if \"%CSC_EXE%\"==\"\" if exist \"%SystemRoot%\\Microsoft.NET\\Framework\\v4.0.30319\\csc.exe\" set \"CSC_EXE=%SystemRoot%\\Microsoft.NET\\Framework\\v4.0.30319\\csc.exe\"\r\n")
        append("if not \"%CSC_EXE%\"==\"\" (\r\n")
        append("  set \"ICO_ARG=\"\r\n")
        append("  if exist \"%APP_DIR%\\absenku.ico\" set ICO_ARG=/win32icon:\"%APP_DIR%\\absenku.ico\"\r\n")
        append("  \"%CSC_EXE%\" /nologo /target:winexe /optimize+ %ICO_ARG% /r:System.Windows.Forms.dll /r:System.Drawing.dll /r:System.Web.Extensions.dll /out:\"%APP_DIR%\\AbsenKuServerPC.exe\" \"%APP_DIR%\\AbsenKuServer.cs\"\r\n")
        append(")\r\n")
        append("if exist \"%APP_DIR%\\AbsenKuServerPC.exe\" (\r\n")
        append("  :REGISTER_AND_LAUNCH\r\n")
        append("  reg add \"HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run\" /v AbsenKuServerPC /t REG_SZ /d \"\\\"%APP_DIR%\\AbsenKuServerPC.exe\\\" --minimized\" /f >nul 2>&1\r\n")
        append("  powershell -NoProfile -ExecutionPolicy Bypass -Command \"")
        append(buildShortcutPowerShellCommand("%APP_DIR%\\AbsenKuServerPC.exe", "%APP_DIR%", "%APP_DIR%\\absenku.ico"))
        append("\"\r\n")
        append("  start \"\" \"%APP_DIR%\\AbsenKuServerPC.exe\"\r\n")
        append("  exit /b 0\r\n")
        append(")\r\n")
        append("where node >nul 2>&1\r\n")
        append("if %errorlevel% equ 0 (\r\n")
        append("  (\r\n")
        append("    echo Set WshShell = CreateObject^(\"WScript.Shell\"^)\r\n")
        append("    echo WshShell.Run \"\"\"node\"\" \"\"%APP_DIR%\\absenku-pc-server.js\"\"\", 0, False\r\n")
        append("  ) > \"%APP_DIR%\\start-hidden.vbs\"\r\n")
        append("  reg add \"HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run\" /v AbsenKuServerPC /t REG_SZ /d \"wscript.exe //B \\\"%APP_DIR%\\start-hidden.vbs\\\"\" /f >nul 2>&1\r\n")
        append("  wscript.exe //B \"%APP_DIR%\\start-hidden.vbs\"\r\n")
        append("  timeout /t 2 /nobreak >nul\r\n")
        append("  set \"WEB_HOST=loc\"\r\n")
        append("  set \"WEB_HOST=%WEB_HOST%alhost\"\r\n")
        append("  start http://%WEB_HOST%:8080\r\n")
        append("  exit /b 0\r\n")
        append(")\r\n")
        append("echo [!] .NET Framework 4.x tidak ditemukan. Membuka panduan Node.js...\r\n")
        append("start https://nodejs.org\r\n")
        append("pause\r\n")
    }

    /**
     * Generates a 1-file Zero-Dependency Windows Desktop Application Installer (.bat).
     */
    fun buildWindowsOneClickBat(
        defaultApiKey: String = "",
        preConfig: PcPreConfig = PcPreConfig()
    ): String = buildWindowsAppInstallerBat(defaultApiKey, preConfig)

    fun buildWindowsAppInstallerBat(
        defaultApiKey: String = "",
        preConfig: PcPreConfig = PcPreConfig()
    ): String {
        val resolvedKey = defaultApiKey.ifBlank { preConfig.apiKey }
        val cleanCfg = preConfig.copy(apiKey = resolvedKey)
        val csBase64 = encodeBase64(buildWindowsCSharpAppSource(resolvedKey, cleanCfg).toByteArray(Charsets.UTF_8))
        val htmlBase64 = encodeBase64(buildPcDashboardHtml(cleanCfg).toByteArray(Charsets.UTF_8))
        val cfgJsBase64 = encodeBase64(PcPwaHtmlBuilder.buildPreConfigJs(cleanCfg).toByteArray(Charsets.UTF_8))
        val nodeBase64 = encodeBase64(buildNodePcServerScript(resolvedKey, cleanCfg).toByteArray(Charsets.UTF_8))
        return buildString {
            append("@echo off\r\n")
            append("title Aplikasi Desktop AbsenKu Server PC\r\n")
            append("color 0A\r\n")
            append("echo ============================================================\r\n")
            append("echo     MEMASANG APLIKASI DESKTOP ABSENKU SERVER PC\r\n")
            append("echo     (Sudah Terkonfigurasi Akun & Data Sekolah Otomatis!)\r\n")
            append("echo     Auto-Start Aktif + Mendukung Banyak PC Sekaligus\r\n")
            append("echo ============================================================\r\n")
            append("echo.\r\n")
            append("set \"APP_DIR=%LOCALAPPDATA%\\AbsenKuServer\"\r\n")
            append("if not exist \"%APP_DIR%\" mkdir \"%APP_DIR%\"\r\n")
            append("echo [1/4] Menyiapkan aplikasi desktop, tampilan & konfigurasi sekolah...\r\n")
            append("powershell -NoProfile -ExecutionPolicy Bypass -Command \"")
            append("[IO.File]::WriteAllText('%APP_DIR%\\AbsenKuServer.cs', [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String('")
            append(csBase64)
            append("')), (New-Object System.Text.UTF8Encoding \$false)); ")
            append("[IO.File]::WriteAllText('%APP_DIR%\\dashboard.html', [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String('")
            append(htmlBase64)
            append("')), (New-Object System.Text.UTF8Encoding \$false)); ")
            append("[IO.File]::WriteAllText('%APP_DIR%\\absenku-config.js', [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String('")
            append(cfgJsBase64)
            append("')), (New-Object System.Text.UTF8Encoding \$false)); ")
            append("[IO.File]::WriteAllText('%APP_DIR%\\absenku-pc-server.js', [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String('")
            append(nodeBase64)
            append("')), (New-Object System.Text.UTF8Encoding \$false))\"\r\n")
            append("echo [2/4] Membuat ikon aplikasi (absenku.ico)...\r\n")
            append("powershell -NoProfile -ExecutionPolicy Bypass -Command \"")
            append(buildWindowsIcoPowerShellCommand("%APP_DIR%\\absenku.ico"))
            append("\"\r\n")
            append("echo [3/4] Membangun AbsenKuServerPC.exe...\r\n")
            append("taskkill /F /IM AbsenKuServerPC.exe >nul 2>&1\r\n")
            append("set \"CSC_EXE=\"\r\n")
            append("if exist \"%SystemRoot%\\Microsoft.NET\\Framework64\\v4.0.30319\\csc.exe\" set \"CSC_EXE=%SystemRoot%\\Microsoft.NET\\Framework64\\v4.0.30319\\csc.exe\"\r\n")
            append("if \"%CSC_EXE%\"==\"\" if exist \"%SystemRoot%\\Microsoft.NET\\Framework\\v4.0.30319\\csc.exe\" set \"CSC_EXE=%SystemRoot%\\Microsoft.NET\\Framework\\v4.0.30319\\csc.exe\"\r\n")
            append("if not \"%CSC_EXE%\"==\"\" (\r\n")
            append("  set \"ICO_ARG=\"\r\n")
            append("  if exist \"%APP_DIR%\\absenku.ico\" set ICO_ARG=/win32icon:\"%APP_DIR%\\absenku.ico\"\r\n")
            append("  \"%CSC_EXE%\" /nologo /target:winexe /optimize+ %ICO_ARG% /r:System.Windows.Forms.dll /r:System.Drawing.dll /r:System.Web.Extensions.dll /out:\"%APP_DIR%\\AbsenKuServerPC.exe\" \"%APP_DIR%\\AbsenKuServer.cs\"\r\n")
            append(")\r\n")
            append("(\r\n")
            append("  echo @echo off\r\n")
            append("  echo taskkill /F /IM AbsenKuServerPC.exe 2^>nul\r\n")
            append("  echo taskkill /F /IM cloudflared.exe 2^>nul\r\n")
            append("  echo reg delete \"HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run\" /v AbsenKuServerPC /f ^>nul 2^>^&1\r\n")
            append("  echo del /q \"%%USERPROFILE%%\\Desktop\\AbsenKu Server PC.lnk\" 2^>nul\r\n")
            append("  echo del /q \"%%APPDATA%%\\Microsoft\\Windows\\Start Menu\\Programs\\AbsenKu Server PC.lnk\" 2^>nul\r\n")
            append("  echo rmdir /S /Q \"%APP_DIR%\"\r\n")
            append("  echo echo Aplikasi dan Auto-Start AbsenKu Server PC berhasil dihapus.\r\n")
            append("  echo pause\r\n")
            append(") > \"%APP_DIR%\\Uninstall-AbsenKu-App.bat\"\r\n")
            append("if exist \"%APP_DIR%\\AbsenKuServerPC.exe\" (\r\n")
            append("  echo [4/4] Memasang Auto-Start Windows, shortcut Desktop & membuka aplikasi...\r\n")
            append("  reg add \"HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run\" /v AbsenKuServerPC /t REG_SZ /d \"\\\"%APP_DIR%\\AbsenKuServerPC.exe\\\" --minimized\" /f >nul 2>&1\r\n")
            append("  powershell -NoProfile -ExecutionPolicy Bypass -Command \"")
            append(buildShortcutPowerShellCommand("%APP_DIR%\\AbsenKuServerPC.exe", "%APP_DIR%", "%APP_DIR%\\absenku.ico"))
            append("\"\r\n")
            append("  start \"\" \"%APP_DIR%\\AbsenKuServerPC.exe\"\r\n")
            append("  echo.\r\n")
            append("  echo BERHASIL! Aplikasi Desktop 'AbsenKu Server PC' sudah aktif.\r\n")
            append("  echo Auto-Start Windows aktif: server tetap hidup otomatis saat PC dinyalakan lagi.\r\n")
            append("  timeout /t 3 /nobreak >nul\r\n")
            append("  exit /b 0\r\n")
            append(")\r\n")
            append("where node >nul 2>&1\r\n")
            append("if %errorlevel% equ 0 (\r\n")
            append("  (\r\n")
            append("    echo Set WshShell = CreateObject^(\"WScript.Shell\"^)\r\n")
            append("    echo WshShell.Run \"\"\"node\"\" \"\"%APP_DIR%\\absenku-pc-server.js\"\"\", 0, False\r\n")
            append("  ) > \"%APP_DIR%\\start-hidden.vbs\"\r\n")
            append("  reg add \"HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run\" /v AbsenKuServerPC /t REG_SZ /d \"wscript.exe //B \\\"%APP_DIR%\\start-hidden.vbs\\\"\" /f >nul 2>&1\r\n")
            append("  wscript.exe //B \"%APP_DIR%\\start-hidden.vbs\"\r\n")
            append("  timeout /t 2 /nobreak >nul\r\n")
            append("  set \"WEB_HOST=loc\"\r\n")
            append("  set \"WEB_HOST=%WEB_HOST%alhost\"\r\n")
            append("  start http://%WEB_HOST%:8080\r\n")
            append("  exit /b 0\r\n")
            append(")\r\n")
            append("echo [!] .NET Framework / Node.js tidak tersedia di PC ini.\r\n")
            append("start https://nodejs.org\r\n")
            append("pause\r\n")
        }
    }

    /**
     * Generates a macOS / Linux desktop installer shell script (`AbsenKu-Server-PC-MacLinux.sh`)
     * supporting Node.js or built-in Python 3 with LaunchAgent (macOS) / systemd --user & XDG autostart (Linux).
     */
    fun buildMacLinuxAppInstallerSh(
        defaultApiKey: String = "",
        preConfig: PcPreConfig = PcPreConfig()
    ): String {
        val resolvedKey = defaultApiKey.ifBlank { preConfig.apiKey }
        val cleanCfg = preConfig.copy(apiKey = resolvedKey)
        val scriptBase64 = encodeBase64(buildNodePcServerScript(resolvedKey, cleanCfg).toByteArray(Charsets.UTF_8))
        val iconSvgBase64 = encodeBase64(buildPwaIconSvg().toByteArray(Charsets.UTF_8))
        val dashboardBase64 = encodeBase64(buildPcDashboardHtml(cleanCfg).toByteArray(Charsets.UTF_8))
        val cfgJsBase64 = encodeBase64(PcPwaHtmlBuilder.buildPreConfigJs(cleanCfg).toByteArray(Charsets.UTF_8))
        val pyBase64 = encodeBase64(buildPythonFallbackServer(resolvedKey, cleanCfg).toByteArray(Charsets.UTF_8))
        return buildString {
            append("#!/usr/bin/env bash\n")
            append("set -e\n")
            append("echo '=== Installer Aplikasi AbsenKu Server PC (macOS / Linux - Auto-Start & Multi-PC) ==='\n")
            append("APP_DIR=\"\$HOME/.absenku-server\"\n")
            append("mkdir -p \"\$APP_DIR\"\n")
            append("decode_b64() { echo \"\$1\" | base64 --decode 2>/dev/null || echo \"\$1\" | base64 -D; }\n")
            append("decode_b64 '").append(scriptBase64).append("' > \"\$APP_DIR/absenku-pc-server.js\"\n")
            append("decode_b64 '").append(pyBase64).append("' > \"\$APP_DIR/absenku-pc-server.py\"\n")
            append("decode_b64 '").append(dashboardBase64).append("' > \"\$APP_DIR/dashboard.html\"\n")
            append("decode_b64 '").append(cfgJsBase64).append("' > \"\$APP_DIR/absenku-config.js\"\n")
            append("decode_b64 '").append(iconSvgBase64).append("' > \"\$APP_DIR/icon.svg\"\n")

            append("cat << 'EOF' > \"\$APP_DIR/start-daemon.sh\"\n")
            append("#!/usr/bin/env bash\n")
            append("export PATH=\"/opt/homebrew/bin:/usr/local/bin:/usr/bin:/bin:\$PATH\"\n")
            append("APP_DIR=\"\$HOME/.absenku-server\"\n")
            append("if curl -sf http://127.0.0.1:8080/api/attendance >/dev/null 2>&1; then\n")
            append("  exit 0\n")
            append("fi\n")
            append("if [ \"\${1:-}\" = \"--fg\" ]; then\n")
            append("  if command -v node >/dev/null 2>&1; then\n")
            append("    exec node \"\$APP_DIR/absenku-pc-server.js\"\n")
            append("  elif command -v python3 >/dev/null 2>&1; then\n")
            append("    exec python3 \"\$APP_DIR/absenku-pc-server.py\"\n")
            append("  fi\n")
            append("  exit 1\n")
            append("fi\n")
            append("if command -v node >/dev/null 2>&1; then\n")
            append("  nohup node \"\$APP_DIR/absenku-pc-server.js\" >\"\$APP_DIR/server.log\" 2>&1 &\n")
            append("elif command -v python3 >/dev/null 2>&1; then\n")
            append("  nohup python3 \"\$APP_DIR/absenku-pc-server.py\" >\"\$APP_DIR/server.log\" 2>&1 &\n")
            append("else\n")
            append("  echo 'Butuh Node.js atau Python 3'; exit 1\n")
            append("fi\n")
            append("EOF\n")
            append("chmod +x \"\$APP_DIR/start-daemon.sh\"\n")

            append("cat << 'EOF' > \"\$APP_DIR/launch-absenku-app.sh\"\n")
            append("#!/usr/bin/env bash\n")
            append("APP_DIR=\"\$HOME/.absenku-server\"\n")
            append("if ! curl -sf http://127.0.0.1:8080/api/attendance >/dev/null 2>&1; then\n")
            append("  \"\$APP_DIR/start-daemon.sh\"\n")
            append("  sleep 1\n")
            append("fi\n")
            append("WEB_HOST=\"loc\"\"alhost\"\n")
            append("URL=\"http://\${WEB_HOST}:8080\"\n")
            append("if [ -x \"/Applications/Google Chrome.app/Contents/MacOS/Google Chrome\" ]; then\n")
            append("  \"/Applications/Google Chrome.app/Contents/MacOS/Google Chrome\" --app=\"\$URL\" >/dev/null 2>&1 &\n")
            append("elif [ -x \"/Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge\" ]; then\n")
            append("  \"/Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge\" --app=\"\$URL\" >/dev/null 2>&1 &\n")
            append("elif command -v google-chrome >/dev/null 2>&1; then\n")
            append("  google-chrome --app=\"\$URL\" >/dev/null 2>&1 &\n")
            append("elif command -v chromium >/dev/null 2>&1; then\n")
            append("  chromium --app=\"\$URL\" >/dev/null 2>&1 &\n")
            append("elif command -v open >/dev/null 2>&1; then\n")
            append("  open \"\$URL\"\n")
            append("else\n")
            append("  xdg-open \"\$URL\" >/dev/null 2>&1 &\n")
            append("fi\n")
            append("EOF\n")
            append("chmod +x \"\$APP_DIR/launch-absenku-app.sh\"\n")

            append("cat << 'EOF' > \"\$APP_DIR/uninstall-absenku.sh\"\n")
            append("#!/usr/bin/env bash\n")
            append("launchctl unload \"\$HOME/Library/LaunchAgents/com.absenku.serverpc.plist\" 2>/dev/null || true\n")
            append("rm -f \"\$HOME/Library/LaunchAgents/com.absenku.serverpc.plist\" \"\$HOME/Desktop/AbsenKu Server PC.command\"\n")
            append("systemctl --user disable --now absenku-server.service 2>/dev/null || true\n")
            append("rm -f \"\$HOME/.config/systemd/user/absenku-server.service\" \"\$HOME/.config/autostart/absenku-server.desktop\"\n")
            append("rm -f \"\$HOME/.local/share/applications/absenku-server.desktop\" \"\$HOME/Desktop/AbsenKu-Server-PC.desktop\"\n")
            append("pkill -f absenku-pc-server 2>/dev/null || true\n")
            append("echo 'AbsenKu Server PC & Auto-Start berhasil dihapus.'\n")
            append("EOF\n")
            append("chmod +x \"\$APP_DIR/uninstall-absenku.sh\"\n")

            append("if [ \"\$(uname -s)\" = \"Darwin\" ]; then\n")
            append("  cp \"\$APP_DIR/launch-absenku-app.sh\" \"\$HOME/Desktop/AbsenKu Server PC.command\"\n")
            append("  chmod +x \"\$HOME/Desktop/AbsenKu Server PC.command\"\n")
            append("  mkdir -p \"\$HOME/Library/LaunchAgents\"\n")
            append("  cat << EOF > \"\$HOME/Library/LaunchAgents/com.absenku.serverpc.plist\"\n")
            append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
            append("<!DOCTYPE plist PUBLIC \"-//Apple//DTD PLIST 1.0//EN\" \"http://www.apple.com/DTDs/PropertyList-1.0.dtd\">\n")
            append("<plist version=\"1.0\"><dict>\n")
            append("  <key>Label</key><string>com.absenku.serverpc</string>\n")
            append("  <key>ProgramArguments</key><array><string>/usr/bin/env</string><string>bash</string><string>\$APP_DIR/start-daemon.sh</string><string>--fg</string></array>\n")
            append("  <key>RunAtLoad</key><true/>\n")
            append("  <key>KeepAlive</key><dict><key>SuccessfulExit</key><false/></dict>\n")
            append("  <key>StandardOutPath</key><string>\$APP_DIR/server.log</string>\n")
            append("  <key>StandardErrorPath</key><string>\$APP_DIR/server.log</string>\n")
            append("</dict></plist>\n")
            append("EOF\n")
            append("  launchctl unload \"\$HOME/Library/LaunchAgents/com.absenku.serverpc.plist\" 2>/dev/null || true\n")
            append("  launchctl load -w \"\$HOME/Library/LaunchAgents/com.absenku.serverpc.plist\" 2>/dev/null || true\n")
            append("else\n")
            append("  mkdir -p \"\$HOME/.local/share/applications\" \"\$HOME/.config/autostart\" \"\$HOME/.config/systemd/user\"\n")
            append("  cat << EOF > \"\$HOME/.local/share/applications/absenku-server.desktop\"\n")
            append("[Desktop Entry]\n")
            append("Name=AbsenKu Server PC\n")
            append("Comment=Aplikasi Server Absensi RFID QR AbsenKu\n")
            append("Exec=\$APP_DIR/launch-absenku-app.sh\n")
            append("Icon=\$APP_DIR/icon.svg\n")
            append("Terminal=false\n")
            append("Type=Application\n")
            append("Categories=Office;Education;\n")
            append("EOF\n")
            append("  [ -d \"\$HOME/Desktop\" ] && cp \"\$HOME/.local/share/applications/absenku-server.desktop\" \"\$HOME/Desktop/AbsenKu-Server-PC.desktop\" && chmod +x \"\$HOME/Desktop/AbsenKu-Server-PC.desktop\" || true\n")
            append("  cat << EOF > \"\$HOME/.config/autostart/absenku-server.desktop\"\n")
            append("[Desktop Entry]\n")
            append("Type=Application\n")
            append("Name=AbsenKu Server PC Background\n")
            append("Exec=\$APP_DIR/start-daemon.sh\n")
            append("Hidden=false\n")
            append("NoDisplay=true\n")
            append("X-GNOME-Autostart-enabled=true\n")
            append("EOF\n")
            append("  cat << EOF > \"\$HOME/.config/systemd/user/absenku-server.service\"\n")
            append("[Unit]\n")
            append("Description=AbsenKu Server PC Daemon\n")
            append("After=network-online.target\n")
            append("[Service]\n")
            append("ExecStart=/usr/bin/env bash \$APP_DIR/start-daemon.sh --fg\n")
            append("Restart=always\n")
            append("RestartSec=5\n")
            append("[Install]\n")
            append("WantedBy=default.target\n")
            append("EOF\n")
            append("  systemctl --user daemon-reload 2>/dev/null || true\n")
            append("  systemctl --user enable --now absenku-server.service 2>/dev/null || true\n")
            append("fi\n")
            append("echo 'Instalasi & Auto-Start selesai! Membuka aplikasi AbsenKu Server PC...'\n")
            append("\"\$APP_DIR/launch-absenku-app.sh\"\n")
        }
    }

    private fun buildPythonFallbackServer(
        defaultApiKey: String = "",
        preConfig: PcPreConfig = PcPreConfig()
    ): String {
        val resolvedKey = defaultApiKey.ifBlank { preConfig.apiKey }
        val cleanCfg = preConfig.copy(apiKey = resolvedKey)
        val escapedKey = resolvedKey.replace("\\", "\\\\").replace("'", "\\'")
        val escapedServerCode = cleanCfg.serverCode.trim().uppercase().replace("\\", "\\\\").replace("'", "\\'")
        val configJsB64 = encodeBase64(PcPwaHtmlBuilder.buildPreConfigJs(cleanCfg).toByteArray(Charsets.UTF_8))
        val initialStateB64 = if (cleanCfg.initialSnapshotJson.isNotBlank()) {
            encodeBase64(cleanCfg.initialSnapshotJson.toByteArray(Charsets.UTF_8))
        } else ""
        return """#!/usr/bin/env python3
import base64, datetime, glob, http.server, json, os, re, socket, subprocess, sys, threading, time
from urllib.parse import urlparse, parse_qs

PORT = int(os.environ.get('PORT', '8080'))
API_KEY = os.environ.get('ABSENKU_API_KEY', '$escapedKey')
SERVER_CODE = '$escapedServerCode'
DIR = os.path.dirname(os.path.abspath(__file__))
STATE_FILE = os.path.join(DIR, 'absenku_pc_state.json')
DASH_FILE = os.path.join(DIR, 'dashboard.html')
CFG_FILE = os.path.join(DIR, 'absenku-config.js')
CFG_B64 = '$configJsB64'
INIT_STATE_B64 = '$initialStateB64'

def get_lan_ip():
    for target in ('8.8.8.8', '1.1.1.1', '192.168.1.1'):
        try:
            s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
            s.connect((target, 80))
            ip = s.getsockname()[0]
            s.close()
            if ip and not ip.startswith('127.') and not ip.startswith('169.254.'):
                return ip
        except Exception:
            pass
    try:
        for ip in socket.gethostbyname_ex(socket.gethostname())[2]:
            if ip and not ip.startswith('127.') and not ip.startswith('169.254.'):
                return ip
    except Exception:
        pass
    return ''

state = {
    'schoolName': 'AbsenKu Server PC',
    'dateKey': time.strftime('%Y-%m-%d'),
    'holiday': None, 'totalStudents': 0, 'hadir': 0, 'terlambat': 0, 'sakit': 0, 'izin': 0, 'alfa': 0,
    'settings': {'schoolName': 'AbsenKu Sekolah', 'startHour': 7, 'startMinute': 0, 'lateToleranceMinutes': 15, 'fridayHoliday': False, 'saturdayHoliday': True, 'sundayHoliday': True, 'breakAttendanceEnabled': True, 'breakReturnHour': 10, 'breakReturnMinute': 15, 'breakToleranceMinutes': 10},
    'classes': [], 'students': [], 'attendanceRaw': [], 'holidays': [], 'dailyRecaps': [], 'monthlyRecaps': [], 'commands': [], 'lastSyncAt': None
}
if not os.path.exists(STATE_FILE) and INIT_STATE_B64:
    try:
        state.update(json.loads(base64.b64decode(INIT_STATE_B64).decode('utf-8')))
    except Exception:
        pass
elif os.path.exists(STATE_FILE):
    try:
        with open(STATE_FILE, 'r', encoding='utf-8') as f:
            state.update(json.load(f))
    except Exception:
        pass

def find_holiday_for_date(dk):
    for h in state.get('holidays') or []:
        if h and h.get('dateKey') == dk:
            return h
    try:
        dt = datetime.date.fromisoformat(dk)
        cfg = state.get('settings') or {}
        if dt.weekday() == 4 and cfg.get('fridayHoliday', False):
            return {'dateKey': dk, 'title': 'Libur Mingguan (Jumat)', 'category': 'SEKOLAH'}
        if dt.weekday() == 5 and cfg.get('saturdayHoliday', True):
            return {'dateKey': dk, 'title': 'Libur Akhir Pekan (Sabtu)', 'category': 'SEKOLAH'}
        if dt.weekday() == 6 and cfg.get('sundayHoliday', True):
            return {'dateKey': dk, 'title': 'Libur Akhir Pekan (Minggu)', 'category': 'SEKOLAH'}
    except Exception:
        pass
    return None

def build_state_for_date(req_date):
    dk = req_date or state.get('dateKey') or time.strftime('%Y-%m-%d')
    hol = find_holiday_for_date(dk) or (state.get('holiday') if dk == state.get('dateKey') else None)
    raw = state.get('attendanceRaw') or []
    rec_map = {r.get('studentId'): r for r in raw if r and r.get('dateKey') == dk}
    students_out = []
    cH = cT = cS = cI = cA = 0
    for s in state.get('students') or []:
        copy = dict(s)
        if raw or dk != state.get('dateKey'):
            rec = rec_map.get(s.get('id'))
            st = rec.get('status', 'HADIR') if rec else ('LIBUR' if hol else 'ALFA')
            copy['status'] = st
            copy['scanMethod'] = rec.get('scanMethod', '-') if rec else '-'
            copy['checkInTime'] = rec.get('checkInTime', '') if rec else ''
            copy['lateMinutes'] = rec.get('lateMinutes', 0) if rec else 0
            copy['notes'] = rec.get('notes', '') if rec else ''
            copy['afterBreakCheckInTime'] = rec.get('afterBreakCheckInTime', '') if rec else ''
            copy['afterBreakStatus'] = rec.get('afterBreakStatus', '') if rec else ''
            copy['afterBreakLateMinutes'] = rec.get('afterBreakLateMinutes', 0) if rec else 0
            copy['afterBreakScanMethod'] = rec.get('afterBreakScanMethod', '') if rec else ''
        else:
            st = copy.get('status') or ''
            if not st or st == 'BELUM_ABSEN':
                st = 'LIBUR' if hol else 'ALFA'
                copy['status'] = st
        if st == 'HADIR': cH += 1
        elif st == 'TERLAMBAT': cT += 1
        elif st == 'SAKIT': cS += 1
        elif st == 'IZIN': cI += 1
        elif st == 'ALFA': cA += 1
        students_out.append(copy)
    out = dict(state)
    out['ok'] = True
    out['dateKey'] = dk
    out['holiday'] = hol
    out['students'] = students_out
    out['totalStudents'] = len(students_out)
    out['hadir'] = cH
    out['terlambat'] = cT
    out['sakit'] = cS
    out['izin'] = cI
    out['alfa'] = cA
    out['cameraLive'] = build_camera_status()
    return out

cam_lock = threading.Lock()
latest_cam = {
    'jpeg_bytes': b'',
    'updatedAtMs': 0,
    'faceDetected': False,
    'confidence': 0,
    'statusText': 'Buka menu Scan di HP / hubungkan kamera USB',
    'boxLeft': -1.0, 'boxTop': -1.0, 'boxRight': -1.0, 'boxBottom': -1.0,
    'lastMatchName': '', 'lastMatchScore': -1, 'lastMatchPassed': None, 'lastMatchMessage': '', 'lastMatchAtMs': 0
}

def build_camera_status():
    now_ms = int(time.time() * 1000)
    with cam_lock:
        has_frame = bool(latest_cam['jpeg_bytes']) and (now_ms - latest_cam['updatedAtMs']) <= 25000
        return {
            'hasFrame': has_frame,
            'faceDetected': bool(latest_cam['faceDetected']) if has_frame else False,
            'confidence': int(latest_cam['confidence'] or 0) if has_frame else 0,
            'updatedAtMs': latest_cam['updatedAtMs'],
            'boxLeft': latest_cam['boxLeft'] if has_frame else -1.0,
            'boxTop': latest_cam['boxTop'] if has_frame else -1.0,
            'boxRight': latest_cam['boxRight'] if has_frame else -1.0,
            'boxBottom': latest_cam['boxBottom'] if has_frame else -1.0,
            'lastMatchName': latest_cam['lastMatchName'],
            'lastMatchScore': latest_cam['lastMatchScore'],
            'lastMatchPassed': latest_cam['lastMatchPassed'],
            'lastMatchMessage': latest_cam['lastMatchMessage'],
            'lastMatchAtMs': latest_cam['lastMatchAtMs'],
            'statusText': latest_cam['statusText'] if has_frame else 'Buka menu Scan di HP / hubungkan kamera USB'
        }

def save_state():
    with open(STATE_FILE, 'w', encoding='utf-8') as f:
        json.dump(state, f, ensure_ascii=False, indent=2)

class Handler(http.server.BaseHTTPRequestHandler):
    def _send(self, code, ct, data):
        b = data if isinstance(data, bytes) else data.encode('utf-8')
        self.send_response(code)
        self.send_header('Content-Type', ct)
        self.send_header('Access-Control-Allow-Origin', '*')
        self.send_header('Access-Control-Allow-Methods', 'GET, POST, OPTIONS')
        self.send_header('Access-Control-Allow-Headers', 'Content-Type, Authorization')
        self.send_header('Access-Control-Allow-Private-Network', 'true')
        self.send_header('Content-Length', str(len(b)))
        self.end_headers()
        self.wfile.write(b)

    def do_OPTIONS(self):
        self._send(204, 'text/plain', '')

    def do_GET(self):
        parsed = urlparse(self.path)
        p = parsed.path
        qs = parse_qs(parsed.query)
        req_date = (qs.get('date') or [''])[0]
        if p == '/absenku-config.js':
            js = open(CFG_FILE, 'rb').read() if os.path.exists(CFG_FILE) else base64.b64decode(CFG_B64)
            return self._send(200, 'application/javascript; charset=utf-8', js)
        if p == '/api/pairing-info':
            ip = get_lan_ip()
            ep = ('http://' + ip + ':' + str(PORT) + '/api/attendance') if ip else ''
            pc = socket.gethostname().replace('|', ' ').strip()
            key = (API_KEY or '').replace('|', '').strip()
            fallback_qr = ('ABSENKU_SERVER:' + SERVER_CODE) if SERVER_CODE else ''
            qr = ('ABSENKU_PC|' + ep + '|' + key + '|' + pc) if ep else fallback_qr
            return self._send(200, 'application/json; charset=utf-8', json.dumps({
                'ok': bool(qr), 'endpointUrl': ep, 'pcName': pc, 'serverCode': SERVER_CODE,
                'qrPayload': qr,
                'modeLabel': 'Endpoint LAN Wi-Fi Aktif (Siap Scan QR)' if ip else ('QR Sekolah Terkonfigurasi' if SERVER_CODE else 'Menunggu Wi-Fi / Tunnel PC')
            }))
        if p == '/api/camera/frame.jpg':
            now_ms = int(time.time() * 1000)
            with cam_lock:
                jpg = latest_cam['jpeg_bytes'] if (latest_cam['jpeg_bytes'] and (now_ms - latest_cam['updatedAtMs']) <= 25000) else b''
            if not jpg:
                return self._send(404, 'application/json; charset=utf-8', '{"ok":false,"message":"Belum ada frame kamera"}')
            return self._send(200, 'image/jpeg', jpg)
        if p == '/api/usb-devices':
            devs, ports = [], []
            try:
                if sys.platform == 'win32':
                    try:
                        reg_out = subprocess.check_output(['reg', 'query', r'HKLM\HARDWARE\DEVICEMAP\SERIALCOMM'], stderr=subprocess.DEVNULL, timeout=2).decode('utf-8', errors='ignore')
                        for line in reg_out.splitlines():
                            m = re.search(r'REG_SZ\s+(COM\d+)', line, re.I)
                            if m and m.group(1) not in ports:
                                ports.append(m.group(1))
                    except Exception:
                        pass
                    try:
                        ps_out = subprocess.check_output(['powershell', '-NoProfile', '-Command', "Get-PnpDevice -Class Ports,HIDClass,Keyboard,USB -PresentOnly | Select-Object -First 40 FriendlyName,InstanceId | ConvertTo-Csv -NoTypeInformation"], stderr=subprocess.DEVNULL, timeout=3).decode('utf-8', errors='ignore')
                        for row in ps_out.splitlines():
                            row_s = row.strip()
                            if not row_s or row_s.startswith('"FriendlyName"'):
                                continue
                            mc = re.match(r'^"([^"]*)","([^"]*)"', row_s)
                            nm = (mc.group(1) if mc else row_s.strip('"')).strip()
                            inst = mc.group(2).strip() if mc else ''
                            low = (nm + ' ' + inst).lower()
                            if not nm or any(k in low for k in ('mouse', 'pointing', 'touchpad', 'trackpad', 'root hub', 'root_hub', 'host controller', 'composite', 'audio', 'headset', 'camera', 'webcam', 'bluetooth', 'acpi\\')):
                                continue
                            if 'vid_' in low or any(k in low for k in ('hc-p10', 'c-p10', 'cashcow', 'cascow', 'barcode', 'scanner', 'qr', 'rfid', 'nfc', 'usb input device', 'hid keyboard', 'ch340', 'cp210', 'ftdi', 'serial')):
                                devs.append({'name': nm, 'mode': 'USB-COM' if any(s in low for s in ('serial', 'ch340', 'cp210', 'ftdi')) else 'USB HID'})
                    except Exception:
                        pass
                else:
                    for dp in sorted(glob.glob('/dev/ttyUSB*') + glob.glob('/dev/ttyACM*') + glob.glob('/dev/cu.usb*')):
                        ports.append(dp)
                    for pfile in glob.glob('/sys/bus/usb/devices/*/product'):
                        try:
                            prod = open(pfile, 'r', encoding='utf-8', errors='ignore').read().strip()
                            if prod and not any(k in prod.lower() for k in ('hub', 'host controller', 'mouse', 'camera', 'webcam')):
                                devs.append({'name': prod, 'mode': 'USB'})
                        except Exception:
                            pass
            except Exception:
                pass
            conn = bool(devs or ports)
            summ = ('Terdeteksi: ' + devs[0]['name']) if devs else (('Port USB Serial tersedia (' + ', '.join(ports) + ')') if ports else 'Siap USB HID Keyboard (colok HC-P10 & scan)')
            return self._send(200, 'application/json; charset=utf-8', json.dumps({'ok': True, 'host': 'PYTHON_PC', 'connected': conn, 'count': len(devs) + len(ports), 'summary': summ, 'devices': devs, 'ports': ports}))
        if p == '/api/camera/status':
            return self._send(200, 'application/json; charset=utf-8', json.dumps(build_camera_status()))
        if p == '/api/attendance':
            return self._send(200, 'application/json; charset=utf-8', json.dumps(build_state_for_date(req_date)))
        if p == '/icon.svg' and os.path.exists(os.path.join(DIR, 'icon.svg')):
            return self._send(200, 'image/svg+xml; charset=utf-8', open(os.path.join(DIR, 'icon.svg'), 'rb').read())
        if p.startswith('/api/'):
            return self._send(404, 'application/json; charset=utf-8', json.dumps({'ok': False, 'message': 'Endpoint tidak tersedia di mode fallback'}))
        html = open(DASH_FILE, 'rb').read() if os.path.exists(DASH_FILE) else b'<h1>AbsenKu Server PC</h1>'
        self._send(200, 'text/html; charset=utf-8', html)

    def do_POST(self):
        p = urlparse(self.path).path
        n = int(self.headers.get('Content-Length', '0'))
        data = json.loads(self.rfile.read(n).decode('utf-8') or '{}')
        if p == '/api/attendance':
            if data.get('event') == 'camera_frame':
                b64 = data.get('frameBase64') or ''
                if b64:
                    try:
                        jpg = base64.b64decode(b64)
                        now_ms = int(time.time() * 1000)
                        with cam_lock:
                            latest_cam['jpeg_bytes'] = jpg
                            latest_cam['updatedAtMs'] = now_ms
                            latest_cam['faceDetected'] = bool(data.get('faceDetected'))
                            latest_cam['confidence'] = int(data.get('faceConfidence') or 0)
                            latest_cam['statusText'] = data.get('statusText') or 'Kamera HP aktif'
                            latest_cam['boxLeft'] = float(data.get('boxLeft') if data.get('boxLeft') is not None else -1.0)
                            latest_cam['boxTop'] = float(data.get('boxTop') if data.get('boxTop') is not None else -1.0)
                            latest_cam['boxRight'] = float(data.get('boxRight') if data.get('boxRight') is not None else -1.0)
                            latest_cam['boxBottom'] = float(data.get('boxBottom') if data.get('boxBottom') is not None else -1.0)
                            if data.get('lastMatchName'):
                                latest_cam['lastMatchName'] = str(data.get('lastMatchName'))
                                latest_cam['lastMatchScore'] = int(data.get('lastMatchScore') if data.get('lastMatchScore') is not None else -1)
                                if isinstance(data.get('lastMatchPassed'), bool):
                                    latest_cam['lastMatchPassed'] = data.get('lastMatchPassed')
                                latest_cam['lastMatchMessage'] = str(data.get('lastMatchMessage') or '')
                                latest_cam['lastMatchAtMs'] = int(data.get('lastMatchAtMs') or now_ms)
                    except Exception:
                        pass
                return self._send(200, 'application/json; charset=utf-8', json.dumps({'ok': True, 'message': 'Frame diterima'}))
            if data.get('event') == 'full_snapshot':
                for k in ['schoolName','dateKey','holiday','totalStudents','hadir','terlambat','sakit','izin','alfa','settings','classes','students','attendanceRaw','holidays','dailyRecaps','monthlyRecaps']:
                    if k in data: state[k] = data[k]
                ack = set(data.get('ackCommandIds') or [])
                if ack: state['commands'] = [c for c in state['commands'] if c.get('id') not in ack]
                state['lastSyncAt'] = time.strftime('%H:%M:%S')
                save_state()
            return self._send(200, 'application/json; charset=utf-8', json.dumps({'ok': True, 'message': 'Snapshot diterima'}))
        if p == '/api/pc-command':
            act = str(data.get('action','')).upper()
            pay = data.get('payload') or {}
            cmd = {'id': 'cmd_' + str(int(time.time()*1000)), 'action': act, 'payload': pay}
            try:
                if act == 'ADD_STUDENT':
                    nis = str(pay.get('nis','')).strip()
                    fn = str(pay.get('fullName','')).strip()
                    cn = str(pay.get('className','')).strip()
                    if nis and fn and cn:
                        cls_obj = next((c for c in state['classes'] if str(c.get('name','')).strip().lower() == cn.lower()), None)
                        if not cls_obj:
                            cls_obj = {'id': 'local_cls_' + str(int(time.time()*1000)), 'name': cn, 'homeroomTeacher': str(pay.get('homeroomTeacher','')).strip() or 'Wali Kelas'}
                            state['classes'].append(cls_obj)
                        if not any(str(s.get('nis','')).strip().lower() == nis.lower() for s in state['students']):
                            fb64 = str(pay.get('facePhotoBase64','')).strip()
                            state['students'].append({'id': 'local_stu_' + str(int(time.time()*1000)), 'nis': nis, 'fullName': fn, 'classId': cls_obj['id'], 'className': cls_obj['name'], 'rfidUid': str(pay.get('rfidUid','')).strip().upper(), 'qrCode': 'ABSENKU:' + nis, 'parentPhone': str(pay.get('parentPhone','')).strip(), 'facePhotoBase64': fb64, 'faceEnrolled': False, 'faceEnrolledAt': ('PENDING_ANDROID' if fb64 else ''), 'status': 'ALFA', 'scanMethod': '-', 'checkInTime': '', 'lateMinutes': 0, 'afterBreakCheckInTime': '', 'afterBreakStatus': '', 'afterBreakLateMinutes': 0, 'afterBreakScanMethod': ''})
                elif act == 'UPDATE_STUDENT_FACE':
                    sid_f = str(pay.get('studentId','')).strip()
                    fb64 = str(pay.get('facePhotoBase64','')).strip()
                    stu_f = next((s for s in state['students'] if s.get('id') == sid_f), None)
                    if stu_f:
                        stu_f['facePhotoBase64'] = fb64
                        stu_f['faceEnrolled'] = False
                        stu_f['faceEnrolledAt'] = 'PENDING_ANDROID' if fb64 else ''
                elif act == 'IMPORT_STUDENTS':
                    rows_in = pay.get('rows') or []
                    used_nis = set(str(s.get('nis','')).strip().lower() for s in state['students'])
                    for idx, rw in enumerate(rows_in):
                        nis = str(rw.get('nis','')).strip()
                        fn = str(rw.get('fullName','')).strip()
                        cn = str(rw.get('className','')).strip() or 'Umum'
                        if not nis or not fn or nis.lower() in used_nis:
                            continue
                        used_nis.add(nis.lower())
                        cls_obj = next((c for c in state['classes'] if str(c.get('name','')).strip().lower() == cn.lower()), None)
                        if not cls_obj:
                            cls_obj = {'id': 'local_cls_' + str(int(time.time()*1000)) + '_' + str(idx), 'name': cn, 'homeroomTeacher': str(rw.get('homeroomTeacher','')).strip() or ('Wali Kelas ' + cn)}
                            state['classes'].append(cls_obj)
                        state['students'].append({'id': 'local_stu_' + str(int(time.time()*1000)) + '_' + str(idx), 'nis': nis, 'fullName': fn, 'classId': cls_obj['id'], 'className': cls_obj['name'], 'rfidUid': str(rw.get('rfidUid','')).strip().upper(), 'qrCode': str(rw.get('qrCode') or ('ABSENKU:' + nis)).strip(), 'parentPhone': str(rw.get('parentPhone','')).strip(), 'status': 'ALFA', 'scanMethod': '-', 'checkInTime': '', 'lateMinutes': 0, 'afterBreakCheckInTime': '', 'afterBreakStatus': '', 'afterBreakLateMinutes': 0, 'afterBreakScanMethod': ''})
                elif act == 'SAVE_SETTINGS':
                    state['settings'].update(pay)
                    if state['settings'].get('schoolName'): state['schoolName'] = state['settings']['schoolName']
                elif act == 'ADD_HOLIDAY' and pay.get('dateKey') and pay.get('title'):
                    state['holidays'].append({'id': pay['dateKey'] + '_' + str(int(time.time()*1000)), 'dateKey': pay['dateKey'], 'title': pay['title'], 'category': pay.get('category','SEKOLAH')})
                elif act == 'SCAN':
                    raw_c = re.sub(r'[\r\n\t\x00\x02\x03]+', '', str(pay.get('code', ''))).strip()
                    raw_c = re.sub(r'^](?:Q\d|C\d|E\d|A\d|d\d|[A-Za-z]\d)(?=.{3,})', '', raw_c)
                    if not raw_c:
                        return self._send(200, 'application/json; charset=utf-8', json.dumps({'ok': False, 'message': 'Kode QR / RFID kosong.'}))
                    if raw_c.lower().startswith('absenku;'):
                        raw_c = 'ABSENKU:' + raw_c[8:]
                    def _match_scan_stu(s, raw_q):
                        ql = str(raw_q or '').strip().lower()
                        qrf = ql.replace(':', '').replace('-', '').replace(' ', '')
                        srf = str(s.get('rfidUid', '')).strip().lower().replace(':', '').replace('-', '').replace(' ', '')
                        snis = str(s.get('nis', '')).strip().lower()
                        sqr = str(s.get('qrCode', '')).strip().lower()
                        return (bool(srf) and srf == qrf) or sqr == ql or snis == ql or (bool(snis) and ('absenku:' + snis) == ql)
                    stu = next((s for s in state['students'] if _match_scan_stu(s, raw_c)), None)
                    if not stu:
                        return self._send(200, 'application/json; charset=utf-8', json.dumps({'ok': False, 'notFound': True, 'message': 'Kartu / QR "' + raw_c + '" tidak terdaftar.'}))
                    dk_t = time.strftime('%Y-%m-%d')
                    ses = str(pay.get('session', 'MORNING')).upper()
                    now_t = time.strftime('%H:%M:%S')
                    m_str = str(pay.get('method', 'QR')).upper()
                    rec = next((r for r in state['attendanceRaw'] if r.get('dateKey') == dk_t and r.get('studentId') == stu['id']), None)
                    if ses == 'AFTER_BREAK' and rec and rec.get('afterBreakCheckInTime'):
                        ex_ab_st = rec.get('afterBreakStatus') or 'HADIR'
                        ex_ab_t = rec.get('afterBreakCheckInTime')
                        return self._send(200, 'application/json; charset=utf-8', json.dumps({'ok': True, 'alreadyCheckedIn': True, 'studentName': stu.get('fullName',''), 'nis': stu.get('nis',''), 'className': stu.get('className',''), 'status': ex_ab_st, 'checkInTime': ex_ab_t, 'lateMinutes': rec.get('afterBreakLateMinutes', 0), 'method': m_str, 'message': 'SUDAH ABSEN ISTIRAHAT: ' + stu.get('fullName','') + ' (' + ex_ab_st + ' pukul ' + ex_ab_t + ')'}))
                    if ses != 'AFTER_BREAK' and rec and str(rec.get('status', '')).upper() not in ('', 'ALFA'):
                        ex_st = str(rec.get('status', '')).upper()
                        ex_t = rec.get('checkInTime') or '-'
                        return self._send(200, 'application/json; charset=utf-8', json.dumps({'ok': True, 'alreadyCheckedIn': True, 'studentName': stu.get('fullName',''), 'nis': stu.get('nis',''), 'className': stu.get('className',''), 'status': ex_st, 'checkInTime': ex_t, 'lateMinutes': rec.get('lateMinutes', 0), 'method': m_str, 'message': 'SUDAH ABSEN: ' + stu.get('fullName','') + ' (' + ex_st + ((' pukul ' + rec.get('checkInTime','')) if rec.get('checkInTime') else '') + ')'}))
                    cfg = state.get('settings') or {}
                    now_dt = datetime.datetime.now()
                    cur_m = now_dt.hour * 60 + now_dt.minute
                    st_m = (int(cfg.get('breakReturnHour', 10))*60 + int(cfg.get('breakReturnMinute', 15))) if ses == 'AFTER_BREAK' else (int(cfg.get('startHour', 7))*60 + int(cfg.get('startMinute', 0)))
                    tol = int(cfg.get('breakToleranceMinutes', 10)) if ses == 'AFTER_BREAK' else int(cfg.get('lateToleranceMinutes', 15))
                    st_v, lm_v = ('TERLAMBAT', max(1, cur_m - st_m)) if cur_m > st_m + tol else ('HADIR', 0)
                    if not rec:
                        rec = {'id': dk_t + '_' + stu['id'], 'studentId': stu['id'], 'studentName': stu['fullName'], 'nis': stu['nis'], 'classId': stu.get('classId',''), 'className': stu.get('className',''), 'dateKey': dk_t, 'status': 'HADIR', 'scanMethod': m_str, 'checkInTime': now_t, 'lateMinutes': 0, 'notes': 'Scan via Desktop Server PC'}
                        state['attendanceRaw'].insert(0, rec)
                    if ses == 'AFTER_BREAK':
                        rec['afterBreakCheckInTime'] = now_t
                        rec['afterBreakStatus'] = st_v
                        rec['afterBreakLateMinutes'] = lm_v
                        rec['afterBreakScanMethod'] = m_str
                    else:
                        rec['status'] = st_v
                        rec['scanMethod'] = m_str
                        rec['checkInTime'] = now_t
                        rec['lateMinutes'] = lm_v
                    pay['code'] = raw_c
                    cmd['payload'] = pay
                    state['commands'].append(cmd); save_state()
                    st_desc = ('TERLAMBAT +' + str(lm_v) + ' mnt') if (st_v == 'TERLAMBAT' and lm_v > 0) else st_v
                    return self._send(200, 'application/json; charset=utf-8', json.dumps({'ok': True, 'alreadyCheckedIn': False, 'commandId': cmd['id'], 'studentName': stu.get('fullName',''), 'nis': stu.get('nis',''), 'className': stu.get('className',''), 'status': st_v, 'checkInTime': now_t, 'lateMinutes': lm_v, 'method': m_str, 'message': 'BERHASIL: ' + stu.get('fullName','') + ' [' + m_str + '] - ' + st_desc + ' (Jam ' + now_t + ')'}))
                elif act == 'MANUAL_STATUS':
                    stu = next((s for s in state['students'] if s.get('id') == pay.get('studentId')), None)
                    if stu:
                        dk_t = pay.get('dateKey') or time.strftime('%Y-%m-%d')
                        ses = str(pay.get('session','MORNING')).upper()
                        now_t = time.strftime('%H:%M:%S')
                        st_v = pay.get('status', 'HADIR')
                        lm_v = int(pay.get('lateMinutes') or 0)
                        rec = next((r for r in state['attendanceRaw'] if r.get('dateKey') == dk_t and r.get('studentId') == stu['id']), None)
                        if not rec:
                            rec = {'id': dk_t + '_' + stu['id'], 'studentId': stu['id'], 'studentName': stu['fullName'], 'nis': stu['nis'], 'classId': stu.get('classId',''), 'className': stu.get('className',''), 'dateKey': dk_t, 'status': 'HADIR', 'scanMethod': 'MANUAL', 'checkInTime': now_t, 'lateMinutes': 0, 'notes': ''}
                            state['attendanceRaw'].insert(0, rec)
                        if ses == 'AFTER_BREAK':
                            rec['afterBreakCheckInTime'] = now_t
                            rec['afterBreakStatus'] = 'TERLAMBAT' if st_v == 'TERLAMBAT' else 'HADIR'
                            rec['afterBreakLateMinutes'] = lm_v
                            rec['afterBreakScanMethod'] = 'MANUAL'
                        else:
                            rec['status'] = st_v
                            rec['scanMethod'] = 'MANUAL'
                            rec['checkInTime'] = '' if st_v == 'ALFA' else now_t
                            rec['lateMinutes'] = lm_v
                elif act == 'BULK_CLASS_STATUS':
                    cls_t = str(pay.get('className') or pay.get('classId') or 'ALL').strip()
                    is_all_b = (not cls_t) or cls_t.upper() == 'ALL'
                    dk_b = pay.get('dateKey') or time.strftime('%Y-%m-%d')
                    st_b = str(pay.get('status', 'HADIR')).upper()
                    ses_b = 'AFTER_BREAK' if (str(pay.get('session', 'MORNING')).upper() == 'AFTER_BREAK' and st_b in ('HADIR', 'TERLAMBAT')) else 'MORNING'
                    now_b = time.strftime('%H:%M:%S')
                    for stu in state['students']:
                        if not stu:
                            continue
                        if not is_all_b and str(stu.get('classId', '')).lower() != cls_t.lower() and str(stu.get('className', '')).lower() != cls_t.lower():
                            continue
                        rec = next((r for r in state['attendanceRaw'] if r.get('dateKey') == dk_b and r.get('studentId') == stu.get('id')), None)
                        if not rec:
                            rec = {'id': dk_b + '_' + stu['id'], 'studentId': stu['id'], 'studentName': stu.get('fullName', ''), 'nis': stu.get('nis', ''), 'classId': stu.get('classId', ''), 'className': stu.get('className', ''), 'dateKey': dk_b, 'status': 'HADIR', 'scanMethod': 'MANUAL', 'checkInTime': now_b, 'lateMinutes': 0, 'notes': 'Absen 1 kelas PC'}
                            state['attendanceRaw'].insert(0, rec)
                        if ses_b == 'AFTER_BREAK':
                            rec['afterBreakCheckInTime'] = now_b
                            rec['afterBreakStatus'] = st_b
                            rec['afterBreakLateMinutes'] = 0
                            rec['afterBreakScanMethod'] = 'MANUAL'
                        else:
                            rec['status'] = st_b
                            rec['scanMethod'] = 'MANUAL'
                            rec['checkInTime'] = '' if st_b == 'ALFA' else now_b
                            rec['lateMinutes'] = 0
                elif act == 'FORMAT_STUDENTS':
                    state['students'] = []
                    state['totalStudents'] = 0
                    if pay.get('clearAttendanceToo', True) is not False:
                        state['attendanceRaw'] = []
                        state['dailyRecaps'] = []
                        state['monthlyRecaps'] = []
                        state['hadir'] = 0
                        state['terlambat'] = 0
                        state['sakit'] = 0
                        state['izin'] = 0
                        state['alfa'] = 0
                    if pay.get('clearClassesToo') is True:
                        state['classes'] = []
            except Exception:
                pass
            state['commands'].append(cmd); save_state()
            return self._send(200, 'application/json; charset=utf-8', json.dumps({'ok': True, 'message': 'Perintah masuk antrean'}))
        self._send(404, 'application/json', '{"ok":false}')

http.server.ThreadingHTTPServer(('0.0.0.0', PORT), Handler).serve_forever()
""".trimIndent()
    }

    /**
     * Shares any PC installer text file via Android FileProvider (WA / Telegram / Drive / Email).
     */
    fun shareInstallerFile(
        context: Context,
        fileName: String,
        content: String,
        mimeType: String = "application/octet-stream",
        chooserTitle: String = "Kirim Aplikasi Server PC"
    ): Result<Unit> = shareInstallerBytes(
        context = context,
        fileName = fileName,
        bytes = content.toByteArray(Charsets.UTF_8),
        mimeType = mimeType,
        chooserTitle = chooserTitle
    )

    fun shareInstallerBytes(
        context: Context,
        fileName: String,
        bytes: ByteArray,
        mimeType: String = "application/zip",
        chooserTitle: String = "Kirim Paket Aplikasi Desktop Server PC"
    ): Result<Unit> = runCatching {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(
                Intent.EXTRA_TEXT,
                "Aplikasi Desktop AbsenKu Server PC ($fileName). Buka di PC Windows lalu klik 2x untuk langsung menjalankan server (tanpa Node.js)."
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    private fun buildWindowsIcoPowerShellCommand(icoTargetPath: String): String = buildString {
        append("try { ")
        append("Add-Type -AssemblyName System.Drawing; ")
        append("\$bmp = New-Object System.Drawing.Bitmap(64, 64); ")
        append("\$g = [System.Drawing.Graphics]::FromImage(\$bmp); ")
        append("\$g.SmoothingMode = 'AntiAlias'; ")
        append("\$g.Clear([System.Drawing.Color]::FromArgb(255, 0, 109, 91)); ")
        append("\$pen = New-Object System.Drawing.Pen([System.Drawing.Color]::FromArgb(255, 167, 243, 208), 6); ")
        append("\$pen.StartCap = 'Round'; \$pen.EndCap = 'Round'; ")
        append("\$g.DrawLines(\$pen, @((New-Object System.Drawing.Point(16, 33)), (New-Object System.Drawing.Point(27, 45)), (New-Object System.Drawing.Point(48, 20)))); ")
        append("\$ms = New-Object System.IO.MemoryStream; ")
        append("\$bmp.Save(\$ms, [System.Drawing.Imaging.ImageFormat]::Png); ")
        append("\$png = \$ms.ToArray(); ")
        append("\$fs = [System.IO.File]::Create('$icoTargetPath'); ")
        append("\$bw = New-Object System.IO.BinaryWriter(\$fs); ")
        append("\$bw.Write([uint16]0); \$bw.Write([uint16]1); \$bw.Write([uint16]1); ")
        append("\$bw.Write([byte]64); \$bw.Write([byte]64); \$bw.Write([byte]0); \$bw.Write([byte]0); ")
        append("\$bw.Write([uint16]1); \$bw.Write([uint16]32); \$bw.Write([uint32]\$png.Length); \$bw.Write([uint32]22); ")
        append("\$bw.Write(\$png); \$bw.Close(); \$fs.Close(); \$g.Dispose(); \$bmp.Dispose() ")
        append("} catch {}")
    }

    private fun buildShortcutPowerShellCommand(
        exePath: String,
        workingDir: String,
        icoPath: String
    ): String = buildString {
        append("try { ")
        append("\$ws = New-Object -ComObject WScript.Shell; ")
        append("\$targets = @(\\\"\$env:USERPROFILE\\Desktop\\AbsenKu Server PC.lnk\\\", \\\"\$env:APPDATA\\Microsoft\\Windows\\Start Menu\\Programs\\AbsenKu Server PC.lnk\\\"); ")
        append("foreach (\$t in \$targets) { ")
        append("\$sc = \$ws.CreateShortcut(\$t); ")
        append("\$sc.TargetPath = '$exePath'; ")
        append("\$sc.WorkingDirectory = '$workingDir'; ")
        append("\$sc.Description = 'Aplikasi Desktop Server PC AbsenKu'; ")
        append("if (Test-Path '$icoPath') { \$sc.IconLocation = '$icoPath,0' }; ")
        append("\$sc.Save() } ")
        append("} catch {}")
    }

    private fun encodeBase64(bytes: ByteArray): String {
        val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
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
            out.append(if (hasB1) chars[((b1 and 0x0F) shl 2) or (b2 ushr 6)] else '=')
            out.append(if (hasB2) chars[b2 and 0x3F] else '=')
            i += 3
        }
        return out.toString()
    }
}
