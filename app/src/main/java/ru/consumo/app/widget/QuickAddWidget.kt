package ru.consumo.app.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.glance.color.ColorProvider as GlanceColorProvider
import ru.consumo.app.MainActivity
import ru.consumo.app.data.db.AppDatabase
import ru.consumo.app.data.repo.LedgerRepository
import ru.consumo.app.domain.model.Money
import ru.consumo.app.domain.model.TransactionKind
import java.util.Calendar

class QuickAddWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val daily = loadDailyBalance(context)
        provideContent {
            WidgetContent(daily)
        }
    }

    private suspend fun loadDailyBalance(context: Context): Long {
        return runCatching {
            val db = AppDatabase.get(context)
            val repo = LedgerRepository(db)
            val txs = repo.transactionsSnapshot()
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            val start = cal.timeInMillis
            val end = start + 24L * 3600 * 1000
            txs.filter { it.occurredAt in start until end }.sumOf {
                if (it.kind == TransactionKind.INCOME) it.amountMinor else -it.amountMinor
            }
        }.getOrDefault(0L)
    }
}

@Composable
private fun WidgetContent(daily: Long) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(Color(0xFF1B2026))
            .cornerRadius(12.dp)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    "CONSUMO · СЕГОДНЯ",
                    style = TextStyle(color = ColorProvider(Color(0xFF9AA5B1)), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                )
                Text(
                    Money.format(daily),
                    style = TextStyle(color = ColorProvider(Color(0xFFFF9E3D)), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                )
            }
            Spacer(GlanceModifier.width(6.dp))
            WidgetButton("+ Доход", Color(0xFF1E3329), Color(0xFFD3F3E3), TransactionKind.INCOME)
            Spacer(GlanceModifier.width(6.dp))
            WidgetButton("− Расход", Color(0xFF3A2320), Color(0xFFFFD6CF), TransactionKind.EXPENSE)
        }
    }
}

@Composable
private fun WidgetButton(text: String, bg: Color, fg: Color, kind: TransactionKind) {
    val intent = Intent(MainActivity.ACTION_QUICK_ADD).apply {
        setClassName("ru.consumo.app", MainActivity::class.java.name)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
    val params = ActionParameters.Key<String>(MainActivity.EXTRA_INITIAL_KIND)
    Text(
        text = text,
        style = TextStyle(color = ColorProvider(fg), fontSize = 11.sp, fontWeight = FontWeight.Bold),
        modifier = GlanceModifier
            .background(bg)
            .cornerRadius(4.dp)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .clickable(
                actionStartActivity(
                    intent = intent,
                    parameters = actionParametersOf(params to kind.name)
                )
            )
    )
}

class QuickAddWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickAddWidget()
}