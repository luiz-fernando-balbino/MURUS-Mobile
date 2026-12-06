package com.luizfb.myapplication.ui.connection

import com.luizfb.myapplication.ui.components.ShapeSmall
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.luizfb.myapplication.R
import com.luizfb.myapplication.data.SpeedUnit
import com.luizfb.myapplication.speedtest.Activity
import com.luizfb.myapplication.speedtest.ConnectionReport
import com.luizfb.myapplication.speedtest.Insight
import com.luizfb.myapplication.speedtest.Quality
import com.luizfb.myapplication.speedtest.SpeedTestResult
import com.luizfb.myapplication.speedtest.Suitability
import com.luizfb.myapplication.ui.components.ShapeLarge
import com.luizfb.myapplication.ui.components.Panel
import com.luizfb.myapplication.ui.components.SpeedFormat
import com.luizfb.myapplication.ui.components.panel
import com.luizfb.myapplication.ui.components.labelRes
import com.luizfb.myapplication.ui.theme.HairlineStrong
import com.luizfb.myapplication.ui.theme.MurusOnDark
import com.luizfb.myapplication.ui.theme.MurusOnDarkMuted
import com.luizfb.myapplication.ui.theme.StatusBad
import com.luizfb.myapplication.ui.theme.StatusGood
import com.luizfb.myapplication.ui.theme.StatusGreat
import com.luizfb.myapplication.ui.theme.StatusLimited
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/**
 * Relatório em linguagem simples: nota geral, o que dá para fazer com a
 * conexão, observações com dicas e um glossário dos termos técnicos.
 */
@Composable
fun ConnectionReportSection(
    report: ConnectionReport,
    result: SpeedTestResult,
    unit: SpeedUnit,
    locale: Locale,
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SectionTitle(R.string.report_title)
        QualityCard(report, result, unit, locale)

        SectionTitle(R.string.report_activities_title)
        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(vertical = 6.dp)) {
                report.activities.forEach { verdict ->
                    ActivityRow(verdict.activity, verdict.suitability)
                }
            }
        }

        SectionTitle(R.string.report_insights_title)
        report.insights.forEach { InsightCard(it) }

        SectionTitle(R.string.report_glossary_title)
        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GlossaryItem(R.string.metric_download, R.string.glossary_download)
                GlossaryItem(R.string.metric_upload, R.string.glossary_upload)
                GlossaryItem(R.string.metric_ping, R.string.glossary_ping)
                GlossaryItem(R.string.metric_jitter, R.string.glossary_jitter)
                GlossaryItem(R.string.metric_loss, R.string.glossary_loss)
            }
        }

        Footer(result, locale)
    }
}

@Composable
private fun SectionTitle(@StringRes text: Int) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.titleMedium,
        color = MurusOnDark,
        modifier = Modifier
            .padding(top = 6.dp, start = 4.dp)
            .semantics { heading() },
    )
}

@Composable
private fun QualityCard(report: ConnectionReport, result: SpeedTestResult, unit: SpeedUnit, locale: Locale) {
    val (titleRes, descRes, color) = when (report.quality) {
        Quality.EXCELLENT -> Triple(R.string.quality_excellent_title, R.string.quality_excellent_desc, StatusGreat)
        Quality.GOOD -> Triple(R.string.quality_good_title, R.string.quality_good_desc, StatusGood)
        Quality.FAIR -> Triple(R.string.quality_fair_title, R.string.quality_fair_desc, StatusLimited)
        Quality.POOR -> Triple(R.string.quality_poor_title, R.string.quality_poor_desc, StatusBad)
    }
    Panel(Modifier.fillMaxWidth(), shape = ShapeLarge, accent = color) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            QualityMeter(report.quality, color)
            Text(stringResource(titleRes), style = MaterialTheme.typography.headlineSmall, color = color)
            Text(stringResource(descRes), style = MaterialTheme.typography.bodyMedium, color = MurusOnDark)

            val unitLabel = stringResource(unit.labelRes)
            Text(
                text = stringResource(
                    R.string.report_speed_summary,
                    SpeedFormat.speed(unit.fromMbps(result.downloadMbps), locale),
                    SpeedFormat.speed(unit.fromMbps(result.uploadMbps), locale),
                    unitLabel,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MurusOnDarkMuted,
            )
            Text(streamsText(report), style = MaterialTheme.typography.bodyMedium, color = MurusOnDark)
            report.secondsPerGigabyte?.let { seconds ->
                Text(
                    text = stringResource(R.string.report_download_time, durationText(seconds)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MurusOnDark,
                )
            }
        }
    }
}

