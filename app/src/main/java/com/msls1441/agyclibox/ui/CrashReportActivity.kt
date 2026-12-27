package com.msls1441.agyclibox.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File

/**
 * Isolated `:crash` process activity using ONLY plain Android Views (zero Compose/Miuix)
 * to display full crash diagnostics, allow copying, and restart AgyCLI Box cleanly.
 * Author: Gemini&msls1441
 */
class CrashReportActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Ensure light system bar icons over our dark #0F1117 crash screen despite Theme.Material.Light parent.
        window.statusBarColor = Color.parseColor("#0F1117")
        window.navigationBarColor = Color.parseColor("#0F1117")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.setSystemBarsAppearance(
                0,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
            )
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = window.decorView.systemUiVisibility and
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv() and
                View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()
        }

        val reportText = intent.getStringExtra(EXTRA_CRASH_REPORT)
            ?.takeIf { it.isNotBlank() }
            ?: runCatching { File(filesDir, "last_crash.txt").takeIf { it.exists() }?.readText() }.getOrNull()
            ?: "未捕获到崩溃堆栈信息 (No crash stack trace available)."

        val dp = { value: Int ->
            TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value.toFloat(),
                resources.displayMetrics,
            ).toInt()
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F1117"))
            setPadding(dp(18), dp(18), dp(18), dp(18))
            setOnApplyWindowInsetsListener { v, insets ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val sys = insets.getInsets(
                        WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
                    )
                    v.setPadding(
                        dp(18) + sys.left,
                        dp(18) + sys.top,
                        dp(18) + sys.right,
                        dp(18) + sys.bottom,
                    )
                } else {
                    @Suppress("DEPRECATION")
                    val top = insets.systemWindowInsetTop
                    @Suppress("DEPRECATION")
                    val bottom = insets.systemWindowInsetBottom
                    @Suppress("DEPRECATION")
                    val left = insets.systemWindowInsetLeft
                    @Suppress("DEPRECATION")
                    val right = insets.systemWindowInsetRight
                    v.setPadding(dp(18) + left, dp(18) + top, dp(18) + right, dp(18) + bottom)
                }
                insets
            }
        }

        val titleView = TextView(this).apply {
            text = "AgyCLI Box 发生意外崩溃"
            setTextColor(Color.parseColor("#FF6B6B"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(Typeface.DEFAULT_BOLD)
        }
        root.addView(titleView)

        val subtitleView = TextView(this).apply {
            text = "请复制下方崩溃报告或查看 Download/DSH-Shared/agyclibox-crash.txt · Author: Gemini&msls1441"
            setTextColor(Color.parseColor("#9AA4B2"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(0, dp(6), 0, dp(14))
        }
        root.addView(subtitleView)

        val scrollBackground = GradientDrawable().apply {
            setColor(Color.parseColor("#161A23"))
            cornerRadius = dp(12).toFloat()
            setStroke(dp(1), Color.parseColor("#2A3142"))
        }

        val logTextView = TextView(this).apply {
            text = reportText
            setTextColor(Color.parseColor("#E6EDF3"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setLineSpacing(dp(2).toFloat(), 1.15f)
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }

        val scrollView = ScrollView(this).apply {
            background = scrollBackground
            isFillViewport = true
            addView(
                logTextView,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ),
            )
        }
        root.addView(
            scrollView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f,
            ),
        )

        val buttonRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(14), 0, 0)
        }

        val copyBtn = Button(this).apply {
            text = "复制崩溃日志"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2563EB"))
                cornerRadius = dp(12).toFloat()
            }
            setOnClickListener {
                val cm = getSystemService(ClipboardManager::class.java)
                cm?.setPrimaryClip(ClipData.newPlainText("AgyCLI Box Crash Report", reportText))
                Toast.makeText(this@CrashReportActivity, "已复制崩溃日志到剪贴板", Toast.LENGTH_SHORT).show()
            }
        }
        buttonRow.addView(
            copyBtn,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(10)
            },
        )

        val restartBtn = Button(this).apply {
            text = "重启应用"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2F374A"))
                cornerRadius = dp(12).toFloat()
            }
            setOnClickListener {
                val launch = packageManager.getLaunchIntentForPackage(packageName)
                    ?.apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    }
                if (launch != null) {
                    startActivity(launch)
                }
                finishAffinity()
            }
        }
        buttonRow.addView(
            restartBtn,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )

        root.addView(buttonRow)
        setContentView(root)
        root.requestApplyInsets()
    }

    companion object {
        const val EXTRA_CRASH_REPORT = "extra_crash_report"
    }
}
