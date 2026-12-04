package app.brokoli5191.umweg

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.feature.plan.PlanScreen

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            UmwegTheme {
                PlanScreen()
            }
        }
    }
}