@Composable
private fun QualityMeter(quality: Quality, color: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Quality.entries.forEach { level ->
            val filled = level.ordinal <= quality.ordinal
            val emptyColor = HairlineStrong
            Box(
                Modifier
                    .size(width = 34.dp, height = 6.dp)
                    .clip(CircleShape)
                    .drawBehind { drawRect(if (filled) color else emptyColor) }
            )
        }
    }
}

@Composable
private fun streamsText(report: ConnectionReport): String = when {
    report.simultaneous4kStreams > 0 -> pluralStringResource(
        R.plurals.report_streams_4k, report.simultaneous4kStreams, report.simultaneous4kStreams
    )
    report.simultaneousHdStreams > 0 -> pluralStringResource(
        R.plurals.report_streams_hd, report.simultaneousHdStreams, report.simultaneousHdStreams
    )
    else -> stringResource(R.string.report_streams_none)
}

@Composable
private fun durationText(seconds: Int): String = when {
    seconds < 60 -> pluralStringResource(R.plurals.duration_seconds, seconds, seconds)
    seconds < 3600 -> {
        val minutes = (seconds + 30) / 60
        pluralStringResource(R.plurals.duration_minutes, minutes, minutes)
    }
    else -> {
        val hours = (seconds + 1800) / 3600
        pluralStringResource(R.plurals.duration_hours, hours, hours)
    }
}

@Composable
private fun ActivityRow(activity: Activity, suitability: Suitability) {
    val label = when (activity) {
        Activity.BROWSING -> R.string.activity_browsing
        Activity.VIDEO_STREAMING -> R.string.activity_video_streaming
        Activity.VIDEO_CALLS -> R.string.activity_video_calls
        Activity.ONLINE_GAMING -> R.string.activity_online_gaming
        Activity.LARGE_DOWNLOADS -> R.string.activity_large_downloads
        Activity.UPLOADS_BACKUP -> R.string.activity_uploads_backup
    }
    val (verdictRes, color) = when (suitability) {
        Suitability.GREAT -> R.string.suitability_great to StatusGreat
        Suitability.GOOD -> R.string.suitability_good to StatusGood
        Suitability.LIMITED -> R.string.suitability_limited to StatusLimited
        Suitability.NOT_RECOMMENDED -> R.string.suitability_not_recommended to StatusBad
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.bodyMedium,
            color = MurusOnDark,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(verdictRes),
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier
                .panel(shape = ShapeSmall, accent = color)
                .padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun InsightCard(insight: Insight) {
    val (title, desc) = when (insight) {
        Insight.HIGH_LATENCY -> R.string.insight_high_latency_title to R.string.insight_high_latency_desc
        Insight.HIGH_JITTER -> R.string.insight_high_jitter_title to R.string.insight_high_jitter_desc
        Insight.PACKET_LOSS -> R.string.insight_packet_loss_title to R.string.insight_packet_loss_desc
        Insight.SLOW_DOWNLOAD -> R.string.insight_slow_download_title to R.string.insight_slow_download_desc
        Insight.SLOW_UPLOAD -> R.string.insight_slow_upload_title to R.string.insight_slow_upload_desc
        Insight.ALL_GOOD -> R.string.insight_all_good_title to R.string.insight_all_good_desc
    }
    val color = if (insight == Insight.ALL_GOOD) StatusGreat else StatusLimited
    Panel(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp)) {
            Box(
                Modifier
                    .padding(top = 6.dp, end = 12.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .drawBehind { drawRect(color) }
            )
            Column {
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium, color = MurusOnDark)
                Text(
                    stringResource(desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MurusOnDarkMuted,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun GlossaryItem(@StringRes term: Int, @StringRes explanation: Int) {
    Column {
        Text(stringResource(term), style = MaterialTheme.typography.labelLarge, color = MurusOnDark)
        Text(stringResource(explanation), style = MaterialTheme.typography.bodyMedium, color = MurusOnDarkMuted)
    }
}

@Composable
private fun Footer(result: SpeedTestResult, locale: Locale) {
    val date = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale)
        .format(Date(result.timestampMillis))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.report_measured_at, date),
            style = MaterialTheme.typography.labelSmall,
            color = MurusOnDarkMuted,
        )
        result.serverLocation?.let {
            Text(
                text = stringResource(R.string.report_server, it),
                style = MaterialTheme.typography.labelSmall,
                color = MurusOnDarkMuted,
            )
        }
        Box(Modifier.height(8.dp))
    }
}
