package com.example.service

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.example.MainActivity
import com.example.R

/**
 * Optional SYSTEM_ALERT_WINDOW return-to-study banner shown when the user leaves
 * Focus Study during an active session. Clearly branded and never mimics OS dialogs.
 */
class ReturnToStudyOverlay(private val context: Context) {

    private val windowManager = context.getSystemService(WindowManager::class.java)
    private var overlayView: View? = null

    fun show(sessionId: String) {
        if (!Settings.canDrawOverlays(context)) return
        if (overlayView != null) return

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(48, 36, 48, 36)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EE121620"))
                cornerRadius = 40f
                setStroke(2, Color.parseColor("#FF6C8CFF"))
            }
        }

        val title = TextView(context).apply {
            text = context.getString(R.string.overlay_return_title)
            setTextColor(Color.parseColor("#FFF1F5F9"))
            textSize = 17f
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
        }

        val message = TextView(context).apply {
            text = context.getString(R.string.overlay_return_message)
            setTextColor(Color.parseColor("#FF94A3B8"))
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 24)
        }

        val returnBtn = Button(context).apply {
            text = context.getString(R.string.overlay_return_action)
            setTextColor(Color.parseColor("#FF06080C"))
            isAllCaps = false
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FF6C8CFF"))
                cornerRadius = 28f
            }
            setPadding(48, 24, 48, 24)
            setOnClickListener {
                hide()
                val intent = Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    putExtra(FocusTimerForegroundService.EXTRA_SESSION_ID, sessionId)
                }
                context.startActivity(intent)
            }
        }

        val dismissBtn = TextView(context).apply {
            text = context.getString(R.string.overlay_emergency_action)
            setTextColor(Color.parseColor("#FFF87171"))
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(24, 24, 24, 8)
            setOnClickListener {
                hide()
                val intent = Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    putExtra(FocusTimerForegroundService.EXTRA_SESSION_ID, sessionId)
                    putExtra(FocusTimerForegroundService.EXTRA_OPEN_EMERGENCY, true)
                }
                context.startActivity(intent)
            }
        }

        container.addView(title)
        container.addView(message)
        container.addView(returnBtn)
        container.addView(dismissBtn)

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 140
            horizontalMargin = 0.05f
        }

        runCatching {
            windowManager?.addView(container, params)
            overlayView = container
        }
    }

    fun hide() {
        val view = overlayView ?: return
        runCatching { windowManager?.removeView(view) }
        overlayView = null
    }
}
