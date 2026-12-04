package com.example.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.MainActivity
import com.example.R
import com.example.data.CareScheduleEngine
import com.example.data.PlantRepository
import com.example.data.local.LeafCoachDatabase
import com.example.data.local.PlantEntity
import com.example.util.NotificationHelper
import com.example.worker.PlantReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val PARAM_PLANT_ID = ActionParameters.Key<Long>("leafcoach_widget_plant_id")

private val WidgetBgEmerald = Color(0xFF0B3220)
private val WidgetSurfaceCard = Color(0xFF14422C)
private val WidgetAccentMint = Color(0xFF7AE1A4)
private val WidgetAccentGold = Color(0xFFE4B35B)
private val WidgetTextLight = Color(0xFFF6F3EB)
private val WidgetTextMuted = Color(0xFFC5DDD0)
private val WidgetBtnPrimaryBg = Color(0xFF2B6F4B)
private val WidgetBtnDampBg = Color(0xFF204D36)

/**
 * LeafCoach Jetpack Glance Home Screen Widget.
 * Shows today's due soil check-ins with 1-tap "Watered" and "Damp" actions
 * directly from the Android home screen without opening the app.
 */
class LeafCoachWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val allPlants = withContext(Dispatchers.IO) {
            runCatching {
                LeafCoachDatabase.getInstance(context).dao().getAllPlantsSnapshot()
            }.getOrDefault(emptyList())
        }
        val now = System.currentTimeMillis()
        val duePlants = allPlants.filter { CareScheduleEngine.daysUntilCheck(it.nextCheckAt, now) <= 0 }
        val nextUpcoming = allPlants
            .filter { CareScheduleEngine.daysUntilCheck(it.nextCheckAt, now) > 0 }
            .minByOrNull { it.nextCheckAt }

        provideContent {
            LeafCoachWidgetContent(
                context = context,
                totalPlants = allPlants.size,
                duePlants = duePlants,
                nextUpcoming = nextUpcoming,
                nowMillis = now
            )
        }
    }

    companion object {
        suspend fun refreshAll(context: Context) {
            runCatching {
                LeafCoachWidget().updateAll(context.applicationContext)
            }
        }
    }
}

