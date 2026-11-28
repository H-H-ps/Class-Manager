package com.hnhdivs.classmanager

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

class MainActivity : ComponentActivity() {
    private lateinit var state: AppState

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        Reminders.ensureChannel(this)
        state = AppState(this)
        setContent {
            ClassManagerTheme {
                // الواجهة عربية بالكامل: اتجاه من اليمين لليسار
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    ClassManagerApp(state)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // حذف الحصص المؤقتة المنتهية + إعادة جدولة التذكيرات كلما رجعت للتطبيق
        if (::state.isInitialized) state.refresh()
    }
}
