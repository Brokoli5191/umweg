package app.brokoli5191.umweg

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.feature.plan.PlanRoute
import app.brokoli5191.umweg.feature.plan.PlanViewModel

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as UmwegApplication).container
        setContent {
            UmwegTheme {
                val plan = viewModel {
                    PlanViewModel(
                        geocoder = container.geocoder,
                        router = container.router,
                        locationSource = container.locationSource,
                        places = container.places,
                        visits = container.visits,
                        language = container.appLanguage::current,
                    )
                }
                PlanRoute(plan)
            }
        }
    }
}