@Composable
private fun LeafCoachWidgetContent(
    context: Context,
    totalPlants: Int,
    duePlants: List<PlantEntity>,
    nextUpcoming: PlantEntity?,
    nowMillis: Long
) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(WidgetBgEmerald)
            .cornerRadius(20.dp)
            .padding(14.dp)
    ) {
        // Header row — tapping opens LeafCoach
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = context.getString(R.string.app_name),
                    style = TextStyle(
                        color = ColorProvider(WidgetTextLight),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = when {
                        totalPlants == 0 -> context.getString(R.string.widget_empty_sub)
                        duePlants.isEmpty() -> context.getString(R.string.hero_hydrated_desc, totalPlants)
                        else -> context.getString(R.string.subtitle_checks_due, duePlants.size)
                    },
                    style = TextStyle(
                        color = ColorProvider(if (duePlants.isEmpty()) WidgetAccentMint else WidgetAccentGold),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
            Box(
                modifier = GlanceModifier
                    .background(WidgetSurfaceCard)
                    .cornerRadius(999.dp)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .clickable(actionStartActivity<MainActivity>())
            ) {
                Text(
                    text = if (duePlants.isEmpty()) context.getString(R.string.widget_open)
                    else context.getString(R.string.widget_due_count, duePlants.size),
                    style = TextStyle(
                        color = ColorProvider(if (duePlants.isEmpty()) WidgetAccentMint else WidgetAccentGold),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }

        Spacer(modifier = GlanceModifier.height(10.dp))

        if (totalPlants == 0) {
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight()
                    .background(WidgetSurfaceCard)
                    .cornerRadius(14.dp)
                    .padding(12.dp)
                    .clickable(actionStartActivity<MainActivity>()),
                contentAlignment = Alignment.CenterStart
            ) {
                Column {
                    Text(
                        text = context.getString(R.string.empty_garden_title),
                        style = TextStyle(
                            color = ColorProvider(WidgetTextLight),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Spacer(modifier = GlanceModifier.height(2.dp))
                    Text(
                        text = context.getString(R.string.widget_empty_hint),
                        style = TextStyle(
                            color = ColorProvider(WidgetTextMuted),
                            fontSize = 11.sp
                        )
                    )
                }
            }
        } else if (duePlants.isEmpty()) {
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight()
                    .background(WidgetSurfaceCard)
                    .cornerRadius(14.dp)
                    .padding(12.dp)
                    .clickable(actionStartActivity<MainActivity>()),
                contentAlignment = Alignment.CenterStart
            ) {
                Column {
                    Text(
                        text = context.getString(R.string.caught_up_title),
                        style = TextStyle(
                            color = ColorProvider(WidgetAccentMint),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Spacer(modifier = GlanceModifier.height(2.dp))
                    val nextLine = if (nextUpcoming != null) {
                        "${nextUpcoming.name} · ${CareScheduleEngine.formatCheckStatus(nextUpcoming.nextCheckAt, nowMillis)}"
                    } else {
                        context.getString(R.string.widget_caught_up_sub)
                    }
                    Text(
                        text = nextLine,
                        style = TextStyle(
                            color = ColorProvider(WidgetTextMuted),
                            fontSize = 11.sp
                        ),
                        maxLines = 2
                    )
                }
            }
        } else {
            Column(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                duePlants.take(2).forEachIndexed { idx, plant ->
                    if (idx > 0) Spacer(modifier = GlanceModifier.height(7.dp))
                    WidgetPlantActionRow(context = context, plant = plant, nowMillis = nowMillis)
                }
                if (duePlants.size > 2) {
                    Spacer(modifier = GlanceModifier.height(6.dp))
                    Text(
                        text = context.getString(R.string.widget_more, duePlants.size - 2),
                        style = TextStyle(
                            color = ColorProvider(WidgetTextMuted),
                            fontSize = 10.sp
                        ),
                        modifier = GlanceModifier.clickable(actionStartActivity<MainActivity>())
                    )
                }
            }
        }
    }
}

@Composable
private fun WidgetPlantActionRow(
    context: Context,
    plant: PlantEntity,
    nowMillis: Long
) {
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .background(WidgetSurfaceCard)
            .cornerRadius(14.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = GlanceModifier
                .defaultWeight()
                .clickable(actionStartActivity<MainActivity>())
        ) {
            Text(
                text = plant.name,
                style = TextStyle(
                    color = ColorProvider(WidgetTextLight),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Text(
                text = CareScheduleEngine.formatCheckStatus(plant.nextCheckAt, nowMillis),
                style = TextStyle(
                    color = ColorProvider(WidgetTextMuted),
                    fontSize = 10.sp
                ),
                maxLines = 1
            )
        }
        Spacer(modifier = GlanceModifier.width(6.dp))
        Box(
            modifier = GlanceModifier
                .background(WidgetBtnPrimaryBg)
                .cornerRadius(10.dp)
                .padding(horizontal = 9.dp, vertical = 6.dp)
                .clickable(
                    actionRunCallback<WaterPlantWidgetAction>(
                        actionParametersOf(PARAM_PLANT_ID to plant.id)
                    )
                )
        ) {
            Text(
                text = context.getString(R.string.action_watered),
                style = TextStyle(
                    color = ColorProvider(WidgetTextLight),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            )
        }
        Spacer(modifier = GlanceModifier.width(5.dp))
        Box(
            modifier = GlanceModifier
                .background(WidgetBtnDampBg)
                .cornerRadius(10.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .clickable(
                    actionRunCallback<StillDampWidgetAction>(
                        actionParametersOf(PARAM_PLANT_ID to plant.id)
                    )
                )
        ) {
            Text(
                text = context.getString(R.string.action_damp_short),
                style = TextStyle(
                    color = ColorProvider(WidgetAccentMint),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            )
        }
    }
}

class WaterPlantWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val plantId = parameters[PARAM_PLANT_ID] ?: return
        withContext(Dispatchers.IO) {
            val db = LeafCoachDatabase.getInstance(context)
            val repo = PlantRepository(db.dao())
            val plant = repo.getPlantById(plantId) ?: return@withContext
            val updated = repo.logWatered(plant)
            NotificationHelper.cancelPlantNotification(context, plantId)
            PlantReminderScheduler.scheduleForPlant(context, updated)
        }
        LeafCoachWidget.refreshAll(context)
    }
}

class StillDampWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val plantId = parameters[PARAM_PLANT_ID] ?: return
        withContext(Dispatchers.IO) {
            val db = LeafCoachDatabase.getInstance(context)
            val repo = PlantRepository(db.dao())
            val plant = repo.getPlantById(plantId) ?: return@withContext
            val updated = repo.logStillDamp(plant)
            NotificationHelper.cancelPlantNotification(context, plantId)
            PlantReminderScheduler.scheduleForPlant(context, updated)
        }
        LeafCoachWidget.refreshAll(context)
    }
}

class LeafCoachWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LeafCoachWidget()
}
